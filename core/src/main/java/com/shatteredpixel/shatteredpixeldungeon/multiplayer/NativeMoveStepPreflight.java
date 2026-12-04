package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;

/**
 * Conservative preflight for the first actor-scoped Native RemoteHero movement slice.
 *
 * This class never mutates the world. It permits only a direct step between plain floor
 * cells after recalculating the actor's own FOV. Cells whose Native occupancy/press path
 * can trigger traps, plants, terrain changes, heaps, blobs or transitions are rejected.
 *
 * Passing this preflight is not an action commit: callers still need an atomic rollback,
 * sequence/event production and recipient delivery before executing or accepting a move.
 */
public final class NativeMoveStepPreflight {

    public enum Rejection {
        NONE,
        INVALID_CONTEXT,
        INVALID_ACTOR,
        ACTOR_DEAD,
        ACTOR_ROOTED,
        ACTOR_PARALYZED,
        ACTOR_NOT_REGISTERED,
        POSITION_OUT_OF_RANGE,
        NOT_ADJACENT,
        SOURCE_TERRAIN_UNSUPPORTED,
        TARGET_TERRAIN_UNSUPPORTED,
        TARGET_NOT_VISIBLE,
        TARGET_OCCUPIED,
        TARGET_TRAP_PRESENT,
        TARGET_PLANT_PRESENT,
        TARGET_HEAP_PRESENT,
        TARGET_BLOB_EFFECT_PRESENT
    }

    private NativeMoveStepPreflight() {
    }

    public static Rejection evaluate(RemoteHero actor, Level level, int target) {
        if (level == null || level != Dungeon.level) {
            return Rejection.INVALID_CONTEXT;
        }
        if (actor == null || !Actor.chars().contains(actor)) {
            return Rejection.INVALID_ACTOR;
        }
        if (!actor.isAlive()) {
            return Rejection.ACTOR_DEAD;
        }
        if (actor.rooted) {
            return Rejection.ACTOR_ROOTED;
        }
        if (actor.paralysed > 0) {
            return Rejection.ACTOR_PARALYZED;
        }

        int source = actor.pos;
        if (!isCellInRange(level, source) || !isCellInRange(level, target)) {
            return Rejection.POSITION_OUT_OF_RANGE;
        }
        if (Actor.findChar(source) != actor) {
            return Rejection.ACTOR_NOT_REGISTERED;
        }
        if (!level.adjacent(source, target)) {
            return Rejection.NOT_ADJACENT;
        }

        if (!isPlainFloor(level, source)) {
            return Rejection.SOURCE_TERRAIN_UNSUPPORTED;
        }
        if (!isPlainFloor(level, target)
                || !level.passable[target]
                || level.avoid[target]
                || level.solid[target]
                || level.pit[target]) {
            return Rejection.TARGET_TERRAIN_UNSUPPORTED;
        }

        if (!actor.refreshNativeFieldOfView()) {
            return Rejection.INVALID_CONTEXT;
        }
        if (actor.fieldOfView == null
                || actor.fieldOfView.length != level.length()
                || !actor.fieldOfView[target]) {
            return Rejection.TARGET_NOT_VISIBLE;
        }

        if (Actor.findChar(target) != null) {
            return Rejection.TARGET_OCCUPIED;
        }
        if (level.traps == null || level.traps.get(target) != null) {
            return Rejection.TARGET_TRAP_PRESENT;
        }
        if (level.plants == null || level.plants.get(target) != null) {
            return Rejection.TARGET_PLANT_PRESENT;
        }
        if (level.heaps == null || level.heaps.get(target) != null) {
            return Rejection.TARGET_HEAP_PRESENT;
        }
        if (hasBlobEffect(level, target)) {
            return Rejection.TARGET_BLOB_EFFECT_PRESENT;
        }

        return Rejection.NONE;
    }

    private static boolean isCellInRange(Level level, int cell) {
        return cell >= 0 && cell < level.length();
    }

    private static boolean isPlainFloor(Level level, int cell) {
        int terrain = level.map[cell];
        return terrain == Terrain.EMPTY || terrain == Terrain.EMPTY_SP;
    }

    private static boolean hasBlobEffect(Level level, int cell) {
        if (level.blobs == null) return true;
        for (Blob blob : level.blobs.values()) {
            if (blob == null || blob.cur == null || blob.cur.length != level.length()) {
                return true;
            }
            if (blob.cur[cell] > 0) {
                return true;
            }
        }
        return false;
    }
}
