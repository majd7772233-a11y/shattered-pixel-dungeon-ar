package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.Json;
import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executor;

/**
 * Transport-independent, in-process room lifecycle authority for future LAN and Bluetooth hosts.
 * It owns membership and lifecycle only. Native SPD state, actions and snapshots remain behind
 * NativeRoomAuthorityPort and are never replaced by a simplified simulator.
 *
 * handle(), disconnect(), disconnectAsync() admission, and every NativeRoomAuthorityPort call
 * must run on the game thread. handleAsync() may be called from a worker only with an Executor
 * that posts to the game thread; it never blocks the caller.
 * A network adapter must bind a Session to one real connection and authenticate every frame
 * with Session.getIntegrityKey() before dispatching commands.
 */
public final class LocalRoomAuthority {
    interface TimeSource {
        long nowMillis();
    }

    private static final TimeSource SYSTEM_TIME = System::currentTimeMillis;
    private static final int MAX_INVITATIONS = 64;
    private static final int MAX_CHALLENGES = 64;
    private static final long INVITE_TTL_MS = 300000L;
    private static final long CHALLENGE_TTL_MS = 30000L;
    private static final long RESUME_PREVIOUS_SECRET_TTL_MS = 60000L;
    /** A disconnected lobby member can resume for up to 24 hours while this authority lives. */
    private static final long RESUME_CREDENTIAL_TTL_MS = 24L * 60L * 60L * 1000L;
    private static final long MAX_SAFE_INTEGER = 9007199254740991L;
    private static final int MAX_CACHED_REQUESTS_PER_SESSION = 256;

    public enum Role { HOST, GUEST }

    private static final class CachedRequest {
        /** Fixed-size SHA-256 digest of the canonical request envelope. */
        final String fingerprint;
        /** Contains only compact ACK/ERROR receipts, never snapshots or room/event broadcasts. */
        final Result receipt;

        CachedRequest(String fingerprint, Result original, String recipientPlayerId) {
            this.fingerprint = fingerprint;
            List<Delivery> responses = new ArrayList<>();
            for (Delivery delivery : original.getDeliveries()) {
                NetworkMessage message = delivery.getMessage();
                MessageType type = message.messageType;
                if (!recipientPlayerId.equals(delivery.getRecipientPlayerId())
                        || (type != MessageType.ACK && type != MessageType.ERROR && type != MessageType.ACTION_ACCEPTED)) continue;
                NetworkMessage compact = new NetworkMessage(type, message.payloadJson);
                compact.requestId = message.requestId;
                compact.sequence = message.sequence;
                compact.senderId = message.senderId;
                responses.add(new Delivery(recipientPlayerId, compact));
            }
            this.receipt = new Result(original.isAccepted(), original.getErrorCode(), responses);
        }
    }

    public static final class Session {
        private final String authorityId;
        private final String connectionId;
        private final String playerId;
        private final Role role;
        private final byte[] integrityKey;
        private final byte[] pendingResumeSecret;
        private final byte[] resumeSecretHashUsed;
        private final boolean resumeAuthentication;
        private boolean transientSecretsCleared;
        private boolean pendingResumeMaterialCleared;
        private final LinkedHashMap<String, CachedRequest> processedRequests = new LinkedHashMap<>();
        private boolean roomDepartureCommitted;
        private boolean roomJoined;

        private Session(String authorityId, String connectionId, String playerId,
                        Role role, byte[] integrityKey) {
            this(authorityId, connectionId, playerId, role, integrityKey, null, null, false);
        }

        private Session(String authorityId, String connectionId, String playerId,
                        Role role, byte[] integrityKey, byte[] pendingResumeSecret,
                        byte[] resumeSecretHashUsed, boolean resumeAuthentication) {
            this.authorityId = authorityId;
            this.connectionId = connectionId;
            this.playerId = playerId;
            this.role = role;
            this.integrityKey = integrityKey.clone();
            this.pendingResumeSecret = pendingResumeSecret == null ? null : pendingResumeSecret.clone();
            this.resumeSecretHashUsed = resumeSecretHashUsed == null ? null : resumeSecretHashUsed.clone();
            this.resumeAuthentication = resumeAuthentication;
        }

        public String getPlayerId() { return playerId; }
        public String getConnectionId() { return connectionId; }
        public Role getRole() { return role; }
        public byte[] getIntegrityKey() { return integrityKey.clone(); }
        public boolean isResumeAuthentication() { return resumeAuthentication; }
        /** New opaque token derived from this challenge; it is never transmitted. */
        public String getPendingResumeCredential() {
            return transientSecretsCleared || pendingResumeMaterialCleared || pendingResumeSecret == null
                    ? null : Base64.getUrlEncoder().withoutPadding().encodeToString(pendingResumeSecret);
        }
        private void clearPendingResumeMaterial() {
            if (pendingResumeMaterialCleared) return;
            if (pendingResumeSecret != null) Arrays.fill(pendingResumeSecret, (byte) 0);
            if (resumeSecretHashUsed != null) Arrays.fill(resumeSecretHashUsed, (byte) 0);
            pendingResumeMaterialCleared = true;
        }
        private void clearTransientSecrets() {
            if (transientSecretsCleared) return;
            clearPendingResumeMaterial();
            Arrays.fill(integrityKey, (byte) 0);
            transientSecretsCleared = true;
        }
    }

    public static final class InviteChallenge {
        private final String authorityId;
        private final String connectionId;
        private final String challengeId;
        private final String nonce;

        private InviteChallenge(String authorityId, String connectionId, String challengeId, String nonce) {
            this.authorityId = authorityId;
            this.connectionId = connectionId;
            this.challengeId = challengeId;
            this.nonce = nonce;
        }

        public String getAuthorityId() { return authorityId; }
        public String getConnectionId() { return connectionId; }
        public String getChallengeId() { return challengeId; }
        public String getNonce() { return nonce; }

        /** Reconstructs the public challenge received by a guest over the transport. */
        public static InviteChallenge fromWire(String authorityId, String connectionId,
                                               String challengeId, String nonce) {
            requireIdentifier(authorityId, "ROOM_AUTHORITY_ID_INVALID");
            requireIdentifier(connectionId, "ROOM_CONNECTION_ID_INVALID");
            requireIdentifier(challengeId, "ROOM_CHALLENGE_ID_INVALID");
            if (nonce == null || nonce.length() < 40 || nonce.length() > 64
                    || !nonce.matches("[A-Za-z0-9_-]+")) {
                throw new IllegalArgumentException("ROOM_CHALLENGE_NONCE_INVALID");
            }
            return new InviteChallenge(authorityId, connectionId, challengeId, nonce);
        }
    }

    public static final class WorldState {
        public final long seed;
        public final long sequence;
        public final int depth;
        public final int branch;
        /**
         * True only when the native port has validated a complete snapshot for this exact
         * seed/depth/branch and its current sequence. The authority does not infer this from
         * transport connectivity or from a client-supplied READY flag.
         */
        public final boolean completeSnapshot;
        public final String publisherPlayerId;
        public final long publisherTerm;
        public final boolean publisherReady;
        public final boolean transitionPending;

        public WorldState(long seed, long sequence, int depth, int branch,
                          boolean completeSnapshot, String publisherPlayerId, long publisherTerm,
                          boolean publisherReady, boolean transitionPending) {
            this.seed = seed;
            this.sequence = sequence;
            this.depth = depth;
            this.branch = branch;
            this.completeSnapshot = completeSnapshot;
            this.publisherPlayerId = publisherPlayerId;
            this.publisherTerm = publisherTerm;
            this.publisherReady = publisherReady;
            this.transitionPending = transitionPending;
        }
    }

    public static final class ValidatedHeroState {
        public final String className;
        public final String lifeState;
        public final int hp;
        public final int ht;
        public final int position;
        public final int shielding;

        public ValidatedHeroState(String className, String lifeState, int hp, int ht,
                                  int position, int shielding) {
            this.className = className;
            this.lifeState = lifeState;
            this.hp = hp;
            this.ht = ht;
            this.position = position;
            this.shielding = shielding;
        }
    }

    public static final class MemberView {
        public final String playerId;
        public final String className;
        public final String lifeState;
        public final boolean ready;
        public final boolean connected;
        public final int hp;
        public final int ht;
        public final int position;

        private MemberView(Member member, boolean ready) {
            playerId = member.playerId;
            className = member.className;
            lifeState = member.lifeState;
            this.ready = ready;
            connected = member.connected;
            hp = member.hp;
            ht = member.ht;
            position = member.position;
        }
    }

    /**
     * The only place allowed to inspect/validate Native SPD state for room lifecycle decisions.
     * The Android implementation must use the real engine on the render thread.
     */
    public static final class PlayerLeaveCommit {
        public final WorldState world;
        /** Required for an in-match Co-op/Survival departure; null for a lobby departure. */
        public final NetworkMessage leaveEventBatch;
        public final NetworkMessage matchEndEventBatch;
        public final NetworkMessage publisherChanged;
        public final boolean nativeCleanupCommitted;

        public PlayerLeaveCommit(WorldState world, NetworkMessage leaveEventBatch,
                                 NetworkMessage matchEndEventBatch, NetworkMessage publisherChanged,
                                 boolean nativeCleanupCommitted) {
            this.world = world;
            this.leaveEventBatch = leaveEventBatch;
            this.matchEndEventBatch = matchEndEventBatch;
            this.publisherChanged = publisherChanged;
            this.nativeCleanupCommitted = nativeCleanupCommitted;
        }
    }

    public static final class PublisherDisconnectCommit {
        public final WorldState world;
        /** A validated replacement publisher becomes the owner after an owner disconnects in LOBBY. */
        public final String roomOwnerId;
        /** Optional preserved snapshot for delivery before LEVEL_PUBLISHER_CHANGED. */
        public final NetworkMessage preservedSnapshot;
        /** LOBBY owner handoff invalidates every READY proof. */
        public final boolean resetAllReadiness;
        public final boolean handoffCommitted;

        public PublisherDisconnectCommit(WorldState world, String roomOwnerId,
                                          NetworkMessage preservedSnapshot,
                                          boolean resetAllReadiness,
                                          boolean handoffCommitted) {
            this.world = world;
            this.roomOwnerId = roomOwnerId;
            this.preservedSnapshot = preservedSnapshot;
            this.resetAllReadiness = resetAllReadiness;
            this.handoffCommitted = handoffCommitted;
        }
    }

    public interface NativeRoomAuthorityPort {
        boolean isOnGameThread();
        WorldState currentWorld();
        default Long currentLevelSeed() { return null; }
        /**
         * Commits the host's already-applied Native MOVE image to its contiguous local sequence.
         * Called on the game/render thread after the owner Actor has committed and before the
         * room-wide lease is released. Implementations must checkpoint the post-move world before
         * advancing the local sequence watermark. The default deliberately rejects.
         */
        default boolean commitLocalNativeMoveSequence(long expectedSequence, long committedSequence) {
            return false;
        }
        /** True only when the real SPD runtime implements this mode's complete native rules. */
        boolean supportsGameMode(String gameMode);
        /**
         * Proves that the supplied live RemoteHero is the exact native replica bound to the
         * authenticated room member. The default rejects because identity cannot be inferred.
         */
        default com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero resolveAuthenticatedRemoteHero(String playerId) { return null; }
        default boolean isBoundToAuthenticatedActor(String playerId,
                com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero actor) {
            return false;
        }
        /**
         * Resolves the exact live local Hero for the authenticated LAN host. This is a
         * separate identity domain from RemoteHero and must fail closed by default.
         */
        default com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero resolveAuthenticatedLocalHero(
                String playerId) { return null; }
        default boolean isBoundToAuthenticatedLocalHero(String playerId,
                com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero actor) {
            return false;
        }
        boolean claimInitialPublisher(String hostPlayerId, long expectedSeed, long expectedSequence);
        ValidatedHeroState validateReadyProof(String playerId, String className, String heroStateJson,
                                              long expectedSeed, long expectedSequence);
        boolean canStartMatch(String gameMode, long seed, long sequence, List<MemberView> roster);
        NetworkMessage buildCurrentSnapshotMessage();
        /**
         * Executes one real, actor-scoped Native MOVE for the authenticated player. The port
         * must validate the bound RemoteHero and expected world identity on the game thread,
         * capture a complete rollback baseline before mutation, and restore every changed
         * native object if movement or result construction fails. It must return a commit only
         * after the one-event PLAYER_MOVED receipt/batch and resulting complete world state
         * agree. Unsupported hazards and any additional world mutation must fail closed.
         *
         * The default deliberately rejects until a production Native executor exists.
         */
        /** Render-phase Native commit after the Actor mailbox prepared an exact, still-rollbackable move. */
        default NativeMoveTransaction.Commit commitMove(NativeMoveTransaction.Request request,
                                                         NativeMoveStepMailboxTransaction.PreparedResult prepared) {
            return null;
        }
        default NativeMoveTransaction.Commit commitMove(NativeMoveTransaction.Request request) {
            return null;
        }
        /**
         * Performs Native SPD cleanup for a leaving peer. In-match Co-op/Survival must return
         * the real committed PLAYER_LEFT EVENT_BATCH and updated world sequence. Lobby leave
         * must not invent a world tick. Publisher/match-end changes must also be committed and
         * returned here, not fabricated by LocalRoomAuthority.
         */
        PlayerLeaveCommit commitPlayerLeave(String playerId, long expectedSeed, long expectedSequence,
                                            boolean inMatch);
        /**
         * Called only when the disconnected connection owned Native level-publisher authority.
         * The implementation must fence the old term, verify a preserved complete native snapshot,
         * elect only an authenticated/live/valid Hero, and atomically return the resulting owner,
         * publisher, term, room readiness and optional snapshot. No world sequence is fabricated.
         */
        PublisherDisconnectCommit commitPublisherDisconnect(String disconnectedPlayerId,
                long expectedSeed, long expectedSequence, long expectedPublisherTerm,
                boolean roomOwnerDisconnected, boolean lobby, boolean inMatch);
    }

    public static final class Delivery {
        private final String recipientPlayerId;
        private final NetworkMessage message;

        private Delivery(String recipientPlayerId, NetworkMessage message) {
            this.recipientPlayerId = recipientPlayerId;
            this.message = message;
        }

        public String getRecipientPlayerId() { return recipientPlayerId; }
        public NetworkMessage getMessage() { return message; }
        public boolean isBroadcast() { return recipientPlayerId == null; }
    }

    public static final class Result {
        private final boolean accepted;
        private final String errorCode;
        private final List<Delivery> deliveries;

        private Result(boolean accepted, String errorCode, List<Delivery> deliveries) {
            this.accepted = accepted;
            this.errorCode = errorCode;
            this.deliveries = Collections.unmodifiableList(new ArrayList<>(deliveries));
        }

        public boolean isAccepted() { return accepted; }
        public String getErrorCode() { return errorCode; }
        public List<Delivery> getDeliveries() { return deliveries; }
    }

    /**
     * Exclusive room-wide reservation for one in-flight Native world mutation.
     *
     * isOpenForActorContinuation() is a lock-free token check safe on the owner Actor thread.
     * isCurrentOnGameThread() revalidates the authenticated session and world on the game thread.
     * Revocation blocks commit but does not free the reservation: Actor must unwind first.
     * A failed rollback quarantines the lease permanently and keeps the room mutation slot held.
     */
    public static final class NativeMutationLease {
        private final LocalRoomAuthority owner;
        private final Session principal;
        private final Member member;
        private final String requestId;
        private final long generation;
        private final long seed;
        private final long sequence;
        private final int depth;
        private final int branch;
        private final String publisherPlayerId;
        private final long publisherTerm;
        private volatile boolean revoked;
        private volatile boolean released;
        /** Sticky quarantine after native rollback failure; only room teardown can recover. */
        private volatile boolean quarantined;

        private NativeMutationLease(LocalRoomAuthority owner, Session principal, Member member,
                                    String requestId, long generation, WorldState world) {
            this.owner = owner;
            this.principal = principal;
            this.member = member;
            this.requestId = requestId;
            this.generation = generation;
            this.seed = world.seed;
            this.sequence = world.sequence;
            this.depth = world.depth;
            this.branch = world.branch;
            this.publisherPlayerId = world.publisherPlayerId;
            this.publisherTerm = world.publisherTerm;
        }

        public String getPlayerId() { return principal.playerId; }
        public String getRequestId() { return requestId; }
        public long getGeneration() { return generation; }
        public long getSeed() { return seed; }
        public long getSequence() { return sequence; }
        public int getDepth() { return depth; }
        public int getBranch() { return branch; }
        public String getPublisherPlayerId() { return publisherPlayerId; }
        public long getPublisherTerm() { return publisherTerm; }
        public boolean isRevoked() { return revoked; }
        public boolean isReleased() { return released; }
        public boolean isQuarantined() { return quarantined; }

        /** Safe on the owner Actor thread; does not inspect mutable room or SPD state. */
        public boolean isOpenForActorContinuation() {
            return !revoked && !released && owner.activeNativeMutationLease == this;
        }

        /** Full session/member/world revalidation. Must run on the game/render thread. */
        public boolean isCurrentOnGameThread() {
            return owner.isCurrentNativeMutationLeaseOnGameThread(this);
        }

        /**
         * Also proves exact identity between the authenticated member and the live native
         * RemoteHero replica. Must run on the game/render thread.
         */
        public boolean isBoundToRemoteHeroOnGameThread(
                com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero actor) {
            return owner.isNativeMutationLeaseBoundToActorOnGameThread(this, actor);
        }

        public com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero resolveRemoteHeroOnGameThread() {
            return owner.resolveNativeMutationLeaseRemoteHeroOnGameThread(this);
        }

        /**
         * Proves that this HOST lease belongs to the exact live local Dungeon.hero.
         * Render/game-thread only; never call this from the Actor continuation thread.
         */
        public boolean isBoundToLocalHeroOnGameThread(
                com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero actor) {
            return owner.isNativeMutationLeaseBoundToLocalHeroOnGameThread(this, actor);
        }

        public com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero resolveLocalHeroOnGameThread() {
            return owner.resolveNativeMutationLeaseLocalHeroOnGameThread(this);
        }

        /**
         * Permanently quarantines this reservation after Native rollback failure. It revokes
         * commit permission but deliberately keeps the room-wide slot occupied.
         */
        public boolean quarantineAfterRollbackFailure() {
            return owner.quarantineNativeMutationLeaseAfterRollbackFailure(this);
        }

        /** Releases only this exact reservation and only on the game/render thread. */
        public boolean release() {
            return owner.releaseNativeMutationLease(this);
        }

        private void revoke() { revoked = true; }
        private void quarantine() { revoked = true; quarantined = true; }
    }

    public static final class NativeMutationLeaseResult {
        private final NativeMutationLease lease;
        private final String errorCode;

        private NativeMutationLeaseResult(NativeMutationLease lease, String errorCode) {
            this.lease = lease;
            this.errorCode = errorCode;
        }

        public boolean isAcquired() { return lease != null; }
        public NativeMutationLease getLease() { return lease; }
        public String getErrorCode() { return errorCode; }

        private static NativeMutationLeaseResult acquired(NativeMutationLease lease) {
            return new NativeMutationLeaseResult(lease, null);
        }

        private static NativeMutationLeaseResult rejected(String errorCode) {
            return new NativeMutationLeaseResult(null, errorCode);
        }
    }
    public static final class NativeMoveAdmission {
        public final NativeMoveTransaction.Request request;
        public final NativeMutationLease lease;
        public final String errorCode;
        NativeMoveAdmission(NativeMoveTransaction.Request request, NativeMutationLease lease, String errorCode) {
            this.request = request; this.lease = lease; this.errorCode = errorCode;
        }
        public boolean isAdmitted() { return request != null && lease != null; }
        public NativeMoveTransaction.Request getRequest() { return request; }
        public NativeMutationLease getLease() { return lease; }
        public String getErrorCode() { return errorCode; }
    }
    private static final class Invitation {
        final byte[] secretHash;
        final long expiresAt;
        Invitation(byte[] secretHash, long expiresAt) {
            this.secretHash = secretHash;
            this.expiresAt = expiresAt;
        }
    }

    private static final class PendingChallenge {
        final InviteChallenge challenge;
        final long expiresAt;
        PendingChallenge(InviteChallenge challenge, long expiresAt) {
            this.challenge = challenge;
            this.expiresAt = expiresAt;
        }
    }

    private static final class DeferredDisconnect {
        final Session principal;
        final CompletableFuture<Result> completion = new CompletableFuture<>();

        DeferredDisconnect(Session principal) {
            this.principal = principal;
        }
    }
    private static final class Member {
        final String playerId;
        byte[] resumeSecretHash;
        byte[] previousResumeSecretHash;
        long resumeSecretExpiresAt;
        long previousResumeSecretExpiresAt;
        boolean connected = true;
        boolean ready;
        long readySeed = Long.MIN_VALUE;
        long readySequence = Long.MIN_VALUE;
        String className = "WARRIOR";
        String lifeState = "ALIVE";
        int hp;
        int ht;
        int position;
        int shielding;

        Member(String playerId) { this.playerId = playerId; }

        void clearReady() {
            ready = false;
            readySeed = Long.MIN_VALUE;
            readySequence = Long.MIN_VALUE;
        }

        void clearResumeSecrets() {
            if (resumeSecretHash != null) Arrays.fill(resumeSecretHash, (byte) 0);
            if (previousResumeSecretHash != null) Arrays.fill(previousResumeSecretHash, (byte) 0);
            resumeSecretHash = null;
            previousResumeSecretHash = null;
            resumeSecretExpiresAt = 0L;
            previousResumeSecretExpiresAt = 0L;
        }
    }

    private final String authorityId = UUID.randomUUID().toString();
    private final SecureRandom random = new SecureRandom();
    private final NativeRoomAuthorityPort nativePort;
    private final TimeSource timeSource;
    private final Map<String, Session> sessionsByConnection = new LinkedHashMap<>();
    private final Map<String, Invitation> invitationsByHash = new LinkedHashMap<>();
    private final Map<String, PendingChallenge> challengesById = new LinkedHashMap<>();
    private final LinkedHashMap<String, Member> members = new LinkedHashMap<>();
    private final Session hostSession;
    /** The single in-flight Native world mutation allowed for the entire room. */
    private volatile NativeMutationLease activeNativeMutationLease;
    private long nativeMutationLeaseGeneration;
    /** Disconnect effects are held until the active Actor transaction has unwound and released. */
    private final Map<String, DeferredDisconnect> deferredDisconnectsByConnection = new LinkedHashMap<>();

    private String gameMode;
    private String ownerId;
    private String storedRoomStatus = "LOBBY";
    private String gameStatus = "LOBBY";
    private boolean roomCreated;
    private boolean roomClosed;
    private int survivalMaxDepth;

    public LocalRoomAuthority(String hostPlayerId, String hostConnectionId,
                              NativeRoomAuthorityPort nativePort) {
        this(hostPlayerId, hostConnectionId, nativePort, SYSTEM_TIME);
    }

    LocalRoomAuthority(String hostPlayerId, String hostConnectionId,
                       NativeRoomAuthorityPort nativePort, TimeSource timeSource) {
        requireIdentifier(hostPlayerId, "LOCAL_HOST_PLAYER_ID_INVALID");
        requireIdentifier(hostConnectionId, "LOCAL_HOST_CONNECTION_REQUIRED");
        if (nativePort == null) throw new IllegalArgumentException("NATIVE_AUTHORITY_REQUIRED");
        if (timeSource == null) throw new IllegalArgumentException("TIME_SOURCE_REQUIRED");
        this.nativePort = nativePort;
        this.timeSource = timeSource;
        hostSession = new Session(authorityId, hostConnectionId, hostPlayerId,
                Role.HOST, randomBytes(32));
        sessionsByConnection.put(hostConnectionId, hostSession);
    }

    public Session getHostSession() { return hostSession; }
    /** One-use invite ticket. Share out of band; the ticket itself is never sent over the socket. */
    public synchronized String createInvitation(Session host) {
        requireCurrentSession(host);
        if (host.role != Role.HOST || !roomCreated || roomClosed || !"LOBBY".equals(gameStatus)) {
            throw new IllegalStateException("ROOM_INVITATION_FORBIDDEN");
        }
        purgeExpiredCredentials();
        if (invitationsByHash.size() >= MAX_INVITATIONS) {
            throw new IllegalStateException("ROOM_INVITATION_LIMIT");
        }
        String ticket = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
        byte[] secretHash = sha256(ticket.getBytes(StandardCharsets.UTF_8));
        invitationsByHash.put(base64(secretHash),
                new Invitation(secretHash, timeSource.nowMillis() + INVITE_TTL_MS));
        return ticket;
    }

    /** Called by the host adapter after a peer socket is accepted; connectionId is host-generated. */
    public synchronized InviteChallenge beginPeerAuthentication(String connectionId) {
        requireIdentifier(connectionId, "ROOM_CONNECTION_ID_INVALID");
        purgeExpiredCredentials();
        if (sessionsByConnection.containsKey(connectionId)) {
            throw new IllegalStateException("ROOM_CONNECTION_ALREADY_AUTHENTICATED");
        }
        if (challengesById.size() >= MAX_CHALLENGES) {
            throw new IllegalStateException("ROOM_CHALLENGE_LIMIT");
        }
        String challengeId = UUID.randomUUID().toString();
        String nonce = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(32));
        InviteChallenge challenge = new InviteChallenge(authorityId, connectionId, challengeId, nonce);
        for (PendingChallenge pending : challengesById.values()) {
            if (connectionId.equals(pending.challenge.getConnectionId())) {
                throw new IllegalStateException("ROOM_CONNECTION_CHALLENGE_PENDING");
            }
        }
        challengesById.put(challengeId, new PendingChallenge(challenge,
                timeSource.nowMillis() + CHALLENGE_TTL_MS));
        return challenge;
    }

    /** Cancels only the exact still-pending challenge for a peer that closed before authentication. */
    synchronized boolean cancelPeerAuthentication(InviteChallenge challenge) {
        if (challenge == null) return false;
        PendingChallenge pending = challengesById.get(challenge.challengeId);
        if (pending == null || !sameChallenge(pending.challenge, challenge)) return false;
        challengesById.remove(challenge.challengeId);
        return true;
    }

    /** Guest-side helper. Only an HMAC proof is sent; the invitation ticket is not. */
    public static String createInvitationProof(String ticket, InviteChallenge challenge) {
        if (ticket == null || ticket.length() < 40 || challenge == null) {
            throw new IllegalArgumentException("ROOM_INVITATION_PROOF_INVALID");
        }
        return base64(hmac(sha256(ticket.getBytes(StandardCharsets.UTF_8)), challengeContext(challenge)));
    }

    /** Guest-side derivation; must match the key bound to the host-side authenticated Session. */
    public static byte[] deriveInvitationSessionKey(String ticket, InviteChallenge challenge) {
        if (ticket == null || ticket.length() < 40 || challenge == null) {
            throw new IllegalArgumentException("ROOM_INVITATION_PROOF_INVALID");
        }
        byte[] secretHash = sha256(ticket.getBytes(StandardCharsets.UTF_8));
        try {
            return hmac(secretHash, ("SPD-LOCAL-ROOM-SESSION\n"
                    + new String(challengeContext(challenge), StandardCharsets.UTF_8))
                    .getBytes(StandardCharsets.UTF_8));
        } finally {
            Arrays.fill(secretHash, (byte) 0);
        }
    }

    /** Guest-side proof for a persisted member credential; the credential itself never goes on wire. */
    public static String createResumeProof(String credential, String playerId, InviteChallenge challenge) {
        if (!isResumeCredential(credential) || !isPlayerId(playerId) || challenge == null) {
            throw new IllegalArgumentException("ROOM_RESUME_PROOF_INVALID");
        }
        byte[] secretHash = sha256(credential.getBytes(StandardCharsets.UTF_8));
        try {
            return base64(hmac(secretHash, resumeProofContext(playerId, challenge)));
        } finally {
            Arrays.fill(secretHash, (byte) 0);
        }
    }

    /** Guest-side session-key derivation for the resume authentication transcript. */
    public static byte[] deriveResumeSessionKey(
            String credential, String playerId, InviteChallenge challenge) {
        if (!isResumeCredential(credential) || !isPlayerId(playerId) || challenge == null) {
            throw new IllegalArgumentException("ROOM_RESUME_PROOF_INVALID");
        }
        byte[] secretHash = sha256(credential.getBytes(StandardCharsets.UTF_8));
        try {
            return hmac(secretHash, resumeSessionContext(playerId, challenge));
        } finally {
            Arrays.fill(secretHash, (byte) 0);
        }
    }

    /** Guest-side rotation derives the next credential from the fresh authenticated transcript. */
    public static String derivePendingResumeCredential(
            byte[] sessionKey, String playerId, InviteChallenge challenge) {
        if (sessionKey == null || sessionKey.length < 32 || !isPlayerId(playerId) || challenge == null) {
            throw new IllegalArgumentException("ROOM_RESUME_CREDENTIAL_DERIVATION_INVALID");
        }
        byte[] nextCredential = hmac(sessionKey, resumeCredentialContext(playerId, challenge));
        try {
            return base64(nextCredential);
        } finally {
            Arrays.fill(nextCredential, (byte) 0);
        }
    }

    /** Verifies a fresh challenge, consumes the one-use ticket and assigns an authority-owned ID. */
    public synchronized Session authenticatePeer(InviteChallenge supplied, String proof) {
        if (supplied == null || proof == null || proof.trim().isEmpty()) return null;
        purgeExpiredCredentials();
        PendingChallenge pending = challengesById.get(supplied.challengeId);
        if (pending == null || !sameChallenge(pending.challenge, supplied)
                || sessionsByConnection.containsKey(supplied.connectionId)) return null;

        byte[] response;
        try {
            response = Base64.getUrlDecoder().decode(proof);
        } catch (IllegalArgumentException malformed) {
            challengesById.remove(supplied.challengeId);
            return null;
        }
        String matchedKey = null;
        byte[] matchedSecret = null;
        byte[] context = challengeContext(supplied);
        for (Map.Entry<String, Invitation> entry : invitationsByHash.entrySet()) {
            byte[] expected = hmac(entry.getValue().secretHash, context);
            if (MessageDigest.isEqual(expected, response)) {
                matchedKey = entry.getKey();
                matchedSecret = entry.getValue().secretHash;
                break;
            }
        }
        challengesById.remove(supplied.challengeId);
        if (matchedKey == null || matchedSecret == null) return null;
        invitationsByHash.remove(matchedKey);

        String assignedPlayerId = UUID.randomUUID().toString();
        byte[] frameKey = hmac(matchedSecret,
                ("SPD-LOCAL-ROOM-SESSION\n" + new String(context, StandardCharsets.UTF_8))
                        .getBytes(StandardCharsets.UTF_8));
        byte[] pendingResumeSecret = hmac(frameKey, resumeCredentialContext(assignedPlayerId, supplied));
        Session session;
        try {
            session = new Session(authorityId, supplied.connectionId,
                    assignedPlayerId, Role.GUEST, frameKey, pendingResumeSecret, null, false);
        } finally {
            Arrays.fill(frameKey, (byte) 0);
            Arrays.fill(pendingResumeSecret, (byte) 0);
            Arrays.fill(matchedSecret, (byte) 0);
        }
        sessionsByConnection.put(session.connectionId, session);
        return session;
    }

    /**
     * Authenticates a returning room member. Resumption is intentionally limited to the lobby:
     * in-match resume requires a validated Native world restore and remains unavailable.
     * The member's saved hash is not rotated until JOIN_ROOM commits on this connection.
     */
    public synchronized Session authenticateResumePeer(
            InviteChallenge supplied, String playerId, String proof) {
        if (supplied == null || !isPlayerId(playerId) || proof == null) return null;
        if (!proof.matches("[A-Za-z0-9_-]{43}")) {
            challengesById.remove(supplied.challengeId);
            return null;
        }
        purgeExpiredCredentials();
        PendingChallenge pending = challengesById.get(supplied.challengeId);
        if (pending == null || !sameChallenge(pending.challenge, supplied)
                || sessionsByConnection.containsKey(supplied.connectionId)) return null;

        Member member = members.get(playerId);
        if (member == null || member.connected || member.resumeSecretHash == null
                || !roomCreated || roomClosed || !"LOBBY".equals(gameStatus)
                || !"LOBBY".equals(storedRoomStatus)) {
            challengesById.remove(supplied.challengeId);
            return null;
        }
        for (Session active : sessionsByConnection.values()) {
            if (playerId.equals(active.playerId)) {
                challengesById.remove(supplied.challengeId);
                return null;
            }
        }

        byte[] response;
        try {
            response = Base64.getUrlDecoder().decode(proof);
        } catch (IllegalArgumentException malformed) {
            challengesById.remove(supplied.challengeId);
            return null;
        }
        byte[] context = resumeProofContext(playerId, supplied);
        long now = timeSource.nowMillis();
        byte[] matchedSecretHash = member.resumeSecretHash;
        boolean matched = false;
        if (matchedSecretHash != null
                && (member.resumeSecretExpiresAt <= 0L || now <= member.resumeSecretExpiresAt)) {
            byte[] expected = hmac(matchedSecretHash, context);
            try {
                matched = MessageDigest.isEqual(expected, response);
            } finally {
                Arrays.fill(expected, (byte) 0);
            }
        }
        if (!matched && member.previousResumeSecretHash != null
                && now <= member.previousResumeSecretExpiresAt) {
            matchedSecretHash = member.previousResumeSecretHash;
            byte[] expected = hmac(matchedSecretHash, context);
            try {
                matched = MessageDigest.isEqual(expected, response);
            } finally {
                Arrays.fill(expected, (byte) 0);
            }
        }
        challengesById.remove(supplied.challengeId);
        if (!matched) return null;

        byte[] frameKey = hmac(matchedSecretHash, resumeSessionContext(playerId, supplied));
        byte[] nextCredential = hmac(frameKey, resumeCredentialContext(playerId, supplied));
        Session session;
        try {
            session = new Session(authorityId, supplied.connectionId,
                    playerId, Role.GUEST, frameKey, nextCredential, matchedSecretHash, true);
        } finally {
            Arrays.fill(frameKey, (byte) 0);
            Arrays.fill(nextCredential, (byte) 0);
            Arrays.fill(response, (byte) 0);
        }
        sessionsByConnection.put(session.connectionId, session);
        return session;
    }

    private int connectedMemberCount() {
        int connected = 0;
        for (Member member : members.values()) {
            if (member.connected) connected++;
        }
        return connected;
    }

    /**
     * Acquires the one room-wide Native mutation reservation for an authenticated member.
     * This is not an ACTION/MOVE allowlist or executor; callers still own per-actor deduplication
     * and must supply the expected immutable world identity.
     */
    /**
     * Builds and reserves one internal MOVE request for the local LAN host. This API never
     * accepts a client wire envelope: every world field is sourced from the current authority
     * state and the authenticated host session. All checks and lease acquisition run on Render.
     */
    public synchronized NativeMoveAdmission admitLocalHostNativeMoveRequest(
            Session principal, String requestId, int fromPosition, int targetPosition, long expectedLevelSeed) {
        if (!nativePort.isOnGameThread()) {
            return new NativeMoveAdmission(null, null, "ROOM_AUTHORITY_WRONG_THREAD");
        }
        if (!isCurrentSession(principal)) {
            return new NativeMoveAdmission(null, null, "ROOM_SESSION_UNAUTHENTICATED");
        }
        if (principal != hostSession || principal.role != Role.HOST) {
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_HOST_SESSION_REQUIRED");
        }
        if (requestId == null || requestId.trim().isEmpty()
                || requestId.length() > NativeMoveTransaction.MAX_REQUEST_ID_LENGTH
                || fromPosition < 0 || targetPosition < 0 || fromPosition == targetPosition) {
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_REQUEST_INVALID");
        }
        if (principal.roomDepartureCommitted || !roomCreated || roomClosed
                || !"PLAYING".equals(gameStatus) || !"PLAYING".equals(storedRoomStatus)) {
            return new NativeMoveAdmission(null, null, "ROOM_MATCH_NOT_PLAYING");
        }
        if (!"COOP_DUNGEON".equals(gameMode) || !nativePort.supportsGameMode(gameMode)) {
            return new NativeMoveAdmission(null, null, "UNSUPPORTED_GAME_MODE");
        }
        Member member = members.get(principal.playerId);
        if (member == null || !member.connected) {
            return new NativeMoveAdmission(null, null, "ROOM_MEMBERSHIP_REQUIRED");
        }
        if (!"ALIVE".equals(member.lifeState) || member.hp < 1) {
            return new NativeMoveAdmission(null, null, "ROOM_PLAYER_NOT_ALIVE");
        }
        if (member.position != fromPosition) {
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_SOURCE_POSITION_MISMATCH");
        }
        WorldState world = currentWorld();
        Long currentLevelSeed = nativePort.currentLevelSeed();
        if (world == null || currentLevelSeed == null || currentLevelSeed.longValue() != expectedLevelSeed
                || !world.completeSnapshot || world.transitionPending || world.branch != 0
                || !world.publisherReady || world.seed < 0L
                || world.seed > NativeMoveTransaction.MAX_SAFE_INTEGER
                || world.sequence < 0L || world.sequence >= NativeMoveTransaction.MAX_SAFE_INTEGER
                || world.depth < 1 || world.publisherPlayerId == null
                || world.publisherPlayerId.trim().isEmpty() || world.publisherTerm < 0L
                || world.publisherTerm > NativeMoveTransaction.MAX_SAFE_INTEGER) {
            return new NativeMoveAdmission(null, null, "ROOM_WORLD_NOT_SYNCHRONIZED");
        }

        com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero localHero;
        try {
            localHero = nativePort.resolveAuthenticatedLocalHero(principal.playerId);
        } catch (RuntimeException unavailable) {
            localHero = null;
        }
        if (localHero == null || localHero instanceof com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero
                || !nativePort.isBoundToAuthenticatedLocalHero(principal.playerId, localHero)) {
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_LOCAL_HERO_IDENTITY_REQUIRED");
        }

        NativeMoveTransaction.Request request = new NativeMoveTransaction.Request(
                principal.playerId, requestId, world.seed, currentLevelSeed.longValue(), world.sequence,
                world.depth, world.branch, world.publisherPlayerId, world.publisherTerm,
                fromPosition, targetPosition);
        if (!request.isValid()) {
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_REQUEST_INVALID");
        }

        NativeMutationLeaseResult acquired = acquireNativeMutationLease(principal, request.requestId,
                request.expectedSeed, request.expectedSequence, request.expectedDepth, request.expectedBranch,
                request.expectedPublisherId, request.expectedPublisherTerm);
        if (!acquired.isAcquired()) {
            return new NativeMoveAdmission(null, null, acquired.getErrorCode());
        }
        NativeMutationLease lease = acquired.getLease();
        if (!lease.isBoundToLocalHeroOnGameThread(localHero)) {
            if (!lease.release()) {
                return new NativeMoveAdmission(null, lease, "NATIVE_MOVE_LOCAL_HERO_LEASE_RELEASE_FAILED");
            }
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_LOCAL_HERO_IDENTITY_CHANGED");
        }
        return new NativeMoveAdmission(request, lease, null);
    }

    /** Validates a signed guest MOVE and atomically reserves the room. Does not start Actor work. */
    public synchronized NativeMoveAdmission admitRemoteNativeMoveRequest(Session principal, NetworkMessage message) {
        if (!nativePort.isOnGameThread()) return new NativeMoveAdmission(null, null, "ROOM_AUTHORITY_WRONG_THREAD");
        if (!isCurrentSession(principal)) return new NativeMoveAdmission(null, null, "ROOM_SESSION_UNAUTHENTICATED");
        if (principal.role != Role.GUEST) return new NativeMoveAdmission(null, null, "NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE");
        if (message == null || message.messageType != MessageType.NATIVE_MOVE_REQUEST
                || !NetworkMessage.PROTOCOL_VERSION.equals(message.protocolVersion))
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_ENVELOPE_INVALID");
        if (principal.roomDepartureCommitted || !roomCreated || roomClosed
                || !"PLAYING".equals(gameStatus) || !"PLAYING".equals(storedRoomStatus))
            return new NativeMoveAdmission(null, null, "ROOM_MATCH_NOT_PLAYING");
        if (!"COOP_DUNGEON".equals(gameMode) || !nativePort.supportsGameMode(gameMode))
            return new NativeMoveAdmission(null, null, "UNSUPPORTED_GAME_MODE");
        Member member = members.get(principal.playerId);
        if (member == null || !member.connected) return new NativeMoveAdmission(null, null, "ROOM_MEMBERSHIP_REQUIRED");
        if (!"ALIVE".equals(member.lifeState) || member.hp < 1)
            return new NativeMoveAdmission(null, null, "ROOM_PLAYER_NOT_ALIVE");
        WorldState world = currentWorld();
        Long levelSeed = nativePort.currentLevelSeed();
        if (world == null || levelSeed == null || !world.completeSnapshot || world.transitionPending
                || world.branch != 0 || !world.publisherReady)
            return new NativeMoveAdmission(null, null, "ROOM_WORLD_NOT_SYNCHRONIZED");
        NativeMoveTransaction.Request request = NativeMoveRequestParser.parse(
                this, principal, message, world, levelSeed);
        if (request == null) return new NativeMoveAdmission(null, null, "NATIVE_MOVE_REQUEST_INVALID_OR_STALE");
        if (member.position != request.fromPosition)
            return new NativeMoveAdmission(null, null, "NATIVE_MOVE_SOURCE_POSITION_MISMATCH");
        NativeMutationLeaseResult result = acquireNativeMutationLease(principal, request.requestId,
                request.expectedSeed, request.expectedSequence, request.expectedDepth, request.expectedBranch,
                request.expectedPublisherId, request.expectedPublisherTerm);
        if (!result.isAcquired()) return new NativeMoveAdmission(null, null, result.getErrorCode());
        return new NativeMoveAdmission(request, result.getLease(), null);
    }
    public synchronized NativeMutationLeaseResult acquireNativeMutationLease(
            Session principal, String requestId, long expectedSeed, long expectedSequence,
            int expectedDepth, int expectedBranch, String expectedPublisherPlayerId,
            long expectedPublisherTerm) {
        if (!nativePort.isOnGameThread()) {
            return NativeMutationLeaseResult.rejected("ROOM_AUTHORITY_WRONG_THREAD");
        }
        if (!isCurrentSession(principal)) {
            return NativeMutationLeaseResult.rejected("ROOM_SESSION_UNAUTHENTICATED");
        }
        if (requestId == null || requestId.trim().isEmpty() || requestId.length() > 128) {
            return NativeMutationLeaseResult.rejected("INVALID_REQUEST_ID");
        }
        if (principal.processedRequests.containsKey(requestId)) {
            return NativeMutationLeaseResult.rejected("ROOM_REQUEST_ID_REUSED");
        }
        if (activeNativeMutationLease != null) {
            return NativeMutationLeaseResult.rejected("ROOM_NATIVE_MUTATION_IN_PROGRESS");
        }
        if (principal.roomDepartureCommitted || !roomCreated || roomClosed
                || !"PLAYING".equals(gameStatus) || !"PLAYING".equals(storedRoomStatus)) {
            return NativeMutationLeaseResult.rejected("ROOM_MATCH_NOT_PLAYING");
        }
        if (!"COOP_DUNGEON".equals(gameMode) || !nativePort.supportsGameMode(gameMode)) {
            return NativeMutationLeaseResult.rejected("UNSUPPORTED_GAME_MODE");
        }

        Member member = members.get(principal.playerId);
        if (member == null || !member.connected) {
            return NativeMutationLeaseResult.rejected("ROOM_MEMBERSHIP_REQUIRED");
        }
        if (!"ALIVE".equals(member.lifeState) || member.hp < 1) {
            return NativeMutationLeaseResult.rejected("ROOM_PLAYER_NOT_ALIVE");
        }
        RoomAuthorityRules.ModeRules rules = RoomAuthorityRules.forMode(gameMode);
        if (rules == null || connectedMemberCount() < rules.getMinPlayers()) {
            return NativeMutationLeaseResult.rejected("ROOM_NOT_ENOUGH_PLAYERS");
        }

        WorldState world = currentWorld();
        if (world == null || !world.completeSnapshot || world.transitionPending
                || expectedDepth < 1 || expectedBranch != 0
                || expectedSequence < 0L || expectedSequence > MAX_SAFE_INTEGER
                || world.seed != expectedSeed || world.sequence != expectedSequence
                || world.depth != expectedDepth || world.branch != expectedBranch
                || expectedPublisherPlayerId == null || expectedPublisherPlayerId.trim().isEmpty()
                || expectedPublisherPlayerId.length() > 128
                || !expectedPublisherPlayerId.equals(world.publisherPlayerId)
                || expectedPublisherTerm < 0L || expectedPublisherTerm > MAX_SAFE_INTEGER
                || world.publisherTerm != expectedPublisherTerm || !world.publisherReady) {
            return NativeMutationLeaseResult.rejected("ROOM_WORLD_NOT_SYNCHRONIZED");
        }
        if (nativeMutationLeaseGeneration >= MAX_SAFE_INTEGER) {
            return NativeMutationLeaseResult.rejected("ROOM_NATIVE_MUTATION_GENERATION_EXHAUSTED");
        }

        NativeMutationLease lease = new NativeMutationLease(
                this, principal, member, requestId, ++nativeMutationLeaseGeneration, world);
        activeNativeMutationLease = lease;
        return NativeMutationLeaseResult.acquired(lease);
    }

    private synchronized boolean isCurrentNativeMutationLeaseOnGameThread(NativeMutationLease lease) {
        if (!nativePort.isOnGameThread() || lease == null || lease.owner != this
                || activeNativeMutationLease != lease || !lease.isOpenForActorContinuation()) {
            return false;
        }
        Session principal = lease.principal;
        if (!isCurrentSession(principal) || principal.roomDepartureCommitted
                || !roomCreated || roomClosed || !"PLAYING".equals(gameStatus)
                || !"PLAYING".equals(storedRoomStatus)
                || !"COOP_DUNGEON".equals(gameMode) || !nativePort.supportsGameMode(gameMode)) {
            return false;
        }
        Member member = members.get(principal.playerId);
        if (member != lease.member || member == null || !member.connected
                || !"ALIVE".equals(member.lifeState) || member.hp < 1) return false;
        RoomAuthorityRules.ModeRules rules = RoomAuthorityRules.forMode(gameMode);
        if (rules == null || connectedMemberCount() < rules.getMinPlayers()) return false;

        WorldState world = currentWorld();
        return world != null && world.completeSnapshot && !world.transitionPending
                && world.seed == lease.seed && world.sequence == lease.sequence
                && world.depth == lease.depth && world.branch == lease.branch
                && lease.publisherPlayerId != null
                && lease.publisherPlayerId.equals(world.publisherPlayerId)
                && world.publisherTerm == lease.publisherTerm && world.publisherReady;
    }

    private synchronized boolean isNativeMutationLeaseBoundToActorOnGameThread(
            NativeMutationLease lease,
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero actor) {
        if (lease == null || lease.principal.role != Role.GUEST || actor == null
                || !isCurrentNativeMutationLeaseOnGameThread(lease)) return false;
        try {
            return nativePort.isBoundToAuthenticatedActor(lease.principal.playerId, actor);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private synchronized com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero resolveNativeMutationLeaseRemoteHeroOnGameThread(NativeMutationLease lease) {
        if (!nativePort.isOnGameThread() || lease == null || lease.principal.role != Role.GUEST
                || !isCurrentNativeMutationLeaseOnGameThread(lease)) return null;
        try {
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero actor =
                    nativePort.resolveAuthenticatedRemoteHero(lease.principal.playerId);
            return actor != null && isNativeMutationLeaseBoundToActorOnGameThread(lease, actor)
                    ? actor : null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private synchronized boolean isNativeMutationLeaseBoundToLocalHeroOnGameThread(
            NativeMutationLease lease,
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero actor) {
        if (lease == null || lease.principal.role != Role.HOST || actor == null
                || !isCurrentNativeMutationLeaseOnGameThread(lease)) return false;
        try {
            return nativePort.isBoundToAuthenticatedLocalHero(lease.principal.playerId, actor);
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private synchronized com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero
    resolveNativeMutationLeaseLocalHeroOnGameThread(NativeMutationLease lease) {
        if (!nativePort.isOnGameThread() || lease == null || lease.principal.role != Role.HOST
                || !isCurrentNativeMutationLeaseOnGameThread(lease)) return null;
        try {
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero actor =
                    nativePort.resolveAuthenticatedLocalHero(lease.principal.playerId);
            return actor != null && isNativeMutationLeaseBoundToLocalHeroOnGameThread(lease, actor)
                    ? actor : null;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private synchronized boolean quarantineNativeMutationLeaseAfterRollbackFailure(
            NativeMutationLease lease) {
        if (!nativePort.isOnGameThread() || lease == null || lease.owner != this
                || activeNativeMutationLease != lease || lease.released) return false;
        lease.quarantine();
        return true;
    }

    private boolean releaseNativeMutationLease(NativeMutationLease lease) {
        List<DeferredDisconnect> pending;
        List<Result> results = new ArrayList<>();
        synchronized (this) {
            if (!nativePort.isOnGameThread() || lease == null || lease.owner != this
                    || activeNativeMutationLease != lease || lease.released || lease.quarantined) {
                return false;
            }
            lease.released = true;
            activeNativeMutationLease = null;
            pending = new ArrayList<>(deferredDisconnectsByConnection.values());
            deferredDisconnectsByConnection.clear();

            // The reservation is cleared only after the caller has finished rollback/unwind.
            // Apply every deferred room-state effect now, still on the game/render thread.
            for (DeferredDisconnect disconnect : pending) {
                Result result;
                try {
                    result = disconnectNow(disconnect.principal);
                } catch (RuntimeException failure) {
                    result = rejected(null, disconnect.principal.playerId, "ROOM_DISCONNECT_FAILED");
                }
                results.add(result);
            }
        }
        // Complete outside the authority monitor; listeners may synchronously route deliveries.
        for (int i = 0; i < pending.size(); i++) {
            pending.get(i).completion.complete(results.get(i));
        }
        return true;
    }

    /** Revokes commit permission without releasing the reservation before Actor unwind. */
    private void revokeActiveNativeMutationLease() {
        NativeMutationLease lease = activeNativeMutationLease;
        if (lease != null) lease.revoke();
    }
    public synchronized boolean isCurrentSession(Session session) {
        return session != null && authorityId.equals(session.authorityId)
                && sessionsByConnection.get(session.connectionId) == session;
    }

    /**
     * Guest-side frame MAC over the canonical protocol envelope. The adapter must attach this
     * tag outside NetworkMessage and verify it before dispatching any frame to the room authority.
     */
    public static String createFrameAuthenticationTag(byte[] sessionKey, NetworkMessage message) {
        if (sessionKey == null || sessionKey.length < 32 || message == null) {
            throw new IllegalArgumentException("ROOM_FRAME_AUTHENTICATION_INPUT_INVALID");
        }
        return base64(hmac(sessionKey, message.toJson().getBytes(StandardCharsets.UTF_8)));
    }

    /** Host-side check binds both the HMAC and the envelope sender to the connection Session. */
    public synchronized boolean verifyAuthenticatedFrame(Session principal,
                                                          NetworkMessage message,
                                                          String authenticationTag) {
        if (!isCurrentSession(principal) || message == null || authenticationTag == null
                || message.senderId == null || !principal.playerId.equals(message.senderId)) {
            return false;
        }
        byte[] supplied;
        try {
            supplied = Base64.getUrlDecoder().decode(authenticationTag);
        } catch (IllegalArgumentException malformed) {
            return false;
        }
        try {
            byte[] expected = hmac(principal.integrityKey,
                    message.toJson().getBytes(StandardCharsets.UTF_8));
            return MessageDigest.isEqual(expected, supplied);
        } catch (RuntimeException malformedEnvelope) {
            return false;
        }
    }

    /**
     * Non-blocking command ingress for adapters that receive work away from the game thread.
     * The supplied executor must post onto the owner game/render thread. This method only
     * dispatches the existing room-authority command contract; unsupported gameplay ACTION
     * messages remain rejected by handle() and are not routed to RemoteHero by this API.
     */
    public CompletionStage<Result> handleAsync(
            Session principal, NetworkMessage command, Executor gameThreadExecutor) {
        CompletableFuture<Result> completion = new CompletableFuture<>();
        Runnable operation = () -> {
            if (!nativePort.isOnGameThread()) {
                completion.complete(rejected(command, principal == null ? null : principal.playerId,
                        "ROOM_AUTHORITY_WRONG_THREAD"));
                return;
            }
            try {
                completion.complete(handle(principal, command));
            } catch (RuntimeException failure) {
                completion.complete(rejected(command, principal == null ? null : principal.playerId,
                        "ROOM_AUTHORITY_COMMAND_FAILED"));
            }
        };

        if (nativePort.isOnGameThread()) {
            operation.run();
        } else if (gameThreadExecutor == null) {
            completion.complete(rejected(command, principal == null ? null : principal.playerId,
                    "ROOM_AUTHORITY_DISPATCHER_REQUIRED"));
        } else {
            try {
                gameThreadExecutor.execute(operation);
            } catch (RuntimeException unavailable) {
                completion.complete(rejected(command, principal == null ? null : principal.playerId,
                        "ROOM_AUTHORITY_DISPATCH_FAILED"));
            }
        }
        return completion;
    }
    public synchronized Result handle(Session principal, NetworkMessage command) {
        if (!isCurrentSession(principal)) return rejected(command, null, "ROOM_SESSION_UNAUTHENTICATED");
        if (command == null || command.messageType == null
                || !NetworkMessage.PROTOCOL_VERSION.equals(command.protocolVersion)) {
            return rejected(command, principal.playerId, "INVALID_MESSAGE_ENVELOPE");
        }
        if (!nativePort.isOnGameThread()) {
            return rejected(command, principal.playerId, "ROOM_AUTHORITY_WRONG_THREAD");
        }
        if (command.messageType == MessageType.NATIVE_MOVE_REQUEST) {
            // The signed wire type is recognized, but Native Actor/Render commit ingress is not installed.
            return rejected(command, principal.playerId, "NATIVE_MOVE_EXECUTOR_NOT_CONNECTED");
        }
        if (!RoomAuthorityProtocol.isClientCommand(command.messageType)) {
            return rejected(command, principal.playerId, "UNSUPPORTED_ROOM_OPERATION");
        }
        if (command.requestId == null || command.requestId.trim().isEmpty()
                || command.requestId.length() > 128) {
            return rejected(command, principal.playerId, "INVALID_REQUEST_ID");
        }
        final String fingerprint;
        try {
            fingerprint = base64(sha256(command.toJson().getBytes(StandardCharsets.UTF_8)));
        } catch (RuntimeException malformedEnvelope) {
            return rejected(command, principal.playerId, "INVALID_MESSAGE_ENVELOPE");
        }
        CachedRequest previous = principal.processedRequests.get(command.requestId);
        if (previous != null) {
            if (!previous.fingerprint.equals(fingerprint)) {
                return rejected(command, principal.playerId, "ROOM_REQUEST_ID_REUSED");
            }
            return replayCachedResult(principal, command, previous.receipt);
        }
        if (activeNativeMutationLease != null) {
            return rejected(command, principal.playerId, "ROOM_NATIVE_MUTATION_IN_PROGRESS");
        }
        if (principal.roomDepartureCommitted) {
            return rejected(command, principal.playerId, "ROOM_SESSION_ROOM_LEFT");
        }
        if (principal.processedRequests.size() >= MAX_CACHED_REQUESTS_PER_SESSION) {
            return rejected(command, principal.playerId, "ROOM_REQUEST_LIMIT");
        }

        JsonValue payload;
        try {
            payload = new JsonReader().parse(command.payloadJson == null ? "{}" : command.payloadJson);
        } catch (RuntimeException malformed) {
            Result invalid = rejected(command, principal.playerId, "INVALID_ROOM_OPERATION");
            principal.processedRequests.put(command.requestId, new CachedRequest(fingerprint, invalid, principal.playerId));
            return invalid;
        }
        if (payload == null || !payload.isObject()) {
            Result invalid = rejected(command, principal.playerId, "INVALID_ROOM_OPERATION");
            principal.processedRequests.put(command.requestId, new CachedRequest(fingerprint, invalid, principal.playerId));
            return invalid;
        }

        Result result;
        switch (command.messageType) {
            case CREATE_ROOM: result = createRoom(principal, command, payload); break;
            case JOIN_ROOM: result = joinRoom(principal, command); break;
            case HERO_SELECT: result = selectHeroClass(principal, command, payload); break;
            case READY: result = setReady(principal, command, payload); break;
            case MATCH_START: result = matchStart(principal, command, payload); break;
            case LEAVE: result = leaveRoom(principal, command); break;
            default: result = rejected(command, principal.playerId, "UNSUPPORTED_ROOM_OPERATION");
        }
        principal.processedRequests.put(command.requestId, new CachedRequest(fingerprint, result, principal.playerId));
        return result;
    }

    private Result replayCachedResult(Session principal, NetworkMessage request, Result receipt) {
        List<Delivery> deliveries = new ArrayList<>();
        WorldState world = currentWorld();
        long currentSequence = world == null ? 0L : world.sequence;
        for (Delivery delivery : receipt.getDeliveries()) {
            NetworkMessage previous = delivery.getMessage();
            NetworkMessage response = new NetworkMessage(previous.messageType, previous.payloadJson);
            response.requestId = request.requestId;
            response.sequence = currentSequence;
            response.senderId = previous.senderId;
            addDirect(deliveries, principal.playerId, response);
        }
        if (receipt.isAccepted()) {
            appendDirectRoomState(deliveries, principal.playerId, "REQUEST_REPLAY");
        }
        return new Result(receipt.isAccepted(), receipt.getErrorCode(), deliveries);
    }

    /**
     * Asynchronous disconnect. If a Native mutation is in flight, this immediately revokes its
     * commit token but defers every room/world state effect until the owning Actor releases the
     * exact lease after rollback or unwind. Completion is delivered on the game/render thread.
     */
    public CompletionStage<Result> disconnectAsync(Session principal) {
        synchronized (this) {
            if (!isCurrentSession(principal)) {
                return CompletableFuture.completedFuture(emptyResult(false, "ROOM_SESSION_STALE"));
            }
            if (!nativePort.isOnGameThread()) {
                return CompletableFuture.completedFuture(
                        rejected(null, principal.playerId, "ROOM_AUTHORITY_WRONG_THREAD"));
            }
            NativeMutationLease lease = activeNativeMutationLease;
            if (lease != null) {
                lease.revoke();
                DeferredDisconnect existing = deferredDisconnectsByConnection.get(principal.connectionId);
                if (existing != null) {
                    return existing.principal == principal
                            ? existing.completion
                            : CompletableFuture.completedFuture(emptyResult(false, "ROOM_SESSION_STALE"));
                }
                DeferredDisconnect deferred = new DeferredDisconnect(principal);
                deferredDisconnectsByConnection.put(principal.connectionId, deferred);
                return deferred.completion;
            }
            return CompletableFuture.completedFuture(disconnectNow(principal));
        }
    }

    /**
     * Synchronous legacy disconnect. It fails closed while a mutation is in flight; production
     * transport callbacks must use disconnectAsync() so the disconnect cannot be lost.
     */
    public synchronized Result disconnect(Session principal) {
        if (!isCurrentSession(principal)) return emptyResult(false, "ROOM_SESSION_STALE");
        if (!nativePort.isOnGameThread()) {
            return rejected(null, principal.playerId, "ROOM_AUTHORITY_WRONG_THREAD");
        }
        if (activeNativeMutationLease != null) {
            revokeActiveNativeMutationLease();
            return rejected(null, principal.playerId, "ROOM_NATIVE_MUTATION_IN_PROGRESS");
        }
        return disconnectNow(principal);
    }

    /** Performs the existing room-state disconnect after no Native lease is active. */
    private Result disconnectNow(Session principal) {
        if (!isCurrentSession(principal)) return emptyResult(false, "ROOM_SESSION_STALE");
        if (!nativePort.isOnGameThread()) {
            return rejected(null, principal.playerId, "ROOM_AUTHORITY_WRONG_THREAD");
        }
        revokeActiveNativeMutationLease();
        sessionsByConnection.remove(principal.connectionId);
        if (principal.role == Role.HOST) {
            List<String> remainingRecipients = connectedMemberIdsExcept(principal.playerId);
            closeRoom();
            List<Delivery> deliveries = new ArrayList<>();
            WorldState world = currentWorld();
            if (world != null) appendDirectRoomStateToRecipients(
                    deliveries, remainingRecipients, "LOCAL_AUTHORITY_DISCONNECTED", world);
            sessionsByConnection.clear();
            invitationsByHash.clear();
            challengesById.clear();
            principal.clearTransientSecrets();
            return accepted(deliveries);
        }

        Member member = members.get(principal.playerId);
        principal.clearTransientSecrets();
        if (member == null) return emptyResult(true, null);
        member.connected = false;
        member.clearReady();
        member.resumeSecretExpiresAt = member.resumeSecretHash == null ? 0L
                : timeSource.nowMillis() + RESUME_CREDENTIAL_TTL_MS;
        WorldState world = currentWorld();
        if (world == null) return rejected(null, null, "NATIVE_AUTHORITY_UNAVAILABLE");

        List<Delivery> deliveries = new ArrayList<>();
        NetworkMessage ready = new NetworkMessage(MessageType.READY,
                "{\"playerId\":" + json(principal.playerId) + ",\"ready\":false}");
        ready.senderId = principal.playerId;
        ready.sequence = world.sequence;
        addToConnectedMembers(deliveries, ready);
        NetworkMessage left = new NetworkMessage(MessageType.PLAYER_LEFT,
                "{\"playerId\":" + json(principal.playerId) + ",\"reason\":\"DISCONNECTED\"}");
        left.senderId = principal.playerId;
        left.sequence = world.sequence;
        addToConnectedMembers(deliveries, left);

        if (!principal.playerId.equals(world.publisherPlayerId)) {
            appendRoomStateToConnectedMembers(deliveries, "MEMBER_DISCONNECTED", world);
            return accepted(deliveries);
        }

        boolean ownerDisconnected = principal.playerId.equals(ownerId);
        boolean lobby = "LOBBY".equals(gameStatus);
        boolean inMatch = "PLAYING".equals(gameStatus);
        PublisherDisconnectCommit commit;
        try {
            commit = nativePort.commitPublisherDisconnect(principal.playerId, world.seed,
                    world.sequence, world.publisherTerm, ownerDisconnected, lobby, inMatch);
        } catch (RuntimeException failure) {
            commit = null;
        }
        if (!isValidPublisherDisconnectCommit(world, principal.playerId,
                ownerDisconnected, lobby, inMatch, commit)
                || (commit != null && commit.world != null && !isCurrentNativeState(commit.world))) {
            // The old publisher has lost its authenticated connection. Keep the previous term
            // fenced by the removed Session and let the public projection move to SUSPENDED.
            appendRoomStateToConnectedMembers(deliveries, "PUBLISHER_DISCONNECT_HANDOFF_FAILED", world);
            return accepted(deliveries);
        }

        world = commit.world;
        if (commit.resetAllReadiness) {
            for (Member current : members.values()) current.clearReady();
        }
        if (ownerDisconnected && lobby && world.publisherPlayerId != null) {
            ownerId = commit.roomOwnerId;
        }
        if (commit.preservedSnapshot != null) addToConnectedMembers(deliveries, commit.preservedSnapshot);
        addToConnectedMembers(deliveries, publisherStateMessage(world,
                commit.preservedSnapshot == null
                        ? "PUBLISHER_DISCONNECTED_SNAPSHOT_UNAVAILABLE"
                        : "PUBLISHER_DISCONNECTED"));
        appendRoomStateToConnectedMembers(deliveries,
                inMatch ? (world.publisherPlayerId == null ? "PUBLISHER_UNAVAILABLE" : "PUBLISHER_RECOVERY_REQUIRED")
                        : (ownerDisconnected && lobby && world.publisherPlayerId != null
                            ? "ROOM_OWNER_HANDOFF" : "PUBLISHER_DISCONNECTED"),
                world);
        return accepted(deliveries);
    }

    private boolean isValidPublisherDisconnectCommit(WorldState previous, String disconnectedPlayerId,
            boolean ownerDisconnected, boolean lobby, boolean inMatch,
            PublisherDisconnectCommit commit) {
        if (commit == null || !commit.handoffCommitted || commit.world == null
                || !sameWorldIdentity(previous, commit.world)
                || commit.world.sequence != previous.sequence
                || previous.publisherTerm < 0L || previous.publisherTerm >= MAX_SAFE_INTEGER
                || commit.world.publisherTerm != previous.publisherTerm + 1L
                || disconnectedPlayerId.equals(commit.world.publisherPlayerId)) return false;

        if (commit.preservedSnapshot != null
                && (commit.preservedSnapshot.messageType != MessageType.SNAPSHOT
                    || commit.preservedSnapshot.sequence != commit.world.sequence
                    || commit.preservedSnapshot.payloadJson == null)) return false;

        if (commit.world.publisherPlayerId == null) {
            if (commit.world.publisherReady) return false;
        } else {
            Member replacement = members.get(commit.world.publisherPlayerId);
            if (replacement == null || !replacement.connected
                    || !"ALIVE".equals(replacement.lifeState)
                    || commit.preservedSnapshot == null) return false;
            // Worker marks a replacement ready immediately outside active PLAYING; while a
            // match is active it stays RECOVERING until its Native rebase is validated.
            if (commit.world.publisherReady == inMatch) return false;
        }

        if (ownerDisconnected && lobby && commit.world.publisherPlayerId != null) {
            if (!commit.world.publisherPlayerId.equals(commit.roomOwnerId)
                    || !commit.resetAllReadiness) return false;
        } else {
            if (commit.resetAllReadiness) return false;
            if (commit.roomOwnerId != null && !java.util.Objects.equals(ownerId, commit.roomOwnerId)) {
                return false;
            }
        }
        return true;
    }

    private Result createRoom(Session principal, NetworkMessage command, JsonValue payload) {
        if (principal.role != Role.HOST) return rejected(command, principal.playerId, "ROOM_CREATE_FORBIDDEN");
        if (roomCreated || roomClosed || !"LOBBY".equals(gameStatus)) {
            return rejected(command, principal.playerId, roomClosed ? "ROOM_CLOSED" : "ROOM_ALREADY_EXISTS");
        }
        JsonValue modeValue = payload.get("gameMode");
        String mode = modeValue != null && modeValue.isString()
                ? modeValue.asString().trim().toUpperCase() : "COOP_DUNGEON";
        if (RoomAuthorityRules.forMode(mode) == null || !nativePort.supportsGameMode(mode)) {
            return rejected(command, principal.playerId, "UNSUPPORTED_GAME_MODE");
        }
        WorldState world = currentWorld();
        if (world == null) return rejected(command, principal.playerId, "NATIVE_AUTHORITY_UNAVAILABLE");
        if (world.depth == 0 && "SURVIVAL".equals(mode)) {
            return rejected(command, principal.playerId, "ROOM_MODE_REQUIRES_INITIAL_WORLD");
        }
        if (world.publisherPlayerId == null || world.publisherPlayerId.isEmpty()) {
            if (!nativePort.claimInitialPublisher(principal.playerId, world.seed, world.sequence)) {
                return rejected(command, principal.playerId, "ROOM_CREATOR_AUTHORITY_MISMATCH");
            }
            world = currentWorld();
        }
        if (world == null || !principal.playerId.equals(world.publisherPlayerId)
                || world.publisherTerm < 0L || world.publisherTerm > MAX_SAFE_INTEGER) {
            return rejected(command, principal.playerId, "ROOM_CREATOR_AUTHORITY_MISMATCH");
        }
        roomCreated = true;
        roomClosed = false;
        gameMode = mode;
        ownerId = principal.playerId;
        survivalMaxDepth = "SURVIVAL".equals(mode) ? world.depth : 0;
        storedRoomStatus = "LOBBY";
        gameStatus = "LOBBY";
        members.clear();
        members.put(principal.playerId, new Member(principal.playerId));

        List<Delivery> deliveries = new ArrayList<>();
        addDirect(deliveries, principal.playerId, acknowledgement(command, "CREATE_ROOM"));
        addBroadcast(deliveries, publisherStateMessage(world, "ROOM_CREATED"));
        appendRoomStateBroadcast(deliveries, "ROOM_CREATED", world);
        return accepted(deliveries);
    }

    private Result joinRoom(Session principal, NetworkMessage command) {
        if (principal.role != Role.GUEST) return rejected(command, principal.playerId, "ROOM_JOIN_FORBIDDEN");
        if (!roomCreated) return rejected(command, principal.playerId, "ROOM_NOT_FOUND");
        if (roomClosed || !"LOBBY".equals(gameStatus) || !"LOBBY".equals(storedRoomStatus)) {
            return rejected(command, principal.playerId, roomClosed ? "ROOM_CLOSED" : "ROOM_NOT_JOINABLE");
        }
        Member existing = members.get(principal.playerId);
        if (existing != null && existing.connected && principal.roomJoined) {
            List<Delivery> repeated = new ArrayList<>();
            addDirect(repeated, principal.playerId, acknowledgement(command, "JOIN_ROOM"));
            appendDirectRoomState(repeated, principal.playerId, "ALREADY_MEMBER");
            return accepted(repeated);
        }
        if (existing != null && (!principal.resumeAuthentication || existing.connected)) {
            return rejected(command, principal.playerId, "ROOM_MEMBER_ALREADY_CONNECTED");
        }
        if (existing == null && principal.resumeAuthentication) {
            return rejected(command, principal.playerId, "ROOM_RESUME_MEMBER_NOT_FOUND");
        }
        if (principal.pendingResumeSecret == null || principal.pendingResumeSecret.length != 32) {
            return rejected(command, principal.playerId, "ROOM_RESUME_CREDENTIAL_UNAVAILABLE");
        }
        RoomAuthorityRules.ModeRules rules = RoomAuthorityRules.forMode(gameMode);
        if (rules == null) return rejected(command, principal.playerId, "UNSUPPORTED_GAME_MODE");
        if (existing == null && members.size() >= rules.getMaxPlayers()) {
            return rejected(command, principal.playerId, "ROOM_FULL");
        }
        WorldState world = currentWorld();
        if (world == null) return rejected(command, principal.playerId, "NATIVE_AUTHORITY_UNAVAILABLE");

        Member joined = existing == null ? new Member(principal.playerId) : existing;
        if (existing != null) {
            joined.connected = true;
            joined.clearReady();
        }
        if (existing != null) {
            if (joined.previousResumeSecretHash != null) {
                Arrays.fill(joined.previousResumeSecretHash, (byte) 0);
            }
            joined.previousResumeSecretHash = principal.resumeSecretHashUsed == null
                    ? joined.resumeSecretHash.clone() : principal.resumeSecretHashUsed.clone();
            joined.previousResumeSecretExpiresAt = timeSource.nowMillis()
                    + RESUME_PREVIOUS_SECRET_TTL_MS;
        }
        String nextResumeCredential = principal.getPendingResumeCredential();
        if (nextResumeCredential == null || !isResumeCredential(nextResumeCredential)) {
            return rejected(command, principal.playerId, "ROOM_RESUME_CREDENTIAL_UNAVAILABLE");
        }
        byte[] rotatedResumeSecretHash = sha256(
                nextResumeCredential.getBytes(StandardCharsets.US_ASCII));
        if (joined.resumeSecretHash != null) Arrays.fill(joined.resumeSecretHash, (byte) 0);
        joined.resumeSecretHash = rotatedResumeSecretHash;
        joined.resumeSecretExpiresAt = 0L;
        members.put(principal.playerId, joined);
        principal.clearPendingResumeMaterial();
        principal.roomJoined = true;
        List<Delivery> deliveries = new ArrayList<>();
        addDirect(deliveries, principal.playerId, acknowledgement(command, "JOIN_ROOM"));
        // ROOM_STATE is the authoritative lobby membership projection. Do not fabricate a
        // PLAYER_JOINED world event or spawn position before the Native SPD adapter has created
        // and validated the remote Hero. Native actor materialization belongs to the gameplay phase.
        appendRoomStateBroadcast(deliveries, "PLAYER_JOINED_LOBBY", world);
        appendCurrentSnapshotBroadcast(deliveries, world);
        return accepted(deliveries);
    }
    private Result selectHeroClass(Session principal, NetworkMessage command, JsonValue payload) {
        Member member = members.get(principal.playerId);
        if (member == null) return rejected(command, principal.playerId, "ROOM_MEMBERSHIP_REQUIRED");
        if (!"LOBBY".equals(gameStatus)
                || !("LOBBY".equals(storedRoomStatus) || "READY".equals(storedRoomStatus))) {
            return rejected(command, principal.playerId, "HERO_SELECTION_LOCKED");
        }
        JsonValue classValue = payload == null ? null : payload.get("className");
        if (classValue == null || !classValue.isString()
                || !RoomAuthorityProtocol.isSupportedHeroClassName(classValue.asString())) {
            return rejected(command, principal.playerId, "INVALID_HERO_CLASS");
        }
        WorldState world = currentWorld();
        if (world == null) return rejected(command, principal.playerId, "NATIVE_AUTHORITY_UNAVAILABLE");

        String selectedClass = classValue.asString();
        if (!selectedClass.equals(member.className)) {
            member.clearReady();
            // A new class invalidates the old Native proof; do not retain its combat values.
            member.hp = 0;
            member.ht = 0;
            member.position = 0;
            member.shielding = 0;
            member.className = selectedClass;
            member.lifeState = "ALIVE";
            storedRoomStatus = "LOBBY";
        }

        List<Delivery> deliveries = new ArrayList<>();
        addDirect(deliveries, principal.playerId, acknowledgement(command, "HERO_SELECT"));
        appendRoomStateBroadcast(deliveries, "HERO_CLASS_CHANGED", world);
        return accepted(deliveries);
    }

    private Result setReady(Session principal, NetworkMessage command, JsonValue payload) {
        Member member = members.get(principal.playerId);
        if (member == null) return rejected(command, principal.playerId, "ROOM_MEMBERSHIP_REQUIRED");
        if (!"LOBBY".equals(gameStatus) || !"LOBBY".equals(storedRoomStatus)) {
            return rejected(command, principal.playerId, "READY_STATE_LOCKED");
        }
        JsonValue readyValue = payload.get("ready");
        if (readyValue == null || !readyValue.isBoolean()) {
            return rejected(command, principal.playerId, "INVALID_READY_STATE");
        }
        WorldState world = currentWorld();
        if (world == null) return rejected(command, principal.playerId, "NATIVE_AUTHORITY_UNAVAILABLE");

        if (!readyValue.asBoolean()) {
            member.clearReady();
        } else {
            long seed = safeLong(payload.get("seed"), Long.MIN_VALUE);
            long sequence = safeLong(payload.get("sequence"), Long.MIN_VALUE);
            if (seed != world.seed || sequence != world.sequence) {
                return rejected(command, principal.playerId, "ROOM_WORLD_NOT_SYNCHRONIZED");
            }
            if (!isSnapshotReady(world)) {
                return rejected(command, principal.playerId, "ROOM_START_SNAPSHOT_REQUIRED");
            }
            JsonValue classValue = payload.get("className");
            JsonValue heroValue = payload.get("heroStateJson");
            if (classValue == null || !classValue.isString()
                    || heroValue == null || !heroValue.isString()) {
                return rejected(command, principal.playerId, "INVALID_NATIVE_READY_STATE");
            }
            ValidatedHeroState validated = nativePort.validateReadyProof(
                    principal.playerId, classValue.asString(), heroValue.asString(), seed, sequence);
            if (!isValidValidatedHeroState(validated, classValue.asString())) {
                return rejected(command, principal.playerId, "INVALID_NATIVE_READY_STATE");
            }
            member.className = validated.className;
            member.lifeState = validated.lifeState;
            member.hp = validated.hp;
            member.ht = validated.ht;
            member.position = validated.position;
            member.shielding = validated.shielding;
            member.ready = true;
            member.readySeed = seed;
            member.readySequence = sequence;
        }

        List<Delivery> deliveries = new ArrayList<>();
        addDirect(deliveries, principal.playerId, acknowledgement(command, "READY"));
        NetworkMessage ready = new NetworkMessage(MessageType.READY,
                "{\"playerId\":" + json(principal.playerId) + ",\"ready\":" + readyValue.asBoolean()
                        + ",\"seed\":" + world.seed + ",\"sequence\":" + world.sequence + "}");
        ready.senderId = principal.playerId;
        ready.sequence = world.sequence;
        addBroadcast(deliveries, ready);
        appendRoomStateBroadcast(deliveries, "READY_CHANGED", world);
        return accepted(deliveries);
    }

    private Result matchStart(Session principal, NetworkMessage command, JsonValue payload) {
        if (!roomCreated || roomClosed) {
            return rejected(command, principal.playerId, roomClosed ? "ROOM_CLOSED" : "ROOM_NOT_FOUND");
        }
        String operation = stringValue(payload.get("operation"), "START").toUpperCase();
        if ("CANCEL".equals(operation)) {
            if (!principal.playerId.equals(ownerId) || !"LOBBY".equals(gameStatus)) {
                return rejected(command, principal.playerId, "ROOM_START_CANCEL_FORBIDDEN");
            }
            for (Member member : members.values()) member.clearReady();
            storedRoomStatus = "LOBBY";
            WorldState world = currentWorld();
            if (world == null) {
                return rejected(command, principal.playerId, "NATIVE_AUTHORITY_UNAVAILABLE");
            }
            List<Delivery> deliveries = new ArrayList<>();
            addDirect(deliveries, principal.playerId, acknowledgement(command, "CANCEL_MATCH_START"));
            appendRoomStateBroadcast(deliveries, "MATCH_START_CANCELLED", world);
            return accepted(deliveries);
        }
        if (!"START".equals(operation)) {
            return rejected(command, principal.playerId, "INVALID_MATCH_START_OPERATION");
        }
        if (!members.containsKey(principal.playerId) || !principal.playerId.equals(ownerId)) {
            return rejected(command, principal.playerId, "MATCH_START_AUTHORITY_REQUIRED");
        }
        WorldState world = currentWorld();
        RoomAuthorityRules.ModeRules rules = RoomAuthorityRules.forMode(gameMode);
        if (world == null) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_UNAVAILABLE");
        }
        if (rules == null || !nativePort.supportsGameMode(gameMode)) {
            return rejected(command, principal.playerId, "UNSUPPORTED_GAME_MODE");
        }
        if (!principal.playerId.equals(world.publisherPlayerId)) {
            return rejected(command, principal.playerId, "MATCH_START_AUTHORITY_REQUIRED");
        }
        if (!"LOBBY".equals(gameStatus) || !"LOBBY".equals(storedRoomStatus)) {
            return rejected(command, principal.playerId, "MATCH_ALREADY_STARTED");
        }
        if (members.size() < rules.getMinPlayers()) {
            return rejected(command, principal.playerId, "ROOM_NOT_ENOUGH_PLAYERS");
        }
        if ("SURVIVAL".equals(gameMode) && (world.depth < 1 || world.depth > 100 || world.branch != 0)) {
            return rejected(command, principal.playerId, "SURVIVAL_DEPTH_INVALID");
        }
        for (Member member : members.values()) {
            if (!member.connected || !isReadyProofCurrent(member, world)) {
                return rejected(command, principal.playerId, "ROOM_PLAYERS_NOT_READY");
            }
            if ("SURVIVAL".equals(gameMode) && (!"ALIVE".equals(member.lifeState) || member.hp <= 0)) {
                return rejected(command, principal.playerId, "SURVIVAL_PLAYER_NOT_ALIVE");
            }
        }
        long seed = safeLong(payload.get("seed"), Long.MIN_VALUE);
        long sequence = safeLong(payload.get("sequence"), Long.MIN_VALUE);
        if (seed != world.seed || sequence != world.sequence) {
            return rejected(command, principal.playerId, "ROOM_WORLD_NOT_SYNCHRONIZED");
        }
        if (!isSnapshotReady(world)) {
            return rejected(command, principal.playerId, "ROOM_START_SNAPSHOT_REQUIRED");
        }
        if (!world.publisherReady) {
            return rejected(command, principal.playerId, "ROOM_START_PUBLISHER_NOT_READY");
        }
        if (world.transitionPending) {
            return rejected(command, principal.playerId, "ROOM_START_TRANSITION_PENDING");
        }

        List<MemberView> roster = memberViews(world);
        if (!nativePort.canStartMatch(gameMode, seed, sequence, roster)) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_REJECTED_MATCH_START");
        }
        NetworkMessage snapshot = nativePort.buildCurrentSnapshotMessage();
        if (snapshot == null || snapshot.messageType != MessageType.SNAPSHOT
                || snapshot.sequence != world.sequence || snapshot.payloadJson == null) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_SNAPSHOT_UNAVAILABLE");
        }

        gameStatus = "PLAYING";
        storedRoomStatus = "PLAYING";
        if ("SURVIVAL".equals(gameMode)) survivalMaxDepth = world.depth;
        List<Delivery> deliveries = new ArrayList<>();
        NetworkMessage start = new NetworkMessage(MessageType.MATCH_START,
                "{\"status\":\"PLAYING\",\"ownerId\":" + json(ownerId)
                        + ",\"seed\":" + world.seed + ",\"gameMode\":" + json(gameMode)
                        + ",\"survivalRulesVersion\":" + ("SURVIVAL".equals(gameMode) ? "1" : "null")
                        + ",\"depth\":" + world.depth + ",\"sequence\":" + world.sequence
                        + ",\"snapshotReady\":true}");
        start.senderId = "SERVER";
        start.sequence = world.sequence;
        addBroadcast(deliveries, start);
        addBroadcast(deliveries, snapshot);
        addDirect(deliveries, principal.playerId, acknowledgement(command, "MATCH_START"));
        appendRoomStateBroadcast(deliveries, "MATCH_STARTED", world);
        return accepted(deliveries);
    }

    private Result leaveRoom(Session principal, NetworkMessage command) {
        if (!members.containsKey(principal.playerId)) {
            return rejected(command, principal.playerId, "ROOM_MEMBERSHIP_REQUIRED");
        }

        List<Delivery> deliveries = new ArrayList<>();
        if (principal.role == Role.HOST) {
            List<String> remainingRecipients = connectedMemberIdsExcept(principal.playerId);
            closeRoom();
            WorldState world = currentWorld();
            addDirect(deliveries, principal.playerId, acknowledgement(command, "LEAVE"));
            if (world != null) {
                appendDirectRoomState(deliveries, principal.playerId, "HOST_CLOSED_ROOM");
                appendDirectRoomStateToRecipients(deliveries, remainingRecipients, "HOST_CLOSED_ROOM", world);
            }
            sessionsByConnection.entrySet().removeIf(entry -> entry.getValue() != principal);
            principal.roomDepartureCommitted = true;
            return accepted(deliveries);
        }

        WorldState beforeLeave = currentWorld();
        if (beforeLeave == null) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_UNAVAILABLE");
        }
        boolean inMatch = ("COOP_DUNGEON".equals(gameMode) || "SURVIVAL".equals(gameMode))
                && ("PLAYING".equals(gameStatus) || "ENDED".equals(gameStatus));
        if (("PLAYING".equals(gameStatus) || "ENDED".equals(gameStatus)) && !inMatch) {
            return rejected(command, principal.playerId, "LOCAL_MODE_LEAVE_UNSUPPORTED");
        }

        PlayerLeaveCommit commit;
        try {
            commit = nativePort.commitPlayerLeave(principal.playerId, beforeLeave.seed,
                    beforeLeave.sequence, inMatch);
        } catch (RuntimeException failure) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_LEAVE_UNAVAILABLE");
        }
        if (commit == null || !commit.nativeCleanupCommitted || commit.world == null
                || !sameWorldIdentity(beforeLeave, commit.world)
                || !isCurrentNativeState(commit.world)) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_LEAVE_UNAVAILABLE");
        }
        if (inMatch) {
            long leaveSequence = beforeLeave.sequence + 1L;
            long expectedWorldSequence = leaveSequence
                    + (commit.matchEndEventBatch == null ? 0L : 1L);
            if (leaveSequence > MAX_SAFE_INTEGER || expectedWorldSequence > MAX_SAFE_INTEGER
                    || commit.world.sequence != expectedWorldSequence
                    || !isCommittedLeaveEvent(commit.leaveEventBatch, principal.playerId,
                            beforeLeave.sequence, leaveSequence)) {
                return rejected(command, principal.playerId, "NATIVE_AUTHORITY_LEAVE_EVENT_INVALID");
            }
        } else if (commit.world.sequence != beforeLeave.sequence || commit.leaveEventBatch != null) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_LEAVE_EVENT_INVALID");
        }
        if (commit.matchEndEventBatch != null
                && !isCommittedEventBatch(commit.matchEndEventBatch, "MATCH_END", commit.world.sequence)) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_MATCH_END_EVENT_INVALID");
        }
        if (commit.publisherChanged != null
                && (!isValidPublisherChange(commit.publisherChanged, commit.world)
                    || commit.publisherChanged.sequence != commit.world.sequence
                    || beforeLeave.publisherTerm < 0L
                    || beforeLeave.publisherTerm >= MAX_SAFE_INTEGER
                    || commit.world.publisherTerm != beforeLeave.publisherTerm + 1L)) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_PUBLISHER_CHANGE_INVALID");
        }
        if (principal.playerId.equals(beforeLeave.publisherPlayerId)
                && commit.matchEndEventBatch == null && commit.publisherChanged == null) {
            return rejected(command, principal.playerId, "NATIVE_AUTHORITY_PUBLISHER_HANDOFF_REQUIRED");
        }

        Member departed = members.remove(principal.playerId);
        if (departed != null) departed.clearResumeSecrets();
        principal.clearPendingResumeMaterial();
        WorldState afterLeave = commit.world;
        if (commit.matchEndEventBatch != null) {
            gameStatus = "ENDED";
            storedRoomStatus = "ENDED";
        }

        addDirect(deliveries, principal.playerId, acknowledgement(command, "LEAVE"));
        appendDirectRoomState(deliveries, principal.playerId, "ROOM_LEFT");

        if (inMatch) {
            addToConnectedMembers(deliveries, commit.leaveEventBatch);
        } else {
            NetworkMessage left = new NetworkMessage(MessageType.PLAYER_LEFT,
                    "{\"playerId\":" + json(principal.playerId) + ",\"reason\":\"ROOM_LEAVE\"}");
            left.senderId = principal.playerId;
            left.sequence = afterLeave.sequence;
            addToConnectedMembers(deliveries, left);
        }
        if (commit.matchEndEventBatch != null) addToConnectedMembers(deliveries, commit.matchEndEventBatch);
        if (commit.publisherChanged != null) addToConnectedMembers(deliveries, commit.publisherChanged);
        appendRoomStateToConnectedMembers(deliveries,
                inMatch ? "PLAYER_LEFT_MATCH" : "PLAYER_LEFT_LOBBY", afterLeave);
        principal.roomDepartureCommitted = true;
        return accepted(deliveries);
    }

    private void closeRoom() {
        revokeActiveNativeMutationLease();
        roomClosed = true;
        storedRoomStatus = "CLOSED";
        gameStatus = "ENDED";
        for (Member member : members.values()) member.clearResumeSecrets();
        for (Session session : sessionsByConnection.values()) {
            if (session.role == Role.GUEST) session.clearPendingResumeMaterial();
        }
        members.clear();
        ownerId = null;
        for (Invitation invitation : invitationsByHash.values()) {
            Arrays.fill(invitation.secretHash, (byte) 0);
        }
        invitationsByHash.clear();
        challengesById.clear();
    }

    private WorldState currentWorld() {
        try {
            WorldState state = nativePort.currentWorld();
            if (state == null || state.sequence < 0L || state.sequence > MAX_SAFE_INTEGER
                    || state.depth < 0) return null;
            // Depth zero is a seed-only pre-world lobby, not a Native level or snapshot.
            if (state.depth == 0 && (state.branch != 0 || state.sequence != 0L
                    || state.completeSnapshot || state.transitionPending)) return null;
            return state;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private boolean isSnapshotReady(WorldState world) {
        return world != null && world.completeSnapshot && world.depth >= 1;
    }

    private boolean isReadyProofCurrent(Member member, WorldState world) {
        return member.ready && member.connected
                && member.readySeed == world.seed && member.readySequence == world.sequence;
    }

    private boolean isAllReady(WorldState world) {
        if (members.isEmpty()) return false;
        for (Member member : members.values()) {
            if (!member.connected || !isReadyProofCurrent(member, world)) return false;
        }
        return true;
    }

    private boolean isEnoughPlayers() {
        RoomAuthorityRules.ModeRules rules = RoomAuthorityRules.forMode(gameMode);
        return rules != null && members.size() >= rules.getMinPlayers();
    }

    private boolean isPublisherPresent(WorldState world) {
        if (world.publisherPlayerId == null) return false;
        Member publisher = members.get(world.publisherPlayerId);
        if (publisher == null || !publisher.connected) return false;
        return !("COOP_DUNGEON".equals(gameMode) || "SURVIVAL".equals(gameMode))
                || "ALIVE".equals(publisher.lifeState);
    }

    private List<MemberView> memberViews(WorldState world) {
        List<MemberView> result = new ArrayList<>();
        for (Member member : members.values()) {
            result.add(new MemberView(member, isReadyProofCurrent(member, world)));
        }
        return Collections.unmodifiableList(result);
    }

    private String roomStatus(WorldState world) {
        return RoomAuthorityRules.projectRoomStatus(gameMode, gameStatus, storedRoomStatus,
                roomClosed, isEnoughPlayers(), isAllReady(world), isSnapshotReady(world),
                isPublisherPresent(world), world.publisherReady);
    }

    private String roomStatePayload(String reason, WorldState world) {
        RoomAuthorityRules.ModeRules rules = RoomAuthorityRules.forMode(gameMode);
        StringBuilder out = new StringBuilder(512);
        out.append("{\"lifecycleVersion\":1,\"roomCreated\":").append(roomCreated)
                .append(",\"roomClosed\":").append(roomClosed)
                .append(",\"roomStatus\":").append(json(roomStatus(world)))
                .append(",\"gameStatus\":").append(json(gameStatus))
                .append(",\"ownerId\":").append(ownerId == null ? "null" : json(ownerId))
                .append(",\"gameMode\":").append(gameMode == null ? "null" : json(gameMode))
                .append(",\"survivalRulesVersion\":").append("SURVIVAL".equals(gameMode) ? "1" : "null")
                .append(",\"survivalMaxDepth\":").append("SURVIVAL".equals(gameMode) ? String.valueOf(survivalMaxDepth) : "null")
                .append(",\"seed\":").append(world.seed)
                .append(",\"depth\":").append(world.depth)
                .append(",\"sequence\":").append(world.sequence)
                .append(",\"maxPlayers\":").append(rules == null ? 0 : rules.getMaxPlayers())
                .append(",\"memberCount\":").append(members.size())
                .append(",\"allReady\":").append(isAllReady(world))
                .append(",\"worldSnapshotReady\":").append(isSnapshotReady(world))
                .append(",\"members\":[");
        boolean first = true;
        for (Member member : members.values()) {
            if (!first) out.append(',');
            first = false;
            out.append("{\"playerId\":").append(json(member.playerId))
                    .append(",\"className\":").append(json(member.className))
                    .append(",\"state\":").append(json(member.lifeState))
                    .append(",\"ready\":").append(isReadyProofCurrent(member, world))
                    .append(",\"connected\":").append(member.connected)
                    .append('}');
        }
        out.append("],\"reason\":").append(json(reason)).append('}');
        return out.toString();
    }

    private NetworkMessage publisherStateMessage(WorldState world, String reason) {
        String publisher = world.publisherPlayerId == null ? "null" : json(world.publisherPlayerId);
        NetworkMessage message = new NetworkMessage(MessageType.LEVEL_PUBLISHER_CHANGED,
                "{\"publisherId\":" + publisher + ",\"term\":" + world.publisherTerm
                        + ",\"reason\":" + json(reason) + "}");
        message.senderId = "SERVER";
        message.sequence = world.sequence;
        return message;
    }

    private static boolean sameWorldIdentity(WorldState before, WorldState after) {
        return before.seed == after.seed && before.depth == after.depth && before.branch == after.branch;
    }

    private boolean isCurrentNativeState(WorldState expected) {
        WorldState actual = currentWorld();
        return actual != null && sameWorldIdentity(expected, actual)
                && expected.sequence == actual.sequence
                && expected.publisherTerm == actual.publisherTerm
                && java.util.Objects.equals(expected.publisherPlayerId, actual.publisherPlayerId)
                && expected.publisherReady == actual.publisherReady
                && expected.completeSnapshot == actual.completeSnapshot
                && expected.transitionPending == actual.transitionPending;
    }

    private static boolean isCommittedLeaveEvent(NetworkMessage message, String playerId,
                                                  long previousSequence, long committedSequence) {
        if (message == null || message.messageType != MessageType.EVENT_BATCH
                || !"SERVER".equals(message.senderId)
                || previousSequence >= MAX_SAFE_INTEGER
                || message.sequence != previousSequence + 1L
                || committedSequence < message.sequence || message.payloadJson == null) return false;
        try {
            JsonValue events = new JsonReader().parse(message.payloadJson);
            if (events == null || !events.isArray() || events.size != 1) return false;
            JsonValue event = events.child;
            JsonValue sequence = event.get("sequence");
            JsonValue eventType = event.get("eventType");
            JsonValue action = event.get("action");
            JsonValue id = action == null ? null : action.get("playerId");
            return sequence != null && sequence.isNumber() && sequence.asLong() == message.sequence
                    && eventType != null && eventType.isString()
                    && "PLAYER_LEFT".equals(eventType.asString())
                    && id != null && id.isString() && playerId.equals(id.asString());
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static boolean isCommittedEventBatch(NetworkMessage message, String eventType,
                                                 long committedSequence) {
        if (message == null || message.messageType != MessageType.EVENT_BATCH
                || !"SERVER".equals(message.senderId) || message.sequence != committedSequence
                || message.payloadJson == null) return false;
        try {
            JsonValue events = new JsonReader().parse(message.payloadJson);
            if (events == null || !events.isArray() || events.size != 1) return false;
            JsonValue event = events.child;
            JsonValue sequence = event.get("sequence");
            JsonValue type = event.get("eventType");
            return sequence != null && sequence.isNumber() && sequence.asLong() == committedSequence
                    && type != null && type.isString() && eventType.equals(type.asString());
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static boolean isValidPublisherChange(NetworkMessage message, WorldState world) {
        if (message.messageType != MessageType.LEVEL_PUBLISHER_CHANGED
                || !"SERVER".equals(message.senderId)
                || message.sequence != world.sequence || message.payloadJson == null) return false;
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            JsonValue publisher = payload == null ? null : payload.get("publisherId");
            JsonValue term = payload == null ? null : payload.get("term");
            String publisherId = publisher != null && publisher.isString() ? publisher.asString() : null;
            return term != null && term.isNumber() && term.asLong() == world.publisherTerm
                    && ((publisherId == null && world.publisherPlayerId == null)
                        || (publisherId != null && publisherId.equals(world.publisherPlayerId)));
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private List<String> connectedMemberIdsExcept(String excludedPlayerId) {
        List<String> recipients = new ArrayList<>();
        for (Member member : members.values()) {
            if (member.connected && !member.playerId.equals(excludedPlayerId)) {
                recipients.add(member.playerId);
            }
        }
        return recipients;
    }

    private void addToConnectedMembers(List<Delivery> deliveries, NetworkMessage message) {
        for (Member member : members.values()) {
            if (member.connected) addDirect(deliveries, member.playerId, message);
        }
    }

    private void appendRoomStateToConnectedMembers(List<Delivery> deliveries, String reason, WorldState world) {
        NetworkMessage state = new NetworkMessage(MessageType.ROOM_STATE, roomStatePayload(reason, world));
        state.senderId = "SERVER";
        state.sequence = world.sequence;
        addToConnectedMembers(deliveries, state);
    }

    private void appendDirectRoomStateToRecipients(List<Delivery> deliveries, List<String> recipients,
                                                   String reason, WorldState world) {
        NetworkMessage state = new NetworkMessage(MessageType.ROOM_STATE, roomStatePayload(reason, world));
        state.senderId = "SERVER";
        state.sequence = world.sequence;
        for (String recipient : recipients) addDirect(deliveries, recipient, state);
    }

    private void appendRoomStateBroadcast(List<Delivery> deliveries, String reason, WorldState world) {
        NetworkMessage state = new NetworkMessage(MessageType.ROOM_STATE, roomStatePayload(reason, world));
        state.senderId = "SERVER";
        state.sequence = world.sequence;
        addBroadcast(deliveries, state);
    }

    private void appendDirectRoomState(List<Delivery> deliveries, String recipient, String reason) {
        WorldState world = currentWorld();
        if (world == null) return;
        NetworkMessage state = new NetworkMessage(MessageType.ROOM_STATE, roomStatePayload(reason, world));
        state.senderId = "SERVER";
        state.sequence = world.sequence;
        addDirect(deliveries, recipient, state);
    }

    private void appendCurrentSnapshotBroadcast(List<Delivery> deliveries, WorldState world) {
        if (!isSnapshotReady(world)) return;
        NetworkMessage snapshot = nativePort.buildCurrentSnapshotMessage();
        if (snapshot != null && snapshot.messageType == MessageType.SNAPSHOT
                && snapshot.sequence == world.sequence && snapshot.payloadJson != null) {
            addBroadcast(deliveries, snapshot);
        }
    }

    private NetworkMessage acknowledgement(NetworkMessage request, String operation) {
        NetworkMessage ack = new NetworkMessage(MessageType.ACK,
                "{\"accepted\":true,\"operation\":" + json(operation) + "}");
        ack.requestId = request == null ? null : request.requestId;
        WorldState world = currentWorld();
        ack.sequence = world == null ? 0L : world.sequence;
        return ack;
    }

    /**
     * Finalizes a validated Native MOVE after the owner Actor has committed its rollback journal.
     * It first builds the exact-recipient result, then commits the host's local world checkpoint and
     * sequence before recording the idempotent receipt or releasing the room-wide mutation lease.
     * A local sequence failure is terminal after Actor commit and must be allowed to quarantine the
     * lease; it is never converted into an ordinary denial.
     */
    public synchronized Result finalizeNativeMoveCommit(
            NativeMutationLease lease, NativeMoveTransaction.Request request,
            NetworkMessage wireRequest, NativeMoveTransaction.Commit commit) {
        return finalizeNativeMoveCommitInternal(lease, request, wireRequest, commit, false);
    }

    /** Commits one MOVE originated by the authenticated local Host without fabricating a wire envelope. */
    public synchronized Result finalizeLocalHostNativeMoveCommit(
            NativeMutationLease lease, NativeMoveTransaction.Request request,
            NativeMoveTransaction.Commit commit) {
        return finalizeNativeMoveCommitInternal(lease, request, null, commit, true);
    }

    private Result finalizeNativeMoveCommitInternal(
            NativeMutationLease lease, NativeMoveTransaction.Request request,
            NetworkMessage wireRequest, NativeMoveTransaction.Commit commit, boolean localHostRequest) {
        if (!nativePort.isOnGameThread()) return emptyResult(false, "ROOM_AUTHORITY_WRONG_THREAD");
        if (lease == null || request == null || commit == null
                || (localHostRequest ? wireRequest != null : wireRequest == null)
                || lease.owner != this || activeNativeMutationLease != lease
                || !lease.isOpenForActorContinuation() || lease.released || lease.quarantined) {
            return emptyResult(false, "ROOM_NATIVE_MOVE_LEASE_STALE");
        }
        Session principal = lease.principal;
        Member member = lease.member;
        if (!isCurrentSession(principal) || principal.roomDepartureCommitted
                || members.get(principal.playerId) != member || member == null || !member.connected
                || !"ALIVE".equals(member.lifeState) || member.hp < 1
                || !roomCreated || roomClosed || !"PLAYING".equals(gameStatus)
                || !"PLAYING".equals(storedRoomStatus) || !"COOP_DUNGEON".equals(gameMode)
                || !nativePort.supportsGameMode(gameMode)
                || (localHostRequest ? principal != hostSession || principal.role != Role.HOST
                                     : principal.role != Role.GUEST)) {
            return localHostRequest ? emptyResult(false, "ROOM_NATIVE_MOVE_CONTEXT_STALE")
                    : rejected(wireRequest, principal.playerId, "ROOM_NATIVE_MOVE_CONTEXT_STALE");
        }
        boolean requestEnvelopeValid = localHostRequest
                ? principal == hostSession && principal.role == Role.HOST
                : wireRequest.messageType == MessageType.NATIVE_MOVE_REQUEST
                    && principal.playerId.equals(wireRequest.senderId)
                    && request.requestId.equals(wireRequest.requestId)
                    && wireRequest.sequence == lease.sequence;
        if (!requestEnvelopeValid || !request.playerId.equals(principal.playerId)
                || !request.requestId.equals(lease.requestId)
                || request.expectedSeed != lease.seed || request.expectedSequence != lease.sequence
                || request.expectedDepth != lease.depth || request.expectedBranch != lease.branch
                || request.expectedPublisherTerm != lease.publisherTerm
                || !request.expectedPublisherId.equals(lease.publisherPlayerId)
                || member.position != request.fromPosition || !request.isValid()
                || !commit.isValidFor(request)) {
            return localHostRequest ? emptyResult(false, "ROOM_NATIVE_MOVE_COMMIT_INVALID")
                    : rejected(wireRequest, principal.playerId, "ROOM_NATIVE_MOVE_COMMIT_INVALID");
        }
        if (principal.processedRequests.containsKey(request.requestId)) {
            return localHostRequest ? emptyResult(false, "ROOM_REQUEST_ID_REUSED")
                    : rejected(wireRequest, principal.playerId, "ROOM_REQUEST_ID_REUSED");
        }
        if (principal.processedRequests.size() >= MAX_CACHED_REQUESTS_PER_SESSION) {
            return localHostRequest ? emptyResult(false, "ROOM_REQUEST_LIMIT")
                    : rejected(wireRequest, principal.playerId, "ROOM_REQUEST_LIMIT");
        }
        WorldState before = currentWorld();
        Long floorSeed = nativePort.currentLevelSeed();
        WorldState after = commit.worldAfter;
        if (before == null || floorSeed == null || !before.completeSnapshot || before.transitionPending
                || before.seed != lease.seed || before.sequence != lease.sequence
                || before.depth != lease.depth || before.branch != lease.branch
                || !lease.publisherPlayerId.equals(before.publisherPlayerId)
                || before.publisherTerm != lease.publisherTerm || !before.publisherReady
                || floorSeed.longValue() != request.expectedLevelSeed
                || after.sequence != before.sequence + 1L || after.seed != before.seed
                || after.depth != before.depth || after.branch != before.branch
                || !after.completeSnapshot || after.transitionPending || !after.publisherReady
                || after.publisherTerm != before.publisherTerm
                || !java.util.Objects.equals(after.publisherPlayerId, before.publisherPlayerId)) {
            return localHostRequest ? emptyResult(false, "ROOM_NATIVE_MOVE_WORLD_COMMIT_STALE")
                    : rejected(wireRequest, principal.playerId, "ROOM_NATIVE_MOVE_WORLD_COMMIT_STALE");
        }

        final String fingerprint;
        try {
            fingerprint = localHostRequest ? nativeMoveRequestFingerprint(request)
                    : base64(sha256(wireRequest.toJson().getBytes(StandardCharsets.UTF_8)));
        } catch (RuntimeException malformedEnvelope) {
            return localHostRequest ? emptyResult(false, "NATIVE_MOVE_REQUEST_FINGERPRINT_FAILED")
                    : rejected(wireRequest, principal.playerId, "INVALID_MESSAGE_ENVELOPE");
        }

        int previousPosition = member.position;
        member.position = request.targetPosition;
        try {
            List<Delivery> deliveries = new ArrayList<>();
            addDirect(deliveries, principal.playerId, commit.acceptedAction);
            addToConnectedMembers(deliveries, commit.eventBatch);
            addToConnectedMembers(deliveries, commit.postActionSnapshot);
            appendRoomStateToConnectedMembers(deliveries, "NATIVE_MOVE_COMMITTED", after);
            Result result = accepted(deliveries);
            if (!nativePort.commitLocalNativeMoveSequence(before.sequence, after.sequence)) {
                member.position = previousPosition;
                throw new IllegalStateException("ROOM_NATIVE_MOVE_LOCAL_SEQUENCE_COMMIT_FAILED");
            }
            principal.processedRequests.put(request.requestId,
                    new CachedRequest(fingerprint, accepted(Collections.singletonList(new Delivery(principal.playerId, commit.acceptedAction))), principal.playerId));
            return result;
        } catch (RuntimeException deliveryConstructionFailure) {
            member.position = previousPosition;
            throw new IllegalStateException("ROOM_NATIVE_MOVE_FINALIZATION_FAILED",
                    deliveryConstructionFailure);
        }
    }

    private static String nativeMoveRequestFingerprint(NativeMoveTransaction.Request request) {
        String canonical = request.playerId + "\\u0000" + request.requestId + "\\u0000"
                + request.expectedSeed + "\\u0000" + request.expectedLevelSeed + "\\u0000"
                + request.expectedSequence + "\\u0000" + request.expectedDepth + "\\u0000"
                + request.expectedBranch + "\\u0000" + request.expectedPublisherId + "\\u0000"
                + request.expectedPublisherTerm + "\\u0000" + request.fromPosition + "\\u0000"
                + request.targetPosition;
        return base64(sha256(canonical.getBytes(StandardCharsets.UTF_8)));
    }

    /** Returns a cached receipt for an exact retry, or a request-ID-reuse rejection. */
    public synchronized Result replayProcessedNativeMoveRequest(Session principal, NetworkMessage request) {
        if (!nativePort.isOnGameThread()) return emptyResult(false, "ROOM_AUTHORITY_WRONG_THREAD");
        if (!isCurrentSession(principal)) return rejected(request, null, "ROOM_SESSION_UNAUTHENTICATED");
        if (request == null || request.messageType != MessageType.NATIVE_MOVE_REQUEST
                || request.requestId == null || request.requestId.trim().isEmpty()) return null;
        CachedRequest previous = principal.processedRequests.get(request.requestId);
        if (previous == null) return null;
        String fingerprint;
        try {
            fingerprint = base64(sha256(request.toJson().getBytes(StandardCharsets.UTF_8)));
        } catch (RuntimeException malformedEnvelope) {
            return rejected(request, principal.playerId, "INVALID_MESSAGE_ENVELOPE");
        }
        if (!previous.fingerprint.equals(fingerprint)) {
            return rejected(request, principal.playerId, "ROOM_REQUEST_ID_REUSED");
        }
        return replayCachedResult(principal, request, previous.receipt);
    }
    /** Builds a recipient-bound denial for a MOVE intake that did not take ownership of its lease. */
    public synchronized Result rejectNativeMoveRequest(Session principal, NetworkMessage request, String errorCode) {
        if (!nativePort.isOnGameThread()) return emptyResult(false, "ROOM_AUTHORITY_WRONG_THREAD");
        if (!isCurrentSession(principal)) return emptyResult(false, "ROOM_SESSION_UNAUTHENTICATED");
        if (errorCode == null || !errorCode.matches("[A-Z0-9_]{1,96}")) errorCode = "NATIVE_MOVE_REJECTED";
        return rejected(request, principal.playerId, errorCode);
    }

    private Result rejected(NetworkMessage request, String recipient, String error) {
        List<Delivery> deliveries = new ArrayList<>();
        if (recipient != null) {
            NetworkMessage response = new NetworkMessage(MessageType.ERROR,
                    "{\"error\":" + json(error) + "}");
            response.requestId = request == null ? null : request.requestId;
            WorldState world = currentWorld();
            response.sequence = world == null ? 0L : world.sequence;
            addDirect(deliveries, recipient, response);
        }
        return new Result(false, error, deliveries);
    }

    private static Result accepted(List<Delivery> deliveries) {
        return new Result(true, null, deliveries);
    }

    private static Result emptyResult(boolean accepted, String error) {
        return new Result(accepted, error, Collections.<Delivery>emptyList());
    }

    private static void addDirect(List<Delivery> deliveries, String recipient, NetworkMessage message) {
        deliveries.add(new Delivery(recipient, message));
    }

    /**
     * Fan out only to authenticated, connected room members. A null/broadcast recipient would
     * force the transport adapter to reconstruct membership and could leak room state to a
     * connected-but-not-joined session.
     */
    private void addBroadcast(List<Delivery> deliveries, NetworkMessage message) {
        addToConnectedMembers(deliveries, message);
    }

    private static boolean isValidValidatedHeroState(ValidatedHeroState state, String requestedClass) {
        if (state == null || state.className == null || !state.className.equals(requestedClass)
                || !"ALIVE".equals(state.lifeState) || state.hp < 1 || state.ht < state.hp
                || state.position < 0 || state.shielding < 0) {
            return false;
        }
        return RoomAuthorityProtocol.isSupportedHeroClassName(state.className);
    }

    private void requireCurrentSession(Session session) {
        if (!isCurrentSession(session)) throw new IllegalArgumentException("ROOM_SESSION_UNAUTHENTICATED");
    }

    private void purgeExpiredCredentials() {
        long now = timeSource.nowMillis();
        for (Iterator<Map.Entry<String, Invitation>> it = invitationsByHash.entrySet().iterator(); it.hasNext();) {
            Invitation invitation = it.next().getValue();
            if (invitation.expiresAt < now) {
                Arrays.fill(invitation.secretHash, (byte) 0);
                it.remove();
            }
        }
        for (Iterator<Map.Entry<String, PendingChallenge>> it = challengesById.entrySet().iterator(); it.hasNext();) {
            if (it.next().getValue().expiresAt < now) it.remove();
        }
        for (Member member : members.values()) {
            if (!member.connected && member.resumeSecretHash != null
                    && member.resumeSecretExpiresAt > 0L && now > member.resumeSecretExpiresAt) {
                Arrays.fill(member.resumeSecretHash, (byte) 0);
                member.resumeSecretHash = null;
                member.resumeSecretExpiresAt = 0L;
            }
            if (member.previousResumeSecretHash != null && now > member.previousResumeSecretExpiresAt) {
                Arrays.fill(member.previousResumeSecretHash, (byte) 0);
                member.previousResumeSecretHash = null;
                member.previousResumeSecretExpiresAt = 0L;
            }
        }
    }

    private static boolean sameChallenge(InviteChallenge left, InviteChallenge right) {
        return left.authorityId.equals(right.authorityId)
                && left.connectionId.equals(right.connectionId)
                && left.challengeId.equals(right.challengeId)
                && left.nonce.equals(right.nonce);
    }

    private static byte[] resumeProofContext(String playerId, InviteChallenge challenge) {
        return ("SPD-LOCAL-ROOM-RESUME-PROOF\n" + playerId + "\n"
                + new String(challengeContext(challenge), StandardCharsets.UTF_8))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] resumeSessionContext(String playerId, InviteChallenge challenge) {
        return ("SPD-LOCAL-ROOM-RESUME-SESSION\n" + playerId + "\n"
                + new String(challengeContext(challenge), StandardCharsets.UTF_8))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] resumeCredentialContext(String playerId, InviteChallenge challenge) {
        return ("SPD-LOCAL-ROOM-RESUME-CREDENTIAL\n" + playerId + "\n"
                + new String(challengeContext(challenge), StandardCharsets.UTF_8))
                .getBytes(StandardCharsets.UTF_8);
    }

    private static boolean isResumeCredential(String value) {
        return value != null && value.matches("[A-Za-z0-9_-]{43}");
    }

    private static boolean isPlayerId(String value) {
        return value != null && value.matches("[A-Za-z0-9._~-]{1,128}");
    }

    private static byte[] challengeContext(InviteChallenge challenge) {
        String context = "SPD-LOCAL-ROOM-AUTH-V1\n" + challenge.authorityId + "\n"
                + challenge.connectionId + "\n" + challenge.challengeId + "\n" + challenge.nonce;
        return context.getBytes(StandardCharsets.UTF_8);
    }

    private byte[] randomBytes(int count) {
        byte[] bytes = new byte[count];
        random.nextBytes(bytes);
        return bytes;
    }

    private static byte[] sha256(byte[] input) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(input);
        } catch (Exception unavailable) {
            throw new IllegalStateException("CRYPTO_UNAVAILABLE", unavailable);
        }
    }

    private static byte[] hmac(byte[] key, byte[] input) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(input);
        } catch (Exception unavailable) {
            throw new IllegalStateException("CRYPTO_UNAVAILABLE", unavailable);
        }
    }

    private static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String json(String value) {
        return new Json().toJson(value);
    }

    private static String stringValue(JsonValue value, String fallback) {
        return value != null && value.isString() ? value.asString() : fallback;
    }

    private static long safeLong(JsonValue value, long fallback) {
        if (value == null || !value.isNumber()) return fallback;
        double number = value.asDouble();
        if (!Double.isFinite(number) || number != Math.floor(number)
                || number < -MAX_SAFE_INTEGER || number > MAX_SAFE_INTEGER) return fallback;
        return (long) number;
    }

    private static void requireIdentifier(String value, String errorCode) {
        if (value == null || !value.matches("[A-Za-z0-9._:-]{1,128}")) {
            throw new IllegalArgumentException(errorCode);
        }
    }
}
