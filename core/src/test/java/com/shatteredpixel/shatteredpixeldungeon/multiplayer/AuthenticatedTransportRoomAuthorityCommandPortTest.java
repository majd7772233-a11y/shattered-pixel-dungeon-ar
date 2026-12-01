package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class AuthenticatedTransportRoomAuthorityCommandPortTest {

    @Test
    public void commandPortWrapsOnlyAuthenticatedRoomCommands() {
        LocalRoomAuthority authority = new LocalRoomAuthority(
                "host-player", "host-local", new LocalRoomAuthenticationPort());
        NetworkMessage create = new NetworkMessage(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}");
        create.senderId = "host-player";
        create.requestId = "create-command-port-test";
        Assert.assertTrue(authority.handle(authority.getHostSession(), create).isAccepted());
        String ticket = authority.createInvitation(authority.getHostSession());
        LocalRoomAuthority.InviteChallenge challenge = authority.beginPeerAuthentication("guest-socket");
        LocalRoomAuthority.Session guest = authority.authenticatePeer(challenge,
                LocalRoomAuthority.createInvitationProof(ticket, challenge));
        Assert.assertNotNull(guest);

        LocalRoomPeerClientSession client = new LocalRoomPeerClientSession(
                "host-transport", "guest-transport", ticket);
        NetworkMessage challengeFrame = LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                challenge, "host-transport");
        Assert.assertNotNull(client.respondToChallenge(challengeFrame));
        NetworkMessage acceptance = LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                guest, challenge, "host-transport");
        Assert.assertTrue(client.acceptAcceptance(acceptance));

        RecordingTransport transport = new RecordingTransport();
        AuthenticatedTransportRoomAuthorityCommandPort port =
                new AuthenticatedTransportRoomAuthorityCommandPort(transport, client);
        Assert.assertTrue(port.isAvailable());
        Assert.assertFalse(port.requiresSessionCredential());

        NetworkMessage join = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        join.requestId = "join-request";
        port.send(join);
        Assert.assertEquals(1, transport.sent.size());
        NetworkMessage frame = transport.sent.get(0);
        Assert.assertEquals(MessageType.ROOM_AUTHENTICATED_FRAME, frame.messageType);
        Assert.assertEquals("guest-transport", frame.senderId);
        NetworkMessage unwrapped = LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                frame, "guest-socket", "guest-transport", authority, guest);
        Assert.assertNotNull(unwrapped);
        Assert.assertEquals(MessageType.JOIN_ROOM, unwrapped.messageType);
        Assert.assertEquals(guest.getPlayerId(), unwrapped.senderId);

        try {
            port.send(new NetworkMessage(MessageType.CHAT, "{}"));
            Assert.fail("Raw gameplay messages must not pass through the room authority port");
        } catch (IllegalArgumentException expected) {
            Assert.assertEquals("ROOM_AUTH_COMMAND_REQUIRED", expected.getMessage());
        }
        client.close();
        Assert.assertFalse(port.isAvailable());
    }

    private static final class RecordingTransport implements NetworkTransport {
        final java.util.ArrayList<NetworkMessage> sent = new java.util.ArrayList<>();
        boolean connected = true;
        @Override public void connect(String endpoint, TransportCallback callback) {}
        @Override public void send(NetworkMessage message) { sent.add(message); }
        @Override public void disconnect() { connected = false; }
        @Override public boolean isConnected() { return connected; }
        @Override public String getTransportType() { return "LAN"; }
    }

    private static final class LocalRoomAuthenticationPort implements LocalRoomAuthority.NativeRoomAuthorityPort {
        private LocalRoomAuthority.WorldState world = new LocalRoomAuthority.WorldState(
                4567L, 0L, 0, 0, false, null, -1L, false, false);
        @Override public boolean isOnGameThread() { return true; }
        @Override public LocalRoomAuthority.WorldState currentWorld() { return world; }
        @Override public boolean supportsGameMode(String mode) { return "COOP_DUNGEON".equals(mode); }
        @Override public boolean claimInitialPublisher(String id, long seed, long sequence) {
            world = new LocalRoomAuthority.WorldState(seed, sequence, 0, 0, false, id, 1L, true, false);
            return true;
        }
        @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroJson, long seed, long sequence) { return null; }
        @Override public boolean canStartMatch(String mode, long seed, long sequence,
                                               List<LocalRoomAuthority.MemberView> roster) { return false; }
        @Override public NetworkMessage buildCurrentSnapshotMessage() { return null; }
        @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long seed, long sequence, boolean inMatch) { return null; }
        @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String id, long seed, long sequence, long term,
                boolean owner, boolean lobby, boolean inMatch) { return null; }
    }
}
