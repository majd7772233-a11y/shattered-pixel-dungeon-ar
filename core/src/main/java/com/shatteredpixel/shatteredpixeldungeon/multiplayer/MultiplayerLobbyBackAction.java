package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/**
 * Determines safe Back behavior for the authoritative multiplayer lobby.
 * A joined room is left through its server operation; an unjoined or pending
 * session is cancelled through the manager's generation-fenced teardown.
 */
public final class MultiplayerLobbyBackAction {

    public enum Action {
        IGNORE,
        REQUEST_LEAVE,
        CANCEL_AND_RETURN
    }

    private MultiplayerLobbyBackAction() {
    }

    public static Action evaluate(boolean roomMember, boolean pendingRoomOperations,
                                  boolean sessionActive, boolean transportConnected, boolean hasError) {
        if (roomMember) {
            if (hasError || !transportConnected) return Action.CANCEL_AND_RETURN;
            return pendingRoomOperations ? Action.IGNORE : Action.REQUEST_LEAVE;
        }
        if (pendingRoomOperations || sessionActive || hasError) {
            return Action.CANCEL_AND_RETURN;
        }
        return Action.IGNORE;
    }
}
