package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import java.util.Locale;

/** Pure presentation rules for server-authored room status and member state. */
public final class RoomLobbyPresentation {

    private RoomLobbyPresentation() { }

    public static String roomStatusMessageKey(String status) {
        if (status == null) return "multiplayer_lobby_status_unknown";
        switch (status.trim().toUpperCase(Locale.ROOT)) {
            case "LOBBY": return "multiplayer_lobby_status_lobby";
            case "READY": return "multiplayer_lobby_status_ready";
            case "PLAYING": return "multiplayer_lobby_status_playing";
            case "SUSPENDED": return "multiplayer_lobby_status_suspended";
            case "RECOVERING": return "multiplayer_lobby_status_recovering";
            case "ENDED": return "multiplayer_lobby_status_ended";
            case "CLOSED": return "multiplayer_lobby_status_closed";
            default: return "multiplayer_lobby_status_unknown";
        }
    }

    public static String playerStateMessageKey(String state) {
        if (state == null) return "multiplayer_lobby_state_unknown";
        switch (state.trim().toUpperCase(Locale.ROOT)) {
            case "ALIVE": return "multiplayer_lobby_state_alive";
            case "DEAD": return "multiplayer_lobby_state_dead";
            case "SPECTATOR": return "multiplayer_lobby_state_spectator";
            case "RESPAWNING": return "multiplayer_lobby_state_respawning";
            default: return "multiplayer_lobby_state_unknown";
        }
    }

    /** The host may cancel readiness in both pre-start lifecycle states. */
    public static boolean ownerCanCancel(String roomStatus) {
        return "LOBBY".equals(roomStatus) || "READY".equals(roomStatus);
    }
}
