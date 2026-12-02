package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Assert;
import org.junit.Test;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class RoomAuthorityContractParityTest {

    @Test
    public void sharedModeMatrixMatchesLocalRules() throws Exception {
        JsonValue contract = readContract();
        Assert.assertEquals(1, contract.getInt("version"));
        JsonValue modes = contract.get("modes");
        Assert.assertEquals(4, modes.size);
        for (JsonValue mode = modes.child; mode != null; mode = mode.next) {
            RoomAuthorityRules.ModeRules actual = RoomAuthorityRules.forMode(mode.getString("name"));
            Assert.assertNotNull(mode.getString("name"), actual);
            Assert.assertEquals(mode.getInt("minPlayers"), actual.getMinPlayers());
            Assert.assertEquals(mode.getInt("maxPlayers"), actual.getMaxPlayers());
            Assert.assertEquals(mode.getString("playerTargetPolicy"), actual.getPlayerTargetPolicy());
            Assert.assertEquals(mode.getString("teamPolicy"), actual.getTeamPolicy());
            Assert.assertEquals(mode.getBoolean("friendlyFireAllowed"), actual.isFriendlyFireAllowed());
            Assert.assertEquals(mode.getBoolean("reviveAllowed"), actual.isReviveAllowed());
            Assert.assertEquals(mode.getBoolean("autoRespawnAllowed"), actual.isAutoRespawnAllowed());
            Assert.assertEquals(mode.getBoolean("sharedMap"), actual.isSharedMap());
            Assert.assertEquals(mode.getString("deathBehavior"), actual.getDeathBehavior());
        }
        Assert.assertNull(RoomAuthorityRules.forMode("UNKNOWN"));
    }

    @Test
    public void roomStatusProjectionMatchesSharedWorkerCases() throws Exception {
        JsonValue cases = readContract().get("roomStatusProjectionCases");
        Assert.assertNotNull(cases);
        Assert.assertTrue(cases.size > 0);
        for (JsonValue item = cases.child; item != null; item = item.next) {
            String actual = RoomAuthorityRules.projectRoomStatus(
                    item.getString("gameMode"),
                    item.getString("gameStatus"),
                    item.getString("storedRoomStatus"),
                    item.getBoolean("roomClosed"),
                    item.getBoolean("enoughPlayers"),
                    item.getBoolean("allReady"),
                    item.getBoolean("snapshotReady"),
                    item.getBoolean("publisherPresent"),
                    item.getBoolean("publisherReady"));
            Assert.assertEquals(item.getString("id"), item.getString("expected"), actual);
        }
    }

    @Test
    public void roomHeroClassMetadataAndNativeLanReadyAllowlistStayDistinct() {
        for (HeroClass heroClass : HeroClass.values()) {
            Assert.assertTrue(heroClass.name(),
                    RoomAuthorityProtocol.isKnownHeroClassName(heroClass.name()));
        }
        String[] lanReadyClasses = {"WARRIOR", "MAGE", "ROGUE", "HUNTRESS", "DUELIST"};
        for (String className : lanReadyClasses) {
            Assert.assertTrue(className, RoomAuthorityProtocol.isSupportedHeroClassName(className));
        }
        Assert.assertFalse("Cleric is a known game class but is not yet Native LAN Ready-supported",
                RoomAuthorityProtocol.isSupportedHeroClassName("CLERIC"));
        Assert.assertFalse(RoomAuthorityProtocol.isKnownHeroClassName("ARCHER"));
        Assert.assertFalse(RoomAuthorityProtocol.isKnownHeroClassName(null));
    }

    @Test
    public void messageClassificationMatchesSharedContract() throws Exception {
        JsonValue contract = readContract();
        assertMessageTypes(contract.get("clientOperations"), true);
        assertMessageTypes(contract.get("authorityNotifications"), false);
        assertMessageTypes(contract.get("correlationResponses"), false);

        for (JsonValue item = contract.get("clientOperations").child;
             item != null; item = item.next) {
            MessageType type = MessageType.valueOf(item.asString());
            Assert.assertTrue(RoomAuthorityProtocol.isClientCommand(type));
        }
        for (JsonValue item = contract.get("authorityNotifications").child;
             item != null; item = item.next) {
            MessageType type = MessageType.valueOf(item.asString());
            Assert.assertTrue(RoomAuthorityProtocol.isAuthorityNotification(type));
        }
        for (JsonValue item = contract.get("correlationResponses").child;
             item != null; item = item.next) {
            MessageType type = MessageType.valueOf(item.asString());
            Assert.assertTrue(RoomAuthorityProtocol.isCorrelationResponse(type));
        }
        // HERO_SELECT is a local-LAN room command, not a Worker-backed internet operation.
        Assert.assertTrue(RoomAuthorityProtocol.isClientCommand(MessageType.HERO_SELECT));
        Assert.assertTrue(RoomAuthorityProtocol.requiresMembership(MessageType.HERO_SELECT));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.HERO_SELECT));
        Assert.assertTrue(RoomAuthorityProtocol.requiresMembership(MessageType.READY));
        Assert.assertTrue(RoomAuthorityProtocol.requiresMembership(MessageType.MATCH_START));
        Assert.assertTrue(RoomAuthorityProtocol.requiresMembership(MessageType.LEAVE));
        Assert.assertTrue(RoomAuthorityProtocol.requiresRoomOwner(MessageType.MATCH_START));
    }

    @Test
    public void nativeGameplayFramesStayOutsideRoomCommandAllowlist() {
        MessageType[] clientGameplayFrames = {
                MessageType.ACTION, MessageType.LEVEL_DATA, MessageType.LEVEL_READY,
                MessageType.RESYNC, MessageType.RECONNECT, MessageType.COMBAT_REQUEST,
                MessageType.EVENT_BATCH, MessageType.SNAPSHOT, MessageType.ACTION_ACCEPTED,
                MessageType.LEVEL_PUBLISHER_CHANGED
        };
        for (MessageType type : clientGameplayFrames) {
            Assert.assertFalse(type.name(), RoomAuthorityProtocol.isClientCommand(type));
            Assert.assertFalse(type.name(), RoomAuthorityProtocol.requiresMembership(type));
        }

        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.ACTION));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.LEVEL_DATA));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.LEVEL_READY));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.RESYNC));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.RECONNECT));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.COMBAT_REQUEST));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.EVENT_BATCH));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.SNAPSHOT));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.ACTION_ACCEPTED));
    }

    private static void assertMessageTypes(JsonValue source, boolean clientCommands) {
        Assert.assertNotNull(source);
        Assert.assertTrue(source.isArray());
        for (JsonValue item = source.child; item != null; item = item.next) {
            Assert.assertTrue(item.isString());
            Assert.assertNotNull(MessageType.valueOf(item.asString()));
        }
    }

    private static JsonValue readContract() throws Exception {
        try (InputStream input = RoomAuthorityContractParityTest.class
                .getResourceAsStream("/room-authority-contract-v1.json")) {
            Assert.assertNotNull("Shared room authority contract must be on the test classpath", input);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) >= 0) {
                if (count > 0) bytes.write(buffer, 0, count);
            }
            return new JsonReader().parse(new String(bytes.toByteArray(), StandardCharsets.UTF_8));
        }
    }
}
