package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.watabou.utils.PathFinder;

/**
 * Resolves one adjacent cell for the authenticated LAN Native MOVE protocol.
 *
 * The helper mirrors the path inputs used by Hero.getCloser(), but computes into a local
 * PathFinder result and never consumes or mutates Hero.path. The original HeroAction.Move
 * remains pending; it is retried only after the authority's post-move snapshot is installed.
 */
final class LocalLanNativeMoveStep {

    private LocalLanNativeMoveStep() {
    }

    static int resolveNextStep(Hero hero, Level level, int destination) {
        if (hero == null || level == null || Dungeon.level != level
                || hero.fieldOfView == null || hero.fieldOfView.length != level.length()
                || hero.pos < 0 || hero.pos >= level.length()
                || destination < 0 || destination >= level.length()
                || hero.pos == destination) {
            return -1;
        }

        int source = hero.pos;
        if (level.adjacent(source, destination)) {
            return destination;
        }

        boolean[] levelPassable = level.passable;
        boolean[] visited = level.visited;
        boolean[] mapped = level.mapped;
        if (levelPassable == null || visited == null || mapped == null
                || levelPassable.length != level.length()
                || visited.length != level.length() || mapped.length != level.length()) {
            return -1;
        }

        boolean[] passable = new boolean[level.length()];
        for (int cell = 0; cell < passable.length; cell++) {
            passable[cell] = levelPassable[cell] && (visited[cell] || mapped[cell]);
        }

        PathFinder.Path path = Dungeon.findPath(hero, destination, passable,
                hero.fieldOfView, true);
        if (path == null || path.isEmpty()) return -1;

        int next = path.getFirst();
        return next >= 0 && next < level.length() && level.adjacent(source, next)
                ? next : -1;
    }
}
