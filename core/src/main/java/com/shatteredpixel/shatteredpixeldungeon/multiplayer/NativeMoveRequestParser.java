package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.util.HashSet;
import java.util.Set;

/**
 * Strict parser for the authenticated Native MOVE request envelope.
 *
 * <p>The player identity is derived from the current authority Session, never from payload data.
 * This parser validates only the signed request and its captured world identity; it does not
 * acquire a room lease, schedule an Actor, mutate SPD state, or imply that MOVE is enabled.</p>
 */
final class NativeMoveRequestParser {

    private static final long MAX_SAFE_INTEGER = 9007199254740991L;
    private static final int MAX_PAYLOAD_LENGTH = 4096;
    private static final int MAX_IDENTIFIER_LENGTH = 128;
    private static final Set<String> PAYLOAD_FIELDS = new HashSet<>();

    static {
        PAYLOAD_FIELDS.add("expectedSeed");
        PAYLOAD_FIELDS.add("expectedLevelSeed");
        PAYLOAD_FIELDS.add("expectedDepth");
        PAYLOAD_FIELDS.add("expectedBranch");
        PAYLOAD_FIELDS.add("expectedPublisherId");
        PAYLOAD_FIELDS.add("expectedPublisherTerm");
        PAYLOAD_FIELDS.add("fromPosition");
        PAYLOAD_FIELDS.add("targetPosition");
    }

    private NativeMoveRequestParser() {
    }

    /**
     * Returns null unless the exact current Session, signed sender, contiguous world envelope,
     * and all Native world identity fields agree. expectedLevelSeed must come from the host's
     * current Dungeon.seedCurDepth(), not from the request itself.
     */
    static NativeMoveTransaction.Request parse(
            LocalRoomAuthority authority,
            LocalRoomAuthority.Session principal,
            NetworkMessage message,
            LocalRoomAuthority.WorldState world,
            Long expectedLevelSeed) {

        if (authority == null || principal == null || !authority.isCurrentSession(principal)
                || message == null || message.messageType != MessageType.NATIVE_MOVE_REQUEST
                || !NetworkMessage.PROTOCOL_VERSION.equals(message.protocolVersion)
                || message.requestId == null || message.requestId.trim().isEmpty()
                || message.requestId.length() > MAX_IDENTIFIER_LENGTH
                || !principal.getPlayerId().equals(message.senderId)
                || message.sequence < 0L || message.sequence >= MAX_SAFE_INTEGER
                || expectedLevelSeed == null
                || world == null || !world.completeSnapshot || world.transitionPending
                || world.depth < 1 || world.branch != 0 || world.sequence != message.sequence
                || !world.publisherReady || !isIdentifier(world.publisherPlayerId)
                || world.publisherTerm < 0L || world.publisherTerm > MAX_SAFE_INTEGER) {
            return null;
        }

        if (message.payloadJson == null || message.payloadJson.trim().isEmpty()
                || message.payloadJson.length() > MAX_PAYLOAD_LENGTH) return null;

        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            if (!hasExactFields(payload)) return null;

            Long seed = integer(payload.get("expectedSeed"));
            Long levelSeed = integer(payload.get("expectedLevelSeed"));
            Long depth = integer(payload.get("expectedDepth"));
            Long branch = integer(payload.get("expectedBranch"));
            Long publisherTerm = integer(payload.get("expectedPublisherTerm"));
            Long from = integer(payload.get("fromPosition"));
            Long target = integer(payload.get("targetPosition"));
            JsonValue publisherValue = payload.get("expectedPublisherId");

            if (seed == null || levelSeed == null || depth == null || branch == null
                    || publisherTerm == null || from == null || target == null
                    || publisherValue == null || !publisherValue.isString()) {
                return null;
            }

            String publisherId = publisherValue.asString();
            if (!isIdentifier(publisherId)
                    || seed < 0L || seed > MAX_SAFE_INTEGER
                    || levelSeed.longValue() != expectedLevelSeed
                    || depth.longValue() != world.depth
                    || branch.longValue() != world.branch
                    || publisherTerm.longValue() != world.publisherTerm
                    || !world.publisherPlayerId.equals(publisherId)
                    || seed.longValue() != world.seed
                    || from < 0L || from > Integer.MAX_VALUE
                    || target < 0L || target > Integer.MAX_VALUE
                    || from.longValue() == target.longValue()) {
                return null;
            }

            NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                    principal.getPlayerId(), message.requestId, seed, levelSeed,
                    message.sequence, depth.intValue(), branch.intValue(),
                    publisherId, publisherTerm, from.intValue(), target.intValue());
            return request.isValid() ? request : null;
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static boolean hasExactFields(JsonValue payload) {
        if (payload == null || !payload.isObject()) return false;
        Set<String> seen = new HashSet<>();
        int count = 0;
        for (JsonValue field = payload.child; field != null; field = field.next) {
            count++;
            if (count > PAYLOAD_FIELDS.size() || field.name == null
                    || !PAYLOAD_FIELDS.contains(field.name) || !seen.add(field.name)) {
                return false;
            }
        }
        return count == PAYLOAD_FIELDS.size() && seen.size() == PAYLOAD_FIELDS.size();
    }

    private static Long integer(JsonValue value) {
        // Protocol identity/index fields must be JSON integer tokens. Do not convert a decimal
        // or exponent token through double: values such as 444.00000000000001 can round to 444.
        if (value == null || !value.isLong()) return null;
        long numeric = value.asLong();
        if (numeric < -MAX_SAFE_INTEGER || numeric > MAX_SAFE_INTEGER) return null;
        return Long.valueOf(numeric);
    }

    private static boolean isIdentifier(String value) {
        return value != null && !value.trim().isEmpty()
                && value.length() <= MAX_IDENTIFIER_LENGTH;
    }
}