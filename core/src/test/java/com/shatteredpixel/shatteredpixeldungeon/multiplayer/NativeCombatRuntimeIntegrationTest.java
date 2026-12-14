package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import com.badlogic.gdx.backends.headless.HeadlessApplicationConfiguration;
import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.Statistics;
import com.shatteredpixel.shatteredpixeldungeon.items.rings.Ring;
import com.shatteredpixel.shatteredpixeldungeon.items.trinkets.EyeOfNewt;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.secret.SecretRoom;
import com.shatteredpixel.shatteredpixeldungeon.levels.rooms.special.SpecialRoom;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Blob;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Fire;
import com.shatteredpixel.shatteredpixeldungeon.actors.blobs.ToxicGas;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.GreaterHaste;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vertigo;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Amok;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SnipersMark;
import com.shatteredpixel.shatteredpixeldungeon.ui.ActionIndicator;
import com.shatteredpixel.shatteredpixeldungeon.ui.TargetHealthIndicator;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Barrier;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.enchantments.Blocking;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Healing;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Haste;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Foresight;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.FrostImbue;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Weakness;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MonkEnergy;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.Ghost;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.Imp;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.Wandmaker;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.Blacksmith;
import com.shatteredpixel.shatteredpixeldungeon.journal.Notes;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.SandalsOfNature;
import com.shatteredpixel.shatteredpixeldungeon.items.artifacts.TalismanOfForesight;
import com.shatteredpixel.shatteredpixeldungeon.items.Ankh;
import com.shatteredpixel.shatteredpixeldungeon.items.Heap;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.items.LostBackpack;
import com.shatteredpixel.shatteredpixeldungeon.items.Dewdrop;
import com.shatteredpixel.shatteredpixeldungeon.items.keys.IronKey;
import com.shatteredpixel.shatteredpixeldungeon.items.quest.CorpseDust;
import com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.Dagger;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.SpiritBow;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.Weapon;
import com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing;
import com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfIdentify;
import com.shatteredpixel.shatteredpixeldungeon.journal.Catalog;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.Terrain;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.Trap;
import com.shatteredpixel.shatteredpixeldungeon.levels.traps.FrostTrap;
import com.shatteredpixel.shatteredpixeldungeon.plants.Plant;
import com.shatteredpixel.shatteredpixeldungeon.plants.Firebloom;
import com.shatteredpixel.shatteredpixeldungeon.plants.Swiftthistle;
import com.watabou.noosa.Game;
import com.watabou.noosa.Group;
import com.watabou.noosa.Gizmo;
import com.watabou.noosa.Visual;
import com.watabou.noosa.tweeners.Tweener;
import com.watabou.utils.Callback;
import com.watabou.utils.PointF;
import com.shatteredpixel.shatteredpixeldungeon.sprites.CharSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.HeroSprite;
import com.shatteredpixel.shatteredpixeldungeon.sprites.MissileSprite;
import com.watabou.utils.Bundle;
import com.watabou.utils.Random;
import com.watabou.utils.SparseArray;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

public class NativeCombatRuntimeIntegrationTest {

    private static HeadlessApplication application;
    private static Game previousGameInstance;
    private static com.watabou.utils.PlatformSupport previousPlatformSupport;
    private TestLevel level;
    private Hero hero;

    @BeforeClass
    public static void startHeadlessLibGdx() throws Exception {
        // Mob death awards may initialize debug-only catalog badges in headless integration tests.
        if (Game.version == null) Game.version = "test";
        CountDownLatch ready = new CountDownLatch(1);
        HeadlessApplicationConfiguration config = new HeadlessApplicationConfiguration();
        application = new HeadlessApplication(new ApplicationAdapter() {
            @Override
            public void create() {
                ready.countDown();
            }
        }, config);
        Assert.assertTrue("libGDX headless backend did not initialize",
                ready.await(10, TimeUnit.SECONDS));
        // ItemSprite/MissileSprite constructors resolve the normal items atlas. The headless
        // runtime has no bundled asset files or GL context, so seed the same cache key with a
        // 1x1 in-memory Pixmap. This keeps the original Item.cast -> MissileSprite path intact.
        seedHeadlessTexture(com.shatteredpixel.shatteredpixeldungeon.Assets.Sprites.ITEMS, 1, 1);
        // The first real ranged hit initializes FloatingText, which resolves its icon atlas
        // through TextureFilm before the hit can complete.
        seedHeadlessTexture(com.shatteredpixel.shatteredpixeldungeon.Assets.Effects.TEXT_ICONS, 7, 8);
        previousGameInstance = Game.instance;
        previousPlatformSupport = Game.platform;
        // HighGrass.trample() asks the real Noosa Game for the active scene. A headless
        // fixture needs a Game instance with no active Scene, not a null Game singleton.
        new Game(com.shatteredpixel.shatteredpixeldungeon.scenes.WelcomeScene.class,
                new HeadlessPlatformSupport());
    }

    private static void attachPreflightSprite(Hero actor) {
        CharSprite sprite = new CharSprite();
        sprite.ch = actor;
        actor.sprite = sprite;
        new Group().add(sprite);
    }

    private static void refreshPreflightFieldOfView(Hero actor, Level level) {
        boolean[] fieldOfView = new boolean[level.length()];
        level.updateFieldOfView(actor, fieldOfView);
        actor.fieldOfView = fieldOfView;
    }

    private RemoteHero createWitnessReadyRemote() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);
        level.setTestTerrain(Terrain.EMPTY, remote.pos, remote.pos + 1);
        refreshPreflightFieldOfView(remote, level);
        attachPreflightSprite(remote);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.evaluate(remote, level, remote.pos + 1));
        return remote;
    }

    private RemoteHero createNativeMoveReadyRemote() {
        return createNativeMoveReadyRemote(false);
    }

    private RemoteHero createNativeMoveReadyRemote(boolean crippled) {
        seedHeadlessTexture(com.shatteredpixel.shatteredpixeldungeon.Assets.Sprites.ROGUE, 12, 15 * 8);
        seedHeadlessTexture(HeroClass.WARRIOR.spritesheet(), 12, 15 * 8);
        com.watabou.noosa.Camera previousCamera = com.watabou.noosa.Camera.main;
        com.watabou.noosa.Camera.main = new com.watabou.noosa.Camera(0, 0, 1, 1, 1f);
        try {
            RemoteHero remote = new RemoteHero();
            remote.heroClass = HeroClass.WARRIOR;
            remote.HP = remote.HT = 20;
            remote.pos = 12 * level.width() + 12;
            if (crippled) {
                Buff.affect(remote,
                        com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple.class);
            }
            Actor.add(remote);
            level.setTestTerrain(Terrain.EMPTY, remote.pos, remote.pos + 1);
            refreshPreflightFieldOfView(remote, level);
            HeroSprite sprite = new HeroSprite(remote);
            new Group().add(sprite);
            Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                    NativeMoveStepPreflight.evaluate(remote, level, remote.pos + 1));
            return remote;
        } finally {
            com.watabou.noosa.Camera.main = previousCamera;
        }
    }

    @Test
    public void remoteHeroAttackReachUsesItsOwnWeaponRatherThanTheLocalHeroWeapon() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);

        int targetPos = remote.pos + 2;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, remote.pos + 1, targetPos);
        Rat target = addRat(targetPos, 20);

        hero.belongings.weapon = new Dagger() {
            @Override
            public int reachFactor(Char owner) {
                return 3;
            }
        };
        remote.belongings.weapon = new Dagger() {
            @Override
            public int reachFactor(Char owner) {
                return 1;
            }
        };

        Assert.assertFalse("A remote Hero must not inherit the local Hero's ranged weapon reach",
                remote.canAttack(target));

        hero.belongings.weapon = null;
        remote.belongings.weapon = new Dagger() {
            @Override
            public int reachFactor(Char owner) {
                return 3;
            }
        };
        Assert.assertTrue("A remote Hero must use the reach of its own equipped weapon",
                remote.canAttack(target));
    }

    @Test
    public void remoteHeroNativeCombatCostCaptureSpendsTheExactAttackDelayOnce() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.belongings.weapon = new Dagger();

        float cooldownBefore = remote.cooldown();
        remote.beginNativeCombatActionCostCapture();
        float nativeDelay = remote.attackDelay();
        float capturedDelay = remote.finishNativeCombatActionCostCapture();

        Assert.assertEquals("The captured action cost must match SPD's exact attackDelay",
                nativeDelay, capturedDelay, 0.0001f);
        Assert.assertEquals("RemoteHero's actor clock must spend the captured cost once",
                nativeDelay, remote.cooldown() - cooldownBefore, 0.0001f);
    }

    @Test
    public void remoteHeroSpriteConstructionKeepsTheLocalHeroSpriteOwnedByTheLocalHero() {
        seedHeadlessTexture(com.shatteredpixel.shatteredpixeldungeon.Assets.Sprites.ROGUE, 12, 15 * 8);
        seedHeadlessTexture(hero.heroClass.spritesheet(), 12, 15 * 8);

        com.watabou.noosa.Camera previousCamera = com.watabou.noosa.Camera.main;
        // CharSprite.place() uses PixelScene.align(Camera.main, ...). A headless Core test
        // has no renderer camera, so supply a minimal zoom-only camera for positioning.
        com.watabou.noosa.Camera.main = new com.watabou.noosa.Camera(0, 0, 1, 1, 1f);
        try {
            CharSprite localSprite = new CharSprite();
            hero.sprite = localSprite;

            RemoteHero remote = new RemoteHero();
            remote.heroClass = HeroClass.WARRIOR;
            remote.HP = remote.HT = 20;
            remote.pos = 12 * level.width() + 12;
            Actor.add(remote);

            HeroSprite remoteSprite = new HeroSprite(remote);
            Group remoteSpriteParent = new Group();
            remoteSpriteParent.add(remoteSprite);

            Assert.assertSame("The visual must be linked to the exact RemoteHero",
                    remote, remoteSprite.ch);
            Assert.assertSame("The remote actor owns its new sprite pointer", remoteSprite, remote.sprite);
            Assert.assertSame("Remote construction must not replace Dungeon.hero.sprite",
                    localSprite, hero.sprite);
            Assert.assertNotSame("Local and remote Heroes cannot share one sprite",
                    hero.sprite, remote.sprite);
            Assert.assertSame("The remote sprite must be attached to a Group for movement tweening",
                    remoteSpriteParent, remoteSprite.parent);
        } finally {
            com.watabou.noosa.Camera.main = previousCamera;
        }
    }

    @Test
    public void nativeMovePreflightAllowsVisibleAdjacentPlainFloorOnly() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);
        attachPreflightSprite(remote);

        int target = remote.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, target);
        refreshPreflightFieldOfView(remote, level);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.evaluate(remote, level, target));
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.NOT_ADJACENT,
                NativeMoveStepPreflight.evaluate(remote, level, target + level.width() * 2));

        remote.rooted = true;
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_ROOTED,
                NativeMoveStepPreflight.evaluate(remote, level, target));
    }

    @Test
    public void authoritativeGuestMoveCompletionReleasesThePausedHeroActorTurn() throws Exception {
        java.lang.reflect.Field current = Actor.class.getDeclaredField("current");
        current.setAccessible(true);
        Object previousCurrent = current.get(null);
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move pendingMove =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(hero.pos + 1);
        hero.curAction = pendingMove;
        try {
            current.set(null, hero);
            Assert.assertTrue("The Actor scheduler must expose the held Hero turn",
                    Actor.processing());
            hero.next();
            Assert.assertFalse("Accepted guest reconciliation must clear Actor.current so GameScene can wake it",
                    Actor.processing());
            Assert.assertSame("The original click destination must remain pending for native SPD",
                    pendingMove, hero.curAction);
        } finally {
            current.set(null, previousCurrent);
        }
    }

    @Test
    public void localLanNativeMoveCompletionRequiresTheExactOriginalActionInstance() {
        int previousPosition = hero.pos;
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction previousAction = hero.curAction;
        int destination = previousPosition + 1;
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move original =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(destination);
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move sameDestinationReplacement =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(destination);
        try {
            hero.pos = destination;
            hero.curAction = original;
            Assert.assertTrue(MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                    hero, original, original, destination));
            Assert.assertFalse("A different Move object must not consume the old completion proof",
                    MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                            hero, sameDestinationReplacement, original, destination));
            hero.curAction = sameDestinationReplacement;
            Assert.assertFalse("Changing Hero.curAction invalidates the original completion proof",
                    MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                            hero, original, original, destination));
            Assert.assertFalse("A changed Hero position must not consume the completion proof",
                    MultiplayerManager.matchesLocalLanNativeMoveCompletionAction(
                            hero, original, original, destination + 1));
        } finally {
            hero.pos = previousPosition;
            hero.curAction = previousAction;
        }
    }

    @Test
    public void localLanMoveStepResolverReturnsOnlyFirstAdjacentPathCellWithoutMutatingHero() {
        hero.pos = 12 * level.width() + 12;
        Arrays.fill(level.visited, true);
        Arrays.fill(level.mapped, true);
        level.setTestTerrain(Terrain.EMPTY, hero.pos, hero.pos + 1,
                hero.pos + 2, hero.pos + 3, hero.pos + 4);
        refreshPreflightFieldOfView(hero, level);
        attachPreflightSprite(hero);

        int source = hero.pos;
        int destination = source + 4;
        boolean[] originalFieldOfView = hero.fieldOfView;
        boolean[] fieldOfViewBefore = originalFieldOfView.clone();
        int next = LocalLanNativeMoveStep.resolveNextStep(hero, level, destination);

        Assert.assertTrue("A resolved step must exist on a visible plain-floor path", next >= 0);
        Assert.assertTrue("The authority protocol accepts one adjacent cell at a time",
                level.adjacent(source, next));
        Assert.assertNotEquals("A distant click target must not be sent as a single MOVE",
                destination, next);
        Assert.assertEquals("Path selection must not move the local Hero", source, hero.pos);
        Assert.assertSame("Path selection must not replace the local FOV array",
                originalFieldOfView, hero.fieldOfView);
        Assert.assertArrayEquals("Path selection must not mutate the local FOV contents",
                fieldOfViewBefore, hero.fieldOfView);
    }

    @Test
    public void localLanMoveStepResolverAcceptsAnAdjacentTargetAndRejectsInvalidDestinations() {
        hero.pos = 12 * level.width() + 12;
        Arrays.fill(level.visited, true);
        Arrays.fill(level.mapped, true);
        int target = hero.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, hero.pos, target);
        refreshPreflightFieldOfView(hero, level);

        Assert.assertEquals(target, LocalLanNativeMoveStep.resolveNextStep(hero, level, target));
        Assert.assertEquals(-1, LocalLanNativeMoveStep.resolveNextStep(hero, level, hero.pos));
        Assert.assertEquals(-1, LocalLanNativeMoveStep.resolveNextStep(hero, level, -1));
        Assert.assertEquals("Resolving an invalid destination must not move the local Hero",
                12 * level.width() + 12, hero.pos);
    }

    @Test
    public void localHeroNativeMovePreflightUsesTheSameFailClosedRulesAsRemoteHero() {
        hero.pos = 12 * level.width() + 12;
        int target = hero.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, hero.pos, target);
        refreshPreflightFieldOfView(hero, level);
        attachPreflightSprite(hero);

        boolean[] originalFieldOfView = hero.fieldOfView;
        boolean[] fieldOfViewBefore = originalFieldOfView.clone();
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.evaluate(hero, level, target));
        Assert.assertSame(originalFieldOfView, hero.fieldOfView);
        Assert.assertArrayEquals(fieldOfViewBefore, hero.fieldOfView);

        hero.rooted = true;
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_ROOTED,
                NativeMoveStepPreflight.evaluate(hero, level, target));
    }

    @Test
    public void nativeLocalHeroPreparedMoveUsesExactActorTurnAndRollsBackWithoutConsumingWorldRandom()
            throws Exception {
        final int source = 12 * level.width() + 12;
        final int target = source + 1;
        final long worldSeed = 0x484f53544d4f5645L;
        final Game previousActorSchedulerGame = Game.instance;
        final BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        final CountDownLatch startScheduler = new CountDownLatch(1);
        final CountDownLatch operationStaged = new CountDownLatch(1);
        final CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        final CountDownLatch renderFinalizerFinished = new CountDownLatch(1);
        final AtomicReference<Thread> operationThread = new AtomicReference<>();
        final AtomicReference<NativeMoveStepMutation.State> preparedStateAfterPreparation = new AtomicReference<>();
        final AtomicReference<NativeMoveStepMutation.State> preparedStateAfterRollback = new AtomicReference<>();
        final AtomicReference<Throwable> continuationFailure = new AtomicReference<>();
        final AtomicReference<Throwable> finalizerFailure = new AtomicReference<>();
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        final AtomicReference<Float> cooldownAfterRollback = new AtomicReference<>();
        final java.util.concurrent.atomic.AtomicInteger localHeroActCount = new java.util.concurrent.atomic.AtomicInteger();

        Random.resetGenerators();
        Random.pushGenerator(worldSeed);
        float expectedNextWorldValue = Random.Float();
        Random.popGenerator();

        Actor.clear();
        Actor.resetNextID();
        Actor.resetNativeActorSchedulerFailure();
        Actor.keepActorThreadAlive = true;
        Dungeon.hero = null;

        Hero localHero = new Hero() {
            private boolean commandSubmitted;

            @Override
            public boolean act() {
                localHeroActCount.incrementAndGet();
                if (commandSubmitted) {
                    throw new IllegalStateException("LOCAL_NATIVE_MOVE_ACT_REENTERED");
                }
                commandSubmitted = true;
                com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move moveAction =
                        (com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move) curAction;
                boolean submitted = Actor.submitNativeLocalHeroCommandAsync(
                        this, moveAction,
                        () -> {
                            operationThread.set(Thread.currentThread());
                            NativeMoveStepMutation.Prepared prepared =
                                    NativeMoveStepMutation.prepareLocal(this, level, target);
                            preparedStateAfterPreparation.set(prepared.state());
                            operationStaged.countDown();
                            return prepared;
                        },
                        (prepared, failure) -> {
                            // Render must not dereference the actor-thread Prepared handle.
                            if (failure != null) return CompletableFuture.failedFuture(failure);
                            return CompletableFuture.completedFuture("render-preflight-ok");
                        },
                        (prepared, failure) -> {
                            try {
                                if (failure != null) throw new IllegalStateException(
                                        "LOCAL_NATIVE_MOVE_RENDER_COMPLETION_FAILED", failure);
                                if (prepared == null || prepared.state() != NativeMoveStepMutation.State.PREPARED) {
                                    throw new IllegalStateException("LOCAL_NATIVE_MOVE_NOT_PREPARED");
                                }
                                if (!prepared.isReadyForAuthorityValidation()) {
                                    throw new IllegalStateException("LOCAL_NATIVE_MOVE_STAGED_STATE_NOT_READY");
                                }
                                prepared.rollback();
                                if (prepared.state() != NativeMoveStepMutation.State.ROLLED_BACK) {
                                    throw new IllegalStateException("LOCAL_NATIVE_MOVE_ROLLBACK_STATE_MISMATCH");
                                }
                                preparedStateAfterRollback.set(prepared.state());
                                if (pos != source || Actor.findChar(source) != this
                                        || Actor.findChar(target) != null) {
                                    throw new IllegalStateException("LOCAL_NATIVE_MOVE_ROLLBACK_POSITION_MISMATCH");
                                }
                                cooldownAfterRollback.set(cooldown());
                            } catch (Throwable problem) {
                                continuationFailure.set(problem);
                            } finally {
                                Actor.keepActorThreadAlive = false;
                                actorContinuationFinished.countDown();
                            }
                        },
                        failure -> {
                            finalizerFailure.set(failure);
                            renderFinalizerFinished.countDown();
                        });
                if (!submitted) {
                    throw new IllegalStateException("LOCAL_NATIVE_MOVE_MAILBOX_SUBMISSION_REJECTED");
                }
                return false;
            }
        };
        localHero.heroClass = HeroClass.WARRIOR;
        localHero.HP = localHero.HT = 20;
        localHero.pos = source;
        localHero.damageInterrupt = false;
        localHero.curAction =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(target);
        Dungeon.hero = localHero;
        Talent.initClassTalents(localHero);
        Actor.add(localHero);
        level.setTestTerrain(Terrain.EMPTY, source, target);
        Arrays.fill(level.visited, true);
        Arrays.fill(level.mapped, true);
        refreshPreflightFieldOfView(localHero, level);

        seedHeadlessTexture(HeroClass.WARRIOR.spritesheet(), 12, 15 * 8);
        com.watabou.noosa.Camera previousCamera = com.watabou.noosa.Camera.main;
        com.watabou.noosa.Camera.main = new com.watabou.noosa.Camera(0, 0, 1, 1, 1f);
        Thread scheduler = null;
        NativeActorCommandMailbox mailbox = null;
        try {
            seedHeadlessTexture(com.shatteredpixel.shatteredpixeldungeon.Assets.Sprites.ROGUE, 12, 15 * 8);
            HeroSprite sprite = new HeroSprite(localHero);
            new Group().add(sprite);
            Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                    NativeMoveStepPreflight.evaluate(localHero, level, target));
            final float localCooldownBefore = localHero.cooldown();

            scheduler = new Thread(() -> {
                try {
                    startScheduler.await();
                    Actor.process();
                } catch (Throwable failure) {
                    schedulerFailure.set(failure);
                }
            }, "NativeLocalHeroMove-Actor");
            mailbox = new NativeActorCommandMailbox(scheduler, renderQueue::add);
            Actor.bindNativeActorCommandMailbox(mailbox);
            // The headless Game instance has never rendered its initial WelcomeScene;
            // clear only this test instance's pending scene switch so Actor.process can run.
            new Game(com.shatteredpixel.shatteredpixeldungeon.scenes.WelcomeScene.class, Game.platform) {{
                requestedReset = false;
            }};

            Random.resetGenerators();
            Random.pushGenerator(worldSeed);
            try {
                scheduler.start();
                startScheduler.countDown();

                boolean staged = operationStaged.await(3, TimeUnit.SECONDS);
                Assert.assertTrue("local hero operation not staged; actCount=" + localHeroActCount.get()
                        + ", schedulerFailure=" + schedulerFailure.get()
                        + ", switchingScene=" + Game.switchingScene()
                        + ", dungeonHeroMatches=" + (Dungeon.hero == localHero)
                        + ", heroRegistered=" + Actor.chars().contains(localHero)
                        + ", pending=" + mailbox.pendingCount()
                        + ", inFlight=" + mailbox.inFlightCount(), staged);
                Assert.assertSame("The mutation must execute on Actor.process thread",
                        scheduler, operationThread.get());
                Assert.assertEquals(NativeMoveStepMutation.State.PREPARED, preparedStateAfterPreparation.get());
                Assert.assertEquals(target, localHero.pos);
                Assert.assertTrue(localHero.cooldown() > localCooldownBefore);
                Assert.assertFalse("The local Hero sprite tween must wait for authority acceptance",
                        sprite.isMoving);
                Assert.assertSame(localHero, Actor.findChar(target));
                Assert.assertNull(Actor.findChar(source));
                Assert.assertEquals(Terrain.EMPTY, level.map[target]);
                Assert.assertTrue("The Actor scheduler must remain parked during Render validation",
                        scheduler.isAlive());
                Assert.assertEquals(1, mailbox.inFlightCount());

                Runnable renderCompletion = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("The immutable Render completion must be queued", renderCompletion);
                renderCompletion.run();
                Runnable asyncCompletion = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("async CompletionStage callback missing", asyncCompletion);
                asyncCompletion.run();

                Assert.assertTrue("The Actor continuation must revalidate and roll back",
                        actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Runnable renderFinalizer = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("The final Render callback must run after Actor continuation",
                        renderFinalizer);
                renderFinalizer.run();

                Assert.assertTrue(renderFinalizerFinished.await(3, TimeUnit.SECONDS));
                scheduler.join(3000);
                Assert.assertFalse("The Actor scheduler must exit after finalization", scheduler.isAlive());
                Assert.assertNull("Actor scheduler failure", schedulerFailure.get());
                Assert.assertNull("Actor continuation failure", continuationFailure.get());
                Assert.assertNull("Render finalizer failure", finalizerFailure.get());
                Assert.assertEquals(NativeMoveStepMutation.State.ROLLED_BACK, preparedStateAfterRollback.get());
                Assert.assertEquals(source, localHero.pos);
                Assert.assertEquals(localCooldownBefore, cooldownAfterRollback.get(), 0.0001f);
                Assert.assertFalse(sprite.isMoving);
                Assert.assertSame(localHero, Actor.findChar(source));
                Assert.assertNull(Actor.findChar(target));
                Assert.assertEquals("Neutral-floor movement must not mutate terrain",
                        Terrain.EMPTY, level.map[target]);

                float actualNextWorldValue = Random.Float();
                Assert.assertEquals("The local Hero footstep draw must not advance shared dungeon RNG",
                        expectedNextWorldValue, actualNextWorldValue, 0f);
            } finally {
                Random.popGenerator();
            }
        } finally {
            Actor.keepActorThreadAlive = false;
            if (mailbox != null) {
                mailbox.invalidateContext();
                Actor.bindNativeActorCommandMailbox(null);
            }
            if (scheduler != null) {
                scheduler.interrupt();
                scheduler.join(2000);
            }
            Actor.resetNativeActorSchedulerFailure();
            com.watabou.noosa.Camera.main = previousCamera;
            Game.instance = previousActorSchedulerGame;
            Actor.clear();
            Dungeon.hero = hero;
        }
    }

    @Test
    public void remoteHeroPlainFloorMoveDoesNotAdvanceSharedDungeonRandom() {
        RemoteHero remote = createWitnessReadyRemote();
        int target = remote.pos + 1;
        final long worldSeed = 0x4d504c41594552L;

        Random.resetGenerators();
        Random.pushGenerator(worldSeed);
        float expectedNextWorldValue = Random.Float();
        Random.popGenerator();

        Random.resetGenerators();
        Random.pushGenerator(worldSeed);
        try {
            remote.move(target, true);
            float actualNextWorldValue = Random.Float();
            Assert.assertEquals("A RemoteHero footstep must not consume the shared dungeon RNG",
                    expectedNextWorldValue, actualNextWorldValue, 0f);
        } finally {
            Random.popGenerator();
        }

        Assert.assertEquals("The native plain-floor movement still updates the RemoteHero position",
                target, remote.pos);
    }

    @Test
    public void nativeLocalHostDispatcherRequiresTheRealAuthorityMatchBeforeMutation() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        final Game previousActorSchedulerGame = Game.instance;
        manager.endSession();

        final int source = 12 * level.width() + 12;
        final int target = source + 1;
        final float cooldownBefore;
        final com.watabou.noosa.Camera previousCamera = com.watabou.noosa.Camera.main;
        final java.lang.reflect.Field renderThreadField = Game.class.getDeclaredField("renderThread");
        renderThreadField.setAccessible(true);
        final Thread previousRenderThread = (Thread) renderThreadField.get(null);

        final BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        final CountDownLatch intercepted = new CountDownLatch(1);
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        final boolean previousKeepActorThreadAlive = Actor.keepActorThreadAlive;
        Thread actorThread = null;
        NativeActorCommandMailbox mailbox = null;

        try {
            Actor.clear();
            Actor.resetNextID();
            Actor.resetNativeActorSchedulerFailure();
            Actor.keepActorThreadAlive = true;
            Dungeon.depth = 1;
            Dungeon.branch = 0;
            Dungeon.level = level;

            Hero localHero = new Hero() {
                private boolean submitted;

                @Override
                public boolean act() {
                    if (submitted) throw new IllegalStateException("HOST_DISPATCH_ACT_REENTERED");
                    submitted = true;
                    boolean continueNativeAction = MultiplayerActionDispatcher.onHeroPerformAction(
                            curAction, cooldown(), SPDLevelSnapshot.currentHeroStateJson(this));
                    if (continueNativeAction) {
                        throw new IllegalStateException("HOST_MOVE_BYPASSED_NATIVE_AUTHORITY");
                    }
                    intercepted.countDown();
                    return false;
                }

                @Override
                public void rejectUnsupportedMultiplayerWorldAction() {
                    // Keep this authority test independent from the graphical HUD/GL resources.
                    discardPendingNativeWorldMutation();
                    curAction = null;
                    ready = true;
                }
            };
            localHero.heroClass = HeroClass.WARRIOR;
            localHero.HP = localHero.HT = 20;
            localHero.pos = source;
            localHero.damageInterrupt = false;
            Talent.initClassTalents(localHero);
            localHero.curAction = new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(target);
            Dungeon.hero = localHero;
            level.setTestTerrain(Terrain.EMPTY, source, target);
            Arrays.fill(level.visited, true);
            Arrays.fill(level.mapped, true);
            refreshPreflightFieldOfView(localHero, level);

            seedHeadlessTexture(com.shatteredpixel.shatteredpixeldungeon.Assets.Sprites.ROGUE, 12, 15 * 8);
            seedHeadlessTexture(HeroClass.WARRIOR.spritesheet(), 12, 15 * 8);
            com.watabou.noosa.Camera.main = new com.watabou.noosa.Camera(0, 0, 1, 1, 1f);
            new Group().add(new HeroSprite(localHero));
            cooldownBefore = localHero.cooldown();
            Actor.add(localHero);

            // This transport deliberately does not connect or receive peers. The test makes
            // only the Manager projection look PLAYING; the real authority remains in its lobby.
            ConnectedLanHostTransport transport = new ConnectedLanHostTransport();
            manager.configureLocalLanHost(transport, "local-host-player");
            manager.startSession(LANTransport.LOCAL_HOST_ENDPOINT, "local-host-player", transport, true);
            setPrivateField(manager, "roomLifecycleSession", true);
            setPrivateField(manager, "roomMembership", true);
            setPrivateField(manager, "roomSnapshotReady", true);
            setPrivateField(manager, "roomStatus", "PLAYING");
            setPrivateField(manager, "roomLifecycleVersion", 1);
            setPrivateField(manager, "roomOwnerId", "local-host-player");
            setPrivateField(manager, "roomSequence", manager.getLastSequence());

            Assert.assertTrue("the production Dispatcher must select its Host branch",
                    manager.isLocalLanHost() && manager.isLocalLanSession());
            Assert.assertFalse("LAN match start must remain gated", manager.requestRoomMatchStart());

            // Execute Render callbacks through the controlled test thread so the production
            // SPDNativeRoomAuthorityPort game-thread checks remain active and deterministic.
            renderThreadField.set(null, Thread.currentThread());
            actorThread = new Thread(() -> {
                try {
                    Actor.process();
                } catch (Throwable failure) {
                    schedulerFailure.set(failure);
                }
            }, "NativeLocalHostDispatcher-Actor");
            mailbox = new NativeActorCommandMailbox(actorThread, renderQueue::add);
            Actor.bindNativeActorCommandMailbox(mailbox);
            // Actor.process must run against a headless Game with no pending scene reset.
            new Game(com.shatteredpixel.shatteredpixeldungeon.scenes.WelcomeScene.class, Game.platform) {{
                requestedReset = false;
            }};

            actorThread.start();

            Assert.assertTrue("The exact Host Move must enter MultiplayerActionDispatcher",
                    intercepted.await(3, TimeUnit.SECONDS));
            Runnable renderAdmission = renderQueue.poll(3, TimeUnit.SECONDS);
            Assert.assertNotNull("Manager must dispatch Host admission to Render", renderAdmission);
            renderAdmission.run();

            Runnable renderFinalizer = renderQueue.poll(3, TimeUnit.SECONDS);
            Assert.assertNotNull("Authority rejection must return through the Render finalizer", renderFinalizer);
            renderFinalizer.run();

            Actor.keepActorThreadAlive = false;
            synchronized (actorThread) {
                actorThread.notifyAll();
            }
            actorThread.join(3000);

            Assert.assertFalse("Actor scheduler must leave the rejected Host turn", actorThread.isAlive());
            Assert.assertNull("Expected authority rejection is not a scheduler failure", schedulerFailure.get());
            Assert.assertFalse(Actor.hasNativeActorSchedulerFailure());
            Assert.assertEquals("LOCAL_NATIVE_HOST_MOVE_ROOM_MATCH_NOT_PLAYING",
                    manager.getRoomLifecycleError());
            Assert.assertEquals("Authority rejection must happen before Native preparation",
                    source, localHero.pos);
            Assert.assertEquals("Authority rejection must not charge movement time",
                    cooldownBefore, localHero.cooldown(), 0.0001f);
            Assert.assertNull("Rejected Host movement must clear the original pending action",
                    localHero.curAction);
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());
        } finally {
            Actor.keepActorThreadAlive = false;
            if (actorThread != null) {
                synchronized (actorThread) {
                    actorThread.notifyAll();
                }
                actorThread.interrupt();
                actorThread.join(2000);
            }
            if (mailbox != null) {
                mailbox.invalidateContext();
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            } else {
                Actor.bindNativeActorCommandMailbox(null);
            }
            manager.endSession();
            Actor.resetNativeActorSchedulerFailure();
            Actor.keepActorThreadAlive = previousKeepActorThreadAlive;
            Game.instance = previousActorSchedulerGame;
            Actor.clear();
            com.watabou.noosa.Camera.main = previousCamera;
            renderThreadField.set(null, previousRenderThread);
        }
    }
    @Test
    public void localLanHostMoveDispatcherCommitsThroughAuthenticatedAuthorityAndHostSnapshot() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        final Game previousActorSchedulerGame = Game.instance;
        final com.watabou.noosa.Camera previousCamera = com.watabou.noosa.Camera.main;
        final java.lang.reflect.Field renderThreadField = Game.class.getDeclaredField("renderThread");
        renderThreadField.setAccessible(true);
        final Thread previousRenderThread = (Thread) renderThreadField.get(null);
        final boolean previousKeepActorThreadAlive = Actor.keepActorThreadAlive;
        final com.badlogic.gdx.Application previousApplication = com.badlogic.gdx.Gdx.app;

        final int hostSource = 5 * level.width() + 5;
        final int hostTarget = hostSource + 1;
        final int guestSource = 12 * level.width() + 12;
        final String hostPlayerId = "native-host-e2e-host";
        final String guestTransportId = "native-host-e2e-guest-device";
        final String connectionId = "native-host-e2e-guest-connection";
        final BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        final CountDownLatch hostActionResumedAfterSnapshot = new CountDownLatch(1);
        final AtomicReference<com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction> expectedAction = new AtomicReference<>();
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();

        RecordingConnectedLanHostTransport transport = null;
        LocalRoomPeerClientSession guestClient = null;
        Thread actorThread = null;
        NativeActorCommandMailbox mailbox = null;
        Hero localHero = null;

        try {
            com.badlogic.gdx.Gdx.app = createSynchronousRenderQueue();
            manager.endSession();
            RoomLobbyState.clear();
            Actor.clear();
            Actor.resetNextID();
            Actor.resetNativeActorSchedulerFailure();
            Actor.keepActorThreadAlive = true;
            renderThreadField.set(null, Thread.currentThread());

            Dungeon.depth = 1;
            Dungeon.branch = 0;
            Dungeon.seed = 1234L;
            Dungeon.level = level;
            level.setTestTerrain(Terrain.EMPTY, hostSource, hostTarget, guestSource, guestSource + 1);
            Arrays.fill(level.visited, true);
            Arrays.fill(level.mapped, true);

            // HeroSprite's run animation addresses atlas frames 2..7. The ordinary
            // single-column headless placeholder lets idle() work but leaves those frames null;
            // rebuild a complete 8-frame tier strip before exercising the production tween.
            seedHeadlessHeroAnimationAtlases(localHero);
            com.watabou.noosa.Camera.main = new com.watabou.noosa.Camera(0, 0, 1, 1, 1f);
            com.shatteredpixel.shatteredpixeldungeon.items.potions.Potion.initColors();
            com.shatteredpixel.shatteredpixeldungeon.items.scrolls.Scroll.initLabels();

            localHero = new Hero() {
                @Override
                public boolean act() {
                    com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction expected = expectedAction.get();
                    if (expected != null && curAction == expected && pos == hostTarget) {
                        hostActionResumedAfterSnapshot.countDown();
                    }
                    return super.act();
                }
            };
            localHero.heroClass = HeroClass.WARRIOR;
            localHero.HP = localHero.HT = 20;
            localHero.pos = hostSource;
            localHero.damageInterrupt = false;
            Talent.initClassTalents(localHero);
            Dungeon.hero = localHero;
            refreshPreflightFieldOfView(localHero, level);
            new Group().add(new HeroSprite(localHero));
            Actor.add(localHero);

            manager.updateLastSequence(0L);
            transport = new RecordingConnectedLanHostTransport();
            manager.configureLocalLanHost(transport, hostPlayerId);
            manager.startSession(LANTransport.LOCAL_HOST_ENDPOINT, hostPlayerId, transport, true);

            Assert.assertTrue("The production Manager must activate its prepared Host transport",
                    manager.isLocalLanHost() && manager.isLocalLanSession());
            SPDNativeRoomAuthorityPort hostNativePort =
                    (SPDNativeRoomAuthorityPort) readPrivateField(manager, "localLanHostNativePort");
            LocalRoomAuthority.WorldState hostWorld = hostNativePort.currentWorld();
            NetworkMessage hostSnapshot = hostNativePort.buildCurrentSnapshotMessage();
            String hostWorldDiagnostic = hostWorld == null ? "null"
                    : "complete=" + hostWorld.completeSnapshot + ", transition=" + hostWorld.transitionPending
                    + ", seed=" + hostWorld.seed + ", seq=" + hostWorld.sequence
                    + ", depth=" + hostWorld.depth + ", branch=" + hostWorld.branch
                    + ", publisher=" + hostWorld.publisherPlayerId + "/" + hostWorld.publisherTerm
                    + ", publisherReady=" + hostWorld.publisherReady;
            Assert.assertTrue("The Host CREATE_ROOM must establish a verified local world projection; "
                    + "snapshotReady=" + manager.isRoomSnapshotReady()
                    + ", managerSeq=" + manager.getLastSequence()
                    + ", session=" + manager.getSessionState()
                    + ", roomStatus=" + manager.getRoomStatus()
                    + ", lifecycleError=" + manager.getRoomLifecycleError()
                    + ", roomLobbyError=" + RoomLobbyState.getError()
                    + ", roomLobbySnapshot=" + RoomLobbyState.isSnapshotAvailable()
                    + ", pinnedSeed=" + manager.getAuthoritativeSeed()
                    + ", dungeonSeed=" + Dungeon.seed
                    + ", levelSeed=" + Dungeon.seedCurDepth()
                    + ", roomWorld={" + hostWorldDiagnostic + "}"
                    + ", buildSnapshot=" + (hostSnapshot == null ? "null"
                        : hostSnapshot.messageType + "/" + hostSnapshot.sequence)
                    + ", isHost=" + manager.isLocalLanHost()
                    + ", isLanSession=" + manager.isLocalLanSession()
                    + ", localId=" + manager.getLocalPlayerId()
                    + ", ownerId=" + manager.getRoomOwnerId()
                    + ", isOwner=" + java.util.Objects.equals(manager.getLocalPlayerId(), manager.getRoomOwnerId())
                    + ", roomMembership=" + readPrivateField(manager, "roomMembership")
                    + ", lifecycleVersion=" + readPrivateField(manager, "roomLifecycleVersion")
                    + ", roomSeed=" + readPrivateField(manager, "roomSeed")
                    + ", roomSequence=" + readPrivateField(manager, "roomSequence")
                    + ", levelPublisher=" + manager.getLevelPublisherId() + "/" + manager.getLevelPublisherTerm(),
                    manager.isRoomSnapshotReady());
            Assert.assertEquals("The real authority roster must contain the Host",
                    1, manager.getRoomMemberCount());
            Assert.assertEquals(0L, manager.getLastSequence());
            Assert.assertNull(manager.getRoomLifecycleError());

            LocalRoomAuthority authority =
                    (LocalRoomAuthority) readPrivateField(manager, "localLanHostAuthority");
            LANLocalRoomAuthorityPeerListener peerListener =
                    (LANLocalRoomAuthorityPeerListener) readPrivateField(manager, "localLanHostPeerListener");
            Assert.assertNotNull(authority);
            Assert.assertNotNull(peerListener);

            String invitationTicket = manager.createLocalLanHostInvitationTicket();
            guestClient = new LocalRoomPeerClientSession(
                    hostPlayerId, guestTransportId, invitationTicket);
            transport.connectPeer(connectionId, guestTransportId);
            NetworkMessage challenge = transport.lastSent(connectionId);
            Assert.assertNotNull("The real peer listener must issue the invitation challenge", challenge);
            Assert.assertEquals(MessageType.ROOM_AUTH_CHALLENGE, challenge.messageType);

            NetworkMessage proof = guestClient.respondToChallenge(challenge);
            Assert.assertNotNull("The Guest must produce a challenge-bound invitation proof", proof);
            transport.sendPeerMessage(connectionId, guestTransportId, proof);
            NetworkMessage acceptedAuthentication = transport.lastSent(connectionId);
            Assert.assertNotNull(acceptedAuthentication);
            Assert.assertEquals(MessageType.ROOM_AUTH_ACCEPTED, acceptedAuthentication.messageType);
            Assert.assertTrue("The Guest must verify the Host acceptance MAC",
                    guestClient.acceptAcceptance(acceptedAuthentication));
            String guestPlayerId = guestClient.getAssignedPlayerId();
            Assert.assertNotNull(guestPlayerId);

            NetworkMessage join = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
            join.requestId = "native-host-e2e-join";
            transport.sendPeerMessage(connectionId, guestTransportId, guestClient.wrapCommand(join));
            RemotePlayer guestMember = manager.getRemotePlayer(guestPlayerId);
            Assert.assertNotNull("JOIN_ROOM must add the authenticated Guest to the real roster", guestMember);

            NetworkMessage heroSelect = new NetworkMessage(
                    MessageType.HERO_SELECT, "{\"className\":\"WARRIOR\"}");
            heroSelect.requestId = "native-host-e2e-hero-select";
            transport.sendPeerMessage(connectionId, guestTransportId, guestClient.wrapCommand(heroSelect));
            Assert.assertEquals("WARRIOR", guestMember.heroClass);

            RemoteHero guestWitness = createNativeMoveReadyRemote();
            guestWitness.pos = guestSource;
            Talent.initClassTalents(guestWitness);
            level.setTestTerrain(Terrain.EMPTY, hostSource, hostTarget, guestSource, guestSource + 1);
            refreshPreflightFieldOfView(guestWitness, level);
            String guestHeroStateJson = SPDLevelSnapshot.currentHeroStateJson(guestWitness);
            Assert.assertNotNull("The Guest READY command must use a real Native Hero proof",
                    guestHeroStateJson);
            Actor.remove(guestWitness);
            if (guestWitness.sprite != null) {
                guestWitness.sprite.remove();
                guestWitness.sprite = null;
            }

            String guestReadyPayload = MultiplayerManager.buildRoomReadyPayload(
                    true, 1234L, 0L, "WARRIOR", guestHeroStateJson);
            NetworkMessage guestReady = new NetworkMessage(MessageType.READY, guestReadyPayload);
            guestReady.requestId = "native-host-e2e-guest-ready";
            transport.sendPeerMessage(connectionId, guestTransportId, guestClient.wrapCommand(guestReady));
            Assert.assertTrue("The Guest READY proof must bootstrap its exact RemoteHero",
                    guestMember.nativeBootstrapVerified
                            && guestMember.heroInstance instanceof RemoteHero);

            Assert.assertTrue("The local Host READY operation must be accepted by the real authority",
                    manager.setRoomReady(true));
            Assert.assertTrue("Both authenticated room members must be ready",
                    manager.areAllRoomMembersReady());

            Assert.assertFalse("The production LAN match-start gate must remain closed",
                    manager.requestRoomMatchStart());
            NetworkMessage start = new NetworkMessage(MessageType.MATCH_START,
                    "{\"operation\":\"START\",\"seed\":1234,\"sequence\":0}");
            start.requestId = "native-host-e2e-authority-start";
            LocalRoomAuthority.Result started =
                    authority.handle(authority.getHostSession(), start);
            Assert.assertTrue("The actual authority must verify both Native READY proofs: "
                    + started.getErrorCode(), started.isAccepted());
            peerListener.routeAuthorityResult(started);

            Assert.assertEquals("PLAYING", manager.getRoomStatus());
            Assert.assertTrue(manager.isRoomSnapshotReady());
            Assert.assertEquals(0L, manager.getLastSequence());
            Assert.assertSame("The Host must retain its local Hero after start Snapshot restore",
                    localHero, Dungeon.hero);

            transport.clearSentMessages(connectionId);
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move moveAction =
                    new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(hostTarget);
            expectedAction.set(moveAction);
            localHero.curAction = moveAction;
            float cooldownBefore = localHero.cooldown();

            actorThread = new Thread(() -> {
                try {
                    Actor.process();
                } catch (Throwable failure) {
                    schedulerFailure.set(failure);
                }
            }, "NativeLocalLanHost-Authenticated-E2E");
            mailbox = new NativeActorCommandMailbox(actorThread, renderQueue::add);
            Actor.bindNativeActorCommandMailbox(mailbox);
            new Game(com.shatteredpixel.shatteredpixeldungeon.scenes.WelcomeScene.class, Game.platform) {{
                requestedReset = false;
            }};
            actorThread.start();

            Runnable renderAdmission = renderQueue.poll(5, TimeUnit.SECONDS);
            Assert.assertNotNull(
                    "Hero.act must enter the production Host Dispatcher and queue Render admission",
                    renderAdmission);
            renderAdmission.run();

            Runnable renderAuthorityCommit = renderQueue.poll(5, TimeUnit.SECONDS);
            Assert.assertNotNull(
                    "The admitted Host movement must reach the production Native authority commit",
                    renderAuthorityCommit);
            renderAuthorityCommit.run();

            // Completing the authority CompletionStage itself posts a second Render handoff.
            // The Actor continuation cannot run, and the mandatory Host finalizer cannot be
            // queued, until this completion callback has returned to the Render dispatcher.
            Runnable authorityCompletion = renderQueue.poll(5, TimeUnit.SECONDS);
            Assert.assertNotNull(
                    "The completed authority stage must pass through its second Render handoff",
                    authorityCompletion);
            authorityCompletion.run();
            Assert.assertEquals(
                    "The exact Host Actor reservation must stay held until its mandatory Render finalizer",
                    1, mailbox.inFlightCount());

            // GameScene.update() drains Render callbacks and wakes Actor.process() periodically.
            // The headless test has no render loop, so pump every queued handoff (including the
            // mandatory post-Actor finalizer) while providing the same scheduler pulse.
            int renderCallbacksProcessed = 0;
            long resumeDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
            while (hostActionResumedAfterSnapshot.getCount() > 0L
                    && System.nanoTime() < resumeDeadline) {
                Runnable renderCallback = renderQueue.poll(16L, TimeUnit.MILLISECONDS);
                if (renderCallback != null) {
                    renderCallback.run();
                    renderCallbacksProcessed++;
                }
                synchronized (actorThread) {
                    actorThread.notifyAll();
                }
                hostActionResumedAfterSnapshot.await(16L, TimeUnit.MILLISECONDS);
            }
            Assert.assertTrue("The queued Host Render finalizer must be processed",
                    renderCallbacksProcessed > 0);
            // On failure, retain enough evidence to distinguish authority fanout from client-side Snapshot reconciliation.
            Assert.assertEquals("Hero.act must resume only after the Host authoritative Snapshot is reconciled"
                    + "; sequence=" + manager.getLastSequence()
                    + "; lifecycleError=" + manager.getRoomLifecycleError()
                    + "; pendingResync=" + manager.hasPendingResync()
                    + "; rollbackCapture=" + WorldSnapshot.lastRollbackCaptureDiagnostic()
                    + "; snapshotRestore=" + WorldSnapshot.lastRestoreDiagnostic()
                    + "; roomSnapshotReady=" + manager.isRoomSnapshotReady()
                    + "; hostFinalizer=" + readPrivateField(manager, "localLanNativeHostMoveFinalizerDiagnostic")
                    + "; actorSchedulerFailed=" + Actor.hasNativeActorSchedulerFailure()
                    + "; hostAuthorityDeliveryCount=" + readPrivateField(peerListener, "hostAuthorityDeliveryCount")
                    + "; lastHostAuthorityDelivery=" + readPrivateField(peerListener, "lastHostAuthorityDelivery")
                    + "; hostSnapshotDeliveryCount=" + readPrivateField(peerListener, "hostSnapshotDeliveryCount")
                    + "; lastHostSnapshotDeliverySequence=" + readPrivateField(peerListener, "lastHostSnapshotDeliverySequence")
                    + "; hostMultiplayerActive=" + manager.isMultiplayerActive()
                    + "; heroPosition=" + localHero.pos
                    + "; pendingHostMove=" + readPrivateField(manager, "pendingLocalLanHostNativeMove")
                    + "; mailboxPending=" + mailbox.pendingCount()
                    + "; mailboxInFlight=" + mailbox.inFlightCount()
                    + "; renderQueuePending=" + renderQueue.size()
                    + "; renderCallbacksProcessed=" + renderCallbacksProcessed
                    + "; schedulerFailure=" + schedulerFailure.get()
                    + "; actorThreadState=" + actorThread.getState(),
                    0L, hostActionResumedAfterSnapshot.getCount());
            Actor.keepActorThreadAlive = false;
            synchronized (actorThread) {
                actorThread.notifyAll();
            }
            actorThread.join(3000L);

            Assert.assertFalse("The Host Actor scheduler must finish its completed Move turn",
                    actorThread.isAlive());
            Assert.assertNull("The production Host transaction must not fail the Actor scheduler",
                    schedulerFailure.get());
            Assert.assertFalse(Actor.hasNativeActorSchedulerFailure());
            Assert.assertSame("The exact Host Hero must survive its committed Snapshot",
                    localHero, Dungeon.hero);
            Assert.assertEquals("The local Dungeon.hero must reach its authoritative destination",
                    hostTarget, localHero.pos);
            Assert.assertTrue("Native Host MOVE must charge the genuine Hero cooldown",
                    localHero.cooldown() > cooldownBefore);
            Assert.assertEquals("The authoritative Host Snapshot must advance sequence exactly once",
                    1L, manager.getLastSequence());
            Assert.assertFalse("The one-use Host completion proof must already have been consumed",
                    manager.consumeLocalLanNativeHostMoveCompletion(localHero, moveAction));
            Assert.assertNull(manager.getRoomLifecycleError());
            Assert.assertNull("The completed Host movement must clear its pending transaction",
                    readPrivateField(manager, "pendingLocalLanHostNativeMove"));
            Assert.assertEquals(0, mailbox.pendingCount());
            Assert.assertEquals(0, mailbox.inFlightCount());

            java.util.EnumMap<MessageType, Integer> guestDeliveryCounts =
                    new java.util.EnumMap<>(MessageType.class);
            for (NetworkMessage frame : transport.sentMessages(connectionId)) {
                if (frame.messageType != MessageType.ROOM_AUTHENTICATED_FRAME) continue;
                NetworkMessage delivered = guestClient.unwrapDelivery(frame);
                Assert.assertNotNull(
                        "Every Guest result must remain authenticated and recipient-bound", delivered);
                MessageType type = delivered.messageType;
                guestDeliveryCounts.put(type, guestDeliveryCounts.containsKey(type)
                        ? guestDeliveryCounts.get(type) + 1 : 1);
                Assert.assertEquals("Guest delivery must carry the committed room sequence",
                        1L, delivered.sequence);
            }
            Assert.assertEquals("The Guest must receive one committed EventBatch",
                    Integer.valueOf(1), guestDeliveryCounts.get(MessageType.EVENT_BATCH));
            Assert.assertEquals("The Guest must receive one full post-action Snapshot",
                    Integer.valueOf(1), guestDeliveryCounts.get(MessageType.SNAPSHOT));
            Assert.assertEquals("The Guest must receive one authoritative RoomState",
                    Integer.valueOf(1), guestDeliveryCounts.get(MessageType.ROOM_STATE));
            Assert.assertNull("A Host-originated move must not fabricate guest ACTION_ACCEPTED",
                    guestDeliveryCounts.get(MessageType.ACTION_ACCEPTED));
        } finally {
            Actor.keepActorThreadAlive = false;
            if (actorThread != null) {
                synchronized (actorThread) {
                    actorThread.notifyAll();
                }
                actorThread.interrupt();
                actorThread.join(2000L);
            }
            if (mailbox != null) {
                mailbox.invalidateContext();
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            } else {
                Actor.bindNativeActorCommandMailbox(null);
            }
            if (guestClient != null) guestClient.close();
            manager.endSession();
            com.badlogic.gdx.Gdx.app = previousApplication;
            RoomLobbyState.clear();
            Actor.resetNativeActorSchedulerFailure();
            Actor.keepActorThreadAlive = previousKeepActorThreadAlive;
            Game.instance = previousActorSchedulerGame;
            Actor.clear();
            TargetHealthIndicator.instance = null;
            Dungeon.hero = null;
            Dungeon.level = null;
            com.watabou.noosa.Camera.main = previousCamera;
            renderThreadField.set(null, previousRenderThread);
        }
    }
    private static com.badlogic.gdx.Application createSynchronousRenderQueue() {
        return (com.badlogic.gdx.Application) java.lang.reflect.Proxy.newProxyInstance(
                com.badlogic.gdx.Application.class.getClassLoader(),
                new Class<?>[]{com.badlogic.gdx.Application.class}, (proxy, method, args) -> {
                    if ("postRunnable".equals(method.getName())) {
                        ((Runnable) args[0]).run();
                        return null;
                    }
                    if ("toString".equals(method.getName())) return "SynchronousRenderQueue";
                    if ("hashCode".equals(method.getName())) return System.identityHashCode(proxy);
                    if ("equals".equals(method.getName())) return proxy == args[0];
                    Class<?> result = method.getReturnType();
                    if (!result.isPrimitive() || result == void.class) return null;
                    if (result == boolean.class) return false;
                    if (result == char.class) return (char) 0;
                    if (result == long.class) return 0L;
                    if (result == float.class) return 0F;
                    if (result == double.class) return 0D;
                    return 0;
                });
    }
    @Test
    public void localHostNativeMoveSnapshotTimeoutHoldsPendingAndIgnoresLateSnapshot() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.endSession();

        long generation = manager.getSessionGeneration();
        Hero hero = new Hero();
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move action =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(73);
        hero.curAction = action;
        hero.pos = 72;

        MultiplayerManager.PendingLocalLanHostNativeMove pending =
                new MultiplayerManager.PendingLocalLanHostNativeMove(
                        "host-timeout-request", generation, "local-host-player",
                        71, 72, 73, action, hero, null);
        setPrivateField(manager, "pendingLocalLanHostNativeMove", pending);
        setPrivateField(manager, "completedLocalLanHostNativeMoveGeneration", generation);
        setPrivateField(manager, "completedLocalLanHostNativeMoveDestination", 73);
        setPrivateField(manager, "completedLocalLanHostNativeMoveAction", action);

        try {
            manager.armLocalLanNativeHostMoveResponseTimeout(pending, 25L);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
            while (!pending.stalled && System.nanoTime() < deadline) {
                Thread.sleep(5L);
            }

            Assert.assertTrue("Host response watchdog must expire the outstanding snapshot wait",
                    pending.stalled);
            Assert.assertEquals("LOCAL_NATIVE_HOST_MOVE_SNAPSHOT_TIMEOUT",
                    manager.getRoomLifecycleError());
            Assert.assertNull("The fired watchdog must release its timer handle", pending.timeoutTask);
            setPrivateField(manager, "roomLifecycleError", null);
            Assert.assertEquals("A later ROOM_STATE must not erase the active Host timeout diagnostic",
                    "LOCAL_NATIVE_HOST_MOVE_SNAPSHOT_TIMEOUT", manager.getRoomLifecycleError());
            Assert.assertEquals("Timeout must revoke any previously minted one-use completion proof",
                    -1L, readPrivateLongField(manager, "completedLocalLanHostNativeMoveGeneration"));

            manager.onLocalLanNativeMoveSnapshotApplied(8L);
            Assert.assertSame("A late Snapshot cannot clear an integrity-held Host move",
                    pending, readPrivateField(manager, "pendingLocalLanHostNativeMove"));
            Assert.assertFalse("A timed-out movement cannot mint a completion proof",
                    manager.consumeLocalLanNativeHostMoveCompletion(hero, action));
        } finally {
            manager.endSession();
        }

        Assert.assertNull("Ending the session clears the quarantined pending marker",
                readPrivateField(manager, "pendingLocalLanHostNativeMove"));
    }
    @Test
    public void nativeLocalHostMoveTransactionFinalizesOnlyAfterActorCommitAndReleasesLease() throws Exception {
        NativeLocalHostMoveRun run = runNativeLocalHostMoveTransaction(true, false);

        Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.COMMITTED, run.outcome);
        Assert.assertNull(run.actorFailure);
        Assert.assertNull(run.schedulerFailure);
        Assert.assertNull(run.renderFinalizerFailure);
        Assert.assertTrue(run.authorityCommitCalled);
        Assert.assertEquals(Thread.currentThread(), run.authorityCommitThread);
        Assert.assertTrue(run.authorityFinalized);
        Assert.assertTrue(run.authorityResultAccepted);
        Assert.assertTrue("The finalized Host result must include recipient-bound deliveries",
                run.authorityDeliveryCount >= 2);
        Assert.assertEquals(8L, run.roomSequence);
        Assert.assertEquals(run.target, run.finalPosition);
        Assert.assertTrue(run.finalCooldown > run.cooldownBefore);
        Assert.assertTrue(run.leaseReleased);
        Assert.assertFalse(run.leaseQuarantined);
        Assert.assertFalse(run.actorSchedulerFailed);
    }

    @Test
    public void nativeLocalHostMoveAuthorityRejectionRollsBackAndReleasesLease() throws Exception {
        NativeLocalHostMoveRun run = runNativeLocalHostMoveTransaction(false, false);

        Assert.assertEquals(
                NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_REJECTION,
                run.outcome);
        Assert.assertNotNull(run.actorFailure);
        Assert.assertEquals("HOST_TEST_AUTHORITY_REJECTION", run.actorFailure.getMessage());
        Assert.assertNull(run.schedulerFailure);
        Assert.assertTrue(run.authorityCommitCalled);
        Assert.assertFalse(run.authorityFinalized);
        Assert.assertEquals(7L, run.roomSequence);
        Assert.assertEquals(run.source, run.finalPosition);
        Assert.assertEquals(run.cooldownBefore, run.finalCooldown, 0.0001f);
        Assert.assertTrue(run.leaseReleased);
        Assert.assertFalse(run.leaseQuarantined);
        Assert.assertFalse(run.actorSchedulerFailed);
    }

    @Test
    public void nativeLocalHostMoveRollbackFailureQuarantinesTheRoomLease() throws Exception {
        NativeLocalHostMoveRun run = runNativeLocalHostMoveTransaction(false, true);

        Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.ROLLBACK_FAILED, run.outcome);
        Assert.assertNotNull(run.actorFailure);
        Assert.assertTrue("Rollback failure must remain visible to the Actor continuation",
                hasCauseMessage(run.actorFailure, "NATIVE_MOVE_ROLLBACK_FAILED"));
        Assert.assertTrue(run.authorityCommitCalled);
        Assert.assertFalse(run.authorityFinalized);
        Assert.assertEquals(7L, run.roomSequence);
        Assert.assertEquals(run.source, run.finalPosition);
        Assert.assertTrue(run.leaseQuarantined);
        Assert.assertFalse(run.leaseReleased);
        Assert.assertTrue(run.leaseReleaseRejected);
        Assert.assertTrue(run.followupAdmissionBlocked);
        Assert.assertTrue("The scheduler must enter its terminal fail-closed state",
                run.actorSchedulerFailed);
        Assert.assertEquals(Terrain.HIGH_GRASS, run.targetTerrainAfterRun);
    }

    private NativeLocalHostMoveRun runNativeLocalHostMoveTransaction(
            boolean acceptAuthority, boolean driftWitnessBeforeAuthorityReply) throws Exception {
        final int source = 12 * level.width() + 12;
        final int target = source + 1;
        final String requestId = "host-local-transaction-" + source
                + (acceptAuthority ? "-accept" : driftWitnessBeforeAuthorityReply ? "-rollback-fail" : "-reject");
        final Game previousActorSchedulerGame = Game.instance;
        final com.watabou.noosa.Camera previousCamera = com.watabou.noosa.Camera.main;
        final BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        final CountDownLatch startScheduler = new CountDownLatch(1);
        final CountDownLatch commandIntercepted = new CountDownLatch(1);
        final CountDownLatch authorityCommitCalled = new CountDownLatch(1);
        final CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        final CountDownLatch renderFinalizerFinished = new CountDownLatch(1);
        final CompletableFuture<NativeMoveStepMailboxTransaction.AuthorityResult> authorityReply =
                new CompletableFuture<>();
        final AtomicReference<NativeMoveTransaction.Request> requestRef = new AtomicReference<>();
        final AtomicReference<LocalRoomAuthority.NativeMutationLease> leaseRef = new AtomicReference<>();
        final AtomicReference<NativeMoveStepMailboxTransaction.Outcome> actorOutcome = new AtomicReference<>();
        final AtomicReference<Throwable> actorFailure = new AtomicReference<>();
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        final AtomicReference<Throwable> renderFinalizerFailure = new AtomicReference<>();
        final AtomicReference<Thread> authorityCommitThread = new AtomicReference<>();
        final AtomicBoolean authorityCommitWasCalled = new AtomicBoolean(false);
        final AtomicBoolean authorityFinalized = new AtomicBoolean(false);
        final AtomicBoolean authorityResultAccepted = new AtomicBoolean(false);
        final AtomicInteger authorityDeliveryCount = new AtomicInteger();

        Actor.clear();
        Actor.resetNativeActorSchedulerFailure();
        Actor.keepActorThreadAlive = true;
        final NativeLocalHostMoveFixture room =
                new NativeLocalHostMoveFixture(requestId, source, target);

        Hero localHero = new Hero() {
            private boolean commandSubmitted;

            @Override
            public boolean act() {
                if (commandSubmitted) {
                    throw new IllegalStateException("HOST_NATIVE_MOVE_ACT_REENTERED");
                }
                commandSubmitted = true;
                com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move moveAction =
                        (com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move) curAction;
                boolean submitted = NativeMoveStepMailboxTransaction.submitAuthoritativeLocal(
                        this, moveAction, level, target, "host-player",
                        requestRef, leaseRef,
                        () -> {
                            LocalRoomAuthority.NativeMoveAdmission admission =
                                    room.admit(requestId, source, target);
                            if (!admission.isAdmitted()) {
                                throw new IllegalStateException(admission.getErrorCode());
                            }
                            requestRef.set(admission.getRequest());
                            leaseRef.set(admission.getLease());
                            return CompletableFuture.completedFuture(null);
                        },
                        () -> Dungeon.hero == this && Dungeon.level == level && curAction == moveAction,
                        (request, prepared) -> {
                            authorityCommitWasCalled.set(true);
                            authorityCommitThread.set(Thread.currentThread());
                            authorityCommitCalled.countDown();
                            return authorityReply;
                        },
                        (outcome, failure) -> {
                            actorOutcome.set(outcome);
                            actorFailure.set(failure);
                            Actor.keepActorThreadAlive = false;
                            actorContinuationFinished.countDown();
                        },
                        (outcome, failure) -> {
                            renderFinalizerFailure.set(failure);
                            if (outcome == NativeMoveStepMailboxTransaction.Outcome.COMMITTED
                                    && failure == null) {
                                NativeMoveTransaction.Request request = requestRef.get();
                                NativeMoveTransaction.Commit commit =
                                        NativeMoveTransactionTest.validCommitFor(request);
                                LocalRoomAuthority.Result finalized =
                                        room.authority.finalizeLocalHostNativeMoveCommit(
                                                leaseRef.get(), request, commit);
                                authorityFinalized.set(true);
                                authorityResultAccepted.set(finalized.isAccepted());
                                authorityDeliveryCount.set(finalized.getDeliveries().size());
                            }
                            renderFinalizerFinished.countDown();
                        });
                if (!submitted) {
                    throw new IllegalStateException("HOST_NATIVE_MOVE_TRANSACTION_SUBMISSION_REJECTED");
                }
                commandIntercepted.countDown();
                return false;
            }
        };

        localHero.heroClass = HeroClass.WARRIOR;
        localHero.HP = localHero.HT = 20;
        localHero.pos = source;
        localHero.damageInterrupt = false;
        localHero.curAction = new com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction.Move(target);
        Dungeon.hero = localHero;
        Talent.initClassTalents(localHero);
        Actor.add(localHero);
        room.bindLocalHero(localHero);
        level.setTestTerrain(Terrain.EMPTY, source, target);
        Arrays.fill(level.visited, true);
        Arrays.fill(level.mapped, true);
        refreshPreflightFieldOfView(localHero, level);

        seedHeadlessTexture(HeroClass.WARRIOR.spritesheet(), 12, 15 * 8);
        com.watabou.noosa.Camera.main = new com.watabou.noosa.Camera(0, 0, 1, 1, 1f);
        Thread scheduler = null;
        NativeActorCommandMailbox mailbox = null;
        try {
            seedHeadlessTexture(com.shatteredpixel.shatteredpixeldungeon.Assets.Sprites.ROGUE, 12, 15 * 8);
            HeroSprite sprite = new HeroSprite(localHero);
            new Group().add(sprite);
            Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                    NativeMoveStepPreflight.evaluate(localHero, level, target));
            final float cooldownBefore = localHero.cooldown();

            scheduler = new Thread(() -> {
                try {
                    startScheduler.await();
                    Actor.process();
                } catch (Throwable failure) {
                    schedulerFailure.set(failure);
                }
            }, "NativeLocalHostMove-Actor");
            mailbox = new NativeActorCommandMailbox(scheduler, renderQueue::add);
            Actor.bindNativeActorCommandMailbox(mailbox);
            new Game(com.shatteredpixel.shatteredpixeldungeon.scenes.WelcomeScene.class, Game.platform) {{
                requestedReset = false;
            }};

            scheduler.start();
            startScheduler.countDown();
            Assert.assertTrue("Host Hero action must be intercepted by the mailbox",
                    commandIntercepted.await(3, TimeUnit.SECONDS));

            Runnable renderAdmission = renderQueue.poll(3, TimeUnit.SECONDS);
            Assert.assertNotNull("Initial Host admission must be dispatched to Render", renderAdmission);
            renderAdmission.run();
            Runnable admissionCompletion = renderQueue.poll(3, TimeUnit.SECONDS);
            Assert.assertNotNull("Initial Host admission completion must return through Render",
                    admissionCompletion);
            admissionCompletion.run();

            Runnable authorityDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
            Assert.assertNotNull("Prepared Host Hero step must dispatch authority work on Render",
                    authorityDispatch);
            authorityDispatch.run();
            Assert.assertTrue("Render authority callback must receive the immutable prepared result",
                    authorityCommitCalled.await(3, TimeUnit.SECONDS));
            Assert.assertTrue("The Actor scheduler remains parked while Host authority is pending",
                    scheduler.isAlive());

            NativeMoveTransaction.Request admittedRequest = requestRef.get();
            LocalRoomAuthority.NativeMutationLease admittedLease = leaseRef.get();
            Assert.assertNotNull(admittedRequest);
            Assert.assertNotNull(admittedLease);
            Assert.assertEquals(source, admittedRequest.fromPosition);
            Assert.assertEquals(target, admittedRequest.targetPosition);
            Assert.assertTrue(admittedLease.isOpenForActorContinuation());
            Assert.assertEquals(target, localHero.pos);
            Assert.assertTrue(localHero.cooldown() > cooldownBefore);
            Assert.assertFalse("Host movement must not animate before authority acceptance", sprite.isMoving);

            if (driftWitnessBeforeAuthorityReply) {
                // Simulate an out-of-band Native world mutation while the prepared journal owns
                // the Actor turn. Rollback must refuse to claim recovery over this changed cell.
                level.map[target] = Terrain.HIGH_GRASS;
            }

            authorityReply.complete(acceptAuthority
                    ? NativeMoveStepMailboxTransaction.AuthorityResult.accepted(
                            NativeMoveTransactionTest.validCommitFor(admittedRequest))
                    : NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                            "HOST_TEST_AUTHORITY_REJECTION"));

            Runnable authorityCompletion = renderQueue.poll(3, TimeUnit.SECONDS);
            Assert.assertNotNull("Authority result must return through Render before Actor continuation",
                    authorityCompletion);
            authorityCompletion.run();

            Assert.assertTrue("The owner Actor continuation must finish after the authority verdict",
                    actorContinuationFinished.await(3, TimeUnit.SECONDS));
            Runnable renderFinalizer = renderQueue.poll(3, TimeUnit.SECONDS);
            Assert.assertNotNull("Host lease finalizer must run on Render after Actor continuation",
                    renderFinalizer);
            renderFinalizer.run();
            Assert.assertTrue("Host Render finalizer callback must complete",
                    renderFinalizerFinished.await(3, TimeUnit.SECONDS));

            scheduler.join(3000);
            Assert.assertFalse("Actor scheduler must leave the Host turn after transaction finalization",
                    scheduler.isAlive());

            NativeLocalHostMoveRun run = new NativeLocalHostMoveRun();
            run.source = source;
            run.target = target;
            run.outcome = actorOutcome.get();
            run.actorFailure = actorFailure.get();
            run.schedulerFailure = schedulerFailure.get();
            run.authorityCommitCalled = authorityCommitWasCalled.get();
            run.authorityCommitThread = authorityCommitThread.get();
            run.authorityFinalized = authorityFinalized.get();
            run.authorityResultAccepted = authorityResultAccepted.get();
            run.authorityDeliveryCount = authorityDeliveryCount.get();
            run.roomSequence = room.port.world.sequence;
            run.finalPosition = localHero.pos;
            run.cooldownBefore = cooldownBefore;
            run.finalCooldown = localHero.cooldown();
            run.targetTerrainAfterRun = level.map[target];
            run.leaseReleased = admittedLease.isReleased();
            run.leaseQuarantined = admittedLease.isQuarantined();
            if (run.leaseQuarantined) {
                run.leaseReleaseRejected = !admittedLease.release();
                LocalRoomAuthority.NativeMoveAdmission retry =
                        room.admit(requestId + "-followup", source, target);
                run.followupAdmissionBlocked = !retry.isAdmitted()
                        && "ROOM_NATIVE_MUTATION_IN_PROGRESS".equals(retry.getErrorCode());
            }
            run.actorSchedulerFailed = Actor.hasNativeActorSchedulerFailure();
            run.renderFinalizerFailure = renderFinalizerFailure.get();
            return run;
        } finally {
            Actor.keepActorThreadAlive = false;
            if (mailbox != null) {
                mailbox.invalidateContext();
                Actor.bindNativeActorCommandMailbox(null);
            }
            if (scheduler != null) {
                scheduler.interrupt();
                scheduler.join(2000);
            }
            Actor.resetNativeActorSchedulerFailure();
            com.watabou.noosa.Camera.main = previousCamera;
            Game.instance = previousActorSchedulerGame;
            Actor.clear();
            Dungeon.hero = hero;
        }
    }
    @Test
    public void nativeMoveStepMutationStagesNeutralFloorStepAndRestoresOnRollback() {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        int target = source + 1;
        float cooldownBefore = remote.cooldown();
        boolean spriteVisibleBefore = remote.sprite.visible;
        boolean[] fovReference = remote.fieldOfView;
        boolean[] fovBefore = fovReference.clone();

        NativeMoveStepMutation.Prepared prepared =
                NativeMoveStepMutation.prepare(remote, level, target);
        Assert.assertEquals(NativeMoveStepMutation.State.PREPARED, prepared.state());
        Assert.assertTrue("Only the narrowly permitted actor/cooldown delta may remain staged",
                prepared.isReadyForAuthorityValidation());
        Assert.assertEquals(target, remote.pos);
        Assert.assertTrue("A native movement step must spend the SPD movement cost",
                remote.cooldown() > cooldownBefore);
        Assert.assertFalse("The asynchronous sprite tween must wait for authoritative acceptance",
                remote.sprite.isMoving);
        Assert.assertNull(Actor.findChar(source));
        Assert.assertSame(remote, Actor.findChar(target));
        Assert.assertEquals("Level terrain remains untouched", Terrain.EMPTY, level.map[target]);

        prepared.rollback();

        Assert.assertEquals(NativeMoveStepMutation.State.ROLLED_BACK, prepared.state());
        Assert.assertEquals(source, remote.pos);
        Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
        Assert.assertSame(fovReference, remote.fieldOfView);
        Assert.assertArrayEquals(fovBefore, remote.fieldOfView);
        Assert.assertEquals(spriteVisibleBefore, remote.sprite.visible);
        Assert.assertFalse(remote.sprite.isMoving);
        Assert.assertSame(remote, Actor.findChar(source));
        Assert.assertNull(Actor.findChar(target));
        Assert.assertEquals(Terrain.EMPTY, level.map[target]);
    }

    @Test
    public void nativeMoveStepMutationCommitsOnlyAfterActorRevalidation() {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        int target = source + 1;
        float cooldownBefore = remote.cooldown();

        NativeMoveStepMutation.Prepared prepared =
                NativeMoveStepMutation.prepare(remote, level, target);
        Assert.assertTrue(prepared.isReadyForAuthorityValidation());
        float cooldownAfter = remote.cooldown();

        prepared.commit();

        Assert.assertEquals(NativeMoveStepMutation.State.COMMITTED, prepared.state());
        Assert.assertEquals(target, remote.pos);
        Assert.assertEquals(cooldownAfter, remote.cooldown(), 0.0001f);
        Assert.assertTrue(cooldownAfter > cooldownBefore);
        Assert.assertSame(remote, Actor.findChar(target));
        Assert.assertNull(Actor.findChar(source));

        try {
            prepared.rollback();
            Assert.fail("A committed Native move cannot be rolled back");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("NATIVE_MOVE_ALREADY_COMMITTED", expected.getMessage());
        }
        prepared.close();
        Assert.assertEquals(NativeMoveStepMutation.State.COMMITTED, prepared.state());
        Assert.assertEquals(target, remote.pos);
    }
    @Test
    public void nativeMoveStepMutationUsesActualScaledCooldownDelta() {
        RemoteHero remote = createNativeMoveReadyRemote(true);
        int source = remote.pos;
        float cooldownBefore = remote.cooldown();

        NativeMoveStepMutation.Prepared prepared =
                NativeMoveStepMutation.prepare(remote, level, source + 1);
        Assert.assertEquals(NativeMoveStepMutation.State.PREPARED, prepared.state());
        Assert.assertTrue("Cripple must scale the neutral-floor action cost through Hero.speed()",
                prepared.cooldownAfter() - cooldownBefore > 1.9f);
        Assert.assertEquals("Cripple halves movement speed, so one step costs two ticks",
                2f, prepared.cooldownAfter() - cooldownBefore, 0.0001f);
        Assert.assertTrue(prepared.isReadyForAuthorityValidation());

        prepared.rollback();
        Assert.assertEquals(source, remote.pos);
        Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
    }

    @Test
    public void nativeMoveStepMutationCloseDefaultsToRollback() {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        float cooldownBefore = remote.cooldown();

        try (NativeMoveStepMutation.Prepared prepared =
                     NativeMoveStepMutation.prepare(remote, level, source + 1)) {
            Assert.assertEquals(NativeMoveStepMutation.State.PREPARED, prepared.state());
            Assert.assertEquals(source + 1, remote.pos);
        }

        Assert.assertEquals(source, remote.pos);
        Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
        Assert.assertFalse(remote.sprite.isMoving);
        Assert.assertSame(remote, Actor.findChar(source));
        Assert.assertNull(Actor.findChar(source + 1));
    }

    @Test
    public void nativeMoveStepMutationFailsClosedWhenOccupancyChangesUnexpectedTerrain() {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        int target = source + 1;
        float cooldownBefore = remote.cooldown();
        level.mutateAfterNextRemoteHeroOccupancy(target);

        IllegalStateException failure = null;
        try {
            NativeMoveStepMutation.prepare(remote, level, target);
        } catch (IllegalStateException expected) {
            failure = expected;
        }

        Assert.assertNotNull("An unjournaled Level mutation must reject the prepared step", failure);
        Assert.assertTrue("The known world mutation must remain visible for diagnosis",
                level.map[target] == Terrain.DOOR);
        Assert.assertEquals("The actor-owned position is compensated even when world rollback fails",
                source, remote.pos);
        Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
        Assert.assertFalse(remote.sprite.isMoving);
        Assert.assertSame(remote, Actor.findChar(source));
        Assert.assertNull(Actor.findChar(target));
        Assert.assertTrue("The failure must expose a sticky rollback failure",
                containsNativeMoveRollbackFailure(failure));
    }

    @Test
    public void nativeMoveStepMailboxTransactionCompletesActorRenderActorThenRollsBack() throws Exception {
        runNativeMoveStepMailboxTransaction(true);
    }

    @Test
    public void nativeMoveStepMailboxTransactionRollsBackWhenRenderRejects() throws Exception {
        runNativeMoveStepMailboxTransaction(false);
    }

    @Test
    public void nativeMoveStepMailboxTransactionStopsSchedulerWhenPreparationRollbackFails() throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        final int source = remote.pos;
        final int target = source + 1;
        final float cooldownBefore = remote.cooldown();
        level.mutateAfterNextRemoteHeroOccupancy(target);

        final AtomicReference<Runnable> renderCallback = new AtomicReference<>();
        final AtomicReference<NativeMoveStepMailboxTransaction.Outcome> outcome = new AtomicReference<>();
        final AtomicReference<Throwable> completionFailure = new AtomicReference<>();
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        final AtomicBoolean renderValidatorInvoked = new AtomicBoolean(false);
        final CountDownLatch commandConsumed = new CountDownLatch(1);
        final CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        final CountDownLatch actorSchedulerFinished = new CountDownLatch(1);

        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, command -> {
                        if (!renderCallback.compareAndSet(null, command)) {
                            throw new IllegalStateException("NATIVE_MOVE_TEST_RENDER_CALLBACK_OVERLAP");
                        }
                    });
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(NativeMoveStepMailboxTransaction.submit(remote, level, target,
                        prepared -> {
                            renderValidatorInvoked.set(true);
                            return true;
                        }, (completedOutcome, failure) -> {
                            outcome.set(completedOutcome);
                            completionFailure.set(failure);
                            actorContinuationFinished.countDown();
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(remote));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(remote);
                    } catch (Throwable failure) {
                        schedulerFailure.set(failure);
                        commandConsumed.countDown();
                    } finally {
                        actorSchedulerFinished.countDown();
                    }
                });

                Assert.assertTrue(commandConsumed.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(source, remote.pos);
                Assert.assertEquals(Terrain.DOOR, level.map[target]);

                Runnable callback = renderCallback.getAndSet(null);
                Assert.assertNotNull(callback);
                callback.run();

                Assert.assertTrue(actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Assert.assertTrue(actorSchedulerFinished.await(3, TimeUnit.SECONDS));
                Assert.assertFalse("The Render validator must not run after preparation failed",
                        renderValidatorInvoked.get());
                Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.PREPARATION_FAILED,
                        outcome.get());
                Assert.assertNotNull(completionFailure.get());
                Assert.assertTrue("A failed Native rollback must fail the owner Actor scheduler",
                        schedulerFailure.get() instanceof IllegalStateException);
                Assert.assertTrue("The mailbox must enter its terminal state after rollback failure",
                        mailbox.isClosed());
                Assert.assertEquals("The unexpected world mutation must remain visible for diagnosis",
                        Terrain.DOOR, level.map[target]);
                Assert.assertEquals(source, remote.pos);
                Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
                Assert.assertSame(remote, Actor.findChar(source));
                Assert.assertNull(Actor.findChar(target));
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }

    @Test
    public void nativeMoveAuthorityExplicitRejectionRollsBackWithoutTerminallyClosingMailbox() throws Exception {
        runNativeMoveAuthorityResult(
                NativeMoveStepMailboxTransaction.AuthorityResult.rejected("STALE_WORLD_SEQUENCE"),
                NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_REJECTION,
                "STALE_WORLD_SEQUENCE", false);
    }

    @Test
    public void nativeMoveAuthorityInvalidAcceptedCommitRollsBackAndStopsScheduler() throws Exception {
        runNativeMoveAuthorityResult(
                NativeMoveStepMailboxTransaction.AuthorityResult.accepted(
                        new NativeMoveTransaction.Commit(null, null, null, null)),
                NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_INVALID_AUTHORITY_COMMIT,
                "NATIVE_MOVE_AUTHORITY_COMMIT_INVALID", true);
    }

    @Test
    public void nativeMoveAuthorityTimeoutRollsBackAndStopsScheduler() throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        final int source = remote.pos;
        final int target = source + 1;
        final float cooldownBefore = remote.cooldown();
        final String playerId = "remote-player";
        final NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                playerId, "native-move-timeout-" + source, 1L, 2L, 0L,
                Math.max(1, Dungeon.depth), Math.max(0, Dungeon.branch),
                "host-player", 1L, source, target);

        final BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        final CompletableFuture<NativeMoveStepMailboxTransaction.AuthorityResult> authorityReply =
                new CompletableFuture<>();
        final AtomicReference<NativeMoveStepMailboxTransaction.Outcome> outcome = new AtomicReference<>();
        final AtomicReference<Throwable> completionFailure = new AtomicReference<>();
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        final CountDownLatch commandConsumed = new CountDownLatch(1);
        final CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        final CountDownLatch actorSchedulerFinished = new CountDownLatch(1);

        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, renderQueue::add);
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(NativeMoveStepMailboxTransaction.submitAuthoritative(
                        remote, level, target, playerId, request, () -> true,
                        (moveRequest, prepared) -> authorityReply,
                        (completedOutcome, failure) -> {
                            outcome.set(completedOutcome);
                            completionFailure.set(failure);
                            actorContinuationFinished.countDown();
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(remote));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(remote);
                    } catch (Throwable failure) {
                        schedulerFailure.set(failure);
                        commandConsumed.countDown();
                    } finally {
                        actorSchedulerFinished.countDown();
                    }
                });

                Assert.assertTrue(commandConsumed.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(target, remote.pos);
                Runnable authorityDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull(authorityDispatch);
                authorityDispatch.run();
                Assert.assertEquals(1, mailbox.inFlightCount());
                Assert.assertFalse(actorContinuationFinished.await(100, TimeUnit.MILLISECONDS));

                authorityReply.completeExceptionally(new TimeoutException("authority-timeout"));
                Runnable timeoutDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Timeout must return through Render before Actor continuation",
                        timeoutDispatch);
                timeoutDispatch.run();

                Assert.assertTrue(actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Assert.assertTrue(actorSchedulerFinished.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_FAILURE,
                        outcome.get());
                Assert.assertTrue(completionFailure.get() instanceof TimeoutException);
                Assert.assertEquals("authority-timeout", completionFailure.get().getMessage());
                Assert.assertTrue(schedulerFailure.get() instanceof IllegalStateException);
                Assert.assertTrue(mailbox.isClosed());
                Assert.assertEquals(source, remote.pos);
                Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
                Assert.assertSame(remote, Actor.findChar(source));
                Assert.assertNull(Actor.findChar(target));
                Assert.assertFalse(remote.sprite.isMoving);
                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertEquals(0, mailbox.inFlightCount());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }
    @Test
    public void authoritativeMoveRoomLeaseReleasesOnRenderOnlyAfterActorRollback() throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        int target = source + 1;
        float cooldownBefore = remote.cooldown();
        NativeRoomMoveLeaseFixture room =
                new NativeRoomMoveLeaseFixture(remote, "lease-authority-reject-" + source, source, target);

        BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        AtomicReference<NativeMoveStepMailboxTransaction.Outcome> outcome = new AtomicReference<>();
        AtomicReference<Throwable> completionFailure = new AtomicReference<>();
        AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        AtomicReference<NativeMoveStepMailboxTransaction.Outcome> renderOutcome = new AtomicReference<>();
        AtomicBoolean renderFinalizerSawOpenLease = new AtomicBoolean(false);
        CountDownLatch commandConsumed = new CountDownLatch(1);
        CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        CountDownLatch actorSchedulerFinished = new CountDownLatch(1);

        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderQueue::add);
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(NativeMoveStepMailboxTransaction.submitAuthoritative(
                        remote, level, target, room.request.playerId, room.request, room.lease,
                        () -> true,
                        (moveRequest, prepared) -> CompletableFuture.completedFuture(
                                NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                        "TEST_AUTHORITATIVE_REJECTION")),
                        (completedOutcome, failure) -> {
                            outcome.set(completedOutcome);
                            completionFailure.set(failure);
                            actorContinuationFinished.countDown();
                        }, (renderCompletedOutcome, renderFailure) -> {
                            renderOutcome.set(renderCompletedOutcome);
                            renderFinalizerSawOpenLease.set(room.lease.isOpenForActorContinuation());
                            Assert.assertNotNull("Render finalizer must receive the confirmed rejection cause", renderFailure);
                            Assert.assertEquals("TEST_AUTHORITATIVE_REJECTION", renderFailure.getMessage());
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(remote));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(remote);
                    } catch (Throwable failure) {
                        schedulerFailure.set(failure);
                        commandConsumed.countDown();
                    } finally {
                        actorSchedulerFinished.countDown();
                    }
                });

                Assert.assertTrue(commandConsumed.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(target, remote.pos);

                Runnable authorityDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Prepared move must reach the Render authority adapter", authorityDispatch);
                authorityDispatch.run();

                Runnable authorityReplyDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Authority result must return through Render", authorityReplyDispatch);
                authorityReplyDispatch.run();

                Assert.assertTrue("Actor must finish rollback before lease release",
                        actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(
                        NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_REJECTION,
                        outcome.get());
                Assert.assertEquals("TEST_AUTHORITATIVE_REJECTION", completionFailure.get().getMessage());
                Assert.assertEquals(source, remote.pos);
                Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
                Assert.assertFalse(remote.sprite.isMoving);
                Assert.assertFalse("Lease must stay held until the Render finalizer executes",
                        room.lease.isReleased());
                Assert.assertEquals(1, mailbox.inFlightCount());

                Runnable releaseDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Actor completion must enqueue exact lease release on Render",
                        releaseDispatch);
                releaseDispatch.run();

                Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_AUTHORITY_REJECTION,
                        renderOutcome.get());
                Assert.assertTrue("Render finalizer must run while the exact room lease is still open",
                        renderFinalizerSawOpenLease.get());
                Assert.assertTrue(room.lease.isReleased());
                Assert.assertTrue(actorSchedulerFinished.await(3, TimeUnit.SECONDS));
                Assert.assertNull(schedulerFailure.get());
                Assert.assertEquals(0, mailbox.inFlightCount());
                Assert.assertFalse(mailbox.isClosed());

                LocalRoomAuthority.NativeMutationLeaseResult next =
                        room.authority.acquireNativeMutationLease(room.guest,
                                "lease-after-actor-rollback-" + source,
                                room.port.world.seed, room.port.world.sequence,
                                room.port.world.depth, room.port.world.branch,
                                room.port.world.publisherPlayerId, room.port.world.publisherTerm);
                Assert.assertTrue("Room-wide slot must reopen only after Render release: " + next.getErrorCode(), next.isAcquired());
                Assert.assertTrue(next.getLease().release());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }

    @Test
    public void authoritativeNativeMoveCommitFinalizesRoomBeforeReleasingGuestLease() throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        int target = source + 1;
        level.setTestTerrain(Terrain.EMPTY, source, target);
        refreshPreflightFieldOfView(remote, level);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        LocalRoomAuthorityTest.FakeNativePort port = new LocalRoomAuthorityTest.FakeNativePort();
        port.requiredGameThread = Thread.currentThread();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = LocalRoomAuthorityTest.startTwoPlayerCoopMatch(
                authority, "native-move-success-" + source, source);
        port.boundRemoteHero = remote;
        port.boundRemotePlayerId = guest.getPlayerId();

        String requestId = "native-move-success-request-" + source;
        NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                guest.getPlayerId(), requestId, port.world.seed, 444L, port.world.sequence,
                port.world.depth, port.world.branch, port.world.publisherPlayerId,
                port.world.publisherTerm, source, target);
        Assert.assertTrue("The exact guest MOVE descriptor must be valid", request.isValid());

        String wirePayload = "{\"expectedSeed\":" + request.expectedSeed
                + ",\"expectedLevelSeed\":" + request.expectedLevelSeed
                + ",\"expectedSequence\":" + request.expectedSequence
                + ",\"expectedDepth\":" + request.expectedDepth
                + ",\"expectedBranch\":" + request.expectedBranch
                + ",\"expectedPublisherId\":" + new Json().toJson(request.expectedPublisherId)
                + ",\"expectedPublisherTerm\":" + request.expectedPublisherTerm
                + ",\"fromPosition\":" + request.fromPosition
                + ",\"targetPosition\":" + request.targetPosition + "}";        NetworkMessage wireRequest = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST, wirePayload);
        wireRequest.requestId = request.requestId;
        wireRequest.senderId = guest.getPlayerId();
        wireRequest.sequence = request.expectedSequence;

        LocalRoomAuthority.NativeMutationLeaseResult leaseResult = authority.acquireNativeMutationLease(
                guest, request.requestId, request.expectedSeed, request.expectedSequence,
                request.expectedDepth, request.expectedBranch,
                request.expectedPublisherId, request.expectedPublisherTerm);
        Assert.assertTrue("The exact authenticated guest lease must be acquired: "
                + leaseResult.getErrorCode(), leaseResult.isAcquired());
        LocalRoomAuthority.NativeMutationLease lease = leaseResult.getLease();
        Assert.assertTrue(lease.isBoundToRemoteHeroOnGameThread(remote));

        try {
            NativeMoveTransaction.Commit commit = NativeMoveTransactionTest.validCommitFor(request);
            Assert.assertTrue("The authority receipt must match the exact request", commit.isValidFor(request));
            LocalRoomAuthority.Result finalized =
                    authority.finalizeNativeMoveCommit(lease, request, wireRequest, commit);
            Assert.assertTrue("The room finalizer must accept the exact Native receipt: "
                    + finalized.getErrorCode(), finalized.isAccepted());
            Assert.assertFalse("The lease remains held until the mailbox releases it", lease.isReleased());
            Assert.assertTrue("The mailbox releases the lease after finalization", lease.release());
            Assert.assertTrue(lease.isReleased());
            Assert.assertEquals(8L, port.world.sequence);
            Assert.assertEquals(1, port.localSequenceCommitCalls);
            Assert.assertEquals(7L, port.lastExpectedLocalSequence);
            Assert.assertEquals(8L, port.lastCommittedLocalSequence);

            java.util.Map<String, java.util.EnumMap<MessageType, Integer>> countsByRecipient =
                    new java.util.HashMap<>();
            for (LocalRoomAuthority.Delivery delivery : finalized.getDeliveries()) {
                String recipient = delivery.getRecipientPlayerId();
                Assert.assertTrue(guest.getPlayerId().equals(recipient) || "host-player".equals(recipient));
                java.util.EnumMap<MessageType, Integer> counts = countsByRecipient.get(recipient);
                if (counts == null) {
                    counts = new java.util.EnumMap<>(MessageType.class);
                    countsByRecipient.put(recipient, counts);
                }
                NetworkMessage delivered = delivery.getMessage();
                Assert.assertEquals(8L, delivered.sequence);
                MessageType type = delivered.messageType;
                counts.put(type, counts.containsKey(type) ? counts.get(type) + 1 : 1);
                if (type == MessageType.ACTION_ACCEPTED) {
                    Assert.assertEquals(guest.getPlayerId(), recipient);
                } else if (type == MessageType.ROOM_STATE) {
                    JsonValue roomState = new JsonReader().parse(delivered.payloadJson);
                    Assert.assertEquals(8L, roomState.getLong("sequence"));
                    Assert.assertEquals("NATIVE_MOVE_COMMITTED", roomState.getString("reason"));
                }
            }
            Assert.assertEquals(2, countsByRecipient.size());
            Assert.assertEquals(Integer.valueOf(1),
                    countsByRecipient.get(guest.getPlayerId()).get(MessageType.ACTION_ACCEPTED));
            Assert.assertFalse(countsByRecipient.get("host-player").containsKey(MessageType.ACTION_ACCEPTED));
            for (String recipient : new String[]{guest.getPlayerId(), "host-player"}) {
                java.util.EnumMap<MessageType, Integer> counts = countsByRecipient.get(recipient);
                Assert.assertEquals(Integer.valueOf(1), counts.get(MessageType.EVENT_BATCH));
                Assert.assertEquals(Integer.valueOf(1), counts.get(MessageType.SNAPSHOT));
                Assert.assertEquals(Integer.valueOf(1), counts.get(MessageType.ROOM_STATE));
            }

            LocalRoomAuthority.Result replay = authority.replayProcessedNativeMoveRequest(guest, wireRequest);
            Assert.assertNotNull(replay);
            Assert.assertTrue(replay.isAccepted());
            Assert.assertEquals(2, replay.getDeliveries().size());
            Assert.assertEquals(MessageType.ACTION_ACCEPTED, replay.getDeliveries().get(0).getMessage().messageType);
            Assert.assertEquals(MessageType.ROOM_STATE, replay.getDeliveries().get(1).getMessage().messageType);
            Assert.assertFalse(replay.getDeliveries().stream().anyMatch(
                    item -> item.getMessage().messageType == MessageType.EVENT_BATCH));
            Assert.assertFalse(replay.getDeliveries().stream().anyMatch(
                    item -> item.getMessage().messageType == MessageType.SNAPSHOT));
            Assert.assertEquals("Replay must not commit a second local sequence",
                    1, port.localSequenceCommitCalls);
        } finally {
            if (!lease.isReleased()) lease.release();
            RoomLobbyState.clear();
        }
    }
    @Test
    public void productionNativeMoveAuthorityBuildsNativeReceiptAndAdvancesNativeSequence() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.endSession();
        RoomLobbyState.clear();
        Dungeon.seed = 1234L;
        TestTransport transport = new TestTransport();
        manager.startSession("native-move-production-adapter", "host-player", transport, true);
        Assert.assertTrue("The connected local host must pin the exact Dungeon seed",
                manager.setLocalAuthoritySeed(1234L));
        manager.updateLastSequence(7L);
        com.shatteredpixel.shatteredpixeldungeon.items.potions.Potion.initColors();
        com.shatteredpixel.shatteredpixeldungeon.items.scrolls.Scroll.initLabels();

        RemoteHero initialGuest = createNativeMoveReadyRemote();
        Talent.initClassTalents(initialGuest);
        int source = initialGuest.pos;
        int target = source + 1;
        String heroStateJson = SPDLevelSnapshot.currentHeroStateJson(initialGuest);
        Assert.assertNotNull("A real Native guest proof must be captured", heroStateJson);
        Actor.remove(initialGuest);
        if (initialGuest.sprite != null) {
            initialGuest.sprite.remove();
            initialGuest.sprite = null;
        }

        SPDNativeRoomAuthorityPort nativePort = new SPDNativeRoomAuthorityPort(() -> true);
        java.util.concurrent.atomic.AtomicBoolean useNativeRoomWorld =
                new java.util.concurrent.atomic.AtomicBoolean(false);
        LocalRoomAuthorityTest.FakeNativePort roomPort = new LocalRoomAuthorityTest.FakeNativePort();
        roomPort.requiredGameThread = Thread.currentThread();

        LocalRoomAuthority.NativeRoomAuthorityPort adapter =
                new LocalRoomAuthority.NativeRoomAuthorityPort() {
            @Override public boolean isOnGameThread() {
                return roomPort.isOnGameThread();
            }
            @Override public LocalRoomAuthority.WorldState currentWorld() {
                return useNativeRoomWorld.get() ? nativePort.currentWorld() : roomPort.currentWorld();
            }
            @Override public Long currentLevelSeed() {
                return useNativeRoomWorld.get() ? nativePort.currentLevelSeed() : roomPort.currentLevelSeed();
            }
            @Override public boolean commitLocalNativeMoveSequence(long expectedSequence, long committedSequence) {
                if (!useNativeRoomWorld.get()) {
                    return roomPort.commitLocalNativeMoveSequence(expectedSequence, committedSequence);
                }
                roomPort.localSequenceCommitCalls++;
                roomPort.lastExpectedLocalSequence = expectedSequence;
                roomPort.lastCommittedLocalSequence = committedSequence;
                boolean committed = nativePort.commitLocalNativeMoveSequence(expectedSequence, committedSequence);
                if (committed) roomPort.world = nativePort.currentWorld();
                return committed;
            }
            @Override public boolean supportsGameMode(String gameMode) {
                return roomPort.supportsGameMode(gameMode);
            }
            @Override public RemoteHero resolveAuthenticatedRemoteHero(String playerId) {
                return roomPort.resolveAuthenticatedRemoteHero(playerId);
            }
            @Override public boolean isBoundToAuthenticatedActor(String playerId, RemoteHero actor) {
                return roomPort.isBoundToAuthenticatedActor(playerId, actor);
            }
            @Override public boolean claimInitialPublisher(String playerId, long expectedSeed, long expectedSequence) {
                return roomPort.claimInitialPublisher(playerId, expectedSeed, expectedSequence);
            }
            @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                    String playerId, String className, String heroState, long expectedSeed, long expectedSequence) {
                return roomPort.validateReadyProof(playerId, className, heroState, expectedSeed, expectedSequence);
            }
            @Override public boolean canStartMatch(String gameMode, long seed, long sequence,
                    java.util.List<LocalRoomAuthority.MemberView> roster) {
                return roomPort.canStartMatch(gameMode, seed, sequence, roster);
            }
            @Override public NetworkMessage buildCurrentSnapshotMessage() {
                return roomPort.buildCurrentSnapshotMessage();
            }
            @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                    String playerId, long expectedSeed, long expectedSequence, boolean inMatch) {
                return roomPort.commitPlayerLeave(playerId, expectedSeed, expectedSequence, inMatch);
            }
            @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                    String disconnectedPlayerId, long expectedSeed, long expectedSequence, long expectedPublisherTerm,
                    boolean ownerDisconnected, boolean lobby, boolean inMatch) {
                return roomPort.commitPublisherDisconnect(disconnectedPlayerId, expectedSeed, expectedSequence,
                        expectedPublisherTerm, ownerDisconnected, lobby, inMatch);
            }
        };

        LocalRoomAuthority roomAuthority =
                new LocalRoomAuthority("host-player", "host-connection", adapter);
        LocalRoomAuthority.Session guest = LocalRoomAuthorityTest.startTwoPlayerCoopMatch(
                roomAuthority, "native-move-production-adapter-" + source, source);
        String guestId = guest.getPlayerId();
        manager.applyLevelPublisherChange("host-player", roomPort.world.publisherTerm);
        useNativeRoomWorld.set(true);
        Assert.assertEquals("The room and Native port must share the publisher term",
                roomPort.world.publisherTerm, nativePort.currentWorld().publisherTerm);

        String roomStatePayload = "{\"lifecycleVersion\":1,\"roomCreated\":true,\"roomClosed\":false,"
                + "\"roomStatus\":\"PLAYING\",\"gameStatus\":\"PLAYING\",\"ownerId\":\"host-player\","
                + "\"gameMode\":\"COOP_DUNGEON\",\"survivalRulesVersion\":null,\"survivalMaxDepth\":null,"
                + "\"seed\":1234,\"depth\":" + Dungeon.depth + ",\"sequence\":7,"
                + "\"maxPlayers\":" + RoomAuthorityRules.forMode("COOP_DUNGEON").getMaxPlayers()
                + ",\"memberCount\":2,\"allReady\":true,\"worldSnapshotReady\":true,\"members\":["
                + "{\"playerId\":\"host-player\",\"className\":\"WARRIOR\",\"state\":\"ALIVE\",\"ready\":true,\"connected\":true},"
                + "{\"playerId\":" + new Json().toJson(guestId)
                + ",\"className\":\"WARRIOR\",\"state\":\"ALIVE\",\"ready\":true,\"connected\":true}],"
                + "\"reason\":\"MATCH_STARTED\"}";        manager.applyRoomState(new NetworkMessage(MessageType.ROOM_STATE, roomStatePayload));
        Assert.assertNull("The production roster must satisfy room lifecycle validation", RoomLobbyState.getError());
        com.shatteredpixel.shatteredpixeldungeon.multiplayer.RemotePlayer remotePlayer =
                manager.getRemotePlayer(guestId);
        Assert.assertNotNull("The authoritative roster must create the connected remote member", remotePlayer);

        String levelJson = SPDLevelSnapshot.currentLevelJson();
        JsonValue levelRoot = new JsonReader().parse(levelJson);
        Assert.assertTrue("The live level snapshot must satisfy the Native schema",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(
                        levelJson, Dungeon.depth, Dungeon.seedCurDepth()));
        Assert.assertTrue("The live Hero must match its embedded Native proof",
                SPDNativeRoomAuthorityPort.sameNativeHeroProofProjection(
                        SPDLevelSnapshot.currentHeroStateJson(Dungeon.hero),
                        levelRoot.getString("heroStateJson"), true));

        LocalRoomAuthority.WorldState nativeWorld = nativePort.currentWorld();
        Assert.assertNotNull("The real Dungeon state must produce a Native world view", nativeWorld);
        Assert.assertTrue("The real Dungeon snapshot must satisfy the full Native schema",
                nativeWorld.completeSnapshot);
        Assert.assertTrue("The local host must be the ready level publisher", nativeWorld.publisherReady);

        LocalRoomAuthority.ValidatedHeroState guestProof = nativePort.validateReadyProof(
                guestId, "WARRIOR", heroStateJson, 1234L, 7L);
        Assert.assertNotNull("The production Native bootstrap must accept the guest Hero proof", guestProof);
        Assert.assertTrue(remotePlayer.nativeBootstrapVerified);
        Assert.assertTrue(remotePlayer.heroInstance instanceof RemoteHero);
        RemoteHero remote = (RemoteHero) remotePlayer.heroInstance;
        Assert.assertSame(remote, nativePort.resolveAuthenticatedRemoteHero(guestId));

        if (remote.sprite == null || remote.sprite.parent == null) {
            com.watabou.noosa.Camera previousCamera = com.watabou.noosa.Camera.main;
            try {
                com.watabou.noosa.Camera.main = new com.watabou.noosa.Camera(0, 0, 1, 1, 1f);
                if (remote.sprite != null) {
                    remote.sprite.remove();
                    remote.sprite = null;
                }
                HeroSprite heroSprite = new HeroSprite(remote);
                new Group().add(heroSprite);
            } finally {
                com.watabou.noosa.Camera.main = previousCamera;
            }
        }
        Assert.assertEquals("Guest sprite must be attached before preflight",
                NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.validateSprite(remote));
        level.setTestTerrain(Terrain.EMPTY, source, target);
        refreshPreflightFieldOfView(remote, level);
        Assert.assertEquals("The production guest MOVE must pass Native preflight",
                NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.evaluate(remote, level, target));
        roomPort.boundRemoteHero = remote;
        roomPort.boundRemotePlayerId = guestId;

        long levelSeed = Dungeon.seedCurDepth();
        String requestId = "native-move-production-request-" + source;
        NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                guestId, requestId, 1234L, levelSeed, 7L, Dungeon.depth, Dungeon.branch,
                roomPort.world.publisherPlayerId, roomPort.world.publisherTerm, source, target);
        Assert.assertTrue("The production MOVE request must be valid for this Dungeon", request.isValid());
        String wirePayload = "{\"expectedSeed\":" + request.expectedSeed
                + ",\"expectedLevelSeed\":" + request.expectedLevelSeed
                + ",\"expectedSequence\":" + request.expectedSequence
                + ",\"expectedDepth\":" + request.expectedDepth
                + ",\"expectedBranch\":" + request.expectedBranch
                + ",\"expectedPublisherId\":" + new Json().toJson(request.expectedPublisherId)
                + ",\"expectedPublisherTerm\":" + request.expectedPublisherTerm
                + ",\"fromPosition\":" + request.fromPosition
                + ",\"targetPosition\":" + request.targetPosition + "}";
        NetworkMessage wireRequest = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST, wirePayload);
        wireRequest.requestId = request.requestId;
        wireRequest.senderId = guestId;
        wireRequest.sequence = request.expectedSequence;

        LocalRoomAuthority.NativeMutationLeaseResult leaseResult = roomAuthority.acquireNativeMutationLease(
                guest, request.requestId, request.expectedSeed, request.expectedSequence,
                request.expectedDepth, request.expectedBranch,
                request.expectedPublisherId, request.expectedPublisherTerm);
        Assert.assertTrue("The production request must acquire its exact room lease: "
                + leaseResult.getErrorCode(), leaseResult.isAcquired());
        LocalRoomAuthority.NativeMutationLease lease = leaseResult.getLease();
        Assert.assertTrue("The room lease must bind the production RemoteHero",
                lease.isBoundToRemoteHeroOnGameThread(remote));
        Assert.assertEquals("The host world must begin at the request sequence",
                7L, manager.getLastSequence());
        float cooldownBefore = remote.cooldown();
        BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        AtomicReference<NativeMoveTransaction.Commit> nativeCommit = new AtomicReference<>();
        AtomicReference<NativeMoveStepMailboxTransaction.Outcome> actorOutcome = new AtomicReference<>();
        AtomicReference<Throwable> actorCompletionFailure = new AtomicReference<>();
        AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        AtomicBoolean nativeSequenceCommitted = new AtomicBoolean(false);
        AtomicReference<LocalRoomAuthority.Result> finalizedRoomResult = new AtomicReference<>();
        CountDownLatch commandConsumed = new CountDownLatch(1);
        CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        CountDownLatch actorSchedulerFinished = new CountDownLatch(1);
        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderQueue::add);
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(NativeMoveStepMailboxTransaction.submitAuthoritative(
                        remote, level, target, guestId, request, lease,
                        lease::isOpenForActorContinuation,
                        (moveRequest, prepared) -> {
                            Assert.assertSame(request, moveRequest);
                            Assert.assertTrue("The exact room lease must still be current on Render",
                                    lease.isCurrentOnGameThread());
                            Assert.assertTrue("The lease must still resolve the production RemoteHero",
                                    lease.isBoundToRemoteHeroOnGameThread(remote));
                            NativeMoveTransaction.Commit commit =
                                    nativePort.commitMove(moveRequest, prepared);
                            Assert.assertNotNull(
                                    "The production Native adapter must build the commit from the live Dungeon",
                                    commit);
                            Assert.assertTrue(commit.isValidFor(moveRequest));
                            nativeCommit.set(commit);
                            return CompletableFuture.completedFuture(
                                    NativeMoveStepMailboxTransaction.AuthorityResult.accepted(commit));
                        },
                        (completedOutcome, failure) -> {
                            actorOutcome.set(completedOutcome);
                            actorCompletionFailure.set(failure);
                            actorContinuationFinished.countDown();
                        },
                        (completedOutcome, failure) -> {
                            Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.COMMITTED,
                                    completedOutcome);
                            Assert.assertNull(failure);
                            Assert.assertTrue("The lease must remain current through room finalization",
                                    lease.isCurrentOnGameThread());
                            LocalRoomAuthority.Result finalized = roomAuthority.finalizeNativeMoveCommit(
                                    lease, request, wireRequest, nativeCommit.get());
                            Assert.assertTrue("The real room finalizer must accept the production Native commit: "
                                    + finalized.getErrorCode(), finalized.isAccepted());
                            finalizedRoomResult.set(finalized);
                            nativeSequenceCommitted.set(true);
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(remote));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(remote);
                    } catch (Throwable failure) {
                        schedulerFailure.set(failure);
                        commandConsumed.countDown();
                    } finally {
                        actorSchedulerFinished.countDown();
                    }
                });

                Assert.assertTrue(commandConsumed.await(3, TimeUnit.SECONDS));
                Assert.assertEquals("Native Actor preparation must stage the requested cell",
                        target, remote.pos);
                Assert.assertTrue("The native movement must spend its actual cooldown",
                        remote.cooldown() > cooldownBefore);

                Runnable authorityDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("The prepared production request must reach the real adapter on Render",
                        authorityDispatch);
                authorityDispatch.run();

                NativeMoveTransaction.Commit produced = nativeCommit.get();
                Assert.assertNotNull(produced);
                Assert.assertEquals(MessageType.ACTION_ACCEPTED, produced.acceptedAction.messageType);
                Assert.assertEquals(MessageType.EVENT_BATCH, produced.eventBatch.messageType);
                Assert.assertEquals(MessageType.SNAPSHOT, produced.postActionSnapshot.messageType);
                Assert.assertEquals(8L, produced.acceptedAction.sequence);
                Assert.assertEquals(8L, produced.eventBatch.sequence);
                Assert.assertEquals(8L, produced.postActionSnapshot.sequence);

                JsonValue accepted = new JsonReader().parse(produced.acceptedAction.payloadJson);
                Assert.assertEquals("ACCEPTED", accepted.getString("status"));
                Assert.assertEquals("PLAYER_MOVED", accepted.getString("eventType"));
                Assert.assertEquals(8L, accepted.getLong("sequence"));
                Assert.assertEquals(guestId, accepted.get("action").getString("playerId"));
                Assert.assertEquals(source, accepted.get("action").getInt("fromPos"));
                Assert.assertEquals(target, accepted.get("action").getInt("pos"));

                JsonValue eventBatch = new JsonReader().parse(produced.eventBatch.payloadJson);
                Assert.assertEquals(1, eventBatch.size);
                Assert.assertEquals("PLAYER_MOVED", eventBatch.child.getString("eventType"));
                Assert.assertEquals(guestId,
                        eventBatch.child.get("action").getString("playerId"));
                Assert.assertEquals(source, eventBatch.child.get("action").getInt("fromPos"));
                Assert.assertEquals(target, eventBatch.child.get("action").getInt("pos"));

                JsonValue snapshot = new JsonReader().parse(produced.postActionSnapshot.payloadJson);
                Assert.assertEquals(8L, snapshot.getLong("sequence"));
                Assert.assertEquals(1234L, snapshot.getLong("seed"));
                Assert.assertEquals("COOP_DUNGEON", snapshot.getString("gameMode"));
                Assert.assertTrue(snapshot.get("level").isObject());
                JsonValue snapshotPlayers = snapshot.get("players");
                Assert.assertEquals(2, snapshotPlayers.size);
                boolean guestAtTarget = false;
                boolean publisherPresent = false;
                for (JsonValue player = snapshotPlayers.child; player != null; player = player.next) {
                    String playerId = player.getString("player_id");
                    if (guestId.equals(playerId)) {
                        guestAtTarget = player.getInt("pos") == target;
                    }
                    if ("host-player".equals(playerId)) publisherPresent = true;
                }
                Assert.assertTrue("The complete native snapshot must contain the moved guest at target",
                        guestAtTarget);
                Assert.assertTrue("The complete native snapshot must retain the host publisher",
                        publisherPresent);
                Assert.assertEquals("The prepared MOVE must be the real Native commit",
                        target, remote.pos);

                Runnable authorityReplyDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("The accepted production authority result must return through Render",
                        authorityReplyDispatch);
                authorityReplyDispatch.run();
                Assert.assertTrue(actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.COMMITTED, actorOutcome.get());
                Assert.assertNull(actorCompletionFailure.get());
                Assert.assertEquals(target, remote.pos);

                Runnable renderFinalizer = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("The real Native sequence checkpoint must run after Actor commit",
                        renderFinalizer);
                renderFinalizer.run();
                Assert.assertTrue(nativeSequenceCommitted.get());
                Assert.assertEquals(8L, manager.getLastSequence());
                Assert.assertEquals(8L, nativePort.currentWorld().sequence);
                Assert.assertTrue(nativePort.currentWorld().completeSnapshot);
                Assert.assertEquals(8L, roomPort.currentWorld().sequence);
                Assert.assertEquals(1, roomPort.localSequenceCommitCalls);
                Assert.assertEquals(7L, roomPort.lastExpectedLocalSequence);
                Assert.assertEquals(8L, roomPort.lastCommittedLocalSequence);
                Assert.assertTrue(lease.isReleased());

                LocalRoomAuthority.Result finalized = finalizedRoomResult.get();
                Assert.assertNotNull(finalized);
                java.util.Map<String, java.util.EnumMap<MessageType, Integer>> deliveriesByPlayer =
                        new java.util.HashMap<>();
                for (LocalRoomAuthority.Delivery delivery : finalized.getDeliveries()) {
                    String recipient = delivery.getRecipientPlayerId();
                    Assert.assertTrue("Every finalizer delivery must target one authenticated room member",
                            guestId.equals(recipient) || "host-player".equals(recipient));
                    java.util.EnumMap<MessageType, Integer> counts = deliveriesByPlayer.get(recipient);
                    if (counts == null) {
                        counts = new java.util.EnumMap<>(MessageType.class);
                        deliveriesByPlayer.put(recipient, counts);
                    }
                    MessageType type = delivery.getMessage().messageType;
                    Assert.assertEquals("All finalized messages must carry the committed room sequence",
                            8L, delivery.getMessage().sequence);
                    counts.put(type, counts.containsKey(type) ? counts.get(type) + 1 : 1);
                    if (type == MessageType.ACTION_ACCEPTED) {
                        Assert.assertEquals("The direct acceptance receipt belongs only to the moving guest",
                                guestId, recipient);
                        Assert.assertSame(nativeCommit.get().acceptedAction, delivery.getMessage());
                    } else if (type == MessageType.EVENT_BATCH) {
                        Assert.assertSame(nativeCommit.get().eventBatch, delivery.getMessage());
                    } else if (type == MessageType.SNAPSHOT) {
                        Assert.assertSame(nativeCommit.get().postActionSnapshot, delivery.getMessage());
                    } else if (type == MessageType.ROOM_STATE) {
                        JsonValue committedRoomState = new JsonReader().parse(delivery.getMessage().payloadJson);
                        Assert.assertEquals(8L, committedRoomState.getLong("sequence"));
                        Assert.assertEquals("PLAYING", committedRoomState.getString("gameStatus"));
                        Assert.assertEquals("NATIVE_MOVE_COMMITTED", committedRoomState.getString("reason"));
                    }
                }
                Assert.assertEquals(2, deliveriesByPlayer.size());
                Assert.assertEquals("Only the guest receives one direct ACTION_ACCEPTED",
                        Integer.valueOf(1),
                        deliveriesByPlayer.get(guestId).get(MessageType.ACTION_ACCEPTED));
                Assert.assertFalse("The host must not receive the guest-only direct ACTION_ACCEPTED",
                        deliveriesByPlayer.get("host-player").containsKey(MessageType.ACTION_ACCEPTED));
                for (String recipient : new String[]{guestId, "host-player"}) {
                    java.util.EnumMap<MessageType, Integer> counts = deliveriesByPlayer.get(recipient);
                    Assert.assertEquals("Each member receives one authoritative MOVE EventBatch",
                            Integer.valueOf(1), counts.get(MessageType.EVENT_BATCH));
                    Assert.assertEquals("Each member receives one complete post-MOVE snapshot",
                            Integer.valueOf(1), counts.get(MessageType.SNAPSHOT));
                    Assert.assertEquals("Each member receives the committed room state",
                            Integer.valueOf(1), counts.get(MessageType.ROOM_STATE));
                }

                LocalRoomAuthority.Result retry =
                        roomAuthority.replayProcessedNativeMoveRequest(guest, wireRequest);
                Assert.assertNotNull("The exact production MOVE retry must replay its cached receipt", retry);
                Assert.assertTrue(retry.isAccepted());
                Assert.assertEquals("An exact retry returns the cached receipt plus current direct room state",
                        2, retry.getDeliveries().size());
                Assert.assertEquals(guestId, retry.getDeliveries().get(0).getRecipientPlayerId());
                Assert.assertEquals(MessageType.ACTION_ACCEPTED,
                        retry.getDeliveries().get(0).getMessage().messageType);
                Assert.assertEquals(guestId, retry.getDeliveries().get(1).getRecipientPlayerId());
                Assert.assertEquals(MessageType.ROOM_STATE,
                        retry.getDeliveries().get(1).getMessage().messageType);
                Assert.assertEquals(8L, retry.getDeliveries().get(1).getMessage().sequence);
                JsonValue replayRoomState = new JsonReader().parse(
                        retry.getDeliveries().get(1).getMessage().payloadJson);
                Assert.assertEquals(8L, replayRoomState.getLong("sequence"));
                Assert.assertEquals("REQUEST_REPLAY", replayRoomState.getString("reason"));
                Assert.assertFalse("An exact retry must not fan out the MOVE EventBatch again",
                        retry.getDeliveries().stream().anyMatch(
                                item -> item.getMessage().messageType == MessageType.EVENT_BATCH));
                Assert.assertFalse("An exact retry must not fan out the Native snapshot again",
                        retry.getDeliveries().stream().anyMatch(
                                item -> item.getMessage().messageType == MessageType.SNAPSHOT));
                Assert.assertEquals("An exact retry must not repeat the Native sequence commit",
                        1, roomPort.localSequenceCommitCalls);

                Assert.assertTrue(actorSchedulerFinished.await(3, TimeUnit.SECONDS));
                Assert.assertNull(schedulerFailure.get());
                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertEquals(0, mailbox.inFlightCount());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        } finally {
            RoomLobbyState.clear();
        }
    }
    @Test
    public void renderFinalizerFailureAfterActorCommitQuarantinesNativeMoveLease() throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        int target = source + 1;
        float cooldownBefore = remote.cooldown();
        NativeRoomMoveLeaseFixture room =
                new NativeRoomMoveLeaseFixture(remote, "lease-finalizer-failure-" + source, source, target);

        BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        AtomicReference<NativeMoveStepMailboxTransaction.Outcome> outcome = new AtomicReference<>();
        AtomicReference<Throwable> completionFailure = new AtomicReference<>();
        AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        AtomicReference<Throwable> renderFinalizerFailure = new AtomicReference<>();
        AtomicBoolean renderFinalizerSawOpenLease = new AtomicBoolean(false);
        CountDownLatch commandConsumed = new CountDownLatch(1);
        CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        CountDownLatch actorSchedulerFinished = new CountDownLatch(1);

        NativeMoveTransaction.Commit acceptedCommit = NativeMoveTransactionTest.validCommitFor(room.request);
        Assert.assertTrue("Test fixture must produce a valid authority commit for the exact request",
                acceptedCommit.isValidFor(room.request));

        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderQueue::add);
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(NativeMoveStepMailboxTransaction.submitAuthoritative(
                        remote, level, target, room.request.playerId, room.request, room.lease,
                        () -> true,
                        (moveRequest, prepared) -> CompletableFuture.completedFuture(
                                NativeMoveStepMailboxTransaction.AuthorityResult.accepted(
                                        acceptedCommit)),
                        (completedOutcome, failure) -> {
                            outcome.set(completedOutcome);
                            completionFailure.set(failure);
                            actorContinuationFinished.countDown();
                        }, (renderCompletedOutcome, renderFailure) -> {
                            renderFinalizerSawOpenLease.set(room.lease.isOpenForActorContinuation());
                            Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.COMMITTED,
                                    renderCompletedOutcome);
                            Assert.assertNull(renderFailure);
                            throw new IllegalStateException("LOCAL_SEQUENCE_FINALIZATION_FAILED");
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(remote));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(remote);
                    } catch (Throwable failure) {
                        schedulerFailure.set(failure);
                        commandConsumed.countDown();
                    } finally {
                        actorSchedulerFinished.countDown();
                    }
                });

                Assert.assertTrue(commandConsumed.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(target, remote.pos);
                Runnable authorityDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull(authorityDispatch);
                authorityDispatch.run();
                Runnable authorityReplyDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull(authorityReplyDispatch);
                authorityReplyDispatch.run();

                Assert.assertTrue(actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(NativeMoveStepMailboxTransaction.Outcome.COMMITTED, outcome.get());
                Assert.assertNull(completionFailure.get());
                Assert.assertEquals(target, remote.pos);
                Assert.assertTrue("Actor commit must retain its scheduler cooldown", remote.cooldown() > cooldownBefore);

                Runnable finalizerDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Render finalizer must run after Actor commit", finalizerDispatch);
                try {
                    finalizerDispatch.run();
                } catch (Throwable failure) {
                    renderFinalizerFailure.set(failure);
                }

                Assert.assertTrue("Finalizer must observe the exact lease before quarantine",
                        renderFinalizerSawOpenLease.get());
                // The queued Render dispatcher may observe/log the exception without rethrowing
                // it to this Runnable caller; the security invariant is the quarantined lease.
                Assert.assertTrue("The room lease must be quarantined, not released",
                        room.lease.isQuarantined());
                Assert.assertFalse(room.lease.isOpenForActorContinuation());
                Assert.assertTrue(actorSchedulerFinished.await(3, TimeUnit.SECONDS));
                Assert.assertNotNull("The owner Actor scheduler must receive the finalization failure",
                        schedulerFailure.get());
                LocalRoomAuthority.NativeMutationLeaseResult blocked =
                        room.authority.acquireNativeMutationLease(room.guest,
                                "lease-after-finalizer-failure-" + source,
                                room.port.world.seed, room.port.world.sequence,
                                room.port.world.depth, room.port.world.branch,
                                room.port.world.publisherPlayerId, room.port.world.publisherTerm);
                Assert.assertFalse("A quarantined Native world cannot admit another MOVE", blocked.isAcquired());
                Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", blocked.getErrorCode());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }

    @Test
    public void pendingAuthoritativeMoveInvalidationReleasesRoomLeaseWithoutStartingActorMutation()
            throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        int source = remote.pos;
        int target = source + 1;
        NativeRoomMoveLeaseFixture room =
                new NativeRoomMoveLeaseFixture(remote, "lease-pending-cancel-" + source, source, target);
        BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();

        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox =
                    new NativeActorCommandMailbox(actorThread.thread, renderQueue::add);
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue(NativeMoveStepMailboxTransaction.submitAuthoritative(
                        remote, level, target, room.request.playerId, room.request, room.lease,
                        () -> true,
                        (moveRequest, prepared) -> {
                            Assert.fail("Invalidated pending command must never call authority");
                            return CompletableFuture.completedFuture(
                                    NativeMoveStepMailboxTransaction.AuthorityResult.rejected(
                                            "UNREACHABLE"));
                        }, (completedOutcome, failure) ->
                                Assert.fail("Invalidated pending command must not enter Actor completion")));

                Assert.assertEquals(1, mailbox.pendingCount());
                Assert.assertEquals(source, remote.pos);
                mailbox.invalidateContext();

                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertFalse("Pending cancellation has not yet released its room lease",
                        room.lease.isReleased());
                Runnable releaseDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Invalidation must queue resource-only Render cleanup", releaseDispatch);
                releaseDispatch.run();
Assert.assertTrue(room.lease.isReleased());
                Assert.assertEquals(source, remote.pos);
                Assert.assertEquals(0, mailbox.inFlightCount());
                Assert.assertTrue(mailbox.isClosed());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }


    private static Object readPrivateField(Object target, String fieldName) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.get(target);
    }

    private static long readPrivateLongField(Object target, String fieldName) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        return field.getLong(target);
    }
    private static void setPrivateField(Object target, String fieldName, Object value) throws Exception {
        java.lang.reflect.Field field = target.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static final class ConnectedLanHostTransport extends LANTransport {
        @Override
        public void connect(String endpoint, TransportCallback callback) {
            // The test exercises local authority admission, not socket startup or peer traffic.
        }

        @Override
        public boolean isConnected() {
            return true;
        }

        @Override
        public void disconnect() {
            // No socket was opened by this test transport.
        }
    }
    /**
     * In-memory LAN host transport for production peer-listener integration tests.
     * It drives the real listener/authentication/authority pipeline without opening sockets.
     */
    private static final class RecordingConnectedLanHostTransport extends LANTransport {
        private volatile PeerListener peerListener;
        private final Map<String, java.util.List<NetworkMessage>> sentByConnection = new HashMap<>();

        @Override public void setPeerListener(PeerListener listener) {
            super.setPeerListener(listener);
            peerListener = listener;
        }

        @Override public void connect(String endpoint, TransportCallback callback) {
            if (callback != null) callback.onConnected();
        }

        @Override public boolean isConnected() { return true; }

        @Override public synchronized boolean sendToConnectionId(
                String connectionId, NetworkMessage message) {
            if (connectionId == null || message == null) return false;
            try {
                sentByConnection.computeIfAbsent(connectionId, ignored -> new ArrayList<>())
                        .add(NetworkMessage.parseJson(message.toJson()));
                return true;
            } catch (RuntimeException malformed) {
                return false;
            }
        }

        @Override public boolean disconnectPeerConnectionId(String connectionId) {
            return connectionId != null;
        }

        @Override public void disconnect() { }

        void connectPeer(String connectionId, String transportPlayerId) {
            PeerListener listener = peerListener;
            if (listener == null) throw new IllegalStateException("TEST_PEER_LISTENER_NOT_INSTALLED");
            listener.onPeerConnected(connectionId, transportPlayerId);
        }

        void sendPeerMessage(String connectionId, String transportPlayerId, NetworkMessage message) {
            PeerListener listener = peerListener;
            if (listener == null) throw new IllegalStateException("TEST_PEER_LISTENER_NOT_INSTALLED");
            listener.onPeerMessage(connectionId, transportPlayerId, message);
        }

        synchronized NetworkMessage lastSent(String connectionId) {
            java.util.List<NetworkMessage> messages = sentByConnection.get(connectionId);
            return messages == null || messages.isEmpty()
                    ? null : messages.get(messages.size() - 1);
        }

        synchronized java.util.List<NetworkMessage> sentMessages(String connectionId) {
            java.util.List<NetworkMessage> messages = sentByConnection.get(connectionId);
            return messages == null ? java.util.Collections.emptyList()
                    : new ArrayList<>(messages);
        }

        synchronized void clearSentMessages(String connectionId) {
            sentByConnection.remove(connectionId);
        }
    }
    private static final class NativeLocalHostMoveFixture {
        final LocalRoomAuthorityTest.FakeNativePort port;
        final LocalRoomAuthority authority;
        final LocalRoomAuthority.Session host;

        NativeLocalHostMoveFixture(String suffix, int source, int target) {
            port = new LocalRoomAuthorityTest.FakeNativePort();
            port.requiredGameThread = Thread.currentThread();
            authority = new LocalRoomAuthority("host-player", "host-connection", port);
            LocalRoomAuthorityTest.startTwoPlayerCoopMatch(
                    authority, "native-local-host-" + suffix, source);
            host = authority.getHostSession();
        }

        void bindLocalHero(Hero actor) {
            port.boundLocalHero = actor;
            port.boundLocalPlayerId = host.getPlayerId();
        }

        LocalRoomAuthority.NativeMoveAdmission admit(String requestId, int source, int target) {
            return authority.admitLocalHostNativeMoveRequest(host, requestId, source, target, 444L);
        }
    }

    private static final class NativeLocalHostMoveRun {
        int source;
        int target;
        int finalPosition;
        long roomSequence;
        int authorityDeliveryCount;
        float cooldownBefore;
        float finalCooldown;
        int targetTerrainAfterRun;
        boolean authorityCommitCalled;
        boolean authorityFinalized;
        boolean authorityResultAccepted;
        boolean leaseReleased;
        boolean leaseQuarantined;
        boolean leaseReleaseRejected;
        boolean followupAdmissionBlocked;
        boolean actorSchedulerFailed;
        Thread authorityCommitThread;
        NativeMoveStepMailboxTransaction.Outcome outcome;
        Throwable actorFailure;
        Throwable schedulerFailure;
        Throwable renderFinalizerFailure;
    }

    private static boolean hasCauseMessage(Throwable failure, String expectedMessage) {
        for (Throwable current = failure; current != null; current = current.getCause()) {
            if (expectedMessage.equals(current.getMessage())) return true;
        }
        return false;
    }
    private static final class NativeRoomMoveLeaseFixture {
        final LocalRoomAuthorityTest.FakeNativePort port;
        final LocalRoomAuthority authority;
        final LocalRoomAuthority.Session guest;
        final LocalRoomAuthority.NativeMutationLease lease;
        final NativeMoveTransaction.Request request;

        NativeRoomMoveLeaseFixture(RemoteHero actor, String requestId, int source, int target) {
            port = new LocalRoomAuthorityTest.FakeNativePort();
            port.requiredGameThread = Thread.currentThread();
            authority = new LocalRoomAuthority("host-player", "host-connection", port);
            guest = LocalRoomAuthorityTest.startTwoPlayerCoopMatch(
                    authority, "native-move-lease-" + source);
            port.boundRemoteHero = actor;
            port.boundRemotePlayerId = guest.getPlayerId();
            request = new NativeMoveTransaction.Request(
                    guest.getPlayerId(), requestId, port.world.seed, 901L, port.world.sequence,
                    port.world.depth, port.world.branch, port.world.publisherPlayerId,
                    port.world.publisherTerm, source, target);
            Assert.assertTrue("Test request must satisfy the Native MOVE contract", request.isValid());
            LocalRoomAuthority.NativeMutationLeaseResult acquired = authority.acquireNativeMutationLease(
                    guest, request.requestId, request.expectedSeed, request.expectedSequence,
                    request.expectedDepth, request.expectedBranch,
                    request.expectedPublisherId, request.expectedPublisherTerm);
            Assert.assertTrue(acquired.getErrorCode(), acquired.isAcquired());
            lease = acquired.getLease();
            Assert.assertTrue("Authenticated guest lease must bind the exact RemoteHero replica",
                    lease.isBoundToRemoteHeroOnGameThread(actor));
        }
    }

    private void runNativeMoveAuthorityResult(
            NativeMoveStepMailboxTransaction.AuthorityResult authorityResult,
            NativeMoveStepMailboxTransaction.Outcome expectedOutcome,
            String expectedFailureMessage,
            boolean expectTerminalMailbox) throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        final int source = remote.pos;
        final int target = source + 1;
        final float cooldownBefore = remote.cooldown();
        final String playerId = "remote-player";
        final NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                playerId, "native-move-" + source, 1L, 2L, 0L,
                Math.max(1, Dungeon.depth), Math.max(0, Dungeon.branch),
                "host-player", 1L, source, target);

        final BlockingQueue<Runnable> renderQueue = new LinkedBlockingQueue<>();
        final AtomicReference<NativeMoveStepMailboxTransaction.Outcome> outcome = new AtomicReference<>();
        final AtomicReference<Throwable> completionFailure = new AtomicReference<>();
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        final AtomicReference<Thread> authorityThread = new AtomicReference<>();
        final AtomicBoolean authorityCalled = new AtomicBoolean(false);
        final CountDownLatch commandConsumed = new CountDownLatch(1);
        final CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        final CountDownLatch actorSchedulerFinished = new CountDownLatch(1);

        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, renderQueue::add);
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);

                Assert.assertFalse("The authenticated session identity must match the move request",
                        NativeMoveStepMailboxTransaction.submitAuthoritative(
                                remote, level, target, "different-player", request, () -> true,
                                (moveRequest, prepared) ->
                                        CompletableFuture.completedFuture(authorityResult),
                                (completedOutcome, failure) -> { }));

                Assert.assertTrue(NativeMoveStepMailboxTransaction.submitAuthoritative(
                        remote, level, target, playerId, request, () -> true,
                        (moveRequest, prepared) -> {
                            authorityCalled.set(true);
                            authorityThread.set(Thread.currentThread());
                            Assert.assertSame(request, moveRequest);
                            Assert.assertEquals(source, prepared.source());
                            Assert.assertEquals(target, prepared.target());
                            Assert.assertEquals(playerId, moveRequest.playerId);
                            return CompletableFuture.completedFuture(authorityResult);
                        }, (completedOutcome, failure) -> {
                            outcome.set(completedOutcome);
                            completionFailure.set(failure);
                            actorContinuationFinished.countDown();
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue(mailbox.runForActor(remote));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(remote);
                    } catch (Throwable failure) {
                        schedulerFailure.set(failure);
                        commandConsumed.countDown();
                    } finally {
                        actorSchedulerFinished.countDown();
                    }
                });

                Assert.assertTrue(commandConsumed.await(3, TimeUnit.SECONDS));
                Assert.assertEquals(target, remote.pos);
                Assert.assertTrue(remote.cooldown() > cooldownBefore);
                Assert.assertFalse(remote.sprite.isMoving);

                Runnable authorityDispatch = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Prepared move must be delivered to the authority adapter", authorityDispatch);
                authorityDispatch.run();
                Runnable authorityCompletion = renderQueue.poll(3, TimeUnit.SECONDS);
                Assert.assertNotNull("Authority reply must return through Render before Actor continuation",
                        authorityCompletion);
                authorityCompletion.run();

                Assert.assertTrue(actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Assert.assertTrue(actorSchedulerFinished.await(3, TimeUnit.SECONDS));
                Assert.assertTrue(authorityCalled.get());
                Assert.assertSame(Thread.currentThread(), authorityThread.get());
                Assert.assertEquals(expectedOutcome, outcome.get());
                Assert.assertNotNull(completionFailure.get());
                Assert.assertEquals(expectedFailureMessage, completionFailure.get().getMessage());
                Assert.assertEquals(source, remote.pos);
                Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
                Assert.assertSame(remote, Actor.findChar(source));
                Assert.assertNull(Actor.findChar(target));
                Assert.assertFalse(remote.sprite.isMoving);
                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertEquals(0, mailbox.inFlightCount());
                Assert.assertEquals(expectTerminalMailbox, mailbox.isClosed());
                Assert.assertEquals(expectTerminalMailbox,
                        schedulerFailure.get() instanceof IllegalStateException);
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }
    private void runNativeMoveStepMailboxTransaction(boolean renderAccepts) throws Exception {
        RemoteHero remote = createNativeMoveReadyRemote();
        final int source = remote.pos;
        final int target = source + 1;
        final float cooldownBefore = remote.cooldown();
        final AtomicReference<Runnable> renderCallback = new AtomicReference<>();
        final AtomicReference<Thread> renderThread = new AtomicReference<>();
        final AtomicReference<Thread> actorContinuationThread = new AtomicReference<>();
        final AtomicReference<NativeMoveStepMailboxTransaction.Outcome> outcome = new AtomicReference<>();
        final AtomicReference<Throwable> completionFailure = new AtomicReference<>();
        final AtomicReference<Throwable> schedulerFailure = new AtomicReference<>();
        final AtomicReference<NativeMoveStepMailboxTransaction.PreparedResult> renderValue =
                new AtomicReference<>();
        final AtomicBoolean duplicateAcceptedDuringRender = new AtomicBoolean(true);
        final AtomicBoolean duplicateAcceptedDuringActorContinuation = new AtomicBoolean(true);
        final AtomicBoolean leaseHeldDuringRender = new AtomicBoolean(false);
        final CountDownLatch commandConsumed = new CountDownLatch(1);
        final CountDownLatch actorContinuationFinished = new CountDownLatch(1);
        final CountDownLatch actorSchedulerFinished = new CountDownLatch(1);

        try (NativeMoveActorThreadHarness actorThread = new NativeMoveActorThreadHarness()) {
            NativeActorCommandMailbox mailbox = new NativeActorCommandMailbox(
                    actorThread.thread, command -> {
                        if (!renderCallback.compareAndSet(null, command)) {
                            throw new IllegalStateException("NATIVE_MOVE_TEST_RENDER_CALLBACK_OVERLAP");
                        }
                    });
            try {
                Actor.bindNativeActorCommandMailbox(mailbox);
                Assert.assertTrue("The move bridge must reserve the bound Actor mailbox",
                        NativeMoveStepMailboxTransaction.submit(remote, level, target, prepared -> {
                            renderThread.set(Thread.currentThread());
                            renderValue.set(prepared);
                            leaseHeldDuringRender.set(mailbox.inFlightCount() == 1);
                            duplicateAcceptedDuringRender.set(Actor.submitNativeActorCommand(
                                    remote, () -> Boolean.TRUE, (value, failure) -> { }));
                            return prepared.source() == source && prepared.target() == target
                                    && prepared.cooldownBefore() == cooldownBefore
                                    && prepared.cooldownAfter() > cooldownBefore
                                    && renderAccepts;
                        }, (completedOutcome, failure) -> {
                            actorContinuationThread.set(Thread.currentThread());
                            outcome.set(completedOutcome);
                            completionFailure.set(failure);
                            duplicateAcceptedDuringActorContinuation.set(
                                    Actor.submitNativeActorCommand(
                                            remote, () -> Boolean.TRUE, (value, problem) -> { }));
                            actorContinuationFinished.countDown();
                        }));

                actorThread.post(() -> {
                    try {
                        Assert.assertTrue("The exact scheduled RemoteHero must consume the command",
                                mailbox.runForActor(remote));
                        commandConsumed.countDown();
                        mailbox.awaitRenderCompletion(remote);
                    } catch (Throwable failure) {
                        schedulerFailure.compareAndSet(null, failure);
                        commandConsumed.countDown();
                    } finally {
                        actorSchedulerFinished.countDown();
                    }
                });

                Assert.assertTrue("Actor command must be consumed before Render handoff",
                        commandConsumed.await(3, TimeUnit.SECONDS));
                Assert.assertEquals("The native mutation is staged on the Actor thread",
                        target, remote.pos);
                Assert.assertTrue(remote.cooldown() > cooldownBefore);
                Assert.assertFalse("No asynchronous sprite tween is started before authority commit",
                        remote.sprite.isMoving);
                Assert.assertEquals(1, mailbox.inFlightCount());

                Runnable callback = renderCallback.getAndSet(null);
                Assert.assertNotNull("The mailbox must dispatch immutable move data to Render", callback);
                callback.run();

                Assert.assertTrue("The Actor continuation must execute after Render returns",
                        actorContinuationFinished.await(3, TimeUnit.SECONDS));
                Assert.assertTrue("The Actor scheduler must leave the mailbox wait",
                        actorSchedulerFinished.await(3, TimeUnit.SECONDS));
                Assert.assertNull("No scheduler failure is expected for a normal Render verdict",
                        schedulerFailure.get());
                Assert.assertSame("The Render validator runs on the caller's Render thread",
                        Thread.currentThread(), renderThread.get());
                Assert.assertSame("The final continuation must return to the owning Actor thread",
                        actorThread.thread, actorContinuationThread.get());
                Assert.assertTrue("The per-actor lease must remain held throughout Render validation",
                        leaseHeldDuringRender.get());
                Assert.assertFalse("A second command for the same actor must be rejected during Render",
                        duplicateAcceptedDuringRender.get());
                Assert.assertFalse("A second command must remain rejected until Actor continuation returns",
                        duplicateAcceptedDuringActorContinuation.get());
                Assert.assertNotNull(renderValue.get());
                Assert.assertEquals(source, renderValue.get().source());
                Assert.assertEquals(target, renderValue.get().target());
                Assert.assertEquals(renderAccepts
                                ? NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_RENDER_VALIDATION
                                : NativeMoveStepMailboxTransaction.Outcome.ROLLED_BACK_AFTER_RENDER_REJECTION,
                        outcome.get());
                Assert.assertNull(completionFailure.get());

                Assert.assertEquals("The staged move must always be rolled back until an authority commit exists",
                        source, remote.pos);
                Assert.assertEquals(cooldownBefore, remote.cooldown(), 0.0001f);
                Assert.assertSame(remote, Actor.findChar(source));
                Assert.assertNull(Actor.findChar(target));
                Assert.assertFalse(remote.sprite.isMoving);
                Assert.assertEquals(0, mailbox.pendingCount());
                Assert.assertEquals(0, mailbox.inFlightCount());
            } finally {
                Actor.bindNativeActorCommandMailbox(null);
                mailbox.close();
            }
        }
    }

    private static final class NativeMoveActorThreadHarness implements AutoCloseable {
        private final BlockingQueue<Runnable> tasks = new LinkedBlockingQueue<>();
        private final AtomicBoolean open = new AtomicBoolean(true);
        private final CountDownLatch started = new CountDownLatch(1);
        final Thread thread;

        NativeMoveActorThreadHarness() throws InterruptedException {
            thread = new Thread(() -> {
                started.countDown();
                while (open.get()) {
                    try {
                        tasks.take().run();
                    } catch (InterruptedException interrupted) {
                        if (!open.get()) return;
                    }
                }
            }, "NativeMoveStepMailboxTest-Actor");
            thread.start();
            Assert.assertTrue("Actor thread harness must start",
                    started.await(2, TimeUnit.SECONDS));
        }

        void post(Runnable task) {
            tasks.add(task);
        }

        @Override
        public void close() throws InterruptedException {
            open.set(false);
            thread.interrupt();
            thread.join(2000);
            Assert.assertFalse("Actor thread harness must stop", thread.isAlive());
        }
    }

    private static boolean containsNativeMoveRollbackFailure(Throwable failure) {
        if (failure == null) return false;
        if (failure instanceof NativeMoveMutationJournal.RollbackFailureException) return true;
        if (containsNativeMoveRollbackFailure(failure.getCause())) return true;
        for (Throwable suppressed : failure.getSuppressed()) {
            if (containsNativeMoveRollbackFailure(suppressed)) return true;
        }
        return false;
    }

    @Test
    public void nativeMovePreflightDoesNotMutateActorOwnedFieldOfView() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);
        attachPreflightSprite(remote);

        int target = remote.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, target);

        refreshPreflightFieldOfView(remote, level);
        boolean[] actorFieldOfView = remote.fieldOfView;
        boolean[] actorFieldOfViewBefore = actorFieldOfView.clone();

        Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.evaluate(remote, level, target));
        Assert.assertSame("Preflight must retain the actor's exact FOV buffer",
                actorFieldOfView, remote.fieldOfView);
        Assert.assertArrayEquals("Preflight must not write visibility into persistent actor state",
                actorFieldOfViewBefore, remote.fieldOfView);
    }

    @Test
    public void nativeMovePreflightRejectsUnjournaledMovementModifiers() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.ROGUE;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);

        int target = remote.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, target);

        Buff.affect(remote, Vertigo.class);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_VERTIGO_ACTIVE,
                NativeMoveStepPreflight.evaluate(remote, level, target));
        remote.remove(Vertigo.class);

        GreaterHaste haste = Buff.affect(remote, GreaterHaste.class);
        haste.set(2);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_GREATER_HASTE_ACTIVE,
                NativeMoveStepPreflight.evaluate(remote, level, target));
        haste.detach();

        remote.subClass = HeroSubClass.FREERUNNER;
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_FREERUNNER_MOVEMENT_EFFECT,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        remote.subClass = HeroSubClass.NONE;
        // The next legal evaluation also needs a current actor-owned FOV snapshot.
        refreshPreflightFieldOfView(remote, level);
        // Attach the visual only after buff setup: Char.add() may emit localized status text
        // when a sprite exists, while this Core test intentionally has no message assets.
        attachPreflightSprite(remote);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.NONE,
                NativeMoveStepPreflight.evaluate(remote, level, target));
    }

    @Test
    public void nativeMovePreflightRejectsAutomaticSearchSideEffectsAndStaleFieldOfView() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);

        int target = remote.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, target);
        refreshPreflightFieldOfView(remote, level);

        int visibleSecret = -1;
        for (int cell = 0; cell < remote.fieldOfView.length; cell++) {
            if (cell != remote.pos && cell != target && remote.fieldOfView[cell]) {
                visibleSecret = cell;
                break;
            }
        }
        Assert.assertTrue("The headless fixture must expose a visible cell for search fencing",
                visibleSecret >= 0);
        level.setTestTerrain(Terrain.SECRET_TRAP, visibleSecret);
        level.secret[visibleSecret] = true;
        refreshPreflightFieldOfView(remote, level);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_AUTOMATIC_SEARCH_SIDE_EFFECTS,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        level.secret[visibleSecret] = false;
        level.setTestTerrain(Terrain.EMPTY, visibleSecret);
        remote.fieldOfView = new boolean[level.length()];
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_FIELD_OF_VIEW_STALE,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        refreshPreflightFieldOfView(remote, level);
        Buff.affect(remote, Foresight.class);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_AUTOMATIC_SEARCH_SIDE_EFFECTS,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        Buff.detach(remote, Foresight.class);
        TalismanOfForesight talisman = new TalismanOfForesight();
        TalismanOfForesight.Foresight talismanBuff = talisman.new Foresight();
        Assert.assertTrue("The Talisman passive buff must attach to the remote actor",
                talismanBuff.attachTo(remote));
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.ACTOR_AUTOMATIC_SEARCH_SIDE_EFFECTS,
                NativeMoveStepPreflight.evaluate(remote, level, target));
    }

    @Test
    public void nativeMoveStepStateWitnessCapturesAStableAdmittedStepWithoutMutation() {
        RemoteHero remote = createWitnessReadyRemote();
        int target = remote.pos + 1;
        NativeMoveStepStateWitness witness = NativeMoveStepStateWitness.capture(remote, level, target);

        Assert.assertEquals(remote.pos, witness.sourceCell());
        Assert.assertEquals(target, witness.targetCell());
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());
        Assert.assertTrue(witness.isCurrent());
    }

    @Test
    public void nativeMoveStepStateWitnessDetectsActorSchedulerAndFieldOfViewDrift() {
        RemoteHero remote = createWitnessReadyRemote();
        int target = remote.pos + 1;
        NativeMoveStepStateWitness witness = NativeMoveStepStateWitness.capture(remote, level, target);
        int source = remote.pos;
        float cooldown = remote.cooldown();
        boolean[] originalFieldOfView = remote.fieldOfView;

        remote.pos = target;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.ACTOR_POSITION_CHANGED,
                witness.firstDifference());
        remote.pos = source;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());

        remote.restoreMultiplayerCooldown(cooldown + 1f);
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.ACTOR_SCHEDULER_CHANGED,
                witness.firstDifference());
        remote.restoreMultiplayerCooldown(cooldown);
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());

        boolean oldValue = originalFieldOfView[0];
        originalFieldOfView[0] = !oldValue;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.ACTOR_FIELD_OF_VIEW_CHANGED,
                witness.firstDifference());
        originalFieldOfView[0] = oldValue;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());

        remote.fieldOfView = originalFieldOfView.clone();
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.ACTOR_FIELD_OF_VIEW_REPLACED,
                witness.firstDifference());
        remote.fieldOfView = originalFieldOfView;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());
    }

    @Test
    public void nativeMoveStepStateWitnessDetectsSecretCellTerrainAndTrapDrift() {
        RemoteHero remote = createWitnessReadyRemote();
        int target = remote.pos + 1;
        NativeMoveStepStateWitness witness = NativeMoveStepStateWitness.capture(remote, level, target);

        int visibleCell = -1;
        for (int cell = 0; cell < remote.fieldOfView.length; cell++) {
            if (cell != remote.pos && cell != target && remote.fieldOfView[cell]) {
                visibleCell = cell;
                break;
            }
        }
        Assert.assertTrue(visibleCell >= 0);
        level.secret[visibleCell] = true;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.LEVEL_SECRET_CHANGED,
                witness.firstDifference());
        level.secret[visibleCell] = false;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());

        level.map[target] = Terrain.HIGH_GRASS;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.LEVEL_CELL_CHANGED,
                witness.firstDifference());
        level.map[target] = Terrain.EMPTY;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());

        level.traps.put(target, new CountingTrap());
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.TARGET_TRAP_CHANGED,
                witness.firstDifference());
    }

    @Test
    public void nativeMoveStepStateWitnessDetectsPlantAndHeapChanges() {
        RemoteHero remote = createWitnessReadyRemote();
        int target = remote.pos + 1;
        NativeMoveStepStateWitness witness = NativeMoveStepStateWitness.capture(remote, level, target);

        level.plants.put(target, new Firebloom());
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.TARGET_PLANT_CHANGED,
                witness.firstDifference());

        // Rebuild the emptied collection before capturing a second admitted witness.
        level.plants = new SparseArray<Plant>();
        witness = NativeMoveStepStateWitness.capture(remote, level, target);
        level.heaps.put(target, new Heap());
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.TARGET_HEAP_CHANGED,
                witness.firstDifference());
    }

    @Test
    public void nativeMoveStepStateWitnessDetectsBlobVolumeAndArrayChanges() {
        RemoteHero remote = createWitnessReadyRemote();
        int target = remote.pos + 1;
        Fire fire = new Fire();
        fire.cur = new int[level.length()];
        level.blobs.put(Fire.class, fire);

        NativeMoveStepStateWitness witness = NativeMoveStepStateWitness.capture(remote, level, target);
        fire.cur[target] = 1;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.TARGET_BLOB_VOLUME_CHANGED,
                witness.firstDifference());

        fire.cur[target] = 0;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());
        fire.cur = fire.cur.clone();
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.TARGET_BLOB_VOLUME_CHANGED,
                witness.firstDifference());
    }

    @Test
    public void nativeMoveStepStateWitnessDetectsSpriteDriftAndRejectsCrossThreadUse() throws Exception {
        RemoteHero remote = createWitnessReadyRemote();
        NativeMoveStepStateWitness witness = NativeMoveStepStateWitness.capture(remote, level, remote.pos + 1);
        CharSprite sprite = remote.sprite;
        float originalX = sprite.x;
        Group originalParent = sprite.parent;
        boolean originalVisibility = sprite.visible;

        sprite.x = originalX + 1f;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.SPRITE_TRANSFORM_CHANGED,
                witness.firstDifference());
        sprite.x = originalX;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());

        sprite.visible = !originalVisibility;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.SPRITE_PRESENTATION_CHANGED,
                witness.firstDifference());
        sprite.visible = originalVisibility;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());

        sprite.parent = null;
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.SPRITE_PARENT_CHANGED,
                witness.firstDifference());
        sprite.parent = originalParent;

        AtomicReference<NativeMoveStepStateWitness.Difference> foreignThreadResult = new AtomicReference<>();
        Thread foreignThread = new Thread(() -> foreignThreadResult.set(witness.firstDifference()),
                "NativeMoveStepStateWitnessTest-foreign");
        foreignThread.start();
        foreignThread.join(2000);
        Assert.assertFalse(foreignThread.isAlive());
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.WRONG_THREAD, foreignThreadResult.get());
        Assert.assertEquals(NativeMoveStepStateWitness.Difference.NONE, witness.firstDifference());
    }
    @Test
    public void nativeMovePreflightRejectsUnsupportedTerrainAndTrapCells() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);

        int target = remote.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, target);
        level.setTestTerrain(Terrain.HIGH_GRASS, target);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.TARGET_TERRAIN_UNSUPPORTED,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        level.setTestTerrain(Terrain.EMPTY, target);
        level.traps.put(target, new CountingTrap());
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.TARGET_TRAP_PRESENT,
                NativeMoveStepPreflight.evaluate(remote, level, target));
    }

    @Test
    public void nativeMovePreflightRejectsPlantAndHeapCells() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);

        int target = remote.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, target);
        level.plants.put(target, new Firebloom());
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.TARGET_PLANT_PRESENT,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        level.plants = new SparseArray<Plant>();
        level.heaps.put(target, new Heap());
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.TARGET_HEAP_PRESENT,
                NativeMoveStepPreflight.evaluate(remote, level, target));
    }

    @Test
    public void nativeMovePreflightRejectsOccupiedCellsAndBlobEffects() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);

        int target = remote.pos + 1;
        level.setTestTerrain(Terrain.EMPTY, remote.pos, target);
        Rat blocker = new Rat();
        blocker.pos = target;
        Actor.add(blocker);
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.TARGET_OCCUPIED,
                NativeMoveStepPreflight.evaluate(remote, level, target));

        blocker.pos = target + level.width();
        level.blobs.put(Fire.class, new Fire());
        Fire fire = (Fire) level.blobs.get(Fire.class);
        fire.cur = new int[level.length()];
        fire.cur[target] = 1;
        Assert.assertEquals(NativeMoveStepPreflight.Rejection.TARGET_BLOB_EFFECT_PRESENT,
                NativeMoveStepPreflight.evaluate(remote, level, target));
    }
    @Test
    public void remoteHeroFieldOfViewIsActorOwnedAndUsesItsOwnEyeOfNewt() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        remote.pos = 12 * level.width() + 12;
        Actor.add(remote);

        EyeOfNewt hostVision = new EyeOfNewt();
        hostVision.level(1);
        hero.belongings.backpack.items.add(hostVision);

        Assert.assertEquals("The local Hero keeps the equipped Eye of Newt range",
                0.75f, EyeOfNewt.visionRangeMultiplier(hero), 0.0001f);
        Assert.assertEquals("A RemoteHero must not borrow the host's Eye of Newt",
                1.0f, EyeOfNewt.visionRangeMultiplier(remote), 0.0001f);

        boolean[] hostFov = level.heroFOV;
        boolean[] hostFovBefore = hostFov.clone();

        Assert.assertTrue(remote.refreshNativeFieldOfView());
        Assert.assertNotSame("RemoteHero must own a separate FOV array", hostFov, remote.fieldOfView);
        Assert.assertEquals(level.length(), remote.fieldOfView.length);
        Assert.assertTrue("The actor's own cell must be visible in its Native FOV",
                remote.fieldOfView[remote.pos]);
        Assert.assertArrayEquals("Refreshing remote visibility must not mutate host visibility",
                hostFovBefore, level.heroFOV);

        boolean[] remoteFovBeforeDeath = remote.fieldOfView.clone();
        remote.HP = 0;
        Assert.assertFalse("A dead RemoteHero must not refresh movement FOV",
                remote.refreshNativeFieldOfView());
        Assert.assertArrayEquals(remoteFovBeforeDeath, remote.fieldOfView);
        Assert.assertArrayEquals(hostFovBefore, level.heroFOV);
    }
    @Test
    public void remoteHeroTrapPressUsesItsOwnTimeBubbleInsteadOfTheHosts() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        Actor.add(remote);

        int hostOnlyCell = 8 * level.width() + 8;
        CountingTrap hostOnlyTrap = installCountingTrap(hostOnlyCell);
        Buff.affect(hero, Swiftthistle.TimeBubble.class).reset();

        remote.pos = hostOnlyCell;
        level.occupyCell(remote);

        Assert.assertEquals("A host-only Time Bubble must not delay a remote Hero's trap",
                1, hostOnlyTrap.activations);

        Buff hostBubble = hero.buff(Swiftthistle.TimeBubble.class);
        Assert.assertNotNull(hostBubble);
        hostBubble.detach();

        int remoteProtectedCell = 9 * level.width() + 9;
        CountingTrap remoteProtectedTrap = installCountingTrap(remoteProtectedCell);
        Buff.affect(remote, Swiftthistle.TimeBubble.class).reset();

        remote.pos = remoteProtectedCell;
        level.occupyCell(remote);

        Assert.assertEquals("The remote Hero's own Time Bubble must delay its trap",
                0, remoteProtectedTrap.activations);

        Buff remoteBubble = remote.buff(Swiftthistle.TimeBubble.class);
        Assert.assertNotNull(remoteBubble);
        remoteBubble.detach();

        int hostStateCell = 10 * level.width() + 10;
        CountingTrap hostStateTrap = installCountingTrap(hostStateCell);
        hero.pos = hostStateCell;
        hero.resting = true;
        remote.pos = hostStateCell;
        level.occupyCell(remote);

        Assert.assertEquals("The remote Hero's unprotected trap must still activate",
                1, hostStateTrap.activations);
        Assert.assertTrue("A remote Hero must not interrupt the unrelated local Hero",
                hero.resting);
    }

    @Test
    public void nonHeroCellPressRetainsTheLocalHeroTimeBubbleBehavior() {
        int cell = 10 * level.width() + 10;
        CountingTrap trap = installCountingTrap(cell);
        Buff.affect(hero, Swiftthistle.TimeBubble.class).reset();

        Rat rat = new Rat();
        rat.pos = cell;
        Actor.add(rat);
        level.occupyCell(rat);

        Assert.assertEquals("Non-Hero occupants must retain the existing local Time Bubble rule",
                0, trap.activations);
    }

    private void attachCursedNaturalism(Hero target) {
        SandalsOfNature sandals = new SandalsOfNature();
        sandals.cursed = true;
        SandalsOfNature.Naturalism naturalism = sandals.new Naturalism();
        Assert.assertTrue(naturalism.attachTo(target));
    }

    private CountingTrap installCountingTrap(int cell) {
        CountingTrap trap = new CountingTrap();
        trap.set(cell);
        trap.disarmedByActivation = false;
        level.traps.put(cell, trap);
        level.setTestTerrain(Terrain.TRAP, cell);
        return trap;
    }

    @Test
    public void remoteHeroCellEntryPassesItsIdentityToTrapActivation() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.WARRIOR;
        remote.HP = remote.HT = 20;
        Actor.add(remote);

        int cell = 8 * level.width() + 8;
        ActorRecordingTrap trap = installActorRecordingTrap(cell);
        remote.pos = cell;

        level.occupyCell(remote);

        Assert.assertSame("Trap activation must retain the RemoteHero that entered the cell",
                remote, trap.activatingHero);
        Assert.assertSame("Passing a remote actor must not replace the local Hero singleton",
                hero, Dungeon.hero);
    }

    @Test
    public void legacyDirectCellPressKeepsTheLocalHeroTrapContext() {
        int cell = 9 * level.width() + 9;
        ActorRecordingTrap trap = installActorRecordingTrap(cell);

        level.pressCell(cell);

        Assert.assertSame("Legacy direct presses must retain their original local-Hero context",
                hero, trap.activatingHero);
    }

    private ActorRecordingTrap installActorRecordingTrap(int cell) {
        ActorRecordingTrap trap = new ActorRecordingTrap();
        trap.set(cell);
        trap.disarmedByActivation = false;
        level.traps.put(cell, trap);
        level.setTestTerrain(Terrain.TRAP, cell);
        return trap;
    }

    @Test
    public void remoteHeroRejuvenatingStepsUsesItsOwnTalentPointsAndCooldown() {
        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.HUNTRESS;
        remote.HP = remote.HT = 20;
        Talent.initClassTalents(remote);
        remote.talents.get(1).put(Talent.REJUVENATING_STEPS, 2);
        attachCursedNaturalism(remote);
        Actor.add(remote);

        int cell = 8 * level.width() + 8;
        level.setTestTerrain(Terrain.GRASS, cell);
        remote.pos = cell;

        level.occupyCell(remote);

        Assert.assertEquals("Native Huntress trample must preserve the remote Hero's furrowed grass",
                Terrain.FURROWED_GRASS, level.map[cell]);

        Talent.RejuvenatingStepsFurrow furrow =
                remote.buff(Talent.RejuvenatingStepsFurrow.class);
        Assert.assertNotNull(furrow);
        Assert.assertEquals("Furrow count must use the remote Hero's two talent points",
                1f, furrow.count(), 0.001f);

        Talent.RejuvenatingStepsCooldown cooldown =
                remote.buff(Talent.RejuvenatingStepsCooldown.class);
        Assert.assertNotNull(cooldown);
        Assert.assertEquals("Cooldown duration must use the remote Hero's two talent points",
                5f, cooldown.cooldown(), 0.001f);
        Assert.assertEquals("Cooldown icon fade must use the buff owner's talent points",
                1f, cooldown.iconFadePercent(), 0.001f);

        Assert.assertNull("The local Hero must not receive the remote Hero's talent Buffs",
                hero.buff(Talent.RejuvenatingStepsCooldown.class));
        Assert.assertNull(hero.buff(Talent.RejuvenatingStepsFurrow.class));
    }

    @Test
    public void remoteHeroCannotBorrowLocalRejuvenatingStepsTalent() {
        hero.talents.get(1).put(Talent.REJUVENATING_STEPS, 2);
        attachCursedNaturalism(hero);

        RemoteHero remote = new RemoteHero();
        remote.heroClass = HeroClass.HUNTRESS;
        remote.HP = remote.HT = 20;
        Talent.initClassTalents(remote);
        attachCursedNaturalism(remote);
        Actor.add(remote);

        int remoteCell = 8 * level.width() + 8;
        level.setTestTerrain(Terrain.GRASS, remoteCell);
        remote.pos = remoteCell;
        level.occupyCell(remote);

        Assert.assertEquals("A remote Hero without the talent must leave grass unchanged",
                Terrain.GRASS, level.map[remoteCell]);
        Assert.assertNull(remote.buff(Talent.RejuvenatingStepsCooldown.class));
        Assert.assertNull(remote.buff(Talent.RejuvenatingStepsFurrow.class));

        int localCell = 9 * level.width() + 9;
        level.setTestTerrain(Terrain.GRASS, localCell);
        hero.pos = localCell;
        level.occupyCell(hero);

        Assert.assertEquals("Native Warrior trample must preserve the local Hero's grass result",
                Terrain.GRASS, level.map[localCell]);
        Assert.assertNotNull(hero.buff(Talent.RejuvenatingStepsCooldown.class));
        Assert.assertNotNull(hero.buff(Talent.RejuvenatingStepsFurrow.class));
    }

    @Test
    public void queuedSessionCallbackCannotMutateReplacementSessionAfterEndSession() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        long originalSeed = Dungeon.seed;
        CountDownLatch renderBlocked = new CountDownLatch(1);
        CountDownLatch releaseRender = new CountDownLatch(1);
        CountDownLatch renderDrained = new CountDownLatch(1);
        com.badlogic.gdx.Gdx.app.postRunnable(() -> {
            renderBlocked.countDown();
            try {
                if (!releaseRender.await(5, TimeUnit.SECONDS)) throw new AssertionError("Render blocker timed out");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
        });
        Assert.assertTrue("Render thread did not enter the blocker", renderBlocked.await(5, TimeUnit.SECONDS));

        QueuedInternetTestTransport staleTransport = new QueuedInternetTestTransport();
        manager.startSession("https://example.invalid/room/stale-render/websocket", "old-render-player",
                staleTransport, false);
        staleTransport.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"old-render-player\",\"sessionToken\":\"stale-render-session-token-0001\","
                        + "\"sequence\":99,\"seed\":99999}"));
        Assert.assertEquals("SESSION must wait for the render thread", originalSeed, Dungeon.seed);

        manager.endSession();
        QueuedInternetTestTransport replacement = new QueuedInternetTestTransport();
        manager.startSession("https://example.invalid/room/new-render/websocket", "new-render-player",
                replacement, false);

        releaseRender.countDown();
        com.badlogic.gdx.Gdx.app.postRunnable(renderDrained::countDown);
        try {
            Assert.assertTrue("Queued render callbacks did not drain", renderDrained.await(5, TimeUnit.SECONDS));
            Assert.assertEquals("Stale SESSION must not replace the new player", "new-render-player", manager.getLocalPlayerId());
            Assert.assertNull("Stale SESSION must not install its token", manager.getSessionToken());
            Assert.assertEquals("Stale SESSION must not replace Dungeon.seed", originalSeed, Dungeon.seed);
        } finally {
            releaseRender.countDown();
            manager.endSession();
        }
    }
    @Test
    public void nestedRenderCallbacksInheritSessionGenerationGuard() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.endSession();
        QueuedInternetTestTransport transport = new QueuedInternetTestTransport();
        manager.startSession("https://example.invalid/room/nested-render/websocket", "nested-render-player",
                transport, false);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"nested-render-player\",\"sessionToken\":\"nested-render-session-token-0001\","
                        + "\"sequence\":1,\"seed\":12345}"));
        final long generation = manager.getSessionGeneration();

        CountDownLatch renderBlocked = new CountDownLatch(1);
        CountDownLatch releaseRender = new CountDownLatch(1);
        CountDownLatch nestedQueued = new CountDownLatch(1);
        CountDownLatch releaseOuter = new CountDownLatch(1);
        CountDownLatch renderDrained = new CountDownLatch(1);
        CountDownLatch nestedMutation = new CountDownLatch(1);
        com.badlogic.gdx.Gdx.app.postRunnable(() -> {
            renderBlocked.countDown();
            try {
                if (!releaseRender.await(5, TimeUnit.SECONDS)) throw new AssertionError("Render blocker timed out");
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new AssertionError(interrupted);
            }
        });
        Assert.assertTrue("Render thread did not enter the blocker", renderBlocked.await(5, TimeUnit.SECONDS));

        com.watabou.noosa.Game.runOnRenderThread(() ->
                com.watabou.noosa.Game.runWithRenderThreadGuard(
                        () -> manager.isSessionGenerationCurrent(generation), () -> {
                            com.watabou.noosa.Game.runOnRenderThread(nestedMutation::countDown);
                            nestedQueued.countDown();
                            try {
                                if (!releaseOuter.await(5, TimeUnit.SECONDS)) throw new AssertionError("Outer render callback timed out");
                            } catch (InterruptedException interrupted) {
                                Thread.currentThread().interrupt();
                                throw new AssertionError(interrupted);
                            }
                        }));

        releaseRender.countDown();
        try {
            Assert.assertTrue("Outer callback did not queue its nested callback", nestedQueued.await(5, TimeUnit.SECONDS));
            manager.endSession();
            releaseOuter.countDown();
            com.badlogic.gdx.Gdx.app.postRunnable(renderDrained::countDown);
            Assert.assertTrue("Nested render queue did not drain", renderDrained.await(5, TimeUnit.SECONDS));
            Assert.assertFalse("Nested callback must inherit and recheck the invalidated session guard",
                    nestedMutation.await(100, TimeUnit.MILLISECONDS));
        } finally {
            releaseRender.countDown();
            releaseOuter.countDown();
            manager.endSession();
        }
    }
    private static void ensureHeadlessTextureAtLeast(Object key, int width, int height) {
        if (com.watabou.gltextures.TextureCache.contains(key)) {
            com.watabou.gltextures.SmartTexture existing =
                    com.watabou.gltextures.TextureCache.get(key);
            if (existing.width >= width && existing.height >= height) return;
            com.watabou.gltextures.TextureCache.remove(key);
        }
        com.watabou.gltextures.TextureCache.create(key, width, height);
    }

    private static void seedHeadlessHeroAnimationAtlases(Hero owner) throws Exception {
        final int frameWidth = 12;
        final int frameHeight = 15;
        final int framesPerTier = 8;
        final int tierCount = 8;
        final int atlasWidth = frameWidth * framesPerTier;
        final int atlasHeight = frameHeight * tierCount;

        ensureHeadlessTextureAtLeast(
                com.shatteredpixel.shatteredpixeldungeon.Assets.Sprites.ROGUE,
                atlasWidth, atlasHeight);
        ensureHeadlessTextureAtLeast(
                HeroClass.WARRIOR.spritesheet(), atlasWidth, atlasHeight);

        // HeroSprite caches its tier film statically. Rebuild it after ensuring the complete
        // headless atlas so earlier single-column fixtures cannot leak missing run frames here.
        java.lang.reflect.Field tiersField = HeroSprite.class.getDeclaredField("tiers");
        tiersField.setAccessible(true);
        tiersField.set(null, null);

        com.watabou.noosa.TextureFilm atlas = HeroSprite.tiers();
        com.watabou.noosa.TextureFilm tierFrames =
                new com.watabou.noosa.TextureFilm(atlas, owner.tier(), frameWidth, frameHeight);
        for (int frame = 2; frame < framesPerTier; frame++) {
            Assert.assertNotNull("Headless HeroSprite atlas must contain run frame " + frame,
                    tierFrames.get(frame));
        }
    }

    private static void seedHeadlessTexture(Object key, int width, int height) {
        if (!com.watabou.gltextures.TextureCache.contains(key)) {
            com.watabou.gltextures.TextureCache.create(key, width, height);
        }
    }

    @AfterClass
    public static void stopHeadlessLibGdx() {
        if (application != null) application.exit();
        Game.instance = previousGameInstance;
        Game.platform = previousPlatformSupport;
    }

    @Before
    public void setUpNativeWorld() {
        MultiplayerManager.getInstance().endSession();
        Actor.clear();
        Actor.resetNextID();
        Random.resetGenerators();

        Dungeon.challenges = 0;
        Dungeon.mobsToChampion = 0;
        Dungeon.depth = 1;
        Dungeon.branch = 0;
        Dungeon.seed = 123456L;
        Statistics.reset();
        Notes.reset();
        Ghost.Quest.reset();
        Wandmaker.Quest.reset();
        Blacksmith.Quest.reset();
        Imp.Quest.reset();
        Dungeon.hero = null;
        Dungeon.level = null;

        level = new TestLevel();
        Dungeon.level = level;
        // GameScene creates this singleton during its UI setup; native Item.cast() expects it.
        new TargetHealthIndicator();
        hero = new Hero();
        hero.heroClass = HeroClass.WARRIOR;
        Talent.initClassTalents(hero);
        hero.pos = 5 * level.width() + 5;
        hero.HP = hero.HT = 20;
        hero.damageInterrupt = false;
        Arrays.fill(level.heroFOV, false);
        Dungeon.hero = hero;
        Actor.add(hero);
    }

    @After
    public void clearNativeWorld() {
        MultiplayerManager.getInstance().endSession();
        Actor.clear();
        TargetHealthIndicator.instance = null;
        Dungeon.hero = null;
        Dungeon.level = null;
    }

    @Test
    public void reconnectSessionWelcomeRotatesTokenWithoutSkippingPendingEventRecovery() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-reconnect-session", "client-reconnect", transport);

        NetworkMessage initial = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-reconnect\",\"sessionToken\":\"old-session-token-0001\","
                        + "\"isLevelPublisher\":false,\"sequence\":4}");
        initial.sequence = 4L;
        manager.onMessageReceived(initial);
        Assert.assertEquals(4L, manager.getLastSequence());
        manager.updateLastSequence(6L);

        java.lang.reflect.Field reconnectPending = MultiplayerManager.class
                .getDeclaredField("reconnectHandshakePending");
        reconnectPending.setAccessible(true);
        reconnectPending.setBoolean(manager, true);

        NetworkMessage resumed = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-reconnect\",\"sessionToken\":\"rotated-session-token-0002\","
                        + "\"isLevelPublisher\":false,\"sequence\":20,\"resumed\":true}");
        resumed.sequence = 20L;
        manager.onMessageReceived(resumed);

        Assert.assertEquals("SESSION during recovery must not consume events before replay or snapshot applies",
                6L, manager.getLastSequence());
        Assert.assertEquals("The rotated credential replaces the predecessor on the client",
                "rotated-session-token-0002", manager.getSessionToken());
    }

    @Test
    public void rejectsReconnectWelcomeThatChangesTheAuthenticatedPlayerIdentity() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-reconnect-identity", "client-owner", transport);
        NetworkMessage initial = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-owner\",\"sessionToken\":\"owner-session-token-0001\","
                        + "\"isLevelPublisher\":false,\"sequence\":2}");
        manager.onMessageReceived(initial);

        java.lang.reflect.Field reconnectPending = MultiplayerManager.class
                .getDeclaredField("reconnectHandshakePending");
        reconnectPending.setAccessible(true);
        reconnectPending.setBoolean(manager, true);
        NetworkMessage forged = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"different-player\",\"sessionToken\":\"attacker-token-0001\",\"sequence\":9}");
        manager.onMessageReceived(forged);

        Assert.assertFalse("A reconnect response cannot silently switch the local player identity",
                manager.isMultiplayerActive());
        Assert.assertNull(manager.getSessionToken());
    }

    @Test
    public void rejectsReconnectWelcomeThatDoesNotRotateTheSessionCredential() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-reconnect-missing-token", "client-owner", transport);
        NetworkMessage initial = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-owner\",\"sessionToken\":\"owner-session-token-0001\",\"sequence\":2}");
        manager.onMessageReceived(initial);

        java.lang.reflect.Field reconnectPending = MultiplayerManager.class
                .getDeclaredField("reconnectHandshakePending");
        reconnectPending.setAccessible(true);
        reconnectPending.setBoolean(manager, true);
        NetworkMessage incomplete = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-owner\",\"sequence\":9}");
        manager.onMessageReceived(incomplete);

        Assert.assertFalse("A reconnect welcome without a replacement token cannot keep a stale session alive",
                manager.isMultiplayerActive());
        Assert.assertNull(manager.getSessionToken());
    }

    @Test
    public void rejectsReconnectWelcomeWithMalformedRotatedSessionCredential() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-reconnect-invalid-token", "client-owner", transport);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-owner\",\"sessionToken\":\"owner-session-token-0002\",\"sequence\":2}"));

        java.lang.reflect.Field reconnectPending = MultiplayerManager.class
                .getDeclaredField("reconnectHandshakePending");
        reconnectPending.setAccessible(true);
        reconnectPending.setBoolean(manager, true);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-owner\",\"sessionToken\":\"short\",\"sequence\":9}"));

        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertNull(manager.getSessionToken());
    }

    @Test
    public void nativeHeroBuffTickCaptureRemainsAvailableOnASealedBossLevel() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-sealed-hero-buff-tick", "client-publisher", new TestTransport());
        level.locked = true;

        Haste haste = Buff.affect(hero, Haste.class, Haste.DURATION);
        Assert.assertNotNull(haste);
        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(haste);
        Assert.assertNotNull("A sealed level must not suppress native timed Hero Buff publication", capture);

        // The captured state has not changed. Publishing this no-op capture clears its guard
        // without emitting a network action, while still exercising the native capture gate.
        NativeHeroBuffTickPublisher.publish(capture);
        level.locked = false;
    }

    @Test
    public void nativePoisonDamageConsumesConcurrentBarrierWithoutChangingHeroHp() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-poison-barrier-absorption", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"poison-barrier-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        hero.HP = 10;
        Barrier barrier = Buff.affect(hero, Barrier.class);
        barrier.setShield(2);
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(3f);

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull("The native Poison tick must be captured while Barrier is active", capture);
        Assert.assertTrue("The native Poison damage pipeline consumes the available Barrier", poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertEquals("Barrier absorbs the full two-point Poison hit before Hero HP changes", 10, hero.HP);
        Assert.assertEquals("A fully consumed Barrier detaches at zero", 0, hero.shielding());
        Assert.assertNull("The native damage callback removes the depleted Barrier", hero.buff(Barrier.class));
        Assert.assertFalse("A complete shielded result must not request a fallback snapshot",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        ArrayList<NetworkMessage> actions = new ArrayList<>();
        for (NetworkMessage message : transport.sent) {
            if (message.messageType == MessageType.ACTION) actions.add(message);
        }
        Assert.assertEquals(1, actions.size());
        JsonValue action = new JsonReader().parse(actions.get(0).payloadJson);
        JsonValue data = action == null ? null : action.get("data");
        Assert.assertNotNull(data);
        Assert.assertEquals("com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison",
                data.getString("buffClass", ""));
        JsonValue heroStateValue = action.get("heroStateJson");
        Assert.assertNotNull(heroStateValue);
        JsonValue heroState = new JsonReader().parse(heroStateValue.asString());
        Assert.assertEquals(10, heroState.getInt("hp", -1));
        Assert.assertEquals(0, heroState.getInt("shielding", -1));
        Assert.assertEquals(1, heroState.getInt("buffCount", -1));
    }

    @Test
    public void nativePoisonConsumesPriorityOrderedBlockingAndBarrierShields() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-poison-priority-shields", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"poison-priority-shields-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        hero.HP = 10;
        Blocking.BlockBuff blocking = Buff.affect(hero, Blocking.BlockBuff.class);
        blocking.setShield(2);
        Barrier barrier = Buff.affect(hero, Barrier.class);
        barrier.setShield(2);
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(6f); // Native Poison damage is (int)(6 / 3) + 1 = 3.

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull(capture);
        Assert.assertTrue(poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertEquals(10, hero.HP);
        Assert.assertNull("The higher-priority Blocking shield is consumed first and detaches", hero.buff(Blocking.BlockBuff.class));
        Assert.assertNotNull("The lower-priority Barrier remains after absorbing the final point", hero.buff(Barrier.class));
        Assert.assertEquals(1, hero.buff(Barrier.class).shielding());
        Assert.assertEquals(1, hero.shielding());
        Assert.assertFalse("The complete native multi-shield result must not force resync",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        ArrayList<NetworkMessage> actions = new ArrayList<>();
        for (NetworkMessage message : transport.sent) {
            if (message.messageType == MessageType.ACTION) actions.add(message);
        }
        Assert.assertEquals(1, actions.size());
        JsonValue action = new JsonReader().parse(actions.get(0).payloadJson);
        JsonValue heroStateValue = action == null ? null : action.get("heroStateJson");
        Assert.assertNotNull(heroStateValue);
        JsonValue heroState = new JsonReader().parse(heroStateValue.asString());
        Assert.assertEquals(10, heroState.getInt("hp", -1));
        Assert.assertEquals(1, heroState.getInt("shielding", -1));
        Assert.assertEquals(2, heroState.getInt("buffCount", -1));
    }

    @Test
    public void nativePoisonConsumesPriorityTwoAndOneShieldsBeforeBarrier() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-poison-all-shield-priorities", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"poison-all-shield-priorities-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        hero.HP = 15; // Stay above the WarriorShield auto-activation threshold in the JVM fixture.
        com.shatteredpixel.shatteredpixeldungeon.items.BrokenSeal.WarriorShield warrior =
                Buff.affect(hero, com.shatteredpixel.shatteredpixeldungeon.items.BrokenSeal.WarriorShield.class);
        warrior.setShield(1);
        Blocking.BlockBuff blocking = Buff.affect(hero, Blocking.BlockBuff.class);
        blocking.setShield(1);
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.cleric.AscendedForm.AscendBuff ascend =
                Buff.affect(hero, com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.cleric.AscendedForm.AscendBuff.class);
        ascend.setShield(1);
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.spells.DivineIntervention.DivineShield divine =
                Buff.affect(hero, com.shatteredpixel.shatteredpixeldungeon.actors.hero.spells.DivineIntervention.DivineShield.class);
        divine.setShield(1);
        Barrier barrier = Buff.affect(hero, Barrier.class);
        barrier.setShield(2);
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(9f); // Native Poison damage is (int)(9 / 3) + 1 = 4.

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull(capture);
        Assert.assertTrue(poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertEquals("All higher-priority shields absorb the four-point hit before Barrier", 15, hero.HP);
        Assert.assertEquals("The lower-priority Barrier remains untouched", 2, barrier.shielding());
        Assert.assertEquals(2, hero.shielding());
        Assert.assertEquals("WarriorShield and AscendBuff remain attached after reaching zero", 0, warrior.shielding());
        Assert.assertEquals(0, ascend.shielding());
        Assert.assertNull("Blocking.BlockBuff detaches at zero", hero.buff(Blocking.BlockBuff.class));
        Assert.assertNull("DivineShield detaches at zero", hero.buff(
                com.shatteredpixel.shatteredpixeldungeon.actors.hero.spells.DivineIntervention.DivineShield.class));
        Assert.assertFalse("A complete priority-ordered native result must not request resync",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
        Assert.assertTrue("A valid multi-priority result must be published as one native Poison action",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.ACTION));
    }

    @Test
    public void nativePoisonHeroBuffTickPublishesLifeLinkedMobDamage() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-poison-life-link", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"poison-life-link-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        Rat linked = addRat(hero.pos + 1, 20);
        manager.registerServerEntityId(linked.id(), "linked-native-mob-0001");
        LifeLink link = Buff.prolong(hero, LifeLink.class, 10f);
        link.object = linked.id();
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(3f);

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull("A Poison tick with LifeLink must capture its native secondary targets", capture);
        Assert.assertTrue("The original SPD Poison actor resolves the split damage", poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertEquals("Native LifeLink splits two points of Poison damage across both targets",
                19, hero.HP);
        Assert.assertEquals(19, linked.HP);
        Assert.assertFalse("A complete native result must not request a fallback snapshot",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        java.util.List<NetworkMessage> actions = new ArrayList<>();
        for (NetworkMessage message : transport.sent) {
            if (message.messageType == MessageType.ACTION) actions.add(message);
        }
        Assert.assertEquals("Poison and all of its native LifeLink Mob deltas share one ACTION", 1, actions.size());
        NetworkMessage action = actions.get(0);
        Assert.assertNotNull("The completed native Poison tick is published after the Mob result", action);
        JsonValue payload = new JsonReader().parse(action.payloadJson);
        JsonValue data = payload == null ? null : payload.get("data");
        Assert.assertNotNull(data);
        Assert.assertEquals("BUFF_TICK", data.getString("sourceType", ""));
        Assert.assertEquals("The Hero summary captures the sequence baseline before Poison.act()",
                1L, data.getLong("sequenceBefore", -1L));
        JsonValue secondary = new JsonReader().parse(data.getString("secondaryMobDeltas", ""));
        JsonValue deltas = secondary == null ? null : secondary.get("deltas");
        Assert.assertNotNull(deltas);
        Assert.assertEquals(1, deltas.size);
        Assert.assertEquals("linked-native-mob-0001", deltas.get(0).getString("entityId", ""));
        Assert.assertEquals(linked.id(), deltas.get(0).getInt("actorId", -1));
        Assert.assertTrue(deltas.get(0).getString("serializedBundleBefore", "").length() > 0);
        Assert.assertEquals(20, deltas.get(0).getInt("hpBefore", -1));
        Assert.assertEquals(19, deltas.get(0).getInt("hpAfter", -1));
    }

    @Test
    public void nativePoisonLifeLinkMobDeathPrecedesTheSameTickHeroDeathEvent() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-poison-life-link-hero-death", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"poison-life-link-hero-death-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        Rat linked = addRat(hero.pos + 1, 1);
        linked.EXP = 2;
        hero.subClass = com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass.MONK;
        hero.HP = 1;
        int heroExpBefore = hero.exp;
        manager.registerServerEntityId(linked.id(), "linked-dead-native-mob-hero-0001");
        level.heroFOV[linked.pos] = true;

        LifeLink link = Buff.append(hero, LifeLink.class, 10f);
        link.object = linked.id();
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(3f);
        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull(capture);

        Assert.assertTrue("The native Poison actor completes its lethal callback", poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertFalse("The linked Mob dies before the Hero's own share of Poison", level.mobs.contains(linked));
        Assert.assertFalse("The same Poison callback kills the one-HP Hero", hero.isAlive());
        Assert.assertEquals("Mob.destroy() awards XP before Hero.damage() marks the Hero dead",
                heroExpBefore + 2, hero.exp);
        MonkEnergy energy = hero.buff(MonkEnergy.class);
        Assert.assertNotNull("The native Monk reward is present in the final death snapshot", energy);
        Assert.assertEquals(1f, energy.energy, 0.001f);

        java.util.List<NetworkMessage> actions = new ArrayList<>();
        for (NetworkMessage message : transport.sent) {
            if (message.messageType == MessageType.ACTION) actions.add(message);
        }
        Assert.assertEquals("Lethal Poison and its linked Mob death are one atomic ACTION with no late Buff tick",
                1, actions.size());

        JsonValue heroAction = new JsonReader().parse(actions.get(0).payloadJson);
        JsonValue heroData = heroAction == null ? null : heroAction.get("data");
        Assert.assertNotNull(heroData);
        JsonValue secondary = new JsonReader().parse(heroData.getString("secondaryMobDeltas", ""));
        Assert.assertNotNull("The lethal Hero result carries the linked Mob batch", secondary);
        Assert.assertEquals(1, secondary.get("deltas").size);
        Assert.assertEquals("linked-dead-native-mob-hero-0001",
                secondary.get("deltas").get(0).getString("entityId", ""));
        Assert.assertEquals(0, secondary.get("deltas").get(0).getInt("hpAfter", -1));
        Assert.assertNotNull(heroData);
        Assert.assertEquals("ENVIRONMENT", heroData.getString("sourceType", ""));
        Assert.assertEquals("com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison",
                heroData.getString("sourceClass", ""));
        Assert.assertEquals("DEAD", heroData.getString("targetState", ""));
        Assert.assertEquals(0, heroData.getInt("targetHp", -1));
        JsonValue heroState = new JsonReader().parse(heroAction.getString("heroStateJson", ""));
        Assert.assertNotNull("The lethal Poison event carries a complete Hero state", heroState);
        JsonValue nativeHeroBundle = new JsonReader().parse(heroState.getString("combatBundle", ""));
        Assert.assertNotNull("The native combat Bundle is preserved in the death result", nativeHeroBundle);
        Assert.assertEquals("The final native Hero Bundle carries the already-earned EXP",
                heroExpBefore + 2, nativeHeroBundle.getInt("exp", -1));
        Assert.assertTrue("The final Hero state carries the MonkEnergy Buff",
                heroAction.getString("heroStateJson", "").contains("MonkEnergy"));
        Assert.assertFalse("No post-death BUFF_TICK may be emitted",
                actions.stream().anyMatch(message -> {
                    JsonValue value = new JsonReader().parse(message.payloadJson);
                    JsonValue data = value == null ? null : value.get("data");
                    return data != null && "BUFF_TICK".equals(data.getString("sourceType", ""));
                }));
    }

    @Test
    public void nativePoisonHeroBuffTickPublishesMultipleLinkedMobDeathsInOneTick() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-poison-multiple-life-link-deaths", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"poison-multiple-life-link-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        Rat first = addRat(hero.pos + 1, 1);
        first.EXP = 2;
        Rat second = addRat(hero.pos + 2, 1);
        second.EXP = 3;
        hero.subClass = com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass.MONK;
        int heroExpBefore = hero.exp;
        manager.registerServerEntityId(first.id(), "linked-dead-native-mob-0002");
        manager.registerServerEntityId(second.id(), "linked-dead-native-mob-0003");
        level.heroFOV[first.pos] = true;
        level.heroFOV[second.pos] = true;

        LifeLink firstLink = Buff.append(hero, LifeLink.class, 10f);
        firstLink.object = first.id();
        LifeLink secondLink = Buff.append(hero, LifeLink.class, 10f);
        secondLink.object = second.id();
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(3f);

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull(capture);
        Assert.assertTrue("One native Poison tick resolves both LifeLink targets", poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertFalse(level.mobs.contains(first));
        Assert.assertFalse(level.mobs.contains(second));
        Assert.assertEquals("Both native Mob.destroy() callbacks award EXP once",
                heroExpBefore + 5, hero.exp);
        MonkEnergy energy = hero.buff(MonkEnergy.class);
        Assert.assertNotNull(energy);
        Assert.assertEquals("Both eligible Rat deaths grant one native Monk energy each",
                2f, energy.energy, 0.001f);
        Assert.assertFalse("The complete multi-target result must not request fallback resync",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        java.util.List<NetworkMessage> actions = new ArrayList<>();
        for (NetworkMessage message : transport.sent) {
            if (message.messageType == MessageType.ACTION) actions.add(message);
        }
        Assert.assertEquals("Both linked Mob deaths and the Hero tick are sent in one ACTION", 1, actions.size());
        JsonValue heroAction = new JsonReader().parse(actions.get(0).payloadJson);
        JsonValue heroData = heroAction == null ? null : heroAction.get("data");
        Assert.assertNotNull(heroData);
        Assert.assertEquals("BUFF_TICK", heroData.getString("sourceType", ""));
        JsonValue secondary = new JsonReader().parse(heroData.getString("secondaryMobDeltas", ""));
        JsonValue deltas = secondary == null ? null : secondary.get("deltas");
        Assert.assertNotNull(deltas);
        Assert.assertEquals("The later Hero tick correlates both deaths without replaying either",
                2, deltas.size);
        java.util.Set<String> deltaTargets = new java.util.HashSet<>();
        for (JsonValue delta = deltas.child; delta != null; delta = delta.next) {
            Assert.assertEquals(1, delta.getInt("hpBefore", -1));
            Assert.assertEquals(0, delta.getInt("hpAfter", -1));
            Assert.assertTrue(delta.getString("serializedBundleBefore", "").length() > 0);
            Assert.assertEquals(delta.getString("serializedBundleBefore", ""),
                    delta.getString("serializedBundleAfter", ""));
            deltaTargets.add(delta.getString("entityId", ""));
        }
        Assert.assertEquals(new java.util.HashSet<>(Arrays.asList(
                "linked-dead-native-mob-0002", "linked-dead-native-mob-0003")), deltaTargets);
        Assert.assertTrue("The multi-death batch carries a JSON array of final heaps",
                secondary.get("heaps") != null && secondary.get("heaps").isArray());
    }

    @Test
    public void nativePoisonHeroBuffTickPublishesLinkedMobDeathAndDetachesLink() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-poison-life-link-death", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"poison-life-link-death-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        Rat linked = addRat(hero.pos + 1, 1);
        linked.EXP = 2;
        hero.subClass = com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroSubClass.MONK;
        int heroExpBefore = hero.exp;
        manager.registerServerEntityId(linked.id(), "linked-dead-native-mob-0001");

        JsonValue snapshotBeforeDeath = new JsonReader().parse(SPDLevelSnapshot.currentLevelJson());
        JsonValue snapshotMobs = snapshotBeforeDeath == null ? null : snapshotBeforeDeath.get("mobs");
        Assert.assertNotNull(snapshotMobs);
        JsonValue rewardMob = null;
        for (JsonValue candidate = snapshotMobs.child; candidate != null; candidate = candidate.next) {
            if (candidate.getInt("mobId", -1) == linked.id()) rewardMob = candidate;
        }
        Assert.assertNotNull("The full level snapshot captures trusted native reward metadata", rewardMob);
        Assert.assertEquals(linked.getClass().getName(), rewardMob.getString("rewardClassName", ""));
        Assert.assertTrue(rewardMob.getBoolean("rewardEligible", false));
        Assert.assertEquals(2, rewardMob.getInt("rewardExp", -1));
        Assert.assertEquals(linked.maxLvl, rewardMob.getInt("rewardMaxLevel", -1));
        Assert.assertEquals(1f, rewardMob.getFloat("rewardSpawningWeight", -1f), 0.001f);
        Assert.assertEquals(1f, rewardMob.getFloat("rewardMonkEnergy", -1f), 0.001f);
        // Mob.die() logs a localized message for deaths outside the Hero FOV. Keep the
        // linked target visible so this headless test exercises the callback without loading
        // locale resources that are not part of the unit-test runtime.
        level.heroFOV[linked.pos] = true;
        LifeLink link = Buff.prolong(hero, LifeLink.class, 10f);
        link.object = linked.id();
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(3f);

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull(capture);
        Assert.assertTrue("The native Poison actor completes after its LifeLink target dies", poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertFalse("The native death callback removes the linked Mob from the level",
                level.mobs.contains(linked));
        Assert.assertNull("Char.damage() detaches the Hero's LifeLink when the linked target dies",
                hero.buff(LifeLink.class));
        Assert.assertEquals("Mob.destroy() grants the native EXP reward exactly once",
                heroExpBefore + 2, hero.exp);
        MonkEnergy monkEnergy = hero.buff(MonkEnergy.class);
        Assert.assertNotNull("A Monk receives the native energy Buff on an eligible Mob kill", monkEnergy);
        Assert.assertEquals("A normal Rat grants one base Monk energy",
                1f, monkEnergy.energy, 0.001f);

        java.util.List<NetworkMessage> actions = new ArrayList<>();
        for (NetworkMessage message : transport.sent) {
            if (message.messageType == MessageType.ACTION) actions.add(message);
        }
        Assert.assertEquals("The linked Mob death is included in the Hero Buff transaction", 1, actions.size());
        JsonValue buffAction = new JsonReader().parse(actions.get(0).payloadJson);
        JsonValue buffData = buffAction == null ? null : buffAction.get("data");
        Assert.assertNotNull(buffData);
        JsonValue secondary = new JsonReader().parse(buffData.getString("secondaryMobDeltas", ""));
        JsonValue deltas = secondary == null ? null : secondary.get("deltas");
        Assert.assertNotNull(deltas);
        Assert.assertEquals(1, deltas.size);
        Assert.assertEquals(linked.id(), deltas.get(0).getInt("actorId", -1));
        Assert.assertEquals("linked-dead-native-mob-0001", deltas.get(0).getString("entityId", ""));
        Assert.assertEquals(1, deltas.get(0).getInt("hpBefore", -1));
        Assert.assertEquals(0, deltas.get(0).getInt("hpAfter", -1));
        Assert.assertTrue(deltas.get(0).getString("serializedBundleBefore", "").length() > 0);
        Assert.assertEquals(deltas.get(0).getString("serializedBundleBefore", ""),
                deltas.get(0).getString("serializedBundleAfter", ""));
    }

    @Test
    public void nativeHeroBuffTickPublisherCapturesAuditedFlavourExpiryActors() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-audited-flavour-expiry", "client-publisher", new TestTransport());

        // Test the publisher's source allowlist without invoking attachTo(): Foresight performs
        // a scene-backed Hero.search(), while these attach-side effects are not expiry behavior.
        Buff[] effects = new Buff[] {
                new Foresight(),
                new Invulnerability(),
                new FrostImbue(),
                new Amok()
        };
        for (Buff effect : effects) {
            Assert.assertNotNull(effect);
            effect.target = hero;
            NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(effect);
            Assert.assertNotNull("Only source-audited native flavour expiry actors may be published",
                    capture);
            // This isolated fixture is not attached to the Hero, so publish is a no-op and
            // reliably releases the publisher's single-event capture guard.
            NativeHeroBuffTickPublisher.publish(capture);
        }
    }

    @Test
    public void nativeHeroAmokExpiryPublishesHeroBuffRemovalWithoutMobAggroMutation() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("native-hero-amok-expiry", "client-publisher", transport);

        Assert.assertNotEquals("The Hero must not take Amok's enemy-to-enemy Mob aggro reset path",
                Char.Alignment.ENEMY, hero.alignment);
        Rat mob = addRat(hero.pos + 1, 20);
        int mobHpBefore = mob.HP;
        Object mobStateBefore = mob.state;
        Amok amok = Buff.affect(hero, Amok.class);
        Assert.assertNotNull(amok);

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(amok);
        Assert.assertNotNull("Hero-targeted Amok expiry must be captured", capture);
        Assert.assertTrue("The original native Buff.act() must detach Amok", amok.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertNull("The native actor must remove only the Hero's Amok row", hero.buff(Amok.class));
        Assert.assertEquals("Hero-targeted Amok expiry must not damage the Mob", mobHpBefore, mob.HP);
        Assert.assertSame("Hero-targeted Amok expiry must not change Mob AI state", mobStateBefore, mob.state);
        NetworkMessage action = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_HERO_STATE\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The Amok expiry must be sent as a native Hero Buff tick", action);
        JsonValue data = new JsonReader().parse(action.payloadJson).get("data");
        Assert.assertEquals("BUFF_TICK", data.getString("sourceType", ""));
        Assert.assertEquals(Amok.class.getName(), data.getString("buffClass", ""));
        JsonValue before = new JsonReader().parse(data.getString("heroStateBeforeJson", ""));
        JsonValue after = new JsonReader().parse(new JsonReader().parse(action.payloadJson)
                .getString("heroStateJson", ""));
        Assert.assertTrue(before.getInt("buffCount") > after.getInt("buffCount"));
        JsonValue secondary = new JsonReader().parse(data.getString("secondaryMobDeltas", ""));
        Assert.assertNotNull(secondary);
        Assert.assertEquals("Hero Amok expiry carries no shared Mob mutations", 0,
                secondary.get("deltas").size);
    }

    @Test
    public void nativeSnipersMarkSpiritArrowCompletesFromTheRealMissileCallbackExactlyOnce() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("native-snipers-mark-spirit-arrow", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"spirit-arrow-native-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        Arrays.fill(level.heroFOV, true);
        Rat mob = addRat(hero.pos + 1, 20);
        attachHeadlessTargetSprite(mob);
        Assert.assertNotNull("The headless Item.cast target must have a CharSprite", mob.sprite);
        Assert.assertNotNull("The headless scene must own the target health indicator singleton",
                TargetHealthIndicator.instance);
        String targetEntityId = "stable-spirit-arrow-target-001";
        manager.registerServerEntityId(mob.id(), targetEntityId);
        SilentSpiritBow bow = new SilentSpiritBow();
        bow.setMultiplayerItemId("stable-spirit-arrow-bow-001");
        bow.augment = Weapon.Augment.DAMAGE;
        hero.belongings.weapon = bow;
        SnipersMark mark = Buff.prolong(hero, SnipersMark.class, SnipersMark.DURATION);
        mark.set(mob.id(), 0.5f);
        assertNativeSpiritArrowCaptureCanStart(hero, mark, bow, "stable-spirit-arrow-target-001");

        TestAttackSprite heroSprite = new TestAttackSprite();
        heroSprite.ch = hero;
        heroSprite.visible = true;
        CapturingMissileGroup group = new CapturingMissileGroup();
        group.add(heroSprite);
        hero.sprite = heroSprite;
        heroSprite.parent = group;

        String heroStateBefore = SPDLevelSnapshot.currentHeroStateJson(hero);
        String bowBundle = SPDLevelSnapshot.currentItemBundle(bow);
        Assert.assertTrue("The multiplayer session should be active before using the mark", manager.isMultiplayerActive());
        Assert.assertSame("The native equipped bow must be discoverable by Belongings", bow,
                hero.belongings.getItem(SpiritBow.class));
        Assert.assertSame("The mark must still resolve its native target actor", mob, Actor.findById(mark.object));
        Assert.assertEquals("The target must be mapped to its stable server identity", targetEntityId,
                manager.getServerEntityId(mark.object));
        Assert.assertEquals("SnipersMark must persist the same stable target identity", targetEntityId,
                mark.serverEntityId);
        Assert.assertNotEquals("The marked target must be natively aimable",
                -1, com.shatteredpixel.shatteredpixeldungeon.ui.QuickSlotButton.autoAim(mob, bow.knockArrow()));
        try {
            mark.doAction();
            Assert.assertTrue("SnipersMark must retain the pending report until the missile completes; resync="
                            + transport.sent.stream().anyMatch(m -> m.messageType == MessageType.RESYNC)
                            + ", bowSniper=" + bow.sniperSpecial
                            + ", castStarted=" + bow.castStarted
                            + ", castFailure=" + describeFailure(bow.castFailure)
                            + ", missileCreated=" + (group.missile != null),
                    hero.hasPendingNativeSpiritArrowAttack());
            Assert.assertNotNull("The real SpiritBow.cast path must create a MissileSprite", group.missile);
            Assert.assertFalse("No ATTACK is published while the arrow is in flight",
                    transport.sent.stream().anyMatch(m -> m.messageType == MessageType.ACTION
                            && m.payloadJson != null && m.payloadJson.contains("\"action\":\"ATTACK\"")));

            // This is the completion callback installed by SpiritArrow.cast and invoked by
            // MissileSprite.onComplete after the visual flight. A duplicate completion must be inert.
            group.missile.onComplete(null);
            group.missile.onComplete(null);
            Assert.assertFalse("The asynchronous native report must be closed by the missile callback",
                    hero.hasPendingNativeSpiritArrowAttack());
            Assert.assertNull("The mark is consumed only after native attack resolution",
                    hero.buff(SnipersMark.class));
            Assert.assertFalse("The bow's temporary sniper state must be cleared", bow.sniperSpecial);

            java.util.List<NetworkMessage> attacks = transport.sent.stream()
                    .filter(message -> message.messageType == MessageType.ACTION
                            && message.payloadJson != null
                            && message.payloadJson.contains("\"action\":\"ATTACK\""))
                    .collect(java.util.stream.Collectors.toList());
            Assert.assertEquals("A single missile completion may publish only one native result", 1, attacks.size());
            NetworkMessage action = attacks.get(0);
            JsonValue data = new JsonReader().parse(action.payloadJson).get("data");
            Assert.assertEquals("SPIRIT_ARROW", data.getString("attackWeaponMode", ""));
            Assert.assertEquals(bowBundle, data.getString("attackWeaponBundle", ""));
            JsonValue arrow = data.get("spiritArrow");
            Assert.assertNotNull(arrow);
            Assert.assertEquals(1, arrow.getInt("formatVersion", 0));
            Assert.assertEquals(mark.id(), arrow.getInt("markBuffId", -1));
            Assert.assertEquals(0.5f, arrow.getFloat("markBonus", -1f), 0.0001f);
            Assert.assertEquals(targetEntityId, arrow.getString("targetEntityId", ""));
            Assert.assertEquals(bow.multiplayerItemId(), arrow.getString("bowItemId", ""));
            Assert.assertEquals(heroStateBefore, data.getString("attackerStateBefore", ""));
            Assert.assertEquals(targetEntityId, data.getString("targetEntityId", ""));
            Assert.assertTrue("SpiritArrow remains a native ranged outcome", data.getBoolean("engineRanged", false));
        } finally {
            if (hero.hasPendingNativeSpiritArrowAttack()) hero.cancelNativeSpiritArrowAttack(mark.id());
            mark.detach();
            hero.sprite = null;
            group.destroy();
        }
    }

    @Test
    public void nativeSnipersMarkSpiritArrowTargetDisappearingBeforeMissileCompletionCancelsAndResyncs() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("native-spirit-arrow-cancel-target-loss", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"spirit-arrow-cancel-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);

        Arrays.fill(level.heroFOV, true);
        Rat mob = addRat(hero.pos + 1, 20);
        attachHeadlessTargetSprite(mob);
        Assert.assertNotNull(mob.sprite);
        Assert.assertNotNull(TargetHealthIndicator.instance);
        manager.registerServerEntityId(mob.id(), "stable-spirit-arrow-cancel-001");
        SilentSpiritBow bow = new SilentSpiritBow();
        bow.setMultiplayerItemId("stable-spirit-arrow-cancel-bow-001");
        bow.augment = Weapon.Augment.DAMAGE;
        hero.belongings.weapon = bow;
        SnipersMark mark = Buff.prolong(hero, SnipersMark.class, SnipersMark.DURATION);
        mark.set(mob.id(), 0.5f);
        assertNativeSpiritArrowCaptureCanStart(hero, mark, bow, "stable-spirit-arrow-cancel-001");

        TestAttackSprite heroSprite = new TestAttackSprite();
        heroSprite.ch = hero;
        heroSprite.visible = true;
        CapturingMissileGroup group = new CapturingMissileGroup();
        group.add(heroSprite);
        hero.sprite = heroSprite;
        heroSprite.parent = group;

        Assert.assertTrue(manager.isMultiplayerActive());
        Assert.assertSame(bow, hero.belongings.getItem(SpiritBow.class));
        Assert.assertSame(mob, Actor.findById(mark.object));
        Assert.assertEquals("stable-spirit-arrow-cancel-001", manager.getServerEntityId(mark.object));
        Assert.assertEquals("stable-spirit-arrow-cancel-001", mark.serverEntityId);
        Assert.assertNotEquals(-1, com.shatteredpixel.shatteredpixeldungeon.ui.QuickSlotButton.autoAim(mob, bow.knockArrow()));
        try {
            mark.doAction();
            Assert.assertTrue("Pending SpiritArrow missing; resync="
                    + transport.sent.stream().anyMatch(m -> m.messageType == MessageType.RESYNC)
                    + ", castStarted=" + bow.castStarted
                    + ", castFailure=" + describeFailure(bow.castFailure)
                    + ", missileCreated=" + (group.missile != null), hero.hasPendingNativeSpiritArrowAttack());
            mob.pos += 2;
            group.missile.onComplete(null);

            Assert.assertFalse("A disappeared marked target cancels the pending native result",
                    hero.hasPendingNativeSpiritArrowAttack());
            Assert.assertSame("An unaccepted mark remains available for the restored authoritative state",
                    mark, hero.buff(SnipersMark.class));
            Assert.assertTrue("The client requests a fresh authoritative snapshot",
                    transport.sent.stream().anyMatch(m -> m.messageType == MessageType.RESYNC));
            Assert.assertFalse("A target mismatch must never publish a local attack",
                    transport.sent.stream().anyMatch(m -> m.messageType == MessageType.ACTION
                            && m.payloadJson != null && m.payloadJson.contains("\"action\":\"ATTACK\"")));
        } finally {
            if (hero.hasPendingNativeSpiritArrowAttack()) hero.cancelNativeSpiritArrowAttack(mark.id());
            mark.detach();
            hero.sprite = null;
            group.destroy();
        }
    }

    @Test
    public void nativeHeroSnipersMarkExpiryPublishesHeroBuffRemovalAndClearsActionIndicator() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("native-hero-snipers-mark-expiry", "client-publisher", transport);

        Rat mob = addRat(hero.pos + 1, 20);
        int mobHpBefore = mob.HP;
        Object mobStateBefore = mob.state;
        SnipersMark mark = Buff.prolong(hero, SnipersMark.class, SnipersMark.DURATION);
        mark.set(mob.id(), 0.35f);

        try {
            Assert.assertSame("SnipersMark must expose its local action while active",
                    mark, ActionIndicator.action);
            NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(mark);
            Assert.assertNotNull("Hero-targeted SnipersMark expiry must be captured", capture);
            Assert.assertTrue("The original native FlavourBuff.act() must detach the mark", mark.act());
            NativeHeroBuffTickPublisher.publish(capture);

            Assert.assertNull("The native actor must remove only the Hero's SnipersMark row",
                    hero.buff(SnipersMark.class));
            Assert.assertNull("SnipersMark.detach() must clear its local ActionIndicator",
                    ActionIndicator.action);
            Assert.assertEquals("Hero SnipersMark expiry must not damage a shared Mob", mobHpBefore, mob.HP);
            Assert.assertSame("Hero SnipersMark expiry must not mutate Mob AI state", mobStateBefore, mob.state);

            NetworkMessage action = transport.sent.stream()
                    .filter(message -> message.messageType == MessageType.ACTION
                            && message.payloadJson != null
                            && message.payloadJson.contains("\"action\":\"SYNC_HERO_STATE\""))
                    .findFirst().orElse(null);
            Assert.assertNotNull("The mark expiry must be sent as a native Hero Buff tick", action);
            JsonValue data = new JsonReader().parse(action.payloadJson).get("data");
            Assert.assertEquals("BUFF_TICK", data.getString("sourceType", ""));
            Assert.assertEquals(SnipersMark.class.getName(), data.getString("buffClass", ""));
            JsonValue before = new JsonReader().parse(data.getString("heroStateBeforeJson", ""));
            boolean foundMark = false;
            for (int i = 0; i < before.getInt("buffCount", 0); i++) {
                JsonValue envelope = new JsonReader().parse(before.getString("buff_" + i, ""));
                JsonValue buff = envelope == null ? null : envelope.get("buff");
                if (buff != null && SnipersMark.class.getName().equals(buff.getString("__className", ""))) {
                    Assert.assertEquals("The expiry preserves the marked native Actor ID",
                            mob.id(), buff.getInt("object", -1));
                    Assert.assertEquals("The expiry preserves the native damage bonus",
                            0.35f, buff.getFloat("bonus", -1f), 0.0001f);
                    foundMark = true;
                }
            }
            Assert.assertTrue("The pre-state must contain the exact native SnipersMark data", foundMark);
            JsonValue after = new JsonReader().parse(new JsonReader().parse(action.payloadJson)
                    .getString("heroStateJson", ""));
            Assert.assertTrue(before.getInt("buffCount") > after.getInt("buffCount"));
        } finally {
            // A failed assertion must not leak the process-wide UI action into the next JVM test.
            ActionIndicator.clearAction(mark);
        }
    }

    @Test
    public void multiplayerFallLandingIsDeterministicAndSkipsNativeHazards() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-fall-landing", "client-publisher", new TestTransport());

        Dungeon.depth = 2;
        TestLevel destination = new TestLevel();
        int first = destination.fallCell(false);
        Assert.assertTrue(first >= 0);
        Assert.assertTrue(destination.passable[first]);
        Assert.assertFalse(destination.pit[first]);

        destination.traps.put(first, new FrostTrap());
        int afterTrap = destination.fallCell(false);
        Assert.assertTrue(afterTrap >= 0);
        Assert.assertNotEquals("A native fall cannot land on a trap", first, afterTrap);

        destination.traps.remove(first);
        Rat blocker = new Rat();
        blocker.pos = afterTrap;
        destination.mobs.add(blocker);
        int afterMob = destination.fallCell(false);
        Assert.assertTrue(afterMob >= 0);
        Assert.assertNotEquals("A native fall cannot land on a destination Mob", afterTrap, afterMob);
        Assert.assertEquals("Same seed and initiating cell produce the same shared fall landing",
                afterMob, destination.fallCell(false));
    }

    @Test
    public void noHealingChallengeRejectsHealingAndShieldingPotionsBeforeTheirPoisonFallback() {
        String healing = "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing";
        String shielding = "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfShielding";
        Assert.assertTrue(NativeItemUse.supportsNativePotionUseState(healing, hero.subClass,
                false, false, false, false, false));
        Assert.assertTrue(NativeItemUse.supportsNativePotionUseState(shielding, hero.subClass,
                false, false, false, false, false));
        Assert.assertFalse(NativeItemUse.supportsNativePotionUseState(healing, hero.subClass,
                false, false, false, false, false, true));
        Assert.assertFalse(NativeItemUse.supportsNativePotionUseState(shielding, hero.subClass,
                false, false, false, false, false, true));
        Assert.assertTrue(NativeItemUse.supportsNativePotionUseState(
                "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHaste", hero.subClass,
                false, false, false, false, false, true));
    }

    @Test
    public void remoteHeroBootstrapRoundTripsActualNativeCombatAndInventoryState() {
        Dagger weapon = new Dagger();
        hero.belongings.backpack.items.add(weapon);
        Buff.prolong(hero, Haste.class, 5f);
        String guestProof = SPDLevelSnapshot.currentHeroStateJson(hero);

        Assert.assertTrue("The native source Hero state must pass bounded preflight",
                NativeHeroBootstrapValidator.isValid(guestProof, HeroClass.WARRIOR.name(), level.length()));

        RemoteHero replica = new RemoteHero();
        Actor.add(replica);
        try {
            WorldSnapshot.restoreRemoteHeroState(replica, guestProof);
            Assert.assertEquals(HeroClass.WARRIOR, replica.heroClass);
            Assert.assertEquals(hero.HP, replica.HP);
            Assert.assertEquals(hero.HT, replica.HT);
            Assert.assertEquals(hero.pos, replica.pos);
            Assert.assertEquals("The exact native weapon must survive the restore",
                    weapon.multiplayerItemId(), replica.belongings.backpack.items.get(0).multiplayerItemId());
            Assert.assertNotNull("The source Hero Buff must be attached to the remote Hero",
                    replica.buff(Haste.class));
            Assert.assertTrue("Restored native state must match the authenticated guest proof",
                    SPDNativeRoomAuthorityPort.sameNativeHeroProof(replica, guestProof));
        } finally {
            for (Buff buff : new ArrayList<>(replica.buffs())) buff.detach();
            replica.belongings.clear();
            Actor.remove(replica);
        }
    }

    @Test
    public void remoteHeroRestoreDoesNotTouchLocalPotionAndScrollKnowledgeHandlers() {
        // Keep this a headless-safe regression: touching Potion/Scroll classes initializes
        // ItemSpriteSheet textures, but restoring a remote Hero must not touch those static
        // run-global handlers at all.
        Bundle remotePotionStatus = new Bundle();
        remotePotionStatus.put("PotionOfHealing_label", "jade");
        remotePotionStatus.put("PotionOfHealing_known", true);
        Bundle remoteScrollStatus = new Bundle();
        remoteScrollStatus.put("ScrollOfRecharging_label", "MANNAZ");
        remoteScrollStatus.put("ScrollOfRecharging_known", true);

        Bundle remoteState = new Bundle();
        remoteState.put("hp", 18);
        remoteState.put("ht", 20);
        remoteState.put("pos", hero.pos + 1);
        remoteState.put("cooldown", 0f);
        remoteState.put("buffCount", 0);
        remoteState.put("potionStatusBundle", remotePotionStatus.toString());
        remoteState.put("scrollStatusBundle", remoteScrollStatus.toString());

        RemoteHero remoteHero = new RemoteHero();
        WorldSnapshot.restoreRemoteHeroState(remoteHero, remoteState.toString());

        Assert.assertEquals(18, remoteHero.HP);
        Assert.assertEquals(20, remoteHero.HT);
        Assert.assertEquals(hero.pos + 1, remoteHero.pos);
        Assert.assertEquals("The local Hero remains the sole owner of run-global item knowledge",
                hero, Dungeon.hero);
    }


    @Test
    public void nativeLevelSnapshotFitsWebSocketBudgetAtServerValidationCeilings() throws Exception {
        // MatchRoom accepts at most 100x100 cells, 512 mobs, and up to one heap/trap/plant
        // per cell. Exercise those collection ceilings with ordinary native Bundle payloads.
        level = new TestLevel(100, 100);
        Dungeon.level = level;
        hero.pos = 50 * level.width() + 50;
        Arrays.fill(level.heroFOV, false);
        Arrays.fill(level.visited, true);
        Arrays.fill(level.mapped, true);

        for (int i = 0; i < 512; i++) addRat(i, 20 + i % 5);
        for (int i = 0; i < 10000; i++) {
            Heap heap = new Heap();
            heap.pos = i;
            heap.items.addLast(new Ankh());
            level.heaps.put(heap.pos, heap);

            FrostTrap trap = new FrostTrap();
            trap.pos = i;
            level.traps.put(trap.pos, trap);

            Firebloom plant = new Firebloom();
            plant.pos = i;
            level.plants.put(plant.pos, plant);
        }

        level.blobs.put(Fire.class, new Fire());
        level.blobs.put(ToxicGas.class, new ToxicGas());
        for (int i = 0; i < 20; i++) hero.belongings.backpack.items.add(new Ankh());
        Buff.prolong(hero, Haste.class, 10f);
        Poison snapshotPoison = Buff.affect(hero, Poison.class);
        snapshotPoison.set(3f);

        String levelJson = SPDLevelSnapshot.currentLevelJson();
        Assert.assertNotNull(levelJson);
        JsonValue levelData = new JsonReader().parse(levelJson);
        Assert.assertEquals(100, levelData.getInt("width", -1));
        Assert.assertEquals(100, levelData.getInt("height", -1));
        Assert.assertEquals(10000, levelData.get("tiles").size);
        Assert.assertEquals(512, levelData.get("mobs").size);
        Assert.assertEquals(10000, levelData.get("heaps").size);
        Assert.assertEquals(10000, levelData.get("traps").size);
        Assert.assertEquals(10000, levelData.get("plants").size);
        Assert.assertEquals(10000, levelData.get("visitedPositions").size);
        Assert.assertEquals(10000, levelData.get("mappedPositions").size);

        NetworkMessage message = new NetworkMessage();
        message.messageType = MessageType.LEVEL_DATA;
        message.senderId = "snapshot-size-publisher";
        message.sequence = 1L;
        message.payloadJson = levelJson;

        Json payloadEncoder = new Json();
        JsonValue sampleMob = levelData.get("mobs").child;
        String sampleMobBundle = sampleMob.getString("serializedBundle", "");
        String sampleMobEntityId = sampleMob.getString("entityId", "snapshot-mob-00000001");
        if (sampleMobEntityId == null || sampleMobEntityId.length() < 8) {
            sampleMobEntityId = "snapshot-mob-00000001";
        }
        String heroStateJson = SPDLevelSnapshot.currentHeroStateJson();
        StringBuilder playersJson = new StringBuilder("[");
        for (int i = 0; i < 4; i++) {
            if (i > 0) playersJson.append(',');
            String playerId = "snapshot-size-peer-" + i;
            playersJson.append("{\"player_id\":").append(payloadEncoder.toJson(playerId))
                    .append(",\"class_name\":\"WARRIOR\",\"pos\":").append(hero.pos)
                    .append(",\"hp\":\").append(hero.HP).append(\",\"ht\":").append(hero.HT)
                    .append(",\"ready\":true,\"state\":\"ALIVE\",\"hero_state_json\":")
                    .append(new Json().toJson(heroStateJson)).append('}');
        }
        playersJson.append(']');

        // Match MatchRoomBase.persistEventLogState(): validation proof rows are retained in
        // SQLite, but only the newest 200 rows are serialized into a client SNAPSHOT.
        java.util.List<String> retainedEventRows = new java.util.ArrayList<>();
        int eventCount = 0;
        long eventSequence = 1L;
        for (int player = 0; player < 4; player++) {
            String playerId = "snapshot-size-peer-" + player;
            for (String boundaryType : new String[] {"HERO_BUFF_TICKED", "PLAYER_DAMAGED"}) {
                String payload = "{\"heroStateJson\":" + payloadEncoder.toJson(heroStateJson) + "}";
                retainedEventRows.add("{\"sequence\":" + eventSequence++
                        + ",\"sender_id\":" + payloadEncoder.toJson(playerId)
                        + ",\"event_type\":" + payloadEncoder.toJson(boundaryType)
                        + ",\"payload\":" + payloadEncoder.toJson(payload) + "}");
                eventCount++;
            }
            for (int event = 0; event < 513; event++) {
                String payload = "{\"targetId\":" + payloadEncoder.toJson(sampleMobEntityId)
                        + ",\"targetType\":\"MOB\",\"targetHpBefore\":20,\"targetHtBefore\":20"
                        + ",\"targetPosBefore\":" + (event % 10000) + ",\"targetShieldBefore\":0"
                        + ",\"targetHp\":19,\"targetHt\":20,\"targetPosAfter\":" + (event % 10000)
                        + ",\"targetShieldAfter\":0,\"targetBuffsBefore\":\"[]\",\"targetBuffs\":\"[]\""
                        + ",\"targetMobBundleAfter\":" + payloadEncoder.toJson(sampleMobBundle)
                        + ",\"sourceType\":\"ENVIRONMENT\",\"sourceClass\":\"com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink\""
                        + ",\"nativeActorId\":" + sampleMob.getInt("mobId", 1)
                        + ",\"nativeMobBundleBefore\":" + payloadEncoder.toJson(sampleMobBundle)
                        + ",\"nativeMobBundleAfterEvidence\":" + payloadEncoder.toJson(sampleMobBundle)
                        + ",\"nativeMobRewardClassName\":" + payloadEncoder.toJson(sampleMob.getString("rewardClassName", "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat"))
                        + ",\"nativeMobRewardEligible\":true,\"nativeMobRewardExp\":" + sampleMob.getInt("rewardExp", 1)
                        + ",\"nativeMobRewardMaxLevel\":" + sampleMob.getInt("rewardMaxLevel", 1)
                        + ",\"nativeMobRewardSpawningWeight\":" + sampleMob.getFloat("rewardSpawningWeight", 1f)
                        + ",\"nativeMobRewardMonkEnergy\":" + sampleMob.getInt("rewardMonkEnergy", 0) + "}";
                retainedEventRows.add("{\"sequence\":" + eventSequence++
                        + ",\"sender_id\":" + payloadEncoder.toJson(playerId)
                        + ",\"event_type\":\"CHAR_DAMAGED\",\"payload\":"
                        + payloadEncoder.toJson(payload) + "}");
                eventCount++;
            }
        }
        Assert.assertEquals("The synthetic server database keeps all per-player proof rows", 2060, eventCount);
        Assert.assertEquals(eventCount, retainedEventRows.size());

        StringBuilder eventsJson = new StringBuilder("[");
        int replayStart = Math.max(0, retainedEventRows.size() - 200);
        for (int i = replayStart; i < retainedEventRows.size(); i++) {
            if (i > replayStart) eventsJson.append(',');
            eventsJson.append(retainedEventRows.get(i));
        }
        eventsJson.append(']');
        int replayEventCount = retainedEventRows.size() - replayStart;
        Assert.assertEquals("A full client snapshot includes only the bounded replay window", 200, replayEventCount);

        String fullSnapshotPayload = "{\"sequence\":1,\"seed\":" + Dungeon.seedCurDepth()
                + ",\"depth\":" + Dungeon.depth + ",\"gameMode\":\"COOP_DUNGEON\",\"players\":"
                + playersJson + ",\"mobs\":"
                + levelData.get("mobs").toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json)
                + ",\"events\":" + eventsJson + ",\"worldTime\":0,\"level\":" + levelJson + "}";
        NetworkMessage resyncMessage = new NetworkMessage();
        resyncMessage.messageType = MessageType.SNAPSHOT;
        resyncMessage.senderId = "SERVER";
        resyncMessage.sequence = eventSequence;
        resyncMessage.payloadJson = fullSnapshotPayload;

        int snapshotBytes = WebSocketFrameCodec.encodeUtf8(levelJson).length;
        int wireBytes = WebSocketFrameCodec.encodeUtf8(message.toJson()).length;
        int resyncBytes = WebSocketFrameCodec.encodeUtf8(resyncMessage.toJson()).length;
        int largestWireBytes = Math.max(wireBytes, resyncBytes);
        System.out.println("PHASE14A_LEVEL_DATA_SIZE cells=10000 mobs=512 heaps=10000 traps=10000 plants=10000"
                + " visited=10000 mapped=10000 coopPlayers=4 storedEventRows=" + eventCount + " replayEvents=" + replayEventCount
                + " snapshotUtf8Bytes=" + snapshotBytes + " levelDataWireUtf8Bytes=" + wireBytes
                + " resyncWireUtf8Bytes=" + resyncBytes
                + " serverSnapshotLimitBytes=" + (WebSocketFrameCodec.MAX_MESSAGE_PAYLOAD - 512 * 1024)
                + " androidLimitBytes=" + WebSocketFrameCodec.MAX_MESSAGE_PAYLOAD);
        Assert.assertTrue("The complete escaped LEVEL_DATA WebSocket message must fit the configured limit; "
                        + "wireBytes=" + wireBytes,
                wireBytes <= WebSocketFrameCodec.MAX_MESSAGE_PAYLOAD);
        int serverSnapshotBudget = WebSocketFrameCodec.MAX_MESSAGE_PAYLOAD - 512 * 1024;
        Assert.assertTrue("The complete escaped SNAPSHOT must fit the server's 15.5 MiB ceiling; "
                        + "resyncBytes=" + resyncBytes + ", serverBudgetBytes=" + serverSnapshotBudget,
                resyncBytes <= serverSnapshotBudget);
        Assert.assertTrue("The complete escaped SNAPSHOT must also fit Android's configured frame limit; "
                        + "resyncBytes=" + resyncBytes,
                resyncBytes <= WebSocketFrameCodec.MAX_MESSAGE_PAYLOAD);
        Assert.assertTrue("Both complete server-shaped envelopes must remain below the configured limit",
                largestWireBytes <= WebSocketFrameCodec.MAX_MESSAGE_PAYLOAD);
    }
    @Test
    public void nativeLevelSnapshotIncludesRemoteHeroAndRemoteBuffActorIds() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("remote-hero-actor-ids", "client-publisher", new TestTransport());

        RemoteHero remoteHero = new RemoteHero();
        remoteHero.pos = hero.pos + 1;
        Actor.add(remoteHero);
        Haste remoteHaste = Buff.affect(remoteHero, Haste.class, Haste.DURATION);
        Assert.assertNotNull(remoteHaste);
        RemotePlayer remote = new RemotePlayer("remote-actor-player", "Remote", "WARRIOR");
        remote.heroInstance = remoteHero;
        manager.addRemotePlayer(remote);

        JsonValue snapshot = new JsonReader().parse(SPDLevelSnapshot.currentLevelJson());
        JsonValue ids = snapshot == null ? null : snapshot.get("nativeRemoteHeroActorIds");
        Assert.assertNotNull("The native level snapshot must expose RemoteHero scheduler IDs", ids);
        Assert.assertTrue(ids.isArray());
        boolean foundHero = false, foundBuff = false;
        for (JsonValue value = ids.child; value != null; value = value.next) {
            if (value.asInt() == remoteHero.id()) foundHero = true;
            if (value.asInt() == remoteHaste.id()) foundBuff = true;
        }
        Assert.assertTrue("The connected RemoteHero Actor ID must be included", foundHero);
        Assert.assertTrue("Buffs attached to the RemoteHero must be included too", foundBuff);
    }

    @Test
    public void sharedNativeActorTurnsRunOnlyOnTheLevelPublisher() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        Mob mob = addRat(hero.pos + 1, 18);
        ToxicGas blob = new ToxicGas();
        Buff mobBuff = new Buff();
        mobBuff.target = mob;

        manager.startSession("native-turn-non-publisher", "client-guest", new TestTransport());
        NetworkMessage guestSession = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-guest\",\"sessionToken\":\"guest-turn-token\","
                        + "\"isLevelPublisher\":false,\"sequence\":1}");
        guestSession.sequence = 1L;
        manager.onMessageReceived(guestSession);
        Assert.assertFalse(manager.isLevelPublisher());
        Assert.assertTrue(Actor.shouldSkipMultiplayerSharedActor(mob));
        Assert.assertTrue(Actor.shouldSkipMultiplayerSharedActor(blob));
        Assert.assertTrue(Actor.shouldSkipMultiplayerSharedActor(mobBuff));
        RemoteHero remoteHero = new RemoteHero();
        Buff remoteHeroBuff = new Buff();
        remoteHeroBuff.target = remoteHero;
        Assert.assertTrue("Remote Hero Buffs must not be simulated locally",
                Actor.shouldSkipMultiplayerSharedActor(remoteHeroBuff));
        Assert.assertFalse("A local Hero turn must remain local", Actor.shouldSkipMultiplayerSharedActor(hero));
        Assert.assertTrue(Actor.isMultiplayerSharedActor(mob));
        Assert.assertTrue(Actor.isMultiplayerSharedActor(blob));
        Assert.assertTrue(Actor.isMultiplayerSharedActor(mobBuff));

        manager.endSession();
        manager.startSession("native-turn-publisher", "client-publisher", new TestTransport());
        NetworkMessage publisherSession = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"publisher-turn-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        publisherSession.sequence = 1L;
        manager.onMessageReceived(publisherSession);
        Assert.assertTrue(manager.isLevelPublisher());
        Assert.assertFalse("The publisher must execute native Mob.act", Actor.shouldSkipMultiplayerSharedActor(mob));
        Assert.assertFalse("The publisher must execute native Blob.act", Actor.shouldSkipMultiplayerSharedActor(blob));
        Assert.assertFalse("The publisher must execute native Mob buff ticks", Actor.shouldSkipMultiplayerSharedActor(mobBuff));
    }

    @Test
    public void nativeRoomLeaveCleanupRemovesRemoteHeroActorsBuffsTargetsAndSprite() {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-room-leave-cleanup", "client-host", transport);

        RemotePlayer departing = new RemotePlayer("leaving-lobby-player", "Leaving", "WARRIOR");
        departing.pos = hero.pos + 3;
        departing.hp = departing.ht = 20;
        RemoteHero remoteHero = new RemoteHero();
        remoteHero.pos = departing.pos;
        remoteHero.HP = remoteHero.HT = 20;
        departing.heroInstance = remoteHero;
        manager.addRemotePlayer(departing);
        Actor.add(remoteHero);

        Buff firstBuff = new Buff();
        Buff secondBuff = new Buff();
        Assert.assertTrue(firstBuff.attachTo(remoteHero));
        Assert.assertTrue(secondBuff.attachTo(remoteHero));
        int firstBuffActorId = firstBuff.id();
        int secondBuffActorId = secondBuff.id();

        TestAttackSprite remoteSprite = new TestAttackSprite();
        Group spriteParent = new Group();
        spriteParent.add(remoteSprite);
        remoteHero.sprite = remoteSprite;

        Rat acting = addRat(hero.pos + 1, 18);
        manager.registerServerEntityId(acting.id(), "stable-mob-targeting-lobby-player-0001");
        acting.restoreMultiplayerAiState("Hunting", acting.multiplayerBaseSpeed(), acting.defenseSkill,
                Math.max(0f, acting.cooldown()), remoteHero.pos, true, true, "PLAYER", departing.playerId);
        int remoteActorId = remoteHero.id();

        Assert.assertTrue(MessageRouter.removeRemotePlayerReplica(departing.playerId));
        Assert.assertNull(manager.getRemotePlayer(departing.playerId));
        Assert.assertNull(Actor.findById(remoteActorId));
        Assert.assertFalse(Actor.chars().contains(remoteHero));
        Assert.assertNull(acting.multiplayerEnemy());
        Assert.assertEquals("NONE", acting.multiplayerTargetType());
        Assert.assertEquals("", acting.multiplayerTargetEntityId());
        Assert.assertTrue(remoteHero.buffs().isEmpty());
        Assert.assertNull(Actor.findById(firstBuffActorId));
        Assert.assertNull(Actor.findById(secondBuffActorId));
        Assert.assertNull(remoteSprite.parent);
        Assert.assertNull(remoteHero.sprite);
        Assert.assertNull(departing.heroInstance);
        Assert.assertNull(manager.getHeroForPlayerId(departing.playerId));
        Assert.assertNull(manager.getPlayerIdForHero(remoteHero));
        Assert.assertTrue("Repeated authority/notification cleanup must be harmless",
                MessageRouter.removeRemotePlayerReplica(departing.playerId));
    }

    @Test
    public void disconnectedRemotePlayerIsRemovedFromNativeActorsAndMobTargets() throws Exception {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-target-disconnect", "client-publisher", transport);

        RemotePlayer departing = new RemotePlayer("departing-player", "Departing", "WARRIOR");
        departing.pos = hero.pos + 3;
        departing.hp = departing.ht = 20;
        RemoteHero remoteHero = new RemoteHero();
        remoteHero.pos = departing.pos;
        remoteHero.HP = remoteHero.HT = 20;
        departing.heroInstance = remoteHero;
        manager.addRemotePlayer(departing);
        Actor.add(remoteHero);

        Buff firstBuff = new Buff();
        Buff secondBuff = new Buff();
        Assert.assertTrue(firstBuff.attachTo(remoteHero));
        Assert.assertTrue(secondBuff.attachTo(remoteHero));
        int firstBuffActorId = firstBuff.id();
        int secondBuffActorId = secondBuff.id();

        TestAttackSprite remoteSprite = new TestAttackSprite();
        Group spriteParent = new Group();
        spriteParent.add(remoteSprite);
        remoteHero.sprite = remoteSprite;

        Assert.assertSame(remoteHero, manager.getHeroForPlayerId(departing.playerId));
        Assert.assertEquals(departing.playerId, manager.getPlayerIdForHero(remoteHero));

        Rat acting = addRat(hero.pos + 1, 18);
        manager.registerServerEntityId(acting.id(), "stable-mob-targeting-player-0001");
        acting.restoreMultiplayerAiState("Hunting", acting.multiplayerBaseSpeed(), acting.defenseSkill,
                Math.max(0f, acting.cooldown()), remoteHero.pos, true, true, "PLAYER", departing.playerId);
        Assert.assertSame(remoteHero, acting.multiplayerEnemy());
        int remoteActorId = remoteHero.id();

        // The same full side-effect assertions now exercise the typed MessageRouter path.
        NetworkMessage left = new NetworkMessage(MessageType.PLAYER_LEFT, "{\"playerId\":\"departing-player\"}");
        left.senderId = departing.playerId;
        left.sequence = 17L;
        MessageRouter.routeMessage(left);
        CountDownLatch routed = new CountDownLatch(1);
        Game.runOnRenderThread(routed::countDown);
        Assert.assertTrue("The typed MessageRouter path must finish PLAYER_LEFT cleanup on the render thread",
                routed.await(10, TimeUnit.SECONDS));

        Assert.assertNull("Disconnected player must leave the remote-player registry",
                manager.getRemotePlayer(departing.playerId));
        Assert.assertNull("Disconnected Hero must leave the native Actor scheduler",
                Actor.findById(remoteActorId));
        Assert.assertFalse("Disconnected Hero must no longer be eligible for native AI targeting",
                Actor.chars().contains(remoteHero));
        Assert.assertNull("Mob target reference must be cleared immediately", acting.multiplayerEnemy());
        Assert.assertEquals("NONE", acting.multiplayerTargetType());
        Assert.assertEquals("", acting.multiplayerTargetEntityId());
        Assert.assertEquals("Last-known target cell is retained for SPD's native lost-target logic",
                remoteHero.pos, acting.multiplayerTargetCell());

        Assert.assertTrue("Every attached remote Hero Buff must be detached", remoteHero.buffs().isEmpty());
        Assert.assertNull("The first detached Buff must leave the Actor scheduler", Actor.findById(firstBuffActorId));
        Assert.assertNull("The second detached Buff must leave the Actor scheduler", Actor.findById(secondBuffActorId));
        Assert.assertNull("Remote Hero sprite must be removed from its parent group", remoteSprite.parent);
        Assert.assertNull("Remote Hero sprite reference must be cleared", remoteHero.sprite);
        Assert.assertNull("Player-to-Hero lookup must no longer resolve the departed player",
                manager.getHeroForPlayerId(departing.playerId));
        Assert.assertNull("Hero-to-player lookup must no longer resolve the departed Hero",
                manager.getPlayerIdForHero(remoteHero));

        int resyncsBeforeLegacyGuard = (int) transport.sent.stream()
                .filter(message -> message.messageType == MessageType.RESYNC).count();
        RemotePlayerActionReceiver.handleNetworkMessage(left);
        int resyncsAfterLegacyGuard = (int) transport.sent.stream()
                .filter(message -> message.messageType == MessageType.RESYNC).count();
        Assert.assertEquals("Legacy direct delivery must refuse reapplication and request recovery",
                resyncsBeforeLegacyGuard + 1, resyncsAfterLegacyGuard);
        Assert.assertNull("Legacy delivery must not recreate or remove another player",
                manager.getRemotePlayer(departing.playerId));
        Assert.assertNull("Legacy delivery must not reattach the departed Hero",
                Actor.findById(remoteActorId));
    }

    @Test
    public void playerLeftMalformedPayloadFallsBackToServerSenderId() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("malformed-player-left-fallback", "local-player", new TestTransport());

        RemotePlayer departing = new RemotePlayer("departing-malformed", "Departing", "WARRIOR");
        manager.addRemotePlayer(departing);

        NetworkMessage left = new NetworkMessage(MessageType.PLAYER_LEFT, "{");
        left.senderId = departing.playerId;
        MessageRouter.routeMessage(left);

        CountDownLatch routed = new CountDownLatch(1);
        Game.runOnRenderThread(routed::countDown);
        Assert.assertTrue("Malformed leave payload must still be handled on the render thread",
                routed.await(10, TimeUnit.SECONDS));
        Assert.assertNull("Malformed payload must fall back to the trusted server sender ID",
                manager.getRemotePlayer(departing.playerId));
    }

    @Test
    public void playerLeftForLocalPlayerIsIgnored() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("local-player-left-is-ignored", "local-player", new TestTransport());

        NetworkMessage left = new NetworkMessage(MessageType.PLAYER_LEFT, "{\"playerId\":\"local-player\"}");
        left.senderId = "SERVER";
        MessageRouter.routeMessage(left);

        CountDownLatch routed = new CountDownLatch(1);
        Game.runOnRenderThread(routed::countDown);
        Assert.assertTrue(routed.await(10, TimeUnit.SECONDS));
        Assert.assertSame("A local PLAYER_LEFT message must not remove the local Hero",
                hero, manager.getHeroForPlayerId("local-player"));
        Assert.assertSame(hero, Actor.findById(hero.id()));
    }

    @Test
    public void playerJoinedAndReadyUseExplicitTypedRoutes() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("typed-player-join-ready", "local-player", new TestTransport());
        int joinedPosition = hero.pos + 3;

        NetworkMessage joined = new NetworkMessage(MessageType.PLAYER_JOINED,
                "{\"playerId\":\"typed-remote-player\",\"pos\":" + joinedPosition + "}");
        joined.senderId = "typed-remote-player";
        MessageRouter.routeMessage(joined);

        CountDownLatch joinRouted = new CountDownLatch(1);
        Game.runOnRenderThread(joinRouted::countDown);
        Assert.assertTrue("PLAYER_JOINED must finish on the render thread", joinRouted.await(10, TimeUnit.SECONDS));

        RemotePlayer remote = manager.getRemotePlayer("typed-remote-player");
        Assert.assertNotNull("A server-authored PLAYER_JOINED must register the remote player", remote);
        Assert.assertEquals(joinedPosition, remote.pos);
        Assert.assertNotNull("The typed join path must create the same native RemoteHero replica", remote.heroInstance);
        Assert.assertSame(remote.heroInstance, Actor.findById(remote.heroInstance.id()));

        NetworkMessage duplicateJoin = new NetworkMessage(MessageType.PLAYER_JOINED,
                "{\"playerId\":\"typed-remote-player\",\"pos\":" + (joinedPosition + 1) + "}");
        duplicateJoin.senderId = "typed-remote-player";
        MessageRouter.routeMessage(duplicateJoin);
        CountDownLatch duplicateRouted = new CountDownLatch(1);
        Game.runOnRenderThread(duplicateRouted::countDown);
        Assert.assertTrue(duplicateRouted.await(10, TimeUnit.SECONDS));
        Assert.assertSame("A duplicate join must not replace the existing remote player", remote,
                manager.getRemotePlayer("typed-remote-player"));
        Assert.assertSame("A duplicate join must not create a second Hero Actor", remote.heroInstance,
                Actor.findById(remote.heroInstance.id()));

        NetworkMessage ready = new NetworkMessage(MessageType.READY,
                "{\"playerId\":\"typed-remote-player\",\"ready\":true}");
        ready.senderId = "typed-remote-player";
        MessageRouter.routeMessage(ready);
        CountDownLatch readyRouted = new CountDownLatch(1);
        Game.runOnRenderThread(readyRouted::countDown);
        Assert.assertTrue("READY must finish on the render thread", readyRouted.await(10, TimeUnit.SECONDS));
        Assert.assertTrue("A server-authored READY broadcast must update the existing remote room state",
                remote.isReady);

        NetworkMessage notReady = new NetworkMessage(MessageType.READY,
                "{\"playerId\":\"typed-remote-player\",\"ready\":false}");
        notReady.senderId = "typed-remote-player";
        MessageRouter.routeMessage(notReady);
        CountDownLatch notReadyRouted = new CountDownLatch(1);
        Game.runOnRenderThread(notReadyRouted::countDown);
        Assert.assertTrue(notReadyRouted.await(10, TimeUnit.SECONDS));
        Assert.assertFalse("READY false must clear the room flag without recreating the Hero", remote.isReady);
        Assert.assertSame(remote, manager.getRemotePlayer("typed-remote-player"));
    }

    @Test
    public void pingChatAndDeclaredNonInboundMessagesNeverCreateRemoteHeroes() throws Exception {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("typed-control-message-routes", "local-player", transport);

        NetworkMessage ping = new NetworkMessage(MessageType.PING, "{\"pong\":true}");
        MessageRouter.routeMessage(ping);
        NetworkMessage chat = new NetworkMessage(MessageType.CHAT,
                "{\"text\":\"hello\",\"playerId\":\"chat-peer\"}");
        chat.senderId = "chat-peer";
        MessageRouter.routeMessage(chat);
        NetworkMessage roomState = new NetworkMessage(MessageType.ROOM_STATE,
                "{\"playerId\":\"must-not-be-a-remote-player\",\"pos\":17}");
        roomState.senderId = "must-not-be-a-remote-player";
        MessageRouter.routeMessage(roomState);
        NetworkMessage hello = new NetworkMessage(MessageType.HELLO, "{\"playerId\":\"hello-peer\"}");
        hello.senderId = "hello-peer";
        MessageRouter.routeMessage(hello);

        for (MessageType type : new MessageType[] {
                MessageType.HERO_SELECT,
                MessageType.ROOM_AUTH_CHALLENGE,
                MessageType.ROOM_AUTH_RESPONSE,
                MessageType.ROOM_AUTH_ACCEPTED,
                MessageType.ROOM_AUTHENTICATED_FRAME,
                MessageType.ROOM_AUTHENTICATED_DELIVERY,
                MessageType.NATIVE_MOVE_REQUEST
        }) {
            MessageRouter.routeMessage(new NetworkMessage(type, "{}"));
        }

        CountDownLatch routed = new CountDownLatch(1);
        Game.runOnRenderThread(routed::countDown);
        Assert.assertTrue(routed.await(10, TimeUnit.SECONDS));
        Assert.assertNull("CHAT must not construct a remote Hero before a chat UI exists",
                manager.getRemotePlayer("chat-peer"));
        Assert.assertNull("A declared but non-inbound ROOM_STATE must not construct a remote Hero",
                manager.getRemotePlayer("must-not-be-a-remote-player"));
        Assert.assertNull("HELLO must not be interpreted as an entity update", manager.getRemotePlayer("hello-peer"));
        Assert.assertTrue("Ignored control messages must not request gameplay resync",
                transport.sent.stream().noneMatch(message -> message.messageType == MessageType.RESYNC));
    }

    @Test
    public void playerJoinedRejectsMismatchedSenderIdentityWithoutCreatingAReplica() throws Exception {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("typed-player-join-identity", "local-player", transport);

        NetworkMessage joined = new NetworkMessage(MessageType.PLAYER_JOINED,
                "{\"playerId\":\"claimed-player\",\"pos\":17}");
        joined.senderId = "different-sender";
        MessageRouter.routeMessage(joined);

        CountDownLatch routed = new CountDownLatch(1);
        Game.runOnRenderThread(routed::countDown);
        Assert.assertTrue(routed.await(10, TimeUnit.SECONDS));
        Assert.assertNull("The payload cannot create a player under an identity different from senderId",
                manager.getRemotePlayer("claimed-player"));
        Assert.assertTrue("Invalid join identity must request an authoritative recovery snapshot",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }

    @Test
    public void snapshotRestoresRemotePlayerReadyFlags() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("typed-snapshot-player-ready", "local-player", new TestTransport());
        RemotePlayer remote = new RemotePlayer("snapshot-ready-player", "Player", "WARRIOR");
        manager.addRemotePlayer(remote);

        JsonValue players = new JsonReader().parse("[{\"player_id\":\"snapshot-ready-player\",\"ready\":1}]");
        java.lang.reflect.Method restoreReady = MessageRouter.class.getDeclaredMethod(
                "applySnapshotPlayerReadiness", JsonValue.class);
        restoreReady.setAccessible(true);
        restoreReady.invoke(null, players);

        Assert.assertTrue("A room snapshot must restore the server-persisted ready flag", remote.isReady);
    }
    @Test
    public void completeAuthoritativeSnapshotResolvesCompetitiveModeAfterNativeRestore() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.setGameMode(new CoopMode());
        TestTransport transport = new TestTransport();
        manager.startSession("snapshot-authoritative-pvp-mode", "local-player", transport);

        String levelJson = SPDLevelSnapshot.currentLevelJson();
        Assert.assertNotNull("The test fixture must provide the same complete native level contract used on wire",
                levelJson);
        String payload = "{\"sequence\":1,\"seed\":" + Dungeon.seedCurDepth()
                + ",\"depth\":" + Dungeon.depth + ",\"gameMode\":\"PVP_ARENA\","
                + "\"players\":[],\"mobs\":[],\"level\":" + levelJson + "}";
        NetworkMessage snapshot = new NetworkMessage(MessageType.SNAPSHOT, payload);
        snapshot.senderId = "SERVER";
        snapshot.sequence = 1L;
        MessageRouter.routeMessage(snapshot);

        CountDownLatch applied = new CountDownLatch(1);
        Game.runOnRenderThread(applied::countDown);
        Assert.assertTrue("A complete server snapshot must finish on the render thread",
                applied.await(10, TimeUnit.SECONDS));
        Assert.assertFalse("A valid native restore must not request fallback recovery",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
        Assert.assertEquals("The room mode is resolved from the complete authoritative SNAPSHOT",
                "PVP_ARENA", manager.getGameMode().getModeName());
        Assert.assertEquals("The full snapshot commits its authoritative sequence", 1L, manager.getLastSequence());
    }

    @Test
    public void snapshotModeAdmissionRejectsMissingUnsupportedAndConflictingServerModes() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.setGameMode(new CoopMode());
        TestTransport missingModeTransport = new TestTransport();
        manager.startSession("snapshot-missing-mode", "local-player", missingModeTransport);

        NetworkMessage missingMode = new NetworkMessage(MessageType.SNAPSHOT,
                "{\"sequence\":1,\"seed\":123456,\"depth\":1}");
        MessageRouter.routeMessage(missingMode);
        Assert.assertEquals("A snapshot without an authoritative mode cannot mutate the client mode",
                "COOP_DUNGEON", manager.getGameMode().getModeName());
        Assert.assertTrue("Missing snapshot mode must request authoritative recovery",
                missingModeTransport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        manager.endSession();
        manager.setGameMode(new CoopMode());
        TestTransport unsupportedTransport = new TestTransport();
        manager.startSession("snapshot-unsupported-mode", "local-player", unsupportedTransport);
        NetworkMessage unsupported = new NetworkMessage(MessageType.SNAPSHOT,
                "{\"sequence\":1,\"seed\":123456,\"depth\":1,\"gameMode\":\"FUTURE_MODE\"}");
        MessageRouter.routeMessage(unsupported);
        Assert.assertEquals("An unsupported future mode cannot be silently treated as co-op",
                "COOP_DUNGEON", manager.getGameMode().getModeName());
        Assert.assertTrue(unsupportedTransport.sent.stream()
                .anyMatch(message -> message.messageType == MessageType.RESYNC));

        manager.endSession();
        manager.setGameMode(new PvPMode());
        TestTransport conflictingTransport = new TestTransport();
        manager.startSession("snapshot-conflicting-mode", "local-player", conflictingTransport);
        Assert.assertTrue(manager.applyAuthoritativeGameMode("PVP_ARENA"));
        NetworkMessage conflicting = new NetworkMessage(MessageType.SNAPSHOT,
                "{\"sequence\":1,\"seed\":123456,\"depth\":1,\"gameMode\":\"DEATHMATCH\"}");
        MessageRouter.routeMessage(conflicting);
        Assert.assertEquals("A snapshot cannot change an already-resolved room mode",
                "PVP_ARENA", manager.getGameMode().getModeName());
        Assert.assertTrue(conflictingTransport.sent.stream()
                .anyMatch(message -> message.messageType == MessageType.RESYNC));
    }

    @Test
    public void eventBatchUsesOneTypedStatePathAndLegacyReceiverRefusesSecondApplication() throws Exception {
        TestTransport transport = new TestTransport();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("typed-event-single-path", "local-player", transport);

        Rat mob = addRat(hero.pos + 2, 18);
        int originalPosition = mob.pos;
        int acceptedPosition = originalPosition + 1;
        String payload = "[{\"sequence\":1,\"eventType\":\"MOB_MOVED\","
                + "\"action\":{\"mobId\":" + mob.id()
                + ",\"toPos\":" + acceptedPosition + "}}]";
        NetworkMessage batch = new NetworkMessage(MessageType.EVENT_BATCH, payload);
        batch.senderId = "SERVER";
        batch.sequence = 1L;

        MessageRouter.routeMessage(batch);
        CountDownLatch firstApply = new CountDownLatch(1);
        Game.runOnRenderThread(firstApply::countDown);
        Assert.assertTrue("Typed EVENT_BATCH routing must finish on the render thread",
                firstApply.await(10, TimeUnit.SECONDS));
        Assert.assertEquals("The typed router applies the accepted Mob position once",
                acceptedPosition, mob.pos);
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertFalse("The valid typed event does not need fallback or resync",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        MessageRouter.routeMessage(batch);
        CountDownLatch duplicateProcessed = new CountDownLatch(1);
        Game.runOnRenderThread(duplicateProcessed::countDown);
        Assert.assertTrue(duplicateProcessed.await(10, TimeUnit.SECONDS));
        Assert.assertEquals("A duplicate sequence cannot apply the native state update twice",
                acceptedPosition, mob.pos);
        Assert.assertEquals(1L, manager.getLastSequence());

        int resyncsBeforeLegacyGuard = (int) transport.sent.stream()
                .filter(message -> message.messageType == MessageType.RESYNC).count();
        RemotePlayerActionReceiver.handleNetworkMessage(batch);
        Assert.assertEquals("Legacy receiver must not run a second Mob state update", acceptedPosition, mob.pos);
        Assert.assertEquals(1L, manager.getLastSequence());
        int resyncsAfterLegacyGuard = (int) transport.sent.stream()
                .filter(message -> message.messageType == MessageType.RESYNC).count();
        Assert.assertEquals("Legacy EVENT_BATCH guard requests recovery instead of replaying the event",
                resyncsBeforeLegacyGuard + 1, resyncsAfterLegacyGuard);
    }

    @Test
    public void nativeMobTurnSnapshotIncludesEffectiveSpeedAndStableEnemyIdentity() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-mob-ai-snapshot", "client-publisher", new TestTransport());
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"native-ai-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertTrue(manager.isLevelPublisher());

        Rat target = addRat(hero.pos + 1, 20);
        Rat acting = addRat(hero.pos + 2, 20);
        manager.registerServerEntityId(target.id(), "stable-target-mob-0001");
        manager.registerServerEntityId(acting.id(), "stable-acting-mob-0001");
        Buff.affect(acting, com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple.class);
        acting.restoreMultiplayerAiState("Hunting", acting.multiplayerBaseSpeed(), acting.defenseSkill,
                Math.max(0f, acting.cooldown()), target.pos, true, true, "MOB", "stable-target-mob-0001");

        Assert.assertSame(target, acting.multiplayerEnemy());
        Assert.assertEquals("MOB", acting.multiplayerTargetType());
        Assert.assertEquals("stable-target-mob-0001", acting.multiplayerTargetEntityId());
        Assert.assertTrue(acting.multiplayerEffectiveSpeed() > 0f);
        Assert.assertTrue(acting.multiplayerEffectiveSpeed() < acting.multiplayerBaseSpeed());

        String encoded = SPDLevelSnapshot.currentNativeWorldTurnJson(acting, 7L);
        Assert.assertNotNull(encoded);
        JsonValue root = new JsonReader().parse(encoded);
        Assert.assertTrue(root.getBoolean("nativeWorldTick"));
        Assert.assertEquals(7L, root.getLong("nativeWorldTurnCounter"));
        Assert.assertEquals("MOB", root.getString("nativeWorldActorKind"));
        Assert.assertEquals("stable-acting-mob-0001", root.getString("nativeWorldActorEntityId"));
        JsonValue mobRows = root.get("mobs");
        JsonValue nativeRow = null;
        for (JsonValue row = mobRows.child; row != null; row = row.next) {
            if ("stable-acting-mob-0001".equals(row.getString("entityId", ""))) nativeRow = row;
        }
        Assert.assertNotNull(nativeRow);
        Assert.assertTrue(nativeRow.getFloat("effectiveSpeed") > 0f);
        Assert.assertEquals(target.pos, nativeRow.getInt("targetCell"));
        Assert.assertEquals("MOB", nativeRow.getString("targetType"));
        Assert.assertEquals("stable-target-mob-0001", nativeRow.getString("targetEntityId"));
        Assert.assertTrue(nativeRow.getBoolean("enemySeen"));
        Assert.assertTrue(nativeRow.getBoolean("alerted"));
    }

    @Test
    public void nativeMobAiSnapshotPreservesSleepingFleeingAndOutOfSightState() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-ai-state-preservation", "client-publisher", new TestTransport());

        Rat sleeping = addRat(hero.pos + 1, 20);
        Rat fleeing = addRat(hero.pos + 2, 20);
        manager.registerServerEntityId(sleeping.id(), "stable-sleeping-mob-0001");
        manager.registerServerEntityId(fleeing.id(), "stable-fleeing-mob-0001");
        int lastKnownCell = hero.pos + 5;
        sleeping.restoreMultiplayerAiState("Sleeping", sleeping.multiplayerBaseSpeed(),
                sleeping.defenseSkill, 2.0f, -1, false, false, "NONE", "");
        fleeing.restoreMultiplayerAiState("Fleeing", fleeing.multiplayerBaseSpeed(),
                fleeing.defenseSkill, 3.0f, lastKnownCell, false, false, "NONE", "");

        Assert.assertEquals("Sleeping", sleeping.state.getClass().getSimpleName());
        Assert.assertEquals("Fleeing", fleeing.state.getClass().getSimpleName());
        Assert.assertFalse("An out-of-sight mob must not report its target as currently seen",
                fleeing.multiplayerEnemySeen());
        Assert.assertEquals("The native AI keeps its last known cell", lastKnownCell,
                fleeing.multiplayerTargetCell());
        Assert.assertEquals("NONE", fleeing.multiplayerTargetType());

        JsonValue root = new JsonReader().parse(SPDLevelSnapshot.currentNativeWorldTurnJson(sleeping, 9L));
        JsonValue mobRows = root.get("mobs");
        JsonValue sleepingRow = null;
        JsonValue fleeingRow = null;
        for (JsonValue row = mobRows.child; row != null; row = row.next) {
            if ("stable-sleeping-mob-0001".equals(row.getString("entityId", ""))) sleepingRow = row;
            if ("stable-fleeing-mob-0001".equals(row.getString("entityId", ""))) fleeingRow = row;
        }
        Assert.assertNotNull(sleepingRow);
        Assert.assertNotNull(fleeingRow);
        Assert.assertEquals("Sleeping", sleepingRow.getString("state"));
        Assert.assertEquals("Fleeing", fleeingRow.getString("state"));
        JsonValue seenValue = fleeingRow.get("enemySeen");
        Assert.assertTrue(seenValue == null || !seenValue.asBoolean());
        Assert.assertEquals(lastKnownCell, fleeingRow.getInt("targetCell"));
        JsonValue targetTypeValue = fleeingRow.get("targetType");
        Assert.assertTrue(targetTypeValue == null || targetTypeValue.isNull()
                || "NONE".equals(targetTypeValue.asString()));
    }

    @Test
    public void nativeMobTargetRebindWaitsUntilRemoteHeroReplicaExists() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-player-target-rebind", "client-publisher", new TestTransport());

        TargetingRat mob = (TargetingRat) addMob(new TargetingRat(), hero.pos + 1, 20);
        String entityId = "stable-target-rebind-mob-0001";
        manager.registerServerEntityId(mob.id(), entityId);

        RemotePlayer targetPlayer = new RemotePlayer("remote-target-player", "Remote", "WARRIOR");
        RemoteHero targetHero = new RemoteHero();
        targetHero.pos = hero.pos + 4;
        targetHero.HP = hero.HP;
        targetHero.HT = hero.HT;
        targetPlayer.pos = targetHero.pos;
        targetPlayer.hp = targetHero.HP;
        targetPlayer.ht = targetHero.HT;
        targetPlayer.heroInstance = targetHero;
        manager.addRemotePlayer(targetPlayer);
        Actor.add(targetHero);

        // Capture while the publisher still resolves the target; the wire snapshot must retain
        // the stable player identity even if the receiver constructs its player list later.
        mob.restoreMultiplayerAiState("Hunting", mob.multiplayerBaseSpeed(), mob.defenseSkill,
                1.75f, targetHero.pos, true, true, "PLAYER", targetPlayer.playerId);
        WorldSnapshot snapshot = makeSnapshotWithMob(1L, mob, entityId);
        Assert.assertEquals("PLAYER", snapshot.mobs.get(0).get("targetType"));
        Assert.assertEquals(targetPlayer.playerId, snapshot.mobs.get(0).get("targetEntityId"));

        // Simulate the receiver's earlier Mob pass before it has constructed this player's Hero.
        manager.removeRemotePlayer(targetPlayer.playerId);
        Actor.remove(targetHero);
        WorldSnapshot.restoreNativeMobAiState(snapshot);
        Assert.assertNull("The first pass cannot bind a Player instance that does not yet exist",
                mob.multiplayerEnemy());

        // restoreWorld calls this reconciliation after it has restored all player replicas.
        manager.addRemotePlayer(targetPlayer);
        Actor.add(targetHero);
        WorldSnapshot.restoreNativeMobAiState(snapshot);

        Assert.assertSame("Mob target must resolve after the remote Hero exists in the Actor graph",
                targetHero, mob.multiplayerEnemy());
        Assert.assertEquals("PLAYER", mob.multiplayerTargetType());
        Assert.assertEquals(targetPlayer.playerId, mob.multiplayerTargetEntityId());
        Assert.assertEquals(1.75f, mob.cooldown(), 0.02f);
    }

    @Test
    public void publisherNativeMobAiSelectsVisibleCoopHeroButNonPublisherDoesNot() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-ai-coop-target-selection", "client-publisher", new TestTransport());
        NetworkMessage publisherSession = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"ai-owner-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        publisherSession.sequence = 1L;
        manager.onMessageReceived(publisherSession);

        hero.pos = 2 * level.width() + 2;
        TargetingRat mob = (TargetingRat) addMob(new TargetingRat(), 16 * level.width() + 16, 20);
        boolean[] fov = new boolean[level.length()];
        Arrays.fill(fov, true);
        mob.setTestFieldOfView(fov);
        RemotePlayer remote = new RemotePlayer("closer-coop-player", "Closer", "WARRIOR");
        RemoteHero remoteHero = new RemoteHero();
        remoteHero.pos = mob.pos + 1;
        remoteHero.HP = remoteHero.HT = 20;
        remote.pos = remoteHero.pos;
        remote.hp = remote.ht = 20;
        remote.heroInstance = remoteHero;
        manager.addRemotePlayer(remote);
        Actor.add(remoteHero);

        Assert.assertSame("Publisher's original SPD AI can select the other living co-op Hero",
                remoteHero, mob.chooseNativeEnemy());
        NetworkMessage guestSession = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"ai-owner-token\","
                        + "\"isLevelPublisher\":false,\"sequence\":1}");
        guestSession.sequence = 1L;
        manager.onMessageReceived(guestSession);
        Assert.assertTrue(Actor.shouldSkipMultiplayerSharedActor(mob));
        Assert.assertSame("Non-publishers must not select a remote Hero in their independent Mob AI",
                hero, mob.chooseNativeEnemy());
    }

    @Test
    public void nativeMobSpeedAndCooldownRoundTripPreservesHasteModifier() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-mob-speed-roundtrip", "client-publisher", new TestTransport());
        Rat mob = addRat(hero.pos + 1, 20);
        String entityId = "stable-hasted-mob-0001";
        manager.registerServerEntityId(mob.id(), entityId);
        Buff.affect(mob, Haste.class, Haste.DURATION);
        mob.restoreMultiplayerCooldown(2.75f);
        float expectedSpeed = mob.multiplayerEffectiveSpeed();
        Assert.assertEquals(mob.multiplayerBaseSpeed() * 3f, expectedSpeed, 0.001f);

        WorldSnapshot snapshot = makeSnapshotWithMob(1L, mob, entityId);
        Assert.assertTrue(WorldSnapshot.validateForRestore(snapshot));
        Assert.assertTrue(WorldSnapshot.restoreWorld(snapshot));
        Mob restored = findMobByServerId(manager, entityId);
        Assert.assertNotNull(restored);
        Assert.assertNotNull(restored.buff(Haste.class));
        Assert.assertEquals(expectedSpeed, restored.multiplayerEffectiveSpeed(), 0.02f);
        Assert.assertEquals(2.75f, restored.cooldown(), 0.02f);
    }

    @Test
    public void nativeMobPathingUsesSPDObstacleAndFleeRules() {
        int from = 10 * level.width() + 10;
        int target = from + 2 * level.width() + 2;
        level.setTestTerrain(Terrain.WALL, from + 1, from + level.width());
        PathingRat mob = (PathingRat) addMob(new PathingRat(), from, 20);
        boolean[] fov = new boolean[level.length()];
        Arrays.fill(fov, true);
        mob.setTestFieldOfView(fov);

        Assert.assertTrue(mob.moveToward(target));
        Assert.assertNotEquals(target, mob.pos);
        Assert.assertTrue(level.passable[mob.pos]);
        Assert.assertTrue(level.adjacent(from, mob.pos));
        int oldDistance = level.distance(mob.pos, hero.pos);
        Assert.assertTrue(mob.moveAway(hero.pos));
        Assert.assertTrue(level.distance(mob.pos, hero.pos) > oldDistance);
    }

    @Test
    public void animatedNativeMobAttackPublishesOnlyAfterOriginalAttackCompletes() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("native-animated-mob-attack", "client-publisher", transport);
        NetworkMessage publisherSession = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"attack-owner-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        publisherSession.sequence = 1L;
        manager.onMessageReceived(publisherSession);
        QueuedAttackRat mob = (QueuedAttackRat) addMob(new QueuedAttackRat(), hero.pos + 1, 20);
        manager.registerServerEntityId(mob.id(), "stable-animated-attacker-0001");
        TestAttackSprite sprite = new TestAttackSprite();
        sprite.ch = mob;
        sprite.visible = true;
        mob.sprite = sprite;

        Assert.assertFalse(mob.beginNativeAttack(hero));
        Assert.assertTrue(mob.multiplayerAttackAwaitingCompletion());
        Assert.assertFalse(Actor.shouldPublishMultiplayerSharedActorResult(mob));
        Assert.assertEquals(0L, transport.sent.stream().filter(m -> m.messageType == MessageType.LEVEL_DATA).count());
        Actor.deferMultiplayerSharedActorResult(mob);

        mob.onAttackComplete();

        Assert.assertFalse(mob.multiplayerAttackAwaitingCompletion());
        Assert.assertTrue(Actor.shouldPublishMultiplayerSharedActorResult(mob));
        Assert.assertEquals(1L, transport.sent.stream().filter(m -> m.messageType == MessageType.LEVEL_DATA).count());
        NetworkMessage turn = transport.sent.stream()
                .filter(m -> m.messageType == MessageType.LEVEL_DATA).findFirst().orElse(null);
        Assert.assertNotNull(turn);
        Assert.assertTrue(new JsonReader().parse(turn.payloadJson).getBoolean("nativeWorldTick"));
    }

    @Test
    public void specialNativeMobCallbackPublishesDeferredEffectOnlyAfterNext() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("native-special-callback-commit", "client-publisher", transport);
        NetworkMessage publisherSession = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"special-owner-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1}");
        publisherSession.sequence = 1L;
        manager.onMessageReceived(publisherSession);

        Rat mob = addRat(hero.pos + 1, 20);
        manager.registerServerEntityId(mob.id(), "stable-special-callback-mob-0001");
        int initialHp = mob.HP;

        // Some SPD special attacks (for example rock projectiles) return false from act()
        // and apply gameplay effects inside a later projectile callback without using doAttack().
        Actor.deferMultiplayerSharedActorResult(mob);
        mob.HP -= 2;
        Assert.assertEquals("A callback-driven Mob turn must not publish before its native callback",
                0L, transport.sent.stream().filter(m -> m.messageType == MessageType.LEVEL_DATA).count());

        // Matches source.next() at the end of the original projectile callback.
        mob.next();

        Assert.assertEquals(1L, transport.sent.stream().filter(m -> m.messageType == MessageType.LEVEL_DATA).count());
        NetworkMessage committed = transport.sent.stream()
                .filter(m -> m.messageType == MessageType.LEVEL_DATA).findFirst().orElse(null);
        Assert.assertNotNull(committed);
        JsonValue root = new JsonReader().parse(committed.payloadJson);
        Assert.assertTrue(root.getBoolean("nativeWorldTick"));
        JsonValue row = null;
        for (JsonValue candidate = root.get("mobs").child; candidate != null; candidate = candidate.next) {
            if ("stable-special-callback-mob-0001".equals(candidate.getString("entityId", ""))) row = candidate;
        }
        Assert.assertNotNull(row);
        Assert.assertEquals(initialHp - 2, row.getInt("hp"));
    }

    @Test
    public void worldSnapshotReconstructsMissingStableMobAndRepeatedRestoreIsIdempotent() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("snapshot-reconnect", "client-publisher", new TestTransport());
        WorldSnapshot localBaseline = WorldSnapshot.captureLocalRollbackBaseline();
        Assert.assertNotNull("A valid local world must be capturable as first-snapshot rollback; "
                + WorldSnapshot.lastRollbackCaptureDiagnostic(), localBaseline);
        Assert.assertTrue(WorldSnapshot.validateForRestore(localBaseline));
        for (Map<String, Object> localMob : localBaseline.mobs) {
            Assert.assertEquals("Rollback-local mobs must not expose local Actor IDs as server identities",
                    "", localMob.get("entityId"));
        }

        int sharedPosition = hero.pos + 1;
        Rat localWrongMob = addRat(sharedPosition, 5);

        // Represents a native mob in the authoritative snapshot but absent from this client's
        // generated floor. Same class/position as localWrongMob catches unsafe identity fallback.
        Rat authoritativeMob = new Rat();
        authoritativeMob.pos = sharedPosition;
        authoritativeMob.HP = 27;
        authoritativeMob.HT = 30;
        authoritativeMob.defenseSkill = 3;
        WorldSnapshot snapshot = makeSnapshotWithMob(1L, authoritativeMob, "stable-native-mob-0001");
        resizeSnapshotTiles(snapshot, 28, 28);

        Assert.assertTrue("Complete authoritative snapshot must pass structural/native validation",
                WorldSnapshot.validateForRestore(snapshot));
        Assert.assertTrue("Missing native mob must be reconstructed from its serialized bundle",
                WorldSnapshot.restoreWorld(snapshot));

        Mob restored = findMobByServerId(manager, "stable-native-mob-0001");
        Assert.assertNotNull(restored);
        Assert.assertEquals("Authoritative snapshot must resize the locally generated level", 28, level.width());
        Assert.assertEquals(28, level.height());
        Assert.assertNotSame("Stable server identity must not bind to an unrelated same-class local mob",
                localWrongMob, restored);
        Assert.assertEquals(27, restored.HP);
        Assert.assertEquals(30, restored.HT);
        Assert.assertEquals(sharedPosition, restored.pos);
        Assert.assertFalse("The stale local mob must be removed", level.mobs.contains(localWrongMob));
        Assert.assertSame("Restored mob must be registered in the native Actor scheduler",
                restored, Actor.findById(restored.id()));
        Assert.assertEquals(1, level.mobs.size());

        manager.markSnapshotApplied(snapshot.sequence);
        Assert.assertTrue("Reapplying the same snapshot must be idempotent", WorldSnapshot.restoreWorld(snapshot));
        Mob restoredAgain = findMobByServerId(manager, "stable-native-mob-0001");
        Assert.assertSame("Idempotent restoration must reuse the mapped native actor", restored, restoredAgain);
        Assert.assertSame(restored, Actor.findById(restored.id()));
        Assert.assertEquals(1, level.mobs.size());
        Assert.assertEquals(27, restoredAgain.HP);
        Assert.assertEquals(30, restoredAgain.HT);
    }

    @Test
    public void matchedStableMobRestoresSubclassBundleStateWithoutChangingLocalActorId() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("snapshot-native-subclass-state", "client-publisher", new TestTransport());

        BundledStateRat localMob = (BundledStateRat) addMob(new BundledStateRat(), hero.pos + 1, 9);
        localMob.nativePhase = 3;
        int localActorId = localMob.id();
        String entityId = "stable-native-bundle-state-0001";
        manager.registerServerEntityId(localActorId, entityId);

        BundledStateRat authoritativeMob = new BundledStateRat();
        authoritativeMob.pos = localMob.pos;
        authoritativeMob.HP = 17;
        authoritativeMob.HT = 25;
        authoritativeMob.nativePhase = 91;
        WorldSnapshot snapshot = makeSnapshotWithMob(1L, authoritativeMob, entityId);

        Assert.assertTrue("Complete native bundle must pass snapshot preflight", WorldSnapshot.validateForRestore(snapshot));
        Assert.assertTrue(WorldSnapshot.restoreWorld(snapshot));

        Mob restored = findMobByServerId(manager, entityId);
        Assert.assertSame("A stable mapped entity should keep its local actor instance", localMob, restored);
        Assert.assertEquals("Subclass-specific data from the native Mob bundle must be restored", 91,
                ((BundledStateRat) restored).nativePhase);
        Assert.assertEquals(17, restored.HP);
        Assert.assertEquals(25, restored.HT);
        Assert.assertEquals(localActorId, restored.id());
        Assert.assertSame("Native bundle restore must keep the scheduler registry keyed by the local ID",
                restored, Actor.findById(localActorId));

        ((BundledStateRat) restored).nativePhase = -1;
        Assert.assertTrue("Repeated native restore must reapply the same authoritative subclass state",
                WorldSnapshot.restoreWorld(snapshot));
        Assert.assertSame(localMob, findMobByServerId(manager, entityId));
        Assert.assertEquals(91, ((BundledStateRat) localMob).nativePhase);
        Assert.assertEquals(localActorId, localMob.id());
        Assert.assertSame(localMob, Actor.findById(localActorId));
        Assert.assertEquals(1, level.mobs.size());
    }

    @Test
    public void firstSnapshotFailureAfterResizeRollsBackToLocalNativeWorld() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("snapshot-first-rollback", "client-publisher", new TestTransport());
        Rat localMob = addRat(hero.pos + 1, 13);
        int oldWidth = level.width();
        int oldHeight = level.height();
        int oldPosition = localMob.pos;
        int oldTerrain = level.map[oldPosition];

        Rat authoritativeMob = new Rat();
        authoritativeMob.pos = hero.pos + 1;
        authoritativeMob.HP = 27;
        authoritativeMob.HT = 30;
        WorldSnapshot incoming = makeSnapshotWithMob(1L, authoritativeMob, "rollback-authoritative-mob-0001");
        resizeSnapshotTiles(incoming, 28, 28);
        Assert.assertTrue("The test must inject failure only after a valid snapshot passes preflight",
                WorldSnapshot.validateForRestore(incoming));

        ((TestLevel) level).failNextFeelingRestore = true;
        try {
            WorldSnapshot.restoreWorld(incoming);
            Assert.fail("Injected native feeling failure should abort and roll back the snapshot");
        } catch (IllegalStateException expected) {
            Assert.assertTrue(expected.getMessage().contains("feeling restore failed"));
        }

        Assert.assertEquals("The original floor width must be restored", oldWidth, level.width());
        Assert.assertEquals(oldHeight, level.height());
        Assert.assertTrue("Original native mob must still exist after rollback", level.mobs.contains(localMob));
        Assert.assertSame(localMob, Actor.findById(localMob.id()));
        Assert.assertEquals(13, localMob.HP);
        Assert.assertEquals(oldPosition, localMob.pos);
        Assert.assertEquals(oldTerrain, level.map[oldPosition]);
        Assert.assertEquals(1, level.mobs.size());
        Assert.assertTrue("The rollback baseline must remain available for the resync path",
                WorldSnapshot.rollbackToLastApplied());
        Assert.assertEquals(oldWidth, level.width());
        Assert.assertEquals(oldHeight, level.height());
        Assert.assertTrue(level.mobs.contains(localMob));
        Assert.assertEquals(1, level.mobs.size());
    }

    @Test
    public void sameSnapshotConvergesAcrossTwoLocallyDifferentGeneratedWorlds() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("snapshot-two-worlds", "client-publisher", new TestTransport());

        int sharedPosition = hero.pos + 1;
        addRat(sharedPosition, 5);
        addRat(hero.pos + 3, 8);
        Rat authoritativeMob = new Rat();
        authoritativeMob.pos = sharedPosition;
        authoritativeMob.HP = 27;
        authoritativeMob.HT = 30;
        authoritativeMob.defenseSkill = 3;
        WorldSnapshot snapshot = makeSnapshotWithMob(1L, authoritativeMob, "stable-two-world-mob-0001");
        resizeSnapshotTiles(snapshot, 28, 28);

        Assert.assertTrue(WorldSnapshot.validateForRestore(snapshot));
        Assert.assertTrue(WorldSnapshot.restoreWorld(snapshot));
        Mob firstRestored = findMobByServerId(manager, "stable-two-world-mob-0001");
        Assert.assertNotNull(firstRestored);
        Assert.assertEquals(1, level.mobs.size());
        int firstLocalActorId = firstRestored.id();
        String firstSignature = snapshotConvergenceSignature(manager, "stable-two-world-mob-0001");

        // Simulate a reconnect/client with a separately generated level and more local actors.
        clearNativeWorld();
        setUpNativeWorld();
        manager = MultiplayerManager.getInstance();
        manager.startSession("snapshot-two-worlds", "client-publisher", new TestTransport());
        addRat(sharedPosition, 4);
        addRat(hero.pos + 3, 6);
        addRat(hero.pos + 4, 7);

        Assert.assertTrue("The same authoritative snapshot must apply to a different local generation",
                WorldSnapshot.restoreWorld(snapshot));
        Mob secondRestored = findMobByServerId(manager, "stable-two-world-mob-0001");
        Assert.assertNotNull(secondRestored);
        Assert.assertNotSame(firstRestored, secondRestored);
        Assert.assertNotEquals("Local Actor IDs may differ across generated worlds",
                firstLocalActorId, secondRestored.id());
        Assert.assertEquals(1, level.mobs.size());
        Assert.assertEquals(28, level.width());
        Assert.assertEquals(28, level.height());
        Assert.assertEquals("Both independently generated worlds must converge to the same native state",
                firstSignature, snapshotConvergenceSignature(manager, "stable-two-world-mob-0001"));
    }

    @Test
    public void snapshotPreflightRejectsMalformedHeroBuffBeforeChangingLiveWorld() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("snapshot-preflight", "client-publisher", new TestTransport());
        Rat liveMob = addRat(hero.pos + 1, 11);
        int terrainBefore = level.map[liveMob.pos];
        WorldSnapshot snapshot = makeSnapshotWithMob(1L, null, null);

        Bundle combatBundle = new Bundle();
        hero.storeInBundle(combatBundle);
        Bundle inventoryBundle = new Bundle();
        hero.belongings.storeInBundle(inventoryBundle);
        Bundle invalidHeroState = new Bundle();
        invalidHeroState.put("combatBundle", combatBundle.toString());
        invalidHeroState.put("inventoryBundle", inventoryBundle.toString());
        invalidHeroState.put("hp", hero.HP);
        invalidHeroState.put("ht", hero.HT);
        invalidHeroState.put("pos", hero.pos);
        invalidHeroState.put("shielding", hero.shielding());
        invalidHeroState.put("cooldown", Math.max(0f, hero.cooldown()));
        invalidHeroState.put("buffCount", 1);
        invalidHeroState.put("buff_0", "not-a-native-bundle");
        invalidHeroState.put("buffCooldown_0", 0f);
        snapshot.playerStateJson.put(manager.getLocalPlayerId(), invalidHeroState.toString());

        Assert.assertFalse("Malformed hero buff must fail preflight",
                WorldSnapshot.validateForRestore(snapshot));
        Assert.assertFalse(WorldSnapshot.restoreWorld(snapshot));
        Assert.assertTrue("Failed preflight must leave live actors untouched", level.mobs.contains(liveMob));
        Assert.assertSame(liveMob, Actor.findById(liveMob.id()));
        Assert.assertEquals(terrainBefore, level.map[liveMob.pos]);
        Assert.assertEquals(hero.pos, snapshot.playerPositions.get(manager.getLocalPlayerId()).intValue());
    }

    @Test
    public void worldSnapshotRestoresNativeHeapTrapPlantAndTimedBlobIdempotently() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("snapshot-native-objects", "client-publisher", new TestTransport());

        int heapPos = hero.pos + 1;
        int trapPos = hero.pos + 2;
        int plantPos = hero.pos + 3;
        int blobPos = hero.pos + 4;
        int stalePos = hero.pos + 5;
        WorldSnapshot snapshot = makeSnapshotWithMob(1L, null, null);

        // Exact native heap order and stack metadata are sent as individual native Item bundles.
        Heap expectedHeap = new Heap();
        expectedHeap.setMultiplayerHeapId("stable-test-heap-0001");
        expectedHeap.pos = heapPos;
        expectedHeap.type = Heap.Type.FOR_SALE;
        expectedHeap.seen = true;
        expectedHeap.haunted = true;
        expectedHeap.hidden = true;
        expectedHeap.autoExplored = true;
        expectedHeap.items.addLast(new Ankh());
        expectedHeap.items.addLast(new Item());
        Map<String, Object> heapRow = new HashMap<>();
        heapRow.put("heapId", expectedHeap.multiplayerHeapId());
        heapRow.put("pos", heapPos);
        heapRow.put("type", expectedHeap.type.name());
        heapRow.put("seen", expectedHeap.seen);
        heapRow.put("haunted", expectedHeap.haunted);
        heapRow.put("hidden", expectedHeap.hidden);
        heapRow.put("autoExplored", expectedHeap.autoExplored);
        ArrayList<Map<String, Object>> itemRows = new ArrayList<>();
        for (com.shatteredpixel.shatteredpixeldungeon.items.Item item : expectedHeap.items) {
            Bundle itemBundle = new Bundle();
            itemBundle.put("item", item);
            Map<String, Object> itemRow = new HashMap<>();
            itemRow.put("itemId", item.multiplayerItemId());
            itemRow.put("className", item.getClass().getName());
            itemRow.put("quantity", item.quantity());
            itemRow.put("level", item.level());
            itemRow.put("cursed", item.cursed);
            itemRow.put("cursedKnown", item.cursedKnown);
            itemRow.put("stackable", item.stackable);
            itemRow.put("serializedBundle", itemBundle.toString());
            itemRows.add(itemRow);
        }
        heapRow.put("items", itemRows);
        snapshot.heaps.clear();
        snapshot.heaps.add(heapRow);

        Heap remainsHeap = new Heap();
        remainsHeap.setMultiplayerHeapId("stable-remains-heap-0001");
        remainsHeap.pos = heapPos + 1;
        remainsHeap.type = Heap.Type.REMAINS;
        Dewdrop dew = new Dewdrop();
        remainsHeap.items.addLast(dew);
        remainsHeap.items.addLast(new IronKey(Dungeon.depth));
        remainsHeap.items.addLast(new CorpseDust());
        Map<String, Object> remainsRow = new HashMap<>();
        remainsRow.put("heapId", remainsHeap.multiplayerHeapId());
        remainsRow.put("pos", remainsHeap.pos);
        remainsRow.put("type", remainsHeap.type.name());
        remainsRow.put("seen", false);
        remainsRow.put("haunted", false);
        remainsRow.put("hidden", false);
        remainsRow.put("autoExplored", false);
        ArrayList<Map<String, Object>> remainsItems = new ArrayList<>();
        for (Item item : remainsHeap.items) {
            Bundle itemBundle = new Bundle();
            itemBundle.put("item", item);
            Map<String, Object> itemRow = new HashMap<>();
            itemRow.put("itemId", item.multiplayerItemId());
            itemRow.put("className", item.getClass().getName());
            itemRow.put("quantity", item.quantity());
            itemRow.put("level", item.level());
            itemRow.put("cursed", item.cursed);
            itemRow.put("cursedKnown", item.cursedKnown);
            itemRow.put("stackable", item.stackable);
            itemRow.put("serializedBundle", itemBundle.toString());
            remainsItems.add(itemRow);
        }
        remainsRow.put("items", remainsItems);
        snapshot.heaps.add(remainsRow);

        Heap skeletonHeap = new Heap();
        skeletonHeap.setMultiplayerHeapId("stable-skeleton-heap-0001");
        skeletonHeap.pos = heapPos + 2;
        skeletonHeap.type = Heap.Type.SKELETON;
        Item skeletonItem = new Item();
        skeletonHeap.items.addLast(skeletonItem);
        Map<String, Object> skeletonRow = new HashMap<>();
        skeletonRow.put("heapId", skeletonHeap.multiplayerHeapId());
        skeletonRow.put("pos", skeletonHeap.pos);
        skeletonRow.put("type", skeletonHeap.type.name());
        skeletonRow.put("seen", true);
        skeletonRow.put("haunted", false);
        skeletonRow.put("hidden", false);
        skeletonRow.put("autoExplored", false);
        Bundle skeletonItemBundle = new Bundle();
        skeletonItemBundle.put("item", skeletonItem);
        Map<String, Object> skeletonItemRow = new HashMap<>();
        skeletonItemRow.put("itemId", skeletonItem.multiplayerItemId());
        skeletonItemRow.put("className", skeletonItem.getClass().getName());
        skeletonItemRow.put("quantity", skeletonItem.quantity());
        skeletonItemRow.put("level", skeletonItem.level());
        skeletonItemRow.put("cursed", skeletonItem.cursed);
        skeletonItemRow.put("cursedKnown", skeletonItem.cursedKnown);
        skeletonItemRow.put("stackable", skeletonItem.stackable);
        skeletonItemRow.put("serializedBundle", skeletonItemBundle.toString());
        skeletonRow.put("items", java.util.Collections.singletonList(skeletonItemRow));
        snapshot.heaps.add(skeletonRow);

        Heap lostBackpackHeap = new Heap();
        lostBackpackHeap.setMultiplayerHeapId("phase8-lost-backpack-heap-0001");
        lostBackpackHeap.pos = heapPos + 3;
        lostBackpackHeap.type = Heap.Type.HEAP;
        LostBackpack lostBackpack = new LostBackpack();
        lostBackpack.setMultiplayerItemId("phase8-lost-backpack-item-0001");
        lostBackpackHeap.items.addLast(lostBackpack);
        Bundle lostBackpackBundle = new Bundle();
        lostBackpackBundle.put("item", lostBackpack);
        Map<String, Object> lostBackpackItemRow = new HashMap<>();
        lostBackpackItemRow.put("itemId", lostBackpack.multiplayerItemId());
        lostBackpackItemRow.put("className", lostBackpack.getClass().getName());
        lostBackpackItemRow.put("quantity", lostBackpack.quantity());
        lostBackpackItemRow.put("level", lostBackpack.level());
        lostBackpackItemRow.put("cursed", lostBackpack.cursed);
        lostBackpackItemRow.put("cursedKnown", lostBackpack.cursedKnown);
        lostBackpackItemRow.put("stackable", lostBackpack.stackable);
        lostBackpackItemRow.put("serializedBundle", lostBackpackBundle.toString());
        Map<String, Object> lostBackpackRow = new HashMap<>();
        lostBackpackRow.put("heapId", lostBackpackHeap.multiplayerHeapId());
        lostBackpackRow.put("pos", lostBackpackHeap.pos);
        lostBackpackRow.put("type", lostBackpackHeap.type.name());
        lostBackpackRow.put("seen", true);
        lostBackpackRow.put("haunted", false);
        lostBackpackRow.put("hidden", false);
        lostBackpackRow.put("autoExplored", false);
        lostBackpackRow.put("items", java.util.Collections.singletonList(lostBackpackItemRow));
        snapshot.heaps.add(lostBackpackRow);

        FrostTrap authoritativeTrap = new FrostTrap();
        authoritativeTrap.pos = trapPos;
        authoritativeTrap.visible = true;
        authoritativeTrap.active = false;
        authoritativeTrap.reclaimed = true;
        authoritativeTrap.color = Trap.VIOLET;
        authoritativeTrap.shape = Trap.DIAMOND;
        Bundle trapBundle = new Bundle();
        trapBundle.put("trap", authoritativeTrap);
        Map<String, Object> trapRow = new HashMap<>();
        trapRow.put("pos", trapPos);
        trapRow.put("serializedBundle", trapBundle.toString());
        trapRow.put("active", authoritativeTrap.active);
        trapRow.put("visible", authoritativeTrap.visible);
        trapRow.put("reclaimed", authoritativeTrap.reclaimed);
        trapRow.put("color", authoritativeTrap.color);
        trapRow.put("shape", authoritativeTrap.shape);
        snapshot.traps.clear();
        snapshot.traps.add(trapRow);

        Firebloom authoritativePlant = new Firebloom();
        authoritativePlant.pos = plantPos;
        Bundle plantBundle = new Bundle();
        plantBundle.put("plant", authoritativePlant);
        Map<String, Object> plantRow = new HashMap<>();
        plantRow.put("pos", plantPos);
        plantRow.put("serializedBundle", plantBundle.toString());
        snapshot.plants.clear();
        snapshot.plants.add(plantRow);

        Fire authoritativeFire = new Fire();
        authoritativeFire.cur = new int[level.length()];
        authoritativeFire.cur[blobPos] = 7;
        authoritativeFire.volume = 7;
        authoritativeFire.restoreMultiplayerCooldown(6.5f);
        Bundle blobBundle = new Bundle();
        blobBundle.put("blob", authoritativeFire);
        int authoritativeBlobActorId = authoritativeFire.id();
        Map<String, Object> blobRow = new HashMap<>();
        blobRow.put("className", Fire.class.getName());
        blobRow.put("serializedBundle", blobBundle.toString());
        blobRow.put("cooldown", 6.5f);
        snapshot.blobs.clear();
        snapshot.blobs.add(blobRow);

        // These local-only objects must be removed because a complete snapshot omits their cells/types.
        Heap staleHeap = new Heap();
        staleHeap.pos = stalePos;
        staleHeap.items.addLast(new Ankh());
        level.heaps.put(stalePos, staleHeap);
        FrostTrap staleTrap = new FrostTrap();
        staleTrap.pos = stalePos;
        level.traps.put(stalePos, staleTrap);
        Firebloom stalePlant = new Firebloom();
        stalePlant.pos = stalePos;
        level.plants.put(stalePos, stalePlant);
        ToxicGas staleGas = new ToxicGas();
        staleGas.cur = new int[level.length()];
        staleGas.cur[stalePos] = 3;
        staleGas.volume = 3;
        level.blobs.put(ToxicGas.class, staleGas);
        Actor.add(staleGas);

        Assert.assertTrue("All native item/trap/plant/blob bundles must be validated before apply: "
                        + WorldSnapshot.lastRollbackCaptureDiagnostic(),
                WorldSnapshot.validateForRestore(snapshot));
        Assert.assertTrue(WorldSnapshot.restoreWorld(snapshot));

        Heap restoredHeap = level.heaps.get(heapPos);
        Assert.assertNotNull(restoredHeap);
        Assert.assertEquals(Heap.Type.FOR_SALE, restoredHeap.type);
        Assert.assertTrue(restoredHeap.seen);
        Assert.assertTrue(restoredHeap.haunted);
        Assert.assertTrue(restoredHeap.hidden);
        Assert.assertTrue(restoredHeap.autoExplored);
        Assert.assertEquals(2, restoredHeap.items.size());
        Assert.assertTrue(restoredHeap.items.getFirst() instanceof Ankh);
        Assert.assertTrue("Native heap item order must survive reconstruction",
                restoredHeap.items.getLast().getClass() == Item.class);

        Heap restoredRemains = level.heaps.get(heapPos + 1);
        Assert.assertNotNull("Remains heap must survive a full snapshot", restoredRemains);
        Assert.assertEquals(Heap.Type.REMAINS, restoredRemains.type);
        Assert.assertEquals(3, restoredRemains.items.size());
        Assert.assertTrue(restoredRemains.items.get(0) instanceof Dewdrop);
        Assert.assertEquals(1, restoredRemains.items.get(0).quantity());
        Assert.assertTrue(restoredRemains.items.get(1) instanceof IronKey);
        Assert.assertTrue(restoredRemains.items.get(2) instanceof CorpseDust);
        Heap restoredSkeleton = level.heaps.get(heapPos + 2);
        Assert.assertNotNull("Skeleton/bones heap must survive a full snapshot", restoredSkeleton);
        Assert.assertEquals(Heap.Type.SKELETON, restoredSkeleton.type);
        Assert.assertEquals(1, restoredSkeleton.items.size());
        Heap restoredLostBackpackHeap = level.heaps.get(heapPos + 3);
        Assert.assertNotNull("The post-Ankh LostBackpack heap must survive resynchronization",
                restoredLostBackpackHeap);
        Assert.assertEquals(Heap.Type.HEAP, restoredLostBackpackHeap.type);
        Assert.assertEquals(1, restoredLostBackpackHeap.items.size());
        Assert.assertTrue(restoredLostBackpackHeap.items.getFirst() instanceof LostBackpack);
        Assert.assertEquals("phase8-lost-backpack-item-0001",
                restoredLostBackpackHeap.items.getFirst().multiplayerItemId());

        Trap restoredTrap = level.traps.get(trapPos);
        Assert.assertTrue(restoredTrap instanceof FrostTrap);
        Assert.assertFalse(restoredTrap.active);
        Assert.assertTrue(restoredTrap.visible);
        Assert.assertTrue(restoredTrap.reclaimed);
        Assert.assertEquals(Trap.VIOLET, restoredTrap.color);
        Assert.assertEquals(Trap.DIAMOND, restoredTrap.shape);
        Assert.assertTrue(level.plants.get(plantPos) instanceof Firebloom);
        Assert.assertEquals(plantPos, level.plants.get(plantPos).pos);

        Blob restoredFire = level.blobs.get(Fire.class);
        Assert.assertNotNull(restoredFire);
        Assert.assertEquals(7, restoredFire.volume);
        Assert.assertEquals(7, restoredFire.cur[blobPos]);
        Assert.assertTrue("The restored Blob must have a valid local Actor ID", restoredFire.id() > 0);
        Assert.assertSame(restoredFire, Actor.findById(restoredFire.id()));
        Assert.assertEquals(6.5f, restoredFire.cooldown(), 0.25f);
        Assert.assertNull(level.heaps.get(stalePos));
        Assert.assertNull(level.traps.get(stalePos));
        Assert.assertNull(level.plants.get(stalePos));
        Assert.assertFalse(level.blobs.containsKey(ToxicGas.class));
        Assert.assertNull(Actor.findById(staleGas.id()));

        Assert.assertTrue("A second apply must not duplicate native heaps/traps/plants/blobs",
                WorldSnapshot.restoreWorld(snapshot));
        Assert.assertEquals(4, level.heaps.keyArray().length);
        Assert.assertEquals(1, level.traps.keyArray().length);
        Assert.assertEquals(1, level.plants.keyArray().length);
        Assert.assertEquals(1, level.blobs.size());
        Assert.assertEquals(2, level.heaps.get(heapPos).items.size());
        Assert.assertEquals(1, level.heaps.get(heapPos + 3).items.size());
        Assert.assertTrue(level.heaps.get(heapPos + 3).items.getFirst() instanceof LostBackpack);
        Assert.assertEquals("phase8-lost-backpack-item-0001",
                level.heaps.get(heapPos + 3).items.getFirst().multiplayerItemId());
        Assert.assertTrue(level.heaps.get(heapPos).items.getFirst() instanceof Ankh);
        Assert.assertTrue(level.heaps.get(heapPos).items.getLast().getClass() == Item.class);
        Blob restoredFireAgain = level.blobs.get(Fire.class);
        Assert.assertNotNull(restoredFireAgain);
        Assert.assertEquals(7, restoredFireAgain.volume);
        Assert.assertEquals(7, restoredFireAgain.cur[blobPos]);
        Assert.assertEquals(6.5f, restoredFireAgain.cooldown(), 0.25f);
        Assert.assertSame(restoredFireAgain, Actor.findById(restoredFireAgain.id()));
    }

    @Test
    public void nativeHeroTimedBuffRestorePreservesBundleAndDoesNotResurrectExpiredEffects() {
        Haste active = Buff.affect(hero, Haste.class, Haste.DURATION);
        Assert.assertNotNull(active);
        active.restoreMultiplayerCooldown(7.25f);
        String activeHeroState = SPDLevelSnapshot.currentHeroStateJson(hero);
        float expectedCooldown = active.cooldown();

        active.detach();
        Assert.assertNull(hero.buff(Haste.class));
        WorldSnapshot.restoreRemoteHeroState(hero, activeHeroState);
        Haste restored = hero.buff(Haste.class);
        Assert.assertNotNull("The authoritative native timed buff must be restored", restored);
        Assert.assertEquals("The native remaining duration must survive snapshot restoration",
                expectedCooldown, restored.cooldown(), 0.02f);
        int hasteCount = 0;
        for (Buff buff : hero.buffs()) if (buff instanceof Haste) hasteCount++;
        Assert.assertEquals("Only one Haste instance may be attached after restoration", 1, hasteCount);

        restored.detach();
        String expiredHeroState = SPDLevelSnapshot.currentHeroStateJson(hero);
        Assert.assertNull(hero.buff(Haste.class));
        Buff.affect(hero, Haste.class, Haste.DURATION);
        Assert.assertNotNull("The fixture must contain a stale local effect before reconciliation", hero.buff(Haste.class));
        WorldSnapshot.restoreRemoteHeroState(hero, expiredHeroState);
        Assert.assertNull("An effect absent from the trusted snapshot must not be resurrected",
                hero.buff(Haste.class));
        WorldSnapshot.restoreRemoteHeroState(hero, expiredHeroState);
        Assert.assertNull("Repeated restoration of the expired state remains idempotent", hero.buff(Haste.class));
    }


    @Test
    public void nativeMobTimedBuffRestorePreservesConcurrentCooldownsAndDoesNotResurrectExpiredEffects() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("native-mob-timed-buff-restore", "client-publisher", new TestTransport());
        Rat mob = addRat(hero.pos + 1, 17);
        String entityId = "native-mob-timed-buff-0001";
        manager.registerServerEntityId(mob.id(), entityId);

        Haste activeHaste = Buff.affect(mob, Haste.class, Haste.DURATION);
        Weakness activeWeakness = Buff.affect(mob, Weakness.class, Weakness.DURATION);
        Assert.assertNotNull(activeHaste);
        Assert.assertNotNull(activeWeakness);
        activeHaste.restoreMultiplayerCooldown(3.75f);
        activeWeakness.restoreMultiplayerCooldown(5.25f);
        float expectedHasteCooldown = activeHaste.cooldown();
        float expectedWeaknessCooldown = activeWeakness.cooldown();
        WorldSnapshot activeSnapshot = makeSnapshotWithMob(1L, mob, entityId);

        activeHaste.detach();
        activeWeakness.detach();
        Assert.assertNull(mob.buff(Haste.class));
        Assert.assertNull(mob.buff(Weakness.class));
        Assert.assertTrue("The authoritative Mob snapshot must restore every concurrent native timed effect",
                WorldSnapshot.restoreWorld(activeSnapshot));
        Mob restoredMob = findMobByServerId(manager, entityId);
        Assert.assertNotNull(restoredMob);
        Haste restoredHaste = restoredMob.buff(Haste.class);
        Weakness restoredWeakness = restoredMob.buff(Weakness.class);
        Assert.assertNotNull("The Mob's Haste effect must survive reconstruction", restoredHaste);
        Assert.assertNotNull("The Mob's concurrent Weakness effect must survive reconstruction", restoredWeakness);
        Assert.assertEquals(expectedHasteCooldown, restoredHaste.cooldown(), 0.02f);
        Assert.assertEquals(expectedWeaknessCooldown, restoredWeakness.cooldown(), 0.02f);
        int hasteCount = 0, weaknessCount = 0;
        for (Buff buff : restoredMob.buffs()) {
            if (buff instanceof Haste) hasteCount++;
            if (buff instanceof Weakness) weaknessCount++;
        }
        Assert.assertEquals("Haste must not be duplicated by full snapshot restoration", 1, hasteCount);
        Assert.assertEquals("Weakness must not be duplicated by full snapshot restoration", 1, weaknessCount);

        Assert.assertTrue("Reapplying the same concurrent snapshot must remain idempotent",
                WorldSnapshot.restoreWorld(activeSnapshot));
        restoredHaste = restoredMob.buff(Haste.class);
        restoredWeakness = restoredMob.buff(Weakness.class);
        Assert.assertNotNull(restoredHaste);
        Assert.assertNotNull(restoredWeakness);
        Assert.assertEquals(expectedHasteCooldown, restoredHaste.cooldown(), 0.02f);
        Assert.assertEquals(expectedWeaknessCooldown, restoredWeakness.cooldown(), 0.02f);
        hasteCount = 0;
        weaknessCount = 0;
        for (Buff buff : restoredMob.buffs()) {
            if (buff instanceof Haste) hasteCount++;
            if (buff instanceof Weakness) weaknessCount++;
        }
        Assert.assertEquals(1, hasteCount);
        Assert.assertEquals(1, weaknessCount);

        restoredHaste.detach();
        restoredWeakness.detach();
        Assert.assertNull(restoredMob.buff(Haste.class));
        Assert.assertNull(restoredMob.buff(Weakness.class));
        WorldSnapshot expiredSnapshot = makeSnapshotWithMob(2L, restoredMob, entityId);
        Buff.affect(restoredMob, Haste.class, Haste.DURATION);
        Buff.affect(restoredMob, Weakness.class, Weakness.DURATION);
        Assert.assertNotNull(restoredMob.buff(Haste.class));
        Assert.assertNotNull(restoredMob.buff(Weakness.class));
        Assert.assertTrue("A snapshot with both effects expired must remove stale local replicas",
                WorldSnapshot.restoreWorld(expiredSnapshot));
        Assert.assertNull("Expired Haste must not be resurrected", restoredMob.buff(Haste.class));
        Assert.assertNull("Expired Weakness must not be resurrected", restoredMob.buff(Weakness.class));
        Assert.assertTrue(WorldSnapshot.restoreWorld(expiredSnapshot));
        Assert.assertNull("Repeated restore must keep expired Haste absent", restoredMob.buff(Haste.class));
        Assert.assertNull("Repeated restore must keep expired Weakness absent", restoredMob.buff(Weakness.class));
    }

    @Test
    public void localHeroSnapshotRestoresRunProgressDroppedItemsAndInventoryIdempotently() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("phase8-run-progress-reconnect", "phase8-run-progress-player", new TestTransport());
        // Reset process-global slots because headless JVM tests share one native QuickSlot.
        Dungeon.quickslot.reset();

        Notes.reset();
        Assert.assertTrue(Notes.add(Notes.Landmark.GHOST, Dungeon.depth));
        Bundle ghostQuestNode = new Bundle();
        ghostQuestNode.put("spawned", true);
        ghostQuestNode.put("type", 1);
        ghostQuestNode.put("given", true);
        ghostQuestNode.put("depth", Dungeon.depth);
        ghostQuestNode.put("processed", true);
        Bundle ghostQuestState = new Bundle();
        ghostQuestState.put("sadGhost", ghostQuestNode);
        Ghost.Quest.restoreFromBundle(ghostQuestState);
        Imp.Quest.reset();

        // These static native SPD systems affect future run rewards and item generation.
        Ring.initGems();
        SpecialRoom.initForRun();
        SecretRoom.initForRun();
        Dungeon.chapters = new HashSet<>();
        Dungeon.chapters.add(2);
        Dungeon.generatedLevels.clear();
        Dungeon.generatedLevels.add(1);
        Dungeon.droppedItems = new SparseArray<>();

        Statistics.goldCollected = 37;
        Statistics.enemiesSlain = 9;
        Statistics.ankhsUsed = 2;
        Dungeon.LimitedDrops.UPGRADE_SCROLLS.count = 2;
        Bundle catalogState = new Bundle();
        catalogState.put("catalog_classes", new Class[]{PotionOfHealing.class});
        catalogState.put("catalog_seen", new boolean[]{true});
        catalogState.put("catalog_uses", new int[]{2});
        Catalog.restoreMultiplayer(catalogState);

        Item carriedStack = new Item();
        carriedStack.stackable = true;
        carriedStack.quantity(4);
        carriedStack.setMultiplayerItemId("phase8-carried-stack-0001");
        hero.belongings.backpack.items.add(carriedStack);
        Dungeon.quickslot.setSlot(0, carriedStack);

        Dagger equippedWeapon = new Dagger();
        equippedWeapon.setMultiplayerItemId("phase8-equipped-dagger-0001");
        equippedWeapon.level(2);
        equippedWeapon.levelKnown = true;
        equippedWeapon.cursed = true;
        equippedWeapon.cursedKnown = true;
        hero.belongings.weapon = equippedWeapon;

        Bag nestedBag = new Bag();
        nestedBag.setMultiplayerItemId("phase8-nested-bag-0001");
        Item nestedBagItem = new Item();
        nestedBagItem.setMultiplayerItemId("phase8-nested-item-0001");
        nestedBag.items.add(nestedBagItem);
        hero.belongings.backpack.items.add(nestedBag);
        Dungeon.quickslot.setSlot(1, nestedBagItem);

        // Zero-quantity quickslot placeholders are part of the run state too; they must not
        // become phantom owned items or disappear after reconnect.
        Item emptyPlaceholder = new Item();
        emptyPlaceholder.quantity(0);
        emptyPlaceholder.setMultiplayerItemId("phase8-quickslot-placeholder-0001");
        Dungeon.quickslot.setSlot(2, emptyPlaceholder);

        CorpseDust questItem = new CorpseDust();
        questItem.setMultiplayerItemId("phase8-corpse-dust-0001");
        hero.belongings.backpack.items.add(questItem);

        Item pendingDrop = new Item();
        pendingDrop.setMultiplayerItemId("phase8-pending-drop-0001");
        ArrayList<Item> pendingDrops = new ArrayList<>();
        pendingDrops.add(pendingDrop);
        Dungeon.droppedItems.put(3, pendingDrops);

        WorldSnapshot authoritativeSnapshot = makeSnapshotWithMob(1L, null, null);
        String encodedHero = authoritativeSnapshot.playerStateJson.get(manager.getLocalPlayerId());
        JsonValue encodedRoot = new JsonReader().parse(encodedHero);
        JsonValue runProgress = encodedRoot.get("runProgressBundle");
        Assert.assertNotNull("The local Hero snapshot must include native run progress", runProgress);
        Assert.assertTrue(MultiplayerRunProgress.isValid(runProgress.asString()));
        Assert.assertTrue("The native journal must be part of the saved Hero state",
                encodedRoot.getString("notesBundle").length() > 0);
        Assert.assertTrue("The native NPC quest flags must be part of the saved Hero state",
                encodedRoot.getString("questStateBundle").length() > 0);
        Assert.assertTrue("Run progress is bounded before transport",
                runProgress.asString().length() <= MultiplayerRunProgress.MAX_ENCODED_LENGTH);
        Bundle staleImpNode = new Bundle();
        staleImpNode.put("spawned", true);
        staleImpNode.put("alternative", true);
        staleImpNode.put("given", true);
        staleImpNode.put("completed", true);
        Bundle staleImpState = new Bundle();
        staleImpState.put("demon", staleImpNode);
        Imp.Quest.restoreFromBundle(staleImpState);
        Assert.assertTrue(Imp.Quest.isCompleted());

        String quickslotsJson = encodedRoot.getString("quickslotsJson");
        System.out.println("PHASE8_QUICKSLOTS_JSON=" + quickslotsJson);
        JsonValue quickslotArray = new JsonReader().parse(quickslotsJson);
        Assert.assertEquals("The snapshot contains all three native quickslot references", 3, quickslotArray.size);
        Assert.assertNotNull(quickslotArray.get(0).get("serializedBundle"));
        Assert.assertNotNull(quickslotArray.get(1).get("serializedBundle"));
        Assert.assertEquals(0, quickslotArray.get(2).getInt("quantity"));

        // Simulate reconnect after live static data and local native objects have been lost.
        Statistics.goldCollected = 0;
        Statistics.enemiesSlain = 0;
        Statistics.ankhsUsed = 0;
        Dungeon.LimitedDrops.UPGRADE_SCROLLS.count = 0;
        Bundle staleCatalogState = new Bundle();
        staleCatalogState.put("catalog_classes", new Class[]{PotionOfHealing.class, ScrollOfIdentify.class});
        staleCatalogState.put("catalog_seen", new boolean[]{true, true});
        staleCatalogState.put("catalog_uses", new int[]{2, 1});
        Catalog.restoreMultiplayer(staleCatalogState);
        Dungeon.chapters.clear();
        Dungeon.generatedLevels.clear();
        Dungeon.droppedItems = new SparseArray<>();
        Notes.reset();
        Ghost.Quest.reset();
        hero.belongings.backpack.items.clear();
        hero.belongings.weapon = null;
        Dungeon.quickslot.reset();

        Assert.assertTrue("The authoritative full-world snapshot must restore",
                WorldSnapshot.restoreWorld(authoritativeSnapshot));
        Assert.assertTrue("Reapplying the same full-world snapshot must remain idempotent",
                WorldSnapshot.restoreWorld(authoritativeSnapshot));

        Assert.assertEquals("Statistics are restored exactly, not incremented twice", 37, Statistics.goldCollected);
        Assert.assertEquals(9, Statistics.enemiesSlain);
        Assert.assertEquals(2, Statistics.ankhsUsed);
        Assert.assertEquals(2, Dungeon.LimitedDrops.UPGRADE_SCROLLS.count);
        Assert.assertTrue(Catalog.isSeen(PotionOfHealing.class));
        Assert.assertEquals(2, Catalog.useCount(PotionOfHealing.class));
        Assert.assertFalse("A stale prior-run item must not remain identified",
                Catalog.isSeen(ScrollOfIdentify.class));
        Assert.assertEquals(0, Catalog.useCount(ScrollOfIdentify.class));
        Assert.assertTrue(Dungeon.chapters.contains(2));
        Assert.assertTrue(Dungeon.generatedLevels.contains(1));
        Assert.assertEquals(1, Dungeon.droppedItems.get(3).size());
        Assert.assertEquals("phase8-pending-drop-0001",
                Dungeon.droppedItems.get(3).get(0).multiplayerItemId());
        Assert.assertTrue("The journal must be restored from the authoritative snapshot",
                Notes.contains(Notes.Landmark.GHOST, Dungeon.depth));
        Assert.assertTrue("NPC quest completion flags must survive reconnect and repeated resync",
                Ghost.Quest.processed());
        Assert.assertFalse("A quest absent from the saved run must not remain completed after restore",
                Imp.Quest.isCompleted());
        Assert.assertNull("A stale unearned Imp reward must not survive resynchronization", Imp.Quest.reward);

        int carriedCount = 0;
        Item restoredStack = null;
        for (Item item : hero.belongings.getAllItems(Item.class)) {
            if ("phase8-carried-stack-0001".equals(item.multiplayerItemId())) {
                carriedCount++;
                restoredStack = item;
            }
        }
        Assert.assertEquals("Repeated restoration must not duplicate a carried item", 1, carriedCount);
        Assert.assertNotNull(restoredStack);
        Assert.assertEquals(4, restoredStack.quantity());
        Assert.assertSame("Quickslots must point at the restored owned instance",
                restoredStack, Dungeon.quickslot.getItem(0));
        Assert.assertNotNull("The native equipped weapon must be restored", hero.belongings.weapon);
        Assert.assertEquals("phase8-equipped-dagger-0001", hero.belongings.weapon.multiplayerItemId());
        Assert.assertEquals(2, hero.belongings.weapon.level());
        Assert.assertTrue(hero.belongings.weapon.cursed);
        Assert.assertTrue(hero.belongings.weapon.cursedKnown);

        Bag restoredNestedBag = null;
        CorpseDust restoredQuestItem = null;
        for (Item item : hero.belongings.backpack.items) {
            if (item instanceof Bag && !(item instanceof com.shatteredpixel.shatteredpixeldungeon.actors.hero.Belongings.Backpack)) {
                restoredNestedBag = (Bag)item;
            }
            if (item instanceof CorpseDust) restoredQuestItem = (CorpseDust)item;
        }
        Assert.assertNotNull("Nested inventory containers must be restored", restoredNestedBag);
        Assert.assertEquals("phase8-nested-bag-0001", restoredNestedBag.multiplayerItemId());
        StringBuilder nestedItemsDiagnostic = new StringBuilder();
        for (Item item : restoredNestedBag.items) {
            if (nestedItemsDiagnostic.length() > 0) nestedItemsDiagnostic.append(" | ");
            nestedItemsDiagnostic.append(item.getClass().getName()).append("#")
                    .append(item.multiplayerItemId()).append(" x").append(item.quantity());
        }
        System.out.println("PHASE8_NESTED_BAG_ITEMS=" + nestedItemsDiagnostic);
        Assert.assertEquals("Nested bag contents must match its exact native bundle: " + nestedItemsDiagnostic,
                1, restoredNestedBag.items.size());
        Item restoredNestedItem = restoredNestedBag.items.get(0);
        Assert.assertEquals("phase8-nested-item-0001", restoredNestedItem.multiplayerItemId());
        Assert.assertSame("Quickslots must rebind to the nested restored item",
                restoredNestedItem, Dungeon.quickslot.getItem(1));
        Item restoredPlaceholder = Dungeon.quickslot.getItem(2);
        Assert.assertNotNull("Empty quickslot placeholders must survive reconnect", restoredPlaceholder);
        Assert.assertEquals("phase8-quickslot-placeholder-0001", restoredPlaceholder.multiplayerItemId());
        Assert.assertEquals(0, restoredPlaceholder.quantity());
        Assert.assertNotNull("Quest items must remain in the player's inventory", restoredQuestItem);
        Assert.assertEquals("phase8-corpse-dust-0001", restoredQuestItem.multiplayerItemId());
    }

    @Test
    public void runProgressBundleRejectsMalformedOrUnboundedNativeDataBeforeRestore() {
        Assert.assertFalse(MultiplayerRunProgress.isValid(""));
        Assert.assertFalse(MultiplayerRunProgress.isValid("not-a-native-bundle"));
        Assert.assertFalse(MultiplayerRunProgress.isValid(
                "x".repeat(MultiplayerRunProgress.MAX_ENCODED_LENGTH + 1)));

        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("phase8-invalid-run-state", "phase8-invalid-run-state-player", new TestTransport());
        Rat liveMob = addRat(hero.pos + 1, 7);
        WorldSnapshot snapshot = makeSnapshotWithMob(2L, null, null);

        Bundle combat = new Bundle();
        hero.storeInBundle(combat);
        Bundle inventory = new Bundle();
        hero.belongings.storeInBundle(inventory);
        Bundle invalidHeroState = new Bundle();
        invalidHeroState.put("combatBundle", combat.toString());
        invalidHeroState.put("inventoryBundle", inventory.toString());
        invalidHeroState.put("hp", hero.HP);
        invalidHeroState.put("ht", hero.HT);
        invalidHeroState.put("pos", hero.pos);
        invalidHeroState.put("shielding", hero.shielding());
        invalidHeroState.put("cooldown", Math.max(0f, hero.cooldown()));
        invalidHeroState.put("buffCount", 0);
        invalidHeroState.put("runProgressBundle", "not-a-native-bundle");
        snapshot.playerStateJson.put(manager.getLocalPlayerId(), invalidHeroState.toString());

        Assert.assertFalse("An invalid run-progress bundle must fail snapshot preflight",
                WorldSnapshot.validateForRestore(snapshot));
        Assert.assertFalse("A malformed run must not partially mutate the live world",
                WorldSnapshot.restoreWorld(snapshot));
        Bundle invalidJournalState = new Bundle();
        invalidJournalState.put("combatBundle", combat.toString());
        invalidJournalState.put("inventoryBundle", inventory.toString());
        invalidJournalState.put("hp", hero.HP);
        invalidJournalState.put("ht", hero.HT);
        invalidJournalState.put("pos", hero.pos);
        invalidJournalState.put("shielding", hero.shielding());
        invalidJournalState.put("cooldown", Math.max(0f, hero.cooldown()));
        invalidJournalState.put("buffCount", 0);
        invalidJournalState.put("runProgressBundle", MultiplayerRunProgress.store());
        invalidJournalState.put("notesBundle", "not-a-native-bundle");
        snapshot.playerStateJson.put(manager.getLocalPlayerId(), invalidJournalState.toString());
        Assert.assertFalse("Malformed native journal data must fail preflight",
                WorldSnapshot.validateForRestore(snapshot));
        Assert.assertFalse("Malformed journal data must not be partially applied",
                WorldSnapshot.restoreWorld(snapshot));
        Assert.assertTrue("The live Mob must remain after preflight rejection", level.mobs.contains(liveMob));
        Assert.assertSame(liveMob, Actor.findById(liveMob.id()));
        Assert.assertEquals(20, hero.HP);
    }

    @Test
    public void originalNativeHeroAttackAppliesRealHitAndDamage() {
        hero.invisible = 1;
        DeterministicRat target = addDeterministicRat(hero.pos + 1, 100);
        target.defenseSkill = 2;

        boolean hit = runNativeAttack(() -> hero.attack(target));

        Assert.assertTrue("The native invisible/surprise hit must hit deterministically", hit);
        Assert.assertTrue("The native attack must lower target HP", target.HP < 100);
        Assert.assertEquals("Ordinary damage must not change max HP", 100, target.HT);
        Assert.assertEquals("Attacking a mob must not damage the attacker", 20, hero.HP);
    }

    @Test
    public void originalNativeHeroAttackPreservesAnActualMiss() {
        hero.invisible = 0;
        EvasiveRat target = addEvasiveRat(hero.pos + 1, 100);

        boolean hit = hero.attack(target);

        Assert.assertFalse("Native infinite evasion must cause a miss", hit);
        Assert.assertEquals("A miss must not lower HP", 100, target.HP);
        Assert.assertEquals("A miss must not change HT", 100, target.HT);
    }

    @Test
    public void originalNativeZeroDamageHitPreservesHpAndMaxHp() {
        hero.invisible = 1;
        ZeroDamageRat target = addZeroDamageRat(hero.pos + 1, 100);

        boolean hit = runNativeAttack(() -> hero.attack(target));

        Assert.assertTrue("The native attack can hit even when native defense reduces damage to zero", hit);
        Assert.assertEquals(100, target.HP);
        Assert.assertEquals(100, target.HT);
    }

    @Test
    public void publisherAttackReplicatesNativeShieldOnlyHit() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-shield-only", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"shield-only-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertTrue(manager.isLevelPublisher());

        hero.invisible = 1;
        DeterministicRat target = addDeterministicRat(hero.pos + 1, 100);
        target.defenseSkill = 0;
        manager.registerServerEntityId(target.id(), "native-shielded-mob-0001");
        Barrier barrier = Buff.affect(target, Barrier.class);
        Assert.assertNotNull("The target must receive its real native shield buff", barrier);
        barrier.setShield(40);
        int hpBefore = target.HP;
        Assert.assertEquals(40, target.shielding());

        boolean hit = runNativeAttack(() -> hero.attack(target));

        Assert.assertTrue("The attack is a native hit even though the shield absorbs all HP damage", hit);
        Assert.assertEquals("Shield-only damage must not be incorrectly subtracted from HP", hpBefore, target.HP);
        Assert.assertEquals(100, target.HT);
        Assert.assertTrue("The native damage pipeline must consume part of the Barrier", target.shielding() < 40);
        NetworkMessage attack = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"ATTACK\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("A shield-only hit must still publish its native combat outcome", attack);
        JsonValue data = new JsonReader().parse(attack.payloadJson).get("data");
        Assert.assertTrue(data.getBoolean("engineHit"));
        Assert.assertEquals(0, data.getInt("damage"));
        Assert.assertEquals(hpBefore, data.getInt("targetHp"));
        Assert.assertEquals(40, data.getInt("targetShieldBefore"));
        Assert.assertEquals(target.shielding(), data.getInt("targetShieldAfter"));
        Assert.assertNotEquals("[]", data.getString("targetBuffs"));
    }

    @Test
    public void originalNativeDefensiveRetaliationUsesTheRealHeroDamagePipeline() {
        hero.invisible = 1;
        RetaliatingRat target = addRetaliatingRat(hero.pos + 1, 100);

        boolean hit = runNativeAttack(() -> hero.attack(target));

        Assert.assertTrue(hit);
        Assert.assertTrue("The primary native hit must damage its target", target.HP < 100);
        Assert.assertTrue("A defensive retaliation must be applied to the actual attacking Hero", hero.HP < 20);
        Assert.assertEquals(20, hero.HT);
    }

    @Test
    public void publisherAttackIncludesNativeRetaliationInAttackerPostState() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-attacker-retaliation", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"retaliation-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertTrue(manager.isLevelPublisher());

        hero.invisible = 1;
        RetaliatingRat target = addRetaliatingRat(hero.pos + 1, 100);
        manager.registerServerEntityId(target.id(), "native-retaliating-mob-0001");
        int hpBefore = hero.HP;

        boolean hit = runNativeAttack(() -> hero.attack(target));

        Assert.assertTrue("The real native attack must trigger the defender's retaliation", hit);
        Assert.assertTrue("Retaliation must run through native Hero.damage", hero.HP < hpBefore);
        NetworkMessage attack = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"ATTACK\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The native attack result must be sent after all defense procs", attack);
        JsonValue envelope = new JsonReader().parse(attack.payloadJson);
        JsonValue data = envelope.get("data");
        Assert.assertEquals(hpBefore,
                new JsonReader().parse(data.getString("attackerStateBefore")).getInt("hp"));
        JsonValue afterState = new JsonReader().parse(envelope.getString("heroStateJson"));
        Assert.assertEquals("The post-state must include native retaliation damage", hero.HP, afterState.getInt("hp"));
        Assert.assertTrue(afterState.getInt("hp") < hpBefore);
        Assert.assertFalse("Retaliation inside Hero.attack must be part of the attack snapshot, not queued as a future Mob turn",
                target.flushMultiplayerHeroDamageReport(1f));
    }

    @Test
    public void publisherBlessedAnkhRevivalPublishesTheExactNativePostState() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-blessed-ankh", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"ankh-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertTrue(manager.isLevelPublisher());

        hero.HP = 3;
        Ankh ankh = new Ankh();
        ankh.bless();
        hero.belongings.backpack.items.add(ankh);

        hero.damage(100, new Object());

        Assert.assertEquals("A blessed Ankh must preserve the native quarter-health revival", 5, hero.HP);
        Assert.assertFalse("The native revival must consume exactly the blessed Ankh",
                hero.belongings.backpack.items.contains(ankh));
        NetworkMessage revive = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"REVIVE\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The native blessed-Ankh outcome must be sent to the room authority", revive);
        JsonValue data = new JsonReader().parse(revive.payloadJson).get("data");
        Assert.assertEquals(3, data.getInt("targetHpBefore"));
        Assert.assertEquals(5, data.getInt("targetHp"));
        Assert.assertEquals(1, data.getInt("ankhCountBefore"));
        Assert.assertEquals(0, data.getInt("ankhCountAfter"));
        Assert.assertEquals(1, data.getInt("blessedAnkhCountBefore"));
        Assert.assertEquals(0, data.getInt("blessedAnkhCountAfter"));
    }

    @Test
    public void delegatedNativeMobKillAwardsExperienceToTheRemoteAttacker() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-delegated-xp", "client-publisher", transport);

        RemoteHero remoteHero = new RemoteHero();
        remoteHero.heroClass = HeroClass.WARRIOR;
        Talent.initClassTalents(remoteHero);
        remoteHero.pos = hero.pos + level.width() + 1;
        remoteHero.HP = remoteHero.HT = 20;
        remoteHero.invisible = 1;
        remoteHero.damageInterrupt = false;
        Actor.add(remoteHero);

        RemotePlayer remoteAttacker = new RemotePlayer("client-attacker", "Attacker", "WARRIOR");
        remoteAttacker.heroInstance = remoteHero;
        remoteAttacker.hp = remoteHero.HP;
        remoteAttacker.ht = remoteHero.HT;
        remoteAttacker.pos = remoteHero.pos;
        manager.addRemotePlayer(remoteAttacker);

        ExperienceRat target = addMob(new ExperienceRat(), remoteHero.pos + 1, 1);
        // Keep the kill log off the headless UI path; this test exercises combat/rewards, not i18n resources.
        level.heroFOV[target.pos] = true;
        target.defenseSkill = 0;
        int publisherExpBefore = hero.exp;
        int attackerExpBefore = remoteHero.exp;

        manager.beginAuthorityCombat("native-delegated-xp-0001");
        boolean hit;
        try {
            hit = runNativeAttack(() -> remoteHero.attack(target));
        } finally {
            manager.endAuthorityCombat();
        }

        Assert.assertTrue("The delegated native attack must hit", hit);
        Assert.assertFalse("The native mob must be killed", target.isAlive());
        NetworkMessage authorityReport = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("SYNC_MOB_STATE"))
                .findFirst().orElse(null);
        Assert.assertNotNull("RemoteHero must serialize the native publisher combat result", authorityReport);
        JsonValue authorityData = new JsonReader().parse(authorityReport.payloadJson).get("data");
        Assert.assertNotNull("The native combat result must include attackerPos", authorityData.get("attackerPos"));
        Assert.assertEquals("attackerPos must come from the actual RemoteHero native pre-state",
                remoteHero.pos, authorityData.getInt("attackerPos"));
        Assert.assertEquals("The serialized attacker identity must be the delegated remote player",
                "client-attacker", authorityData.getString("attackerId"));
        Assert.assertTrue("The actual remote attacker must receive native XP", remoteHero.exp > attackerExpBefore);
        Assert.assertEquals("The publisher must not receive another player's kill XP",
                publisherExpBefore, hero.exp);
        Assert.assertNull("The native attacker context must be cleared after the action",
                Hero.getNativeAttackSource());
    }

    @Test
    public void originalNativeMobAttackUsesTheHeroDamagePipeline() {
        hero.invisible = 0;
        Rat attacker = addRat(hero.pos + 1, 8);
        attacker.invisible = 1;

        boolean hit = runNativeAttack(() -> attacker.attack(hero));

        Assert.assertTrue("The native invisible mob attack must hit", hit);
        Assert.assertTrue("Native Mob.attack -> Hero.damage must apply damage", hero.HP < 20);
        Assert.assertEquals(20, hero.HT);
    }


    @Test
    public void nonPublisherDoesNotApplyPeriodicMobDamageOptimistically() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-non-publisher-periodic", "client-peer", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-peer\",\"sessionToken\":\"periodic-peer-token\","
                        + "\"isLevelPublisher\":false,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertFalse(manager.isLevelPublisher());

        Rat target = addRat(hero.pos + 1, 20);
        int hpBefore = target.HP;
        target.damage(4, new PeriodicDamageBuff());

        Assert.assertEquals("Only the publisher may apply shared periodic mob HP changes", hpBefore, target.HP);
        Assert.assertFalse("A non-publisher must not publish an untrusted periodic delta",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_MOB_STATE\"")));
    }

    @Test
    public void nonPublisherPoisonLifeLinkTickRejectsAndResyncsWithoutApplyingMobDamage() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-non-publisher-poison-lifelink", "client-peer", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-peer\",\"sessionToken\":\"poison-life-link-peer-token\","
                        + "\"isLevelPublisher\":false,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertFalse(manager.isLevelPublisher());

        Rat linked = addRat(hero.pos + 1, 20);
        manager.registerServerEntityId(linked.id(), "nonpublisher-poison-linked-mob-0001");
        LifeLink link = Buff.prolong(hero, LifeLink.class, 10f);
        link.object = linked.id();
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(9f);
        int heroHpBefore = hero.HP;
        int mobHpBefore = linked.HP;

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull(capture);
        Assert.assertTrue(poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertEquals("A non-publisher must not apply the shared Mob's LifeLink damage locally",
                mobHpBefore, linked.HP);
        Assert.assertEquals("The local native prediction splits Poison damage before the server rejects it",
                heroHpBefore - 2, hero.HP);
        NetworkMessage tick = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_HERO_STATE\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The unsupported non-publisher tick must reach the server for fail-closed validation", tick);
        JsonValue data = new JsonReader().parse(tick.payloadJson).get("data");
        Assert.assertEquals("BUFF_TICK", data.getString("sourceType", ""));
        Assert.assertEquals("com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison",
                data.getString("buffClass", ""));
        JsonValue secondary = new JsonReader().parse(data.getString("secondaryMobDeltas", ""));
        Assert.assertNotNull(secondary);
        Assert.assertTrue(secondary.getBoolean("complete", false));
        Assert.assertEquals("The non-publisher cannot report a Mob HP mutation", 0,
                secondary.get("deltas").size);

        NetworkMessage rejected = new NetworkMessage();
        rejected.messageType = MessageType.ERROR;
        rejected.requestId = tick.requestId;
        rejected.sequence = 1L;
        rejected.payloadJson = "{\"error\":\"BUFF_TICK_MOB_AUTHORITY_REQUIRED\"}";
        manager.onMessageReceived(rejected);
        Assert.assertTrue("Rejecting the Hero Buff tick must request a full authoritative snapshot",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }

    @Test
    public void rejectedNonPublisherPoisonLifeLinkTickRestoresHeroBuffsAndMobFromFullSnapshot() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-non-publisher-poison-snapshot", "client-peer", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-peer\",\"sessionToken\":\"poison-snapshot-token\","
                        + "\"isLevelPublisher\":false,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertFalse(manager.isLevelPublisher());

        Rat linked = addRat(hero.pos + 1, 20);
        String linkedEntityId = "nonpublisher-poison-snapshot-mob-0001";
        manager.registerServerEntityId(linked.id(), linkedEntityId);
        LifeLink lifeLink = Buff.prolong(hero, LifeLink.class, 10f);
        lifeLink.object = linked.id();
        Poison poison = Buff.affect(hero, Poison.class);
        poison.set(9f);

        int authoritativeHeroHp = hero.HP;
        int authoritativeMobHp = linked.HP;
        String authoritativeHeroStateJson = SPDLevelSnapshot.currentHeroStateJson();
        JsonValue expectedPoison = findBuffState(authoritativeHeroStateJson, Poison.class.getName());
        JsonValue expectedLifeLink = findBuffState(authoritativeHeroStateJson, LifeLink.class.getName());
        Assert.assertNotNull(expectedPoison);
        Assert.assertNotNull(expectedLifeLink);
        float expectedPoisonLeft = expectedPoison.getFloat("left", -1f);
        float expectedPoisonActorTime = expectedPoison.getFloat("time", -1f);
        float expectedLifeLinkActorTime = expectedLifeLink.getFloat("time", -1f);

        NativeHeroBuffTickPublisher.TickCapture capture = NativeHeroBuffTickPublisher.capture(poison);
        Assert.assertNotNull(capture);
        Assert.assertTrue(poison.act());
        NativeHeroBuffTickPublisher.publish(capture);

        Assert.assertEquals("The optimistic non-publisher tick must not mutate the shared Mob",
                authoritativeMobHp, linked.HP);
        Assert.assertEquals("The rejected local prediction is visible until an authoritative snapshot arrives",
                authoritativeHeroHp - 2, hero.HP);

        NetworkMessage tick = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_HERO_STATE\""))
                .findFirst().orElse(null);
        Assert.assertNotNull(tick);
        NetworkMessage rejected = new NetworkMessage();
        rejected.messageType = MessageType.ERROR;
        rejected.requestId = tick.requestId;
        rejected.sequence = 1L;
        rejected.payloadJson = "{\"error\":\"BUFF_TICK_MOB_AUTHORITY_REQUIRED\"}";
        manager.onMessageReceived(rejected);

        Assert.assertTrue("A rejected Hero tick must request a full authoritative snapshot",
                transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        // Build the same full SNAPSHOT envelope the MatchRoom RESYNC path returns. The saved
        // player Hero state is the pre-tick authority; the level carries all native world rows.
        String levelJson = SPDLevelSnapshot.currentLevelJson();
        Assert.assertNotNull(levelJson);
        JsonValue levelData = new JsonReader().parse(levelJson);
        Assert.assertNotNull(levelData);
        JsonValue mobRows = levelData.get("mobs");
        Assert.assertNotNull(mobRows);
        String playersJson = "[{\"player_id\":\"client-peer\",\"class_name\":\"WARRIOR\","
                + "\"pos\":" + hero.pos + ",\"hp\":" + authoritativeHeroHp
                + ",\"ht\":" + hero.HT + ",\"state\":\"ALIVE\",\"hero_state_json\":"
                + new Json().toJson(authoritativeHeroStateJson) + "}]";
        String snapshotPayload = "{\"sequence\":1,\"seed\":123456,\"depth\":1,"
                + "\"gameMode\":\"COOP_DUNGEON\",\"players\":" + playersJson
                + ",\"mobs\":" + mobRows.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json)
                + ",\"events\":[],\"worldTime\":0,\"level\":" + levelJson + "}";

        JsonValue encodedSnapshot = new JsonReader().parse(snapshotPayload);
        JsonValue encodedLevel = encodedSnapshot == null ? null : encodedSnapshot.get("level");
        Assert.assertNotNull("The full RESYNC envelope must include the native level object", encodedLevel);
        Assert.assertEquals("Full native level schema must be version 1", 1, encodedLevel.getInt("schemaVersion", -1));
        Assert.assertEquals("Default branch zero must be explicitly serialized", 0, encodedLevel.getInt("branch", -1));
        Assert.assertNotNull("The default-valued lock flag must be explicitly serialized", encodedLevel.get("locked"));
        Assert.assertFalse(encodedLevel.getBoolean("locked", true));
        Assert.assertEquals("The first tile at position zero must not be omitted by prototype serialization",
                0, encodedLevel.get("tiles").get(0).getInt("pos", -1));
        for (String collection : new String[]{
                "tiles", "transitions", "heaps", "traps", "blobs", "plants", "mobs",
                "visitedPositions", "mappedPositions"
        }) {
            Assert.assertTrue("The full native level must include array " + collection,
                    encodedLevel.get(collection) != null && encodedLevel.get(collection).isArray());
        }
        Assert.assertTrue("The full native level must include restorable metadata",
                encodedLevel.getString("nativeLevelMetadataBundle", "").length() > 0);
        Assert.assertNotNull("The test must retain its live Dungeon level during snapshot application", Dungeon.level);
        JsonValue encodedLevelMobs = encodedLevel.get("mobs");
        for (JsonValue rootMob = encodedSnapshot.get("mobs").child; rootMob != null; rootMob = rootMob.next) {
            int rootMobId = rootMob.getInt("mobId", rootMob.getInt("mob_id", -1));
            boolean matchingNativeMob = false;
            for (JsonValue levelMob = encodedLevelMobs.child; levelMob != null; levelMob = levelMob.next) {
                if (levelMob.getInt("mobId", levelMob.getInt("mob_id", -1)) == rootMobId) {
                    matchingNativeMob = true;
                    break;
                }
            }
            Assert.assertTrue("Every live Mob row in the snapshot envelope must match a native Mob bundle: " + rootMobId,
                    matchingNativeMob);
        }
        JsonValue encodedPlayers = encodedSnapshot == null ? null : encodedSnapshot.get("players");
        Assert.assertNotNull("The RESYNC payload must include the player rows", encodedPlayers);
        Assert.assertTrue(encodedPlayers.isArray());
        Assert.assertEquals("client-peer", encodedPlayers.get(0).getString("player_id", ""));
        Assert.assertEquals("The root player row must carry the authoritative pre-tick HP",
                authoritativeHeroHp, encodedPlayers.get(0).getInt("hp", -1));
        Assert.assertEquals("The root player row must carry the exact pre-tick native Hero bundle",
                authoritativeHeroStateJson, encodedPlayers.get(0).getString("hero_state_json", ""));
        Assert.assertEquals("The manager must resolve the local player row by the session identity",
                "client-peer", manager.getLocalPlayerId());

        NetworkMessage snapshot = new NetworkMessage();
        snapshot.messageType = MessageType.SNAPSHOT;
        snapshot.senderId = "SERVER";
        snapshot.sequence = 1L;
        snapshot.payloadJson = snapshotPayload;
        manager.onMessageReceived(snapshot);

        // Snapshot parsing is transport-thread safe, but native state replacement is queued
        // onto the render thread. A second queued task acts as a FIFO completion barrier.
        CountDownLatch snapshotApplied = new CountDownLatch(1);
        Game.runOnRenderThread(snapshotApplied::countDown);
        Assert.assertTrue("The authoritative SNAPSHOT must finish applying on the render thread",
                snapshotApplied.await(5, TimeUnit.SECONDS));

        String restoreDiagnostic = WorldSnapshot.lastRestoreDiagnostic();
        Assert.assertTrue("The full authoritative snapshot must apply successfully: " + restoreDiagnostic,
                restoreDiagnostic.startsWith("applied sequence 1 "));
        Assert.assertTrue("The server snapshot must include the local player's pre-tick HP: " + restoreDiagnostic,
                restoreDiagnostic.contains("snapshotHp=" + authoritativeHeroHp));
        Assert.assertTrue("The restored local Hero must match the snapshot inside the apply callback: "
                        + restoreDiagnostic,
                restoreDiagnostic.contains("heroHp=" + authoritativeHeroHp));
        Assert.assertTrue("The authoritative Hero Bundle must be associated with the local player: "
                        + restoreDiagnostic,
                restoreDiagnostic.contains("hasHeroBundle=true"));
        Assert.assertEquals("The rejected Hero HP delta must be rolled back by the server snapshot",
                authoritativeHeroHp, hero.HP);
        Assert.assertEquals("The native Mob must remain at its authoritative pre-tick HP",
                authoritativeMobHp, linked.HP);
        Assert.assertSame("Stable entity reconciliation must keep the same native Mob actor",
                linked, findMobByServerId(manager, linkedEntityId));

        Poison restoredPoison = hero.buff(Poison.class);
        LifeLink restoredLifeLink = hero.buff(LifeLink.class);
        Assert.assertNotNull("The native Poison Buff must be restored from the authoritative Hero bundle", restoredPoison);
        Assert.assertNotNull("The native LifeLink Buff must be restored from the authoritative Hero bundle", restoredLifeLink);
        Assert.assertEquals("LifeLink must still reference the same local Mob Actor after full restoration",
                linked.id(), restoredLifeLink.object);

        String restoredHeroStateJson = SPDLevelSnapshot.currentHeroStateJson();
        JsonValue restoredPoisonState = findBuffState(restoredHeroStateJson, Poison.class.getName());
        JsonValue restoredLifeLinkState = findBuffState(restoredHeroStateJson, LifeLink.class.getName());
        Assert.assertNotNull(restoredPoisonState);
        Assert.assertNotNull(restoredLifeLinkState);
        Assert.assertEquals("Poison's remaining duration must not restart or consume a second tick",
                expectedPoisonLeft, restoredPoisonState.getFloat("left", -1f), 0.001f);
        Assert.assertEquals("Poison's native actor clock must be restored exactly",
                expectedPoisonActorTime, restoredPoisonState.getFloat("time", -1f), 0.001f);
        Assert.assertEquals("LifeLink's native expiry clock must be restored exactly",
                expectedLifeLinkActorTime, restoredLifeLinkState.getFloat("time", -1f), 0.001f);
        Assert.assertEquals("A successfully restored snapshot advances the accepted sequence",
                1L, manager.getLastSequence());
    }

    @Test
    public void publisherAppliesAndPublishesNativePeriodicMobDamage() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-publisher-periodic", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"periodic-publisher-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertTrue(manager.isLevelPublisher());

        Rat target = addRat(hero.pos + 1, 20);
        manager.registerServerEntityId(target.id(), "periodic-mob-entity-0001");
        int hpBefore = target.HP;
        target.damage(4, new PeriodicDamageBuff());

        Assert.assertTrue("The native publisher must apply the real periodic Mob.damage pipeline", target.HP < hpBefore);
        NetworkMessage report = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_MOB_STATE\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The publisher must persist the native periodic result", report);
        JsonValue data = new JsonReader().parse(report.payloadJson).get("data");
        Assert.assertEquals("periodic-mob-entity-0001", data.getString("entityId"));
        Assert.assertEquals(hpBefore, data.getInt("hpBefore"));
        Assert.assertEquals(target.HP, data.getInt("hpAfter"));
        Assert.assertEquals(20, data.getInt("htAfter"));
        Assert.assertEquals(target.pos, data.getInt("posAfter"));
        Assert.assertTrue(data.getBoolean("engineDamageResult"));
        Assert.assertTrue(data.getString("serializedBundleAfter").length() > 0);
    }

    private static final class PeriodicDamageBuff extends Buff {
    }

    @Test
    public void publisherMobAttackEmitsFullNativeMobToPlayerOutcome() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-publisher-mob-hit", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"native-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertTrue("The SESSION handshake must establish the mob combat publisher", manager.isLevelPublisher());

        Rat attacker = addRat(hero.pos + 1, 8);
        attacker.invisible = 1;
        String stableSourceId = "native-source-mob-0001";
        manager.registerServerEntityId(attacker.id(), stableSourceId);
        int hpBefore = hero.HP;

        boolean hit = runNativeAttack(() -> attacker.attack(hero));
        Assert.assertTrue("The native invisible mob attack must hit", hit);
        Assert.assertTrue("The original SPD Hero.damage pipeline must apply the hit", hero.HP < hpBefore);
        Assert.assertTrue("The mob must flush its queued native outcome after the simulated turn",
                attacker.flushMultiplayerHeroDamageReport(attacker.attackDelay()));

        NetworkMessage report = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_HERO_STATE\"")
                        && message.payloadJson.contains("\"sourceType\":\"MOB\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The publisher must submit a native mob-to-player outcome", report);
        JsonValue envelope = new JsonReader().parse(report.payloadJson);
        JsonValue data = envelope.get("data");
        Assert.assertNotNull(data);
        Assert.assertEquals(stableSourceId, data.getString("sourceEntityId"));
        Assert.assertEquals(hpBefore, data.getInt("targetHpBefore"));
        Assert.assertEquals(hero.HP, data.getInt("targetHp"));
        Assert.assertEquals(20, data.getInt("targetHt"));
        Assert.assertEquals(8, data.getInt("sourceMobHpBefore"));
        Assert.assertEquals(8, data.getInt("sourceMobHpAfter"));
        Assert.assertTrue(data.getBoolean("engineDamageResult"));
        Assert.assertTrue(data.getFloat("sourceActionCost") > 0f);
        Assert.assertTrue(data.getString("sourceMobBundleAfter").length() > 0);
        Assert.assertTrue(data.getString("targetBuffsBefore").length() > 0);
    }

    @Test
    public void targetOwnerExecutesRealNativePvpAttackAndReturnsPendingAuthorityResult() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-native-pvp", "client-defender", transport);

        hero.alignment = com.shatteredpixel.shatteredpixeldungeon.actors.Char.Alignment.ENEMY;
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero remoteHero =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero();
        remoteHero.heroClass = HeroClass.WARRIOR;
        Talent.initClassTalents(remoteHero);
        remoteHero.pos = hero.pos + 1;
        remoteHero.HP = remoteHero.HT = 20;
        remoteHero.invisible = 1;
        remoteHero.damageInterrupt = false;
        Actor.add(remoteHero);

        RemotePlayer remoteAttacker = new RemotePlayer("client-attacker", "Attacker", "WARRIOR");
        remoteAttacker.heroInstance = remoteHero;
        remoteAttacker.hp = remoteHero.HP;
        remoteAttacker.ht = remoteHero.HT;
        remoteAttacker.pos = remoteHero.pos;
        manager.addRemotePlayer(remoteAttacker);

        String requestId = "native-pvp-request-0001";
        int defenderHpBefore = hero.HP;
        manager.beginAuthorityCombat(requestId);
        boolean hit;
        try {
            hit = runNativeAttack(() -> remoteHero.attack(hero));
        } finally {
            manager.endAuthorityCombat();
        }

        Assert.assertTrue("The defender must execute SPD's original native Hero.attack pipeline", hit);
        Assert.assertTrue("The native PvP hit must damage the local defending Hero", hero.HP < defenderHpBefore);
        NetworkMessage report = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && requestId.equals(message.requestId)
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_PLAYER_COMBAT\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The exact pending authority request must receive a native result", report);

        JsonValue envelope = new JsonReader().parse(report.payloadJson);
        JsonValue data = envelope.get("data");
        Assert.assertNotNull(data);
        Assert.assertEquals(requestId, data.getString("combatRequestId"));
        Assert.assertEquals("PLAYER", data.getString("targetType"));
        Assert.assertEquals("client-defender", data.getString("targetId"));
        Assert.assertEquals(defenderHpBefore, data.getInt("targetHpBefore"));
        Assert.assertEquals(hero.HP, data.getInt("targetHp"));
        Assert.assertTrue(data.getBoolean("engineHit"));
        Assert.assertTrue(data.getFloat("engineActionCost") > 0f);
        Assert.assertTrue(data.getString("targetHeroStateBefore").length() > 0);
        Assert.assertTrue(data.getString("targetHeroStateJson").length() > 0);
        Assert.assertFalse("Authority mode must always be released", manager.isResolvingAuthorityCombat());
    }

    @Test
    public void nativePvpRetaliationConsumesRemoteBlessedAnkhAndReportsRevivedAttacker() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-native-pvp-ankh", "client-defender", transport);

        Actor.remove(hero);
        FatalRetaliatingHero defender = new FatalRetaliatingHero();
        defender.heroClass = HeroClass.WARRIOR;
        Talent.initClassTalents(defender);
        defender.pos = 5 * level.width() + 5;
        defender.HP = defender.HT = 20;
        defender.damageInterrupt = false;
        defender.alignment = com.shatteredpixel.shatteredpixeldungeon.actors.Char.Alignment.ENEMY;
        defender.fatalRetaliation = true;
        Arrays.fill(level.heroFOV, false);
        hero = defender;
        Dungeon.hero = defender;
        Actor.add(defender);

        com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero remoteHero =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero();
        remoteHero.heroClass = HeroClass.WARRIOR;
        Talent.initClassTalents(remoteHero);
        remoteHero.pos = defender.pos + 1;
        remoteHero.HP = remoteHero.HT = 20;
        remoteHero.invisible = 1;
        remoteHero.damageInterrupt = false;
        com.shatteredpixel.shatteredpixeldungeon.items.Ankh ankh =
                new com.shatteredpixel.shatteredpixeldungeon.items.Ankh();
        ankh.bless();
        remoteHero.belongings.backpack.items.add(ankh);
        Actor.add(remoteHero);

        RemotePlayer remoteAttacker = new RemotePlayer("client-attacker", "Attacker", "WARRIOR");
        remoteAttacker.heroInstance = remoteHero;
        remoteAttacker.hp = remoteHero.HP;
        remoteAttacker.ht = remoteHero.HT;
        remoteAttacker.pos = remoteHero.pos;
        manager.addRemotePlayer(remoteAttacker);

        String requestId = "native-pvp-ankh-request-0001";
        manager.beginAuthorityCombat(requestId);
        boolean hit;
        try {
            hit = runNativeAttack(() -> remoteHero.attack(defender));
        } finally {
            manager.endAuthorityCombat();
        }

        Assert.assertTrue("The native PvP attack must hit before triggering defender retaliation", hit);
        Assert.assertEquals("The original remote Hero death pipeline must restore one quarter HP",
                5, remoteHero.HP);
        Assert.assertEquals("The native blessed Ankh must be consumed exactly once",
                0, remoteHero.belongings.getAllItems(com.shatteredpixel.shatteredpixeldungeon.items.Ankh.class).size());
        Assert.assertNotNull("The native Ankh pipeline must add its invulnerability buff",
                remoteHero.buff(com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability.class));

        NetworkMessage report = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && requestId.equals(message.requestId)
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"SYNC_PLAYER_COMBAT\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("The authority combat result must be emitted after Ankh resolution", report);
        JsonValue envelope = new JsonReader().parse(report.payloadJson);
        String attackerState = envelope.getString("heroStateJson", "");
        Assert.assertFalse("The authority must serialize the post-Ankh attacker state", attackerState.isEmpty());
        JsonValue parsedAttacker = new JsonReader().parse(attackerState);
        Assert.assertEquals(5, parsedAttacker.getInt("hp"));
        Assert.assertEquals(0, parsedAttacker.getInt("ankhCount"));
        Assert.assertFalse("Authority mode must always be released", manager.isResolvingAuthorityCombat());
    }

    @Test
    public void publisherAttackCapturesNativeSecondaryMobDamageProc() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-native-secondary-proc", "client-publisher", transport);
        NetworkMessage session = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"client-publisher\",\"sessionToken\":\"secondary-proc-token\","
                        + "\"isLevelPublisher\":true,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        session.sequence = 1L;
        manager.onMessageReceived(session);
        Assert.assertTrue(manager.isLevelPublisher());

        hero.invisible = 1;
        CollateralRat target = addMob(new CollateralRat(), hero.pos + 1, 100);
        target.defenseSkill = 0;
        Rat secondary = addRat(hero.pos + 2, 20);
        target.secondary = secondary;
        manager.registerServerEntityId(target.id(), "native-secondary-proc-target-0001");
        manager.registerServerEntityId(secondary.id(), "native-secondary-proc-mob-0001");

        boolean hit = runNativeAttack(() -> hero.attack(target));

        Assert.assertTrue("The native primary attack must hit", hit);
        Assert.assertEquals("The defender's native proc must damage the adjacent secondary mob", 17, secondary.HP);
        NetworkMessage attack = transport.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null
                        && message.payloadJson.contains("\"action\":\"ATTACK\""))
                .findFirst().orElse(null);
        Assert.assertNotNull(attack);
        JsonValue data = new JsonReader().parse(attack.payloadJson).get("data");
        JsonValue secondaryPayload = new JsonReader().parse(data.getString("secondaryMobDeltas"));
        JsonValue completeFlag = secondaryPayload.get("complete");
        Assert.assertNotNull("Native secondary payload must contain the completeness flag: " + secondaryPayload,
                completeFlag);
        Assert.assertTrue("A fully identified native secondary mutation must not be marked incomplete",
                completeFlag.asBoolean());
        JsonValue deltas = secondaryPayload.get("deltas");
        Assert.assertEquals(1, deltas.size);
        Assert.assertEquals("native-secondary-proc-mob-0001", deltas.get(0).getString("entityId"));
        Assert.assertEquals(20, deltas.get(0).getInt("hpBefore"));
        Assert.assertEquals(20, deltas.get(0).getInt("htBefore"));
        Assert.assertEquals(0, deltas.get(0).getInt("shieldBefore"));
        Assert.assertEquals(17, deltas.get(0).getInt("hpAfter"));
        Assert.assertEquals(20, deltas.get(0).getInt("htAfter"));
        Assert.assertEquals(0, deltas.get(0).getInt("shieldAfter"));
        Assert.assertTrue("The secondary delta must preserve the complete native mob bundle",
                deltas.get(0).getString("serializedBundleAfter").length() > 0);
    }

    @Test
    public void nativeSecondaryMobDeltaRetainsStableIdentityAndFullBundle() {
        Rat directTarget = addRat(hero.pos + 1, 100);
        Rat secondary = addRat(hero.pos + 2, 20);
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.registerServerEntityId(directTarget.id(), "native-mob-target-0001");
        manager.registerServerEntityId(secondary.id(), "native-mob-secondary-0001");

        java.util.Map<Integer, NativeMobCombatDelta.State> before =
                NativeMobCombatDelta.capture(directTarget);
        secondary.HP -= 3;
        String json = NativeMobCombatDelta.changedSince(before, directTarget);
        NativeMobCombatDelta.Payload payload = new Json().fromJson(NativeMobCombatDelta.Payload.class, json);

        Assert.assertTrue("A single tracked native mutation should remain a complete delta", payload.complete);
        Assert.assertEquals(1, payload.deltas.size());
        NativeMobCombatDelta.Delta delta = payload.deltas.get(0);
        Assert.assertEquals("native-mob-secondary-0001", delta.entityId);
        Assert.assertEquals(20, delta.hpBefore);
        Assert.assertEquals(17, delta.hpAfter);
        Assert.assertEquals(20, delta.htAfter);
        Assert.assertNotNull(delta.serializedBundleAfter);
        Assert.assertFalse(delta.serializedBundleAfter.isEmpty());
    }

    @Test
    public void authoritativeMobDeathDoesNotLeavePartialStateBeforeFullSnapshot() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-death", "client-a", transport);

        DeathCountingRat target = addDeathCountingRat(hero.pos + 1, 100);
        String stableId = "stable-native-death-0001";
        manager.registerServerEntityId(target.id(), stableId);
        int heapsBefore = level.heaps.valueList().size();
        String event = "[{\"sequence\":1,\"depth\":1,\"eventType\":\"PLAYER_ATTACKED\",\"action\":{"
                + "\"attackerId\":\"client-a\",\"targetId\":\"" + stableId + "\","
                + "\"targetType\":\"MOB\",\"targetHp\":0,\"targetHt\":100,"
                + "\"targetPosAfter\":" + target.pos + ",\"targetBuffs\":\"[]\","
                + "\"damage\":100,\"hit\":true,\"engineResolved\":true}}]";
        routeEventBatch(event, 1L);

        Assert.assertTrue("A scalar Mob death result rolls back until a complete loot snapshot arrives",
                level.mobs.contains(target));
        Assert.assertEquals("Failed incremental state cannot leave partial HP mutation", 100, target.HP);
        Assert.assertEquals("A remote death must not run the local native death/reward pipeline", 0, target.deathCalls);
        Assert.assertEquals(heapsBefore, level.heaps.valueList().size());
        Assert.assertEquals("The sequence remains uncommitted", 0L, manager.getLastSequence());
        Assert.assertEquals(stableId, manager.getServerEntityId(target.id()));
        Assert.assertTrue(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    @Test
    public void discardedReactiveMobDamageRequestsResyncWithoutApplyingUntrustedScalarState() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-reactive-resync", "client-victim", transport);

        Rat source = addRat(hero.pos + 1, 8);
        source.HP = 8;
        manager.registerServerEntityId(source.id(), "stable-reactive-source-0001");
        int hpBeforeEvent = source.HP;
        manager.updateLastSequence(2L);

        String event = "[{\"sequence\":3,\"depth\":1,\"eventType\":\"PLAYER_DAMAGED\",\"action\":{"
                + "\"targetId\":\"client-victim\",\"targetPlayerId\":\"client-victim\",\"targetType\":\"PLAYER\","
                + "\"targetHp\":18,\"targetHt\":20,\"targetState\":\"ALIVE\","
                + "\"sourceType\":\"MOB\",\"sourceEntityId\":\"stable-reactive-source-0001\","
                + "\"sourceMobHpBefore\":8,\"sourceMobHtBefore\":8,\"sourceMobHpAfter\":2,"
                + "\"sourceMobHtAfter\":8,\"sourceMobShieldBefore\":0,\"sourceMobShieldAfter\":0,"
                + "\"sourceMobPosBefore\":" + source.pos + ",\"sourceMobPosAfter\":" + source.pos + ","
                + "\"sourceMobDamage\":6,\"sourceMobBuffsBefore\":\"[]\",\"sourceMobBuffs\":\"[]\","
                + "\"sourceMobResyncRequired\":true,\"sourceMobBundleAfter\":null}}]";
        routeEventBatch(event, 3L);

        Assert.assertEquals("Untrusted source Mob deltas are not applied", hpBeforeEvent, source.HP);
        Assert.assertEquals("A rejected incremental result cannot move the watermark", 2L, manager.getLastSequence());
        Assert.assertTrue(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    @Test
    public void staleEventCannotRollBackNewerNativeMobPosition() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-stale-event", "client-a", transport);
        Rat target = addRat(hero.pos + 1, 100);
        manager.updateLastSequence(1L);
        int newerPosition = target.pos + 1;
        int stalePosition = target.pos + 2;

        String newerEvent = "[{\"sequence\":2,\"depth\":1,\"eventType\":\"MOB_MOVED\",\"action\":{"
                + "\"mobId\":" + target.id() + ",\"toPos\":" + newerPosition + "}}]";
        routeEventBatch(newerEvent, 2L);
        Assert.assertEquals(newerPosition, target.pos);
        Assert.assertEquals(2L, manager.getLastSequence());

        String staleEvent = "[{\"sequence\":1,\"depth\":1,\"eventType\":\"MOB_MOVED\",\"action\":{"
                + "\"mobId\":" + target.id() + ",\"toPos\":" + stalePosition + "}}]";
        routeEventBatch(staleEvent, 1L);
        Assert.assertEquals("A delayed older event cannot overwrite the accepted position", newerPosition, target.pos);
        Assert.assertEquals(2L, manager.getLastSequence());
        Assert.assertFalse(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    @Test
    public void competitiveMatchEndEventBatchPersistsValidatedResultAndEndsSession() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.setGameMode(new DeathmatchMode());
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-match-end-result", "client-a", transport);

        String result = "{\"gameMode\":\"DEATHMATCH\",\"reason\":\"KILL_LIMIT_REACHED\","
                + "\"winnerId\":\"client-a\",\"draw\":false,\"scoreLimit\":10,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"client-a\",\"kills\":10,\"deaths\":1,\"score\":10,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"client-b\",\"kills\":4,\"deaths\":2,\"score\":4,\"state\":\"RESPAWNING\"}]}";
        Assert.assertEquals("DEATHMATCH", manager.getGameMode().getModeName());
        Assert.assertEquals(0L, manager.getLastSequence());
        Assert.assertFalse("A fresh session must not have pending resync", manager.hasPendingResync());
        Assert.assertTrue("Server-shaped Deathmatch result should validate", manager.isValidMatchEndResult(result));
        String eventBatch = "[{\"sequence\":1,\"eventType\":\"MATCH_END\",\"action\":" + result + "}]";
        JsonValue parsedBatch = new JsonReader().parse(eventBatch);
        Assert.assertTrue("The exact nested action must validate: " + parsedBatch.child.get("action").toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json), manager.isValidMatchEndResult(parsedBatch.child.get("action").toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json)));
        routeEventBatch(eventBatch, 1L);
        Assert.assertFalse("Accepted MATCH_END must not request resync", manager.hasPendingResync());

        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertTrue(manager.isMatchEnded());
        Assert.assertEquals(MultiplayerManager.SessionState.ENDED, manager.getSessionState());
        Assert.assertEquals("ENDED", manager.getRoomStatus());
        Assert.assertEquals(new JsonReader().parse(result).toString(), manager.getMatchResultJson());

        // An identical delayed duplicate is ignored by the sequence gate and does not replace the result.
        routeEventBatch("[{\"sequence\":1,\"eventType\":\"MATCH_END\",\"action\":" + result + "}]", 1L);
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertEquals(new JsonReader().parse(result).toString(), manager.getMatchResultJson());
        Assert.assertFalse(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }

    @Test
    public void competitiveMatchEndRejectsForgedWinnerAndConflictingTerminalResult() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.setGameMode(new DeathmatchMode());
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-match-end-validation", "client-a", transport);

        String forged = "{\"gameMode\":\"DEATHMATCH\",\"reason\":\"KILL_LIMIT_REACHED\","
                + "\"winnerId\":\"client-a\",\"draw\":false,\"scoreLimit\":10,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"client-a\",\"kills\":9,\"deaths\":1,\"score\":9,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"client-b\",\"kills\":4,\"deaths\":2,\"score\":4,\"state\":\"RESPAWNING\"}]}";
        routeEventBatch("[{\"sequence\":1,\"eventType\":\"MATCH_END\",\"action\":" + forged + "}]", 1L);
        Assert.assertEquals(0L, manager.getLastSequence());
        Assert.assertFalse(manager.isMatchEnded());
        Assert.assertTrue(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        // A rejected stream is fenced until authoritative recovery; use a fresh session for the valid-result case.
        manager.endSession();
        manager.setGameMode(new DeathmatchMode());
        TestTransport acceptedTransport = new TestTransport();
        manager.startSession("runtime-match-end-conflict", "client-a", acceptedTransport);

        String accepted = "{\"gameMode\":\"DEATHMATCH\",\"reason\":\"KILL_LIMIT_REACHED\","
                + "\"winnerId\":\"client-a\",\"draw\":false,\"scoreLimit\":10,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"client-a\",\"kills\":10,\"deaths\":1,\"score\":10,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"client-b\",\"kills\":4,\"deaths\":2,\"score\":4,\"state\":\"RESPAWNING\"}]}";
        routeEventBatch("[{\"sequence\":1,\"eventType\":\"MATCH_END\",\"action\":" + accepted + "}]", 1L);
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertTrue(manager.isMatchEnded());

        String conflicting = "{\"gameMode\":\"DEATHMATCH\",\"reason\":\"KILL_LIMIT_REACHED\","
                + "\"winnerId\":\"client-b\",\"draw\":false,\"scoreLimit\":10,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"client-b\",\"kills\":10,\"deaths\":1,\"score\":10,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"client-a\",\"kills\":4,\"deaths\":2,\"score\":4,\"state\":\"RESPAWNING\"}]}";
        routeEventBatch("[{\"sequence\":2,\"eventType\":\"MATCH_END\",\"action\":" + conflicting + "}]", 2L);
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertEquals("client-a", new JsonReader().parse(manager.getMatchResultJson()).getString("winnerId"));
        Assert.assertTrue(acceptedTransport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }

    @Test
    public void eventBatchMatchEndResolvesPvpModeFromServerInsteadOfLocalCoopDefault() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.setGameMode(new CoopMode());
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-pvp-match-end-server-mode", "pvp-winner", transport);
        String result = "{\"gameMode\":\"PVP_ARENA\",\"reason\":\"LAST_PLAYER_STANDING\","
                + "\"winnerId\":\"pvp-winner\",\"draw\":false,\"scoreLimit\":null,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"pvp-winner\",\"kills\":2,\"deaths\":0,\"score\":2,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"pvp-loser\",\"kills\":1,\"deaths\":1,\"score\":1,\"state\":\"SPECTATOR\"}]}";
        Assert.assertEquals("COOP_DUNGEON", manager.getGameMode().getModeName());
        routeEventBatch("[ {\"sequence\":1,\"eventType\":\"MATCH_END\",\"action\":" + result + "} ]", 1L);
        Assert.assertFalse(manager.hasPendingResync());
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());
        Assert.assertTrue(manager.isMatchEnded());
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertFalse(transport.sent.stream().anyMatch(m -> m.messageType == MessageType.RESYNC));
    }

    @Test
    public void directMatchEndResolvesPvpModeFromServerInsteadOfLocalCoopDefault() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.setGameMode(new CoopMode());
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-direct-pvp-match-end-server-mode", "pvp-winner", transport);
        String result = "{\"gameMode\":\"PVP_ARENA\",\"reason\":\"LAST_PLAYER_STANDING\","
                + "\"winnerId\":\"pvp-winner\",\"draw\":false,\"scoreLimit\":null,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"pvp-winner\",\"kills\":2,\"deaths\":0,\"score\":2,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"pvp-loser\",\"kills\":1,\"deaths\":1,\"score\":1,\"state\":\"SPECTATOR\"}]}";
        NetworkMessage end = new NetworkMessage(MessageType.MATCH_END, result);
        end.sequence = 1L;
        end.senderId = "SERVER";
        MessageRouter.routeMessage(end);
        CountDownLatch applied = new CountDownLatch(1);
        Game.runOnRenderThread(applied::countDown);
        Assert.assertTrue(applied.await(10, TimeUnit.SECONDS));
        Assert.assertFalse(manager.hasPendingResync());
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());
        Assert.assertTrue(manager.isMatchEnded());
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertFalse(transport.sent.stream().anyMatch(m -> m.messageType == MessageType.RESYNC));
    }

    @Test
    public void pvpMatchEndValidatesLastPlayerDrawAndNestedSnapshotResult() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.setGameMode(new PvPMode());
        TestTransport winnerTransport = new TestTransport();
        manager.startSession("runtime-pvp-match-result", "pvp-a", winnerTransport);

        String winnerResult = "{\"gameMode\":\"PVP_ARENA\",\"reason\":\"LAST_PLAYER_STANDING\","
                + "\"winnerId\":\"pvp-a\",\"draw\":false,\"scoreLimit\":null,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"pvp-a\",\"kills\":3,\"deaths\":0,\"score\":3,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"pvp-b\",\"kills\":2,\"deaths\":3,\"score\":2,\"state\":\"SPECTATOR\"}]}";
        String invalidWinner = winnerResult.replace("\"pvp-b\",\"kills\":2,\"deaths\":3,\"score\":2,\"state\":\"SPECTATOR\"",
                "\"pvp-b\",\"kills\":2,\"deaths\":3,\"score\":2,\"state\":\"ALIVE\"");
        Assert.assertFalse("LAST_PLAYER_STANDING must have exactly one ALIVE player",
                manager.isValidMatchEndResult(invalidWinner));

        JsonValue snapshotWrapper = new JsonReader().parse("{\"matchResult\":" + winnerResult + "}");
        String nestedSnapshotResult = snapshotWrapper.get("matchResult").toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json);
        Assert.assertTrue("A nested SNAPSHOT.matchResult must serialize as a root JSON object",
                manager.isValidMatchEndResult(nestedSnapshotResult));
        Assert.assertTrue(manager.applyMatchEndResult(nestedSnapshotResult));
        Assert.assertEquals("pvp-a", new JsonReader().parse(manager.getMatchResultJson()).getString("winnerId"));
        Assert.assertTrue(manager.isMatchEnded());

        manager.endSession();
        manager.setGameMode(new PvPMode());
        TestTransport drawTransport = new TestTransport();
        manager.startSession("runtime-pvp-match-draw", "pvp-a", drawTransport);
        String drawResult = "{\"gameMode\":\"PVP_ARENA\",\"reason\":\"ALL_PLAYERS_ELIMINATED\","
                + "\"winnerId\":null,\"draw\":true,\"scoreLimit\":null,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"pvp-a\",\"kills\":1,\"deaths\":2,\"score\":1,\"state\":\"SPECTATOR\"},"
                + "{\"playerId\":\"pvp-b\",\"kills\":1,\"deaths\":2,\"score\":1,\"state\":\"SPECTATOR\"}]}";
        Assert.assertTrue("A PvP draw is valid only when no player remains ALIVE",
                manager.isValidMatchEndResult(drawResult));
        Assert.assertTrue(manager.applyMatchEndResult(drawResult));
        Assert.assertTrue(new JsonReader().parse(manager.getMatchResultJson()).getBoolean("draw"));
    }

    @Test
    public void eventBatchSortsOutOfOrderRowsBeforeContiguousApplication() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-sequence-sort-regression", "client-a", transport);

        String batch = "[{\"sequence\":2,\"eventType\":\"EVENT_SKIPPED\"},"
                + "{\"sequence\":1,\"eventType\":\"EVENT_SKIPPED\"}]";
        routeEventBatch(batch, 2L);

        Assert.assertEquals(2L, manager.getLastSequence());
        Assert.assertFalse(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    @Test
    public void eventArrivingAheadOfMissingSequenceRequestsSnapshotWithoutAdvancingWatermark() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-sequence-gap-regression", "client-a", transport);

        routeEventBatch("[{\"sequence\":2,\"eventType\":\"EVENT_SKIPPED\"}]", 2L);
        Assert.assertEquals("The missing sequence cannot be skipped", 0L, manager.getLastSequence());
        Assert.assertTrue(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        routeEventBatch("[{\"sequence\":1,\"eventType\":\"EVENT_SKIPPED\"}]", 1L);
        Assert.assertEquals("Pending recovery blocks further event delivery", 0L, manager.getLastSequence());
    }


    @Test
    public void opaqueSkippedEventConsumesSequenceWithoutChangingWorld() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-skipped-event-regression", "client-a", transport);
        int hpBefore = hero.HP;
        int positionBefore = hero.pos;

        routeEventBatch("[{\"sequence\":1,\"eventType\":\"EVENT_SKIPPED\"}]", 1L);

        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertEquals(hpBefore, hero.HP);
        Assert.assertEquals(positionBefore, hero.pos);
        Assert.assertFalse(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    @Test
    public void malformedNewEventDoesNotAdvanceAppliedSequenceBeforeRequestingResync() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-malformed-event-regression", "client-a", transport);
        int oldHeroHp = hero.HP;
        int oldHeroPos = hero.pos;

        routeEventBatch("[{\"sequence\":1,\"eventType\":\"PLAYER_ATTACKED\"}]", 1L);

        Assert.assertEquals("A malformed event cannot advance the applied watermark", 0L, manager.getLastSequence());
        Assert.assertEquals(oldHeroHp, hero.HP);
        Assert.assertEquals(oldHeroPos, hero.pos);
        Assert.assertTrue(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    @Test
    public void staleFullSnapshotIsRejectedWithoutChangingLiveWorldOrAppliedSequence() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("runtime-stale-snapshot-characterization", "client-a", new TestTransport());
        manager.updateLastSequence(3L);
        int oldHeroHp = hero.HP;
        int oldHeroPos = hero.pos;
        int oldWidth = level.width();

        WorldSnapshot stale = makeSnapshotWithMob(2L, null, "");
        Assert.assertTrue("The test snapshot must be structurally valid before sequence rejection",
                WorldSnapshot.validateForRestore(stale));
        Assert.assertFalse(WorldSnapshot.restoreWorld(stale));

        Assert.assertEquals(3L, manager.getLastSequence());
        Assert.assertEquals(oldHeroHp, hero.HP);
        Assert.assertEquals(oldHeroPos, hero.pos);
        Assert.assertEquals(oldWidth, level.width());
        Assert.assertTrue(WorldSnapshot.lastRestoreDiagnostic().contains("stale sequence"));
    }

    @Test
    public void incompleteFullSnapshotIsRejectedWithoutChangingLiveWorldOrSequence() {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.startSession("runtime-incomplete-snapshot", "client-a", new TestTransport());
        manager.updateLastSequence(2L);
        int oldHp = hero.HP;
        int oldPos = hero.pos;
        int oldWidth = level.width();

        WorldSnapshot incomplete = makeSnapshotWithMob(3L, null, "");
        incomplete.tiles.clear();
        incomplete.completeWorldSnapshot = false;

        Assert.assertFalse(WorldSnapshot.validateForRestore(incomplete));
        Assert.assertFalse(WorldSnapshot.restoreWorld(incomplete));
        Assert.assertEquals(2L, manager.getLastSequence());
        Assert.assertEquals(oldHp, hero.HP);
        Assert.assertEquals(oldPos, hero.pos);
        Assert.assertEquals(oldWidth, level.width());
        Assert.assertTrue(WorldSnapshot.lastRestoreDiagnostic().contains("rejected"));
    }

    @Test
    public void acceptedCombatEventConvergesAcrossClientsWithDifferentLocalActorIds() throws Exception {
        final String stableMobId = "stable-native-mob-0001";
        MultiplayerManager manager = MultiplayerManager.getInstance();

        TestTransport transportA = new TestTransport();
        manager.startSession("runtime-convergence", "client-a", transportA);
        DeterministicRat targetA = addDeterministicRat(hero.pos + 1, 100);
        targetA.defenseSkill = 2;
        hero.invisible = 1;
        int localActorIdA = targetA.id();
        manager.registerServerEntityId(localActorIdA, stableMobId);

        // Generate the event from the actual SPD Java attack pipeline, not a fabricated
        // scalar test value. Then feed that accepted outcome to both client states.
        boolean hit = runNativeAttack(() -> hero.attack(targetA));
        Assert.assertTrue("The deterministic native attack must hit", hit);
        NetworkMessage attackReport = transportA.sent.stream()
                .filter(message -> message.messageType == MessageType.ACTION
                        && message.payloadJson != null && message.payloadJson.contains("\"action\":\"ATTACK\""))
                .findFirst().orElse(null);
        Assert.assertNotNull("Native Hero.attack must emit its multiplayer attack contract", attackReport);
        JsonValue report = new JsonReader().parse(attackReport.payloadJson);
        JsonValue data = report.get("data");
        Assert.assertNotNull(data);
        int resolvedHp = data.getInt("targetHp");
        int resolvedHt = data.getInt("targetHt");
        int resolvedPos = data.getInt("targetPosAfter");
        int resolvedDamage = data.getInt("damage");
        boolean resolvedHit = data.getBoolean("engineHit");
        String resolvedBuffs = data.getString("targetBuffs", "[]");

        String event = "[{\"sequence\":2,\"depth\":1,\"eventType\":\"PLAYER_ATTACKED\",\"action\":{"
                + "\"attackerId\":\"client-a\",\"targetId\":\"" + stableMobId + "\","
                + "\"targetType\":\"MOB\",\"targetHp\":" + resolvedHp
                + ",\"targetHt\":" + resolvedHt + ",\"targetPosAfter\":" + resolvedPos
                + ",\"targetBuffs\":" + new Json().toJson(resolvedBuffs)
                + ",\"damage\":" + resolvedDamage + ",\"hit\":" + resolvedHit
                + ",\"engineResolved\":true}}]";
        manager.updateLastSequence(1L);
        routeEventBatch(event, 2L);
        Assert.assertEquals(resolvedHp, targetA.HP);
        Assert.assertEquals(resolvedHt, targetA.HT);
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertTrue(transportA.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        manager.endSession();
        Actor.clear();
        Actor.resetNextID();
        Random.resetGenerators();
        Dungeon.hero = null;
        Dungeon.level = null;

        level = new TestLevel();
        Dungeon.level = level;
        hero = new Hero();
        hero.heroClass = HeroClass.WARRIOR;
        Talent.initClassTalents(hero);
        hero.pos = 5 * level.width() + 5;
        hero.HP = hero.HT = 20;
        hero.damageInterrupt = false;
        Arrays.fill(level.heroFOV, false);
        Dungeon.hero = hero;
        Actor.add(hero);

        // Insert an unrelated local mob first: this device's Actor.id for the target differs,
        // even though the server entity ID and authoritative cell are identical.
        addRat(hero.pos + 2, 8);
        Rat targetB = addRat(hero.pos + 1, 100);
        int localActorIdB = targetB.id();
        Assert.assertNotEquals("The test must exercise distinct device-local actor IDs", localActorIdA, localActorIdB);

        TestTransport transportB = new TestTransport();
        manager.startSession("runtime-convergence", "client-b", transportB);
        manager.registerServerEntityId(localActorIdB, stableMobId);
        manager.updateLastSequence(1L);
        int clientBHpBeforeEvent = targetB.HP;
        routeEventBatch(event, 2L);

        Assert.assertEquals("Client B applies the complete scalar result of a normal non-lethal native hit",
                resolvedHp, targetB.HP);
        Assert.assertEquals(resolvedHt, targetB.HT);
        Assert.assertEquals(resolvedPos, targetB.pos);
        Assert.assertEquals(2L, manager.getLastSequence());
        Assert.assertFalse("A fully described non-lethal hit does not require full snapshot fallback",
                transportB.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    @Test
    public void acceptedSpiritArrowEventReconcilesByStableMobIdentityOnDifferentClients() throws Exception {
        final String stableMobId = "stable-spirit-arrow-reconcile-0001";
        final String bowItemId = "stable-spirit-arrow-bow-0001";
        final String requestId = "spirit-arrow-reconcile-request-0001";
        MultiplayerManager manager = MultiplayerManager.getInstance();

        TestTransport transportA = new TestTransport();
        manager.startSession("spirit-arrow-event-reconcile", "client-a", transportA);
        Rat targetA = addRat(hero.pos + 1, 20);
        int actorIdA = targetA.id();
        manager.registerServerEntityId(actorIdA, stableMobId);

        String targetMobBundleAfter = "{\"mob\":{\"__className\":"
                + "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat\","
                + "\"id\":7,\"time\":10,\"HP\":15,\"HT\":20,\"pos\":"
                + (hero.pos + 1) + ",\"max_lvl\":29,\"buffs\":[]}}";
        String event = "[{\"sequence\":1,\"depth\":1,\"eventType\":\"PLAYER_ATTACKED\",\"action\":{"
                + "\"combatRequestId\":\"" + requestId + "\","
                + "\"attackerId\":\"client-publisher\","
                + "\"targetId\":\"" + stableMobId + "\",\"targetType\":\"MOB\","
                + "\"targetHpBefore\":20,\"targetHp\":15,\"targetHt\":20,"
                + "\"targetPos\":" + targetA.pos + ",\"targetPosAfter\":" + targetA.pos + ","
                + "\"targetMobBundleAfter\":" + new Json().toJson(targetMobBundleAfter) + ","
                + "\"damage\":5,\"hit\":true,\"engineResolved\":true,"
                + "\"attackKind\":\"RANGED\",\"attackWeaponMode\":\"SPIRIT_ARROW\","
                + "\"targetBuffs\":\"[]\","
                + "\"spiritArrow\":{\"formatVersion\":1,\"markBuffId\":77,"
                + "\"markBonus\":0.5,\"targetEntityId\":\"" + stableMobId + "\","
                + "\"bowItemId\":\"" + bowItemId + "\"}}}]";

        int clientAHpBeforeEvent = targetA.HP;
        routeEventBatch(event, 1L);

        Assert.assertEquals("Scalar Mob combat is rolled back until full native state arrives",
                clientAHpBeforeEvent, targetA.HP);
        Assert.assertEquals(0L, manager.getLastSequence());
        Assert.assertTrue("Mob combat scalar reconciliation must request the authoritative full snapshot",
                transportA.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));

        manager.endSession();
        Actor.clear();
        Actor.resetNextID();
        Random.resetGenerators();
        Dungeon.hero = null;
        Dungeon.level = null;

        level = new TestLevel();
        Dungeon.level = level;
        hero = new Hero();
        hero.heroClass = HeroClass.WARRIOR;
        Talent.initClassTalents(hero);
        hero.pos = 5 * level.width() + 5;
        hero.HP = hero.HT = 20;
        hero.damageInterrupt = false;
        Arrays.fill(level.heroFOV, false);
        Dungeon.hero = hero;
        Actor.add(hero);

        // Device B creates an unrelated local Mob first. Its marked Mob Actor ID must differ.
        addRat(hero.pos + 2, 8);
        Rat targetB = addRat(hero.pos + 1, 20);
        int actorIdB = targetB.id();
        Assert.assertNotEquals("SpiritArrow target Actor IDs are process-local", actorIdA, actorIdB);

        TestTransport transportB = new TestTransport();
        manager.startSession("spirit-arrow-event-reconcile", "client-b", transportB);
        manager.registerServerEntityId(actorIdB, stableMobId);
        int clientBHpBefore = targetB.HP;
        routeEventBatch(event, 1L);

        Assert.assertEquals("Client B waits for full native Mob state", clientBHpBefore, targetB.HP);
        Assert.assertEquals(0L, manager.getLastSequence());
        Assert.assertTrue("Client B also requests a full authoritative snapshot after scalar Mob combat",
                transportB.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }

    @Test
    public void actionAcceptedAndEventBatchDuplicateSequenceApplyOnlyOnce() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        manager.startSession("runtime-accepted-event-duplicate", "client-a", transport);
        int initialPosition = hero.pos;
        int acceptedPosition = initialPosition + 1;
        String acceptedJson = "{\"status\":\"ACCEPTED\",\"eventType\":\"PLAYER_MOVED\","
                + "\"action\":{\"playerId\":\"client-a\",\"pos\":" + acceptedPosition + "}}";
        NetworkMessage accepted = new NetworkMessage(MessageType.ACTION_ACCEPTED, acceptedJson);
        accepted.sequence = 1L;
        accepted.requestId = "phase11b-action-accepted-duplicate-001";

        MessageRouter.routeMessage(accepted);
        CountDownLatch acceptedApplied = new CountDownLatch(1);
        Game.runOnRenderThread(acceptedApplied::countDown);
        Assert.assertTrue(acceptedApplied.await(10, TimeUnit.SECONDS));
        Assert.assertEquals(acceptedPosition, hero.pos);
        Assert.assertEquals(1L, manager.getLastSequence());

        String duplicate = "[{\"sequence\":1,\"eventType\":\"PLAYER_MOVED\","
                + "\"action\":{\"playerId\":\"client-a\",\"pos\":" + initialPosition + "}}]";
        routeEventBatch(duplicate, 1L);
        CountDownLatch duplicateProcessed = new CountDownLatch(1);
        Game.runOnRenderThread(duplicateProcessed::countDown);
        Assert.assertTrue(duplicateProcessed.await(10, TimeUnit.SECONDS));
        Assert.assertEquals(acceptedPosition, hero.pos);
        Assert.assertEquals(1L, manager.getLastSequence());
        Assert.assertFalse(transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
    }


    private static void routeEventBatch(String payload, long sequence) throws Exception {
        NetworkMessage message = new NetworkMessage(MessageType.EVENT_BATCH, payload);
        message.sequence = sequence;
        message.senderId = "SERVER";
        java.lang.reflect.Method handler = MessageRouter.class.getDeclaredMethod(
                "handleEventBatchMessage", NetworkMessage.class);
        handler.setAccessible(true);
        handler.invoke(null, message);
    }

    private static boolean runNativeAttack(java.util.function.BooleanSupplier operation) {
        try {
            return operation.getAsBoolean();
        } catch (RuntimeException | Error failure) {
            failure.printStackTrace(System.err);
            throw failure;
        }
    }

    private ZeroDamageRat addZeroDamageRat(int pos, int hp) {
        return addMob(new ZeroDamageRat(), pos, hp);
    }

    private RetaliatingRat addRetaliatingRat(int pos, int hp) {
        return addMob(new RetaliatingRat(), pos, hp);
    }

    private DeathCountingRat addDeathCountingRat(int pos, int hp) {
        return addMob(new DeathCountingRat(), pos, hp);
    }

    private void attachHeadlessTargetSprite(Mob target) {
        // Item.cast() feeds enemy.sprite into the real MissileSprite.reset(Visual, Visual, ...)
        // overload. Give the headless Mob a lightweight native CharSprite so the test exercises
        // the original asynchronous cast path rather than failing on a missing render object.
        TestAttackSprite targetSprite = new TestAttackSprite();
        targetSprite.ch = target;
        target.sprite = targetSprite;
    }

    private static String describeFailure(RuntimeException failure) {
        return failure == null ? "none" : failure.getClass().getName() + ": " + failure.getMessage();
    }

    private void assertNativeSpiritArrowCaptureCanStart(
            Hero hero, SnipersMark mark, SpiritBow bow, String targetEntityId) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        String heroBefore = SPDLevelSnapshot.currentHeroStateJson(hero);
        String bowBundle = SPDLevelSnapshot.currentItemBundle(bow);
        java.util.Map<String, Object> details = new java.util.HashMap<>();
        details.put("formatVersion", 1);
        details.put("markBuffId", mark.id());
        details.put("markBonus", 0.5f);
        details.put("targetEntityId", targetEntityId);
        details.put("bowItemId", bow.multiplayerItemId());
        String detailsJson = NativeCombatJson.strictWriter().toJson(details);

        Assert.assertTrue("SpiritArrow preflight requires an active multiplayer session", manager.isMultiplayerActive());
        Assert.assertFalse("SpiritArrow preflight must not inherit an earlier report deferral",
                hero.hasDeferredNativeCombatReport());
        Assert.assertFalse("SpiritArrow preflight must not overlap a generic projectile mutation",
                hero.hasPendingNativeProjectileMutation());
        Assert.assertFalse("SpiritArrow preflight must not overlap a pending SpiritArrow",
                hero.hasPendingNativeSpiritArrowAttack());
        Assert.assertFalse("SpiritArrow preflight Hero state must be present", heroBefore.isEmpty());
        Assert.assertFalse("SpiritArrow preflight bow bundle must be present", bowBundle.isEmpty());
        Assert.assertTrue("beginNativeSpiritArrowAttack must accept the exact SnipersMark payload: "
                        + "heroBytes=" + heroBefore.length()
                        + ", detailsBytes=" + detailsJson.length()
                        + ", bowBundleBytes=" + bowBundle.length()
                        + ", markBuffId=" + mark.id()
                        + ", bowItemId=" + bow.multiplayerItemId(),
                hero.beginNativeSpiritArrowAttack(heroBefore, detailsJson, bowBundle, mark.id()));
        Assert.assertTrue(hero.hasDeferredNativeCombatReport());
        Assert.assertTrue(hero.hasPendingNativeSpiritArrowAttack());
        hero.cancelNativeSpiritArrowAttack(mark.id());
        Assert.assertFalse(hero.hasDeferredNativeCombatReport());
        Assert.assertFalse(hero.hasPendingNativeSpiritArrowAttack());
    }


    private Rat addRat(int pos, int hp) {
        return addMob(new Rat(), pos, hp);
    }

    private DeterministicRat addDeterministicRat(int pos, int hp) {
        return addMob(new DeterministicRat(), pos, hp);
    }

    private EvasiveRat addEvasiveRat(int pos, int hp) {
        return addMob(new EvasiveRat(), pos, hp);
    }

    private <T extends Rat> T addMob(T rat, int pos, int hp) {
        rat.pos = pos;
        rat.HP = rat.HT = hp;
        level.mobs.add(rat);
        Actor.add(rat);
        rat.HP = rat.HT = hp;
        return rat;
    }

    private static final class DeathCountingRat extends Rat {
        int deathCalls;

        @Override
        public void die(Object cause) {
            deathCalls++;
            super.die(cause);
        }
    }

    private static final class CollateralRat extends Rat {
        Rat secondary;

        @Override
        public int defenseSkill(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy) {
            return 0;
        }

        @Override
        public int drRoll() {
            return 0;
        }

        @Override
        public int defenseProc(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy, int damage) {
            int nativeDamage = super.defenseProc(enemy, damage);
            if (damage > 0 && secondary != null && secondary.isAlive()) {
                // Exercise a secondary native Char.damage proc during the primary attack,
                // exactly when Hero.attack captures its shared-mob before/after state.
                secondary.damage(3, this);
            }
            return nativeDamage;
        }
    }

    public static final class BundledStateRat extends Rat {
        int nativePhase;

        @Override
        public void storeInBundle(Bundle bundle) {
            super.storeInBundle(bundle);
            bundle.put("multiplayerNativePhase", nativePhase);
        }

        @Override
        public void restoreFromBundle(Bundle bundle) {
            super.restoreFromBundle(bundle);
            if (bundle.contains("multiplayerNativePhase")) {
                nativePhase = bundle.getInt("multiplayerNativePhase");
            }
        }
    }

    private static final class DeterministicRat extends Rat {
        @Override
        public int drRoll() {
            return 0;
        }
    }

    private static final class ExperienceRat extends Rat {
        {
            lootChance = 0f;
        }

        @Override
        public int defenseSkill(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy) {
            return 0;
        }

        @Override
        public int drRoll() {
            return 0;
        }
    }

    private static final class ZeroDamageRat extends Rat {
        @Override
        public int defenseSkill(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy) {
            return 0;
        }

        @Override
        public int drRoll() {
            return 0;
        }

        @Override
        public int defenseProc(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy, int damage) {
            return 0;
        }
    }

    private static final class FatalRetaliatingHero extends Hero {
        boolean fatalRetaliation;

        @Override
        public int defenseSkill(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy) {
            return 0;
        }

        @Override
        public int drRoll() {
            return 0;
        }

        @Override
        public int defenseProc(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy, int damage) {
            int result = super.defenseProc(enemy, damage);
            if (fatalRetaliation && damage > 0
                    && enemy instanceof com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero) {
                enemy.damage(100, this);
            }
            return result;
        }
    }

    private static final class RetaliatingRat extends Rat {
        @Override
        public int defenseSkill(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy) {
            return 0;
        }

        @Override
        public int drRoll() {
            return 0;
        }

        @Override
        public int defenseProc(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy, int damage) {
            if (damage > 0 && enemy.isAlive()) enemy.damage(2, this);
            return damage;
        }
    }

    private static final class EvasiveRat extends Rat {
        @Override
        public int defenseSkill(com.shatteredpixel.shatteredpixeldungeon.actors.Char enemy) {
            return com.shatteredpixel.shatteredpixeldungeon.actors.Char.INFINITE_EVASION;
        }

        @Override
        public int drRoll() {
            return 0;
        }
    }

    private static final class TargetingRat extends Rat {
        void setTestFieldOfView(boolean[] fov) { fieldOfView = fov; }
        Char chooseNativeEnemy() { return chooseEnemy(); }
    }

    private static final class PathingRat extends Rat {
        void setTestFieldOfView(boolean[] fov) { fieldOfView = fov; }
        boolean moveToward(int target) { return getCloser(target); }
        boolean moveAway(int target) { return getFurther(target); }
        @Override public void move(int step, boolean travelling) { pos = step; }
    }

    private static final class QueuedAttackRat extends Rat {
        boolean beginNativeAttack(Char target) { enemy = target; return doAttack(target); }

        @Override
        public boolean attack(Char target, float damageMultiplier, float damageBonus, float accuracyMultiplier) {
            // Native completion is exercised without loading graphics assets in the headless JVM test.
            return false;
        }
    }

    private static final class TestAttackSprite extends CharSprite {
        @Override public void attack(int cell) {
            // The test invokes native completion manually; no render-thread animation is needed.
        }
        @Override public void zap(int cell) {
            // The headless test drives the captured MissileSprite completion callback directly.
        }
        @Override public void idle() {
            // Do not require animation assets in the headless integration environment.
        }
    }

    private static final class SilentSpiritBow extends SpiritBow {
        boolean castStarted;
        RuntimeException castFailure;

        @Override public SpiritArrow knockArrow() {
            return new SpiritArrow() {
                @Override public void throwSound() {
                    // Audio is intentionally absent from the headless runtime test.
                }

                @Override public void cast(Hero user, int dst) {
                    castStarted = true;
                    try {
                        super.cast(user, dst);
                    } catch (RuntimeException failure) {
                        castFailure = failure;
                        throw failure;
                    }
                }
            };
        }
    }

    private static final class CapturingMissileGroup extends Group {
        TestMissileSprite missile;

        @Override
        public synchronized Gizmo recycle(Class<? extends Gizmo> type) {
            if (type == MissileSprite.class) {
                missile = new TestMissileSprite();
                return add(missile);
            }
            return super.recycle(type);
        }
    }

    private static final class TestMissileSprite extends MissileSprite {
        private Callback completion;

        @Override
        public void reset(PointF from, PointF to, Item item, Callback listener) {
            // Keep the callback registered by the real SpiritArrow.cast path without touching GL assets.
            completion = listener;
        }

        @Override
        public void onComplete(Tweener tweener) {
            kill();
            if (completion != null) completion.call();
        }
    }

    private static final class QueuedInternetTestTransport implements NetworkTransport {
        private volatile boolean connected;
        private TransportCallback callback;

        @Override public void connect(String endpoint, TransportCallback callback) {
            this.callback = callback;
            connected = true;
            if (callback != null) callback.onConnected();
        }
        @Override public void send(NetworkMessage message) { }
        // Keep the old transport logically connected so the regression specifically exercises
        // the session-generation fence, not only the transport's connected flag.
        @Override public void disconnect() { }
        @Override public boolean isConnected() { return connected; }
        @Override public String getTransportType() { return "INTERNET"; }
    }
    private static final class TestTransport implements NetworkTransport {
        private boolean connected;
        final java.util.List<NetworkMessage> sent = new ArrayList<>();

        @Override public void connect(String endpoint, TransportCallback callback) {
            connected = true;
            if (callback != null) callback.onConnected();
        }
        @Override public void send(NetworkMessage message) { sent.add(message); }
        @Override public void disconnect() { connected = false; }
        @Override public boolean isConnected() { return connected; }
        @Override public String getTransportType() { return "TEST"; }
        // This fixture exercises the legacy gameplay protocol without changing session-type setup.
        @Override public boolean supportsLegacyGameplayFrames() { return true; }
    }

    private static JsonValue findBuffState(String encodedHeroState, String className) {
        if (encodedHeroState == null || encodedHeroState.isEmpty()) return null;
        JsonValue heroState = new JsonReader().parse(encodedHeroState);
        int buffCount = Math.max(0, Math.min(256, heroState.getInt("buffCount", 0)));
        for (int i = 0; i < buffCount; i++) {
            String encodedBuff = heroState.getString("buff_" + i, "");
            if (encodedBuff.isEmpty()) continue;
            JsonValue envelope = new JsonReader().parse(encodedBuff);
            JsonValue buff = envelope == null ? null : envelope.get("buff");
            if (buff != null && className.equals(buff.getString("__className", ""))) return buff;
        }
        return null;
    }

    private WorldSnapshot makeSnapshotWithMob(long sequence, Mob authoritativeMob, String entityId) {
        WorldSnapshot snapshot = new WorldSnapshot(sequence, Dungeon.depth, Dungeon.seedCurDepth());
        snapshot.completeWorldSnapshot = true;
        snapshot.branch = Dungeon.branch;
        snapshot.levelWidth = level.width();
        snapshot.levelHeight = level.height();
        snapshot.entrancePos = level.entrance();
        snapshot.exitPos = level.exit();
        snapshot.levelLocked = level.locked;
        snapshot.levelFeeling = level.multiplayerFeelingName();
        snapshot.nativeLevelMetadataBundle = level.multiplayerMetadataBundle();
        snapshot.visitedPositions.clear();
        snapshot.mappedPositions.clear();
        for (int pos = 0; pos < level.length(); pos++) {
            if (level.visited[pos]) snapshot.visitedPositions.add(pos);
            if (level.mapped[pos]) snapshot.mappedPositions.add(pos);
            Map<String, Object> tile = new HashMap<>();
            tile.put("pos", pos);
            tile.put("terrain", level.map[pos]);
            tile.put("passable", level.passable[pos] ? 1 : 0);
            tile.put("solid", level.solid[pos] ? 1 : 0);
            tile.put("pit", level.pit[pos] ? 1 : 0);
            tile.put("losBlocking", level.losBlocking[pos] ? 1 : 0);
            tile.put("flammable", level.flamable[pos] ? 1 : 0);
            tile.put("secret", level.secret[pos] ? 1 : 0);
            tile.put("avoid", level.avoid[pos] ? 1 : 0);
            tile.put("water", level.water[pos] ? 1 : 0);
            tile.put("discoverable", level.discoverable[pos] ? 1 : 0);
            tile.put("openSpace", level.openSpace[pos] ? 1 : 0);
            snapshot.tiles.add(tile);
        }
        String localPlayerId = MultiplayerManager.getInstance().getLocalPlayerId();
        snapshot.playerPositions.put(localPlayerId, hero.pos);
        snapshot.playerHp.put(localPlayerId, hero.HP);
        snapshot.playerHt.put(localPlayerId, hero.HT);
        snapshot.playerClasses.put(localPlayerId, hero.heroClass.name());
        snapshot.playerStateJson.put(localPlayerId, SPDLevelSnapshot.currentHeroStateJson());
        snapshot.mobs.clear();
        if (authoritativeMob != null) snapshot.mobs.add(snapshotMob(authoritativeMob, entityId));
        return snapshot;
    }

    private void resizeSnapshotTiles(WorldSnapshot snapshot, int width, int height) {
        int oldWidth = snapshot.levelWidth;
        int oldHeight = snapshot.levelHeight;
        Assert.assertTrue(width > 0 && width <= oldWidth);
        Assert.assertTrue(height > 0 && height <= oldHeight);
        ArrayList<Map<String, Object>> resized = new ArrayList<>();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                Map<String, Object> tile = new HashMap<>(snapshot.tiles.get(y * oldWidth + x));
                tile.put("pos", y * width + x);
                if (x == 0 || y == 0 || x == width - 1 || y == height - 1) {
                    tile.put("passable", 0);
                    tile.put("avoid", 0);
                    tile.put("solid", 1);
                    tile.put("losBlocking", 1);
                    tile.put("openSpace", 0);
                }
                resized.add(tile);
            }
        }
        snapshot.levelWidth = width;
        snapshot.levelHeight = height;
        snapshot.tiles = resized;
    }

    private Map<String, Object> snapshotMob(Mob mob, String entityId) {
        Map<String, Object> row = new HashMap<>();
        row.put("mobId", mob.id());
        row.put("entityId", entityId);
        row.put("name", mob.getClass().getSimpleName());
        row.put("pos", mob.pos);
        row.put("hp", mob.HP);
        row.put("ht", mob.HT);
        row.put("shielding", Math.max(0, mob.shielding()));
        row.put("state", mob.state == null ? "" : mob.state.getClass().getSimpleName());
        row.put("serializedBundle", SPDLevelSnapshot.currentMobBundle(mob));
        row.put("defenseSkill", mob.defenseSkill);
        row.put("baseSpeed", mob.multiplayerBaseSpeed());
        row.put("effectiveSpeed", mob.multiplayerEffectiveSpeed());
        row.put("cooldown", Math.max(0f, mob.cooldown()));
        row.put("targetCell", mob.multiplayerTargetCell());
        row.put("targetType", mob.multiplayerTargetType());
        row.put("targetEntityId", mob.multiplayerTargetEntityId());
        row.put("enemySeen", mob.multiplayerEnemySeen());
        row.put("alerted", mob.multiplayerAlerted());
        ArrayList<Map<String, Object>> buffs = new ArrayList<>();
        for (Buff buff : mob.buffs()) {
            Bundle bundle = new Bundle();
            bundle.put("buff", buff);
            Map<String, Object> buffRow = new HashMap<>();
            buffRow.put("serializedBundle", bundle.toString());
            buffRow.put("cooldown", Math.max(0f, buff.cooldown()));
            buffs.add(buffRow);
        }
        row.put("buffs", buffs);
        return row;
    }

    private String snapshotConvergenceSignature(MultiplayerManager manager, String entityId) {
        Mob mob = findMobByServerId(manager, entityId);
        Assert.assertNotNull(mob);
        return level.width() + "x" + level.height()
                + "|terrain=" + Arrays.toString(level.map)
                + "|passable=" + Arrays.toString(level.passable)
                + "|solid=" + Arrays.toString(level.solid)
                + "|visited=" + Arrays.toString(level.visited)
                + "|mapped=" + Arrays.toString(level.mapped)
                + "|hero=" + hero.pos + ":" + hero.HP + ":" + hero.HT
                + "|mob=" + entityId + ":" + mob.pos + ":" + mob.HP + ":" + mob.HT
                + "|objects=" + level.heaps.keyArray().length + ":"
                    + level.traps.keyArray().length + ":" + level.plants.keyArray().length
                    + ":" + level.blobs.size();
    }

    private Mob findMobByServerId(MultiplayerManager manager, String entityId) {
        for (Mob mob : level.mobs) {
            if (entityId.equals(manager.getServerEntityId(mob.id()))) return mob;
        }
        return null;
    }

    @Test
    public void deathmatchRespawnUsesNativeSafeCellAndRetriesTheSameReviveRequestUntilAccepted() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        startDeathmatchSession(manager, transport, "runtime-deathmatch-respawn", "client-respawn");
        try {
            int deadPosition = hero.pos;
            // Model an already-computed native FOV around the dead Hero. randomRespawnCell
            // must avoid this pre-respawn visibility; Dungeon.observe() recomputes heroFOV
            // from the new location after the destination has been selected.
            Arrays.fill(level.heroFOV, false);
            for (int y = 3; y <= 7; y++) {
                for (int x = 3; x <= 7; x++) level.heroFOV[y * level.width() + x] = true;
            }
            boolean[] previousFov = level.heroFOV.clone();
            hero.HP = 0;
            hero.ready = false;
            String ticket = "2a5e4b18-9b6e-4ef1-8aa2-7e0a79d1c351";

            manager.tryDeathmatchRespawn(ticket);

            Assert.assertEquals("The client creates one initial REVIVE action", 1, transport.sent.size());
            NetworkMessage first = transport.sent.get(0);
            Assert.assertEquals(MessageType.ACTION, first.messageType);
            JsonValue envelope = new JsonReader().parse(first.payloadJson);
            Assert.assertEquals("REVIVE", envelope.getString("action"));
            JsonValue data = envelope.get("data");
            Assert.assertTrue("REVIVE payload must use strict quoted JSON object keys",
                    first.payloadJson.contains("\"revivalKind\":\"DEATHMATCH_RESPAWN\""));
            Assert.assertTrue("REVIVE data must contain revivalKind as a string",
                    data.get("revivalKind") != null && data.get("revivalKind").isString());
            Assert.assertEquals("DEATHMATCH_RESPAWN", data.get("revivalKind").asString());
            Assert.assertEquals(ticket, data.getString("respawnId"));
            Assert.assertEquals(0, data.getInt("targetHpBefore"));
            Assert.assertEquals(hero.HT, data.getInt("targetHp"));
            Assert.assertEquals(deadPosition, data.getInt("targetPosBefore"));
            Assert.assertEquals(hero.pos, data.getInt("targetPosAfter"));
            Assert.assertNotEquals("The native respawner must move the Hero to another cell", deadPosition, hero.pos);
            Assert.assertTrue("Native respawn target must be passable", level.passable[hero.pos]);
            Assert.assertFalse("Native randomRespawnCell excludes cells visible before respawn", previousFov[hero.pos]);
            Assert.assertSame("The native Hero remains the actor occupying its respawn cell", hero, Actor.findChar(hero.pos));
            Assert.assertEquals(hero.HT, hero.HP);
            Assert.assertFalse("Input stays disabled until PLAYER_REVIVED is accepted", hero.ready);
            Assert.assertEquals("The original inventory snapshot is preserved",
                    new JsonReader().parse(SPDLevelSnapshot.currentHeroStateJson(hero)).getString("inventoryBundle"),
                    new JsonReader().parse(String.valueOf(envelope.getString("heroStateJson"))).getString("inventoryBundle"));

            int respawnPosition = hero.pos;
            manager.tryDeathmatchRespawn(ticket);

            Assert.assertEquals("A repeated owner snapshot retries, rather than creates, one native respawn", 2, transport.sent.size());
            NetworkMessage retry = transport.sent.get(1);
            Assert.assertEquals(first.requestId, retry.requestId);
            Assert.assertEquals(first.payloadJson, retry.payloadJson);
            Assert.assertEquals(respawnPosition, hero.pos);
            Assert.assertFalse(hero.ready);

            manager.completeDeathmatchRespawn("another-player");
            Assert.assertEquals("A different player's revival cannot clear the local grant", ticket,
                    pendingDeathmatchRespawnTicket(manager));
            manager.completeDeathmatchRespawn("client-respawn");
            Assert.assertNull("Accepted local PLAYER_REVIVED clears the private grant", pendingDeathmatchRespawnTicket(manager));
        } finally {
            manager.endSession();
            manager.setGameMode(new CoopMode());
        }
    }

    @Test
    public void rejectedDeathmatchRespawnRestoresTheNativeDeadBaselineAndClearsItsTicket() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        TestTransport transport = new TestTransport();
        startDeathmatchSession(manager, transport, "runtime-deathmatch-respawn-reject", "client-respawn-reject");
        try {
            int deadPosition = hero.pos;
            hero.HP = 0;
            hero.ready = false;
            String ticket = "54a9c19f-6077-4b8f-8fcb-f49cf6f873d2";
            manager.tryDeathmatchRespawn(ticket);
            Assert.assertEquals(1, transport.sent.size());
            NetworkMessage revive = transport.sent.get(0);
            Assert.assertTrue(hero.HP > 0);
            Assert.assertNotEquals(deadPosition, hero.pos);
            Assert.assertEquals(ticket, pendingDeathmatchRespawnTicket(manager));

            NetworkMessage rejected = new NetworkMessage();
            rejected.messageType = MessageType.ERROR;
            rejected.requestId = revive.requestId;
            rejected.sequence = manager.getLastSequence();
            rejected.payloadJson = "{\"code\":\"INVALID_ACTION\"}";
            CountDownLatch handled = new CountDownLatch(1);
            com.badlogic.gdx.Gdx.app.postRunnable(() -> {
                try { manager.onMessageReceived(rejected); }
                finally { handled.countDown(); }
            });
            Assert.assertTrue("The server rejection callback must run on the headless render thread",
                    handled.await(5, TimeUnit.SECONDS));

            Assert.assertEquals("Rejected optimistic respawn returns to zero HP", 0, hero.HP);
            Assert.assertEquals("Rejected optimistic respawn restores the previous native cell", deadPosition, hero.pos);
            Assert.assertFalse("A rejected respawn cannot re-enable input", hero.ready);
            Assert.assertNull("Rejected grant/request state is cleared", pendingDeathmatchRespawnTicket(manager));
            Assert.assertTrue("The rejected native REVIVE requests authoritative resync",
                    transport.sent.stream().anyMatch(message -> message.messageType == MessageType.RESYNC));
        } finally {
            manager.endSession();
            manager.setGameMode(new CoopMode());
        }
    }

    @Test
    public void deathmatchRespawnRequiresAnActiveSessionAndTheDeathmatchMode() throws Exception {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.endSession();
        manager.setGameMode(new CoopMode());
        int deadPosition = hero.pos;
        hero.HP = 0;
        hero.ready = false;

        manager.tryDeathmatchRespawn("95d928f3-a356-4d1e-b6bb-ff469e4d47c6");

        Assert.assertEquals(0, hero.HP);
        Assert.assertEquals(deadPosition, hero.pos);
        Assert.assertTrue("A respawn cannot start without a transport/session", pendingDeathmatchRespawnTicket(manager) == null);
        manager.setGameMode(new DeathmatchMode());
        manager.tryDeathmatchRespawn("not-a-uuid");
        Assert.assertEquals("Malformed tickets cannot mutate the native Hero", 0, hero.HP);
        Assert.assertEquals(deadPosition, hero.pos);
        Assert.assertNull(pendingDeathmatchRespawnTicket(manager));
        manager.setGameMode(new CoopMode());
    }

    private static void startDeathmatchSession(MultiplayerManager manager, TestTransport transport,
                                               String endpoint, String playerId) {
        manager.endSession();
        manager.setGameMode(new DeathmatchMode());
        manager.startSession(endpoint, playerId, transport);
        NetworkMessage welcome = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"" + playerId + "\",\"sessionToken\":\"deathmatch-native-session-token-0001\","
                        + "\"isLevelPublisher\":false,\"sequence\":1,\"seed\":123456,\"depth\":1}");
        welcome.sequence = 1L;
        manager.onMessageReceived(welcome);
        Assert.assertTrue("Session welcome must activate the multiplayer transport", manager.isMultiplayerActive());
    }

    private static String pendingDeathmatchRespawnTicket(MultiplayerManager manager) throws Exception {
        java.lang.reflect.Field field = MultiplayerManager.class.getDeclaredField("pendingDeathmatchRespawnTicket");
        field.setAccessible(true);
        return (String) field.get(manager);
    }

    private static final class HeadlessPlatformSupport
            extends com.watabou.utils.PlatformSupport {

        @Override
        public void updateDisplaySize() {
        }

        @Override
        public void updateSystemUI() {
        }

        @Override
        public boolean connectedToUnmeteredNetwork() {
            return false;
        }

        @Override
        public boolean supportsVibration() {
            return false;
        }

        @Override
        public void setupFontGenerators(int pageSize, boolean systemFont) {
        }

        @Override
        protected com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
        getGeneratorForString(String input) {
            return null;
        }

        @Override
        public String[] splitforTextBlock(String text, boolean multiline) {
            return new String[]{text};
        }
    }

    private static final class ActorRecordingTrap extends Trap {
        private Hero activatingHero;

        @Override
        public void activate() {
            activatingHero = Dungeon.hero;
        }

        @Override
        public void activate(Hero actor) {
            activatingHero = actor;
        }
    }
    private static final class CountingTrap extends Trap {
        private int activations;

        @Override
        public void activate() {
            activations++;
        }
    }

    private static final class TestLevel extends Level {
        private boolean failNextFeelingRestore;
        private int mutateAfterNextRemoteHeroOccupancy = -1;

        private void mutateAfterNextRemoteHeroOccupancy(int cell) {
            mutateAfterNextRemoteHeroOccupancy = cell;
        }

        @Override
        public void occupyCell(Char character) {
            super.occupyCell(character);
            if (character instanceof RemoteHero && mutateAfterNextRemoteHeroOccupancy >= 0) {
                int cell = mutateAfterNextRemoteHeroOccupancy;
                mutateAfterNextRemoteHeroOccupancy = -1;
                map[cell] = Terrain.DOOR;
                buildFlagMaps();
            }
        }

        private void setTestTerrain(int terrain, int... positions) {
            for (int position : positions) map[position] = terrain;
            buildFlagMaps();
        }

        private TestLevel() {
            this(32, 32);
        }

        private TestLevel(int width, int height) {
            // Keep default tests at the standard 32x32 pathfinding size. Snapshot-budget
            // coverage also constructs 100x100 dimensions accepted by the Worker validator.
            setSize(width, height);
            transitions = new ArrayList<>();
            mobs = new HashSet<>();
            heaps = new SparseArray<Heap>();
            blobs = new HashMap<Class<? extends Blob>, Blob>();
            plants = new SparseArray<Plant>();
            traps = new SparseArray<Trap>();
            customTiles = new ArrayList<>();
            customWalls = new ArrayList<>();
            Arrays.fill(map, Terrain.EMPTY);
            // Production level generation initializes this exploration flag array before
            // exporting a complete snapshot; the minimal headless fixture must do the same.
            discoverable = new boolean[length];
            buildFlagMaps();
            Arrays.fill(heroFOV, false);
        }

        @Override
        protected boolean build() {
            return true;
        }

        @Override
        public boolean restoreMultiplayerFeeling(String name) {
            if (failNextFeelingRestore) {
                failNextFeelingRestore = false;
                return false;
            }
            return super.restoreMultiplayerFeeling(name);
        }

        @Override
        protected void createMobs() {
        }

        @Override
        protected void createItems() {
        }
    }
}