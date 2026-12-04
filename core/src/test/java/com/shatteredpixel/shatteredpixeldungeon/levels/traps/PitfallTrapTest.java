package com.shatteredpixel.shatteredpixeldungeon.levels.traps;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.levels.features.Chasm;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public class PitfallTrapTest {

    private Hero previousHero;
    private Hero localHero;

    @Before
    public void setUp() {
        previousHero = Dungeon.hero;
        localHero = new Hero();
        localHero.HP = localHero.HT = 20;
        Dungeon.hero = localHero;
    }

    @After
    public void tearDown() {
        Dungeon.hero = previousHero;
    }

    @Test
    public void pitfallDelayIsOwnedByTheHeroThatTriggeredTheTrap() {
        RemoteHero remote = new RemoteHero();
        remote.HP = remote.HT = 20;

        PitfallTrap.DelayedPit delayed = PitfallTrap.scheduleDelayedPit(remote);

        Assert.assertSame("The RemoteHero must own its delayed pit effect",
                delayed, remote.buff(PitfallTrap.DelayedPit.class));
        Assert.assertNull("Scheduling a remote pit must not attach the delay to the host",
                localHero.buff(PitfallTrap.DelayedPit.class));
    }

    @Test
    public void remoteHeroIsNotCastToMobOrSentThroughHostFallTransition() {
        RemoteHero remote = new RemoteHero();
        remote.HP = remote.HT = 20;
        remote.pos = 73;

        Assert.assertFalse(PitfallTrap.DelayedPit.handleDelayedPitVictim(remote));

        Assert.assertSame("The local Hero singleton must not change", localHero, Dungeon.hero);
        Assert.assertTrue("The local Hero must not be killed by a remote pit victim", localHero.isAlive());
        Assert.assertTrue("Unsupported remote floor falls must remain fail-closed", remote.isAlive());
        Assert.assertEquals("The remote Hero stays on its current floor cell", 73, remote.pos);
    }

    @Test
    public void localHeroStillRequestsTheNativeFloorFall() {
        localHero.pos = 51;

        Assert.assertTrue(PitfallTrap.DelayedPit.handleDelayedPitVictim(localHero));
        Assert.assertSame(localHero, Dungeon.hero);
        Assert.assertTrue(localHero.isAlive());
    }

    @Test
    public void mobStillUsesNativeChasmFallDeath() {
        RecordingMob mob = new RecordingMob();
        mob.HP = mob.HT = 10;

        Assert.assertFalse(PitfallTrap.DelayedPit.handleDelayedPitVictim(mob));
        Assert.assertTrue("Native mob fall must still resolve through Chasm.mobFall",
                mob.diedFromChasm);
    }

    private static final class RecordingMob extends Mob {
        private boolean diedFromChasm;

        @Override
        public void die(Object cause) {
            diedFromChasm = cause == Chasm.class;
            HP = 0;
        }
    }
}
