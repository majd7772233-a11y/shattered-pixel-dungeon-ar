package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Strict local-transport wire codec for invitation authentication.
 *
 * The invitation ticket and derived integrity key never appear on the wire. The host-generated
 * connection ID is included in the challenge and checked by the receiving adapter against the
 * actual socket callback. This codec does not open sockets or make unauthenticated peers members.
 */
public final class LocalRoomPeerAuthenticationProtocol {

    private static final int MAX_FRAME_JSON_LENGTH = 65536;
    private static final int MAX_AUTH_TAG_LENGTH = 128;

    private LocalRoomPeerAuthenticationProtocol() {}

    public static final class Proof {
        private final LocalRoomAuthority.InviteChallenge challenge;
        private final String proof;
        private final String credentialType;
        private final String resumePlayerId;

        private Proof(LocalRoomAuthority.InviteChallenge challenge, String proof,
                      String credentialType, String resumePlayerId) {
            this.challenge = challenge;
            this.proof = proof;
            this.credentialType = credentialType;
            this.resumePlayerId = resumePlayerId;
        }

        public LocalRoomAuthority.InviteChallenge getChallenge() { return challenge; }
        public String getProof() { return proof; }
        public boolean isResumeAuthentication() { return "RESUME".equals(credentialType); }
        public String getResumePlayerId() { return resumePlayerId; }
    }

    public static NetworkMessage createChallengeMessage(
            LocalRoomAuthority.InviteChallenge challenge, String hostTransportPlayerId) {
        requireTransportPlayerId(hostTransportPlayerId);
        if (challenge == null) throw new IllegalArgumentException("ROOM_CHALLENGE_REQUIRED");
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("authorityId", challenge.getAuthorityId());
        payload.put("connectionId", challenge.getConnectionId());
        payload.put("challengeId", challenge.getChallengeId());
        payload.put("nonce", challenge.getNonce());
        NetworkMessage message = new NetworkMessage(MessageType.ROOM_AUTH_CHALLENGE, toJson(payload));
        message.senderId = hostTransportPlayerId;
        return message;
    }

    public static LocalRoomAuthority.InviteChallenge parseChallengeMessage(
            NetworkMessage message, String expectedHostTransportPlayerId) {
        if (!isControlEnvelope(message, MessageType.ROOM_AUTH_CHALLENGE)
                || !isTransportPlayerId(expectedHostTransportPlayerId)
                || !expectedHostTransportPlayerId.equals(message.senderId)) return null;
        JsonValue payload = parseExactObject(message.payloadJson,
                "authorityId", "connectionId", "challengeId", "nonce");
        if (payload == null) return null;
        try {
            return LocalRoomAuthority.InviteChallenge.fromWire(
                    payload.getString("authorityId"),
                    payload.getString("connectionId"),
                    payload.getString("challengeId"),
                    payload.getString("nonce"));
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    /** Builds a proof-only response. The invitation ticket itself is never serialized. */
    public static NetworkMessage createProofMessage(
            LocalRoomAuthority.InviteChallenge challenge, String invitationTicket,
            String guestTransportPlayerId) {
        requireTransportPlayerId(guestTransportPlayerId);
        if (challenge == null) throw new IllegalArgumentException("ROOM_CHALLENGE_REQUIRED");
        String proof = LocalRoomAuthority.createInvitationProof(invitationTicket, challenge);
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("authorityId", challenge.getAuthorityId());
        payload.put("connectionId", challenge.getConnectionId());
        payload.put("challengeId", challenge.getChallengeId());
        payload.put("nonce", challenge.getNonce());
        payload.put("proof", proof);
        NetworkMessage message = new NetworkMessage(MessageType.ROOM_AUTH_RESPONSE, toJson(payload));
        message.senderId = guestTransportPlayerId;
        return message;
    }

    /** Builds a challenge-bound resume proof; the resume credential itself is never serialized. */
    public static NetworkMessage createResumeProofMessage(
            LocalRoomAuthority.InviteChallenge challenge, String resumeCredential,
            String playerId, String guestTransportPlayerId) {
        requireTransportPlayerId(guestTransportPlayerId);
        if (challenge == null) throw new IllegalArgumentException("ROOM_CHALLENGE_REQUIRED");
        String proof = LocalRoomAuthority.createResumeProof(resumeCredential, playerId, challenge);
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("authorityId", challenge.getAuthorityId());
        payload.put("connectionId", challenge.getConnectionId());
        payload.put("challengeId", challenge.getChallengeId());
        payload.put("nonce", challenge.getNonce());
        payload.put("credentialType", "RESUME");
        payload.put("playerId", playerId);
        payload.put("proof", proof);
        NetworkMessage message = new NetworkMessage(MessageType.ROOM_AUTH_RESPONSE, toJson(payload));
        message.senderId = guestTransportPlayerId;
        return message;
    }

    /** The transport adapter supplies both IDs from its actual accepted socket callback. */
    public static Proof parseProofMessage(NetworkMessage message, String actualConnectionId,
                                          String expectedTransportPlayerId) {
        if (!isControlEnvelope(message, MessageType.ROOM_AUTH_RESPONSE)
                || !isTransportPlayerId(expectedTransportPlayerId)
                || !expectedTransportPlayerId.equals(message.senderId)
                || actualConnectionId == null || actualConnectionId.trim().isEmpty()) return null;
        JsonValue payload = parseExactObject(message.payloadJson,
                "authorityId", "connectionId", "challengeId", "nonce", "proof");
        String credentialType = "INVITATION";
        String resumePlayerId = null;
        if (payload == null) {
            payload = parseExactObject(message.payloadJson,
                    "authorityId", "connectionId", "challengeId", "nonce",
                    "credentialType", "playerId", "proof");
            if (payload == null) return null;
            try {
                if (!"RESUME".equals(payload.getString("credentialType"))) return null;
                resumePlayerId = payload.getString("playerId");
                if (resumePlayerId == null || !resumePlayerId.matches("[A-Za-z0-9._~-]{1,128}")) return null;
                credentialType = "RESUME";
            } catch (RuntimeException malformed) {
                return null;
            }
        }
        try {
            LocalRoomAuthority.InviteChallenge challenge = LocalRoomAuthority.InviteChallenge.fromWire(
                    payload.getString("authorityId"),
                    payload.getString("connectionId"),
                    payload.getString("challengeId"),
                    payload.getString("nonce"));
            String proof = payload.getString("proof");
            if (!actualConnectionId.equals(challenge.getConnectionId())
                    || proof == null || proof.length() < 40 || proof.length() > MAX_AUTH_TAG_LENGTH
                    || !proof.matches("[A-Za-z0-9_=-]+")) return null;
            return new Proof(challenge, proof, credentialType, resumePlayerId);
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    /** Sends the authority-assigned ID only inside an HMAC-authenticated acceptance envelope. */
    public static NetworkMessage createAcceptedMessage(LocalRoomAuthority.Session session,
                                                        LocalRoomAuthority.InviteChallenge challenge,
                                                        String hostTransportPlayerId) {
        requireTransportPlayerId(hostTransportPlayerId);
        if (session == null || challenge == null
                || session.getRole() != LocalRoomAuthority.Role.GUEST
                || !challenge.getConnectionId().equals(session.getConnectionId())) {
            throw new IllegalArgumentException("ROOM_AUTHENTICATED_SESSION_MISMATCH");
        }
        Map<String, String> acceptedPayload = new LinkedHashMap<>();
        acceptedPayload.put("authorityId", challenge.getAuthorityId());
        acceptedPayload.put("connectionId", challenge.getConnectionId());
        acceptedPayload.put("challengeId", challenge.getChallengeId());
        acceptedPayload.put("playerId", session.getPlayerId());
        NetworkMessage signedAcceptance = new NetworkMessage(
                MessageType.ROOM_AUTH_ACCEPTED, toJson(acceptedPayload));
        signedAcceptance.senderId = hostTransportPlayerId;

        Map<String, String> outerPayload = new LinkedHashMap<>();
        outerPayload.put("messageJson", signedAcceptance.toJson());
        outerPayload.put("authenticationTag",
                LocalRoomAuthority.createFrameAuthenticationTag(
                        session.getIntegrityKey(), signedAcceptance));
        NetworkMessage message = new NetworkMessage(
                MessageType.ROOM_AUTH_ACCEPTED, toJson(outerPayload));
        message.senderId = hostTransportPlayerId;
        return message;
    }

    /** Verifies the invitation-derived acceptance before trusting the authority-assigned ID. */
    public static String parseAcceptedMessage(NetworkMessage message,
                                              LocalRoomAuthority.InviteChallenge expectedChallenge,
                                              String expectedHostTransportPlayerId,
                                              String invitationTicket) {
        if (expectedChallenge == null || invitationTicket == null || invitationTicket.length() < 40) return null;
        byte[] sessionKey = LocalRoomAuthority.deriveInvitationSessionKey(invitationTicket, expectedChallenge);
        return parseAcceptedWithSessionKey(message, expectedChallenge, expectedHostTransportPlayerId,
                sessionKey, null);
    }

    /** Verifies a resume acceptance against the old credential and stable member identity. */
    public static String parseResumeAcceptedMessage(NetworkMessage message,
                                                    LocalRoomAuthority.InviteChallenge expectedChallenge,
                                                    String expectedHostTransportPlayerId,
                                                    String resumeCredential, String expectedPlayerId) {
        if (expectedChallenge == null || resumeCredential == null || expectedPlayerId == null
                || !expectedPlayerId.matches("[A-Za-z0-9._~-]{1,128}")) return null;
        try {
            byte[] sessionKey = LocalRoomAuthority.deriveResumeSessionKey(
                    resumeCredential, expectedPlayerId, expectedChallenge);
            return parseAcceptedWithSessionKey(message, expectedChallenge, expectedHostTransportPlayerId,
                    sessionKey, expectedPlayerId);
        } catch (RuntimeException malformedCredential) {
            return null;
        }
    }

    private static String parseAcceptedWithSessionKey(NetworkMessage message,
                                                       LocalRoomAuthority.InviteChallenge expectedChallenge,
                                                       String expectedHostTransportPlayerId,
                                                       byte[] sessionKey, String expectedPlayerId) {
        if (sessionKey == null) return null;
        try {
            if (sessionKey.length < 32 || !isControlEnvelope(message, MessageType.ROOM_AUTH_ACCEPTED)
                    || expectedChallenge == null || !isTransportPlayerId(expectedHostTransportPlayerId)
                    || !expectedHostTransportPlayerId.equals(message.senderId)) return null;
            JsonValue outerPayload = parseExactObject(message.payloadJson,
                    "messageJson", "authenticationTag");
            if (outerPayload == null) return null;
            String messageJson = outerPayload.getString("messageJson");
            String authenticationTag = outerPayload.getString("authenticationTag");
            if (messageJson == null || messageJson.length() > MAX_FRAME_JSON_LENGTH
                    || authenticationTag == null || authenticationTag.length() < 40
                    || authenticationTag.length() > MAX_AUTH_TAG_LENGTH
                    || !authenticationTag.matches("[A-Za-z0-9_=-]+")) return null;

            NetworkMessage signedAcceptance = NetworkMessage.parseJson(messageJson);
            if (!isControlEnvelope(signedAcceptance, MessageType.ROOM_AUTH_ACCEPTED)
                    || !expectedHostTransportPlayerId.equals(signedAcceptance.senderId)) return null;
            String expectedTag = LocalRoomAuthority.createFrameAuthenticationTag(sessionKey, signedAcceptance);
            if (!MessageDigest.isEqual(expectedTag.getBytes(StandardCharsets.US_ASCII),
                    authenticationTag.getBytes(StandardCharsets.US_ASCII))) return null;

            JsonValue payload = parseExactObject(signedAcceptance.payloadJson,
                    "authorityId", "connectionId", "challengeId", "playerId");
            if (payload == null) return null;
            String playerId = payload.getString("playerId");
            if (!expectedChallenge.getAuthorityId().equals(payload.getString("authorityId"))
                    || !expectedChallenge.getConnectionId().equals(payload.getString("connectionId"))
                    || !expectedChallenge.getChallengeId().equals(payload.getString("challengeId"))
                    || playerId == null || !playerId.matches("[A-Za-z0-9._~-]{1,128}")
                    || (expectedPlayerId != null && !expectedPlayerId.equals(playerId))) return null;
            return playerId;
        } catch (RuntimeException malformed) {
            return null;
        } finally {
            Arrays.fill(sessionKey, (byte) 0);
        }
    }

    /**
     * Wraps an authority command in an outer local-transport envelope. The outer sender remains
     * the transport HELLO claim solely for socket dispatch; the signed inner sender is the
     * authority-assigned Session player ID.
     */
    public static NetworkMessage wrapAuthenticatedCommand(NetworkMessage command, byte[] sessionKey,
                                                           String transportPlayerId) {
        requireTransportPlayerId(transportPlayerId);
        if (command == null || !RoomAuthorityProtocol.isAuthenticatedClientFrameCommand(command.messageType)) {
            throw new IllegalArgumentException("ROOM_AUTH_COMMAND_REQUIRED");
        }
        String tag = LocalRoomAuthority.createFrameAuthenticationTag(sessionKey, command);
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("messageJson", command.toJson());
        payload.put("authenticationTag", tag);
        NetworkMessage frame = new NetworkMessage(
                MessageType.ROOM_AUTHENTICATED_FRAME, toJson(payload));
        frame.senderId = transportPlayerId;
        return frame;
    }

    /**
     * Returns the inner command only when transport identity, socket binding, command type and
     * per-frame HMAC all match. A null result must be treated as a protocol rejection.
     */
    public static NetworkMessage unwrapAuthenticatedCommand(
            NetworkMessage frame, String actualConnectionId, String expectedTransportPlayerId,
            LocalRoomAuthority authority, LocalRoomAuthority.Session session) {
        if (!isControlEnvelope(frame, MessageType.ROOM_AUTHENTICATED_FRAME)
                || !isTransportPlayerId(expectedTransportPlayerId)
                || !expectedTransportPlayerId.equals(frame.senderId)
                || actualConnectionId == null || authority == null || session == null
                || !actualConnectionId.equals(session.getConnectionId())) return null;
        JsonValue payload = parseExactObject(frame.payloadJson, "messageJson", "authenticationTag");
        if (payload == null) return null;
        try {
            String messageJson = payload.getString("messageJson");
            String authenticationTag = payload.getString("authenticationTag");
            if (messageJson == null || messageJson.length() > MAX_FRAME_JSON_LENGTH
                    || authenticationTag == null || authenticationTag.length() < 40
                    || authenticationTag.length() > MAX_AUTH_TAG_LENGTH
                    || !authenticationTag.matches("[A-Za-z0-9_=-]+")) return null;
            NetworkMessage command = NetworkMessage.parseJson(messageJson);
            if (command.messageType == null
                    || !RoomAuthorityProtocol.isAuthenticatedClientFrameCommand(command.messageType)) return null;
            return authority.verifyAuthenticatedFrame(session, command, authenticationTag)
                    ? command : null;
        } catch (RuntimeException malformed) {
            return null;
        }
    }


    /**
     * Wraps one authority-authored message for exactly one authenticated guest. The recipient
     * identity is included in the signed inner envelope, so a valid delivery cannot be replayed
     * to another guest that happens to share the same authority key only by mistake.
     */
    public static NetworkMessage wrapAuthenticatedDelivery(NetworkMessage delivery, byte[] sessionKey,
                                                           String hostTransportPlayerId,
                                                           String recipientPlayerId) {
        requireTransportPlayerId(hostTransportPlayerId);
        if (recipientPlayerId == null || !recipientPlayerId.matches("[A-Za-z0-9._~-]{1,80}")) {
            throw new IllegalArgumentException("ROOM_DELIVERY_RECIPIENT_INVALID");
        }
        if (delivery == null || !RoomAuthorityProtocol.isAuthorityDelivery(delivery.messageType)) {
            throw new IllegalArgumentException("ROOM_AUTH_DELIVERY_TYPE_REQUIRED");
        }

        Map<String, String> signedPayload = new LinkedHashMap<>();
        signedPayload.put("recipientPlayerId", recipientPlayerId);
        signedPayload.put("messageJson", delivery.toJson());
        NetworkMessage signedDelivery = new NetworkMessage(
                MessageType.ROOM_AUTHENTICATED_DELIVERY, toJson(signedPayload));
        signedDelivery.senderId = hostTransportPlayerId;

        Map<String, String> outerPayload = new LinkedHashMap<>();
        outerPayload.put("messageJson", signedDelivery.toJson());
        outerPayload.put("authenticationTag",
                LocalRoomAuthority.createFrameAuthenticationTag(sessionKey, signedDelivery));
        NetworkMessage frame = new NetworkMessage(
                MessageType.ROOM_AUTHENTICATED_DELIVERY, toJson(outerPayload));
        frame.senderId = hostTransportPlayerId;
        return frame;
    }

    /**
     * Verifies host transport identity, the signed recipient binding and the authority message
     * allowlist before exposing an inner message to MultiplayerManager/MessageRouter.
     */
    public static NetworkMessage unwrapAuthenticatedDelivery(
            NetworkMessage frame, String expectedHostTransportPlayerId,
            String expectedRecipientPlayerId, byte[] sessionKey) {
        if (!isControlEnvelope(frame, MessageType.ROOM_AUTHENTICATED_DELIVERY)
                || !isTransportPlayerId(expectedHostTransportPlayerId)
                || !expectedHostTransportPlayerId.equals(frame.senderId)
                || expectedRecipientPlayerId == null
                || !expectedRecipientPlayerId.matches("[A-Za-z0-9._~-]{1,80}")) return null;

        JsonValue outerPayload = parseExactObject(frame.payloadJson,
                "messageJson", "authenticationTag");
        if (outerPayload == null) return null;
        try {
            String messageJson = outerPayload.getString("messageJson");
            String authenticationTag = outerPayload.getString("authenticationTag");
            if (messageJson == null || messageJson.length() > MAX_FRAME_JSON_LENGTH
                    || authenticationTag == null || authenticationTag.length() < 40
                    || authenticationTag.length() > MAX_AUTH_TAG_LENGTH
                    || !authenticationTag.matches("[A-Za-z0-9_=-]+")) return null;

            NetworkMessage signedDelivery = NetworkMessage.parseJson(messageJson);
            if (!isControlEnvelope(signedDelivery, MessageType.ROOM_AUTHENTICATED_DELIVERY)
                    || !expectedHostTransportPlayerId.equals(signedDelivery.senderId)) return null;
            String expectedTag = LocalRoomAuthority.createFrameAuthenticationTag(
                    sessionKey, signedDelivery);
            if (!MessageDigest.isEqual(
                    expectedTag.getBytes(StandardCharsets.US_ASCII),
                    authenticationTag.getBytes(StandardCharsets.US_ASCII))) return null;

            JsonValue signedPayload = parseExactObject(signedDelivery.payloadJson,
                    "recipientPlayerId", "messageJson");
            if (signedPayload == null
                    || !expectedRecipientPlayerId.equals(signedPayload.getString("recipientPlayerId"))) {
                return null;
            }
            String deliveryJson = signedPayload.getString("messageJson");
            if (deliveryJson == null || deliveryJson.length() > MAX_FRAME_JSON_LENGTH) return null;
            NetworkMessage delivery = NetworkMessage.parseJson(deliveryJson);
            if (delivery.messageType == null
                    || !RoomAuthorityProtocol.isAuthorityDelivery(delivery.messageType)) return null;
            return delivery;
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static boolean isControlEnvelope(NetworkMessage message, MessageType expectedType) {
        return message != null && message.messageType == expectedType
                && NetworkMessage.PROTOCOL_VERSION.equals(message.protocolVersion)
                && message.requestId == null && message.sequence == 0L;
    }

    private static JsonValue parseExactObject(String json, String... expectedNames) {
        if (json == null || json.isEmpty() || json.length() > MAX_FRAME_JSON_LENGTH) return null;
        try {
            JsonValue value = new JsonReader().parse(json);
            if (value == null || !value.isObject()) return null;
            boolean[] seen = new boolean[expectedNames.length];
            int count = 0;
            for (JsonValue child = value.child; child != null; child = child.next) {
                count++;
                int index = -1;
                for (int i = 0; i < expectedNames.length; i++) {
                    if (expectedNames[i].equals(child.name)) {
                        index = i;
                        break;
                    }
                }
                if (index < 0 || seen[index] || !child.isString()) return null;
                seen[index] = true;
            }
            if (count != expectedNames.length) return null;
            for (boolean present : seen) if (!present) return null;
            return value;
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static String toJson(Map<String, String> values) {
        Json json = new Json();
        StringBuilder result = new StringBuilder("{");
        boolean first = true;
        for (Map.Entry<String, String> entry : values.entrySet()) {
            if (!first) result.append(',');
            first = false;
            result.append(json.toJson(entry.getKey())).append(':')
                    .append(json.toJson(entry.getValue()));
        }
        return result.append('}').toString();
    }

    private static void requireTransportPlayerId(String value) {
        if (!isTransportPlayerId(value)) throw new IllegalArgumentException("ROOM_TRANSPORT_PLAYER_ID_INVALID");
    }

    private static boolean isTransportPlayerId(String value) {
        return value != null && value.matches("[A-Za-z0-9._~-]{1,80}");
    }
}
