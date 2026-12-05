package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Test;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.Assert.*;

public class NativeMoveMutationJournalTest {

    @Test
    public void rollbackRestoresEntriesInReverseRegistrationOrder() throws Exception {
        int[] nativeState = {42, 7, 3};
        List<String> restoreOrder = new ArrayList<>();
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();

        journal.apply("hero-position",
                () -> nativeState[0] = 43,
                () -> {
                    restoreOrder.add("hero-position");
                    nativeState[0] = 42;
                });
        journal.apply("actor-cooldown",
                () -> nativeState[1] = 8,
                () -> {
                    restoreOrder.add("actor-cooldown");
                    nativeState[1] = 7;
                });
        journal.apply("level-occupancy",
                () -> nativeState[2] = 4,
                () -> {
                    restoreOrder.add("level-occupancy");
                    nativeState[2] = 3;
                });

        assertArrayEquals(new int[]{43, 8, 4}, nativeState);
        assertEquals(3, journal.pendingRestorationCount());

        journal.rollback();

        assertArrayEquals(new int[]{42, 7, 3}, nativeState);
        assertEquals(Arrays.asList("level-occupancy", "actor-cooldown", "hero-position"),
                restoreOrder);
        assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.getState());
        assertEquals(0, journal.pendingRestorationCount());
    }

    @Test
    public void restorationIsRegisteredBeforePartiallyFailingMutation() throws Exception {
        int[] nativeState = {42};
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();

        try {
            journal.apply("hero-position",
                    () -> {
                        nativeState[0] = 43;
                        throw new IOException("forced-native-mutation-failure");
                    },
                    () -> nativeState[0] = 42);
            fail("The simulated Native mutation should fail");
        } catch (IOException expected) {
            assertEquals("forced-native-mutation-failure", expected.getMessage());
        }

        assertEquals(43, nativeState[0]);
        assertEquals(1, journal.pendingRestorationCount());
        journal.rollback();

        assertEquals(42, nativeState[0]);
        assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.getState());
    }

    @Test
    public void closeRollsBackUncommittedWork() throws Exception {
        int[] nativeState = {10};
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();

        journal.apply("hero-hp",
                () -> nativeState[0] = 5,
                () -> nativeState[0] = 10);
        journal.close();

        assertEquals(10, nativeState[0]);
        assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.getState());
    }

    @Test
    public void commitDiscardsRestorationsAndCloseCannotUndoCommittedState() throws Exception {
        int[] nativeState = {10};
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();

        journal.apply("hero-hp",
                () -> nativeState[0] = 5,
                () -> nativeState[0] = 10);
        journal.commit();
        journal.close();

        assertEquals(5, nativeState[0]);
        assertEquals(0, journal.pendingRestorationCount());
        assertEquals(NativeMoveMutationJournal.State.COMMITTED, journal.getState());
    }

    @Test
    public void rollbackAttemptsAllRestorationsAndLatchesFailure() throws Exception {
        List<String> restored = new ArrayList<>();
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();
        journal.apply("first", () -> {}, () -> restored.add("first"));
        journal.apply("middle", () -> {}, () -> {
            throw new IllegalStateException("forced-restore-failure");
        });
        journal.apply("last", () -> {}, () -> restored.add("last"));

        NativeMoveMutationJournal.RollbackFailureException failure;
        try {
            journal.rollback();
            fail("A failed restoration must reject rollback completion");
            return;
        } catch (NativeMoveMutationJournal.RollbackFailureException expected) {
            failure = expected;
        }

        assertEquals(Arrays.asList("last", "first"), restored);
        assertEquals("NATIVE_MOVE_ROLLBACK_FAILED", failure.getMessage());
        assertEquals(1, failure.getFailedRestorationCount());
        assertEquals(Arrays.asList("middle"), failure.getFailedMutationLabels());
        assertEquals("forced-restore-failure", failure.getCause().getMessage());
        assertEquals(NativeMoveMutationJournal.State.ROLLBACK_FAILED, journal.getState());

        try {
            journal.commit();
            fail("A rollback-failed journal must never commit");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().startsWith("NATIVE_MOVE_JOURNAL_NOT_OPEN"));
        }
        try {
            journal.rollback();
            fail("A failed rollback is sticky and cannot be retried as if clean");
        } catch (NativeMoveMutationJournal.RollbackFailureException expected) {
            assertSame(failure, expected);
        }
    }

    @Test
    public void rollbackIsIdempotentButCannotBeCommittedOrReused() throws Exception {
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();
        journal.apply("no-op", () -> {}, () -> {});
        journal.rollback();
        journal.rollback();

        assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.getState());
        try {
            journal.apply("late", () -> fail("Mutation must not run"), () -> {});
            fail("A rolled-back journal cannot accept more mutations");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().startsWith("NATIVE_MOVE_JOURNAL_NOT_OPEN"));
        }
        try {
            journal.commit();
            fail("A rolled-back journal cannot be committed");
        } catch (IllegalStateException expected) {
            assertTrue(expected.getMessage().startsWith("NATIVE_MOVE_JOURNAL_NOT_OPEN"));
        }
    }

    @Test
    public void mutationAndRollbackMustRunOnTheOwningThread() throws Exception {
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();
        AtomicReference<Throwable> wrongThreadFailure = new AtomicReference<>();
        Thread other = new Thread(() -> {
            try {
                journal.rollback();
            } catch (Throwable failure) {
                wrongThreadFailure.set(failure);
            }
        }, "NativeMoveMutationJournalTest-foreign");
        other.start();
        other.join(2000);

        assertFalse(other.isAlive());
        assertNotNull(wrongThreadFailure.get());
        assertEquals("NATIVE_MOVE_JOURNAL_WRONG_THREAD",
                wrongThreadFailure.get().getMessage());

        journal.rollback();
        assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.getState());
    }

    @Test
    public void invalidEntryIsRejectedBeforeMutation() throws Exception {
        int[] nativeState = {1};
        NativeMoveMutationJournal journal = new NativeMoveMutationJournal();
        try {
            journal.apply(" ", () -> nativeState[0] = 2, () -> nativeState[0] = 1);
            fail("Blank mutation label must be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals("INVALID_NATIVE_MOVE_JOURNAL_ENTRY", expected.getMessage());
        }
        assertEquals(1, nativeState[0]);
        assertEquals(0, journal.pendingRestorationCount());
        journal.close();
    }
}
