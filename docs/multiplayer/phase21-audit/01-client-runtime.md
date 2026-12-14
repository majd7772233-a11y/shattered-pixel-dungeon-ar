# 01 — Client gameplay runtime audit

**Audit pass:** 2026-12-06 / Round 1 (source inspection only)  
**Repository:** `multiplayer-framework-core-14118577486727081892`  
**Inspected HEAD:** `ccf2f9bde93458a3172ad2ef3e84e1250d012829`  
**Working-tree caveat:** 11-E/11-F Native MOVE work is present but uncommitted; do not treat it as an accepted baseline or include it in a claim about HEAD.  
**State:** IN PROGRESS — source review is not a runtime test.

## Scope traversed

- `Hero.java`, `Actor.java`, `RemoteHero.java`, `GameScene.java`, `CharSprite` movement completion call path.
- `MultiplayerActionDispatcher`, `NetworkActionBridge`, `MultiplayerManager`, `MessageRouter`, `RemotePlayerActionReceiver`.
- `NativeActorCommandMailbox`, `NativeMoveTransaction`, `NativeMoveMutationJournal`, `NativeMoveStepPreflight`, `NativeMoveStepStateWitness`.
- `LocalRoomAuthority`, `RoomAuthorityProtocol`, `SPDNativeRoomAuthorityPort` and room command routing.
- Protocol action inventory and relevant Core test names.

## Findings

### CR-P0-01 — Delegated combat ingress exists; generic RemoteHero commands and MOVE remain incomplete

`GameScene` constructs/binds `NativeActorCommandMailbox`; `Actor.process()` calls `runForActor(remoteHero)` and waits for render completion when a RemoteHero actor is selected. The Round 23 search checked for direct NativeActorCommandMailbox.submit() calls and missed the production wrapper. The uncommitted working tree adds Actor.submitNativeActorCommand() and a production caller in MessageRouter.prepareCombatRequestOnRenderThread(): it resolves the exact RemoteHero on Render, then queues executeCombatRequestOnActorThread() for that Actor. This is a source-level delegated COMBAT_REQUEST route for native combat, not generic ingress for every native HeroAction and not a MOVE executor. **Impact:** delegated combat now has an Actor-turn path, but full RemoteHero action parity and transactional MOVE remain incomplete. **Required stage:** 21-C.1 then 21-C.2. **Proof:** focused facade + combat JVM tests pass on the current dirty tree; still required are Worker-to-client delegated-action integration, stale sequence/branch negatives, two-peer convergence, exact-head CI and device acceptance.

### CR-P0-02 — Local authority has no gameplay MOVE commit executor

`LocalRoomAuthority.NativeRoomAuthorityPort.commitMove()` defaults to returning `null`; `SPDNativeRoomAuthorityPort` does not provide a concrete `commitMove` implementation. `NativeMoveTransaction` validates a commit/receipt contract and is not itself a native movement executor. Local authority command dispatch currently handles room create/join/hero-select/ready/start/leave, not a native ACTION/MOVE command. **Impact:** local room authority can manage a lobby but cannot commit a real native MOVE. **Required stage:** 21-C.1 then 21-C.3. **Proof:** production caller, commit receipt, native state, one sequence and peer delivery.

### CR-P0-03 — 11-E/11-F are preflight/witness only

Pending `NativeMoveStepPreflight` and `NativeMoveStepStateWitness` protect admission from known search/FOV/staleness hazards and detect a bounded set of state drift. The witness is not a rollback snapshot: it does not restore mutations, include every private animation/tween or arbitrary world state, grant a scheduler lease or prevent cross-thread races. **Impact:** neither class is a complete transaction. **Required stage:** 21-C.1. **Proof:** typed before-image, forced-failure rollback at every mutation boundary and equality of all accepted state.

### CR-P1-04 — Remote presentation inherits local Hero behavior

`Char.move()` updates occupancy and for non-local characters sets sprite visibility using `Dungeon.level.heroFOV[pos]`, which is the local hero's FOV. Remote visibility should use the moving `RemoteHero` FOV. `Hero.onMotionComplete()` calls `GameScene.checkKeyHold()` and is inherited by `RemoteHero`; its sprite tween completion can therefore reach local input handling. **Impact:** incorrect visibility/input coupling. **Required stage:** 21-C.1. **Proof:** separate FOV scenes + remote tween completion tests.

### CR-P1-05 — Native movement admission must account for custom occupancy

The source audit found `Level.occupyCell(Char)` overrides in `PrisonLevel`, `CityBossLevel`, `PrisonBossLevel`, `CavesBossLevel` and `HallsBossLevel`. These can perform level-specific scene/music/spawn/RNG side effects. Plain-cell preflight does not automatically make such overrides safe. **Impact:** an admitted move may trigger side effects outside a narrow mutation journal. **Required stage:** 21-C.1. **Proof:** reject unsupported overrides or explicitly journal every side effect with forced rollback tests.

### CR-P1-06 — Action declaration and live producer coverage differ

`protocol/action-data-contracts.json` currently marks both `WAIT` and `USE_ABILITY` as not emitted by Android. `WAIT` is still unsupported: there is no native HeroAction/NetworkActionBridge mapping or production WAIT publisher. The `USE_ABILITY` note is stale: `ArmorAbility.use()` has a dedicated multiplayer route and queues `USE_ABILITY` through `Hero.queueNativeWorldMutation()`; it deliberately allows only Warrior `Endure` and Huntress `NaturesPower`, and Worker `isValidNativeAbilityIntent` / `isValidNativeAbilityMutation` validate the narrow charge/buff delta. This producer bypasses `NetworkActionBridge`, which maps only a subset of HeroAction classes. The action contract metadata and the ability-family test matrix must be reconciled with this restricted implementation; all other armor abilities remain fail-closed. Static source-field presence still does not prove the complete event/snapshot consumer path. **Required stage:** 21-C.6. **Proof:** generated action-family source→wire→Worker→event→client matrix and parity check against the contract.

## Verified architecture boundary

Internet gameplay action hooks are present in `Hero`/`MultiplayerActionDispatcher`: native SPD changes occur locally and the client sends ACTION plus a resulting `LEVEL_DATA` snapshot. Worker validates and stores that state. This is different from an action being submitted to a remote player's local actor scheduler. `RemotePlayerActionReceiver` is not the active modern typed message route for event batches; `MessageRouter` handles sequenced EVENT_BATCH/SNAPSHOT messages.

## Next audit coverage still required

Full per-action mapping, all items/abilities, AI/turn state, floor/branch support, actor cleanup, serialization completeness, all `MessageRouter` branches, process recreation, performance under multi-actor load and each transport's real remote command route. Do not mark this leaf VERIFIED until each remaining traversal is documented.


## Additional verified integration evidence (LAN production lifecycle correction)

A deeper call-site inspection confirms LAN's host room lifecycle is not merely a test seam:

- `MultiplayerSetupScene.startMultiplayerSession()` invokes `MultiplayerManager.configureLocalLanHost(lan, playerId)` before `LANTransport.startServer(...)` for Host; guest validates IPv4 and invitation ticket then configures a guest invitation ticket.
- `MultiplayerManager.configureLocalLanHost()` constructs `SPDNativeRoomAuthorityPort` and `LocalRoomAuthority`, installs `LANLocalRoomAuthorityPeerListener` before TCP accepts peers and retains the active authority/adapter.
- `LANLocalRoomAuthorityPeerListener` binds socket connection identity to challenge/response and resume-authenticated sessions; accepts only authenticated frames; routes signed messages to explicit recipients on the game thread; and handles disconnect cleanup.
- When Host reaches `TRANSPORT_CONNECTED`, `MultiplayerManager.activateLocalLanHost()` prepares native seed, creates/installs `LocalRoomAuthorityCommandPort`, and issues CREATE_ROOM. This is called from the production manager session flow.
- `LANTransport.MAX_PLAYERS=4` (host + up to three guests).

So LAN has a production transport/authenticated room lifecycle. Its blocked layer is native gameplay: local authority dispatches room lifecycle only, `MultiplayerActionDispatcher` rejects all local-LAN world actions, `commitMove()` has no SPD executor, and Start remains deliberately disabled. Classification: **ROOM LIFECYCLE WIRED / NATIVE GAMEPLAY NOT WIRED**.


## Additional native action-family correction

`USE_ABILITY` is not a generic `NetworkActionBridge` mapping. `ArmorAbility.use()` owns a restricted path that accepts only Warrior `Endure` and Huntress `NaturesPower`, queues/publishes `USE_ABILITY` as a native world mutation, and is backed by Worker validators for ability intent and post-mutation delta. `WAIT` remains a declared message/action vocabulary item with no production Android publisher. The checked-in `protocol/action-data-contracts.json` status for `USE_ABILITY` is stale and must be corrected during the appropriate documentation/contract-alignment batch, with parity tests.

## Action family producer mapping and metadata discrepancy

The protocol contract has 23 action entries and several independent Java producer families. `NetworkActionBridge` maps ten HeroAction families (MOVE, ATTACK, PICKUP, OPEN_CHEST, BUY, INTERACT, UNLOCK, LVL_TRANSITION, MINE, ALCHEMY). Item/equipment publishers cover DROP, THROW, EQUIP/UNEQUIP and USE_ITEM; shop-specific producers cover SELL/BUYBACK; Hero/Mob/SpiritBow producers and `NativeHeroBuffTickPublisher` handle combat, Mob/Hero synchronization and REVIVE. Therefore a single Bridge search undercounts the real publisher surface.

The contract JSON itself is stale about `USE_ABILITY`: `ArmorAbility.use()` has a dedicated multiplayer route for only Warrior `Endure` and Huntress `NaturesPower`, publishes via `Hero.queueNativeWorldMutation()`, and is checked by Worker ability validators. `WAIT` remains without a native HeroAction, Bridge mapping or publisher, though Worker has a handler. The contract file currently gives both no producer files and `not_emitted_by_android`, and its global description also says both are absent; update it only in the future contract-alignment task after tests capture this distinction.

Worker result event names `WORLD_ACTION_RESOLVED`, `MOVE_INTENT_ACCEPTED`, `PLAYER_WAITED` and `ITEM_PICKUP_INTENT_ACCEPTED` are not in the Android supported sequenced event whitelist. Unknown sequenced events trigger a RESYNC; the authenticated Worker returns a full recipient snapshot which the client restores before committing the sequence. This is safe but needs a cross-peer load/performance acceptance test (see 05-protocol-sync.md).

## Round 3 — Manager-level LAN recovery and pre-match scene flow

- `LocalRoomPeerClientSession` and `LocalRoomAuthority` already implement the crypto resume handshake and token rotation; `MultiplayerManager` also stores `localLanGuestResumePlayerId` and `localLanGuestResumeCredential`, and its LAN auth flow can verify a resumed peer if that credential is supplied.
- The public `configureLocalLanGuestResumeCredential(playerId, credential)` has no production caller found by repository search. The regular `configureLocalLanGuestInvitationTicket(...)` flow clears the retained resume credential, so a new invitation is not equivalent to a seamless resume.
- `MultiplayerManager.onDisconnected()` distinguishes Worker sessions by non-null `sessionToken`; the LAN path has no Worker token and falls into `failInitialSession`. `scheduleReconnectRetry` and the foreground/network retry code are InternetTransport-specific. No LAN reconnect controller re-opens the prior host endpoint, supplies the resume token or replays a confirmed JOIN on an unexpected socket loss.
- `AndroidPlatformSupport` monitors validated default Internet availability only; it doesn't publish a separate local Wi-Fi/subnet/host-reachability signal for a LAN session.
- `MultiplayerSetupScene` sends a LAN room-confirmed client to `HeroSelectScene`; `HeroSelectScene` synchronizes the class through `selectRoomHeroClass`, but clicking Start after confirmation explicitly displays `lan_gameplay_unavailable` and doesn't reach `InterlevelScene`. Thus this is a deliberate fail-closed pre-match route, not a playable LAN start.

## Round 4 — native scheduler ownership, remote Hero combat and snapshot contract

### Shared native world actor ownership is explicit

`Actor.isMultiplayerSharedActor()` classifies Mob, Blob, Mob-targeted Buff and private Level MobSpawner. `Actor.shouldSkipMultiplayerSharedActor()` causes every non-Level-Publisher client to retain these actors for rendering/collision/snapshot reconciliation but skip their simulation; RemoteHero Buffs are also skipped as presentation-only replicas. During a pending floor transition the local Hero cannot issue another action. Thus Mob AI, blobs, Mob Buff ticks and native respawners are intended to execute once on the current Level Publisher. Worker separately validates each accepted native world tick with `isValidNativeWorldTurnSnapshot`: complete level, exact `lastAcceptedTurn + 1`, same seed/branch/depth/dimensions, actor kind/entity binding, strict MOB_BUFF expiry rules, stable unique Mob identities and bounded state changes. Newly spawned mobs without an ID are assigned one after validation and returned in ACK.

### Actor clocks are local replicas, not a shared wall clock

`Actor.restoreMultiplayerCooldown(remaining)` rebases a received cooldown onto that device's local `Actor.now()`; it does not copy a remote absolute scheduler timestamp. `MultiplayerManager.nativeWorldTurnCounter` is a separate monotonic publisher tick counter: each published shared actor result increments it and sends `nativeWorldTick=true`; accepted full snapshots synchronize it only after the full world restore. Worker compares the next tick to the durable counter. Audit remaining cases where Actor.time, Mob/Buff cooldown, Hero time and world counter are transferred independently so that no replica can schedule an extra Mob or expire a buff twice.

### One concrete RemoteHero ranged-range defect candidate

`Hero.canAttack(Char enemy)` checks identity/alive/list and adjacent cells, but for a non-adjacent target it obtains the weapon with `Dungeon.hero.belongings.attackingWeapon()` instead of `this.belongings.attackingWeapon()`. Because `RemoteHero` extends `Hero` and native combat/authority tests execute `RemoteHero.attack(...)`, a future real remote action path can make a remote Hero's ranged reach depend on the local player's weapon rather than that RemoteHero's own weapon/ability. The existing `NativeCombatRuntimeIntegrationTest` covers RemoteHero's FOV, trap/talent context, bootstrap, direct native attacks, delegated mob combat and PvP authority result, but the source search found no test for `RemoteHero.canAttack()` / ranged weapon reach using two characters with deliberately different weapons. **Classification:** source-confirmed cross-instance reference in a gameplay predicate; its exact end-to-end impact is unverified until the actual RemoteHero command ingress is wired. **Required regression:** local Hero melee + remote Hero missile/long reach, opposite weapon configurations, special reach and ability weapon; verify each `Hero` instance uses only its own belongings and Worker sees the exact same action target.

### Local combat UI visibility still reads local FOV

`Char.attack()` computes `visibleFight` from `Dungeon.level.heroFOV[pos] || Dungeon.level.heroFOV[enemy.pos]`. This is the local Hero's FOV rather than the attacking/targeting RemoteHero's `fieldOfView`; status text and visible-fight presentation for remote authority attacks may be hidden/shown according to the wrong participant. Damage calculation remains in SPD's native hit/DR/damage pipeline, so this is currently classified as a presentation/visibility correctness concern, not a confirmed damage-rule error. Test per-player FOV and no information leak in the competitive mode.

### Mode policy is not automatically enforced by the Java attack predicate

`RoomAuthorityRules` contains target/friendly-fire/revive/respawn metadata and explicitly does not execute native actions or advance sequence. Repository search found no Java production callsite for a player-target policy predicate; `NativeCombatAuthorityPolicy.shouldPublishAttackOutcome()` decides whether a result should be published, not whether mode allows the target. The Internet Worker does enforce this at action admission: the `targetType=PLAYER` path enters only when `getMatchModeRules(gameMode).playerTargetPolicy === FREE_FOR_ALL`, then checks distinct player IDs, ALIVE state, positive HP, verified room membership, and both pre-action native Hero snapshots against trusted durable state before reserving the defender as native authority. That is a valuable server fence, but client native target-selection/attack UI and local action semantics must share the same policy and reject prohibited Co-op/Survival attacks before effects are presented. Existing native PvP test proves an authority-side direct `RemoteHero.attack(localHero)` result, not full player-input → client policy → Worker admission → both-player snapshot convergence. **Required proof:** FFA only for PvP/Deathmatch; Co-op/Survival target rejection before native mutation; local and remote attackers; forged/disconnected/non-member/dead defender; same-player/self target; no friendly fire and no client-visible temporary damage when Worker rejects.

### Full snapshot acceptance and restoration details

- Android `MessageRouter` requires schema v1, complete arrays for all native level collections, a non-empty native Level metadata bundle, dimensions/branch/depth/seed and native turn counter; dynamic entities are parsed separately from SQL player rows. A live Mob row must have a matching native Mob bundle and stable entity identity; SQL rows do not create a second synthetic Mob.
- `WorldSnapshot.validateForRestore()` rejects incomplete or malformed world coverage before mutation. `restoreWorld()` uses the native bundle path for mobs/objects and restores Hero snapshots through `NativeHeroBootstrapValidator` / native class/inventory/buff checks. `rollbackToLastApplied()` exists as the application-level recovery for a failed in-memory restore.
- Remote Hero restoration creates/retains the `RemoteHero` Actor replica, restores its actual Hero bundle, then checks class equality, `sameNativeHeroProof`, and the bootstrap validator before setting `nativeBootstrapVerified`; LocalRoom readiness requires a verified remote Hero for every ready member.
- The native turn counter is carried on the level snapshot and synchronized after successful restore. Worker requires a one-step increment only when `nativeWorldTick` is true; non-tick snapshots must keep the stored value. This tick counter and world-event sequence are separate counters and must both be asserted in mixed action/Mob-turn/reconnect tests.
- All currently accepted WorldSnapshots are branch 0 (both Worker validator and local `SPDNativeRoomAuthorityPort.currentWorld()`), depth range 1–100. Other branches/sublevels are not a silent supported capability.

## Round 5 — authoritative life state vs SPD death/Ankh UX, spectator and terminal results

### Server life-state policy is explicit and mode-specific

- **Co-op:** Worker `life-state.ts` validates a complete Hero life proof (HP/HT + total/blessed Ankhs). A lethal transition with an unblessed Ankh becomes `DEAD` so the native unblessed-Ankh flow can continue; without one (or when state is malformed) it becomes `SPECTATOR`. A Co-op member can continue only when `ALIVE` with HP > 0, or `DEAD` at HP 0 with an unblessed Ankh. The match ends when all original members are terminal (`LEFT` or `DEAD`/`SPECTATOR` without a usable unblessed Ankh).
- **PvP Arena:** a real `ALIVE + HP>0 -> HP=0` death becomes `SPECTATOR`; no respawn ticket is issued. Match ends at one remaining ALIVE player (winner) or all eliminated (draw).
- **Deathmatch:** a real death becomes `RESPAWNING` and Worker creates a player-private one-use ticket. `MultiplayerManager.tryDeathmatchRespawn()` performs a native SPD safe-cell respawn at full HP, submits a strict `REVIVE` result with ticket/depth and before/after Hero state, holds input until server acceptance, and restores the saved pre-state if the request itself is rejected. Deathmatch result is deterministic at kill limit 10.
- **Survival:** a real death becomes permanent `SPECTATOR`; no revive/respawn is issued. Disconnect remains recoverable, while death or voluntary LEAVE is terminal. Worker resolves all-eliminated or depth-100 shared run results.

### Confirmed client/server mismatch — unblessed Ankh UI is not mode-aware

`Hero.die()` searches `belongings.getAllItems(Ankh.class)` before it reaches the later `isMultiplayerActive()` early return. An unblessed Ankh opens `WndResurrect` even for PvP Arena and Survival. In addition `GameScene` creation re-shows `WndResurrect` whenever local Hero is dead and an unblessed Ankh exists; it does not check the room mode/life state. `WndResurrect.resurrect()` then calls `InterlevelScene.RESURRECT`, and `afterLoading()` calls `finishPendingUnblessedAnkhRevival()`, which submits `REVIVE` as `UNBLESSED_ANKH`.

Worker intentionally admits this `REVIVE` only for `COOP_DUNGEON` when the row is `DEAD` and the stored Hero has an unblessed Ankh. Its pre-dispatch `modeLifeGate` rejects the non-live PvP/Deathmatch/SURVIVAL player state except the one-use Deathmatch ticket, and the inner Co-op-only gate rejects any unblessed-ankh action outside Co-op. Therefore PvP/Survival may show a resurrection control which cannot succeed. The generic `MessageRouter`/Manager rejected-REVIVE path requests RESYNC, but that is a late server rejection rather than a mode-aware spectator/death UI. There is no source evidence here that the player is actually revived on those modes; the mismatch is the offered UI and the unnecessary Level/Ankh transition before the authoritative rejection.

**Required fix later:** gate native `Hero.die()` / `WndResurrect` / `GameScene` re-show by server-authoritative mode/life state. Co-op may use unblessed-Ankh resume; PvP/Survival must transition directly to spectator/eliminated state with no revive prompt; Deathmatch must use only the private ticket flow. Negative regression tests must assert that PvP/Survival cannot consume an unblessed Ankh or enter `InterlevelScene.RESURRECT` locally.

### Spectator implementation is not a complete player-facing experience

`MessageRouter.applyPlayerDeath()` marks remote player model/sprite dead, and for the local player sets HP 0 then calls `Dungeon.hero.die(null)` to preserve native SPD death presentation. Room mode policy and `RoomLobbyPresentation` can label a member `SPECTATOR`, but repository search did not find a dedicated spectator scene, follow-player camera, watch target, spectator input mode, live roster/kill feed/score overlay or an explicit return-to-lobby flow while other players continue. In the absence of a usable Ankh, native `GameScene` death flow falls to `gameOver()`; `WndGame` offers generic Start/Rankings/Menu, and no multiplayer spectator branch was found. Treat spectator game-state support as distinct from a complete spectator user experience.

### Terminal result UI is incomplete for competitive modes

`MultiplayerManager` has strict validation/application for PVP_ARENA and DEATHMATCH terminal result JSON, and Worker calculates their score/kill/winner result. However the only terminal result window found is `WndSurvivalResult`; it is called from `GameScene.update()` and `claimMatchResultPresentation()` currently only claims SURVIVAL. No PvP Arena/Deathmatch result screen, winner/loser summary, final scoreboard, or replay/return-to-lobby action was found in Core source. This is a source search finding, not a rendered-device verdict.

### Existing tests / evidence boundary

There is meaningful native combat coverage for PvP direct target-owner authority and blessed-Ankh reactive combat; Worker has competitive death, score-limit, last-player-standing, all-eliminated, Survival death and result contract tests. `MultiplayerReconnectLifecycleTest` validates terminal result JSON and one-time Survival result claim. Source search did not find tests covering the local `Hero.die()`/`WndResurrect`/`InterlevelScene.RESURRECT` flow under PvP/Survival mode, no-Ankh spectator UX, a living player continuing while a local spectator watches, or PvP/Deathmatch result presentation. No test/build was run in this audit.

## Round 6 — floor transition transaction, request admission and multi-client proof

### What is correctly wired in the Internet path

- `MultiplayerActionDispatcher` maps `HeroAction.LvlTransition`, allows only branch 0 and regular entrance/exit transitions, validates the current stair cell/level lock and marks the client floor transition pending.
- Worker action handling resolves the native source stair intent against the currently committed source level, checks current active publisher and ALIVE membership, prevents concurrent barriers, blocks gameplay while a barrier exists, persists a pending barrier tied to the exact publisher, and commits `LEVEL_TRANSITION` event/sequence with the originating request.
- Only the same publisher can provide the next branch-0 destination snapshot one depth away; complete SPD schema/tiles/transitions/mobs/dynamic collections/native metadata are validated before `snapshotReady` is set.
- Every currently connected living player must submit `LEVEL_READY` with the same destination depth/seed/branch and a validated native Hero state at the common destination cell. The destination is not made current until the server has all these proofs.
- On a valid commit, the server broadcasts a complete current snapshot. The client uses native `InterlevelScene`/`Dungeon.switchLevel` for regular stairs and original `Chasm.heroFallFromNetwork` for a validated fall; `LEVEL_TRANSITION_ABORTED` can return a client already on destination back to source using the native loader.
- Publisher disconnect while the pending barrier belongs to it aborts the barrier rather than allowing an unrelated local world to submit the destination. A 30-second alarm aborts an unfinished barrier.

### CR-P1-07 — Regular stair transition ignores a null request ID

In `MultiplayerActionDispatcher.onHeroPerformAction`, the regular `HeroAction.LvlTransition` path calls `manager.markFloorTransitionPending()` and then calls `manager.sendAction(LVL_TRANSITION, ...)` without checking the return value. `MultiplayerManager.sendAction()` returns null when the active session cannot send (disconnected, stale/unavailable transport or invalid action envelope). The method then returns true, allowing native SPD `Hero.actTransition()` to continue into `InterlevelScene` even though no authoritative transition request was queued and `floorTransitionPending` remains true. The separate pit-fall path uses the same manager API correctly: it checks requestId and clears the pending flag/returns false on null. **Impact:** failed local send on ordinary stairs may leave the client on a locally generated destination while Worker remains on source depth; it may also hold back normal publication/rebase due the sticky local pending flag. This is a source-confirmed asymmetry, but no live failure was reproduced. **Stage:** 21-C.2 / 21-C.6. **Proof:** fake transport refuses send, disconnected transport, active but no publisher, and stale session; ordinary stair must not enter InterlevelScene unless request acceptance is correlated; ensure pending flag never remains stuck. Compare FALL and stair branches.

### CR-P1-08 — Final floor commit is a sequence of independent SQL writes, not one visible transaction

`MatchRoomSnapshots.tryFinalizeLevelTransition()` is called in two observed contexts: after `handleLevelReady()` directly stores one `transitionReady` row inside a try/catch, and after `handleLevelData()` finishes its preceding `transactionSync` and leaves the transaction before calling the finalizer. The finalizer itself does not call `state.storage.transactionSync()` in the inspected method. It mutates in-memory `currentDepth`, then updates `room_meta.depth`, optional `survivalMaxDepth`, every player's `players` position/HP/HT/life state, every `heroState:<player>` row, deletes `transitionPending`, deletes all `transitionReady:*` rows and deletes the alarm before broadcasting the snapshot. These are multiple SQL statements outside one explicit atomic commit wrapper.

**Impact:** if an individual statement throws (storage constraint/runtime failure) or an object error interrupts this block, the room could expose partially committed floor state: in-memory currentDepth and durable depth can diverge; some player rows/Hero states may be destination while others remain source; the pending barrier may be deleted before all metadata is durable. The later Survival terminal check only wraps result construction/commit in another transaction after the depth/player updates already happened; it does not retroactively make the preceding transition atomic. This is a source-confirmed absence of an explicit transaction boundary; the partial-state outcome is a fault-injection risk and must not be reported as an observed live corruption.

**Stage:** 21-C.7. **Required design:** calculate a pure finalization plan first; preflight the exact recipient snapshot; then in one `transactionSync` update `currentDepth`/depth row, Survival maxDepth, all player life/position/Hero rows, delete barrier/readiness/alarm state and commit any terminal result/sequence/event; only after transaction success update in-memory mirrors and broadcast. Restore the previous in-memory `currentDepth` on every thrown path. Ensure `deleteAlarm` handling cannot create an unbounded pending barrier if transaction commits but alarm cancellation fails.

**Required tests:** inject a throw after each mutation boundary (depth row, survival depth, each player row, each Hero state, pending cleanup, ready cleanup, terminal result) and assert all durable tables, in-memory fields, current sequence and barrier are exactly source values after rollback; success asserts every player transitions atomically and all peers receive identical complete snapshot/result once.

### CR-P1-09 — Full floor transition is not covered by a real Durable Object multi-client integration test

`server/src/index.test.ts` tests pure `floor-transitions.ts` helpers (`canStart`, `isPendingNativeFloorDestinationSnapshot`, `canFinalize`, `canAbort`, source stair intent and pit destination validation). `life-state.test.ts` tests blocking a transition for pending Co-op Ankh and mismatched ALIVE/member proofs. `lifelink-death.integration.test.ts` includes transitionPending access in its SQL mock but no end-to-end transition scenario was found. Core tests include enum/schema parity and local-room authority generic transitionPending flag cases, not a connected Internet Worker barrier. No test currently proves in one Durable Object SQLite scenario: initiating ACTION -> all-client sequenced transition event -> independent native destination snapshot by current publisher -> each living player's LEVEL_READY -> atomic currentDepth commit -> complete per-recipient snapshot restore; nor timeout/publisher loss and return-to-source behavior. **Stage:** 21-C.2 / 21-C.9. **Proof:** real Durable Object SQLite integration with two or more independent clients, regular stair down/up, chasm fall, delayed/missing readiness, wrong destination publisher, publisher disconnect/replacement, 30-second timeout, pending Co-op Ankh, duplicate/replayed LEVEL_READY and snapshot delivery failure after commit.

### Remaining floor-transition scope

- Current native transition path deliberately supports branch 0, regular entrances/exits and `FALL`; branch changes and sublevels are fail-closed. Audit shops/boss/quest branch portals, special city/prison/halls entrances and locked progression/key states against this restriction; UI should show an explicit unsupported route rather than silently rejecting after the player steps.
- Review already-generated destination floors: Worker snapshot store, original native Level metadata bundles, `levelSnapshot:<depth>` reuse, SQL dynamic entities, Mob identities, heaps/traps/blobs/plants/timed state and each Hero inventory/progression. Re-entry must restore the same saved floor exactly, not regenerate a divergent floor or lose a dynamic object.
- Check one or more disconnected but non-terminal members while the alive connected roster transitions; specify whether they resume onto destination snapshot or get source-floor catch-up. Current `tryFinalize` readiness set is every `state='ALIVE' AND connected=1`; disconnected members are excluded from the barrier and rely on later reconnect snapshot. Prove this is intentional and consistent with Co-op/competitive life policy.
- Verify stair and fall clients share a deterministic loading/ready/cancel UI; publisher and guests must not accept actions during InterlevelScene or before the exact destination snapshot is applied.

## Round 12 - action producer, item UI wrapper and state parity audit

### WAIT is a server contract without an Android producer

`server/src/match-room/actions.ts` accepts `WAIT` and records a one-turn action cost. No production Java caller of `sendAction(...WAIT...)` or `NetworkActionType.WAIT` was found. `Toolbar` routes its wait control through `Hero.rest()` locally; `Hero.rest()` can add `HoldFast` and `Talent.PatientStrikeTracker`. `RemoteHero` consumes a generic tick rather than executing the local rest implementation. These effects are not independently published by `NativeHeroBuffTickPublisher`. The Worker does, however, compare the non-publisher attacker's complete `attackerStateBefore` against its trusted Hero row before accepting `COMBAT_REQUEST`; after a local rest that changed these buffs without a preceding authoritative WAIT, a later guest attack can be rejected as a pre-state mismatch and Manager requests RESYNC. This is a concrete missing command/wiring path; quantify with a dedicated guest-wait -> remote mob attack test before claiming exact combat impact.

### Movement same-cell press and later world snapshots

`Hero.actMove()` can call `Level.pressCell(pos)` for the current cell without changing `pos`. `HighGrass.trample()` and `Plant.trigger()` can mutate terrain/plant state in that path. The normal movement publish hook is conditioned on an actual position change, so this same-cell action does not produce MOVE. A later level-publisher world snapshot may reconcile some such changes, but no dedicated ordering proof was found for all level/scheduler states. Add a same-cell press/trample/plant regression with a non-publisher client and verify the next authoritative snapshot before treating the path as safe.

### NativeItemActionPublisher conflicts with nested item publishers

`WndUseItem`, `QuickSlotButton`, and the main Toolbar item action route wrap item execution in `NativeItemActionPublisher`. The outer publisher whitelists a limited set of DROP/THROW/EAT/DRINK cases. Food and Potion execution may themselves enter `NativeItemUse`, which captures and publishes `USE_ITEM`; the outer wrapper then also attempts to publish the same consumption using its original before-state. That creates a duplicate/stale second request on the wrapped paths, unlike direct inventory/quick-bag/radial routes that bypass the outer wrapper. `USE_ITEM` rejection is included in Manager's world-action RESYNC handling, so the likely user-visible consequence is an unnecessary failed duplicate and full resynchronization after a successful first commit. Confirm with paired UI-path tests.

The same wrapper rejects `READ`, `EQUIP`, and `UNEQUIP` before invoking the wrapped native action. Yet `NativeItemUse` has a narrow READ implementation for `ScrollOfRecharging`, and `EquipableItem.execute()` has a narrow native multiplayer EQUIP/UNEQUIP publisher for supported weapon/armor classes. Inventory middle-click, quick-bag and Toolbar radial direct-execution paths can bypass the wrapper, so the actual support differs by UI entry point. `NativeItemUse` supports a broader potion set (including Purity/Stamina) than the outer wrapper whitelist, making those items similarly entry-point-dependent. Do not describe the wrapper-level set as the full native producer set.

### Alchemize consumes local state outside the SELL/energy mutation

`Alchemize.WndAlchemizeItem` sell buttons call `WndTradeItem.sell()`/`sellOne()` and then unconditionally call `consumeAlchemize()`. The multiplayer sell path captures `heroStateBefore`, detaches the sold item, updates Gold/buyback, then queues/publishes SELL before `consumeAlchemize()` removes the Alchemize spell from the local backpack. The SELL before/after transaction therefore does not include the subsequent spell removal (and possible `Talent.onScrollUsed` result). If multiplayer SELL rejects early, the UI still calls `consumeAlchemize()`, so the scroll can be consumed locally with no SELL commit. The Energize buttons have the same ordering risk: `WndEnergizeItem.rejectUnsynchronizedMultiplayerEnergize()` explicitly refuses in multiplayer, but Alchemize calls `consumeAlchemize()` after `energizeAll/energizeOne` returns. This is a confirmed client-side state-parity defect and must be fixed or the entire Alchemize operation must remain explicitly disabled in multiplayer until it can be one atomic supported action.

### Verified item-family classifications

- DROP and missile THROW have their native specialized publishing paths and must not be reduced to the outer UI wrapper's whitelist.
- EQUIP/UNEQUIP is only a narrow supported subset in `EquipableItem.execute()`; class armor, mage staff, miscellaneous gear, seals, several talent/hero restrictions and unsafe container states remain fail-closed.
- BUY/SELL/BUYBACK use dedicated shop paths with server shop entity IDs, source item identity, value/quantity/bundle evidence and Worker validators. SELL is not a normal turn-consuming action. `Shopkeeper.multiplayerBuyback()` queues BUYBACK and publishes after updating Gold/inventory/buyback state.
- ALCHEMY tracks detached ingredient source identities, exact input decrements, energy-before/after and one result item in inventory or the exact player heap. Worker validates intent plus inventory/heap delta. Server unit tests cover forged source identity, unsupported branches/locked floors, exact ingredient decrement, output placement and heap identity; no client-rendered or 2+ player recipe acceptance was run.

### Proof required before accepting this leaf

Add integration tests for: WAIT followed by guest attack under HoldFast/PatientStrike; each item action through WndUseItem, quick slot, inventory middle-click, quick bag and radial route; exactly one USE_ITEM commit for EAT/DRINK; READ/EQUIP/UNEQUIP and Purity/Stamina consistency across UI routes; Alchemize sell success/rejection and energize rejection without local scroll loss; same-cell high-grass/plant press with snapshot ordering; and every shop/action result compared against both clients' complete Hero/Level state. Source audit only: no tests/build/emulator/device/Worker service were run in Round 12.

## Round 13 - `USE_ABILITY` support boundary and validator parity

The actual client support boundary is intentionally narrow. `ArmorAbility.use()` routes the local multiplayer Hero through `isSupportedNativeMultiplayerAbility()` and rejects every ability except the exact Warrior `Endure` and Huntress `NaturesPower` classes. The gate requires branch 0, unlocked floor, currently equipped matching `ClassArmor`, correct `hero.armorAbility`, no targeting prompt, sufficient charge, and absence of Invisibility; Endure is additionally rejected while a Combo buff exists because its native activation would mutate that unrelated timed state. Other class abilities and targeted/world-mutating abilities fail closed before `activate()`.

The producer captures the full pre-mutation Hero state, activates the ability locally, verifies position/depth/branch and exact armor-charge decrement, then queues `USE_ABILITY` with the exact ability class, armor item identity/class, charge before/after/use and engine action cost. `Endure` declares 50 base charge and spends 3 actor ticks; `NaturesPower` declares 35 base charge and spends 1 tick. The Worker validator matches those exact classes, class armor and player class, equipped inventory identity, talent-derived charge cost, action cost, tracker Buff shape, unchanged non-target state and exactly one armor-charge bundle decrement. Server tests in `server/src/index.test.ts` cover valid Endure/Nature's Power, wrong ability/armor/charge, forged buff state and forged inventory.

The accepted event is `NATIVE_WORLD_MUTATION`; `MessageRouter` deliberately requests a full authoritative snapshot rather than applying a partial native Hero/inventory mutation. This is a safe convergence fallback but should be measured at scale and tested through both independent clients. `protocol/action-data-contracts.json` still describes `USE_ABILITY` as having no native producer, so its producer status is stale: current support is exactly two abilities, not zero and not general support for every ArmorAbility.

**Classification:** two restricted self-buff abilities are wired with strong client preflight and Worker validation; all other ArmorAbility types remain intentionally unsupported. Existing server helper tests do not prove UI-to-Worker-to-second-client convergence or failure/rollback on transport rejection. Required additions: client publisher contract test, two-client ability success/resync test, insufficient charge and invalid context negative tests, and explicit JSON contract correction in the future implementation phase. No tests or builds were executed in this audit round.

## Round 14 - item execution route matrix and client test coverage

The direct callers confirm that the UI wrapper is not universal. `WndUseItem`, `QuickSlotButton` and Toolbar call `NativeItemActionPublisher.execute(...)`; `InventoryPane` middle-click and `WndQuickBag` item selection call `item.execute(Dungeon.hero)` directly. Native `Food.execute()`, `Potion.execute()` and `Scroll.execute()` independently call `NativeItemUse.begin()/finish()` for local multiplayer. Thus direct routes use the item-owned producer once, while wrapped Food/Potion routes execute that producer and then invoke a second outer consumption producer. This confirms that the duplicate is route-specific and that the wrapper's capability table is a second, divergent policy layer.

The policy tables are not equivalent. `NativeItemUse.isSupportedAction()` supports `READ` only for `ScrollOfRecharging`; its DRINK class list includes Healing, Haste, Invisibility, Levitation, Strength, Purity, Stamina and Shielding, subject to its separate talent/subclass/rooted/buff safety checks. `NativeItemActionPublisher` supports only EAT/DRINK for a smaller synchronous set: it omits Purity and Stamina and rejects every READ/EQUIP/UNEQUIP action before the wrapped `item.execute()` is invoked. `EquipableItem.execute()` and the item-owned Scroll path have their own narrow safe cases. Consequently a direct inventory/quick-bag action can be accepted while the same item/action invoked through WndUseItem/quick slot/Toolbar is rejected; conversely wrapped Food/Potion execution may send a duplicate stale consumption request.

Test inventory confirms only helper-level policy evidence so far: `NativeItemNpcInteractionPolicyTest` and `NativeCombatRuntimeIntegrationTest` assert `NativeItemUse.supportsNativePotionUseState()` decisions, while no targeted `NativeItemActionPublisher.execute()` UI-route matrix test was found. There is no tested equality contract across WndUseItem, QuickSlotButton, Toolbar, InventoryPane middle-click and WndQuickBag. Treat the action-level safe list, outer-wrapper safe list and UI route list as three different source facts until one canonical contract is implemented.

**Required proof:** table-drive each item class/action through every entry point; assert rejected paths cause no local item/HP/buff/cooldown mutation; assert each accepted use emits exactly one USE_ITEM request with the same transaction data; verify exact `ScrollOfRecharging`, Purity/Stamina and narrow EQUIP/UNEQUIP cases; and verify nested bags remain fail-closed unless their parent bundle mutation is included. No test execution occurred in this round.

## Round 16 - native INTERACT dispatch and Mob effect parity

MultiplayerActionDispatcher.supportsMultiplayerNpcInteraction admits only Shopkeeper subclasses. The actual guard is conditional on the target being an NPC, so non-NPC Mob subclasses bypass it. The dispatcher queues INTERACT with the target position, then Hero.actInteract invokes the native Char.interact callback for a living, interactable target. Hero.next publishes the pending mutation after the native callback path; INTERACT is not among the action names explicitly deferred in that method's exclusion list.

This makes the effective client boundary narrower than the Worker target boundary in one dimension (non-Shopkeeper NPCs are rejected locally) but broader in another (non-NPC Mob interactions remain reachable). Source examples: Mimic can reveal/turn hostile and attack; CrystalSpire and GnollGeomancer use Pickaxe-based damage callbacks and alter Mob state; Pylon.interact is a no-op. These callbacks do not share one mutation shape. The server mutation contract requires HP, state, position, AI/scheduler fields and Buff rows to remain unchanged, so Mob-damaging paths are source-derived candidates for post-state rejection/resync. No device or live multiplayer reproduction was run.

**Required client correction:** do not gate only on NPC inheritance. Use an exact action-to-target-class capability table aligned with Worker validation. Until a Mob-specific mutation contract exists, reject interactions that can change Mob HP, state, alignment, scheduler, inventory or quest state. Add focused regression coverage for Shopkeeper, each supported quest NPC, Mimic, CrystalSpire, GnollGeomancer, Pylon, an ordinary Mob, and invalid/dead/non-adjacent targets. Verify the native callback cannot mutate locally before the server contract can commit or roll it back.

Correction from the Round16 client rejection-path check: MultiplayerManager treats an ERROR for an ACTION whose action is INTERACT as a rejected world action and requests RESYNC. It also inspects a rejected LEVEL_DATA request; when its submitted snapshot is marked nativeWorldMutation=true, it requests RESYNC. Therefore an explicit Worker rejection of the action or of its post-state has a source-visible recovery request and should not be described as a silent permanent divergence. This does not supply the missing server pending lock or a deadline for a post-state that never arrives: the outstanding question is the accepted-action / missing-or-delayed-LevelData window, plus multi-client sequence ordering. CrystalSpire and GnollGeomancer resolve their native effects in sprite callbacks before calling Hero.spendAndNext, which advances Hero.next and publishes the queued INTERACT snapshot; their HP/state changes are therefore included in the submitted post-state when those callbacks complete.

## Round 17 - native chest action producer and cursed-key result parity

The Android producer prepares OPEN_CHEST details correctly. Before the effect, MultiplayerActionDispatcher validates the local heap is CHEST, LOCKED_CHEST or CRYSTAL_CHEST, then queues nativeMutationDetails containing the stable heap.multiplayerHeapId() and exact heap type. Hero.onOperateComplete() executes the native chest/key behavior first, then publishes the queued native world mutation. This is the required client-side evidence the Worker later expects.

The client also has a native random failure branch: when SkeletonKey.keyRecharge exists and is cursed, SPD can spend extra time and apply Hunger without opening a LOCKED_CHEST/CRYSTAL_CHEST; the analogous UNLOCK callback also spends extra time and affects Hunger without changing the door. The Worker mutation policy currently requires unchanged Buff state for both UNLOCK and OPEN_CHEST, so this legitimate native subcase cannot pass its current post-state contract. Treat as a source-confirmed parity mismatch, not a runtime reproduction.

No client source was changed. Add client/Worker proof that distinguishes successful open/unlock from a cursed-key distraction outcome, preserving exactly one authoritative result and ensuring the pre-effect request cannot be mistaken for a committed door/chest mutation.

## Round 19 - client sequenced-event fallback during pending native mutation

The MessageRouter sequenced-event allowlist deliberately falls back to a full RESYNC for unknown event types. It currently includes NATIVE_WORLD_MUTATION but does not include the Worker intermediate ACTION events WORLD_ACTION_RESOLVED, MOVE_INTENT_ACCEPTED or ITEM_PICKUP_INTENT_ACCEPTED. As a result, peers do not apply these as native scalar changes; they request an authoritative snapshot instead. This preserves fail-closed client behaviour.

However, this client fallback is not a room serialization mechanism. The server has already committed the ACTION receipt/event, sequence and worldTime before the native LEVEL_DATA commit. Until the post-state is persisted, a RESYNC can return the previous persisted world snapshot under the advanced room sequence. Another player's ACTION can still pass its own per-player lock and be accepted from that old world base. The client therefore avoids a guessed local state, but the server can still have two incompatible full-snapshot transactions pending.

Do not attempt to solve this only by adding the intermediate event names to the client allowlist. The safe fix must align server-side mutation serialization and the sequence/commit protocol first; then add the corresponding explicit client event contract or retain full-snapshot fallback with a sequence that unambiguously identifies the committed world.

## Round 23 - final action map and RemoteHero command path

The final producer inventory confirms that the central dispatcher is not the entire action surface: Item/EquipableItem, WndTradeItem/Shopkeeper, NativeItemActionPublisher, ArmorAbility and the dedicated life-state publishers produce additional action/mutation families. Correction: the production delegated COMBAT_REQUEST route does submit through Actor.submitNativeActorCommand(), which delegates to NativeActorCommandMailbox.submit(); the Round 23 direct-call search missed this wrapper. A focused facade regression now tests that wrapper. Treat mailbox/scheduler tests as infrastructure tests, not proof of an inbound playable command path for all RemoteHero actions. Direct combat request routing remains a separate supported path and must not be erased by this finding.

The protocol action metadata incorrectly labels USE_ABILITY as not emitted by Android even though the two restricted producers (Warrior Endure and Huntress Nature's Power) exist. WAIT remains without an Android producer. Correct the contract documentation to the exact whitelist and keep all other abilities/WAIT fail-closed until a matching native producer and validator contract exist.

## R23 corrective implementation checkpoint

The current dirty MessageRouter path rejects a delegated combat command unless its envelope sequence matches the last applied room sequence, then fences the queued Actor operation against changes to sequence, branch, level/depth, session generation and exact RemotePlayer/RemoteHero identity. The new Actor facade regression and the selected NativeActorCommandMailboxTest / NativeCombatRuntimeIntegrationTest classes passed after forced recompilation. No full Worker-to-Android two-peer integration or physical-device test is claimed.

