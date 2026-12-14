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
    private char[] resumeCredential;
    private char[] pendingResumeCredential;
    private final String resumePlayerId;
    private LocalRoomAuthority.InviteChallenge challenge;
    private String assignedPlayerId;
    private byte[] sessionKey;
    private State state = State.WAITING_FOR_CHALLENGE;

    public LocalRoomPeerClientSession(String expectedHostTransportPlayerId,
                                      String guestTransportPlayerId,
                                      String invitationTicket) {
        this(expectedHostTransportPlayerId, guestTransportPlayerId,
                invitationTicket, null, null);
    }

    /** Creates a lobby-resume session bound to the prior authority-assigned player ID. */
    public LocalRoomPeerClientSession(String expectedHostTransportPlayerId,
                                      String guestTransportPlayerId,
                                      String resumePlayerId, String resumeCredential) {
        this(expectedHostTransportPlayerId, guestTransportPlayerId,
                null, resumePlayerId, resumeCredential);
    }

    private LocalRoomPeerClientSession(String expectedHostTransportPlayerId,
                                       String guestTransportPlayerId,
                                       String invitationTicket, String resumePlayerId,
                                       String resumeCredential) {
        if (!isTransportId(expectedHostTransportPlayerId)) {
            throw new IllegalArgumentException("ROOM_HOST_TRANSPORT_ID_INVALID");
        }
        if (!isTransportId(guestTransportPlayerId)) {
            throw new IllegalArgumentException("ROOM_GUEST_TRANSPORT_ID_INVALID");
        }
        boolean invitation = invitationTicket != null
                && invitationTicket.matches("[A-Za-z0-9_-]{40,128}")
                && resumePlayerId == null && resumeCredential == null;
        boolean resume = invitationTicket == null
                && resumePlayerId != null && resumePlayerId.matches("[A-Za-z0-9._~-]{1,128}")
                && resumeCredential != null && resumeCredential.matches("[A-Za-z0-9_-]{43}");
        if (!invitation && !resume) throw new IllegalArgumentException("ROOM_GUEST_CREDENTIAL_INVALID");
        this.expectedHostTransportPlayerId = expectedHostTransportPlayerId;
        this.guestTransportPlayerId = guestTransportPlayerId;
        this.invitationTicket = invitation ? invitationTicket.toCharArray() : null;
        this.resumePlayerId = resume ? resumePlayerId : null;
        this.resumeCredential = resume ? resumeCredential.toCharArray() : null;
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
            NetworkMessage proof = resumeCredential != null
                    ? LocalRoomPeerAuthenticationProtocol.createResumeProofMessage(
                            parsed, new String(resumeCredential), resumePlayerId, guestTransportPlayerId)
                    : LocalRoomPeerAuthenticationProtocol.createProofMessage(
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
        if (state != State.AWAITING_ACCEPTANCE || challenge == null
                || (invitationTicket == null && resumeCredential == null)) return false;

        boolean resuming = resumeCredential != null;
        String credential = new String(resuming ? resumeCredential : invitationTicket);
        String playerId = resuming
                ? LocalRoomPeerAuthenticationProtocol.parseResumeAcceptedMessage(
                        message, challenge, expectedHostTransportPlayerId, credential, resumePlayerId)
                : LocalRoomPeerAuthenticationProtocol.parseAcceptedMessage(
                        message, challenge, expectedHostTransportPlayerId, credential);
        if (playerId == null) {
            close();
            return false;
        }
        byte[] derivedKey = null;
        try {
            derivedKey = resuming
                    ? LocalRoomAuthority.deriveResumeSessionKey(credential, resumePlayerId, challenge)
                    : LocalRoomAuthority.deriveInvitationSessionKey(credential, challenge);
            if (derivedKey == null || derivedKey.length < 32) {
                close();
                return false;
            }
            String rotatedCredential = LocalRoomAuthority.derivePendingResumeCredential(
                    derivedKey, playerId, challenge);
            assignedPlayerId = playerId;
            sessionKey = derivedKey;
            pendingResumeCredential = rotatedCredential.toCharArray();
            if (invitationTicket != null) {
                Arrays.fill(invitationTicket, '\0');
                invitationTicket = null;
            }
            challenge = null;
            state = State.AUTHENTICATED;
            return true;
        } catch (RuntimeException invalidAcceptance) {
            if (derivedKey != null) Arrays.fill(derivedKey, (byte) 0);
            close();
            return false;
        }
    }

    /** Next credential to persist only after this member's JOIN_ROOM is acknowledged. */
    public synchronized String getPendingResumeCredential() {
        return isAuthenticated() && pendingResumeCredential != null
                ? new String(pendingResumeCredential) : null;
    }

    /** Commits local token rotation after authoritative room membership confirms JOIN_ROOM. */
    public synchronized boolean commitResumeCredential() {
        if (!isAuthenticated() || pendingResumeCredential == null) return false;
        if (resumeCredential != null) Arrays.fill(resumeCredential, '\0');
        resumeCredential = pendingResumeCredential;
        pendingResumeCredential = null;
        return true;
    }

    /** Retains the committed lobby-resume token for an unexpected transport reconnect. */
    public synchronized String getResumeCredential() {
        return isAuthenticated() && resumeCredential != null ? new String(resumeCredential) : null;
    }

    /** Assigns the authority-owned player identity before signing the command for transport. */
    public synchronized NetworkMessage wrapCommand(NetworkMessage command) {
        if (!isAuthenticated()) throw new IllegalStateException("ROOM_GUEST_NOT_AUTHENTICATED");
        if (command == null || !RoomAuthorityProtocol.isAuthenticatedClientFrameCommand(command.messageType)) {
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
        if (resumeCredential != null) {
            Arrays.fill(resumeCredential, '\0');
            resumeCredential = null;
        }
        if (pendingResumeCredential != null) {
            Arrays.fill(pendingResumeCredential, '\0');
            pendingResumeCredential = null;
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
