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
