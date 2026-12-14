package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.Trap;
import com.shatteredpixel.shatteredpixeldungeon.plants.Plant;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.watabou.noosa.Group;
import com.watabou.utils.PointF;
import com.watabou.utils.SparseArray;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Thread-confined freshness witness for one already-admitted plain-floor Native MOVE step.
 *
 * <p>This is deliberately not a rollback snapshot. It captures the actor/scheduler, level-cell,
 * interaction-container, FOV and public sprite-transform state needed to detect a stale admission
 * between preflight and a synchronous actor-thread mutation. It does not restore state and does
 * not claim to capture private CharSprite animation frames, the active PosTweener, arbitrary
 * world state, or effects from unsupported cells. Capture and validation must run on the same
 * serialized owner thread with exclusive mutation access; this object is not a scheduler lease
 * and cannot prevent another thread from racing the observed objects. A mismatch requires
 * re-running admission; it must never be treated as permission to continue the old request.</p>
 */
public final class NativeMoveStepStateWitness {

    public enum Difference {
        NONE,
        WRONG_THREAD,
        ACTIVE_LEVEL_CHANGED,
        ACTOR_REMOVED,
        ACTOR_POSITION_CHANGED,
        ACTOR_GAMEPLAY_STATE_CHANGED,
        ACTOR_SCHEDULER_CHANGED,
        ACTOR_FIELD_OF_VIEW_REPLACED,
        ACTOR_FIELD_OF_VIEW_CHANGED,
        ACTOR_BUFF_SET_CHANGED,
        ACTOR_BUFF_SCHEDULER_CHANGED,
        LEVEL_ARRAY_REPLACED,
        LEVEL_CELL_CHANGED,
        LEVEL_SECRET_ARRAY_REPLACED,
        LEVEL_SECRET_CHANGED,
        LEVEL_HERO_FIELD_OF_VIEW_CHANGED,
        SOURCE_OCCUPANT_CHANGED,
        TARGET_OCCUPANT_CHANGED,
        INTERACTION_COLLECTION_REPLACED,
        TARGET_TRAP_CHANGED,
        TARGET_PLANT_CHANGED,
        TARGET_HEAP_CHANGED,
        BLOB_COLLECTION_CHANGED,
        TARGET_BLOB_VOLUME_CHANGED,
        SPRITE_REPLACED,
        SPRITE_LINK_CHANGED,
        SPRITE_PARENT_CHANGED,
        SPRITE_LIFETIME_CHANGED,
        SPRITE_MOVING,
        SPRITE_TRANSFORM_CHANGED,
        SPRITE_PRESENTATION_CHANGED
    }

    private static final class BlobState {
        final Class<? extends Blob> type;
        final Blob blob;
        final int[] volume;
        final int sourceVolume;
        final int targetVolume;

        BlobState(Class<? extends Blob> type, Blob blob, int source, int target) {
            this.type = type;
            this.blob = blob;
            this.volume = blob.cur;
            this.sourceVolume = volume[source];
            this.targetVolume = volume[target];
        }

        boolean matches(HashMap<Class<? extends Blob>, Blob> current, int source, int target) {
            Blob value = current.get(type);
            return value == blob && value.cur == volume
                    && value.cur[source] == sourceVolume
                    && value.cur[target] == targetVolume;
        }
    }

    private final Thread ownerThread;
    private final Hero actor;
    private final Level level;
    private final int source;
    private final int target;

    private final float actorClock;
    private final float actorCooldown;
    private final int actorHp;
    private final int actorHt;
    private final boolean actorRooted;
    private final int actorParalysed;
    private final boolean actorFlying;
    private final Object actorHeroClass;
    private final Object actorSubClass;

    private final boolean[] actorFovReference;
    private final boolean[] actorFovValues;
    private final Set<Buff> actorBuffs;
    private final Map<Buff, Float> actorBuffCooldowns;

    private final int[] mapReference;
    private final boolean[] passableReference;
    private final boolean[] avoidReference;
    private final boolean[] solidReference;
    private final boolean[] pitReference;
    private final boolean[] secretReference;
    private final boolean[] secretValues;
    private final boolean[] heroFovReference;
    private final boolean[] heroFovValues;
    private final int sourceTerrain;
    private final int targetTerrain;
    private final boolean sourcePassable;
    private final boolean targetPassable;
    private final boolean sourceAvoid;
    private final boolean targetAvoid;
    private final boolean sourceSolid;
    private final boolean targetSolid;
    private final boolean sourcePit;
    private final boolean targetPit;

    private final SparseArray<Trap> trapsReference;
    private final SparseArray<Plant> plantsReference;
    private final SparseArray<Heap> heapsReference;
    private final HashMap<Class<? extends Blob>, Blob> blobsReference;
    private final Trap targetTrap;
    private final Plant targetPlant;
    private final Heap targetHeap;
    private final Map<Class<? extends Blob>, BlobState> blobStates;

    private final Char sourceOccupant;
    private final Char targetOccupant;

    private final CharSprite sprite;
    private final Group spriteParent;
    private final Object spriteCamera;
    private final float spriteX;
    private final float spriteY;
    private final float spriteWidth;
    private final float spriteHeight;
    private final float spriteAngle;
    private final PointF spriteScaleReference;
    private final PointF spriteOriginReference;
    private final float spriteScaleX;
    private final float spriteScaleY;
    private final float spriteOriginX;
    private final float spriteOriginY;
    private final boolean spriteVisible;
    private final boolean spriteActive;
    private final boolean spriteExists;
    private final boolean spriteAlive;
    private final boolean spriteFlipHorizontal;
    private final boolean spriteFlipVertical;

    public static NativeMoveStepStateWitness capture(Hero actor, Level level, int target) {
        if (actor == null || (!(actor instanceof RemoteHero) && actor != Dungeon.hero)) {
            throw new IllegalStateException("NATIVE_MOVE_STEP_ACTOR_ROLE_UNSUPPORTED");
        }
        NativeMoveStepPreflight.Rejection rejection = NativeMoveStepPreflight.evaluate(actor, level, target);
        if (rejection != NativeMoveStepPreflight.Rejection.NONE) {
            throw new IllegalStateException("NATIVE_MOVE_STEP_NOT_ADMITTED:" + rejection);
        }
        return new NativeMoveStepStateWitness(actor, level, target);
    }

    private NativeMoveStepStateWitness(Hero actor, Level level, int target) {
        ownerThread = Thread.currentThread();
        this.actor = actor;
        this.level = level;
        this.source = actor.pos;
        this.target = target;

        actorClock = Actor.now();
        actorCooldown = actor.cooldown();
        actorHp = actor.HP;
        actorHt = actor.HT;
        actorRooted = actor.rooted;
        actorParalysed = actor.paralysed;
        actorFlying = actor.flying;
        actorHeroClass = actor.heroClass;
        actorSubClass = actor.subClass;

        actorFovReference = actor.fieldOfView;
        actorFovValues = actorFovReference.clone();
        actorBuffs = new HashSet<>(actor.buffs());
        actorBuffCooldowns = new HashMap<>();
        for (Buff buff : actorBuffs) actorBuffCooldowns.put(buff, buff.cooldown());

        mapReference = level.map;
        passableReference = level.passable;
        avoidReference = level.avoid;
        solidReference = level.solid;
        pitReference = level.pit;
        secretReference = level.secret;
        secretValues = secretReference.clone();
        heroFovReference = level.heroFOV;
        heroFovValues = heroFovReference.clone();
        sourceTerrain = mapReference[source];
        targetTerrain = mapReference[target];
        sourcePassable = passableReference[source];
        targetPassable = passableReference[target];
        sourceAvoid = avoidReference[source];
        targetAvoid = avoidReference[target];
        sourceSolid = solidReference[source];
        targetSolid = solidReference[target];
        sourcePit = pitReference[source];
        targetPit = pitReference[target];

        trapsReference = level.traps;
        plantsReference = level.plants;
        heapsReference = level.heaps;
        blobsReference = level.blobs;
        targetTrap = trapsReference.get(target);
        targetPlant = plantsReference.get(target);
        targetHeap = heapsReference.get(target);
        blobStates = new HashMap<>();
        for (Map.Entry<Class<? extends Blob>, Blob> entry : blobsReference.entrySet()) {
            blobStates.put(entry.getKey(), new BlobState(entry.getKey(), entry.getValue(), source, target));
        }

        sourceOccupant = Actor.findChar(source);
        targetOccupant = Actor.findChar(target);

        sprite = actor.sprite;
        spriteParent = sprite.parent;
        spriteCamera = sprite.camera;
        spriteX = sprite.x;
        spriteY = sprite.y;
        spriteWidth = sprite.width;
        spriteHeight = sprite.height;
        spriteAngle = sprite.angle;
        spriteScaleReference = sprite.scale;
        spriteOriginReference = sprite.origin;
        spriteScaleX = spriteScaleReference.x;
        spriteScaleY = spriteScaleReference.y;
        spriteOriginX = spriteOriginReference.x;
        spriteOriginY = spriteOriginReference.y;
        spriteVisible = sprite.visible;
        spriteActive = sprite.active;
        spriteExists = sprite.exists;
        spriteAlive = sprite.alive;
        spriteFlipHorizontal = sprite.flipHorizontal;
        spriteFlipVertical = sprite.flipVertical;
    }

    /** Returns the first mismatch against the captured pre-move state. */
    public Difference firstDifference() {
        return firstDifference(false, actorCooldown, spriteVisible);
    }

    /**
     * Validates the exact post-state allowed for one neutral-floor step:
     * position/source occupancy, actor cooldown and RemoteHero sprite visibility only.
     * All level, FOV, buff, interaction-container and remaining sprite state must be unchanged.
     */
    public Difference firstDifferenceAfterMove(float postMoveCooldown) {
        boolean expectedVisibility = actor == Dungeon.hero ? spriteVisible : level.heroFOV[target];
        return firstDifference(true, postMoveCooldown, expectedVisibility);
    }

    private Difference firstDifference(boolean moved, float expectedCooldown, boolean expectedVisibility) {
        if (Thread.currentThread() != ownerThread) return Difference.WRONG_THREAD;
        if (Dungeon.level != level) return Difference.ACTIVE_LEVEL_CHANGED;
        if (!Actor.chars().contains(actor)) return Difference.ACTOR_REMOVED;
        if (actor.pos != (moved ? target : source)) return Difference.ACTOR_POSITION_CHANGED;
        if (actor.HP != actorHp || actor.HT != actorHt || actor.rooted != actorRooted
                || actor.paralysed != actorParalysed || actor.flying != actorFlying
                || actor.heroClass != actorHeroClass || actor.subClass != actorSubClass) {
            return Difference.ACTOR_GAMEPLAY_STATE_CHANGED;
        }
        if (Float.floatToIntBits(Actor.now()) != Float.floatToIntBits(actorClock)
                || Float.floatToIntBits(actor.cooldown())
                != Float.floatToIntBits(moved ? expectedCooldown : actorCooldown)) {
            return Difference.ACTOR_SCHEDULER_CHANGED;
        }
        if (actor.fieldOfView != actorFovReference) return Difference.ACTOR_FIELD_OF_VIEW_REPLACED;
        if (!Arrays.equals(actor.fieldOfView, actorFovValues)) return Difference.ACTOR_FIELD_OF_VIEW_CHANGED;
        if (!actor.buffs().equals(actorBuffs)) return Difference.ACTOR_BUFF_SET_CHANGED;
        for (Map.Entry<Buff, Float> entry : actorBuffCooldowns.entrySet()) {
            if (Float.floatToIntBits(entry.getKey().cooldown())
                    != Float.floatToIntBits(entry.getValue())) {
                return Difference.ACTOR_BUFF_SCHEDULER_CHANGED;
            }
        }

        if (level.map != mapReference || level.passable != passableReference
                || level.avoid != avoidReference || level.solid != solidReference
                || level.pit != pitReference) {
            return Difference.LEVEL_ARRAY_REPLACED;
        }
        if (mapReference[source] != sourceTerrain || mapReference[target] != targetTerrain
                || passableReference[source] != sourcePassable || passableReference[target] != targetPassable
                || avoidReference[source] != sourceAvoid || avoidReference[target] != targetAvoid
                || solidReference[source] != sourceSolid || solidReference[target] != targetSolid
                || pitReference[source] != sourcePit || pitReference[target] != targetPit) {
            return Difference.LEVEL_CELL_CHANGED;
        }
        if (level.secret != secretReference) return Difference.LEVEL_SECRET_ARRAY_REPLACED;
        if (!Arrays.equals(level.secret, secretValues)) return Difference.LEVEL_SECRET_CHANGED;
        if (level.heroFOV != heroFovReference || !Arrays.equals(level.heroFOV, heroFovValues)) {
            return Difference.LEVEL_HERO_FIELD_OF_VIEW_CHANGED;
        }
        Char expectedSourceOccupant = moved ? null : sourceOccupant;
        Char expectedTargetOccupant = moved ? actor : targetOccupant;
        if (Actor.findChar(source) != expectedSourceOccupant
                || (!moved && sourceOccupant != actor)) {
            return Difference.SOURCE_OCCUPANT_CHANGED;
        }
        if (Actor.findChar(target) != expectedTargetOccupant
                || (!moved && targetOccupant != null)) {
            return Difference.TARGET_OCCUPANT_CHANGED;
        }
        if (level.traps != trapsReference || level.plants != plantsReference || level.heaps != heapsReference) {
            return Difference.INTERACTION_COLLECTION_REPLACED;
        }
        if (trapsReference.get(target) != targetTrap) return Difference.TARGET_TRAP_CHANGED;
        if (plantsReference.get(target) != targetPlant) return Difference.TARGET_PLANT_CHANGED;
        if (heapsReference.get(target) != targetHeap) return Difference.TARGET_HEAP_CHANGED;
        if (level.blobs != blobsReference || level.blobs.size() != blobStates.size()) {
            return Difference.BLOB_COLLECTION_CHANGED;
        }
        for (Map.Entry<Class<? extends Blob>, BlobState> entry : blobStates.entrySet()) {
            if (!entry.getValue().matches(level.blobs, source, target)) {
                return Difference.TARGET_BLOB_VOLUME_CHANGED;
            }
        }

        if (actor.sprite != sprite) return Difference.SPRITE_REPLACED;
        if (sprite.ch != actor) return Difference.SPRITE_LINK_CHANGED;
        if (sprite.parent != spriteParent || sprite.camera != spriteCamera) return Difference.SPRITE_PARENT_CHANGED;
        if (!sprite.exists || !sprite.alive || sprite.exists != spriteExists || sprite.alive != spriteAlive) {
            return Difference.SPRITE_LIFETIME_CHANGED;
        }
        if (sprite.isMoving) return Difference.SPRITE_MOVING;
        if (Float.floatToIntBits(sprite.x) != Float.floatToIntBits(spriteX)
                || Float.floatToIntBits(sprite.y) != Float.floatToIntBits(spriteY)
                || Float.floatToIntBits(sprite.width) != Float.floatToIntBits(spriteWidth)
                || Float.floatToIntBits(sprite.height) != Float.floatToIntBits(spriteHeight)
                || Float.floatToIntBits(sprite.angle) != Float.floatToIntBits(spriteAngle)
                || sprite.scale != spriteScaleReference || sprite.origin != spriteOriginReference
                || Float.floatToIntBits(sprite.scale.x) != Float.floatToIntBits(spriteScaleX)
                || Float.floatToIntBits(sprite.scale.y) != Float.floatToIntBits(spriteScaleY)
                || Float.floatToIntBits(sprite.origin.x) != Float.floatToIntBits(spriteOriginX)
                || Float.floatToIntBits(sprite.origin.y) != Float.floatToIntBits(spriteOriginY)) {
            return Difference.SPRITE_TRANSFORM_CHANGED;
        }
        if (sprite.visible != (moved ? expectedVisibility : spriteVisible)
                || sprite.active != spriteActive
                || sprite.flipHorizontal != spriteFlipHorizontal || sprite.flipVertical != spriteFlipVertical) {
            return Difference.SPRITE_PRESENTATION_CHANGED;
        }

        return Difference.NONE;
    }

    public boolean isCurrent() {
        return firstDifference() == Difference.NONE;
    }

    public int sourceCell() {
        return source;
    }

    public int targetCell() {
        return target;
    }
}