package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import org.junit.Test;

import static org.junit.Assert.*;

public class NativeMoveRequestParserTest {

    private static final String PLAYER = "host-player";
    private static final String REQUEST_ID = "move-request-1";
    private static final long SEED = 987654321L;
    private static final long LEVEL_SEED = 444L;
    private static final long SEQUENCE = 40L;
    private static final int DEPTH = 3;
    private static final int BRANCH = 0;
    private static final String PUBLISHER = "host-player";
    private static final long PUBLISHER_TERM = 2L;

    @Test
    public void parsesOnlyCurrentSessionAndExactWorldBoundMoveRequest() {
        Fixture fixture = new Fixture();
        NativeMoveTransaction.Request request = NativeMoveRequestParser.parse(
                fixture.authority, fixture.session, message(validPayload()), fixture.world, LEVEL_SEED);

        assertNotNull(request);
        assertEquals(PLAYER, request.playerId);
        assertEquals(REQUEST_ID, request.requestId);
        assertEquals(SEED, request.expectedSeed);
        assertEquals(LEVEL_SEED, request.expectedLevelSeed);
        assertEquals(SEQUENCE, request.expectedSequence);
        assertEquals(DEPTH, request.expectedDepth);
        assertEquals(BRANCH, request.expectedBranch);
        assertEquals(PUBLISHER, request.expectedPublisherId);
        assertEquals(PUBLISHER_TERM, request.expectedPublisherTerm);
        assertEquals(42, request.fromPosition);
        assertEquals(43, request.targetPosition);
    }

    @Test
    public void rejectsWrongMessageTypeSenderAndMissingRequestIdentity() {
        Fixture fixture = new Fixture();
        NetworkMessage wrongType = message(validPayload());
        wrongType.messageType = MessageType.ACTION;
        assertNull(parse(fixture, wrongType, fixture.world, LEVEL_SEED));

        NetworkMessage wrongSender = message(validPayload());
        wrongSender.senderId = "untrusted-player";
        assertNull(parse(fixture, wrongSender, fixture.world, LEVEL_SEED));

        NetworkMessage missingRequestId = message(validPayload());
        missingRequestId.requestId = " ";
        assertNull(parse(fixture, missingRequestId, fixture.world, LEVEL_SEED));
    }

    @Test
    public void rejectsStaleSequenceAndEveryMismatchedWorldIdentityField() {
        Fixture fixture = new Fixture();

        NetworkMessage staleEnvelope = message(validPayload());
        staleEnvelope.sequence++;
        assertNull(parse(fixture, staleEnvelope, fixture.world, LEVEL_SEED));

        assertNull(parse(fixture, message(payload(SEED + 1, LEVEL_SEED, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, 42, 43)), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(payload(SEED, LEVEL_SEED + 1, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, 42, 43)), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(payload(SEED, LEVEL_SEED, DEPTH + 1, BRANCH,
                PUBLISHER, PUBLISHER_TERM, 42, 43)), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(payload(SEED, LEVEL_SEED, DEPTH, BRANCH,
                "other-publisher", PUBLISHER_TERM, 42, 43)), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(payload(SEED, LEVEL_SEED, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM + 1, 42, 43)), fixture.world, LEVEL_SEED));
    }

    @Test
    public void rejectsWorldWithoutCompleteStablePublisherSnapshot() {
        Fixture fixture = new Fixture();
        assertNull(parse(fixture, message(validPayload()), world(false, false, true), LEVEL_SEED));
        assertNull(parse(fixture, message(validPayload()), world(true, true, true), LEVEL_SEED));
        assertNull(parse(fixture, message(validPayload()), world(true, false, false), LEVEL_SEED));
    }

    @Test
    public void rejectsUnknownMissingDuplicateAndMalformedPayloadFields() {
        Fixture fixture = new Fixture();
        assertNull(parse(fixture, message("{}"), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(validPayload().replace(",\"targetPosition\":43", "")),
                fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(validPayload().replace("\"targetPosition\":43",
                "\"targetPosition\":43,\"unexpected\":true")), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(validPayload().replace("\"targetPosition\":43",
                "\"targetPosition\":43,\"targetPosition\":44")), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message("{malformed"), fixture.world, LEVEL_SEED));
    }

    @Test
    public void rejectsFractionalOverflowNegativeAndEqualPositions() {
        Fixture fixture = new Fixture();
        assertNull(parse(fixture, message(validPayload().replace("\"fromPosition\":42",
                "\"fromPosition\":42.5")), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(validPayload().replace("\"expectedDepth\":3",
                "\"expectedDepth\":9223372036854775808")), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(payload(SEED, LEVEL_SEED, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, -1, 43)), fixture.world, LEVEL_SEED));
        assertNull(parse(fixture, message(payload(SEED, LEVEL_SEED, DEPTH, BRANCH,
                PUBLISHER, PUBLISHER_TERM, 43, 43)), fixture.world, LEVEL_SEED));
    }

    @Test
    public void rejectsFractionalNumbersThatDoubleRoundingWouldMatchToCurrentWorld() {
        Fixture fixture = new Fixture();

        String fractionalLevelSeed = validPayload().replace(
                "\"expectedLevelSeed\":" + LEVEL_SEED,
                "\"expectedLevelSeed\":444.00000000000001");
        assertNull("Fractional level seed must not round to the live seed",
                parse(fixture, message(fractionalLevelSeed), fixture.world, LEVEL_SEED));

        String fractionalRunSeed = validPayload().replace(
                "\"expectedSeed\":" + SEED,
                "\"expectedSeed\":987654321.00000001");
        assertNull("Fractional run seed must not round to the live seed",
                parse(fixture, message(fractionalRunSeed), fixture.world, LEVEL_SEED));

        String fractionalPosition = validPayload().replace(
                "\"fromPosition\":42", "\"fromPosition\":42.000000000000001");
        assertNull("Fractional cell indexes must not round to a valid cell",
                parse(fixture, message(fractionalPosition), fixture.world, LEVEL_SEED));
    }

    @Test
    public void rejectsStaleAuthoritySessionAndForeignPublisherBranch() {
        Fixture fixture = new Fixture();
        Fixture otherAuthority = new Fixture();
        assertNull(NativeMoveRequestParser.parse(
                otherAuthority.authority, fixture.session, message(validPayload()), fixture.world, LEVEL_SEED));

        Fixture fresh = new Fixture();
        LocalRoomAuthority.WorldState foreignBranch = new LocalRoomAuthority.WorldState(
                SEED, SEQUENCE, DEPTH, 1, true, PUBLISHER, PUBLISHER_TERM, true, false);
        assertNull(parse(fresh, message(validPayload()), foreignBranch, LEVEL_SEED));
    }

    private static NativeMoveTransaction.Request parse(
            Fixture fixture, NetworkMessage message, LocalRoomAuthority.WorldState world,
            long levelSeed) {
        return NativeMoveRequestParser.parse(
                fixture.authority, fixture.session, message, world, levelSeed);
    }

    private static NetworkMessage message(String payload) {
        NetworkMessage message = new NetworkMessage(MessageType.NATIVE_MOVE_REQUEST, payload);
        message.requestId = REQUEST_ID;
        message.senderId = PLAYER;
        message.sequence = SEQUENCE;
        return message;
    }

    private static String validPayload() {
        return payload(SEED, LEVEL_SEED, DEPTH, BRANCH, PUBLISHER, PUBLISHER_TERM, 42, 43);
    }

    private static String payload(long seed, long levelSeed, int depth, int branch,
                                  String publisher, long publisherTerm, int from, int target) {
        return "{\"expectedSeed\":" + seed
                + ",\"expectedLevelSeed\":" + levelSeed
                + ",\"expectedDepth\":" + depth
                + ",\"expectedBranch\":" + branch
                + ",\"expectedPublisherId\":\"" + publisher + "\""
                + ",\"expectedPublisherTerm\":" + publisherTerm
                + ",\"fromPosition\":" + from
                + ",\"targetPosition\":" + target + "}";
    }

    private static LocalRoomAuthority.WorldState world(
            boolean complete, boolean transitionPending, boolean publisherReady) {
        return new LocalRoomAuthority.WorldState(SEED, SEQUENCE, DEPTH, BRANCH,
                complete, PUBLISHER, PUBLISHER_TERM, publisherReady, transitionPending);
    }

    private static final class Fixture {
        final TestNativePort nativePort = new TestNativePort();
        final LocalRoomAuthority authority = new LocalRoomAuthority(
                PLAYER, "host-connection", nativePort);
        final LocalRoomAuthority.Session session = authority.getHostSession();
        final LocalRoomAuthority.WorldState world = NativeMoveRequestParserTest.world(
                true, false, true);
    }

    private static final class TestNativePort implements LocalRoomAuthority.NativeRoomAuthorityPort {
        @Override public boolean isOnGameThread() { return true; }
        @Override public LocalRoomAuthority.WorldState currentWorld() {
return NativeMoveRequestParserTest.world(true, false, true);
        }
        @Override public Long currentLevelSeed() { return 444L; }
@Override public boolean supportsGameMode(String mode) { return "COOP_DUNGEON".equals(mode); }
        @Override public boolean claimInitialPublisher(String playerId, long seed, long sequence) {
            return false;
        }
        @Override public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
                String playerId, String className, String heroStateJson, long seed, long sequence) {
            return null;
        }
        @Override public boolean canStartMatch(String mode, long seed, long sequence,
                                               java.util.List<LocalRoomAuthority.MemberView> roster) {
            return false;
        }
        @Override public NetworkMessage buildCurrentSnapshotMessage() { return null; }
        @Override public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
                String playerId, long seed, long sequence, boolean inMatch) {
            return null;
        }
        @Override public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
                String playerId, long seed, long sequence, long publisherTerm,
                boolean ownerDisconnected, boolean lobby, boolean inMatch) {
            return null;
        }
    }
}