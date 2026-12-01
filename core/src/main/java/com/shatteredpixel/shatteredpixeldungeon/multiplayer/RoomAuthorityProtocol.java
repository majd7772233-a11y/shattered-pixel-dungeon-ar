package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/** Canonical classification of the room-lifecycle messages shared by Manager, Router and Worker. */
public final class RoomAuthorityProtocol {
    private RoomAuthorityProtocol() {}

    public static boolean isClientCommand(MessageType type) {
        return type == MessageType.CREATE_ROOM || type == MessageType.JOIN_ROOM
                || type == MessageType.READY || type == MessageType.MATCH_START
                || type == MessageType.LEAVE;
    }

    public static boolean requiresMembership(MessageType type) {
        return type == MessageType.READY || type == MessageType.MATCH_START
                || type == MessageType.LEAVE;
    }

    public static boolean requiresRoomOwner(MessageType type) {
        return type == MessageType.MATCH_START;
    }

    /** Authority-authored room lifecycle events consumed by MessageRouter on the render thread. */
    public static boolean isAuthorityNotification(MessageType type) {
        return type == MessageType.ROOM_STATE || type == MessageType.MATCH_START
                || type == MessageType.PLAYER_JOINED || type == MessageType.PLAYER_LEFT
                || type == MessageType.READY || type == MessageType.LEVEL_PUBLISHER_CHANGED;
    }

    /** Responses whose requestId is consumed by MultiplayerManager before typed routing. */
    public static boolean isCorrelationResponse(MessageType type) {
        return type == MessageType.ACK || type == MessageType.ERROR;
    }
}
