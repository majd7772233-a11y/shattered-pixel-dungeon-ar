# 04 — Cloudflare Worker and backend audit

**Audit pass:** 2026-12-06 / Round 1 (source inspection only)  
**State:** IN PROGRESS — no live Worker or production room was contacted.

## Source path inspected

- `server/src/worker.ts`, `server/src/index.ts`, `server/src/match-room/index.ts`, `messages.ts`, `lifecycle.ts`, `actions.ts`, `base.ts`, `persistence.ts`, `snapshots.ts`, `combat.ts`, `mode-rules.ts`, validators and `server/wrangler.jsonc`.
- `server/src/protocol/message-admission.ts`, `server/src/protocol/types.ts`, action-data contract and room authority contract fixtures.

## Observed backend design

- `worker.ts` routes `/room/{roomCode}/...` to `MATCH_ROOM` Durable Object named by room code. Root response is a small API descriptor.
- `MatchRoom.fetch` enforces WebSocket upgrade, requires durable transactional session support, rejects a session token in URL, validates Bearer syntax and player ID shape, supports token-authenticated reconnect and rotates credentials in a transaction. It attaches the accepted socket before credential rotation and protects against stale socket closure / replaced sessions.
- `MatchRoomMessages.webSocketMessage` validates the socket attachment, accepts string frames only, applies a UTF-8 frame byte cap, JSON parses and validates protocol version/message shape/type, verifies current session token and connected flag against SQL, replaces untrusted senderId with socket identity, then checks mode/membership/status before dispatch.
- Worker supports room lifecycle messages, ACTION, LEVEL_DATA/READY, PING, RESYNC, CHAT, RECONNECT, READY/LEAVE. ACTION path uses native game-state validators and `transactionSync` to couple state updates, idempotency data, events and sequence changes before outbound delivery.
- Base retains a bounded 200-event replay window while preserving additional LifeLink validation rows. Persistence includes versioned database migrations and processed-action fingerprint columns; DO SQLite integration runner exists.
- Mode rules cover Co-op, PvP Arena, Deathmatch and Survival. Snapshot filters and life/respawn/score routines exist on the server for several competitive/survival rules.

## Findings and risks to carry forward

### SRV-P0-01 — Worker validation is not authoritative SPD simulation

The selected client Level Publisher runs real SPD and publishes the post-action native snapshot; Worker validates and commits it. This gives a validated publisher-snapshot authority model, not a dedicated server running Java SPD. Competitive static-map privacy and trusted simulation are explicitly deferred after Phase 22 by existing Phase 18-B. Keep this boundary precise and don't overstate anti-cheat/trust guarantees.

### SRV-P0-02 — Worker/local authority implementations are separate

Internet uses the Durable Object; LAN uses in-process `LocalRoomAuthority`. The two must share observable lifecycle/action/recipient/sequence semantics but cannot be treated as the same running backend. Bluetooth presently has no room binding. Cross-transport authority parity is a key implementation gate.

### SRV-P1-03 — Rate, abuse and resource limits require a complete pass

Message-size validation and numerous bounded snapshot/array fields are visible. This round did not establish comprehensive application-level rate limits for PING, CHAT, reconnect, room creation/join, invalid auth, and expensive ACTION validation. Search each route and runtime/platform quotas before deciding exactly what is missing; then implement explicit per-identity/per-room controls where required. Do not call this a confirmed exploitable vulnerability based on the current partial inspection.

### SRV-P1-04 — Room routing boundary needs path/identity review

`worker.ts` uses the third path component (or `DEFAULT_ROOM`) to select a Durable Object. Audit route depth, encoding, room-code grammar/case normalization, malformed paths and abuse of the default room. This is an audit item, not a confirmed vulnerability.

### SRV-P1-05 — Server CHAT is unsupported in the client product

CHAT is accepted and broadcast by Worker but `MessageRouter` doesn't display it. Message admission and client feature surface are asymmetric.

### SRV-P1-06 — Recovery behavior is mode-dependent

Publisher handoff and life-state recovery contain Co-op/Survival conditions. PvP/Deathmatch recovery and competitive room owner departure have different semantics, and must be verified with the concrete server code and tests rather than generalized from Co-op.

### SRV-P1-07 — Deployment/runtime proof remains absent in this pass

`wrangler.jsonc` binds a SQLite-backed Durable Object and declares migration v1; app persistence also has its own schema migrations. Deployment workflow installs Worker secret and deploys after build/tests. This review did not inspect a live deployment or verify production Worker version, secret presence, migrations, origin/endpoint, runtime flags, quotas or observability.

## Remaining review

Complete rate/abuse/CPU/storage limits, message schemas and validator branch matrix, all transaction boundaries/side-effect queues, room expiry/alarm cleanup, multi-room behavior, migration upgrade/downgrade behavior, SQL transaction rollback paths, DO eviction/restart, snapshot-recipient privacy, publisher election for all modes, durable reconnect, secrets/log redaction, Cloudflare runtime limit compatibility, Worker deployment configuration and live service evidence in Phase 22.


## Additional provider/platform finding

`BluetoothTransport.MAX_BLUETOOTH_PLAYERS=2`; `AndroidBluetoothProvider` retains one active BluetoothSocket, closes the BluetoothServerSocket once a peer is accepted and starts its read loop on that peer. `AndroidLauncher` is the only production provider registration found. The project builds Android, Desktop and iOS modules, but only Android currently has a concrete Bluetooth provider registration. Manifest declares BLUETOOTH/BLUETOOTH_ADMIN (max API30), BLUETOOTH_CONNECT, BLUETOOTH_SCAN (`neverForLocation`), BLUETOOTH_ADVERTISE, and FINE_LOCATION through API30; current provider invokes Android runtime API permission gates. Physical Android acceptance is still not performed.


## Resource limits, room alarms and operational controls (Round 2)

### Limits confirmed in source

- Inbound WebSocket frames must be text and are bounded to `ANDROID_MAX_WEBSOCKET_MESSAGE_BYTES = 16 * 1024 * 1024`; `MAX_SERVER_SNAPSHOT_BYTES` is 15.5 MiB, reserving 512 KiB below the Android client cap. Oversized message frames return `MESSAGE_TOO_LARGE`.
- Some action handlers additionally cap `heroStateJson` at 200,000 characters.
- Worker event replay window is 200 events; LifeLink damage events have a separate retained per-player limit of 513.
- Native combat reservations document a 15-second stale-reservation expiry.
- A pending floor transition uses Durable Object alarm with a 30-second readiness deadline; an alarm aborts the transition as `DESTINATION_NOT_READY`.
- The message handler verifies the attachment's current durable `session_token` and `connected=1` on every frame, derives senderId from the attachment, enforces room membership for non-lifecycle messages, rejects actions unless the match is PLAYING and rejects mutation after ENDED.
- `transactionSync` protects native mutation persistence; outbound delivery is intentionally after commit. MATCH_END cleanup deletes pending combat/attacker/target/respawn/native-mutation reservations inside the terminal transaction.

### P1 audit item — no application-level request rate gate observed in the inspected handlers

The inspected WebSocket admission code enforces authentication, type/version/JSON, sender identity, room membership, session activity and a 16 MiB frame cap. I did not find a per-player/per-room request rate limiter for PING, CHAT, RESYNC, reconnect attempts, invalid-message bursts or expensive ACTION validation in the inspected handler path. This is **a bounded source-search finding, not proof that Cloudflare edge/runtime quotas are absent**. Phase 21-C.7 must inventory provider-enforced quotas separately from app-level controls, then define per-player/per-room rates, burst budgets, backoff and abuse logging where required; ensure a malicious authenticated player cannot monopolize a room with repeated RESYNC/full-snapshot or oversized-but-under-limit frames.

### P1 audit item — current Durable Object alarm is transition-specific, not general idle-room cleanup

`MatchRoom.alarm()` currently handles `transitionPending` and aborts it after 30 seconds; `actions.ts` schedules that alarm for pending transition. Source search did not find an idle/empty room TTL alarm or general stale room/member pruning path in the Worker room modules. This needs a deliberate lifecycle policy: when an abandoned room becomes expired, how long disconnected members and room codes persist, which sockets/state/claims/events are removed, and what a late reconnect sees. Do not infer cleanup from Durable Object eviction; persistent SQLite storage survives object eviction.

### Remaining operational audit

Verify actual Cloudflare deployment-level rate/CPU/subrequest/storage limits, alarm lifecycle, concurrent socket caps, room creation abuse, CHAT-specific text length/content controls, repeated PING/RESYNC cost, 16 MiB ceiling behavior in Android, DB growth/retained events, idle room expiration and safe cleanup. No live production quota or deployed Worker version was checked in this pass.

## Round 3 — CHAT relay is not a complete application feature

`messages.ts` admits CHAT as a generic inbound envelope and, after current-session/membership checks, calls `broadcastToRoomMembers(msg)` for lifecycle rooms. The handler path does not perform a CHAT-specific text schema, UTF-8 character/byte bound, normalization, moderation or per-member send budget in the inspected branch; the only immediately applicable bound is the generic 16 MiB frame ceiling. `MessageRouter` intentionally ignores CHAT and no client chat UI exists. This is not proof of a remote exploit, but it is a clear product-contract and abuse-control gap: define a narrow chat message and strict limits/rate before allowing the relay to be exposed to players.

## Round 5 — mode-specific native death, revival and terminal-result gate

Worker pre-dispatch `modeLifeGate` permits unblessed-Ankh `REVIVE` only when `gameMode === COOP_DUNGEON`, member row is `DEAD`, and durable Hero bundle has an unblessed Ankh. Deathmatch `REVIVE` is admitted only for state `RESPAWNING`, hp 0 and a matching private unconsumed `respawnId`. PvP and Survival unblessed Ankh requests are rejected: the generic gate requires a live player, and only the Co-op ankh exception / Deathmatch private ticket bypasses the gate. The deeper action branch also sets `ankhReviveAdmission` only for Co-op.

PvP `recordCompetitiveDeath()` changes a real lethal transition to SPECTATOR; Deathmatch to RESPAWNING and issues a grant. Survival `resolveSurvivalDeath()` changes ALIVE/positive HP to SPECTATOR and never issues respawn. Co-op life state uses HP/HT and Ankh count to distinguish DEAD (resurrection still possible) vs terminal SPECTATOR.

`GameScene`/`Hero` native death UI is not mode-aware: `Hero.die()` looks for Ankh before the multiplayer early return, and both it and GameScene create/re-entry can show `WndResurrect` for an unblessed Ankh without checking mode. The eventual Worker error triggers generic RESYNC. Thus the server rule is correct/fail-closed, but the client briefly presents an impossible revive action and executes native InterlevelScene RESURRECT before being corrected. Add mode-aware pre-presentation admission and tests; do not weaken the Worker life gate.

`WndSurvivalResult` is the only match-end UI found and only SURVIVAL may claim presentation. PVP_ARENA/DEATHMATCH terminal results are validated/applied in Manager but no result window/scoreboard UI callsite was found. A dedicated spectator experience was also not found; only lobby status labels and dead sprite/local native death UI exist in the inspected source. Add a real spectator/result UX rather than merely setting HP/state fields.

## Round 6 — finalizer transaction boundary and transition integration evidence

`tryFinalizeLevelTransition()` is invoked after the LevelData transaction has ended (actions.ts after transactionSync) and directly from `handleLevelReady()`. The finalizer has no enclosing `transactionSync` in its source. It writes durable depth, Survival maxDepth, all player position/HP/HT/state, each per-player Hero JSON, pending barrier deletion, readiness deletion and alarm deletion sequentially, while setting in-memory `currentDepth` partway through. This needs one explicit SQL transaction plus post-commit in-memory/broadcast phase and injected rollback tests. Do not assume the fact that its callers previously use `transactionSync` means the finalizer is within that transaction; the LevelData caller invokes after its closing `});` and LEVEL_READY is a separate message handler.

The pending transition is tied to `publisherId`; disconnect of that publisher aborts it before any replacement publisher can publish a different destination snapshot. A 30s alarm can abort the barrier. These are good safety invariants. However the abort mutation helper also needs transaction/fault-injection coverage because it deletes pending/ready rows, increments sequence/inserts the abort event and changes persisted world state.

### Round 6 transaction review caveat

The original transition-start `ACTION` and destination `LEVEL_DATA` validations/commits do use `transactionSync` in the Worker action path. Do not conflate those operations with the separate finalizer. `tryFinalizeLevelTransition()` itself runs after `handleLevelData`'s `transactionSync` closure and runs directly after `handleLevelReady` writes the per-player ready row. The finalizer mutates `currentDepth`, depth metadata, Survival maxDepth, all player rows/Hero state rows and pending/ready/alarm metadata through sequential `.sql.exec()` calls with no visible surrounding `transactionSync`. This needs a dedicated transaction boundary and failure injection; this report identifies a partial-commit risk, not an observed production failure.

## Round 7 — competitive leave, disconnect and match-completion lifecycle

### Confirmed server behavior

- `MatchRoomBase.webSocketClose()` updates `players.connected=0` (and `ready=0` when lifecycle is enabled) only when the closing socket still owns the current session token. It does not change `players.state`, remove room membership, increment a life-state event, or invoke `checkMatchEndCondition()` for a lifecycle room. This is deliberate enough to preserve reconnection identity but has no competitive-specific grace/forfeit stage in the inspected method.
- Explicit `LEAVE` during an active match has a special transactional branch only for `COOP_DUNGEON` and `SURVIVAL`. That branch removes membership, writes state `LEFT`, inserts a sequenced `PLAYER_LEFT`, recalculates match end and transfers a Co-op publisher as required.
- For `PVP_ARENA` and `DEATHMATCH`, active-match `LEAVE` falls through to `MATCH_ALREADY_STARTED`; the lobby-only leave branch is unreachable because `gameStatus` isn't `LOBBY`. So a user cannot voluntarily retire their competitive member through the typed Worker LEAVE operation after match start.
- `resolveCompetitiveMatchResult(PVP_ARENA)` determines the winner by counting rows with state `ALIVE`; it does not take connected state as an input. `checkMatchEndCondition()` passes lifecycle room members including disconnected members and calls this pure resolver. A disconnected but still `ALIVE` player therefore remains in the alive set and can prevent `LAST_PLAYER_STANDING` / `ALL_PLAYERS_ELIMINATED` from resolving.
- `DEATHMATCH` ends only when a player's kills reach 10. A disconnected `ALIVE` member is not turned into a death/forfeit by socket close and cannot be targeted through an active target socket while offline, so the remaining players may have no way to resolve the match if the disconnected player was still alive and the score limit is not reachable from other permitted actions.
- No general idle-room TTL, member session grace deadline, competitive disconnect alarm, forfeit event or disconnected-player elimination policy was found in the inspected Worker room modules. Existing 30-second alarm is scoped to pending floor transition; 15-second reservations are combat reservation expiry, not player disconnect grace.

### Why this is a product correctness issue, not an argument for instant forfeits

A temporary Wi-Fi/mobile switch or Android background suspension should not instantly award a win to the connected opponent. The missing policy is a bounded, mode-aware recovery contract: preserve the current stable player identity for a defined grace window, allow exactly one authenticated reconnect/resume to the same player and native snapshot, then transition to a durable terminal forfeit/elimination if that deadline expires. PvP should score/win deterministically after grace; Deathmatch must specify whether a timed-out player forfeits, respawns as inactive/non-targetable, or the match is suspended. Host/publisher authority must not be inferred from a disconnected socket, and reconnect after forfeiture must not restore a live competitive actor.

### Client-side affordance

`WndMultiplayerLobby` displays Leave only in the lobby and hides the lobby once SessionState is PLAYING. No in-game competitive pause/leave/forfeit confirmation surface was found in the inspected Core UI. Leaving the app or losing its socket therefore becomes an implicit network disconnect rather than an explicit mode-aware player action. If explicit exit is offered, it should clearly describe the forfeit result; if not offered, OS/app disconnect still requires grace/timeout behavior.

**Priority:** P0 for competitive-mode acceptance. **Owning stages:** 21-C.5 (mode-specific lifecycle/winner rules), 21-C.7 (grace, credential and deadline authority), 21-C.8 (player-facing connection/forfeit state), 21-C.9 (multi-client disconnect/return acceptance). Preserve legitimate short reconnects; never count a temporary network drop as an immediate loss.

## Round 16 - Worker INTERACT target admission and untyped state commit

The ACTION branch for UNLOCK/MINE/INTERACT/OPEN_CHEST delegates INTERACT to isValidNativeWorldActionIntent. That validator requires an adjacent target tile and a living Mob at targetPos with a string entityId, but does not constrain the target's native class or an explicit interaction capability. The emitted WORLD_ACTION_RESOLVED payload contains playerId, actionType, depth, from, targetPos and targetTerrain; it does not carry the target's stable entityId/class as an accepted-action binding.

The subsequent native world mutation validator compares the old/new Mob lists by stable entityId and protects visible identity, position, HP/HT, state, defense/speed, cooldown, targeting, enemySeen/alerted and Buff fields. It nevertheless permits serializedBundle to differ for the Mob at targetPos. The LevelData handler then adopts the submitted serializedBundle into the previous trusted Mob row while retaining the previous row's other metadata. General snapshot validation bounds the opaque bundle and, when reward metadata is present, checks its class-name self-consistency with the submitted bundle; it does not verify that the changed bundle is a permitted transition for the trusted previous Mob class/state. This leaves class-specific serialized fields outside the server's semantic delta contract.

Hero notes/quest state has the same opaque trust issue: the generic Hero validator checks only string type/length for notesBundle and questStateBundle. The INTERACT inventory helper intentionally permits these two fields to change while guarding inventory/economy/quickslots/combat fields, and handleLevelData copies the reported notes/quest values into the merged trusted Hero state. No server-side quest prerequisite or transition validator was found in the INTERACT branch.

Finally, requiresNativeMutationSnapshot("INTERACT") is false (the test suite explicitly asserts it), so the action is outside the pending native-mutation lock protocol. The ACTION/event sequence can therefore be accepted without the per-player post-state barrier used by snapshot-backed mutation families. Whether a missing/rejected INTERACT LevelData produces a durable client-visible inconsistency requires deterministic integration coverage.

**Classification:** source-confirmed broad Mob admission, opaque Mob bundle adoption, unvalidated Hero notes/quest state adoption, and omission from the pending-mutation barrier. Do not infer that all ordinary interactions mutate data or that every non-no-op callback is accepted; the existing visible-state checks reject Mob HP/state changes. No Worker test/build/deployment was executed in this round.

Correction from the Round16 client rejection-path check: MultiplayerManager treats an ERROR for an ACTION whose action is INTERACT as a rejected world action and requests RESYNC. It also inspects a rejected LEVEL_DATA request; when its submitted snapshot is marked nativeWorldMutation=true, it requests RESYNC. Therefore an explicit Worker rejection of the action or of its post-state has a source-visible recovery request and should not be described as a silent permanent divergence. This does not supply the missing server pending lock or a deadline for a post-state that never arrives: the outstanding question is the accepted-action / missing-or-delayed-LevelData window, plus multi-client sequence ordering. CrystalSpire and GnollGeomancer resolve their native effects in sprite callbacks before calling Hero.spendAndNext, which advances Hero.next and publishes the queued INTERACT snapshot; their HP/state changes are therefore included in the submitted post-state when those callbacks complete.

## Round 17 - OPEN_CHEST ACTION branch shadowing

The ACTION handler has one ordered if/else-if dispatch chain. The early generic branch at the world-action handler accepts UNLOCK, MINE, INTERACT and OPEN_CHEST via isValidNativeWorldActionIntent. Its actionResultPayload is generic and omits the chest heap ID/type. The specialized OPEN_CHEST branch later in the same chain is unreachable whenever the generic branch accepts, which is the ordinary valid chest case.

That later branch is the only route that inserts/checks claimed_chest_instances and emits heapId/heapType in the accepted action payload. Yet the native LEVEL_DATA path requires the matching claim row to belong to the same player and action request, and requires acceptedPayload.heapId/heapType to match the client's nativeMutationDetails. Therefore the early generic branch's accepted result cannot satisfy the later commit proof. The server sends INVALID_NATIVE_WORLD_MUTATION, removes the matching mutation lock, and the client requests RESYNC. The initial ACTION is accepted, but OPEN_CHEST cannot reach a successful post-state commit via this branch ordering.

The generic world intent validator itself remains strict for chest admission (unique heap at target, allowed chest type, exact heapId/heapType, adjacency, depth/branch and bounded action cost). The defect is not a weak heap intent predicate; it is dispatch precedence that bypasses claim creation and the enriched accepted result.

UNLOCK/MINE source validation remains narrow. MINE sourceTerrain must match the trusted previous tile and the inventory/heap delta is constrained. UNLOCK permits only enumerated terrain transitions and key-count changes. However, Hero.onOperateComplete() can produce a cursed SkeletonKey distraction that modifies Hunger and time without opening the target, while isValidNativeWorldMutation insists Buff state is unchanged for UNLOCK/OPEN_CHEST. That no-open result is therefore expected to fail snapshot validation and trigger recovery; no runtime run was performed.

## Round 18 - item claims, inventory tree and shop authority

Source review confirms that stable item claims are keyed by depth, branch, heap ID and item ID, and reservation accepts only the exact existing owner/request retry. A conflicting player or request cannot take the same row. The Durable Object ACTION wrapper runs state changes, claim, processed-action receipt, event, sequence and worldTime inside one synchronous transaction, then defers WebSocket sends and broadcasts until commit. ACTION retries use canonical payload fingerprints and the stored authenticated player; replay returns the same accepted receipt/sequence, while a cross-player or altered-payload reuse of request ID is rejected.

The inventory tree sidecar is checked against parsed native Belongings and nested Bag contents. Every item is bound by stable ID, class, serialized bundle, container and equipment slot. The economy sidecar is matched to item rows and guards native total/unit values. Pickup/Buy additions must originate from the exact identified floor item; Drop/Throw conserve stable value; Buy checks exact shop stock and gold; Sell validates exact item/sellability/price and Shopkeeper buyback mutation; Buyback checks the exact Shopkeeper buyback entry and removes it only on the matching purchase. No source-level price/item forgery was confirmed here.

Coverage gap: claim contention currently has a FakeClaimSql/helper test in index.test.ts. The SQLite DO integration suite covers schema migration/recovery and ACTION rollback/replay/eviction, but the inspected files do not cover one actual PICKUP/BUY/SELL/BUYBACK request through claim reservation, LEVEL_DATA commit and peer Snapshot. Add that full DO path; do not weaken any existing validator.

## Round 19 - per-player mutation lock and full-snapshot concurrency

The ACTION lock key is nativeMutationPending:<playerId>; admission checks only the current player's key. LEVEL_DATA accepts native world mutations from a non-publisher when the request receipt and per-player lock match, then validates and replaces the complete persisted level snapshot. There is no room-wide lock or snapshot base-version queue. A second player can therefore have a world ACTION accepted while the first player's native LEVEL_DATA is pending. The first full snapshot committed changes the comparison base, so the other full snapshot built from the older state can be rejected even though its ACTION event, sequence and worldTime have already committed.

INTERACT is admitted and has a post-state validator but is absent from requiresNativeMutationSnapshot. It has no pending lock at all. The same-player lock therefore does not serialize every snapshot-producing action either. Source-derived risk; not reproduced with two live clients. Fix with a room-scoped sequencer or base-versioned merge protocol and include INTERACT.

## Round 20 - session fencing and close handling

The upgrade path uses Bearer credentials rather than URL tokens, validates token syntax and player identity, rotates the durable session token transactionally, and attaches the resulting authenticated identity to the socket. Inbound messages compare attachment token with the current durable row and require the row to remain connected. The close handler returns early for a stale attachment token, preventing an old socket from disconnecting a replacement session. Publisher handoff has additional transactional checks for a current publisher, connected ALIVE candidates with matching live socket tokens, a complete preserved level snapshot and a valid Hero bundle.

No new authentication/authorization defect was established in this pass. The missing evidence is a DO-level stale-close ordering matrix and concurrent reconnect/rotation race. Keep current token checks; add tests rather than weakening identity fences.

## Round 21 - trusted competitive visibility radius

hasCompleteNativeLevelSnapshot() does not constrain the top-level viewDistance field. The LEVEL_DATA admission path validates with this helper and stores the accepted snapshot JSON. Later isCompetitiveCellVisible() reads that stored field and accepts values 1..64, then applies its line-of-sight predicate. Native source values inspected range from the ordinary 8, Darkness reductions and boss reductions to the Tengu arena's 12. A publisher can therefore submit viewDistance:64 through the currently accepted snapshot path and widen the Worker FOV radius used for PvP/Deathmatch event disclosure.

This is a source-confirmed trust-boundary gap, not a runtime exploit reproduction. Validate the field at snapshot admission using trusted game-mode/level policy or derive it server-side. A generic serializer cap of 64 is not an authorization policy. Preserve known native level values; add DO coverage for normal, Darkness and Tengu values plus tampered 13/64, and assert the persisted field and emitted recipient events use only the authoritative radius.

## Round 22 - competitive room state on disconnect

webSocketClose marks the authenticated player disconnected and broadcasts ordinary lifecycle notifications, but it does not convert competitive ALIVE state to LEFT/SPECTATOR, schedule a competitive expiry, or call the match-end resolver. The in-match LEAVE branch only applies to Co-op/Survival; active PvP/Deathmatch LEAVE is rejected. projectRoomStatus() only adds the SUSPENDED/RECOVERING state machine for Co-op/Survival, not competitive rooms. resolveCompetitiveMatchResult() counts all ALIVE Arena rows regardless of connected, so the disconnect remains a live terminal participant.

Choose an explicit durable policy before implementation: timed reconnect grace and reactivation, timed forfeiture, or room-wide competitive suspension. Keep Deathmatch kill-limit semantics separate. Timeout, reconnect, owner/publisher departure, terminal result and duplicate callback handling must be one idempotent durable transition.
## Round 26 - ingress limits, durable table retention and idle-room policy

Worker message admission validates a text WebSocket frame, 16 MiB maximum UTF-8 frame size, protocol version, message type, envelope fields and JSON payload, then checks authenticated attachment identity against the durable current token and connected state. No application-level per-session rate limiter, action throttle or invalid-frame budget was found in the inspected source. The checked-in wrangler.jsonc declares only the Durable Object binding and SQLite migration; it contains no scheduled cleanup/cron or rate-limit binding. External account-level platform controls are not part of this repository evidence.

The event table is not wholly unbounded: persistEventLogState retains the newest 200 normal replay events and separately protects LifeLink validation evidence (up to 513 recent CHAR_DAMAGED rows per sender since that sender's latest HERO_BUFF_TICKED boundary, plus latest boundary rows). processed_actions has durable replay receipts and a created_at column, but no production delete/compaction path was found. native_mob_reward_claims similarly has no delete path. claimed_item_instances and claimed_chest_instances have two-minute stale-row cleanup statements that run opportunistically during relevant action handling, not from a scheduled sweeper. Player rows become LEFT/disconnected and are not deleted. The only alarm handler is a 30-second pending-floor-transition timeout; no idle/empty room TTL or general orphan-room cleanup was found. Explicit final lobby LEAVE can mark the room logically CLOSED, but logical closure does not itself prove stored SQLite rows are deleted.

Classification: source-confirmed resource governance gap, not a measured exhaustion or exploit. Define safe replay/idempotency retention, keep reward receipts long enough to prevent duplicate Mob reward, apply per-session/action rate limits that preserve legitimate actor bursts, and implement durable idle-room cleanup with fake-clock/eviction tests.