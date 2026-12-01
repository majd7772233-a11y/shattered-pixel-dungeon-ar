package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/**
 * Outbound room-lifecycle command boundary.
 *
 * A room command can be carried by an ordinary NetworkTransport or handled by an in-process
 * LocalRoomAuthority. Inbound protocol messages remain NetworkMessage instances and are always
 * applied by MultiplayerManager/MessageRouter's existing typed path.
 */
public interface RoomAuthorityCommandPort {
    boolean isAvailable();

    /** Internet sessions require the rotated Worker credential; local host principals do not. */
    boolean requiresSessionCredential();

    void send(NetworkMessage command);
}
