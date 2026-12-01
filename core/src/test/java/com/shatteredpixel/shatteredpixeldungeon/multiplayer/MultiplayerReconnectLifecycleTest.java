package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MultiplayerReconnectLifecycleTest {

    private MultiplayerManager manager;

    @Before
    public void setUp() {
        manager = MultiplayerManager.getInstance();
        manager.endSession();
        manager.onNetworkAvailabilityChanged(true);
        manager.onAppForegrounded();
    }

    @After
    public void tearDown() {
        manager.endSession();
        manager.onNetworkAvailabilityChanged(true);
        manager.onAppForegrounded();
        manager.setInternetTransportFactoryForTests(null);
        BluetoothTransport.setNativeProvider(null);
    }

    @Test
    public void localAuthoritySeedGateRequiresConnectedHostAndRejectsGuest() throws Exception {
        final TransportCallback[] providerCallback = new TransportCallback[1];
        final boolean[] connected = new boolean[] {false};
        BluetoothTransport.setNativeProvider(new BluetoothTransport.NativeBluetoothProvider() {
            @Override public void startServer(java.util.UUID serviceUuid, TransportCallback callback) {
                providerCallback[0] = callback;
            }
            @Override public void connectDevice(String address, java.util.UUID serviceUuid, TransportCallback callback) {
                providerCallback[0] = callback;
            }
            @Override public void sendData(byte[] data) { }
            @Override public void disconnect() { connected[0] = false; }
            @Override public boolean isConnected() { return connected[0]; }
        });
        try {
            BluetoothTransport hostTransport = new BluetoothTransport();
            manager.startSession(BluetoothTransport.SERVER_ENDPOINT, "seed-gate-host", hostTransport, true);
            Assert.assertFalse("A pending socket must not select the run seed",
                    manager.canPrepareLocalAuthorityHostSeed());
            connected[0] = true;
            providerCallback[0].onConnected();
            Assert.assertEquals(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, manager.getSessionState());
            Assert.assertTrue("A connected local Host may prepare its native seed before room creation",
                    manager.canPrepareLocalAuthorityHostSeed());

            manager.endSession();
            connected[0] = false;
            BluetoothTransport guestTransport = new BluetoothTransport();
            manager.startSession("AA:BB:CC:DD:EE:FF", "seed-gate-guest", guestTransport, false);
            connected[0] = true;
            providerCallback[0].onConnected();
            Assert.assertEquals(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, manager.getSessionState());
            Assert.assertFalse("A connected Guest must not choose the room run seed",
                    manager.canPrepareLocalAuthorityHostSeed());
        } finally {
            manager.endSession();
            BluetoothTransport.setNativeProvider(null);
        }
    }
    @Test
    public void bluetoothSocketIsTransportConnectedButNotRoomJoined() throws Exception {
        final TransportCallback[] providerCallback = new TransportCallback[1];
        final boolean[] connected = new boolean[] {false};
        BluetoothTransport.setNativeProvider(new BluetoothTransport.NativeBluetoothProvider() {
            @Override public void startServer(java.util.UUID serviceUuid, TransportCallback callback) {
                providerCallback[0] = callback;
            }
            @Override public void connectDevice(String address, java.util.UUID serviceUuid, TransportCallback callback) {
                providerCallback[0] = callback;
            }
            @Override public void sendData(byte[] data) { }
            @Override public void disconnect() { connected[0] = false; }
            @Override public boolean isConnected() { return connected[0]; }
        });
        try {
            BluetoothTransport transport = new BluetoothTransport();
            manager.startSession(BluetoothTransport.SERVER_ENDPOINT, "bluetooth-host", transport, true);
            Assert.assertEquals(MultiplayerManager.SessionState.CONNECTING, manager.getSessionState());
            Assert.assertFalse(transport.isConnected());

            connected[0] = true;
            providerCallback[0].onConnected();
            long deadline = System.currentTimeMillis() + 2000L;
            while (manager.getSessionState() == MultiplayerManager.SessionState.CONNECTING
                    && System.currentTimeMillis() < deadline) {
                Thread.sleep(5L);
            }

            Assert.assertEquals(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, manager.getSessionState());
            Assert.assertNotEquals("A raw RFCOMM socket is not a joined game room",
                    MultiplayerManager.SessionState.ROOM_JOINED, manager.getSessionState());
        } finally {
            manager.endSession();
            BluetoothTransport.setNativeProvider(null);
        }
    }
    @Test
    public void endSessionSendsVoluntaryLeaveForConfirmedRoomMembershipBeforeDisconnect() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/leave-confirmed/websocket",
                "leaving-player", transport, false);
        transport.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"leaving-player\",\"sessionToken\":\"leaving-session-token-0001\","
                        + "\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,"
                        + "\"roomMembership\":true,\"roomOwnerId\":\"leaving-player\"}"));

        Assert.assertTrue(manager.isRoomMember());
        manager.endSession();

        Assert.assertEquals(Arrays.asList("LEAVE", "DISCONNECT"), transport.events);
        Assert.assertEquals(MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
        Assert.assertFalse(manager.isRoomMember());
    }

    @Test
    public void endSessionSendsLeaveAfterPendingJoinBeforeDisconnect() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/leave-pending-join/websocket",
                "joining-player", transport, false);
        transport.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"joining-player\",\"sessionToken\":\"joining-session-token-0001\","
                        + "\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,"
                        + "\"roomMembership\":false}"));

        Assert.assertEquals("Session authentication should have queued the room join",
                MessageType.JOIN_ROOM, transport.sent.get(0).messageType);
        Assert.assertEquals(1, transport.sent.size());
        manager.endSession();

        Assert.assertEquals(Arrays.asList("JOIN_ROOM", "LEAVE", "DISCONNECT"), transport.events);
        Assert.assertEquals(MessageType.LEAVE, transport.sent.get(1).messageType);
        Assert.assertEquals(MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
    }

    @Test
    public void staleRoomStateCannotRestoreMembershipAfterEndSession() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/stale-room-state/websocket", "room-owner", transport, false);
        transport.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"room-owner\",\"sessionToken\":\"stale-room-session-token-0001\","
                        + "\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,"
                        + "\"roomMembership\":true,\"roomOwnerId\":\"room-owner\"}"));
        Assert.assertTrue(manager.isRoomMember());

        TransportCallback staleCallback = transport.callback;
        manager.endSession();
        staleCallback.onMessageReceived(roomStateForMode("COOP_DUNGEON"));

        Assert.assertEquals(MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
        Assert.assertFalse("A callback from the previous generation must not restore room membership", manager.isRoomMember());
        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertEquals("Ending a session clears the prior lobby roster", 0, manager.getRoomMembers().length);
    }

    @Test
    public void endSessionClearsAnInFlightInitialHandshake() {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/end-initial/websocket", "end-initial-player", initial, false);
        Assert.assertTrue(manager.isInitialSessionHandshakePendingForTests());

        manager.endSession();

        Assert.assertFalse("Ending a session must clear its initial handshake state",
                manager.isInitialSessionHandshakePendingForTests());
        Assert.assertTrue("No voluntary LEAVE can be sent before room authentication", initial.sent.isEmpty());
        manager.onAppBackgrounded();
        manager.onAppForegrounded();
        Assert.assertEquals(MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
        Assert.assertNull(manager.getSessionToken());
    }

    @Test
    public void networkLossPreservesInternetSessionAndDoesNotConsumeRetryBudget() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        RecordingInternetTransport reconnect = new RecordingInternetTransport();
        manager.setSessionTimingForTests(5000L, 5000L, 5000L, 3);
        manager.setInternetTransportFactoryForTests(() -> reconnect);
        manager.startSession("https://example.invalid/room/offline-room/websocket", "offline-player", initial, false);
        initial.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"offline-player\",\"sessionToken\":\"offline-session-token-0001\","
                        + "\"sequence\":1,\"seed\":12345}"));

        manager.onNetworkAvailabilityChanged(false);

        Assert.assertFalse(manager.isNetworkAvailableForTests());
        Assert.assertTrue("Temporary network loss must not end the authenticated session", manager.isMultiplayerActive());
        Assert.assertEquals("offline-session-token-0001", manager.getSessionToken());
        Assert.assertEquals(MultiplayerManager.SessionState.RECONNECTING, manager.getSessionState());
        Assert.assertFalse(initial.isConnected());
        Thread.sleep(50L);
        Assert.assertEquals("Offline time must not consume reconnect attempts", 0,
                manager.getReconnectAttemptCountForTests());
        Assert.assertFalse("Reconnect must wait for a network-available event", reconnect.isConnected());

        manager.onNetworkAvailabilityChanged(true);

        Assert.assertTrue(manager.isNetworkAvailableForTests());
        Assert.assertEquals("Network recovery should schedule one fresh attempt", 1,
                manager.getReconnectAttemptCountForTests());
        Assert.assertFalse("Reconnect delay should remain cancellable before the attempt starts", reconnect.isConnected());
    }

    @Test
    public void backgroundedInternetSessionPausesRetriesUntilForegrounded() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        RecordingInternetTransport reconnect = new RecordingInternetTransport();
        manager.setSessionTimingForTests(5000L, 5000L, 5000L, 3);
        manager.setInternetTransportFactoryForTests(() -> reconnect);
        manager.startSession("https://example.invalid/room/background-room/websocket", "background-player", initial, false);
        initial.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"background-player\",\"sessionToken\":\"background-session-token-0001\","
                        + "\"sequence\":1,\"seed\":12345}"));

        manager.onAppBackgrounded();
        initial.simulateDisconnect();

        Assert.assertFalse(manager.isAppInForegroundForTests());
        Assert.assertTrue("Background disconnect must preserve the session", manager.isMultiplayerActive());
        Assert.assertEquals("background-session-token-0001", manager.getSessionToken());
        Thread.sleep(50L);
        Assert.assertEquals("Background time must not consume reconnect attempts", 0,
                manager.getReconnectAttemptCountForTests());
        Assert.assertFalse(reconnect.isConnected());

        manager.onAppForegrounded();

        Assert.assertTrue(manager.isAppInForegroundForTests());
        Assert.assertEquals("Foreground recovery should schedule one fresh attempt", 1,
                manager.getReconnectAttemptCountForTests());
    }

    @Test
    public void backgroundedInitialHandshakeTimeoutPausesUntilForegrounded() throws Exception {
        manager.setSessionTimingForTests(100L, 5000L, 5000L, 3);
        RecordingInternetTransport initial = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/background-initial/websocket", "background-initial-player",
                initial, false);
        Assert.assertTrue(manager.isInitialSessionHandshakePendingForTests());
        Assert.assertEquals(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, manager.getSessionState());

        manager.onAppBackgrounded();
        Thread.sleep(200L);

        Assert.assertFalse(manager.isAppInForegroundForTests());
        Assert.assertTrue("Background must pause, not fail, an in-flight initial SESSION handshake",
                manager.isInitialSessionHandshakePendingForTests());
        Assert.assertEquals(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, manager.getSessionState());

        manager.onAppForegrounded();
        Assert.assertTrue(manager.isAppInForegroundForTests());
        Assert.assertTrue(manager.isInitialSessionHandshakePendingForTests());
        initial.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"background-initial-player\",\"sessionToken\":\"background-initial-token-0001\","
                        + "\"sequence\":1,\"seed\":12345}"));

        Assert.assertFalse(manager.isInitialSessionHandshakePendingForTests());
        Assert.assertEquals("background-initial-token-0001", manager.getSessionToken());
        Assert.assertTrue(manager.isMultiplayerActive());
    }

    @Test
    public void cannotStartInternetSessionWhileNetworkIsKnownOffline() {
        manager.onNetworkAvailabilityChanged(false);
        RecordingInternetTransport initial = new RecordingInternetTransport();
        try {
            manager.startSession("https://example.invalid/room/offline-start/websocket", "offline-start-player",
                    initial, false);
            Assert.fail("Internet session must not start while network is unavailable");
        } catch (IllegalStateException expected) {
            Assert.assertEquals("NETWORK_UNAVAILABLE", expected.getMessage());
        }
        Assert.assertNull(initial.callback);
        Assert.assertEquals(MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
    }

    @Test
    public void resumedMemberAppliesTransferredOwnerAndFreshRosterAfterNetworkHandoff() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        RecordingInternetTransport reconnect = new RecordingInternetTransport();
        manager.setSessionTimingForTests(5000L, 5000L, 20L, 3);
        manager.setInternetTransportFactoryForTests(() -> reconnect);

        manager.startSession("https://example.invalid/room/handoff-room/websocket",
                "returning-owner", initial, false);
        initial.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"returning-owner\",\"sessionToken\":\"initial-owner-session-token-0001\","
                        + "\"sequence\":12,\"seed\":12345,\"roomLifecycleVersion\":1,"
                        + "\"roomMembership\":true,\"roomOwnerId\":\"returning-owner\"}"));

        String beforeDisconnect = "{\"lifecycleVersion\":1,\"roomStatus\":\"LOBBY\","
                + "\"gameStatus\":\"LOBBY\",\"ownerId\":\"returning-owner\","
                + "\"memberCount\":2,\"maxPlayers\":4,\"allReady\":true,"
                + "\"worldSnapshotReady\":true,\"seed\":12345,\"sequence\":12,"
                + "\"members\":["
                + "{\"playerId\":\"returning-owner\",\"className\":\"HUNTRESS\","
                + "\"state\":\"ALIVE\",\"ready\":true,\"connected\":true},"
                + "{\"playerId\":\"successor-player\",\"className\":\"WARRIOR\","
                + "\"state\":\"ALIVE\",\"ready\":true,\"connected\":true}]}";
        manager.applyRoomState(roomState(beforeDisconnect));
        manager.markWorldSynchronized();
        Assert.assertTrue(manager.isLocalRoomOwner());
        Assert.assertTrue(manager.isLocalRoomReady());
        Assert.assertTrue(manager.isRoomSnapshotReady());

        initial.simulateDisconnect();
        awaitConnected(reconnect);
        Assert.assertEquals(MultiplayerManager.SessionState.RECONNECTING, manager.getSessionState());
        Assert.assertEquals("initial-owner-session-token-0001", reconnect.presentedToken);
        awaitOnlyReconnectRequest(reconnect);

        reconnect.callback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"returning-owner\",\"sessionToken\":\"rotated-owner-session-token-0002\","
                        + "\"sequence\":12,\"seed\":12345,\"roomLifecycleVersion\":1,"
                        + "\"roomMembership\":true,\"roomOwnerId\":\"successor-player\",\"resumed\":true}"));

        Assert.assertEquals("returning-owner", manager.getLocalPlayerId());
        Assert.assertEquals("rotated-owner-session-token-0002", manager.getSessionToken());
        Assert.assertTrue(manager.isRoomMember());
        Assert.assertEquals("successor-player", manager.getRoomOwnerId());
        Assert.assertFalse(manager.isLocalRoomOwner());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        String resumedRoster = "{\"lifecycleVersion\":1,\"reason\":\"SESSION_RESUMED\","
                + "\"roomStatus\":\"LOBBY\",\"gameStatus\":\"LOBBY\","
                + "\"ownerId\":\"successor-player\",\"memberCount\":3,\"maxPlayers\":4,"
                + "\"allReady\":false,\"worldSnapshotReady\":true,\"seed\":12345,\"sequence\":12,"
                + "\"members\":["
                + "{\"playerId\":\"successor-player\",\"className\":\"WARRIOR\","
                + "\"state\":\"ALIVE\",\"ready\":false,\"connected\":true},"
                + "{\"playerId\":\"returning-owner\",\"className\":\"HUNTRESS\","
                + "\"state\":\"ALIVE\",\"ready\":false,\"connected\":true},"
                + "{\"playerId\":\"offline-member\",\"className\":\"MAGE\","
                + "\"state\":\"ALIVE\",\"ready\":false,\"connected\":false}]}";
        manager.applyRoomState(roomState(resumedRoster));

        Assert.assertNull(manager.getRoomLifecycleError());
        Assert.assertEquals(MultiplayerManager.SessionState.WORLD_SYNCED, manager.getSessionState());
        Assert.assertEquals("successor-player", manager.getRoomOwnerId());
        Assert.assertEquals(3, manager.getRoomMemberCount());
        Assert.assertFalse(manager.isLocalRoomReady());
        Assert.assertTrue(manager.isRoomSnapshotReady());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        RoomMemberInfo[] restoredMembers = manager.getRoomMembers();
        Assert.assertEquals(3, restoredMembers.length);
        Assert.assertEquals("successor-player", restoredMembers[0].getPlayerId());
        Assert.assertTrue(restoredMembers[0].isConnected());
        Assert.assertFalse(restoredMembers[0].isReady());
        Assert.assertEquals("returning-owner", restoredMembers[1].getPlayerId());
        Assert.assertTrue(restoredMembers[1].isConnected());
        Assert.assertFalse(restoredMembers[1].isReady());
        Assert.assertEquals("offline-member", restoredMembers[2].getPlayerId());
        Assert.assertFalse(restoredMembers[2].isConnected());
        Assert.assertFalse(restoredMembers[2].isReady());
        Assert.assertFalse(manager.isLocalRoomOwner());
        Assert.assertFalse(manager.areAllRoomMembersReady());
    }

    @Test
    public void internetDisconnectAndErrorStartAuthenticatedReconnectWithoutRetryLoops() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        RecordingInternetTransport firstReconnect = new RecordingInternetTransport();
        RecordingInternetTransport secondReconnect = new RecordingInternetTransport();
        List<RecordingInternetTransport> replacements =
                new ArrayList<>(Arrays.asList(firstReconnect, secondReconnect));
        final int[] factoryCalls = {0};
        manager.setSessionTimingForTests(5000L, 5000L, 20L, 3);
        manager.setInternetTransportFactoryForTests(() -> {
            factoryCalls[0]++;
            return replacements.remove(0);
        });

        manager.startSession("https://example.invalid/room/reconnect-room/websocket",
                "stable-player-id", initial);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"stable-player-id\",\"sessionToken\":\"initial-session-token-0001\",\"sequence\":7}"));
        manager.updateLastSequence(9L);

        initial.simulateDisconnect();
        awaitConnected(firstReconnect);

        // Late callbacks from the retired transport generation must be ignored.
        initial.simulateError(new IllegalStateException("stale predecessor transport error"));

        Assert.assertEquals(1, factoryCalls[0]);
        Assert.assertFalse("An in-flight reconnect handshake must suppress duplicate attempts",
                manager.reconnectInternetSession());
        Assert.assertEquals("initial-session-token-0001", firstReconnect.presentedToken);
        Assert.assertTrue(firstReconnect.endpoint.contains("playerId=stable-player-id"));
        Assert.assertFalse(firstReconnect.endpoint.contains("initial-session-token-0001"));
        NetworkMessage firstRequest = awaitOnlyReconnectRequest(firstReconnect);
        Assert.assertEquals("{\"lastSequence\":9}", firstRequest.payloadJson);
        Assert.assertFalse("The old socket must be disconnected after replacement is installed",
                initial.connected);

        // A failed replacement upgrade ends this attempt but does not recurse immediately.
        firstReconnect.simulateError(new IllegalStateException("temporary upgrade failure"));
        Assert.assertEquals(1, factoryCalls[0]);

        // A later transport error can start another attempt using the still-current credential.
        firstReconnect.simulateError(new IllegalStateException("network available again"));
        awaitConnected(secondReconnect);
        Assert.assertEquals(2, factoryCalls[0]);
        Assert.assertEquals("initial-session-token-0001", secondReconnect.presentedToken);
        Assert.assertEquals("{\"lastSequence\":9}", awaitOnlyReconnectRequest(secondReconnect).payloadJson);

        NetworkMessage resumed = new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"stable-player-id\",\"sessionToken\":\"rotated-session-token-0002\",\"sequence\":40}");
        manager.onMessageReceived(resumed);

        Assert.assertEquals("A resumed SESSION cannot skip unapplied events", 9L, manager.getLastSequence());
        Assert.assertEquals("rotated-session-token-0002", manager.getSessionToken());
        Assert.assertEquals(2, factoryCalls[0]);
    }

    @Test
    public void rejectedCredentialAndReplacedSocketClearTheStaleSession() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        RecordingInternetTransport reconnect = new RecordingInternetTransport();
        manager.setSessionTimingForTests(5000L, 5000L, 20L, 3);
        manager.setInternetTransportFactoryForTests(() -> reconnect);
        manager.startSession("https://example.invalid/room/reconnect-room/websocket",
                "stable-player-id", initial);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"stable-player-id\",\"sessionToken\":\"initial-session-token-0001\",\"sequence\":3}"));
        initial.simulateDisconnect();
        awaitConnected(reconnect);
        reconnect.simulateError(new IllegalStateException(
                "WebSocket Handshake Failed (Requires HTTP 101): HTTP/1.1 401 Unauthorized"));

        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertNull(manager.getSessionToken());

        RecordingInternetTransport secondInitial = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/reconnect-room/websocket",
                "stable-player-id", secondInitial);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"stable-player-id\",\"sessionToken\":\"initial-session-token-0002\",\"sequence\":3}"));
        manager.onMessageReceived(new NetworkMessage(MessageType.ERROR,
                "{\"error\":\"SESSION_REPLACED\"}"));

        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertNull(manager.getSessionToken());
    }

    @Test
    public void concurrentResumeConflictClearsTheNowSupersededCredential() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        RecordingInternetTransport reconnect = new RecordingInternetTransport();
        manager.setSessionTimingForTests(5000L, 5000L, 20L, 3);
        manager.setInternetTransportFactoryForTests(() -> reconnect);
        manager.startSession("https://example.invalid/room/reconnect-room/websocket",
                "stable-player-id", initial);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"stable-player-id\",\"sessionToken\":\"initial-session-token-0003\",\"sequence\":5}"));

        initial.simulateDisconnect();
        awaitConnected(reconnect);
        reconnect.simulateError(new IllegalStateException(
                "WebSocket Handshake Failed (Requires HTTP 101): HTTP/1.1 409 Conflict"));

        Assert.assertFalse("A concurrent reconnect winner invalidates the previous bearer token",
                manager.isMultiplayerActive());
        Assert.assertNull(manager.getSessionToken());
    }

    @Test
    public void internetSessionNegotiatesLifecycleAndChoosesCreateOrJoinExplicitly() throws Exception {
        String endpoint = "https://example.invalid/room/lifecycle-room/websocket";
        RecordingInternetTransport host = new RecordingInternetTransport();
        manager.startSession(endpoint, "host-player", host, true);
        Assert.assertTrue(host.endpoint.contains("lifecycle=1"));
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"host-player\",\"sessionToken\":\"lifecycle-session-token-0001\",\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));
        Assert.assertEquals(MultiplayerManager.SessionState.SESSION_BOUND, manager.getSessionState());
        Assert.assertEquals(1, host.sent.size());
        Assert.assertEquals(MessageType.CREATE_ROOM, host.sent.get(0).messageType);
        Assert.assertFalse("A pending create blocks a repeated create", manager.createRoom());
        Assert.assertFalse("A pending create blocks a conflicting join", manager.joinRoom());
        Assert.assertEquals("No duplicate room entry is sent", 1, host.sent.size());
        Assert.assertTrue(host.sent.get(0).payloadJson.contains("COOP_DUNGEON"));

        manager.endSession();
        RecordingInternetTransport guest = new RecordingInternetTransport();
        manager.startSession(endpoint, "guest-player", guest, false);
        Assert.assertTrue(guest.endpoint.contains("lifecycle=1"));
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"guest-player\",\"sessionToken\":\"lifecycle-session-token-0002\",\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));
        Assert.assertEquals(1, guest.sent.size());
        Assert.assertEquals(MessageType.JOIN_ROOM, guest.sent.get(0).messageType);
        Assert.assertFalse("A pending join blocks a repeated join", manager.joinRoom());
        Assert.assertFalse("A pending join blocks a conflicting create", manager.createRoom());
        Assert.assertEquals("No duplicate room entry is sent", 1, guest.sent.size());
    }

    @Test
    public void createAndJoinRoomOperationsCompleteOnCorrelatedAckAndAuthoritativeRoomState() throws Exception {
        com.badlogic.gdx.Application previousApplication = Gdx.app;
        Gdx.app = createSynchronousRenderQueue();
        try {            RecordingInternetTransport host = new RecordingInternetTransport();            manager.startSession("https://example.invalid/room/create-room/websocket",                    "room-owner", host, true);            manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,                    "{\"playerId\":\"room-owner\",\"sessionToken\":\"create-room-session-token-0001\","                            + "\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));            Assert.assertEquals(1, host.sent.size());            NetworkMessage create = host.sent.get(0);            Assert.assertEquals(MessageType.CREATE_ROOM, create.messageType);            Assert.assertNotNull("CREATE_ROOM must carry a correlation ID", create.requestId);            Assert.assertTrue(manager.hasPendingRoomOperations());            NetworkMessage createAck = new NetworkMessage(MessageType.ACK,                    "{\"accepted\":true,\"operation\":\"CREATE_ROOM\"}");            createAck.requestId = create.requestId;            manager.onMessageReceived(createAck);            Assert.assertTrue("ACK is provisional until authoritative ROOM_STATE", manager.hasPendingRoomOperations());            Assert.assertNull(manager.getRoomLifecycleError());            manager.onMessageReceived(roomStateForCreatedRoom("COOP_DUNGEON", "room-owner"));            Assert.assertFalse("CREATE_ROOM completes only after authoritative ROOM_STATE", manager.hasPendingRoomOperations());            Assert.assertTrue(manager.isRoomMember());            Assert.assertEquals(MultiplayerManager.SessionState.ROOM_JOINED, manager.getSessionState());            Assert.assertEquals("room-owner", manager.getRoomOwnerId());            Assert.assertEquals(1, manager.getRoomMembers().length);            manager.endSession();            RecordingInternetTransport guest = new RecordingInternetTransport();            manager.startSession("https://example.invalid/room/create-room/websocket",                    "joining-player", guest, false);            manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,                    "{\"playerId\":\"joining-player\",\"sessionToken\":\"join-room-session-token-0002\","                            + "\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));            Assert.assertEquals(1, guest.sent.size());            NetworkMessage join = guest.sent.get(0);            Assert.assertEquals(MessageType.JOIN_ROOM, join.messageType);            Assert.assertNotNull("JOIN_ROOM must carry a correlation ID", join.requestId);            Assert.assertTrue(manager.hasPendingRoomOperations());            NetworkMessage joinAck = new NetworkMessage(MessageType.ACK,                    "{\"accepted\":true,\"operation\":\"JOIN_ROOM\"}");            joinAck.requestId = join.requestId;            manager.onMessageReceived(joinAck);            Assert.assertTrue("JOIN ACK is provisional until authoritative ROOM_STATE", manager.hasPendingRoomOperations());            String joinedState = "{\"lifecycleVersion\":1,\"gameMode\":\"COOP_DUNGEON\","                    + "\"roomCreated\":true,\"roomClosed\":false,\"roomStatus\":\"LOBBY\","                    + "\"gameStatus\":\"LOBBY\",\"ownerId\":\"room-owner\","                    + "\"memberCount\":2,\"maxPlayers\":4,\"allReady\":false,"                    + "\"worldSnapshotReady\":false,\"seed\":12345,\"sequence\":0,"                    + "\"members\":[{\"playerId\":\"room-owner\",\"className\":\"WARRIOR\","                    + "\"state\":\"ALIVE\",\"ready\":false,\"connected\":true},"                    + "{\"playerId\":\"joining-player\",\"className\":\"HUNTRESS\","                    + "\"state\":\"ALIVE\",\"ready\":false,\"connected\":true}]}";            manager.onMessageReceived(roomState(joinedState));            Assert.assertFalse("JOIN_ROOM completes only after authoritative ROOM_STATE", manager.hasPendingRoomOperations());            Assert.assertTrue(manager.isRoomMember());            Assert.assertEquals(MultiplayerManager.SessionState.ROOM_JOINED, manager.getSessionState());            Assert.assertEquals("room-owner", manager.getRoomOwnerId());            Assert.assertEquals(2, manager.getRoomMembers().length);            Assert.assertNull(manager.getRoomLifecycleError());        } finally {
            manager.endSession();
            Gdx.app = previousApplication;
        }
    }
    @Test
    public void roomStateKeepsServerSnapshotAvailabilitySeparateFromLocalSyncAndAllowsUnreadyAgain() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/state-room/websocket", "host-player", transport, true);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"host-player\",\"sessionToken\":\"lifecycle-session-token-0001\",\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));

        String unreadyState = "{\"lifecycleVersion\":1,\"roomStatus\":\"LOBBY\",\"gameStatus\":\"LOBBY\",\"ownerId\":\"host-player\",\"memberCount\":2,\"maxPlayers\":4,\"allReady\":false,\"worldSnapshotReady\":true,\"seed\":12345,\"sequence\":0,\"members\":[{\"playerId\":\"host-player\",\"className\":\"HUNTRESS\",\"state\":\"ALIVE\",\"ready\":false,\"connected\":true},{\"playerId\":\"offline-player\",\"className\":\"WARRIOR\",\"state\":\"ALIVE\",\"ready\":false,\"connected\":false}]}";
        String readyState = unreadyState.replace("\"playerId\":\"host-player\",\"className\":\"HUNTRESS\",\"state\":\"ALIVE\",\"ready\":false",
                "\"playerId\":\"host-player\",\"className\":\"HUNTRESS\",\"state\":\"ALIVE\",\"ready\":true");

        manager.applyRoomState(roomState(unreadyState));
        Assert.assertTrue(manager.isRoomMember());
        Assert.assertFalse("Server snapshot availability is not proof it was applied locally", manager.isRoomSnapshotReady());
        Assert.assertEquals(MultiplayerManager.SessionState.ROOM_JOINED, manager.getSessionState());
        Assert.assertEquals(2, manager.getRoomMembers().length);
        Assert.assertEquals("HUNTRESS", manager.getRoomMembers()[0].getClassName());
        Assert.assertFalse(manager.getRoomMembers()[1].isConnected());
        Assert.assertTrue(manager.isLocalRoomOwner());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        manager.markWorldSynchronized();
        Assert.assertTrue(manager.isRoomSnapshotReady());
        Assert.assertEquals(MultiplayerManager.SessionState.WORLD_SYNCED, manager.getSessionState());

        manager.applyRoomState(roomState(readyState));
        Assert.assertTrue(manager.isLocalRoomReady());
        Assert.assertEquals(MultiplayerManager.SessionState.READY, manager.getSessionState());

        manager.applyRoomState(roomState(unreadyState));
        Assert.assertFalse(manager.isLocalRoomReady());
        Assert.assertTrue("Unready must keep the already-applied snapshot reusable", manager.isRoomSnapshotReady());
        Assert.assertEquals(MultiplayerManager.SessionState.WORLD_SYNCED, manager.getSessionState());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        manager.applyMatchStart(new NetworkMessage(MessageType.MATCH_START, "{\"status\":\"PLAYING\"}"));
        Assert.assertTrue(manager.isRoomGameplayAllowed());
        Assert.assertEquals(MultiplayerManager.SessionState.PLAYING, manager.getSessionState());
    }

    @Test
    public void coopRoomRecoveryStateCannotBeOverriddenByDelayedMatchStartOrSnapshotCallback() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/recovering-room/websocket",
                "host-player", transport, true);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"host-player\",\"sessionToken\":\"lifecycle-session-token-0001\","
                        + "\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));

        String recovering = "{\"lifecycleVersion\":1,\"roomStatus\":\"RECOVERING\",\"gameStatus\":\"PLAYING\","
                + "\"ownerId\":\"host-player\",\"memberCount\":2,\"maxPlayers\":4,"
                + "\"allReady\":false,\"worldSnapshotReady\":true,\"seed\":12345,\"sequence\":0,"
                + "\"members\":[{\"playerId\":\"host-player\",\"className\":\"HUNTRESS\",\"state\":\"ALIVE\",\"ready\":false,\"connected\":true},"
                + "{\"playerId\":\"offline-player\",\"className\":\"WARRIOR\",\"state\":\"ALIVE\",\"ready\":false,\"connected\":false}]}";

        manager.applyRoomState(roomState(recovering));
        Assert.assertEquals(MultiplayerManager.SessionState.RECOVERING, manager.getSessionState());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        manager.applyMatchStart(new NetworkMessage(MessageType.MATCH_START, "{\"status\":\"PLAYING\"}"));
        manager.markWorldSynchronized();
        Assert.assertEquals("Delayed gameplay/start and snapshot callbacks must not bypass publisher recovery",
                MultiplayerManager.SessionState.RECOVERING, manager.getSessionState());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        manager.applyRoomState(roomState(
                recovering.replace("\"RECOVERING\"", "\"SUSPENDED\"")));
        Assert.assertEquals(MultiplayerManager.SessionState.SUSPENDED, manager.getSessionState());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        manager.applyRoomState(roomState(
                recovering.replace("\"RECOVERING\"", "\"PLAYING\"")));
        Assert.assertEquals(MultiplayerManager.SessionState.PLAYING, manager.getSessionState());
        Assert.assertTrue("Only the authoritative recovered PLAYING room state reopens gameplay",
                manager.isRoomGameplayAllowed());
    }

    @Test
    public void roomStateRejectsInconsistentCoopLifecycleCombinations() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/invalid-lifecycle-room/websocket",
                "host-player", transport, true);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"host-player\",\"sessionToken\":\"lifecycle-session-token-0001\","
                        + "\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));

        String invalid = "{\"lifecycleVersion\":1,\"roomStatus\":\"RECOVERING\",\"gameStatus\":\"LOBBY\","
                + "\"ownerId\":\"host-player\",\"memberCount\":1,\"maxPlayers\":4,"
                + "\"allReady\":false,\"worldSnapshotReady\":true,\"seed\":12345,\"sequence\":0,"
                + "\"members\":[{\"playerId\":\"host-player\",\"className\":\"HUNTRESS\",\"state\":\"ALIVE\",\"ready\":false,\"connected\":true}]}";
        manager.applyRoomState(roomState(invalid));

        Assert.assertFalse(manager.isRoomMember());
        Assert.assertEquals("INVALID_ROOM_LIFECYCLE_STATE", manager.getRoomLifecycleError());
        Assert.assertFalse(manager.isRoomGameplayAllowed());
    }

    @Test
    public void failedInternetLifecycleSessionRemainsBlockedUntilExplicitEndSession() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/failed-lifecycle-room/websocket",
                "failed-player", transport, false);

        Assert.assertTrue(manager.isRoomLifecycleRequired());
        Assert.assertFalse(manager.isRoomGameplayAllowed());
        manager.onDisconnected("initial connection closed before SESSION");

        Assert.assertEquals(MultiplayerManager.SessionState.FAILED, manager.getSessionState());
        Assert.assertTrue("A failed online room remains fail-closed until the user exits it",
                manager.isRoomLifecycleRequired());
        Assert.assertFalse(manager.isRoomGameplayAllowed());

        manager.endSession();
        Assert.assertFalse(manager.isRoomLifecycleRequired());
        Assert.assertTrue(manager.isRoomGameplayAllowed());
    }

    @Test
    public void roomStateRejectsDuplicateMemberIdentitiesWithoutAcceptingPartialRoster() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/duplicate-member-room/websocket",
                "host-player", transport, true);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"host-player\",\"sessionToken\":\"lifecycle-session-token-0001\",\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));

        String duplicateMembers = "{\"lifecycleVersion\":1,\"roomStatus\":\"LOBBY\",\"gameStatus\":\"LOBBY\",\"ownerId\":\"host-player\",\"memberCount\":2,\"maxPlayers\":4,\"allReady\":false,\"worldSnapshotReady\":true,\"seed\":12345,\"sequence\":0,\"members\":[{\"playerId\":\"host-player\",\"className\":\"HUNTRESS\",\"state\":\"ALIVE\",\"ready\":false,\"connected\":true},{\"playerId\":\"host-player\",\"className\":\"WARRIOR\",\"state\":\"ALIVE\",\"ready\":false,\"connected\":true}]}";
        manager.applyRoomState(roomState(duplicateMembers));

        Assert.assertFalse(manager.isRoomMember());
        Assert.assertEquals("INVALID_ROOM_MEMBER_FIELDS", manager.getRoomLifecycleError());
        Assert.assertEquals(0, manager.getRoomMembers().length);
    }

    @Test
    public void transportCallbackWaitsForSessionReplacementAndCannotReviveTheOldSession() throws Exception {
        long previousDungeonSeed = Dungeon.seed;
        try {
            RecordingInternetTransport initial = new RecordingInternetTransport();
            manager.startSession("https://example.invalid/room/old-generation/websocket", "old-player", initial);
            TransportCallback staleCallback = initial.callback;
            CountDownLatch callbackStarted = new CountDownLatch(1);
            CountDownLatch callbackFinished = new CountDownLatch(1);
            Thread lateCallback = new Thread(() -> {
                callbackStarted.countDown();
                staleCallback.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                        "{\"playerId\":\"old-player\",\"sessionToken\":\"stale-session-token-0001\",\"sequence\":99,\"seed\":99999}"));
                callbackFinished.countDown();
            }, "test-stale-multiplayer-callback");
            RecordingInternetTransport replacement = new RecordingInternetTransport();
            synchronized (manager) {
                lateCallback.start();
                Assert.assertTrue("Callback thread did not start", callbackStarted.await(2, TimeUnit.SECONDS));
                long blockedDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
                while (lateCallback.getState() != Thread.State.BLOCKED
                        && System.nanoTime() < blockedDeadline) Thread.yield();
                Assert.assertEquals("Callback must block on the manager transition lock",
                        Thread.State.BLOCKED, lateCallback.getState());
                manager.endSession();
                manager.startSession("https://example.invalid/room/new-generation/websocket", "new-player", replacement);
                Assert.assertEquals(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, manager.getSessionState());
            }
            Assert.assertTrue("Stale callback did not leave the generation gate", callbackFinished.await(2, TimeUnit.SECONDS));
            lateCallback.join(2000L);
            Assert.assertFalse(lateCallback.isAlive());
            Assert.assertTrue(manager.isCurrentTransportForTests(replacement));
            Assert.assertEquals("new-player", manager.getLocalPlayerId());
            Assert.assertNull("Old SESSION must not install its bearer token", manager.getSessionToken());
            Assert.assertEquals("Old SESSION must not advance the replacement sequence", 0L, manager.getLastSequence());
            Assert.assertEquals("Old SESSION must not replace the global dungeon seed", previousDungeonSeed, Dungeon.seed);
            Assert.assertEquals("Old SESSION must not change the replacement state",
                    MultiplayerManager.SessionState.TRANSPORT_CONNECTED, manager.getSessionState());
        } finally {
            Dungeon.seed = previousDungeonSeed;
        }
    }

    @Test
    public void initialSessionHandshakeTimeoutFailsCleanlyAndLateCallbacksStayIgnored() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        manager.setSessionTimingForTests(30L, 30L, 5L, 1);
        manager.startSession("https://example.invalid/room/timeout-room/websocket", "timeout-player", initial);
        TransportCallback staleCallback = initial.callback;

        awaitSessionState(MultiplayerManager.SessionState.FAILED);
        Assert.assertEquals("SESSION_HANDSHAKE_TIMEOUT", manager.getSessionError());
        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertNull(manager.getSessionToken());

        manager.endSession();
        long endedGeneration = manager.getSessionGenerationForTests();
        staleCallback.onConnected();
        Assert.assertEquals(endedGeneration, manager.getSessionGenerationForTests());
        Assert.assertEquals(MultiplayerManager.SessionState.DISCONNECTED, manager.getSessionState());
    }

    @Test
    public void reconnectHandshakeTimeoutExhaustsTheConfiguredRetryBudget() throws Exception {
        RecordingInternetTransport initial = new RecordingInternetTransport();
        RecordingInternetTransport reconnect = new RecordingInternetTransport();
        final int[] factoryCalls = {0};
        manager.setSessionTimingForTests(35L, 25L, 5L, 1);
        manager.setInternetTransportFactoryForTests(() -> {
            factoryCalls[0]++;
            return reconnect;
        });
        manager.startSession("https://example.invalid/room/retry-room/websocket", "retry-player", initial);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"retry-player\",\"sessionToken\":\"retry-session-token-0001\",\"sequence\":0}"));

        initial.simulateDisconnect();
        awaitConnected(reconnect);
        awaitSessionState(MultiplayerManager.SessionState.FAILED);

        Assert.assertEquals(1, factoryCalls[0]);
        Assert.assertEquals("RECONNECT_ATTEMPTS_EXHAUSTED", manager.getSessionError());
        Assert.assertFalse(manager.isMultiplayerActive());
        Assert.assertTrue("Internet lifecycle gating must survive retry exhaustion",
                manager.isRoomLifecycleRequired());
        Assert.assertFalse("Retry exhaustion must never unlock native solo gameplay",
                manager.isRoomGameplayAllowed());

        manager.endSession();
        Assert.assertFalse(manager.isRoomLifecycleRequired());
        Assert.assertTrue(manager.isRoomGameplayAllowed());
    }

    @Test
    public void roomOperationTimeoutRemovesThePendingOperationAndExposesARecoverableError() throws Exception {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.setSessionTimingForTests(5000L, 25L, 5L, 1);
        manager.startSession("https://example.invalid/room/operation-timeout/websocket", "operation-player", transport);
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                "{\"playerId\":\"operation-player\",\"sessionToken\":\"operation-session-token-0001\",\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));

        Assert.assertEquals(1, transport.sent.size());
        Assert.assertEquals(MessageType.CREATE_ROOM, transport.sent.get(0).messageType);
        awaitRoomLifecycleError("ROOM_OPERATION_TIMEOUT:CREATE_ROOM");
        Assert.assertTrue(manager.isMultiplayerActive());
        Assert.assertEquals(MultiplayerManager.SessionState.SESSION_BOUND, manager.getSessionState());
    }

    @Test
    public void acknowledgedCreateRoomStillTimesOutWhenAuthoritativeRoomStateNeverArrives() throws Exception {
        com.badlogic.gdx.Application previousApplication = Gdx.app;
        Gdx.app = createSynchronousRenderQueue();
        try {            RecordingInternetTransport transport = new RecordingInternetTransport();            manager.setSessionTimingForTests(5000L, 30L, 5L, 1);            manager.startSession("https://example.invalid/room/ack-without-state/websocket", "ack-player", transport, true);            manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,                    "{\"playerId\":\"ack-player\",\"sessionToken\":\"ack-session-token-0001\",\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));            Assert.assertEquals(1, transport.sent.size());            NetworkMessage create = transport.sent.get(0);            NetworkMessage ack = new NetworkMessage(MessageType.ACK,                    "{\"accepted\":true,\"operation\":\"CREATE_ROOM\"}");            ack.requestId = create.requestId;            manager.onMessageReceived(ack);            Assert.assertTrue("ACK must not complete membership", manager.hasPendingRoomOperations());            Assert.assertNull(manager.getRoomLifecycleError());            awaitRoomLifecycleError("ROOM_STATE_TIMEOUT:CREATE_ROOM");            Assert.assertFalse(manager.hasPendingRoomOperations());            Assert.assertFalse(manager.isRoomMember());            Assert.assertEquals(MultiplayerManager.SessionState.SESSION_BOUND, manager.getSessionState());        } finally {
            manager.endSession();
            Gdx.app = previousApplication;
        }
    }

    @Test
    public void roomOperationAckMustMatchThePendingRequestAndOperation() throws Exception {
        com.badlogic.gdx.Application previousApplication = Gdx.app;
        Gdx.app = createSynchronousRenderQueue();
        try {            RecordingInternetTransport transport = new RecordingInternetTransport();            manager.startSession("https://example.invalid/room/ack-correlation/websocket",                    "correlation-player", transport, true);            manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,                    "{\"playerId\":\"correlation-player\",\"sessionToken\":\"correlation-session-token-0001\",\"sequence\":0,\"seed\":12345,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));            NetworkMessage create = transport.sent.get(0);            NetworkMessage unrelatedAck = new NetworkMessage(MessageType.ACK,                    "{\"accepted\":true,\"operation\":\"CREATE_ROOM\"}");            unrelatedAck.requestId = "unrelated-request-id";            manager.onMessageReceived(unrelatedAck);            Assert.assertTrue("An unrelated ACK cannot release the pending create", manager.hasPendingRoomOperations());            NetworkMessage mismatchedAck = new NetworkMessage(MessageType.ACK,                    "{\"accepted\":true,\"operation\":\"JOIN_ROOM\"}");            mismatchedAck.requestId = create.requestId;            manager.onMessageReceived(mismatchedAck);            Assert.assertFalse(manager.hasPendingRoomOperations());            Assert.assertEquals("ROOM_OPERATION_ACK_MISMATCH", manager.getRoomLifecycleError());        } finally {
            manager.endSession();
            Gdx.app = previousApplication;
        }
    }

    @Test
    public void readyPayloadIncludesTheEscapedNativeHeroStateAndClassRequiredByTheWorker() {
        String heroStateJson = "{\"combatBundle\":\"quoted \\\"hero\\\" and \\\\ path\",\"hp\":18,\"ht\":20,\"pos\":7,\"shielding\":3}";
        String payloadJson = MultiplayerManager.buildRoomReadyPayload(true, 12345L, 27L, "HUNTRESS", heroStateJson);
        JsonValue payload = new JsonReader().parse(payloadJson);

        Assert.assertTrue(payload.getBoolean("ready"));
        Assert.assertEquals(12345L, payload.getLong("seed"));
        Assert.assertEquals(27L, payload.getLong("sequence"));
        Assert.assertEquals("HUNTRESS", payload.getString("className"));
        Assert.assertEquals("The nested hero JSON must survive outer JSON escaping", heroStateJson,
                payload.getString("heroStateJson"));
        JsonValue restoredHero = new JsonReader().parse(payload.getString("heroStateJson"));
        Assert.assertEquals(18, restoredHero.getInt("hp"));
        Assert.assertEquals(7, restoredHero.getInt("pos"));
        Assert.assertEquals(3, restoredHero.getInt("shielding"));

        JsonValue unready = new JsonReader().parse(
                MultiplayerManager.buildRoomReadyPayload(false, 12345L, 27L, null, null));
        Assert.assertFalse(unready.getBoolean("ready"));
        Assert.assertNull(unready.get("className"));
        Assert.assertNull(unready.get("heroStateJson"));
        Assert.assertNull(MultiplayerManager.buildRoomReadyPayload(true, 12345L, 27L, "HUNTRESS", null));
    }

    @Test
    public void authoritativeCompetitiveModeOverridesLocalDefaultAndRejectsLaterModeDrift() {
        manager.setGameMode(new CoopMode());
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/authoritative-pvp/websocket",
                "joining-player", transport, false);

        manager.applyRoomState(roomStateForMode("PVP_ARENA"));

        Assert.assertNull(manager.getRoomLifecycleError());
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());
        Assert.assertTrue(manager.canApplyAuthoritativeGameMode("PVP_ARENA"));
        Assert.assertFalse("A resolved server mode cannot silently drift", manager.canApplyAuthoritativeGameMode("DEATHMATCH"));

        manager.setGameMode(new DeathmatchMode());
        Assert.assertEquals("Local mode selection cannot override the accepted room mode",
                "PVP_ARENA", manager.getGameMode().getModeName());

        manager.applyRoomState(roomStateForMode("DEATHMATCH"));
        Assert.assertEquals("GAME_MODE_MISMATCH", manager.getRoomLifecycleError());
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());
    }

    @Test
    public void survivalModeCreatesAndStartsOnlyWithVersionedAuthoritativeRoomState() {
        manager.setGameMode(new SurvivalMode());
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/survival/websocket",
                "survival-host", transport, true);

        String q = Character.toString((char) 34);
        String sessionPayload = "{" + q + "playerId" + q + ":" + q + "survival-host" + q + ","
                + q + "sessionToken" + q + ":" + q + "survival-session-token-0001" + q + ","
                + q + "sequence" + q + ":0," + q + "seed" + q + ":12345,"
                + q + "roomLifecycleVersion" + q + ":1," + q + "roomMembership" + q + ":false}";
        manager.onMessageReceived(new NetworkMessage(MessageType.SESSION, sessionPayload));

        Assert.assertEquals("The selected Survival mode remains explicit",
                "SURVIVAL", manager.getGameMode().getModeName());
        Assert.assertEquals("A versioned Survival room is eligible for local creation",
                1, transport.sent.size());
        Assert.assertEquals(MessageType.CREATE_ROOM, transport.sent.get(0).messageType);

        String state = "{"
                + q + "lifecycleVersion" + q + ":1,"
                + q + "gameMode" + q + ":" + q + "SURVIVAL" + q + ","
                + q + "survivalRulesVersion" + q + ":1,"
                + q + "roomStatus" + q + ":" + q + "LOBBY" + q + ","
                + q + "gameStatus" + q + ":" + q + "LOBBY" + q + ","
                + q + "ownerId" + q + ":" + q + "survival-host" + q + ","
                + q + "memberCount" + q + ":2," + q + "maxPlayers" + q + ":4,"
                + q + "allReady" + q + ":true," + q + "worldSnapshotReady" + q + ":true,"
                + q + "seed" + q + ":12345," + q + "sequence" + q + ":0,"
                + q + "members" + q + ":["
                + "{" + q + "playerId" + q + ":" + q + "survival-host" + q + ","
                + q + "className" + q + ":" + q + "WARRIOR" + q + ","
                + q + "state" + q + ":" + q + "ALIVE" + q + ","
                + q + "ready" + q + ":true," + q + "connected" + q + ":true},"
                + "{" + q + "playerId" + q + ":" + q + "survival-guest" + q + ","
                + q + "className" + q + ":" + q + "HUNTRESS" + q + ","
                + q + "state" + q + ":" + q + "ALIVE" + q + ","
                + q + "ready" + q + ":true," + q + "connected" + q + ":true}]}";
        manager.applyRoomState(new NetworkMessage(MessageType.ROOM_STATE, state));
        manager.markWorldSynchronized();

        Assert.assertTrue("The owner can request start after the authoritative room and world are ready",
                manager.requestRoomMatchStart());
        Assert.assertEquals(MessageType.MATCH_START, transport.sent.get(transport.sent.size() - 1).messageType);
        Assert.assertNull(manager.getRoomLifecycleError());
    }

    @Test
    public void authoritativeRoomStateSeedIsAdoptedWhenSessionHandshakeHasNoSeed() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/seed-adoption/websocket",
                "room-owner", transport, true);
        long previousSeed = Dungeon.seed;
        try {
            manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                    "{\"playerId\":\"room-owner\",\"sessionToken\":\"seed-session-token-0001\","
                            + "\"sequence\":0,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));
            manager.applyRoomState(roomStateForCreatedRoom("COOP_DUNGEON", "room-owner"));
            Assert.assertNull(manager.getRoomLifecycleError());
            Dungeon.seed = -1L;
            manager.applyAuthoritativeSeed();
            Assert.assertEquals("ROOM_STATE supplies the shared seed when SESSION omitted it", 12345L, Dungeon.seed);
        } finally {
            Dungeon.seed = previousSeed;
        }
    }

    @Test
    public void authoritativeRoomStateRejectsSeedThatConflictsWithSessionSeed() {
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/seed-mismatch/websocket",
                "room-owner", transport, true);
        long previousSeed = Dungeon.seed;
        try {
            manager.onMessageReceived(new NetworkMessage(MessageType.SESSION,
                    "{\"playerId\":\"room-owner\",\"sessionToken\":\"seed-session-token-0002\","
                            + "\"sequence\":0,\"seed\":54321,\"roomLifecycleVersion\":1,\"roomMembership\":false}"));
            NetworkMessage conflictingState = roomStateForCreatedRoom("COOP_DUNGEON", "room-owner");
            conflictingState.payloadJson = conflictingState.payloadJson.replace("\"seed\":12345", "\"seed\":98765");
            manager.applyRoomState(conflictingState);
            Assert.assertEquals("ROOM_SEED_MISMATCH", manager.getRoomLifecycleError());
            Dungeon.seed = -1L;
            manager.applyAuthoritativeSeed();
            Assert.assertEquals("The prior SESSION seed remains authoritative", 54321L, Dungeon.seed);
        } finally {
            Dungeon.seed = previousSeed;
        }
    }

    @Test
    public void unsupportedOrMissingServerModeFailsClosedWithoutChangingTheSelectedMode() {
        manager.setGameMode(new CoopMode());
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/invalid-mode/websocket",
                "joining-player", transport, false);

        manager.applyRoomState(roomStateForMode("SURVIVAL"));
        Assert.assertEquals("UNSUPPORTED_GAME_MODE", manager.getRoomLifecycleError());
        Assert.assertEquals("COOP_DUNGEON", manager.getGameMode().getModeName());

        manager.applyRoomState(roomStateWithoutMode());
        Assert.assertEquals("MISSING_GAME_MODE", manager.getRoomLifecycleError());
        Assert.assertEquals("COOP_DUNGEON", manager.getGameMode().getModeName());
    }

    @Test
    public void authoritativeModeBindingResetsWhenASeparateSessionStarts() {
        manager.setGameMode(new CoopMode());
        RecordingInternetTransport first = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/first-mode/websocket", "joining-player", first, false);
        manager.applyRoomState(roomStateForMode("DEATHMATCH"));
        Assert.assertEquals("DEATHMATCH", manager.getGameMode().getModeName());

        manager.endSession();
        manager.setGameMode(new CoopMode());
        RecordingInternetTransport second = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/second-mode/websocket", "joining-player", second, false);
        manager.applyRoomState(roomStateForMode("COOP_DUNGEON"));

        Assert.assertNull(manager.getRoomLifecycleError());
        Assert.assertEquals("COOP_DUNGEON", manager.getGameMode().getModeName());
    }

    @Test
    public void matchStartBindsTheServerModeAndRejectsConflictingOrUnsupportedModes() {
        manager.setGameMode(new CoopMode());
        RecordingInternetTransport transport = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/match-start-mode/websocket",
                "joining-player", transport, false);

        manager.applyMatchStart(new NetworkMessage(MessageType.MATCH_START,
                "{\"status\":\"PLAYING\",\"gameMode\":\"PVP_ARENA\"}"));

        Assert.assertNull(manager.getRoomLifecycleError());
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());
        Assert.assertEquals(MultiplayerManager.SessionState.PLAYING, manager.getSessionState());

        manager.applyMatchStart(new NetworkMessage(MessageType.MATCH_START,
                "{\"status\":\"PLAYING\",\"gameMode\":\"DEATHMATCH\"}"));
        Assert.assertEquals("GAME_MODE_MISMATCH", manager.getRoomLifecycleError());
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());

        manager.endSession();
        manager.setGameMode(new CoopMode());
        RecordingInternetTransport unsupported = new RecordingInternetTransport();
        manager.startSession("https://example.invalid/room/match-start-unsupported/websocket",
                "joining-player", unsupported, false);
        manager.applyMatchStart(new NetworkMessage(MessageType.MATCH_START,
                "{\"status\":\"PLAYING\",\"gameMode\":\"SURVIVAL\"}"));
        Assert.assertEquals("UNSUPPORTED_GAME_MODE", manager.getRoomLifecycleError());
        Assert.assertEquals("COOP_DUNGEON", manager.getGameMode().getModeName());
    }

    @Test
    public void matchEndResultCanBindTheModeFromItsServerAuthoredResult() {
        manager.setGameMode(new CoopMode());
        String result = "{\"gameMode\":\"PVP_ARENA\","
                + "\"reason\":\"LAST_PLAYER_STANDING\","
                + "\"winnerId\":\"winner\",\"draw\":false,\"scoreLimit\":null,"
                + "\"tieBreak\":\"SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC\","
                + "\"scores\":["
                + "{\"playerId\":\"winner\",\"kills\":0,\"deaths\":0,\"score\":0,\"state\":\"ALIVE\"},"
                + "{\"playerId\":\"eliminated\",\"kills\":0,\"deaths\":1,\"score\":0,\"state\":\"SPECTATOR\"}]}";

        Assert.assertTrue(manager.isValidMatchEndResult(result, "PVP_ARENA"));
        Assert.assertFalse(manager.isValidMatchEndResult(result, "DEATHMATCH"));
        Assert.assertTrue(manager.applyMatchEndResult(result, "PVP_ARENA"));
        Assert.assertEquals("PVP_ARENA", manager.getGameMode().getModeName());
        Assert.assertTrue(manager.isMatchEnded());
        Assert.assertEquals(MultiplayerManager.SessionState.ENDED, manager.getSessionState());
    }


    @Test
    public void survivalTerminalResultBindsAuthoritativeModeAndRejectsConflictingReplays() {
        manager.setGameMode(new CoopMode());
        String q = Character.toString((char) 34);
        String result = "{"
                + q + "gameMode" + q + ":" + q + "SURVIVAL" + q + ","
                + q + "reason" + q + ":" + q + "ALL_PLAYERS_ELIMINATED" + q + ","
                + q + "winnerId" + q + ":" + q + "player-b" + q + ","
                + q + "draw" + q + ":false," + q + "scoreLimit" + q + ":null,"
                + q + "maxDepth" + q + ":7," + q + "totalMobsDefeated" + q + ":8,"
                + q + "tieBreak" + q + ":" + q + "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC" + q + ","
                + q + "scores" + q + ":["
                + "{" + q + "playerId" + q + ":" + q + "player-b" + q + "," + q + "kills" + q + ":5,"
                + q + "deaths" + q + ":1," + q + "score" + q + ":5," + q + "state" + q + ":" + q + "LEFT" + q + "},"
                + "{" + q + "playerId" + q + ":" + q + "player-a" + q + "," + q + "kills" + q + ":3,"
                + q + "deaths" + q + ":1," + q + "score" + q + ":3," + q + "state" + q + ":" + q + "SPECTATOR" + q + "}]}";

        Assert.assertTrue(manager.isValidMatchEndResult(result, "SURVIVAL"));
        Assert.assertTrue(manager.applyMatchEndResult(result, "SURVIVAL"));
        Assert.assertTrue("The Survival result is presented once", manager.claimMatchResultPresentation());
        Assert.assertFalse("Repeated room/event delivery must not reopen the result", manager.claimMatchResultPresentation());
        Assert.assertEquals("SURVIVAL", manager.getGameMode().getModeName());
        Assert.assertTrue(manager.isMatchEnded());
        Assert.assertEquals(MultiplayerManager.SessionState.ENDED, manager.getSessionState());
        Assert.assertTrue("An identical replay is idempotent", manager.applyMatchEndResult(result, "SURVIVAL"));

        String conflicting = result.replace(q + "totalMobsDefeated" + q + ":8",
                q + "totalMobsDefeated" + q + ":9");
        Assert.assertFalse("A conflicting second terminal result must not replace the accepted one",
                manager.isValidMatchEndResult(conflicting, "SURVIVAL"));
        Assert.assertEquals(new JsonReader().parse(result).toString(), manager.getMatchResultJson());
    }

    @Test
    public void survivalDepthLimitResultAndMalformedRowsAreValidatedStrictly() {
        manager.setGameMode(new CoopMode());
        String q = Character.toString((char) 34);
        String depthResult = "{"
                + q + "gameMode" + q + ":" + q + "SURVIVAL" + q + ","
                + q + "reason" + q + ":" + q + "DEPTH_LIMIT_REACHED" + q + ","
                + q + "winnerId" + q + ":" + q + "player-b" + q + ","
                + q + "draw" + q + ":false," + q + "scoreLimit" + q + ":null,"
                + q + "maxDepth" + q + ":100," + q + "totalMobsDefeated" + q + ":4,"
                + q + "tieBreak" + q + ":" + q + "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC" + q + ","
                + q + "scores" + q + ":["
                + "{" + q + "playerId" + q + ":" + q + "player-b" + q + "," + q + "kills" + q + ":2,"
                + q + "deaths" + q + ":1," + q + "score" + q + ":2," + q + "state" + q + ":" + q + "ALIVE" + q + "},"
                + "{" + q + "playerId" + q + ":" + q + "player-a" + q + "," + q + "kills" + q + ":2,"
                + q + "deaths" + q + ":2," + q + "score" + q + ":2," + q + "state" + q + ":" + q + "SPECTATOR" + q + "}]}";

        Assert.assertTrue(manager.isValidMatchEndResult(depthResult, "SURVIVAL"));
        Assert.assertFalse(manager.isValidMatchEndResult(
                depthResult.replace(q + "maxDepth" + q + ":100", q + "maxDepth" + q + ":99"), "SURVIVAL"));
        Assert.assertFalse(manager.isValidMatchEndResult(
                depthResult.replace(q + "totalMobsDefeated" + q + ":4", q + "totalMobsDefeated" + q + ":3"), "SURVIVAL"));
        Assert.assertFalse(manager.isValidMatchEndResult(
                depthResult.replace(q + "score" + q + ":2," + q + "state" + q + ":" + q + "SPECTATOR" + q,
                        q + "score" + q + ":3," + q + "state" + q + ":" + q + "SPECTATOR" + q), "SURVIVAL"));
        Assert.assertFalse(manager.isValidMatchEndResult(
                depthResult.replace(q + "playerId" + q + ":" + q + "player-a" + q,
                        q + "playerId" + q + ":" + q + "player-b" + q), "SURVIVAL"));
        Assert.assertFalse(manager.isValidMatchEndResult(
                depthResult.replace(q + "state" + q + ":" + q + "ALIVE" + q,
                        q + "state" + q + ":" + q + "RESPAWNING" + q), "SURVIVAL"));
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

    private static NetworkMessage roomState(String payload) {
        JsonValue parsed = new JsonReader().parse(payload);
        if (parsed != null && parsed.get("gameMode") == null) {
            payload = payload.replace("\"lifecycleVersion\":1,",
                    "\"lifecycleVersion\":1,\"gameMode\":\"COOP_DUNGEON\",");
        }
        return new NetworkMessage(MessageType.ROOM_STATE, payload);
    }

    private static NetworkMessage roomStateForCreatedRoom(String mode, String playerId) {
        String payload = roomStateForMode(mode).payloadJson;
        String quote = Character.toString((char) 34);
        String modePrefix = quote + "gameMode" + quote + ":" + quote + mode + quote + ",";
        String createdPrefix = modePrefix + quote + "roomCreated" + quote + ":true," + quote + "roomClosed" + quote + ":false,";
        payload = payload.replace(modePrefix, createdPrefix);
        payload = payload.replace(quote + "ownerId" + quote + ":" + quote + "room-owner" + quote,
                quote + "ownerId" + quote + ":" + quote + playerId + quote);
        payload = payload.replace(quote + "playerId" + quote + ":" + quote + "room-owner" + quote,
                quote + "playerId" + quote + ":" + quote + playerId + quote);
        return roomState(payload);
    }
    private static NetworkMessage roomStateForMode(String mode) {
        return new NetworkMessage(MessageType.ROOM_STATE,
                "{\"lifecycleVersion\":1,\"gameMode\":\"" + mode + "\","
                + "\"roomStatus\":\"LOBBY\",\"gameStatus\":\"LOBBY\","
                + "\"ownerId\":\"room-owner\",\"memberCount\":1,\"maxPlayers\":" + ("DEATHMATCH".equals(mode) ? "6" : "4") + ","
                + "\"allReady\":false,\"worldSnapshotReady\":false,"
                + "\"seed\":12345,\"sequence\":0,"
                + "\"members\":[{\"playerId\":\"room-owner\",\"className\":\"HUNTRESS\","
                + "\"state\":\"ALIVE\",\"ready\":false,\"connected\":true}]}");
    }

    private static NetworkMessage roomStateWithoutMode() {
        return new NetworkMessage(MessageType.ROOM_STATE,
                "{\"lifecycleVersion\":1,\"roomStatus\":\"LOBBY\",\"gameStatus\":\"LOBBY\","
                + "\"ownerId\":\"room-owner\",\"memberCount\":1,\"maxPlayers\":4,"
                + "\"allReady\":false,\"worldSnapshotReady\":false,"
                + "\"seed\":12345,\"sequence\":0,"
                + "\"members\":[{\"playerId\":\"room-owner\",\"className\":\"HUNTRESS\","
                + "\"state\":\"ALIVE\",\"ready\":false,\"connected\":true}]}");
    }

    private void awaitSessionState(MultiplayerManager.SessionState expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000L;
        while (manager.getSessionState() != expected && System.currentTimeMillis() < deadline) Thread.sleep(5L);
        Assert.assertEquals("Timed out waiting for session state " + expected, expected, manager.getSessionState());
    }

    private void awaitRoomLifecycleError(String expected) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000L;
        while (!expected.equals(manager.getRoomLifecycleError()) && System.currentTimeMillis() < deadline) Thread.sleep(5L);
        Assert.assertEquals("Timed out waiting for room operation error", expected, manager.getRoomLifecycleError());
    }
    private static void awaitConnected(RecordingInternetTransport transport) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000L;
        while (!transport.connected && System.currentTimeMillis() < deadline) Thread.sleep(5L);
        Assert.assertTrue("Timed out waiting for reconnect transport", transport.connected);
    }

    private static NetworkMessage awaitOnlyReconnectRequest(RecordingInternetTransport transport)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + 3000L;
        while (System.currentTimeMillis() < deadline) {
            synchronized (transport.sent) {
                if (transport.sent.size() == 1) {
                    Assert.assertEquals(MessageType.RECONNECT, transport.sent.get(0).messageType);
                    return transport.sent.get(0);
                }
                Assert.assertTrue("Reconnect must not send duplicate handshake requests", transport.sent.size() <= 1);
            }
            Thread.sleep(5L);
        }
        Assert.fail("Timed out waiting for the reconnect handshake request");
        return null;
    }

    private static final class RecordingInternetTransport extends InternetTransport {
        private volatile TransportCallback callback;
        private volatile boolean connected;
        private String endpoint;
        private String presentedToken;
        private final List<NetworkMessage> sent = new ArrayList<>();
        private final List<String> events = new ArrayList<>();

        @Override
        public void connect(String endpoint, TransportCallback callback) {
            this.endpoint = endpoint;
            this.callback = callback;
            connected = true;
            callback.onConnected();
        }

        @Override
        void connect(String endpoint, TransportCallback callback, String sessionToken) {
            this.endpoint = endpoint;
            this.callback = callback;
            this.presentedToken = sessionToken;
            connected = true;
            callback.onConnected();
        }

        @Override
        public void send(NetworkMessage message) {
            synchronized (sent) {
                sent.add(message);
                events.add(message.messageType.name());
            }
        }

        @Override
        public void disconnect() {
            synchronized (sent) { events.add("DISCONNECT"); }
            boolean wasConnected = connected;
            connected = false;
            if (wasConnected && callback != null) {
                callback.onDisconnected("test transport disconnected");
            }
        }

        void simulateDisconnect() {
            connected = false;
            if (callback != null) callback.onDisconnected("simulated network disconnect");
        }

        void simulateError(Throwable error) {
            if (callback != null) callback.onError(error);
        }

        @Override
        public boolean isConnected() {
            return connected;
        }

        @Override
        public String getTransportType() {
            return "INTERNET";
        }
    }
}
