package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Thread-confined rollback journal for a narrowly scoped Native MOVE mutation.
 *
 * <p>Call {@link #apply(String, Mutation, Restoration)} before each Native side effect.
 * The restoration callback must restore the complete before-image for that mutation and
 * must be safe to run even when the forward mutation throws part-way through. Restorations
 * are executed in reverse registration order.</p>
 *
 * <p>This class does not discover or snapshot SPD state automatically. A caller must register
 * every affected actor, scheduler, level, occupancy, buff, sprite and other mutable object.
 * A missing registration makes the surrounding transaction incomplete and must keep MOVE
 * disabled.</p>
 *
 * <p>The journal belongs to the thread that constructs it. In particular, an Actor-thread
 * journal must not be committed or rolled back by a Render-thread callback. The callback may
 * validate an immutable result; the decision must be handed back to the owner thread before
 * finalizing the journal.</p>
 */
public final class NativeMoveMutationJournal implements AutoCloseable {

    private static final int MAX_MUTATION_LABEL_LENGTH = 80;

    public enum State {
        OPEN,
        COMMITTED,
        ROLLING_BACK,
        ROLLED_BACK,
        ROLLBACK_FAILED
    }

    public interface Mutation {
        void apply() throws Exception;
    }

    public interface Restoration {
        void restore() throws Exception;
    }

    private static final class Entry {
        final String label;
        final Restoration restoration;

        Entry(String label, Restoration restoration) {
            this.label = label;
            this.restoration = restoration;
        }
    }

    private final Thread ownerThread;
    private final List<Entry> restorations = new ArrayList<>();

    private volatile State state = State.OPEN;
    private RollbackFailureException rollbackFailure;

    public NativeMoveMutationJournal() {
        ownerThread = Thread.currentThread();
    }

    /**
     * Records restoration before invoking the forward mutation. If the mutation changes state
     * and then throws, the registered restoration remains available to rollback/close.
     */
    public void apply(String label, Mutation mutation, Restoration restoration) throws Exception {
        checkOwnerThread();
        checkOpen();
        if (label == null || label.trim().isEmpty()
                || label.length() > MAX_MUTATION_LABEL_LENGTH
                || mutation == null || restoration == null) {
            throw new IllegalArgumentException("INVALID_NATIVE_MOVE_JOURNAL_ENTRY");
        }

        // Register the complete before-image restoration before any forward side effect.
        restorations.add(new Entry(label, restoration));
        mutation.apply();
    }

    /**
     * Finalizes the journal only after all mutations and their authoritative result have
     * been accepted. Committing discards the undo callbacks; it does not create an event,
     * advance a sequence or deliver anything.
     */
    public void commit() {
        checkOwnerThread();
        checkOpen();
        restorations.clear();
        state = State.COMMITTED;
    }

    /**
     * Restores every registered before-image in reverse order.
     *
     * <p>All restorations are attempted even if one fails. Any restoration failure puts the
     * journal into a sticky ROLLBACK_FAILED state and throws; that state must never be treated
     * as a rejected-but-recovered action or as permission to commit a success event.</p>
     */
    public void rollback() {
        checkOwnerThread();

        if (state == State.ROLLED_BACK) return;
        if (state == State.ROLLBACK_FAILED) throw rollbackFailure;
        if (state != State.OPEN) {
            throw new IllegalStateException("NATIVE_MOVE_JOURNAL_NOT_OPEN:" + state);
        }

        state = State.ROLLING_BACK;
        List<String> failedLabels = new ArrayList<>();
        List<Throwable> failures = new ArrayList<>();

        for (int i = restorations.size() - 1; i >= 0; i--) {
            Entry entry = restorations.get(i);
            try {
                entry.restoration.restore();
            } catch (Throwable failure) {
                failedLabels.add(entry.label);
                failures.add(failure);
            }
        }
        restorations.clear();

        if (failures.isEmpty()) {
            state = State.ROLLED_BACK;
            return;
        }

        rollbackFailure = new RollbackFailureException(failedLabels, failures);
        state = State.ROLLBACK_FAILED;
        throw rollbackFailure;
    }

    public State getState() {
        return state;
    }

    public int pendingRestorationCount() {
        checkOwnerThread();
        return restorations.size();
    }

    /**
     * Closing an uncommitted journal rolls it back. Use try-with-resources around the actor-
     * thread transaction body so an operation exception cannot silently abandon its undo list.
     */
    @Override
    public void close() {
        checkOwnerThread();
        if (state == State.OPEN) {
            rollback();
        } else if (state == State.ROLLBACK_FAILED) {
            throw rollbackFailure;
        }
    }

    private void checkOwnerThread() {
        if (Thread.currentThread() != ownerThread) {
            throw new IllegalStateException("NATIVE_MOVE_JOURNAL_WRONG_THREAD");
        }
    }

    private void checkOpen() {
        if (state != State.OPEN) {
            throw new IllegalStateException("NATIVE_MOVE_JOURNAL_NOT_OPEN:" + state);
        }
    }

    public static final class RollbackFailureException extends IllegalStateException {
        private final List<String> failedMutationLabels;

        private RollbackFailureException(List<String> labels, List<Throwable> failures) {
            super("NATIVE_MOVE_ROLLBACK_FAILED", failures.get(0));
            List<String> copy = new ArrayList<>(labels);
            failedMutationLabels = Collections.unmodifiableList(copy);
            for (int i = 1; i < failures.size(); i++) {
                addSuppressed(failures.get(i));
            }
        }

        public int getFailedRestorationCount() {
            return failedMutationLabels.size();
        }

        public List<String> getFailedMutationLabels() {
            return failedMutationLabels;
        }
    }
}
