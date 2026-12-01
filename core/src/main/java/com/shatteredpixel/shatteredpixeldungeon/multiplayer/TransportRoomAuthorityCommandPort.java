package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

/** Adapts the existing transport API to the room command boundary without adding room semantics. */
public final class TransportRoomAuthorityCommandPort implements RoomAuthorityCommandPort {

    private final NetworkTransport transport;
    private final boolean requiresSessionCredential;

    public TransportRoomAuthorityCommandPort(NetworkTransport transport) {
        if (transport == null) throw new IllegalArgumentException("TRANSPORT_REQUIRED");
        this.transport = transport;
        this.requiresSessionCredential = "INTERNET".equalsIgnoreCase(transport.getTransportType());
    }

    @Override
    public boolean isAvailable() {
        return transport.isConnected();
    }

    @Override
    public boolean requiresSessionCredential() {
        return requiresSessionCredential;
    }

    @Override
    public void send(NetworkMessage command) {
        if (command == null) throw new IllegalArgumentException("ROOM_COMMAND_REQUIRED");
        if (!isAvailable()) throw new IllegalStateException("ROOM_AUTHORITY_UNAVAILABLE");
        transport.send(command);
    }

    public NetworkTransport getTransportForLifecycleOwner() {
        return transport;
    }
}
