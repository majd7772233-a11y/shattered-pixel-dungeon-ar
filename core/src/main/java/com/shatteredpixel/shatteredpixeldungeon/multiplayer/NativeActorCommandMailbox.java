package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.watabou.noosa.Game;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/**
 * Serializes remote-hero commands at that hero's real Actor scheduler turn.
 *
 * <p>Submission is thread-safe and wakes the Actor thread. A command is only removed and
 * executed when Actor.process selects its target RemoteHero. Its result is then dispatched
 * to the render thread. The Actor thread can yield after the command so room state/event
 * validation completes before the scheduler is allowed to continue.</p>
 *
 * <p>This class does not implement movement, spend actor time, or commit room state. The
 * submitted operation owns its Native mutations and must return a result suitable for
 * render-thread validation.</p>
 */
public final class NativeActorCommandMailbox {

    public static final int DEFAULT_MAX_OUTSTANDING = 32;

    private final Thread actorThread;
    private final Executor renderThreadDispatcher;
    private final int maxOutstanding;
    private final BooleanSupplier contextValid;

    private final Map<RemoteHero, Command<?>> pending = new IdentityHashMap<>();
    private final Map<RemoteHero, Command<?>> inFlight = new IdentityHashMap<>();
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
                pending.put(actor, new Command<>(actor, operation, completion, actorContinuation));
            }
            actorThread.notifyAll();
            return true;
        }
    }

    /**
     * Runs the pending command only when called by the owner Actor thread for the exact
     * RemoteHero selected by the SPD scheduler.
     *
     * @return true when a command was consumed and dispatched
     */
    public boolean runForActor(RemoteHero actor) {
        if (Thread.currentThread() != actorThread) {
            throw new IllegalStateException("NATIVE_ACTOR_COMMAND_WRONG_THREAD");
        }
        if (actor == null) return false;

        final Command<?> command;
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
                    if (command != null) inFlight.put(actor, command);
                }
            }
        }
        if (command == null) return false;

        execute(command);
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
    public void awaitRenderCompletion(RemoteHero actor) throws InterruptedException {
        if (Thread.currentThread() != actorThread) {
            throw new IllegalStateException("NATIVE_ACTOR_COMMAND_WRONG_THREAD");
        }
        if (actor == null) {
            throw new IllegalArgumentException("NATIVE_ACTOR_COMMAND_MISSING_ACTOR");
        }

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

            try {
                command.completeActorContinuation(handoffFailure);
            } catch (Throwable continuationFailure) {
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

    /** Must be checked while Actor.process holds the actorThread monitor before waiting. */
    public boolean hasPendingForActor(RemoteHero actor) {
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

    private void dispatchCancellation(Command<?> command, Throwable cancellation) {
        try {
            renderThreadDispatcher.execute(() -> {
                synchronized (completionLock) {
                    if (isContextInvalidated() || !isContextValid()) {
                        invalidateContext();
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
        synchronized (completionLock) {
            synchronized (actorThread) {
                synchronized (this) {
                    closed = true;
                    contextInvalidated = true;
                    pending.clear();
                    CancellationException cancellation =
                            new CancellationException("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED");
                    List<RemoteHero> releaseWithoutContinuation = new ArrayList<>();
                    for (Map.Entry<RemoteHero, Command<?>> entry : inFlight.entrySet()) {
                        Command<?> command = entry.getValue();
                        if (command.actorContinuation == null) {
                            releaseWithoutContinuation.add(entry.getKey());
                        } else {
                            if (command.actorContinuationFailure == null) {
                                command.actorContinuationFailure = cancellation;
                            }
                            command.renderCompletionFinished = true;
                        }
                    }
                    for (RemoteHero actor : releaseWithoutContinuation) inFlight.remove(actor);
                }
                actorThread.notifyAll();
            }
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
        final RemoteHero actor;
        final Callable<T> operation;
        final BiConsumer<? super T, ? super Throwable> completion;
        final BiConsumer<? super T, ? super Throwable> actorContinuation;
        T result;
        Throwable operationFailure;
        Throwable actorContinuationFailure;
        boolean renderCompletionFinished;
        boolean actorContinuationRunning;

        Command(RemoteHero actor, Callable<T> operation,
                BiConsumer<? super T, ? super Throwable> completion,
                BiConsumer<? super T, ? super Throwable> actorContinuation) {
            this.actor = actor;
            this.operation = operation;
            this.completion = completion;
            this.actorContinuation = actorContinuation;
        }

        void completeActorContinuation(Throwable handoffFailure) {
            if (actorContinuation != null) {
                actorContinuation.accept(result,
                        handoffFailure != null ? handoffFailure : operationFailure);
            }
        }

        void completeCancellation(Throwable cancellation) {
            completion.accept(null, cancellation);
        }
    }
}