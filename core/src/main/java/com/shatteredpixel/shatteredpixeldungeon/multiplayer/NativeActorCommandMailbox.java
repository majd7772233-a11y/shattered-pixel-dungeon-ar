package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.watabou.noosa.Game;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/**
 * Serializes Native commands at their exact owner Actor scheduler turn. RemoteHero keeps
 * the existing guest path; a separate local-Hero entry point is restricted to Dungeon.hero
 * and its current HeroAction.Move.
 *
 * <p>Submission is thread-safe and wakes the Actor thread. A command is only removed when
 * Actor.process selects its exact target Actor. The guest entry points remain RemoteHero-only;
 * the distinct local-Hero entry point is restricted to Dungeon.hero and its current Move action.
 * Results are dispatched to Render and the owner Actor turn remains reserved through its
 * continuation and any required Render finalizer.</p>
 *
 * <p>This class does not implement movement, spend actor time, or commit room state. The
 * submitted operation owns its Native mutations and must return a result suitable for
 * render-thread validation.</p>
 */
public final class NativeActorCommandMailbox {

    public static final int DEFAULT_MAX_OUTSTANDING = 32;

    /**
     * Starts a render-thread operation that may finish asynchronously (for example, after an
     * authority/network reply). The returned stage must complete on every success, rejection,
     * timeout and cancellation path. Completion is always handed back through the render
     * dispatcher before the owner Actor continuation is released.
     */
    @FunctionalInterface
    public interface AsyncRenderCompletion<T> {
        CompletionStage<?> accept(T result, Throwable failure);
    }

    @FunctionalInterface
    public interface AsyncRenderAdmission {
        CompletionStage<?> admit();
    }

    /**
     * Runs on the Render dispatcher after the owner Actor continuation has completed.
     * The Actor scheduler remains blocked until this callback returns. A failure is terminal.
     */
    @FunctionalInterface
    public interface RenderFinalizer {
        void finish(Throwable actorContinuationFailure);
    }

    private final Thread actorThread;
    private final Executor renderThreadDispatcher;
    private final int maxOutstanding;
    private final BooleanSupplier contextValid;

    private final Map<Actor, Command<?>> pending = new IdentityHashMap<>();
    private final Map<Actor, Command<?>> inFlight = new IdentityHashMap<>();
    private boolean closed;
    private boolean contextInvalidated;
    private Throwable terminalFailure;
    private final Object completionLock = new Object();

    public NativeActorCommandMailbox(Thread actorThread, Executor renderThreadDispatcher) {
        this(actorThread, renderThreadDispatcher, DEFAULT_MAX_OUTSTANDING, () -> true);
    }

    public NativeActorCommandMailbox(Thread actorThread, Executor renderThreadDispatcher,
                                     int maxOutstanding) {
        this(actorThread, renderThreadDispatcher, maxOutstanding, () -> true);
    }

    public NativeActorCommandMailbox(Thread actorThread, Executor renderThreadDispatcher,
                                     BooleanSupplier contextValid) {
        this(actorThread, renderThreadDispatcher, DEFAULT_MAX_OUTSTANDING, contextValid);
    }

    public NativeActorCommandMailbox(Thread actorThread, Executor renderThreadDispatcher,
                                     int maxOutstanding, BooleanSupplier contextValid) {
        if (actorThread == null || renderThreadDispatcher == null || maxOutstanding < 1
                || contextValid == null) {
            throw new IllegalArgumentException("INVALID_ACTOR_COMMAND_MAILBOX_CONFIGURATION");
        }
        this.actorThread = actorThread;
        this.renderThreadDispatcher = renderThreadDispatcher;
        this.maxOutstanding = maxOutstanding;
        this.contextValid = contextValid;
    }

    /**
     * Queue one command for a RemoteHero. At most one command per hero may be pending or
     * awaiting its render-thread completion callback.
     *
     * @return false when the actor thread is unavailable, the mailbox is closed/full, or
     *         the hero already has a pending/in-flight command
     */
    public <T> boolean submit(RemoteHero actor, Callable<T> operation,
                              BiConsumer<? super T, ? super Throwable> completion) {
        return submit(actor, operation, completion, null);
    }

    /**
     * Queue one command with a two-stage result handoff.
     *
     * <p>The render completion validates/prepares the result on the render thread. When an
     * Actor-thread continuation is supplied, the in-flight reservation remains held after
     * that callback returns. awaitRenderCompletion() then executes the continuation on the
     * owner Actor thread before releasing the reservation or admitting another actor turn.</p>
     */
    public <T> boolean submit(RemoteHero actor, Callable<T> operation,
                              BiConsumer<? super T, ? super Throwable> completion,
                              BiConsumer<? super T, ? super Throwable> actorContinuation) {
        if (actor == null || operation == null || completion == null) return false;
        return enqueue(actor, new Command<>(actor, operation, completion, null, actorContinuation, null, null, null));
    }

    /**
     * Queue an Actor operation whose Render phase remains pending until an asynchronous result
     * arrives. The per-RemoteHero reservation is retained for the full lifetime of the returned
     * CompletionStage and until the Actor continuation has run.
     */
    public <T> boolean submitAsync(RemoteHero actor, Callable<T> operation,
                                   AsyncRenderCompletion<? super T> completion,
                                   BiConsumer<? super T, ? super Throwable> actorContinuation) {
        return submitAsync(actor, operation, completion, actorContinuation, null);
    }

    /**
     * Async Actor command with a Render-thread finalizer. The finalizer is dispatched only after
     * Actor commit/rollback has returned, and the Actor scheduler stays blocked until it returns.
     * This is intended for releasing game-thread-owned reservations after Actor mutation unwinds.
     */
    public <T> boolean submitAsync(RemoteHero actor, Callable<T> operation,
                                   AsyncRenderCompletion<? super T> completion,
                                   BiConsumer<? super T, ? super Throwable> actorContinuation,
                                   RenderFinalizer renderFinalizer) {
        if (actor == null || operation == null || completion == null || actorContinuation == null) {
            return false;
        }
        return enqueue(actor, new Command<>(actor, operation, null, completion,
                actorContinuation, renderFinalizer, null, null));
    }

    /**
     * Queues the host's local Hero MOVE handoff. Only the exact live Dungeon.hero and
     * its current Move action may enter. A Render finalizer is mandatory so a handoff
     * invalidated before Actor execution can release its render-owned reservation.
     */
    public <T> boolean submitLocalHeroAsync(Hero actor, HeroAction.Move moveAction,
                                            Callable<T> operation,
                                            AsyncRenderCompletion<? super T> renderCompletion,
                                            BiConsumer<? super T, ? super Throwable> actorContinuation,
                                            RenderFinalizer renderFinalizer) {
        if (!isExactLocalHeroMove(actor, moveAction) || operation == null
                || renderCompletion == null || actorContinuation == null || renderFinalizer == null) {
            return false;
        }
        return enqueue(actor, new Command<>(actor, operation, null, renderCompletion,
                actorContinuation, renderFinalizer, moveAction, null));
    }

    public <T> boolean submitLocalHeroAsyncWithRenderAdmission(
            Hero actor, HeroAction.Move moveAction, AsyncRenderAdmission renderAdmission,
            Callable<T> operation, AsyncRenderCompletion<? super T> renderCompletion,
            BiConsumer<? super T, ? super Throwable> actorContinuation,
            RenderFinalizer renderFinalizer) {
        if (!isExactLocalHeroMove(actor, moveAction) || renderAdmission == null
                || operation == null || renderCompletion == null
                || actorContinuation == null || renderFinalizer == null) return false;
        return enqueue(actor, new Command<>(actor, operation, null, renderCompletion,
                actorContinuation, renderFinalizer, moveAction, renderAdmission));
    }

    private static boolean isExactLocalHeroMove(Actor actor, HeroAction.Move moveAction) {
        return actor instanceof Hero && !(actor instanceof RemoteHero)
                && actor == Dungeon.hero && ((Hero) actor).isAlive()
                && moveAction != null && ((Hero) actor).curAction == moveAction;
    }

    private boolean enqueue(Actor actor, Command<?> command) {
        if (!isContextValid()) {
            invalidateContext();
            return false;
        }

        // Actor.process waits on this same monitor. Enqueue + notify under the monitor
        // prevents a command wakeup from being lost immediately before wait().
        synchronized (actorThread) {
            if (closed || !actorThread.isAlive()) return false;
            synchronized (this) {
                if (closed || pending.size() + inFlight.size() >= maxOutstanding
                        || pending.containsKey(actor) || inFlight.containsKey(actor)) {
                    return false;
                }
                pending.put(actor, command);
            }
            actorThread.notifyAll();
            return true;
        }
    }

    /**
     * Consumes a command only on the owner Actor thread and for the exact Actor selected
     * by the SPD scheduler. A local-Hero Move whose action identity changed is converted to
     * a cancellation handoff; its continuation/finalizer still complete before the scheduler
     * may select another actor.
     *
     * @return true when a command was consumed and handed to its Actor/Render completion path
     */
    public boolean runForActor(Actor actor) {
        if (Thread.currentThread() != actorThread) {
            throw new IllegalStateException("NATIVE_ACTOR_COMMAND_WRONG_THREAD");
        }
        if (actor == null) return false;

        Command<?> command;
        boolean cancelledLocalHeroAction = false;
        // Linearize command admission against scene/session invalidation. If invalidation
        // wins this lock, no stale operation can start; if admission wins, the command is
        // already in-flight and may finish while its stale render callback is suppressed.
        synchronized (completionLock) {
            checkHealthy();
            synchronized (actorThread) {
                synchronized (this) {
                    if (terminalFailure != null) {
                        throw new IllegalStateException(
                                "NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", terminalFailure);
                    }
                    if (contextInvalidated) {
                        throw new IllegalStateException("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
                    }
                    if (closed) {
                        throw new IllegalStateException("NATIVE_ACTOR_COMMAND_MAILBOX_CLOSED");
                    }
                    command = pending.remove(actor);
                    if (command != null) {
                        inFlight.put(actor, command);
                        if (command.localHeroMoveAction != null
                                && !isExactLocalHeroMove(actor, command.localHeroMoveAction)) {
                            // Do not run Native work for an action that changed after submission.
                            // Keep the same Actor reservation until its cancellation continuation
                            // and mandatory Render resource finalizer have both completed.
                            command.actorContinuationFailure = new CancellationException(
                                    "NATIVE_LOCAL_HERO_MOVE_ACTION_CHANGED");
                            command.renderCompletionFinished = true;
                            cancelledLocalHeroAction = true;
                        }
                    }
                }
            }
        }
        if (command == null) return false;

        if (!cancelledLocalHeroAction) {
            if (command.renderAdmission == null) execute(command);
            else executeRenderAdmission(command);
        }
        return true;
    }

    /**
     * Waits for the render-thread completion callback to return. If the command supplied an
     * actor-thread continuation, this method runs it on the owner Actor thread before releasing
     * the in-flight reservation. Call this only after runForActor(actor) consumes the command.
     *
     * <p>The Actor thread waits on the same monitor that GameScene periodically notifies.
     * Every wake-up rechecks the actor-specific in-flight condition, so periodic or spurious
     * notifications cannot resume the scheduler while the callback is still running.</p>
     *
     * @throws IllegalStateException when called outside the owner Actor thread or before a
     *         pending command has been consumed
     * @throws InterruptedException when the owner Actor thread is interrupted while waiting
     */
    public void awaitRenderCompletion(Actor actor) throws InterruptedException {
        if (Thread.currentThread() != actorThread) {
            throw new IllegalStateException("NATIVE_ACTOR_COMMAND_WRONG_THREAD");
        }
        if (actor == null) {
            throw new IllegalArgumentException("NATIVE_ACTOR_COMMAND_MISSING_ACTOR");
        }

        awaitRenderAdmissionAndExecute(actor);

        Command<?> continuationCommand = null;
        synchronized (actorThread) {
            while (true) {
                synchronized (this) {
                    Command<?> command = inFlight.get(actor);
                    if (command != null && command.actorContinuation != null
                            && command.renderCompletionFinished && !command.actorContinuationRunning) {
                        command.actorContinuationRunning = true;
                        continuationCommand = command;
                        break;
                    }
                    if (terminalFailure != null) {
                        if (command != null && command.actorContinuation == null) {
                            inFlight.remove(actor);
                        }
                        throw new IllegalStateException(
                                "NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", terminalFailure);
                    }
                    if (contextInvalidated) {
                        if (command != null && command.actorContinuation == null) {
                            inFlight.remove(actor);
                        }
                        throw new IllegalStateException("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
                    }
                    if (pending.containsKey(actor)) {
                        throw new IllegalStateException("NATIVE_ACTOR_COMMAND_NOT_STARTED");
                    }
                    if (command == null) return;
                }
                actorThread.wait();
            }
        }
        runActorContinuation(continuationCommand);
    }

    private void awaitRenderAdmissionAndExecute(Actor actor) throws InterruptedException {
        Command<?> command;
        synchronized (actorThread) {
            while (true) {
                synchronized (this) {
                    command = inFlight.get(actor);
                    if (command == null || command.renderAdmission == null
                            || command.renderAdmissionFinished || command.renderCompletionFinished) break;
                }
                actorThread.wait();
            }
        }
        if (command == null || command.renderAdmission == null) return;

        Throwable admissionFailure;
        synchronized (actorThread) {
            synchronized (this) {
                if (inFlight.get(actor) != command || command.renderCompletionFinished
                        || command.renderAdmissionOperationStarted) return;
                command.renderAdmissionOperationStarted = true;
                admissionFailure = command.renderAdmissionFailure;
                if (admissionFailure != null) {
                    if (command.actorContinuationFailure == null) {
                        command.actorContinuationFailure = admissionFailure;
                    }
                    command.renderCompletionFinished = true;
                }
            }
        }
        if (admissionFailure == null) executeUnchecked(command);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void executeUnchecked(Command<?> command) {
        execute((Command) command);
    }

    private void executeRenderAdmission(Command<?> command) {
        try {
            renderThreadDispatcher.execute(() -> {
                synchronized (completionLock) {
                    if (isContextInvalidated()) return;
                    if (!isContextValid()) {
                        invalidateContext();
                        return;
                    }
                    Throwable terminal = getTerminalFailure();
                    if (terminal != null) {
                        markRenderAdmissionReady(command, terminal);
                        return;
                    }
                    CompletionStage<?> stage;
                    try {
                        stage = command.renderAdmission.admit();
                        if (stage == null) {
                            throw new IllegalStateException("NATIVE_ACTOR_RENDER_ADMISSION_STAGE_REQUIRED");
                        }
                    } catch (Throwable admissionFailure) {
                        markRenderAdmissionReady(command, admissionFailure);
                        return;
                    }
                    try {
                        stage.whenComplete((ignored, failure) ->
                                dispatchRenderAdmissionCompletion(command, unwrapCompletionFailure(failure)));
                    } catch (Throwable registrationFailure) {
                        markRenderAdmissionReady(command, registrationFailure);
                    }
                }
            });
        } catch (Throwable dispatchFailure) {
            failTerminal(command, dispatchFailure);
        }
    }

    private void dispatchRenderAdmissionCompletion(Command<?> command, Throwable failure) {
        try {
            renderThreadDispatcher.execute(() -> {
                synchronized (completionLock) {
                    if (isContextInvalidated()) return;
                    if (!isContextValid()) {
                        invalidateContext();
                        return;
                    }
                    Throwable terminal = getTerminalFailure();
                    markRenderAdmissionReady(command, terminal != null ? terminal : failure);
                }
            });
        } catch (Throwable dispatchFailure) {
            failTerminal(command, dispatchFailure);
        }
    }

    private void markRenderAdmissionReady(Command<?> command, Throwable failure) {
        synchronized (actorThread) {
            synchronized (this) {
                if (inFlight.get(command.actor) != command) return;
                if (failure != null && command.renderAdmissionFailure == null) {
                    command.renderAdmissionFailure = failure;
                }
                command.renderAdmissionFinished = true;
            }
            actorThread.notifyAll();
        }
    }

    /**
     * Finalizes the command on its owner Actor thread. Any render/dispatch/context failure is
     * delivered to the continuation so an Actor-thread-owned rollback journal can be restored.
     */
    private void runActorContinuation(Command<?> command) {
        synchronized (completionLock) {
            Throwable handoffFailure;
            synchronized (actorThread) {
                synchronized (this) {
                    handoffFailure = command.actorContinuationFailure;
                }
            }

            if (isContextInvalidated()) {
                if (handoffFailure == null) {
                    handoffFailure = new CancellationException(
                            "NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
                }
            } else if (!isContextValid()) {
                invalidateContext();
                if (handoffFailure == null) {
                    handoffFailure = new CancellationException(
                            "NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
                }
            }

            Throwable terminal = getTerminalFailure();
            if (terminal != null) handoffFailure = terminal;

            Throwable continuationFailure = null;
            try {
                command.completeActorContinuation(handoffFailure);
            } catch (Throwable failure) {
                continuationFailure = failure;
            }

            if (command.renderFinalizer != null) {
                Throwable finalizerFailure = runRenderFinalizer(command, continuationFailure);
                if (finalizerFailure != null) {
                    if (continuationFailure == null) continuationFailure = finalizerFailure;
                    else continuationFailure.addSuppressed(finalizerFailure);
                }
            }

            if (continuationFailure != null) {
                failTerminal(command, continuationFailure);
                throw new IllegalStateException(
                        "NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", continuationFailure);
            }

            releaseInFlight(command);

            terminal = getTerminalFailure();
            if (terminal != null) {
                throw new IllegalStateException("NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", terminal);
            }
            if (isContextInvalidated()) {
                throw new IllegalStateException("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
            }
        }
    }

    /**
     * Dispatches the post-Actor finalizer and keeps the owner Actor thread parked until the
     * Render dispatcher confirms completion. No Actor/Level/Sprite references are passed here.
     */
    private Throwable runRenderFinalizer(Command<?> command, Throwable actorContinuationFailure) {
        try {
            renderThreadDispatcher.execute(() -> {
                Throwable failure = null;
                try {
                    command.renderFinalizer.finish(actorContinuationFailure);
                } catch (Throwable finalizerFailure) {
                    failure = finalizerFailure;
                }
                synchronized (actorThread) {
                    synchronized (this) {
                        command.renderFinalizerFailure = failure;
                        command.renderFinalizerFinished = true;
                    }
                    actorThread.notifyAll();
                }
            });
        } catch (Throwable dispatchFailure) {
            return dispatchFailure;
        }

        synchronized (actorThread) {
            while (!command.renderFinalizerFinished) {
                try {
                    actorThread.wait();
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return interrupted;
                }
            }
            synchronized (this) {
                return command.renderFinalizerFailure;
            }
        }
    }

    /**
     * Consumes a pending local-Hero command if its actor is no longer Dungeon.hero, is dead,
     * or no longer owns the exact submitted Move action. Actor.process calls this before
     * selecting another actor so stale host reservations are finalized before world time advances.
     * The returned actor must immediately pass through awaitRenderCompletion().
     */
    public Actor consumeStaleLocalHeroCommand() {
        if (Thread.currentThread() != actorThread) {
            throw new IllegalStateException("NATIVE_ACTOR_COMMAND_WRONG_THREAD");
        }
        checkHealthy();

        synchronized (completionLock) {
            synchronized (actorThread) {
                synchronized (this) {
                    if (terminalFailure != null) {
                        throw new IllegalStateException(
                                "NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", terminalFailure);
                    }
                    if (contextInvalidated) {
                        throw new IllegalStateException("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
                    }
                    if (closed) {
                        throw new IllegalStateException("NATIVE_ACTOR_COMMAND_MAILBOX_CLOSED");
                    }
                    Actor staleActor = null;
                    Command<?> staleCommand = null;
                    for (Map.Entry<Actor, Command<?>> entry : pending.entrySet()) {
                        Command<?> candidate = entry.getValue();
                        if (candidate.localHeroMoveAction != null
                                && !isExactLocalHeroMove(entry.getKey(), candidate.localHeroMoveAction)) {
                            staleActor = entry.getKey();
                            staleCommand = candidate;
                            break;
                        }
                    }
                    if (staleCommand == null) return null;

                    pending.remove(staleActor);
                    inFlight.put(staleActor, staleCommand);
                    staleCommand.actorContinuationFailure = new CancellationException(
                            "NATIVE_LOCAL_HERO_MOVE_ACTION_CHANGED");
                    staleCommand.renderCompletionFinished = true;
                    return staleActor;
                }
            }
        }
    }
    /** Must be checked while Actor.process holds the actorThread monitor before waiting. */
    public boolean hasPendingForActor(Actor actor) {
        synchronized (actorThread) {
            synchronized (this) {
                return !closed && pending.containsKey(actor);
            }
        }
    }

    public int pendingCount() {
        synchronized (actorThread) {
            synchronized (this) {
                return pending.size();
            }
        }
    }

    public int inFlightCount() {
        synchronized (actorThread) {
            synchronized (this) {
                return inFlight.size();
            }
        }
    }

    public boolean isClosed() {
        synchronized (actorThread) {
            synchronized (this) {
                return closed;
            }
        }
    }

    /**
     * Must be called by the owner Actor thread before selecting another actor.
     * Terminal infrastructure failures take precedence over ordinary lifecycle invalidation.
     */
    public void checkHealthy() {
        if (Thread.currentThread() != actorThread) {
            throw new IllegalStateException("NATIVE_ACTOR_COMMAND_WRONG_THREAD");
        }
        if (!isContextValid()) invalidateContext();
        synchronized (actorThread) {
            synchronized (this) {
                if (terminalFailure != null) {
                    throw new IllegalStateException(
                            "NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", terminalFailure);
                }
                if (contextInvalidated) {
                    throw new IllegalStateException("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
                }
                if (closed) {
                    throw new IllegalStateException("NATIVE_ACTOR_COMMAND_MAILBOX_CLOSED");
                }
            }
        }
    }

    /**
     * Rejects future submissions and returns every not-yet-started command as cancelled on
     * the render dispatcher. A command already running is allowed to finish and hand off
     * its result; callers must still guard scene/session identity in that completion.
     */
    public void close() {
        List<Command<?>> cancelled;
        synchronized (actorThread) {
            synchronized (this) {
                if (closed) return;
                closed = true;
                cancelled = new ArrayList<>(pending.values());
                pending.clear();
            }
            actorThread.notifyAll();
        }

        CancellationException cancellation =
                new CancellationException("NATIVE_ACTOR_COMMAND_MAILBOX_CLOSED");
        for (Command<?> command : cancelled) {
            dispatchCancellation(command, cancellation);
        }
    }

    private <T> void execute(Command<T> command) {
        T result = null;
        Throwable failure = null;
        synchronized (completionLock) {
            if (isContextInvalidated()) {
                if (command.actorContinuation == null) releaseInFlight(command);
                return;
            }
            if (!isContextValid()) {
                invalidateContext();
                return;
            }
            Throwable terminalBeforeOperation = getTerminalFailure();
            if (terminalBeforeOperation != null) {
                if (command.actorContinuation == null) releaseInFlight(command);
                else markActorContinuationReady(command, terminalBeforeOperation);
                return;
            }
            try {
                result = command.operation.call();
            } catch (Throwable commandFailure) {
                failure = commandFailure;
            }
            command.result = result;
            command.operationFailure = failure;
        }

        final T completedResult = result;
        final Throwable completedFailure = failure;
        try {
            renderThreadDispatcher.execute(() -> {
                synchronized (completionLock) {
                    if (isContextInvalidated()) return;
                    if (!isContextValid()) {
                        invalidateContext();
                        return;
                    }
                    Throwable terminal = getTerminalFailure();
                    if (terminal != null) {
                        if (command.actorContinuation == null) releaseInFlight(command);
                        else markActorContinuationReady(command, terminal);
                        return;
                    }
                    if (command.asyncCompletion != null) {
                        CompletionStage<?> stage;
                        try {
                            stage = command.asyncCompletion.accept(completedResult, completedFailure);
                            if (stage == null) {
                                throw new IllegalStateException("NATIVE_ACTOR_ASYNC_COMPLETION_STAGE_REQUIRED");
                            }
                        } catch (Throwable callbackFailure) {
                            markActorContinuationReady(command, callbackFailure);
                            return;
                        }
                        try {
                            stage.whenComplete((ignored, asyncFailure) ->
                                    dispatchAsyncCompletion(command, unwrapCompletionFailure(asyncFailure)));
                        } catch (Throwable registrationFailure) {
                            markActorContinuationReady(command, registrationFailure);
                        }
                        return;
                    }

                    try {
                        command.completion.accept(completedResult, completedFailure);
                    } catch (Throwable callbackFailure) {
                        failTerminal(command, callbackFailure);
                        return;
                    }
                    if (command.actorContinuation == null) releaseInFlight(command);
                    else markActorContinuationReady(command, null);
                }
            });
        } catch (Throwable dispatchFailure) {
            failTerminal(command, dispatchFailure);
        }
    }

    private static Throwable unwrapCompletionFailure(Throwable failure) {
        while (failure instanceof CompletionException && failure.getCause() != null) {
            failure = failure.getCause();
        }
        return failure;
    }

    private void dispatchAsyncCompletion(Command<?> command, Throwable failure) {
        try {
            renderThreadDispatcher.execute(() -> {
                synchronized (completionLock) {
                    if (isContextInvalidated()) return;
                    if (!isContextValid()) {
                        invalidateContext();
                        return;
                    }
                    Throwable terminal = getTerminalFailure();
                    if (terminal != null) {
                        markActorContinuationReady(command, terminal);
                        return;
                    }
                    markActorContinuationReady(command, failure);
                }
            });
        } catch (Throwable dispatchFailure) {
            failTerminal(command, dispatchFailure);
        }
    }

    private void markActorContinuationReady(Command<?> command, Throwable failure) {
        synchronized (actorThread) {
            synchronized (this) {
                if (inFlight.get(command.actor) != command) return;
                if (failure != null && command.actorContinuationFailure == null) {
                    command.actorContinuationFailure = failure;
                }
                command.renderCompletionFinished = true;
            }
            actorThread.notifyAll();
        }
    }

    private void dispatchPendingFinalizer(Command<?> command, Throwable cancellation) {
        if (command.renderFinalizer == null) return;
        try {
            renderThreadDispatcher.execute(() -> {
                try {
                    command.completePendingFinalizer(cancellation);
                } catch (Throwable cleanupFailure) {
                    failTerminal(null, cleanupFailure);
                }
            });
        } catch (Throwable dispatchFailure) {
            failTerminal(null, dispatchFailure);
        }
    }

    private void dispatchCancellation(Command<?> command, Throwable cancellation) {
        try {
            renderThreadDispatcher.execute(() -> {
                synchronized (completionLock) {
                    if (isContextInvalidated() || !isContextValid()) {
                        invalidateContext();
                        try {
                            command.completePendingFinalizer(cancellation);
                        } catch (Throwable cleanupFailure) {
                            failTerminal(null, cleanupFailure);
                        }
                        return;
                    }
                    try {
                        command.completeCancellation(cancellation);
                    } catch (Throwable callbackFailure) {
                        failTerminal(null, callbackFailure);
                    }
                }
            });
        } catch (Throwable dispatchFailure) {
            failTerminal(null, dispatchFailure);
        }
    }

    private boolean isContextValid() {
        try {
            return contextValid.getAsBoolean();
        } catch (Throwable contextFailure) {
            failTerminal(null, contextFailure);
            return false;
        }
    }

    private boolean isContextInvalidated() {
        synchronized (actorThread) {
            synchronized (this) {
                return contextInvalidated;
            }
        }
    }

    private boolean hasTerminalFailure() {
        return getTerminalFailure() != null;
    }

    private Throwable getTerminalFailure() {
        synchronized (actorThread) {
            synchronized (this) {
                return terminalFailure;
            }
        }
    }

    /**
     * Invalidates this mailbox when its owning scene or session is no longer current.
     *
     * <p>This is deliberately different from close(): no cancellation callback is delivered
     * into an invalid context. The operation is serialized with render callbacks, pending and
     * in-flight reservations are cleared, and owner-thread waiters are notified. Callers should
     * invalidate at the start of scene teardown, before waiting for the Actor thread.</p>
     */
    public void invalidateContext() {
        List<Command<?>> cancelledPending;
        CancellationException cancellation =
                new CancellationException("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
        synchronized (completionLock) {
            synchronized (actorThread) {
                synchronized (this) {
                    closed = true;
                    contextInvalidated = true;
                    cancelledPending = new ArrayList<>(pending.values());
                    pending.clear();
                    List<Actor> releaseWithoutContinuation = new ArrayList<>();
                    for (Map.Entry<Actor, Command<?>> entry : inFlight.entrySet()) {
                        Command<?> command = entry.getValue();
                        if (command.actorContinuation == null) {
                            releaseWithoutContinuation.add(entry.getKey());
                        } else {
                            if (command.actorContinuationFailure == null) {
                                command.actorContinuationFailure = cancellation;
                            }
                            command.renderAdmissionFinished = true;
                            command.renderCompletionFinished = true;
                        }
                    }
                    for (Actor actor : releaseWithoutContinuation) inFlight.remove(actor);
                }
                actorThread.notifyAll();
            }
        }

        // Pending Actor commands never started their operation, so only their explicitly
        // registered resource-release finalizer may run in the invalidated context.
        for (Command<?> command : cancelledPending) {
            dispatchPendingFinalizer(command, cancellation);
        }
    }

    /**
     * Permanently closes the mailbox after a completion path becomes unreliable.
     * The first failure is retained for awaitRenderCompletion; the affected actor
     * reservation is removed only together with this terminal failure transition.
     */
    private void failTerminal(Command<?> failedCommand, Throwable failure) {
        List<Command<?>> cancelled = new ArrayList<>();
        synchronized (actorThread) {
            synchronized (this) {
                if (terminalFailure == null) {
                    terminalFailure = failure;
                    closed = true;
                    cancelled.addAll(pending.values());
                    pending.clear();
                }
                if (failedCommand != null
                        && inFlight.get(failedCommand.actor) == failedCommand
                        && (failedCommand.actorContinuation == null
                        || failedCommand.actorContinuationRunning)) {
                    inFlight.remove(failedCommand.actor);
                }
                for (Command<?> command : inFlight.values()) {
                    if (command.actorContinuation != null && !command.actorContinuationRunning) {
                        if (command.actorContinuationFailure == null) {
                            command.actorContinuationFailure = terminalFailure;
                        }
                        command.renderAdmissionFinished = true;
                        command.renderCompletionFinished = true;
                    }
                }
            }
            actorThread.notifyAll();
        }

        Game.reportException(failure);

        CancellationException cancellation =
                new CancellationException("NATIVE_ACTOR_COMMAND_MAILBOX_TERMINAL_FAILURE");
        for (Command<?> command : cancelled) {
            dispatchCancellation(command, cancellation);
        }
    }

    private void releaseInFlight(Command<?> command) {
        synchronized (actorThread) {
            boolean released = false;
            synchronized (this) {
                if (inFlight.get(command.actor) == command) {
                    inFlight.remove(command.actor);
                    released = true;
                }
            }
            if (released) actorThread.notifyAll();
        }
    }

    private static final class Command<T> {
        final Actor actor;
        final HeroAction.Move localHeroMoveAction;
        final Callable<T> operation;
        final BiConsumer<? super T, ? super Throwable> completion;
        final AsyncRenderCompletion<? super T> asyncCompletion;
        final BiConsumer<? super T, ? super Throwable> actorContinuation;
        final RenderFinalizer renderFinalizer;
        final AsyncRenderAdmission renderAdmission;
        boolean renderAdmissionFinished;
        boolean renderAdmissionOperationStarted;
        Throwable renderAdmissionFailure;
        boolean renderFinalizerFinished;
        Throwable renderFinalizerFailure;
        T result;
        Throwable operationFailure;
        Throwable actorContinuationFailure;
        boolean renderCompletionFinished;
        boolean actorContinuationRunning;

        Command(Actor actor, Callable<T> operation,
                BiConsumer<? super T, ? super Throwable> completion,
                AsyncRenderCompletion<? super T> asyncCompletion,
                BiConsumer<? super T, ? super Throwable> actorContinuation,
                RenderFinalizer renderFinalizer,
                HeroAction.Move localHeroMoveAction,
                AsyncRenderAdmission renderAdmission) {
            this.actor = actor;
            this.operation = operation;
            this.completion = completion;
            this.asyncCompletion = asyncCompletion;
            this.actorContinuation = actorContinuation;
            this.renderFinalizer = renderFinalizer;
            this.localHeroMoveAction = localHeroMoveAction;
            this.renderAdmission = renderAdmission;
        }

        void completeActorContinuation(Throwable handoffFailure) {
            if (actorContinuation != null) {
                actorContinuation.accept(result,
                        handoffFailure != null ? handoffFailure : operationFailure);
            }
        }

        void completePendingFinalizer(Throwable cancellation) {
            if (renderFinalizer != null) renderFinalizer.finish(cancellation);
        }

        void completeCancellation(Throwable cancellation) {
            // A pending asynchronous command has not run its Actor operation and therefore
            // owns no Native mutation to restore. Do not start an authority request on cancel.
            try {
                if (completion != null) completion.accept(null, cancellation);
            } finally {
                completePendingFinalizer(cancellation);
            }
        }
    }
}