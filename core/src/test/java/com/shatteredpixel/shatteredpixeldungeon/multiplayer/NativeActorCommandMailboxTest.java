package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import org.junit.Assert;
import org.junit.Test;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public class NativeActorCommandMailboxTest {

    @Test
    public void actorFacadeSubmitsThroughTheBoundMailbox() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicReference<Thread> operationThread = new AtomicReference<>();
            AtomicReference<Thread> completionThread = new AtomicReference<>();
            AtomicReference<String> result = new AtomicReference<>();

            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(Actor.submitNativeActorCommand(actor, () -> {
                    operationThread.set(Thread.currentThread());
                    return "actor-facade-result";
                }, (value, failure) -> {
                    completionThread.set(Thread.currentThread());
                    if (failure == null) result.set(value);
                }));

                actorThread.run(() ->
                        Assert.assertTrue("The bound mailbox must consume the exact actor",
                                mailbox.runForActor(actor)));

                Assert.assertSame(actorThread.thread, operationThread.get());
                Assert.assertEquals(1, mailbox.inFlightCount());

                renderDispatcher.runNext();

                Assert.assertSame(Thread.currentThread(), completionThread.get());
                Assert.assertEquals("actor-facade-result", result.get());
                Assert.assertEquals(0, mailbox.inFlightCount());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }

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
    public void localHeroMoveMailboxRequiresExactCurrentHeroActionAndCancelsWithoutRunning() throws Exception {
        Hero previousHero = Dungeon.hero;
        Actor.clear();
        Hero localHero = new Hero();
        Hero otherHero = new Hero();
        RemoteHero remoteHero = new RemoteHero();
        HeroAction.Move currentMove = new HeroAction.Move(37);
        HeroAction.Move staleMove = new HeroAction.Move(38);
        HeroAction.Move remoteMove = new HeroAction.Move(39);
        localHero.curAction = currentMove;
        remoteHero.curAction = remoteMove;
        Dungeon.hero = localHero;

        AtomicBoolean operationRan = new AtomicBoolean(false);
        AtomicReference<Throwable> continuationFailure = new AtomicReference<>();
        AtomicReference<Throwable> finalizerFailure = new AtomicReference<>();
        AtomicReference<Thread> continuationThread = new AtomicReference<>();
        AtomicReference<Thread> finalizerThread = new AtomicReference<>();
        CountDownLatch continuationRan = new CountDownLatch(1);
        CountDownLatch finalizerRan = new CountDownLatch(1);
        CountDownLatch actorHandoffFinished = new CountDownLatch(1);
        AtomicReference<Throwable> actorThreadFailure = new AtomicReference<>();
        QueuedExecutor renderDispatcher = new QueuedExecutor();

        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            try {
                Assert.assertFalse("A different local Hero must not acquire the Dungeon.hero slot",
                        mailbox.submitLocalHeroAsync(otherHero, new HeroAction.Move(40),
                                () -> { operationRan.set(true); return "wrong-hero"; },
                                (value, failure) -> CompletableFuture.completedFuture(null),
                                (value, failure) -> { },
                                failure -> { }));
                Assert.assertFalse("A stale Move object must not bind to the current action by destination alone",
                        mailbox.submitLocalHeroAsync(localHero, staleMove,
                                () -> { operationRan.set(true); return "stale-move"; },
                                (value, failure) -> CompletableFuture.completedFuture(null),
                                (value, failure) -> { },
                                failure -> { }));
                Assert.assertFalse("A RemoteHero must never enter the local-Hero mailbox API",
                        mailbox.submitLocalHeroAsync(remoteHero, remoteMove,
                                () -> { operationRan.set(true); return "remote-hero"; },
                                (value, failure) -> CompletableFuture.completedFuture(null),
                                (value, failure) -> { },
                                failure -> { }));

                Assert.assertTrue("The exact Dungeon.hero and exact current Move action are admitted",
                        mailbox.submitLocalHeroAsync(localHero, currentMove,
                                () -> { operationRan.set(true); return "must-not-run"; },
                                (value, failure) -> CompletableFuture.completedFuture(null),
                                (value, failure) -> {
                                    continuationThread.set(Thread.currentThread());
                                    continuationFailure.set(failure);
                                    continuationRan.countDown();
                                },
                                failure -> {
                                    finalizerThread.set(Thread.currentThread());
                                    finalizerFailure.set(failure);
                                    finalizerRan.countDown();
                                }));
                Assert.assertEquals(1, mailbox.pendingCount());

                // The UI/action owner replaces the action after submission but before the
                // Actor scheduler consumes the pending command. The Native operation must not run.
                localHero.curAction = new HeroAction.Move(41);
                actorThread.post(() -> {
                    try {
                        Assert.assertTrue("Stale action cancellation remains a consumed Actor handoff",
                                mailbox.runForActor(localHero));
                        Assert.assertEquals(1, mailbox.inFlightCount());
                        mailbox.awaitRenderCompletion(localHero);
                    } catch (Throwable failure) {
                        actorThreadFailure.set(failure);
                    } finally {
                        actorHandoffFinished.countDown();
                    }
                });

                Assert.assertTrue("The stale-action continuation must run",
                        continuationRan.await(2, TimeUnit.SECONDS));
                Assert.assertSame(actorThread.thread, continuationThread.get());
                Assert.assertTrue(continuationFailure.get() instanceof java.util.concurrent.CancellationException);
                Assert.assertTrue("The Render finalizer must be queued while the Actor reservation is held",
                        mailbox.inFlightCount() == 1);
                Assert.assertTrue(actorThread.thread.isAlive());

                renderDispatcher.runNext();
                Assert.assertTrue(finalizerRan.await(2, TimeUnit.SECONDS));
                Assert.assertTrue(actorHandoffFinished.await(2, TimeUnit.SECONDS));
                Assert.assertNull(actorThreadFailure.get());
                Assert.assertSame(Thread.currentThread(), finalizerThread.get());
                Assert.assertNull(finalizerFailure.get());
                Assert.assertFalse("A changed Move action must never execute the Native operation",
                        operationRan.get());
                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertEquals(0, mailbox.inFlightCount());
            } finally {
                mailbox.invalidateContext();
            }
        } finally {
            Actor.clear();
            Dungeon.hero = previousHero;
        }
    }
    @Test
    public void actorProcessFinalizesReplacedLocalHeroBeforeSelectingAnotherActor() throws Exception {
        Hero previousHero = Dungeon.hero;
        Actor.clear();
        Actor.resetNativeActorSchedulerFailure();
        Actor.keepActorThreadAlive = true;

        Hero oldHero = new Hero();
        Hero replacementHero = new Hero();
        HeroAction.Move originalMove = new HeroAction.Move(52);
        oldHero.curAction = originalMove;
        Dungeon.hero = oldHero;

        CountDownLatch startScheduler = new CountDownLatch(1);
        CountDownLatch continuationRan = new CountDownLatch(1);
        CountDownLatch finalizerRan = new CountDownLatch(1);
        CountDownLatch otherActorRan = new CountDownLatch(1);
        AtomicBoolean operationRan = new AtomicBoolean(false);
        AtomicBoolean finalizerCompleted = new AtomicBoolean(false);
        AtomicBoolean otherActorSawFinalizer = new AtomicBoolean(false);
        AtomicReference<Throwable> continuationFailure = new AtomicReference<>();
        AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        QueuedExecutor renderDispatcher = new QueuedExecutor();

        Actor otherActor = new Actor() {
            @Override
            public boolean act() {
                otherActorSawFinalizer.set(finalizerCompleted.get());
                otherActorRan.countDown();
                Actor.keepActorThreadAlive = false;
                return true;
            }
        };
        Actor.add(otherActor);

        Thread scheduler = new Thread(() -> {
            try {
                startScheduler.await();
                Actor.process();
            } catch (Throwable failure) {
                schedulerFailure.set(failure);
            }
        }, "NativeActorCommandMailboxTest-ReplacedLocalHero");
        NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(scheduler, renderDispatcher);
        Actor.bindNativeActorCommandMailbox(mailbox);

        try {
            scheduler.start();
            Assert.assertTrue(mailbox.submitLocalHeroAsync(oldHero, originalMove,
                    () -> {
                        operationRan.set(true);
                        return "must-not-run";
                    },
                    (value, failure) -> CompletableFuture.completedFuture(null),
                    (value, failure) -> {
                        continuationFailure.set(failure);
                        continuationRan.countDown();
                    },
                    failure -> {
                        finalizerCompleted.set(true);
                        finalizerRan.countDown();
                    }));

            // The old Hero is no longer Dungeon.hero before Actor.process begins selecting turns.
            Dungeon.hero = replacementHero;
            startScheduler.countDown();

            Assert.assertTrue("Pre-selection stale sweep must cancel the replaced Hero reservation",
                    continuationRan.await(2, TimeUnit.SECONDS));
            Assert.assertTrue(continuationFailure.get() instanceof java.util.concurrent.CancellationException);
            Assert.assertTrue(Actor.processing());
            Assert.assertEquals(1, mailbox.inFlightCount());
            Assert.assertFalse("No other actor may run while the old Host lease awaits Render cleanup",
                    otherActorRan.await(50, TimeUnit.MILLISECONDS));
            Assert.assertFalse(operationRan.get());

            renderDispatcher.runNext();
            Assert.assertTrue(finalizerRan.await(2, TimeUnit.SECONDS));

            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (otherActorRan.getCount() != 0 && System.nanoTime() < deadline) {
                synchronized (scheduler) {
                    scheduler.notifyAll();
                }
                Thread.sleep(2);
            }
            Assert.assertTrue("Another Actor turn resumes only after Render cleanup",
                    otherActorRan.await(100, TimeUnit.MILLISECONDS));
            scheduler.join(2000);

            Assert.assertFalse(scheduler.isAlive());
            Assert.assertTrue(otherActorSawFinalizer.get());
            Assert.assertNull(schedulerFailure.get());
            Assert.assertFalse(operationRan.get());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse(Actor.processing());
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
    public void actorProcessHandsOffInterceptedLocalHeroMoveBeforeSleeping() throws Exception {
        Hero previousHero = Dungeon.hero;
        Actor.clear();
        Actor.resetNativeActorSchedulerFailure();
        Actor.keepActorThreadAlive = true;

        CountDownLatch startScheduler = new CountDownLatch(1);
        CountDownLatch operationRan = new CountDownLatch(1);
        CountDownLatch interceptedActReturnedFalse = new CountDownLatch(1);
        CountDownLatch renderCompletionRan = new CountDownLatch(1);
        CountDownLatch actorContinuationRan = new CountDownLatch(1);
        CountDownLatch renderFinalizerRan = new CountDownLatch(1);
        AtomicInteger interceptedActCount = new AtomicInteger();
        AtomicReference<Thread> operationThread = new AtomicReference<>();
        AtomicReference<Thread> renderCompletionThread = new AtomicReference<>();
        AtomicReference<Thread> actorContinuationThread = new AtomicReference<>();
        AtomicReference<Thread> renderFinalizerThread = new AtomicReference<>();
        AtomicReference<Throwable> renderFinalizerFailure = new AtomicReference<>();
        AtomicBoolean renderFinalizerSawActorContinuation = new AtomicBoolean(false);
        AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        QueuedExecutor renderDispatcher = new QueuedExecutor();

        Hero localHero = new Hero() {
            @Override
            public boolean act() {
                boolean submitted = Actor.submitNativeLocalHeroCommandAsync(
                        this, (HeroAction.Move) curAction,
                        () -> {
                            operationThread.set(Thread.currentThread());
                            operationRan.countDown();
                            return "host-native-move";
                        },
                        (value, failure) -> {
                            renderCompletionThread.set(Thread.currentThread());
                            Assert.assertEquals("host-native-move", value);
                            Assert.assertNull(failure);
                            renderCompletionRan.countDown();
                            return CompletableFuture.completedFuture("render-validated");
                        },
                        (value, failure) -> {
                            actorContinuationThread.set(Thread.currentThread());
                            Assert.assertEquals("host-native-move", value);
                            Assert.assertNull(failure);
                            actorContinuationRan.countDown();
                            Actor.keepActorThreadAlive = false;
                        },
                        failure -> {
                            renderFinalizerThread.set(Thread.currentThread());
                            renderFinalizerSawActorContinuation.set(actorContinuationRan.getCount() == 0);
                            renderFinalizerFailure.set(failure);
                            renderFinalizerRan.countDown();
                        });
                if (!submitted) {
                    throw new IllegalStateException("LOCAL_HERO_MOVE_MAILBOX_SUBMISSION_REJECTED");
                }
                interceptedActCount.incrementAndGet();
                interceptedActReturnedFalse.countDown();
                return false;
            }
        };
        HeroAction.Move moveAction = new HeroAction.Move(37);
        localHero.curAction = moveAction;
        Dungeon.hero = localHero;
        Actor.add(localHero);

        Thread scheduler = new Thread(() -> {
            try {
                startScheduler.await();
                Actor.process();
            } catch (Throwable failure) {
                schedulerFailure.set(failure);
            }
        }, "NativeActorCommandMailboxTest-LocalHero");
        NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(scheduler, renderDispatcher);
        Actor.bindNativeActorCommandMailbox(mailbox);

        try {
            scheduler.start();
            startScheduler.countDown();

            Assert.assertTrue("Hero.act must execute on the Actor thread",
                    interceptedActReturnedFalse.await(2, TimeUnit.SECONDS));
            Assert.assertTrue("Returning false must not bypass the local-Hero handoff",
                    operationRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(scheduler, operationThread.get());
            Assert.assertEquals(1, interceptedActCount.get());
            Assert.assertTrue("The Actor scheduler must remain parked while Render validates",
                    Actor.processing());
            Assert.assertEquals(1, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertTrue(renderCompletionRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(Thread.currentThread(), renderCompletionThread.get());
            Assert.assertFalse(actorContinuationRan.await(50, TimeUnit.MILLISECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());
            Assert.assertTrue(scheduler.isAlive());

            renderDispatcher.runNext();
            Assert.assertTrue("Actor continuation must run on the owner Hero turn",
                    actorContinuationRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(scheduler, actorContinuationThread.get());
            Assert.assertTrue("The Actor thread must stay blocked until its Render finalizer runs",
                    scheduler.isAlive());
            Assert.assertTrue(Actor.processing());
            Assert.assertEquals(1, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertTrue(renderFinalizerRan.await(2, TimeUnit.SECONDS));
            scheduler.join(2000);

            Assert.assertFalse("Actor.process exits only after the Render finalizer completes",
                    scheduler.isAlive());
            Assert.assertNull(schedulerFailure.get());
            Assert.assertSame(Thread.currentThread(), renderFinalizerThread.get());
            Assert.assertTrue(renderFinalizerSawActorContinuation.get());
            Assert.assertNull(renderFinalizerFailure.get());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse(Actor.processing());
            Assert.assertFalse(Actor.hasNativeActorSchedulerFailure());
            Assert.assertSame("The intercepted Hero action must remain owned by the caller",
                    moveAction, localHero.curAction);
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
    public void actorProcessWaitsForRenderAdmissionBeforeLocalHeroPreparation() throws Exception {
        Hero previousHero = Dungeon.hero;
        Actor.clear();
        Actor.resetNativeActorSchedulerFailure();
        Actor.keepActorThreadAlive = true;

        CountDownLatch intercepted = new CountDownLatch(1);
        CountDownLatch admissionRan = new CountDownLatch(1);
        CountDownLatch operationRan = new CountDownLatch(1);
        CountDownLatch renderCompletionRan = new CountDownLatch(1);
        CountDownLatch actorContinuationRan = new CountDownLatch(1);
        CountDownLatch renderFinalizerRan = new CountDownLatch(1);
        AtomicReference<Thread> admissionThread = new AtomicReference<>();
        AtomicReference<Thread> operationThread = new AtomicReference<>();
        AtomicReference<Thread> renderCompletionThread = new AtomicReference<>();
        AtomicReference<Thread> actorContinuationThread = new AtomicReference<>();
        AtomicReference<Thread> renderFinalizerThread = new AtomicReference<>();
        AtomicReference<Throwable> finalizerFailure = new AtomicReference<>();
        AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        QueuedExecutor renderDispatcher = new QueuedExecutor();

        Hero localHero = new Hero() {
            @Override
            public boolean act() {
                boolean submitted = Actor.submitNativeLocalHeroCommandAsyncWithRenderAdmission(
                        this, (HeroAction.Move) curAction,
                        () -> {
                            admissionThread.set(Thread.currentThread());
                            admissionRan.countDown();
                            return CompletableFuture.completedFuture("host-lease-admitted");
                        },
                        () -> {
                            operationThread.set(Thread.currentThread());
                            operationRan.countDown();
                            return "local-move-prepared";
                        },
                        (value, failure) -> {
                            renderCompletionThread.set(Thread.currentThread());
                            Assert.assertEquals("local-move-prepared", value);
                            Assert.assertNull(failure);
                            renderCompletionRan.countDown();
                            return CompletableFuture.completedFuture("authority-committed");
                        },
                        (value, failure) -> {
                            actorContinuationThread.set(Thread.currentThread());
                            Assert.assertEquals("local-move-prepared", value);
                            Assert.assertNull(failure);
                            actorContinuationRan.countDown();
                            Actor.keepActorThreadAlive = false;
                        },
                        failure -> {
                            renderFinalizerThread.set(Thread.currentThread());
                            finalizerFailure.set(failure);
                            renderFinalizerRan.countDown();
                        });
                if (!submitted) throw new IllegalStateException("LOCAL_HERO_RENDER_ADMISSION_SUBMISSION_REJECTED");
                intercepted.countDown();
                return false;
            }
        };
        HeroAction.Move move = new HeroAction.Move(51);
        localHero.curAction = move;
        Dungeon.hero = localHero;
        Actor.add(localHero);

        Thread scheduler = new Thread(() -> {
            try {
                Actor.process();
            } catch (Throwable failure) {
                schedulerFailure.set(failure);
            }
        }, "NativeActorCommandMailboxTest-RenderAdmission");
        NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(scheduler, renderDispatcher);
        Actor.bindNativeActorCommandMailbox(mailbox);

        try {
            scheduler.start();
            Assert.assertTrue("Hero.act must enqueue the exact local Move", intercepted.await(2, TimeUnit.SECONDS));
            Assert.assertTrue("Actor.process must have selected the local Hero", Actor.processing());
            long inFlightDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (mailbox.inFlightCount() != 1 && scheduler.isAlive()
                    && System.nanoTime() < inFlightDeadline) {
                Thread.sleep(1L);
            }
            Assert.assertEquals("The Actor command must be consumed and parked",
                    1, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertTrue("Admission runs on Render", admissionRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(Thread.currentThread(), admissionThread.get());
            Assert.assertFalse("Actor preparation cannot run before admission completion returns through Render",
                    operationRan.await(50, TimeUnit.MILLISECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertTrue("Successful Render admission releases only the owner Actor operation",
                    operationRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(scheduler, operationThread.get());
            Assert.assertTrue(Actor.processing());
            Assert.assertEquals(1, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertTrue("The normal Render authority phase follows Actor preparation",
                    renderCompletionRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(Thread.currentThread(), renderCompletionThread.get());
            Assert.assertFalse(actorContinuationRan.await(50, TimeUnit.MILLISECONDS));
            Assert.assertEquals(1, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertTrue("The owner Actor continuation follows Render authority completion",
                    actorContinuationRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(scheduler, actorContinuationThread.get());
            Assert.assertEquals(1, mailbox.inFlightCount());

            renderDispatcher.runNext();
            Assert.assertTrue("The final Render cleanup is the last handoff",
                    renderFinalizerRan.await(2, TimeUnit.SECONDS));
            Assert.assertSame(Thread.currentThread(), renderFinalizerThread.get());
            Assert.assertNull(finalizerFailure.get());
            scheduler.join(2000);

            Assert.assertFalse("Actor processing may resume only after the finalizer returns", scheduler.isAlive());
            Assert.assertNull(schedulerFailure.get());
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertFalse(Actor.processing());
            Assert.assertFalse(Actor.hasNativeActorSchedulerFailure());
            Assert.assertSame(move, localHero.curAction);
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
    public void localHeroRenderAdmissionFailureSkipsPreparationAndRunsFinalizer() throws Exception {
        Hero previousHero = Dungeon.hero;
        Actor.clear();
        Hero localHero = new Hero();
        HeroAction.Move move = new HeroAction.Move(61);
        localHero.curAction = move;
        Dungeon.hero = localHero;

        AtomicBoolean operationRan = new AtomicBoolean(false);
        AtomicReference<Throwable> continuationFailure = new AtomicReference<>();
        AtomicReference<Throwable> finalizerFailure = new AtomicReference<>();
        CountDownLatch continuationRan = new CountDownLatch(1);
        CountDownLatch finalizerRan = new CountDownLatch(1);
        CountDownLatch actorHandoffFinished = new CountDownLatch(1);
        AtomicReference<Throwable> actorThreadFailure = new AtomicReference<>();
        QueuedExecutor renderDispatcher = new QueuedExecutor();

        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            try {
                Assert.assertTrue(mailbox.submitLocalHeroAsyncWithRenderAdmission(
                        localHero, move, () -> {
                            CompletableFuture<Void> rejected = new CompletableFuture<>();
                            rejected.completeExceptionally(new IllegalStateException("HOST_ADMISSION_REJECTED"));
                            return rejected;
                        },
                        () -> { operationRan.set(true); return "must-not-run"; },
                        (value, failure) -> CompletableFuture.completedFuture(null),
                        (value, failure) -> {
                            continuationFailure.set(failure);
                            continuationRan.countDown();
                        },
                        failure -> {
                            finalizerFailure.set(failure);
                            finalizerRan.countDown();
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(localHero));
                        Assert.assertEquals(1, mailbox.inFlightCount());
                        mailbox.awaitRenderCompletion(localHero);
                    } catch (Throwable failure) {
                        actorThreadFailure.set(failure);
                    } finally {
                        actorHandoffFinished.countDown();
                    }
                });

                renderDispatcher.runNext();
                Assert.assertFalse("The native operation must not start while admission is pending",
                        operationRan.get());
                renderDispatcher.runNext();
                Assert.assertTrue("Rejected admission must return to the Actor continuation",
                        continuationRan.await(2, TimeUnit.SECONDS));
                Assert.assertNotNull(continuationFailure.get());
                Assert.assertTrue(continuationFailure.get().toString().contains("HOST_ADMISSION_REJECTED"));
                Assert.assertFalse(operationRan.get());
                Assert.assertEquals(1, mailbox.inFlightCount());
                Assert.assertEquals(0, localHero.pos);

                renderDispatcher.runNext();
                Assert.assertTrue("Resource finalizer must still run after admission rejection",
                        finalizerRan.await(2, TimeUnit.SECONDS));
                Assert.assertNull(finalizerFailure.get());
                Assert.assertTrue("The Actor continuation must return after the Render finalizer",
                        actorHandoffFinished.await(2, TimeUnit.SECONDS));
                Assert.assertNull(actorThreadFailure.get());
                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertEquals(0, mailbox.inFlightCount());
                Assert.assertSame(move, localHero.curAction);
            } finally {
                mailbox.invalidateContext();
            }
        } finally {
            Actor.clear();
            Dungeon.hero = previousHero;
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

    @Test
    public void actorSubmissionFacadeDelegatesToBoundMailbox() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicReference<Thread> operationThread = new AtomicReference<>();
            AtomicReference<Thread> completionThread = new AtomicReference<>();
            AtomicReference<Throwable> completionFailure = new AtomicReference<>();
            AtomicReference<String> result = new AtomicReference<>();
            AtomicBoolean consumed = new AtomicBoolean(false);

            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue("Actor facade must submit to the currently bound mailbox",
                        Actor.submitNativeActorCommand(actor, () -> {
                            operationThread.set(Thread.currentThread());
                            return "actor-facade-result";
                        }, (value, failure) -> {
                            completionThread.set(Thread.currentThread());
                            completionFailure.set(failure);
                            if (failure == null) result.set(value);
                        }));

                actorThread.run(() -> consumed.set(mailbox.runForActor(actor)));

                Assert.assertTrue("The matching RemoteHero scheduler turn must consume the command",
                        consumed.get());
                Assert.assertSame("The facade operation must stay on the owner Actor thread",
                        actorThread.thread, operationThread.get());
                Assert.assertEquals(1, mailbox.inFlightCount());

                renderDispatcher.runNext();

                Assert.assertSame("Completion must be dispatched through the configured Render executor",
                        Thread.currentThread(), completionThread.get());
                Assert.assertNull(completionFailure.get());
                Assert.assertEquals("actor-facade-result", result.get());
                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertEquals(0, mailbox.inFlightCount());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }

    @Test
    public void asyncActorFacadeKeepsReservationUntilAuthorityReplyAndActorContinuation() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            CompletableFuture<Void> authorityReply = new CompletableFuture<>();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorContinuationFinished = new CountDownLatch(1);
            AtomicReference<Thread> operationThread = new AtomicReference<>();
            AtomicReference<Thread> renderThread = new AtomicReference<>();
            AtomicReference<Thread> continuationThread = new AtomicReference<>();
            AtomicReference<Throwable> continuationFailure = new AtomicReference<>();
            AtomicInteger reservationDuringRender = new AtomicInteger(-1);
            AtomicInteger reservationDuringContinuation = new AtomicInteger(-1);

            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(Actor.submitNativeActorCommandAsync(actor, () -> {
                    operationThread.set(Thread.currentThread());
                    return "prepared-native-move";
                }, (value, failure) -> {
                    renderThread.set(Thread.currentThread());
                    Assert.assertEquals("prepared-native-move", value);
                    Assert.assertNull(failure);
                    reservationDuringRender.set(mailbox.inFlightCount());
                    return authorityReply;
                }, (value, failure) -> {
                    continuationThread.set(Thread.currentThread());
                    continuationFailure.set(failure);
                    reservationDuringContinuation.set(mailbox.inFlightCount());
                }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(actor));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(actor);
                    } catch (Throwable failure) {
                        continuationFailure.compareAndSet(null, failure);
                    } finally {
                        actorContinuationFinished.countDown();
                    }
                });

                Assert.assertTrue("Actor command must be consumed",
                        commandConsumed.await(2, TimeUnit.SECONDS));
                Assert.assertSame(actorThread.thread, operationThread.get());
                Assert.assertEquals(1, mailbox.inFlightCount());

                renderDispatcher.runNext();
                Assert.assertSame(Thread.currentThread(), renderThread.get());
                Assert.assertEquals("The authority request must keep the RemoteHero reserved",
                        1, reservationDuringRender.get());
                Assert.assertEquals(1, mailbox.inFlightCount());
                Assert.assertFalse("A second command cannot overtake an in-flight authority request",
                        mailbox.submit(actor, () -> "overlap",
                                (value, failure) -> Assert.fail("Overlapping command must be rejected")));

                Assert.assertFalse("Actor continuation must wait for the authority reply",
                        actorContinuationFinished.await(100, TimeUnit.MILLISECONDS));
                authorityReply.complete(null);
                renderDispatcher.runNext();

                Assert.assertTrue("The authority reply must release the Actor continuation",
                        actorContinuationFinished.await(2, TimeUnit.SECONDS));
                Assert.assertSame(actorThread.thread, continuationThread.get());
                Assert.assertEquals(1, reservationDuringContinuation.get());
                Assert.assertNull(continuationFailure.get());
                Assert.assertEquals(0, mailbox.inFlightCount());
                Assert.assertFalse(mailbox.isClosed());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }


    @Test
    public void asyncRenderFinalizerRunsAfterActorContinuationBeforeReservationRelease() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorFinished = new CountDownLatch(1);
            AtomicBoolean actorContinuationCompleted = new AtomicBoolean(false);
            AtomicBoolean finalizerSawActorContinuation = new AtomicBoolean(false);
            AtomicInteger reservationDuringFinalizer = new AtomicInteger(-1);
            AtomicReference<Thread> finalizerThread = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();
            AtomicReference<Throwable> finalizerInputFailure = new AtomicReference<>();

            try {
                Assert.assertTrue(mailbox.submitAsync(actor, () -> "prepared",
                        (value, failure) -> CompletableFuture.completedFuture(null),
                        (value, failure) -> {
                            Assert.assertNull(failure);
                            Assert.assertEquals("prepared", value);
                            actorContinuationCompleted.set(true);
                        },
                        failure -> {
                            finalizerThread.set(Thread.currentThread());
                            finalizerInputFailure.set(failure);
                            finalizerSawActorContinuation.set(actorContinuationCompleted.get());
                            reservationDuringFinalizer.set(mailbox.inFlightCount());
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(actor));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(actor);
                    } catch (Throwable failure) {
                        actorFailure.set(failure);
                    } finally {
                        actorFinished.countDown();
                    }
                });

                Assert.assertTrue(commandConsumed.await(2, TimeUnit.SECONDS));
                renderDispatcher.runNext(); // begin the asynchronous render phase
                renderDispatcher.runNext(); // return the asynchronous result to Actor
                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                while (renderDispatcher.size() == 0 && System.nanoTime() < deadline) {
                    Thread.sleep(2);
                }
                Assert.assertEquals("Actor continuation must enqueue a Render finalizer",
                        1, renderDispatcher.size());
                Assert.assertFalse("Actor scheduler must remain held until finalizer completion",
                        actorFinished.await(100, TimeUnit.MILLISECONDS));
                Assert.assertEquals(1, mailbox.inFlightCount());

                renderDispatcher.runNext();

                Assert.assertTrue(actorFinished.await(2, TimeUnit.SECONDS));
                Assert.assertNull(actorFailure.get());
                Assert.assertSame(Thread.currentThread(), finalizerThread.get());
                Assert.assertTrue(finalizerSawActorContinuation.get());
                Assert.assertNull(finalizerInputFailure.get());
                Assert.assertEquals(1, reservationDuringFinalizer.get());
                Assert.assertEquals(0, mailbox.inFlightCount());
                Assert.assertFalse(mailbox.isClosed());
            } finally {
                mailbox.close();
            }
        }
    }

    @Test
    public void asyncRenderFinalizerReceivesActorContinuationFailureBeforeTerminalStop() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            CountDownLatch commandConsumed = new CountDownLatch(1);
            CountDownLatch actorFinished = new CountDownLatch(1);
            AtomicReference<Throwable> finalizerInputFailure = new AtomicReference<>();
            AtomicReference<Throwable> actorFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submitAsync(actor, () -> "prepared",
                    (value, failure) -> CompletableFuture.completedFuture(null),
                    (value, failure) -> {
                        throw new IllegalStateException("actor-rollback-failed");
                    },
                    failure -> finalizerInputFailure.set(failure)));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    commandConsumed.countDown();
                    mailbox.awaitRenderCompletion(actor);
                } catch (Throwable failure) {
                    actorFailure.set(failure);
                } finally {
                    actorFinished.countDown();
                }
            });

            Assert.assertTrue(commandConsumed.await(2, TimeUnit.SECONDS));
            renderDispatcher.runNext();
            renderDispatcher.runNext();
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (renderDispatcher.size() == 0 && System.nanoTime() < deadline) {
                Thread.sleep(2);
            }
            renderDispatcher.runNext();

            Assert.assertTrue(actorFinished.await(2, TimeUnit.SECONDS));
            Assert.assertTrue(finalizerInputFailure.get() instanceof IllegalStateException);
            Assert.assertEquals("actor-rollback-failed", finalizerInputFailure.get().getMessage());
            Assert.assertTrue(actorFailure.get() instanceof IllegalStateException);
            Assert.assertTrue("Actor continuation failure must remain terminal", mailbox.isClosed());
            mailbox.close();
        }
    }

    @Test
    public void pendingAsyncInvalidationRunsOnlyTheRenderResourceFinalizer() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            AtomicBoolean operationCalled = new AtomicBoolean(false);
            AtomicBoolean renderCompletionCalled = new AtomicBoolean(false);
            AtomicBoolean actorContinuationCalled = new AtomicBoolean(false);
            AtomicBoolean finalizerCalled = new AtomicBoolean(false);
            AtomicReference<Throwable> finalizerCause = new AtomicReference<>();
            AtomicReference<Thread> finalizerThread = new AtomicReference<>();

            Assert.assertTrue(mailbox.submitAsync(actor, () -> {
                operationCalled.set(true);
                return "never-started";
            }, (value, failure) -> {
                renderCompletionCalled.set(true);
                return CompletableFuture.completedFuture(null);
            }, (value, failure) -> actorContinuationCalled.set(true), failure -> {
                finalizerCalled.set(true);
                finalizerCause.set(failure);
                finalizerThread.set(Thread.currentThread());
            }));

            Assert.assertEquals(1, mailbox.pendingCount());
            mailbox.invalidateContext();

            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertFalse(operationCalled.get());
            Assert.assertFalse(renderCompletionCalled.get());
            Assert.assertFalse(actorContinuationCalled.get());
            Assert.assertFalse(finalizerCalled.get());
            Assert.assertEquals("Only the resource finalizer is dispatched after invalidation",
                    1, renderDispatcher.size());

            renderDispatcher.runNext();

            Assert.assertTrue(finalizerCalled.get());
            Assert.assertTrue(finalizerCause.get() instanceof java.util.concurrent.CancellationException);
            Assert.assertSame(Thread.currentThread(), finalizerThread.get());
            Assert.assertEquals(0, mailbox.inFlightCount());
            Assert.assertTrue(mailbox.isClosed());
            mailbox.close();
        }
    }

    @Test
    public void asyncAuthorityTimeoutReturnsToActorContinuationWithoutTerminalMailboxFailure() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher);
            RemoteHero actor = new RemoteHero();
            CompletableFuture<Void> authorityReply = new CompletableFuture<>();
            CountDownLatch continuationFinished = new CountDownLatch(1);
            AtomicReference<Throwable> continuationFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submitAsync(actor, () -> "prepared",
                    (value, failure) -> authorityReply,
                    (value, failure) -> {
                        continuationFailure.set(failure);
                        continuationFinished.countDown();
                    }));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    mailbox.awaitRenderCompletion(actor);
                } catch (Throwable failure) {
                    continuationFailure.compareAndSet(null, failure);
                    continuationFinished.countDown();
                }
            });

            renderDispatcher.runNext();
            Assert.assertEquals(1, mailbox.inFlightCount());
            authorityReply.completeExceptionally(new TimeoutException("authority-timeout"));
            renderDispatcher.runNext();

            Assert.assertTrue(continuationFinished.await(2, TimeUnit.SECONDS));
            Assert.assertTrue(continuationFailure.get() instanceof TimeoutException);
            Assert.assertFalse("A recoverable authority timeout must not terminally close the mailbox",
                    mailbox.isClosed());
            long releaseDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (mailbox.inFlightCount() != 0 && System.nanoTime() < releaseDeadline) {
                Thread.sleep(1L);
            }
            Assert.assertEquals("The Actor reservation releases after the continuation returns",
                    0, mailbox.inFlightCount());
            mailbox.close();
        }
    }

    @Test
    public void asyncAuthorityLateReplyAfterContextInvalidationCannotReopenMailboxReservation() throws Exception {
        QueuedExecutor renderDispatcher = new QueuedExecutor();
        AtomicBoolean contextValid = new AtomicBoolean(true);
        try (ActorThreadHarness actorThread = new ActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderDispatcher, contextValid::get);
            RemoteHero actor = new RemoteHero();
            CompletableFuture<Void> authorityReply = new CompletableFuture<>();
            CountDownLatch continuationFinished = new CountDownLatch(1);
            AtomicReference<Throwable> continuationFailure = new AtomicReference<>();

            Assert.assertTrue(mailbox.submitAsync(actor, () -> "prepared",
                    (value, failure) -> authorityReply,
                    (value, failure) -> {
                        continuationFailure.set(failure);
                        continuationFinished.countDown();
                    }));

            actorThread.post(() -> {
                try {
                    Assert.assertTrue(mailbox.runForActor(actor));
                    mailbox.awaitRenderCompletion(actor);
                } catch (Throwable failure) {
                    continuationFailure.compareAndSet(null, failure);
                    continuationFinished.countDown();
                }
            });

            renderDispatcher.runNext();
            Assert.assertEquals(1, mailbox.inFlightCount());
            contextValid.set(false);
            mailbox.invalidateContext();

            Assert.assertTrue("Invalidation must wake the owner Actor for rollback",
                    continuationFinished.await(2, TimeUnit.SECONDS));
            Assert.assertTrue(continuationFailure.get() instanceof java.util.concurrent.CancellationException);
            long releaseDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (mailbox.inFlightCount() != 0 && System.nanoTime() < releaseDeadline) {
                Thread.sleep(1L);
            }
            Assert.assertEquals(0, mailbox.inFlightCount());

            authorityReply.complete(null);
            renderDispatcher.runNext();
            Assert.assertEquals("A late authority reply cannot recreate the in-flight reservation",
                    0, mailbox.inFlightCount());
            Assert.assertTrue(mailbox.isClosed());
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