package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/**
 * Pure setup-flow policy. A transport socket is not an authoritative room;
 * only a lifecycle-v1 room member may advance to hero selection.
 */
public final class MultiplayerConnectionFlow {

    private MultiplayerConnectionFlow() {
    }

    public enum Stage {
        CONNECTING,
        AUTHENTICATING,
        OPENING_ROOM,
        WAITING_ROOM,
        RETRYING,
        ROOM_CONFIRMED,
        UNSUPPORTED_ROOM_LIFECYCLE,
        FAILED
    }

    public static boolean supportsAuthoritativeRoom(String transportType) {
        if (transportType == null) return false;
        String normalized = transportType.trim();
        return "INTERNET".equalsIgnoreCase(normalized) || "LAN".equalsIgnoreCase(normalized);
    }

    public static Stage evaluate(MultiplayerManager.SessionState state,
                                 int roomLifecycleVersion,
                                 boolean roomMember,
                                 boolean roomOperationPending,
                                 String sessionError,
                                 String roomError) {
        if (state == null || hasText(sessionError) || hasText(roomError)) return Stage.FAILED;

        switch (state) {
            case FAILED:
            case DISCONNECTED:
            case ENDED:
                return Stage.FAILED;
            case RECONNECTING:
            case RECOVERING:
            case SUSPENDED:
                return Stage.RETRYING;
            case CONNECTING:
                return Stage.CONNECTING;
            case TRANSPORT_CONNECTED:
                return Stage.AUTHENTICATING;
            default:
                break;
        }

        if (roomLifecycleVersion != 1) return Stage.UNSUPPORTED_ROOM_LIFECYCLE;
        if (roomMember) return Stage.ROOM_CONFIRMED;
        if (roomOperationPending) return Stage.OPENING_ROOM;

        if (state == MultiplayerManager.SessionState.SESSION_BOUND
                || state == MultiplayerManager.SessionState.ROOM_JOINED) {
            return Stage.WAITING_ROOM;
        }

        return Stage.UNSUPPORTED_ROOM_LIFECYCLE;
    }

    private static boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }
}