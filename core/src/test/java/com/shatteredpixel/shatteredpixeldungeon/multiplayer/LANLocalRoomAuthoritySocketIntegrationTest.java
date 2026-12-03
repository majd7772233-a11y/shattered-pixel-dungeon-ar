package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import org.junit.Assert;
import org.junit.Test;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

public class LANLocalRoomAuthoritySocketIntegrationTest {

    private static final long WAIT_SECONDS = 8L;
    private static final String HOST_TRANSPORT_ID = "socket-host-transport";

    private static final class RecordingTransportCallback implements TransportCallback {
        final CountDownLatch connected = new CountDownLatch(1);
        final CountDownLatch disconnected = new CountDownLatch(1);
        final BlockingQueue<NetworkMessage> messages = new LinkedBlockingQueue<>();
        final AtomicReference<Throwable> failure = new AtomicReference<>();

        @Override public void onConnected() { connected.countDown(); }
        @Override public void onDisconnected(String reason) { disconnected.countDown(); }
        @Override public void onMessageReceived(NetworkMessage message) { messages.offer(message); }
        @Override public void onError(Throwable throwable) {
            failure.set(throwable);
            disconnected.countDown();
        }
    }

    private static final class GameThread implements AutoCloseable,
            LANLocalRoomAuthorityPeerListener.GameThreadDispatcher {
        private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, "lan-authority-integration-game-thread");
            thread.setDaemon(true);
            return thread;
        });
        private final AtomicReference<Thread> owner = new AtomicReference<>();

        GameThread() throws Exception {
            call(() -> {
                owner.set(Thread.currentThread());
                return null;
            });
        }

        @Override public boolean isOnGameThread() {
            return Thread.currentThread() == owner.get();
        }

        @Override public boolean post(Runnable task) {
            if (task == null || executor.isShutdown()) return false;
            try {
                executor.execute(task);
                return true;
            } catch (RuntimeException rejected) {
                return false;
            }
        }

        <T> T call(Callable<T> task) throws Exception {
            Future<T> future = executor.submit(task);
            return future.get(WAIT_SECONDS, TimeUnit.SECONDS);
        }

        @Override public void close() {
            executor.shutdownNow();
            try {
                executor.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private static final class RecordingEvents implements LANLocalRoomAuthorityPeerListener.EventHandler {
        private final GameThread gameThread;
        final AtomicBoolean callbacksOnGameThread = new AtomicBoolean(true);
        final BlockingQueue<NetworkMessage> hostDeliveries = new LinkedBlockingQueue<>();
        final BlockingQueue<LocalRoomAuthority.Result> authorityResults = new LinkedBlockingQueue<>();
        final BlockingQueue<LocalRoomAuthority.Session> authenticated = new LinkedBlockingQueue<>();
        final BlockingQueue<String> rejected = new LinkedBlockingQueue<>();

        RecordingEvents(GameThread gameThread) { this.gameThread = gameThread; }

        private void checkThread() {
            if (!gameThread.isOnGameThread()) callbacksOnGameThread.set(false);
        }

        @Override public void onPeerAuthenticated(String connectionId, String transportPlayerId,
                                                  LocalRoomAuthority.Session session) {
            checkThread();
            authenticated.offer(session);
        }

        @Override public void onAuthorityResult(String connectionId, String transportPlayerId,
                                                LocalRoomAuthority.Session session,
                                                LocalRoomAuthority.Result result) {
            checkThread();
            authorityResults.offer(result);
        }

        @Override public void onPeerDisconnected(String connectionId, String transportPlayerId,
                                                 LocalRoomAuthority.Session session,
                                                 LocalRoomAuthority.Result result) {
            checkThread();
        }

        @Override public void onPeerRejected(String connectionId, String transportPlayerId, String reason) {
            checkThread();
            rejected.offer(reason);
        }

        @Override public void onHostAuthorityDelivery(NetworkMessage message) {
            checkThread();
            hostDeliveries.offer(message);
        }
    }

    private static final class NativePort implements LocalRoomAuthority.NativeRoomAuthorityPort {
        private final GameThread gameThread;
        private volatile LocalRoomAuthority.WorldState world =
                new LocalRoomAuthority.WorldState(1234L, 7L, 1, 0, true, null, -1L, false, false);

        NativePort(GameThread gameThread) { this.gameThread = gameThread; }

        @Override public boolean isOnGameThread() { return gameThread.isOnGameThread(); }
        @Override public LocalRoomAuthority.WorldState currentWorld() { return world; }
        @Override public boolean supportsGameMode(String gameMode) {
            return "COOP_DUNGEON".equals(gameMode);
        }

        @Override public boolean claimInitialPublisher(String playerId, long seed, long sequence) {
            if (!isOnGameThread() || world.publisherPlayerId != null
                    || world.seed != seed || world.sequence != sequence) return false;
            world = new LocalRoomAuthority.WorldState(seed, sequence, world.depth, world.branch,
                    world.completeSnapshot, playerId, 1L, true, world.transitionPending);
            return true;
        }

        @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroStateJson,
                long expectedSeed, long expectedSequence) {
            return null;
        }

        @Override public boolean canStartMatch(String gameMode, long seed, long sequence,
                                               List<LocalRoomAuthority.MemberView> roster) {
            return false;
        }

        @Override public NetworkMessage buildCurrentSnapshotMessage() { return null; }

        @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long expectedSeed, long expectedSequence, boolean inMatch) {
            if (!isOnGameThread() || inMatch || playerId == null
                    || expectedSeed != world.seed || expectedSequence != world.sequence) return null;
            return new LocalRoomAuthority.PlayerLeaveCommit(world, null, null, null, true);
        }

        @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String disconnectedPlayerId, long expectedSeed, long expectedSequence,
                long expectedPublisherTerm, boolean roomOwnerDisconnected, boolean lobby, boolean inMatch) {
            return null;
        }
    }

    private static final class Guest {
        final String transportId;
        final LANTransport transport = new LANTransport();
        final RecordingTransportCallback callback = new RecordingTransportCallback();
        final LocalRoomPeerClientSession auth;

        Guest(String transportId, String ticket) {
            this.transportId = transportId;
            this.auth = new LocalRoomPeerClientSession(HOST_TRANSPORT_ID, transportId, ticket);
        }

        void connect(int port) throws Exception {
            transport.setLocalPlayerId(transportId);
            transport.connect("127.0.0.1:" + port, callback);
            Assert.assertTrue("guest TCP connection timed out",
                    callback.connected.await(WAIT_SECONDS, TimeUnit.SECONDS));
            Assert.assertNull("guest TCP handshake failed", callback.failure.get());
        }

        void completeAuthentication() throws Exception {
            boolean accepted = false;
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (!accepted && System.nanoTime() < deadline) {
                NetworkMessage message = callback.messages.poll(1, TimeUnit.SECONDS);
                if (message == null) continue;
                if (message.messageType == MessageType.SESSION) {
                    Assert.assertEquals("unexpected host transport identity",
                            HOST_TRANSPORT_ID, message.senderId);
                } else if (message.messageType == MessageType.ROOM_AUTH_CHALLENGE) {
                    NetworkMessage proof = auth.respondToChallenge(message);
                    Assert.assertNotNull("valid host challenge must produce a proof", proof);
                    transport.send(proof);
                } else if (message.messageType == MessageType.ROOM_AUTH_ACCEPTED) {
                    Assert.assertTrue("guest must verify host acceptance HMAC",
                            auth.acceptAcceptance(message));
                    accepted = true;
                } else if (message.messageType == MessageType.ERROR) {
                    Assert.fail("host rejected guest handshake: " + message.payloadJson);
                }
            }
            Assert.assertTrue("guest did not complete challenge/proof/acceptance", accepted);
        }

        void sendJoin(String requestId) throws Exception {
            NetworkMessage join = new NetworkMessage(MessageType.JOIN_ROOM, "{}");
            join.requestId = requestId;
            transport.send(auth.wrapCommand(join));
        }

        NetworkMessage awaitSignedDelivery(MessageType expected, String requestId) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (System.nanoTime() < deadline) {
                NetworkMessage frame = callback.messages.poll(1, TimeUnit.SECONDS);
                if (frame == null) continue;
                if (frame.messageType != MessageType.ROOM_AUTHENTICATED_DELIVERY) {
                    Assert.fail("unexpected unsigned/non-authority frame after authentication: "
                            + frame.messageType);
                }
                NetworkMessage inner = auth.unwrapDelivery(frame);
                Assert.assertNotNull("delivery MAC/recipient validation failed", inner);
                if (inner.messageType == expected
                        && (requestId == null || requestId.equals(inner.requestId))) return inner;
            }
            return null;
        }

        int awaitRosterSize(int expectedMembers) throws Exception {
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(WAIT_SECONDS);
            while (System.nanoTime() < deadline) {
                NetworkMessage frame = callback.messages.poll(1, TimeUnit.SECONDS);
                if (frame == null) continue;
                if (frame.messageType != MessageType.ROOM_AUTHENTICATED_DELIVERY) {
                    Assert.fail("unexpected frame while awaiting authoritative roster");
                }
                NetworkMessage inner = auth.unwrapDelivery(frame);
                Assert.assertNotNull("signed room delivery failed validation", inner);
                if (inner.messageType == MessageType.ROOM_STATE
                        && new JsonReader().parse(inner.payloadJson).getInt("memberCount") == expectedMembers) {
                    return expectedMembers;
                }
            }
            return -1;
        }
    }

    @Test
    public void realTcpPeersAuthenticateJoinAndReceiveOnlyTheirRoomDeliveries() throws Exception {
        LANTransport host = new LANTransport();
        GameThread gameThread = new GameThread();
        RecordingEvents events = new RecordingEvents(gameThread);
        NativePort nativePort = new NativePort(gameThread);
        LocalRoomAuthority authority = new LocalRoomAuthority(
                "socket-host-player", "socket-host-connection", nativePort);
        LANLocalRoomAuthorityPeerListener adapter = new LANLocalRoomAuthorityPeerListener(
                authority, new LANLocalRoomAuthorityPeerListener.ConnectionControl() {
                    @Override public boolean sendToConnectionId(String connectionId, NetworkMessage message) {
                        return host.sendToConnectionId(connectionId, message);
                    }
                    @Override public boolean disconnectPeerConnectionId(String connectionId) {
                        return host.disconnectPeerConnectionId(connectionId);
                    }
                }, HOST_TRANSPORT_ID, gameThread, events);
        Guest first = null;
        Guest second = null;
        try {
            host.setPeerListener(adapter);
            LocalRoomAuthority.Result create = gameThread.call(() -> {
                NetworkMessage command = new NetworkMessage(MessageType.CREATE_ROOM,
                        "{\"gameMode\":\"COOP_DUNGEON\"}");
                command.requestId = "socket-host-create";
                LocalRoomAuthority.Result result = authority.handle(authority.getHostSession(), command);
                Assert.assertTrue(result.getErrorCode(), result.isAccepted());
                for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
                    adapter.routeAuthorityDelivery(delivery);
                }
                return result;
            });
            Assert.assertTrue(create.isAccepted());
            String firstTicket = gameThread.call(() -> authority.createInvitation(authority.getHostSession()));
            String secondTicket = gameThread.call(() -> authority.createInvitation(authority.getHostSession()));

            host.startServer(0, "socket-host", HOST_TRANSPORT_ID, null);
            Assert.assertTrue(host.isHosting());
            Assert.assertTrue(host.getLocalPort() > 0);

            first = new Guest("socket-guest-one", firstTicket);
            first.connect(host.getLocalPort());
            first.completeAuthentication();
            Assert.assertNotNull("server must bind an authenticated authority session",
                    events.authenticated.poll(WAIT_SECONDS, TimeUnit.SECONDS));

            second = new Guest("socket-guest-two", secondTicket);
            second.connect(host.getLocalPort());
            second.completeAuthentication();
            Assert.assertNotNull("second guest must authenticate independently",
                    events.authenticated.poll(WAIT_SECONDS, TimeUnit.SECONDS));

            first.sendJoin("socket-join-one");
            NetworkMessage firstAck = first.awaitSignedDelivery(MessageType.ACK, "socket-join-one");
            Assert.assertNotNull("joined guest must receive its correlated ACK through TCP", firstAck);
            Assert.assertEquals("JOIN_ROOM", new JsonReader().parse(firstAck.payloadJson).getString("operation"));
            Assert.assertEquals(2, first.awaitRosterSize(2));
            Assert.assertNull("authenticated but non-member guest must not receive another member's roster",
                    second.callback.messages.poll(250, TimeUnit.MILLISECONDS));

            second.sendJoin("socket-join-two");
            Assert.assertEquals(3, first.awaitRosterSize(3));
            NetworkMessage secondAck = second.awaitSignedDelivery(MessageType.ACK, "socket-join-two");
            Assert.assertNotNull("second guest must receive only its own correlated ACK", secondAck);
            Assert.assertEquals(3, second.awaitRosterSize(3));

            LocalRoomAuthority.Result firstJoin = events.authorityResults.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            LocalRoomAuthority.Result secondJoin = events.authorityResults.poll(WAIT_SECONDS, TimeUnit.SECONDS);
            Assert.assertNotNull(firstJoin);
            Assert.assertNotNull(secondJoin);
            Assert.assertTrue(firstJoin.isAccepted());
            Assert.assertTrue(secondJoin.isAccepted());
            Assert.assertTrue("authority calls and output callbacks must stay on the game thread",
                    events.callbacksOnGameThread.get());
            Assert.assertTrue("the TCP host must remain available after both guests join", host.isHosting());
            Assert.assertTrue(first.transport.isConnected());
            Assert.assertTrue(second.transport.isConnected());

            NetworkMessage unsignedReady = new NetworkMessage(MessageType.READY, "{\"ready\":true}");
            unsignedReady.senderId = first.transportId;
            first.transport.send(unsignedReady);
            Assert.assertTrue("unauthenticated room frame must close only its source socket",
                    first.callback.disconnected.await(WAIT_SECONDS, TimeUnit.SECONDS));
            Assert.assertEquals("LOCAL_ROOM_UNSIGNED_GAMEPLAY_FRAME_REJECTED",
                    events.rejected.poll(WAIT_SECONDS, TimeUnit.SECONDS));
            Assert.assertTrue("one invalid peer must not stop the LAN host", host.isHosting());
            Assert.assertTrue("the other authenticated guest must remain connected",
                    second.transport.isConnected());
            Assert.assertTrue("the other peer must remain registered",
                    host.getConnectedPlayerIds().contains(second.transportId));
            Assert.assertFalse("the rejected peer must be removed",
                    host.getConnectedPlayerIds().contains(first.transportId));
        } finally {
            if (first != null) first.transport.disconnect();
            if (second != null) second.transport.disconnect();
            gameThread.call(() -> {
                adapter.close();
                return null;
            });
            host.disconnect();
            gameThread.close();
        }
    }

    @Test
    public void realUdpAnnouncementIsDecodedByTheLiveDiscoveryReceiver() throws Exception {
        InetAddress loopback = InetAddress.getByName("127.0.0.1");
        try (DatagramSocket receiver = new DatagramSocket(new InetSocketAddress(loopback, 0))) {
            CountDownLatch discovered = new CountDownLatch(1);
            AtomicReference<String> discoveredName = new AtomicReference<>();
            AtomicReference<String> discoveredIp = new AtomicReference<>();
            AtomicReference<Integer> discoveredPort = new AtomicReference<>();
            LanHostDiscovery search = LanHostDiscovery.startWithSocket(receiver,
                    new LANTransport.LANDiscoveryCallback() {
                        @Override public void onHostDiscovered(String hostName, String hostIp, int tcpPort) {
                            discoveredName.set(hostName);
                            discoveredIp.set(hostIp);
                            discoveredPort.set(tcpPort);
                            discovered.countDown();
                        }
                    }, 2500L);

            LanNetworkInterfaces.BroadcastAddress syntheticInterface =
                    LanNetworkInterfaces.BroadcastAddress.create("test-wifi",
                            InetAddress.getByName("192.0.2.10"),
                            InetAddress.getByName("192.0.2.255"));
            Assert.assertNotNull(syntheticInterface);
            LanHostAnnouncer announcer = new LanHostAnnouncer("integration-host", "integration-host-id", 8990,
                    () -> Collections.singletonList(syntheticInterface),
                    (payload, ignored) -> {
                        try (DatagramSocket sender = new DatagramSocket()) {
                            sender.setBroadcast(true);
                            sender.send(new DatagramPacket(payload, payload.length,
                                    loopback, receiver.getLocalPort()));
                        }
                    }, 40L);
            try {
                announcer.start();
                Assert.assertTrue("live UDP discovery did not receive an announcement",
                        discovered.await(WAIT_SECONDS, TimeUnit.SECONDS));
                Assert.assertEquals("integration-host", discoveredName.get());
                Assert.assertEquals("127.0.0.1", discoveredIp.get());
                Assert.assertEquals(Integer.valueOf(8990), discoveredPort.get());
            } finally {
                announcer.close();
                search.cancel();
            }
        }
    }
}
