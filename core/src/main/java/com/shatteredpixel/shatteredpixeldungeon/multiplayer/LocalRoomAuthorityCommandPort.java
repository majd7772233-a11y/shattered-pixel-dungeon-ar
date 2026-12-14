package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import java.util.concurrent.CompletionStage;

/**
 * In-process command bridge for the device hosting a LocalRoomAuthority.
 * The sink is deliberately responsible for routing direct/broadcast deliveries to the local
 * Manager and authenticated peer connections. It is not a socket or a LAN/Bluetooth adapter.
 */
public final class LocalRoomAuthorityCommandPort implements RoomAuthorityCommandPort {

    public interface DeliveryHandler {
        void onDelivery(LocalRoomAuthority.Delivery delivery);
    }

    private final LocalRoomAuthority authority;
    private final LocalRoomAuthority.Session principal;
    private final DeliveryHandler deliveryHandler;

    public LocalRoomAuthorityCommandPort(LocalRoomAuthority authority,
                                         LocalRoomAuthority.Session principal,
                                         DeliveryHandler deliveryHandler) {
        if (authority == null) throw new IllegalArgumentException("LOCAL_ROOM_AUTHORITY_REQUIRED");
        if (principal == null) throw new IllegalArgumentException("LOCAL_ROOM_SESSION_REQUIRED");
        if (deliveryHandler == null) throw new IllegalArgumentException("LOCAL_ROOM_DELIVERY_HANDLER_REQUIRED");
        this.authority = authority;
        this.principal = principal;
        this.deliveryHandler = deliveryHandler;
    }

    @Override
    public boolean isAvailable() {
        return authority.isCurrentSession(principal);
    }

    @Override
    public boolean requiresSessionCredential() {
        return false;
    }

    @Override
    public void send(NetworkMessage command) {
        if (!isAvailable()) throw new IllegalStateException("ROOM_SESSION_UNAUTHENTICATED");
        LocalRoomAuthority.Result result = authority.handle(principal, command);
        for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
            deliveryHandler.onDelivery(delivery);
        }
        if (!result.isAccepted() && result.getDeliveries().isEmpty()) {
            throw new IllegalStateException(result.getErrorCode() == null
                    ? "ROOM_OPERATION_REJECTED" : result.getErrorCode());
        }
    }

    /** Called by the connection owner after its authenticated local peer socket closes. */
    public void disconnect() {
        disconnectAsync().thenAccept(result -> {
            for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
                deliveryHandler.onDelivery(delivery);
            }
        });
    }

    /** The owner may observe completion after a pending Native transaction has unwound. */
    public CompletionStage<LocalRoomAuthority.Result> disconnectAsync() {
        return authority.disconnectAsync(principal);
    }
    public LocalRoomAuthority getAuthority() {
        return authority;
    }

    public LocalRoomAuthority.Session getPrincipal() {
        return principal;
    }
}
