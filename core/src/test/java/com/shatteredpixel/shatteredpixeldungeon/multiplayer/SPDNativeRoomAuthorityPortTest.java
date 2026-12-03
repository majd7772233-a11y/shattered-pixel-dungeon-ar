package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.Json;
import org.junit.Assert;
import org.junit.Test;

public class SPDNativeRoomAuthorityPortTest {

    @Test
    public void nativeAdapterUsesTheInjectedGameThreadBoundary() {
        Assert.assertFalse(new SPDNativeRoomAuthorityPort(() -> false).isOnGameThread());
        Assert.assertTrue(new SPDNativeRoomAuthorityPort(() -> true).isOnGameThread());
        Assert.assertFalse(new SPDNativeRoomAuthorityPort(() -> {
            throw new IllegalStateException("thread probe unavailable");
        }).isOnGameThread());
    }

    @Test
    public void hostSeedPreparationIsRejectedOffTheGameThread() {
        Assert.assertFalse(new SPDNativeRoomAuthorityPort(() -> false).prepareHostSeed());
    }

    @Test
    public void nativeAdapterAdvertisesOnlyTheModeItCanProve() {
        SPDNativeRoomAuthorityPort port = new SPDNativeRoomAuthorityPort(() -> true);
        Assert.assertTrue(port.supportsGameMode("COOP_DUNGEON"));
        Assert.assertFalse(port.supportsGameMode("PVP_ARENA"));
        Assert.assertFalse(port.supportsGameMode("DEATHMATCH"));
        Assert.assertFalse(port.supportsGameMode("SURVIVAL"));
        Assert.assertFalse(port.supportsGameMode("UNKNOWN"));
    }

    @Test
    public void completeNativeLevelSnapshotRequiresMatchingNativeIdentityAndRequiredSchema() {
        String snapshot = completeLevelJson(123456L, 1, 0, true, true, true);
        Assert.assertTrue(SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(snapshot, 1, 123456L));
        Assert.assertFalse("A legacy boolean paralysis flag is not the native integer representation",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(
                        snapshot.replace("\\\"paralysed\\\":0", "\\\"paralysed\\\":false"), 1, 123456L));

        Assert.assertFalse("Depth drift must reject the snapshot",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(snapshot, 2, 123456L));
        Assert.assertFalse("Seed drift must reject the snapshot",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(snapshot, 1, 123457L));
        Assert.assertFalse("A non-main branch is not supported",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(
                        completeLevelJson(123456L, 1, 1, true, true, true), 1, 123456L));
        Assert.assertFalse("A missing required collection must reject the snapshot",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(
                        completeLevelJson(123456L, 1, 0, false, true, true), 1, 123456L));
        Assert.assertFalse("Duplicate tile positions must reject the snapshot",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(
                        completeLevelJson(123456L, 1, 0, true, true, false), 1, 123456L));
        Assert.assertFalse("An incomplete hero state must reject the snapshot",
                SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(
                        completeLevelJson(123456L, 1, 0, true, false, true), 1, 123456L));
    }

    private static String completeLevelJson(long seed, int depth, int branch,
                                            boolean includeMappedPositions,
                                            boolean completeHero,
                                            boolean completeTiles) {
        StringBuilder tiles = new StringBuilder("[");
        for (int pos = 0; pos < 64; pos++) {
            if (pos > 0) tiles.append(',');
            int tilePosition = completeTiles || pos != 63 ? pos : 62;
            tiles.append("{\"pos\":").append(tilePosition)
                    .append(",\"terrain\":1,\"passable\":true,\"solid\":false")
                    .append(",\"pit\":false,\"losBlocking\":false,\"flammable\":false")
                    .append(",\"secret\":false,\"avoid\":false,\"water\":false")
                    .append(",\"discoverable\":true,\"openSpace\":true}");
        }
        tiles.append(']');

        String hero = completeHero
                ? "{\"combatBundle\":\"native-hero\",\"inventoryBundle\":\"native-inventory\","
                    + "\"potionStatusBundle\":\"potion-status\",\"scrollStatusBundle\":\"scroll-status\","
                    + "\"nativeInventoryTreeVersion\":1,\"inventoryItemsJson\":\"[]\","
                    + "\"nativeItemEconomyJson\":\"[]\",\"hp\":10,\"ht\":10,\"pos\":1,"
                    + "\"shielding\":0,\"rooted\":false,\"paralysed\":0}"
                : "{\"combatBundle\":\"native-hero\",\"hp\":10,\"ht\":10,\"pos\":1}";

        String mapped = includeMappedPositions ? "[0,1]" : null;
        StringBuilder json = new StringBuilder(4096);
        json.append("{\"schemaVersion\":1,\"depth\":").append(depth)
                .append(",\"branch\":").append(branch)
                .append(",\"seed\":").append(seed)
                .append(",\"width\":8,\"height\":8,\"entrancePos\":0,\"exitPos\":63")
                .append(",\"locked\":false,\"feeling\":\"NONE\"")
                .append(",\"nativeLevelMetadataBundle\":\"native-level-metadata\"")
                .append(",\"tiles\":").append(tiles)
                .append(",\"transitions\":[],\"heaps\":[],\"traps\":[],\"blobs\":[]")
                .append(",\"plants\":[],\"mobs\":[],\"visitedPositions\":[0,1]");
        if (includeMappedPositions) json.append(",\"mappedPositions\":").append(mapped);
        json.append(",\"heroStateJson\":").append(new Json().toJson(hero)).append('}');
        return json.toString();
    }
}