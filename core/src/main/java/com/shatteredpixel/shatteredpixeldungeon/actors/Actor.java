/*
 * Pixel Dungeon
 * Copyright (C) 2012-2015 Oleg Dolya
 *
 * Shattered Pixel Dungeon
 * Copyright (C) 2014-2026 Evan Debenham
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>
 */

package com.shatteredpixel.shatteredpixeldungeon.actors;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.levels.VaultLevel;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerManager;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeActorCommandMailbox;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeHeroBuffTickPublisher;
import com.watabou.noosa.Game;
import com.watabou.utils.Bundlable;
import com.watabou.utils.Bundle;
import com.watabou.utils.SparseArray;

import java.util.HashSet;

public abstract class Actor implements Bundlable {

	public static final float TICK	= 1f;

	private float time;

	private int id = 0;

	// True only while a multiplayer snapshot restores native object state into this local actor.
	private boolean preserveRuntimeIdentityOnRestore;

	//default priority values for general actor categories
	//note that some specific actors pick more specific values
	//e.g. a buff acting before all normal buffs might have priority BUFF_PRIO + 1
	protected static final int VFX_PRIO    = 100;   //visual effects take priority
	protected static final int HERO_PRIO   = 0;     //positive is before hero, negative after
	protected static final int BLOB_PRIO   = -10;   //blobs act after hero, before mobs
	protected static final int MOB_PRIO    = -20;   //mobs act between buffs and blobs
	protected static final int BUFF_PRIO   = -30;   //buffs act last in a turn
	private static final int   DEFAULT     = -100;  //if no priority is given, act after all else

	//used to determine what order actors act in if their time is equal. Higher values act earlier.
	protected int actPriority = DEFAULT;

	protected abstract boolean act();

	//Always spends exactly the specified amount of time, regardless of time-influencing factors
	protected void spendConstant( float time ){
		this.time += time;
		//if time is very close to a whole number, round to a whole number to fix errors
		float ex = Math.abs(this.time % 1f);
		if (ex < .001f){
			this.time = Math.round(this.time);
		}
	}

	//sends time, but the amount can be influenced
	protected void spend( float time ) {
		spendConstant( time );
	}

	public void spendToWhole(){
		time = (float)Math.ceil(time);
	}

	protected void postpone( float time ) {
		if (this.time < now + time) {
			this.time = now + time;
			//if time is very close to a whole number, round to a whole number to fix errors
			float ex = Math.abs(this.time % 1f);
			if (ex < .001f){
				this.time = Math.round(this.time);
			}
		}
	}

	public float cooldown() {
		return time - now;
	}

	public void clearTime() {
		spendConstant(-Actor.now());
		if (this instanceof Char){
			for (Buff b : ((Char) this).buffs()){
				b.spendConstant(-Actor.now());
			}
		}
	}

	public void timeToNow() {
		time = now;
	}

	/** Rebase an authoritative remaining turn delay onto this device's local actor clock. */
	public void restoreMultiplayerCooldown(float remaining) {
		time = now + Math.max(0f, remaining);
	}

	protected void diactivate() {
		time = Float.MAX_VALUE;
	}

	protected void onAdd() {}

	protected void onRemove() {}

	private static final String TIME    = "time";
	private static final String ID      = "id";

	@Override
	public void storeInBundle( Bundle bundle ) {
		bundle.put( TIME, time );
		bundle.put( ID, id );
	}

	/**
	 * Restores native fields from an authoritative bundle while retaining this device's Actor ID.
	 * Snapshot entity identity belongs to the server; scheduler IDs remain local. Keeping the
	 * existing registry entry in place also prevents an incoming buff from stealing this ID.
	 */
	public final void restoreFromBundlePreservingRuntimeIdentity(Bundle bundle) {
		if (bundle == null) throw new IllegalArgumentException("Missing native actor bundle");
		synchronized (Actor.class) {
			int localId = id();
			Actor registered = ids.get(localId);
			if (all.contains(this) && registered != this) {
				throw new IllegalStateException("Local Actor registry lost the actor being restored");
			}
			preserveRuntimeIdentityOnRestore = true;
			try {
				restoreFromBundle(bundle);
			} finally {
				preserveRuntimeIdentityOnRestore = false;
				id = localId;
				if (all.contains(this)) {
					Actor mapped = ids.get(localId);
					if (mapped == null) ids.put(localId, this);
					else if (mapped != this) throw new IllegalStateException("Local Actor ID was reassigned during native restore");
					if (this instanceof Char) chars.add((Char)this);
				}
			}
		}
	}

	@Override
	public void restoreFromBundle( Bundle bundle ) {
		time = bundle.getFloat( TIME );
		if (!preserveRuntimeIdentityOnRestore) {
			int incomingID = bundle.getInt( ID );
			if (Actor.findById(incomingID) == null){
				id = incomingID;
			} else {
				id = nextID++;
			}
		}
	}

	public int id() {
		if (id > 0) {
			return id;
		} else {
			return (id = nextID++);
		}
	}

	// **********************
	// *** Static members ***
	// **********************

	private static HashSet<Actor> all = new HashSet<>();
	private static HashSet<Char> chars = new HashSet<>();
	private static volatile Actor current;
    private static volatile Thread actorProcessingThread;
	private static volatile Actor pendingMultiplayerSharedActorResult;

    private static volatile NativeActorCommandMailbox nativeActorCommandMailbox;
    private static volatile IllegalStateException nativeActorSchedulerFailure;

	private static SparseArray<Actor> ids = new SparseArray<>();
	private static int nextID = 1;

	private static float now = 0;

	public static float now(){
		return now;
	}

	public static synchronized void clear() {

		now = 0;
		pendingMultiplayerSharedActorResult = null;

		all.clear();
		chars.clear();

		ids.clear();
	}

	public static synchronized void fixTime() {

		if (all.isEmpty()) return;

		float min = Float.MAX_VALUE;
		for (Actor a : all) {
			if (a.time < min) {
				min = a.time;
			}
		}

		//Only pull everything back by whole numbers
		//So that turns always align with a whole number
		min = (int)min;
		for (Actor a : all) {
			a.time -= min;
		}

		if (Dungeon.hero != null && all.contains( Dungeon.hero ) && !(Dungeon.level instanceof VaultLevel)) {
			Statistics.duration += min;
		}
		now -= min;
	}

	public static void init() {

		add( Dungeon.hero );

		for (Mob mob : Dungeon.level.mobs) {
			add( mob );
		}

		//mobs need to remember their targets after every actor is added
		for (Mob mob : Dungeon.level.mobs) {
			mob.restoreEnemy();
		}

		for (Blob blob : Dungeon.level.blobs.values()) {
			add( blob );
		}

		current = null;
	}

	private static final String NEXTID = "nextid";

	public static void storeNextID( Bundle bundle){
		bundle.put( NEXTID, nextID );
	}

	public static void restoreNextID( Bundle bundle){
		nextID = bundle.getInt( NEXTID );
	}

	public static void resetNextID(){
		nextID = 1;
	}

	/*protected*/public void next() {
		if (current == this) {
			current = null;
		}
		publishDeferredMultiplayerSharedActorResult(this);
	}

	public static void bindNativeActorCommandMailbox(NativeActorCommandMailbox mailbox) {
        nativeActorCommandMailbox = mailbox;
    }

    /**
     * Queues a native operation for the exact RemoteHero scheduler turn.
     * The mailbox keeps Actor scheduling paused until the render-thread completion returns.
     */
    public static <T> boolean submitNativeActorCommand(
            RemoteHero actor,
            java.util.concurrent.Callable<T> operation,
            java.util.function.BiConsumer<? super T, ? super Throwable> completion) {
        NativeActorCommandMailbox mailbox = nativeActorCommandMailbox;
        return mailbox != null && mailbox.submit(actor, operation, completion);
    }

    /**
     * Queues a native operation with an owner-Actor-thread continuation after Render validation.
     * The mailbox keeps the per-RemoteHero reservation until that continuation returns.
     */
    public static <T> boolean submitNativeActorCommand(
            RemoteHero actor,
            java.util.concurrent.Callable<T> operation,
            java.util.function.BiConsumer<? super T, ? super Throwable> completion,
            java.util.function.BiConsumer<? super T, ? super Throwable> actorContinuation) {
        NativeActorCommandMailbox mailbox = nativeActorCommandMailbox;
        return mailbox != null && mailbox.submit(actor, operation, completion, actorContinuation);
    }
    /**
     * Queues an Actor-owned operation whose Render phase completes asynchronously.
     * The per-hero reservation remains held until the returned CompletionStage completes
     * and the owner Actor continuation has finished.
     */
    public static <T> boolean submitNativeActorCommandAsync(
            RemoteHero actor,
            java.util.concurrent.Callable<T> operation,
            NativeActorCommandMailbox.AsyncRenderCompletion<? super T> renderCompletion,
            java.util.function.BiConsumer<? super T, ? super Throwable> actorContinuation) {
        NativeActorCommandMailbox mailbox = nativeActorCommandMailbox;
        return mailbox != null && mailbox.submitAsync(actor, operation, renderCompletion, actorContinuation);
    }

    /**
     * Queues an asynchronous Actor command with a final Render-thread handoff after the
     * Actor continuation has completed. The scheduler remains held until that finalizer returns.
     */
    public static <T> boolean submitNativeActorCommandAsync(
            RemoteHero actor,
            java.util.concurrent.Callable<T> operation,
            NativeActorCommandMailbox.AsyncRenderCompletion<? super T> renderCompletion,
            java.util.function.BiConsumer<? super T, ? super Throwable> actorContinuation,
            NativeActorCommandMailbox.RenderFinalizer renderFinalizer) {
        NativeActorCommandMailbox mailbox = nativeActorCommandMailbox;
        return mailbox != null && mailbox.submitAsync(
                actor, operation, renderCompletion, actorContinuation, renderFinalizer);
    }

    /**
     * Queues one asynchronous Host-local MOVE for the exact current Dungeon.hero turn.
     * The mailbox rechecks actor/action identity before running and requires a Render
     * finalizer for lease cleanup. This does not itself mutate the Hero or world.
     */
    public static <T> boolean submitNativeLocalHeroCommandAsync(
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero actor,
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move moveAction,
            java.util.concurrent.Callable<T> operation,
            NativeActorCommandMailbox.AsyncRenderCompletion<? super T> renderCompletion,
            java.util.function.BiConsumer<? super T, ? super Throwable> actorContinuation,
            NativeActorCommandMailbox.RenderFinalizer renderFinalizer) {
        NativeActorCommandMailbox mailbox = nativeActorCommandMailbox;
        return mailbox != null && mailbox.submitLocalHeroAsync(
                actor, moveAction, operation, renderCompletion, actorContinuation, renderFinalizer);
    }
    /** Queues a local Hero command with Render admission before Actor-thread preparation. */
    public static <T> boolean submitNativeLocalHeroCommandAsyncWithRenderAdmission(
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero actor,
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move moveAction,
            NativeActorCommandMailbox.AsyncRenderAdmission renderAdmission,
            java.util.concurrent.Callable<T> operation,
            NativeActorCommandMailbox.AsyncRenderCompletion<? super T> renderCompletion,
            java.util.function.BiConsumer<? super T, ? super Throwable> actorContinuation,
            NativeActorCommandMailbox.RenderFinalizer renderFinalizer) {
        NativeActorCommandMailbox mailbox = nativeActorCommandMailbox;
        return mailbox != null && mailbox.submitLocalHeroAsyncWithRenderAdmission(
                actor, moveAction, renderAdmission, operation, renderCompletion,
                actorContinuation, renderFinalizer);
    }

    public static boolean hasNativeActorSchedulerFailure() {
        return nativeActorSchedulerFailure != null;
    }

    public static void resetNativeActorSchedulerFailure() {
        nativeActorSchedulerFailure = null;
    }

    private static void stopNativeActorScheduler(IllegalStateException failure) {
        keepActorThreadAlive = false;
        current = null;
        if (!"NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED".equals(failure.getMessage())) {
            nativeActorSchedulerFailure = failure;
        }
    }

    public static boolean processing(){
		return current != null;
	}
    /** True only while the exact actor is executing on its owning Actor.process thread. */
    public static boolean isCurrentActorTurn(Actor actor) {
        return actor != null && current == actor
                && actorProcessingThread == Thread.currentThread();
    }

    /**
     * Spends action time without yielding the Actor scheduler. Native MOVE uses this while
     * its mailbox owns the current turn; unlike spendAndNext(), it never calls next().
     */
    public final void spendNativeActorTime(float time) {
        if (!Float.isFinite(time) || time <= 0f) {
            throw new IllegalArgumentException("NATIVE_ACTOR_ACTION_COST_INVALID");
        }
        if (!isCurrentActorTurn(this)) {
            throw new IllegalStateException("NATIVE_ACTOR_ACTION_COST_WRONG_TURN");
        }
        spend(time);
    }

    /** Restores an exact Actor-clock remainder while its own scheduler turn is held. */
    public final void restoreNativeActorCooldown(float remaining) {
        if (!Float.isFinite(remaining)) {
            throw new IllegalArgumentException("NATIVE_ACTOR_COOLDOWN_INVALID");
        }
        if (!isCurrentActorTurn(this)) {
            throw new IllegalStateException("NATIVE_ACTOR_COOLDOWN_WRONG_TURN");
        }
        time = now + remaining;
        if (Float.floatToIntBits(cooldown()) != Float.floatToIntBits(remaining)) {
            throw new IllegalStateException("NATIVE_ACTOR_COOLDOWN_RESTORE_MISMATCH");
        }
    }

	public static int curActorPriority() {
		return current != null ? current.actPriority : HERO_PRIO;
	}

	public static boolean keepActorThreadAlive = true;

    /**
     * Shared native-world actors execute on the level publisher only. Other clients retain
     * these actors for collision/FOV and snapshot reconciliation, but do not run a second AI.
     */
    public static boolean isMultiplayerSharedActor(Actor actor) {
        if (actor == null) return false;
        if (actor instanceof Mob || actor instanceof Blob) return true;
        if (actor instanceof Buff && ((Buff) actor).target instanceof Mob) return true;
        // Level.MobSpawner is private; identify its native type without duplicating its implementation.
        return "MobSpawner".equals(actor.getClass().getSimpleName());
    }

    public static boolean shouldSkipMultiplayerSharedActor(Actor actor) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isMultiplayerActive()) return false;
        // Do not let a destination Hero issue another action while the server is waiting
        // for every living peer's native destination floor and Hero state.
        if (manager.isFloorTransitionPending() && actor == Dungeon.hero) return true;
        // Remote Hero Buffs are presentation replicas; their owner publishes the native tick.
        if (actor instanceof Buff && ((Buff) actor).target
                instanceof com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero) return true;
        return isMultiplayerSharedActor(actor) && !manager.isLevelPublisher();
    }

    /** Only publish shared state after the original native action has resolved. */
    public static boolean shouldPublishMultiplayerSharedActorResult(Actor actor) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isMultiplayerActive() || !manager.isLevelPublisher()
                || !isMultiplayerSharedActor(actor)) return false;
        return !(actor instanceof Mob) || !((Mob) actor).multiplayerAttackAwaitingCompletion();
    }

    /** Defers a shared turn when the original engine act() returns false for a later callback. */
    public static synchronized void deferMultiplayerSharedActorResult(Actor actor) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isMultiplayerActive() || !manager.isLevelPublisher()
                || !isMultiplayerSharedActor(actor)) return;
        if (pendingMultiplayerSharedActorResult == null || pendingMultiplayerSharedActorResult == actor) {
            pendingMultiplayerSharedActorResult = actor;
        }
    }

    private static void publishDeferredMultiplayerSharedActorResult(Actor actor) {
        boolean publish = false;
        synchronized (Actor.class) {
            if (pendingMultiplayerSharedActorResult == actor) {
                pendingMultiplayerSharedActorResult = null;
                publish = true;
            }
        }
        if (publish && shouldPublishMultiplayerSharedActorResult(actor)) {
            MultiplayerManager.getInstance().publishNativeWorldActorResult(actor);
        }
    }

    public static void process() {

        final Thread processThread = Thread.currentThread();
        actorProcessingThread = processThread;
        final NativeActorCommandMailbox actorCommandMailbox = nativeActorCommandMailbox;
        Actor awaitingNativeCommandCompletion = null;
        boolean interrupted = false;

        try {
            do {
                boolean doNext = false;
                boolean completedMailboxTurn = false;

                if (keepActorThreadAlive && actorCommandMailbox != null) {
                    try {
                        actorCommandMailbox.checkHealthy();
                        if (awaitingNativeCommandCompletion != null) {
                            current = awaitingNativeCommandCompletion;
                            actorCommandMailbox.awaitRenderCompletion(awaitingNativeCommandCompletion);
                            awaitingNativeCommandCompletion = null;
                            current = null;
                            completedMailboxTurn = true;
                        } else {
                            Actor staleLocalHeroCommand = actorCommandMailbox.consumeStaleLocalHeroCommand();
                            if (staleLocalHeroCommand != null) {
                                awaitingNativeCommandCompletion = staleLocalHeroCommand;
                                current = staleLocalHeroCommand;
                                actorCommandMailbox.awaitRenderCompletion(staleLocalHeroCommand);
                                awaitingNativeCommandCompletion = null;
                                current = null;
                                completedMailboxTurn = true;
                            }
                        }
                    } catch (InterruptedException waitInterrupted) {
                        Thread.interrupted();
                    } catch (IllegalStateException mailboxFailure) {
                        stopNativeActorScheduler(mailboxFailure);
                        awaitingNativeCommandCompletion = null;
                        current = null;
                    }
                }

                if (keepActorThreadAlive && awaitingNativeCommandCompletion == null
                        && !completedMailboxTurn && !interrupted
                        && (Game.instance == null || !Game.switchingScene())) {
                    current = null;
                    float earliest = Float.MAX_VALUE;
                    synchronized (Actor.class) {
                        for (Actor actor : all) {
                            if (shouldSkipMultiplayerSharedActor(actor)) continue;
                            if (actor.time < earliest
                                    || actor.time == earliest
                                    && (current == null || actor.actPriority > current.actPriority)) {
                                earliest = actor.time;
                                current = actor;
                            }
                        }
                    }
                } else if (awaitingNativeCommandCompletion != null) {
                    current = awaitingNativeCommandCompletion;
                }

                if (keepActorThreadAlive && awaitingNativeCommandCompletion == null
                        && !completedMailboxTurn && current != null) {
                    now = current.time;
                    Actor acting = current;

                    if (acting instanceof Char && ((Char) acting).sprite != null) {
                        try {
                            synchronized (((Char) acting).sprite) {
                                if (((Char) acting).sprite.isMoving) {
                                    ((Char) acting).sprite.wait();
                                }
                            }
                        } catch (InterruptedException e) {
                            interrupted = true;
                        }
                    }

                    interrupted = interrupted || Thread.interrupted();
                    if (interrupted) {
                        doNext = false;
                        current = null;
                    } else {
                        NativeHeroBuffTickPublisher.TickCapture heroBuffTick =
                                NativeHeroBuffTickPublisher.capture(acting);
                        try {
                            doNext = acting.act();
                        } catch (RuntimeException | Error actorFailure) {
                            NativeHeroBuffTickPublisher.abort(heroBuffTick);
                            throw actorFailure;
                        }
                        if (heroBuffTick != null) NativeHeroBuffTickPublisher.publish(heroBuffTick);

                        if (doNext) {
                            if (shouldPublishMultiplayerSharedActorResult(acting)) {
                                MultiplayerManager.getInstance().publishNativeWorldActorResult(acting);
                            }
                        } else {
                            deferMultiplayerSharedActorResult(acting);
                        }

                        if (doNext && (Dungeon.hero == null || !Dungeon.hero.isAlive())) {
                            doNext = false;
                            current = null;
                        }

                        if (doNext && keepActorThreadAlive && actorCommandMailbox != null
                                && acting instanceof RemoteHero) {
                            RemoteHero remoteHero = (RemoteHero) acting;
                            try {
                                if (actorCommandMailbox.runForActor(remoteHero)) {
                                    awaitingNativeCommandCompletion = remoteHero;
                                    current = remoteHero;
                                    actorCommandMailbox.awaitRenderCompletion(remoteHero);
                                    awaitingNativeCommandCompletion = null;
                                    current = null;
                                    doNext = false;
                                }
                            } catch (InterruptedException waitInterrupted) {
                                Thread.interrupted();
                                doNext = false;
                            } catch (IllegalStateException mailboxFailure) {
                                stopNativeActorScheduler(mailboxFailure);
                                awaitingNativeCommandCompletion = null;
                                current = null;
                                doNext = false;
                            }
                        } else if (!doNext && keepActorThreadAlive && actorCommandMailbox != null
                                && acting == Dungeon.hero
                                && acting instanceof com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero
                                && !(acting instanceof RemoteHero)
                                && ((com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero) acting).isAlive()) {
                            // Host Hero.act() returns false when a Native MOVE is intercepted.
                            // Consume only that exact local Hero's Move command before the
                            // scheduler sleeps or chooses another Actor.
                            try {
                                if (actorCommandMailbox.runForActor(acting)) {
                                    awaitingNativeCommandCompletion = acting;
                                    current = acting;
                                    actorCommandMailbox.awaitRenderCompletion(acting);
                                    awaitingNativeCommandCompletion = null;
                                    current = null;
                                    doNext = false;
                                }
                            } catch (InterruptedException waitInterrupted) {
                                Thread.interrupted();
                                doNext = false;
                            } catch (IllegalStateException mailboxFailure) {
                                stopNativeActorScheduler(mailboxFailure);
                                awaitingNativeCommandCompletion = null;
                                current = null;
                                doNext = false;
                            }
                        }
                    }
                }

                if (!keepActorThreadAlive) {
                    awaitingNativeCommandCompletion = null;
                    current = null;
                    doNext = false;
                }

                if (!doNext) {
                    if (awaitingNativeCommandCompletion != null && keepActorThreadAlive) {
                        continue;
                    }
                    synchronized (Thread.currentThread()) {
                        interrupted = interrupted || Thread.interrupted();
                        if (interrupted) {
                            current = null;
                            interrupted = false;
                        }
                        Thread.currentThread().notifyAll();
                        if (keepActorThreadAlive) {
                            try {
                                Thread.currentThread().wait();
                            } catch (InterruptedException e) {
                                interrupted = true;
                            }
                        }
                    }
                }
            } while (keepActorThreadAlive);
        } finally {
            awaitingNativeCommandCompletion = null;
            current = null;
            if (actorProcessingThread == processThread) actorProcessingThread = null;
            synchronized (Thread.currentThread()) {
                Thread.currentThread().notifyAll();
            }
        }
    }


	public static void add( Actor actor ) {
		add( actor, now );
	}

	public static void addDelayed( Actor actor, float delay ) {
		add( actor, now + Math.max(delay, 0) );
	}

	private static synchronized void add( Actor actor, float time ) {

		if (all.contains( actor )) {
			return;
		}

		ids.put( actor.id(),  actor );

		all.add( actor );
		actor.time += time;
		actor.onAdd();

		if (actor instanceof Char) {
			Char ch = (Char)actor;
			chars.add( ch );
			for (Buff buff : ch.buffs()) {
				add(buff);
			}
		}
	}

	public static synchronized void remove( Actor actor ) {

		if (actor != null) {
			all.remove( actor );
			chars.remove( actor );
			actor.onRemove();

			if (actor.id > 0) {
				ids.remove( actor.id );
			}
		}
	}

	//'freezes' a character in time for a specified amount of time
	//USE CAREFULLY! Manipulating time like this is useful for some gameplay effects but is tricky
	public static void delayChar( Char ch, float time ){
		ch.spendConstant(time);
		for (Buff b : ch.buffs()){
			b.spendConstant(time);
		}
	}

	public static synchronized Char findChar( int pos ) {
		for (Char ch : chars){
			if (ch.pos == pos)
				return ch;
		}
		return null;
	}

	public static synchronized Actor findById( int id ) {
		return ids.get( id );
	}

	public static synchronized HashSet<Actor> all() {
		return new HashSet<>(all);
	}

	public static synchronized HashSet<Char> chars() { return new HashSet<>(chars); }
}
