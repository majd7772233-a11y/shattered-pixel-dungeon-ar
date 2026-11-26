package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class MultiplayerLobbyBackActionTest {

    @Test
    public void backRequestsServerLeaveForAnIdleConfirmedMember() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.REQUEST_LEAVE,
                MultiplayerLobbyBackAction.evaluate(true, false, true, true, false));
    }

    @Test
    public void backDoesNotDuplicateAnOperationAlreadyInFlightForMember() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.IGNORE,
                MultiplayerLobbyBackAction.evaluate(true, true, true, true, false));
    }

    @Test
    public void backCancelsAnUnconfirmedPendingRoomEntry() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.CANCEL_AND_RETURN,
                MultiplayerLobbyBackAction.evaluate(false, true, true, true, false));
    }

    @Test
    public void backCancelsAnAuthenticatedSessionThatHasNotJoinedARoom() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.CANCEL_AND_RETURN,
                MultiplayerLobbyBackAction.evaluate(false, false, true, true, false));
    }

    @Test
    public void backReturnsFromAnUnjoinedFailedSession() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.CANCEL_AND_RETURN,
                MultiplayerLobbyBackAction.evaluate(false, false, false, false, true));
    }

    @Test
    public void disconnectedConfirmedMemberCanExitWithoutWaitingForReconnect() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.CANCEL_AND_RETURN,
                MultiplayerLobbyBackAction.evaluate(true, false, true, false, false));
    }

    @Test
    public void roomErrorAllowsAConfirmedMemberToExitThroughSessionTeardown() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.CANCEL_AND_RETURN,
                MultiplayerLobbyBackAction.evaluate(true, false, true, true, true));
    }

    @Test
    public void backDoesNothingWithoutAnActiveOrFailedRoomFlow() {
        Assert.assertEquals(MultiplayerLobbyBackAction.Action.IGNORE,
                MultiplayerLobbyBackAction.evaluate(false, false, false, false, false));
    }
}
