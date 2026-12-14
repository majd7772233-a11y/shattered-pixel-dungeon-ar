package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.watabou.utils.Random;

/**
 * Executes the logical portion of one admitted local-Host Hero step.
 *
 * <p>This is intentionally separate from RemoteHero. It accepts only the exact live
 * Dungeon.hero and only while that Hero owns the current Actor.process turn. It runs the
 * original Hero.move implementation under a deterministic request-local RNG generator,
 * spends the SPD movement cost without yielding the Actor scheduler, and verifies that
 * automatic search remains a no-op. It does not start a sprite tween or publish/commit
 * network state; those actions belong to later authority and Render phases.</p>
 */
final class NativeLocalHeroMoveStepAdapter {

    private NativeLocalHeroMoveStepAdapter() {
    }

    static float executeNativeNeutralFloorStep(Hero actor, Level level, int target) {
        if (actor == null || actor instanceof RemoteHero || actor != Dungeon.hero) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_IDENTITY_REQUIRED");
        }
        if (!Actor.isCurrentActorTurn(actor)) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_WRONG_ACTOR_TURN");
        }
        if (level == null || Dungeon.level != level) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_LEVEL_CHANGED");
        }

        NativeMoveStepPreflight.Rejection rejection =
                NativeMoveStepPreflight.evaluate(actor, level, target);
        if (rejection != NativeMoveStepPreflight.Rejection.NONE) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_STEP_NOT_ADMITTED:" + rejection);
        }

        final int source = actor.pos;
        final float cooldownBefore = actor.cooldown();
        long seed = Dungeon.seedCurDepth();
        seed = seed * 31L + Dungeon.depth;
        seed = seed * 31L + Dungeon.branch;
        seed = seed * 31L + actor.id();
        seed = seed * 31L + source;
        seed = seed * 31L + target;
        seed = seed * 31L + Float.floatToIntBits(Actor.now());

        // Hero.move() plays a footstep whose pitch uses Random.Float(). Keep that incidental
        // draw off the shared dungeon stream, just as the RemoteHero movement path does.
        synchronized (Random.class) {
            Random.pushGenerator(seed);
            try {
                actor.move(target, true);
            } finally {
                Random.popGenerator();
            }
        }

        if (actor.pos != target) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_MOVE_DID_NOT_REACH_TARGET");
        }

        float movementSpeed = actor.speed();
        if (!Float.isFinite(movementSpeed) || movementSpeed <= 0f) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_INVALID_MOVEMENT_SPEED");
        }

        // Hero.act() returned false before actMove()/getCloser(), so no movement cost was
        // spent yet. Apply exactly one SPD movement delay, retaining Slow/Chill/Speed scaling.
        actor.spendNativeActorTime(1f / movementSpeed);
        float cooldownDelta = actor.cooldown() - cooldownBefore;
        if (!Float.isFinite(cooldownDelta) || cooldownDelta <= 0f) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_INVALID_ACTION_COST");
        }

        // Match Hero.getCloser(). The preflight fences every case where this could alter
        // discovery, reveal secrets, charge a passive, or consume gameplay RNG.
        if (actor.search(false)) {
            throw new IllegalStateException("NATIVE_LOCAL_HERO_AUTOMATIC_SEARCH_CHANGED_WORLD");
        }
        return cooldownDelta;
    }
}