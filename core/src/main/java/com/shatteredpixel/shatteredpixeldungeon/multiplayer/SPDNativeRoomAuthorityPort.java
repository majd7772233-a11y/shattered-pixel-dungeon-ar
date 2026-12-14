package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroClass;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.watabou.noosa.Game;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Production NativeRoomAuthorityPort backed by the live Shattered Pixel Dungeon runtime.
 * It deliberately supports only the Co-op rules that this adapter can currently prove.
 * All methods that inspect or mutate Dungeon/Actor/UI state require the real render thread.
 */
public final class SPDNativeRoomAuthorityPort implements LocalRoomAuthority.NativeRoomAuthorityPort {

    interface GameThreadCheck {
        boolean isGameThread();
    }

    private static final long MAX_SAFE_SEQUENCE = 9007199254740991L;
    private static final int MAX_SNAPSHOT_STRING_LENGTH = 200000;
    private static final Set<String> READY_HERO_CLASSES = new HashSet<>();

    static {
        // Keep the Native Ready/start allowlist aligned with the authenticated room protocol.
        for (HeroClass heroClass : HeroClass.values()) {
            if (RoomAuthorityProtocol.isSupportedHeroClassName(heroClass.name())) {
                READY_HERO_CLASSES.add(heroClass.name());
            }
        }
    }

    private final GameThreadCheck gameThreadCheck;

    public SPDNativeRoomAuthorityPort() {
        this(Game::isOnRenderThread);
    }

    SPDNativeRoomAuthorityPort(GameThreadCheck gameThreadCheck) {
        if (gameThreadCheck == null) throw new IllegalArgumentException("GAME_THREAD_CHECK_REQUIRED");
        this.gameThreadCheck = gameThreadCheck;
    }

    @Override
    public boolean isOnGameThread() {
        try {
            return gameThreadCheck.isGameThread();
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /**
     * Selects the host's native run seed once before the first level exists and pins it to
     * MultiplayerManager. HeroSelectScene may call Dungeon.initSeed() later, but
     * applyAuthoritativeSeed() will restore this exact host-selected value before generation.
     */
    public boolean prepareHostSeed() {
        if (!isOnGameThread()) return false;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.canPrepareLocalAuthorityHostSeed()) return false;
        Long pinnedSeed = manager.getAuthoritativeSeed();
        if (Dungeon.level == null) {
            if (Dungeon.depth != 0 || Dungeon.branch != 0 || Dungeon.hero != null
                    || manager.getLastSequence() != 0L) return false;
            if (pinnedSeed == null) {
                Dungeon.initSeed();
            } else if (Dungeon.seed != pinnedSeed.longValue()) {
                return false;
            }
        } else if (Dungeon.depth < 1 || Dungeon.branch != 0) {
            return false;
        }
        return manager.setLocalAuthoritySeed(Dungeon.seed);
    }

    @Override
    public Long currentLevelSeed() {
        if (!isOnGameThread() || Dungeon.level == null || Dungeon.depth < 1 || Dungeon.branch != 0) return null;
        try { return Long.valueOf(Dungeon.seedCurDepth()); }
        catch (RuntimeException unavailable) { return null; }
    }

    @Override
    public LocalRoomAuthority.WorldState currentWorld() {
        if (!isOnGameThread()) return null;
        try {
            MultiplayerManager manager = MultiplayerManager.getInstance();
            Long pinnedSeed = manager.getAuthoritativeSeed();
            long sequence = manager.getLastSequence();
            if (pinnedSeed == null || Dungeon.seed != pinnedSeed.longValue()
                    || sequence < 0L || sequence > MAX_SAFE_SEQUENCE) return null;

            String publisherId = manager.getLevelPublisherId();
            long publisherTerm = manager.getLevelPublisherTerm();
            if (publisherId == null ? publisherTerm != -1L : publisherTerm < 0L) return null;
            boolean transitionPending = manager.isFloorTransitionPending();

            if (Dungeon.depth == 0) {
                // This is the only supported pre-world state: a pinned run seed, no Level/Hero,
                // no branch, no event sequence and no pending floor transition.
                if (Dungeon.level != null || Dungeon.hero != null || Dungeon.branch != 0
                        || sequence != 0L || transitionPending) return null;
                return new LocalRoomAuthority.WorldState(pinnedSeed.longValue(), sequence,
                        0, 0, false, publisherId, publisherTerm, false, false);
            }

            if (Dungeon.depth < 1 || Dungeon.depth > 100 || Dungeon.branch != 0) return null;
            boolean completeSnapshot = !transitionPending && hasCompleteNativeWorld(manager);
            boolean publisherReady = completeSnapshot && !transitionPending
                    && manager.isLevelPublisher() && publisherId != null
                    && publisherId.equals(manager.getLocalPlayerId());
            return new LocalRoomAuthority.WorldState(pinnedSeed.longValue(), sequence,
                    Dungeon.depth, Dungeon.branch, completeSnapshot, publisherId,
                    publisherTerm, publisherReady, transitionPending);
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    @Override
    public boolean supportsGameMode(String gameMode) {
        // PvP, Deathmatch and Survival require Native mode-specific lifecycle/death/leave rules
        // that this adapter does not yet implement. Never infer support from the Java mode enum.
        return "COOP_DUNGEON".equals(gameMode);
    }

    @Override
    public boolean claimInitialPublisher(String hostPlayerId, long expectedSeed, long expectedSequence) {
        if (!isOnGameThread() || hostPlayerId == null || hostPlayerId.trim().isEmpty()) return false;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!hostPlayerId.equals(manager.getLocalPlayerId())) return false;
        LocalRoomAuthority.WorldState before = currentWorld();
        if (!matchesWorld(before, expectedSeed, expectedSequence)) return false;

        String currentPublisher = manager.getLevelPublisherId();
        long currentTerm = manager.getLevelPublisherTerm();
        if (currentPublisher == null && currentTerm == -1L) {
            manager.applyLevelPublisherChange(hostPlayerId, 0L);
        } else if (!hostPlayerId.equals(currentPublisher) || currentTerm != 0L) {
            return false;
        }

        LocalRoomAuthority.WorldState after = currentWorld();
        return after != null && hostPlayerId.equals(after.publisherPlayerId)
                && after.publisherTerm == 0L && after.seed == expectedSeed
                && after.sequence == expectedSequence;
    }

    @Override
    public LocalRoomAuthority.ValidatedHeroState validateReadyProof(
            String playerId, String className, String heroStateJson,
            long expectedSeed, long expectedSequence) {
        if (!isOnGameThread() || playerId == null || playerId.trim().isEmpty()
                || !READY_HERO_CLASSES.contains(className) || heroStateJson == null
                || heroStateJson.trim().isEmpty()) return null;
        LocalRoomAuthority.WorldState world = currentWorld();
        if (world == null || !world.completeSnapshot || world.depth < 1
                || world.seed != expectedSeed || world.sequence != expectedSequence
                || world.transitionPending) return null;

        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId.equals(manager.getLocalPlayerId())) {
            Hero localHero = Dungeon.hero;
            if (!isValidNativeHero(localHero, className, heroStateJson)) return null;
            return validatedHero(localHero, className);
        }

        RemotePlayer remote = manager.getRemotePlayer(playerId);
        RoomMemberInfo rosterMember = findConnectedRoomMember(playerId);
        if (remote == null || rosterMember == null
                || !className.equals(rosterMember.getClassName())
                || !className.equals(remote.heroClass)) return null;

        Hero hero;
        if (remote.nativeBootstrapVerified) {
            // A later READY proof may attest to the same native state, but may not replace it.
            hero = remote.heroInstance;
            if (!isValidNativeHero(hero, className, heroStateJson)) return null;
        } else {
            hero = bootstrapAuthenticatedRemoteHero(remote, className, heroStateJson);
            if (hero == null) return null;
        }
        return validatedHero(hero, className);
    }

    @Override
    public RemoteHero resolveAuthenticatedRemoteHero(String playerId) {
        if (!isOnGameThread() || playerId == null || playerId.trim().isEmpty()) return null;
        RemotePlayer remote = MultiplayerManager.getInstance().getRemotePlayer(playerId);
        if (remote == null || !remote.nativeBootstrapVerified || !(remote.heroInstance instanceof RemoteHero)) return null;
        RemoteHero actor = (RemoteHero) remote.heroInstance;
        return isBoundToAuthenticatedActor(playerId, actor) ? actor : null;
    }

    @Override
    public boolean isBoundToAuthenticatedActor(String playerId, RemoteHero actor) {
        if (!isOnGameThread() || playerId == null || playerId.trim().isEmpty() || actor == null
                || !actor.isAlive() || Actor.findById(actor.id()) != actor) return false;
        RemotePlayer remote = MultiplayerManager.getInstance().getRemotePlayer(playerId);
        return remote != null && playerId.equals(remote.playerId)
                && remote.nativeBootstrapVerified && remote.heroInstance == actor;
    }

    @Override
    public Hero resolveAuthenticatedLocalHero(String playerId) {
        if (!isOnGameThread() || playerId == null || playerId.trim().isEmpty()) return null;
        Hero actor = Dungeon.hero;
        return isBoundToAuthenticatedLocalHero(playerId, actor) ? actor : null;
    }

    @Override
    public boolean isBoundToAuthenticatedLocalHero(String playerId, Hero actor) {
        if (!isOnGameThread() || playerId == null || playerId.trim().isEmpty()
                || actor == null || !actor.isAlive() || Actor.findById(actor.id()) != actor) return false;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        return manager.isLocalLanHost()
                && playerId.equals(manager.getLocalPlayerId())
                && Dungeon.hero == actor;
    }

    @Override
    public boolean canStartMatch(String gameMode, long seed, long sequence,
                                 List<LocalRoomAuthority.MemberView> roster) {
        RoomAuthorityRules.ModeRules rules = RoomAuthorityRules.forMode(gameMode);
        if (!isOnGameThread() || !supportsGameMode(gameMode) || rules == null
                || roster == null || roster.size() < 2 || roster.size() > rules.getMaxPlayers()) return false;
        LocalRoomAuthority.WorldState world = currentWorld();
        MultiplayerManager manager = MultiplayerManager.getInstance();
        String localPlayerId = manager.getLocalPlayerId();
        if (world == null || !world.completeSnapshot || world.transitionPending
                || world.seed != seed || world.sequence != sequence || localPlayerId == null
                || !manager.isLevelPublisher() || !localPlayerId.equals(world.publisherPlayerId)
                || !world.publisherReady) return false;

        Set<String> seen = new HashSet<>();
        for (LocalRoomAuthority.MemberView member : roster) {
            if (member == null || member.playerId == null || member.playerId.trim().isEmpty()
                    || !seen.add(member.playerId) || !member.connected || !member.ready
                    || !"ALIVE".equals(member.lifeState) || member.hp < 1 || member.ht < member.hp
                    || !READY_HERO_CLASSES.contains(member.className)
                    || member.position < 0 || Dungeon.level == null
                    || member.position >= Dungeon.level.length()) return false;
            if (!member.playerId.equals(localPlayerId)) {
                RemotePlayer remote = manager.getRemotePlayer(member.playerId);
                if (remote == null || !remote.nativeBootstrapVerified || remote.heroInstance == null) return false;
            }
            Hero hero = resolveHero(member.playerId);
            if (!isValidNativeHero(hero, member.className, null)
                    || hero.HP != member.hp || hero.HT != member.ht || hero.pos != member.position) return false;
        }
        return seen.contains(localPlayerId);
    }

    @Override
    public NetworkMessage buildCurrentSnapshotMessage() {
        return buildCurrentSnapshotMessageForSequence(-1L);
    }

    NetworkMessage buildCurrentSnapshotMessageForSequence(long requestedSequence) {
        if (!isOnGameThread()) return null;
        try {
            MultiplayerManager manager = MultiplayerManager.getInstance();
            LocalRoomAuthority.WorldState world = currentWorld();
            if (world == null || !world.completeSnapshot || world.depth < 1
                    || world.transitionPending || Dungeon.level == null) return null;
            long snapshotSequence = requestedSequence < 0L ? world.sequence : requestedSequence;
            if (snapshotSequence != world.sequence
                    && (world.sequence >= MAX_SAFE_SEQUENCE || snapshotSequence != world.sequence + 1L)) return null;
            String levelJson = SPDLevelSnapshot.currentLevelJson();
            if (!isCompleteNativeLevelSnapshot(levelJson, Dungeon.depth, Dungeon.seedCurDepth())) return null;

            RoomMemberInfo[] members = RoomLobbyState.getMembers();
            if (members.length < 1) return null;
            StringBuilder players = new StringBuilder(512);
            players.append('[');
            Set<String> seen = new HashSet<>();
            boolean first = true;
            String localPlayerId = manager.getLocalPlayerId();
            for (RoomMemberInfo member : members) {
                if (member == null || !member.isConnected() || member.getPlayerId() == null
                        || !seen.add(member.getPlayerId())) return null;
                Hero hero;
                if (member.getPlayerId().equals(localPlayerId)) {
                    hero = Dungeon.hero;
                } else {
                    RemotePlayer remote = manager.getRemotePlayer(member.getPlayerId());
                    if (remote == null || !remote.nativeBootstrapVerified || remote.heroInstance == null) {
                        if (member.isReady()) return null;
                        continue;
                    }
                    hero = remote.heroInstance;
                }
                if (!isValidNativeHero(hero, member.getClassName(), null)) return null;
                if (!first) players.append(',');
                first = false;
                appendPlayer(players, member, hero);
            }
            if (!seen.contains(manager.getLocalPlayerId()) || first) return null;
            players.append(']');

            GameMode mode = manager.getGameMode();
            if (mode == null || !supportsGameMode(mode.getModeName())) return null;
            String payload = "{\"sequence\":" + snapshotSequence
                    + ",\"depth\":" + world.depth
                    + ",\"seed\":" + world.seed
                    + ",\"gameMode\":" + json(mode.getModeName())
                    + ",\"level\":" + levelJson
                    + ",\"players\":" + players + "}";
            JsonValue root = new JsonReader().parse(payload);
            if (root == null || !root.isObject() || root.get("level") == null
                    || root.get("players") == null || !root.get("players").isArray()) return null;
            NetworkMessage snapshot = new NetworkMessage(MessageType.SNAPSHOT, payload);
            snapshot.senderId = "SERVER";
            snapshot.sequence = snapshotSequence;
            snapshot.requestId = UUID.randomUUID().toString();
            return snapshot;
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    @Override
    public NativeMoveTransaction.Commit commitMove(NativeMoveTransaction.Request request,
                                                    NativeMoveStepMailboxTransaction.PreparedResult prepared) {
        if (!isOnGameThread() || request == null || !request.isValid()
                || prepared == null || !prepared.matches(request)) return null;
        try {
            LocalRoomAuthority.WorldState before = currentWorld();
            Long floorSeed = currentLevelSeed();
            if (before == null || floorSeed == null || !before.completeSnapshot
                    || before.transitionPending || !before.publisherReady
                    || before.seed != request.expectedSeed || before.sequence != request.expectedSequence
                    || before.depth != request.expectedDepth || before.branch != request.expectedBranch
                    || floorSeed.longValue() != request.expectedLevelSeed
                    || !request.expectedPublisherId.equals(before.publisherPlayerId)
                    || before.publisherTerm != request.expectedPublisherTerm
                    || before.sequence >= MAX_SAFE_SEQUENCE) return null;

            MultiplayerManager manager = MultiplayerManager.getInstance();
            Hero actor;
            if (manager.isLocalLanHost() && request.playerId.equals(manager.getLocalPlayerId())) {
                actor = resolveAuthenticatedLocalHero(request.playerId);
                if (actor == null || actor instanceof RemoteHero || actor != Dungeon.hero
                        || !isBoundToAuthenticatedLocalHero(request.playerId, actor)) return null;
            } else {
                if (request.playerId.equals(manager.getLocalPlayerId())) return null;
                RemoteHero remoteActor = resolveAuthenticatedRemoteHero(request.playerId);
                if (remoteActor == null || !isBoundToAuthenticatedActor(request.playerId, remoteActor)) return null;
                actor = remoteActor;
            }
            if (actor.pos != request.targetPosition
                    || prepared.source() != request.fromPosition
                    || prepared.target() != request.targetPosition) return null;

            long committedSequence = before.sequence + 1L;
            LocalRoomAuthority.WorldState after = new LocalRoomAuthority.WorldState(
                    before.seed, committedSequence, before.depth, before.branch,
                    true, before.publisherPlayerId, before.publisherTerm, true, false);

            String action = "{\"playerId\":" + json(request.playerId)
                    + ",\"fromPos\":" + request.fromPosition
                    + ",\"pos\":" + request.targetPosition + "}";
            NetworkMessage accepted = new NetworkMessage(MessageType.ACTION_ACCEPTED,
                    "{\"status\":\"ACCEPTED\",\"sequence\":" + committedSequence
                            + ",\"eventType\":\"PLAYER_MOVED\",\"action\":" + action + "}");
            accepted.senderId = "SERVER";
            accepted.requestId = request.requestId;
            accepted.sequence = committedSequence;

            NetworkMessage eventBatch = new NetworkMessage(MessageType.EVENT_BATCH,
                    "[{\"sequence\":" + committedSequence
                            + ",\"eventType\":\"PLAYER_MOVED\",\"depth\":" + request.expectedDepth
                            + ",\"action\":" + action + "}]");
            eventBatch.senderId = "SERVER";
            eventBatch.sequence = committedSequence;

            NetworkMessage snapshot = buildCurrentSnapshotMessageForSequence(committedSequence);
            NativeMoveTransaction.Commit commit = new NativeMoveTransaction.Commit(
                    after, accepted, eventBatch, snapshot);
            return commit.isValidFor(request) ? commit : null;
        } catch (RuntimeException unavailableOrInvalid) {
            return null;
        }
    }
    @Override
    public boolean commitLocalNativeMoveSequence(long expectedSequence, long committedSequence) {
        if (!isOnGameThread() || expectedSequence < 0L
                || expectedSequence >= MAX_SAFE_SEQUENCE
                || committedSequence != expectedSequence + 1L
                || committedSequence > MAX_SAFE_SEQUENCE) return false;

        MultiplayerManager manager = MultiplayerManager.getInstance();
        LocalRoomAuthority.WorldState before = currentWorld();
        if (before == null || !before.completeSnapshot || before.transitionPending
                || before.sequence != expectedSequence
                || manager.getLastSequence() != expectedSequence) return false;

        // Capture AFTER Actor.commit(): if sequence advancement fails, the rollback checkpoint
        // retains the authoritative moved RemoteHero and restores the previous sequence image.
        WorldSnapshot postMoveBaseline = WorldSnapshot.captureLocalRollbackBaseline();
        if (postMoveBaseline == null || postMoveBaseline.sequence != expectedSequence) return false;
        if (!WorldSnapshot.markCurrentWorldApplied(committedSequence)) return false;

        if (!manager.commitAppliedSequence(committedSequence)) {
            if (!WorldSnapshot.rollbackToLocalBaseline(postMoveBaseline)
                    || manager.getLastSequence() != expectedSequence) {
                throw new IllegalStateException("NATIVE_MOVE_LOCAL_SEQUENCE_ROLLBACK_FAILED");
            }
            return false;
        }

        LocalRoomAuthority.WorldState after = currentWorld();
        if (after != null && after.sequence == committedSequence
                && after.seed == before.seed && after.depth == before.depth
                && after.branch == before.branch
                && after.publisherTerm == before.publisherTerm
                && java.util.Objects.equals(after.publisherPlayerId, before.publisherPlayerId)) {
            return true;
        }

        boolean sequenceRestored = manager.rollbackAppliedSequence(committedSequence, expectedSequence);
        boolean worldRestored = WorldSnapshot.rollbackToLocalBaseline(postMoveBaseline);
        if (!sequenceRestored || !worldRestored
                || manager.getLastSequence() != expectedSequence) {
            throw new IllegalStateException("NATIVE_MOVE_LOCAL_SEQUENCE_ROLLBACK_FAILED");
        }
        return false;
    }

    public LocalRoomAuthority.PlayerLeaveCommit commitPlayerLeave(
            String playerId, long expectedSeed, long expectedSequence, boolean inMatch) {
        if (!isOnGameThread() || inMatch || playerId == null || playerId.trim().isEmpty()) return null;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId.equals(manager.getLocalPlayerId())) return null;
        LocalRoomAuthority.WorldState before = currentWorld();
        if (!matchesWorld(before, expectedSeed, expectedSequence)
                // A publisher departure needs an ordered publisher handoff, not only replica cleanup.
                || playerId.equals(before.publisherPlayerId)) return null;

        // A lobby departure has no world event, but its native RemoteHero replica still needs
        // complete Actor/Buff/target/sprite cleanup before the authority removes membership.
        if (!MessageRouter.removeRemotePlayerReplica(playerId)) return null;
        LocalRoomAuthority.WorldState after = currentWorld();
        if (!sameWorld(before, after)) return null;
        return new LocalRoomAuthority.PlayerLeaveCommit(after, null, null, null, true);
    }

    @Override
    public LocalRoomAuthority.PublisherDisconnectCommit commitPublisherDisconnect(
            String disconnectedPlayerId, long expectedSeed, long expectedSequence,
            long expectedPublisherTerm, boolean roomOwnerDisconnected, boolean lobby, boolean inMatch) {
        // There is not yet a Native-committed publisher election/rebase transaction on local
        // transports. Returning null keeps the old term fenced and lets LocalRoomAuthority
        // project SUSPENDED rather than fabricating an owner, term or preserved snapshot.
        return null;
    }

    static boolean isCompleteNativeLevelSnapshot(String levelJson, int expectedDepth, long expectedLevelSeed) {
        if (levelJson == null || levelJson.trim().isEmpty() || expectedDepth < 1) return false;
        try {
            JsonValue level = new JsonReader().parse(levelJson);
            if (level == null || !level.isObject()
                    || !integerEquals(level.get("schemaVersion"), 1)
                    || !integerEquals(level.get("depth"), expectedDepth)
                    || !integerEquals(level.get("branch"), 0)
                    || !longEquals(level.get("seed"), expectedLevelSeed)) return false;

            int width = integerValue(level.get("width"), -1);
            int height = integerValue(level.get("height"), -1);
            if (width < 8 || width > 100 || height < 8 || height > 100) return false;
            int size = width * height;
            int entrance = integerValue(level.get("entrancePos"), -1);
            int exit = integerValue(level.get("exitPos"), -1);
            if (entrance < 0 || entrance >= size || exit < 0 || exit >= size) return false;

            JsonValue locked = level.get("locked");
            JsonValue feeling = level.get("feeling");
            JsonValue metadata = level.get("nativeLevelMetadataBundle");
            JsonValue heroState = level.get("heroStateJson");
            if (locked == null || !locked.isBoolean() || feeling == null || !feeling.isString()
                    || !isSupportedFeeling(feeling.asString())
                    || !isNonEmptyBoundedString(metadata, MAX_SNAPSHOT_STRING_LENGTH)
                    || !isNonEmptyBoundedString(heroState, MAX_SNAPSHOT_STRING_LENGTH)) return false;

            if (!hasArray(level, "tiles") || !hasArray(level, "transitions")
                    || !hasArray(level, "heaps") || !hasArray(level, "traps")
                    || !hasArray(level, "blobs") || !hasArray(level, "plants")
                    || !hasArray(level, "mobs") || !hasArray(level, "visitedPositions")
                    || !hasArray(level, "mappedPositions")) return false;
            if (level.get("tiles").size != size || level.get("transitions").size > 128
                    || level.get("heaps").size > size || level.get("traps").size > size
                    || level.get("blobs").size > 128 || level.get("plants").size > size
                    || level.get("mobs").size > 512 || level.get("visitedPositions").size > size
                    || level.get("mappedPositions").size > size
                    || !hasCompleteTileSet(level.get("tiles"), size)
                    || !hasValidPositionSet(level.get("visitedPositions"), size)
                    || !hasValidPositionSet(level.get("mappedPositions"), size)
                    || !hasObjectRows(level.get("transitions")) || !hasObjectRows(level.get("heaps"))
                    || !hasObjectRows(level.get("traps")) || !hasObjectRows(level.get("blobs"))
                    || !hasObjectRows(level.get("plants")) || !hasObjectRows(level.get("mobs"))) return false;

            JsonValue hero = new JsonReader().parse(heroState.asString());
            if (hero == null || !hero.isObject()
                    || !isNonEmptyBoundedString(hero.get("combatBundle"), MAX_SNAPSHOT_STRING_LENGTH)
                    || !isNonEmptyBoundedString(hero.get("inventoryBundle"), MAX_SNAPSHOT_STRING_LENGTH)
                    || !isNonEmptyBoundedString(hero.get("potionStatusBundle"), MAX_SNAPSHOT_STRING_LENGTH)
                    || !isNonEmptyBoundedString(hero.get("scrollStatusBundle"), MAX_SNAPSHOT_STRING_LENGTH)
                    || !integerEquals(hero.get("nativeInventoryTreeVersion"), 1)
                    || !isJsonArrayString(hero.get("inventoryItemsJson"))
                    || !isJsonArrayString(hero.get("nativeItemEconomyJson"))
                    || hero.get("rooted") == null || !hero.get("rooted").isBoolean()
                    || integerValue(hero.get("paralysed"), -1) < 0
                    || integerValue(hero.get("paralysed"), -1) > 1000000) return false;
            int hp = integerValue(hero.get("hp"), -1);
            int ht = integerValue(hero.get("ht"), -1);
            int position = integerValue(hero.get("pos"), -1);
            int shielding = integerValue(hero.get("shielding"), -1);
            return hp > 0 && ht >= hp && position >= 0 && position < size && shielding >= 0;
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private boolean hasCompleteNativeWorld(MultiplayerManager manager) {
        if (Dungeon.level == null || Dungeon.hero == null || !Dungeon.hero.isAlive()
                || Dungeon.hero.HP < 1 || Dungeon.hero.HT < Dungeon.hero.HP
                || Dungeon.hero.pos < 0 || Dungeon.hero.pos >= Dungeon.level.length()
                || manager.getLocalPlayerId() == null || manager.getLocalPlayerId().trim().isEmpty()) return false;
        String levelJson = SPDLevelSnapshot.currentLevelJson();
        return isCompleteNativeLevelSnapshot(levelJson, Dungeon.depth, Dungeon.seedCurDepth())
                && sameNativeHeroProof(Dungeon.hero,
                    extractHeroStateJson(levelJson));
    }

    private static RoomMemberInfo findConnectedRoomMember(String playerId) {
        if (playerId == null || playerId.isEmpty()) return null;
        for (RoomMemberInfo member : RoomLobbyState.getMembers()) {
            if (member != null && member.isConnected() && playerId.equals(member.getPlayerId())) return member;
        }
        return null;
    }

    private static LocalRoomAuthority.ValidatedHeroState validatedHero(Hero hero, String className) {
        if (!isValidNativeHero(hero, className, null)) return null;
        return new LocalRoomAuthority.ValidatedHeroState(className, "ALIVE",
                hero.HP, hero.HT, hero.pos, Math.max(0, hero.shielding()));
    }

    /**
     * Restores a guest Hero only after the authenticated room roster and bounded native class
     * preflight agree. The candidate is isolated until every native projection round-trips.
     */
    private static Hero bootstrapAuthenticatedRemoteHero(
            RemotePlayer remote, String className, String heroStateJson) {
        if (remote == null || heroStateJson == null || Dungeon.level == null
                || remote.playerId == null || remote.playerId.equals(MultiplayerManager.getInstance().getLocalPlayerId())
                || !className.equals(remote.heroClass)
                || !NativeHeroBootstrapValidator.isValid(heroStateJson, className, Dungeon.level.length())) return null;

        RemoteHero candidate = new RemoteHero();
        Actor.add(candidate);
        boolean committed = false;
        try {
            WorldSnapshot.restoreRemoteHeroState(candidate, heroStateJson);
            if (!isValidNativeHero(candidate, className, null)
                    || !sameNativeHeroProof(candidate, heroStateJson)) return null;

            // Do not disturb the current replica until the new candidate has passed full restore.
            if (!MessageRouter.clearRemoteHeroInstance(remote)) return null;
            remote.heroInstance = candidate;
            remote.heroClass = className;
            remote.hp = candidate.HP;
            remote.ht = candidate.HT;
            remote.pos = candidate.pos;
            remote.isAlive = candidate.isAlive();
            remote.nativeBootstrapVerified = true;
            committed = true;
            try {
                RemotePlayerActionReceiver.setupRemoteHeroInstanceOnRenderThread(remote);
            } catch (RuntimeException visualUnavailable) {
                // Native simulation state remains valid; sprite construction can be retried later.
            }
            return candidate;
        } catch (RuntimeException invalidRestore) {
            return null;
        } finally {
            if (!committed) {
                for (Buff buff : new java.util.ArrayList<>(candidate.buffs())) {
                    if (buff != null) buff.detach();
                }
                if (candidate.belongings != null) candidate.belongings.clear();
                Actor.remove(candidate);
                if (candidate.sprite != null) {
                    candidate.sprite.remove();
                    candidate.sprite = null;
                }
            }
        }
    }

    private Hero resolveHero(String playerId) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId != null && playerId.equals(manager.getLocalPlayerId())) return Dungeon.hero;
        RemotePlayer remote = playerId == null ? null : manager.getRemotePlayer(playerId);
        return remote == null ? null : remote.heroInstance;
    }

    private static boolean isValidNativeHero(Hero hero, String expectedClass, String suppliedState) {
        if (hero == null || hero.heroClass == null || !hero.isAlive()
                || !READY_HERO_CLASSES.contains(hero.heroClass.name())
                || !hero.heroClass.name().equals(expectedClass)
                || hero.HP < 1 || hero.HT < hero.HP || Dungeon.level == null
                || hero.pos < 0 || hero.pos >= Dungeon.level.length() || hero.shielding() < 0) return false;
        return suppliedState == null || sameNativeHeroProof(hero, suppliedState);
    }

    static boolean sameNativeHeroProof(Hero hero, String suppliedState) {
        if (hero == null || hero.heroClass == null || suppliedState == null
                || suppliedState.trim().isEmpty() || Dungeon.level == null
                || !NativeHeroBootstrapValidator.isValid(
                        suppliedState, hero.heroClass.name(), Dungeon.level.length())) return false;
        return sameNativeHeroProofProjection(SPDLevelSnapshot.currentHeroStateJson(hero),
                suppliedState, hero == Dungeon.hero);
    }

    /** Package-private for focused proof-normalization tests; caller must preflight both states. */
    static boolean sameNativeHeroProofProjection(
            String currentJson, String suppliedState, boolean compareProcessGlobalStatus) {
        try {
            JsonValue current = new JsonReader().parse(currentJson);
            JsonValue supplied = new JsonReader().parse(suppliedState);
            if (current == null || !current.isObject() || supplied == null || !supplied.isObject()) return false;

            if (!sameEncodedBundleValue(current.get("combatBundle"), supplied.get("combatBundle"))
                    || !sameEncodedBundleValue(current.get("inventoryBundle"), supplied.get("inventoryBundle"))) return false;
            if (compareProcessGlobalStatus) {
                if (!sameExactValue(current.get("potionStatusBundle"), supplied.get("potionStatusBundle"))
                        || !sameExactValue(current.get("scrollStatusBundle"), supplied.get("scrollStatusBundle"))) return false;
            }

            String[] required = {"nativeInventoryTreeVersion", "inventoryItemsJson", "nativeItemEconomyJson",
                    "hp", "ht", "pos", "shielding", "rooted", "paralysed", "cooldown",
                    "ankhCount", "blessedAnkhCount", "buffCount"};
            for (String key : required) {
                JsonValue expected = current.get(key);
                JsonValue actual = supplied.get(key);
                if (expected == null || actual == null) return false;
                if ("inventoryItemsJson".equals(key)) {
                    if (!sameJsonTextProjection(expected, actual, true)) return false;
                } else if ("nativeItemEconomyJson".equals(key)) {
                    if (!sameJsonTextProjection(expected, actual, false)) return false;
                } else if ("cooldown".equals(key)) {
                    if (!sameFloatValue(expected, actual)) return false;
                } else if (!sameJsonProjectionValue(expected, actual, false)) {
                    return false;
                }
            }

            JsonValue buffCountValue = current.get("buffCount");
            int buffCount = buffCountValue.asInt();
            if (buffCount < 0 || buffCount > 256) return false;
            for (int i = 0; i < buffCount; i++) {
                if (!sameEncodedBundleValue(current.get("buff_" + i), supplied.get("buff_" + i))) return false;
                JsonValue expectedCooldown = current.get("buffCooldown_" + i);
                JsonValue actualCooldown = supplied.get("buffCooldown_" + i);
                if (expectedCooldown == null || actualCooldown == null
                        || !sameFloatValue(expectedCooldown, actualCooldown)) return false;
            }

            // QuickSlot is a process-local UI projection. The inventory bundles still prove
            // every owned item, while item quickslotpos is normalized out of remote proof.
            // Only compare the projection when both sides represent this device's local Hero.
            if (compareProcessGlobalStatus) {
                JsonValue currentQuickslots = current.get("quickslotsJson");
                JsonValue suppliedQuickslots = supplied.get("quickslotsJson");
                if (currentQuickslots != null || suppliedQuickslots != null) {
                    if (currentQuickslots == null || suppliedQuickslots == null
                            || !sameJsonTextProjection(currentQuickslots, suppliedQuickslots, true)) return false;
                }
            }
            return true;
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static boolean sameEncodedBundleValue(JsonValue left, JsonValue right) {
        if (left == null || right == null || !left.isString() || !right.isString()) return false;
        try {
            JsonValue a = new JsonReader().parse(left.asString());
            JsonValue b = new JsonReader().parse(right.asString());
            return a != null && b != null && sameJsonProjectionValue(a, b, true);
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static boolean sameJsonTextProjection(JsonValue left, JsonValue right, boolean normalizeRuntimeFields) {
        if (left == null || right == null || !left.isString() || !right.isString()) return false;
        try {
            JsonValue a = new JsonReader().parse(left.asString());
            JsonValue b = new JsonReader().parse(right.asString());
            return a != null && b != null && sameJsonProjectionValue(a, b, normalizeRuntimeFields);
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static boolean sameExactValue(JsonValue left, JsonValue right) {
        return left != null && right != null
                && left.toJson(JsonWriter.OutputType.json).equals(right.toJson(JsonWriter.OutputType.json));
    }

    private static boolean sameFloatValue(JsonValue left, JsonValue right) {
        return left != null && right != null && left.isNumber() && right.isNumber()
                && Math.abs(left.asFloat() - right.asFloat()) <= 0.0001f;
    }

    private static boolean isRuntimeBundleField(String name) {
        return "id".equals(name) || "time".equals(name) || "quickslotpos".equals(name);
    }

    private static boolean sameJsonProjectionValue(JsonValue left, JsonValue right, boolean normalizeRuntimeFields) {
        if (left == null || right == null) return left == right;
        if (left.isObject() || right.isObject()) {
            if (!left.isObject() || !right.isObject()) return false;
            int leftCount = 0, rightCount = 0;
            for (JsonValue child = left.child; child != null; child = child.next) {
                if (normalizeRuntimeFields && isRuntimeBundleField(child.name)) continue;
                leftCount++;
                JsonValue other = right.get(child.name);
                if (other == null) return false;
                if ("serializedBundle".equals(child.name) && child.isString() && other.isString()) {
                    if (!sameEncodedBundleValue(child, other)) return false;
                } else if (!sameJsonProjectionValue(child, other, normalizeRuntimeFields)) {
                    return false;
                }
            }
            for (JsonValue child = right.child; child != null; child = child.next) {
                if (normalizeRuntimeFields && isRuntimeBundleField(child.name)) continue;
                rightCount++;
            }
            return leftCount == rightCount;
        }
        if (left.isArray() || right.isArray()) {
            if (!left.isArray() || !right.isArray() || left.size != right.size) return false;
            JsonValue a = left.child, b = right.child;
            while (a != null && b != null) {
                if (!sameJsonProjectionValue(a, b, normalizeRuntimeFields)) return false;
                a = a.next;
                b = b.next;
            }
            return a == null && b == null;
        }
        if (left.isString() || right.isString()) return left.isString() && right.isString()
                && left.asString().equals(right.asString());
        if (left.isNumber() || right.isNumber()) return left.isNumber() && right.isNumber()
                && Double.compare(left.asDouble(), right.asDouble()) == 0;
        if (left.isBoolean() || right.isBoolean()) return left.isBoolean() && right.isBoolean()
                && left.asBoolean() == right.asBoolean();
        return left.isNull() && right.isNull();
    }

    private static String extractHeroStateJson(String levelJson) {
        try {
            JsonValue level = new JsonReader().parse(levelJson);
            JsonValue heroState = level == null ? null : level.get("heroStateJson");
            return heroState != null && heroState.isString() ? heroState.asString() : null;
        } catch (RuntimeException malformed) {
            return null;
        }
    }

    private static void appendPlayer(StringBuilder out, RoomMemberInfo member, Hero hero) {
        String state = SPDLevelSnapshot.currentHeroStateJson(hero);
        out.append("{\"player_id\":").append(json(member.getPlayerId()))
                .append(",\"pos\":").append(hero.pos)
                .append(",\"hp\":").append(hero.HP)
                .append(",\"ht\":").append(hero.HT)
                .append(",\"class_name\":").append(json(hero.heroClass.name()))
                .append(",\"hero_state_json\":").append(json(state))
                .append(",\"ready\":").append(member.isReady())
                .append(",\"connected\":").append(member.isConnected())
                .append(",\"lifeState\":").append(json(member.getState()))
                .append('}');
    }

    private static boolean matchesWorld(LocalRoomAuthority.WorldState world, long seed, long sequence) {
        return world != null && world.seed == seed && world.sequence == sequence;
    }

    private static boolean sameWorld(LocalRoomAuthority.WorldState left, LocalRoomAuthority.WorldState right) {
        return left != null && right != null && left.seed == right.seed
                && left.sequence == right.sequence && left.depth == right.depth
                && left.branch == right.branch && left.completeSnapshot == right.completeSnapshot
                && left.publisherTerm == right.publisherTerm
                && java.util.Objects.equals(left.publisherPlayerId, right.publisherPlayerId)
                && left.publisherReady == right.publisherReady
                && left.transitionPending == right.transitionPending;
    }

    private static boolean hasCompleteTileSet(JsonValue tiles, int size) {
        if (tiles == null || !tiles.isArray() || tiles.size != size) return false;
        boolean[] seen = new boolean[size];
        String[] booleanFields = {"passable", "solid", "pit", "losBlocking", "flammable",
                "secret", "avoid", "water", "discoverable", "openSpace"};
        int count = 0;
        for (JsonValue tile = tiles.child; tile != null; tile = tile.next) {
            if (!tile.isObject()) return false;
            int position = integerValue(tile.get("pos"), -1);
            if (position < 0 || position >= size || seen[position]
                    || tile.get("terrain") == null || !tile.get("terrain").isNumber()) return false;
            for (String field : booleanFields) {
                JsonValue value = tile.get(field);
                if (value == null || !value.isBoolean()) return false;
            }
            seen[position] = true;
            count++;
        }
        return count == size;
    }

    private static boolean hasValidPositionSet(JsonValue positions, int size) {
        if (positions == null || !positions.isArray() || positions.size > size) return false;
        boolean[] seen = new boolean[size];
        for (JsonValue value = positions.child; value != null; value = value.next) {
            int position = integerValue(value, -1);
            if (position < 0 || position >= size || seen[position]) return false;
            seen[position] = true;
        }
        return true;
    }

    private static boolean hasObjectRows(JsonValue rows) {
        if (rows == null || !rows.isArray()) return false;
        for (JsonValue row = rows.child; row != null; row = row.next) {
            if (!row.isObject()) return false;
        }
        return true;
    }
    private static boolean hasArray(JsonValue object, String name) {
        JsonValue value = object == null ? null : object.get(name);
        return value != null && value.isArray();
    }

    private static boolean isNonEmptyBoundedString(JsonValue value, int maxLength) {
        return value != null && value.isString() && !value.asString().isEmpty()
                && value.asString().length() <= maxLength;
    }

    private static boolean isJsonArrayString(JsonValue value) {
        if (value == null || !value.isString()) return false;
        try {
            JsonValue parsed = new JsonReader().parse(value.asString());
            return parsed != null && parsed.isArray();
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static boolean integerEquals(JsonValue value, int expected) {
        return value != null && value.isNumber() && value.asDouble() == expected;
    }

    private static int integerValue(JsonValue value, int fallback) {
        if (value == null || !value.isNumber()) return fallback;
        double number = value.asDouble();
        if (!Double.isFinite(number) || number != Math.floor(number)
                || number < Integer.MIN_VALUE || number > Integer.MAX_VALUE) return fallback;
        return (int) number;
    }

    private static boolean longEquals(JsonValue value, long expected) {
        return value != null && value.isNumber() && value.asLong() == expected;
    }

    private static boolean isSupportedFeeling(String feeling) {
        return "NONE".equals(feeling) || "CHASM".equals(feeling) || "WATER".equals(feeling)
                || "GRASS".equals(feeling) || "DARK".equals(feeling) || "LARGE".equals(feeling)
                || "TRAPS".equals(feeling) || "SECRETS".equals(feeling);
    }

    private static String json(String value) {
        return new com.badlogic.gdx.utils.Json().toJson(value == null ? "" : value);
    }
}