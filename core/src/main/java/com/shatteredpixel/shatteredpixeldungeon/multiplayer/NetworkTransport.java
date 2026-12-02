package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

public interface NetworkTransport {
    void connect(String endpoint, TransportCallback callback) throws Exception;
    void send(NetworkMessage message);
    void disconnect();
    boolean isConnected();
    String getTransportType();

    /**
     * Whether this transport explicitly supports the legacy, unauthenticated Native gameplay
     * frame stream. Internet is the only production transport allowed by default; local transports
     * must use the authenticated room gameplay bridge instead.
     */
    default boolean supportsLegacyGameplayFrames() {
        return "INTERNET".equalsIgnoreCase(getTransportType());
    }
}
