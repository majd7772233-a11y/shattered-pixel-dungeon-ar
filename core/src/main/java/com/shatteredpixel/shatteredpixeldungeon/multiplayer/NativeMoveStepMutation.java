package com.shatteredpixel.shatteredpixeldungeon.multiplayer;


import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.sprites.HeroSprite;

/**
 * Stages one actor-thread Native RemoteHero step on an empty, visible floor cell.
 *
 * <p>The caller must invoke {@link #prepare(RemoteHero, Level, int)} inside the exact
 * RemoteHero operation submitted through NativeActorCommandMailbox. The returned Prepared
 * handle and its witness are confined to that same Actor thread. A Render-thread verdict
 * must be returned as an immutable decision; the Actor thread must revalidate and roll back.
 * This class deliberately exposes no commit/accept operation. Neither Prepared nor its
 * witness may be dereferenced on Render.</p>
 *
 * <p>The step deliberately does not start a PosTweener and deliberately has no commit
 * method. The journal remains open until the higher authority layer has a real, correlated
 * PLAYER_MOVED receipt and complete post-world snapshot. Closing or rejecting this prepared
 * mutation always attempts rollback. This class is not yet wired to the room authority port,
 * so it cannot enable network MOVE.</p>
 */
final class NativeMoveStepMutation {

    enum State {
        PREPARED,
        COMMITTED,
        ROLLED_BACK,
        ROLLBACK_FAILED
    }

    private NativeMoveStepMutation() {
    }

    @FunctionalInterface
    private interface StepExecutor {
        float execute(Hero actor, int target);
    }

    static Prepared prepare(RemoteHero actor, Level level, int target) {
        if (actor == null) throw new IllegalArgumentException("NATIVE_MOVE_ACTOR_REQUIRED");
        return prepareInternal(actor, level, target,
                (hero, cell) -> ((RemoteHero) hero).executeNativeNeutralFloorStep(cell),
                "remote-hero-neutral-floor-step");
    }

    /**
     * Stages a local Host Hero step only inside the exact local Hero's Actor scheduler turn.
     * This remains a foundation API; it is not wired to request admission or room finalization.
     */
    static Prepared prepareLocal(Hero actor, Level level, int target) {
        if (actor == null || actor instanceof RemoteHero || actor != Dungeon.hero) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_IDENTITY_REQUIRED");
        }
        if (!Actor.isCurrentActorTurn(actor)) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_WRONG_ACTOR_TURN");
        }
        return prepareInternal(actor, level, target,
                (hero, cell) -> NativeLocalHeroMoveStepAdapter.executeNativeNeutralFloorStep(hero, level, cell),
                "local-hero-neutral-floor-step");
    }

    private static Prepared prepareInternal(Hero actor, Level level, int target,
                                            StepExecutor stepExecutor, String journalEntry) {
        NativeMoveStepStateWitness witness = NativeMoveStepStateWitness.capture(actor, level, target);
        if (!(actor.sprite instanceof HeroSprite)) {
            throw new IllegalStateException("NATIVE_MOVE_HERO_SPRITE_REQUIRED");
        }
        if (!witness.isCurrent()) {
            throw new IllegalStateException("NATIVE_MOVE_STEP_CONTEXT_STALE");
        }

        final int source = actor.pos;
        final float cooldownBefore = actor.cooldown();
        final HeroSprite spriteBefore = (HeroSprite) actor.sprite;
        final boolean spriteVisibleBefore = spriteBefore.visible;
        final float[] cooldownAfter = {Float.NaN};
        final NativeMoveMutationJournal journal = new NativeMoveMutationJournal();

        try {
            journal.apply(journalEntry,
                    () -> {
                        if (!witness.isCurrent()) {
                            throw new IllegalStateException("NATIVE_MOVE_STEP_CONTEXT_STALE");
                        }

                        float cooldownDelta = stepExecutor.execute(actor, target);
                        if (!Float.isFinite(cooldownDelta) || cooldownDelta <= 0f) {
                            throw new IllegalStateException("NATIVE_MOVE_INVALID_ACTION_COST");
                        }

                        float expectedCooldown = cooldownBefore + cooldownDelta;
                        if (!Float.isFinite(expectedCooldown)
                                || Float.floatToIntBits(actor.cooldown())
                                != Float.floatToIntBits(expectedCooldown)) {
                            throw new IllegalStateException("NATIVE_MOVE_ACTION_COST_MISMATCH");
                        }
                        cooldownAfter[0] = expectedCooldown;

                        NativeMoveStepStateWitness.Difference difference =
                                witness.firstDifferenceAfterMove(expectedCooldown);
                        if (difference != NativeMoveStepStateWitness.Difference.NONE) {
                            throw new IllegalStateException("NATIVE_MOVE_UNJOURNALED_SIDE_EFFECT:" + difference);
                        }
                    },
                    () -> {
                        // These are the only actor-owned changes admitted by the post-state witness.
                        actor.pos = source;
                        if (actor instanceof RemoteHero) {
                            ((RemoteHero) actor).restoreNativeMoveCooldown(cooldownBefore);
                        } else {
                            actor.restoreNativeActorCooldown(cooldownBefore);
                        }
                        if (actor.sprite != spriteBefore) {
                            throw new IllegalStateException("NATIVE_MOVE_SPRITE_REFERENCE_CHANGED");
                        }
                        spriteBefore.visible = spriteVisibleBefore;
                        actor.speed();

                        NativeMoveStepStateWitness.Difference restored = witness.firstDifference();
                        if (restored != NativeMoveStepStateWitness.Difference.NONE) {
                            throw new IllegalStateException("NATIVE_MOVE_ROLLBACK_BASELINE_MISMATCH:" + restored);
                        }
                    });

            return new Prepared(actor, source, target, cooldownBefore, cooldownAfter[0],
                    witness, journal);
        } catch (Throwable failure) {
            if (journal.getState() == NativeMoveMutationJournal.State.OPEN) {
                try {
                    journal.rollback();
                } catch (Throwable rollbackFailure) {
                    failure.addSuppressed(rollbackFailure);
                }
            }
            throw new IllegalStateException("NATIVE_MOVE_STEP_PREPARE_FAILED", failure);
        }
    }
    static final class Prepared implements AutoCloseable {
        private final Thread ownerThread;
        private final Hero actor;
        private final int source;
        private final int target;
        private final float cooldownBefore;
        private final float cooldownAfter;
        private final NativeMoveStepStateWitness witness;
        private final NativeMoveMutationJournal journal;

        private State state = State.PREPARED;

        private Prepared(Hero actor, int source, int target, float cooldownBefore,
                         float cooldownAfter, NativeMoveStepStateWitness witness,
                         NativeMoveMutationJournal journal) {
            ownerThread = Thread.currentThread();
            this.actor = actor;
            this.source = source;
            this.target = target;
            this.cooldownBefore = cooldownBefore;
            this.cooldownAfter = cooldownAfter;
            this.witness = witness;
            this.journal = journal;
        }

        /** Must run on the owning Actor thread after any external authority verdict returns. */
        boolean isReadyForAuthorityValidation() {
            checkOwner();
            return state == State.PREPARED
                    && Float.floatToIntBits(actor.cooldown()) == Float.floatToIntBits(cooldownAfter)
                    && witness.firstDifferenceAfterMove(cooldownAfter)
                    == NativeMoveStepStateWitness.Difference.NONE;
        }

        /** Finalizes the undo journal only after the correlated authority commit is validated. */
        void commit() {
            checkOwner();
            if (state != State.PREPARED) {
                throw new IllegalStateException("NATIVE_MOVE_PREPARED_NOT_COMMITTABLE:" + state);
            }
            if (!isReadyForAuthorityValidation()) {
                throw new IllegalStateException("NATIVE_MOVE_PREPARED_STATE_CHANGED_BEFORE_COMMIT");
            }
            journal.commit();
            state = State.COMMITTED;
        }

        void rollback() {
            checkOwner();
            if (state == State.COMMITTED) {
                throw new IllegalStateException("NATIVE_MOVE_ALREADY_COMMITTED");
            }
            if (state == State.ROLLED_BACK) return;
            if (state == State.ROLLBACK_FAILED) {
                throw new IllegalStateException("NATIVE_MOVE_ROLLBACK_ALREADY_FAILED");
            }
            try {
                journal.rollback();
                state = State.ROLLED_BACK;
            } catch (RuntimeException failure) {
                state = State.ROLLBACK_FAILED;
                throw failure;
            }
        }

        State state() {
            checkOwner();
            return state;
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

        @Override
        public void close() {
            checkOwner();
            if (state == State.PREPARED) rollback();
            else if (state == State.ROLLBACK_FAILED) {
                throw new IllegalStateException("NATIVE_MOVE_ROLLBACK_ALREADY_FAILED");
            }
        }

        private void checkOwner() {
            if (Thread.currentThread() != ownerThread) {
                throw new IllegalStateException("NATIVE_MOVE_STEP_MUTATION_WRONG_THREAD");
            }
        }
    }
}
