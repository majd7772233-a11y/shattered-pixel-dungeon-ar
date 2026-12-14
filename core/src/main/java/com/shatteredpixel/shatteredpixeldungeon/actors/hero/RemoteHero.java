package com.shatteredpixel.shatteredpixeldungeon.actors.hero;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerManager;
import com.watabou.utils.Random;

public class RemoteHero extends Hero {

    private boolean nativeCombatActionCostCaptureActive;
    private boolean nativeCombatActionCostCaptured;
    private float nativeCombatActionCost = Float.NaN;

    /**
     * Starts one authority attack's native action-cost capture. Hero.attack() asks
     * attackDelay() while composing its authoritative combat result; this override records
     * and applies that exact value once, including zero-cost talents and thrown weapons.
     */
    public void beginNativeCombatActionCostCapture() {
        if (nativeCombatActionCostCaptureActive) {
            throw new IllegalStateException("NATIVE_COMBAT_ACTION_COST_CAPTURE_ALREADY_ACTIVE");
        }
        nativeCombatActionCostCaptureActive = true;
        nativeCombatActionCostCaptured = false;
        nativeCombatActionCost = Float.NaN;
    }

    /**
     * Returns the exact delay observed by Hero.attack(), or NaN if the attack path did not
     * reach its native action-cost calculation. The capture is always closed by this call.
     */
    public float finishNativeCombatActionCostCapture() {
        float result = nativeCombatActionCostCaptured ? nativeCombatActionCost : Float.NaN;
        cancelNativeCombatActionCostCapture();
        return result;
    }

    public void cancelNativeCombatActionCostCapture() {
        nativeCombatActionCostCaptureActive = false;
        nativeCombatActionCostCaptured = false;
        nativeCombatActionCost = Float.NaN;
    }

    @Override
    public float attackDelay() {
        float delay = super.attackDelay();
        if (nativeCombatActionCostCaptureActive) {
            if (nativeCombatActionCostCaptured) {
                throw new IllegalStateException("NATIVE_COMBAT_ACTION_COST_CAPTURE_DUPLICATED");
            }
            nativeCombatActionCost = delay;
            nativeCombatActionCostCaptured = true;
            spend(delay);
        }
        return delay;
    }

    public RemoteHero() {
        super();
        ready = false;
    }

    /**
     * Recalculates this replica's Native field of view into its own Char buffer.
     *
     * This deliberately does not run Hero.act(), Dungeon.observe(), UI updates or mutate
     * Level.heroFOV. Call it on the game/render thread before actor-scoped pathfinding.
     */
    public boolean refreshNativeFieldOfView() {
        Level level = Dungeon.level;
        if (level == null || !isAlive() || pos < 0 || pos >= level.length()) {
            return false;
        }

        if (fieldOfView == null || fieldOfView.length != level.length()) {
            fieldOfView = new boolean[level.length()];
        }

        level.updateFieldOfView(this, fieldOfView);
        return true;
    }

    /**
     * Remote replicas must resolve weapon reach from their own native equipment.
     * Hero.canAttack() reads Dungeon.hero's weapon, which belongs to the local player
     * and can incorrectly grant or remove range from a different network player.
     */
    @Override
    public boolean canAttack(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy) {
        if (enemy == null || pos == enemy.pos
                || !com.shatteredpixel.shatteredpixeldungeon.actors.Actor.chars().contains(enemy)
                || Dungeon.level == null) {
            return false;
        }

        if (Dungeon.level.adjacent(pos, enemy.pos)) {
            return true;
        }

        com.shatteredpixel.shatteredpixeldungeon.items.KindOfWeapon weapon =
                belongings == null ? null : belongings.attackingWeapon();
        if (weapon != null && weapon.canReach(this, enemy.pos)) {
            return true;
        }

        if (buff(com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.cleric.AscendedForm.AscendBuff.class) != null) {
            boolean[] passable = com.watabou.utils.BArray.not(Dungeon.level.solid, null);
            for (com.shatteredpixel.shatteredpixeldungeon.actors.Char character
                    : com.shatteredpixel.shatteredpixeldungeon.actors.Actor.chars()) {
                if (character != this) passable[character.pos] = false;
            }

            com.watabou.utils.PathFinder.buildDistanceMap(enemy.pos, passable, 3);
            return com.watabou.utils.PathFinder.distance[pos] <= 3;
        }

        return false;
    }

    /**
     * Hero.move() randomizes footstep pitch through SPD's process-wide RNG stack.
     * A RemoteHero is a replicated player actor: cosmetic pitch variation must not
     * consume or temporarily replace the shared dungeon RNG used by native simulation.
     *
     * Keep the scoped generator locked for the complete native move so another thread
     * cannot observe the temporary top-of-stack generator. Native movement preflight
     * still has to reject cells with gameplay RNG side effects; this scope only ensures
     * that incidental random draws cannot advance the world generator.
     */
    @Override
    public void move(int step, boolean travelling) {
        long seed = Dungeon.seedCurDepth();
        seed = seed * 31L + Dungeon.depth;
        seed = seed * 31L + Dungeon.branch;
        seed = seed * 31L + id();
        seed = seed * 31L + pos;
        seed = seed * 31L + step;
        seed = seed * 31L + Float.floatToIntBits(
                com.shatteredpixel.shatteredpixeldungeon.actors.Actor.now());

        synchronized (Random.class) {
            Random.pushGenerator(seed);
            try {
                super.move(step, travelling);
            } finally {
                Random.popGenerator();
            }
        }
    }

    /**
     * Executes the original SPD Hero movement semantics for a preflight-approved neutral
     * floor step, excluding the visual tween. The transaction owner starts that tween only
     * after an authoritative PLAYER_MOVED commit exists.
     *
     * This method must be called on the exact RemoteHero Actor turn while the Actor mailbox
     * is holding the scheduler. It is not a network/action entry point.
     */
    public float executeNativeNeutralFloorStep(int target) {
        float cooldownBefore = cooldown();
        move(target, true);

        float movementSpeed = speed();
        if (!Float.isFinite(movementSpeed) || movementSpeed <= 0f) {
            throw new IllegalStateException("NATIVE_MOVE_INVALID_MOVEMENT_SPEED");
        }

        // Match Hero.getCloser(): apply the SPD movement delay through Char.spend(),
        // then record the real scheduler delta (Slow/Chill/Speed can scale that delay).
        spend(1f / movementSpeed);
        float cooldownDelta = cooldown() - cooldownBefore;
        if (!Float.isFinite(cooldownDelta) || cooldownDelta <= 0f) {
            throw new IllegalStateException("NATIVE_MOVE_INVALID_ACTION_COST");
        }
        if (search(false)) {
            throw new IllegalStateException("NATIVE_MOVE_AUTOMATIC_SEARCH_CHANGED_WORLD");
        }
        return cooldownDelta;
    }

    /** Restores this actor's scheduler time to the exact captured cooldown. */
    public void restoreNativeMoveCooldown(float cooldownBefore) {
        if (!Float.isFinite(cooldownBefore)) {
            throw new IllegalArgumentException("NATIVE_MOVE_INVALID_COOLDOWN_BASELINE");
        }
        spendConstant(cooldownBefore - cooldown());
        if (Float.floatToIntBits(cooldown()) != Float.floatToIntBits(cooldownBefore)) {
            throw new IllegalStateException("NATIVE_MOVE_COOLDOWN_RESTORE_MISMATCH");
        }
    }

    /** Reapplies the animation rate derived from the restored native Hero state. */
    public void restoreNativeMoveSpeedPresentation() {
        speed();
    }

    @Override
    public boolean act() {
        spend(TICK);
        return true;
    }

    @Override
    public void die(Object cause) {
        // Only the native authority may resolve a blessed Ankh for a remote hero replica.
        if (MultiplayerManager.getInstance().isResolvingAuthorityCombat()
                && restoreBlessedAnkhForMultiplayerAuthority()) {
            ready = false;
            curAction = null;
            return;
        }
        HP = 0;
        ready = false;
        curAction = null;
    }
}
