package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeActorCommandMailbox.AsyncRenderAdmission;

/**
 * Exercises the native movement prepare/validate/rollback cycle through the real Actor mailbox.
 *
 * <p>The mailbox's per-RemoteHero in-flight reservation is the operation lease: it rejects a
 * second command for this actor and remains held until the Actor-thread continuation returns.
 * The Prepared handle and its undo journal never leave the owner Actor thread. Render receives
 * only the immutable PreparedResult value, and its verdict returns through the mailbox before
 * the Actor thread revalidates and rolls the mutation back.</p>
 *
 * <p>The legacy submit() path is validation-only and always rolls back. The lease-aware
 * submitAuthoritative() path can accept a complete correlated authority commit. It remains a
 * wiring seam only: no production request ingress invokes it and no MOVE UI is enabled.</p>
 */
final class NativeMoveStepMailboxTransaction {

    enum Outcome {
        PREPARATION_FAILED,
        ROLLED_BACK_AFTER_RENDER_VALIDATION,
        ROLLED_BACK_AFTER_RENDER_REJECTION,
        ROLLED_BACK_AFTER_HANDOFF_FAILURE,
        ROLLED_BACK_AFTER_ACTOR_REVALIDATION_FAILURE,
        ROLLED_BACK_AFTER_INVALID_RENDER_RESULT,
        COMMITTED,
        ROLLED_BACK_AFTER_AUTHORITY_REJECTION,
        ROLLED_BACK_AFTER_AUTHORITY_FAILURE,
        ROLLED_BACK_AFTER_INVALID_AUTHORITY_COMMIT,
        ROLLBACK_FAILED
    }

    enum AuthorityStatus {
        ACCEPTED,
        REJECTED
    }

    /** Explicit authority outcome; transport failure is never represented as REJECTED. */
    static final class AuthorityResult {
        final AuthorityStatus status;
        final NativeMoveTransaction.Commit commit;
        final String rejectionCode;

        private AuthorityResult(AuthorityStatus status, NativeMoveTransaction.Commit commit,
                                 String rejectionCode) {
            this.status = status;
            this.commit = commit;
            this.rejectionCode = rejectionCode;
        }

        static AuthorityResult accepted(NativeMoveTransaction.Commit commit) {
            return new AuthorityResult(AuthorityStatus.ACCEPTED, commit, null);
        }

        static AuthorityResult rejected(String code) {
            if (code == null || code.trim().isEmpty() || code.length() > 128) {
                throw new IllegalArgumentException("NATIVE_MOVE_AUTHORITY_REJECTION_CODE_REQUIRED");
            }
            return new AuthorityResult(AuthorityStatus.REJECTED, null, code);
        }
    }

    /**
     * The implementation is bound to an authenticated room/session principal and returns only
     * after the real action receipt, one PLAYER_MOVED event and a complete post-action snapshot
     * have been produced by the authority.
     */
    @FunctionalInterface
    interface AuthorityCommitter {
        CompletionStage<AuthorityResult> commitMove(
                NativeMoveTransaction.Request request, PreparedResult prepared);
    }

    private NativeMoveStepMailboxTransaction() {
    }

    /**
     * Submits one narrow step through Actor -> Render -> Actor.
     *
     * @param renderValidator validates only the immutable result; it must not inspect or mutate
     *                        live Actor/Level/Sprite state
     * @param actorCompletion runs on the owner Actor thread after rollback has completed
     * @return false if the bound mailbox cannot reserve this actor
     */
    static boolean submit(RemoteHero actor, Level level, int target,
                          Predicate<PreparedResult> renderValidator,
                          BiConsumer<? super Outcome, ? super Throwable> actorCompletion) {
        if (actor == null || level == null || renderValidator == null || actorCompletion == null) {
            return false;
        }

        AtomicReference<NativeMoveStepMutation.Prepared> preparedRef = new AtomicReference<>();
        AtomicReference<PreparedResult> resultRef = new AtomicReference<>();
        AtomicReference<RenderDecision> renderDecisionRef = new AtomicReference<>();

        return Actor.submitNativeActorCommand(actor, () -> {
            NativeMoveStepPreflight.Rejection rejection =
                    NativeMoveStepPreflight.evaluate(actor, level, target);
            if (rejection != NativeMoveStepPreflight.Rejection.NONE) {
                throw new IllegalStateException("NATIVE_MOVE_STEP_PREFLIGHT_REJECTED:" + rejection.name());
            }

            NativeMoveStepMutation.Prepared prepared =
                    NativeMoveStepMutation.prepare(actor, level, target);
            if (!preparedRef.compareAndSet(null, prepared)) {
                try {
                    prepared.rollback();
                } catch (Throwable rollbackFailure) {
                    throw new IllegalStateException(
                            "NATIVE_MOVE_STEP_DUPLICATE_PREPARED_HANDLE_ROLLBACK_FAILED",
                            rollbackFailure);
                }
                throw new IllegalStateException("NATIVE_MOVE_STEP_DUPLICATE_PREPARED_HANDLE");
            }

            PreparedResult result = new PreparedResult(
                    prepared.source(), prepared.target(),
                    prepared.cooldownBefore(), prepared.cooldownAfter());
            resultRef.set(result);
            return result;
        }, (result, failure) -> {
            // This callback is Render-thread-only. The value contains no mutable world references.
            if (failure != null || result == null || resultRef.get() != result) {
                renderDecisionRef.set(new RenderDecision(result, false));
                return;
            }
            boolean accepted = renderValidator.test(result);
            renderDecisionRef.set(new RenderDecision(result, accepted));
        }, (result, failure) -> {
            // The in-flight reservation is still held here. Prepared is dereferenced only by
            // its creating Actor thread, and every path with a handle ends by attempting rollback.
            NativeMoveStepMutation.Prepared prepared = preparedRef.getAndSet(null);
            Throwable finalFailure = failure;
            Outcome outcome;

            if (prepared == null) {
                outcome = Outcome.PREPARATION_FAILED;
                if (finalFailure == null) {
                    finalFailure = new IllegalStateException("NATIVE_MOVE_STEP_PREPARED_HANDLE_MISSING");
                }
                if (containsRollbackFailure(finalFailure)) {
                    actorCompletion.accept(outcome, finalFailure);
                    throw new IllegalStateException(
                            "NATIVE_MOVE_STEP_PREPARATION_ROLLBACK_FAILED", finalFailure);
                }
            } else {
                boolean actorStateReady = false;
                Throwable revalidationFailure = null;
                try {
                    actorStateReady = prepared.isReadyForAuthorityValidation();
                } catch (Throwable invalidState) {
                    revalidationFailure = invalidState;
                }

                try {
                    prepared.rollback();
                } catch (Throwable rollbackFailure) {
                    if (finalFailure == null) finalFailure = rollbackFailure;
                    else finalFailure.addSuppressed(rollbackFailure);
                    outcome = Outcome.ROLLBACK_FAILED;
                    actorCompletion.accept(outcome, finalFailure);
                    throw new IllegalStateException("NATIVE_MOVE_STEP_ROLLBACK_FAILED", finalFailure);
                }

                RenderDecision decision = renderDecisionRef.get();
                boolean resultMatches = result != null
                        && resultRef.get() == result
                        && decision != null
                        && decision.result == result;

                if (finalFailure != null) {
                    outcome = Outcome.ROLLED_BACK_AFTER_HANDOFF_FAILURE;
                } else if (!resultMatches || decision == null) {
                    outcome = Outcome.ROLLED_BACK_AFTER_INVALID_RENDER_RESULT;
                    finalFailure = new IllegalStateException("NATIVE_MOVE_STEP_RENDER_RESULT_MISMATCH");
                } else if (revalidationFailure != null || !actorStateReady) {
                    outcome = Outcome.ROLLED_BACK_AFTER_ACTOR_REVALIDATION_FAILURE;
                    finalFailure = revalidationFailure != null ? revalidationFailure
                            : new IllegalStateException("NATIVE_MOVE_STEP_ACTOR_STATE_STALE_AFTER_RENDER");
                } else if (decision.accepted) {
                    // No authority receipt/commit exists yet; even a positive render verdict rolls back.
                    outcome = Outcome.ROLLED_BACK_AFTER_RENDER_VALIDATION;
                } else {
                    outcome = Outcome.ROLLED_BACK_AFTER_RENDER_REJECTION;
                }
            }

            actorCompletion.accept(outcome, finalFailure);
        });
    }

    /**
     * Executes one prepared Native move and waits asynchronously for its authenticated authority
     * result. The caller must bind authenticatedPlayerId and requestContextValid to the current
     * verified room/session mapping. The request context guard is evaluated only on Actor.
     *
     * A confirmed authority rejection rolls back and leaves the mailbox usable. A timeout,
     * transport failure, stale context after submission, or malformed ACCEPTED commit is
     * ambiguous: the local mutation is rolled back and the mailbox is failed terminally so the
     * caller can force a full resync before another actor turn.
     */
    static boolean submitAuthoritative(
            RemoteHero actor,
            Level level,
            int target,
            String authenticatedPlayerId,
            NativeMoveTransaction.Request request,
            BooleanSupplier requestContextValid,
            AuthorityCommitter authority,
            BiConsumer<? super Outcome, ? super Throwable> actorCompletion) {
        return submitAuthoritativeInternal(actor, level, target, authenticatedPlayerId,
                request, null, requestContextValid, authority, actorCompletion, null);
    }

    /**
     * Submits a request while holding the exact room-wide lease acquired for its authenticated
     * Session. The lease is checked on Actor before preparation and again on Render immediately
     * before authority commit. Its release is handed back to Render only after Actor commit or
     * rollback has completely returned. If the command never starts, invalidation/cancellation
     * runs the same resource-only Render finalizer without entering gameplay callbacks.
     */
    static boolean submitAuthoritative(
            RemoteHero actor,
            Level level,
            int target,
            String authenticatedPlayerId,
            NativeMoveTransaction.Request request,
            LocalRoomAuthority.NativeMutationLease lease,
            BooleanSupplier requestContextValid,
            AuthorityCommitter authority,
            BiConsumer<? super Outcome, ? super Throwable> actorCompletion) {
        return submitAuthoritative(actor, level, target, authenticatedPlayerId, request, lease,
                requestContextValid, authority, actorCompletion, null);
    }

    static boolean submitAuthoritative(
            RemoteHero actor,
            Level level,
            int target,
            String authenticatedPlayerId,
            NativeMoveTransaction.Request request,
            LocalRoomAuthority.NativeMutationLease lease,
            BooleanSupplier requestContextValid,
            AuthorityCommitter authority,
            BiConsumer<? super Outcome, ? super Throwable> actorCompletion,
            BiConsumer<? super Outcome, ? super Throwable> renderFinalizer) {
        if (!leaseMatchesRequest(lease, authenticatedPlayerId, request)
                || actor == null || !lease.isBoundToRemoteHeroOnGameThread(actor)) {
            if (lease != null && !lease.release()) {
                throw new IllegalStateException(
                        "NATIVE_MOVE_ROOM_LEASE_RELEASE_FAILED_ON_INVALID_SUBMISSION");
            }
            return false;
        }
        return submitAuthoritativeInternal(actor, level, target, authenticatedPlayerId,
                request, lease, requestContextValid, authority, actorCompletion, renderFinalizer);
    }

    private static boolean submitAuthoritativeInternal(
            RemoteHero actor,
            Level level,
            int target,
            String authenticatedPlayerId,
            NativeMoveTransaction.Request request,
            LocalRoomAuthority.NativeMutationLease lease,
            BooleanSupplier requestContextValid,
            AuthorityCommitter authority,
            BiConsumer<? super Outcome, ? super Throwable> actorCompletion,
            BiConsumer<? super Outcome, ? super Throwable> renderFinalizer) {
        if (actor == null || level == null || authenticatedPlayerId == null
                || request == null || !request.isValid()
                || !authenticatedPlayerId.equals(request.playerId)
                || target != request.targetPosition
                || requestContextValid == null || authority == null || actorCompletion == null) {
            if (lease != null && !lease.release()) {
                throw new IllegalStateException(
                        "NATIVE_MOVE_ROOM_LEASE_RELEASE_FAILED_ON_INVALID_SUBMISSION");
            }
            return false;
        }

        AtomicReference<NativeMoveStepMutation.Prepared> preparedRef = new AtomicReference<>();
        AtomicReference<PreparedResult> preparedResultRef = new AtomicReference<>();
        AtomicReference<AuthorityResult> authorityResultRef = new AtomicReference<>();
        AtomicBoolean rollbackFailedRef = new AtomicBoolean(false);
        AtomicBoolean actorCommittedRef = new AtomicBoolean(false);
        AtomicReference<Outcome> actorOutcomeRef = new AtomicReference<>(Outcome.PREPARATION_FAILED);
        AtomicReference<Throwable> actorOutcomeFailureRef = new AtomicReference<>();
        BiConsumer<Outcome, Throwable> recordingCompletion = (outcome, completionFailure) -> {
            actorOutcomeRef.set(outcome);
            actorOutcomeFailureRef.set(completionFailure);
            actorCompletion.accept(outcome, completionFailure);
        };

        boolean submitted = Actor.submitNativeActorCommandAsync(actor, () -> {
            if (lease != null && !lease.isOpenForActorContinuation()) {
                throw new CancellationException("NATIVE_MOVE_ROOM_LEASE_REVOKED_BEFORE_PREPARE");
            }
            if (!requestContextValid.getAsBoolean()) {
                throw new CancellationException("NATIVE_MOVE_REQUEST_CONTEXT_STALE_BEFORE_PREPARE");
            }
            if (actor.pos != request.fromPosition) {
                throw new IllegalStateException("NATIVE_MOVE_REQUEST_SOURCE_POSITION_MISMATCH");
            }

            NativeMoveStepPreflight.Rejection rejection =
                    NativeMoveStepPreflight.evaluate(actor, level, target);
            if (rejection != NativeMoveStepPreflight.Rejection.NONE) {
                throw new IllegalStateException("NATIVE_MOVE_STEP_PREFLIGHT_REJECTED:" + rejection.name());
            }

            NativeMoveStepMutation.Prepared prepared =
                    NativeMoveStepMutation.prepare(actor, level, target);
            if (!preparedRef.compareAndSet(null, prepared)) {
                try {
                    prepared.rollback();
                } catch (Throwable rollbackFailure) {
                    rollbackFailedRef.set(true);
                    throw new IllegalStateException(
                            "NATIVE_MOVE_STEP_DUPLICATE_PREPARED_HANDLE_ROLLBACK_FAILED",
                            rollbackFailure);
                }
                throw new IllegalStateException("NATIVE_MOVE_STEP_DUPLICATE_PREPARED_HANDLE");
            }

            PreparedResult result = new PreparedResult(request.requestId, request.playerId,
                    prepared.source(), prepared.target(),
                    prepared.cooldownBefore(), prepared.cooldownAfter());
            preparedResultRef.set(result);
            return result;
        }, (result, operationFailure) -> {
            if (operationFailure != null) return failedStage(operationFailure);
            if (result == null || preparedResultRef.get() != result || !result.matches(request)) {
                return failedStage(new IllegalStateException("NATIVE_MOVE_PREPARED_RESULT_MISMATCH"));
            }
            if (lease != null && (!lease.isCurrentOnGameThread()
                    || !lease.isBoundToRemoteHeroOnGameThread(actor))) {
                return failedStage(new CancellationException(
                        "NATIVE_MOVE_ROOM_LEASE_OR_ACTOR_STALE_BEFORE_AUTHORITY_COMMIT"));
            }
            CompletionStage<AuthorityResult> response = authority.commitMove(request, result);
            if (response == null) {
                return failedStage(new IllegalStateException("NATIVE_MOVE_AUTHORITY_STAGE_REQUIRED"));
            }
            return response.thenAccept(authorityResultRef::set);
        }, (result, handoffFailure) -> {
            NativeMoveStepMutation.Prepared prepared = preparedRef.getAndSet(null);
            Throwable finalFailure = handoffFailure;

            if (prepared == null) {
                if (finalFailure == null) {
                    finalFailure = new IllegalStateException("NATIVE_MOVE_STEP_PREPARED_HANDLE_MISSING");
                }
                if (containsRollbackFailure(finalFailure)) rollbackFailedRef.set(true);
                recordingCompletion.accept(Outcome.PREPARATION_FAILED, finalFailure);
                if (containsRollbackFailure(finalFailure)) {
                    throw new IllegalStateException(
                            "NATIVE_MOVE_STEP_PREPARATION_ROLLBACK_FAILED", finalFailure);
                }
                return;
            }

            boolean actorStateReady = false;
            Throwable revalidationFailure = null;
            try {
                actorStateReady = prepared.isReadyForAuthorityValidation();
            } catch (Throwable invalidState) {
                revalidationFailure = invalidState;
            }

            boolean contextStillValid = false;
            try {
                contextStillValid = requestContextValid.getAsBoolean();
            } catch (Throwable contextFailure) {
                if (revalidationFailure == null) revalidationFailure = contextFailure;
                else revalidationFailure.addSuppressed(contextFailure);
            }

            AuthorityResult authorityResult = authorityResultRef.get();
            PreparedResult preparedResult = preparedResultRef.get();

            if (handoffFailure != null || !contextStillValid
                    || revalidationFailure != null || !actorStateReady
                    || authorityResult == null) {
                try {
                    prepared.rollback();
                } catch (Throwable rollbackFailure) {
                    rollbackFailedRef.set(true);
                    if (finalFailure == null) finalFailure = rollbackFailure;
                    else finalFailure.addSuppressed(rollbackFailure);
                    recordingCompletion.accept(Outcome.ROLLBACK_FAILED, finalFailure);
                    throw new IllegalStateException("NATIVE_MOVE_STEP_ROLLBACK_FAILED", finalFailure);
                }

                if (finalFailure == null) {
                    finalFailure = revalidationFailure != null ? revalidationFailure
                            : new IllegalStateException(contextStillValid
                            ? "NATIVE_MOVE_AUTHORITY_RESULT_MISSING"
                            : "NATIVE_MOVE_REQUEST_CONTEXT_INVALIDATED_AFTER_SUBMISSION");
                }
                recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_AUTHORITY_FAILURE, finalFailure);
                throw new IllegalStateException("NATIVE_MOVE_AUTHORITY_OUTCOME_AMBIGUOUS", finalFailure);
            }

            if (authorityResult.status == AuthorityStatus.REJECTED) {
                try {
                    prepared.rollback();
                } catch (Throwable rollbackFailure) {
                    rollbackFailedRef.set(true);
                    recordingCompletion.accept(Outcome.ROLLBACK_FAILED, rollbackFailure);
                    throw new IllegalStateException("NATIVE_MOVE_STEP_ROLLBACK_FAILED", rollbackFailure);
                }
                recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_AUTHORITY_REJECTION,
                        new IllegalStateException(authorityResult.rejectionCode));
                return;
            }

            boolean commitValid = authorityResult.status == AuthorityStatus.ACCEPTED
                    && authorityResult.commit != null
                    && preparedResult != null
                    && preparedResult.matches(request)
                    && result == preparedResult
                    && authorityResult.commit.isValidFor(request);
            if (!commitValid) {
                try {
                    prepared.rollback();
                } catch (Throwable rollbackFailure) {
                    rollbackFailedRef.set(true);
                    recordingCompletion.accept(Outcome.ROLLBACK_FAILED, rollbackFailure);
                    throw new IllegalStateException("NATIVE_MOVE_STEP_ROLLBACK_FAILED", rollbackFailure);
                }
                finalFailure = new IllegalStateException("NATIVE_MOVE_AUTHORITY_COMMIT_INVALID");
                recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_INVALID_AUTHORITY_COMMIT, finalFailure);
                throw new IllegalStateException("NATIVE_MOVE_AUTHORITY_COMMIT_INVALID", finalFailure);
            }

            try {
                prepared.commit();
                actorCommittedRef.set(true);
            } catch (Throwable commitFailure) {
                try {
                    prepared.rollback();
                } catch (Throwable rollbackFailure) {
                    rollbackFailedRef.set(true);
                    commitFailure.addSuppressed(rollbackFailure);
                    recordingCompletion.accept(Outcome.ROLLBACK_FAILED, commitFailure);
                    throw new IllegalStateException(
                            "NATIVE_MOVE_STEP_COMMIT_AND_ROLLBACK_FAILED", commitFailure);
                }
                recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_INVALID_AUTHORITY_COMMIT, commitFailure);
                throw new IllegalStateException(
                        "NATIVE_MOVE_POST_AUTHORITY_COMMIT_REVALIDATION_FAILED", commitFailure);
            }

            recordingCompletion.accept(Outcome.COMMITTED, null);
        }, lease == null ? null : failure -> {
            Throwable renderCommitFailure = null;
            Outcome finalOutcome = actorOutcomeRef.get();
            Throwable finalOutcomeFailure = failure != null ? failure : actorOutcomeFailureRef.get();
            if (renderFinalizer != null) {
                try { renderFinalizer.accept(finalOutcome, finalOutcomeFailure); }
                catch (Throwable finalizationFailure) {
                    renderCommitFailure = finalizationFailure;
                    if (actorCommittedRef.get()) rollbackFailedRef.set(true);
                }
            }
            if (rollbackFailedRef.get()) {
                if (!lease.quarantineAfterRollbackFailure()) {
                    throw new IllegalStateException(
                            "NATIVE_MOVE_ROOM_LEASE_QUARANTINE_FAILED", failure);
                }
                if (renderCommitFailure != null) {
                    throw new IllegalStateException("NATIVE_MOVE_RENDER_FINALIZATION_FAILED", renderCommitFailure);
                }
                return;
            }
            if (!lease.release()) {
                throw new IllegalStateException("NATIVE_MOVE_ROOM_LEASE_RELEASE_FAILED", failure);
            }
        });

        if (!submitted && lease != null && !lease.release()) {
            throw new IllegalStateException("NATIVE_MOVE_ROOM_LEASE_RELEASE_FAILED_ON_REJECTED_SUBMISSION");
        }
        return submitted;
    }

    /**
     * Host-local counterpart to the guest RemoteHero transaction. Admission runs on Render
     * before this exact Hero Actor is allowed to prepare. The Prepared journal never leaves
     * the Actor thread; the room lease is released/quarantined only by the final Render callback.
     */
    static boolean submitAuthoritativeLocal(
            Hero actor, HeroAction.Move moveAction, Level level, int target, String authenticatedPlayerId,
            AtomicReference<NativeMoveTransaction.Request> requestRef,
            AtomicReference<LocalRoomAuthority.NativeMutationLease> leaseRef,
            AsyncRenderAdmission renderAdmission, BooleanSupplier requestContextValid,
            AuthorityCommitter authority,
            BiConsumer<? super Outcome, ? super Throwable> actorCompletion,
            BiConsumer<? super Outcome, ? super Throwable> renderFinalizer) {
        if (actor == null || actor instanceof RemoteHero || moveAction == null
                || actor != com.shatteredpixel.shatteredpixeldungeon.Dungeon.hero
                || actor.curAction != moveAction || level == null || target < 0
                || authenticatedPlayerId == null || authenticatedPlayerId.trim().isEmpty()
                || requestRef == null || leaseRef == null || renderAdmission == null
                || requestContextValid == null || authority == null || actorCompletion == null
                || renderFinalizer == null) return false;

        AtomicReference<NativeMoveStepMutation.Prepared> preparedRef = new AtomicReference<>();
        AtomicReference<PreparedResult> preparedResultRef = new AtomicReference<>();
        AtomicReference<AuthorityResult> authorityResultRef = new AtomicReference<>();
        AtomicBoolean rollbackFailedRef = new AtomicBoolean(false);
        AtomicBoolean actorCommittedRef = new AtomicBoolean(false);
        AtomicReference<Outcome> actorOutcomeRef = new AtomicReference<>(Outcome.PREPARATION_FAILED);
        AtomicReference<Throwable> actorOutcomeFailureRef = new AtomicReference<>();
        BiConsumer<Outcome, Throwable> recordingCompletion = (outcome, completionFailure) -> {
            actorOutcomeRef.set(outcome);
            actorOutcomeFailureRef.set(completionFailure);
            actorCompletion.accept(outcome, completionFailure);
        };

        boolean submitted = Actor.submitNativeLocalHeroCommandAsyncWithRenderAdmission(
                actor, moveAction, renderAdmission, () -> {
                    NativeMoveTransaction.Request request = requestRef.get();
                    LocalRoomAuthority.NativeMutationLease lease = leaseRef.get();
                    if (!leaseMatchesRequest(lease, authenticatedPlayerId, request)
                            || !lease.isOpenForActorContinuation()) {
                        throw new CancellationException("NATIVE_LOCAL_MOVE_HOST_LEASE_NOT_ADMITTED");
                    }
                    if (!requestContextValid.getAsBoolean()) {
                        throw new CancellationException("NATIVE_LOCAL_MOVE_HOST_CONTEXT_STALE_BEFORE_PREPARE");
                    }
                    if (actor != com.shatteredpixel.shatteredpixeldungeon.Dungeon.hero
                            || actor.curAction != moveAction || actor.pos != request.fromPosition) {
                        throw new IllegalStateException("NATIVE_LOCAL_MOVE_HOST_ACTION_OR_SOURCE_CHANGED");
                    }
                    NativeMoveStepPreflight.Rejection rejection =
                            NativeMoveStepPreflight.evaluate(actor, level, target);
                    if (rejection != NativeMoveStepPreflight.Rejection.NONE) {
                        throw new IllegalStateException("NATIVE_LOCAL_MOVE_HOST_PREFLIGHT_REJECTED:"
                                + rejection.name());
                    }
                    NativeMoveStepMutation.Prepared prepared =
                            NativeMoveStepMutation.prepareLocal(actor, level, target);
                    if (!preparedRef.compareAndSet(null, prepared)) {
                        try {
                            prepared.rollback();
                        } catch (Throwable rollbackFailure) {
                            rollbackFailedRef.set(true);
                            throw new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_DUPLICATE_PREPARED_ROLLBACK_FAILED", rollbackFailure);
                        }
                        throw new IllegalStateException("NATIVE_LOCAL_MOVE_HOST_DUPLICATE_PREPARED_HANDLE");
                    }
                    PreparedResult result = new PreparedResult(request.requestId, request.playerId,
                            prepared.source(), prepared.target(),
                            prepared.cooldownBefore(), prepared.cooldownAfter());
                    preparedResultRef.set(result);
                    return result;
                },
                (result, operationFailure) -> {
                    if (operationFailure != null) return failedStage(operationFailure);
                    NativeMoveTransaction.Request request = requestRef.get();
                    LocalRoomAuthority.NativeMutationLease lease = leaseRef.get();
                    if (result == null || preparedResultRef.get() != result
                            || !leaseMatchesRequest(lease, authenticatedPlayerId, request)
                            || !result.matches(request)) {
                        return failedStage(new IllegalStateException(
                                "NATIVE_LOCAL_MOVE_HOST_PREPARED_RESULT_MISMATCH"));
                    }
                    if (!lease.isCurrentOnGameThread()
                            || !lease.isBoundToLocalHeroOnGameThread(actor)
                            || actor != com.shatteredpixel.shatteredpixeldungeon.Dungeon.hero) {
                        return failedStage(new CancellationException(
                                "NATIVE_LOCAL_MOVE_HOST_LEASE_OR_HERO_STALE_BEFORE_COMMIT"));
                    }
                    CompletionStage<AuthorityResult> response = authority.commitMove(request, result);
                    if (response == null) {
                        return failedStage(new IllegalStateException(
                                "NATIVE_LOCAL_MOVE_HOST_AUTHORITY_STAGE_REQUIRED"));
                    }
                    return response.thenAccept(authorityResultRef::set);
                },
                (result, handoffFailure) -> {
                    NativeMoveStepMutation.Prepared prepared = preparedRef.getAndSet(null);
                    Throwable finalFailure = handoffFailure;
                    NativeMoveTransaction.Request request = requestRef.get();
                    if (prepared == null) {
                        if (finalFailure == null) {
                            finalFailure = new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_PREPARED_HANDLE_MISSING");
                        }
                        if (containsRollbackFailure(finalFailure)) rollbackFailedRef.set(true);
                        recordingCompletion.accept(Outcome.PREPARATION_FAILED, finalFailure);
                        if (containsRollbackFailure(finalFailure)) {
                            throw new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_PREPARATION_ROLLBACK_FAILED", finalFailure);
                        }
                        return;
                    }

                    boolean actorStateReady = false;
                    Throwable revalidationFailure = null;
                    try {
                        actorStateReady = prepared.isReadyForAuthorityValidation();
                    } catch (Throwable invalidState) {
                        revalidationFailure = invalidState;
                    }
                    boolean contextStillValid = false;
                    try {
                        contextStillValid = requestContextValid.getAsBoolean();
                    } catch (Throwable contextFailure) {
                        if (revalidationFailure == null) revalidationFailure = contextFailure;
                        else revalidationFailure.addSuppressed(contextFailure);
                    }
                    AuthorityResult authorityResult = authorityResultRef.get();
                    PreparedResult preparedResult = preparedResultRef.get();
                    if (handoffFailure != null || !contextStillValid || revalidationFailure != null
                            || !actorStateReady || authorityResult == null
                            || request == null || !preparedResultRef.get().matches(request)) {
                        try {
                            prepared.rollback();
                        } catch (Throwable rollbackFailure) {
                            rollbackFailedRef.set(true);
                            if (finalFailure == null) finalFailure = rollbackFailure;
                            else finalFailure.addSuppressed(rollbackFailure);
                            recordingCompletion.accept(Outcome.ROLLBACK_FAILED, finalFailure);
                            throw new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_ROLLBACK_FAILED", finalFailure);
                        }
                        if (finalFailure == null) {
                            finalFailure = revalidationFailure != null ? revalidationFailure
                                    : new IllegalStateException("NATIVE_LOCAL_MOVE_HOST_AUTHORITY_OUTCOME_UNAVAILABLE");
                        }
                        recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_AUTHORITY_FAILURE, finalFailure);
                        throw new IllegalStateException("NATIVE_LOCAL_MOVE_HOST_AUTHORITY_OUTCOME_AMBIGUOUS",
                                finalFailure);
                    }
                    if (authorityResult.status == AuthorityStatus.REJECTED) {
                        try {
                            prepared.rollback();
                        } catch (Throwable rollbackFailure) {
                            rollbackFailedRef.set(true);
                            recordingCompletion.accept(Outcome.ROLLBACK_FAILED, rollbackFailure);
                            throw new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_ROLLBACK_FAILED", rollbackFailure);
                        }
                        recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_AUTHORITY_REJECTION,
                                new IllegalStateException(authorityResult.rejectionCode));
                        return;
                    }
                    boolean commitValid = authorityResult.status == AuthorityStatus.ACCEPTED
                            && authorityResult.commit != null && preparedResult != null
                            && preparedResult.matches(request) && result == preparedResult
                            && authorityResult.commit.isValidFor(request);
                    if (!commitValid) {
                        try {
                            prepared.rollback();
                        } catch (Throwable rollbackFailure) {
                            rollbackFailedRef.set(true);
                            recordingCompletion.accept(Outcome.ROLLBACK_FAILED, rollbackFailure);
                            throw new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_ROLLBACK_FAILED", rollbackFailure);
                        }
                        finalFailure = new IllegalStateException("NATIVE_LOCAL_MOVE_HOST_COMMIT_INVALID");
                        recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_INVALID_AUTHORITY_COMMIT, finalFailure);
                        throw new IllegalStateException("NATIVE_LOCAL_MOVE_HOST_COMMIT_INVALID", finalFailure);
                    }
                    try {
                        prepared.commit();
                        actorCommittedRef.set(true);
                    } catch (Throwable commitFailure) {
                        try {
                            prepared.rollback();
                        } catch (Throwable rollbackFailure) {
                            rollbackFailedRef.set(true);
                            commitFailure.addSuppressed(rollbackFailure);
                            recordingCompletion.accept(Outcome.ROLLBACK_FAILED, commitFailure);
                            throw new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_COMMIT_AND_ROLLBACK_FAILED", commitFailure);
                        }
                        recordingCompletion.accept(Outcome.ROLLED_BACK_AFTER_INVALID_AUTHORITY_COMMIT,
                                commitFailure);
                        throw new IllegalStateException(
                                "NATIVE_LOCAL_MOVE_HOST_POST_COMMIT_REVALIDATION_FAILED", commitFailure);
                    }
                    recordingCompletion.accept(Outcome.COMMITTED, null);
                },
                failure -> {
                    Throwable renderFinalizationFailure = null;
                    Outcome finalOutcome = actorOutcomeRef.get();
                    Throwable finalFailure = failure != null ? failure : actorOutcomeFailureRef.get();
                    try {
                        renderFinalizer.accept(finalOutcome, finalFailure);
                    } catch (Throwable finalizerFailure) {
                        renderFinalizationFailure = finalizerFailure;
                        if (actorCommittedRef.get()) rollbackFailedRef.set(true);
                    }
                    LocalRoomAuthority.NativeMutationLease lease = leaseRef.get();
                    if (lease != null) {
                        if (rollbackFailedRef.get()) {
                            if (!lease.quarantineAfterRollbackFailure()) {
                                throw new IllegalStateException(
                                        "NATIVE_LOCAL_MOVE_HOST_LEASE_QUARANTINE_FAILED", finalFailure);
                            }
                        } else if (!lease.isReleased() && !lease.release()) {
                            throw new IllegalStateException(
                                    "NATIVE_LOCAL_MOVE_HOST_LEASE_RELEASE_FAILED", finalFailure);
                        }
                    }
                    if (renderFinalizationFailure != null) {
                        throw new IllegalStateException(
                                "NATIVE_LOCAL_MOVE_HOST_RENDER_FINALIZATION_FAILED", renderFinalizationFailure);
                    }
                });
        return submitted;
    }

    static boolean leaseMatchesRequest(LocalRoomAuthority.NativeMutationLease lease,
                                               String authenticatedPlayerId,
                                               NativeMoveTransaction.Request request) {
        return lease != null && request != null && request.isValid()
                && authenticatedPlayerId != null
                && authenticatedPlayerId.equals(request.playerId)
                && authenticatedPlayerId.equals(lease.getPlayerId())
                && request.requestId.equals(lease.getRequestId())
                && request.expectedSeed == lease.getSeed()
                && request.expectedSequence == lease.getSequence()
                && request.expectedDepth == lease.getDepth()
                && request.expectedBranch == lease.getBranch()
                && request.expectedPublisherTerm == lease.getPublisherTerm()
                && request.expectedPublisherId != null
                && request.expectedPublisherId.equals(lease.getPublisherPlayerId());
    }

    private static CompletionStage<?> failedStage(Throwable failure) {
        CompletableFuture<Void> failed = new CompletableFuture<>();
        failed.completeExceptionally(failure);
        return failed;
    }
    private static boolean containsRollbackFailure(Throwable failure) {
        if (failure == null) return false;
        if (failure instanceof NativeMoveMutationJournal.RollbackFailureException) return true;
        if (containsRollbackFailure(failure.getCause())) return true;
        for (Throwable suppressed : failure.getSuppressed()) {
            if (containsRollbackFailure(suppressed)) return true;
        }
        return false;
    }

    /** Immutable, actor-free handoff value; safe to pass through the Render dispatcher. */
    static final class PreparedResult {
        private final String requestId;
        private final String playerId;
        private final int source;
        private final int target;
        private final float cooldownBefore;
        private final float cooldownAfter;

        private PreparedResult(int source, int target, float cooldownBefore, float cooldownAfter) {
            this(null, null, source, target, cooldownBefore, cooldownAfter);
        }

        PreparedResult(String requestId, String playerId, int source, int target,
                               float cooldownBefore, float cooldownAfter) {
            this.requestId = requestId;
            this.playerId = playerId;
            this.source = source;
            this.target = target;
            this.cooldownBefore = cooldownBefore;
            this.cooldownAfter = cooldownAfter;
        }

        boolean matches(NativeMoveTransaction.Request request) {
            return request != null && requestId != null && playerId != null
                    && request.requestId.equals(requestId)
                    && request.playerId.equals(playerId)
                    && request.fromPosition == source
                    && request.targetPosition == target
                    && Float.isFinite(cooldownBefore) && Float.isFinite(cooldownAfter)
                    && cooldownAfter > cooldownBefore;
        }

        int source() {
            return source;
        }

        int target() {
            return target;
        }

        float cooldownBefore() {
            return cooldownBefore;
        }

        float cooldownAfter() {
            return cooldownAfter;
        }
    }

    private static final class RenderDecision {
        final PreparedResult result;
        final boolean accepted;

        RenderDecision(PreparedResult result, boolean accepted) {
            this.result = result;
            this.accepted = accepted;
        }
    }
}