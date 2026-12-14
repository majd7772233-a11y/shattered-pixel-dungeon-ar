package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Test;

import static org.junit.Assert.*;

public class NativeMoveTransactionTest {

    private static final String PLAYER = "guest-player-1";
    private static final String REQUEST = "move-request-1";
    private static final String PUBLISHER = "host-player";
    private static final long SEED = 987654321L;
    private static final long BEFORE_SEQUENCE = 40L;
    private static final long AFTER_SEQUENCE = 41L;
    private static final int DEPTH = 3;
    private static final int BRANCH = 0;
    private static final int FROM = 42;
    private static final int TO = 43;
    private static final long PUBLISHER_TERM = 2L;
    private static final long LEVEL_SEED = 444L;

    @Test
    public void nativeRoomAuthorityDefaultMoveCommitFailsClosed() {
        LocalRoomAuthority.NativeRoomAuthorityPort port =
                new LocalRoomAuthority.NativeRoomAuthorityPort() {
                    @Override public boolean isOnGameThread() { return true; }
                    @Override public LocalRoomAuthority.WorldState currentWorld() { return null; }
                    @Override public boolean supportsGameMode(String gameMode) { return false; }
                    @Override public boolean claimInitialPublisher(String hostPlayerId,
                            long expectedSeed, long expectedSequence) { return false; }
                    @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                            String playerId, String className, String heroStateJson,
                            long expectedSeed, long expectedSequence) { return null; }
                    @Override public boolean canStartMatch(String gameMode, long seed,
                            long sequence, java.util.List<LocalRoomAuthority.MemberView> roster) {
                        return false;
                    }
                    @Override public NetworkMessage buildCurrentSnapshotMessage() { return null; }
                    @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                            String playerId, long expectedSeed, long expectedSequence,
                            boolean inMatch) { return null; }
                    @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                            String disconnectedPlayerId, long expectedSeed, long expectedSequence,
                            long expectedPublisherTerm, boolean roomOwnerDisconnected,
                            boolean lobby, boolean inMatch) { return null; }
                };

        assertNull(port.commitMove(request()));
        assertFalse("The default local sequence commit must remain fail-closed",
                port.commitLocalNativeMoveSequence(BEFORE_SEQUENCE, AFTER_SEQUENCE));
    }

    @Test
    public void rejectsRequestWithoutPinnedFloorGenerationSeed() {
        NativeMoveTransaction.Request missingFloorSeed = new NativeMoveTransaction.Request(
                PLAYER, REQUEST, SEED, BEFORE_SEQUENCE, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, FROM, TO);
        assertFalse(missingFloorSeed.isValid());
    }
    @Test
    public void acceptsOnlyMatchingSingleEventNativeMoveCommit() {
        NativeMoveTransaction.Request request = request();
        NativeMoveTransaction.Commit commit = validCommit();

        assertTrue(request.isValid());
        assertTrue(commit.isValidFor(request));
    }

    @Test
    public void rejectsMissingOrMalformedRequestIdentityAndCoordinates() {
        assertFalse(new NativeMoveTransaction.Request(null, REQUEST, SEED, BEFORE_SEQUENCE,
                DEPTH, BRANCH, PUBLISHER, PUBLISHER_TERM, FROM, TO).isValid());
        assertFalse(new NativeMoveTransaction.Request(PLAYER, " ", SEED, BEFORE_SEQUENCE,
                DEPTH, BRANCH, PUBLISHER, PUBLISHER_TERM, FROM, TO).isValid());
        assertFalse(new NativeMoveTransaction.Request(PLAYER, REQUEST, SEED, BEFORE_SEQUENCE,
                DEPTH, BRANCH, PUBLISHER, PUBLISHER_TERM, FROM, FROM).isValid());
        assertFalse(new NativeMoveTransaction.Request(PLAYER, REQUEST, SEED, -1L,
                DEPTH, BRANCH, PUBLISHER, PUBLISHER_TERM, FROM, TO).isValid());
        assertFalse(new NativeMoveTransaction.Request(PLAYER, REQUEST, SEED, BEFORE_SEQUENCE,
                0, BRANCH, PUBLISHER, PUBLISHER_TERM, FROM, TO).isValid());
        assertFalse(new NativeMoveTransaction.Request(PLAYER, REQUEST, SEED, BEFORE_SEQUENCE,
                DEPTH, BRANCH, null, PUBLISHER_TERM, FROM, TO).isValid());
    }

    @Test
    public void rejectsCommitForDifferentRequestId() {
        NativeMoveTransaction.Request wrongRequest = new NativeMoveTransaction.Request(
                PLAYER, "different-request", SEED, LEVEL_SEED, BEFORE_SEQUENCE, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, FROM, TO);

        assertFalse(validCommit().isValidFor(wrongRequest));
    }

    @Test
    public void rejectsWrongAcceptedMessageTypeSenderOrSequence() {
        NativeMoveTransaction.Request request = request();
        NetworkMessage wrongType = acceptedMessage();
        wrongType.messageType = MessageType.ACK;
        assertFalse(validWithSnapshot(worldAfter(), wrongType, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongSender = acceptedMessage();
        wrongSender.senderId = PLAYER;
        assertFalse(validWithSnapshot(worldAfter(), wrongSender, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongSequence = acceptedMessage();
        wrongSequence.sequence = BEFORE_SEQUENCE;
        assertFalse(validWithSnapshot(worldAfter(), wrongSequence, eventBatch())
                .isValidFor(request));
    }

    @Test
    public void rejectsWrongActorOrMoveCoordinatesInAcceptedPayload() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongActor = acceptedMessageWithAction(
                "{\"playerId\":\"another-player\",\"fromPos\":42,\"pos\":43}");
        assertFalse(validWithSnapshot(worldAfter(), wrongActor, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongFrom = acceptedMessageWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":41,\"pos\":43}");
        assertFalse(validWithSnapshot(worldAfter(), wrongFrom, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongTo = acceptedMessageWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":44}");
        assertFalse(validWithSnapshot(worldAfter(), wrongTo, eventBatch())
                .isValidFor(request));
    }

    @Test
    public void rejectsMalformedOrUnacceptedActionReceipt() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage malformed = acceptedMessage();
        malformed.payloadJson = "{";
        assertFalse(validWithSnapshot(worldAfter(), malformed, eventBatch())
                .isValidFor(request));

        NetworkMessage rejected = acceptedMessage();
        rejected.payloadJson = "{\"status\":\"REJECTED\",\"sequence\":41,"
                + "\"eventType\":\"PLAYER_MOVED\",\"action\":{\"playerId\":\"guest-player-1\","
                + "\"fromPos\":42,\"pos\":43}}";
        assertFalse(validWithSnapshot(worldAfter(), rejected, eventBatch())
                .isValidFor(request));
    }

    @Test
    public void rejectsEventBatchWithWrongTypeSenderRequestOrSequence() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongType = eventBatch();
        wrongType.messageType = MessageType.SNAPSHOT;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), wrongType)
                .isValidFor(request));

        NetworkMessage wrongSender = eventBatch();
        wrongSender.senderId = PLAYER;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), wrongSender)
                .isValidFor(request));

        NetworkMessage correlated = eventBatch();
        correlated.requestId = REQUEST;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), correlated)
                .isValidFor(request));

        NetworkMessage wrongSequence = eventBatch();
        wrongSequence.sequence = BEFORE_SEQUENCE;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), wrongSequence)
                .isValidFor(request));
    }

    @Test
    public void rejectsMissingDuplicateOrNonMoveEvents() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage empty = eventBatch();
        empty.payloadJson = "[]";
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), empty)
                .isValidFor(request));

        NetworkMessage duplicate = eventBatch();
        duplicate.payloadJson = "[" + eventRow() + "," + eventRow() + "]";
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), duplicate)
                .isValidFor(request));

        NetworkMessage wrongType = eventBatch();
        wrongType.payloadJson = "[{\"sequence\":41,\"eventType\":\"PLAYER_DAMAGED\","
                + "\"action\":{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":43}}]";
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), wrongType)
                .isValidFor(request));
    }

    @Test
    public void rejectsEventBatchWithMismatchedActorOrCoordinates() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongActor = eventBatchWithAction(
                "{\"playerId\":\"another-player\",\"fromPos\":42,\"pos\":43}");
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), wrongActor)
                .isValidFor(request));

        NetworkMessage wrongCoordinates = eventBatchWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":99}");
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), wrongCoordinates)
                .isValidFor(request));
    }

    @Test
    public void rejectsWorldIdentitySequenceAndPublisherDrift() {
        NativeMoveTransaction.Request request = request();

        assertFalse(validWithSnapshot(
                new LocalRoomAuthority.WorldState(SEED + 1, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(validWithSnapshot(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH + 1, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(validWithSnapshot(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, "other-publisher", PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(validWithSnapshot(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM + 1, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(validWithSnapshot(
                new LocalRoomAuthority.WorldState(SEED, BEFORE_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(validWithSnapshot(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        false, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(validWithSnapshot(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, false, true),
                acceptedMessage(), eventBatch()).isValidFor(request));
    }

    @Test
    public void rejectsCommitWithoutActualPostActionSnapshot() {
        NativeMoveTransaction.Commit missingSnapshot =
                new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), eventBatch());
        assertFalse(missingSnapshot.isValidFor(request()));
    }

    @Test
    public void rejectsSnapshotWithWrongTypeSenderSequenceOrCorrelation() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongType = postActionSnapshot();
        wrongType.messageType = MessageType.EVENT_BATCH;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), wrongType)
                .isValidFor(request));

        NetworkMessage wrongSender = postActionSnapshot();
        wrongSender.senderId = PLAYER;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), wrongSender)
                .isValidFor(request));

        NetworkMessage wrongSequence = postActionSnapshot();
        wrongSequence.sequence = BEFORE_SEQUENCE;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), wrongSequence)
                .isValidFor(request));

        NetworkMessage missingRequestId = postActionSnapshot();
        missingRequestId.requestId = null;
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), missingRequestId)
                .isValidFor(request));

        NetworkMessage malformed = postActionSnapshot();
        malformed.payloadJson = "{";
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), malformed)
                .isValidFor(request));
    }

    @Test
    public void rejectsSnapshotWithWorldIdentityOrIncompleteLevelDrift() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongRunSeed = postActionSnapshot();
        wrongRunSeed.payloadJson = snapshotPayload(SEED + 1, DEPTH, completeLevelJson(true), validPlayersJson());
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), wrongRunSeed)
                .isValidFor(request));

        NetworkMessage wrongSnapshotDepth = postActionSnapshot();
        wrongSnapshotDepth.payloadJson = snapshotPayload(SEED, DEPTH + 1, completeLevelJson(true), validPlayersJson());
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), wrongSnapshotDepth)
                .isValidFor(request));

        NetworkMessage incompleteTiles = postActionSnapshot();
        incompleteTiles.payloadJson = snapshotPayload(SEED, DEPTH, completeLevelJson(false), validPlayersJson());
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), incompleteTiles)
                .isValidFor(request));
    }

    @Test
    public void rejectsSnapshotWithDifferentFloorSeedOrUnsupportedGameMode() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongFloorSeed = postActionSnapshot();
        wrongFloorSeed.payloadJson = snapshotPayload(SEED, DEPTH,
                completeLevelJson(true, LEVEL_SEED + 1L), validPlayersJson());
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), wrongFloorSeed)
                .isValidFor(request));

        NetworkMessage unsupportedMode = postActionSnapshot();
        unsupportedMode.payloadJson = unsupportedGameModePayload();
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), unsupportedMode)
                .isValidFor(request));
    }

    @Test
    public void rejectsSnapshotUnlessMoverAndPublisherAppearAtAuthoritativePositions() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage staleMover = postActionSnapshot();
        staleMover.payloadJson = snapshotPayload(SEED, DEPTH, completeLevelJson(true),
                "[{\"player_id\":\"host-player\",\"pos\":10,\"lifeState\":\"ALIVE\"},"
                        + "{\"player_id\":\"guest-player-1\",\"pos\":42,\"lifeState\":\"ALIVE\"}]");
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), staleMover)
                .isValidFor(request));

        NetworkMessage missingMover = postActionSnapshot();
        missingMover.payloadJson = snapshotPayload(SEED, DEPTH, completeLevelJson(true),
                "[{\"player_id\":\"host-player\",\"pos\":10,\"lifeState\":\"ALIVE\"}]");
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), missingMover)
                .isValidFor(request));

        NetworkMessage missingPublisher = postActionSnapshot();
        missingPublisher.payloadJson = snapshotPayload(SEED, DEPTH, completeLevelJson(true),
                "[{\"player_id\":\"guest-player-1\",\"pos\":43,\"lifeState\":\"ALIVE\"}]");
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), missingPublisher)
                .isValidFor(request));

        NetworkMessage duplicatePlayer = postActionSnapshot();
        duplicatePlayer.payloadJson = snapshotPayload(SEED, DEPTH, completeLevelJson(true),
                "[{\"player_id\":\"host-player\",\"pos\":10,\"lifeState\":\"ALIVE\"},"
                        + "{\"player_id\":\"guest-player-1\",\"pos\":43,\"lifeState\":\"ALIVE\"},"
                        + "{\"player_id\":\"guest-player-1\",\"pos\":43,\"lifeState\":\"ALIVE\"}]");
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), duplicatePlayer)
                .isValidFor(request));

        NetworkMessage deadMover = postActionSnapshot();
        deadMover.payloadJson = snapshotPayload(SEED, DEPTH, completeLevelJson(true),
                "[{\"player_id\":\"host-player\",\"pos\":10,\"lifeState\":\"ALIVE\"},"
                        + "{\"player_id\":\"guest-player-1\",\"pos\":43,\"lifeState\":\"DEAD\"}]");
        assertFalse(validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch(), deadMover)
                .isValidFor(request));
    }
    @Test
    public void rejectsSinglePlayerSnapshotEvenWhenMoverIsPublisher() {
        NativeMoveTransaction.Request hostMove = new NativeMoveTransaction.Request(
                PUBLISHER, REQUEST, SEED, LEVEL_SEED, BEFORE_SEQUENCE, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, FROM, TO);
        String singlePlayer = "[{\"player_id\":\"host-player\",\"pos\":43,\"lifeState\":\"ALIVE\"}]";
        String hostAction = "{\"playerId\":\"host-player\",\"fromPos\":42,\"pos\":43}";
        NetworkMessage accepted = acceptedMessageWithAction(hostAction);
        NetworkMessage batch = eventBatchWithAction(hostAction);
        NetworkMessage snapshot = snapshotWithPayload(snapshotPayload(
                SEED, DEPTH, completeLevelJson(true), singlePlayer));

        assertTrue(hostMove.isValid());
        assertFalse(validWithSnapshot(worldAfter(), accepted, batch, snapshot)
                .isValidFor(hostMove));
    }
    private static NativeMoveTransaction.Request request() {
        return new NativeMoveTransaction.Request(PLAYER, REQUEST, SEED, LEVEL_SEED, BEFORE_SEQUENCE,
                DEPTH, BRANCH, PUBLISHER, PUBLISHER_TERM, FROM, TO);
    }

    private static LocalRoomAuthority.WorldState worldAfter() {
        return new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                true, PUBLISHER, PUBLISHER_TERM, true, false);
    }

    private static NativeMoveTransaction.Commit validCommit() {
        return validWithSnapshot(worldAfter(), acceptedMessage(), eventBatch());
    }

    static NativeMoveTransaction.Commit validCommitFor(NativeMoveTransaction.Request request) {
        if (request == null || !request.isValid()) throw new IllegalArgumentException("VALID_MOVE_REQUEST_REQUIRED");
        long committedSequence = request.expectedSequence + 1L;
        LocalRoomAuthority.WorldState world = new LocalRoomAuthority.WorldState(
                request.expectedSeed, committedSequence, request.expectedDepth, request.expectedBranch,
                true, request.expectedPublisherId, request.expectedPublisherTerm, true, false);
        com.badlogic.gdx.utils.Json json = new com.badlogic.gdx.utils.Json();
        String action = "{\"playerId\":" + json.toJson(request.playerId)
                + ",\"fromPos\":" + request.fromPosition
                + ",\"pos\":" + request.targetPosition + "}";
        NetworkMessage accepted = new NetworkMessage(MessageType.ACTION_ACCEPTED,
                "{\"status\":\"ACCEPTED\",\"sequence\":" + committedSequence
                        + ",\"eventType\":\"PLAYER_MOVED\",\"action\":" + action + "}");
        accepted.senderId = "SERVER";
        accepted.requestId = request.requestId;
        accepted.sequence = committedSequence;
        NetworkMessage batch = new NetworkMessage(MessageType.EVENT_BATCH,
                "[{\"sequence\":" + committedSequence + ",\"eventType\":\"PLAYER_MOVED\","
                        + "\"depth\":" + request.expectedDepth + ",\"action\":" + action + "}]");
        batch.senderId = "SERVER";
        batch.sequence = committedSequence;

        int maxPosition = Math.max(request.fromPosition, request.targetPosition);
        int levelWidth = 8;
        int levelHeight = Math.max(8, (maxPosition + levelWidth) / levelWidth);
        if (levelHeight > 100) {
            levelWidth = 100;
            levelHeight = Math.max(8, (maxPosition + levelWidth) / levelWidth);
        }
        if (levelHeight > 100) throw new IllegalArgumentException("TEST_MOVE_POSITION_OUTSIDE_NATIVE_LEVEL");
        String level = completeLevelJson(true, request.expectedLevelSeed,
                request.expectedDepth, request.expectedBranch, levelWidth, levelHeight);
        String players;
        if (request.expectedPublisherId.equals(request.playerId)) {
            players = "[{\"player_id\":" + json.toJson(request.expectedPublisherId)
                    + ",\"pos\":" + request.targetPosition + ",\"lifeState\":\"ALIVE\"},"
                    + "{\"player_id\":\"move-test-peer\",\"pos\":" + request.fromPosition
                    + ",\"lifeState\":\"ALIVE\"}]";
        } else {
            players = "[{\"player_id\":" + json.toJson(request.expectedPublisherId)
                    + ",\"pos\":" + request.fromPosition + ",\"lifeState\":\"ALIVE\"},"
                    + "{\"player_id\":" + json.toJson(request.playerId)
                    + ",\"pos\":" + request.targetPosition + ",\"lifeState\":\"ALIVE\"}]";
        }
        String payload = "{\"sequence\":" + committedSequence
                + ",\"depth\":" + request.expectedDepth
                + ",\"seed\":" + request.expectedSeed
                + ",\"gameMode\":\"COOP_DUNGEON\",\"level\":" + level
                + ",\"players\":" + players + "}";
        NetworkMessage snapshot = new NetworkMessage(MessageType.SNAPSHOT, payload);
        snapshot.senderId = "SERVER";
        snapshot.sequence = committedSequence;
        snapshot.requestId = request.requestId + "-snapshot";
        return new NativeMoveTransaction.Commit(world, accepted, batch, snapshot);
    }

    private static NativeMoveTransaction.Commit validWithSnapshot(
            LocalRoomAuthority.WorldState world,
            NetworkMessage accepted, NetworkMessage batch) {
        return validWithSnapshot(world, accepted, batch, postActionSnapshot());
    }

    private static NativeMoveTransaction.Commit validWithSnapshot(
            LocalRoomAuthority.WorldState world,
            NetworkMessage accepted, NetworkMessage batch, NetworkMessage snapshot) {
        return new NativeMoveTransaction.Commit(world, accepted, batch, snapshot);
    }

    private static NetworkMessage postActionSnapshot() {
        return snapshotWithPayload(snapshotPayload(
                SEED, DEPTH, completeLevelJson(true), validPlayersJson()));
    }

    private static NetworkMessage snapshotWithPayload(String payload) {
        NetworkMessage snapshot = new NetworkMessage(MessageType.SNAPSHOT, payload);
        snapshot.requestId = "move-snapshot-1";
        snapshot.sequence = AFTER_SEQUENCE;
        snapshot.senderId = "SERVER";
        return snapshot;
    }

    private static String snapshotPayload(long seed, int depth, String level, String players) {
        return "{\"sequence\":" + AFTER_SEQUENCE
                + ",\"depth\":" + depth
                + ",\"seed\":" + seed
                + ",\"gameMode\":\"COOP_DUNGEON\""
                + ",\"level\":" + level
                + ",\"players\":" + players + "}";
    }

    private static String unsupportedGameModePayload() {
        return snapshotPayload(SEED, DEPTH, completeLevelJson(true), validPlayersJson())
                .replace("\"gameMode\":\"COOP_DUNGEON\"", "\"gameMode\":\"PVP\"");
    }

    private static String validPlayersJson() {
        return "[{\"player_id\":\"host-player\",\"pos\":10,\"lifeState\":\"ALIVE\"},"
                + "{\"player_id\":\"guest-player-1\",\"pos\":43,\"lifeState\":\"ALIVE\"}]";
    }

    private static String completeLevelJson(boolean allTiles) {
        return completeLevelJson(allTiles, LEVEL_SEED);
    }

    private static String completeLevelJson(boolean allTiles, long levelSeed) {
        return completeLevelJson(allTiles, levelSeed, DEPTH, BRANCH, 8, 8);
    }

    private static String completeLevelJson(boolean allTiles, long levelSeed,
                                             int levelDepth, int levelBranch,
                                             int width, int height) {
        String heroState = "{\"combatBundle\":\"combat\",\"inventoryBundle\":\"inventory\""
                + ",\"potionStatusBundle\":\"potions\",\"scrollStatusBundle\":\"scrolls\""
                + ",\"nativeInventoryTreeVersion\":1,\"inventoryItemsJson\":\"[]\""
                + ",\"nativeItemEconomyJson\":\"[]\",\"rooted\":false,\"paralysed\":0"
                + ",\"hp\":10,\"ht\":10,\"pos\":10,\"shielding\":0}";

        StringBuilder out = new StringBuilder(12000);
        int levelSize = width * height;
        out.append("{\"schemaVersion\":1,\"depth\":").append(levelDepth)
                .append(",\"branch\":").append(levelBranch)
                .append(",\"levelClass\":\"test.NativeLevel\",\"width\":").append(width)
                .append(",\"height\":").append(height)
                .append(",\"viewDistance\":8,\"entrancePos\":1,\"exitPos\":").append(levelSize - 2)
                .append(",\"seed\":").append(levelSeed).append(",\"locked\":false,\"feeling\":\"NONE\""
                        + ",\"nativeLevelMetadataBundle\":\"native-level-metadata\""
                        + ",\"visitedPositions\":[],\"mappedPositions\":[],\"tiles\":[");
        int tileCount = allTiles ? levelSize : levelSize - 1;
        for (int i = 0; i < tileCount; i++) {
            if (i > 0) out.append(',');
            out.append("{\"pos\":").append(i)
                    .append(",\"terrain\":1,\"passable\":true,\"solid\":false,\"pit\":false"
                            + ",\"losBlocking\":false,\"flammable\":false,\"secret\":false"
                            + ",\"avoid\":false,\"water\":false,\"discoverable\":false"
                            + ",\"openSpace\":true}");
        }
        out.append("],\"transitions\":[],\"mobs\":[],\"heaps\":[],\"traps\":[]"
                + ",\"blobs\":[],\"plants\":[],\"nativeRemoteHeroActorIds\":[]"
                + ",\"heroStateJson\":")
                .append(new com.badlogic.gdx.utils.Json().toJson(heroState))
                .append('}');
        return out.toString();
    }
    private static NetworkMessage acceptedMessage() {
        return acceptedMessageWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":43}");
    }

    private static NetworkMessage acceptedMessageWithAction(String action) {
        NetworkMessage message = new NetworkMessage(MessageType.ACTION_ACCEPTED,
                "{\"status\":\"ACCEPTED\",\"sequence\":41,\"eventType\":\"PLAYER_MOVED\","
                        + "\"action\":" + action + "}");
        message.requestId = REQUEST;
        message.sequence = AFTER_SEQUENCE;
        message.senderId = "SERVER";
        return message;
    }

    private static NetworkMessage eventBatch() {
        return eventBatchWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":43}");
    }

    private static NetworkMessage eventBatchWithAction(String action) {
        NetworkMessage message = new NetworkMessage(MessageType.EVENT_BATCH,
                "[{\"sequence\":41,\"eventType\":\"PLAYER_MOVED\",\"action\":" + action + "}]");
        message.sequence = AFTER_SEQUENCE;
        message.senderId = "SERVER";
        return message;
    }

    private static String eventRow() {
        return "{\"sequence\":41,\"eventType\":\"PLAYER_MOVED\","
                + "\"action\":{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":43}}";
    }
}
