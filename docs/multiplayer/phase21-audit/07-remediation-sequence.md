# 07 — Remediation order and dependency register

**Audit pass:** 2026-12-06 / Round 1. This is a proposed work order based on inspected source; implementation has not started.

## Single ordered path

| Order | Stage | Main dependency | Completion proof |
|---:|---|---|---|
| 1 | 21-C.0 Audit baseline | Existing Phases 1–23 docs + source tree | All domain reports + transport/mode/action truth table + finding IDs |
| 2 | 21-C.1 Native command ingress, Actor scheduler and transactional MOVE | 21-C.0; 11-E/11-F evidence | Real mailbox submit caller, native execution, exact sequence/event, rollback injection |
| 3 | 21-C.2 Internet/WebSocket complete match | 21-C.1 + Phases 13/14/17–20 | Independent two-client Worker/DO end-to-end scenarios per action family |
| 4 | 21-C.3 LAN complete match | 21-C.1/21-C.2 shared contract + Phase15 | Real host and multiple peers, local room auth, native actions, recipient fan-out and loss recovery |
| 5 | 21-C.4 Bluetooth complete match | Common native/session contracts + Phase16 | Multi-peer RFCOMM room and full native match, permission and failure lifecycle |
| 6 | 21-C.5 Cross-transport mode parity | 21-C.1–21-C.4 + Phases17–19 | Each of twelve transport × mode cells tested at min/max capacity |
| 7 | 21-C.6 Full gameplay feature/state matrix | 21-C.1–21-C.5 + Phases5–12 | Every declared/advertised action has native producer, validator, event/applier, rollback and tests |
| 8 | 21-C.7 Authority/security/recovery | All preceding gameplay paths + Phase18-B defer | Replay/epoch/session/sequence/limits/rollback/restart/recipient privacy proof |
| 9 | 21-C.8 UX/platform behavior | All supported capability cells + Phases20–21 | Every UI state reflects real capability; render, locale, accessibility and lifecycle proof |
| 10 | 21-C.9 Integration proof package | 21-C.0–21-C.8 | Exact proof matrix and reusable two-client/device scenario plan |
| 11 | Phase22 | All implementation and test phases | Exact-head CI + deployed Worker/service preflight |
| 12 | Phase23 | Phase22 | User-led physical two-or-more-device playthroughs across all required transports/modes |

## Findings assigned to stages

- CR-P0-01 / CR-P0-02 / CR-P0-03 / CR-P1-04 / CR-P1-05 → 21-C.1.
- CR-P1-06 → 21-C.6.
- Transport/room gaps and local-vs-Internet authority → 21-C.2, 21-C.3, 21-C.4.
- Mode/capacity/native semantics → 21-C.5.
- UI false success, missing lobby/chat, picker and responsive review → 21-C.8.
- Worker trust model, rate/resource limits, request/session/room routing, mode-specific recovery and operational constraints → 21-C.7.
- Wire producer/validator/applier parity, sequence/replay/identity/branch limits → 21-C.6–21-C.7.
- Proof-level, test inventory and exact SHA/CI/deployment gaps → 21-C.9 and Phase22/23.

## Anti-randomness rules

1. One active implementation stage at a time. No jumping to a transport-only UI patch while the native command/transaction dependency is incomplete.
2. Before a stage, read its Roadmap scope, this audit's finding IDs and its Unlazy gate file. Inspect every exact CHECK command before asking for approval/running it.
3. Stage starts with current branch/HEAD/status and all protected paths checked. Preserve unrelated dirty changes.
4. No feature becomes enabled before the stage's exit gate passes. In particular no LAN Start, Bluetooth room start, PvP/Deathmatch/Survival local mode or MOVE action can be enabled by a presentation-only change.
5. Each implementation batch adds permanent English docs in the same code commit; tests/commands and exact output are recorded by SHA. Docs-only pin and exact-head CI remain separate where the existing project convention requires them.
6. No test or build success claim from historical records is copied to a new SHA. Exact-head CI and service deployment remain Phase22; physical device play remains Phase23.
7. New discovery is added to its owning finding, evidence report and Roadmap before coding. Scope changes update dependencies and acceptance tests first.

## Unresolved audit work before declaring 21-C.0 complete

Client: complete native action catalogue, Mob turn and buff state, inventory/item/ability branches, transitions and branch restrictions, every MessageRouter route and process lifecycle.  
LAN: actual production listener/authority wiring, recipient fan-out, connection identity, loss/recovery and mode selection.  
Bluetooth: full provider registration, multi-accept design, lifecycle, permission/API matrix and no-provider platform behavior.  
Server: every ACTION handler and validator, rate/abuse/resource controls, expiry/cleanup, Durable Object migration and snapshot privacy.  
UI: every screen/state and rendered English/Arabic, responsive and accessibility coverage.  
Verification: correlate all historic reports with exact code SHAs, inspect all CI/deploy workflow triggers and current device/service evidence.


## Additional findings assigned after Round 2

- Per-room/per-player rate and burst budgets, RESYNC/CHAT/PING/reconnect cost, Cloudflare edge/runtime quotas, and resource exhaustion controls -> 21-C.7.
- General idle/empty room TTL, stale player/member/claim/event retention, cleanup alarms and late reconnect semantics (current `alarm()` only expires a 30-second pending level transition) -> 21-C.7.
- Inbound frame 16 MiB / server snapshot 15.5 MiB / selected hero state 200k chars / 200 replay events / 513 retained LifeLink damage rows / 15-sec stale combat reservation / 30-sec floor-transition alarm need to be cross-checked against client capabilities, memory use and max roster -> 21-C.7 and 21-C.9.

## Round 3 — finding assignment

- LAN app-level resume/reconnect integration: credential protocol and authority tests exist, but no production caller wires `configureLocalLanGuestResumeCredential`; Manager retry is Internet-only and Android network callback measures Internet, not LAN. -> 21-C.3 (implement common state restoration and transport-specific reconnect without duplicating the crypto), 21-C.7 (authority epoch/credential lifetime), 21-C.9 (independent-client reconnect/process-recreation proof).
- LAN pregame scene chain: room confirmation -> HeroSelect -> confirmed class -> explicit `lan_gameplay_unavailable`; lobby tick belongs to GameScene and isn't reached. -> 21-C.3 (native playable start path), 21-C.8 (consistent Host/Guest UI state transitions and no false-success).
- CHAT relay / generic payload / no consumer: Worker broadcasts generic CHAT; LocalRoomAuthorityProtocol excludes CHAT; Android router intentionally ignores it. -> 21-C.7 (schema, per-member bounds/rate/abuse/privacy), 21-C.8 (client chat surface or hide feature), 21-C.9 (multi-peer load and moderation proof).
- Localization contract: HeroSelect LAN messages already exist in default+Arabic scenes resources but current Multiplayer resource test doesn't include HeroSelectScene/scenes bundles. -> 21-C.8 (add targeted parity/source lookup test and rendered Arabic/English review).
- Android availability callback is validated Internet, not local-network reachability. -> 21-C.3 (Wi-Fi/subnet/AP/host reachability states and IP refresh; actual physical checks remain Phase23).

## Round 4 — new dependency findings

- Shared actor authority / native Mob tick scheduling / turn counter and full native snapshot restoration -> 21-C.1 (Actor command and scheduler contract), 21-C.6 (all native actor state), 21-C.7 (sequence/epoch/cooldown/recovery parity).
- Remote ranged reach reads local Hero weapon from `Hero.canAttack()`; add per-Hero equipment targeting tests and correct implementation within 21-C.1 before RemoteHero command ingress can be enabled.
- Player-target policy in Java is metadata/publication only; Worker enforces FFA mode and membership/state before PVP authority delegation. Enforce the same mode at native client action boundary and test no optimistic side-effects for Co-op/Survival -> 21-C.5/21-C.6.
- `Char.attack()` visible-fight status uses local heroFOV; validate remote/competitive per-player presentation and information boundaries -> 21-C.8.
- Full snapshot accepted scope branch 0 / depth 1-100, native turn counter distinct from event sequence, native actor tick validation -> 21-C.6/21-C.7 and phase23 proof matrix.

## Round 5 — remediation assignment

- Mode-aware local death UI / Ankh eligibility; distinguish Co-op DEAD-with-Ankh from PvP/Survival SPECTATOR and Deathmatch private-ticket RESPAWNING -> 21-C.5 (mode lifecycle semantics), 21-C.6 (native death/revive state parity), 21-C.8 (no false revive modal / spectator UX).
- PvP/Deathmatch spectator state/user experience and continued match observation -> 21-C.5/21-C.8.
- Competitive terminal result display, one-time presentation, scores and return/replay flow -> 21-C.5/21-C.8, tested at 21-C.9.
- Retain current Worker modeLifeGate, Co-op-only ankh exception and Deathmatch private ticket; fix the client state machine instead of relaxing authority.

## Round 6 — transition remediation dependencies

- Guard ordinary-stair `sendAction()` nullable requestId exactly like the existing pit-fall branch; no local `InterlevelScene` transition until request has been queued and correlated, clear/restore local transition state on send failure -> 21-C.2 / 21-C.6.
- Make destination finalization atomic across room depth, Survival maxDepth, all player state/Hero rows, pending/ready cleanup, alarm and terminal result; keep in-memory currentDepth post-commit -> 21-C.7.
- Add failure injection after every finalizer DB mutation and test rollback across all tables/in-memory state -> 21-C.7/21-C.9.
- Build a real Durable Object SQLite multi-client transition integration harness for two or more clients, stairs, FALL, wrong publisher, missing/delayed LEVEL_READY, publisher disconnect, timeout, pending Ankh, replay, reconnect and post-commit snapshot fan-out -> 21-C.2/21-C.9.
- Make transition loading/readiness/retry/abort UI truthful; prevent actions on source or destination while barrier pending; test offline/slow peer and disconnected member catch-up -> 21-C.8.

## Round 7 — remediation dependency

- Add bounded competitive member disconnect grace/forfeit lifecycle: disconnect retains the same room identity only during a defined deadline; valid token reconnect before expiry rebinds one live socket and snapshot; expiry transactionally writes terminal state/score/event/result, revokes publisher/target eligibility and makes late reconnect fail. Separate PvP Arena and Deathmatch result policy -> 21-C.5 + 21-C.7.
- Align explicit Leave/Android exit with mode policy: lobby LEAVE remains reversible; active PvP/Deathmatch exit either sends a confirmed forfeit operation or is clearly prohibited with an understandable player-facing connection recovery state. Do not silently rely on `MATCH_ALREADY_STARTED` when the socket is already closing -> 21-C.8.
- Add tests for disconnect -> reconnect in grace, duplicated/new stale socket, reconnect after grace, simultaneous deaths/disconnects, all opponents offline, owner/publisher offline, result winner/draw/kill count, and reconnect while the final MATCH_END commits -> 21-C.9.

## Round 8 — Bluetooth remediation assignment

- Keep current RFCOMM probe separate from room lifecycle and maintain `supportsAuthoritativeRoom(BLUETOOTH) == false` until an authenticated Bluetooth room port exists -> 21-C.4.
- Design and implement a transport-neutral local room protocol adapter for Bluetooth or a complete Bluetooth-specific authority adapter, including host/session identity, authenticated CREATE/JOIN, roster/class/ready/start, recipient delivery, disconnect/resume and secure close. Reuse only proven LocalRoomAuthority contracts; do not copy LAN listener blindly -> 21-C.4/21-C.7.
- Replace the one-accepted-socket provider if advertising more than 2 total participants; otherwise explicitly constrain product UI/game modes to 2 and reject incompatible capacities before Host/Join -> 21-C.4/21-C.5.
- Implement provider adapters and capability gating per platform. Keep Bluetooth unavailable where no provider exists -> 21-C.4/21-C.8.
- Add Android RFCOMM integration tests for two devices, second-client rejection/acceptance, peer close/reconnect, malformed/oversize frames, pairing/permission/adapter off, discoverability expiry and background/foreground; only full authority and native gameplay tests can promote Bluetooth to a playable transport -> 21-C.9/Phase 23.

## Round 9 - LAN host authority lifetime and lifecycle remediation

- Define the product's host-loss policy before implementation. Current LocalRoomAuthority state is per-instance and in-memory; configureLocalLanHost constructs a fresh random authorityId and empty room maps. Either close the room as terminal on host-process loss and require a new invitation, or implement a durable, integrity-protected authority checkpoint plus a new authority epoch/election and stale-token fencing. Do not imply seamless host migration from the existing guest resume primitive. -> 21-C.3 / 21-C.7.
- Keep the current same-authority guest resume proof, but bind all future resume and replay grants to the expected authority identity/epoch. Add negative proof that old invitation/resume material cannot authenticate to a newly created empty authority, and positive proof only for the explicitly supported recovery policy. -> 21-C.7.
- Add explicit lifecycle handling: endSession already clears the host bootstrap and closes LANTransport; AndroidLauncher.onDestroy does not call endSession, and the current foreground callback retries InternetTransport only. Make host/guest teardown idempotent and implement an explicit LAN foreground/reconnect state or a truthful terminal state. Keep pause, Activity recreation and process death as distinct transitions. -> 21-C.3 / 21-C.8.
- Add independent host/guest process-boundary scenarios: background/foreground with socket retained/lost, Activity recreation, host process killed and relaunched, guest reconnect with stale invitation/resume credential, host exit, new room invitation and duplicate/stale socket. Record JVM proof separately from Android multi-device acceptance. -> 21-C.9 / Phase 23.

## Round 10 - local LAN membership expiry remediation

- Preserve the existing 24-hour guest resume credential policy, but make it part of a complete disconnected-member lifecycle. Today credential expiry only destroys the resume hash; it never removes the disconnected `Member`, while capacity and start checks still count/require that member. Define a bounded grace/expiry state, authoritative cleanup trigger, and exact transition for room roster, capacity, readiness, owner/publisher eligibility, recipient notification and any match result. Do not free a slot while a valid concurrent session or in-flight resume challenge still owns it. -> 21-C.3 / 21-C.7.
- Add deterministic fake-clock tests for disconnect -> successful resume before expiry -> rotated token; expiry -> stale token rejected -> member cleanup -> slot reclaimed -> replacement guest join; expiry while lobby vs active match; host attempts start with one expired member; concurrent resume at the deadline; and cleanup invoked by subsequent room operations. Assert no world turn is invented by cleanup. -> 21-C.9.

## Round 11 - actual LAN host-owner loss policy

- Separate guest level-publisher handoff from actual host-owner loss. The current `Role.HOST` disconnect closes the whole room before the later `commitPublisherDisconnect(ownerDisconnected, lobby, ...)` branch can run. Existing publisher-election tests use a guest publisher and do not prove host migration. Either explicitly close the room on host exit/process loss and require a new invitation, or design an authenticated host-role/owner transfer with authority epoch, snapshot-before-term ordering, stale-host fencing and durable membership policy. -> 21-C.3 / 21-C.7.
- Add a test whose disconnected principal is the actual `Role.HOST` while another authenticated guest remains in the lobby. Assert the selected close-or-transfer policy, new owner authority, listener and invitation behavior, snapshot ordering, and that the old host cannot reconnect with its old session. Also prove active-match host loss separately. -> 21-C.9 / Phase23.

## Round 12 - native action producer and UI-path parity remediation

- Implement one authoritative WAIT path before treating the current local Toolbar rest behavior as multiplayer-compatible. Publish the same before/after Hero state and world-turn ordering for the rest action, including talent-generated HoldFast/PatientStrike effects; ensure the guest attack pre-state equals Worker-trusted Hero state before a subsequent COMBAT_REQUEST. Alternatively keep WAIT disabled in Multiplayer until this is implemented. -> 21-C.1 / 21-C.6 / 21-C.7.
- Make item execution routing transport-independent and single-owner: a wrapped Food/Potion action must produce exactly one USE_ITEM commit, not both an inner `NativeItemUse` publish and an outer `NativeItemActionPublisher` publish. Apply the same feature/capability decision to WndUseItem, QuickSlotButton, Toolbar radial, InventoryPane middle-click and WndQuickBag. Either support a narrow READ/EQUIP/UNEQUIP/Purity/Stamina action on every UI route or reject it consistently before any local mutation. -> 21-C.6 / 21-C.8.
- Treat Alchemize as one atomic inventory operation. Its source scroll consumption and any `Talent.onScrollUsed` result must be included in the same accepted transaction as SELL or energy conversion; a failed/rejected sale or unsupported energize must not consume the Alchemize scroll. Until such a transaction exists, disable the full Alchemize action in Multiplayer before opening the item UI and preserve the scroll on every failure path. -> 21-C.6 / 21-C.8.
- Add deterministic integration tests for guest WAIT -> HoldFast/PatientStrike -> next guest ATTACK acceptance; every item action through every visible UI route with exactly one event; no local change on rejected action; Alchemize sale success/rejection and energize rejection preserving or atomically consuming the spell; same-cell press/trample/plant snapshot convergence; and two-client Hero/Level equality after shop, item, ability and world mutations. -> 21-C.9.

## Round 15 - event coverage, snapshot fallback and mutation serialization remediation

- Create a versioned Worker-event -> sender ACTION_ACCEPTED -> peer EVENT_BATCH -> Android apply/skip/RESYNC -> committed Snapshot matrix. Classify normal events that currently fall back to full resync (`MOVE_INTENT_ACCEPTED`, `PLAYER_WAITED`, `WORLD_ACTION_RESOLVED`, `ITEM_PICKUP_INTENT_ACCEPTED`) separately from deliberately skipped FOV receipts and deliberately full-snapshot `NATIVE_WORLD_MUTATION`. Add an Android applier only where it can prove exact native state/sequence deltas; otherwise retain safe Snapshot fallback and measure request/byte amplification. -> 21-C.2 / 21-C.6 / 21-C.9.
- Make the native mutation commit window explicit. Worker currently sends accepted event/sequence and opens `nativeMutationPending:<playerId>` before the client submits its full native post-state `LEVEL_DATA`; peers can respond with RESYNC during that window, and RESYNC immediately reads persisted Level state while using currentSequence. Add a defer/barrier/stale-snapshot policy or prove that the interim Snapshot cannot be mistaken for committed world state. -> 21-C.2 / 21-C.7.
- Decide whether snapshot-backed native world mutations are globally serialized against the shared Level or can safely commute by player. Current mutation locks are per-player and LevelData admits `nativeWorldMutation` from non-publishers; stale competing uploads are validated against the latest Level and may be rejected. Add a room-wide transaction/turn contract or deterministic concurrent action/post-state tests that prove atomic winner/rollback, correct sequence and no partial Hero/Level/claim changes. -> 21-C.1 / 21-C.6 / 21-C.7.
- Add two-client order permutations: A ACTION -> B EVENT_BATCH -> B RESYNC before A LEVEL_DATA; A/B simultaneous mutations with A LEVEL_DATA first and B LEVEL_DATA first; timeout/source loss after ACTION but before LEVEL_DATA; stale request retry; repeated fallback actions and full Snapshot size/latency. -> 21-C.9.

## Round 16 - INTERACT authority and typed mutation remediation

- Replace the NPC-only client guard and Worker position-only target check with one explicit capability matrix keyed by target class and interaction action. Bind the accepted request and event to the exact stable target entityId, class and depth; reject every target that is not explicitly implemented and tested. Keep non-NPC Mob subclasses out of the generic NPC allowance.
- Stop accepting a client-replaced opaque Mob serializedBundle as the interaction result. Parse and validate a class-specific delta against the trusted previous bundle, preserve immutable class identity/reward metadata, and construct the committed bundle server-side from approved fields. Reject class substitution, arbitrary private-field edits, and bundle/metadata inconsistency.
- Treat notesBundle and questStateBundle as progression state, not free-form post-state. Define typed quest/notes operations with server-verified target identity, prerequisites, prior quest state and exact permitted result. Until each transition has a validator and tests, preserve the trusted fields for INTERACT and reject their client changes.
- Decide whether each supported INTERACT is non-mutating or snapshot-backed. For mutations, add the same pending-lock, timeout, exact action proof, atomic commit/rejection cleanup, sequence and peer-RESYNC semantics required for other native mutations. A merely accepted WORLD_ACTION_RESOLVED event must not imply a durable Mob/Quest mutation.
- Add adversarial Worker tests for non-allowlisted targets, forged quest/notes, target serializedBundle edits, class/reward metadata mismatch, and same-position target substitution. Add Core/Worker/second-client tests for Shopkeeper, supported NPC quests, Mimic, CrystalSpire, GnollGeomancer and Pylon; assert no local-only Mob damage or quest completion survives rejection. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.7 / 21-C.9.

## Round 17 - world action dispatch and chest transaction repair

- Fix dispatch precedence so OPEN_CHEST cannot be consumed by the generic UNLOCK/MINE/INTERACT/OPEN_CHEST branch before its specialized claim path. Prefer one handler with explicit target validation, chest claim reservation, and acceptedPayload heapId/heapType construction. Preserve request ID, player ID, depth, target position, mutation lock and event sequence as one correlated transaction. -> 21-C.2 / 21-C.6 / 21-C.7.
- Preserve the strict chest validator: a unique supported chest at target, exact stable heap ID/type, matching claim owner/request, one exact key decrement for locked/crystal chests, unchanged contents and no unrelated heap/inventory mutations. Do not weaken the post-state validator to accept the generic result.
- Add Durable Object integration coverage for ordinary CHEST, LOCKED_CHEST and CRYSTAL_CHEST: action admission, claim ownership, persisted processed-action payload, valid post-state, lock/claim cleanup, duplicate competing request and peer Snapshot equality. Add rejected LevelData cases proving claim and lock are cleared only for the exact owner/request.
- Model native cursed SkeletonKey distraction as a typed non-open outcome, or reject that subcase before SPD applies its local Hunger/time side effects. Align isValidNativeUnchangedBuffState with an explicit trusted exception only if the worker can prove the exact native condition and exact Hunger delta; do not accept arbitrary client Buff changes. Add the same result-path test for UNLOCK.
- Keep MINE source-terrain identity, DarkGold inventory/floor conservation and buff delta constraints; keep UNLOCK's exact allowed terrain/key deltas, including HERO_LKD_DR as a no-key SkeletonKey force-open. Add a source/result table and tests for every admitted target terrain plus cursed/uncursed key variants. No production code change in this audit round. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.9.

## Round 18 - end-to-end loot and shop transaction proof

- Preserve the current strict stable identity, inventory-tree, economy-index, item-value and Shopkeeper mutation validators. No broadening of accepted item or currency deltas is justified by this review.
- Add a Durable Object WebSocket integration suite for PICKUP and BUY with two players competing for the same floor item. Assert exact claim owner/request, only one accepted event, exact inventory/heap outcome, claim cleanup and identical committed peer Snapshot. Add rollback and same-request retry.
- Add end-to-end BUY full-backpack floor result, SELL whole/partial stack with exact Shopkeeper buyback change and BUYBACK restoration; verify gold, item values, heap rows, sidecar indexes and event sequence remain exact. Add forged heap/item IDs, wrong Shopkeeper, wrong price, altered item bundle, stale request, different-player request-ID collision and retry after object eviction.
- Keep helper-level claim contention and validator tests, but do not count them as end-to-end transaction proof. -> 21-C.2 / 21-C.6 / 21-C.8.

## Round 19 - shared-room native mutation serialization (high priority)

- Add a room-scoped pending-native-mutation reservation, not only nativeMutationPending:<playerId>. Bind owner, request ID, action, depth, base level sequence/version, accepted action sequence and creation time. Gate every second player's stateful world ACTION until the pending post-state commits or is explicitly aborted. Include INTERACT, which currently bypasses requiresNativeMutationSnapshot even though it can submit a native world snapshot.
- If using a delta queue instead of exclusive reservation, require the submitted base version and merge only non-conflicting server-validated deltas. Do not accept arbitrary old full snapshots against a newer world.
- Reconcile ACTION cost/sequence with actual world commit. Avoid charging and broadcasting a consumed action before a post-state that can later be rejected; otherwise use a precise rollback/compensation event that all clients understand.
- Ensure RESYNC during a pending transaction cannot publish the pre-mutation map at a sequence that suggests the accepted action is committed. Make the pending state explicit and prevent other clients from issuing stateful mutations against that stale base.
- Add two-client tests for A ACTION -> B ACTION before A LEVEL_DATA, both LevelData arrival orders, different/same targets, INTERACT, timeouts, rejection, retry, claim cleanup and peer convergence. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.7.

## Round 20 - session lifecycle proof (preserve existing fences)

- Keep Bearer-only credential admission, attachment identity, durable token rotation, connected=1 check, and stale-token close fencing.
- Add real DO/WebSocketPair permutations for old socket close before replacement close and old close after replacement close; add concurrent reconnect/rotation and token-rotation preflight rollback. Assert no stale callback can disconnect/revive the new session and room/player notifications happen exactly once. -> 21-C.2 / 21-C.6 / 21-C.9.

## Round 21 - make PvP FOV radius server-authoritative (security priority)

- Validate/derive viewDistance before persisting any LEVEL_DATA snapshot. Do not treat the Android serializer's 1..64 clamp as a trust boundary; bind the accepted radius to server-known native level/mode/difficulty rules or normalize it from trusted metadata.
- Preserve source-native cases, including default 8, Darkness reductions and Tengu/PrisonBoss radius 12. Reject or normalize tampered values beyond the allowed native policy (test 13 and 64) and ensure all later FOV/event/snapshot paths read only the trusted value.
- Add DO coverage for hidden player event bodies, nested event coordinates, EVENT_SKIPPED sequence receipts and recipient snapshot filtering with ordinary, darkness and arena values; assert malformed/out-of-policy radius cannot widen either channel. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.9.

## Round 22 - bounded competitive disconnect and exit policy

- Product decision: choose a fair durable reconnect grace for Arena and Deathmatch, or suspend the entire competitive match while the publisher/participant is unavailable. Do not immediately count a transient network loss as a kill.
- For an expiry/forfeit design, atomically bind player ID, current session/room membership, disconnect generation, deadline and outcome; reconnect before expiry cancels only the matching generation, and late reconnect after a committed result is rejected. Emit one sequenced competitive leave/forfeit event and evaluate the mode-specific result in the same transaction.
- Keep PVP_ARENA last-player-standing separate from DEATHMATCH kill-limit 10. Project a truthful room state while paused/recovering; ensure publisher handoff does not silently mark a participant eliminated.
- Add fake-clock real DO tests for voluntary LEAVE, abrupt socket close, reconnect just before/after grace, stale close callback, publisher loss, Arena terminal result, Deathmatch score-limit result, duplicate expiry/close and eviction/replay. -> 21-C.2 / 21-C.5 / 21-C.6 / 21-C.7 / 21-C.9.
## Round 23-27 - final source-audit closeout and implementation dependency order

1. **Security / world integrity first:** make competitive viewDistance server-authoritative (R21); add room-wide native mutation serialization and committed-base sequencing (R19); repair OPEN_CHEST dispatch/claim/result correlation and cursed SkeletonKey no-open outcomes (R17); type and constrain INTERACT target/state/quest effects (R16); make floor transition finalization atomic and fail-closed (R6); align MOVE and WAIT semantics and action metadata (R12/R23).
2. **Playable product contract:** implement one production RemoteHero/remote-player command ingress and a documented action matrix (R23); either complete LAN native gameplay/session lifetime or keep LAN explicitly foundation-only; keep Bluetooth diagnostic-only until it has authenticated room membership and native gameplay (R24); reconcile mode-specific life/respawn/spectator/result rules before advertising PvP/Deathmatch/Survival capability (R5/R22).
3. **Cross-player and transaction proofs:** add real DO multi-client tests for native action interleavings, chest/item/shop claims, floor transition commit/rollback, session close/rotation races, competitive FOV, and reconnect grace (R6/R17-R22); do not treat helper tests as full mutation/peer convergence acceptance.
4. **User-facing completion:** supply in-match connection/peer status, chat or explicitly suppress CHAT, PvP/Deathmatch result and spectator screens, clear leave/forfeit policy, and localization/accessibility/responsive tests (R5/R7/R25).
5. **Operational controls:** add per-session rate limits and invalid-frame budgets; define bounded processed-action and reward-receipt retention; schedule idle/empty Durable Object room expiry; add load/fake-clock/eviction validation (R26). Ensure deployment on the active feature branch is explicitly gated before any server push (R27).
6. **Release acceptance:** exact-head CI across backend/DO/Android; hosted Worker room smoke; current emulator-rendered English/Arabic UI/accessibility checks; real two-device Wi-Fi and supported hardware tests. The configured workflows do not perform all these checks automatically (R27).

Round 27 ends the planned source-review passes. It does not mark any Unlazy gate complete or prove runtime acceptance. Implement the dependency path above only after explicit approval of the source-edit/deployment scope.