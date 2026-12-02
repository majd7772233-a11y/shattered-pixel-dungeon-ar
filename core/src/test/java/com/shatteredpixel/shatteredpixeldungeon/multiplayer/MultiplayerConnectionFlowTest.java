package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerConnectionFlowTest {

    @Test
    public void internetAndAuthenticatedLanSupportAuthoritativeRooms() {
        Assert.assertTrue(MultiplayerConnectionFlow.supportsAuthoritativeRoom("INTERNET"));
        Assert.assertTrue(MultiplayerConnectionFlow.supportsAuthoritativeRoom(" internet "));
        Assert.assertTrue(MultiplayerConnectionFlow.supportsAuthoritativeRoom("LAN"));
        Assert.assertFalse(MultiplayerConnectionFlow.supportsAuthoritativeRoom("BLUETOOTH"));
        Assert.assertFalse(MultiplayerConnectionFlow.supportsAuthoritativeRoom(null));
        Assert.assertFalse(MultiplayerConnectionFlow.supportsAuthoritativeRoom(""));
    }

    @Test
    public void reportsConnectionAndAuthenticationSeparately() {
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.CONNECTING,
                evaluate(MultiplayerManager.SessionState.CONNECTING, 0, false, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.AUTHENTICATING,
                evaluate(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, 0, false, false, null, null));
    }

    @Test
    public void lanTransportSessionStillRequiresAuthenticatedRoomMembership() {
        Assert.assertTrue(MultiplayerConnectionFlow.supportsAuthoritativeRoom("LAN"));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.AUTHENTICATING,
                evaluate(MultiplayerManager.SessionState.TRANSPORT_CONNECTED, 0, false, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.UNSUPPORTED_ROOM_LIFECYCLE,
                evaluate(MultiplayerManager.SessionState.ROOM_JOINED, 0, false, false, null, null));
    }

    @Test
    public void waitsForAuthoritativeRoomCreationOrJoin() {
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.OPENING_ROOM,
                evaluate(MultiplayerManager.SessionState.SESSION_BOUND, 1, false, true, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.WAITING_ROOM,
                evaluate(MultiplayerManager.SessionState.SESSION_BOUND, 1, false, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.WAITING_ROOM,
                evaluate(MultiplayerManager.SessionState.ROOM_JOINED, 1, false, false, null, null));
    }

    @Test
    public void advancesOnlyForLifecycleV1RoomMember() {
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.ROOM_CONFIRMED,
                evaluate(MultiplayerManager.SessionState.ROOM_JOINED, 1, true, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.ROOM_CONFIRMED,
                evaluate(MultiplayerManager.SessionState.WORLD_SYNCED, 1, true, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.ROOM_CONFIRMED,
                evaluate(MultiplayerManager.SessionState.READY, 1, true, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.ROOM_CONFIRMED,
                evaluate(MultiplayerManager.SessionState.PLAYING, 1, true, false, null, null));
    }

    @Test
    public void failsClosedForLegacyOrIncompleteRoomLifecycle() {
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.UNSUPPORTED_ROOM_LIFECYCLE,
                evaluate(MultiplayerManager.SessionState.ROOM_JOINED, 0, true, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.UNSUPPORTED_ROOM_LIFECYCLE,
                evaluate(MultiplayerManager.SessionState.SESSION_BOUND, 2, false, true, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.UNSUPPORTED_ROOM_LIFECYCLE,
                evaluate(MultiplayerManager.SessionState.READY, 1, false, false, null, null));
    }

    @Test
    public void preservesRetryAndFailureStates() {
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.RETRYING,
                evaluate(MultiplayerManager.SessionState.RECONNECTING, 1, false, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.RETRYING,
                evaluate(MultiplayerManager.SessionState.RECOVERING, 1, false, false, null, null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.FAILED,
                evaluate(MultiplayerManager.SessionState.FAILED, 1, false, false, "CONNECT_FAILED", null));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.FAILED,
                evaluate(MultiplayerManager.SessionState.SESSION_BOUND, 1, false, false, null, "ROOM_REJECTED"));
        Assert.assertEquals(MultiplayerConnectionFlow.Stage.FAILED,
                evaluate(MultiplayerManager.SessionState.DISCONNECTED, 1, false, false, null, null));
    }

    private static MultiplayerConnectionFlow.Stage evaluate(MultiplayerManager.SessionState state,
                                                             int version, boolean member, boolean pending,
                                                             String sessionError, String roomError) {
        return MultiplayerConnectionFlow.evaluate(state, version, member, pending, sessionError, roomError);
    }
}