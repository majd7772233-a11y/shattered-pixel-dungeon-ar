package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Files;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.headless.HeadlessApplication;
import com.badlogic.gdx.backends.headless.HeadlessApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.GamesInProgress;
import com.shatteredpixel.shatteredpixeldungeon.ShatteredPixelDungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.levels.Level;
import com.shatteredpixel.shatteredpixeldungeon.levels.SewerLevel;
import com.shatteredpixel.shatteredpixeldungeon.messages.Languages;
import com.shatteredpixel.shatteredpixeldungeon.messages.Messages;
import com.watabou.noosa.Game;
import com.watabou.utils.FileUtils;
import com.watabou.utils.PlatformSupport;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import org.junit.AfterClass;
import org.junit.Assert;
import org.junit.BeforeClass;
import org.junit.Test;

import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class NativeHeadlessGenerationIntegrationTest {

    private static HeadlessApplication application;

    @BeforeClass
    public static void startOriginalEngineHeadless() throws Exception {
        Game.version = "headless-native-integration";
        Game.versionCode = 9999;

        CountDownLatch ready = new CountDownLatch(1);
        HeadlessApplicationConfiguration config = new HeadlessApplicationConfiguration();
        config.preferencesDirectory = "phase18-native-headless";
        application = new HeadlessApplication(new ApplicationAdapter() {
            @Override
            public void create() {
                ready.countDown();
            }
        }, config);
        Assert.assertTrue("libGDX headless backend did not initialize",
                ready.await(10, TimeUnit.SECONDS));

        File assetDirectory = locateAssetDirectory();
        Assert.assertTrue("SPD asset directory not found: " + assetDirectory, assetDirectory.isDirectory());
        Gdx.files = new AssetRootFiles(Gdx.files, assetDirectory);

        FileHandle englishActorBundle = Gdx.files.internal("messages/actors/actors.properties");
        Assert.assertTrue("Original SPD English actor bundle must be readable", englishActorBundle.exists());

        com.watabou.utils.GameSettings.set(Gdx.app.getPreferences("phase18-native-headless"));
        FileUtils.setDefaultFileProperties(Files.FileType.Local, "phase18-native-headless/");
        new ShatteredPixelDungeon(new HeadlessPlatformSupport());
        Messages.setup(Languages.ENGLISH);
        GamesInProgress.selectedClass = HeroClass.WARRIOR;
    }

    @AfterClass
    public static void stopOriginalEngineHeadless() {
        if (application != null) {
            application.exit();
            application = null;
        }
    }

    @Test
    public void createsARealNativeSewerFloorWithoutGraphics() {
        Level level = generateFloor(0x18B_2026L);

        Assert.assertTrue("Depth 1 must use the original SewerLevel", level instanceof SewerLevel);
        Assert.assertEquals("Native Sewer floor width", 30, level.width());
        Assert.assertEquals("Native Sewer floor height", 30, level.height());
        Assert.assertEquals("Native tile matrix size", level.width() * level.height(), level.map.length);
        Assert.assertTrue("Native generation must create Mob actors", level.mobs.size() > 0);
        Assert.assertTrue("Native generation must create transitions", level.transitions.size() >= 2);
        Assert.assertNotNull("The native run must initialize its Hero", Dungeon.hero);
        for (Mob mob : level.mobs) {
            Assert.assertTrue("Generated Mob positions must be valid",
                    mob.pos >= 0 && mob.pos < level.length());
        }
        for (int terrain : level.map) {
            Assert.assertTrue("Terrain id must be within the native Terrain table",
                    terrain >= 0 && terrain < com.shatteredpixel.shatteredpixeldungeon.levels.Terrain.flags.length);
        }
    }

    @Test
    public void identicalSeedReproducesNativeTerrainAndInitialMobRoster() {
        Level first = generateFloor(0x18B_13579BDFL);
        int[] firstTerrain = Arrays.copyOf(first.map, first.map.length);
        List<String> firstMobs = describeMobs(first);

        Level second = generateFloor(0x18B_13579BDFL);
        Assert.assertArrayEquals("The original SPD generator must reproduce terrain for the same seed",
                firstTerrain, second.map);
        Assert.assertEquals("The original SPD generator must reproduce the initial Mob roster",
                firstMobs, describeMobs(second));
    }

    private static List<String> describeMobs(Level level) {
        List<String> rows = new ArrayList<>();
        for (Mob mob : level.mobs) {
            rows.add(mob.getClass().getName() + "@" + mob.pos + ":" + mob.HP + "/" + mob.HT + ":" + mob.cooldown());
        }
        rows.sort(Comparator.naturalOrder());
        return rows;
    }

    private static Level generateFloor(long seed) {
        // Other core tests share libGDX preferences; explicitly reset run modifiers for reproducible generation.
        com.shatteredpixel.shatteredpixeldungeon.SPDSettings.challenges(0);
        com.shatteredpixel.shatteredpixeldungeon.SPDSettings.customSeed("");

        Dungeon.seed = seed;
        Dungeon.daily = false;
        Dungeon.dailyReplay = false;
        Dungeon.init();
        Level level = Dungeon.newLevel();
        Dungeon.level = level;
        Assert.assertNotNull("Original SPD floor generation returned null", level);
        Actor.init();
        Assert.assertTrue("The native Actor scheduler must register the Hero", Actor.all().contains(Dungeon.hero));
        for (Mob mob : level.mobs) {
            Assert.assertTrue("The native Actor scheduler must register every generated Mob", Actor.all().contains(mob));
        }
        return level;
    }

    private static File locateAssetDirectory() {
        Path root = Paths.get(System.getProperty("user.dir"));
        Path direct = root.resolve("src").resolve("main").resolve("assets");
        if (direct.toFile().isDirectory()) return direct.toFile();
        Path nested = root.resolve("core").resolve("src").resolve("main").resolve("assets");
        if (nested.toFile().isDirectory()) return nested.toFile();
        return direct.toFile();
    }

    private static final class AssetRootFiles implements Files {
        private final Files delegate;
        private final File root;

        private AssetRootFiles(Files delegate, File root) {
            this.delegate = delegate;
            this.root = root;
        }

        @Override
        public FileHandle getFileHandle(String path, FileType type) {
            if (type == FileType.Internal || type == FileType.Classpath) return internal(path);
            return delegate.getFileHandle(path, type);
        }

        @Override
        public FileHandle classpath(String path) {
            return internal(path);
        }

        @Override
        public FileHandle internal(String path) {
            return new FileHandle(new File(root, path));
        }

        @Override
        public FileHandle external(String path) {
            return delegate.external(path);
        }

        @Override
        public FileHandle absolute(String path) {
            return delegate.absolute(path);
        }

        @Override
        public FileHandle local(String path) {
            return delegate.local(path);
        }

        @Override
        public String getExternalStoragePath() {
            return delegate.getExternalStoragePath();
        }

        @Override
        public boolean isExternalStorageAvailable() {
            return delegate.isExternalStorageAvailable();
        }

        @Override
        public String getLocalStoragePath() {
            return delegate.getLocalStoragePath();
        }

        @Override
        public boolean isLocalStorageAvailable() {
            return delegate.isLocalStorageAvailable();
        }
    }

    private static final class HeadlessPlatformSupport extends PlatformSupport {
        @Override public void updateDisplaySize() {}
        @Override public void updateSystemUI() {}
        @Override public boolean connectedToUnmeteredNetwork() { return false; }
        @Override public boolean supportsVibration() { return false; }
        @Override public void setupFontGenerators(int pageSize, boolean systemFont) {}
        @Override protected FreeTypeFontGenerator getGeneratorForString(String input) { return null; }
        @Override public String[] splitforTextBlock(String text, boolean multiline) {
            return new String[] { text };
        }
    }
}