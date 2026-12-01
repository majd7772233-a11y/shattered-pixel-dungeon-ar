package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class RoomAuthorityCommandPortTest {

    @Test
    public void transportAdapterPreservesMessagesAndDistinguishesInternetCredentials() {
        RecordingTransport internet = new RecordingTransport("INTERNET");
        TransportRoomAuthorityCommandPort internetPort = new TransportRoomAuthorityCommandPort(internet);
        Assert.assertTrue(internetPort.requiresSessionCredential());
        Assert.assertTrue(internetPort.isAvailable());

        NetworkMessage command = new NetworkMessage(MessageType.CREATE_ROOM, "{\"gameMode\":\"COOP_DUNGEON\"}");
        command.senderId = "player";
        command.requestId = "request-1";
        internetPort.send(command);
        Assert.assertSame(command, internet.sent.get(0));

        RecordingTransport lan = new RecordingTransport("LAN");
        TransportRoomAuthorityCommandPort lanPort = new TransportRoomAuthorityCommandPort(lan);
        Assert.assertFalse(lanPort.requiresSessionCredential());
        Assert.assertTrue(lanPort.isAvailable());
        lan.connected = false;
        Assert.assertFalse(lanPort.isAvailable());
        try {
            lanPort.send(command);
            Assert.fail("Disconnected transport must not report a successful command");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("ROOM_AUTHORITY_UNAVAILABLE", expected.getMessage());
        }

        RecordingTransport bluetooth = new RecordingTransport("BLUETOOTH");
        Assert.assertFalse(new TransportRoomAuthorityCommandPort(bluetooth).requiresSessionCredential());
    }

    @Test
    public void localPortCallsAuthorityAndRoutesTypedDeliveriesWithoutNetworkTransport() {
        FakeNativePort nativePort = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("local-host", "local-connection", nativePort);
        LocalRoomAuthority.Session host = authority.getHostSession();
        List<LocalRoomAuthority.Delivery> received = new ArrayList<>();
        LocalRoomAuthorityCommandPort localPort = new LocalRoomAuthorityCommandPort(
                authority, host, received::add);

        Assert.assertFalse(localPort.requiresSessionCredential());
        Assert.assertTrue(localPort.isAvailable());

        NetworkMessage create = new NetworkMessage(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}");
        create.senderId = "spoofed-player";
        create.requestId = "host-create";
        localPort.send(create);

        Assert.assertTrue(received.size() >= 3);
        Assert.assertEquals(MessageType.ACK, received.get(0).getMessage().messageType);
        Assert.assertEquals("host-create", received.get(0).getMessage().requestId);
        Assert.assertEquals(MessageType.LEVEL_PUBLISHER_CHANGED, received.get(1).getMessage().messageType);
        Assert.assertEquals(MessageType.ROOM_STATE, received.get(2).getMessage().messageType);
        Assert.assertEquals("local-host", received.get(2).getRecipientPlayerId());
        for (LocalRoomAuthority.Delivery delivery : received) {
            Assert.assertFalse("Local fanout is resolved to an explicit current room member",
                    delivery.isBroadcast());
            Assert.assertEquals("local-host", delivery.getRecipientPlayerId());
        }
        Assert.assertEquals("local-host", authority.getHostSession().getPlayerId());

        localPort.disconnect();
        Assert.assertFalse(localPort.isAvailable());
    }

    @Test
    public void protocolClassificationIsSharedAcrossManagerLocalAuthorityAndRouter() {
        Assert.assertTrue(RoomAuthorityProtocol.isClientCommand(MessageType.CREATE_ROOM));
        Assert.assertTrue(RoomAuthorityProtocol.isClientCommand(MessageType.JOIN_ROOM));
        Assert.assertTrue(RoomAuthorityProtocol.isClientCommand(MessageType.READY));
        Assert.assertTrue(RoomAuthorityProtocol.isClientCommand(MessageType.MATCH_START));
        Assert.assertTrue(RoomAuthorityProtocol.isClientCommand(MessageType.LEAVE));
        Assert.assertFalse(RoomAuthorityProtocol.isClientCommand(MessageType.EVENT_BATCH));

        Assert.assertTrue(RoomAuthorityProtocol.requiresMembership(MessageType.READY));
        Assert.assertTrue(RoomAuthorityProtocol.requiresMembership(MessageType.MATCH_START));
        Assert.assertTrue(RoomAuthorityProtocol.requiresMembership(MessageType.LEAVE));
        Assert.assertFalse(RoomAuthorityProtocol.requiresMembership(MessageType.JOIN_ROOM));
        Assert.assertTrue(RoomAuthorityProtocol.requiresRoomOwner(MessageType.MATCH_START));
        Assert.assertFalse(RoomAuthorityProtocol.requiresRoomOwner(MessageType.READY));

        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityNotification(MessageType.ROOM_STATE));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityNotification(MessageType.MATCH_START));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityNotification(MessageType.PLAYER_JOINED));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityNotification(MessageType.PLAYER_LEFT));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityNotification(MessageType.READY));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityNotification(MessageType.LEVEL_PUBLISHER_CHANGED));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityNotification(MessageType.ACTION));

        Assert.assertTrue(RoomAuthorityProtocol.isCorrelationResponse(MessageType.ACK));
        Assert.assertTrue(RoomAuthorityProtocol.isCorrelationResponse(MessageType.ERROR));
        Assert.assertFalse(RoomAuthorityProtocol.isCorrelationResponse(MessageType.ROOM_STATE));
    }

    @Test
    public void roomLifecycleIsIdenticalAcrossLocalAndTransportCommandPorts() {
        ScenarioResult local = runLifecycleScenario(true);
        ScenarioResult transported = runLifecycleScenario(false);

        Assert.assertEquals(local.messageTypes, transported.messageTypes);
        Assert.assertEquals(local.roomState.getString("roomStatus"), transported.roomState.getString("roomStatus"));
        Assert.assertEquals(local.roomState.getString("gameStatus"), transported.roomState.getString("gameStatus"));
        Assert.assertEquals(local.roomState.getString("ownerId"), transported.roomState.getString("ownerId"));
        Assert.assertEquals(local.roomState.getInt("memberCount"), transported.roomState.getInt("memberCount"));
        Assert.assertEquals(local.roomState.getInt("maxPlayers"), transported.roomState.getInt("maxPlayers"));
        Assert.assertEquals(local.roomState.getBoolean("allReady"), transported.roomState.getBoolean("allReady"));
        Assert.assertEquals(local.roomState.getBoolean("worldSnapshotReady"),
                transported.roomState.getBoolean("worldSnapshotReady"));
        Assert.assertEquals(local.roomState.getLong("seed"), transported.roomState.getLong("seed"));
        Assert.assertEquals(local.roomState.getLong("sequence"), transported.roomState.getLong("sequence"));
        Assert.assertEquals("PLAYING", local.roomState.getString("roomStatus"));
        Assert.assertEquals(2, local.roomState.getInt("memberCount"));
    }

    private static ScenarioResult runLifecycleScenario(boolean localPort) {
        FakeNativePort nativePort = new FakeNativePort();
        LocalRoomAuthority authority = new LocalRoomAuthority("host-player", "host-connection", nativePort);
        List<LocalRoomAuthority.Delivery> deliveries = new ArrayList<>();

        LocalRoomAuthority.Session host = authority.getHostSession();
        RoomAuthorityCommandPort hostPort = createPort(localPort, authority, host, deliveries);
        send(hostPort, MessageType.CREATE_ROOM, "{\"gameMode\":\"COOP_DUNGEON\"}", "create", "spoofed-host");

        String ticket = authority.createInvitation(host);
        LocalRoomAuthority.InviteChallenge challenge = authority.beginPeerAuthentication("guest-connection");
        LocalRoomAuthority.Session guest = authority.authenticatePeer(challenge,
                LocalRoomAuthority.createInvitationProof(ticket, challenge));
        Assert.assertNotNull(guest);
        RoomAuthorityCommandPort guestPort = createPort(localPort, authority, guest, deliveries);
        send(guestPort, MessageType.JOIN_ROOM, "{}", "join", "host-player");

        String ready = "{\"ready\":true,\"seed\":77,\"sequence\":9,\"className\":\"WARRIOR\","
                + "\"heroStateJson\":\"{\\\"hp\\\":20,\\\"ht\\\":20,\\\"pos\\\":3,\\\"shielding\\\":0}\"}";
        send(hostPort, MessageType.READY, ready, "host-ready", "spoofed-host");
        send(guestPort, MessageType.READY, ready, "guest-ready", "host-player");
        send(hostPort, MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":77,\"sequence\":9}", "start", "guest-claims-owner");

        NetworkMessage finalState = null;
        List<String> types = new ArrayList<>();
        for (LocalRoomAuthority.Delivery delivery : deliveries) {
            NetworkMessage message = delivery.getMessage();
            types.add(message.messageType.name());
            if (message.messageType == MessageType.ROOM_STATE) finalState = message;
        }
        Assert.assertNotNull(finalState);
        return new ScenarioResult(types, new JsonReader().parse(finalState.payloadJson));
    }

    private static RoomAuthorityCommandPort createPort(boolean localPort,
            LocalRoomAuthority authority, LocalRoomAuthority.Session session,
            List<LocalRoomAuthority.Delivery> deliveries) {
        if (localPort) {
            return new LocalRoomAuthorityCommandPort(authority, session, deliveries::add);
        }
        return new TransportRoomAuthorityCommandPort(
                new AuthorityLoopbackTransport(authority, session, deliveries));
    }

    private static void send(RoomAuthorityCommandPort port, MessageType type,
                             String payload, String requestId, String untrustedSender) {
        NetworkMessage message = new NetworkMessage(type, payload);
        message.requestId = requestId;
        message.senderId = untrustedSender;
        message.sequence = 999999L;
        port.send(message);
    }

    private static final class ScenarioResult {
        final List<String> messageTypes;
        final JsonValue roomState;
        ScenarioResult(List<String> messageTypes, JsonValue roomState) {
            this.messageTypes = messageTypes;
            this.roomState = roomState;
        }
    }

    private static final class AuthorityLoopbackTransport implements NetworkTransport {
        final LocalRoomAuthority authority;
        final LocalRoomAuthority.Session session;
        final List<LocalRoomAuthority.Delivery> deliveries;
        boolean connected = true;

        AuthorityLoopbackTransport(LocalRoomAuthority authority,
                LocalRoomAuthority.Session session, List<LocalRoomAuthority.Delivery> deliveries) {
            this.authority = authority;
            this.session = session;
            this.deliveries = deliveries;
        }
        @Override public void connect(String endpoint, TransportCallback callback) {}
        @Override public void send(NetworkMessage message) {
            LocalRoomAuthority.Result result = authority.handle(session, message);
            deliveries.addAll(result.getDeliveries());
        }
        @Override public void disconnect() { connected = false; }
        @Override public boolean isConnected() { return connected; }
        @Override public String getTransportType() { return "LAN"; }
    }

    private static final class RecordingTransport implements NetworkTransport {
        final String type;
        final List<NetworkMessage> sent = new ArrayList<>();
        boolean connected = true;

        RecordingTransport(String type) { this.type = type; }
        @Override public void connect(String endpoint, TransportCallback callback) {}
        @Override public void send(NetworkMessage message) { sent.add(message); }
        @Override public void disconnect() { connected = false; }
        @Override public boolean isConnected() { return connected; }
        @Override public String getTransportType() { return type; }
    }

    private static final class FakeNativePort implements LocalRoomAuthority.NativeRoomAuthorityPort {
        LocalRoomAuthority.WorldState world = new LocalRoomAuthority.WorldState(
                77L, 9L, 1, 0, true, null, 0L, true, false);

        @Override public boolean isOnGameThread() { return true; }
        @Override public LocalRoomAuthority.WorldState currentWorld() { return world; }
        @Override public boolean supportsGameMode(String mode) {
            return "COOP_DUNGEON".equals(mode);
        }

        @Override public boolean claimInitialPublisher(String playerId, long seed, long sequence) {
            if (world.seed != seed || world.sequence != sequence || world.publisherPlayerId != null) return false;
            world = new LocalRoomAuthority.WorldState(seed, sequence, world.depth, world.branch,
                    true, playerId, 1L, true, false);
            return true;
        }

        @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroStateJson, long seed, long sequence) {
            if (seed != world.seed || sequence != world.sequence) return null;
            return new LocalRoomAuthority.ValidatedHeroState(className, "ALIVE", 20, 20, 3, 0);
        }

        @Override public boolean canStartMatch(String mode, long seed, long sequence,
                                               List<LocalRoomAuthority.MemberView> roster) {
            return "COOP_DUNGEON".equals(mode) && seed == world.seed && sequence == world.sequence
                    && roster.size() == 2 && world.completeSnapshot && world.publisherReady
                    && !world.transitionPending;
        }

        @Override public NetworkMessage buildCurrentSnapshotMessage() {
            NetworkMessage message = new NetworkMessage(MessageType.SNAPSHOT, "{\"native\":true}");
            message.sequence = world.sequence;
            return message;
        }

        @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long seed, long sequence, boolean inMatch) {
            if (seed != world.seed || sequence != world.sequence) return null;
            return new LocalRoomAuthority.PlayerLeaveCommit(world, null, null, null, true);
        }

        @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String playerId, long seed, long sequence, long term,
                boolean ownerDisconnected, boolean lobby, boolean inMatch) {
            return null;
        }
    }
}
