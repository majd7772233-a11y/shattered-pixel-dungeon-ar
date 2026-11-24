# Phase 18-B - Competitive life, scoring, visibility and match resolution

**Status: IN PROGRESS - implementation and local automated checks are advancing; parent Phase 18 remains OPEN.**

**Repository checkpoint:** `majd7772233-a11y/shattered-pixel-dungeon-ar`, permitted branch `multiplayer-framework-core-14118577486727081892`.
**Last committed baseline:** `0d3807a16e58befe9c604199ed6d4c38e7e0024c`. The terminal-state gate, MATCH_END cleanup expansion, actual WebSocketPair lethal/REVIVE tests, Native SPD Headless source set, CI workflow update and evidence changes are local and uncommitted on the same permitted branch. No push, exact-head CI, PR, merge or deployment is claimed.

## Scope carried from the roadmap

Phase 18-B implements the selected free-for-all PvP Arena and Deathmatch rules without replacing SPD's native Java combat calculations. Native Java remains responsible for attack/damage outcomes; the Worker validates correlated native results, records competitive life/score transitions, filters disclosure and persists terminal match state. PvP player-target attacks are delegated to the target client as the native combat authority and return through `SYNC_PLAYER_COMBAT`; direct Level-Publisher Mob attacks use the native publisher path. Survival remains Phase 19. Team assignment remains unsupported because the durable player row has no team identity.

## Implemented in the current worktree

### Life transitions and score accounting

- `server/src/match-room/competitive-life.ts` defines one transition predicate: only a trusted `ALIVE` player with positive previous HP moving to zero HP can be counted as a competitive death. Deathmatch becomes `RESPAWNING`; PvP Arena becomes `SPECTATOR`. Repeated/already-terminal transitions do not count again.
- `MatchRoomSnapshots.recordCompetitiveDeath()` is wired into the live native lethal paths covered here: delegated PvP combat (including retaliation on the attacker), delegated Mob retaliation, direct Level-Publisher Mob attacks (including lethal retaliation), Mob-to-player damage and native Poison/environment damage. FFA player-target attacks are routed to the target client as combat authority and return through `SYNC_PLAYER_COMBAT`; the direct player-target `ATTACK` fallback is not the normal FFA producer. Only validated player-vs-player lethal combat names a killer; Mob/environment deaths do not invent one.
- Competitive deaths increment durable `players.deaths`; a validated opponent increments `players.kills` and `players.score`. Noncompetitive legacy death accounting remains separately gated to avoid double counting.
- Deathmatch's ten-kill limit and deterministic result ordering are centralized: score descending, kills descending, deaths ascending, stable player ID. PvP ends when one `ALIVE` player remains; simultaneous elimination is a draw.

### Deathmatch native respawn and one-use authorization

- The server issues a UUID grant bound to player, current depth and lethal event sequence in Durable Object `room_meta` under `pendingRespawn:<playerId>`.
- A full `SNAPSHOT` exposes `ownRespawnId` only to its authenticated owner. The token is not copied to other players' snapshots.
- Android selects a native cell with `Level.randomRespawnCell`, captures the original Hero snapshot, restores full HP through `Hero.live()` and sends the existing `REVIVE` action with `revivalKind=DEATHMATCH_RESPAWN` and the exact grant.
- The Worker checks mode, `RESPAWNING`/HP zero, depth/sequence-bound grant, native before/after Hero state, full HP/HT, unchanged Ankh counters, valid/free destination and Buff state. It preserves trusted cooldown, inventory/economy and run progress; even a legacy prior Hero row without `runProgressBundle` cannot import that field or any other run-scoped field from the client. A regression forges inventory, gold, quickslots, item economy, keys, knowledge bundles, cooldown and run progress and verifies that persisted state remains server-owned. This strict merge applies only to Deathmatch respawn (and the existing blessed-Ankh contract); the unblessed-Ankh path retains its native LostBackpack inventory transition. The grant is consumed in the same transaction as the accepted Hero state and `PLAYER_REVIVED` event. Wrong, stale, reused or mismatched grants reject.
- The publisher-authoritative `SYNC_HERO_STATE` Poison/LifeLink environmental-death path now has a paired Co-op/Deathmatch integration case: Co-op retains its prior terminal state, while Deathmatch records the environmental death once, moves the player to `RESPAWNING`, issues a depth/sequence-bound grant and requests the owner-only respawn snapshot.
- Separate lethal MatchRoom fixtures cover Mob retaliation against a player after a delegated SpiritArrow result, publisher-authoritative Mob-to-player damage, and a direct native Mob `ATTACK` executed by the Level Publisher whose retaliation kills that publisher. The direct case verifies one `RESPAWNING` death, one private grant, `ownRespawnId` only in the owner snapshot, no grant in the other participant snapshot, and exact-once replay. These Mob/environment deaths do not award a player kill.
- The client applies accepted `PLAYER_REVIVED` in both `ACTION_ACCEPTED` and sequenced `EVENT_BATCH` paths. Rejection restores the optimistic Hero to its dead baseline. Reconnect retries the original immutable envelope/request ID while the server grant is still pending.

**Real Durable Object environmental-death coverage:** Two real Workers Durable Object SQLite regressions exercise accepted native MOVE world mutations whose resulting Hero HP is zero. Deathmatch commits RESPAWNING, increments deaths exactly once, persists a depth/sequence-bound grant and sends its UUID only in the matching owner snapshot; the other player receives no grant. PvP Arena commits SPECTATOR, issues no respawn grant, persists LAST_PLAYER_STANDING with the surviving player as winner, and emits ordered NATIVE_WORLD_MUTATION then MATCH_END events to both sessions. The Deathmatch LEVEL_DATA regression also forces a real SQLite tile-insert failure after competitive death accounting and respawn-grant creation. It verifies rollback restores the player to ALIVE with the prior HP/position/death count, removes the uncommitted grant and event, preserves the old level snapshot and sequence, then accepts the same request after the trigger is removed. A third real-Workers regression dispatches a complete ACTION/REVIVE envelope through the Durable Object WebSocket handler and session attachment. It verifies the one-use grant is consumed with the ALIVE Hero update and a single PLAYER_REVIVED event; a forced event-insert failure rolls the player, grant, processed action and sequence back, the same envelope then commits successfully, and a duplicate replay remains idempotent. These tests exercise the actual Durable Object WebSocket handler and SQLite transaction; they do not claim a physical two-device run.

### Competitive visibility

- `SPDLevelSnapshot` carries native `Level.viewDistance`. `isCompetitiveCellVisible()` combines that circular view radius with server tile line-of-sight.
- PvP/Deathmatch snapshots are built separately for each authenticated recipient. Players, Mobs and dynamic entities outside that recipient's visible cells are filtered; the recipient's own player row remains available.
- Competitive event fan-out first verifies the recipient socket's durable `session_token` against the current player row; stale or tokenless sockets receive no event and no sequence-skip marker. Current sessions then validate every known source, attacker, target, movement/destination, collateral-Mob and loot-heap coordinate against native radius + LOS. Missing/invalid recipient position or malformed embedded coordinates fail closed; a current authenticated participant with an invalid FOV origin receives only an opaque sequence-skip row. Historical event replay is not reused as a competitive FOV stream; reconnect uses a recipient-filtered snapshot.
- Every competitive disclosure path is fenced by a live database session: the socket `sessionToken` must match the player row and `connected = 1` for event fan-out, snapshot fan-out, committed `LEVEL_DATA`, connected-player roster and lifecycle snapshot delivery.
- Two concurrency layers are covered: (1) simultaneous initial PvP `ATTACK` requests contend for one target lock, forwarding one `COMBAT_REQUEST` and rejecting the second with `NATIVE_COMBAT_ALREADY_PENDING`; (2) two independent lethal PvP authority results are submitted together with each attacker one kill below the limit. Durable Object serialization commits the first result that reaches the kill limit, writes one `MATCH_END`, then rejects the queued result with `MATCH_ALREADY_ENDED` without a second death/score/event. A separate publisher-handoff regression delivers a delayed result through the old socket and reuses the cancelled request through the successor socket; both are rejected without state or sequence changes. Stale/tokenless sockets also cannot receive events, skipped-sequence markers or private snapshots, and are excluded from the remote-player roster. Lifecycle/connection/floor-transition snapshot-size preflights build a separate full snapshot for each current authenticated recipient before commit, preventing an under-sized SERVER snapshot from bypassing the serialized-byte ceiling. Regression tests cover stale/tokenless sockets, token-current-but-disconnected sockets, ticket ownership, hidden attacker/collateral positions, reconnect grant redelivery, live roster filtering and per-recipient preflight.
- Co-op retains its shared snapshot broadcast path. Per-recipient snapshot generation is limited to PvP Arena and Deathmatch.

### Authoritative client mode binding (2026-11-24)

- Android no longer trusts its local default COOP_DUNGEON when joining a server-owned competitive room. The first supported mode from lifecycle-v1 ROOM_STATE, MATCH_START, a complete SNAPSHOT, or a valid server MATCH_END result resolves the client mode for that session.
- Once resolved, a conflicting mode is rejected; unsupported or missing lifecycle-v1 mode data fails closed. setGameMode cannot silently override an already-resolved server mode, and a separate session clears the resolution fence.
- MATCH_END validation accepts the server's expected mode before local mode resolution, then binds that mode only when the sequenced result is committed. Both direct MATCH_END and EVENT_BATCH paths use the same mode-aware validation/application contract. Snapshot matchResult is validated against the containing snapshot's server-authored mode.
- Regressions cover default-Co-op clients joining PvP/Deathmatch, missing/unsupported/conflicting room modes, separate-session reset, MATCH_START, complete native snapshot restoration and invalid snapshot-mode admission, plus PvP results routed through direct MATCH_END and EVENT_BATCH. Hero.java, Mob.java and WorldSnapshot.java remain untouched.

### Terminal-state immutability and pending-work cleanup

- A single message-admission gate rejects ACTION, LEVEL_DATA, LEVEL_READY and MATCH_START once the persisted match status is ENDED, returning MATCH_ALREADY_ENDED before any world mutation. PING, terminal RESYNC Snapshot recovery, other read-only recovery and exit paths remain available.
- The same MATCH_END SQLite transaction removes pendingCombat tickets, pendingCombatAttacker and pendingCombatTarget locks, pendingRespawn grants and nativeMutationPending reservations. If the result/event transaction rolls back, reservations and player/sequence state roll back together.
- Regressions verify all four mutation message types reject after end without changing player/meta/event/sequence state; PING remains available, and RESYNC after MATCH_END returns a full SNAPSHOT with the persisted sequence and matchResult. The four-client real WebSocketPair lethal-result test additionally sends LEVEL_DATA and LEVEL_READY after MATCH_END and confirms both are rejected while the persisted result and sequence remain unchanged.

### Durable match result

- The Worker resolves terminal results from persisted score rows, stores the complete result as `room_meta.matchResult`, writes one sequenced `MATCH_END` event and changes room status in the existing action transaction.
- The terminal guard prevents a later action/replay from writing another result. Transaction failure restores the in-memory sequence/status checkpoint along with SQLite rollback.

## Local verification completed

| Check | Result |
|---|---:|
| `cd server && npm run build` | PASS |
| `cd server && npm test` | PASS - 481/481 Vitest tests across 9 files plus protocol/schema/routing/payload guards |
| Focused competitive + MatchRoom integration | PASS - 130/130 (11 pure policy + 119 MatchRoom integration) |
| Real Workers Durable Object SQLite | PASS - 26/26; actual three-client target-lock, four-client simultaneous MATCH_END, and authenticated WebSocketPair REVIVE rollback/retry/replay/grant-contention tests |
| `gradlew.bat test :core:headlessTest assembleDebug --no-daemon --rerun-tasks` with local Android SDK env | PASS - `BUILD SUCCESSFUL`, 60/60 tasks executed; Core JVM 261/261 across 24 XML reports and original-SPD Headless 2/2 in one additional XML report; 263 total tests / 0 failures / 0 errors / 0 skipped; `NativeCombatRuntimeIntegrationTest` 91/91; `MultiplayerReconnectLifecycleTest` 26/26; Debug APK 35,268,168 bytes; SHA-256 `7143C1844E7748DD1491DEC2D5B527AD659D724DE0D15283F28924DF3DCFA443`. |
The isolated `:core:headlessTest` suite is now part of both local verification and `.github/workflows/multiplayer-ci.yml`. Its 2/2 tests start the original SPD engine with libGDX Headless, load the real core assets, generate the real 30x30 SewerLevel and Mob/transition roster, assert Hero/Mobs are registered in the original Actor scheduler, and prove identical seeds reproduce terrain and initial Mob roster. This is a local native-generation/scheduler-registration proof, not a deployed multi-room simulation service or a verified actor-tick host.

The real SQLite suite prints expected constructor exception logs for cases that deliberately restore corrupt/incomplete durable rooms; the test suite itself exits successfully at 26/26. Coverage includes Deathmatch score tie-break and one MATCH_END across eviction, private respawn-grant rollback and one-use consume through an actual WebSocketPair, target-lock race through three real clients, simultaneous lethal-result race through four real clients, post-end LEVEL_DATA/LEVEL_READY rejection, plus native MOVE environmental-death commits in Deathmatch and PvP Arena with their distinct life-state/grant/terminal-event semantics.

## Remaining work before Phase 18-B acceptance

1. Finish the residual producer/race audit for secondary-retaliation and self-death combinations beyond the covered Mob, Poison/LifeLink, attacker-only PvP retaliation, FFA player-target authority and simultaneous mutual-elimination paths. Cross-ticket tests already prove a misrouted result cannot mutate an independent Mob/player pair and a fresh-UUID completion without a matching pending ticket is rejected.
2. Add an independent multi-client WebSocketPair publisher-authority handoff race. The deterministic stale publisher completion, successor socket, rebase, reconnect and ticket-isolation behaviors are already covered by MatchRoom/SQLite integration tests; this item is additional network-level acceptance.
3. Resolve full static-map confidentiality architecturally. Current competitive snapshots still disclose tiles, transitions, visited/mapped positions, nativeLevelMetadataBundle and the shared seed. The elected Level Publisher is a participating player and needs the full native world for SPD scheduler/AI/pathfinding/mutations. The local Headless test proves native generation can run without graphics, but does not provide a trusted, isolated, long-running room simulation service. A non-player SPD simulation authority and recipient-private map protocol are required.
4. Re-run the exact final source HEAD through hosted CI after committing. Do not push while the production deploy workflow would be triggered without an explicitly approved deployment plan.

## Explicit boundaries

- PvP server-side elimination/action restriction is implemented; a polished spectator camera/follow UI is not claimed and belongs with the multiplayer UX work where applicable.
- No new protocol message or scoring API was added. Respawn uses existing `REVIVE`; `ownRespawnId` and `matchResult` are optional recipient-filtered `SNAPSHOT` fields.
- No production Worker live room/WebSocket smoke test was run in this slice.
- Static dungeon terrain, transition positions, native metadata and generation seed are not participant-private. The current player-elected Level Publisher is an omniscient participant; full competitive fog of war requires moving native SPD simulation/authority to a trusted non-player service. Do not describe current FOV as full map secrecy.
- No Android app launch, emulator, ADB, Bluetooth, LAN/Wi-Fi or physical two-device gameplay test was run. User-reserved hardware/network acceptance remains Phase 23.
- `Hero.java`, `Mob.java` and `WorldSnapshot.java` remain untouched.
