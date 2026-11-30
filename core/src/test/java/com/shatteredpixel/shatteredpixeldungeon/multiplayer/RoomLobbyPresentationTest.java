package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Assert;
import org.junit.Test;

public class RoomLobbyPresentationTest {

    @Test
    public void mapsEveryAuthoritativeRoomStateToLocalizedPresentation() {
        Assert.assertEquals("multiplayer_lobby_status_lobby", RoomLobbyPresentation.roomStatusMessageKey("LOBBY"));
        Assert.assertEquals("multiplayer_lobby_status_ready", RoomLobbyPresentation.roomStatusMessageKey("READY"));
        Assert.assertEquals("multiplayer_lobby_status_playing", RoomLobbyPresentation.roomStatusMessageKey("PLAYING"));
        Assert.assertEquals("multiplayer_lobby_status_suspended", RoomLobbyPresentation.roomStatusMessageKey("SUSPENDED"));
        Assert.assertEquals("multiplayer_lobby_status_recovering", RoomLobbyPresentation.roomStatusMessageKey("RECOVERING"));
        Assert.assertEquals("multiplayer_lobby_status_ended", RoomLobbyPresentation.roomStatusMessageKey("ENDED"));
        Assert.assertEquals("multiplayer_lobby_status_closed", RoomLobbyPresentation.roomStatusMessageKey("CLOSED"));
        Assert.assertEquals("multiplayer_lobby_status_unknown", RoomLobbyPresentation.roomStatusMessageKey(null));
        Assert.assertEquals("multiplayer_lobby_status_unknown", RoomLobbyPresentation.roomStatusMessageKey("UNRECOGNIZED"));
    }

    @Test
    public void mapsNativePlayerLifeStatesWithoutExposingRawProtocolValues() {
        Assert.assertEquals("multiplayer_lobby_state_alive", RoomLobbyPresentation.playerStateMessageKey("ALIVE"));
        Assert.assertEquals("multiplayer_lobby_state_dead", RoomLobbyPresentation.playerStateMessageKey("DEAD"));
        Assert.assertEquals("multiplayer_lobby_state_spectator", RoomLobbyPresentation.playerStateMessageKey("SPECTATOR"));
        Assert.assertEquals("multiplayer_lobby_state_respawning", RoomLobbyPresentation.playerStateMessageKey("RESPAWNING"));
        Assert.assertEquals("multiplayer_lobby_state_unknown", RoomLobbyPresentation.playerStateMessageKey("FUTURE_STATE"));
        Assert.assertEquals("multiplayer_lobby_state_unknown", RoomLobbyPresentation.playerStateMessageKey(null));
    }

    @Test
    public void hostCanCancelReadinessBeforeOrAtReadyButNotAfterStart() {
        Assert.assertTrue(RoomLobbyPresentation.ownerCanCancel("LOBBY"));
        Assert.assertTrue(RoomLobbyPresentation.ownerCanCancel("READY"));
        Assert.assertFalse(RoomLobbyPresentation.ownerCanCancel("PLAYING"));
        Assert.assertFalse(RoomLobbyPresentation.ownerCanCancel("SUSPENDED"));
        Assert.assertFalse(RoomLobbyPresentation.ownerCanCancel(null));
    }
}
