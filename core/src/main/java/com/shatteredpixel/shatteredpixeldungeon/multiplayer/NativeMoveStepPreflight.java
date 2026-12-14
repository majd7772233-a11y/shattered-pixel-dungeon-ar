package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Foresight;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.GreaterHaste;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vertigo;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.TalismanOfForesight;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;

import java.util.Arrays;

/**
 * Conservative preflight for the first actor-scoped Native RemoteHero movement slice.
 *
 * This class never mutates actor or world state. It calculates visibility into a
 * request-local scratch buffer and permits only a direct step between plain floor cells.
 * Cells whose Native occupancy/press path can trigger traps, plants, terrain changes,
 * heaps, blobs or transitions are rejected. It also rejects stale actor FOV and any
 * state where Hero.search(false) could mutate discovery state or consume RNG.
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
        ACTOR_VERTIGO_ACTIVE,
        ACTOR_GREATER_HASTE_ACTIVE,
        ACTOR_FREERUNNER_MOVEMENT_EFFECT,
        ACTOR_FIELD_OF_VIEW_STALE,
        ACTOR_AUTOMATIC_SEARCH_SIDE_EFFECTS,
        ACTOR_SPRITE_UNAVAILABLE,
        ACTOR_SPRITE_MOVING,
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

    public static Rejection evaluate(Hero actor, Level level, int target) {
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
        // The legacy Hero movement path can redirect Vertigo steps, consume Greater Haste,
        // and grant Freerunner Momentum. None of these actor-state mutations is journaled yet.
        if (actor.buff(Vertigo.class) != null) {
            return Rejection.ACTOR_VERTIGO_ACTIVE;
        }
        if (actor.buff(GreaterHaste.class) != null) {
            return Rejection.ACTOR_GREATER_HASTE_ACTIVE;
        }
        if (actor.subClass == HeroSubClass.FREERUNNER) {
            return Rejection.ACTOR_FREERUNNER_MOVEMENT_EFFECT;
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

        // Preflight must not mutate the RemoteHero's persistent actor state. In particular,
        // do not refresh actor.fieldOfView here: keep the computed visibility local to this
        // decision so a rejected/uncommitted request leaves the actor exactly as it was.
        boolean[] movementFieldOfView = new boolean[level.length()];
        level.updateFieldOfView(actor, movementFieldOfView);
        if (!movementFieldOfView[target]) {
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

        // Hero.getCloser() calls search(false) after a successful move. That search can
        // write mapped[], reveal secret terrain, charge a Talisman, interrupt the Hero and
        // consume the shared RNG stream. Keep this first move slice to states where the
        // legacy automatic search is provably a no-op.
        if (actor.fieldOfView == null
                || actor.fieldOfView.length != level.length()
                || level.secret == null
                || level.secret.length != level.length()
                || !Arrays.equals(actor.fieldOfView, movementFieldOfView)) {
            return Rejection.ACTOR_FIELD_OF_VIEW_STALE;
        }
        if (actor.buff(Foresight.class) != null
                || actor.buff(TalismanOfForesight.Foresight.class) != null) {
            return Rejection.ACTOR_AUTOMATIC_SEARCH_SIDE_EFFECTS;
        }
        for (int cell = 0; cell < level.length(); cell++) {
            if (actor.fieldOfView[cell] && level.secret[cell]) {
                return Rejection.ACTOR_AUTOMATIC_SEARCH_SIDE_EFFECTS;
            }
        }

        // Preserve the specific gameplay rejection above. Sprite readiness is the final
        // gate: only a move that is otherwise legal may be rejected for missing visual state.
        Rejection spriteState = validateSprite(actor);
        if (spriteState != Rejection.NONE) {
            return spriteState;
        }

        return Rejection.NONE;
    }

    /**
     * A Native step that animates through CharSprite.move() requires the exact live sprite
     * linked to this RemoteHero and attached to a scene Group. A moving tween means its
     * visual before-image is already changing, so reject rather than overlap two motions.
     */
    static Rejection validateSprite(Hero actor) {
        if (actor == null || actor.sprite == null
                || !actor.sprite.exists || !actor.sprite.alive
                || actor.sprite.ch != actor || actor.sprite.parent == null) {
            return Rejection.ACTOR_SPRITE_UNAVAILABLE;
        }
        if (actor.sprite.isMoving) {
            return Rejection.ACTOR_SPRITE_MOVING;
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
