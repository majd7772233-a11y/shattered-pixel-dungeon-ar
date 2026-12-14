package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.badlogic.gdx.utils.JsonWriter;
import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Actor;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Mob;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SnipersMark;
import com.shatteredpixel.shatteredpixeldungeon.items.weapon.SpiritBow;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.shatteredpixel.shatteredpixeldungeon.scenes.GameScene;
import com.shatteredpixel.shatteredpixeldungeon.windows.WndResurrect;
import com.watabou.noosa.Game;

import java.util.ArrayList;

public final class MessageRouter {

    private MessageRouter() {}

    private static volatile String lastSnapshotRouteDiagnostic = "not-routed";
    private static volatile int snapshotRouteCount;

    static String lastSnapshotRouteDiagnostic() {
        return lastSnapshotRouteDiagnostic;
    }

    static int snapshotRouteCount() {
        return snapshotRouteCount;
    }

    private static void runOnCurrentSessionRenderThread(MultiplayerManager manager, Runnable action) {
        final long generation = manager.getSessionGeneration();
        Game.runOnRenderThread(() -> Game.runWithRenderThreadGuard(
                () -> manager.isSessionGenerationCurrent(generation), action::run));
    }
    private static boolean routeRoomAuthorityNotification(MultiplayerManager manager, NetworkMessage message) {
        if (!RoomAuthorityProtocol.isAuthorityNotification(message.messageType)) return false;
        switch (message.messageType) {
            case ROOM_STATE:
                runOnCurrentSessionRenderThread(manager, () -> manager.applyRoomState(message));
                return true;
            case MATCH_START:
                runOnCurrentSessionRenderThread(manager, () -> manager.applyMatchStart(message));
                return true;
            case PLAYER_JOINED:
                runOnCurrentSessionRenderThread(manager, () -> handlePlayerJoinedMessage(message));
                return true;
            case PLAYER_LEFT:
                runOnCurrentSessionRenderThread(manager, () -> handlePlayerLeftMessage(message));
                return true;
            case READY:
                runOnCurrentSessionRenderThread(manager, () -> handleReadyMessage(message));
                return true;
            case LEVEL_PUBLISHER_CHANGED:
                runOnCurrentSessionRenderThread(manager, () -> handleLevelPublisherChanged(message));
                return true;
            default:
                return false;
        }
    }

    public static void routeMessage(NetworkMessage message) {
        if (message == null || message.messageType == null) return;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isMultiplayerActive()) return;
        if (routeRoomAuthorityNotification(manager, message)) return;

        switch (message.messageType) {
            case SESSION:
                // The session baseline is installed by MultiplayerManager before routing.
                break;
            case SNAPSHOT:
                snapshotRouteCount++;
                lastSnapshotRouteDiagnostic = "routed sequence=" + message.sequence
                        + " active=" + manager.isMultiplayerActive()
                        + " generation=" + manager.getSessionGeneration()
                        + " routeCount=" + snapshotRouteCount;
                handleSnapshotMessage(message);
                break;
            case EVENT_BATCH:
                // Event batches update native actors, hero state, sprites and loot. Transport
                // callbacks may run off-thread, so serialize their application with game turns.
                runOnCurrentSessionRenderThread(manager, () -> handleEventBatchMessage(message));
                break;
            case COMBAT_REQUEST:
                handleCombatRequest(message);
                break;
            case ACTION_ACCEPTED:
                runOnCurrentSessionRenderThread(manager, () -> handleAcceptedActionMessage(message));
                break;
            case ACK:
                runOnCurrentSessionRenderThread(manager, () -> handleServerAckMessage(message));
                break;
            case MATCH_END:
                runOnCurrentSessionRenderThread(manager, () -> handleSequencedMatchEnd(message));
                break;
            case ERROR:
                handleErrorMessage(message);
                break;
            case PING:
                // PING is transport liveness only. The Worker returns {pong:true}; it has no
                // player/entity semantics and must never enter the legacy Hero receiver.
                handlePingMessage(message);
                break;
            case CHAT:
                // The Worker currently relays CHAT, but this Android client has no chat surface.
                // Keep it explicitly non-routed until a typed chat UI/contract is implemented.
                break;
            case HELLO:
            case CREATE_ROOM:
            case JOIN_ROOM:
            case HERO_SELECT:
            case ROOM_AUTH_CHALLENGE:
            case ROOM_AUTH_RESPONSE:
            case ROOM_AUTH_ACCEPTED:
            case ROOM_AUTHENTICATED_FRAME:
            case ROOM_AUTHENTICATED_DELIVERY:
            case NATIVE_MOVE_REQUEST:
                // Native MOVE requests are consumed only by LANLocalRoomAuthorityPeerListener
                // after HMAC unwrap and exact peer/session binding; never execute them here.
            case ACTION:
            case LEVEL_DATA:
            case LEVEL_READY:
            case RESYNC:
            case RECONNECT:
            case LEAVE:
                // Client commands and LAN authentication frames are handled by MultiplayerManager
                // or the local peer listener; they are not server-to-client gameplay notifications.
                // Never dispatch these control envelopes to RemotePlayerActionReceiver.
                break;
            default:
                // A future enum value must be assigned a typed route before it can mutate SPD.
                manager.requestResync(message.sequence);
                break;
        }
    }

    private static void handlePlayerJoinedMessage(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (message == null || message.payloadJson == null) {
            manager.requestResync(message == null ? manager.getLastSequence() : message.sequence);
            return;
        }
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            String playerId = stringValue(payload == null ? null : payload.get("playerId"), null);
            JsonValue positionValue = payload == null ? null : payload.get("pos");
            if (payload == null || !payload.isObject() || playerId == null || playerId.isEmpty()
                    || message.senderId == null || !message.senderId.equals(playerId)
                    || positionValue == null || !positionValue.isNumber()) {
                throw new IllegalArgumentException("Invalid PLAYER_JOINED identity or position");
            }
            double rawPosition = positionValue.asDouble();
            if (!Double.isFinite(rawPosition) || rawPosition != Math.floor(rawPosition)
                    || rawPosition < 0d || rawPosition > Integer.MAX_VALUE) {
                throw new IllegalArgumentException("Invalid PLAYER_JOINED position");
            }
            int position = (int) rawPosition;
            if (Dungeon.level != null && position >= Dungeon.level.length()) {
                throw new IllegalArgumentException("PLAYER_JOINED position is outside the active level");
            }
            if (playerId.equals(manager.getLocalPlayerId())) return;

            RemotePlayer remote = manager.getRemotePlayer(playerId);
            if (remote == null) {
                remote = new RemotePlayer(playerId, "Player", "WARRIOR");
                remote.pos = position;
                remote.hp = 20;
                remote.ht = 20;
                manager.addRemotePlayer(remote);
                RemotePlayerActionReceiver.setupRemoteHeroInstanceOnRenderThread(remote);
            } else {
                int oldPosition = remote.pos;
                remote.pos = position;
                if (remote.heroInstance != null) {
                    remote.heroInstance.pos = position;
                    if (remote.heroInstance.sprite != null && oldPosition != position) {
                        remote.heroInstance.sprite.move(oldPosition, position);
                    }
                }
            }
        } catch (RuntimeException invalidJoin) {
            manager.requestResync(message.sequence);
        }
    }

    private static void handleReadyMessage(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (message == null || message.payloadJson == null) return;
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            String playerId = stringValue(payload == null ? null : payload.get("playerId"), null);
            JsonValue readyValue = payload == null ? null : payload.get("ready");
            if (payload == null || !payload.isObject() || playerId == null || playerId.isEmpty()
                    || message.senderId == null || !message.senderId.equals(playerId)
                    || readyValue == null
                    || !(readyValue.isBoolean() || (readyValue.isNumber()
                        && (readyValue.asDouble() == 0d || readyValue.asDouble() == 1d)))) {
                throw new IllegalArgumentException("Invalid READY identity or state");
            }
            if (playerId.equals(manager.getLocalPlayerId())) return;
            RemotePlayer remote = manager.getRemotePlayer(playerId);
            if (remote == null) {
                // PLAYER_JOINED is ordered before READY by the Worker; a missing player means
                // the client has missed control state and must request the authoritative snapshot.
                manager.requestResync(message.sequence);
                return;
            }
            remote.isReady = readyValue.isBoolean() ? readyValue.asBoolean() : readyValue.asInt() == 1;
        } catch (RuntimeException invalidReady) {
            manager.requestResync(message.sequence);
        }
    }

    private static void handlePingMessage(NetworkMessage message) {
        if (message == null || message.payloadJson == null) return;
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            JsonValue pong = payload == null ? null : payload.get("pong");
            // The response is intentionally consumed without touching sequence, actors or state.
            if (pong != null && pong.isBoolean() && pong.asBoolean()) return;
        } catch (RuntimeException ignored) {
            // Liveness frames are not world state; malformed PINGs are discarded, not replayed.
        }
    }
    private static void handlePlayerLeftMessage(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (message == null || message.payloadJson == null) return;

        // Preserve the legacy identity contract: use payload.playerId when it is a string,
        // otherwise fall back to the server-authored senderId.
        String playerId = message.senderId;
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            JsonValue idValue = payload == null ? null : payload.get("playerId");
            if (idValue != null && idValue.isString()) playerId = idValue.asString();
        } catch (RuntimeException ignored) {
            // The server sender ID remains the fallback for a malformed leave envelope.
        }
        removeRemotePlayerReplica(playerId);
    }

    /**
     * Removes one authenticated remote-player replica from the native world.
     * Shared by authority-side lobby LEAVE commits and recipient-side PLAYER_LEFT delivery so
     * both paths detach the exact same Actor, Buff, mob-target and render references.
     * Must run on the game/render thread.
     */
    static boolean clearRemoteHeroInstance(RemotePlayer remote) {
        if (remote == null) return false;
        remote.nativeBootstrapVerified = false;
        Hero remoteHero = remote.heroInstance;
        if (remoteHero == null) return true;

        // Clear references before the next shared-world tick can encode a PLAYER target
        // whose stable player ID no longer exists in the connected Actor graph.
        if (Dungeon.level != null) {
            for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
                mob.multiplayerForgetTarget(remoteHero);
            }
        }
        for (Buff buff : new ArrayList<>(remoteHero.buffs())) {
            if (buff != null) buff.detach();
        }
        if (remoteHero.belongings != null) remoteHero.belongings.clear();
        Actor.remove(remoteHero);
        if (remoteHero.sprite != null) {
            remoteHero.sprite.remove();
            remoteHero.sprite = null;
        }
        remote.heroInstance = null;
        return true;
    }

    static boolean removeRemotePlayerReplica(String playerId) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId == null || playerId.isEmpty()
                || playerId.equals(manager.getLocalPlayerId())) return false;

        RemotePlayer remote = manager.getRemotePlayer(playerId);
        if (remote == null) return true;
        clearRemoteHeroInstance(remote);
        manager.removeRemotePlayer(playerId);
        return manager.getRemotePlayer(playerId) == null;
    }

    private static void handleLevelPublisherChanged(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (message == null || message.payloadJson == null) return;
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            if (payload == null || !payload.isObject()) {
                throw new IllegalArgumentException("Invalid publisher state");
            }
            String publisherId = stringValue(payload.get("publisherId"), null);
            long term = longValue(payload.get("term"), -1L);
            String reason = stringValue(payload.get("reason"), "");
            if (term < 0L) throw new IllegalArgumentException("Missing publisher generation");
            manager.applyLevelPublisherChange(publisherId, term);
            if (manager.isLevelPublisher()) {
                manager.publishPublisherRebase("RECONNECT".equals(reason));
            }
        } catch (RuntimeException invalidState) {
            manager.requestResync(message.sequence);
        }
    }

    private static void handleCombatRequest(NetworkMessage message) {
        if (message == null || message.payloadJson == null) return;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        // Resolve/create the RemoteHero and its sprite on Render, then submit the native
        // simulation to that exact actor's scheduler turn.
        runOnCurrentSessionRenderThread(manager, () -> prepareCombatRequestOnRenderThread(message));
    }

    private static void prepareCombatRequestOnRenderThread(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isMultiplayerActive() || Dungeon.level == null || Dungeon.hero == null) return;
        final long expectedSequence = message.sequence;
        final int expectedBranch = Dungeon.branch;
        if (expectedSequence < 0L || manager.getLastSequence() != expectedSequence) {
            manager.requestResync(manager.getLastSequence());
            return;
        }
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            String attackerId = stringValue(payload.get("attackerId"), null);
            if (attackerId == null || attackerId.trim().isEmpty()) {
                manager.requestResync(manager.getLastSequence());
                return;
            }

            RemotePlayer remote = manager.getRemotePlayer(attackerId);
            if (remote == null) {
                remote = new RemotePlayer(attackerId, "Player", "WARRIOR");
                manager.addRemotePlayer(remote);
            }
            RemotePlayerActionReceiver.setupRemoteHeroInstanceOnRenderThread(remote);
            if (!(remote.heroInstance instanceof com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero)) {
                manager.requestResync(manager.getLastSequence());
                return;
            }

            final RemotePlayer expectedRemote = remote;
            final com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero expectedHero =
                    (com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero) remote.heroInstance;
            final com.shatteredpixel.shatteredpixeldungeon.levels.Level expectedLevel = Dungeon.level;
            final int expectedDepth = Dungeon.depth;
            final long expectedSessionGeneration = manager.getSessionGeneration();

            boolean submitted = Actor.submitNativeActorCommand(expectedHero, () -> {
                if (!manager.isSessionGenerationCurrent(expectedSessionGeneration)
                        || Dungeon.level != expectedLevel || Dungeon.depth != expectedDepth
                        || Dungeon.branch != expectedBranch || message.sequence != expectedSequence
                        || manager.getLastSequence() != expectedSequence
                        || Dungeon.hero == null || !manager.isMultiplayerActive()
                        || manager.getRemotePlayer(attackerId) != expectedRemote
                        || expectedRemote.heroInstance != expectedHero
                        || !Actor.chars().contains(expectedHero)) {
                    throw new IllegalStateException("STALE_NATIVE_COMBAT_REQUEST_CONTEXT");
                }
                executeCombatRequestOnActorThread(message, expectedRemote, expectedHero,
                        expectedLevel, expectedDepth, expectedBranch, expectedSequence,
                        expectedSessionGeneration);
                return Boolean.TRUE;
            }, (result, failure) -> {
                if (failure != null || !Boolean.TRUE.equals(result)) {
                    manager.requestResync(manager.getLastSequence());
                }
            });

            if (!submitted) {
                manager.requestResync(manager.getLastSequence());
            }
        } catch (RuntimeException invalidRequest) {
            manager.requestResync(manager.getLastSequence());
        }
    }

    private static void executeCombatRequestOnActorThread(
            NetworkMessage message,
            RemotePlayer expectedRemote,
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero expectedRemoteHero,
            com.shatteredpixel.shatteredpixeldungeon.levels.Level expectedLevel,
            int expectedDepth,
            int expectedBranch,
            long expectedSequence,
            long expectedSessionGeneration) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isSessionGenerationCurrent(expectedSessionGeneration)
                || !manager.isMultiplayerActive() || Dungeon.level != expectedLevel
                || Dungeon.depth != expectedDepth || Dungeon.branch != expectedBranch
                || message.sequence != expectedSequence || manager.getLastSequence() != expectedSequence
                || Dungeon.hero == null
                || manager.getRemotePlayer(expectedRemote.playerId) != expectedRemote
                || expectedRemote.heroInstance != expectedRemoteHero
                || !Actor.chars().contains(expectedRemoteHero)) {
            throw new IllegalStateException("STALE_NATIVE_COMBAT_REQUEST_CONTEXT");
        }
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            String requestId = stringValue(payload.get("requestId"), message.requestId);
            String attackerId = stringValue(payload.get("attackerId"), null);
            String targetType = stringValue(payload.get("targetType"), "MOB");
            String targetEntityId = stringValue(payload.get("targetEntityId"), null);
            String targetPlayerId = stringValue(payload.get("targetPlayerId"), null);
            String attackerStateBefore = stringValue(payload.get("attackerStateBefore"), null);
            String attackWeaponMode = stringValue(payload.get("attackWeaponMode"), "EQUIPPED");
            String attackWeaponBundle = stringValue(payload.get("attackWeaponBundle"), "");
            JsonValue projectileMutationValue = payload.get("projectileMutation");
            JsonValue spiritArrowValue = payload.get("spiritArrow");
            boolean spiritArrowAttack = "SPIRIT_ARROW".equals(attackWeaponMode);
            boolean throwWithImpact = "THROWN".equals(attackWeaponMode)
                    && projectileMutationValue != null && projectileMutationValue.isObject();
            String projectileMutationJson = throwWithImpact ? projectileMutationValue.toString() : null;
            String projectileHeapId = throwWithImpact ? stringValue(projectileMutationValue.get("heapId"), null) : null;
            String projectileItemId = throwWithImpact ? stringValue(projectileMutationValue.get("projectileItemId"), null) : null;
            String projectileResultItemId = throwWithImpact ? stringValue(projectileMutationValue.get("resultItemId"), null) : null;
            int projectileCell = throwWithImpact ? intValue(projectileMutationValue.get("targetPos"), -1) : -1;
            String projectileSourceItemId = throwWithImpact ? stringValue(projectileMutationValue.get("itemId"), null) : null;
            int projectileSourceQuantity = throwWithImpact ? intValue(projectileMutationValue.get("sourceQuantityBefore"), -1) : -1;
            if ("THROWN".equals(attackWeaponMode) && !throwWithImpact) {
                throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
            }
            if (spiritArrowAttack && (spiritArrowValue == null || !spiritArrowValue.isObject()
                    || projectileMutationValue != null)) {
                throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
            }
            float damageMultiplier = floatValue(payload.get("damageMultiplier"), 1f);
            float damageBonus = floatValue(payload.get("damageBonus"), 0f);
            float accuracyMultiplier = floatValue(payload.get("accuracyMultiplier"), 1f);
            int attackerPos = intValue(payload.get("attackerPos"), -1);
            if (requestId == null || attackerId == null || attackerStateBefore == null
                    || attackerPos < 0 || attackerPos >= Dungeon.level.length()
                    || ("MOB".equals(targetType) && (!manager.isLevelPublisher() || targetEntityId == null))
                    || ("PLAYER".equals(targetType) && (!manager.getLocalPlayerId().equals(targetPlayerId)
                        || Dungeon.hero == null || Dungeon.hero.HP <= 0))
                    || (!"MOB".equals(targetType) && !"PLAYER".equals(targetType))) {
                throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
            }
            com.shatteredpixel.shatteredpixeldungeon.actors.Char target;
            Integer resolvedTargetLocalActorId = null;
            if ("PLAYER".equals(targetType)) {
                target = Dungeon.hero;
            } else {
                Integer localMobId = manager.getLocalActorIdForServerEntity(targetEntityId);
                resolvedTargetLocalActorId = localMobId;
                if (localMobId == null) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
                Mob mobTarget = null;
                for (Mob candidate : Dungeon.level.mobs) {
                    if (candidate.id() == localMobId) { mobTarget = candidate; break; }
                }
                target = mobTarget;
            }
            if (target == null || target.HP <= 0) {
                throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
            }
            RemotePlayer remote = manager.getRemotePlayer(attackerId);
            if (remote != expectedRemote || remote.heroInstance != expectedRemoteHero
                    || !Actor.chars().contains(expectedRemoteHero)
                    || Dungeon.level != expectedLevel || Dungeon.depth != expectedDepth
                    || Dungeon.branch != expectedBranch || message.sequence != expectedSequence
                    || manager.getLastSequence() != expectedSequence
                    || !manager.isSessionGenerationCurrent(expectedSessionGeneration)) {
                throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
            }
            com.shatteredpixel.shatteredpixeldungeon.actors.hero.RemoteHero remoteHero = expectedRemoteHero;
            WorldSnapshot.restoreRemoteHeroState(remoteHero, attackerStateBefore);
            remoteHero.pos = attackerPos;
            com.shatteredpixel.shatteredpixeldungeon.items.KindOfWeapon chosenWeapon = null;
            if ("THROWN".equals(attackWeaponMode) && throwWithImpact) {
                com.shatteredpixel.shatteredpixeldungeon.items.Item source = null;
                for (com.shatteredpixel.shatteredpixeldungeon.items.Item candidate
                        : remoteHero.belongings.getAllItems(com.shatteredpixel.shatteredpixeldungeon.items.Item.class)) {
                    if (candidate != null && projectileSourceItemId.equals(candidate.multiplayerItemId())) {
                        if (source != null) { throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED"); }
                        source = candidate;
                    }
                }
                if (source == null || source.quantity() != projectileSourceQuantity || !source.stackable
                        || !source.getClass().getName().equals(stringValue(projectileMutationValue.get("itemClass"), ""))
                        || projectileCell < 0 || projectileCell >= Dungeon.level.length()) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
                com.shatteredpixel.shatteredpixeldungeon.items.Item detached = source.detach(remoteHero.belongings.backpack);
                if (detached == null || detached.quantity() != 1) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
                if (projectileSourceQuantity > 1) detached.setMultiplayerItemId(projectileItemId);
                if (!projectileItemId.equals(detached.multiplayerItemId())
                        || !attackWeaponBundle.equals(SPDLevelSnapshot.currentItemBundle(detached))
                        || !(detached instanceof com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon)) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
                chosenWeapon = (com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon) detached;
            } else if ("THROWN".equals(attackWeaponMode) || "ABILITY".equals(attackWeaponMode)) {
                chosenWeapon = SPDLevelSnapshot.findOwnedAttackWeapon(remoteHero, attackWeaponBundle);
                if (chosenWeapon == null || ("THROWN".equals(attackWeaponMode)
                        && !(chosenWeapon instanceof com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon))) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
            } else if (spiritArrowAttack) {
                chosenWeapon = SPDLevelSnapshot.findOwnedAttackWeapon(remoteHero, attackWeaponBundle);
                if (!(chosenWeapon instanceof SpiritBow)) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
                SpiritBow bow = (SpiritBow) chosenWeapon;
                SnipersMark mark = remoteHero.buff(SnipersMark.class);
                int expectedMarkId = intValue(spiritArrowValue.get("markBuffId"), -1);
                float expectedMarkBonus = floatValue(spiritArrowValue.get("markBonus"), Float.NaN);
                String expectedMarkEntityId = stringValue(spiritArrowValue.get("targetEntityId"), "");
                String expectedBowItemId = stringValue(spiritArrowValue.get("bowItemId"), "");
                if (mark == null || mark.id() != expectedMarkId || expectedMarkId < 1
                        || resolvedTargetLocalActorId == null
                        || !targetEntityId.equals(expectedMarkEntityId)
                        || !targetEntityId.equals(mark.serverEntityId)
                        || !Float.isFinite(expectedMarkBonus)
                        || Math.abs(mark.percentDmgBonus - expectedMarkBonus) > 0.0001f
                        || !bow.multiplayerItemId().equals(expectedBowItemId)
                        || !("NONE".equals(String.valueOf(bow.augment))
                            || "DAMAGE".equals(String.valueOf(bow.augment)))) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
                // The mark stores a process-local Actor ID. Rebind only the transient authority
                // copy after the server has validated its stable entity ID against the level.
                mark.object = resolvedTargetLocalActorId;
            } else if (!"EQUIPPED".equals(attackWeaponMode) && !"UNARMED".equals(attackWeaponMode)) {
                throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
            } else if ("EQUIPPED".equals(attackWeaponMode)) {
                com.shatteredpixel.shatteredpixeldungeon.items.KindOfWeapon equipped =
                        remoteHero.belongings == null ? null : remoteHero.belongings.weapon();
                String equippedBundle = equipped == null ? "" : SPDLevelSnapshot.currentItemBundle(equipped);
                if (!equippedBundle.equals(attackWeaponBundle)) {
                    throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                }
            } else if ("UNARMED".equals(attackWeaponMode)
                    && remoteHero.belongings != null && remoteHero.belongings.weapon() != null) {
                throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
            }
            com.shatteredpixel.shatteredpixeldungeon.items.KindOfWeapon previousThrown = remoteHero.belongings.thrownWeapon;
            com.shatteredpixel.shatteredpixeldungeon.items.KindOfWeapon previousAbility = remoteHero.belongings.abilityWeapon;
            boolean authorityCombatStarted = false;
            boolean actionCostCaptureStarted = false;
            try {
                manager.beginAuthorityCombat(requestId);
                authorityCombatStarted = true;
                remoteHero.beginNativeCombatActionCostCapture();
                actionCostCaptureStarted = true;
                remoteHero.belongings.thrownWeapon = null;
                remoteHero.belongings.abilityWeapon = null;
                if ("THROWN".equals(attackWeaponMode) && throwWithImpact) {
                    com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon projectile =
                            (com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon) chosenWeapon;
                    if (!remoteHero.beginNativeProjectileMutation(attackerStateBefore, projectileMutationJson,
                            projectileCell, projectileHeapId, projectileItemId, projectileResultItemId)) {
                        throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                    }
                    boolean hit = remoteHero.shoot(target, projectile);
                    String outcome = projectile.resolveMultiplayerProjectileImpact(remoteHero, target, projectileCell,
                            hit, projectileHeapId, projectileItemId, projectileResultItemId);
                    remoteHero.finishNativeProjectileMutation(outcome, target);
                } else if ("THROWN".equals(attackWeaponMode)) {
                    remoteHero.shoot(target,
                            (com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.MissileWeapon) chosenWeapon);
                } else if (spiritArrowAttack) {
                    SpiritBow bow = (SpiritBow) chosenWeapon;
                    SnipersMark mark = remoteHero.buff(SnipersMark.class);
                    bow.sniperSpecial = true;
                    bow.sniperSpecialBonusDamage = mark.percentDmgBonus;
                    if (!remoteHero.beginNativeSpiritArrowAttack(attackerStateBefore,
                            spiritArrowValue.toString(), attackWeaponBundle, mark.id())) {
                        bow.sniperSpecial = false;
                        throw new IllegalStateException("NATIVE_COMBAT_REQUEST_REJECTED");
                    }
                    remoteHero.shoot(target, bow.knockArrow());
                    bow.sniperSpecial = false;
                    remoteHero.finishNativeSpiritArrowAttack(target);
                } else {
                    if ("ABILITY".equals(attackWeaponMode)) remoteHero.belongings.abilityWeapon = chosenWeapon;
                    remoteHero.attack(target, damageMultiplier, damageBonus, accuracyMultiplier);
                }
                float nativeActionCost = remoteHero.finishNativeCombatActionCostCapture();
                if (!Float.isFinite(nativeActionCost) || nativeActionCost < 0f) {
                    throw new IllegalStateException("NATIVE_COMBAT_ACTION_COST_NOT_CAPTURED");
                }
            } finally {
                if (actionCostCaptureStarted) {
                    remoteHero.cancelNativeCombatActionCostCapture();
                }
                remoteHero.belongings.thrownWeapon = previousThrown;
                remoteHero.belongings.abilityWeapon = previousAbility;
                if (authorityCombatStarted) {
                    manager.endAuthorityCombat();
                }
            }
        } catch (RuntimeException error) {
            throw new IllegalStateException("NATIVE_COMBAT_EXECUTION_FAILED", error);
        }
    }

    private static boolean isSupportedSequencedEvent(String eventType) {
        return "PLAYER_ATTACKED".equals(eventType) || "MOB_MOVED".equals(eventType)
                || "MOB_ATTACKED".equals(eventType) || "CHAR_DAMAGED".equals(eventType)
                || "PLAYER_MOVED".equals(eventType) || "PLAYER_DAMAGED".equals(eventType)
                || "CHAR_DIED".equals(eventType) || "PLAYER_REVIVED".equals(eventType)
                || "HERO_BUFF_TICKED".equals(eventType) || "NATIVE_WORLD_MUTATION".equals(eventType)
                || "ITEM_PICKED_UP".equals(eventType) || "CHEST_OPENED".equals(eventType)
                || "LEVEL_TRANSITION".equals(eventType) || "LEVEL_TRANSITION_ABORTED".equals(eventType)
                || "MATCH_END".equals(eventType) || "PLAYER_LEFT".equals(eventType);
    }

    private static boolean isValidSequencedEventAction(String eventType, JsonValue action) {
        if (action == null || !action.isObject()) return false;
        if ("PLAYER_MOVED".equals(eventType)) {
            return hasNonEmptyString(action.get("playerId")) && isNonNegativeInteger(action.get("pos"));
        }
        if ("MOB_MOVED".equals(eventType)) {
            boolean hasMobId = isNonNegativeInteger(action.get("mobId"));
            boolean hasStableTarget = hasNonEmptyString(action.get("targetId"));
            JsonValue destination = action.get("toPos") == null ? action.get("targetPosAfter") : action.get("toPos");
            return (hasMobId || hasStableTarget) && isNonNegativeInteger(destination);
        }
        if ("PLAYER_ATTACKED".equals(eventType) || "PLAYER_DAMAGED".equals(eventType)) {
            return hasNonEmptyString(action.get("targetId"))
                    && isNonNegativeInteger(action.get("targetHp"))
                    && isPositiveInteger(action.get("targetHt"));
        }
        if ("CHAR_DIED".equals(eventType)) {
            return hasNonEmptyString(action.get("playerId")) || hasNonEmptyString(action.get("targetPlayerId"));
        }
        if ("PLAYER_LEFT".equals(eventType)) return hasNonEmptyString(action.get("playerId"));
        if ("PLAYER_REVIVED".equals(eventType)) {
            return hasNonEmptyString(action.get("playerId"))
                    && (isNonNegativeInteger(action.get("hp")) || hasNonEmptyString(action.get("heroStateJson")));
        }
        if ("CHEST_OPENED".equals(eventType)) return isNonNegativeInteger(action.get("itemPos"));
        if ("LEVEL_TRANSITION".equals(eventType)) {
            return hasNonEmptyString(action.get("playerId"))
                    && isPositiveInteger(action.get("fromDepth")) && isPositiveInteger(action.get("depth"))
                    && isNonNegativeInteger(action.get("transitionPos"))
                    && hasNonEmptyString(action.get("transitionType"))
                    && hasNonEmptyString(action.get("targetType"))
                    && isNonNegativeInteger(action.get("targetBranch"));
        }
        if ("LEVEL_TRANSITION_ABORTED".equals(eventType)) {
            return isPositiveInteger(action.get("fromDepth")) && isPositiveInteger(action.get("depth"))
                    && isNonNegativeInteger(action.get("transitionPos"))
                    && isNonNegativeInteger(action.get("targetBranch"));
        }
        if ("MATCH_END".equals(eventType)) {
            return MultiplayerManager.getInstance().isValidMatchEndResult(
                    action.toJson(JsonWriter.OutputType.json), stringValue(action.get("gameMode"), null));
        }
        // These types deliberately fall back to a full snapshot rather than scalar application.
        return isSupportedSequencedEvent(eventType);
    }

    private static boolean hasNonEmptyString(JsonValue value) {
        return value != null && value.isString() && !value.asString().isEmpty();
    }

    private static boolean isNonNegativeInteger(JsonValue value) {
        return value != null && value.isNumber() && Double.isFinite(value.asDouble())
                && value.asDouble() >= 0d && value.asDouble() <= 9007199254740991d
                && value.asDouble() == Math.floor(value.asDouble());
    }

    private static boolean isPositiveInteger(JsonValue value) {
        return isNonNegativeInteger(value) && value.asDouble() >= 1d;
    }

    private static void handleAcceptedActionMessage(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        // Correlate the exact recipient-bound Native MOVE receipt even when EVENT_BATCH already
        // advanced this sequence and the generic handler below will discard it as a duplicate.
        manager.onLocalLanNativeMoveAccepted(message);
        if (message == null || message.sequence <= manager.getLastSequence() || manager.hasPendingResync()) return;
        if (message.sequence != manager.getLastSequence() + 1L) {
            manager.requestResync(message.sequence);
            return;
        }
        WorldSnapshot rollback = null;
        try {
            JsonValue accepted = message.payloadJson == null ? null : new JsonReader().parse(message.payloadJson);
            JsonValue action = accepted == null ? null : accepted.get("action");
            String eventType = stringValue(accepted == null ? null : accepted.get("eventType"), "");
            String status = stringValue(accepted == null ? null : accepted.get("status"), "");
            if (accepted == null || !accepted.isObject() || !"ACCEPTED".equals(status)
                    || action == null || !isValidSequencedEventAction(eventType, action)) {
                manager.requestResync(message.sequence);
                return;
            }
            rollback = WorldSnapshot.captureLocalRollbackBaseline();
            if (rollback == null) {
                manager.requestResync(message.sequence);
                return;
            }
            applyAcceptedAction(message);
            if (manager.hasPendingResync()) {
                WorldSnapshot.rollbackToLocalBaseline(rollback);
                manager.requestResync(message.sequence);
                return;
            }
            if (!WorldSnapshot.markCurrentWorldApplied(message.sequence)) {
                WorldSnapshot.rollbackToLocalBaseline(rollback);
                manager.requestResync(message.sequence);
                return;
            }
            if (!manager.commitAppliedSequence(message.sequence)) {
                WorldSnapshot.rollbackToLocalBaseline(rollback);
                manager.requestResync(message.sequence);
            }
        } catch (RuntimeException invalidAcceptedResult) {
            if (rollback != null) WorldSnapshot.rollbackToLocalBaseline(rollback);
            manager.requestResync(message.sequence);
        }
    }

    private static void handleServerAckMessage(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        manager.handleServerEntityAck(message);
        if (message == null || message.payloadJson == null) return;
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            boolean accepted = payload != null && payload.isObject()
                    && payload.get("accepted") != null && payload.get("accepted").asBoolean();
            String source = stringValue(payload == null ? null : payload.get("source"), "");
            // LEVEL_DATA is a complete publisher checkpoint. Its ACK can safely establish a
            // sequence even when that publication persisted more than one server event.
            if (!accepted || !"SPD_JAVA_GENERATOR".equals(source)
                    || message.sequence < manager.getLastSequence()) return;
            if (WorldSnapshot.markCurrentWorldApplied(message.sequence)) {
                manager.markSnapshotApplied(message.sequence);
                manager.markWorldSynchronized();
            } else {
                manager.requestResync(message.sequence);
            }
        } catch (RuntimeException invalidAck) {
            // Identity acknowledgements do not carry world authority unless fully validated above.
        }
    }

    private static void handleSequencedMatchEnd(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (message == null || message.sequence <= manager.getLastSequence() || manager.hasPendingResync()) return;
        if (message.sequence != manager.getLastSequence() + 1L) {
            manager.requestResync(message.sequence);
            return;
        }
        try {
            JsonValue payload = message.payloadJson == null ? null : new JsonReader().parse(message.payloadJson);
            if (payload == null || !payload.isObject()) {
                manager.requestResync(message.sequence);
                return;
            }
            String resultJson = payload.toJson(JsonWriter.OutputType.json);
            String resultMode = stringValue(payload.get("gameMode"), null);
            if (!manager.isValidMatchEndResult(resultJson, resultMode)) {
                manager.requestResync(message.sequence);
                return;
            }
            if (!manager.commitAppliedSequence(message.sequence)) {
                manager.requestResync(message.sequence);
                return;
            }
            if (!manager.applyMatchEndResult(resultJson, resultMode)) {
                manager.rollbackAppliedSequence(message.sequence, message.sequence - 1L);
                manager.requestResync(message.sequence);
            }
        } catch (RuntimeException invalidMatchEnd) {
            manager.requestResync(message.sequence);
        }
    }

    private static void applyAcceptedAction(NetworkMessage message) {
        if (message.payloadJson == null) return;
        try {
            JsonValue payload = new JsonReader().parse(message.payloadJson);
            String eventType = stringValue(payload.get("eventType"), "");
            JsonValue action = payload.get("action");
            if (action == null || !action.isObject()) return;

            // The native authority also resolves attacker-side procs, cooldown and reactive
            // damage. Replace the attacker's optimistic state with that accepted native result.
            String eventAttackerId = stringValue(action.get("attackerId"), null);
            String attackerStateJson = stringValue(action.get("attackerStateJson"), "");
            if (eventAttackerId != null && !attackerStateJson.isEmpty() && !"null".equals(attackerStateJson)) {
                MultiplayerManager manager = MultiplayerManager.getInstance();
                if (eventAttackerId.equals(manager.getLocalPlayerId()) && Dungeon.hero != null) {
                    int oldHeroPos = Dungeon.hero.pos;
                    WorldSnapshot.restoreRemoteHeroState(Dungeon.hero, attackerStateJson);
                    if (Dungeon.hero.sprite != null && oldHeroPos != Dungeon.hero.pos) {
                        Dungeon.hero.sprite.move(oldHeroPos, Dungeon.hero.pos);
                    }
                } else {
                    RemotePlayer remoteAttacker = manager.getRemotePlayer(eventAttackerId);
                    if (remoteAttacker == null) {
                        remoteAttacker = new RemotePlayer(eventAttackerId, "Player", "WARRIOR");
                        RemotePlayerActionReceiver.setupRemoteHeroInstance(remoteAttacker);
                        manager.addRemotePlayer(remoteAttacker);
                    }
                    if (remoteAttacker.heroInstance != null) {
                        int oldHeroPos = remoteAttacker.heroInstance.pos;
                        WorldSnapshot.restoreRemoteHeroState(remoteAttacker.heroInstance, attackerStateJson);
                        remoteAttacker.hp = remoteAttacker.heroInstance.HP;
                        remoteAttacker.ht = remoteAttacker.heroInstance.HT;
                        remoteAttacker.pos = remoteAttacker.heroInstance.pos;
                        if (remoteAttacker.heroInstance.sprite != null && oldHeroPos != remoteAttacker.heroInstance.pos) {
                            remoteAttacker.heroInstance.sprite.move(oldHeroPos, remoteAttacker.heroInstance.pos);
                        }
                    } else {
                        manager.requestResync(message.sequence);
                    }
                }
                String attackerStatus = stringValue(action.get("attackerState"), "ALIVE");
                if ("DEAD".equals(attackerStatus) || "SPECTATOR".equals(attackerStatus)
                        || "RESPAWNING".equals(attackerStatus)) {
                    applyPlayerDeath(eventAttackerId);
                }
            }

            if ("PLAYER_REVIVED".equals(eventType)) {
                applyPlayerRevived(
                        stringValue(action.get("playerId"), null),
                        intValue(action.get("hp"), -1),
                        stringValue(action.get("heroStateJson"), null));
            } else if ("PLAYER_MOVED".equals(eventType)) {
                String playerId = stringValue(action.get("playerId"), null);
                int pos = intValue(action.get("pos"), -1);
                if (playerId != null && playerId.equals(MultiplayerManager.getInstance().getLocalPlayerId())
                        && pos >= 0 && Dungeon.hero != null && Dungeon.level != null && pos < Dungeon.level.length()) {
                    int oldPos = Dungeon.hero.pos;
                    Dungeon.hero.pos = pos;
                    if (Dungeon.hero.sprite != null && oldPos != pos) Dungeon.hero.sprite.move(oldPos, pos);
                }
            } else if ("PLAYER_ATTACKED".equals(eventType) || "PLAYER_DAMAGED".equals(eventType)) {
                String targetType = stringValue(action.get("targetType"), "MOB");
                String targetId = stringValue(action.get("targetId"), null);
                int hp = intValue(action.get("targetHp"), -1);
                if ("PLAYER".equals(targetType) && targetId != null && hp >= 0) {
                    applyPlayerHp(targetId, hp);
                    String state = stringValue(action.get("targetState"), "ALIVE");
                    if ("DEAD".equals(state) || "SPECTATOR".equals(state)
                            || "RESPAWNING".equals(state)) applyPlayerDeath(targetId);

                    // The accepted outcome carries the full native defender bundle. Apply it to
                    // remote replicas so class, equipment, talents, buffs, cooldown and Ankh state
                    // do not remain at the optimistic pre-combat state.
                    String nativeHeroState = stringValue(action.get("targetHeroStateJson"), "");
                    if (!targetId.equals(MultiplayerManager.getInstance().getLocalPlayerId())) {
                        RemotePlayer remote = MultiplayerManager.getInstance().getRemotePlayer(targetId);
                        if (remote == null) {
                            remote = new RemotePlayer(targetId, "Player", "WARRIOR");
                            RemotePlayerActionReceiver.setupRemoteHeroInstance(remote);
                            MultiplayerManager.getInstance().addRemotePlayer(remote);
                        }
                        remote.hp = hp;
                        remote.ht = Math.max(1, intValue(action.get("targetHt"), remote.ht));
                        remote.pos = intValue(action.get("targetPosAfter"), remote.pos);
                        if (remote.heroInstance != null && !nativeHeroState.isEmpty() && !"null".equals(nativeHeroState)) {
                            int oldPos = remote.heroInstance.pos;
                            WorldSnapshot.restoreRemoteHeroState(remote.heroInstance, nativeHeroState);
                            remote.hp = remote.heroInstance.HP;
                            remote.ht = remote.heroInstance.HT;
                            remote.pos = remote.heroInstance.pos;
                            if (remote.heroInstance.sprite != null && oldPos != remote.heroInstance.pos) {
                                remote.heroInstance.sprite.move(oldPos, remote.heroInstance.pos);
                            }
                        } else if (!nativeHeroState.isEmpty() && !"null".equals(nativeHeroState)) {
                            MultiplayerManager.getInstance().requestResync(message.sequence);
                        }
                    }

                    // Thorns, retaliation and defensive procs may also mutate the source mob.
                    // The server's full native snapshot is the reconciliation source.
                    if ("MOB".equals(stringValue(action.get("sourceType"), ""))
                            && action.get("sourceEntityId") != null) {
                        int sourceHpBefore = intValue(action.get("sourceMobHpBefore"), -1);
                        int sourceHpAfter = intValue(action.get("sourceMobHpAfter"), -1);
                        int sourceShieldBefore = intValue(action.get("sourceMobShieldBefore"), -1);
                        int sourceShieldAfter = intValue(action.get("sourceMobShieldAfter"), -1);
                        int sourcePosBefore = intValue(action.get("sourceMobPosBefore"), -1);
                        int sourcePosAfter = intValue(action.get("sourceMobPosAfter"), -1);
                        String sourceBuffsBefore = stringValue(action.get("sourceMobBuffsBefore"), "");
                        String sourceBuffsAfter = stringValue(action.get("sourceMobBuffs"), "");
                        if (boolValue(action.get("sourceMobResyncRequired"), false)
                                || sourceHpBefore != sourceHpAfter || sourceShieldBefore != sourceShieldAfter
                                || sourcePosBefore != sourcePosAfter || !sourceBuffsBefore.equals(sourceBuffsAfter)) {
                            MultiplayerManager.getInstance().requestResync(message.sequence);
                        }
                    }
                } else if ("MOB".equals(targetType) && targetId != null && hp >= 0 && Dungeon.level != null) {
                    Integer localActorId = MultiplayerManager.getInstance().getLocalActorIdForServerEntity(targetId);
                    if (localActorId != null) {
                        for (Mob mob : Dungeon.level.mobs.toArray(new Mob[0])) {
                            if (mob.id() == localActorId) {
                                mob.HP = hp;
                                int targetHt = intValue(action.get("targetHt"), mob.HT);
                                mob.HT = Math.max(1, targetHt);
                                String buffs = stringValue(action.get("targetBuffs"), "");
                                if (!buffs.isEmpty()) WorldSnapshot.restoreNativeCombatBuffs(mob, buffs);
                                if (hp <= 0) {
                                    // The authoritative attack already ran native death/loot logic on
                                    // its owner. Remove the remote copy without firing rewards or drops.
                                    WorldSnapshot.removeMobReplicaWithoutRewards(mob);
                                }
                                break;
                            }
                        }
                    }
                    // A scalar event cannot restore native Mob state-machine data, cooldowns,
                    // all secondary procs and heaps exactly. Always reconcile from the accepted
                    // authoritative level snapshot after mob combat/damage.
                    MultiplayerManager.getInstance().requestResync(message.sequence);
                }
                if ("PLAYER".equals(targetType)
                        && ("HEAP".equals(stringValue(action.get("projectileOutcome"), ""))
                            || boolValue(action.get("secondaryMobResyncRequired"), false))) {
                    MultiplayerManager.getInstance().requestResync(message.sequence);
                }
            } else if ("CHAR_DAMAGED".equals(eventType)) {
                // Periodic, trap, blob, item and spell effects carry native deltas; restore the
                // complete authoritative level rather than replaying a partial damage event.
                MultiplayerManager.getInstance().requestResync(message.sequence);
            } else if ("ITEM_PICKED_UP".equals(eventType)) {
                // The local SPD engine already removed the picked item from this player's heap.
            } else if ("CHEST_OPENED".equals(eventType)) {
                // The local SPD engine has already opened the chest.
            }
        } catch (RuntimeException ignored) {
            // A malformed or partially un-restorable combat event must never be silently
            // treated as applied; recover from the last authoritative world snapshot.
            MultiplayerManager.getInstance().requestResync(message.sequence);
        }
    }

    private static float floatValue(JsonValue value, float fallback) {
        if (value == null || !value.isNumber()) return fallback;
        return value.asFloat();
    }

    private static int intFlag(JsonValue value) {
        if (value == null) return 0;
        if (value.isBoolean()) return value.asBoolean() ? 1 : 0;
        return value.isNumber() ? value.asInt() : 0;
    }

    private static void readObjectArray(JsonValue array, java.util.List<java.util.Map<String, Object>> target) {
        if (array == null || !array.isArray()) return;
        for (JsonValue value = array.child; value != null; value = value.next) {
            if (!value.isObject()) continue;
            java.util.Map<String, Object> row = new java.util.HashMap<>();
            for (JsonValue field = value.child; field != null; field = field.next) {
                if (field.isNumber()) row.put(field.name, field.asDouble());
                else if (field.isBoolean()) row.put(field.name, field.asBoolean());
                else if (field.isString()) row.put(field.name, field.asString());
                else if (field.isNull()) row.put(field.name, null);
                else if (field.isArray()) {
                    java.util.List<java.util.Map<String, Object>> nested = new java.util.ArrayList<>();
                    readObjectArray(field, nested);
                    row.put(field.name, nested);
                }
            }
            target.add(row);
        }
    }

    private static void readIntegerArray(JsonValue array, java.util.List<Integer> target) {
        if (array == null || !array.isArray()) return;
        for (JsonValue value = array.child; value != null; value = value.next) {
            if (value.isNumber()) target.add(value.asInt());
            else target.add(-1);
        }
    }

    private static boolean hasArray(JsonValue object, String name) {
        JsonValue value = object == null ? null : object.get(name);
        return value != null && value.isArray();
    }

    private static void handleSnapshotMessage(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        lastSnapshotRouteDiagnostic = "handler-entered sequence=" + message.sequence
                + " active=" + manager.isMultiplayerActive();
        if (message.payloadJson == null) {
            lastSnapshotRouteDiagnostic = "missing-payload sequence=" + message.sequence;
            manager.requestResync(message.sequence);
            return;
        }
        try {
            JsonValue root = new JsonReader().parse(message.payloadJson);
            if (root == null || !root.isObject()) {
                manager.requestResync(message.sequence);
                return;
            }
            JsonValue modeValue = root.get("gameMode");
            final String snapshotMode = modeValue != null && modeValue.isString()
                    ? modeValue.asString() : null;
            if (!manager.canApplyAuthoritativeGameMode(snapshotMode)) {
                manager.requestResync(message.sequence);
                return;
            }
            JsonValue persistedMatchResult = root.get("matchResult");
            final String matchResultJson = persistedMatchResult == null || persistedMatchResult.isNull()
                    ? null : persistedMatchResult.toJson(JsonWriter.OutputType.json);
            if (matchResultJson != null && (!persistedMatchResult.isObject()
                    || !manager.isValidMatchEndResult(matchResultJson, snapshotMode))) {
                manager.requestResync(message.sequence);
                return;
            }

            WorldSnapshot snapshot = new WorldSnapshot();
            snapshot.sequence = longValue(root.get("sequence"), message.sequence);
            snapshot.depth = intValue(root.get("depth"), 1);
            snapshot.dungeonSeed = longValue(root.get("seed"), 0L);
            snapshot.gameMode = snapshotMode;

            JsonValue level = root.get("level");
            if (level != null && level.isObject()) {
                // Treat this as a full snapshot only when all authoritative collections are
                // explicitly present. Missing arrays must never be interpreted as empty worlds.
                snapshot.completeWorldSnapshot = intValue(level.get("schemaVersion"), -1) == 1
                        && hasArray(level, "tiles")
                        && hasArray(level, "transitions") && hasArray(level, "heaps")
                        && hasArray(level, "traps") && hasArray(level, "blobs")
                        && hasArray(level, "plants") && hasArray(level, "mobs")
                        && hasArray(level, "visitedPositions") && hasArray(level, "mappedPositions")
                        && level.get("nativeLevelMetadataBundle") != null
                        && level.get("nativeLevelMetadataBundle").isString()
                        && !level.get("nativeLevelMetadataBundle").asString().isEmpty();
                snapshot.levelWidth = intValue(level.get("width"), 0);
                snapshot.levelHeight = intValue(level.get("height"), 0);
                snapshot.branch = intValue(level.get("branch"), -1);
                snapshot.entrancePos = intValue(level.get("entrancePos"), -1);
                snapshot.exitPos = intValue(level.get("exitPos"), -1);
                snapshot.levelLocked = level.get("locked") != null && level.get("locked").asBoolean();
                snapshot.levelFeeling = stringValue(level.get("feeling"), "");
                snapshot.nativeLevelMetadataBundle = stringValue(level.get("nativeLevelMetadataBundle"), "");
                snapshot.nativeWorldTurnCounter = Math.max(0L, longValue(level.get("nativeWorldTurnCounter"), 0L));
                readIntegerArray(level.get("visitedPositions"), snapshot.visitedPositions);
                readIntegerArray(level.get("mappedPositions"), snapshot.mappedPositions);
                JsonValue tiles = level.get("tiles");
                if (tiles != null && tiles.isArray()) {
                    for (JsonValue tile = tiles.child; tile != null; tile = tile.next) {
                        java.util.Map<String, Object> row = new java.util.HashMap<>();
                        row.put("pos", intValue(tile.get("pos"), -1));
                        row.put("terrain", intValue(tile.get("terrain"), -1));
                        row.put("passable", intFlag(tile.get("passable")));
                        row.put("solid", intFlag(tile.get("solid")));
                        row.put("pit", intFlag(tile.get("pit")));
                        row.put("losBlocking", intFlag(tile.get("los_blocking") == null ? tile.get("losBlocking") : tile.get("los_blocking")));
                        row.put("flammable", intFlag(tile.get("flammable")));
                        row.put("secret", intFlag(tile.get("secret")));
                        row.put("avoid", intFlag(tile.get("avoid")));
                        row.put("water", intFlag(tile.get("water")));
                        row.put("discoverable", intFlag(tile.get("discoverable")));
                        row.put("openSpace", intFlag(tile.get("openSpace")));
                        snapshot.tiles.add(row);
                    }
                }
                readObjectArray(level.get("transitions"), snapshot.transitions);
                readObjectArray(level.get("heaps"), snapshot.heaps);
                readObjectArray(level.get("traps"), snapshot.traps);
                readObjectArray(level.get("blobs"), snapshot.blobs);
                readObjectArray(level.get("plants"), snapshot.plants);
                JsonValue levelMobs = level.get("mobs");
                if (levelMobs != null && levelMobs.isArray()) {
                    snapshot.mobs.clear();
                    for (JsonValue mob = levelMobs.child; mob != null; mob = mob.next) {
                        java.util.Map<String, Object> row = new java.util.HashMap<>();
                        row.put("mobId", intValue(mob.get("mob_id"), intValue(mob.get("mobId"), -1)));
                        row.put("entityId", stringValue(mob.get("entityId"), ""));
                        row.put("name", stringValue(mob.get("name"), "Mob"));
                        row.put("pos", intValue(mob.get("pos"), -1));
                        row.put("hp", intValue(mob.get("hp"), 1));
                        row.put("ht", intValue(mob.get("ht"), 1));
                        row.put("state", stringValue(mob.get("state"), ""));
                        row.put("defenseSkill", intValue(mob.get("defenseSkill"), 0));
                        row.put("baseSpeed", floatValue(mob.get("baseSpeed"), 1f));
                        row.put("effectiveSpeed", floatValue(mob.get("effectiveSpeed"), floatValue(mob.get("baseSpeed"), 1f)));
                        row.put("cooldown", floatValue(mob.get("cooldown"), 0f));
                        row.put("targetCell", intValue(mob.get("targetCell"), -1));
                        row.put("targetType", stringValue(mob.get("targetType"), "NONE"));
                        row.put("targetEntityId", stringValue(mob.get("targetEntityId"), ""));
                        row.put("enemySeen", intFlag(mob.get("enemySeen")));
                        row.put("alerted", intFlag(mob.get("alerted")));
                        row.put("serializedBundle", stringValue(mob.get("serializedBundle"), ""));
                        java.util.List<java.util.Map<String, Object>> mobBuffs = new java.util.ArrayList<>();
                        readObjectArray(mob.get("buffs"), mobBuffs);
                        row.put("buffs", mobBuffs);
                        snapshot.mobs.add(row);
                    }
                }
            }

            JsonValue players = root.get("players");
            if (players != null && players.isArray()) {
                for (JsonValue player = players.child; player != null; player = player.next) {
                    String id = stringValue(player.get("player_id"), stringValue(player.get("playerId"), null));
                    if (id == null || id.length() == 0) continue;
                    snapshot.playerPositions.put(id, intValue(player.get("pos"), -1));
                    snapshot.playerHp.put(id, intValue(player.get("hp"), 20));
                    snapshot.playerHt.put(id, intValue(player.get("ht"), 20));
                    snapshot.playerClasses.put(id, stringValue(player.get("class_name"), "WARRIOR"));
                    String heroState = stringValue(player.get("hero_state_json"), "");
                    if (!heroState.isEmpty()) snapshot.playerStateJson.put(id, heroState);
                }
            } else {
                // SESSION-style snapshots from protocol 1.0 may contain one player at the root.
                String id = message.senderId;
                int pos = intValue(root.get("pos"), -1);
                if (id != null && pos >= 0) {
                    snapshot.playerPositions.put(id, pos);
                    snapshot.playerHp.put(id, intValue(root.get("hp"), 20));
                    snapshot.playerHt.put(id, intValue(root.get("ht"), 20));
                }
            }

            JsonValue mobs = root.get("mobs");
            if (mobs != null && mobs.isArray()) {
                for (JsonValue mob = mobs.child; mob != null; mob = mob.next) {
                    int id = intValue(mob.get("mob_id"), intValue(mob.get("mobId"), -1));
                    java.util.Map<String, Object> matched = null;
                    for (java.util.Map<String, Object> candidate : snapshot.mobs) {
                        if (((Number) candidate.get("mobId")).intValue() == id) {
                            matched = candidate;
                            break;
                        }
                    }
                    // SQL rows carry live HP/position but not the native serialized bundle.
                    // Merge them into the exported native entity; never append bundle-less
                    // duplicates that make a complete snapshot ambiguous or unrestorable.
                    if (matched == null) {
                        snapshot.completeWorldSnapshot = false;
                        continue;
                    }
                    matched.put("name", stringValue(mob.get("name"), String.valueOf(matched.get("name"))));
                    matched.put("pos", intValue(mob.get("pos"), ((Number) matched.get("pos")).intValue()));
                    matched.put("hp", intValue(mob.get("hp"), ((Number) matched.get("hp")).intValue()));
                    matched.put("ht", intValue(mob.get("ht"), ((Number) matched.get("ht")).intValue()));
                }
            }

            // The one-use Deathmatch respawn ticket is private to this snapshot recipient.
            // It is not copied into the general snapshot model or forwarded to other players.
            final String ownRespawnId = stringValue(root.get("ownRespawnId"), null);
            // All live-world mutations must run on the game/render thread. Parsing and
            // structural preflight above are safe on the transport thread.
            lastSnapshotRouteDiagnostic = "parsed sequence=" + snapshot.sequence
                    + " generation=" + manager.getSessionGeneration();
            runOnCurrentSessionRenderThread(manager, () -> {
                lastSnapshotRouteDiagnostic = "render-entered sequence=" + snapshot.sequence
                        + " currentGeneration=" + manager.getSessionGeneration();
                try {
                    if (WorldSnapshot.restoreWorld(snapshot)) {
                        lastSnapshotRouteDiagnostic = "world-restored sequence=" + snapshot.sequence;
                        if (!manager.applyAuthoritativeGameMode(snapshotMode)) {
                            WorldSnapshot.rollbackToLastApplied();
                            manager.requestResync(snapshot.sequence);
                            return;
                        }
                        if (matchResultJson != null && !manager.applyMatchEndResult(matchResultJson, snapshotMode)) {
                            WorldSnapshot.rollbackToLastApplied();
                            manager.requestResync(snapshot.sequence);
                            return;
                        }
                        applySnapshotPlayerReadiness(root.get("players"));
                        manager.markSnapshotApplied(snapshot.sequence);
                        lastSnapshotRouteDiagnostic = "snapshot-marked sequence=" + snapshot.sequence;
                        manager.markWorldSynchronized();
                        manager.synchronizeNativeWorldTurnCounter(snapshot.nativeWorldTurnCounter);
                        if (manager.isFloorTransitionPending()) {
                            manager.markFloorTransitionComplete();
                            if (Dungeon.hero != null) Dungeon.hero.next();
                        }
                        if (ownRespawnId != null && !ownRespawnId.isEmpty()) {
                            manager.tryDeathmatchRespawn(ownRespawnId);
                        }
                        if (manager.isLevelPublisher()) {
                            manager.publishPublisherRebase(false);
                        }
                        // Release the held Hero Move only after every restore/readiness/clock
                        // update in this authoritative Snapshot has completed on Render.
                        manager.onLocalLanNativeMoveSnapshotApplied(snapshot.sequence);
                    } else {
                        lastSnapshotRouteDiagnostic = "world-restore-rejected sequence=" + snapshot.sequence
                                + " detail=" + WorldSnapshot.lastRestoreDiagnostic();
                        WorldSnapshot.rollbackToLastApplied();
                        manager.requestResync(snapshot.sequence);
                    }
                } catch (RuntimeException restoreError) {
                    lastSnapshotRouteDiagnostic = "world-restore-exception sequence=" + snapshot.sequence
                            + " type=" + restoreError.getClass().getSimpleName()
                            + " message=" + String.valueOf(restoreError.getMessage());
                    WorldSnapshot.rollbackToLastApplied();
                    manager.requestResync(snapshot.sequence);
                }
            });
        } catch (RuntimeException parseError) {
            lastSnapshotRouteDiagnostic = "snapshot-parse-exception sequence=" + message.sequence
                    + " type=" + parseError.getClass().getSimpleName()
                    + " message=" + String.valueOf(parseError.getMessage());
            // A malformed envelope is never acknowledged; request a clean authoritative snapshot.
            manager.requestResync(message.sequence);
        }
    }

    private static void applySnapshotPlayerReadiness(JsonValue players) {
        if (players == null || !players.isArray()) return;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        for (JsonValue player = players.child; player != null; player = player.next) {
            String playerId = stringValue(player.get("player_id"), stringValue(player.get("playerId"), null));
            JsonValue ready = player.get("ready");
            if (playerId == null || playerId.isEmpty() || ready == null) continue;
            RemotePlayer remote = manager.getRemotePlayer(playerId);
            if (remote == null) continue;
            if (ready.isBoolean()) remote.isReady = ready.asBoolean();
            else if (ready.isNumber() && (ready.asDouble() == 0d || ready.asDouble() == 1d)) {
                remote.isReady = ready.asInt() == 1;
            }
        }
    }
    private static void handleEventBatchMessage(NetworkMessage message) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (message == null || manager.hasPendingResync()) return;
        if (message.payloadJson == null || message.sequence < 1L) {
            manager.requestResync(message == null ? manager.getLastSequence() : message.sequence);
            return;
        }
        try {
            JsonValue parsedEvents = new JsonReader().parse(message.payloadJson);
            if (parsedEvents == null || !parsedEvents.isArray() || parsedEvents.size > 128) {
                manager.requestResync(message.sequence);
                return;
            }

            java.util.TreeMap<Long, JsonValue> ordered = new java.util.TreeMap<>();
            for (JsonValue event = parsedEvents.child; event != null; event = event.next) {
                if (!event.isObject()) throw new IllegalArgumentException("EVENT_BATCH row must be an object");
                JsonValue sequenceValue = event.get("sequence");
                if (sequenceValue == null || !sequenceValue.isNumber()) {
                    throw new IllegalArgumentException("EVENT_BATCH sequence missing");
                }
                double rawSequence = sequenceValue.asDouble();
                if (!Double.isFinite(rawSequence) || rawSequence < 1d
                        || rawSequence > 9007199254740991d || rawSequence != Math.floor(rawSequence)) {
                    throw new IllegalArgumentException("EVENT_BATCH sequence is not a safe positive integer");
                }
                long sequence = (long) rawSequence;
                JsonValue previous = ordered.putIfAbsent(sequence, event);
                if (previous != null && !previous.toString().equals(event.toString())) {
                    throw new IllegalArgumentException("Conflicting duplicate EVENT_BATCH sequence");
                }
            }

            long current = manager.getLastSequence();
            long expected = current + 1L;
            for (Long sequence : ordered.keySet()) {
                if (sequence <= current) continue; // Identical delayed/duplicate rows are harmless.
                if (sequence.longValue() != expected) {
                    manager.requestResync(message.sequence);
                    return;
                }
                expected++;
            }
            long highestNewSequence = expected - 1L;
            if (message.sequence > current && highestNewSequence != message.sequence) {
                manager.requestResync(message.sequence);
                return;
            }
            if (highestNewSequence > current && ordered.lastKey() != message.sequence) {
                manager.requestResync(message.sequence);
                return;
            }

            for (java.util.Map.Entry<Long, JsonValue> entry : ordered.entrySet()) {
                long sequence = entry.getKey();
                if (sequence <= manager.getLastSequence()) continue;
                JsonValue event = entry.getValue();
                String type = stringValue(event.get("eventType"), stringValue(event.get("event_type"), ""));
                if ("EVENT_SKIPPED".equals(type)) {
                    // Server-side visibility filtering sends no action/body, only a sequence receipt.
                    if (!manager.commitAppliedSequence(sequence)) {
                        manager.requestResync(message.sequence);
                        return;
                    }
                    continue;
                }
                if (!isSupportedSequencedEvent(type)) {
                    manager.requestResync(sequence);
                    return;
                }
                JsonValue action = event.get("action");
                if (action == null) {
                    JsonValue storedPayload = event.get("payload");
                    if (storedPayload != null && storedPayload.isString()) {
                        action = new JsonReader().parse(storedPayload.asString());
                    } else if (storedPayload != null && storedPayload.isObject()) {
                        action = storedPayload;
                    }
                }
                if (!isValidSequencedEventAction(type, action)) {
                    manager.requestResync(sequence);
                    return;
                }
                if ("MATCH_END".equals(type)) {
                    if (!manager.commitAppliedSequence(sequence)) {
                        manager.requestResync(sequence);
                        return;
                    }
                    String resultJson = action.toJson(JsonWriter.OutputType.json);
                    String resultMode = stringValue(action.get("gameMode"), null);
                    if (!manager.applyMatchEndResult(resultJson, resultMode)) {
                        manager.rollbackAppliedSequence(sequence, sequence - 1L);
                        manager.requestResync(sequence);
                        return;
                    }
                    continue;
                }
                WorldSnapshot rollback = WorldSnapshot.captureLocalRollbackBaseline();
                if (rollback == null) {
                    manager.requestResync(sequence);
                    return;
                }

                NetworkMessage singleEvent = new NetworkMessage();
                singleEvent.messageType = MessageType.EVENT_BATCH;
                singleEvent.sequence = sequence;
                singleEvent.senderId = message.senderId;
                singleEvent.payloadJson = "[" + event.toString() + "]";
                applySingleEventBatchMessage(singleEvent);

                if (manager.hasPendingResync()) {
                    WorldSnapshot.rollbackToLocalBaseline(rollback);
                    manager.requestResync(sequence);
                    return;
                }
                if (!WorldSnapshot.markCurrentWorldApplied(sequence)) {
                    WorldSnapshot.rollbackToLocalBaseline(rollback);
                    manager.requestResync(sequence);
                    return;
                }
                if (!manager.commitAppliedSequence(sequence)) {
                    WorldSnapshot.rollbackToLocalBaseline(rollback);
                    manager.requestResync(sequence);
                    return;
                }
            }
        } catch (RuntimeException invalidBatch) {
            manager.requestResync(message.sequence);
        }
    }

    private static void applySingleEventBatchMessage(NetworkMessage message) {
        if (message.payloadJson == null) return;
        try {
            JsonValue events = new JsonReader().parse(message.payloadJson);
            if (events == null || !events.isArray() || events.size != 1) {
                MultiplayerManager.getInstance().requestResync(message.sequence);
                return;
            }

            JsonValue event = events.child;
            long seq = longValue(event.get("sequence"), message.sequence);
            MultiplayerManager manager = MultiplayerManager.getInstance();
            if (seq <= manager.getLastSequence()) return;
            String type = stringValue(event.get("eventType"), stringValue(event.get("event_type"), ""));
            JsonValue action = event.get("action");
            if (action == null) {
                JsonValue storedPayload = event.get("payload");
                if (storedPayload != null && storedPayload.isString()) {
                    action = new JsonReader().parse(storedPayload.asString());
                } else if (storedPayload != null && storedPayload.isObject()) {
                    action = storedPayload;
                }
            }
            if (action == null || !action.isObject() || !isSupportedSequencedEvent(type)) {
                manager.requestResync(seq);
                return;
            }

            // The legacy body below performs typed native reconciliation. The enclosing
            // transaction owns the sequence/event metadata and passes the validated row through.
            applySingleSequencedEventBody(message, event, type, action, seq);
        } catch (RuntimeException invalidEvent) {
            MultiplayerManager.getInstance().requestResync(message.sequence);
        }
    }

    private static void applySingleSequencedEventBody(
            NetworkMessage message, JsonValue event, String type, JsonValue action, long seq) {
        if ("PLAYER_ATTACKED".equals(type)) {
            String attackerId = stringValue(action.get("attackerId"), null);
            String attackerState = stringValue(action.get("attackerStateJson"), null);
            if (attackerId != null && attackerState != null && !attackerState.isEmpty()) {
                if (attackerId.equals(MultiplayerManager.getInstance().getLocalPlayerId())) {
                    if (Dungeon.hero != null) WorldSnapshot.restoreRemoteHeroState(Dungeon.hero, attackerState);
                } else {
                    applyRemoteHeroState(attackerId, attackerState);
                }
            }
        }

        if ("MOB_MOVED".equals(type) || "MOB_ATTACKED".equals(type) || "CHAR_DAMAGED".equals(type)) {
            applyMobEvent(type, action);
            if ("CHAR_DAMAGED".equals(type)
                    && "MOB".equals(stringValue(action.get("targetType"), ""))
                    && action.get("targetMobBundleAfter") != null
                    && action.get("targetMobBundleAfter").isString()
                    && !action.get("targetMobBundleAfter").asString().isEmpty()) {
                // Periodic effects may change native AI/alert/cooldown state in addition
                // to the scalar combat fields; restore the publisher's complete snapshot.
                MultiplayerManager.getInstance().requestResync(seq);
            }
        } else if ("PLAYER_MOVED".equals(type)) {
            String playerId = stringValue(action.get("playerId"), message.senderId);
            int pos = intValue(action.get("pos"), -1);
            if (playerId != null && pos >= 0 && Dungeon.level != null && pos < Dungeon.level.length()) {
                applyPlayerPosition(playerId, pos);
            } else {
                MultiplayerManager.getInstance().requestResync(seq);
            }
        } else if ("PLAYER_ATTACKED".equals(type) || "PLAYER_DAMAGED".equals(type)) {
            String targetType = stringValue(action.get("targetType"), "MOB");
            String targetId = stringValue(action.get("targetId"), null);
            int hp = intValue(action.get("targetHp"), -1);
            if ("PLAYER".equals(targetType) && targetId != null && hp >= 0) {
                String targetHeroState = stringValue(action.get("targetHeroStateJson"), null);
                if (targetHeroState != null && !targetHeroState.isEmpty()) {
                    if (targetId.equals(MultiplayerManager.getInstance().getLocalPlayerId())) {
                        int oldPos = Dungeon.hero == null ? -1 : Dungeon.hero.pos;
                        WorldSnapshot.restoreRemoteHeroState(Dungeon.hero, targetHeroState);
                        if (Dungeon.hero != null && Dungeon.hero.sprite != null && oldPos >= 0 && oldPos != Dungeon.hero.pos) {
                            Dungeon.hero.sprite.move(oldPos, Dungeon.hero.pos);
                        }
                    } else {
                        applyRemoteHeroState(targetId, targetHeroState);
                    }
                } else {
                    applyPlayerHp(targetId, hp);
                    int targetPosAfter = intValue(action.get("targetPosAfter"), -1);
                    if (targetPosAfter >= 0) applyPlayerPosition(targetId, targetPosAfter);
                    String targetBuffs = stringValue(action.get("targetBuffs"), null);
                    if (targetBuffs != null) applyPlayerCombatBuffs(targetId, targetBuffs);
                }
                String state = stringValue(action.get("targetState"), "ALIVE");
                if ("SPECTATOR".equals(state) || "DEAD".equals(state) || "RESPAWNING".equals(state)) {
                    applyPlayerDeath(targetId);
                }
            } else if ("MOB".equals(targetType) && targetId != null && hp >= 0) {
                applyMobEvent(type, action);
            }
            JsonValue secondary = action.get("secondaryMobDeltas");
            if (secondary != null && secondary.isString()) {
                try { secondary = new JsonReader().parse(secondary.asString()); }
                catch (RuntimeException malformedDelta) { secondary = null; }
            }
            JsonValue secondaryDeltas = secondary == null ? null : secondary.get("deltas");
            JsonValue nativeMobBundle = action.get("targetMobBundleAfter");
            JsonValue secondaryResync = action.get("secondaryMobResyncRequired");
            boolean secondaryResyncRequired = secondaryResync != null && secondaryResync.asBoolean();
            boolean hasSecondaryMobChanges = secondaryDeltas != null
                    && secondaryDeltas.isArray() && secondaryDeltas.size > 0;
            if (secondaryResyncRequired || hasSecondaryMobChanges
                    || ("PLAYER_ATTACKED".equals(type) && "MOB".equals(targetType)
                        && nativeMobBundle != null && nativeMobBundle.isString()
                        && !nativeMobBundle.asString().isEmpty())) {
                // Apply direct mob changes only from the shared-level owner. Secondary
                // effects from another player's PvP simulation are not shared authority;
                // refresh the exact server-committed state instead of partially replaying.
                MultiplayerManager.getInstance().requestResync(seq);
            }
            if ("PLAYER_DAMAGED".equals(type)
                    && "MOB".equals(stringValue(action.get("sourceType"), ""))
                    && intValue(action.get("sourceMobHpAfter"), -1) >= 0) {
                JsonValue sourceBundle = action.get("sourceMobBundleAfter");
                JsonValue sourceResync = action.get("sourceMobResyncRequired");
                boolean sourceResyncRequired = sourceResync != null && sourceResync.asBoolean();
                boolean fullMobBundlePresent = sourceBundle != null && sourceBundle.isString()
                        && !sourceBundle.asString().isEmpty();
                if (sourceResyncRequired || fullMobBundlePresent) {
                    // Do not optimistically apply scalar HP/position/buff values when the
                    // server discarded those reactive changes or a full native Mob bundle
                    // proves scalar reconciliation incomplete. Wait for the publisher snapshot.
                    MultiplayerManager.getInstance().requestResync(seq);
                } else {
                    applyMobEvent(type, action);
                }
            }
        } else if ("CHAR_DIED".equals(type)) {
            String playerId = stringValue(action.get("playerId"), stringValue(action.get("targetPlayerId"), null));
            if (playerId != null) applyPlayerDeath(playerId);
        } else if ("PLAYER_REVIVED".equals(type)) {
            applyPlayerRevived(
                    stringValue(action.get("playerId"), null),
                    intValue(action.get("hp"), -1),
                    stringValue(action.get("heroStateJson"), null));
        } else if ("PLAYER_LEFT".equals(type)) {
            String playerId = stringValue(action.get("playerId"), null);
            if (playerId == null || playerId.isEmpty()) {
                MultiplayerManager.getInstance().requestResync(seq);
            } else {
                NetworkMessage leftMessage = new NetworkMessage();
                leftMessage.messageType = MessageType.PLAYER_LEFT;
                leftMessage.senderId = "SERVER";
                leftMessage.payloadJson = action.toString();
                handlePlayerLeftMessage(leftMessage);
            }
        } else if ("HERO_BUFF_TICKED".equals(type)) {
            // Timed effects can update HP, shielding, and native Buff bundles together.
            // Reconcile the full accepted Hero state instead of applying scalar deltas.
            MultiplayerManager.getInstance().requestResync(seq);
        } else if ("NATIVE_WORLD_MUTATION".equals(type)) {
            // Inventory, quickslots, and native heap stacks must converge from one committed snapshot.
            MultiplayerManager.getInstance().requestResync(seq);
        } else if ("ITEM_PICKED_UP".equals(type)) {
            // Legacy event payloads do not identify one exact stack. The committed native
            // world snapshot is the single authority for item ownership and heap contents.
            MultiplayerManager.getInstance().requestResync(seq);
        } else if ("CHEST_OPENED".equals(type)) {
            int itemPos = intValue(action.get("itemPos"), -1);
            if (itemPos >= 0 && Dungeon.level != null) GameScene.updateMap(itemPos);
        } else if ("LEVEL_TRANSITION".equals(type)) {
            MultiplayerManager transitionManager = MultiplayerManager.getInstance();
            transitionManager.markFloorTransitionPending();
            String initiatorId = stringValue(action.get("playerId"), "");
            int sourceDepth = intValue(action.get("fromDepth"), -1);
            int destinationDepth = intValue(action.get("depth"), -1);
            int stairsPos = intValue(action.get("transitionPos"), -1);
            String transitionType = stringValue(action.get("transitionType"), "");
            String targetType = stringValue(action.get("targetType"), "");
            int targetBranch = intValue(action.get("targetBranch"), -1);
            if (initiatorId.equals(transitionManager.getLocalPlayerId())
                    || (Dungeon.branch == 0 && Dungeon.depth == destinationDepth)) {
            } else if (Dungeon.hero == null || Dungeon.level == null || Dungeon.branch != 0
                    || Dungeon.depth != sourceDepth || Dungeon.level.locked || targetBranch != 0
                    || (destinationDepth != sourceDepth + 1 && destinationDepth != sourceDepth - 1)) {
                transitionManager.requestResync(seq);
            } else {
                if ("FALL".equals(transitionType)) {
                    int pitPos = intValue(action.get("pitPos"), -1);
                    boolean validNativePitFall = stairsPos >= 0 && stairsPos < Dungeon.level.length()
                            && pitPos >= 0 && pitPos < Dungeon.level.length()
                            && Dungeon.level.passable[stairsPos] && !Dungeon.level.pit[stairsPos]
                            && Dungeon.level.adjacent(stairsPos, pitPos)
                            && Dungeon.level.pit[pitPos] && !Dungeon.level.solid[pitPos]
                            && destinationDepth == sourceDepth + 1
                            && "FALL".equals(targetType);
                    if (validNativePitFall) {
                        int oldPos = Dungeon.hero.pos;
                        Dungeon.hero.pos = stairsPos;
                        if (Dungeon.hero.sprite != null && oldPos != stairsPos) {
                            Dungeon.hero.sprite.place(stairsPos);
                        }
                        com.shatteredpixel.shatteredpixeldungeon.levels.features.Chasm
                                .heroFallFromNetwork(pitPos);
                    } else {
                        transitionManager.requestResync(seq);
                    }
                } else {
                com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition transition =
                        Dungeon.level.getTransition(stairsPos);
                boolean matchesNativeSource = transition != null && transition.cell() == stairsPos
                        && transition.inside(stairsPos)
                        && transition.type.name().equals(transitionType)
                        && transition.destDepth == destinationDepth && transition.destBranch == 0
                        && transition.destType != null && transition.destType.name().equals(targetType)
                        && (transition.type == com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition.Type.REGULAR_EXIT
                            || transition.type == com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition.Type.REGULAR_ENTRANCE)
                        && (transition.destType == com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition.Type.REGULAR_EXIT
                            || transition.destType == com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition.Type.REGULAR_ENTRANCE);
                if (matchesNativeSource) {
                    // The remote peer follows the exact native transition selected by
                    // the initiator, then lets SPD perform its own save/load operation.
                    int oldPos = Dungeon.hero.pos;
                    Dungeon.hero.pos = stairsPos;
                    if (Dungeon.hero.sprite != null && oldPos != stairsPos) Dungeon.hero.sprite.place(stairsPos);
                    if (Dungeon.level.activateTransition(Dungeon.hero, transition)) {
                    } else {
                        Dungeon.hero.pos = oldPos;
                        if (Dungeon.hero.sprite != null) Dungeon.hero.sprite.place(oldPos);
                        transitionManager.requestResync(seq);
                    }
                } else {
                    transitionManager.requestResync(seq);
                }
                }
            }
        } else if ("LEVEL_TRANSITION_ABORTED".equals(type)) {
            MultiplayerManager transitionManager = MultiplayerManager.getInstance();
            int sourceDepth = intValue(action.get("fromDepth"), -1);
            int destinationDepth = intValue(action.get("depth"), -1);
            int stairsPos = intValue(action.get("transitionPos"), -1);
            int targetBranch = intValue(action.get("targetBranch"), -1);
            if (sourceDepth < 1 || destinationDepth < 1
                    || Math.abs(destinationDepth - sourceDepth) != 1
                    || targetBranch != 0 || stairsPos < 0) {
                transitionManager.requestResync(seq);
            } else {
                transitionManager.markFloorTransitionComplete();
                transitionManager.invalidateCurrentLevelPublication();
                if (Dungeon.branch == 0 && Dungeon.depth == destinationDepth && Dungeon.hero != null) {
                    // The source floor was saved by SPD's original InterlevelScene transition.
                    // Return through that same native loader so seed, inventory and quest state survive.
                    com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene.returnDepth = sourceDepth;
                    com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene.returnBranch = 0;
                    com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene.returnPos = stairsPos;
                    com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene.curTransition = null;
                    com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene.mode =
                            com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene.Mode.RETURN;
                    Game.switchScene(com.shatteredpixel.shatteredpixeldungeon.scenes.InterlevelScene.class);
                } else if (Dungeon.branch != 0 || Dungeon.depth != sourceDepth) {
                    transitionManager.requestResync(seq);
                }
            }
        } else if ("MATCH_END".equals(type)) {
            // Terminal result is applied by handleEventBatchMessage after sequence commit.
        }
    }

    private static void applyRemoteHeroState(String playerId, String encodedState) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        RemotePlayer remote = manager.getRemotePlayer(playerId);
        if (remote == null) {
            remote = new RemotePlayer(playerId, "Player", "WARRIOR");
            manager.addRemotePlayer(remote);
        }
        RemotePlayerActionReceiver.setupRemoteHeroInstance(remote);
        int oldPos = remote.pos;
        WorldSnapshot.restoreRemoteHeroState(remote.heroInstance, encodedState);
        if (remote.heroInstance.sprite != null && oldPos != remote.heroInstance.pos) {
            remote.heroInstance.sprite.move(oldPos, remote.heroInstance.pos);
        }
        remote.hp = remote.heroInstance.HP;
        remote.ht = remote.heroInstance.HT;
        remote.pos = remote.heroInstance.pos;
        remote.isAlive = remote.hp > 0;
        if (remote.isAlive && remote.heroInstance.sprite != null) remote.heroInstance.sprite.revive();
        remote.heroClass = remote.heroInstance.heroClass == null ? remote.heroClass : remote.heroInstance.heroClass.name();
    }

    private static void applyPlayerCombatBuffs(String playerId, String encodedBuffs) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId.equals(manager.getLocalPlayerId())) {
            WorldSnapshot.restoreNativeCombatBuffs(Dungeon.hero, encodedBuffs);
            return;
        }
        RemotePlayer remote = manager.getRemotePlayer(playerId);
        if (remote == null) {
            remote = new RemotePlayer(playerId, "Player", "WARRIOR");
            manager.addRemotePlayer(remote);
        }
        RemotePlayerActionReceiver.setupRemoteHeroInstance(remote);
        WorldSnapshot.restoreNativeCombatBuffs(remote.heroInstance, encodedBuffs);
        remote.hp = remote.heroInstance.HP;
        remote.ht = remote.heroInstance.HT;
        remote.pos = remote.heroInstance.pos;
        remote.isAlive = remote.hp > 0;
    }

    private static void applyPlayerPosition(String playerId, int pos) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId.equals(manager.getLocalPlayerId())) {
            if (Dungeon.hero != null && Dungeon.level != null && pos < Dungeon.level.length()) {
                int oldPos = Dungeon.hero.pos;
                Dungeon.hero.pos = pos;
                if (Dungeon.hero.sprite != null && oldPos != pos) Dungeon.hero.sprite.move(oldPos, pos);
            }
            return;
        }
        RemotePlayer remote = manager.getRemotePlayer(playerId);
        if (remote == null) {
            remote = new RemotePlayer(playerId, "Player", "WARRIOR");
            manager.addRemotePlayer(remote);
        }
        int oldPos = remote.pos;
        remote.pos = pos;
        if (remote.heroInstance != null) {
            remote.heroInstance.pos = pos;
            if (remote.heroInstance.sprite != null && oldPos != pos) remote.heroInstance.sprite.move(oldPos, pos);
        }
    }

    private static void applyPlayerHp(String playerId, int hp) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId.equals(manager.getLocalPlayerId())) {
            if (Dungeon.hero != null) Dungeon.hero.HP = Math.max(0, hp);
            return;
        }
        RemotePlayer remote = manager.getRemotePlayer(playerId);
        if (remote == null) {
            remote = new RemotePlayer(playerId, "Player", "WARRIOR");
            manager.addRemotePlayer(remote);
        }
        remote.hp = Math.max(0, hp);
        if (remote.heroInstance != null) remote.heroInstance.HP = remote.hp;
    }

    /** Applies one server-accepted revival identically for ACTION_ACCEPTED and EVENT_BATCH. */
    private static void applyPlayerRevived(String playerId, int hp, String heroStateJson) {
        if (playerId == null || playerId.isEmpty()) return;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (heroStateJson != null && !heroStateJson.isEmpty()) {
            if (playerId.equals(manager.getLocalPlayerId())) {
                if (Dungeon.hero == null) {
                    manager.requestResync(manager.getLastSequence());
                    return;
                }
                int oldPos = Dungeon.hero.pos;
                WorldSnapshot.restoreRemoteHeroState(Dungeon.hero, heroStateJson);
                Dungeon.hero.ready = Dungeon.hero.HP > 0;
                Dungeon.hero.curAction = null;
                Dungeon.hero.lastAction = null;
                if (Dungeon.hero.sprite != null && oldPos != Dungeon.hero.pos) {
                    Dungeon.hero.sprite.move(oldPos, Dungeon.hero.pos);
                }
                if (Dungeon.hero.HP > 0) {
                    if (Dungeon.hero.sprite != null) Dungeon.hero.sprite.revive();
                    Dungeon.observe();
                }
            } else {
                applyRemoteHeroState(playerId, heroStateJson);
            }
        } else if (hp >= 0) {
            applyPlayerHp(playerId, hp);
            if (hp > 0 && playerId.equals(manager.getLocalPlayerId()) && Dungeon.hero != null) {
                Dungeon.hero.ready = true;
                if (Dungeon.hero.sprite != null) Dungeon.hero.sprite.revive();
            }
        } else {
            manager.requestResync(manager.getLastSequence());
            return;
        }
        manager.completeDeathmatchRespawn(playerId);
    }

    private static void applyPlayerDeath(String playerId) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (playerId.equals(manager.getLocalPlayerId())) {
            if (Dungeon.hero != null) {
                Dungeon.hero.HP = 0;
                // Re-enter SPD's native death flow once so an unblessed Ankh opens its original
                // item-selection window instead of leaving a permanently dead local Hero.
                if (WndResurrect.instance == null) Dungeon.hero.die(null);
            }
            return;
        }
        RemotePlayer remote = manager.getRemotePlayer(playerId);
        if (remote == null) {
            remote = new RemotePlayer(playerId, "Player", "WARRIOR");
            manager.addRemotePlayer(remote);
        }
        remote.isAlive = false;
        remote.hp = 0;
        if (remote.heroInstance != null) {
            remote.heroInstance.HP = 0;
            if (remote.heroInstance.sprite != null) remote.heroInstance.sprite.die();
        }
    }

    private static void applyMobEvent(String type, JsonValue action) {
        if (Dungeon.level == null) return;
        boolean sourceMobDamage = "PLAYER_DAMAGED".equals(type)
                && "MOB".equals(stringValue(action.get("sourceType"), ""));
        boolean nativeMobDamage = "CHAR_DAMAGED".equals(type)
                && "MOB".equals(stringValue(action.get("targetType"), ""));
        int mobId = intValue(action.get("mobId"), -1);
        if (mobId < 0 && (("PLAYER_ATTACKED".equals(type)
                && "MOB".equals(stringValue(action.get("targetType"), ""))) || sourceMobDamage || nativeMobDamage)) {
            String stableEntityId = sourceMobDamage
                    ? stringValue(action.get("sourceEntityId"), null)
                    : stringValue(action.get("targetId"), null);
            Integer mappedActorId = MultiplayerManager.getInstance().getLocalActorIdForServerEntity(stableEntityId);
            if (mappedActorId != null) mobId = mappedActorId;
            else mobId = intValue(action.get("targetId"), -1);
        }
        if (mobId < 0) {
            if (sourceMobDamage || nativeMobDamage || "PLAYER_ATTACKED".equals(type)) {
                MultiplayerManager.getInstance().requestResync(MultiplayerManager.getInstance().getLastSequence());
            }
            return;
        }

        boolean foundMob = false;
        for (Mob mob : Dungeon.level.mobs) {
            if (mob.id() != mobId) continue;
            foundMob = true;
            int toPos = sourceMobDamage
                    ? intValue(action.get("sourceMobPosAfter"), -1)
                    : intValue(action.get("targetPosAfter"), intValue(action.get("toPos"), -1));
            if (toPos >= 0 && toPos < Dungeon.level.length()) {
                int fromPos = mob.pos;
                mob.pos = toPos;
                if (mob.sprite != null && fromPos != toPos) mob.sprite.move(fromPos, toPos);
            }
            if (sourceMobDamage) {
                int hp = intValue(action.get("sourceMobHpAfter"), mob.HP);
                mob.HT = Math.max(1, intValue(action.get("sourceMobHtAfter"), mob.HT));
                if (hp <= 0) {
                    WorldSnapshot.removeMobReplicaWithoutRewards(mob);
                } else {
                    mob.HP = Math.min(hp, mob.HT);
                    String sourceBuffs = stringValue(action.get("sourceMobBuffs"), null);
                    if (sourceBuffs != null) WorldSnapshot.restoreNativeCombatBuffs(mob, sourceBuffs);
                }
                // The Mob's native cooldown is part of its serialized bundle and is committed
                // after it spends the real action delay; a scalar event cannot restore that bundle.
                MultiplayerManager.getInstance().requestResync(MultiplayerManager.getInstance().getLastSequence());
            } else if (nativeMobDamage) {
                int hp = intValue(action.get("targetHp"), mob.HP);
                mob.HT = Math.max(1, intValue(action.get("targetHt"), mob.HT));
                if (hp <= 0) {
                    WorldSnapshot.removeMobReplicaWithoutRewards(mob);
                    MultiplayerManager.getInstance().requestResync(MultiplayerManager.getInstance().getLastSequence());
                } else {
                    mob.HP = Math.min(hp, mob.HT);
                    String buffs = stringValue(action.get("targetBuffs"), null);
                    if (buffs != null) WorldSnapshot.restoreNativeCombatBuffs(mob, buffs);
                }
            } else if ("PLAYER_ATTACKED".equals(type) && "MOB".equals(stringValue(action.get("targetType"), ""))) {
                int hp = intValue(action.get("targetHp"), mob.HP);
                mob.HT = Math.max(1, intValue(action.get("targetHt"), mob.HT));
                if (hp <= 0) {
                    // The native attacker already ran SPD's death/proc/loot pipeline. Do not
                    // invoke Mob.die() or Mob.destroy() on remote replicas: they award local
                    // kill rewards and may roll a second copy of the loot.
                    WorldSnapshot.removeMobReplicaWithoutRewards(mob);
                    // A death can create multiple native drops or trigger secondary effects.
                    // Pull the authoritative full snapshot so every client receives exact heaps.
                    MultiplayerManager.getInstance().requestResync(MultiplayerManager.getInstance().getLastSequence());
                } else {
                    mob.HP = Math.min(hp, mob.HT);
                    String targetBuffs = stringValue(action.get("targetBuffs"), null);
                    if (targetBuffs != null) WorldSnapshot.restoreNativeCombatBuffs(mob, targetBuffs);
                }
            } else if ("MOB_ATTACKED".equals(type)) {
                // Player damage is represented in the event; player HP is reconciled separately.
            } else if ("CHAR_DAMAGED".equals(type)) {
                int damage = intValue(action.get("damage"), 0);
                if (damage > 0) {
                    // Legacy damage-only events cannot prove a native SPD outcome. Do not
                    // rerun armor/buff/death logic or accept unauthenticated damage deltas.
                    MultiplayerManager.getInstance().requestResync(MultiplayerManager.getInstance().getLastSequence());
                }
            }
            return;
        }
        if (nativeMobDamage && !foundMob) {
            MultiplayerManager.getInstance().requestResync(MultiplayerManager.getInstance().getLastSequence());
        }
    }

    private static void handleErrorMessage(NetworkMessage message) {
        // Authenticated LAN MOVE denials are correlated to the single pending guest request.
        MultiplayerManager.getInstance().handleLocalLanNativeMoveError(message);
    }

    private static String stringValue(JsonValue value, String fallback) {
        if (value == null || value.isNull()) return fallback;
        try { return value.asString(); } catch (RuntimeException ignored) {
            return value.isNumber() ? value.toString() : fallback;
        }
    }

    private static boolean boolValue(JsonValue value, boolean fallback) {
        return value == null || !value.isBoolean() ? fallback : value.asBoolean();
    }

    private static int intValue(JsonValue value, int fallback) {
        if (value == null || value.isNull()) return fallback;
        try { return value.asInt(); } catch (RuntimeException ignored) { return fallback; }
    }

    private static long longValue(JsonValue value, long fallback) {
        if (value == null || value.isNull()) return fallback;
        try { return value.asLong(); } catch (RuntimeException ignored) { return fallback; }
    }
}
