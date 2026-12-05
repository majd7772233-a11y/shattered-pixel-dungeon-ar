package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class NativeActorCommandMailboxTest {

    @Test
    public void commandRunsOnlyForExactScheduledActorAndCompletesOnDispatcher() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero scheduledActor = new RemoteHero();
            RemoteHero otherActor = new RemoteHero();
            AtomicReference<Thread> operationThread = new AtomicReference<>();
            AtomicReference<Thread> completionThread = new AtomicReference<>();
            AtomicReference<String> result = new AtomicReference<>();
            AtomicInteger inFlightDuringCompletion = new AtomicInteger(-1);
            AtomicBoolean otherActorConsumed = new AtomicBoolean(true);
            AtomicBoolean scheduledActorConsumed = new AtomicBoolean(false);

            Assert.assertTrue(mailbox.submit(scheduledActor, () -> {
                operationThread.set(Thread.currentThread());
                return "native-result";
            }, (value, failure) -> {
                completionThread.set(Thread.currentThread());
                inFlightDuringCompletion.set(mailbox.inFlightCount());
                if (failure == null) result.set(value);
            }));

            actorThread.run(() -> {
                otherActorConsumed.set(mailbox.runForActor(otherActor));
                scheduledActorConsumed.set(mailbox.runForActor(scheduledActor));
            });

            Assert.assertFalse("A command must not run for a different RemoteHero",
                    otherActorConsumed.get());
            Assert.assertTrue("The matching scheduler turn must consume its command",
                    scheduledActorConsumed.get());
            Assert.assertSame("The operation must execute on the owner Actor thread",
                    actorThread.thread, operationThread.get());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(1, mailbox.inFlightCount());

            renderDispatcher.runNext();

            Assert.assertSame("Completion must run through the render dispatcher",
                    Thread.currentThread(), completionThread.get());
            Assert.assertEquals("native-result", result.get());
            Assert.assertEquals("The in-flight slot stays held throughout completion",
                    1, inFlightDuringCompletion.get());
            Assert.assertEquals(0, mailbox.inFlightCount());
        }
    }

    @Test
    public void mailboxRejectsDuplicateActorsAndCapacityOverflow() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher, 1);
            RemoteHero first = new RemoteHero();
            RemoteHero second = new RemoteHero();

            Assert.assertTrue(mailbox.submit(first, () -> "first", (value, failure) -> {}));
            Assert.assertFalse("Only one outstanding command per actor is allowed",
                    mailbox.submit(first, () -> "duplicate", (value, failure) -> {}));
            Assert.assertFalse("The configured total capacity must be enforced",
                    mailbox.submit(second, () -> "second", (value, failure) -> {}));
            Assert.assertEquals(1, mailbox.pendingCount());

            mailbox.close();
            renderDispatcher.runNext();
            Assert.assertTrue(mailbox.isClosed());
        }
    }

    @Test
    public void closeCancelsPendingCommandsOnTheRenderDispatcher() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicReference<Throwable> completionFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> "not-run", (value, failure) ->
                    completionFailure.set(failure)));
            mailbox.close();

            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(1, renderDispatcher.size());
            Assert.assertFalse(mailbox.submit(new RemoteHero(), () -> "rejected",
                    (value, failure) -> Assert.fail("Closed mailbox must not accept work")));

            renderDispatcher.runNext();

            Assert.assertTrue(completionFailure.get() instanceof java.util.concurrent.CancellationException);
        }
    }

    @Test
    public void operationFailureIsReturnedToCompletionWithoutEscapingActorThread() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicReference<Throwable> completionFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> {
                throw new IllegalStateException("expected-operation-failure");
            }, (value, failure) -> completionFailure.set(failure)));

            actorThread.run(() -> Assert.assertTrue(mailbox.runForActor(actor)));

            Assert.assertEquals(1, mailbox.inFlightCount());
            renderDispatcher.runNext();

            Assert.assertTrue(completionFailure.get() instanceof IllegalStateException);
            Assert.assertEquals("expected-operation-failure", completionFailure.get().getMessage());
            Assert.assertEquals(0, mailbox.inFlightCount());
        }
    }

    @Test
    public void dispatcherRejectionReleasesInFlightSlot() throws Exception {
        java.util.concurrent.Executor rejectingDispatcher = command -> {
            throw new java.util.concurrent.RejectedExecutionException("render-dispatcher-closed");
        };
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, rejectingDispatcher);
            RemoteHero actor = new RemoteHero();

            Assert.assertTrue(mailbox.submit(actor, () -> "result", (value, failure) -> {}));
            actorThread.run(() -> Assert.assertTrue(mailbox.runForActor(actor)));

            Assert.assertEquals("Rejected render dispatch must not leak the actor reservation",
                    0, mailbox.inFlightCount());
            Assert.assertTrue("A later command for the same actor must not remain blocked",
                    mailbox.submit(actor, () -> "retry", (value, failure) -> {}));
            mailbox.close();
        }
    }
    @Test
    public void runForActorRejectsCallsFromNonOwnerThreads() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);

            try {
                mailbox.runForActor(new RemoteHero());
                Assert.fail("Only the Actor scheduler thread may consume a command");
            } catch (IllegalStateException expected) {
                Assert.assertEquals("NATIVE_ACTOR_COMMAND_WRONG_THREAD", expected.getMessage());
            } finally {
                mailbox.close();
            }
        }
    }

    private static final class QueuedExecutor implements java.util.concurrent.Executor {
        private final BlockingQueue<Runnable> callbacks = new LinkedBlockingQueue<>();

        @Override
        public void execute(Runnable command) {
            callbacks.add(command);
        }

        int size() {
            return callbacks.size();
        }

        void runNext() throws InterruptedException {
            Runnable callback = callbacks.poll(2, TimeUnit.SECONDS);
            Assert.assertNotNull("Expected a callback on the render dispatcher", callback);
            callback.run();
        }
    }

    private static final class ActorThreadHarness implements AutoCloseable {
        private final BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
        private final CountDownLatch started = new CountDownLatch(1);
        private final AtomicBoolean open = new AtomicBoolean(true);
        final Thread thread;

        ActorThreadHarness() throws InterruptedException {
            thread = new Thread(() -> {
                started.countDown();
                while (open.get()) {
                    try {
                        Runnable task = tasks.take();
                        task.run();
                    } catch (InterruptedException interrupted) {
                        if (!open.get()) return;
                    }
                }
            }, "NativeActorCommandMailboxTest-Actor");
            thread.start();
            Assert.assertTrue("Actor test thread must start",
                    started.await(2, TimeUnit.SECONDS));
        }

        void run(Runnable task) throws InterruptedException {
            CountDownLatch completed = new CountDownLatch(1);
            tasks.add(() -> {
                try {
                    task.run();
                } finally {
                    completed.countDown();
                }
            });
            Assert.assertTrue("Actor test task must finish",
                    completed.await(2, TimeUnit.SECONDS));
        }

        @Override
        public void close() throws InterruptedException {
            open.set(false);
            thread.interrupt();
            thread.join(2000);
            Assert.assertFalse("Actor test thread must stop", thread.isAlive());
        }
    }
}