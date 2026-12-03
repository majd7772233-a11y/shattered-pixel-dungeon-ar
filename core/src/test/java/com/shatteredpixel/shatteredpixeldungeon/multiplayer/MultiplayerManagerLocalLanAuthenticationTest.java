package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.List;

public class MultiplayerManagerLocalLanAuthenticationTest {

    private MultiplayerManager manager;

    @Before
    public void setUp() {
        manager = MultiplayerManager.getInstance();
        manager.endSession();
    }

    @After
    public void tearDown() {
        manager.endSession();
    }

    @Test
    public void guestHandshakeInstallsAssignedIdentityAndSendsSignedJoinCommand() {
        LocalRoomAuthority authority = createRoomAuthority();
        String ticket = authority.createInvitation(authority.getHostSession());
        LocalRoomAuthority.InviteChallenge challenge =
                authority.beginPeerAuthentication("socket-guest-one");

        RecordingLanTransport transport = new RecordingLanTransport("host-transport");
        manager.configureLocalLanGuestInvitationTicket(ticket);
        manager.startSession("127.0.0.1:8990", "guest-transport", transport, false);

        Assert.assertFalse("Legacy gameplay must be blocked as soon as a LAN transport starts",
                manager.canSendLegacyGameplayTransportMessage());
        Assert.assertNull("A pre-authentication LAN ACTION must not be sent",
                manager.sendAction(NetworkActionType.MOVE, "{}", "{}"));
        manager.requestResync(0L);
        Assert.assertTrue("Pre-authentication gameplay attempts must not emit transport frames",
                transport.sent.isEmpty());

        NetworkMessage challengeWire = LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                challenge, "host-transport");
        manager.onMessageReceived(challengeWire);
        Assert.assertEquals(1, transport.sent.size());
        NetworkMessage proofWire = transport.sent.get(0);
        Assert.assertEquals(MessageType.ROOM_AUTH_RESPONSE, proofWire.messageType);
        Assert.assertFalse("The ticket must never be placed on the LAN wire",
                proofWire.payloadJson.contains(ticket));

        LocalRoomPeerAuthenticationProtocol.Proof proof =
                LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                        proofWire, "socket-guest-one", "guest-transport");
        Assert.assertNotNull(proof);
        LocalRoomAuthority.Session guest = authority.authenticatePeer(
                proof.getChallenge(), proof.getProof());
        Assert.assertNotNull(guest);

        NetworkMessage acceptance = LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                guest, challenge, "host-transport");
        manager.onMessageReceived(acceptance);

        Assert.assertEquals("The room identity must come from LocalRoomAuthority",
                guest.getPlayerId(), manager.getLocalPlayerId());
        Assert.assertNotEquals("The transport HELLO identity must remain separate",
                "guest-transport", manager.getLocalPlayerId());
        Assert.assertEquals(2, transport.sent.size());
        NetworkMessage joinFrame = transport.sent.get(1);
        Assert.assertEquals(MessageType.ROOM_AUTHENTICATED_FRAME, joinFrame.messageType);
        Assert.assertEquals("The outer TCP identity remains the original HELLO identity",
                "guest-transport", joinFrame.senderId);
        Assert.assertFalse(joinFrame.payloadJson.contains(ticket));

        NetworkMessage joinCommand =
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        joinFrame, "socket-guest-one", "guest-transport", authority, guest);
        Assert.assertNotNull(joinCommand);
        Assert.assertEquals(MessageType.JOIN_ROOM, joinCommand.messageType);
        Assert.assertEquals(guest.getPlayerId(), joinCommand.senderId);
        Assert.assertEquals(MultiplayerManager.SessionState.SESSION_BOUND, manager.getSessionState());

        Assert.assertTrue("Authenticated guest is now a local LAN lifecycle session",
                manager.isLocalLanSession());
        Assert.assertFalse("Legacy gameplay transport must be disabled for LAN",
                manager.canSendLegacyGameplayTransportMessage());
        int sentBeforeLegacyGameplay = transport.sent.size();
        Assert.assertNull("Legacy ACTION must not be sent on LAN",
                manager.sendAction(NetworkActionType.MOVE, "{}", "{}"));
        manager.sendAuthorityAction("legacy-action-request", NetworkActionType.MOVE, "{}", "{}");
        manager.requestResync(0L);
        manager.sendLevelReady();
        manager.publishNativeWorldMutation("legacy-world-request", "MOVE", 0, 1);
        manager.publishPublisherRebase(true);
        manager.publishCurrentLevel();
        manager.sendReconnect();
        Assert.assertEquals("No raw ACTION/LEVEL_DATA/RESYNC/RECONNECT frames may escape LAN",
                sentBeforeLegacyGameplay, transport.sent.size());

        LocalRoomAuthority.Result joinResult = authority.handle(guest, joinCommand);
        Assert.assertTrue(joinResult.isAccepted());
        LocalRoomAuthority.Delivery joinAck = null;
        for (LocalRoomAuthority.Delivery delivery : joinResult.getDeliveries()) {
            if (guest.getPlayerId().equals(delivery.getRecipientPlayerId())
                    && delivery.getMessage().messageType == MessageType.ACK) {
                joinAck = delivery;
                break;
            }
        }
        Assert.assertNotNull("The authority must produce a correlated JOIN ACK", joinAck);
        NetworkMessage replaced = new NetworkMessage(MessageType.ERROR, "{\"code\":\"SESSION_REPLACED\"}");
        replaced.requestId = joinCommand.requestId;
        NetworkMessage signedDelivery = LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedDelivery(
                replaced, guest.getIntegrityKey(), "host-transport", guest.getPlayerId());
        manager.onMessageReceived(signedDelivery);
        Assert.assertEquals("A verified SESSION_REPLACED delivery must reach the manager",
                MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertFalse("Manager teardown must disconnect the guest transport", transport.isConnected());

        authority.disconnect(guest);
    }

    @Test
    public void guestHeroSelectionWaitsForAuthenticatedRosterConfirmation() {
        com.badlogic.gdx.Application previousApplication = com.badlogic.gdx.Gdx.app;
        com.badlogic.gdx.Gdx.app = createSynchronousRenderQueue();
        try {
        LocalRoomAuthority authority = createRoomAuthority();
        String ticket = authority.createInvitation(authority.getHostSession());
        LocalRoomAuthority.InviteChallenge challenge =
                authority.beginPeerAuthentication("socket-guest-hero-selection");

        RecordingLanTransport transport = new RecordingLanTransport("host-transport");
        manager.configureLocalLanGuestInvitationTicket(ticket);
        manager.startSession("127.0.0.1:8990", "guest-transport", transport, false);
        manager.onMessageReceived(LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                challenge, "host-transport"));

        NetworkMessage proofWire = transport.sent.get(0);
        LocalRoomPeerAuthenticationProtocol.Proof proof =
                LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                        proofWire, "socket-guest-hero-selection", "guest-transport");
        Assert.assertNotNull(proof);
        LocalRoomAuthority.Session guest = authority.authenticatePeer(
                proof.getChallenge(), proof.getProof());
        Assert.assertNotNull(guest);
        manager.onMessageReceived(LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                guest, challenge, "host-transport"));

        NetworkMessage joinFrame = transport.sent.get(1);
        NetworkMessage joinCommand =
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        joinFrame, "socket-guest-hero-selection", "guest-transport", authority, guest);
        Assert.assertNotNull(joinCommand);
        LocalRoomAuthority.Result joined = authority.handle(guest, joinCommand);
        Assert.assertTrue(joined.getErrorCode(), joined.isAccepted());
        deliverToGuest(joined, guest, manager);

        Assert.assertEquals("The manager caches the rotated credential only after signed ROOM_STATE",
                guest.getPlayerId(), manager.getLocalLanGuestResumePlayerId());
        Assert.assertNotNull(manager.getLocalLanGuestResumeCredential());
        Assert.assertTrue(manager.isRoomMember());
        Assert.assertTrue(manager.isLocalLanSession());
        Assert.assertTrue("The default roster class comes from ROOM_STATE",
                manager.isRoomHeroClassSelectionConfirmed("WARRIOR"));
        Assert.assertFalse(manager.isRoomHeroClassSelectionConfirmed("MAGE"));
        Assert.assertFalse("Cleric remains outside the Native LAN Ready proof allowlist",
                manager.selectRoomHeroClass("CLERIC"));

        int beforeSelection = transport.sent.size();
        Assert.assertTrue(manager.selectRoomHeroClass("MAGE"));
        Assert.assertTrue("The selection remains pending until the signed ROOM_STATE arrives",
                manager.hasPendingRoomHeroClassSelection());
        Assert.assertFalse(manager.isRoomHeroClassSelectionConfirmed("MAGE"));
        Assert.assertFalse("A second class cannot overtake an unconfirmed class selection",
                manager.selectRoomHeroClass("ROGUE"));
        Assert.assertEquals("Only one authenticated class command may be in flight",
                beforeSelection + 1, transport.sent.size());

        NetworkMessage selectionFrame = transport.sent.get(beforeSelection);
        NetworkMessage selectionCommand =
                LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                        selectionFrame, "socket-guest-hero-selection", "guest-transport", authority, guest);
        Assert.assertNotNull(selectionCommand);
        Assert.assertEquals(MessageType.HERO_SELECT, selectionCommand.messageType);
        Assert.assertEquals(guest.getPlayerId(), selectionCommand.senderId);
        Assert.assertEquals("MAGE", new com.badlogic.gdx.utils.JsonReader()
                .parse(selectionCommand.payloadJson).getString("className"));

        LocalRoomAuthority.Result selected = authority.handle(guest, selectionCommand);
        Assert.assertTrue(selected.getErrorCode(), selected.isAccepted());
        deliverToGuest(selected, guest, manager);

        Assert.assertFalse(manager.hasPendingRoomHeroClassSelection());
        Assert.assertTrue(manager.isRoomHeroClassSelectionConfirmed("MAGE"));
        Assert.assertFalse(manager.isRoomHeroClassSelectionConfirmed("WARRIOR"));
        String authoritativeGuestClass = null;
        for (RoomMemberInfo member : RoomLobbyState.getMembers()) {
            if (guest.getPlayerId().equals(member.getPlayerId())) {
                authoritativeGuestClass = member.getClassName();
                break;
            }
        }
        Assert.assertEquals("The only accepted class change is reflected by the authoritative roster",
                "MAGE", authoritativeGuestClass);

        int leaveFrameIndex = transport.sent.size();
        Assert.assertTrue("The authenticated guest can leave explicitly", manager.leaveRoom());
        NetworkMessage leaveFrame = transport.sent.get(leaveFrameIndex);
        NetworkMessage leaveCommand = LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                leaveFrame, "socket-guest-hero-selection", "guest-transport", authority, guest);
        Assert.assertNotNull(leaveCommand);
        Assert.assertEquals(MessageType.LEAVE, leaveCommand.messageType);
        LocalRoomAuthority.Result left = authority.handle(guest, leaveCommand);
        Assert.assertTrue(left.getErrorCode(), left.isAccepted());
        deliverToGuest(left, guest, manager);
        Assert.assertFalse(manager.isRoomMember());
        Assert.assertNull("A validated ROOM_STATE after voluntary leave erases the resume credential",
                manager.getLocalLanGuestResumeCredential());
        Assert.assertNull(manager.getLocalLanGuestResumePlayerId());

        authority.disconnect(guest);
        } finally {
            manager.endSession();
            com.badlogic.gdx.Gdx.app = previousApplication;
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

    private static void deliverToGuest(LocalRoomAuthority.Result result,
                                       LocalRoomAuthority.Session guest,
                                       MultiplayerManager manager) {
        for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
            if (delivery.getRecipientPlayerId() != null
                    && !guest.getPlayerId().equals(delivery.getRecipientPlayerId())) continue;
            NetworkMessage signed = LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedDelivery(
                    delivery.getMessage(), guest.getIntegrityKey(), "host-transport", guest.getPlayerId());
            manager.onMessageReceived(signed);
        }
    }

    @Test
    public void guestRejectsRawRoomMessagesBeforeAuthentication() {
        RecordingLanTransport transport = new RecordingLanTransport("host-transport");
        manager.configureLocalLanGuestInvitationTicket(
                "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
        manager.startSession("127.0.0.1:8990", "guest-transport", transport, false);

        NetworkMessage rawRoomState = new NetworkMessage(MessageType.ROOM_STATE,
                "{\"roomStatus\":\"LOBBY\"}");
        transport.callback.onMessageReceived(rawRoomState);

        Assert.assertEquals(MultiplayerManager.SessionState.FAILED, manager.getSessionState());
        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertFalse(transport.isConnected());
        Assert.assertEquals("LOCAL_ROOM_AUTHENTICATED_MESSAGE_REQUIRED", manager.getSessionError());
    }

    @Test
    public void guestRejectsChallengeFromUnexpectedHostTransportIdentity() {
        LocalRoomAuthority authority = createRoomAuthority();
        LocalRoomAuthority.InviteChallenge challenge =
                authority.beginPeerAuthentication("socket-guest-wrong-host");

        RecordingLanTransport transport = new RecordingLanTransport("selected-host-transport");
        manager.configureLocalLanGuestInvitationTicket(
                "BBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBBB");
        manager.startSession("127.0.0.1:8990", "guest-transport", transport, false);

        NetworkMessage forgedHostChallenge = LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                challenge, "attacker-transport");
        manager.onMessageReceived(forgedHostChallenge);

        Assert.assertEquals(MultiplayerManager.SessionState.FAILED, manager.getSessionState());
        Assert.assertFalse(transport.isConnected());
        Assert.assertEquals("LOCAL_ROOM_HOST_ID_MISMATCH", manager.getSessionError());
    }

    @Test
    public void guestRequiresInvitationTicketWhenHostRequestsAuthentication() {
        LocalRoomAuthority authority = createRoomAuthority();
        LocalRoomAuthority.InviteChallenge challenge =
                authority.beginPeerAuthentication("socket-guest-no-ticket");
        RecordingLanTransport transport = new RecordingLanTransport("host-transport");
        manager.startSession("127.0.0.1:8990", "guest-transport", transport, false);

        manager.onMessageReceived(LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                challenge, "host-transport"));

        Assert.assertEquals(MultiplayerManager.SessionState.FAILED, manager.getSessionState());
        Assert.assertEquals("LOCAL_ROOM_INVITATION_REQUIRED", manager.getSessionError());
        Assert.assertFalse(transport.isConnected());
    }

    private static LocalRoomAuthority createRoomAuthority() {
        LocalRoomAuthority authority = new LocalRoomAuthority(
                "host-player", "host-local-session", new PreWorldNativePort());
        NetworkMessage create = new NetworkMessage(MessageType.CREATE_ROOM,
                "{\"gameMode\":\"COOP_DUNGEON\"}");
        create.senderId = authority.getHostSession().getPlayerId();
        create.requestId = "create-host-room";
        Assert.assertTrue(authority.handle(authority.getHostSession(), create).isAccepted());
        return authority;
    }

    private static final class RecordingLanTransport extends LANTransport {
        final List<NetworkMessage> sent = new ArrayList<>();
        final String remoteHostId;
        TransportCallback callback;
        boolean connected;

        RecordingLanTransport(String remoteHostId) {
            this.remoteHostId = remoteHostId;
        }

        @Override
        public void connect(String endpoint, TransportCallback callback) {
            this.callback = callback;
            connected = true;
            callback.onConnected();
        }

        @Override
        public void send(NetworkMessage message) {
            sent.add(NetworkMessage.parseJson(message.toJson()));
        }

        @Override
        public void disconnect() {
            boolean wasConnected = connected;
            connected = false;
            if (wasConnected && callback != null) callback.onDisconnected("test LAN transport disconnected");
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public String getRemoteHostId() {
            return remoteHostId;
        }
    }

    private static final class PreWorldNativePort implements LocalRoomAuthority.NativeRoomAuthorityPort {
        private LocalRoomAuthority.WorldState world = new LocalRoomAuthority.WorldState(
                9876L, 0L, 0, 0, false, null, -1L, false, false);

        @Override public boolean isOnGameThread() { return true; }
        @Override public LocalRoomAuthority.WorldState currentWorld() { return world; }
        @Override public boolean supportsGameMode(String gameMode) {
            return "COOP_DUNGEON".equals(gameMode);
        }
        @Override public boolean claimInitialPublisher(String playerId, long seed, long sequence) {
            if (world.publisherPlayerId != null || seed != world.seed || sequence != world.sequence) return false;
            world = new LocalRoomAuthority.WorldState(seed, sequence, world.depth, world.branch,
                    world.completeSnapshot, playerId, 1L, true, world.transitionPending);
            return true;
        }
        @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroStateJson, long expectedSeed, long expectedSequence) {
            return null;
        }
        @Override public boolean canStartMatch(String gameMode, long seed, long sequence,
                                               List<LocalRoomAuthority.MemberView> roster) { return false; }
        @Override public NetworkMessage buildCurrentSnapshotMessage() { return null; }
        @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long expectedSeed, long expectedSequence, boolean inMatch) {
            if (inMatch || expectedSeed != world.seed || expectedSequence != world.sequence) return null;
            return new LocalRoomAuthority.PlayerLeaveCommit(world, null, null, null, true);
        }
        @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String disconnectedPlayerId, long expectedSeed, long expectedSequence,
                long expectedPublisherTerm, boolean roomOwnerDisconnected, boolean lobby, boolean inMatch) {
            return null;
        }
    }
}
