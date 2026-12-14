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
    public void nativeMoveRequestUsesSignedFrameButNeverEntersRoomLifecycleHandler() {
        LocalRoomAuthority authority = createAuthority();
        LocalRoomAuthority.Session host = authority.getHostSession();

        NetworkMessage move = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST,
                "{\"expectedSeed\":1234,\"expectedLevelSeed\":55,\"expectedDepth\":2,"
                        + "\"expectedBranch\":0,\"expectedPublisherId\":\"host-player\","
                        + "\"expectedPublisherTerm\":1,\"fromPosition\":10,\"targetPosition\":11}");
        move.requestId = "authenticated-native-move";
        move.senderId = host.getPlayerId();
        move.sequence = 7L;

        NetworkMessage frame = LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedCommand(
                move, host.getIntegrityKey(), "host-transport");
        NetworkMessage unwrapped = LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                NetworkMessage.parseLanJson(frame.toJson()), host.getConnectionId(),
                "host-transport", authority, host);

        Assert.assertNotNull("The dedicated Native MOVE type is allowed only inside the signed frame",
                unwrapped);
        Assert.assertEquals(MessageType.NATIVE_MOVE_REQUEST, unwrapped.messageType);
        Assert.assertEquals(host.getPlayerId(), unwrapped.senderId);
        Assert.assertFalse(RoomAuthorityProtocol.isClientCommand(unwrapped.messageType));
        Assert.assertTrue(RoomAuthorityProtocol.isAuthenticatedClientFrameCommand(unwrapped.messageType));

        LocalRoomAuthority.Result rejected = authority.handle(host, unwrapped);
        Assert.assertFalse(rejected.isAccepted());
        Assert.assertEquals("NATIVE_MOVE_EXECUTOR_NOT_CONNECTED", rejected.getErrorCode());

        NetworkMessage legacyAction = new NetworkMessage(MessageType.ACTION, "{}");
        legacyAction.requestId = "legacy-action";
        legacyAction.senderId = host.getPlayerId();
        try {
            LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedCommand(
                    legacyAction, host.getIntegrityKey(), "host-transport");
            Assert.fail("Legacy ACTION must remain outside the authenticated Native MOVE allowlist");
        } catch (IllegalArgumentException expected) {
            Assert.assertEquals("ROOM_AUTH_COMMAND_REQUIRED", expected.getMessage());
        }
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

    @Test
    public void guestCanResumeWithStableIdentityUsingFreshChallengeAndRotatedCredential() {
        LocalRoomAuthority authority = createAuthority();
        LocalRoomAuthority.Session host = authority.getHostSession();
        Assert.assertTrue(authority.handle(host, createRoomCommand(host.getPlayerId())).isAccepted());

        String invitation = authority.createInvitation(host);
        LocalRoomAuthority.InviteChallenge firstChallenge =
                authority.beginPeerAuthentication("resume-protocol-first-socket");
        LocalRoomPeerClientSession firstClient = new LocalRoomPeerClientSession(
                "host-transport", "guest-transport-first", invitation);
        NetworkMessage firstProofWire = firstClient.respondToChallenge(
                LocalRoomPeerAuthenticationProtocol.createChallengeMessage(firstChallenge, "host-transport"));
        LocalRoomPeerAuthenticationProtocol.Proof firstProof =
                LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                        NetworkMessage.parseLanJson(firstProofWire.toJson()),
                        "resume-protocol-first-socket", "guest-transport-first");
        Assert.assertNotNull(firstProof);
        LocalRoomAuthority.Session firstSession = authority.authenticatePeer(
                firstProof.getChallenge(), firstProof.getProof());
        Assert.assertNotNull(firstSession);
        Assert.assertTrue(firstClient.acceptAcceptance(
                LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                        firstSession, firstChallenge, "host-transport")));
        String firstCredential = firstClient.getPendingResumeCredential();
        Assert.assertNotNull(firstCredential);
        Assert.assertNull("A newly derived token is not committed before authoritative JOIN_ROOM",
                firstClient.getResumeCredential());

        NetworkMessage firstJoin = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        firstJoin.requestId = "resume-protocol-first-join";
        firstJoin.senderId = firstSession.getPlayerId();
        Assert.assertTrue(authority.handle(firstSession, firstJoin).isAccepted());
        Assert.assertTrue(firstClient.commitResumeCredential());
        String playerId = firstClient.getAssignedPlayerId();
        Assert.assertEquals(firstCredential, firstClient.getResumeCredential());
        Assert.assertTrue(authority.disconnect(firstSession).isAccepted());

        LocalRoomAuthority.InviteChallenge resumeChallenge =
                authority.beginPeerAuthentication("resume-protocol-second-socket");
        LocalRoomPeerClientSession resumedClient = new LocalRoomPeerClientSession(
                "host-transport", "guest-transport-second", playerId, firstCredential);
        NetworkMessage resumeProofWire = resumedClient.respondToChallenge(
                LocalRoomPeerAuthenticationProtocol.createChallengeMessage(resumeChallenge, "host-transport"));
        Assert.assertNotNull(resumeProofWire);
        Assert.assertFalse("The stored resume credential must never be sent over the wire",
                resumeProofWire.payloadJson.contains(firstCredential));
        LocalRoomPeerAuthenticationProtocol.Proof resumeProof =
                LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                        NetworkMessage.parseLanJson(resumeProofWire.toJson()),
                        "resume-protocol-second-socket", "guest-transport-second");
        Assert.assertNotNull(resumeProof);
        Assert.assertTrue(resumeProof.isResumeAuthentication());
        Assert.assertEquals(playerId, resumeProof.getResumePlayerId());

        LocalRoomAuthority.Session resumedSession = authority.authenticateResumePeer(
                resumeProof.getChallenge(), resumeProof.getResumePlayerId(), resumeProof.getProof());
        Assert.assertNotNull(resumedSession);
        Assert.assertEquals("Resume must restore the same room member, not mint a new identity",
                playerId, resumedSession.getPlayerId());
        Assert.assertTrue(resumedSession.isResumeAuthentication());
        Assert.assertTrue(resumedClient.acceptAcceptance(
                LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                        resumedSession, resumeChallenge, "host-transport")));
        String nextCredential = resumedClient.getPendingResumeCredential();
        Assert.assertNotNull(nextCredential);
        Assert.assertNotEquals(firstCredential, nextCredential);
        Assert.assertEquals("The prior token remains local until the room state confirms membership",
                firstCredential, resumedClient.getResumeCredential());

        LocalRoomAuthority.InviteChallenge concurrentChallenge =
                authority.beginPeerAuthentication("resume-protocol-concurrent-socket");
        String concurrentProof = LocalRoomAuthority.createResumeProof(
                firstCredential, playerId, concurrentChallenge);
        Assert.assertNull("An active resumed member cannot authenticate a second socket",
                authority.authenticateResumePeer(concurrentChallenge, playerId, concurrentProof));
        Assert.assertNull("The accepted challenge cannot be replayed",
                authority.authenticateResumePeer(resumeChallenge, playerId, resumeProof.getProof()));

        NetworkMessage resumedJoin = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        resumedJoin.requestId = "resume-protocol-second-join";
        resumedJoin.senderId = playerId;
        LocalRoomAuthority.Result joinResult = authority.handle(resumedSession, resumedJoin);
        Assert.assertTrue(joinResult.getErrorCode(), joinResult.isAccepted());
        Assert.assertTrue(resumedClient.commitResumeCredential());
        Assert.assertEquals(nextCredential, resumedClient.getResumeCredential());
        Assert.assertNotEquals("The committed resume token is rotated after the authoritative roster update",
                firstCredential, resumedClient.getResumeCredential());

        firstClient.close();
        resumedClient.close();
        Assert.assertNull("Closing the client erases its retained resume credential",
                resumedClient.getResumeCredential());
        Assert.assertNull("Closing the client erases a pending rotated credential",
                resumedClient.getPendingResumeCredential());
        Assert.assertTrue(authority.disconnect(resumedSession).isAccepted());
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
