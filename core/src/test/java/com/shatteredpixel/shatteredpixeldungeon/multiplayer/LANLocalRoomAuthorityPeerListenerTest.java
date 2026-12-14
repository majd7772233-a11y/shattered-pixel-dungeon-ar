package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

public class LANLocalRoomAuthorityPeerListenerTest {

    @Test
    public void authenticatesOnGameThreadAcceptsOnlySignedAuthorityCommandsAndRejectsRawGameplay() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.connect("socket-a", "guest-transport-a");

        NetworkMessage challengeWire = fixture.connections.lastSent("socket-a");
        Assert.assertEquals(MessageType.ROOM_AUTH_CHALLENGE, challengeWire.messageType);
        LocalRoomAuthority.InviteChallenge challenge =
                LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                        challengeWire, "host-transport");
        Assert.assertNotNull(challenge);

        NetworkMessage proof = LocalRoomPeerAuthenticationProtocol.createProofMessage(
                challenge, fixture.ticket, "guest-transport-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", proof));
        fixture.dispatcher.drain();

        LocalRoomAuthority.Session session = fixture.events.authenticatedSession;
        Assert.assertNotNull("valid one-use proof must bind one authority Session", session);
        Assert.assertEquals("socket-a", session.getConnectionId());
        Assert.assertNotEquals("guest transport HELLO is never the room player identity",
                "guest-transport-a", session.getPlayerId());
        NetworkMessage accepted = fixture.connections.lastSent("socket-a");
        Assert.assertEquals(MessageType.ROOM_AUTH_ACCEPTED, accepted.messageType);
        Assert.assertEquals(session.getPlayerId(),
                LocalRoomPeerAuthenticationProtocol.parseAcceptedMessage(
                        accepted, challenge, "host-transport", fixture.ticket));
        Assert.assertTrue(fixture.authority.isCurrentSession(session));

        NetworkMessage join = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        join.senderId = session.getPlayerId();
        join.requestId = "guest-join";
        NetworkMessage authenticatedJoin =
                LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedCommand(
                        join, session.getIntegrityKey(), "guest-transport-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", authenticatedJoin));
        fixture.dispatcher.drain();

        Assert.assertEquals(1, fixture.events.authorityResults.size());
        Assert.assertTrue("JOIN must be handled by LocalRoomAuthority on the game thread",
                fixture.events.authorityResults.get(0).isAccepted());
        Assert.assertTrue(fixture.events.allCallbacksOnGameThread);
        Assert.assertEquals(1, fixture.adapter.getPeerCount());
        Assert.assertTrue(fixture.connections.isOpen("socket-a"));

        NetworkMessage move = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST,
                "{\"expectedSeed\":1234,\"expectedLevelSeed\":444,\"expectedDepth\":1,"
                        + "\"expectedBranch\":0,\"expectedPublisherId\":\"host-player\","
                        + "\"expectedPublisherTerm\":1,\"fromPosition\":3,\"targetPosition\":4}");
        move.requestId = "signed-native-move-before-start";
        move.senderId = session.getPlayerId();
        move.sequence = 7L;
        NetworkMessage signedMove = LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedCommand(
                move, session.getIntegrityKey(), "guest-transport-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", signedMove));
        fixture.dispatcher.drain();

        Assert.assertEquals("signed MOVE intake is handled by its dedicated room admission path",
                2, fixture.events.authorityResults.size());
        Assert.assertEquals("ROOM_MATCH_NOT_PLAYING",
                fixture.events.authorityResults.get(1).getErrorCode());
        Assert.assertTrue("a well-authenticated but premature MOVE must not disconnect its peer",
                fixture.connections.isOpen("socket-a"));
        NetworkMessage moveErrorFrame = fixture.connections.lastSent("socket-a");
        Assert.assertEquals(MessageType.ROOM_AUTHENTICATED_DELIVERY, moveErrorFrame.messageType);
        NetworkMessage moveError = LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedDelivery(
                moveErrorFrame, "host-transport", session.getPlayerId(), session.getIntegrityKey());
        Assert.assertNotNull(moveError);
        Assert.assertEquals(MessageType.ERROR, moveError.messageType);
        Assert.assertTrue(moveError.payloadJson.contains("ROOM_MATCH_NOT_PLAYING"));
        NetworkMessage rawReady = new NetworkMessage(MessageType.READY, "{\"ready\":true}");
        rawReady.senderId = "guest-transport-a";
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", rawReady));
        fixture.dispatcher.drain();

        Assert.assertFalse("raw gameplay must never reach authority", fixture.authority.isCurrentSession(session));
        Assert.assertTrue("only the offending socket must be closed",
                fixture.connections.isClosed("socket-a"));
        Assert.assertEquals("LOCAL_ROOM_UNSIGNED_GAMEPLAY_FRAME_REJECTED",
                fixture.events.lastRejectedReason);
        Assert.assertEquals(1, fixture.events.disconnections.size());
        Assert.assertTrue("an explicit authenticated-session disconnect is accepted by the authority",
                fixture.events.disconnections.get(0).isAccepted());
        Assert.assertEquals(0, fixture.adapter.getPeerCount());
        Assert.assertTrue(fixture.events.allCallbacksOnGameThread);
    }


    @Test
    public void nativeMoveCompletionIsQueuedOnceAndPublishedOnlyAfterLeaseRelease() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.connect("socket-a", "guest-transport-a");
        LocalRoomPeerClientSession guestClient = fixture.authenticateGuest(
                "socket-a", "guest-transport-a", fixture.ticket);

        NetworkMessage join = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        join.requestId = "async-move-join";
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", guestClient.wrapCommand(join)));
        fixture.dispatcher.drain();
        Assert.assertTrue(fixture.events.authorityResults.get(0).isAccepted());

        String readyPayload = "{\"ready\":true,\"seed\":1234,\"sequence\":7,"
                + "\"className\":\"WARRIOR\","
                + "\"heroStateJson\":\"{\\\"hp\\\":20,\\\"ht\\\":20,\\\"pos\\\":3,\\\"shielding\\\":0}\"}";
        NetworkMessage hostReady = new NetworkMessage(MessageType.READY, readyPayload);
        hostReady.requestId = "async-move-host-ready";
        hostReady.senderId = "host-player";
        LocalRoomAuthority.Result hostReadyResult =
                fixture.authority.handle(fixture.authority.getHostSession(), hostReady);
        Assert.assertTrue(hostReadyResult.getErrorCode(), hostReadyResult.isAccepted());

        NetworkMessage guestReady = new NetworkMessage(MessageType.READY, readyPayload);
        guestReady.requestId = "async-move-guest-ready";
        guestReady.senderId = guestClient.getAssignedPlayerId();
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", guestClient.wrapCommand(guestReady)));
        fixture.dispatcher.drain();
        Assert.assertTrue(fixture.authority.isCurrentSession(fixture.events.authenticatedSession));

        NetworkMessage start = new NetworkMessage(MessageType.MATCH_START,
                "{\"operation\":\"START\",\"seed\":1234,\"sequence\":7}");
        start.requestId = "async-move-start";
        start.senderId = "host-player";
        LocalRoomAuthority.Result startResult =
                fixture.authority.handle(fixture.authority.getHostSession(), start);
        Assert.assertTrue(startResult.getErrorCode(), startResult.isAccepted());

        fixture.events.transferNativeMoveLease = true;
        int resultsBeforeMove = fixture.events.authorityResults.size();
        int sentBeforeMove = fixture.connections.messages("socket-a").size();
        NetworkMessage move = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST,
                "{\"expectedSeed\":1234,\"expectedLevelSeed\":444,\"expectedDepth\":1,"
                        + "\"expectedBranch\":0,\"expectedPublisherId\":\"host-player\","
                        + "\"expectedPublisherTerm\":1,\"fromPosition\":3,\"targetPosition\":4}");
        move.requestId = "async-native-move-1";
        move.senderId = guestClient.getAssignedPlayerId();
        move.sequence = 7L;
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", guestClient.wrapCommand(move)));
        fixture.dispatcher.drain();

        Assert.assertEquals(1, fixture.events.nativeMoveHandlerCalls);
        Assert.assertNotNull("Async handler must retain the completion callback",
                fixture.events.nativeMoveCompletion);
        Assert.assertNotNull("Async handler must retain the exact admitted room lease",
                fixture.events.nativeMoveLease);
        Assert.assertTrue("Lease ownership is transferred while Actor work is pending",
                fixture.events.nativeMoveLease.isOpenForActorContinuation());
        Assert.assertEquals(resultsBeforeMove, fixture.events.authorityResults.size());
        Assert.assertEquals("No guest delivery may be published before completion",
                sentBeforeMove, fixture.connections.messages("socket-a").size());

        LocalRoomAuthority.Result completedResult = fixture.authority.rejectNativeMoveRequest(
                fixture.events.authenticatedSession, move, "NATIVE_MOVE_ASYNC_TEST_COMPLETE");
        fixture.events.nativeMoveCompletion.onCompleted(completedResult);
        Assert.assertEquals("Completion must only enqueue publication; it cannot deliver inline",
                resultsBeforeMove, fixture.events.authorityResults.size());
        Assert.assertEquals(sentBeforeMove, fixture.connections.messages("socket-a").size());

        Assert.assertTrue("Test represents the mailbox's final Render release",
                fixture.events.nativeMoveLease.release());
        fixture.events.nativeMoveCompletion.onCompleted(
                fixture.authority.rejectNativeMoveRequest(
                        fixture.events.authenticatedSession, move, "NATIVE_MOVE_DUPLICATE_COMPLETION"));
        fixture.dispatcher.drain();

        Assert.assertEquals("A repeated completion callback must not publish twice",
                resultsBeforeMove + 1, fixture.events.authorityResults.size());
        Assert.assertSame(completedResult, fixture.events.authorityResults.get(resultsBeforeMove));
        Assert.assertTrue(fixture.events.allCallbacksOnGameThread);
        Assert.assertTrue(fixture.authority.isCurrentSession(fixture.events.authenticatedSession));
        Assert.assertTrue(fixture.connections.isOpen("socket-a"));

        NetworkMessage deliveredFrame = fixture.connections.lastSent("socket-a");
        Assert.assertEquals(MessageType.ROOM_AUTHENTICATED_DELIVERY, deliveredFrame.messageType);
        NetworkMessage delivered = LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedDelivery(
                deliveredFrame, "host-transport", guestClient.getAssignedPlayerId(),
                fixture.events.authenticatedSession.getIntegrityKey());
        Assert.assertNotNull(delivered);
        Assert.assertEquals(MessageType.ERROR, delivered.messageType);
        Assert.assertTrue(delivered.payloadJson.contains("NATIVE_MOVE_ASYNC_TEST_COMPLETE"));
    }

    @Test
    public void authorityDeliveriesReachOnlyTheMatchingAuthenticatedRoomMember() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.connect("socket-a", "guest-transport-a");
        LocalRoomPeerClientSession guestA = fixture.authenticateGuest(
                "socket-a", "guest-transport-a", fixture.ticket);

        fixture.connect("socket-b", "guest-transport-b");
        String secondTicket = fixture.authority.createInvitation(fixture.authority.getHostSession());
        LocalRoomPeerClientSession guestB = fixture.authenticateGuest(
                "socket-b", "guest-transport-b", secondTicket);

        NetworkMessage join = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        join.requestId = "join-a";
        NetworkMessage authenticatedJoin = guestA.wrapCommand(join);
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", authenticatedJoin));
        fixture.dispatcher.drain();

        Assert.assertEquals(1, fixture.events.authorityResults.size());
        Assert.assertTrue(fixture.events.authorityResults.get(0).isAccepted());
        Assert.assertTrue("host-local room-state delivery must be surfaced to the local owner",
                containsType(fixture.events.hostAuthorityDeliveries, MessageType.ROOM_STATE));

        NetworkMessage firstGuestDelivery = firstMessageOfType(
                fixture.connections.messages("socket-a"), MessageType.ROOM_AUTHENTICATED_DELIVERY);
        Assert.assertNotNull("joined guest must receive signed authority output", firstGuestDelivery);
        NetworkMessage unwrappedForA = guestA.unwrapDelivery(firstGuestDelivery);
        Assert.assertNotNull(unwrappedForA);
        Assert.assertTrue(RoomAuthorityProtocol.isAuthorityDelivery(unwrappedForA.messageType));

        Assert.assertEquals("an authenticated but non-member peer receives no member state",
                0, fixture.connections.countSent("socket-b", MessageType.ROOM_AUTHENTICATED_DELIVERY));
        Assert.assertNull("guest A's signed frame cannot be replayed with guest B's session key",
                guestB.unwrapDelivery(firstGuestDelivery));

        int socketAStart = fixture.connections.messages("socket-a").size();
        int socketBStart = fixture.connections.messages("socket-b").size();
        NetworkMessage joinB = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        joinB.requestId = "join-b";
        NetworkMessage authenticatedJoinB = guestB.wrapCommand(joinB);
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-b", "guest-transport-b", authenticatedJoinB));
        fixture.dispatcher.drain();

        boolean guestAAckForGuestB = false;
        boolean guestBAckForGuestB = false;
        List<NetworkMessage> messagesA = fixture.connections.messages("socket-a");
        List<NetworkMessage> messagesB = fixture.connections.messages("socket-b");
        for (int i = socketAStart; i < messagesA.size(); i++) {
            NetworkMessage frame = messagesA.get(i);
            Assert.assertEquals(MessageType.ROOM_AUTHENTICATED_DELIVERY, frame.messageType);
            NetworkMessage inner = guestA.unwrapDelivery(frame);
            Assert.assertNotNull(inner);
            guestAAckForGuestB |= inner.messageType == MessageType.ACK && "join-b".equals(inner.requestId);
        }
        for (int i = socketBStart; i < messagesB.size(); i++) {
            NetworkMessage frame = messagesB.get(i);
            Assert.assertEquals(MessageType.ROOM_AUTHENTICATED_DELIVERY, frame.messageType);
            NetworkMessage inner = guestB.unwrapDelivery(frame);
            Assert.assertNotNull(inner);
            guestBAckForGuestB |= inner.messageType == MessageType.ACK && "join-b".equals(inner.requestId);
        }
        Assert.assertFalse("Guest B's correlated ACK must not leak to guest A", guestAAckForGuestB);
        Assert.assertTrue("Guest B must receive its own correlated ACK", guestBAckForGuestB);
        Assert.assertTrue(fixture.events.allCallbacksOnGameThread);
    }

    private static boolean containsType(List<NetworkMessage> messages, MessageType type) {
        return firstMessageOfType(messages, type) != null;
    }

    private static NetworkMessage firstMessageOfType(List<NetworkMessage> messages, MessageType type) {
        for (NetworkMessage message : messages) {
            if (message != null && message.messageType == type) return message;
        }
        return null;
    }

    @Test
    public void listenerAuthenticatesLobbyResumeOnFreshSocketAndKeepsSameMemberIdentity() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.connect("resume-socket-a", "guest-transport-a");
        LocalRoomPeerClientSession firstClient = fixture.authenticateGuest(
                "resume-socket-a", "guest-transport-a", fixture.ticket);
        String playerId = firstClient.getAssignedPlayerId();

        NetworkMessage firstJoin = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        firstJoin.requestId = "listener-resume-first-join";
        NetworkMessage signedFirstJoin = firstClient.wrapCommand(firstJoin);
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "resume-socket-a", "guest-transport-a", signedFirstJoin));
        fixture.dispatcher.drain();
        Assert.assertEquals(1, fixture.events.authorityResults.size());
        Assert.assertTrue(fixture.events.authorityResults.get(0).isAccepted());
        Assert.assertTrue(firstClient.commitResumeCredential());
        String resumeCredential = firstClient.getResumeCredential();
        Assert.assertNotNull(resumeCredential);

        fixture.fromWorker(() -> fixture.adapter.onPeerDisconnected(
                "resume-socket-a", "guest-transport-a"));
        fixture.dispatcher.drain();
        Assert.assertEquals(1, fixture.events.disconnections.size());
        Assert.assertTrue(fixture.events.disconnections.get(0).isAccepted());

        fixture.connect("resume-socket-b", "guest-transport-b");
        LocalRoomPeerClientSession resumedClient = new LocalRoomPeerClientSession(
                "host-transport", "guest-transport-b", playerId, resumeCredential);
        NetworkMessage resumeProof = resumedClient.respondToChallenge(
                fixture.connections.lastSent("resume-socket-b"));
        Assert.assertNotNull(resumeProof);
        Assert.assertFalse("The stored secret is not disclosed to the host transport",
                resumeProof.payloadJson.contains(resumeCredential));
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "resume-socket-b", "guest-transport-b", resumeProof));
        fixture.dispatcher.drain();

        LocalRoomAuthority.Session resumedSession = fixture.events.authenticatedSession;
        Assert.assertNotNull(resumedSession);
        Assert.assertEquals("A resumed socket maps back to the original room member",
                playerId, resumedSession.getPlayerId());
        NetworkMessage accepted = fixture.connections.lastSent("resume-socket-b");
        Assert.assertEquals(MessageType.ROOM_AUTH_ACCEPTED, accepted.messageType);
        Assert.assertTrue(resumedClient.acceptAcceptance(accepted));
        String rotatedCredential = resumedClient.getPendingResumeCredential();
        Assert.assertNotNull(rotatedCredential);
        Assert.assertNotEquals(resumeCredential, rotatedCredential);

        NetworkMessage resumedJoin = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
        resumedJoin.requestId = "listener-resume-second-join";
        NetworkMessage signedResumedJoin = resumedClient.wrapCommand(resumedJoin);
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "resume-socket-b", "guest-transport-b", signedResumedJoin));
        fixture.dispatcher.drain();
        Assert.assertEquals(2, fixture.events.authorityResults.size());
        Assert.assertTrue(fixture.events.authorityResults.get(1).isAccepted());
        Assert.assertTrue("The client commits token rotation only after the authoritative JOIN result",
                resumedClient.commitResumeCredential());
        Assert.assertEquals(rotatedCredential, resumedClient.getResumeCredential());
        Assert.assertTrue(fixture.events.allCallbacksOnGameThread);

        firstClient.close();
        resumedClient.close();
        fixture.fromWorker(() -> fixture.adapter.onPeerDisconnected(
                "resume-socket-b", "guest-transport-b"));
        fixture.dispatcher.drain();
    }

    @Test
    public void invalidProofClosesOnlyThatPeerAndCancelsItsPendingChallenge() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.connect("socket-a", "guest-transport-a");
        fixture.connect("socket-b", "guest-transport-b");

        LocalRoomAuthority.InviteChallenge challenge =
                LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                        fixture.connections.lastSent("socket-a"), "host-transport");
        Assert.assertNotNull(challenge);
        NetworkMessage invalidProof = LocalRoomPeerAuthenticationProtocol.createProofMessage(
                challenge, fixture.ticket + "wrong", "guest-transport-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", invalidProof));
        fixture.dispatcher.drain();

        Assert.assertTrue(fixture.connections.isClosed("socket-a"));
        Assert.assertTrue(fixture.connections.isOpen("socket-b"));
        Assert.assertEquals(1, fixture.adapter.getPeerCount());
        Assert.assertEquals("LOCAL_ROOM_PEER_AUTHENTICATION_FAILED",
                fixture.events.lastRejectedReason);

        fixture.connections.reopen("socket-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerConnected(
                "socket-a", "guest-transport-a"));
        fixture.dispatcher.drain();
        Assert.assertTrue("failed authentication must release its socket challenge",
                fixture.connections.countSent("socket-a", MessageType.ROOM_AUTH_CHALLENGE) == 2);
        Assert.assertTrue(fixture.connections.isOpen("socket-b"));
        Assert.assertEquals(2, fixture.adapter.getPeerCount());
    }

    @Test
    public void closeRevokesAllBoundSessionsAndClosesTheirSockets() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.connect("socket-a", "guest-transport-a");
        LocalRoomAuthority.InviteChallenge challenge =
                LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                        fixture.connections.lastSent("socket-a"), "host-transport");
        NetworkMessage proof = LocalRoomPeerAuthenticationProtocol.createProofMessage(
                challenge, fixture.ticket, "guest-transport-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", proof));
        fixture.dispatcher.drain();

        LocalRoomAuthority.Session session = fixture.events.authenticatedSession;
        Assert.assertNotNull(session);
        fixture.adapter.close();

        Assert.assertTrue(fixture.connections.isClosed("socket-a"));
        Assert.assertFalse(fixture.authority.isCurrentSession(session));
        Assert.assertEquals(0, fixture.adapter.getPeerCount());
        Assert.assertEquals("LOCAL_ROOM_PEER_ADAPTER_CLOSED",
                fixture.events.lastRejectedReason);
    }

    @Test
    public void mismatchedDisconnectClaimStillRevokesTheBoundAuthoritySession() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.connect("socket-a", "guest-transport-a");
        LocalRoomAuthority.InviteChallenge challenge =
                LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                        fixture.connections.lastSent("socket-a"), "host-transport");
        NetworkMessage proof = LocalRoomPeerAuthenticationProtocol.createProofMessage(
                challenge, fixture.ticket, "guest-transport-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerMessage(
                "socket-a", "guest-transport-a", proof));
        fixture.dispatcher.drain();

        LocalRoomAuthority.Session session = fixture.events.authenticatedSession;
        Assert.assertNotNull(session);
        fixture.fromWorker(() -> fixture.adapter.onPeerDisconnected(
                "socket-a", "different-transport-claim"));
        fixture.dispatcher.drain();

        Assert.assertFalse("disconnect identity mismatch must not leak authority sessions",
                fixture.authority.isCurrentSession(session));
        Assert.assertTrue(fixture.connections.isClosed("socket-a"));
        Assert.assertEquals("LOCAL_ROOM_PEER_DISCONNECT_ID_MISMATCH",
                fixture.events.lastRejectedReason);
        Assert.assertEquals(0, fixture.adapter.getPeerCount());
    }

    @Test
    public void dispatcherFailureClosesPeerWithoutRunningAuthorityWorkOnWorker() throws Exception {
        Fixture fixture = new Fixture();
        fixture.createRoom();
        fixture.dispatcher.accepting = false;
        fixture.connections.open("socket-a");
        fixture.fromWorker(() -> fixture.adapter.onPeerConnected(
                "socket-a", "guest-transport-a"));

        Assert.assertTrue(fixture.connections.isClosed("socket-a"));
        Assert.assertEquals(0, fixture.adapter.getPeerCount());
        Assert.assertNull(fixture.events.authenticatedSession);
    }

    @Test
    public void pendingChallengeCannotBeDuplicatedButCanBeCancelledForSameSocket() {
        Fixture fixture = new Fixture();
        LocalRoomAuthority.InviteChallenge first =
                fixture.authority.beginPeerAuthentication("duplicate-socket");

        try {
            fixture.authority.beginPeerAuthentication("duplicate-socket");
            Assert.fail("a socket must never own two pending challenges");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("ROOM_CONNECTION_CHALLENGE_PENDING", expected.getMessage());
        }

        Assert.assertTrue(fixture.authority.cancelPeerAuthentication(first));
        Assert.assertFalse("a cancelled challenge cannot be cancelled twice",
                fixture.authority.cancelPeerAuthentication(first));
        Assert.assertNotNull("the same socket can retry after cancellation",
                fixture.authority.beginPeerAuthentication("duplicate-socket"));
    }

    private static final class Fixture {
        final Thread owner = Thread.currentThread();
        final TestDispatcher dispatcher = new TestDispatcher(owner);
        final FakeConnectionControl connections = new FakeConnectionControl();
        final RecordingEvents events = new RecordingEvents(owner);
        final FakeNativePort nativePort = new FakeNativePort(dispatcher);
        final LocalRoomAuthority authority = new LocalRoomAuthority(
                "host-player", "host-connection", nativePort);
        final LANLocalRoomAuthorityPeerListener adapter =
                new LANLocalRoomAuthorityPeerListener(authority, connections,
                        "host-transport", dispatcher, events);
        String ticket;

        void createRoom() {
            NetworkMessage create = new NetworkMessage(
                    MessageType.CREATE_ROOM, "{\"gameMode\":\"COOP_DUNGEON\"}");
            create.senderId = "untrusted-transport-label";
            create.requestId = "host-create-room";
            LocalRoomAuthority.Result result = authority.handle(authority.getHostSession(), create);
            Assert.assertTrue(result.getErrorCode(), result.isAccepted());
            adapter.routeAuthorityResult(result);
            ticket = authority.createInvitation(authority.getHostSession());
        }

        void connect(String connectionId, String transportPlayerId) throws Exception {
            connections.open(connectionId);
            fromWorker(() -> adapter.onPeerConnected(connectionId, transportPlayerId));
            dispatcher.drain();
            NetworkMessage challenge = connections.lastSent(connectionId);
            Assert.assertNotNull(challenge);
            Assert.assertEquals(MessageType.ROOM_AUTH_CHALLENGE, challenge.messageType);
        }

        LocalRoomPeerClientSession authenticateGuest(String connectionId, String transportPlayerId,
                                                      String invitationTicket) throws Exception {
            LocalRoomPeerClientSession client = new LocalRoomPeerClientSession(
                    "host-transport", transportPlayerId, invitationTicket);
            NetworkMessage challenge = connections.lastSent(connectionId);
            NetworkMessage proof = client.respondToChallenge(challenge);
            Assert.assertNotNull("client should produce a proof for its configured host", proof);
            fromWorker(() -> adapter.onPeerMessage(connectionId, transportPlayerId, proof));
            dispatcher.drain();
            NetworkMessage accepted = connections.lastSent(connectionId);
            Assert.assertEquals(MessageType.ROOM_AUTH_ACCEPTED, accepted.messageType);
            Assert.assertTrue("client must verify the host's acceptance MAC",
                    client.acceptAcceptance(accepted));
            return client;
        }

        void fromWorker(Runnable runnable) throws Exception {
            Thread worker = new Thread(runnable, "lan-peer-callback-test");
            worker.start();
            worker.join(5000L);
            Assert.assertFalse("peer callback worker did not finish", worker.isAlive());
        }
    }

    private static final class TestDispatcher
            implements LANLocalRoomAuthorityPeerListener.GameThreadDispatcher {
        private final Thread owner;
        private final Queue<Runnable> queue = new ArrayDeque<>();
        volatile boolean accepting = true;

        TestDispatcher(Thread owner) { this.owner = owner; }

        @Override public boolean isOnGameThread() { return Thread.currentThread() == owner; }

        @Override
        public synchronized boolean post(Runnable task) {
            if (!accepting || task == null) return false;
            queue.offer(task);
            return true;
        }

        void drain() {
            Assert.assertTrue(isOnGameThread());
            while (true) {
                Runnable task;
                synchronized (this) { task = queue.poll(); }
                if (task == null) return;
                task.run();
            }
        }
    }

    private static final class FakeConnectionControl
            implements LANLocalRoomAuthorityPeerListener.ConnectionControl {
        private final Map<String, List<NetworkMessage>> sent = new HashMap<>();
        private final Set<String> open = new HashSet<>();
        private final Set<String> closed = new HashSet<>();

        synchronized void open(String connectionId) {
            open.add(connectionId);
            closed.remove(connectionId);
            sent.computeIfAbsent(connectionId, key -> new ArrayList<>());
        }

        synchronized void reopen(String connectionId) { open(connectionId); }
        synchronized boolean isOpen(String connectionId) { return open.contains(connectionId); }
        synchronized boolean isClosed(String connectionId) { return closed.contains(connectionId); }

        synchronized NetworkMessage lastSent(String connectionId) {
            List<NetworkMessage> messages = sent.get(connectionId);
            return messages == null || messages.isEmpty() ? null : messages.get(messages.size() - 1);
        }

        synchronized List<NetworkMessage> messages(String connectionId) {
            List<NetworkMessage> messages = sent.get(connectionId);
            return messages == null ? new ArrayList<NetworkMessage>() : new ArrayList<>(messages);
        }

        synchronized int countSent(String connectionId, MessageType type) {
            List<NetworkMessage> messages = sent.get(connectionId);
            if (messages == null) return 0;
            int count = 0;
            for (NetworkMessage message : messages) if (message.messageType == type) count++;
            return count;
        }

        @Override
        public synchronized boolean sendToConnectionId(String connectionId, NetworkMessage message) {
            if (!open.contains(connectionId) || closed.contains(connectionId) || message == null) return false;
            sent.computeIfAbsent(connectionId, key -> new ArrayList<>()).add(message);
            return true;
        }

        @Override
        public synchronized boolean disconnectPeerConnectionId(String connectionId) {
            if (!open.remove(connectionId)) return false;
            closed.add(connectionId);
            return true;
        }
    }

    private static final class RecordingEvents
            implements LANLocalRoomAuthorityPeerListener.EventHandler {
        private final Thread owner;
        boolean allCallbacksOnGameThread = true;
        LocalRoomAuthority.Session authenticatedSession;
        final List<LocalRoomAuthority.Result> authorityResults = new ArrayList<>();
        final List<LocalRoomAuthority.Result> disconnections = new ArrayList<>();
        final List<NetworkMessage> hostAuthorityDeliveries = new ArrayList<>();
        String lastRejectedReason;
        boolean transferNativeMoveLease;
        int nativeMoveHandlerCalls;
        LocalRoomAuthority.NativeMutationLease nativeMoveLease;
        LANLocalRoomAuthorityPeerListener.EventHandler.NativeMoveRequestCompletion nativeMoveCompletion;

        RecordingEvents(Thread owner) { this.owner = owner; }

        private void checkThread() {
            allCallbacksOnGameThread &= Thread.currentThread() == owner;
        }

        @Override
        public void onPeerAuthenticated(String connectionId, String transportPlayerId,
                                        LocalRoomAuthority.Session session) {
            checkThread();
            authenticatedSession = session;
        }

        @Override
        public void onAuthorityResult(String connectionId, String transportPlayerId,
                                      LocalRoomAuthority.Session session,
                                      LocalRoomAuthority.Result result) {
            checkThread();
            authorityResults.add(result);
        }

        @Override
        public void onPeerDisconnected(String connectionId, String transportPlayerId,
                                       LocalRoomAuthority.Session session,
                                       LocalRoomAuthority.Result result) {
            checkThread();
            if (result != null) disconnections.add(result);
        }

        @Override
        public boolean onNativeMoveRequest(
                String connectionId, String transportPlayerId,
                LocalRoomAuthority.Session session, NetworkMessage request,
                LocalRoomAuthority.NativeMoveAdmission admission,
                LANLocalRoomAuthorityPeerListener.EventHandler.NativeMoveRequestCompletion completion) {
            checkThread();
            nativeMoveHandlerCalls++;
            nativeMoveLease = admission.getLease();
            nativeMoveCompletion = completion;
            return transferNativeMoveLease;
        }

        @Override
        public void onHostAuthorityDelivery(NetworkMessage message) {
            checkThread();
            hostAuthorityDeliveries.add(message);
        }

        @Override
        public void onPeerRejected(String connectionId, String transportPlayerId, String reason) {
            checkThread();
            lastRejectedReason = reason;
        }
    }

    private static final class FakeNativePort
            implements LocalRoomAuthority.NativeRoomAuthorityPort {
        private final TestDispatcher dispatcher;
        private LocalRoomAuthority.WorldState world = new LocalRoomAuthority.WorldState(
                1234L, 7L, 1, 0, true, null, -1L, false, false);

        FakeNativePort(TestDispatcher dispatcher) { this.dispatcher = dispatcher; }

        @Override public boolean isOnGameThread() { return dispatcher.isOnGameThread(); }
        @Override public LocalRoomAuthority.WorldState currentWorld() { return world; }
        @Override public Long currentLevelSeed() { return 444L; }
        @Override public boolean supportsGameMode(String gameMode) {
            return "COOP_DUNGEON".equals(gameMode);
        }

        @Override
        public boolean claimInitialPublisher(String playerId, long seed, long sequence) {
            if (world.publisherPlayerId != null || world.seed != seed || world.sequence != sequence) return false;
            world = new LocalRoomAuthority.WorldState(seed, sequence, world.depth, world.branch,
                    world.completeSnapshot, playerId, 1L, true, world.transitionPending);
            return true;
        }

        @Override
        public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroStateJson,
                long expectedSeed, long expectedSequence) {
            if (expectedSeed != world.seed || expectedSequence != world.sequence
                    || className == null || heroStateJson == null
                    || !heroStateJson.contains("\"hp\":20")) return null;
            return new LocalRoomAuthority.ValidatedHeroState(className, "ALIVE", 20, 20, 3, 0);
        }

        @Override
        public boolean canStartMatch(String gameMode, long seed, long sequence,
                                     List<LocalRoomAuthority.MemberView> roster) {
            return supportsGameMode(gameMode) && seed == world.seed && sequence == world.sequence
                    && world.completeSnapshot && !world.transitionPending && world.publisherReady
                    && roster != null && roster.size() == 2;
        }

        @Override public NetworkMessage buildCurrentSnapshotMessage() {
            NetworkMessage snapshot = new NetworkMessage(MessageType.SNAPSHOT, "{\\\"nativeSnapshot\\\":true}");
            snapshot.senderId = "SERVER";
            snapshot.sequence = world.sequence;
            return snapshot;
        }

        @Override
        public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long expectedSeed, long expectedSequence, boolean inMatch) {
            if (expectedSeed != world.seed || expectedSequence != world.sequence) return null;
            return new LocalRoomAuthority.PlayerLeaveCommit(world, null, null, null, true);
        }

        @Override
        public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String disconnectedPlayerId, long expectedSeed, long expectedSequence,
                long expectedPublisherTerm, boolean roomOwnerDisconnected,
                boolean lobby, boolean inMatch) {
            return null;
        }
    }
}
