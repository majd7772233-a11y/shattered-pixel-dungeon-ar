package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import java.util.Arrays;

/**
 * Guest-side local-room authentication state. The invitation ticket is retained only until the
 * host proves acceptance; commands and deliveries are usable only after that transition.
 */
public final class LocalRoomPeerClientSession implements AutoCloseable {

    public enum State {
        WAITING_FOR_CHALLENGE,
        AWAITING_ACCEPTANCE,
        AUTHENTICATED,
        CLOSED
    }

    private final String expectedHostTransportPlayerId;
    private final String guestTransportPlayerId;
    private char[] invitationTicket;
    private LocalRoomAuthority.InviteChallenge challenge;
    private String assignedPlayerId;
    private byte[] sessionKey;
    private State state = State.WAITING_FOR_CHALLENGE;

    public LocalRoomPeerClientSession(String expectedHostTransportPlayerId,
                                      String guestTransportPlayerId,
                                      String invitationTicket) {
        if (!isTransportId(expectedHostTransportPlayerId)) {
            throw new IllegalArgumentException("ROOM_HOST_TRANSPORT_ID_INVALID");
        }
        if (!isTransportId(guestTransportPlayerId)) {
            throw new IllegalArgumentException("ROOM_GUEST_TRANSPORT_ID_INVALID");
        }
        if (invitationTicket == null || !invitationTicket.matches("[A-Za-z0-9_-]{40,128}")) {
            throw new IllegalArgumentException("ROOM_INVITATION_TICKET_INVALID");
        }
        this.expectedHostTransportPlayerId = expectedHostTransportPlayerId;
        this.guestTransportPlayerId = guestTransportPlayerId;
        this.invitationTicket = invitationTicket.toCharArray();
    }

    public synchronized State getState() {
        return state;
    }

    public synchronized boolean isAuthenticated() {
        return state == State.AUTHENTICATED && sessionKey != null && assignedPlayerId != null;
    }

    public synchronized String getAssignedPlayerId() {
        return isAuthenticated() ? assignedPlayerId : null;
    }

    /** Returns the proof response only for a challenge from the configured host transport ID. */
    public synchronized NetworkMessage respondToChallenge(NetworkMessage message) {
        if (state != State.WAITING_FOR_CHALLENGE) return null;
        LocalRoomAuthority.InviteChallenge parsed =
                LocalRoomPeerAuthenticationProtocol.parseChallengeMessage(
                        message, expectedHostTransportPlayerId);
        if (parsed == null) return null;
        try {
            NetworkMessage proof = LocalRoomPeerAuthenticationProtocol.createProofMessage(
                    parsed, new String(invitationTicket), guestTransportPlayerId);
            challenge = parsed;
            state = State.AWAITING_ACCEPTANCE;
            return proof;
        } catch (RuntimeException invalidChallenge) {
            close();
            return null;
        }
    }

    /** Verifies the host acceptance before retaining the assigned identity and derived key. */
    public synchronized boolean acceptAcceptance(NetworkMessage message) {
        if (state != State.AWAITING_ACCEPTANCE || challenge == null || invitationTicket == null) {
            return false;
        }
        String ticket = new String(invitationTicket);
        String playerId = LocalRoomPeerAuthenticationProtocol.parseAcceptedMessage(
                message, challenge, expectedHostTransportPlayerId, ticket);
        if (playerId == null) {
            close();
            return false;
        }
        try {
            byte[] derivedKey = LocalRoomAuthority.deriveInvitationSessionKey(ticket, challenge);
            if (derivedKey == null || derivedKey.length < 32) {
                close();
                return false;
            }
            assignedPlayerId = playerId;
            sessionKey = derivedKey;
            Arrays.fill(invitationTicket, '\0');
            invitationTicket = null;
            challenge = null;
            state = State.AUTHENTICATED;
            return true;
        } catch (RuntimeException invalidAcceptance) {
            close();
            return false;
        }
    }

    /** Assigns the authority-owned player identity before signing the command for transport. */
    public synchronized NetworkMessage wrapCommand(NetworkMessage command) {
        if (!isAuthenticated()) throw new IllegalStateException("ROOM_GUEST_NOT_AUTHENTICATED");
        if (command == null || !RoomAuthorityProtocol.isClientCommand(command.messageType)) {
            throw new IllegalArgumentException("ROOM_AUTH_COMMAND_REQUIRED");
        }
        NetworkMessage signedCommand = NetworkMessage.parseJson(command.toJson());
        if (signedCommand.messageType != command.messageType) {
            throw new IllegalArgumentException("ROOM_AUTH_COMMAND_INVALID");
        }
        signedCommand.senderId = assignedPlayerId;
        return LocalRoomPeerAuthenticationProtocol.wrapAuthenticatedCommand(
                signedCommand, sessionKey, guestTransportPlayerId);
    }

    /** Returns only a host-authenticated delivery addressed to this exact guest identity. */
    public synchronized NetworkMessage unwrapDelivery(NetworkMessage frame) {
        if (!isAuthenticated()) return null;
        return LocalRoomPeerAuthenticationProtocol.unwrapAuthenticatedDelivery(
                frame, expectedHostTransportPlayerId, assignedPlayerId, sessionKey);
    }

    @Override
    public synchronized void close() {
        if (state == State.CLOSED) return;
        if (invitationTicket != null) {
            Arrays.fill(invitationTicket, '\0');
            invitationTicket = null;
        }
        if (sessionKey != null) {
            Arrays.fill(sessionKey, (byte) 0);
            sessionKey = null;
        }
        challenge = null;
        assignedPlayerId = null;
        state = State.CLOSED;
    }

    private static boolean isTransportId(String value) {
        return value != null && value.matches("[A-Za-z0-9._~-]{1,80}");
    }
}
