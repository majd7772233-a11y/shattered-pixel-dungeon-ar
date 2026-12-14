package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import java.util.HashSet;
import java.util.Set;

/**
 * Wire and world-state contract for the first authenticated Native MOVE transaction.
 *
 * This class validates the committed result envelope; it does not execute movement or claim
 * that a world mutation is rollback-safe. A Native port must perform the real SPD action on the
 * authenticated actor, restore every changed native object on failure, and return a Commit only
 * after the action and its output have both been committed.
 *
 * The first vertical slice deliberately permits exactly one PLAYER_MOVED event. Any move that
 * also changes traps, plants, terrain, heaps, level transitions, or other world state must remain
 * rejected until that additional state has a complete authoritative event/snapshot contract.
 */
public final class NativeMoveTransaction {

    static final long MAX_SAFE_INTEGER = 9007199254740991L;
    static final int MAX_REQUEST_ID_LENGTH = 128;
    private static final int MAX_RESULT_JSON_LENGTH = 65536;
    private static final int MAX_SNAPSHOT_JSON_LENGTH = 16 * 1024 * 1024;
    private static final int MAX_COOP_PLAYERS = 4;

    private NativeMoveTransaction() {
    }

    public static final class Request {
        public final String playerId;
        public final String requestId;
        public final long expectedSeed;
        /** Exact floor-generation seed, independent from the pinned run seed. */
        public final long expectedLevelSeed;
        private final boolean hasExpectedLevelSeed;
        public final long expectedSequence;
        public final int expectedDepth;
        public final int expectedBranch;
        public final String expectedPublisherId;
        public final long expectedPublisherTerm;
        public final int fromPosition;
        public final int targetPosition;

        /** Legacy construction remains source-compatible but cannot validate a Native snapshot. */
        public Request(String playerId, String requestId, long expectedSeed,
                       long expectedSequence, int expectedDepth, int expectedBranch,
                       String expectedPublisherId, long expectedPublisherTerm,
                       int fromPosition, int targetPosition) {
            this(playerId, requestId, expectedSeed, Long.MIN_VALUE, false, expectedSequence,
                    expectedDepth, expectedBranch, expectedPublisherId, expectedPublisherTerm,
                    fromPosition, targetPosition);
        }

        public Request(String playerId, String requestId, long expectedSeed,
                       long expectedLevelSeed, long expectedSequence,
                       int expectedDepth, int expectedBranch,
                       String expectedPublisherId, long expectedPublisherTerm,
                       int fromPosition, int targetPosition) {
            this(playerId, requestId, expectedSeed, expectedLevelSeed, true, expectedSequence,
                    expectedDepth, expectedBranch, expectedPublisherId, expectedPublisherTerm,
                    fromPosition, targetPosition);
        }

        private Request(String playerId, String requestId, long expectedSeed,
                        long expectedLevelSeed, boolean hasExpectedLevelSeed,
                        long expectedSequence, int expectedDepth, int expectedBranch,
                        String expectedPublisherId, long expectedPublisherTerm,
                        int fromPosition, int targetPosition) {
            this.playerId = playerId;
            this.requestId = requestId;
            this.expectedSeed = expectedSeed;
            this.expectedLevelSeed = expectedLevelSeed;
            this.hasExpectedLevelSeed = hasExpectedLevelSeed;
            this.expectedSequence = expectedSequence;
            this.expectedDepth = expectedDepth;
            this.expectedBranch = expectedBranch;
            this.expectedPublisherId = expectedPublisherId;
            this.expectedPublisherTerm = expectedPublisherTerm;
            this.fromPosition = fromPosition;
            this.targetPosition = targetPosition;
        }

        public boolean isValid() {
            return isIdentifier(playerId)
                    && requestId != null && !requestId.trim().isEmpty()
                    && requestId.length() <= MAX_REQUEST_ID_LENGTH
                    && hasExpectedLevelSeed
                    && expectedSequence >= 0L && expectedSequence < MAX_SAFE_INTEGER
                    && expectedDepth > 0 && expectedBranch >= 0
                    && isIdentifier(expectedPublisherId)
                    && expectedPublisherTerm >= 0L
                    && fromPosition >= 0 && targetPosition >= 0
                    && fromPosition != targetPosition;
        }
    }

    public static final class Commit {
        public final LocalRoomAuthority.WorldState worldAfter;
        public final NetworkMessage acceptedAction;
        public final NetworkMessage eventBatch;
        /** Complete post-action native world snapshot, at the exact committed sequence. */
        public final NetworkMessage postActionSnapshot;

        /** Compatibility constructor is intentionally non-committable without a snapshot. */
        public Commit(LocalRoomAuthority.WorldState worldAfter,
                      NetworkMessage acceptedAction, NetworkMessage eventBatch) {
            this(worldAfter, acceptedAction, eventBatch, null);
        }

        public Commit(LocalRoomAuthority.WorldState worldAfter,
                      NetworkMessage acceptedAction, NetworkMessage eventBatch,
                      NetworkMessage postActionSnapshot) {
            this.worldAfter = worldAfter;
            this.acceptedAction = acceptedAction;
            this.eventBatch = eventBatch;
            this.postActionSnapshot = postActionSnapshot;
        }

        /**
         * True only for a single, contiguous, authoritative PLAYER_MOVED commit that matches
         * the exact request, complete post-action snapshot and room Native world identity.
         */
        public boolean isValidFor(Request request) {
            if (request == null || !request.isValid() || worldAfter == null
                    || !worldAfter.completeSnapshot || !worldAfter.publisherReady
                    || worldAfter.transitionPending
                    || worldAfter.seed != request.expectedSeed
                    || worldAfter.sequence != request.expectedSequence + 1L
                    || worldAfter.depth != request.expectedDepth
                    || worldAfter.branch != request.expectedBranch
                    || !request.expectedPublisherId.equals(worldAfter.publisherPlayerId)
                    || worldAfter.publisherTerm != request.expectedPublisherTerm) {
                return false;
            }
            if (!isServerMessage(acceptedAction, MessageType.ACTION_ACCEPTED)
                    || !request.requestId.equals(acceptedAction.requestId)
                    || acceptedAction.sequence != worldAfter.sequence) {
                return false;
            }
            if (!isServerMessage(eventBatch, MessageType.EVENT_BATCH)
                    || eventBatch.requestId != null
                    || eventBatch.sequence != worldAfter.sequence
                    || !isCompletePostActionSnapshot(postActionSnapshot, request, worldAfter)) {
                return false;
            }

            JsonValue accepted;
            JsonValue events;
            try {
                if (acceptedAction.payloadJson == null
                        || acceptedAction.payloadJson.length() > MAX_RESULT_JSON_LENGTH
                        || eventBatch.payloadJson == null
                        || eventBatch.payloadJson.length() > MAX_RESULT_JSON_LENGTH) {
                    return false;
                }
                accepted = new JsonReader().parse(acceptedAction.payloadJson);
                events = new JsonReader().parse(eventBatch.payloadJson);
            } catch (RuntimeException malformed) {
                return false;
            }

            if (accepted == null || !accepted.isObject()
                    || !hasString(accepted, "status", "ACCEPTED")
                    || !hasSafeInteger(accepted.get("sequence"), worldAfter.sequence)
                    || !hasString(accepted, "eventType", "PLAYER_MOVED")
                    || !matchesMoveAction(accepted.get("action"), request)) {
                return false;
            }
            if (events == null || !events.isArray() || events.size != 1) {
                return false;
            }

            JsonValue event = events.child;
            return event != null && event.isObject()
                    && hasSafeInteger(event.get("sequence"), worldAfter.sequence)
                    && hasString(event, "eventType", "PLAYER_MOVED")
                    && matchesMoveAction(event.get("action"), request);
        }
    }

    /**
     * A completeSnapshot flag alone is not evidence that a serializable post-action world was
     * produced. Require the actual server snapshot, exact world identity, complete Native Level
     * tile/object arrays, and the moved actor's post-position before accepting the commit.
     */
    private static boolean isCompletePostActionSnapshot(NetworkMessage snapshot,
                                                         Request request,
                                                         LocalRoomAuthority.WorldState world) {
        if (!isServerMessage(snapshot, MessageType.SNAPSHOT)
                || snapshot.sequence != world.sequence
                || snapshot.requestId == null || snapshot.requestId.trim().isEmpty()
                || snapshot.requestId.length() > MAX_REQUEST_ID_LENGTH
                || snapshot.payloadJson == null
                || snapshot.payloadJson.length() > MAX_SNAPSHOT_JSON_LENGTH) {
            return false;
        }

        try {
            JsonValue root = new JsonReader().parse(snapshot.payloadJson);
            if (root == null || !root.isObject()
                    || !hasSafeInteger(root.get("sequence"), world.sequence)
                    || !hasSafeInteger(root.get("seed"), request.expectedSeed)
                    || !hasSafeInteger(root.get("depth"), request.expectedDepth)
                    || !hasString(root, "gameMode", "COOP_DUNGEON")) {
                return false;
            }

            JsonValue level = root.get("level");
            JsonValue levelSeed = level == null ? null : level.get("seed");
            if (level == null || !level.isObject()
                    || !hasSafeInteger(level.get("depth"), request.expectedDepth)
                    || !hasSafeInteger(level.get("branch"), request.expectedBranch)
                    || !hasLongInteger(levelSeed, request.expectedLevelSeed)
                    || !SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot(
                            level.toJson(com.badlogic.gdx.utils.JsonWriter.OutputType.json),
                            request.expectedDepth, request.expectedLevelSeed)) {
                return false;
            }
            int width = integerValue(level.get("width"), -1);
            int height = integerValue(level.get("height"), -1);
            if (width < 8 || height < 8 || width > 100 || height > 100) return false;
            int levelSize = width * height;

            JsonValue players = root.get("players");
            if (players == null || !players.isArray()
                    || players.size < 2 || players.size > MAX_COOP_PLAYERS) return false;

            Set<String> seenPlayers = new HashSet<>();
            boolean movedPlayerFound = false;
            boolean publisherFound = false;
            for (JsonValue player = players.child; player != null; player = player.next) {
                if (!player.isObject()) return false;
                JsonValue idValue = player.get("player_id");
                JsonValue positionValue = player.get("pos");
                if (idValue == null || !idValue.isString()
                        || !isIdentifier(idValue.asString())
                        || !seenPlayers.add(idValue.asString())
                        || positionValue == null || !positionValue.isNumber()) {
                    return false;
                }
                double position = positionValue.asDouble();
                if (!Double.isFinite(position) || position != Math.rint(position)
                        || position < 0d || position >= levelSize) return false;

                if (request.playerId.equals(idValue.asString())) {
                    movedPlayerFound = position == request.targetPosition;
                    JsonValue lifeState = player.get("lifeState");
                    if (lifeState == null || !lifeState.isString()
                            || !"ALIVE".equals(lifeState.asString())) return false;
                }
                if (request.expectedPublisherId.equals(idValue.asString())) {
                    publisherFound = true;
                }
            }
            return movedPlayerFound && publisherFound;
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static int integerValue(JsonValue value, int fallback) {
        if (value == null || !value.isNumber()) return fallback;
        double number = value.asDouble();
        if (!Double.isFinite(number) || number != Math.floor(number)
                || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) return fallback;
        return (int) number;
    }
    private static boolean isServerMessage(NetworkMessage message, MessageType type) {
        return message != null
                && NetworkMessage.PROTOCOL_VERSION.equals(message.protocolVersion)
                && message.messageType == type
                && "SERVER".equals(message.senderId);
    }

    private static boolean matchesMoveAction(JsonValue action, Request request) {
        return action != null && action.isObject()
                && hasString(action, "playerId", request.playerId)
                && hasSafeInteger(action.get("fromPos"), request.fromPosition)
                && hasSafeInteger(action.get("pos"), request.targetPosition);
    }

    private static boolean hasString(JsonValue object, String name, String expected) {
        if (object == null || !object.isObject()) return false;
        JsonValue value = object.get(name);
        return value != null && value.isString() && expected.equals(value.asString());
    }

    private static boolean hasLongInteger(JsonValue value, long expected) {
        if (value == null || !value.isNumber()) return false;
        double number = value.asDouble();
        return Double.isFinite(number) && number == Math.rint(number)
                && value.asLong() == expected;
    }
    private static boolean hasSafeInteger(JsonValue value, long expected) {
        if (value == null || !value.isNumber()) return false;
        double number = value.asDouble();
        return Double.isFinite(number) && number >= 0d
                && number <= MAX_SAFE_INTEGER && number == Math.floor(number)
                && number == (double) expected;
    }

    private static boolean isIdentifier(String value) {
        return value != null && !value.trim().isEmpty() && value.length() <= MAX_REQUEST_ID_LENGTH;
    }
}
