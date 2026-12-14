# 05 — Wire protocol, event sequencing and synchronization audit

**Audit pass:** 2026-12-06 / Round 1 (source inspection only)  
**State:** IN PROGRESS — no protocol traffic was captured from a live multi-device match.

## Contract surfaces inspected

- `protocol/schema.json`, `protocol/room-authority-contract-v1.json`, `protocol/action-data-contracts.json`.
- Core `NetworkMessage`, `MessageType`, `NetworkActionType`, `NetworkActionBridge`, `MessageRouter`, `MultiplayerManager`, `RoomAuthorityProtocol`.
- Worker `protocol/types.ts`, `protocol/message-admission.ts`, `match-room/messages.ts`, `actions.ts`, `snapshots.ts`, `world-state.ts`, `combat-state.ts`, and room lifecycle.

## Findings

### SYNC-P0-01 — Internet intent and post-native snapshot are separate messages

The current native Internet flow sends an ACTION envelope with action/data/Hero state, then publishes a `LEVEL_DATA` snapshot after native SPD has resolved the operation. Worker validation/transaction and event sequence bridge those messages. The protocol must bind them to the same request/action/actor/depth/branch/publisher term and reject detached or reordered pairs. Verify every action path; don't assume every producer sends both in every branch.

### SYNC-P0-02 — Local room authority protocol covers lifecycle, not gameplay commands

`RoomAuthorityProtocol` identifies room lifecycle client commands and authority outputs; ACTION/EVENT_BATCH/SNAPSHOT semantics are not currently integrated as a complete local peer command/commit route. This directly blocks the same gameplay contract on LAN.

### SYNC-P1-03 — Static protocol action vocabulary overstates producer coverage

Schema contains action enum values for MOVE, ATTACK, inventory, progression, `WAIT`, `USE_ABILITY`, etc. `action-data-contracts.json` currently marks both `WAIT` and `USE_ABILITY` as not emitted by Android, but that metadata is stale for `USE_ABILITY`: `ArmorAbility.use()` publishes a narrow action through `Hero.queueNativeWorldMutation()` for Warrior `Endure` and Huntress `NaturesPower`, and Worker `isValidNativeAbilityIntent` / `isValidNativeAbilityMutation` validate those native deltas. `WAIT` still has no production Android publisher or NetworkActionBridge mapping. Reconcile the metadata and prove the complete event/snapshot consumer path; other armor abilities remain fail-closed.

### SYNC-P1-04 — Event client path is typed but needs complete action parity

`MessageRouter` handles `EVENT_BATCH`, `SNAPSHOT`, ACTION_ACCEPTED, combat requests, ACK, resync, match end and room messages on a current-session render-thread route. Event-batch validation checks positive safe sequence and duplicate conflicts. It has several native application branches (player movement/combat/damage, Mob and life state, player departure, match end); a complete feature-by-feature matrix is still needed to prove every Worker event has a native client applier and every applied event preserves SPD semantics.

### SYNC-P1-05 — CHAT wire support has no consumer

Worker admission accepts CHAT, and Worker relays it, but client route drops CHAT. This is a declared/accepted wire feature without a user-facing client consumer.

### SYNC-P1-06 — Stable identity and local Actor identity must not be conflated

Protocol distinguishes server stable entity IDs from publisher-local SPD actor IDs. Every combat/event/snapshot mapping must use the stable identity to select the same entity across devices; local Actor IDs are never cross-device identity. Validate every spawn/death/respawn/floor-change/authority-handoff rebuild path.

### SYNC-P1-07 — Branch/depth support is narrower than a general SPD run

Reviewed Worker world validation constrains native snapshots to branch 0 and bounded depth/collection sizes. `SPDNativeRoomAuthorityPort.currentWorld()` also rejects nonzero branch. Record this as an explicit current product boundary; implement broader branch/sublevel support only with dedicated schema, native serializer and tests.

## Required protocol invariants for implementation

1. Sender identity derives from authenticated session, never client frame senderId.
2. Every mutation carries stable player/entity/request identity and the exact expected world version.
3. A requestId is bound to canonical request fingerprint; same ID/same request replays receipt without reapplying; same ID/different request rejects.
4. Every committed world mutation advances exactly one well-defined sequence (or an explicitly documented multi-event transaction); failed pre-commit mutation advances none.
5. Snapshot/event ordering and publisher-term change are deterministic; consumers reject stale epochs/sequence, detect gaps and resync.
6. Native operation semantics stay with SPD; Worker validation and persistence must not silently become an alternate gameplay simulator.
7. Recipient-filtered snapshots/events cannot leak competitive private state; this is not currently fully solved for static maps (Phase18-B deferred scope).
8. Payload caps, schema version, enum parity and per-action strict validation match across Java and Worker.

## Remaining review

Build a producer -> serializer -> admission -> handler -> validator -> transaction -> event -> router -> native applier matrix for every message type and action; inspect all message types' route disposition; validate fragmented frames, JSON boundaries, sequence overflow, event replay retention, snapshot diff/complete semantics, request correlation, stale callbacks, multiple publishers and actual lost/reordered network behavior. No live-wire test was run.


## Verified authoritative NATIVE_WORLD_MUTATION recovery path

This path exists in source and should not be described as an absent client applier:

1. Worker `actions.ts` commits the accepted native mutation, increments `currentSequence`, writes a `NATIVE_WORLD_MUTATION` event in the SQLite transaction and preflights the complete snapshot before commit. Post-commit delivery is separate from rollback.
2. Android `MessageRouter` treats `NATIVE_WORLD_MUTATION` as a signal to resync rather than replay inventory/quickslot/heap changes as partial deltas.
3. `MultiplayerManager.requestResync()` sends a typed RESYNC frame with the last and rejected sequence and coalesces duplicate requests for the same rejected sequence.
4. Worker `messages.ts` admits RESYNC only on the authenticated live session and replies directly to that socket with `buildSnapshotMessage(..., recipientPlayerId)`. `snapshots.ts` returns the canonical full snapshot at `currentSequence`; competitive modes build recipient-filtered player/world state.
5. Android `MessageRouter.handleSnapshotMessage()` validates mode, match result and full level schema (all authoritative arrays + native metadata bundle), deserializes the native state, calls `WorldSnapshot.restoreWorld()`, applies match/readiness state and only then calls `markSnapshotApplied(snapshot.sequence)`. A rejected/incomplete snapshot triggers another RESYNC instead of marking it applied.
6. Existing server integration test `lifelink-death.integration.test.ts` — `characterizes RESYNC as a full SNAPSHOT response rather than incremental EVENT_BATCH` — asserts that RESYNC returns SNAPSHOT at current sequence with replay events.

**Remaining acceptance:** verify for every `NATIVE_WORLD_MUTATION` subtype that the post-commit event reaches each correct member, each receiver issues at most one useful resync, the recipient-scoped snapshot contains the intended native state and no private competitive state, the returned sequence clears the pending resync, and no delivery/order race leaves a client permanently behind. Source shows the mechanism; this audit did not execute that test or a live multi-client action.

## Native ACTION producer / Worker / event / client coverage pass

The checked-in `protocol/action-data-contracts.json` contains 23 action contracts. A first call-graph comparison confirms this is not one universal producer route:

| Producer family | Actions / behavior | Source route | Audit conclusion |
|---|---|---|---|
| `NetworkActionBridge` + `MultiplayerActionDispatcher` | MOVE, ATTACK, PICKUP, OPEN_CHEST, BUY, INTERACT, UNLOCK, LVL_TRANSITION, MINE, ALCHEMY | `NetworkActionBridge` maps ten native `HeroAction` families; Dispatcher provides special handling and action publishing | Declared producer mapping exists; still needs branch-by-branch native-effect and recipient proof |
| Inventory mutation publishers | DROP, THROW, EQUIP, UNEQUIP, USE_ITEM | `Item`, `EquipableItem`, `NativeItemActionPublisher`, Hero publication | Specialized publishers bypass part of the generic Bridge; verify each serialization/stack/quantity branch |
| Shop publishers | BUY, SELL, BUYBACK | `WndTradeItem`, `Shopkeeper` | Multiple specialized entry points; preserve pricing, buyback identity and economy invariants |
| Native combat/AI | ATTACK, SYNC_PLAYER_COMBAT, SYNC_MOB_STATE, SYNC_HERO_STATE, REVIVE | `Hero`, `Mob`, `SpiritBow`, `NativeHeroBuffTickPublisher` | Multi-authority combat path; independently validate actor ownership, stable IDs, cost, death, collateral deltas and publisher recovery |
| Native world mutation | OPEN_CHEST, item/equipment/economy, restricted `USE_ABILITY` | `Hero.queueNativeWorldMutation()` plus per-feature producer | This path publishes native pre/post state and Worker commit metadata; `USE_ABILITY` code supports only Warrior `Endure` and Huntress `NaturesPower`; contract metadata incorrectly has no producer files/status |
| WAIT | Worker accepts a WAIT branch and creates `PLAYER_WAITED` result | No native Wait HeroAction, no Bridge mapping, no production publisher | Declared Worker-only action; fail-closed/unused by the Android client |

Worker source has explicit action branches for MOVE, ATTACK, PICKUP, DROP, THROW, EQUIP/UNEQUIP, OPEN_CHEST, BUY/BUYBACK/SELL, INTERACT, UNLOCK, LVL_TRANSITION, MINE, ALCHEMY, USE_ITEM, USE_ABILITY, WAIT and separate SYNC/REVIVE contracts. The list above is not sufficient to prove a complete game action: it says where code is declared, not that every native user path emits the right envelope or that every receiver applies the resulting world.

### Event support mismatch and snapshot fallback

Worker `actions.ts` emits (among others) `MOVE_INTENT_ACCEPTED`, `PLAYER_WAITED`, `WORLD_ACTION_RESOLVED` and `ITEM_PICKUP_INTENT_ACCEPTED`. Android `MessageRouter.isSupportedSequencedEvent()` currently does not list those names. When an event arrives with a sequence it cannot apply, `handleEventBatchMessage()` requests `RESYNC` rather than attempting a partial mutation. The authenticated Worker RESYNC response is a complete `SNAPSHOT`, and the client marks the sequence applied only after successfully restoring that snapshot. This is a safe fallback against unhandled state deltas, but it can make common actions trigger a full-world snapshot on each receiving peer. Measure frequency, snapshot bytes, resend/coalescing, fan-out, recovery time and memory/CPU under busy multi-player play before deciding which event families deserve a deterministic native scalar applier. Do not replace the safe fallback with optimistic partial application.

### FOV/sequence behavior

`MatchRoomBase.broadcastWithFOV()` examines every disclosed coordinate and typed target; for PvP/Deathmatch it sends either the real event or an opaque `EVENT_SKIPPED` receipt so hidden information is not disclosed while the recipient sequence remains contiguous. The action author is excluded from the second event copy because it already receives the correlated action response. This is a useful security/correctness foundation, but needs recipient/mode integration proof, especially when an event references multiple cells, secondary Mob deltas, heaps or a removed lethal Mob.

### Transaction boundary

`actions.ts` wraps native action processing in `transactionSync`, defers socket/peer/broadcast side effects until after the SQL commit, restores in-memory sequence/worldTime/gameStatus checkpoints if the transaction fails, and prebuilds the resulting snapshot inside the transaction as a rollback gate. Delivery errors after commit are swallowed so a committed mutation is not reported as rejected; recovery is through reconnect/RESYNC. Verify deferred peer/room message queues, no side effects leak on rollback, exact request ACK semantics and post-commit delivery retry. This proves a mature Worker transaction pattern; it does not prove end-to-end gameplay on LAN/Bluetooth or physical devices.

## Round 3 — Local room command allowlist and CHAT disposition

`RoomAuthorityProtocol.isClientCommand()` allows only CREATE_ROOM, JOIN_ROOM, HERO_SELECT, READY, MATCH_START and LEAVE. Legacy ACTION/LEVEL_DATA/LEVEL_READY and CHAT are deliberately not local LAN commands until their native/typed contracts are integrated. `isAuthorityDelivery()` includes room state, player changes, READY, publisher change, SNAPSHOT, ACTION_ACCEPTED, EVENT_BATCH, ACK, ERROR and MATCH_END. Thus the local LAN control-plane has authenticated recipient-scoped message envelopes but has no typed gameplay action ingress or chat. Internet Worker currently relays CHAT independently; keep that asymmetry explicit until the shared contract and safe chat payload bounds exist.

## Round 4 — mode policy enforcement, native turns and ranged Hero target contract

### Existing Worker native PvP gate

The Worker handles `targetType === PLAYER` only when the mode target policy is `FREE_FOR_ALL`. Before it reserves the defender for authority execution it requires a valid request ID; both attacker/defender player rows; distinct IDs; both `ALIVE`; positive HP; membership in room lifecycle; stored durable Hero states; client-reported attacker and defender pre-states matching the trusted state; and row HP/HT/position consistency. It then reserves a single pending combat lock and forwards the native intent to the defender's active socket. This is a source-confirmed server-side gate; no live traffic or TypeScript test execution was done in the audit.

### Client-vs-server policy gap

Java `RoomAuthorityRules` exposes mode metadata only. `NativeCombatAuthorityPolicy` decides publication eligibility (local attacker or authority-simulated RemoteHero, target Mob/remote player/local player) but does not itself enforce Co-op/Survival prohibition. `Hero.canAttack()` similarly has no room mode guard in its inspected body. The server rejects PLAYER-target combat outside FFA, but the client should prevent prohibited native effects before optimistic state/UI changes. Acceptance must include rejection without temporary health loss or uncommitted client state in Co-op/Survival.

### Unknown/unsupported event behavior is deliberately fail-closed

A complete snapshot restore is not the only route; sequenced event consumers require exact sequence and known event type. Unrecognized result types trigger RESYNC, and only a successfully restored complete snapshot advances the applied sequence. Keep this path as a safety fallback until dedicated native client appliers are proven.

## Round 5 — protocol-level death/respawn rules

- The Worker `REVIVE` admission distinction is strong: Co-op unblessed Ankh requires `COOP_DUNGEON + DEAD + durable unblessed Ankh`; Deathmatch respawn requires `DEATHMATCH + RESPAWNING + hp=0 + exact pending private respawnId`. PvP and Survival do not allow either exception and stay spectator/eliminated.
- `MessageRouter` consumes private `ownRespawnId` only from the recipient's Deathmatch SNAPSHOT and invokes native local respawn. It must not leak to another player. Accepted `PLAYER_REVIVED` restores the full native Hero bundle and clears the ticket.
- Invalid local `UNBLESSED_ANKH` revival in PvP/Survival generates an ERROR and generic RESYNC; the user-facing native resurrection window is not pre-gated by the server life state. Preserve the server rejection and fix the client presentation/state machine.
- Competitive match end uses a sequenced `MATCH_END` and Manager validates the result JSON; client UI currently only exposes Survival result presentation. Verify winner/loser score/result delivery and one-time display for PvP/Deathmatch when adding their UI.

## Round 6 — transition event correlation, timeout and abort semantics

The `LEVEL_TRANSITION` and `LEVEL_TRANSITION_ABORTED` event types are in the client's supported sequenced event whitelist. A transition payload validates fromDepth/destination depth, transition type/target type/branch/stairs position. `LEVEL_TRANSITION_ABORTED` is delivered with one new sequence; clients clear local pending, invalidate old level publication and, if already on destination, return via SPD native loader to source. RESYNC is requested for malformed/inconsistent source/destination states. The current barrier requires the exact original publisher to supply the destination; a different publisher cannot silently take over mid-transition.

The action event sequence is advanced at transition intent. Subsequent destination LevelData / LevelReady do not appear to create a separate world-event sequence; complete destination snapshot carries the current accepted sequence. The dedicated `nativeWorldTurnCounter` is separate and should not increment merely because the floor changes. Assert this behavior in the end-to-end floor scenario and on abort/retry.

No real matchroom integration test was found for the full barrier. Existing `server/src/index.test.ts` exercises pure floor transition validators, and `life-state.test.ts` exercises Co-op revival and member/ALIVE proof, but the Durable Object SQLite test runner has no identified full client/publisher transition round trip in the inspected test sources.

## Round 15 - Worker event coverage, RESYNC fallback and native mutation ordering

### Event producer/consumer classification

The Android `MessageRouter` has an explicit sequenced-event whitelist. It handles `EVENT_SKIPPED` as a sequence receipt and applies supported events such as `PLAYER_MOVED`, `PLAYER_ATTACKED`, `CHAR_DAMAGED`, `PLAYER_DAMAGED`, `PLAYER_REVIVED`, `HERO_BUFF_TICKED`, `NATIVE_WORLD_MUTATION`, `ITEM_PICKED_UP`, `CHEST_OPENED`, `LEVEL_TRANSITION`, `LEVEL_TRANSITION_ABORTED`, `MATCH_END` and `PLAYER_LEFT`. Worker action paths also emit `MOVE_INTENT_ACCEPTED`, `PLAYER_WAITED`, `WORLD_ACTION_RESOLVED` and `ITEM_PICKUP_INTENT_ACCEPTED`, which are not in the client sequenced-event whitelist.

The sender path is not exempt: `ACTION_ACCEPTED` passes through `isValidSequencedEventAction`; an unsupported event/action pair requests `RESYNC` instead of applying the acknowledgement. For other recipients, `EVENT_BATCH` uses `isSupportedSequencedEvent`; an unknown event requests `RESYNC` and stops applying that batch. `NATIVE_WORLD_MUTATION` is named in the whitelist but intentionally uses the same full-SNAPSHOT fallback rather than a partial native-state applier. These are fail-closed convergence decisions, not silent event drops. They make several normal accepted action families pay a complete snapshot cost on sender and/or peers, so event support needs a deliberate event-by-event matrix and measured byte/latency impact before optimizing.

### Two-message native mutation commit window

A native world mutation is a two-step protocol. `ACTION` is validated and committed in a `transactionSync`: it writes the request/event and advances `currentSequence`, creates a `nativeMutationPending:<playerId>` lock for actions selected by `requiresNativeMutationSnapshot`, sends `ACTION_ACCEPTED` to its sender and broadcasts the event to other peers. The originating client then sends a `LEVEL_DATA` payload tagged `nativeWorldMutation=true`, carrying the exact accepted request/action and a complete post-mutation Level/Hero snapshot. Worker validates that snapshot against the previous persisted level, `processed_actions`, trusted Hero state, the matching per-player lock, and the exact allowed native delta, then commits it, removes the lock, advances sequence again, ACKs the source and broadcasts the committed full Snapshot to peers.

`RESYNC` is handled immediately in `messages.ts`: it builds and sends a full Snapshot at `currentSequence`. The snapshot's sequence reflects the latest accepted event sequence, while its Level data is read from the persisted current Level snapshot. There is no visible wait/defer on `nativeMutationPending:*` before this response. Therefore a peer that sees the first ACTION event before the source's follow-up LEVEL_DATA may request RESYNC and receive a Snapshot whose sequence includes the accepted intent while its persisted Level still reflects the preceding committed state. The later post-state commit is sent as a newer Snapshot, but the interim sequence/state pair needs explicit ordering proof.

### Per-player lock does not prove room-wide serialization

The `nativeMutationPending` key is scoped by player ID. ACTION admission reads only the current sender's lock; `requiresNativeMutationSnapshot` covers UNLOCK/MINE/OPEN_CHEST/PICKUP/DROP/EQUIP/UNEQUIP/BUY/BUYBACK/SELL/USE_ITEM/THROW/ALCHEMY/USE_ABILITY, and does not create a single room-wide lock. `handleLevelData` also admits `nativeWorldMutation=true` from a non-level-publisher when its mutation/action proof passes. This is intentional for player-owned item/Hero mutations, but it means the source alone does not prove that two different players cannot have overlapping native mutation windows against the same shared Level snapshot. The LevelData validator will compare a later upload against the then-current persisted Level and can reject a stale competing post-state, but the user-visible rollback/resync and no-partial-commit behavior across that interleaving is not proven.

**Classification:** unknown event types fail closed through full Snapshot; native mutation has an explicit ACTION -> post-state LevelData transaction boundary, but RESYNC and different-player mutation interleaving have a source-visible ordering question. Treat the possible stale Snapshot and competing post-state as P1 integration-test candidates, not runtime-confirmed defects.

### Required proof

Add a deterministic two-client Durable Object test with controlled message order: client A submits a snapshot-backed ACTION; client B receives EVENT_BATCH and sends RESYNC before A's LEVEL_DATA; assert the returned Snapshot sequence and Level/Hero contents are mutually consistent, and that B cannot commit a world mutation derived from the stale view. Then test A/B competing snapshot-backed mutations in both LevelData arrival orders, verify exactly one valid world state/sequence wins or both are serialized according to an explicit contract, and verify the loser receives a recoverable error plus a current Snapshot with no partial SQL/Level/Hero state. Add a table for every Worker event -> sender ACTION_ACCEPTED handling -> peer EVENT_BATCH apply/skip/resync -> post-state snapshot, and measure full-Snapshot bytes/requests under repeated WAIT/MOVE/USE_ITEM/ALCHEMY actions. No Round 15 tests or builds were executed.

## Round 16 - INTERACT action identity and post-state commit gap

The Worker accepts INTERACT against any living Mob at the adjacent target position; the accepted WORLD_ACTION_RESOLVED payload binds the position but not the stable Mob entityId/class. A later LEVEL_DATA validates the submitted full snapshot against the current saved Level and allows only the Mob at the target position to change serializedBundle while requiring its visible HP/position/state/AI/target/Buff fields to remain unchanged. The handler persists that opaque bundle into the trusted Mob row. The accepted action therefore lacks an explicit entity-bound mutation contract for the native object being interacted with.

The Hero half of the same mutation accepts changed notesBundle and questStateBundle as opaque strings. These fields are size/type-checked but not semantically tied to the accepted target, quest prerequisites or a typed progression result. The existing helper test deliberately asserts that updated-notes and updated-quest values are accepted when inventory/economy remain equal.

Unlike UNLOCK/MINE/OPEN_CHEST and the other snapshot-backed mutation families, INTERACT is not covered by requiresNativeMutationSnapshot; tests assert false. There is no per-player nativeMutationPending lock guarding the interval after ACTION acceptance and before the post-state LevelData. A peer RESYNC or a missing/rejected LevelData can therefore race with an accepted event without the same explicit pending barrier documented in Round 15.

**Required contract:** include target entityId and trusted native class in the accepted action evidence; make Worker validate a typed, class-specific state delta; make quest/notes updates depend on server-verified prerequisites; and classify INTERACT explicitly as either (a) a non-mutating event with no submitted state changes, or (b) a snapshot-backed transaction with lock, expiry, rejection cleanup, sequence and peer-resync semantics. Add action -> EVENT_BATCH -> peer RESYNC -> missing/rejected/delayed LEVEL_DATA permutations, plus two-player interactions against separate and shared Mob targets. No integration test was run.

Correction from the Round16 client rejection-path check: MultiplayerManager treats an ERROR for an ACTION whose action is INTERACT as a rejected world action and requests RESYNC. It also inspects a rejected LEVEL_DATA request; when its submitted snapshot is marked nativeWorldMutation=true, it requests RESYNC. Therefore an explicit Worker rejection of the action or of its post-state has a source-visible recovery request and should not be described as a silent permanent divergence. This does not supply the missing server pending lock or a deadline for a post-state that never arrives: the outstanding question is the accepted-action / missing-or-delayed-LevelData window, plus multi-client sequence ordering. CrystalSpire and GnollGeomancer resolve their native effects in sprite callbacks before calling Hero.spendAndNext, which advances Hero.next and publishes the queued INTERACT snapshot; their HP/state changes are therefore included in the submitted post-state when those callbacks complete.

## Round 17 - OPEN_CHEST accepted-intent / commit-payload mismatch

The OPEN_CHEST wire contract is internally inconsistent at the Worker dispatch boundary. The client sends heapId and heapType in the native mutation details and the post-state proof expects a server-owned claimed_chest_instances reservation tied to the same request. But the generic world-action branch runs first and emits only the generic WORLD_ACTION_RESOLVED fields. It does not reserve the chest, and its accepted payload is missing the two values that the LevelData proof requires. The later specialized branch that would reserve and echo those fields is shadowed by the earlier accepted generic branch.

Sequence-wise, this is ACTION_ACCEPTED plus action event, followed by a native LEVEL_DATA post-state that must prove a matching claim. That proof necessarily fails because the claim and accepted identity fields are missing; Worker returns ERROR and the Android client requests RESYNC. The pending native-mutation lock is cleared on the rejected post-state. So the current protocol fails closed and recovers to the authoritative snapshot, but it does not deliver a successful chest-open transaction.

The required protocol fix is a single authoritative OPEN_CHEST route: accepted request, stable heap ID/type, claim row, pending lock, post-state proof, claim cleanup, sequence and event fan-out must be correlated by the same request ID. Add two-client integration coverage for accepted action -> exact chest post-state -> peer Snapshot, duplicate contention, rejection and retry. Also model the cursed-key distraction as a typed failed/no-mutation result rather than presenting it as a successful open whose later snapshot is rejected.

## Round 18 - request replay and item-claim proof

The ACTION receipt protocol binds request ID to authenticated player and canonical payload fingerprint. On an exact retry it returns the stored result and original sequence, with no second event, worldTime increment or gameplay mutation. The production ACTION transaction commits the accepted receipt, claims, event and sequence together and defers external sends until commit. DO integration tests prove rollback/replay behaviour across object eviction for representative actions.

For inventory claims, the same request ID must own the claim row and then present the matching accepted action proof during LEVEL_DATA. Success removes only the claim row owned by that player/request in the same transaction that persists the resulting complete level snapshot and increments the native mutation sequence. Failure cleans only the matching claim and the matching player's mutation lock. The helper-level contention test proves reservation policy in isolation, but no complete two-client DO claim -> native post-state -> peer snapshot path was found for PICKUP/BUY/SELL/BUYBACK. This is a proof gap, not an observed claim bypass.

## Round 19 - per-player lock versus room-global snapshot commit

The protocol has two durable transitions per native world action: ACTION acceptance (sequence/worldTime/event/processed_actions) and later LEVEL_DATA acceptance (full level snapshot, hero state, claims/lock cleanup, second sequence and NATIVE_WORLD_MUTATION event). The pending lock is per player, so it does not serialize the shared room across players. INTERACT is omitted from requiresNativeMutationSnapshot and bypasses even that per-player lock while still using native snapshot validation.

Because LEVEL_DATA replaces the complete persisted room snapshot and compares against the currently stored snapshot, two players can both receive accepted ACTION receipts based on the same base before either native post-state commits. The first snapshot commit advances room state; the second older snapshot may be rejected as an unrelated delta. Both ACTION acceptances already advanced sequence/worldTime. The rejected world mutation does not undo its earlier action time/event. No room reservation or merge/queue is present.

The client resyncs on unsupported intermediate events WORLD_ACTION_RESOLVED, MOVE_INTENT_ACCEPTED and ITEM_PICKUP_INTENT_ACCEPTED. That is fail-closed, but RESYNC can expose the old persisted map at an ACTION-advanced sequence while native state is pending; it does not close the server-side acceptance window.

Required invariant: at most one unresolved native full-world mutation per room, or every mutation is a versioned, mergeable delta. The reservation and LEVEL_DATA proof must bind the base snapshot/version. Block or queue other players (including INTERACT) until commit, abort or deterministic conflict response. RESYNC must not imply an uncommitted map change is committed. A SQLite transaction around each individual message does not solve the gap between messages.

## Round 21 - event privacy and untrusted FOV metadata

The competitive event path correctly replaces hidden sequenced events with an EVENT_SKIPPED receipt so a current recipient can advance its sequence without receiving the concealed action payload. The Android router commits this marker only when the sequence is contiguous and requests RESYNC otherwise. Competitive reconnect does not replay raw historical event rows because historical per-recipient visibility is not stored; it sends a filtered authoritative recipient snapshot instead.

However, those protections depend on the Worker's current FOV radius. The radius comes from levelSnapshot.viewDistance, which the incoming snapshot validator does not constrain and the snapshot persistence path stores unchanged. The FOV routine accepts publisher-provided radii up to 64 before LOS. An untrusted publisher can therefore widen the visibility decision that guards both event bodies and per-recipient snapshot objects. Treat viewDistance as authorization-relevant metadata: derive/validate it server-side and bind the permitted value to the level/difficulty contract before it reaches event fan-out. Test both EVENT_SKIPPED and full recipient snapshots against tampered radius values.

## Round 22 - disconnect does not produce a sequenced competitive leave

Co-op/Survival voluntary in-match LEAVE emits a durable PLAYER_LEFT event, advances the room sequence, and checks the terminal condition in the transaction. Active Arena/Deathmatch LEAVE is rejected instead. Unexpected socket close publishes presence/room-state notifications, but retains the player as ALIVE and does not create a sequenced competitive forfeit/elimination event. Since Arena result resolution consumes ALIVE state rather than connection status, clients have no authoritative event that resolves the offline participant.

A future reconnect-grace/forfeit policy must be a durable protocol event with stable player identity, deadline/outcome, sequence, match-result idempotence and client handling. Presence notifications alone must not silently imply player elimination. Deathmatch score-limit result remains a separate outcome path.
## Round 23 - action metadata exactness

The current action metadata reports USE_ABILITY as not emitted by Android, while the source has exactly two restricted Android mutation producers: Warrior Endure and Huntress Nature's Power. WAIT remains not emitted. Fix the metadata to describe the restricted capability exactly; do not broaden Worker or MessageRouter allowlists. The same audit distinguishes the tested RemoteHero scheduler/mailbox infrastructure from an actual production submit() ingress, which was not found in main source.

## Round 26 - ingress/rate and replay-retention contract

Worker rejects malformed/unknown envelopes, enforces protocol 1.0.0, session attachment/current token and connected state, text-only frames and a 16 MiB inbound frame cap. No application-level rate limiter or explicit per-session invalid-frame/action quota was found. Event replay is capped to 200 recent rows, with separate protected LifeLink proof rows. Durable processed-action receipts and Mob reward-claim proofs have no identified retention policy. Set a protocol retention horizon and throttling/cleanup rules without deleting evidence while a mutation, replay, reconnect or LifeLink validator still depends on it.