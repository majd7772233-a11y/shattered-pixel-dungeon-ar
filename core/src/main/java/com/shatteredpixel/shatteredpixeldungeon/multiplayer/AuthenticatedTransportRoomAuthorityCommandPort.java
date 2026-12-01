package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/**
 * Room-lifecycle command port for a guest whose identity was assigned by LocalRoomAuthority.
 *
 * Commands are never sent in their raw form. LocalRoomPeerClientSession wraps each allowlisted
 * room command with its authority-assigned player ID and invitation-derived HMAC while retaining
 * the transport HELLO identity only in the outer authenticated frame.
 */
public final class AuthenticatedTransportRoomAuthorityCommandPort implements RoomAuthorityCommandPort {

    private final NetworkTransport transport;
    private final LocalRoomPeerClientSession peerSession;

    public AuthenticatedTransportRoomAuthorityCommandPort(NetworkTransport transport,
                                                           LocalRoomPeerClientSession peerSession) {
        if (transport == null) throw new IllegalArgumentException("ROOM_TRANSPORT_REQUIRED");
        if (peerSession == null) throw new IllegalArgumentException("ROOM_PEER_SESSION_REQUIRED");
        this.transport = transport;
        this.peerSession = peerSession;
    }

    @Override
    public boolean isAvailable() {
        return transport.isConnected() && peerSession.isAuthenticated();
    }

    @Override
    public boolean requiresSessionCredential() {
        return false;
    }

    @Override
    public void send(NetworkMessage command) {
        if (command == null) throw new IllegalArgumentException("ROOM_COMMAND_REQUIRED");
        if (!isAvailable()) throw new IllegalStateException("ROOM_AUTHORITY_UNAVAILABLE");
        transport.send(peerSession.wrapCommand(command));
    }
}
