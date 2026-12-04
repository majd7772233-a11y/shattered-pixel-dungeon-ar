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
                PLAYER, "different-request", SEED, BEFORE_SEQUENCE, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, FROM, TO);

        assertFalse(validCommit().isValidFor(wrongRequest));
    }

    @Test
    public void rejectsWrongAcceptedMessageTypeSenderOrSequence() {
        NativeMoveTransaction.Request request = request();
        NetworkMessage wrongType = acceptedMessage();
        wrongType.messageType = MessageType.ACK;
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), wrongType, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongSender = acceptedMessage();
        wrongSender.senderId = PLAYER;
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), wrongSender, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongSequence = acceptedMessage();
        wrongSequence.sequence = BEFORE_SEQUENCE;
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), wrongSequence, eventBatch())
                .isValidFor(request));
    }

    @Test
    public void rejectsWrongActorOrMoveCoordinatesInAcceptedPayload() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongActor = acceptedMessageWithAction(
                "{\"playerId\":\"another-player\",\"fromPos\":42,\"pos\":43}");
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), wrongActor, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongFrom = acceptedMessageWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":41,\"pos\":43}");
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), wrongFrom, eventBatch())
                .isValidFor(request));

        NetworkMessage wrongTo = acceptedMessageWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":44}");
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), wrongTo, eventBatch())
                .isValidFor(request));
    }

    @Test
    public void rejectsMalformedOrUnacceptedActionReceipt() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage malformed = acceptedMessage();
        malformed.payloadJson = "{";
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), malformed, eventBatch())
                .isValidFor(request));

        NetworkMessage rejected = acceptedMessage();
        rejected.payloadJson = "{\"status\":\"REJECTED\",\"sequence\":41,"
                + "\"eventType\":\"PLAYER_MOVED\",\"action\":{\"playerId\":\"guest-player-1\","
                + "\"fromPos\":42,\"pos\":43}}";
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), rejected, eventBatch())
                .isValidFor(request));
    }

    @Test
    public void rejectsEventBatchWithWrongTypeSenderRequestOrSequence() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongType = eventBatch();
        wrongType.messageType = MessageType.SNAPSHOT;
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), wrongType)
                .isValidFor(request));

        NetworkMessage wrongSender = eventBatch();
        wrongSender.senderId = PLAYER;
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), wrongSender)
                .isValidFor(request));

        NetworkMessage correlated = eventBatch();
        correlated.requestId = REQUEST;
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), correlated)
                .isValidFor(request));

        NetworkMessage wrongSequence = eventBatch();
        wrongSequence.sequence = BEFORE_SEQUENCE;
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), wrongSequence)
                .isValidFor(request));
    }

    @Test
    public void rejectsMissingDuplicateOrNonMoveEvents() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage empty = eventBatch();
        empty.payloadJson = "[]";
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), empty)
                .isValidFor(request));

        NetworkMessage duplicate = eventBatch();
        duplicate.payloadJson = "[" + eventRow() + "," + eventRow() + "]";
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), duplicate)
                .isValidFor(request));

        NetworkMessage wrongType = eventBatch();
        wrongType.payloadJson = "[{\"sequence\":41,\"eventType\":\"PLAYER_DAMAGED\","
                + "\"action\":{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":43}}]";
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), wrongType)
                .isValidFor(request));
    }

    @Test
    public void rejectsEventBatchWithMismatchedActorOrCoordinates() {
        NativeMoveTransaction.Request request = request();

        NetworkMessage wrongActor = eventBatchWithAction(
                "{\"playerId\":\"another-player\",\"fromPos\":42,\"pos\":43}");
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), wrongActor)
                .isValidFor(request));

        NetworkMessage wrongCoordinates = eventBatchWithAction(
                "{\"playerId\":\"guest-player-1\",\"fromPos\":42,\"pos\":99}");
        assertFalse(new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), wrongCoordinates)
                .isValidFor(request));
    }

    @Test
    public void rejectsWorldIdentitySequenceAndPublisherDrift() {
        NativeMoveTransaction.Request request = request();

        assertFalse(new NativeMoveTransaction.Commit(
                new LocalRoomAuthority.WorldState(SEED + 1, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(new NativeMoveTransaction.Commit(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH + 1, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(new NativeMoveTransaction.Commit(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, "other-publisher", PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(new NativeMoveTransaction.Commit(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM + 1, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(new NativeMoveTransaction.Commit(
                new LocalRoomAuthority.WorldState(SEED, BEFORE_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(new NativeMoveTransaction.Commit(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        false, PUBLISHER, PUBLISHER_TERM, true, false),
                acceptedMessage(), eventBatch()).isValidFor(request));
        assertFalse(new NativeMoveTransaction.Commit(
                new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                        true, PUBLISHER, PUBLISHER_TERM, false, true),
                acceptedMessage(), eventBatch()).isValidFor(request));
    }

    private static NativeMoveTransaction.Request request() {
        return new NativeMoveTransaction.Request(PLAYER, REQUEST, SEED, BEFORE_SEQUENCE,
                DEPTH, BRANCH, PUBLISHER, PUBLISHER_TERM, FROM, TO);
    }

    private static LocalRoomAuthority.WorldState worldAfter() {
        return new LocalRoomAuthority.WorldState(SEED, AFTER_SEQUENCE, DEPTH, BRANCH,
                true, PUBLISHER, PUBLISHER_TERM, true, false);
    }

    private static NativeMoveTransaction.Commit validCommit() {
        return new NativeMoveTransaction.Commit(worldAfter(), acceptedMessage(), eventBatch());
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
