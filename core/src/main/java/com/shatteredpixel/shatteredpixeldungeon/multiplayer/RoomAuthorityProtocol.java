package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/** Canonical classification of the room-lifecycle messages shared by Manager, Router and Worker. */
public final class RoomAuthorityProtocol {
    private RoomAuthorityProtocol() {}

    /**
     * Strict client-to-authority room command allowlist. Legacy ACTION/LEVEL_DATA/LEVEL_READY
     * gameplay frames are intentionally excluded until a Native transaction bridge commits them.
     * EVENT_BATCH and SNAPSHOT are authority output only, never client commands.
     */
    public static boolean isClientCommand(MessageType type) {
        return type == MessageType.CREATE_ROOM || type == MessageType.JOIN_ROOM
                || type == MessageType.HERO_SELECT || type == MessageType.READY
                || type == MessageType.MATCH_START || type == MessageType.LEAVE;
    }

    /** Narrow signed-frame allowlist; MOVE remains outside the room lifecycle handler. */
    public static boolean isAuthenticatedClientFrameCommand(MessageType type) {
        return isClientCommand(type) || type == MessageType.NATIVE_MOVE_REQUEST;
    }

    public static boolean requiresMembership(MessageType type) {
        return type == MessageType.HERO_SELECT || type == MessageType.READY
                || type == MessageType.MATCH_START || type == MessageType.LEAVE;
    }

    /** Native local-room Ready/start currently supports five classes; Cleric is not wired into the proof contract yet. */
    public static boolean isSupportedHeroClassName(String className) {
        return "WARRIOR".equals(className) || "MAGE".equals(className)
                || "ROGUE".equals(className) || "HUNTRESS".equals(className)
                || "DUELIST".equals(className);
    }

    /** The roster may describe any class that exists in this game build, including non-LAN classes. */
    public static boolean isKnownHeroClassName(String className) {
        return isSupportedHeroClassName(className) || "CLERIC".equals(className);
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

    /** Strict allowlist of authority-authored payloads permitted inside authenticated LAN delivery. */
    public static boolean isAuthorityDelivery(MessageType type) {
        if (type == null) return false;
        switch (type) {
            case ROOM_STATE:
            case MATCH_START:
            case PLAYER_JOINED:
            case PLAYER_LEFT:
            case READY:
            case LEVEL_PUBLISHER_CHANGED:
            case SNAPSHOT:
            case ACTION_ACCEPTED:
            case EVENT_BATCH:
            case ACK:
            case ERROR:
            case MATCH_END:
                return true;
            default:
                return false;
        }
    }

    /** Responses whose requestId is consumed by MultiplayerManager before typed routing. */
    public static boolean isCorrelationResponse(MessageType type) {
        return type == MessageType.ACK || type == MessageType.ERROR;
    }
}
