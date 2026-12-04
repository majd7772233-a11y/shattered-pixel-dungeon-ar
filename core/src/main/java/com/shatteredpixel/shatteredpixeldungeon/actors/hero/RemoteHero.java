package com.shatteredpixel.shatteredpixeldungeon.actors.hero;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerManager;

public class RemoteHero extends Hero {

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
