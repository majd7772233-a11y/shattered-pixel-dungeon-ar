package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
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
    public void awaitRenderCompletionIgnoresPeriodicActorThreadNotifications() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch callbackEntered = new CountDownLatch(1);
            CountDownLatch allowCallbackReturn = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);
            AtomicBoolean callbackHeldReservation = new AtomicBoolean(false);
            AtomicBoolean callbackReturned = new AtomicBoolean(false);
            AtomicBoolean actorResumedAfterCallback = new AtomicBoolean(false);
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();
            AtomicReference<Throwable> renderFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> "native-result", (value, failure) -> {
                callbackHeldReservation.set(mailbox.inFlightCount() == 1);
                callbackEntered.countDown();
                try {
                    if (allowCallbackReturn.await(5, TimeUnit.SECONDS)) {
                        callbackReturned.set(true);
                    }
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    renderFailure.compareAndSet(null, interrupted);
                }
            }));

            actorThread.run(() -> {
                try {
                    mailbox.awaitRenderCompletion(actor);
                    Assert.fail("A queued but unconsumed command must not be treated as complete");
                } catch (IllegalStateException expected) {
                    Assert.assertEquals("NATIVE_ACTOR_COMMAND_NOT_STARTED", expected.getMessage());
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    Assert.fail("Awaiting an unconsumed command must not block");
                }
            });

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                    actorResumedAfterCallback.set(callbackReturned.get());
                } catch (Throwable failure) {
                    actorFailure.compareAndSet(null, failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue("The owner Actor thread must consume the command",
                    commandConsumed.await(2, TimeUnit.SECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());

            Thread renderThread = new Thread(() -> {
                try {
                    renderDispatcher.runNext();
                } catch (Throwable failure) {
                    renderFailure.compareAndSet(null, failure);
                }
            }, "NativeActorCommandMailboxTest-Render");
            renderThread.start();

            try {
                Assert.assertTrue("The render callback must start",
                        callbackEntered.await(2, TimeUnit.SECONDS));

                for (int i = 0; i < 6; i++) {
                    // Mirrors GameScene's periodic actorThread.notify() pulses.
                    synchronized (actorThread.thread) {
                        actorThread.thread.notifyAll();
                    }
                    Assert.assertFalse(
                            "A periodic/spurious notification must not release the Actor thread",
                            actorResumed.await(40, TimeUnit.MILLISECONDS));
                }
                Assert.assertFalse(actorResumedAfterCallback.get());
                Assert.assertTrue(callbackHeldReservation.get());
                Assert.assertEquals(1, mailbox.inFlightCount());
            } finally {
                allowCallbackReturn.countDown();
            }

            Assert.assertTrue("The Actor thread resumes after the callback releases its slot",
                    actorResumed.await(2, TimeUnit.SECONDS));
            renderThread.join(2000);

            Assert.assertFalse("The render callback thread must finish", renderThread.isAlive());
            Assert.assertNull("Actor-thread wait must finish without failure", actorFailure.get());
            Assert.assertNull("Render callback must finish without failure", renderFailure.get());
            Assert.assertTrue("The callback body must return before the actor resumes",
                    callbackReturned.get());
            Assert.assertTrue("The Actor thread must observe callback completion",
                    actorResumedAfterCallback.get());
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
    public void staleRenderCompletionIsDiscardedAndReleasesReservations() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            AtomicBoolean contextValid = new AtomicBoolean(true);
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, renderDispatcher, contextValid::get);
            RemoteHero activeActor = new RemoteHero();
            RemoteHero pendingActor = new RemoteHero();
            AtomicBoolean completionCalled = new AtomicBoolean(false);

            Assert.assertTrue(mailbox.submit(activeActor, () -> "result",
                    (value, failure) -> completionCalled.set(true)));
            Assert.assertTrue(mailbox.submit(pendingActor, () -> "must-not-run",
                    (value, failure) -> Assert.fail("Invalid context must suppress cancellation")));

            actorThread.run(() -> Assert.assertTrue(mailbox.runForActor(activeActor)));
            Assert.assertEquals(1, mailbox.inFlightCount());
            Assert.assertEquals(1, mailbox.pendingCount());

            // The owning scene/session expires after the Native operation but before its
            // render-thread completion reaches the callback queue.
            contextValid.set(false);
            renderDispatcher.runNext();

            Assert.assertFalse("Stale completion must not mutate its former scene/session",
                    completionCalled.get());
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse(mailbox.submit(new RemoteHero(), () -> "retry",
                    (value, failure) -> Assert.fail("Invalid context must reject submissions")));
            Assert.assertEquals(0, renderDispatcher.size());
        }
    }

    @Test
    public void actorProcessWaitsForRenderCompletionAfterRemoteHeroTick() throws Exception {
        Hero previousHero = Dungeon.hero;
        Actor.clear();
        Actor.resetNativeActorSchedulerFailure();
        Actor.keepActorThreadAlive = true;
        RemoteHero actor = new RemoteHero();
        Dungeon.hero = actor;
        Actor.add(actor);

        CountDownLatch startScheduler = new CountDownLatch(1);
        CountDownLatch operationRan = new CountDownLatch(1);
        AtomicReference<Thread> operationThread = new AtomicReference<>();
        AtomicReference<Float> cooldownAtOperation = new AtomicReference<>();
        AtomicBoolean completionReturned = new AtomicBoolean(false);
        AtomicReference<Throwable> threadFailure = new AtomicReference<>();
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        Thread scheduler = new Thread(() -> {
            try {
                startScheduler.await();
                Actor.process();
            } catch (Throwable failure) {
                threadFailure.set(failure);
            }
        }, "NativeActorCommandMailboxTest-ProductionActor");
        NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(scheduler, renderDispatcher);
        Actor.bindNativeActorCommandMailbox(mailbox);
        float startingCooldown = actor.cooldown();

        try {
            scheduler.start();
            Assert.assertTrue(mailbox.submit(actor, () -> {
                operationThread.set(Thread.currentThread());
                cooldownAtOperation.set(actor.cooldown());
                operationRan.countDown();
                return "native-result";
            }, (value, failure) -> {
                completionReturned.set(true);
                Actor.keepActorThreadAlive = false;
            }));
            startScheduler.countDown();

            Assert.assertTrue("Actor.process must reach the exact RemoteHero mailbox turn; thread failure: "
                            + threadFailure.get(),
                    operationRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(scheduler, operationThread.get());
            Assert.assertEquals(startingCooldown + Actor.TICK, cooldownAtOperation.get(), 0.0001f);
            Assert.assertTrue("Actor.processing must remain true during render completion",
                    Actor.processing());
            Assert.assertEquals(1, mailbox.inFlightCount());
            Assert.assertFalse(completionReturned.get());

            renderDispatcher.runNext();
            scheduler.join(2000);

            Assert.assertFalse("Actor.process must exit after completion requests stop", scheduler.isAlive());
            Assert.assertNull(threadFailure.get());
            Assert.assertTrue(completionReturned.get());
            Assert.assertFalse(Actor.processing());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse(Actor.hasNativeActorSchedulerFailure());
        } finally {
            Actor.keepActorThreadAlive = false;
            mailbox.invalidateContext();
            scheduler.interrupt();
            scheduler.join(2000);
            Actor.bindNativeActorCommandMailbox(null);
            Actor.resetNativeActorSchedulerFailure();
            Actor.clear();
            Dungeon.hero = previousHero;
        }
    }

    @Test
    public void actorProcessStopsAfterNativeMailboxTerminalFailure() throws Exception {
        Hero previousHero = Dungeon.hero;
        Actor.clear();
        Actor.resetNativeActorSchedulerFailure();
        Actor.keepActorThreadAlive = true;
        RemoteHero actor = new RemoteHero();
        Dungeon.hero = actor;
        Actor.add(actor);

        CountDownLatch startScheduler = new CountDownLatch(1);
        CountDownLatch operationRan = new CountDownLatch(1);
        AtomicReference<Throwable> threadFailure = new AtomicReference<>();
        java.util.concurrent.Executor rejectingDispatcher = command -> {
            throw new java.util.concurrent.RejectedExecutionException("render-dispatcher-closed");
        };
        Thread scheduler = new Thread(() -> {
            try {
                startScheduler.await();
                Actor.process();
            } catch (Throwable failure) {
                threadFailure.set(failure);
            }
        }, "NativeActorCommandMailboxTest-TerminalActor");
        NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(scheduler, rejectingDispatcher);
        Actor.bindNativeActorCommandMailbox(mailbox);
        float startingCooldown = actor.cooldown();

        try {
            scheduler.start();
            Assert.assertTrue(mailbox.submit(actor, () -> {
                operationRan.countDown();
                return "native-result";
            }, (value, failure) -> Assert.fail("Rejected render dispatcher cannot complete")));
            startScheduler.countDown();

            Assert.assertTrue("Actor scheduler must run the command; thread failure: " + threadFailure.get(),
                    operationRan.await(2, TimeUnit.SECONDS));
            scheduler.join(2000);

            Assert.assertFalse("Terminal mailbox failure must stop Actor.process", scheduler.isAlive());
            Assert.assertNull(threadFailure.get());
            Assert.assertTrue(Actor.hasNativeActorSchedulerFailure());
            Assert.assertEquals(startingCooldown + Actor.TICK, actor.cooldown(), 0.0001f);
            Assert.assertFalse(Actor.processing());
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
        } finally {
            Actor.keepActorThreadAlive = false;
            mailbox.invalidateContext();
            scheduler.interrupt();
            scheduler.join(2000);
            Actor.bindNativeActorCommandMailbox(null);
            Actor.resetNativeActorSchedulerFailure();
            Actor.clear();
            Dungeon.hero = previousHero;
        }
    }

    @Test
    public void renderDecisionReturnsToOwnerActorThreadBeforeReservationRelease() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);
            AtomicReference<Thread> renderCompletionThread = new AtomicReference<>();
            AtomicReference<Thread> actorContinuationThread = new AtomicReference<>();
            AtomicBoolean renderCompletionBodyReturned = new AtomicBoolean(false);
            AtomicBoolean actorContinuationSawRenderCompletion = new AtomicBoolean(false);
            AtomicBoolean actorContinuationHeldReservation = new AtomicBoolean(false);
            AtomicReference<String> finalizedResult = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> "validated-result",
                    (value, failure) -> {
                        renderCompletionThread.set(Thread.currentThread());
                        Assert.assertEquals("validated-result", value);
                        Assert.assertNull(failure);
                        renderCompletionBodyReturned.set(true);
                    },
                    (value, failure) -> {
                        actorContinuationThread.set(Thread.currentThread());
                        actorContinuationSawRenderCompletion.set(renderCompletionBodyReturned.get());
                        actorContinuationHeldReservation.set(mailbox.inFlightCount() == 1);
                        if (failure == null) finalizedResult.set(value);
                    }));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue("The Actor thread must consume the command",
                    commandConsumed.await(2, TimeUnit.SECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());

            Thread renderThread = new Thread(() -> {
                try {
                    renderDispatcher.runNext();
                } catch (Throwable failure) {
                    actorFailure.compareAndSet(null, failure);
                }
            }, "NativeActorCommandMailboxTest-TwoStageRender");
            renderThread.start();
            renderThread.join(2000);

            Assert.assertFalse("Render callback worker must finish", renderThread.isAlive());
            Assert.assertTrue("Actor continuation must resume after render completion",
                    actorResumed.await(2, TimeUnit.SECONDS));
            Assert.assertNull(actorFailure.get());
            Assert.assertSame(renderThread, renderCompletionThread.get());
            Assert.assertSame(actorThread.thread, actorContinuationThread.get());
            Assert.assertTrue(actorContinuationSawRenderCompletion.get());
            Assert.assertTrue("Reservation stays held during Actor-thread finalization",
                    actorContinuationHeldReservation.get());
            Assert.assertEquals("validated-result", finalizedResult.get());
            Assert.assertEquals(0, mailbox.inFlightCount());
        }
    }

    @Test
    public void actorContinuationFailureClosesMailboxAndFailsWaiter() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);
            AtomicReference<Throwable> waitFailure = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> "render-result",
                    (value, failure) -> {},
                    (value, failure) -> {
                        throw new IllegalStateException("actor-finalization-failed");
                    }));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (IllegalStateException terminal) {
                    waitFailure.set(terminal);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue("The Actor thread must consume the command",
                    commandConsumed.await(2, TimeUnit.SECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());
            renderDispatcher.runNext();

            Assert.assertTrue("Actor continuation failure must end the wait",
                    actorResumed.await(2, TimeUnit.SECONDS));
            Assert.assertNull(actorFailure.get());
            Assert.assertNotNull(waitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE",
                    waitFailure.get().getMessage());
            Assert.assertEquals("actor-finalization-failed",
                    waitFailure.get().getCause().getMessage());
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse(mailbox.submit(new RemoteHero(), () -> "retry",
                    (value, failure) -> Assert.fail("Failed Actor finalization must reject retry")));
        }
    }

    @Test
    public void actorContinuationRollsBackAfterDispatcherRejection() throws Exception {
        java.util.concurrent.Executor rejectingDispatcher = command -> {
            throw new java.util.concurrent.RejectedExecutionException("render-dispatcher-closed");
        };
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, rejectingDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicInteger nativeState = new AtomicInteger();
            AtomicReference<NativeMoveMutationJournal> journal = new AtomicReference<>();
            AtomicReference<Throwable> waitFailure = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);

            Assert.assertTrue(mailbox.submit(actor, () -> {
                NativeMoveMutationJournal moveJournal = new NativeMoveMutationJournal();
                journal.set(moveJournal);
                moveJournal.apply("native-state", () -> nativeState.set(1), () -> nativeState.set(0));
                return "result";
            }, (value, failure) -> Assert.fail("Rejected dispatcher must not run Render completion"),
                    (value, failure) -> {
                        Assert.assertTrue(failure instanceof java.util.concurrent.RejectedExecutionException);
                        journal.get().rollback();
                    }));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (IllegalStateException terminal) {
                    waitFailure.set(terminal);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue(commandConsumed.await(2, TimeUnit.SECONDS));
            Assert.assertTrue(actorResumed.await(2, TimeUnit.SECONDS));
            Assert.assertNull(actorFailure.get());
            Assert.assertNotNull(waitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", waitFailure.get().getMessage());
            Assert.assertTrue(waitFailure.get().getCause()
                    instanceof java.util.concurrent.RejectedExecutionException);
            Assert.assertEquals(0, nativeState.get());
            Assert.assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.get().getState());
            Assert.assertEquals(0, mailbox.inFlightCount());
        }
    }

    @Test
    public void actorContinuationRollsBackAfterRenderCallbackFailure() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicInteger nativeState = new AtomicInteger();
            AtomicReference<NativeMoveMutationJournal> journal = new AtomicReference<>();
            AtomicReference<Throwable> waitFailure = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);

            Assert.assertTrue(mailbox.submit(actor, () -> {
                NativeMoveMutationJournal moveJournal = new NativeMoveMutationJournal();
                journal.set(moveJournal);
                moveJournal.apply("native-state", () -> nativeState.set(1), () -> nativeState.set(0));
                return "result";
            }, (value, failure) -> {
                throw new IllegalStateException("render-validation-failed");
            }, (value, failure) -> {
                Assert.assertEquals("render-validation-failed", failure.getMessage());
                journal.get().rollback();
            }));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (IllegalStateException terminal) {
                    waitFailure.set(terminal);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue(commandConsumed.await(2, TimeUnit.SECONDS));
            renderDispatcher.runNext();
            Assert.assertTrue(actorResumed.await(2, TimeUnit.SECONDS));
            Assert.assertNull(actorFailure.get());
            Assert.assertNotNull(waitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE", waitFailure.get().getMessage());
            Assert.assertEquals("render-validation-failed", waitFailure.get().getCause().getMessage());
            Assert.assertEquals(0, nativeState.get());
            Assert.assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.get().getState());
            Assert.assertEquals(0, mailbox.inFlightCount());
        }
    }

    @Test
    public void actorContinuationRollsBackAfterContextInvalidation() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            AtomicBoolean contextValid = new AtomicBoolean(true);
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, renderDispatcher, contextValid::get);
            RemoteHero actor = new RemoteHero();
            AtomicInteger nativeState = new AtomicInteger();
            AtomicReference<NativeMoveMutationJournal> journal = new AtomicReference<>();
            AtomicReference<Throwable> waitFailure = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);
            AtomicBoolean renderCompletionCalled = new AtomicBoolean(false);

            Assert.assertTrue(mailbox.submit(actor, () -> {
                NativeMoveMutationJournal moveJournal = new NativeMoveMutationJournal();
                journal.set(moveJournal);
                moveJournal.apply("native-state", () -> nativeState.set(1), () -> nativeState.set(0));
                return "result";
            }, (value, failure) -> renderCompletionCalled.set(true),
                    (value, failure) -> {
                        Assert.assertTrue(failure instanceof java.util.concurrent.CancellationException);
                        journal.get().rollback();
                    }));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (IllegalStateException invalidated) {
                    waitFailure.set(invalidated);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue(commandConsumed.await(2, TimeUnit.SECONDS));
            Assert.assertEquals(1, nativeState.get());
            contextValid.set(false);
            mailbox.invalidateContext();

            Assert.assertTrue(actorResumed.await(2, TimeUnit.SECONDS));
            Assert.assertNull(actorFailure.get());
            Assert.assertNotNull(waitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED",
                    waitFailure.get().getMessage());
            Assert.assertEquals(0, nativeState.get());
            Assert.assertEquals(NativeMoveMutationJournal.State.ROLLED_BACK, journal.get().getState());
            Assert.assertEquals(0, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertFalse(renderCompletionCalled.get());
        }
    }

    @Test
    public void contextInvalidationWakesActorWaiterAsFailure() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            AtomicBoolean contextValid = new AtomicBoolean(true);
            AtomicBoolean completionCalled = new AtomicBoolean(false);
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, renderDispatcher, contextValid::get);
            RemoteHero actor = new RemoteHero();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);
            AtomicReference<Throwable> waitFailure = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> "result",
                    (value, failure) -> completionCalled.set(true)));
            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (IllegalStateException invalidated) {
                    waitFailure.set(invalidated);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue("Actor thread must consume the command",
                    commandConsumed.await(2, TimeUnit.SECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());
            contextValid.set(false);
            mailbox.invalidateContext();

            Assert.assertTrue("Invalidation must wake the actor waiter",
                    actorResumed.await(2, TimeUnit.SECONDS));
            Assert.assertNull(actorFailure.get());
            Assert.assertNotNull(waitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED",
                    waitFailure.get().getMessage());
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());

            // A completion already queued before teardown must still be suppressed even if
            // its callback runs after the invalidation call itself.
            renderDispatcher.runNext();
            Assert.assertFalse(completionCalled.get());
            Assert.assertEquals(0, renderDispatcher.size());
        }
    }

    @Test
    public void invalidContextPreventsPendingCommandFromStarting() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            AtomicBoolean contextValid = new AtomicBoolean(true);
            AtomicBoolean operationCalled = new AtomicBoolean(false);
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, renderDispatcher, contextValid::get);
            RemoteHero actor = new RemoteHero();

            Assert.assertTrue(mailbox.submit(actor, () -> {
                operationCalled.set(true);
                return "must-not-run";
            }, (value, failure) -> Assert.fail("Invalid context must suppress completion")));

            contextValid.set(false);
            actorThread.run(() -> Assert.assertFalse(mailbox.runForActor(actor)));

            Assert.assertFalse("An expired scene/session must not start queued work",
                    operationCalled.get());
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertEquals(0, renderDispatcher.size());
        }
    }

    @Test
    public void staleQueuedCancellationCallbackIsDiscarded() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            AtomicBoolean contextValid = new AtomicBoolean(true);
            AtomicBoolean cancellationCalled = new AtomicBoolean(false);
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, renderDispatcher, contextValid::get);
            RemoteHero actor = new RemoteHero();

            Assert.assertTrue(mailbox.submit(actor, () -> "not-run",
                    (value, failure) -> cancellationCalled.set(true)));
            mailbox.close();
            Assert.assertEquals(1, renderDispatcher.size());

            contextValid.set(false);
            renderDispatcher.runNext();

            Assert.assertFalse("A queued cancellation must not call into an expired scene/session",
                    cancellationCalled.get());
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertEquals(0, renderDispatcher.size());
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
    public void dispatcherRejectionClosesMailboxAndFailsActorWait() throws Exception {
        java.util.concurrent.Executor rejectingDispatcher = command -> {
            throw new java.util.concurrent.RejectedExecutionException("render-dispatcher-closed");
        };
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, rejectingDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicReference<IllegalStateException> waitFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> "result", (value, failure) -> {}));
            actorThread.run(() -> {
                Assert.assertTrue(mailbox.runForActor(actor));
                try {
                    mailbox.awaitRenderCompletion(actor);
                    Assert.fail("Dispatcher rejection must never look like successful completion");
                } catch (IllegalStateException terminal) {
                    waitFailure.set(terminal);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    Assert.fail("The synchronous rejection path must not block");
                }
            });

            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse("A terminal mailbox must reject retries",
                    mailbox.submit(actor, () -> "retry", (value, failure) -> {}));
            Assert.assertNotNull(waitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE",
                    waitFailure.get().getMessage());
            Assert.assertTrue(waitFailure.get().getCause()
                    instanceof java.util.concurrent.RejectedExecutionException);
            Assert.assertEquals("render-dispatcher-closed",
                    waitFailure.get().getCause().getMessage());
        }
    }

    @Test
    public void completionCallbackFailureClosesMailboxAndFailsWaitingActor() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            RemoteHero queuedActor = new RemoteHero();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorResumed = new CountDownLatch(1);
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();
            AtomicReference<Throwable> waitFailure = new AtomicReference<>();
            AtomicReference<Throwable> cancelledFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(actor, () -> "result", (value, failure) -> {
                throw new IllegalStateException("render-completion-callback-failed");
            }));
            Assert.assertTrue(mailbox.submit(queuedActor, () -> "must-not-run",
                    (value, failure) -> cancelledFailure.set(failure)));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (IllegalStateException terminal) {
                    waitFailure.set(terminal);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorResumed.countDown();
                }
            });

            Assert.assertTrue("Actor thread must consume the failing command",
                    commandConsumed.await(2, TimeUnit.SECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());
            Assert.assertEquals(1, mailbox.pendingCount());

            renderDispatcher.runNext();

            Assert.assertTrue("Terminal failure must release the Actor waiter",
                    actorResumed.await(2, TimeUnit.SECONDS));
            Assert.assertNull(actorFailure.get());
            Assert.assertNotNull(waitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE",
                    ((IllegalStateException) waitFailure.get()).getMessage());
            Assert.assertEquals("render-completion-callback-failed",
                    waitFailure.get().getCause().getMessage());
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse(mailbox.submit(new RemoteHero(), () -> "retry",
                    (value, failure) -> Assert.fail("Terminal mailbox must reject new commands")));

            renderDispatcher.runNext();
            Assert.assertTrue(cancelledFailure.get()
                    instanceof java.util.concurrent.CancellationException);
            Assert.assertEquals(0, renderDispatcher.size());
        }
    }
    @Test
    public void terminalFailureSkipsAlreadyQueuedCompletionCallbacks() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero firstActor = new RemoteHero();
            RemoteHero secondActor = new RemoteHero();
            AtomicBoolean secondCompletionCalled = new AtomicBoolean(false);
            AtomicReference<Throwable> secondWaitFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submit(firstActor, () -> "first",
                    (value, failure) -> {
                        throw new IllegalStateException("first-render-callback-failed");
                    }));
            Assert.assertTrue(mailbox.submit(secondActor, () -> "second",
                    (value, failure) -> secondCompletionCalled.set(true)));

            actorThread.run(() -> {
                Assert.assertTrue(mailbox.runForActor(firstActor));
                Assert.assertTrue(mailbox.runForActor(secondActor));
            });
            Assert.assertEquals(2, mailbox.inFlightCount());
            Assert.assertEquals(2, renderDispatcher.size());

            // The first callback fails and puts the entire mailbox into terminal state.
            renderDispatcher.runNext();
            Assert.assertTrue(mailbox.isClosed());
            Assert.assertEquals(1, mailbox.inFlightCount());

            // The second callback was already queued, but must not perform its completion
            // after the mailbox has become terminal.
            renderDispatcher.runNext();
            Assert.assertFalse("No queued completion may commit after terminal failure",
                    secondCompletionCalled.get());
            Assert.assertEquals(0, mailbox.inFlightCount());

            actorThread.run(() -> {
                try {
                    mailbox.awaitRenderCompletion(secondActor);
                    Assert.fail("A previously queued command must observe terminal failure");
                } catch (IllegalStateException terminal) {
                    secondWaitFailure.set(terminal);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    Assert.fail("No wait should remain after queued callback cleanup");
                }
            });
            Assert.assertNotNull(secondWaitFailure.get());
            Assert.assertEquals("NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE",
                    secondWaitFailure.get().getMessage());
            Assert.assertEquals("first-render-callback-failed",
                    secondWaitFailure.get().getCause().getMessage());
            Assert.assertFalse(mailbox.submit(new RemoteHero(), () -> "retry",
                    (value, failure) -> Assert.fail("Terminal mailbox must reject new commands")));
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
            }

            try {
                mailbox.awaitRenderCompletion(new RemoteHero());
                Assert.fail("Only the owner Actor thread may await command completion");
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

        void post(Runnable task) {
            tasks.add(task);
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