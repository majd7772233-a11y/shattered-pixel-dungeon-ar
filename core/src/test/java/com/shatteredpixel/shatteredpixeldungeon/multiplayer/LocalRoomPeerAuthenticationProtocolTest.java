package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import org.junit.Assert;
import org.junit.Test;

import java.util.List;

public class LocalRoomPeerAuthenticationProtocolTest {

    @Test
    public void challengeProofAndAcceptedIdentityRoundTripWithoutTicketOnWire() {
        LocalRoomAuthority authority = createAuthority();
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, createRoomCommand(host.getPlayerId())).isAccepted());

        String ticket = authority.createInvitation(host);
        LocalRoomAuthority.InviteChallenge hostChallenge =
                authority.beginPeerAuthentication("socket-guest-a");

        NetworkMessage challengeWire = LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                hostChallenge, "host-transport");
        NetworkMessage parsedChallengeWire = NetworkMessage.parseLanJson(challengeWire.toJson());
        LocalRoomAuthority.InviteChallenge guestChallenge =
                LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                        parsedChallengeWire, "host-transport");
        Assert.assertNotNull(guestChallenge);
        Assert.assertEquals(hostChallenge.getConnectionId(), guestChallenge.getConnectionId());

        NetworkMessage responseWire = LocalRoomPeerAuthenticationProtocol.createProofMessage(
                guestChallenge, ticket, "guest-transport");
        Assert.assertFalse("The one-use invitation ticket must never be sent on the wire",
                responseWire.payloadJson.contains(ticket));
        NetworkMessage parsedResponseWire = NetworkMessage.parseLanJson(responseWire.toJson());
        Assert.assertNull("A proof from another socket cannot be rebound",
                LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                        parsedResponseWire, "socket-guest-b", "guest-transport"));

        LocalRoomPeerAuthenticationProtocol.Proof proof =
                LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                        parsedResponseWire, "socket-guest-a", "guest-transport");
        Assert.assertNotNull("A correctly bound invitation proof must parse", proof);
        LocalRoomAuthority.Session guest = authority.authenticatePeer(
                proof.getChallenge(), proof.getProof());
        Assert.assertNotNull(guest);
        Assert.assertEquals(LocalRoomAuthority.Role.GUEST, guest.getRole());
        Assert.assertNotEquals("Transport HELLO claims do not become room identities",
                "guest-transport", guest.getPlayerId());
        Assert.assertArrayEquals(LocalRoomAuthority.deriveInvitationSessionKey(ticket, guestChallenge),
                guest.getIntegrityKey());
        Assert.assertNull("A one-use challenge cannot authenticate a second Session",
                authority.authenticatePeer(proof.getChallenge(), proof.getProof()));

        NetworkMessage acceptedWire = LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                guest, guestChallenge, "host-transport");
        NetworkMessage parsedAcceptedWire = NetworkMessage.parseLanJson(acceptedWire.toJson());
        Assert.assertEquals(guest.getPlayerId(),
                LocalRoomPeerAuthenticationProtocol.parseAcceptedMessage(
                        parsedAcceptedWire, guestChallenge, "host-transport", ticket));
        Assert.assertNull("A response from a different transport host is not accepted",
                LocalRoomPeerAuthenticationProtocol.parseAcceptedMessage(
                        parsedAcceptedWire, guestChallenge, "other-host", ticket));
        Assert.assertNull("A forged acceptance cannot be verified without the invitation secret",
                LocalRoomPeerAuthenticationProtocol.parseAcceptedMessage(
                        parsedAcceptedWire, guestChallenge, "host-transport", ticket + "x"));
    }

    @Test
    public void authenticatedFrameIsBoundToTransportSocketAndNativeSession() {
        LocalRoomAuthority authority = createAuthority();
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, createRoomCommand(host.getPlayerId())).isAccepted());
        String ticket = authority.createInvitation(host);
        LocalRoomAuthority.InviteChallenge challenge =
                authority.beginPeerAuthentication("socket-guest");
        LocalRoomAuthority.Session guest = authority.authenticatePeer(challenge,
                LocalRoomAuthority.createInvitationProof(ticket, challenge));
        Assert.assertNotNull(guest);

        NetworkMessage command = new NetworkMessage(MessageType.READY, "{\"ready\":false}");
        command.requestId = "guest-ready";
        command.senderId = guest.getPlayerId();
        command.sequence = 0L;

        NetworkMessage wrapped = LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedCommand(
                command, guest.getIntegrityKey(), "guest-transport");
        NetworkMessage received = NetworkMessage.parseLanJson(wrapped.toJson());
        Assert.assertNotNull(received);
        NetworkMessage unwrapped = LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                received, "socket-guest", "guest-transport", authority, guest);
        Assert.assertNotNull("A valid HMAC frame on its bound socket must unwrap", unwrapped);
        Assert.assertEquals(guest.getPlayerId(), unwrapped.senderId);
        Assert.assertEquals(command.toJson(), unwrapped.toJson());

        Assert.assertNull("A valid proof cannot be moved to another socket",
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        received, "socket-other", "guest-transport", authority, guest));
        Assert.assertNull("The transport HELLO claim is not the authority identity",
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        received, "socket-guest", "different-transport", authority, guest));

        JsonValue wrappedPayload = new JsonReader().parse(received.payloadJson);
        NetworkMessage changedCommand = NetworkMessage.parseJson(
                wrappedPayload.getString("messageJson"));
        changedCommand.payloadJson = "{\"ready\":true}";
        Json json = new Json();
        received.payloadJson = "{\"messageJson\":" + json.toJson(changedCommand.toJson())
                + ",\"authenticationTag\":"
                + json.toJson(wrappedPayload.getString("authenticationTag")) + "}";
        Assert.assertNull("Changing the signed command invalidates its frame HMAC",
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        received, "socket-guest", "guest-transport", authority, guest));

        authority.disconnect(guest);
        Assert.assertNull("A disconnected Session cannot authorize stale frames",
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        wrapped, "socket-guest", "guest-transport", authority, guest));
    }

    @Test
    public void authenticationControlPayloadsRejectWrongTypeExtraFieldsAndMalformedIds() {
        NetworkMessage wrongType = new NetworkMessage(MessageType.CHAT, "{}");
        wrongType.senderId = "host-transport";
        Assert.assertNull(LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                wrongType, "host-transport"));

        NetworkMessage extraChallengeField = new NetworkMessage(MessageType.ROOM_AUTH_CHALLENGE,
                "{\"authorityId\":\"authority\",\"connectionId\":\"socket\",\"challengeId\":\"challenge\","
                        + "\"nonce\":\"0123456789012345678901234567890123456789012\",\"extra\":\"x\"}");
        extraChallengeField.senderId = "host-transport";
        Assert.assertNull(LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                extraChallengeField, "host-transport"));

        NetworkMessage invalidChallenge = new NetworkMessage(MessageType.ROOM_AUTH_CHALLENGE,
                "{\"authorityId\":\"authority\",\"connectionId\":\"socket\",\"challengeId\":\"challenge\","
                        + "\"nonce\":\"too-short\"}");
        invalidChallenge.senderId = "host-transport";
        Assert.assertNull(LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                invalidChallenge, "host-transport"));

        NetworkMessage response = new NetworkMessage(MessageType.ROOM_AUTH_RESPONSE,
                "{\"authorityId\":\"authority\",\"connectionId\":\"socket-a\",\"challengeId\":\"challenge\","
                        + "\"nonce\":\"0123456789012345678901234567890123456789012\","
                        + "\"proof\":\"0123456789012345678901234567890123456789012\"}");
        response.senderId = "guest-transport";
        Assert.assertNull(LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                response, "socket-b", "guest-transport"));
        Assert.assertNull(LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                response, "socket-a", "another-transport"));
    }


    @Test
    public void guestClientSessionAuthenticatesCommandsAndRecipientBoundDeliveries() {
        LocalRoomAuthority authority = createAuthority();
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, createRoomCommand(host.getPlayerId())).isAccepted());
        String ticket = authority.createInvitation(host);
        LocalRoomAuthority.InviteChallenge hostChallenge =
                authority.beginPeerAuthentication("socket-guest-session");
        NetworkMessage challengeWire = LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                hostChallenge, "host-transport");

        LocalRoomPeerClientSession client = new LocalRoomPeerClientSession(
                "host-transport", "guest-transport", ticket);
        NetworkMessage proofWire = client.respondToChallenge(challengeWire);
        Assert.assertEquals(MessageType.ROOM_AUTH_RESPONSE, proofWire.messageType);
        Assert.assertFalse(proofWire.payloadJson.contains(ticket));
        Assert.assertEquals(LocalRoomPeerClientSession.State.AWAITING_ACCEPTANCE, client.getState());

        LocalRoomPeerAuthenticationProtocol.Proof parsedProof =
                LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                        proofWire, "socket-guest-session", "guest-transport");
        Assert.assertNotNull(parsedProof);
        LocalRoomAuthority.Session guest = authority.authenticatePeer(
                parsedProof.getChallenge(), parsedProof.getProof());
        Assert.assertNotNull(guest);
        NetworkMessage accepted = LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                guest, hostChallenge, "host-transport");
        Assert.assertTrue(client.acceptAcceptance(accepted));
        Assert.assertEquals(guest.getPlayerId(), client.getAssignedPlayerId());
        Assert.assertTrue(client.isAuthenticated());

        NetworkMessage join = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        join.senderId = "untrusted-transport-identity";
        join.requestId = "guest-client-session-join";
        NetworkMessage wrappedCommand = client.wrapCommand(join);
        Assert.assertEquals(MessageType.ROOM_AUTHENTICATED_FRAME, wrappedCommand.messageType);
        NetworkMessage unwrappedCommand =
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        wrappedCommand, "socket-guest-session", "guest-transport", authority, guest);
        Assert.assertNotNull(unwrappedCommand);
        Assert.assertEquals(guest.getPlayerId(), unwrappedCommand.senderId);

        NetworkMessage roomState = new NetworkMessage(MessageType.ROOM_STATE, "{\"roomStatus\":\"LOBBY\"}");
        roomState.senderId = host.getPlayerId();
        NetworkMessage delivery = LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedDelivery(
                roomState, guest.getIntegrityKey(), "host-transport", guest.getPlayerId());
        NetworkMessage received = client.unwrapDelivery(delivery);
        Assert.assertNotNull(received);
        Assert.assertEquals(MessageType.ROOM_STATE, received.messageType);
        Assert.assertEquals(roomState.payloadJson, received.payloadJson);

        Assert.assertNull("A signed delivery cannot be replayed to another guest",
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedDelivery(
                        delivery, "host-transport", "another-player", guest.getIntegrityKey()));
        NetworkMessage wrongHost = NetworkMessage.parseLanJson(delivery.toJson());
        Assert.assertNull("A delivery from another host identity is rejected",
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedDelivery(
                        wrongHost, "other-host", guest.getPlayerId(), guest.getIntegrityKey()));
        NetworkMessage tampered = NetworkMessage.parseLanJson(delivery.toJson());
        tampered.payloadJson = tampered.payloadJson.replace(
                guest.getPlayerId(), "another-player");
        Assert.assertNull("Changing the signed recipient invalidates the delivery",
                client.unwrapDelivery(tampered));
        Assert.assertFalse(RoomAuthorityProtocol.isAuthorityDelivery(MessageType.ACTION));
        try {
            LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedDelivery(
                    new NetworkMessage(MessageType.ACTION, "{}"),
                    guest.getIntegrityKey(), "host-transport", guest.getPlayerId());
            Assert.fail("raw gameplay messages must not enter the authenticated authority delivery channel");
        } catch (IllegalArgumentException expected) {
            Assert.assertEquals("ROOM_AUTH_DELIVERY_TYPE_REQUIRED", expected.getMessage());
        }

        client.close();
        Assert.assertEquals(LocalRoomPeerClientSession.State.CLOSED, client.getState());
        Assert.assertFalse(client.isAuthenticated());
        authority.disconnect(guest);
    }

    private static LocalRoomAuthority createAuthority() {
        return new LocalRoomAuthority("host-player", "host-local-session", new PreWorldNativePort());
    }

    private static NetworkMessage createRoomCommand(String hostPlayerId) {
        NetworkMessage command = new NetworkMessage(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}");
        command.requestId = "create-local-room";
        command.senderId = hostPlayerId;
        return command;
    }

    private static final class PreWorldNativePort implements LocalRoomAuthority.NativeRoomAuthorityPort {
        private LocalRoomAuthority.WorldState world = new LocalRoomAuthority.WorldState(
                1234L, 0L, 0, 0, false, null, -1L, false, false);

        @Override public boolean isOnGameThread() { return true; }
        @Override public LocalRoomAuthority.WorldState currentWorld() { return world; }
        @Override public boolean supportsGameMode(String gameMode) {
            return "COOP_DUNGEON".equals(gameMode);
        }
        @Override public boolean claimInitialPublisher(String playerId, long seed, long sequence) {
            if (world.publisherPlayerId != null || seed != world.seed || sequence != world.sequence) {
                return false;
            }
            world = new LocalRoomAuthority.WorldState(seed, sequence, world.depth, world.branch,
                    world.completeSnapshot, playerId, 1L, true, world.transitionPending);
            return true;
        }
        @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroStateJson, long expectedSeed, long expectedSequence) {
            return null;
        }
        @Override public boolean canStartMatch(String gameMode, long seed, long sequence,
                                               List<LocalRoomAuthority.MemberView> roster) {
            return false;
        }
        @Override public NetworkMessage buildCurrentSnapshotMessage() { return null; }
        @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long expectedSeed, long expectedSequence, boolean inMatch) {
            return null;
        }
        @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String disconnectedPlayerId, long expectedSeed, long expectedSequence,
                long expectedPublisherTerm, boolean roomOwnerDisconnected, boolean lobby, boolean inMatch) {
            return null;
        }
    }
}
