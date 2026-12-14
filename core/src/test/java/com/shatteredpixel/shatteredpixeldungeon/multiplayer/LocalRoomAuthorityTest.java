package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class LocalRoomAuthorityTest {

    @Test
    public void invitationProofBindsConnectionAndIsConsumedOnce() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "host-create", "spoofed-host")).isAccepted());

        String ticket = authority.createInvitation(host);
        LocalRoomAuthority.InviteChallenge first = authority.beginPeerAuthentication("guest-connection-a");
        LocalRoomAuthority.InviteChallenge second = authority.beginPeerAuthentication("guest-connection-b");
        LocalRoomAuthority.InviteChallenge guestView = LocalRoomAuthority.InviteChallenge.fromWire(
                first.getAuthorityId(), first.getConnectionId(), first.getChallengeId(), first.getNonce());
        String proof = LocalRoomAuthority.createInvitationProof(ticket, guestView);

        Assert.assertNull("A proof must not authenticate a different socket challenge",
                authority.authenticatePeer(second, proof));
        LocalRoomAuthority.Session guest = authority.authenticatePeer(first, proof);
        Assert.assertNotNull(guest);
        Assert.assertEquals(LocalRoomAuthority.Role.GUEST, guest.getRole());
        Assert.assertNotEquals("guest-supplied IDs are never accepted", "spoofed-host", guest.getPlayerId());
        Assert.assertArrayEquals(LocalRoomAuthority.deriveInvitationSessionKey(ticket, guestView),
                guest.getIntegrityKey());

        NetworkMessage frame = command(MessageType.READY,
                "{\"ready\":false}", "authenticated-frame", guest.getPlayerId());
        String frameTag = LocalRoomAuthority.createFrameAuthenticationTag(guest.getIntegrityKey(), frame);
        Assert.assertTrue("A valid per-frame MAC must bind the connection identity",
                authority.verifyAuthenticatedFrame(guest, frame, frameTag));
        NetworkMessage sequenceTamper = command(MessageType.READY,
                "{\"ready\":false}", "authenticated-frame", guest.getPlayerId());
        sequenceTamper.sequence++;
        Assert.assertFalse("Sequence changes invalidate the frame MAC",
                authority.verifyAuthenticatedFrame(guest, sequenceTamper, frameTag));
        NetworkMessage identityTamper = command(MessageType.READY,
                "{\"ready\":false}", "authenticated-frame", "another-player");
        Assert.assertFalse("The envelope sender must match the authenticated connection",
                authority.verifyAuthenticatedFrame(guest, identityTamper, frameTag));

        LocalRoomAuthority.InviteChallenge replay = authority.beginPeerAuthentication("guest-connection-c");
        Assert.assertNull("Invitation tickets are one-use", authority.authenticatePeer(replay, proof));
        authority.disconnect(guest);
        Assert.assertFalse("Stale sessions cannot authenticate later frames",
                authority.verifyAuthenticatedFrame(guest, frame, frameTag));
    }

    @Test
    public void hostAndGuestShareOneRoomLifecycleAndNativeSequence() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();

        LocalRoomAuthority.Result create = authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create-1", "untrusted-sender"));
        Assert.assertTrue(create.getErrorCode(), create.isAccepted());
        Assert.assertTrue(hasMessage(create, MessageType.ACK));
        Assert.assertTrue("Create must announce the real initial level publisher",
                hasMessage(create, MessageType.LEVEL_PUBLISHER_CHANGED));
        Assert.assertTrue(hasMessage(create, MessageType.ROOM_STATE));
        assertRoomState(lastMessage(create, MessageType.ROOM_STATE), "LOBBY", 1, false, "host-player");
        Assert.assertEquals(7L, port.world.sequence);

        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-connection");
        LocalRoomAuthority.Result join = authority.handle(guest,
                command(MessageType.JOIN_ROOM, "{}", "join-1", "host-player"));
        Assert.assertTrue(join.getErrorCode(), join.isAccepted());
        Assert.assertFalse("A lobby join must not fabricate a Native SPD PLAYER_JOINED event",
                hasMessage(join, MessageType.PLAYER_JOINED));
        assertRoomState(lastMessage(join, MessageType.ROOM_STATE), "LOBBY", 2, false, "host-player");
        Assert.assertEquals("JOIN must not advance the native world sequence", 7L, port.world.sequence);

        LocalRoomAuthority.Result hostReady = authority.handle(host, readyCommand("host-ready", "attacker-id", 7));
        Assert.assertTrue(hostReady.getErrorCode(), hostReady.isAccepted());
        LocalRoomAuthority.Result guestReady = authority.handle(guest, readyCommand("guest-ready", "host-player", 7));
        Assert.assertTrue(guestReady.getErrorCode(), guestReady.isAccepted());
        assertRoomState(lastMessage(guestReady, MessageType.ROOM_STATE), "READY", 2, true, "host-player");
        Assert.assertEquals("READY proofs are bound to port seed/sequence, not envelope sequence",
                7L, port.world.sequence);

        LocalRoomAuthority.Result start = authority.handle(host, command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}",
                "start-1", "forged-owner"));
        Assert.assertTrue(start.getErrorCode(), start.isAccepted());
        Assert.assertTrue(hasMessage(start, MessageType.MATCH_START));
        Assert.assertTrue(hasMessage(start, MessageType.SNAPSHOT));
        assertRoomState(lastMessage(start, MessageType.ROOM_STATE), "PLAYING", 2, true, "host-player");
        Assert.assertEquals("Room-control commands must not fabricate world sequence ticks",
                7L, port.world.sequence);

        LocalRoomAuthority.Result guestStart = authority.handle(guest, command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}",
                "guest-start", "host-player"));
        Assert.assertFalse(guestStart.isAccepted());
        Assert.assertEquals("MATCH_START_AUTHORITY_REQUIRED", guestStart.getErrorCode());
    }

    @Test
    public void authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "legacy-gate-create", null)).isAccepted());

        LocalRoomAuthority.Session guest = connectGuest(authority, host, "legacy-gate-guest-connection");
        Assert.assertTrue(authority.handle(guest,
                command(MessageType.JOIN_ROOM, "{}", "legacy-gate-join", null)).isAccepted());
        Assert.assertEquals(7L, port.world.sequence);

        MessageType[] forbiddenClientFrames = {
                MessageType.ACTION, MessageType.LEVEL_DATA, MessageType.LEVEL_READY,
                MessageType.RESYNC, MessageType.RECONNECT, MessageType.COMBAT_REQUEST,
                MessageType.EVENT_BATCH, MessageType.SNAPSHOT, MessageType.ACTION_ACCEPTED,
                MessageType.LEVEL_PUBLISHER_CHANGED
        };
        for (MessageType type : forbiddenClientFrames) {
            LocalRoomAuthority.Result result = authority.handle(guest,
                    command(type, "{}", "legacy-gate-" + type.name(), "spoofed-sender"));
            Assert.assertFalse(type.name(), result.isAccepted());
            Assert.assertEquals(type.name(), "UNSUPPORTED_ROOM_OPERATION", result.getErrorCode());
            Assert.assertEquals(type.name(), 1, result.getDeliveries().size());
            LocalRoomAuthority.Delivery rejection = result.getDeliveries().get(0);
            Assert.assertEquals(type.name(), MessageType.ERROR, rejection.getMessage().messageType);
            Assert.assertEquals(type.name(), guest.getPlayerId(), rejection.getRecipientPlayerId());
            Assert.assertEquals("Rejected gameplay frames must not advance Native sequence",
                    7L, port.world.sequence);
        }
    }

    @Test
    public void authenticatedHeroSelectionUpdatesRosterAndInvalidatesOnlyItsReadyProof() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "hero-select-create", null)).isAccepted());

        LocalRoomAuthority.Session guest = connectGuest(authority, host, "hero-select-guest-connection");
        Assert.assertTrue(authority.handle(guest,
                command(MessageType.JOIN_ROOM, "{}", "hero-select-join", null)).isAccepted());

        LocalRoomAuthority.Result invalid = authority.handle(guest,
                command(MessageType.HERO_SELECT, "{\"className\":\"ARCHER\"}",
                        "hero-select-invalid", "spoofed-id"));
        Assert.assertFalse(invalid.isAccepted());
        Assert.assertEquals("INVALID_HERO_CLASS", invalid.getErrorCode());

        LocalRoomAuthority.Result selected = authority.handle(guest,
                command(MessageType.HERO_SELECT, "{\"className\":\"MAGE\"}",
                        "hero-select-mage", "spoofed-id"));
        Assert.assertTrue(selected.getErrorCode(), selected.isAccepted());
        Assert.assertTrue(hasDirectMessage(selected, MessageType.ACK, guest.getPlayerId()));
        JsonValue selectedState = new JsonReader().parse(lastMessage(selected, MessageType.ROOM_STATE).payloadJson);
        Assert.assertEquals("LOBBY", selectedState.getString("roomStatus"));
        Assert.assertEquals(7L, selectedState.getLong("sequence"));
        assertMemberClassAndReady(selectedState, guest.getPlayerId(), "MAGE", false);

        Assert.assertTrue(authority.handle(host, readyCommand(
                "hero-select-host-ready", host.getPlayerId(), 7L)).isAccepted());
        LocalRoomAuthority.Result guestReady = authority.handle(guest, readyCommand(
                "hero-select-guest-ready", guest.getPlayerId(), 7L, "MAGE"));
        Assert.assertTrue(guestReady.getErrorCode(), guestReady.isAccepted());
        JsonValue readyState = new JsonReader().parse(lastMessage(guestReady, MessageType.ROOM_STATE).payloadJson);
        Assert.assertEquals("READY", readyState.getString("roomStatus"));
        Assert.assertTrue(readyState.getBoolean("allReady"));

        LocalRoomAuthority.Result changed = authority.handle(guest,
                command(MessageType.HERO_SELECT, "{\"className\":\"ROGUE\"}",
                        "hero-select-rogue", null));
        Assert.assertTrue(changed.getErrorCode(), changed.isAccepted());
        JsonValue lobby = new JsonReader().parse(lastMessage(changed, MessageType.ROOM_STATE).payloadJson);
        Assert.assertEquals("LOBBY", lobby.getString("roomStatus"));
        Assert.assertFalse(lobby.getBoolean("allReady"));
        assertMemberClassAndReady(lobby, guest.getPlayerId(), "ROGUE", false);
        assertMemberClassAndReady(lobby, host.getPlayerId(), "WARRIOR", true);
        Assert.assertEquals(7L, port.world.sequence);

        LocalRoomAuthority.Result noMember = authority.handle(
                connectGuest(authority, host, "hero-select-unjoined-connection"),
                command(MessageType.HERO_SELECT, "{\"className\":\"DUELIST\"}",
                        "hero-select-non-member", null));
        Assert.assertFalse(noMember.isAccepted());
        Assert.assertEquals("ROOM_MEMBERSHIP_REQUIRED", noMember.getErrorCode());

        Assert.assertTrue(authority.handle(guest, readyCommand(
                "hero-select-guest-rogue-ready", guest.getPlayerId(), 7L, "ROGUE")).isAccepted());
        LocalRoomAuthority.Result start = authority.handle(host, command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}",
                "hero-select-start", "untrusted-owner"));
        Assert.assertTrue(start.getErrorCode(), start.isAccepted());

        LocalRoomAuthority.Result locked = authority.handle(guest,
                command(MessageType.HERO_SELECT, "{\"className\":\"DUELIST\"}",
                        "hero-select-after-start", null));
        Assert.assertFalse(locked.isAccepted());
        Assert.assertEquals("HERO_SELECTION_LOCKED", locked.getErrorCode());
        Assert.assertEquals(7L, port.world.sequence);
    }

    private static void assertMemberClassAndReady(JsonValue room, String playerId,
                                                   String expectedClass, boolean expectedReady) {
        JsonValue members = room.get("members");
        Assert.assertNotNull(members);
        for (JsonValue member = members.child; member != null; member = member.next) {
            if (playerId.equals(member.getString("playerId"))) {
                Assert.assertEquals(expectedClass, member.getString("className"));
                Assert.assertEquals(expectedReady, member.getBoolean("ready"));
                return;
            }
        }
        Assert.fail("Room roster omitted player " + playerId);
    }

    @Test
    public void preWorldLobbyCanCreateAndJoinWithoutInventingSnapshotOrSequence() {
        FakeNativePort port = new FakeNativePort();
        port.world = new LocalRoomAuthority.WorldState(2468L, 0L, 0, 0, false, null, -1L, false, false);
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        LocalRoomAuthority.Result create = authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "pre-world-create", "untrusted-host-claim"));
        Assert.assertTrue(create.getErrorCode(), create.isAccepted());
        JsonValue created = new JsonReader().parse(lastMessage(create, MessageType.ROOM_STATE).payloadJson);
        Assert.assertEquals("LOBBY", created.getString("roomStatus"));
        Assert.assertEquals(0, created.getInt("depth"));
        Assert.assertEquals(0L, created.getLong("sequence"));
        Assert.assertFalse(created.getBoolean("worldSnapshotReady"));
        Assert.assertFalse(hasMessage(create, MessageType.SNAPSHOT));

        LocalRoomAuthority.Session guest = connectGuest(authority, host, "pre-world-guest-connection");
        LocalRoomAuthority.Result join = authority.handle(guest,
                command(MessageType.JOIN_ROOM, "{}", "pre-world-join", "host-player"));
        Assert.assertTrue(join.getErrorCode(), join.isAccepted());
        JsonValue joined = new JsonReader().parse(lastMessage(join, MessageType.ROOM_STATE).payloadJson);
        Assert.assertEquals(2, joined.getInt("memberCount"));
        Assert.assertEquals(0, joined.getInt("depth"));
        Assert.assertEquals(0L, joined.getLong("sequence"));
        Assert.assertFalse(joined.getBoolean("worldSnapshotReady"));

        String hero = "{\"hp\":20,\"ht\":20,\"pos\":3,\"shielding\":0}";
        String readyPayload = new com.badlogic.gdx.utils.Json().toJson(hero);
        String payload = "{\"ready\":true,\"seed\":2468,\"sequence\":0,\"className\":\"WARRIOR\",\"heroStateJson\":" + readyPayload + "}";
        LocalRoomAuthority.Result ready = authority.handle(guest,
                command(MessageType.READY, payload, "pre-world-ready", guest.getPlayerId()));
        Assert.assertFalse(ready.isAccepted());
        Assert.assertEquals("ROOM_START_SNAPSHOT_REQUIRED", ready.getErrorCode());
        Assert.assertEquals(0L, port.world.sequence);
    }

    @Test
    public void malformedPreWorldStateCannotCreateASeedOnlyLobby() {
        LocalRoomAuthority.WorldState[] invalidWorlds = new LocalRoomAuthority.WorldState[] {
                new LocalRoomAuthority.WorldState(2468L, 1L, 0, 0, false, null, -1L, false, false),
                new LocalRoomAuthority.WorldState(2468L, 0L, 0, 0, true, null, -1L, false, false),
                new LocalRoomAuthority.WorldState(2468L, 0L, 0, 1, false, null, -1L, false, false),
                new LocalRoomAuthority.WorldState(2468L, 0L, 0, 0, false, null, -1L, false, true)
        };
        for (int i = 0; i < invalidWorlds.length; i++) {
            FakeNativePort port = new FakeNativePort();
            port.world = invalidWorlds[i];
            LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "invalid-pre-world-" + i, port);
            LocalRoomAuthority.Result create = authority.handle(authority.getHostSession(),
                    command(MessageType.CREATE_ROOM, "{\"gameMode\":\"COOP_DUNGEON\"}",
                            "invalid-pre-world-create-" + i, "host-player"));
            Assert.assertFalse(create.isAccepted());
            Assert.assertEquals("NATIVE_AUTHORITY_UNAVAILABLE", create.getErrorCode());
            Assert.assertEquals(0, port.claimPublisherCalls);
        }
    }

    @Test
    public void preWorldSurvivalRoomFailsClosedUntilAnInitialWorldExists() {
        FakeNativePort port = new FakeNativePort();
        port.supportSurvival = true;
        port.world = new LocalRoomAuthority.WorldState(2468L, 0L, 0, 0, false, null, -1L, false, false);
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Result create = authority.handle(authority.getHostSession(),
                command(MessageType.CREATE_ROOM, "{\"gameMode\":\"SURVIVAL\"}", "pre-world-survival", "host-player"));
        Assert.assertFalse(create.isAccepted());
        Assert.assertEquals("ROOM_MODE_REQUIRES_INITIAL_WORLD", create.getErrorCode());
    }

    @Test
    public void staleReadyProofIsRejectedAndCancelResetsReadinessWithoutAdvancingSequence() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-connection");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());

        LocalRoomAuthority.Result stale = authority.handle(guest, readyCommand("stale", null, 8));
        Assert.assertFalse(stale.isAccepted());
        Assert.assertEquals("ROOM_WORLD_NOT_SYNCHRONIZED", stale.getErrorCode());

        Assert.assertTrue(authority.handle(host, readyCommand("host-ready", null, 7)).isAccepted());
        Assert.assertTrue(authority.handle(guest, readyCommand("guest-ready", "host-player", 7)).isAccepted());
        LocalRoomAuthority.Result cancel = authority.handle(host, command(MessageType.MATCH_START,
                "{\"operation\":\"CANCEL\"}", "cancel", null));
        Assert.assertTrue(cancel.getErrorCode(), cancel.isAccepted());
        assertRoomState(lastMessage(cancel, MessageType.ROOM_STATE), "LOBBY", 2, false, "host-player");
        Assert.assertEquals(7L, port.world.sequence);
    }

    @Test
    public void failedNativePreflightAndWrongThreadNeverProduceSuccessfulStart() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-connection");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());
        Assert.assertTrue(authority.handle(host, readyCommand("host-ready", null, 7)).isAccepted());
        Assert.assertTrue(authority.handle(guest, readyCommand("guest-ready", null, 7)).isAccepted());

        port.allowStart = false;
        LocalRoomAuthority.Result rejected = authority.handle(host, command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}", "start", null));
        Assert.assertFalse(rejected.isAccepted());
        Assert.assertEquals("NATIVE_AUTHORITY_REJECTED_MATCH_START", rejected.getErrorCode());

        port.onGameThread = false;
        LocalRoomAuthority.Result wrongThread = authority.handle(host, command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}", "start-2", null));
        Assert.assertFalse(wrongThread.isAccepted());
        Assert.assertEquals("ROOM_AUTHORITY_WRONG_THREAD", wrongThread.getErrorCode());
        LocalRoomAuthority.Result wrongThreadDisconnect = authority.disconnect(host);
        Assert.assertFalse(wrongThreadDisconnect.isAccepted());
        Assert.assertEquals("ROOM_AUTHORITY_WRONG_THREAD", wrongThreadDisconnect.getErrorCode());
        Assert.assertTrue("A rejected off-thread callback must retain its authenticated session",
                authority.isCurrentSession(host));
    }

    @Test
    public void lobbyGuestLeaveUsesNativeCleanupWithoutWorldTickOrEvent() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-lobby-leave");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());

        LocalRoomAuthority.Result leave = authority.handle(guest,
                command(MessageType.LEAVE, "{}", "lobby-leave", null));
        Assert.assertTrue(leave.getErrorCode(), leave.isAccepted());
        Assert.assertEquals(1, port.playerLeaveCalls);
        Assert.assertEquals(guest.getPlayerId(), port.lastLeavingPlayerId);
        Assert.assertFalse(port.lastLeaveInMatch);
        Assert.assertEquals("Lobby cleanup must not advance the Native world sequence", 7L, port.world.sequence);
        Assert.assertFalse("Lobby leave must not fabricate a Native event batch",
                hasMessage(leave, MessageType.EVENT_BATCH));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.ACK, guest.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.ROOM_STATE, guest.getPlayerId()));
        NetworkMessage left = lastMessage(leave, MessageType.PLAYER_LEFT);
        Assert.assertNotNull(left);
        Assert.assertTrue(left.payloadJson.contains(guest.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.PLAYER_LEFT, host.getPlayerId()));
        Assert.assertEquals(1, new JsonReader().parse(lastMessage(leave, MessageType.ROOM_STATE).payloadJson)
                .getInt("memberCount"));
        Assert.assertTrue("The authenticated connection remains valid for cached leave retries",
                authority.isCurrentSession(guest));

        LocalRoomAuthority.Result retry = authority.handle(guest,
                command(MessageType.LEAVE, "{}", "lobby-leave", null));
        Assert.assertTrue(retry.isAccepted());
        Assert.assertEquals("An idempotent retry must not repeat Native cleanup", 1, port.playerLeaveCalls);
    }

    @Test
    public void guestLeaveAdvancesSequenceOnlyThroughNativeCommitAndHostLossClosesRoom() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-connection");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());
        LocalRoomAuthority.Session remainingGuest = connectGuest(authority, host, "remaining-guest-connection");
        Assert.assertTrue(authority.handle(remainingGuest,
                command(MessageType.JOIN_ROOM, "{}", "join-remaining", null)).isAccepted());
        Assert.assertTrue(authority.handle(host, readyCommand("host-ready", null, 7)).isAccepted());
        Assert.assertTrue(authority.handle(guest, readyCommand("guest-ready", null, 7)).isAccepted());
        Assert.assertTrue(authority.handle(remainingGuest,
                readyCommand("remaining-ready", null, 7)).isAccepted());
        NetworkMessage startCommand = command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}", "start", null);
        Assert.assertTrue(authority.handle(host, startCommand).isAccepted());

        LocalRoomAuthority.Result leave = authority.handle(guest, command(MessageType.LEAVE, "{}", "leave", null));
        Assert.assertTrue(leave.getErrorCode(), leave.isAccepted());
        NetworkMessage left = lastMessage(leave, MessageType.EVENT_BATCH);
        Assert.assertEquals(8L, left.sequence);
        Assert.assertTrue(left.payloadJson.contains("\"eventType\":\"PLAYER_LEFT\""));
        Assert.assertTrue(left.payloadJson.contains(guest.getPlayerId()));
        Assert.assertFalse("The leaver must not receive the world event a second time",
                hasDirectMessage(leave, MessageType.EVENT_BATCH, guest.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.EVENT_BATCH, host.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.EVENT_BATCH, remainingGuest.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.ROOM_STATE, guest.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.ROOM_STATE, host.getPlayerId()));
        for (LocalRoomAuthority.Delivery delivery : leave.getDeliveries()) {
            Assert.assertFalse(delivery.isBroadcast());
            MessageType type = delivery.getMessage().messageType;
            if (type == MessageType.EVENT_BATCH || type == MessageType.PLAYER_LEFT
                    || type == MessageType.LEVEL_PUBLISHER_CHANGED) {
                Assert.assertNotEquals(guest.getPlayerId(), delivery.getRecipientPlayerId());
            }
        }
        Assert.assertEquals("Native port owns the only world-sequence increment", 8L, port.world.sequence);

        LocalRoomAuthority.Result startRetry = authority.handle(host, startCommand);
        Assert.assertTrue(startRetry.isAccepted());
        Assert.assertTrue("A start retry retains its correlation receipt", hasMessage(startRetry, MessageType.ACK));
        Assert.assertTrue("A start retry returns a fresh room projection", hasMessage(startRetry, MessageType.ROOM_STATE));
        Assert.assertFalse("A start retry must not rebroadcast MATCH_START", hasMessage(startRetry, MessageType.MATCH_START));
        Assert.assertFalse("A start retry must not rebroadcast a potentially large SNAPSHOT",
                hasMessage(startRetry, MessageType.SNAPSHOT));
        Assert.assertFalse("A start retry must not rebroadcast sequenced events", hasMessage(startRetry, MessageType.EVENT_BATCH));
        NetworkMessage retriedState = lastMessage(startRetry, MessageType.ROOM_STATE);
        Assert.assertEquals(8L, retriedState.sequence);
        Assert.assertEquals(2, new JsonReader().parse(retriedState.payloadJson).getInt("memberCount"));

        NetworkMessage repeatedLeave = command(MessageType.LEAVE, "{}", "leave", null);
        LocalRoomAuthority.Result replay = authority.handle(guest, repeatedLeave);
        Assert.assertTrue(replay.isAccepted());
        Assert.assertFalse("An idempotent LEAVE retry must not replay EVENT_BATCH",
                hasMessage(replay, MessageType.EVENT_BATCH));
        LocalRoomAuthority.Result newCommand = authority.handle(guest,
                command(MessageType.JOIN_ROOM, "{}", "new-after-leave", null));
        Assert.assertFalse(newCommand.isAccepted());
        Assert.assertEquals("ROOM_SESSION_ROOM_LEFT", newCommand.getErrorCode());

        LocalRoomAuthority.Result hostDisconnected = authority.disconnect(host);
        Assert.assertTrue(hostDisconnected.isAccepted());
        Assert.assertTrue(hasDirectMessage(hostDisconnected, MessageType.ROOM_STATE, remainingGuest.getPlayerId()));
        assertRoomState(lastMessage(hostDisconnected, MessageType.ROOM_STATE), "CLOSED", 0, false, null);
        Assert.assertFalse(authority.isCurrentSession(host));
    }

    @Test
    public void hostLeaveClosesRoomAndNotifiesConnectedGuestBeforeRevokingItsSession() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-host-leave");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());

        LocalRoomAuthority.Result leave = authority.handle(host, command(MessageType.LEAVE, "{}", "host-leave", null));
        Assert.assertTrue(leave.getErrorCode(), leave.isAccepted());
        Assert.assertTrue(hasDirectMessage(leave, MessageType.ACK, host.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.ROOM_STATE, host.getPlayerId()));
        Assert.assertTrue(hasDirectMessage(leave, MessageType.ROOM_STATE, guest.getPlayerId()));
        for (LocalRoomAuthority.Delivery delivery : leave.getDeliveries()) {
            Assert.assertFalse(delivery.isBroadcast());
            Assert.assertTrue(host.getPlayerId().equals(delivery.getRecipientPlayerId())
                    || guest.getPlayerId().equals(delivery.getRecipientPlayerId()));
        }
        assertRoomState(lastMessage(leave, MessageType.ROOM_STATE), "CLOSED", 0, false, null);
        Assert.assertFalse(authority.isCurrentSession(guest));
    }

    @Test
    public void nonPublisherDisconnectRetainsRosterEntryAndClearsReadinessWithoutWorldTick() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-disconnect");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());
        Assert.assertTrue(authority.handle(host, readyCommand("host-ready", null, 7)).isAccepted());
        Assert.assertTrue(authority.handle(guest, readyCommand("guest-ready", null, 7)).isAccepted());

        LocalRoomAuthority.Result disconnected = authority.disconnect(guest);
        Assert.assertTrue(disconnected.getErrorCode(), disconnected.isAccepted());
        Assert.assertTrue(hasMessage(disconnected, MessageType.READY));
        Assert.assertTrue(hasMessage(disconnected, MessageType.PLAYER_LEFT));
        NetworkMessage state = lastMessage(disconnected, MessageType.ROOM_STATE);
        assertRoomState(state, "LOBBY", 2, false, "host-player");
        JsonValue payload = new JsonReader().parse(state.payloadJson);
        boolean foundDisconnected = false;
        for (JsonValue member = payload.get("members").child; member != null; member = member.next) {
            if (!guest.getPlayerId().equals(member.getString("playerId"))) continue;
            foundDisconnected = true;
            Assert.assertFalse(member.getBoolean("connected"));
            Assert.assertFalse(member.getBoolean("ready"));
            Assert.assertEquals("ALIVE", member.getString("state"));
        }
        Assert.assertTrue("A disconnect keeps the peer in the authoritative room roster", foundDisconnected);
        Assert.assertEquals("Disconnect is not a Native world event", 7L, port.world.sequence);
        Assert.assertFalse(authority.isCurrentSession(guest));
    }

    @Test
    public void publisherDisconnectElectsLiveNativeReplacementAndPublishesSnapshotBeforeTerm() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-publisher");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());

        port.world = new LocalRoomAuthority.WorldState(1234L, 7L, 1, 0, true,
                guest.getPlayerId(), 2L, true, false);
        LocalRoomAuthority.Result disconnected = authority.disconnect(guest);
        Assert.assertTrue(disconnected.getErrorCode(), disconnected.isAccepted());
        Assert.assertTrue(hasMessage(disconnected, MessageType.SNAPSHOT));
        JsonValue publisher = new JsonReader().parse(
                lastMessage(disconnected, MessageType.LEVEL_PUBLISHER_CHANGED).payloadJson);
        Assert.assertEquals("host-player", publisher.getString("publisherId"));
        Assert.assertEquals(3L, publisher.getLong("term"));
        Assert.assertTrue("The preserved snapshot must precede the new publisher term",
                indexOfMessage(disconnected, MessageType.SNAPSHOT)
                        < indexOfMessage(disconnected, MessageType.LEVEL_PUBLISHER_CHANGED));
        assertRoomState(lastMessage(disconnected, MessageType.ROOM_STATE), "LOBBY", 2, false, "host-player");
        Assert.assertEquals(7L, port.world.sequence);
    }

    @Test
    public void publisherDisconnectWithoutReplacementKeepsSnapshotAndSuspendsActiveMatch() throws Exception {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-publisher");
        Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join", null)).isAccepted());
        Assert.assertTrue(authority.handle(host, readyCommand("host-ready", null, 7)).isAccepted());
        Assert.assertTrue(authority.handle(guest, readyCommand("guest-ready", null, 7)).isAccepted());
        Assert.assertTrue(authority.handle(host, command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}",
                "start", null)).isAccepted());

        port.world = new LocalRoomAuthority.WorldState(1234L, 7L, 1, 0, true,
                guest.getPlayerId(), 2L, true, false);
        port.allowPublisherElection = false;
        LocalRoomAuthority.Result disconnected = authority.disconnect(guest);
        Assert.assertTrue(disconnected.getErrorCode(), disconnected.isAccepted());
        Assert.assertTrue("Worker preserves a complete snapshot even without a replacement publisher",
                hasMessage(disconnected, MessageType.SNAPSHOT));
        JsonValue publisher = new JsonReader().parse(
                lastMessage(disconnected, MessageType.LEVEL_PUBLISHER_CHANGED).payloadJson);
        Assert.assertTrue(publisher.get("publisherId").isNull());
        Assert.assertEquals(3L, publisher.getLong("term"));
        assertRoomState(lastMessage(disconnected, MessageType.ROOM_STATE), "SUSPENDED", 2, false, "host-player");
        Assert.assertEquals(7L, port.world.sequence);
    }

    @Test
    public void requestIdReplayIsIdempotentAndCannotBeReboundToDifferentPayload() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        NetworkMessage create = command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "create-once", "untrusted-host-id");

        LocalRoomAuthority.Result first = authority.handle(host, create);
        Assert.assertTrue(first.getErrorCode(), first.isAccepted());
        Assert.assertEquals(1, port.claimPublisherCalls);

        LocalRoomAuthority.Result replay = authority.handle(host, create);
        Assert.assertTrue(replay.getErrorCode(), replay.isAccepted());
        Assert.assertEquals("A duplicate request must not re-claim the native publisher",
                1, port.claimPublisherCalls);
        Assert.assertTrue("A retry must receive a fresh direct ACK and state",
                hasMessage(replay, MessageType.ACK) && hasMessage(replay, MessageType.ROOM_STATE));
        for (LocalRoomAuthority.Delivery delivery : replay.getDeliveries()) {
            Assert.assertEquals("Retries must not rebroadcast to the room",
                    "host-player", delivery.getRecipientPlayerId());
        }

        NetworkMessage rebound = command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"PVP_ARENA\"}", "create-once", "untrusted-host-id");
        LocalRoomAuthority.Result reused = authority.handle(host, rebound);
        Assert.assertFalse(reused.isAccepted());
        Assert.assertEquals("ROOM_REQUEST_ID_REUSED", reused.getErrorCode());
        Assert.assertEquals(1, port.claimPublisherCalls);

        NetworkMessage noRequestId = command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", null, "untrusted-host-id");
        LocalRoomAuthority.Result missing = authority.handle(host, noRequestId);
        Assert.assertFalse(missing.isAccepted());
        Assert.assertEquals("INVALID_REQUEST_ID", missing.getErrorCode());
    }

    @Test
    public void unsupportedNativeModeIsRejectedBeforeRoomCreation() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Result result = authority.handle(authority.getHostSession(),
                command(MessageType.CREATE_ROOM, "{\"gameMode\":\"SURVIVAL\"}", "unsupported-mode", null));
        Assert.assertFalse(result.isAccepted());
        Assert.assertEquals("UNSUPPORTED_GAME_MODE", result.getErrorCode());
        Assert.assertFalse(hasMessage(result, MessageType.ROOM_STATE));
        Assert.assertEquals(0, port.claimPublisherCalls);
    }

    @Test
    public void fullRoomUsesSharedModeCapacityAndNoConnectionClaimCreatesMembership() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"PVP_ARENA\"}", "create", "guest-pretends-host")).isAccepted());
        for (int i = 0; i < 3; i++) {
            LocalRoomAuthority.Session guest = connectGuest(authority, host, "guest-connection-" + i);
            Assert.assertTrue(authority.handle(guest, command(MessageType.JOIN_ROOM, "{}", "join-" + i, null)).isAccepted());
        }
        LocalRoomAuthority.Session extra = connectGuest(authority, host, "extra-connection");
        LocalRoomAuthority.Result full = authority.handle(extra,
                command(MessageType.JOIN_ROOM, "{}", "join-extra", "host-player"));
        Assert.assertFalse(full.isAccepted());
        Assert.assertEquals("ROOM_FULL", full.getErrorCode());
        LocalRoomAuthority.Result roomUpdate = authority.handle(host, command(MessageType.READY,
                "{\"ready\":false}", "unready", null));
        assertRoomState(lastMessage(roomUpdate, MessageType.ROOM_STATE), "LOBBY", 4, false, "host-player");
        for (LocalRoomAuthority.Delivery delivery : roomUpdate.getDeliveries()) {
            Assert.assertFalse(delivery.isBroadcast());
            Assert.assertNotEquals(extra.getPlayerId(), delivery.getRecipientPlayerId());
        }
    }

    @Test
    public void lobbyResumeRotatesCredentialAndExpiresPreviousAndDisconnectedSecrets() {
        FakeTimeSource clock = new FakeTimeSource();
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority(
                "host-player", "host-connection", port, clock);
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "resume-create", null)).isAccepted());

        LocalRoomAuthority.Session first = connectGuest(authority, host, "resume-first-connection");
        String firstCredential = first.getPendingResumeCredential();
        Assert.assertNotNull(firstCredential);
        Assert.assertTrue(authority.handle(first, command(MessageType.JOIN_ROOM, "{}",
                "resume-first-join", null)).isAccepted());
        Assert.assertNull("The authority keeps only the member's credential hash after JOIN",
                first.getPendingResumeCredential());
        String playerId = first.getPlayerId();
        Assert.assertTrue(authority.disconnect(first).isAccepted());
        Assert.assertNull("A closed authority session cannot expose its cleared pending credential",
                first.getPendingResumeCredential());

        LocalRoomAuthority.InviteChallenge resumeChallenge =
                authority.beginPeerAuthentication("resume-second-connection");
        String resumeProof = LocalRoomAuthority.createResumeProof(
                firstCredential, playerId, resumeChallenge);
        LocalRoomAuthority.Session resumed = authority.authenticateResumePeer(
                resumeChallenge, playerId, resumeProof);
        Assert.assertNotNull("A disconnected lobby member can resume", resumed);
        Assert.assertEquals("Resume preserves the authority-owned player ID", playerId, resumed.getPlayerId());
        String rotatedCredential = resumed.getPendingResumeCredential();
        Assert.assertNotNull(rotatedCredential);
        Assert.assertNotEquals("Every successful authentication rotates the next credential",
                firstCredential, rotatedCredential);

        LocalRoomAuthority.InviteChallenge concurrentChallenge =
                authority.beginPeerAuthentication("resume-concurrent-connection");
        Assert.assertNull("A member cannot create a second active authenticated session",
                authority.authenticateResumePeer(concurrentChallenge, playerId,
                        LocalRoomAuthority.createResumeProof(firstCredential, playerId, concurrentChallenge)));

        Assert.assertTrue(authority.handle(resumed, command(MessageType.JOIN_ROOM, "{}",
                "resume-second-join", null)).isAccepted());
        Assert.assertNull("A rotated session drops its transient copy once the member hash is committed",
                resumed.getPendingResumeCredential());
        Assert.assertTrue(authority.disconnect(resumed).isAccepted());
        Assert.assertNull("A resumed session's transient credential is erased on disconnect",
                resumed.getPendingResumeCredential());

        LocalRoomAuthority.InviteChallenge graceChallenge =
                authority.beginPeerAuthentication("resume-grace-connection");
        LocalRoomAuthority.Session graceSession = authority.authenticateResumePeer(
                graceChallenge, playerId,
                LocalRoomAuthority.createResumeProof(firstCredential, playerId, graceChallenge));
        Assert.assertNotNull("The immediately previous token has a bounded lost-ACK grace window",
                graceSession);
        Assert.assertTrue(authority.disconnect(graceSession).isAccepted());

        clock.advance(60001L);
        LocalRoomAuthority.InviteChallenge expiredPreviousChallenge =
                authority.beginPeerAuthentication("resume-expired-previous-connection");
        Assert.assertNull("The previous credential is rejected after its 60-second grace period",
                authority.authenticateResumePeer(expiredPreviousChallenge, playerId,
                        LocalRoomAuthority.createResumeProof(firstCredential, playerId, expiredPreviousChallenge)));

        LocalRoomAuthority.InviteChallenge currentChallenge =
                authority.beginPeerAuthentication("resume-current-connection");
        LocalRoomAuthority.Session current = authority.authenticateResumePeer(currentChallenge, playerId,
                LocalRoomAuthority.createResumeProof(rotatedCredential, playerId, currentChallenge));
        Assert.assertNotNull("The current rotated token remains valid inside its disconnected TTL", current);
        Assert.assertTrue(authority.disconnect(current).isAccepted());

        clock.advance(24L * 60L * 60L * 1000L + 1L);
        LocalRoomAuthority.InviteChallenge expiredCurrentChallenge =
                authority.beginPeerAuthentication("resume-expired-current-connection");
        Assert.assertNull("The disconnected resume credential expires after 24 hours",
                authority.authenticateResumePeer(expiredCurrentChallenge, playerId,
                        LocalRoomAuthority.createResumeProof(rotatedCredential, playerId, expiredCurrentChallenge)));
    }

    @Test
    public void authenticatedRemoteMoveAdmissionBindsGuestAndAcquiresOneRoomLease() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "move-admission");
        NetworkMessage move = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST,
                "{\"expectedSeed\":1234,\"expectedLevelSeed\":444,\"expectedDepth\":1,"
                        + "\"expectedBranch\":0,\"expectedPublisherId\":\"host-player\","
                        + "\"expectedPublisherTerm\":1,\"fromPosition\":3,\"targetPosition\":4}");
        move.requestId = "move-admission-1";
        move.senderId = guest.getPlayerId();
        move.sequence = port.world.sequence;

        LocalRoomAuthority.NativeMoveAdmission admission =
                authority.admitRemoteNativeMoveRequest(guest, move);
        Assert.assertTrue(admission.getErrorCode(), admission.isAdmitted());
        Assert.assertEquals(guest.getPlayerId(), admission.getRequest().playerId);
        Assert.assertEquals(444L, admission.getRequest().expectedLevelSeed);
        Assert.assertEquals(guest.getPlayerId(), admission.getLease().getPlayerId());
        Assert.assertEquals(move.requestId, admission.getLease().getRequestId());
        Assert.assertTrue(admission.getLease().isCurrentOnGameThread());

        NetworkMessage second = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST, move.payloadJson);
        second.requestId = "move-admission-2";
        second.senderId = guest.getPlayerId();
        second.sequence = move.sequence;
        LocalRoomAuthority.NativeMoveAdmission busy = authority.admitRemoteNativeMoveRequest(guest, second);
        Assert.assertFalse(busy.isAdmitted());
        Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", busy.getErrorCode());

        NetworkMessage hostMove = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST, move.payloadJson);
        hostMove.requestId = "host-local-move";
        hostMove.senderId = "host-player";
        hostMove.sequence = move.sequence;
        LocalRoomAuthority.NativeMoveAdmission hostAdmission =
                authority.admitRemoteNativeMoveRequest(authority.getHostSession(), hostMove);
        Assert.assertFalse(hostAdmission.isAdmitted());
        Assert.assertEquals("NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE", hostAdmission.getErrorCode());

        Assert.assertTrue(admission.getLease().release());
    }
    @Test
    public void finalizedNativeMoveCommitsHostSequenceBeforeCachingReceipt() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "move-local-sequence");
        String requestId = "move-local-sequence-request";
        NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                guest.getPlayerId(), requestId, port.world.seed, 444L, port.world.sequence,
                port.world.depth, port.world.branch, port.world.publisherPlayerId,
                port.world.publisherTerm, 3, 4);
        NetworkMessage wire = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST,
                "{\"expectedSeed\":1234,\"expectedLevelSeed\":444,\"expectedDepth\":1,"
                        + "\"expectedBranch\":0,\"expectedPublisherId\":\"host-player\","
                        + "\"expectedPublisherTerm\":1,\"fromPosition\":3,\"targetPosition\":4}");
        wire.requestId = requestId;
        wire.senderId = guest.getPlayerId();
        wire.sequence = port.world.sequence;

        LocalRoomAuthority.NativeMutationLeaseResult acquired = authority.acquireNativeMutationLease(
                guest, requestId, request.expectedSeed, request.expectedSequence,
                request.expectedDepth, request.expectedBranch,
                request.expectedPublisherId, request.expectedPublisherTerm);
        Assert.assertTrue(acquired.getErrorCode(), acquired.isAcquired());

        NativeMoveTransaction.Commit commit = NativeMoveTransactionTest.validCommitFor(request);
        Assert.assertTrue("Test commit must satisfy the real move result validator", commit.isValidFor(request));
        LocalRoomAuthority.Result finalized =
                authority.finalizeNativeMoveCommit(acquired.getLease(), request, wire, commit);

        Assert.assertTrue(finalized.getErrorCode(), finalized.isAccepted());
        Assert.assertEquals(1, port.localSequenceCommitCalls);
        Assert.assertEquals(7L, port.lastExpectedLocalSequence);
        Assert.assertEquals(8L, port.lastCommittedLocalSequence);
        Assert.assertEquals(8L, port.world.sequence);
        Assert.assertTrue(hasDirectMessage(finalized, MessageType.ACTION_ACCEPTED, guest.getPlayerId()));
        Assert.assertTrue(hasMessage(finalized, MessageType.EVENT_BATCH));
        Assert.assertTrue(hasMessage(finalized, MessageType.SNAPSHOT));
        Assert.assertTrue("The Render finalizer still owns the lease until delivery completes",
                acquired.getLease().isOpenForActorContinuation());

        LocalRoomAuthority.Result retry = authority.replayProcessedNativeMoveRequest(guest, wire);
        Assert.assertNotNull("Exact retry must replay the cached receipt", retry);
        Assert.assertTrue(retry.isAccepted());
        Assert.assertTrue(hasDirectMessage(retry, MessageType.ACTION_ACCEPTED, guest.getPlayerId()));
        Assert.assertFalse("Retry must not fan out the EVENT_BATCH again", hasMessage(retry, MessageType.EVENT_BATCH));
        Assert.assertFalse("Retry must not fan out the post-action snapshot again", hasMessage(retry, MessageType.SNAPSHOT));
        Assert.assertTrue(acquired.getLease().release());
    }

    @Test
    public void localSequenceCommitFailureEscapesFinalizerAndDoesNotCacheReceipt() {
        FakeNativePort port = new FakeNativePort();
        port.allowLocalNativeMoveSequenceCommit = false;
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "move-local-sequence-fail");
        String requestId = "move-local-sequence-fail-request";
        NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                guest.getPlayerId(), requestId, port.world.seed, 444L, port.world.sequence,
                port.world.depth, port.world.branch, port.world.publisherPlayerId,
                port.world.publisherTerm, 3, 4);
        NetworkMessage wire = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST,
                "{\"expectedSeed\":1234,\"expectedLevelSeed\":444,\"expectedDepth\":1,"
                        + "\"expectedBranch\":0,\"expectedPublisherId\":\"host-player\","
                        + "\"expectedPublisherTerm\":1,\"fromPosition\":3,\"targetPosition\":4}");
        wire.requestId = requestId;
        wire.senderId = guest.getPlayerId();
        wire.sequence = port.world.sequence;
        LocalRoomAuthority.NativeMutationLeaseResult acquired = authority.acquireNativeMutationLease(
                guest, requestId, request.expectedSeed, request.expectedSequence,
                request.expectedDepth, request.expectedBranch,
                request.expectedPublisherId, request.expectedPublisherTerm);
        Assert.assertTrue(acquired.getErrorCode(), acquired.isAcquired());

        try {
            authority.finalizeNativeMoveCommit(acquired.getLease(), request, wire,
                    NativeMoveTransactionTest.validCommitFor(request));
            Assert.fail("Committed Actor move must not turn a local sequence failure into a normal denial");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("ROOM_NATIVE_MOVE_FINALIZATION_FAILED", expected.getMessage());
            Assert.assertEquals("ROOM_NATIVE_MOVE_LOCAL_SEQUENCE_COMMIT_FAILED",
                    expected.getCause().getMessage());
        }

        Assert.assertEquals(1, port.localSequenceCommitCalls);
        Assert.assertEquals(7L, port.world.sequence);
        Assert.assertNull("Failure must not cache a receipt", authority.replayProcessedNativeMoveRequest(guest, wire));
        Assert.assertTrue("Failed finalization must retain the room-wide lease",
                acquired.getLease().isOpenForActorContinuation());
        Assert.assertTrue("The Render finalizer must quarantine the ambiguous committed world",
                acquired.getLease().quarantineAfterRollbackFailure());
        Assert.assertTrue(acquired.getLease().isQuarantined());
    }

    @Test
    public void nativeMutationLeaseIsExclusiveAcrossMembersAndBlocksLifecycleUntilReleased() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "lease-exclusive");
        LocalRoomAuthority.Session host = authority.getHostSession();

        LocalRoomAuthority.NativeMutationLeaseResult hostResult = authority.acquireNativeMutationLease(
                host, "move-host-1", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertTrue(hostResult.getErrorCode(), hostResult.isAcquired());
        LocalRoomAuthority.NativeMutationLease lease = hostResult.getLease();
        Assert.assertEquals("host-player", lease.getPlayerId());
        Assert.assertEquals("move-host-1", lease.getRequestId());
        Assert.assertTrue(lease.isOpenForActorContinuation());
        Assert.assertTrue(lease.isCurrentOnGameThread());

        LocalRoomAuthority.NativeMutationLeaseResult guestBusy = authority.acquireNativeMutationLease(
                guest, "move-guest-1", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertFalse(guestBusy.isAcquired());
        Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", guestBusy.getErrorCode());

        LocalRoomAuthority.Result leave = authority.handle(guest,
                command(MessageType.LEAVE, "{}", "leave-during-native-mutation", guest.getPlayerId()));
        Assert.assertFalse(leave.isAccepted());
        Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", leave.getErrorCode());
        Assert.assertEquals("A rejected leave must not run Native cleanup", 0, port.playerLeaveCalls);

        port.onGameThread = false;
        Assert.assertFalse("Release must be performed on the game thread", lease.release());
        Assert.assertTrue("Wrong-thread release must retain the reservation",
                lease.isOpenForActorContinuation());
        port.onGameThread = true;
        Assert.assertTrue(lease.release());
        Assert.assertFalse(lease.release());
        Assert.assertFalse(lease.isOpenForActorContinuation());

        LocalRoomAuthority.NativeMutationLeaseResult guestAfterRelease = authority.acquireNativeMutationLease(
                guest, "move-guest-2", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertTrue(guestAfterRelease.getErrorCode(), guestAfterRelease.isAcquired());
        Assert.assertTrue(guestAfterRelease.getLease().release());
    }


    @Test
    public void nativeMutationLeaseBindsOneExactAuthenticatedMoveEnvelopeAndRemoteHero() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "lease-actor-binding");
        String requestId = "lease-bound-request";
        LocalRoomAuthority.NativeMutationLeaseResult acquired = authority.acquireNativeMutationLease(
                guest, requestId, port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, port.world.publisherPlayerId, port.world.publisherTerm);
        Assert.assertTrue(acquired.getErrorCode(), acquired.isAcquired());
        LocalRoomAuthority.NativeMutationLease lease = acquired.getLease();

        com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero actor =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero();
        port.boundRemoteHero = actor;
        port.boundRemotePlayerId = guest.getPlayerId();
        NativeMoveTransaction.Request matching = new NativeMoveTransaction.Request(
                guest.getPlayerId(), requestId, port.world.seed, 901L, port.world.sequence,
                port.world.depth, port.world.branch, port.world.publisherPlayerId,
                port.world.publisherTerm, 10, 11);

        Assert.assertTrue(NativeMoveStepMailboxTransaction.leaseMatchesRequest(
                lease, guest.getPlayerId(), matching));
        Assert.assertFalse("The lease must bind the exact RemoteHero registered for its member",
                lease.isBoundToRemoteHeroOnGameThread(
                        new com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero()));
        Assert.assertTrue(lease.isBoundToRemoteHeroOnGameThread(actor));
        Assert.assertSame(actor, lease.resolveRemoteHeroOnGameThread());
        port.boundRemotePlayerId = "different-player";
        Assert.assertNull(lease.resolveRemoteHeroOnGameThread());
        port.boundRemotePlayerId = guest.getPlayerId();

        NativeMoveTransaction.Request wrongRequest = new NativeMoveTransaction.Request(
                guest.getPlayerId(), "different-request", port.world.seed, 901L, port.world.sequence,
                port.world.depth, port.world.branch, port.world.publisherPlayerId,
                port.world.publisherTerm, 10, 11);
        Assert.assertFalse(NativeMoveStepMailboxTransaction.leaseMatchesRequest(
                lease, guest.getPlayerId(), wrongRequest));

        NativeMoveTransaction.Request wrongPublisher = new NativeMoveTransaction.Request(
                guest.getPlayerId(), requestId, port.world.seed, 901L, port.world.sequence,
                port.world.depth, port.world.branch, "different-publisher",
                port.world.publisherTerm, 10, 11);
        Assert.assertFalse(NativeMoveStepMailboxTransaction.leaseMatchesRequest(
                lease, guest.getPlayerId(), wrongPublisher));

        Assert.assertTrue(lease.release());
    }

    @Test
    public void nativeMutationLeaseBindsHostOnlyToExactLocalHero() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "lease-local-hero-binding");
        LocalRoomAuthority.Session host = authority.getHostSession();

        LocalRoomAuthority.NativeMutationLeaseResult hostResult = authority.acquireNativeMutationLease(
                host, "host-local-hero-request", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, port.world.publisherPlayerId, port.world.publisherTerm);
        Assert.assertTrue(hostResult.getErrorCode(), hostResult.isAcquired());
        LocalRoomAuthority.NativeMutationLease hostLease = hostResult.getLease();

        com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero localHero =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero();
        port.boundLocalHero = localHero;
        port.boundLocalPlayerId = host.getPlayerId();

        Assert.assertTrue(hostLease.isBoundToLocalHeroOnGameThread(localHero));
        Assert.assertSame(localHero, hostLease.resolveLocalHeroOnGameThread());
        Assert.assertFalse(hostLease.isBoundToLocalHeroOnGameThread(
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero()));

        com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero remoteHero =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero();
        port.boundRemoteHero = remoteHero;
        port.boundRemotePlayerId = host.getPlayerId();
        Assert.assertFalse("A HOST lease must not resolve a RemoteHero",
                hostLease.isBoundToRemoteHeroOnGameThread(remoteHero));
        Assert.assertNull(hostLease.resolveRemoteHeroOnGameThread());

        port.boundLocalPlayerId = "different-player";
        Assert.assertFalse(hostLease.isBoundToLocalHeroOnGameThread(localHero));
        Assert.assertNull(hostLease.resolveLocalHeroOnGameThread());
        Assert.assertTrue(hostLease.release());

        LocalRoomAuthority.NativeMutationLeaseResult guestResult = authority.acquireNativeMutationLease(
                guest, "guest-local-hero-request", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, port.world.publisherPlayerId, port.world.publisherTerm);
        Assert.assertTrue(guestResult.getErrorCode(), guestResult.isAcquired());
        LocalRoomAuthority.NativeMutationLease guestLease = guestResult.getLease();
        port.boundLocalPlayerId = guest.getPlayerId();
        Assert.assertFalse("A GUEST lease must not bind the host-local Hero",
                guestLease.isBoundToLocalHeroOnGameThread(localHero));
        Assert.assertNull(guestLease.resolveLocalHeroOnGameThread());
        Assert.assertTrue(guestLease.release());
    }
    @Test
    public void localHostNativeMoveAdmissionBuildsTrustedRequestAndBindsOnlyLocalHero() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "host-native-admission", 3);
        LocalRoomAuthority.Session host = authority.getHostSession();
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero localHero =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero();
        port.boundLocalHero = localHero;
        port.boundLocalPlayerId = host.getPlayerId();

        LocalRoomAuthority.NativeMoveAdmission guestAttempt = authority.admitLocalHostNativeMoveRequest(
                guest, "host-admission-guest", 3, 4, 444L);
        Assert.assertFalse(guestAttempt.isAdmitted());
        Assert.assertEquals("NATIVE_MOVE_HOST_SESSION_REQUIRED", guestAttempt.getErrorCode());

        LocalRoomAuthority.NativeMoveAdmission wrongSource = authority.admitLocalHostNativeMoveRequest(
                host, "host-admission-source", 2, 4, 444L);
        Assert.assertFalse(wrongSource.isAdmitted());
        Assert.assertEquals("NATIVE_MOVE_SOURCE_POSITION_MISMATCH", wrongSource.getErrorCode());

        LocalRoomAuthority.NativeMoveAdmission wrongLevelSeed = authority.admitLocalHostNativeMoveRequest(
                host, "host-admission-level-seed", 3, 4, 445L);
        Assert.assertFalse(wrongLevelSeed.isAdmitted());
        Assert.assertEquals("ROOM_WORLD_NOT_SYNCHRONIZED", wrongLevelSeed.getErrorCode());

        port.boundLocalHero = null;
        LocalRoomAuthority.NativeMoveAdmission missingHero = authority.admitLocalHostNativeMoveRequest(
                host, "host-admission-no-hero", 3, 4, 444L);
        Assert.assertFalse(missingHero.isAdmitted());
        Assert.assertEquals("NATIVE_MOVE_LOCAL_HERO_IDENTITY_REQUIRED", missingHero.getErrorCode());

        port.boundLocalHero = new com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero();
        LocalRoomAuthority.NativeMoveAdmission remoteHeroAsLocal = authority.admitLocalHostNativeMoveRequest(
                host, "host-admission-remote-hero", 3, 4, 444L);
        Assert.assertFalse(remoteHeroAsLocal.isAdmitted());
        Assert.assertEquals("NATIVE_MOVE_LOCAL_HERO_IDENTITY_REQUIRED", remoteHeroAsLocal.getErrorCode());

        port.boundLocalHero = localHero;
        port.onGameThread = false;
        LocalRoomAuthority.NativeMoveAdmission wrongThread = authority.admitLocalHostNativeMoveRequest(
                host, "host-admission-wrong-thread", 3, 4, 444L);
        Assert.assertFalse(wrongThread.isAdmitted());
        Assert.assertEquals("ROOM_AUTHORITY_WRONG_THREAD", wrongThread.getErrorCode());
        port.onGameThread = true;

        LocalRoomAuthority.NativeMoveAdmission accepted = authority.admitLocalHostNativeMoveRequest(
                host, "host-admission-valid", 3, 4, 444L);
        Assert.assertTrue(accepted.getErrorCode(), accepted.isAdmitted());
        Assert.assertEquals(host.getPlayerId(), accepted.getRequest().playerId);
        Assert.assertEquals("host-admission-valid", accepted.getRequest().requestId);
        Assert.assertEquals(port.world.seed, accepted.getRequest().expectedSeed);
        Assert.assertEquals(444L, accepted.getRequest().expectedLevelSeed);
        Assert.assertEquals(port.world.sequence, accepted.getRequest().expectedSequence);
        Assert.assertEquals(3, accepted.getRequest().fromPosition);
        Assert.assertEquals(4, accepted.getRequest().targetPosition);
        Assert.assertTrue(accepted.getLease().isBoundToLocalHeroOnGameThread(localHero));
        Assert.assertSame(localHero, accepted.getLease().resolveLocalHeroOnGameThread());
        Assert.assertFalse(accepted.getLease().isBoundToRemoteHeroOnGameThread(
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero()));

        LocalRoomAuthority.NativeMoveAdmission competing = authority.admitLocalHostNativeMoveRequest(
                host, "host-admission-competing", 3, 4, 444L);
        Assert.assertFalse(competing.isAdmitted());
        Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", competing.getErrorCode());
        Assert.assertTrue(accepted.getLease().release());
    }
    @Test
    public void localHostNativeMoveFinalizationBuildsRecipientBoundCommitAndCachesRequestId() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        startTwoPlayerCoopMatch(authority, "host-native-finalize", 3);
        LocalRoomAuthority.Session host = authority.getHostSession();
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero localHero =
                new com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero();
        port.boundLocalHero = localHero;
        port.boundLocalPlayerId = host.getPlayerId();

        LocalRoomAuthority.NativeMoveAdmission admission = authority.admitLocalHostNativeMoveRequest(
                host, "host-finalize-once", 3, 4, 444L);
        Assert.assertTrue(admission.getErrorCode(), admission.isAdmitted());
        NativeMoveTransaction.Request request = admission.getRequest();
        NativeMoveTransaction.Commit commit = NativeMoveTransactionTest.validCommitFor(request);
        Assert.assertTrue(commit.isValidFor(request));

        LocalRoomAuthority.Result finalized = authority.finalizeLocalHostNativeMoveCommit(
                admission.getLease(), request, commit);
        Assert.assertTrue(finalized.getErrorCode(), finalized.isAccepted());
        Assert.assertTrue(hasDirectMessage(finalized, MessageType.ACTION_ACCEPTED, host.getPlayerId()));
        Assert.assertTrue(hasMessage(finalized, MessageType.EVENT_BATCH));
        Assert.assertTrue(hasMessage(finalized, MessageType.SNAPSHOT));
        Assert.assertTrue(admission.getLease().isOpenForActorContinuation());
        Assert.assertEquals(1, port.localSequenceCommitCalls);
        Assert.assertEquals(7L, port.lastExpectedLocalSequence);
        Assert.assertEquals(8L, port.lastCommittedLocalSequence);
        Assert.assertEquals(8L, port.world.sequence);
        Assert.assertTrue(admission.getLease().release());

        LocalRoomAuthority.NativeMoveAdmission reusedId = authority.admitLocalHostNativeMoveRequest(
                host, "host-finalize-once", 4, 5, 444L);
        Assert.assertFalse("A processed Host request ID is rejected before a second lease is created",
                reusedId.isAdmitted());
        Assert.assertEquals("ROOM_REQUEST_ID_REUSED", reusedId.getErrorCode());
        Assert.assertEquals(1, port.localSequenceCommitCalls);
        Assert.assertEquals(8L, port.world.sequence);
    }

    @Test
    public void nativeMutationLeaseQuarantinesRoomAfterNativeRollbackFailure() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        startTwoPlayerCoopMatch(authority, "lease-rollback-quarantine");
        LocalRoomAuthority.Session host = authority.getHostSession();
        LocalRoomAuthority.NativeMutationLeaseResult acquired = authority.acquireNativeMutationLease(
                host, "move-rollback-failed", port.world.seed, port.world.sequence,
                port.world.depth, port.world.branch, port.world.publisherPlayerId,
                port.world.publisherTerm);
        Assert.assertTrue(acquired.getErrorCode(), acquired.isAcquired());
        LocalRoomAuthority.NativeMutationLease lease = acquired.getLease();

        port.onGameThread = false;
        Assert.assertFalse("Quarantine is game-thread-owned", lease.quarantineAfterRollbackFailure());
        Assert.assertFalse(lease.isQuarantined());
        Assert.assertTrue(lease.isOpenForActorContinuation());

        port.onGameThread = true;
        Assert.assertTrue(lease.quarantineAfterRollbackFailure());
        Assert.assertTrue(lease.isRevoked());
        Assert.assertTrue(lease.isQuarantined());
        Assert.assertFalse(lease.isReleased());
        Assert.assertFalse(lease.isOpenForActorContinuation());
        Assert.assertFalse("A quarantined lease cannot be released as if rollback succeeded",
                lease.release());

        LocalRoomAuthority.NativeMutationLeaseResult blocked = authority.acquireNativeMutationLease(
                host, "move-after-rollback-failed", port.world.seed, port.world.sequence,
                port.world.depth, port.world.branch, port.world.publisherPlayerId,
                port.world.publisherTerm);
        Assert.assertFalse(blocked.isAcquired());
        Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", blocked.getErrorCode());
    }

    @Test
    public void nativeMutationLeaseRequiresPlayingCurrentSupportedWorldAndPublisher() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();

        LocalRoomAuthority.NativeMutationLeaseResult lobby = authority.acquireNativeMutationLease(
                host, "move-before-start", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, "host-player", 1L);
        Assert.assertFalse(lobby.isAcquired());
        Assert.assertEquals("ROOM_MATCH_NOT_PLAYING", lobby.getErrorCode());

        startTwoPlayerCoopMatch(authority, "lease-current");
        port.onGameThread = false;
        LocalRoomAuthority.NativeMutationLeaseResult wrongThread = authority.acquireNativeMutationLease(
                host, "move-wrong-thread", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertFalse(wrongThread.isAcquired());
        Assert.assertEquals("ROOM_AUTHORITY_WRONG_THREAD", wrongThread.getErrorCode());
        port.onGameThread = true;

        LocalRoomAuthority.NativeMutationLeaseResult staleSequence = authority.acquireNativeMutationLease(
                host, "move-stale-sequence", port.world.seed, port.world.sequence - 1L,
                port.world.depth, port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertFalse(staleSequence.isAcquired());
        Assert.assertEquals("ROOM_WORLD_NOT_SYNCHRONIZED", staleSequence.getErrorCode());

        LocalRoomAuthority.NativeMutationLeaseResult wrongPublisher = authority.acquireNativeMutationLease(
                host, "move-wrong-publisher", port.world.seed, port.world.sequence,
                port.world.depth, port.world.branch, "another-player", port.world.publisherTerm);
        Assert.assertFalse(wrongPublisher.isAcquired());
        Assert.assertEquals("ROOM_WORLD_NOT_SYNCHRONIZED", wrongPublisher.getErrorCode());

        LocalRoomAuthority.NativeMutationLeaseResult valid = authority.acquireNativeMutationLease(
                host, "move-valid", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertTrue(valid.getErrorCode(), valid.isAcquired());
        LocalRoomAuthority.NativeMutationLease lease = valid.getLease();

        port.world = new LocalRoomAuthority.WorldState(port.world.seed, port.world.sequence + 1L,
                port.world.depth, port.world.branch, true, port.world.publisherPlayerId,
                port.world.publisherTerm, true, false);
        Assert.assertFalse("A sequence change must invalidate the lease context",
                lease.isCurrentOnGameThread());
        Assert.assertTrue("A stale lease still owns the room slot until released",
                lease.isOpenForActorContinuation());
        Assert.assertTrue(lease.release());
    }

    @Test
    public void disconnectIsDeferredUntilNativeLeaseIsReleasedAfterActorUnwind() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session guest = startTwoPlayerCoopMatch(authority, "lease-disconnect");
        LocalRoomAuthority.Session host = authority.getHostSession();

        LocalRoomAuthority.NativeMutationLeaseResult acquired = authority.acquireNativeMutationLease(
                host, "move-before-disconnect", port.world.seed, port.world.sequence, port.world.depth,
                port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertTrue(acquired.getErrorCode(), acquired.isAcquired());
        LocalRoomAuthority.NativeMutationLease lease = acquired.getLease();

        LocalRoomAuthority.Result synchronous = authority.disconnect(guest);
        Assert.assertFalse(synchronous.isAccepted());
        Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", synchronous.getErrorCode());
        Assert.assertTrue(lease.isRevoked());
        Assert.assertFalse(lease.isOpenForActorContinuation());
        Assert.assertFalse(lease.isCurrentOnGameThread());
        Assert.assertTrue("The exact authenticated Session remains current until deferred effects run",
                authority.isCurrentSession(guest));

        java.util.concurrent.CompletionStage<LocalRoomAuthority.Result> deferred =
                authority.disconnectAsync(guest);
        Assert.assertFalse("Disconnect effects must wait for Actor rollback/unwind",
                deferred.toCompletableFuture().isDone());
        Assert.assertSame("Repeated disconnect notifications must share one completion",
                deferred, authority.disconnectAsync(guest));

        LocalRoomAuthority.NativeMutationLeaseResult blocked = authority.acquireNativeMutationLease(
                host, "move-after-disconnect-before-unwind", port.world.seed, port.world.sequence,
                port.world.depth, port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertFalse(blocked.isAcquired());
        Assert.assertEquals("ROOM_NATIVE_MUTATION_IN_PROGRESS", blocked.getErrorCode());

        port.onGameThread = false;
        Assert.assertFalse("The lease must only release on the game thread", lease.release());
        Assert.assertFalse("Wrong-thread release must not run deferred disconnect effects",
                deferred.toCompletableFuture().isDone());
        port.onGameThread = true;

        Assert.assertTrue("The owner releases only after transaction rollback/unwind", lease.release());
        Assert.assertFalse(lease.release());
        Assert.assertTrue("Deferred disconnect completes after lease release",
                deferred.toCompletableFuture().isDone());
        LocalRoomAuthority.Result completed = deferred.toCompletableFuture().join();
        Assert.assertTrue(completed.getErrorCode(), completed.isAccepted());
        Assert.assertFalse("The disconnected Session is invalidated only after deferred effects",
                authority.isCurrentSession(guest));

        LocalRoomAuthority.NativeMutationLeaseResult belowConnectedMinimum =
                authority.acquireNativeMutationLease(host, "move-after-disconnect-release",
                        port.world.seed, port.world.sequence, port.world.depth,
                        port.world.branch, "host-player", port.world.publisherTerm);
        Assert.assertFalse(belowConnectedMinimum.isAcquired());
        Assert.assertEquals("ROOM_NOT_ENOUGH_PLAYERS", belowConnectedMinimum.getErrorCode());
    }
    @Test
    public void handleAsyncDispatchesToGameThreadWithoutBlockingWorkerCaller() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        NetworkMessage create = command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "async-create-room", null);
        java.util.concurrent.atomic.AtomicReference<Runnable> posted =
                new java.util.concurrent.atomic.AtomicReference<>();

        port.onGameThread = false;
        java.util.concurrent.CompletionStage<LocalRoomAuthority.Result> pending =
                authority.handleAsync(host, create, posted::set);
        Assert.assertFalse("The worker caller must not wait for the game thread",
                pending.toCompletableFuture().isDone());
        Assert.assertNotNull("The command must be posted to the supplied game-thread executor",
                posted.get());

        port.onGameThread = true;
        posted.get().run();
        Assert.assertTrue(pending.toCompletableFuture().isDone());
        LocalRoomAuthority.Result result = pending.toCompletableFuture().join();
        Assert.assertTrue(result.getErrorCode(), result.isAccepted());
        Assert.assertNotNull(authority.createInvitation(host));
    }

    @Test
    public void handleAsyncRejectsExecutorsThatRunOnWrongThreadOrCannotPost() {
        FakeNativePort port = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", port);
        LocalRoomAuthority.Session host = authority.getHostSession();
        NetworkMessage create = command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", "async-wrong-executor", null);

        port.onGameThread = false;
        java.util.concurrent.CompletionStage<LocalRoomAuthority.Result> wrongThread =
                authority.handleAsync(host, create, Runnable::run);
        Assert.assertTrue(wrongThread.toCompletableFuture().isDone());
        Assert.assertEquals("ROOM_AUTHORITY_WRONG_THREAD",
                wrongThread.toCompletableFuture().join().getErrorCode());

        java.util.concurrent.CompletionStage<LocalRoomAuthority.Result> rejected =
                authority.handleAsync(host, create, task -> {
                    throw new java.util.concurrent.RejectedExecutionException("dispatcher closed");
                });
        Assert.assertTrue(rejected.toCompletableFuture().isDone());
        Assert.assertEquals("ROOM_AUTHORITY_DISPATCH_FAILED",
                rejected.toCompletableFuture().join().getErrorCode());
        Assert.assertFalse("No room mutation is allowed on the worker thread", authority.isCurrentSession(null));
    }
    static LocalRoomAuthority.Session startTwoPlayerCoopMatch(
            LocalRoomAuthority authority, String suffix) {
        return startTwoPlayerCoopMatch(authority, suffix, 3);
    }

    static LocalRoomAuthority.Session startTwoPlayerCoopMatch(
            LocalRoomAuthority authority, String suffix, int readyPosition) {
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, command(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}", suffix + "-create", null)).isAccepted());
        LocalRoomAuthority.Session guest = connectGuest(authority, host, suffix + "-guest");
        Assert.assertNotNull(guest);
        Assert.assertTrue(authority.handle(guest,
                command(MessageType.JOIN_ROOM, "{}", suffix + "-join", null)).isAccepted());
        Assert.assertTrue(authority.handle(host, readyCommand(
                suffix + "-host-ready", null, 7, readyPosition)).isAccepted());
        Assert.assertTrue(authority.handle(guest, readyCommand(
                suffix + "-guest-ready", null, 7, readyPosition)).isAccepted());
        Assert.assertTrue(authority.handle(host, command(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}",
                suffix + "-start", null)).isAccepted());
        return guest;
    }
    private static final class FakeTimeSource implements LocalRoomAuthority.TimeSource {
        private long now = 100000L;
        @Override public long nowMillis() { return now; }
        void advance(long millis) { now += millis; }
    }

    private static LocalRoomAuthority.Session connectGuest(LocalRoomAuthority authority,
            LocalRoomAuthority.Session host, String connectionId) {
        String invitation = authority.createInvitation(host);
        LocalRoomAuthority.InviteChallenge challenge = authority.beginPeerAuthentication(connectionId);
        String proof = LocalRoomAuthority.createInvitationProof(invitation, challenge);
        return authority.authenticatePeer(challenge, proof);
    }

    private static NetworkMessage command(MessageType type, String payload, String requestId, String senderId) {
        NetworkMessage message = new NetworkMessage(type, payload);
        message.requestId = requestId;
        message.senderId = senderId;
        message.sequence = 999999L;
        return message;
    }

    private static NetworkMessage readyCommand(String requestId, String senderId, long proofSequence) {
        return readyCommand(requestId, senderId, proofSequence, 3);
    }

    private static NetworkMessage readyCommand(String requestId, String senderId,
                                                long proofSequence, int position) {
        String payload = "{\"ready\":true,\"seed\":1234,\"sequence\":" + proofSequence
                + ",\"className\":\"WARRIOR\",\"heroStateJson\":\"{\\\"hp\\\":20,\\\"ht\\\":20,\\\"pos\\\":"
                + position + ",\\\"shielding\\\":0}\"}";
        return command(MessageType.READY, payload, requestId, senderId);
    }

    private static NetworkMessage readyCommand(String requestId, String senderId,
                                               long proofSequence, String className) {
        String heroState = "{\"hp\":20,\"ht\":20,\"pos\":3,\"shielding\":0}";
        com.badlogic.gdx.utils.Json json = new com.badlogic.gdx.utils.Json();
        String payload = "{\"ready\":true,\"seed\":1234,\"sequence\":" + proofSequence
                + ",\"className\":" + json.toJson(className)
                + ",\"heroStateJson\":" + json.toJson(heroState) + "}";
        return command(MessageType.READY, payload, requestId, senderId);
    }

    private static int indexOfMessage(LocalRoomAuthority.Result result, MessageType type) {
        int index = 0;
        for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
            if (delivery.getMessage().messageType == type) return index;
            index++;
        }
        return -1;
    }

    private static boolean hasMessage(LocalRoomAuthority.Result result, MessageType type) {
        for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
            if (delivery.getMessage().messageType == type) return true;
        }
        return false;
    }

    private static boolean hasDirectMessage(LocalRoomAuthority.Result result, MessageType type,
                                            String recipientPlayerId) {
        for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
            if (delivery.getMessage().messageType == type
                    && recipientPlayerId.equals(delivery.getRecipientPlayerId())) return true;
        }
        return false;
    }

    private static NetworkMessage lastMessage(LocalRoomAuthority.Result result, MessageType type) {
        NetworkMessage found = null;
        for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
            if (delivery.getMessage().messageType == type) found = delivery.getMessage();
        }
        Assert.assertNotNull("Expected outbound " + type + " in " + result.getErrorCode(), found);
        return found;
    }

    private static void assertRoomState(NetworkMessage message, String status, int members,
                                        boolean allReady, String owner) {
        JsonValue payload = new JsonReader().parse(message.payloadJson);
        Assert.assertEquals(status, payload.getString("roomStatus"));
        Assert.assertEquals(members, payload.getInt("memberCount"));
        Assert.assertEquals(allReady, payload.getBoolean("allReady"));
        JsonValue ownerValue = payload.get("ownerId");
        String actualOwner = ownerValue == null || ownerValue.isNull() ? null : ownerValue.asString();
        Assert.assertEquals(owner, actualOwner);
        Assert.assertEquals(1, payload.getInt("lifecycleVersion"));
    }

    static final class FakeNativePort implements LocalRoomAuthority.NativeRoomAuthorityPort {
        LocalRoomAuthority.WorldState world = new LocalRoomAuthority.WorldState(
                1234L, 7L, 1, 0, true, null, -1L, false, false);
        boolean onGameThread = true;
        boolean allowStart = true;
        int claimPublisherCalls;
        int playerLeaveCalls;
        boolean allowLocalNativeMoveSequenceCommit = true;
        int localSequenceCommitCalls;
        long lastExpectedLocalSequence = -1L;
        long lastCommittedLocalSequence = -1L;
        String lastLeavingPlayerId;
        boolean lastLeaveInMatch;
        boolean allowPublisherElection = true;
        boolean supportSurvival;
        Thread requiredGameThread;
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero boundRemoteHero;
        String boundRemotePlayerId;
        com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero boundLocalHero;
        String boundLocalPlayerId;

        @Override public boolean isOnGameThread() {
            return onGameThread && (requiredGameThread == null
                    || Thread.currentThread() == requiredGameThread);
        }
        @Override public LocalRoomAuthority.WorldState currentWorld() { return world; }
        @Override public Long currentLevelSeed() { return 444L; }
        @Override public boolean commitLocalNativeMoveSequence(long expectedSequence, long committedSequence) {
            localSequenceCommitCalls++;
            lastExpectedLocalSequence = expectedSequence;
            lastCommittedLocalSequence = committedSequence;
            if (!allowLocalNativeMoveSequenceCommit || !isOnGameThread()
                    || world.sequence != expectedSequence || committedSequence != expectedSequence + 1L) {
                return false;
            }
            world = new LocalRoomAuthority.WorldState(world.seed, committedSequence,
                    world.depth, world.branch, world.completeSnapshot, world.publisherPlayerId,
                    world.publisherTerm, world.publisherReady, world.transitionPending);
            return true;
        }
        @Override public boolean isBoundToAuthenticatedActor(
                String playerId, com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero actor) {
            return isOnGameThread() && playerId != null && playerId.equals(boundRemotePlayerId) && actor != null && actor == boundRemoteHero;
        }
        @Override public com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero resolveAuthenticatedRemoteHero(String playerId) {
            return isOnGameThread() && playerId != null && playerId.equals(boundRemotePlayerId) ? boundRemoteHero : null;
        }
        @Override public boolean isBoundToAuthenticatedLocalHero(
                String playerId, com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero actor) {
            return isOnGameThread() && playerId != null && playerId.equals(boundLocalPlayerId)
                    && actor != null && actor == boundLocalHero;
        }
        @Override public com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero resolveAuthenticatedLocalHero(
                String playerId) {
            return isOnGameThread() && playerId != null && playerId.equals(boundLocalPlayerId)
                    ? boundLocalHero : null;
        }
        @Override public boolean supportsGameMode(String mode) {
            return "COOP_DUNGEON".equals(mode) || "PVP_ARENA".equals(mode)
                    || (supportSurvival && "SURVIVAL".equals(mode));
        }

        @Override
        public boolean claimInitialPublisher(String playerId, long seed, long sequence) {
            claimPublisherCalls++;
            if (world.publisherPlayerId != null || world.seed != seed || world.sequence != sequence) return false;
            world = new LocalRoomAuthority.WorldState(seed, sequence, world.depth, world.branch,
                    world.completeSnapshot, playerId, 1L, true, world.transitionPending);
            return true;
        }

        @Override
        public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroStateJson, long seed, long sequence) {
            if (seed != world.seed || sequence != world.sequence
                    || !heroStateJson.contains("\"hp\":20")) return null;
            int position;
            try {
                position = new com.badlogic.gdx.utils.JsonReader().parse(heroStateJson).getInt("pos");
            } catch (RuntimeException malformedHeroState) {
                return null;
            }
            if (position < 0) return null;
            return new LocalRoomAuthority.ValidatedHeroState(className, "ALIVE", 20, 20, position, 0);
        }

        @Override
        public boolean canStartMatch(String mode, long seed, long sequence,
                                     List<LocalRoomAuthority.MemberView> roster) {
            return allowStart && seed == world.seed && sequence == world.sequence
                    && world.completeSnapshot && !world.transitionPending && world.publisherReady;
        }

        @Override
        public NetworkMessage buildCurrentSnapshotMessage() {
            NetworkMessage snapshot = new NetworkMessage(MessageType.SNAPSHOT, "{\"nativeSnapshot\":true}");
            snapshot.sequence = world.sequence;
            return snapshot;
        }

        @Override
        public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long expectedSeed, long expectedSequence, boolean inMatch) {
            playerLeaveCalls++;
            lastLeavingPlayerId = playerId;
            lastLeaveInMatch = inMatch;
            if (expectedSeed != world.seed || expectedSequence != world.sequence) return null;
            if (!inMatch) {
                return new LocalRoomAuthority.PlayerLeaveCommit(world, null, null, null, true);
            }
            long nextSequence = world.sequence + 1L;
            world = new LocalRoomAuthority.WorldState(world.seed, nextSequence,
                    world.depth, world.branch, world.completeSnapshot, world.publisherPlayerId,
                    world.publisherTerm, world.publisherReady, world.transitionPending);
            NetworkMessage event = new NetworkMessage(MessageType.EVENT_BATCH,
                    "[{\"sequence\":" + nextSequence + ",\"eventType\":\"PLAYER_LEFT\","
                            + "\"depth\":" + world.depth + ",\"action\":{\"playerId\":"
                            + new com.badlogic.gdx.utils.Json().toJson(playerId)
                            + ",\"reason\":\"VOLUNTARY_LEAVE\"}}]");
            event.senderId = "SERVER";
            event.sequence = nextSequence;
            return new LocalRoomAuthority.PlayerLeaveCommit(world, event, null, null, true);
        }

        @Override
        public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String disconnectedPlayerId, long expectedSeed, long expectedSequence,
                long expectedPublisherTerm, boolean ownerDisconnected, boolean lobby, boolean inMatch) {
            if (!disconnectedPlayerId.equals(world.publisherPlayerId)
                    || expectedSeed != world.seed || expectedSequence != world.sequence
                    || expectedPublisherTerm != world.publisherTerm) return null;
            String next = allowPublisherElection
                    ? ("host-player".equals(disconnectedPlayerId) ? null : "host-player") : null;
            long nextTerm = world.publisherTerm + 1L;
            world = new LocalRoomAuthority.WorldState(world.seed, world.sequence,
                    world.depth, world.branch, world.completeSnapshot, next, nextTerm,
                    next != null && !inMatch, world.transitionPending);
            NetworkMessage snapshot = world.completeSnapshot ? buildCurrentSnapshotMessage() : null;
            boolean transferOwner = ownerDisconnected && lobby && next != null;
            return new LocalRoomAuthority.PublisherDisconnectCommit(world,
                    transferOwner ? next : null,
                    snapshot, transferOwner, true);
        }
    }
}
