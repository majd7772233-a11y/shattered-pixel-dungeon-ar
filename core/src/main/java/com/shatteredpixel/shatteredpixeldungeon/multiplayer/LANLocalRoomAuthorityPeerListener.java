package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.Gdx;
import com.watabou.noosa.Game;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Host-side LAN adapter that binds each socket connection to one authenticated authority Session.
 *
 * LANTransport invokes PeerListener callbacks on worker threads. This adapter serializes all
 * authority lifecycle and command operations through GameThreadDispatcher before touching
 * LocalRoomAuthority.handle() or disconnect(). It rejects all non-authentication frames before
 * a Session exists, and rejects all raw gameplay frames after authentication.
 *
 * Authority deliveries are routed on the game thread by the authority-assigned recipient ID.
 * Guest deliveries are HMAC-wrapped and written only to the socket bound to that Session; host
 * deliveries are handed to EventHandler for local Manager application.
 */
public final class LANLocalRoomAuthorityPeerListener implements LANTransport.PeerListener, AutoCloseable {

    public interface GameThreadDispatcher {
        boolean isOnGameThread();
        boolean post(Runnable task);
    }

    public interface ConnectionControl {
        boolean sendToConnectionId(String connectionId, NetworkMessage message);
        boolean disconnectPeerConnectionId(String connectionId);
    }

    public interface EventHandler {
        void onPeerAuthenticated(String connectionId, String transportPlayerId,
                                 LocalRoomAuthority.Session session);
        void onAuthorityResult(String connectionId, String transportPlayerId,
                               LocalRoomAuthority.Session session, LocalRoomAuthority.Result result);
        void onPeerDisconnected(String connectionId, String transportPlayerId,
                                LocalRoomAuthority.Session session, LocalRoomAuthority.Result result);
        void onPeerRejected(String connectionId, String transportPlayerId, String reason);

        /** Receives authority output addressed to the host's local authority Session. */
        void onHostAuthorityDelivery(NetworkMessage message);
    }

    private static final class PeerState {
        final String transportPlayerId;
        final LocalRoomAuthority.InviteChallenge challenge;
        LocalRoomAuthority.Session session;

        PeerState(String transportPlayerId, LocalRoomAuthority.InviteChallenge challenge) {
            this.transportPlayerId = transportPlayerId;
            this.challenge = challenge;
        }
    }

    private final LocalRoomAuthority authority;
    private final ConnectionControl connections;
    private final String hostTransportPlayerId;
    private final GameThreadDispatcher dispatcher;
    private final EventHandler eventHandler;
    /** Accessed only on the game/render thread. */
    private final Map<String, PeerState> peersByConnection = new LinkedHashMap<>();
    private boolean closed;

    /**
     * Creates and installs the production LAN adapter. Must be called before LANTransport.startServer().
     */
    public static LANLocalRoomAuthorityPeerListener install(
            LocalRoomAuthority authority, LANTransport transport, String hostTransportPlayerId,
            EventHandler eventHandler) {
        if (transport == null) throw new IllegalArgumentException("LAN_TRANSPORT_REQUIRED");
        LANLocalRoomAuthorityPeerListener adapter = new LANLocalRoomAuthorityPeerListener(
                authority, new ConnectionControl() {
                    @Override
                    public boolean sendToConnectionId(String connectionId, NetworkMessage message) {
                        return transport.sendToConnectionId(connectionId, message);
                    }

                    @Override
                    public boolean disconnectPeerConnectionId(String connectionId) {
                        return transport.disconnectPeerConnectionId(connectionId);
                    }
                }, hostTransportPlayerId, createSPDRenderThreadDispatcher(), eventHandler);
        transport.setPeerListener(adapter);
        return adapter;
    }

    LANLocalRoomAuthorityPeerListener(LocalRoomAuthority authority, ConnectionControl connections,
                                      String hostTransportPlayerId, GameThreadDispatcher dispatcher,
                                      EventHandler eventHandler) {
        if (authority == null) throw new IllegalArgumentException("LOCAL_ROOM_AUTHORITY_REQUIRED");
        if (connections == null) throw new IllegalArgumentException("LAN_CONNECTION_CONTROL_REQUIRED");
        if (!isTransportId(hostTransportPlayerId)) {
            throw new IllegalArgumentException("LAN_HOST_TRANSPORT_ID_INVALID");
        }
        if (dispatcher == null) throw new IllegalArgumentException("GAME_THREAD_DISPATCHER_REQUIRED");
        if (eventHandler == null) throw new IllegalArgumentException("PEER_EVENT_HANDLER_REQUIRED");
        this.authority = authority;
        this.connections = connections;
        this.hostTransportPlayerId = hostTransportPlayerId;
        this.dispatcher = dispatcher;
        this.eventHandler = eventHandler;
    }

    private static GameThreadDispatcher createSPDRenderThreadDispatcher() {
        return new GameThreadDispatcher() {
            @Override
            public boolean isOnGameThread() {
                return Game.isOnRenderThread();
            }

            @Override
            public boolean post(Runnable task) {
                if (task == null || Gdx.app == null) return false;
                try {
                    Game.runOnRenderThread(task::run);
                    return true;
                } catch (RuntimeException unavailable) {
                    return false;
                }
            }
        };
    }

    @Override
    public void onPeerConnected(String connectionId, String transportPlayerId) {
        dispatch(connectionId, () -> handlePeerConnected(connectionId, transportPlayerId));
    }

    @Override
    public void onPeerMessage(String connectionId, String transportPlayerId, NetworkMessage message) {
        dispatch(connectionId, () -> handlePeerMessage(connectionId, transportPlayerId, message));
    }

    @Override
    public void onPeerDisconnected(String connectionId, String transportPlayerId) {
        dispatch(connectionId, () -> handlePeerDisconnected(connectionId, transportPlayerId));
    }

    private void dispatch(String connectionId, Runnable task) {
        if (dispatcher.isOnGameThread()) {
            runSafely(connectionId, task);
            return;
        }
        boolean posted = false;
        try {
            posted = dispatcher.post(() -> runSafely(connectionId, task));
        } catch (RuntimeException unavailable) {
            posted = false;
        }
        if (!posted && connectionId != null) {
            connections.disconnectPeerConnectionId(connectionId);
        }
    }

    private void runSafely(String connectionId, Runnable task) {
        if (!dispatcher.isOnGameThread()) {
            if (connectionId != null) connections.disconnectPeerConnectionId(connectionId);
            return;
        }
        try {
            task.run();
        } catch (RuntimeException failure) {
            rejectPeer(connectionId, "LOCAL_ROOM_PEER_ADAPTER_FAILURE");
        }
    }

    private void handlePeerConnected(String connectionId, String transportPlayerId) {
        if (closed) {
            rejectTransportOnly(connectionId, transportPlayerId, "LOCAL_ROOM_PEER_ADAPTER_CLOSED");
            return;
        }
        if (!isConnectionId(connectionId) || !isTransportId(transportPlayerId)) {
            rejectTransportOnly(connectionId, transportPlayerId, "LOCAL_ROOM_PEER_ID_INVALID");
            return;
        }
        if (peersByConnection.containsKey(connectionId)) {
            rejectPeer(connectionId, "LOCAL_ROOM_PEER_DUPLICATE_CONNECTION");
            return;
        }
        if (peersByConnection.size() >= LANTransport.MAX_PLAYERS - 1) {
            rejectTransportOnly(connectionId, transportPlayerId, "LOCAL_ROOM_PEER_LIMIT");
            return;
        }

        LocalRoomAuthority.InviteChallenge challenge;
        try {
            challenge = authority.beginPeerAuthentication(connectionId);
        } catch (RuntimeException unavailable) {
            rejectTransportOnly(connectionId, transportPlayerId, "LOCAL_ROOM_CHALLENGE_UNAVAILABLE");
            return;
        }
        PeerState state = new PeerState(transportPlayerId, challenge);
        peersByConnection.put(connectionId, state);
        NetworkMessage challengeMessage;
        try {
            challengeMessage = LocalRoomPeerAuthenticationProtocol.createChallengeMessage(
                    challenge, hostTransportPlayerId);
        } catch (RuntimeException invalidChallenge) {
            rejectPeer(connectionId, "LOCAL_ROOM_CHALLENGE_INVALID");
            return;
        }
        if (!connections.sendToConnectionId(connectionId, challengeMessage)) {
            rejectPeer(connectionId, "LOCAL_ROOM_CHALLENGE_DELIVERY_FAILED");
        }
    }

    private void handlePeerMessage(String connectionId, String transportPlayerId,
                                   NetworkMessage message) {
        if (closed) {
            rejectPeer(connectionId, "LOCAL_ROOM_PEER_ADAPTER_CLOSED");
            return;
        }
        PeerState state = peersByConnection.get(connectionId);
        if (state == null || !state.transportPlayerId.equals(transportPlayerId)) {
            rejectPeer(connectionId, "LOCAL_ROOM_PEER_CONNECTION_UNBOUND");
            return;
        }

        if (state.session == null) {
            if (message == null || message.messageType != MessageType.ROOM_AUTH_RESPONSE) {
                rejectPeer(connectionId, "LOCAL_ROOM_PEER_AUTHENTICATION_REQUIRED");
                return;
            }
            LocalRoomPeerAuthenticationProtocol.Proof proof =
                    LocalRoomPeerAuthenticationProtocol.parseProofMessage(
                            message, connectionId, state.transportPlayerId);
            if (proof == null) {
                rejectPeer(connectionId, "LOCAL_ROOM_PEER_PROOF_INVALID");
                return;
            }
            LocalRoomAuthority.Session session = proof.isResumeAuthentication()
                    ? authority.authenticateResumePeer(
                            proof.getChallenge(), proof.getResumePlayerId(), proof.getProof())
                    : authority.authenticatePeer(proof.getChallenge(), proof.getProof());
            if (session == null || !connectionId.equals(session.getConnectionId())
                    || session.getRole() != LocalRoomAuthority.Role.GUEST) {
                rejectPeer(connectionId, "LOCAL_ROOM_PEER_AUTHENTICATION_FAILED");
                return;
            }
            state.session = session;
            NetworkMessage accepted;
            try {
                accepted = LocalRoomPeerAuthenticationProtocol.createAcceptedMessage(
                        session, proof.getChallenge(), hostTransportPlayerId);
            } catch (RuntimeException invalidAcceptance) {
                rejectPeer(connectionId, "LOCAL_ROOM_PEER_ACCEPTANCE_INVALID");
                return;
            }
            if (!connections.sendToConnectionId(connectionId, accepted)) {
                rejectPeer(connectionId, "LOCAL_ROOM_PEER_ACCEPTANCE_DELIVERY_FAILED");
                return;
            }
            eventHandler.onPeerAuthenticated(connectionId, state.transportPlayerId, session);
            return;
        }

        if (message == null || message.messageType != MessageType.ROOM_AUTHENTICATED_FRAME) {
            rejectPeer(connectionId, "LOCAL_ROOM_UNSIGNED_GAMEPLAY_FRAME_REJECTED");
            return;
        }
        NetworkMessage command = LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedCommand(
                message, connectionId, state.transportPlayerId, authority, state.session);
        if (command == null) {
            rejectPeer(connectionId, "LOCAL_ROOM_PEER_FRAME_AUTHENTICATION_FAILED");
            return;
        }
        LocalRoomAuthority.Result result = authority.handle(state.session, command);
        try {
            eventHandler.onAuthorityResult(connectionId, state.transportPlayerId, state.session, result);
        } catch (RuntimeException observerFailure) {
            // Observability must not suppress committed, recipient-bound authority deliveries.
        }
        dispatchAuthorityDeliveries(result);
    }


    /**
     * Routes only explicit recipient deliveries. LocalRoomAuthority materializes broadcasts as
     * one Delivery per connected room member; a null or unknown recipient is never widened into
     * a transport broadcast. Guest output is signed with that recipient Session key and sent via
     * the host-generated socket connection ID, not the guest HELLO claim.
     */
    /**
     * Entry point for LocalRoomAuthorityCommandPort.DeliveryHandler. Host-local commands and
     * peer-originated commands therefore use the same exact-recipient delivery path.
     */
    public void routeAuthorityDelivery(LocalRoomAuthority.Delivery delivery) {
        if (!dispatcher.isOnGameThread()) {
            throw new IllegalStateException("LOCAL_ROOM_DELIVERY_WRONG_THREAD");
        }
        List<String> failedConnections = new ArrayList<>();
        dispatchAuthorityDelivery(delivery, failedConnections);
        rejectFailedDeliveryPeers(failedConnections);
    }

    private void dispatchAuthorityDeliveries(LocalRoomAuthority.Result result) {
        if (!dispatcher.isOnGameThread()) {
            throw new IllegalStateException("LOCAL_ROOM_DELIVERY_WRONG_THREAD");
        }
        if (result == null || result.getDeliveries().isEmpty()) return;
        List<String> failedConnections = new ArrayList<>();
        for (LocalRoomAuthority.Delivery delivery : result.getDeliveries()) {
            dispatchAuthorityDelivery(delivery, failedConnections);
        }
        rejectFailedDeliveryPeers(failedConnections);
    }

    private void dispatchAuthorityDelivery(LocalRoomAuthority.Delivery delivery,
                                           List<String> failedConnections) {
        if (delivery == null || delivery.getMessage() == null) return;
        String recipientPlayerId = delivery.getRecipientPlayerId();
        // A null recipient is never widened into a transport broadcast.
        if (recipientPlayerId == null) return;

        String hostPlayerId = authority.getHostSession().getPlayerId();
        if (hostPlayerId.equals(recipientPlayerId)) {
            try {
                eventHandler.onHostAuthorityDelivery(delivery.getMessage());
            } catch (RuntimeException localDeliveryFailure) {
                // A local UI/router callback failure must not misattribute failure to a guest.
            }
            return;
        }

        String connectionId = null;
        PeerState recipient = null;
        for (Map.Entry<String, PeerState> entry : peersByConnection.entrySet()) {
            PeerState candidate = entry.getValue();
            if (candidate.session != null
                    && recipientPlayerId.equals(candidate.session.getPlayerId())
                    && authority.isCurrentSession(candidate.session)) {
                connectionId = entry.getKey();
                recipient = candidate;
                break;
            }
        }
        // A disconnected or not-yet-member player is not a routable recipient.
        if (recipient == null || connectionId == null) return;

        NetworkMessage authenticatedDelivery;
        try {
            authenticatedDelivery = LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedDelivery(
                    delivery.getMessage(), recipient.session.getIntegrityKey(),
                    hostTransportPlayerId, recipientPlayerId);
        } catch (RuntimeException invalidDelivery) {
            addFailedConnection(failedConnections, connectionId);
            return;
        }

        boolean sent = false;
        try {
            sent = connections.sendToConnectionId(connectionId, authenticatedDelivery);
        } catch (RuntimeException transportFailure) {
            sent = false;
        }
        if (!sent) addFailedConnection(failedConnections, connectionId);
    }

    private static void addFailedConnection(List<String> failedConnections, String connectionId) {
        if (!failedConnections.contains(connectionId)) failedConnections.add(connectionId);
    }

    private void rejectFailedDeliveryPeers(List<String> failedConnections) {
        for (String failedConnection : failedConnections) {
            rejectPeer(failedConnection, "LOCAL_ROOM_AUTHORITY_DELIVERY_FAILED");
        }
    }

    private void handlePeerDisconnected(String connectionId, String transportPlayerId) {
        PeerState state = peersByConnection.get(connectionId);
        if (state == null) return;
        if (!state.transportPlayerId.equals(transportPlayerId)) {
            rejectPeer(connectionId, "LOCAL_ROOM_PEER_DISCONNECT_ID_MISMATCH");
            return;
        }
        peersByConnection.remove(connectionId);
        if (state.session == null) {
            authority.cancelPeerAuthentication(state.challenge);
            eventHandler.onPeerDisconnected(connectionId, state.transportPlayerId, null, null);
            return;
        }
        LocalRoomAuthority.Result result = authority.disconnect(state.session);
        dispatchAuthorityDeliveries(result);
        eventHandler.onPeerDisconnected(connectionId, state.transportPlayerId, state.session, result);
    }

    private void rejectPeer(String connectionId, String reason) {
        PeerState state = peersByConnection.remove(connectionId);
        if (state != null) {
            if (state.session == null) {
                authority.cancelPeerAuthentication(state.challenge);
            } else {
                LocalRoomAuthority.Result result = authority.disconnect(state.session);
                dispatchAuthorityDeliveries(result);
                eventHandler.onPeerDisconnected(
                        connectionId, state.transportPlayerId, state.session, result);
            }
            notifyRejected(connectionId, state.transportPlayerId, reason);
        } else {
            notifyRejected(connectionId, null, reason);
        }
        if (connectionId != null) connections.disconnectPeerConnectionId(connectionId);
    }

    private void rejectTransportOnly(String connectionId, String transportPlayerId, String reason) {
        notifyRejected(connectionId, transportPlayerId, reason);
        if (connectionId != null) connections.disconnectPeerConnectionId(connectionId);
    }

    private void notifyRejected(String connectionId, String transportPlayerId, String reason) {
        try {
            eventHandler.onPeerRejected(connectionId, transportPlayerId, reason);
        } catch (RuntimeException ignored) {
            // Rejection must not crash the render loop.
        }
    }

    /** Closes all owned sockets and authority sessions. Must be called on the SPD game/render thread. */
    @Override
    public void close() {
        if (!dispatcher.isOnGameThread()) {
            throw new IllegalStateException("LOCAL_ROOM_PEER_CLOSE_WRONG_THREAD");
        }
        if (closed) return;
        closed = true;
        for (String connectionId : new ArrayList<>(peersByConnection.keySet())) {
            rejectPeer(connectionId, "LOCAL_ROOM_PEER_ADAPTER_CLOSED");
        }
    }

    public int getPeerCount() {
        if (!dispatcher.isOnGameThread()) {
            throw new IllegalStateException("LOCAL_ROOM_PEER_QUERY_WRONG_THREAD");
        }
        return peersByConnection.size();
    }

    private static boolean isConnectionId(String value) {
        return value != null && value.matches("[A-Za-z0-9._~-]{1,80}");
    }

    private static boolean isTransportId(String value) {
        return isConnectionId(value);
    }
}
