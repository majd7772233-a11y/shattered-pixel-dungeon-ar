### 2026-12-12 - Phase 21-C.2 foundation: Host-local Hero adapter and rollback proof (NOT GAMEPLAY ENABLEMENT)

- Added Actor.isCurrentActorTurn and guarded non-yielding native action-cost/cooldown APIs, bound to the exact Actor.process thread and current Actor.
- Verified the already-present local-Hero scheduler/mailbox handoff end to end in a real Actor.process integration fixture: exact local Hero action interception, staged Actor mutation, Render CompletionStage settlement, Actor continuation rollback, then Render finalizer. No next Actor turn is released before finalization.
- Added NativeLocalHeroMoveStepAdapter for the exact local Dungeon.hero. It uses Hero.move for native occupancy, isolates footstep Random draws, applies one SPD movement delay with existing Char scaling and fences automatic-search side effects. The logical phase deliberately starts no sprite tween.
- Generalized the mutation witness to Hero with role separation. RemoteHero guest preparation remains intact; prepareLocal rejects RemoteHero/wrong Hero/wrong turn and keeps Prepared/witness access Actor-thread-confined. The new integration test proves rollback of position/cooldown and no world RNG consumption.
- Verification: LocalRoomAuthorityTest 30/30, NativeActorCommandMailboxTest 31/31, NativeCombatRuntimeIntegrationTest 139/139, complete Core 526/526 across 50 suites, zero failures/errors/skips; git diff --check PASS (LF-to-CRLF notices only).
- Gate remains CLOSED: prepareLocal is not yet wired to a production Host Native MOVE action entrypoint; Host request admission continues to return NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE. No one-use Host proof, authority receipt, EventBatch/Snapshot, sequence finalizer or accepted movement animation. Keep LAN Start disabled; this milestone is not Host gameplay enablement.
- C.1/G5/G6 remain OPEN; C.2 Internet still depends on C.1. No live network, two-device, emulator, ADB or physical-device gameplay test, and no commit/push/deploy/CI. Branch/HEAD unchanged: ccf2f9bde93458a3172ad2ef3e84e1250d012829. All pre-existing working-tree content retained. Protected Hero.java, Mob.java, levels/WorldSnapshot.java, repair-batch file and server/.wrangler/ untouched. WebGPT task remains RUNNING/open.

### 2026-12-11 - Phase 21-C.1 follow-up: Host-local Actor scheduler handoff foundation (NOT GAMEPLAY ENABLEMENT)

- Generalized NativeActorCommandMailbox internal actor-keyed pending/in-flight ownership from RemoteHero to Actor. Guest-facing APIs remain typed RemoteHero. Added a separate local-Hero async submission API requiring the exact live Dungeon.hero, exact current HeroAction.Move identity, async Render completion, Actor continuation and mandatory Render finalizer.
- Added an Actor facade for local Hero submission. Actor.process consumes a queued local-Hero handoff only when that exact Dungeon.hero act() returned false, and keeps the scheduler reserved through Render completion, Actor continuation and Render finalization. The existing RemoteHero success-path handoff remains intact.
- Revalidation at consumption rejects action replacement before any Native operation. The stale request still enters an in-flight cancellation handoff so its Actor continuation and Render finalizer complete before the scheduler resumes.
- Added a pre-selection stale-Hero sweep. It catches a dead/replaced Dungeon.hero or changed Move action even when the old Hero will not be selected again, and completes cancellation/finalization before another Actor turn can advance.
- New tests: three host-local scheduler/mailbox regressions covering false-return Hero act handoff, exact Hero/action admission and RemoteHero rejection, post-enqueue action replacement, replacement of Dungeon.hero before selection, operation suppression and Render cleanup ordering.
- Verification: NativeActorCommandMailboxTest 31/31; NativeCombatRuntimeIntegrationTest 138/138; LocalRoomAuthorityTest 30/30; full :core:test 525/525 across 50 JUnit XML suites, zero failures/errors/skips; git diff --check PASS (existing LF-to-CRLF warnings only).
- Explicit boundary: the new scheduler facade is not yet wired into MultiplayerActionDispatcher/Hero action dispatch. No Host MOVE request admission, Hero movement/RNG adapter, Native mutation transaction/rollback witness, one-use proof, room receipt/EventBatch/Snapshot or local sequence finalizer exists. Host MOVE continues to fail closed with NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE; LAN Start remains disabled. This is scheduler foundation only, not a Host gameplay proof.
- C.1/G5/G6 remain OPEN; C.2 Internet remains dependent on C.1. No live network/two-device gameplay, emulator, ADB, physical-device, commit, push, deploy or CI action. Branch/HEAD unchanged (ccf2f9bde93458a3172ad2ef3e84e1250d012829); working changes remain uncommitted and unstaged; existing unrelated edits/untracked files preserved; protected Hero/Mob/levels-WorldSnapshot/repair-batch files untouched. WebGPT task remains RUNNING/open.
### 2026-12-11 - Phase 21-C.1 follow-up: Host-local Native lease identity separation (FOUNDATION ONLY)

- Added a distinct, fail-closed Hero identity API to LocalRoomAuthority.NativeRoomAuthorityPort and NativeMutationLease. HOST leases alone may bind/resolve the local Hero; GUEST leases alone may bind/resolve RemoteHero. The old RemoteHero integration fixture now uses a real authenticated GUEST session rather than a HOST session.
- Production binding in SPDNativeRoomAuthorityPort checks render/game-thread ownership, actor liveness and exact Actor registry identity, isLocalLanHost(), exact local player ID, and Dungeon.hero == actor. Interface defaults reject; this does not manufacture identity in adapters that lack a proof.
- Added a host-local exact-Hero lease regression and cross-role/wrong-player rejection checks. Existing Native MOVE Actor/Render integration fixtures were corrected to use the guest principal whose RemoteHero they own.
- Verification: LocalRoomAuthorityTest 30/30; NativeActorCommandMailboxTest 28/28; NativeCombatRuntimeIntegrationTest 138/138; full :core:test 522/522 across 50 JUnit suites, 0 failures/errors/skips; git diff --check PASS (LF-to-CRLF warnings only).
- Boundary: no Host MOVE admission, Hero Actor scheduler handoff, Hero movement executor/RNG isolation, mutation transaction/rollback witness, one-use completion proof, host receipt/EventBatch/Snapshot, or sequence finalizer was connected. Host MOVE continues to return NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE; Dispatcher remains fail-closed and LAN Start remains disabled. This phase is not end-to-end Host gameplay.
- C.1, G5 and G6 remain OPEN; C.2 remains dependent on C.1. No two-device/live gameplay, emulator, ADB, device, commit, push, deploy or CI action. Branch/HEAD unchanged (ccf2f9bde93458a3172ad2ef3e84e1250d012829); existing working changes preserved and nothing staged; protected Hero/Mob/levels-WorldSnapshot and repair-batch files untouched. WebGPT task remains RUNNING/open.
### 2026-12-11 - Phase 21-C.1: Native LAN guest MOVE verification and host-local boundary

- Recovered NativeCombatRuntimeIntegrationTest.java by separating the room-finalizer test from the production SPDNativeRoomAuthorityPort integration test. Removed the accidental admission-parser splice; no production source changed during this recovery.
- The production integration path covers a real bootstrapped guest RemoteHero, complete Native level snapshot validation, Actor mailbox execution, real Native MOVE receipt/event/snapshot creation, room finalization, sequence advance 7 -> 8, exact-recipient fanout and replay deduplication.
- Confirmed callback wiring by source inspection: configureLocalLanHost binds EventHandler.onNativeMoveRequest to submitLocalLanNativeMoveRequest; the listener performs authenticated guest admission, the Manager transfers the exact lease into the Actor mailbox, and its Render finalizer invokes finalizeNativeMoveCommit. This does not constitute a live two-device/network gameplay proof.
- Verification: targeted recovery tests PASS; NativeCombatRuntimeIntegrationTest 138/138; complete Core 521/521 across 50 JUnit suites, 0 failures, 0 errors, 0 skipped; git diff --check PASS (existing LF-to-CRLF warning only).
- Host-local LAN MOVE stays fail-closed by design: guest admission rejects Host role with NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE, the local guest sender is session-gated, and MultiplayerActionDispatcher rejects Host-local/unsupported LAN world actions before native mutation. A future host path needs its own Dungeon.hero actor-ownership proof, mutation lease/serialization, rollback checkpoint and receipt contract; do not reuse the guest RemoteHero lease.
- C.1 remains OPEN, C.2 Internet remains dependent on C.1, and G5/G6 remain OPEN. Integrity Hold/operator work remains separate and incomplete. No operator inspect/repair/clear route or durable global replay/audit controls were enabled.
- Branch multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829; no staged changes. Existing unrelated modifications/untracked files preserved; protected Hero.java, Mob.java, WorldSnapshot.java and TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md untouched. No commit/push/deploy/CI/device/emulator/ADB/gameplay action. Keep WebGPT task RUNNING/open.
### 2026-12-09 - Phase 21-C.1-O.3: global operator credential lifecycle (DESIGN-ONLY; runtime blocked)

- Added docs/multiplayer/INTEGRITY_OPERATOR_CREDENTIAL_LIFECYCLE.md after reviewing the actual ES256 helper and Env binding surface. The current verifier validates signatures/claims and returns jti, but it does not consume/revoke jti or enforce a cross-room per-subject request budget.
- Specified a dedicated service-wide INTEGRITY_OPERATOR_GUARD Durable Object binding (proposed only) that atomically consumes issuer/kid/jti once and applies one per-subject token bucket across all room IDs/Worker isolates. Room DO nonce remains a separate replay gate for the internal signed request; neither mechanism substitutes for the other.
- Defined one-use token behavior, retry after token consumption, bounded retention and capacity fail-closed semantics, keyed pseudonymous indexes, JOSE/JWT/JWKS strict-parser requirements, key revocation/rotation, and no raw bearer/secret persistence.
- External immutable audit acknowledgement is a separate prerequisite: append an allow-attempt before room dispatch and an outcome acknowledgement before returning diagnostic DTO. A local Durable Object ledger is not represented as an independent immutable sink.
- Full current Worker suite rerun: 521/521 across 13 Vitest files; all six schema/protocol/routing/action validators PASS. This is baseline-only and contains no global guard or audit tests.
- No runtime source, schema, Wrangler binding, secret, endpoint, token issuer, or guard was added. The implementation edit path remains blocked; no alternate route used. C.1-L Integrity Hold remains active; no repair/clear path. G5/G6 OPEN; ACTION/MOVE and gameplay gated.
- No stage, commit, push, deploy, CI, device, emulator, ADB or gameplay. Keep WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 RUNNING/open.
### 2026-12-09 - Phase 21-C.1-O.2: target-bound inspect route security contract (DESIGN-ONLY; implementation blocked)

- Added docs/multiplayer/INTEGRITY_OPERATOR_INSPECT_ROUTE_CONTRACT.md to make the next safe implementation boundary concrete. Proposed routes are POST /admin/rooms/{roomCode}/integrity-hold/inspect at the Worker and POST /__internal/rooms/{roomCode}/integrity-hold/inspect for the private DO hop; neither route exists yet.
- New security finding: current internal HMAC binds a fixed pathname but not the selected Durable Object identity. Because worker.ts selects the DO using idFromName(roomCode), the future HMAC path must include the exact same canonical room identifier, and the Worker must use that same parsed value for both routing and signing. A DO-local nonce table alone cannot prevent a signed request from being redirected to another room.
- Contract specifies a versioned HMAC envelope binding timestamp, random nonce, exact POST method, exact target-bound path and raw-body digest; nonce consumption in durable per-room SQLite under a unique key inside synchronous transactionSync; bounded request-body reads; and fail-closed behavior on any storage/authentication uncertainty.
- Separately documented that JWT jti is currently returned as identity metadata but is not durably consumed. Internal nonce protection does not stop repeated Worker requests with the same still-valid operator JWT; subject/jti rate controls and an auditable policy are separate prerequisites.
- Route dispatch must be exact. Current MatchRoom.fetch() returns a generic 200 for non-WebSocket paths, so a future route must reject unknown methods/paths explicitly rather than treating every non-WebSocket request as a health response.
- Current baseline verification only: focused auth/inspection helper tests 9/9; npm exec -- tsc --noEmit PASS. No new test was added, and no code/schema/config/route/nonce store changed. These results do not prove route, replay, cross-room or concurrency behavior.
- The prior attempt to add runtime nonce/replay code was blocked by OpenAI/WebGPT security checks. No alternate editing route was used. C.1-N remains PARTIAL; O.1 runtime route work remains BLOCKED; O.2 completes only the design contract. C.1-L quarantine remains unchanged; no audit sink, trusted archive or repair command exists. G5/G6 OPEN; ACTION/MOVE and gameplay remain gated.
- No stage, commit, push, deploy, CI, device, emulator, ADB or gameplay action. Keep WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 RUNNING/open.
### 2026-12-09 - Phase 21-C.1-O.1: private operator route and replay guard blocked (PARTIAL)

- Reconfirmed that server/src/worker.ts forwards /room/{roomCode} requests to the named Durable Object, while MatchRoom.fetch() currently handles WebSocket entry only. The C.1-N authentication and inspection helpers remain unreachable.
- A write attempt to add a required one-use nonce to the internal Worker-to-DO HMAC request contract and an atomic SQLite nonce consumer was blocked by OpenAI/WebGPT security checks. No alternate edit path was used; no source or test files changed in this blocked attempt.
- Required design: HMAC binds timestamp, fresh nonce, HTTP method, exact path and body digest. The Durable Object must atomically consume the nonce in its own SQLite database with a unique key and short TTL, inside transactionSync, after successful HMAC verification; any absent/failing nonce store rejects the request. The current helper lacks nonce binding/consumption and can replay within its timestamp validity window.
- Cloudflare's current SQLite-backed DO documentation describes transactional SQL and synchronous transactionSync; this is compatible with the proposed durable consumer, but no nonce table/helper exists in this repository.
- No inspect/dry-run route, Worker/DO integration test, replay store, audit sink, archive integration or repair command was added. Integrity Hold remains untouched and C.1-L fail-closed behavior is unchanged. C.1-N remains PARTIAL; O.1 is BLOCKED/PARTIAL. G5/G6 OPEN and gameplay gated.
### 2026-12-09 - Phase 21-C.1-N.1: read-only Integrity Hold inspection invariants

- Continued the existing C.1-N operator-plane foundation without bypassing the blocked Worker/DO route integration.
- Added server/src/admin/integrity-hold-inspection.test.ts. Three cases cover a valid hold marker when original evidence/archive controls are missing, a malformed persisted marker, and no persisted marker.
- Each case proves the builder reports inspectionOnly=true, repairCommitEnabled=false and dryRun.decision=NO_GO. The fake SqlStorage rejects every non-SELECT statement, proving the inspection builder performs no writes. The test also checks that diagnostics do not include sessionToken data.
- Verification: focused inspection tests 3/3; Worker npm test 521/521 across 13 Vitest files plus all schema/protocol/routing/action validators; server TypeScript check PASS; git diff --check PASS with LF-to-CRLF warnings only.
- Still PARTIAL: server/src/worker.ts and MatchRoom.fetch() were not changed. Auth/inspection helpers are not exposed through a route, no Durable Object route integration test or nonce-consumption store exists, and no operator keys/HMAC secret/external immutable audit sink are configured. No repair, archive restoration, durable audit or hold removal exists.
- The tests are helper-level only; they do not establish live operator access, HTTP/DO isolation, or a repaired/playable room. C.1-L remains fail-closed; G5/G6 OPEN; gameplay gated.
### 2026-12-09 - Phase 21-C.1-N: operator-plane foundation (PARTIAL; no live route)

- Added server/src/admin/integrity-operator-auth.ts: strict ES256/P-256 JWT verification against configured JWKS, issuer/audience/scope/expiry/jti checks, and an HMAC signing/verification primitive for private Worker-to-Durable-Object requests.
- Added six focused authentication/internal-signature tests. Added server/src/admin/integrity-hold-inspection.ts, a read-only diagnostic builder for the persisted hold, publisher/lifecycle metadata, exact Native reservation tuple, processed receipt/event hashes, snapshot completeness/digest, matching claims, and pending combat lock counts. Added optional operator/JWKS/HMAC bindings to Env; nothing is configured.
- Verification: focused auth tests 6/6; full Worker npm test 518/518 across 12 Vitest files and all six protocol/schema/routing/action validators; npm exec -- tsc --noEmit PASS.
- PARTIAL / BLOCKED: WebGPT security filtering blocked the attempted Worker route integration. server/src/worker.ts and MatchRoom.fetch() remain unchanged. The new helpers are not reachable; there is no live operator endpoint, no Durable Object admin-route integration test, and no configured operator keys or audit sink.
- No repair command, archive ingestion, durable audit write, or hold removal exists. Keep the Integrity Hold unchanged. Next requirement: safely connect and test the private inspect/dry-run route through the approved Worker editing path, then add nonce/replay protection and external audit acknowledgement before even considering a repair commit.
- No stage/commit/push/deploy/CI/device tests. G5/G6 remain OPEN and gameplay remains gated.

### 2026-12-09 - Phase 21-C.1-M: audited publisher-handoff Integrity Hold repair design

- Added docs/multiplayer/PUBLISHER_HANDOFF_INTEGRITY_REPAIR_RUNBOOK.md as a design-only runbook. It defines the evidence bundle, NO-GO rules, exact-archive restoration candidate, two-person operator authorization, compare-and-swap checks, atomic audit, exact-owner Native cancellation, successor rebase, and post-repair invariants.
- Source inspection confirms the current Worker exposes no administrator control plane: Env contains MATCH_ROOM only, /room routes to the Durable Object, and the DO Bearer credential is a player reconnect session. No operator role, repair endpoint/command, supported storage export path, or application audit log exists in this repository.
- No live/manual repair is possible through a supported repository interface. The hold must not be cleared with player credentials, improvised storage edits, guessed receipt fields, client snapshots, or lock/claim deletion. Without a trusted immutable archive containing the exact original receipt and event, the room remains quarantined and unavailable.
- This subphase completes the recovery design only. No runtime code, schema, or tests changed; no runtime test suite was rerun. No device/game test, staging, commit, push, deploy, or CI.
- Follow-on prerequisite before any executable repair: implement and security-review a dedicated operator plane and an atomic Durable Object repair command that enforces this runbook. C.1-L quarantine behavior remains active; G5/G6 remain OPEN.
### 2026-12-09 - Phase 21-C.1-L: durable publisher handoff integrity quarantine

- When publisher handoff rolls back specifically on NATIVE_MUTATION_RESERVATION_RECEIPT_MISMATCH, a second transaction writes a durable publisherHandoffIntegrityHold record binding the reason, former publisher/term and exact Native mutation owner/request/action/depth. The corrupt receipt, reservation and claims are deliberately not repaired or cleared.
- The hold deletes levelPublisherReadyTerm; lifecycle COOP_DUNGEON/SURVIVAL PLAYING rooms move to SUSPENDED. Publisher readiness returns false, inbound mutations are denied (read-only/connection-maintenance messages remain available), LEVEL_DATA is directly rejected, and reconnect auto-promotion is disabled while the marker remains.
- Real DO/WebSocketPair coverage keeps the eight C.1-K corruption cases and proves that ACTION, Native post-state LEVEL_DATA and publisher rebase stay denied. The missing-receipt case also removes only the publisher pointer in the test fixture, evicts the DO, reconnects the former publisher and verifies the marker prevents auto-election and persists the suspended room/locks/events.
- The regression restores the hold/publisher/ready term/PLAYING rows only in its test fixture between corruption cases; there is intentionally no production/API unquarantine route. A production room carrying this marker remains quarantined pending a separately audited repair procedure.
- Verification: Durable Object SQLite 33/33; Worker npm test 512/512 across 11 files plus all protocol/schema/routing/action validators; tsc --noEmit PASS; git diff --check PASS with LF-to-CRLF working-copy warnings only. Expected ROOM_RECOVERY_* logs originate from existing negative recovery fixtures. No physical game/device test; G5/G6 remain OPEN. No stage/commit/push/deploy.
### 2026-12-09 - Phase 21-C.1-K: corrupted Native cancellation receipt fails closed

- Extended the real Durable Object SQLite publisher-handoff integration with eight corrupted receipt/event variants: missing receipt, wrong player, wrong sequence, wrong receipt event type, wrong event sender, wrong event type, non-ACCEPTED status and malformed result JSON.
- Every corruption makes the handoff transaction fail closed. Assertions prove the former publisher and term/ready-term/lifecycle/owner remain unchanged; per-player and room-wide Native reservations, legacy publisher lock, pending combat locks, item/chest claims, processed-action state, event payload/history and sequence remain as they were before the failed transaction.
- No successor snapshot, publisher-generation change, recovery/unavailable lifecycle notification or correlated cancellation error is emitted for a bad receipt. After the fixture restores the exact valid ACCEPTED receipt, the established successful handoff, successor rebase and C.1-J DO-eviction replay path still pass.
- The simulated close uses the exact active publisher session token and a live-peer list without the deliberately open old socket; this avoids accidentally testing the stale-session replacement guard. The connected/ready update from base socket close happens before the handoff transaction and is intentionally not described as transactional rollback.
- No production change was required; C.1-K proves the existing transactionSync receipt mismatch exception rolls back tentative state before any handoff fanout.
- Verification: focused handoff regression PASS; Durable Object SQLite 33/33; Worker npm test 512/512 across 11 files and all schema/protocol/routing/action validators; tsc --noEmit PASS; git diff --check PASS (LF-to-CRLF warnings only). No physical game/device test; G5/G6 remain OPEN; no commit/push/deploy.
### 2026-12-09 - Phase 21-C.1-J: cancelled Native request durability across DO eviction

- Extended the real WebSocketPair publisher-handoff scenario through `evictDurableObject`, reauthentication with the same owner token and replay on the reconstructed Durable Object.
- Reusing the cancelled requestId with changed payload returns `REQUEST_ID_CONFLICT`; replaying the exact canonical original payload returns the persisted `NATIVE_MUTATION_PUBLISHER_CHANGED` error, never `ACTION_ACCEPTED`.
- Verified after replay that the durable CANCELLED processed-action receipt and fingerprint remain, the original WORLD_ACTION_RESOLVED event exists exactly once, sequence remains 1, and the Native per-player/room-wide reservations stay absent. No production source change was needed; C.1-I's persisted cancellation behavior was confirmed across eviction.
- The test fixture now persists `gameStatus=PLAYING` to represent a real durable playing room during restart.
- Verification: Worker `npm test` 512/512 across 11 files plus protocol/schema/routing/action validators; Durable Object SQLite suite 33/33; `tsc --noEmit` PASS. No live game/device test was run. G5/G6 remain OPEN; no commit/push/deploy.
### 2026-12-09 - Phase 21-C.1-I: Native mutation cancellation during publisher handoff

- Publisher disconnect now inspects the room-wide Native reservation inside the existing atomic handoff transaction. It verifies the exact accepted request receipt and the persisted event sender/type/sequence before making any cleanup; inconsistent state rolls back and fails closed.
- A verified unresolved request is marked CANCELLED with `NATIVE_MUTATION_PUBLISHER_CHANGED`. Only the matching owner/request locks and item/chest claims are released; the event/sequence remain durable. Replayed cancelled request IDs return a correlated ERROR, not `ACTION_ACCEPTED`.
- Notification order is committed snapshot, owner-correlated cancellation ERROR, then publisher authority / room lifecycle notifications. Real WebSocketPair/SQLite regression covers non-publisher owner disconnect retention, same-session reconnect, publisher handoff, immediate successor rebase and preserved event history; a unit test covers cancelled replay.
- Verification: Worker `npm test` 512/512 across 11 files plus all protocol/schema/routing/action validators; Durable Object SQLite 33/33; targeted regressions pass; `tsc --noEmit` and `git diff --check` pass. No physical game/device test was run.
- Owner disconnect alone intentionally retains the reservation for same-session recovery; a generation change cancels only the exact unresolved request; stale reservations require resync. G5/G6 remain OPEN and gameplay remains gated. No commit/push/deploy.
# Multiplayer Completion Roadmap

### 2026-12-08 - Phase 21-C.1-H: exact-owner room reservation failure cleanup

- Fixed both Native LEVEL_DATA post-state rejection branches so the room-wide nativeRoomMutationPending reservation is released independently of the per-player reservation.
- Both deletions remain exact-owner operations: playerId, requestId and actionType must match. A missing per-player row no longer holds the room reservation until the 30-second stale timeout; another player/request/action cannot clear it.
- Added a real Durable Object regression: accept a second INTERACT, remove only nativeMutationPending:<player>, submit the matching Native LEVEL_DATA, verify INVALID_NATIVE_WORLD_MUTATION, verify no sequence/event commit and immediate removal of the matching room lock, then verify the next WAIT is accepted.
- Verification: Durable Object SQLite 33/33; Worker npm test 511/511 across 11 files and all protocol/action validators; TypeScript compiler PASS; focused regression 1/1.
- Existing ACTION/LEVEL_DATA room-wide serialization, owner-bound disconnect cleanup and transactional MATCH_END cleanup remain in force. No physical game/device test was run; G5/G6 remain OPEN, and gameplay stays gated.
- Follow-up: exercise accepted mutation owner disconnect, publisher handoff, reconnect and room lifecycle notification ordering with realistic integration coverage, then physical multi-device verification. No commit or push in this phase.


### 2026-12-08 - Phase 21-C.1-G: room-wide Native full-snapshot reservation

- The Worker serializes current full-world mutation families, including MOVE and INTERACT, through one room-wide nativeRoomMutationPending reservation in addition to the per-player lock.
- The reservation binds playerId, requestId, actionType, depth and creation time. FREE/OWNED/PENDING/STALE classification distinguishes an exact retry from a competing player and a malformed/expired reservation.
- ACTION admission reserves the room for snapshot-backed mutations. While held, LEVEL_DATA accepts only the exact owner's matching native post-state; ordinary publisher uploads and competing player snapshots are rejected before world tables are modified.
- Successful SQLite commit releases the exact per-player and room reservations. Rejection cleanup, disconnect/handoff and MATCH_END have owner-bound or terminal cleanup paths.
- Regression coverage: claim-aware OPEN_CHEST and replay/competition; publisher LEVEL_DATA blocking; INTERACT admission -> pending rejection -> exact post-state commit -> lock release -> next action; MOVE room-lock retention through rollback and release after successful Deathmatch/PvP snapshot commits.
- Verification: Worker 511/511 unit/contract tests; Durable Object SQLite 33/33; TypeScript build PASS; focused lethal MOVE cases 2/2. No game/device test was run. G5/G6 remain OPEN; keep ACTION/MOVE and LAN Start gated.
- Historical follow-up: the independently-missing per-player-lock cleanup was closed in Phase 21-C.1-H. Remaining disconnect, publisher handoff and reconnect ordering work is tracked in C.1-H. No Commit or Push was part of this phase.


> Canonical execution plan for completing the multiplayer implementation. Written in English so future conversations can continue without reconstructing context.
>
> Repository: majd7772233-a11y/shattered-pixel-dungeon-ar  
> Working branch: multiplayer-framework-core-14118577486727081892  
> Phase 1 implementation commits: `1a5d4c537ee3c2e8b6da88c126310e1499ff42c4`, `39f7441b39874988b3b4293defc48f65ec4745cf`, `81ed967088aedbfc1bcc65773a8cb5dd0774c087`, `88ed103aaa31ed0723e145f0cb843f549e861c75`, `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`  
> Latest validated snapshot-consistency code SHA: `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`  
> CI for that exact code SHA: [run 39655327420 — success](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420) (backend TypeScript build/tests and Android JVM tests/debug APK both passed).

### 2026-12-08 - Historical audit: guest Native MOVE egress gap (superseded by Phase 21-C.1-F)

- This section records the pre-egress audit only. Its finding that no production guest NATIVE_MOVE_REQUEST sender existed was superseded by the implementation recorded immediately below; it is not the current source state.
- The audit correctly required a guest-only authenticated sender, single-flight ownership bound to sessionGeneration, authority receipt/EventBatch/Snapshot convergence and a fail-closed response to rejection, timeout, disconnect, reconnect and stale-session outcomes.
- No physical device/two-peer test was performed in that audit. G5/G6 remain OPEN; the later guest sender and reconciliation code do not by themselves prove playable LAN multiplayer.

### 2026-12-08 - Phase 21-C.1-F: guest Native MOVE egress and exact action reconciliation

- Correction to the historical audit above: `MultiplayerManager.submitLocalLanNativeMoveStep(...)` is now the production guest-side producer. It constructs `NATIVE_MOVE_REQUEST` with the authenticated player ID, current sequence, run/floor seed, depth/branch, publisher ID/term and adjacent source/target cells, then sends it through `AuthenticatedTransportRoomAuthorityCommandPort.send(...)`; that port wraps the command with `LocalRoomPeerClientSession.wrapCommand(...)` and its invitation-derived HMAC.
- Guest submission is single-flight and bound to the exact local LAN session generation, current peer authentication, transport, authority command port, Hero, Level and world/publisher identity. The Hero is held before native `actMove()`; no optimistic local position or cooldown mutation is performed.
- The guest correlates the exact recipient-authenticated `ACTION_ACCEPTED` request receipt with the matching player/from/to tuple and the contiguous next sequence. It also waits for the corresponding complete authority Snapshot to be applied. Receipt-first and Snapshot-first delivery are both supported; a mismatched sequence, malformed receipt, rejection, timeout or reconciliation mismatch stalls safely rather than releasing the Hero.
- After both signals, Render-side reconciliation rechecks the exact Level/run/floor/publisher identity, sequence, target position and original `HeroAction.Move`. The one-use completion permission is now tied to that exact action object as well as the session generation and destination; replacing `Hero.curAction` with another Move to the same cell cannot consume it. The Actor scheduler reservation is released only after those checks pass.
- Automated verification for this slice: compileJava + compileTestJava passed; six focused suites passed 226/226; forced `:core:test --rerun-tasks` passed 518/518 across 50 JUnit reports with zero failures/errors/skips. `git diff --check` is clean.
- Keep ACTION/MOVE and LAN gameplay enablement gated despite the passing automated tests. No emulator, ADB, S9, second-device or two-peer LAN test has been performed; G5/G6 remain OPEN pending physical-device proof.


### 2026-12-08 - Wire authenticated LAN Native MOVE ingress to Actor mailbox

- Added an asynchronous completion overload to LANLocalRoomAuthorityPeerListener.EventHandler without changing the legacy default-false contract. The listener transfers the admitted lease to the handler, queues completion through GameThreadDispatcher, publishes exactly once, and rechecks the original PeerState/Session before delivery.
- Added the production MultiplayerManager.configureLocalLanHost override. It validates the authenticated GUEST socket/session/envelope and the current Native world, exact RemoteHero binding, room lease, publisher, floor seed, sequence and Level; then submits through NativeMoveStepMailboxTransaction on the existing GameScene-owned Actor mailbox.
- The Render authority committer invokes SPDNativeRoomAuthorityPort.commitMove. Actor completion does not perform network delivery. The final Render callback finalizes LocalRoomAuthority (including the host-local sequence commit from Phase 21-C.1-D) before the listener is allowed to publish through its queued completion. A post-Actor-commit finalization failure surfaces to the mailbox and quarantines the lease.
- False-return and already-released paths avoid double-releasing a lease; quarantined leases are not released. Completion is one-shot, queued rather than inline, and tied to the same live connection/session.
- Added listener regression proving deferred one-shot callback delivery only after lease release and authenticated-recipient-only output. Focused tests: LAN peer listener 9/9, LocalRoomAuthority 29/29, NativeMoveTransaction 18/18, NativeCombatRuntimeIntegration 131/131 (187/187). Forced full Core rerun: 50 reports, 513/513 tests, zero failures/errors/skips.
- The production Manager callback is compile-verified but has NOT yet been exercised in a live GameScene on the S9 with a second LAN device. This listener contract test does not prove actual Actor movement, host/guest snapshot convergence or Sprite tween. No device/emulator/ADB/two-peer test has been run in this phase.
- Keep ACTION/MOVE, LAN Start/gameplay and all playable-multiplayer claims disabled. G5/G6 remain OPEN. Next: physical S9 + second-device test the end-to-end remote move, sequence/EventBatch/Snapshot convergence, exact delivery, stale-session/reconnect handling and visual tween before any enablement.

### 2026-12-08 - Commit host-local Native MOVE sequence before lease release

- Added the fail-closed NativeRoomAuthorityPort.commitLocalNativeMoveSequence contract and production SPDNativeRoomAuthorityPort implementation. The host captures a post-Actor-commit rollback checkpoint, updates WorldSnapshot's applied checkpoint, and advances MultiplayerManager only for the exact next contiguous sequence.
- Sequence advancement is verified against the current Native world identity. A failed advance restores the host-local sequence and checkpoint; an unrecoverable restoration fails closed.
- LocalRoomAuthority.finalizeNativeMoveCommit now commits the local sequence after constructing the exact-recipient result and before recording the idempotent receipt. Retries replay the accepted receipt only, avoiding duplicate EventBatch/Snapshot fan-out.
- Post-Actor-commit finalization failures propagate so the Actor mailbox's final Render callback quarantines the room-wide lease rather than releasing an ambiguous world.
- Tests: LocalRoomAuthorityTest 29/29, NativeMoveTransactionTest 18/18, NativeCombatRuntimeIntegrationTest 131/131. Full forced Core rerun: 50 XML reports, 512/512 tests, zero failures/errors/skips.
- This subphase does not wire the incoming LAN request callback. LANLocalRoomAuthorityPeerListener.EventHandler.onNativeMoveRequest remains fail-closed by default, and MultiplayerManager.configureLocalLanHost still has no production override. Do not enable ACTION/MOVE or LAN gameplay. G5/G6 and two-device acceptance remain OPEN.

### 2026-12-07 - Enforce the COOP_DUNGEON two-player post-action roster minimum

- Follow-up on the post-action snapshot contract: NativeMoveTransaction had accepted a one-player roster even though RoomAuthorityRules.COOP_DUNGEON specifies minPlayers=2 and maxPlayers=4.
- Tightened the snapshot roster cardinality check to 2-4 unique players.
- Added rejectsSinglePlayerSnapshotEvenWhenMoverIsPublisher. The synthetic case is otherwise fully correlated and uses the publisher as the only moved player, so the test isolates the minimum-roster rule instead of failing only because a mover or publisher is missing.
- Forced focused NativeMoveTransactionTest: BUILD SUCCESSFUL; 18/18, zero failures/errors/skips.
- Full G2: :core:test :core:headlessTest :android:assembleDebug BUILD SUCCESSFUL; 51 tasks (7 executed, 44 up-to-date). Core 481, Headless 2, total 483 tests, zero failures/errors/skips.
- Android Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,205,955 bytes; SHA-256 C4C56EF0C44B7A00072585157447610B66D0EB9D5E6E1E73FBCD57FECBBACAD9. Android SDK environment variables were process-local; no local.properties was created.
- git diff --check passed. No staged paths, protected Hero.java/Mob.java/WorldSnapshot.java unchanged, protected untracked paths preserved, server/src clean. Branch and HEAD unchanged; no commit, push, PR, merge, deploy, emulator, ADB or device test.
- This is a roster validator correction only. commitMove remains default-null, no Native MOVE production producer or recipient delivery path exists, and G5/G6 remain OPEN. Keep ACTION/MOVE and LAN gameplay fail-closed.
### 2026-12-07 - Native MOVE result contract requires the actual post-action snapshot (no executor)

- Parent HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829 on multiplayer-framework-core-14118577486727081892. All changes remain local, unstaged and uncommitted.
- NativeMoveTransaction.Commit now carries postActionSnapshot. The legacy three-argument constructor remains source-compatible but fails validation without a real post-action server SNAPSHOT.
- Validation binds the SNAPSHOT envelope to the exact committed sequence and validates payload run seed/depth, COOP_DUNGEON (the only mode currently supported by SPDNativeRoomAuthorityPort), and the actual complete native Level structure through SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot.
- NativeMoveTransaction.Request now requires an independently supplied expected floor seed in addition to the pinned run seed. The inner Level depth/branch/floor seed must match that request. The post-action roster must have 2-4 unique players, the mover must be ALIVE at the exact target position, and the expected publisher must be present.
- Added snapshot rejection coverage for missing/malformed/wrong envelope, sequence/run/floor seed/depth/mode drift, incomplete tiles, missing/duplicate players, stale/dead mover and absent publisher. Forced focused test result: NativeMoveTransactionTest 17/17. Related focused suites: NativeActorCommandMailboxTest 22/22, NativeCombatRuntimeIntegrationTest 124/124, LocalRoomAuthorityTest 19/19; zero failures/errors/skips.
- Final G2 passed: BUILD SUCCESSFUL; 51 tasks (9 executed, 42 up-to-date). Core 480/480, Headless 2/2, no failures/errors/skips. Debug APK 37,205,970 bytes; SHA-256 6C1E4BCADF888DB11CDAB73F0182CEA45C86DE879F191365460442DE7847A51F. git diff --check passed.
- This closes a validation-shape gap only. There is still no production MOVE caller or LocalRoomAuthority commit implementation; commitMove remains default-null and the production SPD adapter has no override. No correlated action receipt producer, sequence/event commit, complete snapshot generation tied to an executed move, peer delivery, universal rollback or accepted Sprite tween exists. G5/G6 remain OPEN; do not enable MOVE. No Worker/device/two-peer tests, stage, commit, push or deploy.
### 2026-12-06 - Native MOVE Actor/Render/Actor staged mailbox bridge (rollback-only; no production route)

- Parent code HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829 on multiplayer-framework-core-14118577486727081892. All source/test/doc changes remain local, unstaged and uncommitted.
- Added the four-argument Actor.submitNativeActorCommand facade for the existing NativeActorCommandMailbox actor continuation overload. Added NativeMoveStepMailboxTransaction as an isolated bridge: preflight and prepare on the owner Actor thread, immutable scalar-only PreparedResult on Render, then owner Actor revalidation and rollback.
- The mailbox's per-RemoteHero in-flight reservation holds the same actor's lease across the Render callback and owner Actor continuation. A concurrent second submission is rejected during both phases. Rollback failure is propagated as a terminal continuation failure; it cannot be reported as an ordinary recovered rejection.
- Added three NativeCombatRuntimeIntegrationTest regressions for positive Render validation (still rollback), Render rejection (rollback), and injected preparation rollback failure (visible world mutation plus terminal mailbox/scheduler failure). Targeted :core:test passed NativeActorCommandMailboxTest 22/22 and the three matching NativeCombatRuntimeIntegrationTest cases, 0 failures/errors/skips. Final G2 also passed: 51 tasks (10 executed, 41 up-to-date); Core 474/474, Headless 2/2, zero failures/errors/skips; Debug APK 37,204,280 bytes, SHA-256 73C1A27A9AA502FDCC03142120825EA0D5BADF23A708703188DFEC9C81E7F8D0. git diff --check passed.
- This remains a local handoff harness, not a production MOVE caller. MessageRouter has no new MOVE ingress; NativeRoomAuthorityPort.commitMove remains default-null, SPDNativeRoomAuthorityPort has no override, and there is no correlated receipt, complete post-world snapshot, sequence/event commit, all-peer delivery or accepted Sprite tween. G5/G6 remain open; keep MOVE/UI and LAN gameplay fail-closed. No Worker/device/two-peer test, staging, commit, push or deployment.
### 2026-12-05 - Native MOVE preflight fences unjournaled actor movement effects (Batch 10; no executor)

- Parent code HEAD: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 on multiplayer-framework-core-14118577486727081892. Changes are local; no push, PR, merge, deploy or main-branch operation.
- NativeMoveStepPreflight now rejects active Vertigo because Char.move may redirect the target, active GreaterHaste because Hero.getCloser consumes one charge, and HeroSubClass.FREERUNNER because Hero.getCloser grants Momentum. The transaction journal does not yet capture these actor-state changes.
- Added nativeMovePreflightRejectsUnjournaledMovementModifiers, which validates all three rejection reasons and that the plain neutral step is accepted after the modifiers are removed.
- Focused preflight/FOV selection: BUILD SUCCESSFUL; 6 tests / 0 failures / 0 errors / 0 skipped. Full NativeCombatRuntimeIntegrationTest class: BUILD SUCCESSFUL; 105 tests / 0 failures / 0 errors / 0 skipped.
- This is a stricter read-only gate, not movement execution, scheduler support or rollback. RemoteHero.act remains passive; ACTION remains rejected and LAN Start/gameplay disabled. No full Core suite, Android APK, Worker, emulator/ADB, physical device, two-peer LAN or exact-head CI was run.
- Next: design and test a bounded Native mutation journal that captures actor cooldown/buff state, actor position/FOV and every admitted world/display mutation; prove forced-failure rollback before adding the executor or enabling ACTION.
### 2026-12-05 - Native MOVE scheduler-thread boundary audit (Batch 10 follow-up; no code change)

- GameScene.update is the Render Thread and launches a dedicated SHPD Actor Thread to run Actor.process().
- Actor.process selects the current actor under synchronized(Actor.class), but calls acting.act() outside that monitor. Actor.now is a global clock; actor times/cooldowns are mutable actor state.
- LocalRoomAuthority.handle rejects calls outside the game/render thread. Therefore a direct future SPDNativeRoomAuthorityPort.commitMove on the render thread could race Actor.process while the selected actor is executing or while a following turn begins.
- Actor.processing() is only a volatile-current observation; it is not a scheduler lock or reservation. GameScene.waitForActorThread() waits for a bounded interval and then checks that same observation; it does not retain a reservation, and GameScene.update can notify the actor thread again. Checking either API in preflight cannot close the race.
- Hero speed/cost evaluation is not read-only: Hero.speed() mutates HeroSprite sprint presentation and Hero.spend() applies Slow/Chill/Speed scaling. Scheduler advancement must be integrated with the actor thread rather than manually applied from render.
- Next prerequisite: implement and test an explicit actor-thread command mailbox/lease (or equivalent scheduler barrier), with render-thread result handoff for room-world validation, sequence/event construction and recipient delivery. Do not write the movement journal/executor against an unsynchronized render-thread mutation model.
## Product Goal and Definition of Done

Deliver genuine multiplayer Shattered Pixel Dungeon gameplay on two or more Android devices. Players must enter the same real match and share a coherent native SPD run through actions, Mob turns, combat, inventory and loot, timed effects, death/revival, floor transitions, disconnects, reconnects and authority changes.

The original Java/libGDX SPD engine remains the gameplay reference: level generation, hit/damage calculations, native Mob AI, actor scheduling, buffs, item effects and progression must not be replaced with simplified TypeScript approximations. The Worker/Durable Object coordinates sessions, validates transitions, persists state and sequences/distributes events. A designated native authority resolves gameplay the Worker cannot execute.

“Done” means the full acceptance gate has passed for every phase, exact-code CI is green, and final real-device/deployment tests have been recorded. Compilation or a successful room connection alone is not project completion.

## Current Roadmap Structure — Dependency-Based Plan (2026-10-26)

The old ten-phase plan contained 88 primary work items, several of which spanned unrelated systems and could leave a long phase unfinished when a session ended. The current plan has **23 phases**: the first four remain complete, implementation work is separated by coherent cross-layer boundaries, automated and deployment checks are phase 22, and the user's physical-device playtest is deliberately **the final phase, 23**. The number is based on scope/dependencies, not a target quota.

| Phase | Scope | State |
|---:|---|---|
| 1 | Lossless native world snapshot and restoration | Complete |
| 2 | Native combat replication | Complete |
| 3 | Native Mob AI and Actor scheduler | Complete |
| 4 | Movement, floors and world interactions | Complete |
| 5 | Stable item identity and pickup claims | Complete for implementation and automated acceptance |
| 6 | Drops, partial stacks and floor heaps | Complete for implementation and automated acceptance |
| 7 | Inventory actions and item economy | Complete for implementation and automated acceptance |
| 8 | Inventory persistence, restoration and exactly-once rewards | Complete for implementation and automated acceptance |
| 9 | Native buffs and timed effects | Complete for implementation and automated acceptance; unsupported branches explicitly fail-closed |
| 10 | Canonical protocol schema and one typed event path | Complete for implementation and automated acceptance (2026-11-14) |
| 11 | Event ordering, replay protection and resynchronization | Complete for implementation and automated acceptance |
| 12 | Durable recovery, reconnect and authority handoff | Complete for implementation and automated acceptance; deployment/device checks remain later gates |
| 13 | Common room/session lifecycle and readiness | Open |
| 14 | Internet/WebSocket transport | Open |
| 15 | LAN transport | Open |
| 16 | Bluetooth transport or truthful unavailability | Open |
| 17 | Co-op rules and shared match lifecycle | Open |
| 18 | PvP and Deathmatch enforcement | Open |
| 19 | Survival mode enforcement | Complete (19-A + 19-B; local automated acceptance) |
| 20 | Truthful host/join/setup UX | Open |
| 21 | Localization, RTL/layout, navigation and cleanup | Open |
| 22 | Automated cross-layer verification and deployed-service preflight | Open |
| 23 | Final physical-device playtest led by the user | Open; last by design |

**Dependency chain:** phases 5–9 finish item/effect gameplay; phases 10–12 consolidate event correctness and durable recovery; phase 13 establishes transport-independent session states before phases 14–16 wire transports; phases 17–19 enforce modes on that stable foundation; phases 20–21 make the completed capability honestly usable; phase 22 runs automated and service-level checks; phase 23 is the user's actual gameplay test. A test or fix found in Phase 23 is recorded as a new Phase 24+ (or grouped, dependency-aware follow-up phases), not silently folded into the old plan.

**Testing policy:** automated unit/JVM/contract/integration tests stay inside the implementation phases that need them. Phase 22 contains the broad automated two-client scenarios, exact-commit CI and deployed Worker/service smoke checks. No physical-device testing is scheduled in phases 1–22. Phase 23 is user-led, and nobody should claim it passed until the user reports the actual outcomes. If a supported transport cannot be verified, mark it unsupported in the UI rather than pretending it works.

## Atomic-Phase Rule — No Partial Phases

A numbered phase is **one indivisible milestone**, not a collection of separately completable parts. Its full scope, dependencies, implementation, schema, tests, cross-file integration and completion criteria must be finished before the phase is marked complete. Phase scope is intentionally bounded to reduce unfinished work if a session ends; when interruption occurs, save a precise continuation checkpoint and resume the same phase rather than pretending it is complete.

- Never mark a phase complete with an unchecked requirement, known dependent defect, missing test or unverified integration path.
- Never push a missing requirement into the next phase merely to close the current one.
- A new class, schema field or test alone is not completion. Trace the whole path: native action → protocol → server validation/persistence → sequenced event → client reconciliation → reconnect/snapshot.
- Fix all failures revealed by CI and rerun against the exact final code SHA before reporting.
- Do not claim physical-device testing unless it really happened. CI cannot run a physical two-device session.
- Work on the named branch. Never merge into main unless explicitly instructed.
- Update ROADMAP.md and GPT.md whenever implementation, phase status, architecture, risks or verification changes.


### Conversation slicing rule

A parent phase is still indivisible for acceptance/status, but work is delivered through bounded conversation subphases (for example 9-C). Each conversation owns one coherent slice with explicit scope, files, acceptance criteria and tests. A passed slice is recorded as passed; it does not make the parent phase Complete. The next slice starts only in a new conversation after the user sends the handoff prompt. See PROJECT_EXECUTION_PROTOCOL_AR.md. This execution method does not renumber or replace the 23 phases.


## Documentation Governance — Continuous and Outside the Gameplay Phase Plan

The multiplayer documentation set lives under docs/multiplayer/. It is not a new product subsystem and must not add, renumber, compress, or silently move any of the 23 gameplay phases.

**Permanent rule: documentation is live and edit-level.** Every source, test, protocol, resource, build, workflow, or documentation edit—including a one-character correction, import, string, condition, fixture, rename, or deletion—must update every affected documentation reference in the same logical work unit. Keep GPT.md and ROADMAP.md synchronized whenever continuation state, phase scope/status, acceptance evidence, architecture, risk, dependency, or next action changes. Update the relevant deep-dive document at the same time; do not wait for phase completion.

- GPT.md is the continuation checkpoint, user rules, verified findings, decisions, risks, exact tested SHA/CI evidence, and next action.
- ROADMAP.md remains the sole authority for phase scope, dependencies, work-item checklists, acceptance criteria, and phase status.
- docs/multiplayer/ explains product architecture, responsibilities, relationships, data flows, tests, and file impacts. It is a maintained reference, not executable truth.
- The exact source tree at active HEAD is implementation truth. If a doc disagrees with code, verify behavior and correct the doc; never edit code by blindly trusting stale descriptions.
- Read the index and relevant deep reference first, then reopen the actual target source, callers, and tests before editing.
- Record every edit, even tiny changes, in the same change/session log. For multi-file edits, identify each path and its reason. Keep docs and implementation together in commits wherever possible.
- After renames/deletions, repair inbound links and file-map entries before calling the task complete.
- The temporary documentation/source-refactor tracker has been retired. Permanent architecture, preservation requirements and final status are maintained in `docs/multiplayer/README.md`, `docs/multiplayer/SOURCE_FILE_REFERENCE.md`, this roadmap and `GPT.md`. Source-refactor stages are separate from gameplay phases.

The historical documentation batches established the technical references now indexed in `docs/multiplayer/README.md`. They are complete and are not a current implementation track.

## Current Verified Status

### 2026-12-04 - Actor-owned FOV and fail-closed Native MOVE preflight (Batch 9; no execution)

- Batch 9 started from HEAD 03bdd47bb6dc668618767e441f8c171227448f3e on multiplayer-framework-core-14118577486727081892. Implementation/test/docs commit: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 (local only); no gameplay phase is completed.
- RemoteHero gained refreshNativeFieldOfView(), which calculates visibility into the RemoteHero's own Char.fieldOfView without changing Level.heroFOV or invoking Hero.act()/Dungeon.observe(). EyeOfNewt gained an owner-aware multiplier; Level.updateFieldOfView resolves the trinket from the Hero whose vision is being calculated.
- Added NativeMoveStepPreflight as a read-only allow/deny boundary for direct adjacent visible EMPTY/EMPTY_SP cells only. It rejects invalid/unregistered/dead/rooted/paralyzed actors, unsupported source/destination terrain, unseen/non-adjacent/occupied targets, traps, plants, heaps and active Blob effects.
- Focused five-test preflight/FOV selection passed 5/5. Full NativeCombatRuntimeIntegrationTest class passed 104/104 with zero failures/errors/skips. Exact commands and evidence are in docs/multiplayer/TEST_MATRIX.md.
- This is still not a movement executor: no Char.move/occupyCell, actor scheduler spend, rollback, world event/sequence or room delivery is performed. MindVision remains local-Hero-only and Item.buffedLvl retains existing global Degrade behavior. ACTION remains excluded and LAN Start/gameplay stays disabled.
- No complete Core suite, Android APK, Worker, emulator/device, two-peer LAN or exact-head CI acceptance is claimed.
### 2026-12-04 - Native MOVE commit contract scaffold (Batch 8; no executor or ACTION admission)

- Batch 8 started from HEAD 4d742cb147920a89a3c325f8951ebba53430e3c9 on multiplayer-framework-core-14118577486727081892. Implementation/test/docs commit: d021e53eb1471fb61e1170d4aef3ffd9d833449f (local only).
- Added NativeMoveTransaction.Request/Commit to validate the first narrow result contract: authenticated player/request identity, expected world seed/sequence/depth/branch/publisher term, from/to positions, one contiguous PLAYER_MOVED sequence, correlated server ACTION_ACCEPTED, exactly one matching server EVENT_BATCH event, complete post-action snapshot and no pending transition.
- Added a default NativeRoomAuthorityPort.commitMove(Request) which returns null. SPDNativeRoomAuthorityPort does not override it; LocalRoomAuthority still rejects ACTION because the command allowlist/handler was not changed.
- NativeMoveTransactionTest passes 11/11 and LocalRoomAuthorityTest passes 19/19 (zero failures/errors/skips); the combined focused command and exact report evidence are recorded in docs/multiplayer/TEST_MATRIX.md.
- This is an output contract only. It neither executes Native movement nor proves rollback, actor FOV, cell effects, event production or delivery. Hero/RemoteHero, WorldSnapshot, Worker and protocol routing were not modified. Keep raw ACTION and LAN Start/gameplay disabled.
- No full :core:test, Android APK, Worker, emulator/device, two-peer LAN or exact-head CI acceptance is claimed for this batch.
### 2026-12-04 - Native MOVE actor-context and transaction feasibility audit (Batch 7; no implementation)

- Source implementation baseline: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850; audit began at docs HEAD 089cba91a30d4c835304d6cc212769dc8f7dcc57, whose later commits changed documentation only. No source files changed in this audit; documentation commit 9c648c2f6b37adb8dfebf740ddbd72330d76369f (local only).
- The existing Hero.act movement capture is restricted to this == Dungeon.hero. It captures pre-action local Hero state, lets SPD perform the move, then MultiplayerActionDispatcher.onNativeMovementStep sends MOVE intent and the post-action native snapshot. This is a post-mutation Internet legacy publisher path, not a host-side RemoteHero executor; canSendLegacyGameplayTransportMessage() is transport-gated and the local LAN listener uses LocalRoomAuthority instead.
- RemoteHero.act() is intentionally passive (spend(TICK), no Hero.act). Hero.actMove and Hero.getCloser are private; getCloser uses actor-aware Dungeon.findPath(this,...) for path selection, but pit handling invokes static Chasm state and Chasm.heroFall, which acts on Dungeon.hero. Hero.act normally binds fieldOfView to the local Dungeon.level.heroFOV; RemoteHero never executes that initializer, while getCloser pathfinding and post-step search(false) require a non-null actor FOV.
- Level.occupyCell passes Hero identity into some trap effects, but presses every Hero cell hard. Trap actor ownership remains partial. Plant.trigger() still grants Nature's Aid to Dungeon.hero; Earthroot Warden activation reads Dungeon.hero; Fadeleaf can initiate an InterlevelScene transition. HighGrass and search(false) can mutate shared terrain/mapping/loot and must be captured in the action transaction. Remote pit occupancy intentionally does not call Chasm.heroFall.
- RoomAuthorityProtocol.isClientCommand() currently allows only CREATE_ROOM, JOIN_ROOM, HERO_SELECT, READY, MATCH_START and LEAVE. LocalRoomAuthority.handle() returns UNSUPPORTED_ROOM_OPERATION for ACTION; NativeRoomAuthorityPort has no action-commit method. The authenticated LAN listener unwraps messages then hands them to that lifecycle-only authority.
- Existing local rollback/event consumer is not a producer. A production movement action needs an explicit actor-scoped Native step and FOV context, hazard/effect admission, pre/post Hero/world baselines, an atomic commit/rollback port, contiguous EVENT_BATCH construction, ACTION_ACCEPTED receipt and recipient-bound delivery to host and all guests. Never simulate movement in Java multiplayer glue or temporarily replace Dungeon.hero.
- Focused guard verification: :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.LocalRoomAuthorityTest --no-daemon --console=plain passes; JUnit 19 tests / 0 failures / 0 errors / 0 skipped. authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames passes. This audit adds no MOVE test and does not change gameplay availability.
- Decision/gate: no source patch was safe to land as an isolated fragment because exposing the Native movement method without the transaction/rollback/event producer would mutate the shared dungeon without authoritative reconciliation. Keep RemoteHero.act passive, raw ACTION rejected and LAN Start/gameplay disabled. No device/two-peer LAN or exact-head CI was run.

### 2026-12-04 - canonical protocol enum and explicit message routing repair (Batch 6; gameplay remains gated)

- Implementation/test commit: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850. Documentation checkpoint: e972469829b60a431454157737e999b7e7944629 (both local only; no push/PR/merge/deploy).
- Added ROOM_AUTH_CHALLENGE, ROOM_AUTH_RESPONSE, ROOM_AUTH_ACCEPTED, ROOM_AUTHENTICATED_FRAME, ROOM_AUTHENTICATED_DELIVERY and HERO_SELECT to protocol/schema.json in exact Java MessageType order. The canonical enum now has 31 message values and 23 action values.
- Classified those six values as known non-inbound Worker messages. They are rejected with correlated UNSUPPORTED_MESSAGE_TYPE; they were not added to Worker inbound handling.
- Added explicit non-routed MessageRouter switch decisions for all six. The MultiplayerManager/local LAN peer listener consumes the relevant handshake envelopes before gameplay routing; HERO_SELECT remains a client authority command, not a server gameplay notification. Regression coverage confirms they cannot create RemoteHero replicas or request gameplay resync through the generic router.
- Full server npm test: all six static schema/protocol/routing/payload guards pass, then 11 Vitest files / 509 tests / 0 failures. message-admission.test.ts 13/13. Phase 10 routing validator: 12 Worker inbound types, 19 known non-inbound values, 23 explicit Worker ACTION branches, 31 explicit Android MessageType route decisions.
- Full Core: 45 JUnit XML reports / 402 tests / 0 failures / 0 errors / 0 skipped. NativeCombatRuntimeIntegrationTest 99/99; expanded non-inbound route regression passes.
- Android Debug: :android:assembleDebug PASS (46 tasks: 5 executed, 41 up-to-date). APK 37,177,235 bytes; SHA-256 09CA4F4ED3B51147419E020E67BCC878990BA2E2B97C833CB7701579C3524A08; apksigner v1/v2 true; Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1. No local.properties was created.
- This repairs protocol vocabulary/direction parity and static routing coverage; it does not add Worker handling for HERO_SELECT or enable raw ACTION. Native MOVE remains a future actor-scoped transaction; Chasm remote individual fall remains unsupported. No device/two-peer LAN or exact-head CI was run.

### 2026-12-04 - shared Door terrain and Chasm group-transition boundary (Batch 5 audit; Native MOVE remains gated)

- Base HEAD e43c9c921b97a99c588a9cb96926351bdbc0c6d9. Door-close regression commit 3104ab89eeb2a336becf50e7b35b5ea5fc76a3f9. Docs checkpoint 56b89858e3f8c18600d2417603a077a60b8f21ba (both local only; no push/PR/merge/deploy).
- Door opening is DOOR(5)->OPEN_DOOR(6) at MOVE target; closing is OPEN_DOOR(6)->DOOR(5) at MOVE source. Server validation checks exact cell and native Terrain flags, rejecting unrelated tile edits. Remote position reconciliation does not re-run Char.move/occupyCell; publisher snapshot synchronizes tile state.
- Added source-door close regression alongside existing opening-door and remote-terrain-rejection tests. Door open + close + Chasm safe landing focused tests pass 3/3.
- Chasm FALL is a collective floor transition. Authenticated intent is checked against trusted player position and level snapshot; destination snapshot must have a safe landing; every connected living player must provide compatible transition readiness before server commits shared depth/player state. Each peer uses its local Dungeon.hero through the existing InterlevelScene flow.
- No independent RemoteHero fall: Chasm jump confirmation is static UI state, heroFall/heroLand/InterlevelScene remain Dungeon.hero-bound, and RemoteHero.act remains passive. No hero swap.
- At the first Door/Chasm audit snapshot, npm test exposed missing ROOM_AUTH_* and HERO_SELECT schema values. Batch 6 (1d66d015f4e4c0592bd0449ea2f8bb2752fb5850) repaired the canonical enum and explicit direction classifications; see the newer Batch 6 checkpoint above. Full npm test now passes 11 Vitest files / 509 tests plus all static guards.
- Core remains 45 JUnit reports / 402 tests / 0 failures/errors/skips; Android Debug build and APK v1/v2 signature were verified in prior source batch. No device/two-peer or exact-head CI run.
- Keep raw ACTION rejected and LAN Start/gameplay disabled. Door/Chasm audit does not enable Native MOVE.

### 2026-12-04 - actor-aware Native trap activation (Batch 4 PARTIAL; Native MOVE remains blocked)

- Base HEAD before slice: 80fc1c8d774c9b8db5641048f451f7f55f7b9c58. Implementation/test/docs commit: 52c48936440b586bd140b4c42f2572993e74cc6f on multiplayer-framework-core-14118577486727081892 (local only; no push/PR/merge/deploy).
- Trap.trigger(Hero) carries the Hero responsible for a cell activation. The old trigger() remains a compatibility entry point using Dungeon.hero, and default activate(Hero) delegates to the original abstract activate() so non-opted-in Native traps retain existing behavior.
- Level.occupyCell(Char) forwards its existing actor context into trap activation. Delayed TimeFreeze/TimeBubble callbacks pass their Buff.target owner directly to Trap.trigger(Hero) rather than re-entering Level.pressCell() and being delayed again.
- CursingTrap, GuardianTrap and PitfallTrap now apply player-owned effects to the triggering Hero; GeyserTrap's Hero knockback path includes RemoteHero; GrimTrap's 90%-HT damage cap applies to all Hero instances while its host death/badge branch remains local-Hero-only.
- Added three regressions: remote Hero identity reaches trap activation, legacy direct press still uses local Hero, and delayed pitfall Buff attaches to its triggering Hero. NativeCombatRuntimeIntegrationTest has 99 declarations; PitfallTrapTest has 4.
- Full Core: 45 JUnit XML reports / 402 tests / 0 failures / 0 errors / 0 skipped; :core:test PASS. Focused Native/Pitfall reports: 99/99 and 4/4.
- Android Debug: :android:assembleDebug PASS, 46 actionable tasks (7 executed, 39 up-to-date). APK 37,177,136 bytes, SHA-256 4F8CB84DDB7805AE8C257E6099A1BE6697C2A83BE59415450F1BDA40108CB355; apksigner v1/v2 verification passed. Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1. No local.properties was created; SDK was passed through environment variables.
- Actor context remains partial. DisarmingTrap depends on process-global quickslot state; WarpingTrap reads Dungeon.hero and mutates shared visited/mapped state; several projectile/rockfall/explosive traps preserve host-only game-over/badge logic. Door and Chasm shared-world behavior is not made actor-scoped. Remote Pitfall attaches its delay to the guest, but remote floor transition remains unsupported.
- Do not treat this as Native MOVE or open multiplayer gameplay. Hero.act()/dispatcher remain Dungeon.hero-bound; no actor-scoped action transaction/rollback or production EVENT_BATCH producer exists. Raw ACTION remains rejected and LAN Start/gameplay stays disabled. No device/emulator/ADB/two-peer or exact-head CI acceptance was run.

### 2026-12-04 - boss-level cell-occupancy guard audit (source-only; Native MOVE remains blocked)

- Audit base: b93161c9865a53da2834136dcad943d6486a2955 on multiplayer-framework-core-14118577486727081892. Documentation-only result; no Java source/tests changed and no push/PR/merge/deploy.
- Reviewed every Level subclass override: CavesBossLevel, CityBossLevel, HallsBossLevel and PrisonBossLevel gate boss sealing/progression on exact ch == Dungeon.hero; PrisonLevel gates Wandmaker quest-music updates the same way.
- The exact-identity gates are necessary. CityBossLevel.seal() and PrisonBossLevel.progress() directly consume Dungeon.hero and host camera/input state. Do not broaden these guards to ch instanceof Hero or execute boss progress on a RemoteHero.
- The encounter methods still contain shared-world effects (boss creation, terrain/doors, statistics, music, observations and some spawn-cell displacement). These need a host-authoritative event/transaction contract before remote movement can rely on them.
- All overrides delegate normal cell occupancy to Level.occupyCell(ch), whose actor context remains partial: Rejuvenating Steps and trap/plant delay ownership are actor-specific, while chasm/fall and other shared cell effects are not a complete per-actor movement transaction.
- No dedicated boss-level runtime tests exist in this slice; existing NativeCombatRuntimeIntegrationTest covers base Level actor context only. This is a source/callsite audit, not runtime acceptance.
- Native MOVE and LAN gameplay remain blocked. Next bounded audit: trace Trap.trigger(), Door and Chasm paths for implicit process-local Hero reads and actor/world-event ownership.

### 2026-12-04 - PitfallTrap delayed-victim type guard (Batch 4 PARTIAL; remote floor fall still unsupported)

- Implementation/test commit: 6b52fb663461bdd7b4626757fe4d9f8f4a61a108 (local only; no push/PR/merge/deploy).
- Permanent documentation and gate references: 5828a900502afba90382a82392c6510148aa5217 (local only).
- PitfallTrap.DelayedPit now classifies victims by Native type: the local Dungeon.hero is still queued for the room-wide floor transition; Mob actors still use Chasm.mobFall; non-local Hero/RemoteHero actors are not cast to Mob and are left on the current floor cell. This prevents a delayed-pitfall ClassCastException without enabling remote floor transitions.
- Added PitfallTrapTest with three cases: RemoteHero fail-closed/type safety and no host transition, unchanged local Hero transition request, and unchanged Mob Chasm death.
- Full local verification: :core:test PASS, 45 JUnit XML reports / 399 tests / 0 failures / 0 errors / 0 skipped; PitfallTrapTest 3/3 PASS. :android:assembleDebug PASS (46 tasks: 7 executed, 39 up-to-date). APK 37176931 bytes, SHA-256 99F0EBF112823FB58333E33EA3AD1B78EBFB48B13E69E1C3D348B7AB1CE53F2A; v1/v2 signature verification passed; Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
- This is a crash guard, not fall support. Chasm.heroFall and InterlevelScene FALL still operate on Dungeon.hero; remote actors remain unable to perform per-actor floor transitions. Raw ACTION remains rejected and LAN Start remains disabled.
- No emulator/ADB, physical-device, Wi-Fi/two-device or exact-head CI acceptance was run. Batch 4 and Phases 15/16/20/21/22 remain OPEN; Phase 23 remains user-led.

### 2026-12-04 - actor-owned Rejuvenating Steps and cooldown projection (Batch 4 PARTIAL; gameplay still gated)

- Implementation/test/deep-documentation commit: a9be7bfa17d7bb6e26cb4959fe4114e709d07ca5 (local only; no push/PR/merge/deploy).

- Level.occupyCell(Char) resolves Rejuvenating Steps admission and talent points from the Hero that actually occupies the cell, including a RemoteHero. Furrow counter gain (3 - points) and cooldown duration (15 - 5 * points) use that actor. Talent.RejuvenatingStepsCooldown.iconFadePercent() reads the Hero owning the Buff through target.
- Native HighGrass.trample() remains authoritative for final terrain: Huntress keeps FURROWED_GRASS; Warrior leaves GRASS. Shared Regeneration.regenOn() floor-lock behavior remains shared-world state. Direct public pressCell(int) and non-Hero occupancy keep the local-Hero fallback.
- Added remoteHeroRejuvenatingStepsUsesItsOwnTalentPointsAndCooldown and remoteHeroCannotBorrowLocalRejuvenatingStepsTalent. NativeCombatRuntimeIntegrationTest now has 97 @Test declarations. The headless fixture supplies a Noosa Game without an active Scene, restores prior globals, and uses cursed Native Naturalism to suppress random loot in these tests only.
- Full local acceptance: :core:test PASS, 44 JUnit XML reports / 396 tests / 0 failures / 0 errors / 0 skipped. Isolated LanHostAnnouncerTest PASS after a one-off timing failure during an earlier full-suite attempt. :android:assembleDebug PASS (46 tasks: 5 executed, 41 up-to-date). APK 37176619 bytes, SHA-256 86C591DE5E78B4716AC5997BEE4416D94324CCECA1D2B0BC0DBADC09897DD464; v1/v2 signature verification passed; Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
- This remains a single actor-scoped cell-effect prerequisite, not movement support. Base Chasm/fall remains unsupported; boss-level occupancy entry guards have since been source-audited as exact local-Hero checks, while their shared encounter effects still lack an actor-scoped authority transaction. Hero.act(), dispatcher, authoritative action transaction/rollback and EVENT_BATCH production remain open. Raw ACTION remains rejected and LAN Start remains disabled.
- No emulator/ADB, physical-device, Wi-Fi/two-device or exact-head CI acceptance was run. Batch 4 and Phases 15/16/20/21/22 remain OPEN; Phase 23 remains user-led.

### 2026-12-04 - actor-scoped floor-cell effect foundation; Native MOVE and LAN gameplay remain blocked (Batch 4 PARTIAL)

- Implementation/test/deep-documentation commit: 8655dd1782801abaee8aacc47fdb1962c97d5581 (local only; no push/PR/merge/deploy).

- Level.occupyCell(Char) now carries the actual Hero occupant into the private cell-press path. Trap/plant delay checks resolve Swiftthistle.TimeBubble and TimekeepersHourglass.timeFreeze on that actor. Public direct pressCell(int) and non-Hero occupancy preserve the existing local-Hero behavior. Remote trap activation does not interrupt/reset the unrelated Dungeon.hero.
- Focused Native regressions cover host-versus-RemoteHero TimeBubble ownership, local Hero non-interruption, and unchanged Mob/local-Hero behavior. NativeCombatRuntimeIntegrationTest now has 95 @Test declarations.
- Full local verification: :core:test PASS, 44 JUnit XML reports / 394 tests / 0 failures / 0 errors / 0 skipped; :android:assembleDebug PASS (46 tasks: 5 executed, 41 up-to-date). APK 37,176,833 bytes, SHA-256 02CBECEAA2EBECF0EDA207B21A1DF154B348E91502D2BD04E51B40EEE611DF53; v1/v2 signature verification passed. Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
- This is only a floor-cell actor-context prerequisite. Hero.act()/dispatcher, global Hero reads in other Level/Chasm/subclass effects, the Native action executor, request/commit transaction, rollback and EVENT_BATCH producer remain unimplemented. Raw ACTION stays rejected and the LAN gameplay-unavailable gate stays enabled.
- No emulator/ADB, physical-device, Wi-Fi or two-device test and no exact-head CI were run. Batch 4 and Phases 15/16/20/21/22 remain OPEN; Phase 23 remains user-led.

### 2026-12-03 - LAN production host wiring verified; Native guest-action execution remains the blocker (Batch 4 PARTIAL)

- **Correction to historical Batch 3/early Batch 4 notes:** production local-host wiring is now present. `MultiplayerSetupScene.startMultiplayerSession()` invokes `MultiplayerManager.configureLocalLanHost(...)` before `LANTransport.startServer(...)`; `MultiplayerManager.onConnected()` activates the Native seed, installs `LocalRoomAuthorityCommandPort` and creates the room. Guest Setup parses `LanRoomInvitation`, and `WndMultiplayerLobby` copies a one-use invitation assembled from local host addresses and the authority ticket. Do not report SetupScene/host invite wiring as absent.
- The current production boundary is therefore transport + authenticated lobby, not just a listener seam: host-generated connection IDs map to authority Sessions, HMAC frames are validated, and signed output is delivered to the exact recipient. Native Hero guest bootstrap and lobby-only resume are implemented and locally committed. Neither makes the room playable.
- **Verified Native gameplay blocker:** `Hero.act()` tracks multiplayer only for `this == Dungeon.hero`; `MultiplayerActionDispatcher` resolves the acting Hero from `Dungeon.hero`; `RemoteHero.act()` overrides the method and only spends `TICK`. `LocalRoomAuthority.NativeRoomAuthorityPort` has no guest-action commit operation and `SPDNativeRoomAuthorityPort` does not produce an action commit/event batch. Calling `Hero.act()` for a RemoteHero would still enter global/local-Hero code paths, so simply queuing a `HeroAction` or forwarding authenticated ACTION is unsafe.
- `MessageRouter` already consumes EVENT_BATCH with a maximum of 128 rows, safe positive sequences, duplicate conflict checks, contiguous sequence/tail validation, per-event rollback baselines and commit-after-success. The missing component is a server-side Native action executor/producer, not a second client event parser. LocalRoomAuthority continues to reject client ACTION/LEVEL_DATA/LEVEL_READY/COMBAT_REQUEST and client-forged EVENT_BATCH/SNAPSHOT/ACTION_ACCEPTED.
- **Required next slice:** actor-scoped Native execution over the shared Dungeon world (without temporarily swapping the singleton `Dungeon.hero`), initially one explicit supported action; host-side precondition validation from authenticated member + bootstrapped RemoteHero; Native execution and rollback; authoritative contiguous event production; idempotent request commit; sender-only ACTION_ACCEPTED and exact-recipient EVENT_BATCH delivery; client reconciliation through the existing MessageRouter; automated host/guest rollback/replay/sequence tests. Keep the LAN gameplay-unavailable gate until those tests pass. Full contract: `docs/multiplayer/LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md`.
- Local source inspection only for this audit. No code or test was modified in the gameplay bridge; no ADB, emulator, Wi-Fi or two-device test was run. Batch 4 and Phases 15/16/20/21/22 remain OPEN; Phase 23 remains user-led.

### 2026-12-03 - Batch 4 lobby-only LAN resume credential rotation (PARTIAL; gameplay remains gated)

- A guest authenticated with a one-use invitation derives an opaque resume credential from the authenticated session key. The credential itself is never transmitted; the authority stores only its SHA-256 hash. The Manager retains the guest token only after a signed `ROOM_STATE` confirms that the authority-assigned identity is a connected roster member.
- A returning guest proves possession with a fresh challenge-bound HMAC over the stable player ID and the host-generated authority/connection/challenge/nonce transcript. The host accepts only a known disconnected member in an open `LOBBY`, and rejects a concurrent active socket. Successful `JOIN_ROOM` rotates the host-side hash; the guest commits its new token only after the authenticated roster projection. A previous token remains valid for 60 seconds after rotation solely to tolerate a lost JOIN/ROOM_STATE acknowledgement.
- Resume challenges are bounded to 30 seconds; a disconnected current credential expires after 24 hours. Explicit guest LEAVE clears the locally retained token after authenticated roster removal; room closure clears it immediately. Mutable temporary key buffers are wiped on teardown/derivation completion.
- **Durability limit:** the guest token is held in process memory only, and authority credential hashes are in-memory. This slice handles socket reconnect while both the guest app and host authority remain alive. App restart, host restart, and in-match resume are not supported by this path.
- Final verification: 392 Core tests across 44 XML reports, zero failures/errors/skips; combined `:core:test :android:assembleDebug` BUILD SUCCESSFUL (49 tasks, 7 executed, 42 up-to-date); APK 37,176,808 bytes, SHA-256 `B8FD17EEB6EA989297BEC254692CC9209ABB0E46468FCA6ACD6C464F2B53A272`; APK v1/v2 signatures verified. No device/ADB/Wi-Fi/two-device test was performed.
- **Still OPEN:** authenticated typed Native gameplay action/commit and ordered event generation/delivery, ongoing guest state convergence, publisher handoff, transactional in-match leave/disconnect, durable reconnect across process restart, and two-device LAN acceptance. `HeroSelectScene` must keep the LAN gameplay-unavailable gate. Batch 4 and Phases 15/16/20/21/22 remain OPEN; Phase 23 remains user-led.

### Batch 4 guest Native Hero bootstrap - 2026-12-03 (partial; LAN gameplay remains gated)

- The production `SPDNativeRoomAuthorityPort` now accepts a guest READY proof only for a connected member in the server-authored room roster and only when the proof class matches the member's selected class and the bounded Native Hero preflight succeeds. The host restores the guest into an isolated candidate `RemoteHero`, checks the restored Native projection against the supplied proof, then commits the candidate; an invalid candidate is cleaned up without replacing the current replica. Repeated proof cannot replace a verified remote Hero.
- Room-state roster reconciliation creates only `RemotePlayer` metadata; it does not fabricate Hero Actors. Host snapshots omit guest rows until their Native Hero is authenticated and bootstrapped. A restored remote Hero is marked verified only after validation and proof round-trip.
- Remote proof equivalence ignores process-local Actor IDs/times and item quickslot positions, plus the sending device's run-global potion/scroll knowledge and QuickSlot UI projection. It continues to compare owned item bundles/index/economy, combat statistics, Buff bundles/cooldowns, and Native class. Local-player proof continues to check its process-local status/QuickSlot fields.
- Belongings restore is nested-safe and records the restoring Hero owner; Item restore can no longer let a guest replica overwrite the host's global `Dungeon.quickslot`.
- Verification: complete Core suite 389/389 across 44 JUnit XML reports (0 failures/errors/skips); focused Native proof/authority/real Hero round-trip tests pass; `:android:assembleDebug` passes in the same Gradle invocation (49 tasks, 6 executed, 43 up-to-date). APK is 37,171,617 bytes, SHA-256 `3AC094D8324F6AC232CE8FD422BEE5DC8CAB92D84712C347EE32CEE4241AACFF`; v1/v2 signature verification passes. No device or two-client LAN test.
- **Still OPEN:** authenticated typed Native gameplay command/commit and ordered event generation/delivery, guest runtime state convergence after the initial proof, secure reconnect/resume challenge-secret lifecycle, publisher handoff, in-match leave/disconnect, and two-device LAN acceptance. `HeroSelectScene` must keep the LAN gameplay-unavailable gate. Batch 4 and Phases 15/16/20/21/22 remain OPEN; Phase 23 stays user-led.

### Batch 3 local room authority foundation ` 2026-12-01 (partial architecture milestone; all gameplay phases retain their existing status)

- A transport-independent command-port boundary, in-process local authority state machine, authenticated invitation/session primitives, bounded requestId replay protection, native-commit contracts, shared Java/Worker policy fixture and unified typed authority routing are implemented locally on the sole permitted branch. Parent HEAD at start: `58e8be218fbcfe0d5a3a51bb9ec2ab4f10446e3a`.
- Local automated evidence: Core 329/329 (35 reports, no failures/errors/skips); Worker 508/508 across 11 files plus all six validators; TypeScript build PASS; Android Debug APK PASS (37,132,969 bytes; SHA-256 `08D9C9A250472C128D23817755A95E2D2700F2A165A8D685D5BA5139EB4549CE`).
- Historical Batch 3 boundary at the time of that checkpoint: no TCP/UDP LAN or Bluetooth RFCOMM adapter was connected, and the production Native adapter had not yet been added. The later 2026-12-01 Batch 4 continuation below supersedes that Native-adapter status; it still does not close Phases 15/16/20/21/22. See `docs/multiplayer/LOCAL_ROOM_AUTHORITY_FOUNDATION.md`.
- Source, tests and protocol fixture are committed locally as `76a4fdf8e40d43c7061e38eed41797a74b9c3e85`; no push, PR, merge or deployment.

### Phase 11-B closeout — 2026-11-15 (implementation and exact-head CI verified)

- **Repository / only working branch:** `majd7772233-a11y/shattered-pixel-dungeon-ar` / `multiplayer-framework-core-14118577486727081892`.
- **Phase 11-A role:** historical characterization tests remain as regression guards; their old "gap accepted" assertions are superseded by Phase 11-B tests and current source behavior.
- **Code/test HEAD:** `2574489ff25e6f1fedc1e21718161bc5a7a1b230`; exact-head CI [43731016036 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43731016036).
- **Phase 11-B code/test SHA:** `2574489ff25e6f1fedc1e21718161bc5a7a1b230`; exact-head CI [run 43731016036 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43731016036).
- **Android event application:** EVENT_BATCH rows are validated and normalized before application; exact duplicate sequences are applied once, conflicting duplicates reject, rows are sorted into ascending order and must form the complete contiguous range beginning at the last applied sequence + 1. The envelope sequence must match the batch tail. Gaps, malformed rows or invalid application request full recovery without advancing the applied watermark. Per-event rollback baselines protect the live native world; applied sequence commits only after successful application. EVENT_SKIPPED consumes its valid sequence without changing the world. Stale snapshots are rejected before live restore.
- **Worker request identity:** processed_actions stores canonical request fingerprints and delegated-completion identity. Exact retries from the same player with equivalent payloads replay the recorded result; reuse by another player or with different action/payload is rejected as REQUEST_ID_CONFLICT. Object-key ordering does not change a canonical fingerprint. Legacy processed-action rows are retained through idempotent column migration.
- **Atomic ACTION boundary:** the covered Durable Object ACTION path uses transactionSync. Persistent state/claims, processed-action receipt, event, sequence and world-time changes roll back together on failure. Success ACKs and broadcasts are held until commit; the transaction path fails closed when synchronous transactions are unavailable.
- **Recovery policy:** reconnect replays only a complete contiguous retained range of at most 50 events for an eligible non-current publisher; otherwise the server sends a full SNAPSHOT. RESYNC remains a full-SNAPSHOT path.
- **CI:** Backend TypeScript build and 10 Vitest files / 740 reported executions passed; Android JVM tests and Debug APK compilation passed; Durable Object runtime SQLite integration passed 4/4. The 740 count includes mirrored/generated TS/JS executions and is not a count of unique source scenarios.
- **Boundary:** 25 canonical message values and 23 action values remain unchanged; no protocol schema expansion or native SPD gameplay formula change is claimed. No production Worker deployment or physical two-device session is claimed.
- **Phase status:** Phases 1-13 are CLOSED for implementation and automated acceptance within their documented support boundaries. Phase 13 delivered lifecycle-v1 room authority, in-game lobby, validated server roster, render-thread message routing, native gameplay gate, abrupt owner-loss handoff, all-member readiness-proof invalidation and authenticated former-owner resume with credential rotation and roster replacement. Local evidence: backend 372 unique TypeScript source scenarios / 744 reported Vitest executions; Durable Object SQLite 17/17; Android core JVM 141/141; full Debug APK build PASS. Exact-head GitHub Actions run 1272 [https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44149425355] passed Backend, Android and Durable Object SQLite on fbf46ef15a1ec4554710a43894cfa4969c3176a7. Emulator-visible host/join/lobby acceptance is deferred to Phase 20 and RTL/touch/layout review to Phase 21. Production Worker deployment remains Phase 22; physical-device playtesting remains Phase 23.

### Current Phase 14-A checkpoint — 2026-11-18 (CLOSED; aggregate SNAPSHOT cap, atomic preflight and all local suites PASS)

- **Repository / only working branch:** majd7772233-a11y/shattered-pixel-dungeon-ar / `multiplayer-framework-core-14118577486727081892`.
- **Phase status:** Phase 14-A is CLOSED. Parent Phase 14 remains OPEN; Phase 14-B1 is closed with exact-head CI and 14-B2 render-thread dispatch is closed with exact-head Actions run 44487454618 (3/3) on `11b5c79d207e21798ff7e441744cb422a43e4d8c`. Android network/background lifecycle and live Worker smoke remain.
- **Aggregate snapshot contract:** Android's existing frame ceiling remains 16,777,216 bytes. Server full-SNAPSHOT maximum is **15.5 MiB / 16,252,928 UTF-8 bytes**, 512 KiB below Android. Nested payload JSON is measured before serialization and the full escaped envelope is measured before sending.
- **Atomic rejection:** LEVEL_DATA, ACTION, JOIN_ROOM, READY, MATCH_START and projected floor transitions preflight the resulting snapshot before SQLite commit or authoritative floor mutation. Initial WebSocket handshakes and authenticated reconnects preflight before token rotation/connection acceptance and return HTTP 413 on oversize. Over-budget states return `SNAPSHOT_TOO_LARGE`; they are not committed or silently truncated. RECONNECT/RESYNC and room-resume failures surface explicit size errors.
- **Single canonical serializer:** all production full-SNAPSHOT paths use `MatchRoomSnapshots.buildSnapshotMessage`; lifecycle-v1 snapshots include only connected durable room members. Incoming text frames above 16 MiB UTF-8 are rejected before JSON.parse.
- **Replay evidence:** send newest 200 replay events in ascending order; retain all SQLite rows including LifeLink proof evidence. Regression: 515 stored rows remain while RESYNC sends 200.
- **Local backend:** `npm test` — all schema/routing guards and **380 Vitest tests / 6 files passed**. `npm run build` / TypeScript passed; `noEmit:true` avoids compiler-generated JS in the TS source tree.
- **Real Durable Object:** Cloudflare Workers + SQLite integration **17/17 passed**.
- **Local Android/JVM:** full `gradlew.bat test assembleDebug` — **BUILD SUCCESSFUL**, 57 tasks; 11 core JUnit reports / **159 tests / 0 failures / 0 errors / 0 skipped**. Debug APK 36,949,480 bytes; SHA-256 `A05D0A2B1FE4A0C8AD36402935594E548222CCF533939DE7DF9355836BE5190C`.
- **Maximum-collection fixture:** 100×100 cells, 512 mobs, 10,000 heaps/traps/plants/visited/mapped positions, four players and 2,060 stored DB rows. Measured: inner native level JSON **13,631,699 bytes**; complete LEVEL_DATA **14,613,062 bytes**; complete SNAPSHOT **15,664,067 bytes**. This is 588,861 bytes below server cap and 1,113,149 bytes below Android cap.
- **Byte-boundary tests:** exact 15.5 MiB accepted; one more byte rejected; nested oversize rejected before serialization; exact UTF-8/JSON parity verified for Arabic, accents, emoji, lone surrogates and controls.
- **Exact-head CI:** commit `0f0d84e24ecbdc3253ae17d6a2d613c4513cac28` passed all three required jobs in [Actions run 1285 / 44353955443](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44353955443): Backend typecheck/tests, Android Debug APK compile and Durable Object SQLite rollback/eviction.
- **Not claimed:** no production Worker deployment, live hosted room/session smoke, emulator UI run, or physical-device match. Those remain outside 14-A.
- **14-B:** IN PROGRESS. 14-B1 callback/transport lifecycle safety has exact-head CI acceptance. 14-B2 generation-safe render-thread dispatch is CLOSED with exact-head CI run 44487454618 (3/3). Next bounded slice is Android network/background lifecycle and service-level Worker smoke (14-B3).

### Historical Phase 10-C continuation checkpoint — 2026-11-14 (superseded by Phase 10-D/10-E and formal Phase 10 closeout)

- Repository/only working branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892.
- Live code/test HEAD audited for Phase 10-C: 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5; this is newer than the user-supplied c8998912005e458fac7a8776618b073f33f4d642. Do not reset to the older checkpoint.
- Exact-HEAD CI [43512831773 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43512831773): Backend typecheck/build + 10 Vitest files / 708 executions; Android JVM tests/Debug APK; three Durable Object SQLite integration tests — all passed.
- Phase 10-A: canonical 25-message / 23-action enum and version parity complete at d8938190960af64d6efc70f4625a7411bfa3b7de, CI [43485367695](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43485367695).
- Phase 10-B: 25-message/23-action route inventory, eight actual Worker ingress types versus 17 known non-inbound types, fail-closed Worker ingress and static/test guards complete at d16be138d74bb9930777f5352efbeae3291070c6, CI [43494769215](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43494769215).
- Phase 10-C: Android envelope/parser parity, transport-scoped legacy envelope compatibility, fail-closed HeroAction mapping, and behavior-specific MessageRouter/RemotePlayerActionReceiver tests are complete at the audited code/test HEAD above; exact-head CI passed.
- At the time of this historical checkpoint, Phase 10 remained OPEN and 10-D was next. The subsequent 10-D and 10-E slices completed the remaining accepted route/payload inventory scope; the current CLOSED state is recorded in the active Phase 10 checkpoint below. Do not infer that 10-D is still next.
- RemotePlayerActionReceiver remains present and unchanged; PLAYER_LEFT still performs required Actor/Mob-target/Buff/sprite cleanup. Do not remove/move it without dedicated equivalence tests for each behavior being migrated.
- No deployed production Worker smoke test or physical two-device match is claimed. These remain Phases 22–23.


### Historical continuation checkpoint — 2026-11-09 (superseded by 2026-11-13)

- **Repository/branch:** `majd7772233-a11y/shattered-pixel-dungeon-ar` / `multiplayer-framework-core-14118577486727081892`. No new branch and no merge to `main`.
- **Exact tested code/test HEAD:** `b68b66e686b98dbf343997202b215e2c828b7b89`; exact-head GitHub Actions [run 42777941791 — success](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42777941791). Backend TypeScript build and 644 Vitest executions across eight files passed; Android JVM tests and Debug APK compilation passed. Mirrored TS/JS suites mean executions are not unique scenario counts.
- **Publisher-side Poison capture:** LifeLink Mob callbacks during a native Poison actor tick are buffered by `MultiplayerManager` instead of being emitted as separate `SYNC_MOB_STATE` writes. `NativeMobCombatDelta` carries complete publisher-local before/after Mob deltas, stable entity IDs, bundles, Buff/shield values and a JSON-array loot snapshot.
- **Single-request outcomes:** nonlethal Poison submits one `SYNC_HERO_STATE` / `BUFF_TICK` action with Hero and linked Mob results. If the same Poison callback kills the local Hero, the Hero environment-death action is enriched with the same pre-state/baseline/Mob batch because no later Buff tick will occur.
- **Scoped SQL transaction:** `MatchRoom.handleAction` wraps exactly these publisher Poison LifeLink batch shapes in `state.storage.transactionSync`. Mob rows/deletions, level snapshot/heaps, Hero/player HP and state, reward claims, event, deduplication record, sequence and world time are committed together. If storage cannot provide `transactionSync`, the batch is rejected; a thrown error rolls SQL back and restores the in-memory sequence/world-time checkpoint. Other action families retain their existing transaction behavior.
- **Validation/authority:** trusted Hero LifeLink Actor IDs are resolved through the complete authoritative level snapshot to stable Mob entities. Mob SQL pre-state, native bundles, HP/HT/position/shields/Buffs, dead-Mob tombstones, exact allowed loot cells and trusted reward inputs are checked before commit. Non-publishers cannot author LifeLink Mob deltas from process-local Actor IDs.
- **Non-publisher fail-closed regression:** an empty Mob-delta Poison tick is still rejected when the trusted Hero carries LifeLink references; the server returns `BUFF_TICK_MOB_AUTHORITY_REQUIRED` and leaves Hero, Mob, reward and sequence state unchanged. This closes the gap where the Mob delta was empty but the sender's process-local Actor IDs still could not authorize a shared effect.
- **Android rejection/recovery regression:** a non-publisher Poison tick does not change local Mob HP; its predicted Hero split-damage action is rejected, and a matching ERROR for `SYNC_HERO_STATE` triggers RESYNC. The JVM test now passes a server-format full `SNAPSHOT` through `MessageRouter` and verifies Hero HP, stable Mob identity/HP, Poison/LifeLink Buff instances and exact actor clocks restore. The envelope is assembled in the test from native level export and saved pre-tick Hero state, not fetched from a live Worker. Remote/non-publisher LifeLink execution remains unsupported.
- **Integration regressions:** actual MatchRoom handler tests cover nonlethal publisher tick + Mob damage, replay via a fresh request ID, lethal Hero death, rollback on final event insertion failure, forged unrelated heap positions, non-publisher rejection with both changed and empty Mob deltas. They use a deterministic in-memory SQL adapter, not the actual Cloudflare Durable Object SQLite runtime.
- **Wire/diagnostic fixes:** the native Mob delta emits `heaps` as an array; JSON object-end parsing handles escaped strings/nested braces; native Buff failures return specific validation error codes.
- **Atomic failure response:** the WebSocket wrapper now returns the failed request's `requestId` and current room `sequence` when the scoped SQLite transaction throws and rolls back. The caller can therefore clear its pending Hero request and request RESYNC rather than waiting indefinitely. A handler-level WebSocket regression forces the final event insert to fail and verifies both rollback and the correlated `ERROR`.
- **Post-commit network delivery:** the scoped batch temporarily queues `ACTION_ACCEPTED`, `broadcastWithFOV` and room broadcasts, then flushes them only after SQL commit. A forced post-write hook exception rolls back without leaking a success ACK or event; a success test checks accepted-before-FOV delivery and confirms the original sender socket remains excluded despite the transactional WebSocket proxy.
- **Poison shield-priority validation:** the server now mirrors native descending shield priorities: tier 2 (`WarriorShield`/`BlockBuff`), tier 1 (`AscendBuff`/`DivineShield`), tier 0 (`Barrier`). It derives the incoming hit from Hero HP/aggregate-shield conservation and proves each tier is consumed before any lower tier. Per-class detach-at-zero behavior is enforced. Backend tests include valid full-tier consumption and forged attempts to bypass priority 2 and priority 1; Java executes the native pipeline with all three tiers active.
- **All native Hero Buff ticks now commit atomically:** every `SYNC_HERO_STATE` `BUFF_TICK` with the expected native envelope enters `transactionSync`, so Hero state, player HP, processed request, event, sequence and outbound messages cannot split on a late SQL error. Validation remains source-specific; the wrapper does not broaden accepted effect classes. A Healing rollback regression proves the HP/Buff/player/event/sequence checkpoint is restored on final event insertion failure.
- **Snapshot serializer fix:** `SPDLevelSnapshot.buildLevelJson()` disables libGDX prototype elision so required default-valued schema fields and empty arrays are included in complete level JSON. Android regression checks schema version, branch zero, explicit false lock flag, tile position zero and required collections before submitting the snapshot through the client router.
- **Fail-closed exclusions:** level-up XP and `Hero.earnExp()` item callbacks, Unencumbered Spirit, UnarmedAbilityTracker, RemoteHero/player LifeLink and non-publisher Mob writes remain unsupported. No protected Java file (`Hero.java`, `Mob.java`, `WorldSnapshot.java`) was changed.
- **Historical remaining Phase 9 work at the 2026-11-09 checkpoint only (superseded by the 2026-11-13 closeout):** real Durable Object/SQLite integration, crash/restart/authority handoff, XP level-up/item callbacks, Monk talent/ability variants, RemoteHero links, reconnect/expiry edges, more consumables and overlapping DOT/HoT/shield/detach callbacks, malformed/replay/resync. These were subsequently implemented and tested where included in the accepted Phase 9 scope, or explicitly retained as fail-closed exclusions. This is not current Phase 9 backlog. No live Worker smoke test or physical two-device match was claimed at that historical checkpoint.


### Historical continuation checkpoint — 2026-10-31 (superseded by 2026-11-09)

- **Repository:** `majd7772233-a11y/shattered-pixel-dungeon-ar`.
- **Working branch:** `multiplayer-framework-core-14118577486727081892`; never merge to `main` unless the user asks.
- **Latest tested gameplay code/test SHA:** `d1c2f180f29846ce16d20c010a38805754b9b70f`. Exact-SHA CI [41240428476](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41240428476) passed Backend typecheck/tests and Android JVM tests/debug APK compilation.
- **Phase 8:** complete for implementation and automated acceptance on `e36bc8030755050e3eae3d45ccab4db1040a65f5`; [CI 41230208577](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41230208577) passed 472/472 Vitest tests, Java tests and Android debug APK compilation.
- **Phase 9 status at this 2026-10-31 historical checkpoint:** in progress and not complete at that time. Its implementation/verification commits were: `4f383d560d728c25a9894dc80e498f8954732098` ([CI 41240321050](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41240321050)) and `d1c2f180f29846ce16d20c010a38805754b9b70f` ([CI 41240428476](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41240428476)); both exact-SHA workflows passed.
- The current code parses native nested Hero Buff classes from the wider SPD package while keeping non-source rows immutable. It narrowly permits Frost/MagicalSleep removal during an effective-damage Hunger/Poison tick. Poison LifeLink Mob damage is accepted only as a two-event sequence: the existing Mob damage event commits the Mob result once, and the later Hero Buff tick correlates an accepted `LifeLink`-source `CHAR_DAMAGED` event from that Poison tick without reapplying Mob HP, SQL, death, or loot writes. Background Levitation expiry remains rejected because native detach occupies the Hero's tile.
- Still open: Wand.Charger/Recharging with exact per-wand charge and scheduler validation; BrokenSeal.WarriorShield, Blocking.BlockBuff and Berserk tick behavior; other damage side effects and linked/dead targets; broader consumable-effect lifetimes; concurrent ticks, exact-once/replay, expiry boundaries and reconnect/resync timing.
- **Next action:** complete the Wand.Charger/Recharging audit against native wand, RingOfEnergy, Regeneration and inventory bundles. Do not accept a charge tick until the server can bind it to one owned wand and validate the native formula and complete before/after item delta.
- No deployed Worker end-to-end smoke test or physical-device multiplayer match was performed; these remain Phases 22 and 23.

### Historical checkpoint — 2026-10-29 (superseded)

- **Repository:** `majd7772233-a11y/shattered-pixel-dungeon-ar`.
- **Working branch:** `multiplayer-framework-core-14118577486727081892`; never merge to `main` unless the user asks.
- **Branch head before this documentation checkpoint:** `21af4f37d821c8b01bc00efd4377869231c720bb` (documentation-only; parent `dd1e488306e1214fa266d1abd12ebcfb745c7183`).
- **Latest tested gameplay code/test SHA:** `9c2bf9c520a7f18067a331e14461ff2eefb9b8a6`. Exact-SHA GitHub Actions [run 40909964645](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40909964645) passed backend TypeScript build/tests and Android JVM tests/debug APK compilation.
- **Exact stopping point:** the user resumed Phase 6 and then asked for a cross-conversation checkpoint. Re-reading the live roadmap and code confirmed Phase 6 already complete. This continuation was a read-only audit and made no gameplay-code changes.
- **Phase 6:** complete for implementation and automated acceptance on `859be3d6b1aea3b3fe13802fe9298d2344162edc`; exact-SHA CI [40508581979](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40508581979) passed. Coverage includes full/partial DROP quantities, stable source/result identities, stack-compatible merges, quickslot remainders, per-item heap reconciliation, replay rejection, and native projectile `HEAP`/`PIN_CUSHION`/`CONSUMED` outcomes.
- **Phase 7:** the next phase, currently open, with partial implementation already present. Current changed files since the Phase 6 checkpoint are `Shopkeeper.java`, `Food.java`, `Potion.java`, `Scroll.java`, `Wand.java`, `MultiplayerActionDispatcher.java`, `MultiplayerManager.java`, new `NativeItemUse.java`, `NetworkActionType.java`, `SPDLevelSnapshot.java`, `AlchemyScene.java`, `WndTradeItem.java`, `protocol/schema.json`, `server/src/index.ts` and `server/src/index.test.ts` under their existing repository paths. Audit the actual full paths/source before editing.
- **Latest regression fix:** `9c2bf9c520a7f18067a331e14461ff2eefb9b8a6` fixed the Phase 7 mining-buff validator argument contract by passing serialized JSON strings rather than parsed objects; validation was not weakened.
- **Backend count:** each mirrored test file (`index.test.ts` and generated `index.test.js`) passed 203 executions; that is 203 mirrored source cases, 406 executions total, not 406 unique tests.
- **Next action:** in the new conversation, read `GPT.md` and the full Phase 7 scope first. Finish and verify every remaining item-economy criterion against native SPD behavior—consumption/food/potions/scrolls, equipment and quickslots, atomic shop sale/purchase and currency/key costs, alchemy/mining/abilities, safe rejection/resync—and add positive and negative regressions. Run CI against the exact final source SHA, then synchronize both docs. Do not reimplement Phase 6 unless a concrete uncovered issue is proven.
- **Verification limits:** no deployed Worker end-to-end test and no physical-device multiplayer match was performed. Phase 22 remains the deployed-service preflight; Phase 23 remains the user-led physical-device playtest. Phases 1–6 are complete; Phases 7–23 remain open.


## Architecture Reference

For maintained, source-grounded architecture and edit-impact guidance, start at docs/multiplayer/README.md. Batch 2 adds ANDROID_NATIVE_INTEGRATION.md, SERVER_VALIDATION_AND_STORAGE.md, PROTOCOL_MESSAGE_CATALOG.md, TEST_MATRIX.md, SESSION_RECOVERY_AND_SECURITY.md, and SOURCE_FILE_REFERENCE.md. The temporary three-batch tracker separates Markdown documentation from the later large-source analysis. These documents accelerate discovery but do not supersede source at active HEAD.

- Native engine: Actor.java, Char.java, Hero.java, Mob.java, Level.java, Dungeon.java, GameScene.java.
- Snapshot/reconciliation: multiplayer/SPDLevelSnapshot.java and multiplayer/WorldSnapshot.java.
- Session/event/routing: multiplayer/MultiplayerManager.java and multiplayer/MessageRouter.java.
- Legacy overlapping receiver to audit/migrate: multiplayer/RemotePlayerActionReceiver.java.
- Native transport/action bridge: NetworkMessage.java, MessageType.java, NetworkActionType.java, NetworkActionBridge.java, MultiplayerActionDispatcher.java, InternetTransport.java, LANTransport.java and BluetoothTransport.java.
- Native combat contracts: NativeCombatAuthorityPolicy.java, NativeCombatJson.java and NativeMobCombatDelta.java.
- Worker entry/facade: `server/src/index.ts` (Wrangler `main`); request router: `server/src/worker.ts`; Durable Object implementation: `server/src/match-room/`; backend tests: `server/src/index.test.ts`, `server/src/native-pickup-side-effect.test.ts` and `server/src/entrypoint.test.ts`. Protocol: `protocol/schema.json`.
- CI: .github/workflows/multiplayer-ci.yml. It runs Node 20 npm build/tests and Java 17 Gradle JVM tests plus Android debug APK compilation.
- Mode descriptors: CoopMode.java, PvPMode.java, DeathmatchMode.java and SurvivalMode.java need actual server/client enforcement; class existence is not proof that a mode works.

The detailed phase requirements and acceptance gates below are the authoritative work plan. Keep them in sync with GPT.md.

## Phase 1 — Establish a Lossless, Validated World Snapshot

**Priority:** P0  
**Status: Complete for implementation and automated acceptance after the consistency audit.** Server snapshot admission now matches Android's full-snapshot requirements for typed dimensions/seed/floor entrance and exit coordinates, unique tile and exploration cells, unique Mob IDs/positions/stable IDs, unique heap/trap/plant positions and blob classes, and required native Mob runtime fields. Native bundles that the server cannot decode remain length-bounded and are validated by the native client before restore. Exact code SHA `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30` passed [CI run 39655327420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420): backend TypeScript build/tests and Android JVM tests/debug APK build both succeeded. Physical two-device testing remains a Phase 10 release gate.

### 2026-11-30 - Phase 20-C room-code and authoritative lobby UX (local acceptance only)
- Implementation commit: 44568df3419329776e3c7c636c4d71ace898074b (local/unpushed).

- Invalid room-code submission retains the editor and value for correction. Valid confirmation normalizes the code and starts JOIN_ROOM directly; existing WndTextInput clipboard paste is reused.
- Before server-confirmed membership, the lobby does not present a local mode or fake roster as authoritative. After membership, it displays server mode, room status, count/capacity, ready count, owner, each member's class/life/connection/readiness state, and sync waits.
- Room/player states map to localized EN/AR values. Owner Cancel is enabled in LOBBY and READY, matching MultiplayerManager; pending operations, reconnecting, role and snapshot gates continue to control actions.
- Local acceptance: Core 310 tests / 32 JUnit XML / 0 failures/errors/skips; Debug APK forced rebuild PASS (46/46 actionable tasks executed); EN/AR resource contract PASS (197 keys each, exact parity).
- APK: 35,304,581 bytes; SHA-256 7DF0ED3BBF48E7D240BB9AEE6FDCBBA06B4BE6E8886AC00055418021373EAC71.
- Evidence: docs/multiplayer/PHASE20_C_ROOM_LOBBY.md. No rendered UI/keyboard/clipboard/device acceptance, Worker deployment/live room smoke, exact-head CI, LAN/Bluetooth authority or physical-device match is claimed. Phase 20 remains OPEN.

### Work items

- [x] Define one documented snapshot schema/version shared by `SPDLevelSnapshot`, `MessageRouter`, `WorldSnapshot`, the server's `LEVEL_DATA` validator, `getCurrentLevelSnapshot()`, and `protocol/schema.json`.
- [x] Audit serialized fields against native SPD objects, including all tile/collision flags, transitions, stable mob identity/native state, heap type and item bundles, traps/plants/blobs, hero/inventory/buffs/cooldowns, pending items, level view distance/colors, custom tiles/walls, spawn classes and respawner state.
- [x] Add stable server-assigned entity IDs that survive reconnects and do not depend on local `Actor.id()`. Keep native actor IDs as local runtime identities only; IDs now map through publication ACKs, snapshots and mob attack target resolution.
- [x] Make absent collection versus explicit empty collection semantics clear. A complete snapshot with zero traps/heaps/mobs must clear stale local objects; a partial snapshot must never accidentally clear them.
- [x] Validate bounds, duplicate IDs/positions, native bundle types, array counts, numeric ranges, dimensions, depth/branch and server payload size before changing the live world.
- [x] Make restoration ordered and atomic from the caller's perspective: validate first, apply validated geometry and native object bundles, reconcile entities, and publish the snapshot only after success. A valid local native rollback baseline is captured before the first remote snapshot; a failure restores the prior world and is rethrown so `MessageRouter` requests resync. Failure-after-resize rollback is exercised by JVM tests.
- [x] Reconcile all entities both ways: create missing native instances, update matched instances, remove stale instances safely, and preserve tombstones for dead entities without rerunning kill rewards/loot. Stable IDs are cleaned up on removal, and remote death events remove entities without calling native loot-producing `Mob.die()`.
- [x] Restore complete heaps without losing stack order, item properties, special heap state or remaining items. Restore traps/plants/blobs with their real native bundles and scheduler timing.
- [x] Apply world mutations on the render thread; rebuild custom visuals in their original layer order, refresh all map cells and recompute FOV without inventing visited cells. Pathfinding dimensions are validated against the active level before apply.
- [x] Audit and include gameplay-relevant level metadata omitted by the current snapshot (map exploration state, level lock/feeling, custom tiles/walls, mob spawn classes, respawner bundle and remaining cooldown, and native transitions).
- [x] Restore the entire native serialized bundle for already-matched mobs, including subclass-specific fields, while preserving the current device's Actor ID and scheduler registration; a JVM regression test reapplies the same stable-ID snapshot twice and verifies those invariants.
- [x] Keep server snapshot admission at least as strict as Android restore preflight: enforce numeric schema/dimension/depth/branch/seed/entrance/exit fields and floor-cell bounds, full native Mob AI/scheduler fields, and uniqueness of tile/exploration cells, Mob IDs/positions/stable IDs, heap/trap/plant positions and blob classes before SQL persistence. Regression tests cover conflicting positions, incomplete Mob state, malformed cells/coordinates and coerced string dimensions; `protocol/schema.json` requires the native Mob snapshot state. Exact-SHA run 39655327420 passed both CI jobs.
- [x] Complete automated native-world round-trip/idempotency coverage for missing/stale entities, killed-mob tombstones and reconnect restore. JVM tests reconstruct a missing stable-ID mob, remove unrelated stale mobs, apply the same snapshot twice without duplication, restore a resized floor, converge two independently generated local worlds from one authoritative snapshot, restore native multi-item heaps/traps/plants/timed blobs, and roll back a deliberately failed mid-restore. Server tests cover stable-ID persistence/target resolution, duplicate-ID rejection, explicit empty collections and invalid bundles.

### Acceptance criteria

- [x] Two independently generated local worlds applying the same authoritative snapshot converge on the same playable level and tested entity state in an automated JVM convergence test. A physical two-device session is still a separate release smoke test.
- [x] A reconnecting client can reconstruct a world even when its local generated floor dimensions or entity set differ (same active depth/branch).
- [x] A full empty collection removes stale local objects; malformed/incomplete data is rejected before mutation or restored from the last known-good baseline on failure.
- [x] Reapplying the same snapshot is idempotent for mobs, heaps/items, traps, plants and timed blobs; native mob Actor IDs remain local rather than being treated as network identity.
- [x] Latest consistency-hardening changes pass exact-SHA backend TypeScript build/tests and Android JVM tests/debug APK CI: [run 39655327420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420) passed on code SHA `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`.
- [x] Server and Android CI pass; snapshot contract tests cover valid/invalid data and restore rollback.

## Phase 2 — Make Native SPD Combat Replication Correct and Safe

**Status: Complete for code and automated acceptance in CI.** The exact code checkpoint `b19693e81280003381c42003fb7928ff899ade98` passed the backend TypeScript build/tests and Android debug build plus JVM tests in [CI run 39478567024](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39478567024). Physical two-device play was not run by CI and is not claimed as completed.
**Priority:** P0  
**Dependency:** Phase 1 entity identity and snapshot state.

### Completed work

- [x] Trace the native attack and damage flows that Phase 2 synchronizes: native hero attacks, hits and misses, target damage/armor/shields/buffs, attacker reactive damage, mob-to-player outcomes, periodic mob damage, PvP, player death/resurrection with blessed Ankh, secondary mob mutations and lethal mob rewards. These paths use the existing SPD Java engine on the selected authority; the Worker does not invent replacement damage rolls.
- [x] Preserve authoritative hit/miss outcomes, native post-proc HP/HT and shields/buffs, positions, stable entity identity, attacker post-state, secondary mob bundles, and death/loot snapshots. A secondary mutation cannot be accepted without a complete stable-ID payload; incomplete or non-authoritative shared-mob changes are discarded and trigger authoritative resync.
- [x] Define a versioned combat result contract in `protocol/schema.json`, including the depth, sequence/request identity, target type, native result and pre/post state fields.
- [x] Validate authority and pending request ownership for mob attacks and PvP; validate target identity, depth/position, melee or ranged geometry and line of sight, trusted pre-state, HP/HT and shield/buff transitions, move destinations, loot snapshots, replay/collision protection and stable mob entity IDs.
- [x] Reconcile attacker and defender state from the authority-merged native snapshot, including native inventory changes, class/equipment/talents and buffs. For delegated combat, the actual remote attacker receives native kill XP/class rewards rather than the host's hero.
- [x] Replicate actual misses and zero-HP-damage shield-only hits without turning a miss into a hit or treating shield absorption as HP damage. Include defense/retaliation, periodic mob damage, Ankh revival, and complete secondary-mob deltas in the automated runtime/contract coverage.
- [x] Prevent duplicate mob death/reward/loot processing on replicas. Dead replicas are removed using authoritative tombstones rather than calling the local loot-producing death pipeline a second time.
- [x] Add and run JVM native-runtime tests for real hits, misses, zero-damage/shield-only hits, defensive retaliation, attacker state after reactive damage, blessed-Ankh revival, delegated kill rewards, mob-to-player damage, periodic mob damage, PvP/Ankh interactions, secondary mob effects and bundle deltas, stable-identity convergence across clients with different local actor IDs, stale-event protection and duplicate-death prevention.
- [x] Keep headless authority tests safe when presentation objects (sprites/UI) are not attached; native state/rewards still resolve, while optional presentation is skipped. The tests are part of the same CI job that compiles the Android debug APK.

### Authority boundary

The Worker **does not run Java SPD or independently reproduce its RNG/damage formulas**. The designated level publisher resolves native combat against mobs; the target owner's native client resolves incoming PvP. The Worker validates the matching pending authority request/result and commits the reconciled state. Incoming damage from mobs/environment uses the target owner's native simulation; non-authoritative reactive changes to shared mobs or loot are not trusted and require an authoritative snapshot/resync. This is an explicit authority boundary, not a claim that arbitrary client-provided HP is accepted.

### Acceptance criteria

- [x] Outcomes originate from native SPD combat code, not generic server-side random damage.
- [x] Combat requests/results are authority-bound, depth/position/pre-state checked and replay-protected.
- [x] Runtime/contract tests cover convergence and duplicate/stale event safety, including two simulated clients with different local actor IDs.
- [x] Hit, miss, shield-only, reactive, periodic, death/reward and Ankh paths listed above are exercised by automated tests.
- [ ] Physical two-device smoke test in a live Android session remains a release verification step; it was not executed by GitHub Actions and is not represented as passed.

## Phase 3 — Synchronize Native Mob AI and the Actor Scheduler

**Priority:** P0

**Status:** Complete for implementation and automated acceptance on code SHA `a5565ea05ae677104f3eccfa428e99c5b5e787bb`. Exact-SHA CI [39670992419](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39670992419) passed both required jobs.

### Work items

- [x] Use one authoritative execution model for mobs and actor turns: the elected Java SPD level publisher runs the original shared `Actor.process()` scheduler; other clients do not advance shared Mob/Blob/Mob-target Buff/respawner actors independently.
- [x] Keep the TypeScript Worker on the transport/validation/persistence/sequencing side. Generic server pathfinding is not used as native SPD gameplay truth.
- [x] Preserve native per-Mob state through native bundles and AI snapshot data, including sleeping/hunting/fleeing/wandering state, stable target identity and cell, FOV/alert flags, buffs, subclass behavior and special attacks.
- [x] Serialize and restore native effective speed and remaining Actor cooldown; verify status-modified speed (including Haste) survives a full round trip instead of deriving turn time from base speed.
- [x] Keep native actor ordering, ties, action costs, status ticks, delayed effects, respawners and actor removal under the original Java scheduler; publish only completed shared-world results. If a shared actor's native `act()` returns `false`, defer the snapshot until its original callback advances `Actor.next()`; this includes animated attacks and callback-driven special projectiles.
- [x] Sequence accepted native actor turns on the Worker with a strictly contiguous counter; reject replayed or skipped turn numbers and carry the accepted counter through full snapshot/resync restoration.
- [x] Reconcile authoritative Mob moves, attacks, special effects, deaths and drops as sequenced native world state, without re-running replica death/reward/loot code just to update state.
- [x] Support publisher-native targeting of either living co-op Hero according to the game's alignment/FOV rules, and rebind stable PLAYER targets only after the remote Hero has been constructed in the receiving Actor graph.
- [x] Add runtime scenarios covering sleeping/fleeing/out-of-sight state, stable target rebinding, disconnected target removal, obstacles/diagonal corners, fleeing/path choices, speed buffs and cooldowns, animated attack completion, callback-driven special Mob effects, and publisher-only execution. Existing native combat scenarios continue to cover exactly-once death/reward/loot and secondary Mob effects.

### Acceptance criteria

- [x] Every accepted shared native Actor turn has one authoritative result and one contiguous server sequence/counter; stale or skipped native turn submissions are rejected.
- [x] Mob AI, effect resolution and turn timing come from the original Java SPD rules; the Worker does not substitute generic AI/damage/pathing as equivalent behavior.
- [x] Clients do not independently execute conflicting shared Mob turns, and restoration retains native target identity and scheduler state.

### Verification and limits

- Code SHA tested: `a5565ea05ae677104f3eccfa428e99c5b5e787bb`.
- Exact-SHA CI [39670992419](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39670992419) succeeded for `Backend typecheck and tests` and `Android debug APK compile`, including the JVM test suite.
- Vitest reported 220 executions passed across the TypeScript test file and its generated JavaScript counterpart (the two files exercise corresponding test cases; this is not 220 distinct source scenarios).
- `NativeCombatRuntimeIntegrationTest` contains 36 integration test methods at this checkpoint, including the new callback-driven special Mob test.
- No physical two-device session or deployed Worker end-to-end run is claimed. Real-device/network verification remains an explicit Phase 10 release gate.
- At the time of this 2026-10 Phase 3 checkpoint, Phase 4 was next. Its implementation and automated acceptance are recorded in the 2026-10-22 Phase 4 verification entry below; Phase 5 was next at that historical point. Phase 9 publisher-disconnect/authority handoff was still pending then and was completed in the 2026-11-13 Phase 9 closeout.

## Phase 4 — Complete Movement, Floors, Doors and World Interactions

**Priority:** P0/P1

**Status:** Complete for implementation and automated acceptance on code SHA `c0c231a501bb2996f261e7e9e4e5d66e4136d70b`. Exact-SHA CI [39850368287](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39850368287) passed both required jobs.

### Work items

- [x] Define the authoritative action lifecycle: native SPD intent -> server acceptance/rejection -> original Java resolution -> validated full native mutation snapshot -> sequenced event/broadcast -> peer application or resync.
- [x] Validate movement against the complete current map and occupancy, native passable/avoid/solid/pit rules, source/destination bounds, adjacent step geometry, roots/paralysis, native cost bounds and pending floor transitions. Reject unauthorized movement and reconcile it through an authoritative resync rather than retaining optimistic state.
- [x] Complete regular stair transitions with source/depth/type/branch validation, native destination-level publication, destination seed checking, per-living-player `LEVEL_READY`, one shared target cell, atomic room depth/player-state commit, and timeout abort/recovery.
- [x] Add a first-class native `FALL` transition for the original `Chasm.heroFall()` path (which bypasses ordinary movement into the pit): validate the adjacent source/pit cells, use the original SPD fall/InterlevelScene path on every peer, derive a deterministic safe destination landing from the generated floor seed and source cell, and keep the transition barrier closed until all clients are ready on that same safe cell.
- [x] Prevent a second/simultaneous floor transition while one is pending; reject transitions from dead players, without an active publisher, while floors are locked, or onto unsupported nonzero branches. Nonzero branches fail explicitly rather than silently diverging.
- [x] Synchronize original native door opening/closing, locked doors and keys, secret doors/traps, barricades and destructible terrain, mining, movement-triggered traps/plants/wells and valid NPC interactions/chest state through action-bound, constrained native world mutations. The Worker rejects out-of-range edits, invalid terrain flags, forged loot/inventory, unrelated entity changes and unsupported mutation deltas.
- [x] Preserve Hero state and native progression across floor changes/reconciliation: serialized inventory/equipment, key counts/notes, quests and native buff/cooldown state are carried by the full Hero snapshot; accepted keys/loot are bounded by action-specific validation.
- [x] Cover the critical paths with server tests for terrain/occupancy and movement rejection, locked/unsupported transitions, safe native pit falls and landing rejection for pits/traps/Mobs, destination snapshot admission, per-peer readiness, timeout abort conditions, and simultaneous transition attempts. JVM tests cover deterministic safe landing and exclude traps/Mobs while keeping solo SPD landing logic unchanged.

### Acceptance criteria

- [x] The Worker validates each move against a complete trusted snapshot and only persists action-authorized native changes; rejected optimistic changes can be reconciled by full snapshot/resync.
- [x] A floor is not committed based solely on depth. The destination publisher snapshot, destination seed and each connected living peer's ready Hero state must agree before an atomic floor swap resumes the room.
- [x] Regular stairs and native pit falls use native SPD scene/transition logic, and the multiplayer FALL landing is deterministic, in-bounds, passable, non-pit, and free of traps and Mobs.
- [x] Door/key/chest/mining/terrain/plant/trap/well mutations converge through constrained native snapshots; unsupported branches are rejected explicitly.

### Verification and limits

- Tested code SHA: `c0c231a501bb2996f261e7e9e4e5d66e4136d70b`.
- Exact-SHA CI [39850368287](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39850368287) passed `Backend typecheck and tests` and `Android debug APK compile`, including JVM tests and APK compilation.
- Vitest reported 242 successful executions across `index.test.ts` and the generated `index.test.js` counterpart (121 source cases mirrored across the two files, not 242 distinct scenarios). `NativeCombatRuntimeIntegrationTest` contains 37 test methods at this checkpoint.
- No physical two-device session or deployed Worker end-to-end test is claimed. Those remain explicit Phase 10 release checks; CI proves build and automated contract/runtime tests, not live device timing or transport behavior.
- **Follow-up verification on the later branch tip:** code HEAD `ab81c507c5f1ae0b767732a7247cf7afe5afd917` also passed both jobs in [CI 39859774332](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39859774332). The follow-up commits primarily extend stable inventory/item transaction handling; this confirms that the later combined tree still builds and passes the automated suites, while the phase-specific implementation checkpoint remains `c0c231a501bb2996f261e7e9e4e5d66e4136d70b`.
- At the time of this 2026-10-22 Phase 4 verification, Phase 5 was next; Phase 9 publisher handoff and the then-planned release verification were pending. Publisher handoff was completed under Phase 9 on 2026-11-13; deployed-service and physical-device checks are now tracked by Phases 22–23.

## Phase 5 — Stable Item Identity and Pickup Claims

**Priority:** P0 · **Dependencies:** phases 1–4 (complete).

**Status: Complete for implementation and automated acceptance.** Exact final tested code/test SHA `fb722732261823ab2d969ac4e5a5b706b0f53308`; [CI run 40402007522](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40402007522) passed both required jobs.

### Work items
- [x] Audit native item and heap identities across Item/Heap construction, inventory instances, dropped items, partial-stack split/duplicate behavior, native bundle serialization, level export, strict snapshot restore, pickup action routing, and Worker claim validation. Preserve the already-correct Phase 5/6-related code instead of adding parallel flows.
- [x] Ensure distinct floor item and heap instances have stable IDs that survive native Bundle round-trips and floor snapshot restore. Splitting or duplicating an item generates a distinct ID for the new instance while the remainder preserves its original ID.
- [x] Make every complete floor heap/item snapshot include a well-formed stable ID and reject duplicate heap IDs, duplicate item IDs across the floor, malformed metadata, and item rows whose ID/class/quantity/level/curse/stackable metadata disagrees with the decoded native Item bundle.
- [x] Make pickup claims scoped to the room's Durable Object database plus depth, branch, stable heap ID and stable item ID. The database key does not depend on class name or cell position.
- [x] Reserve claims inside a Durable Object SQLite `transactionSync`: only the same authenticated player and same request ID can retry idempotently; a different player or a different request ID receives `ITEM_ALREADY_CLAIMED`. Include branch in claim lookups/releases and the accepted mutation contract.
- [x] Add a transactional migration from older `claimed_item_instances` layouts to the branch-aware composite primary key, preserving existing reservations and assigning legacy rows to branch zero when the old schema lacked the branch column.
- [x] Add JVM and Worker tests for ID validation and bundle round-trips, new IDs after duplicate/split, strict/missing/duplicate IDs, exact owner/request retries, competing claimants, depth/branch/room isolation, old schema detection, and native heap restoration fixtures. Fix the headless test fixtures instead of weakening the production validators.

### Acceptance criteria
- [x] A stable item instance cannot be reserved by more than one player/request in the same room/depth/branch/heap/item scope; one valid retry returns the same reservation, while competing/replayed identities are rejected.
- [x] Retries are idempotent only for the same authenticated player and the exact same request ID. The post-action native snapshot must match the accepted pickup intent and the reserved claim before the floor/inventory state is committed.
- [x] Heap and item IDs remain unique and unambiguous across distinct items with the same class, separate cells, stack splits, depth changes, snapshot application and restore. Missing or mismatched identity is rejected before the live native world is changed.

### Verification and limits
- Final tested code/test SHA: `fb722732261823ab2d969ac4e5a5b706b0f53308`.
- Exact-SHA GitHub Actions [run 40402007522](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40402007522) completed successfully: backend TypeScript build + Vitest passed; Android JVM tests + debug APK compilation passed.
- Backend test output reported 173 executions in `index.test.ts` and 173 mirrored executions in `index.test.js` (346 executions across two files, not 346 distinct source cases).
- The first run exposed headless texture initialization in a new test and a pre-existing handmade snapshot fixture that lacked required stable IDs. Both were corrected; production validation remained strict, and the exact-SHA rerun is green.
- No physical-device test or deployed Worker end-to-end run was performed. Physical-device play remains Phase 23 by user request; broad automated/deployed-service preflight remains Phase 22.

## Phase 6 — Drops, Partial Stacks and Floor Heap Reconciliation

**Priority:** P0 · **Dependencies:** Phase 5.  
**Status:** Complete for implementation and automated acceptance on tested code SHA `859be3d6b1aea3b3fe13802fe9298d2344162edc`; exact-SHA CI [40508581979](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40508581979) passed both backend and Android jobs.

### Work items
- [x] Validate full and partial DROP transactions from trusted native inventory pre-state to the exact source remainder, stack metadata, destination heap and quickslot state.
- [x] Preserve source IDs on full moves, issue unique result IDs on split, and accept a stack merge only when native compatibility and serialized state match the expected result.
- [x] Reconcile each heap by stable heap/item IDs and validate every row, retaining unrelated items/order and heap metadata instead of replacing/removing the entire heap for a one-item change.
- [x] Synchronize thrown missiles after native impact resolution, including landed/merged projectiles, PinCushion-attached projectiles and consumed outcomes; keep combat and landing in one action-bound result and request authoritative resync when a mutation is ambiguous.
- [x] Add regressions for full/partial drops, merge/non-merge cases, quickslot quantity changes, duplicate DROP replay, multi-item heaps on one cell, invalid unrelated heap edits, missile durability merges with unchanged/reduced quantities, and HEAP / PIN_CUSHION / CONSUMED outcomes.

### Acceptance criteria
- [x] Accepted full/partial drops reconcile the exact inventory quantity with the resulting floor quantity or native-compatible merge.
- [x] Stable IDs and strict heap validation prevent duplicate/lost items or confusing same-class items in the same cell; invalid/replayed/ambiguous results are rejected and require resync rather than being treated as accepted state.
- [x] Peers receive the validated authoritative floor state or request resync when scalar combat events cannot fully represent floor/Mob side effects.

### Verification limits
- CI includes backend contract/unit tests and Android JVM tests/debug APK compilation. No physical-device multiplayer match or deployed Worker end-to-end test was performed in this phase; those remain Phase 23 and Phase 22 respectively.

## Phase 7 — Inventory Actions and Item Economy

**Priority:** P0/P1 · **Dependencies:** phases 5–6 and existing Phase 4 world-action admission.

**Status: Complete for implementation and automated acceptance on code/test SHA `744b78cebfae17609dd2b7d43e9d19bd42774056`.** Exact-SHA CI [41112954455](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41112954455) passed protocol schema validation, backend TypeScript build and 456 Vitest executions across four test files, plus Android JVM tests and debug APK compilation (`BUILD SUCCESSFUL in 53s`).

### Work items

- [x] Trace native food, potion and scroll effects through original SPD code; whitelist supported effects and validate their real native bundles, Hero clock, cooldown, buffs and inventory outcomes.
- [x] Synchronize supported equip/unequip, weapon/ordinary armor, quickslots, item bundles and capacity changes through action-bound native Hero state. Unsupported transformations and compound equipment cases are rejected safely.
- [x] Make Shopkeeper purchases, sales and buyback, Gold and EnergyCrystal pickups, keys/chest costs and supported currency mutations atomic and exactly-once through stable claims, request locks and exact native quantity/value checks.
- [x] Validate original alchemy recipes, mining/DarkGold inventory changes and supported class/talent/item abilities against native before/after bundles and accepted action costs.
- [x] Return structured rejection/resync for unsupported or ambiguous item mutations; do not broadcast an unvalidated client inventory as truth.
- [x] Add positive/negative tests for currency and claim races, altered quantities, forged item/economy data, repeated consumption, equipment/quickslot consistency, capacity, merge outcomes and unsupported actions.

### Implemented action boundary

- Native SPD paths support the whitelisted food and potion effects, `ScrollOfRecharging`, regular equipment actions, Shopkeeper BUY/SELL/BUYBACK, Gold/key/EnergyCrystal pickups, chest/key use, DarkGold mining, alchemy, and the supported Endure/Nature's Power abilities.
- Other scrolls, wand actions, conditional/class equipment, unrepresented item transformations, quest rewards and ambiguous bag/item mutations fail closed.
- The final pickup audit also rejects unsynchronized run-global identification, compound LostBackpack restoration, and a tipped-dart merge that would create additional floor/inventory items. Server validation independently checks trusted state for these cases.

### Acceptance criteria

- [x] Every enabled item action has one validated native result and one accepted inventory/economy outcome.
- [x] Gold, purchases, sales, keys and consumable quantities cannot be duplicated by retries or forged snapshots.
- [x] Unsupported cases fail visibly and safely; structured rejection/resync is used when the native result cannot be represented.

### Verification and limits

- Tested gameplay SHA: `744b78cebfae17609dd2b7d43e9d19bd42774056`; exact-HEAD CI [41112954455](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41112954455) passed schema, backend and Android jobs.
- No deployed Worker end-to-end smoke test or physical two-device match was run. Those remain Phase 22 and Phase 23.
- **Next whole phase:** Phase 9 — Native Buffs, Consumable Effects and Timed State.

## Phase 8 — Inventory Persistence, Restoration and Exactly-Once Rewards

**Priority:** P0 · **Dependencies:** phases 5–7 and Phase 1 snapshot infrastructure.

### Work items
- [x] Persist each player's complete native Hero/inventory state at the appropriate accepted mutation points, not only when an unrelated generic action happens to carry a Hero blob.
- [x] Preserve exact item bundles and runtime properties: quantities, cursed knowledge, upgrades, enchantments, glyphs, unique IDs, container contents, equipment, quickslots and item-specific state.
- [x] Verify disconnect/reconnect and full resync restore the same inventory and Hero state without constructor defaults, lost items or duplicate instances.
- [x] Cover death/boss/special-heap drops, remains, bones, dew, keys, quest items, Lost Backpack behavior, quest progress, kill rewards and statistics under replay and snapshot restoration.
- [x] Add persistence/reconnect tests for inventories that differ by equipment, container contents, unique items, partial stacks, quest items and reward/drop events.

### Acceptance criteria
- [x] Inventory state survives disconnect, full restore and repeated snapshot application byte-for-byte or by equivalent native semantic state.
- [x] A death, drop, quest or kill reward is applied at most once, including after reconnect.
- [x] Any bundle the server cannot interpret remains bounded and is validated by the native client before being applied.

### Completion record — 2026-10-31

**Status: COMPLETE for implementation and automated acceptance.** Tested code head: `e36bc8030755050e3eae3d45ccab4db1040a65f5`.

- Added versioned native run-progress persistence for statistics, catalog discovery/use counts, local badges, generator decks, limited drops, special/secret-room generation state, ring identification state, chapters, generated floors, pending dropped-item collections and quickslot placeholders.
- Kept native Hero/Belongings bundles and stable item IDs as the source of truth. Restoration now preserves the serialized nested-container tree and stack ownership instead of executing normal pickup auto-packing, stack merging or pickup side effects. Equipment, partial stacks, nested bags, cursed knowledge, quickslots and zero-quantity placeholders are regression-tested.
- Persisted the accepted native Hero progression, inventory indexes, notes/key counts, potion/scroll identification and NPC quest state only through validated mutation/combat/Ankh result paths. Pre-action matching prevents a client from smuggling new journal, quest or identification state into an unaccepted intent; malformed native bundles are bounded and rejected before world mutation.
- Added stable per-depth/per-Mob reward receipts in `native_mob_reward_claims`; replayed kills remain rejected even when submitted with a different request ID. Existing item/chest claim identities continue to protect pickups and rewards.
- Snapshot tests cover remains/skeleton heaps, dew, keys, quest items, LostBackpack after Ankh resurrection, ordered heap contents, native inventory trees, repeated full-world application and rejection-before-apply for malformed run/journal data. NPC quest restore also clears stale inactive quest/reward flags.
- Multiplayer intentionally does not run the single-player final-death `Hero.reallyDie()/Bones.leave()` path for an individual co-op death, because that path deletes the local run and writes a device-global Bones file. Existing skeleton/remains heaps are persisted as world heaps; the multiplayer death/revival flow persists the LostBackpack heap instead.
- Exact-head GitHub Actions [run 41230208577](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41230208577) passed: backend typecheck and **472/472** Vitest tests, Java tests, and Android `assembleDebug` (`BUILD SUCCESSFUL`).

Physical two-device gameplay and deployed Worker end-to-end verification were not run; keep those release checks in Phases 22 and 23.

## Phase 9 — Native buffs, timed effects and native effect reconciliation

**Status: COMPLETE for implementation and automated acceptance on 2026-11-13.** Gameplay/test baseline: `bc6c46b03fee040ff20311adb473b19ff78e9bb7`; exact code/test CI [43472587588 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588). Backend (682 executions/8 files), Android JVM/Debug APK and three real Durable Object SQLite Workers-runtime tests passed. The explicit exclusions below are tested fail-closed, not partially enabled.

### Completed work
- [x] Original Java/libGDX SPD remains authoritative for every enabled calculation; TypeScript validates native results and does not recreate RNG/combat/Buff/Mob AI/scheduler formulas.
- [x] Supported Hero/Mob Buff ticks, timers/cooldowns, actor clocks, HP/HT, shields, Buff rows and source-specific side effects are validated against trusted pre-state and native post-state.
- [x] Poison LifeLink batching includes every linked Mob delta and Hero outcome in one request, including lethal Hero death. Stable Mob IDs, death tombstones, reward evidence and allowed loot cells are validated.
- [x] Supported Hero Buff ticks and Poison/LifeLink paths commit atomically; SQL/snapshot/replay/event/sequence roll back together. In-memory sequence/world-time restore on failure; ACK/FOV/room broadcasts happen only after commit.
- [x] Transaction errors are correlated with request ID/sequence; Android clears pending actions and requests RESYNC. Failed transactions cannot leak accepted events or partial state.
- [x] Tests cover Poison/Barrier, ShieldBuff priority, Healing+Barrier concurrency, Hunger/WellFed, Drowsy/MagicalSleep, Haste, Amok, Terror, Dread, SnipersMark expiry, concurrent timers, approved Wand.Charger/Recharging, food/potion/scroll effects and native reward receipts.
- [x] XP/reward and Monk boundaries are validated: exact non-level-up XP and bounded base MonkEnergy are accepted; level-up/item callbacks and unsupported Monk bonuses are rejected.
- [x] SpiritArrow 9-C is complete: strict Bow/mark/stable-target intent, publisher reservation/COMBAT_REQUEST, native Java result, atomic commit, correlated failure/rollback, sequenced EVENT_BATCH and stable-identity requester reconciliation. JVM tests cover headless callback/cancel and clients with different local Mob IDs.
- [x] Level Publisher handoff is durable/generation-based. Valid replacement requires persisted state; pending combat closes; clients receive handoff and persisted snapshot.
- [x] Lossless rebase validates shared Mob IDs/bundles, fresh local Hero/RemoteHero/Mob Actor IDs and exact LifeLink/SnipersMark target identity before shared actions resume.
- [x] Workers runtime exercises real Durable Object SQLite rollback, replay, eviction/reconstruction and publisher handoff.
- [x] Malformed/oversized payload, forged identity/position, stale generation, replay, duplicate request, pending-lock expiry and non-publisher authority violations have regression coverage.
- [x] Exact-head Backend build/tests, Android JVM/Debug APK and Workers-runtime SQLite jobs passed.

### Explicitly unsupported and fail-closed
The following are rejected before persistence and are not claimed as playable multiplayer effects:
- XP level-ups, including `Hero.updateHT()` and `onHeroGainExp` item callbacks.
- Monk Unencumbered Spirit and UnarmedAbilityTracker callback/bonus paths beyond verified base MonkEnergy.
- RemoteHero/player LifeLink and cross-device local Buff references that cannot be rebound to the same stable Mob.
- Unapproved scroll READ, generic Wand ZAP, unsupported consumable/Buff callbacks.
- SpiritArrow SPEED volleys and non-Mob targets.

### Exact-head verification
| Job | Result |
|---|---|
| Backend typecheck + tests | Passed; 8 files, 682 reported executions (mirrored TS/JS) |
| Android JVM + Debug APK | Passed; `./gradlew test assembleDebug --no-daemon`, `BUILD SUCCESSFUL` |
| Real Durable Object SQLite | Passed; 3 Workers-runtime integration tests |

### Closeout audit — 2026-11-13

The final Phase 9 audit matched enabled native effect paths to Worker validators, durable SQL transactions, sequenced client reconciliation, publisher handoff/rebase and regression coverage. Unsupported branches listed above are tested fail-closed rather than represented as supported multiplayer effects. No gameplay source change was needed during this final documentation reconciliation.

### Revalidation audit — 2026-11-14

Phase 9 was rechecked against the live Java publishers/native callbacks, Worker validators and transaction boundaries, JVM integration tests, Backend tests and Durable Object SQLite runtime suite. The 11 completed-work items above remain satisfied; there is no unchecked Phase 9 work item. The unsupported cases remain deliberate fail-closed exclusions, not unfinished acceptance criteria. The SpiritArrow publisher result/requester reconciliation and durable publisher handoff/rebase are implemented and tested. Several technical-reference sentences still described those completed behaviors as open Phase 9 work; those documentation contradictions are corrected in the same revalidation commit. No Phase 9 Java/Worker behavior or test was changed because no missing Phase 9 implementation was found.

Verification basis: Phase 9 implementation/test baseline `bc6c46b03fee040ff20311adb473b19ff78e9bb7` passed exact code CI [43472587588](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588). The live branch tip before this revalidation is `11baec7ad870f666b61424a2638220355f4113cb`, whose exact-head CI [43611989142](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43611989142) also passed all three jobs, including the Phase 9 regressions in the current test suite.

Production deployment and physical-device playtest remain Phases 22 and 23, not Phase 9 claims.

## Phase 10 — Canonical Protocol Schema and One Typed Event Path

### Current Phase 10 checkpoint — 2026-11-14 — CLOSED

**Status: Complete for implementation and automated acceptance on the authorized branch.** Phase 10-A through 10-E are closed at exact code/test SHA f2d79038d1e420461be7a1956471324de5c1ef74; matching CI [43618725089 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089).

- **Canonical vocabulary and ingress:** all 25 outer message values and 23 action values remain in exact Java/schema order; the Worker admits exactly eight implemented client inputs, classifies 17 known non-inbound values, and retains fail-closed unknown/unsupported admission.
- **Android routing:** MessageRouter has exactly one explicit route decision for every one of the 25 canonical MessageType values. PLAYER_JOINED, PLAYER_LEFT, READY and PING have typed handling; CHAT is deliberately consumed without a game-state side effect because Android has no chat surface. Client-to-Worker and declared placeholder types are explicit non-inbound/no-op decisions, not falsely advertised as server events. The general default-to-RemotePlayerActionReceiver fallback is gone.
- **Join/readiness correctness:** PLAYER_JOINED verifies senderId against payload playerId and a finite integral in-level position, creates/reuses one RemoteHero actor and updates duplicates without replacing it. READY validates sender identity/state and updates RemotePlayer.isReady; successful SNAPSHOT restoration reapplies persisted player readiness. Native sprite construction occurs synchronously only on the render thread and only when a GameScene exists.
- **ACTION contract:** schema now defines the outer ACTION inner envelope and 23 action-specific data-field inventories. The maintained protocol/action-data-contracts.json inventory links each action to its Worker handler/validators and native Java producer evidence. It inventories 361 Worker-consumed field names: 346 are source-referenced in the listed Java producer files and 15 are Worker-only. This static name-presence check does not prove that every field is serialized on every runtime branch; Worker validators remain authoritative for actual types and requiredness. The 18 required NativeLevelSnapshot fields are checked against the Java wire model and the Worker completeness validator.
- **Explicit non-emitted actions:** WAIT and USE_ABILITY remain named Worker/schema actions but have no Android native producer/bridge mapping; both remain fail-closed. CHAT likewise remains explicitly non-routed until a client chat surface exists. These are declared support boundaries, not silently fabricated behavior.
- **Regression coverage:** NativeCombatRuntimeIntegrationTest.java now has 67 @Test methods; NetworkProtocolParityTest.java has 15. New tests cover PLAYER_JOINED, duplicate join, sender-identity mismatch, READY true/false, control-message non-routing and SNAPSHOT readiness restoration.
- **Automated guard integration:** ordinary npm test runs the Phase 10 routing and action-payload static guards before Vitest. CI output reports 25 explicit Android message routes, 23 action contracts, 361 action data fields and 18 snapshot-required fields.
- **Exact-head CI:** Backend TypeScript build; six static guards; 10 Vitest files / 708 executions; Android JVM tests and Debug APK (BUILD SUCCESSFUL); and three Durable Object SQLite integration tests all passed.
- **Scope protection:** no Worker producer, inbound route, validator behavior, SQL/persistence, event ordering, sequence/replay/resync algorithm or native SPD gameplay formula was changed. No Phase 11 source/test work was started.
- **Evidence limits:** CI is local/automated evidence. No production Worker deployment smoke test or physical two-device session is claimed; those remain Phases 22–23.

**Gate:** Phase 10's dependency for Phase 11 is now satisfied. Phase 11-A is eligible to begin only as the next separately requested work slice; no Phase 11 implementation is included in this closeout.

### Delivered bounded slice 10-A — Canonical enum/version registry (complete)

- Added definitions.NetworkActionType to protocol/schema.json with all 23 Java action values, in Java enum order. The existing 25-value outer messageType enum was aligned to Java ordering; no outer message was added or removed.
- Added server/scripts/validate-phase10-protocol-enums.mjs to compare both Java enums against the schema, compare NetworkMessage.PROTOCOL_VERSION with schema.version and protocolVersion.default, and verify the narrower nativeMutationAction allowlist is contained in the canonical action enum.
- Wired the guard into npm test. It checks vocabulary/version parity only; it does not declare every action executable or imply that every message has an inbound Worker route.
- Implementation SHA: d8938190960af64d6efc70f4625a7411bfa3b7de. Exact-head [CI 43485367695 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43485367695): Backend build + 682 Vitest executions, Android JVM/Debug APK, and three Durable Object SQLite runtime tests.
- No MessageRouter, RemotePlayerActionReceiver, Worker routing or gameplay behavior was changed in slice 10-A. At the end of this historical 10-A slice, the parent Phase 10 remained OPEN. Slices 10-B through 10-E subsequently completed the remaining route, payload inventory and acceptance work; use the CLOSED checkpoint above for current status.


### Delivered bounded slice 10-B — Cross-layer routing matrix and Worker ingress admission

**Implementation scope:** the complete route inventory was built from live Java/Worker/Android source, then the Worker envelope boundary was tightened without changing gameplay validators or the client event application path.

- [x] Map all 25 outer message names with sender/direction, actual Worker ingress or non-inbound status, Java/Android route, and observed sequence/persistence behavior in `docs/multiplayer/PROTOCOL_MESSAGE_CATALOG.md`.
- [x] Map all 23 NetworkActionType names to explicit Worker ACTION branches, source-specific validators/authority checks, native follow-up snapshot needs and Android result path. A Worker branch is not a guarantee that every subcase/effect is enabled.
- [x] Separate the eight implemented Worker inbound message types from the 17 known non-inbound names. The non-inbound set includes server outputs and declared-but-unimplemented placeholders; do not label all 17 server-only.
- [x] Add Worker envelope admission for attachment/session, text framing, object shape, required/optional field types, exact protocol version, inbound route classification and valid nested payload JSON. Stable correlated ERROR codes replace silent ignore for invalid/unknown/unsupported ingress; existing handler exception messages remain unchanged for transaction rollback compatibility.
- [x] Add `message-admission.test.ts` and `validate-phase10-routing.mjs` to the ordinary backend npm test path. The static guard checks exact Java/schema vocabulary coverage, exact Worker route list, all 23 action branch tokens and the fail-closed INVALID_ACTION default.
- [x] Keep `RemotePlayerActionReceiver` intact after confirming its native cleanup/helper behavior. At the historical 10-B checkpoint it still handled legacy default messages; Phase 10-E later removed the top-level default forwarding while retaining the class for explicit helper duties.
- [x] Android envelope parser/version/required-field rejection was completed in Phase 10-C. At that historical checkpoint, per-action field inventory remained open; Phase 10-E later added the agreed 23-action source-name inventory and schema definitions.
- [x] Phase 10-C replaced the unmapped-HeroAction-to-WAIT fallback with an explicit empty mapping and native dispatcher rejection, with JVM coverage.
- [x] Phase 10-C added behavior-specific tests for PLAYER_LEFT cleanup, legacy RemoteHero updates and EVENT_BATCH single-application protection. This was the 10-C checkpoint; Phase 10-D/10-E later completed the supported outer-message route convergence.

**Verified implementation:** `d16be138d74bb9930777f5352efbeae3291070c6`; exact-head CI [43494769215 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43494769215). Backend TypeScript build and 708 Vitest executions passed, Android JVM/Debug APK passed, and all three Durable Object SQLite rollback/eviction tests passed. The first 10-B CI attempt exposed an unintended handler-exception message change; the compatibility fix retained existing transaction error messages and the exact-head rerun passed.

### Delivered bounded slice 10-C — Android envelope and producer parity

**Implementation status:** complete at the live code/test HEAD 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5. The source changes were already present when this conversation began; this slice audited their actual consumers and tests, did not duplicate them, and synchronized the project references.

- [x] Generic NetworkMessage.parseJson rejects missing/wrong-typed required fields, wrong-typed optional fields, unsupported protocol versions, non-object roots, malformed outer/nested JSON, unknown message types and unsafe sequence values. Invalid input is never converted into ACTION.
- [x] Preserve only documented transport-specific compatibility: the exact six-field raw-payload LAN envelope is accepted only by parseLanJson; the exact two-field unversioned Bluetooth legacy envelope is accepted only by parseBluetoothJson. Both normalize to the canonical string-payload envelope and pass through the strict parser. Internet/generic parsing remains canonical-only.
- [x] NetworkActionBridge returns Optional.empty() for null/unmapped HeroAction classes. Its only production consumer, MultiplayerActionDispatcher, rejects an empty mapping through the native Hero warning/abort path and does not send WAIT.
- [x] Add NetworkProtocolParityTest.java with 15 JVM tests for canonical parser/serializer, required/optional fields, version, sequence, JSON, unknown message types, scoped LAN/Bluetooth compatibility, mapped/unmapped HeroActions, transport serialization and LAN action parsing.
- [x] Add receiver behavior regressions to NativeCombatRuntimeIntegrationTest.java: PLAYER_LEFT covers RemotePlayer registry/RemoteHero Actor scheduler removal and Mob target-reference cleanup; legacy RemoteHero position/HP remains covered; EVENT_BATCH applies once through MessageRouter, duplicate sequence does not reapply it, and the legacy receiver refuses a second application. Explicit multiple-Buff detach and attached-sprite removal assertions were added in the Phase 10-D pre-migration expansion.
- [x] Preserve MessageRouter and RemotePlayerActionReceiver source structure; no receiver deletion, move or broad refactor. The receiver still owns PLAYER_LEFT cleanup and other legacy handling. Its EVENT_BATCH guard refuses legacy replay and requests the existing recovery path.
- [x] Keep the Worker 25-message/23-action route catalog and fail-closed routing guard aligned; no new message/action route or Worker subcase was inferred from enum presence.
- [x] No replay/resync algorithm, event-ordering policy, Worker action validator, native SPD gameplay formula or persistence behavior was changed.

**Exact source/test verification:** 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5; [CI 43512831773 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43512831773). Backend build and 10 Vitest files / 708 executions passed; Android JVM/Debug APK passed; three Durable Object SQLite tests passed. NetworkProtocolParityTest has 15 @Test methods; NativeCombatRuntimeIntegrationTest has 62 at this HEAD.

**Historical acceptance boundary at the 10-C checkpoint:** 10-C completed Android parser/producer safety and the specific old-receiver behaviors tested above, but the parent phase remained open at that time. Phase 10-E later closed the agreed single-route and per-action source-name inventory scope. Neither phase closeout claims every outer enum or Worker ACTION branch is fully executable for every item/effect subcase.

### Historical bounded slice 10-D — typed PLAYER_LEFT path (complete for this behavior at that checkpoint)

**Historical selection evidence at the 10-D checkpoint:** the live Worker producer was `MatchRoomBase.webSocketClose`, which marked the authenticated session disconnected and broadcast PLAYER_LEFT with senderId and payload.playerId. At that checkpoint, the separate PLAYER_JOINED producer in `MatchRoom.fetch` still used the default route; Phase 10-E subsequently migrated it to an identity-checked typed route. It was intentionally not combined with disconnect cleanup in 10-D.

- [x] Re-read source and actual producers/consumers before changing route ownership; distinguish real messages from enum-only placeholders and EVENT_BATCH inner event names.
- [x] Expand the legacy PLAYER_LEFT test before migration and prove the original default route's full effects. Pre-migration test-only SHA `6e5ea7c88ba0238d46c3d728ca0fb4437d3f3630` passed exact-head CI [43521307026 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43521307026).
- [x] Add explicit typed MessageRouter PLAYER_LEFT dispatch via Game.runOnRenderThread(...), preserving senderId fallback, payload identity choice, local-ID no-op, Mob target cleanup, Buff detach, Actor removal, sprite unlink/nulling and RemotePlayer registry removal.
- [x] Make RemotePlayerActionReceiver refuse direct PLAYER_LEFT reapplication and request its existing resync path. Keep the receiver and all other legacy responsibilities; no broad relocation/deletion.
- [x] Verify malformed PLAYER_LEFT payload fallback and local-player rejection; retain EVENT_BATCH typed sequence handling and its unchanged legacy receiver guard.
- [x] Final implementation/test SHA `cc61c68625f587576ca530aef3354bfaffe9e140` passed exact-head CI [43522055301 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43522055301): Backend 10 files / 708 executions, Android JVM tests + Debug APK, and three Durable Object SQLite tests.
- [x] Migrate the remaining supported PLAYER_JOINED behavior to a typed identity-checked path with producer trace and positive/negative tests (completed in 10-E).
- [x] Complete the agreed field-name payload contract inventory for all 23 native action declarations and the 18 required native snapshot fields (completed in 10-E; Worker validators remain authoritative for value types/requiredness).

**Historical parent-phase status at the 10-D checkpoint:** this bounded PLAYER_LEFT convergence unit was complete, while Phase 10 remained OPEN. The remaining route and payload inventory work was completed by Phase 10-E below; do not treat this old checkpoint as the current status.


### Delivered bounded slice 10-E — typed message closure and field-level ACTION contract (complete)

**Implementation/test SHA:** f2d79038d1e420461be7a1956471324de5c1ef74; exact code/test CI [43618725089 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089). A later documentation-only closeout commit 9899ec8d315e4199d262e26f618188524857ab0b also passed [CI 43619273512](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43619273512).

- [x] Trace the actual Worker producers and payload contracts for PLAYER_JOINED, READY, PING and CHAT. PLAYER_JOINED's payload identity and senderId agree; SNAPSHOT carries each player's ready flag.
- [x] Add typed render-thread PLAYER_JOINED handling with sender/payload identity equality, finite integral position/range validation, local-player no-op, duplicate-player update and one RemoteHero Actor registration.
- [x] Add typed READY handling with identity/state validation, update RemotePlayer readiness metadata, request recovery if the joined player is unexpectedly missing, and restore ready flags from a successful room snapshot.
- [x] Route PING as transport-only pong; explicitly decide CHAT as non-routed because no Android chat UI exists. Do not forward either into a generic Hero parser.
- [x] Replace MessageRouter's catch-all default dispatch with an exhaustive 25-value switch: each canonical MessageType has exactly one explicit decision, and future unknown types fail closed.
- [x] Preserve RemotePlayerActionReceiver without a whole-class move/deletion. Add a synchronous render-thread RemoteHero setup helper; attach a HeroSprite only when GameScene exists, avoiding queued sprite construction in headless/non-game scenes.
- [x] Add JVM regressions for join, duplicate join, sender mismatch, readiness true/false, PING/CHAT/non-inbound no-phantom-player behavior, snapshot readiness restore and existing PLAYER_LEFT cleanup. Current NativeCombatRuntimeIntegrationTest contains 67 @Test methods; NetworkProtocolParityTest contains 15.
- [x] Add per-action NativeActionEnvelope.oneOf and 23 NativeActionData_<ACTION> schema definitions. Track each action's Worker-consumed fields, validator sources, Java producer sources, Java-source-referenced fields and Worker-only fields in protocol/action-data-contracts.json.
- [x] Reconcile 361 per-action Worker field names: 346 are source-referenced in the listed native Java producer files; 15 are explicitly classified as Worker-only. This is a static source-name inventory, not proof of per-branch serialization. Match all 23 action names/order against Java's enum and the JSON Schema.
- [x] Reconcile the 18 required NativeLevelSnapshot fields against the Java wire model and Worker complete-snapshot validator.
- [x] Keep WAIT and USE_ABILITY explicit but non-emitted by Android: no native producer/bridge mapping exists, so do not synthesize either. Preserve their fail-closed behavior. Keep CHAT explicitly non-routed on Android until a real chat surface is delivered.
- [x] Add both static protocol guards to the ordinary backend npm test path and verify the reported message/action coverage on exact-head CI.
- [x] Confirm no Worker handler/producer, Worker validator, SQLite persistence, sequence/replay/resync algorithm or native SPD gameplay rule changed in this closeout.

**Exact-head evidence:** [CI 43618725089](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089) passed all three jobs:
- Backend typecheck/build and six static guards passed; 10 Vitest files / 708 executions passed.
- Android JVM tests and Debug APK compile passed; log ended with BUILD SUCCESSFUL in 33s.
- Durable Object local Workers runtime passed all three SQLite rollback/eviction integration tests.

PLAYER_JOINED/READY readiness and route decisions are now explicit. This does not imply every enum value is an implemented message producer or every optional Worker action subcase is enabled. Worker validators remain authoritative for detailed field typing, requiredness and accepted variants.

### Work items

- [x] Retain the 25 outer-message / 23 action route inventory and exact Worker admission classification from 10-B; keep source and tests synchronized when a verified route changes.
- [x] Complete the agreed Phase 10 field-name parity inventory and source references for all 23 actions and required native snapshot fields.
- [x] Converge remaining supported real player/control outer-message behaviors into typed MessageRouter paths; explicitly classify non-routed/non-inbound values and remove the generic default-to-legacy-receiver fallback.
- [x] Add positive/negative tests for join/readiness/control routing and preserve render-thread, identity, cleanup and rejection semantics.
- [x] Give every declared outer message exactly one explicit client route decision; keep Worker ingress routes and authority/persistence contracts unchanged.

### Acceptance criteria

- [x] Canonical schema, Java message/action enums, Worker admission, client route decisions and source-backed payload inventories agree.
- [x] Every declared MessageType has one explicit Android route decision; every supported server-originated player/control message has one typed client application path.
- [x] No player/control message is forwarded through a generic default Hero parser; typed/legacy double application is prevented by route ownership and regression tests.
- [x] Known unsupported/non-inbound messages and actions are explicit and fail-closed; no support is inferred from enum presence or Worker branch names.
- [x] Per-action Worker field inventories and Java producer evidence are reconciled, with Worker-only fields and non-emitted actions called out.
- [x] Receiver responsibilities are retained unless a behavior has its own equivalence proof; no whole-class migration/deletion was needed.
- [x] Exact-head CI is green across backend, Android JVM/Debug APK and Durable Object SQLite runtime tests.

**Parent-phase status:** Phase 10 is CLOSED for implementation and automated acceptance at f2d79038d1e420461be7a1956471324de5c1ef74. This does not close Phase 11 or Phases 22–23.



### Historical 2026-11-14 — Phase 11-A dependency preflight (at that checkpoint, Phase 11 had not started)

**Historical preflight baseline:** branch multiplayer-framework-core-14118577486727081892, parent HEAD cf3714c82a210eace79614ab7c575acb04b8aebb. Its exact-head CI [43523497982](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43523497982) passed all three jobs. The findings below record the open items at that time; Phase 10 later closed at SHA f2d79038d1e420461be7a1956471324de5c1ef74 with exact-head CI [43618725089](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089).

**Phase 10 dependency is now met.** The route and payload closure items identified at the earlier preflight were delivered in 10-E; the following records what was incomplete at the old preflight timestamp:

1. **Actual client message routes (status at the historical preflight):** the Worker broadcast PLAYER_JOINED after SESSION; Android had no typed route for it. READY, CHAT and PING also lacked explicit route decisions. Phase 10-E subsequently added the join/readiness/liveness routes, deliberately left CHAT non-routed, and made all 25 Android route decisions explicit.
2. **Field-level contract parity (status at the historical preflight):** field-name parity for each Worker action and required native snapshot fields had not yet been inventoried. Phase 10-E later added the action-specific schema and Java/Worker source inventory; actual field types, per-subcase requiredness and support remain enforced by Worker validators.
3. **Single-path acceptance (closed in 10-E):** the Android route switch has one explicit branch decision for all 25 values; it contains no generic RemotePlayerActionReceiver fallback. Join/readiness/control routes and non-routed cases have JVM coverage.

**Phase 11-A source observations (audit only; not implementation):**

- Android `MessageRouter.handleEventBatchMessage` skips `seq <= lastSequence`, but for a newer event it calls `updateLastSequence(seq)` before validating the event body or completing state application; it does not require the next contiguous sequence (`lastSequence + 1`). A malformed event can therefore request RESYNC after the local watermark has already advanced. `MultiplayerManager.updateLastSequence` is a monotonic maximum, not a gap detector. `ACTION_ACCEPTED` also advances the sequence before its accepted action is applied.
- The Worker `RECONNECT` path replays only for a non-current publisher when `gap > 0 && gap <= 50`, and sends `EVENT_BATCH` when the number of rows returned by the ordered query equals the gap; otherwise it sends a full `SNAPSHOT`. The current publisher reconnect path uses a full snapshot. `RESYNC` always returns a full snapshot; its body includes stored events, but Android snapshot restoration is the full-state path, not event replay.
- `processed_actions.request_id` is the durable primary key. The current replay classifier `classifyRequestReplay(existing, playerId)` returns REPLAY for the same player and CONFLICT for a different player; the duplicate branch returns the prior ACTION_ACCEPTED result without comparing the new request's action or payload to the original one. This does not prove protection against same-player request-ID reuse for a different action/payload.
- `WorldSnapshot.restoreWorld` rejects a snapshot whose sequence is older than the client's current sequence, validates before live mutation, and retains rollback behavior; the router marks a snapshot applied after restoration succeeds. These safeguards do not replace contiguous EVENT_BATCH validation.

**Historical gate decision at this checkpoint:** Phase 10's dependency had been satisfied, so Phase 11-A was then eligible only as a separately requested slice. The subsequent Phase 11-A characterization and Phase 11-B implementation/acceptance are recorded in the current Phase 11 closeout above; this paragraph is not the present next-step instruction.

## Phase 11 — Event Ordering, Replay Protection and Resynchronization

**Priority:** P0 · **Dependencies:** Phase 10.

### Work items
- [x] Apply accepted events in sequence order; ignore already-applied duplicates and detect skipped/out-of-order sequence numbers.
- [x] Deduplicate request IDs across retries and prevent one ID from being reused for a different action/player/payload.
- [x] Preserve action-specific pre-state, current-depth, ownership, stable target, action-cost and result-delta validation before persistent mutation; do not weaken Worker validators.
- [x] Use contiguous retained event replay only when the complete bounded range is available; otherwise recover from a full authoritative snapshot. RESYNC remains full SNAPSHOT.
- [x] Add replay, out-of-order, stale-state, duplicate-action, sequence-gap, invalid-payload and rollback regressions across Worker, Android router and Durable Object SQLite runtime.

### Acceptance criteria
- [x] Replayed, delayed or out-of-order messages cannot apply an action twice or move the match backward.
- [x] A client converges by contiguous event replay or a full snapshot; it never guesses the missing state.
- [x] Invalid events do not partially persist data before rejection.

**Historical closeout (2026-11-15): Phase status CLOSED** for accepted Phase 11-A/11-B scope at SHA 2574489ff25e6f1fedc1e21718161bc5a7a1b230 / CI 43731016036. At that checkpoint Phase 12 had not started; it was subsequently authorized and is now closed for implementation/automated acceptance in the Phase 12 closeout below. The Phase 11 closeout changed no 25-message/23-action vocabulary and claimed no production deployment or physical-device testing.

## Phase 12 — Durable Recovery, Reconnect and Authority Handoff

**Priority:** P0 · **Dependencies:** phases 10–11 and the session model in Phase 13; generic recovery contracts can be tested before individual transports are complete.

### Phase 12-A — authenticated session identity and reconnect credential (IMPLEMENTED; EXACT-HEAD CI PASS; CLOSED FOR IMPLEMENTATION/AUTOMATED ACCEPTANCE)

This user-authorized slice secures the existing Internet WebSocket session path without changing the 25-message / 23-action vocabulary or gameplay rules.

- [x] Require a valid Bearer session credential in the WebSocket Authorization header to resume an existing player; reject sessionToken query parameters.
- [x] Resolve the credential to exactly one persisted player; treat optional playerId only as an equality assertion and reject mismatches.
- [x] Prevent unauthenticated creation from claiming an existing player ID; preserve existing player state/position on authenticated reconnect.
- [x] Bind the accepted socket attachment to the authenticated player and current token; reject messages from a superseded socket after token rotation.
- [x] Rotate the credential on successful reconnect and return it only in SESSION; keep the RECONNECT body limited to lastSequence.
- [x] Add Worker handler and actual Durable Object SQLite tests for identity mismatch, old-token rejection and stale-socket invalidation.
- [x] Add Android reconnect handshake/identity/sequence tests and require a fresh replacement token in the reconnect SESSION response.
- [x] Trigger authenticated reconnect from unexpected Internet transport disconnect/error; scope callbacks to transport generation so stale sockets cannot reopen connections or deliver messages.
- [x] Clear stale client session on SESSION_REPLACED or permanent 401/403/409 resume rejection, and close failed WebSocket handshake resources.
- [x] Android core JVM suite: 132 tests, 0 failures/errors/skips; Debug APK assembleDebug passes locally with the installed SDK.
- [x] Exact-head CI 43921670336 passed Backend, Android and Durable Object SQLite jobs; the requested final source review and clean local/remote branch checks are complete.

### Phase 12-B — bounded Durable Object rehydration and event recovery (IMPLEMENTED; EXACT-HEAD CI PASS; CLOSED FOR IMPLEMENTATION/AUTOMATED ACCEPTANCE)

This completed slice restores the room cursor/status

- [x] Persist `currentSequence` and `gameStatus` in `room_meta` on accepted event paths; restore the monotonic cursor on construction using the persisted checkpoint and legacy `MAX(events.sequence)` backfill.
- [x] Restore and validate persisted `worldTime`, `gameMode`, `seed`, `depth` and `gameStatus`; reject malformed or missing critical metadata for an already-persisted room rather than generating new defaults.
- [x] Recover legacy rooms without `gameStatus`: derive `ENDED` from `MATCH_END`; derive `PLAYING` only from a complete native snapshot for the current depth; otherwise retain `LOBBY`, before the first retention pass.
- [x] Keep the newest 200 room events for bounded reconnect replay. Separately preserve each sender's latest `HERO_BUFF_TICKED`, latest `PLAYER_DAMAGED`, and up to 513 `CHAR_DAMAGED` evidence rows after that sender's latest buff tick; the 513th row preserves the existing over-512 fail-closed LifeLink rule. Total `events` rows may therefore exceed 200 while validation evidence is protected.
- [x] Persist the event cursor/status and apply retention after accepted ACTION events, native world turns/mutations, transition-abort events and MATCH_END records.
- [x] Refuse to synthesize a replacement current level when its row is missing but durable player/event/snapshot/publisher/level-tile/transition/Mob/item-claim/chest-claim/reward-claim state or non-default room_meta keys remains; return `ROOM_RECOVERY_INCOMPLETE`.
- [x] Add real Workers Durable Object SQLite eviction tests for cursor/status/world-time rehydration, contiguous replay, full SNAPSHOT fallback, bounded replay/evidence retention, legacy MATCH_END/complete-snapshot PLAYING recovery, orphaned level-table/room_meta rejection and missing-level fail-closed behavior.
- [x] Local checks on the final implementation worktree: TypeScript noEmit PASS; backend Vitest 5 files / 372 tests PASS; real Workers Durable Object SQLite 1 file / 14 tests PASS; Android forced rerun: 132 core JVM tests, 0 failures/errors/skips; Debug APK assembleDebug PASS.
- [x] Add versioned room-schema migrations (`room_meta.schemaVersion` 1–2), with each migration and its version checkpoint committed in one SQLite transaction; preserve legacy request receipts and branchless item claims.
- [x] Wrap the complete multi-table `LEVEL_DATA` replacement and native snapshot/cursor writes in one synchronous SQLite transaction; restore in-memory cursor/time and return a correlated ERROR without ACK or world broadcast on rollback.
- [x] Fence publisher disconnects and elections by persisted session token; preserve a validated snapshot for handoff/rebase, invalidate stale terms, and revoke authority without electing or broadcasting a fabricated world when the snapshot is unavailable.
- [x] Add real Workers SQLite regressions for legacy schema upgrade, full LEVEL_DATA rollback/retry and missing-snapshot publisher revocation, plus handler-level stale-token and fail-closed publisher tests.
- [x] Remote branch comparison completed; commit `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8` pushed and verified as origin HEAD; exact-head CI 43921670336 passed all three jobs; requested final source review completed.

**Implementation boundary and current result:** the accepted Phase 12 work adds no protocol field/message/action and leaves the 25-message / 23-action contract unchanged. RECONNECT still replays only a complete contiguous range of at most 50 events and otherwise restores from the authoritative snapshot. Room state is now version-migrated, `LEVEL_DATA` replacement is fully transactional, and publisher loss is token-fenced with fail-closed handling for missing snapshots. Lobby/readiness/start lifecycle transitions remain Phase 13 scope.
### Work items
- [x] Phase 12-A authenticates the reconnect token, binds the accepted socket to its owner, rotates credentials safely, rejects stale sockets and reconnects safely on Android.
- [x] Phase 12-B persists/restores the room cursor/status, bounds replay retention while preserving LifeLink evidence, and fails closed on damaged room/level recovery.
- [x] Add room schema versioning and atomic migrations (versions 1–2); migrate processed-action fingerprints and branch-aware item claims without losing legacy receipts/claims.
- [x] Make the complete `LEVEL_DATA` cross-table replacement atomic, including its native snapshot and room cursor writes; rollback emits no success ACK or uncommitted world snapshot.
- [x] Fence publisher loss/election/handoff by persisted session token and term; require a complete native snapshot before replacement election, rebase the replacement before it can publish, and revoke authority without fabricating state when snapshot recovery is impossible.
- [x] Add actual Durable Object SQLite coverage for migration, LEVEL_DATA rollback/retry and missing-snapshot publisher revocation, in addition to eviction/replay/valid handoff coverage.
- [x] Exact-head Actions CI 43921670336 passed all three required jobs for `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8`; the requested final review found no remaining Phase 12 implementation or automated-acceptance item.

### Acceptance criteria
- A reconnect either replays a complete event range or restores from a valid authoritative snapshot.
- Durable Object restart and schema migration do not lose or duplicate accepted gameplay state.
- At every point there is at most one publisher for shared native turns; handoff cannot duplicate Mob turns, death rewards or loot.
### Final Phase 12 closeout — 2026-11-16

Phase 12-A and Phase 12-B are CLOSED for implementation and automated acceptance on the authorized branch. The final implementation/test commit is `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8`; the branch was pushed and verified equal to origin. Exact-head Actions run [43921670336](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43921670336) passed Backend, Android and real Durable Object SQLite jobs. A final source/transaction/recovery/publisher review was performed in the user-requested continuation.

Final local evidence: TypeScript build/noEmit PASS; Backend 10 Vitest files / 744 reported executions (372 unique source scenarios; mirrored TS/JS outputs are not additional unique scenarios) PASS; real Workers Durable Object SQLite 14/14 PASS; Android core JVM 132/132 with zero failures/errors/skips and Debug APK assembleDebug PASS. The 25-message / 23-action protocol contract is unchanged.

Phase 12 does not claim a production Worker deployment or a physical two-device multiplayer match. Those remain explicit later gates: Phase 22 deployment/service preflight and Phase 23 user-led physical-device playtest. Phase 13 room/readiness/start lifecycle is the next implementation phase and was not started by this closeout.

## Phase 13 — Common Room/Session Lifecycle and Readiness (CLOSED: implementation + automated acceptance)

**Priority:** P0 · **Dependencies:** phases 10–12.

### Work items
- [x] Separate transport-connected, authenticated/session-bound, room-created/joined, world-synchronized, ready and playing states in the Android session model.
- [x] Implement explicit create/join/leave/ready/start/room-state operations and enforce mode-specific minimum/maximum player counts.
- [x] Make start contingent on valid room membership, owner/publisher authority, connected/ready members, matching world seed/sequence, complete native snapshot and no pending transition.
- [x] Implement start cancellation, handshake/room-operation timeouts, bounded reconnect retry/backoff, duplicate-session prevention, generation-fenced callbacks and pending-operation cleanup.
- [x] Wire the in-game lifecycle lobby after native-level publication, validate the authoritative roster on the render thread, and gate native gameplay until PLAYING.
- [x] Test simultaneous join/start serialization, cancellation/readiness reset, successful authoritative start, server broadcasts, late-join rejection and post-start cancel rejection in real Durable Object SQLite.

### 2026-11-17 closeout (CLOSED: implementation and automated acceptance)

The server room lifecycle and Android session-control layer are implemented and locally verified: WndMultiplayerLobby, validated authoritative roster, render-thread ROOM_STATE/MATCH_START delivery, reconnect/failure exit handling and hard native turn/input gate until PLAYING. Abrupt owner WebSocket loss transfers owner/publisher authority transactionally, invalidates every READY proof and broadcasts the current ROOM_STATE; the returning former owner resumes with the same player identity, a rotated token and the successor owner ID plus a fresh connected/offline roster. Local evidence: backend 372 unique TypeScript source scenarios / 744 reported Vitest executions; real Durable Object SQLite 17/17; Android core JVM 141/141; forced full test assembleDebug PASS. Exact-head GitHub Actions run 1272 (https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44149425355) is SUCCESS for commit fbf46ef15a1ec4554710a43894cfa4969c3176a7, with Backend, Android and Durable Object SQLite all green. Phase 13 is CLOSED for implementation and automated acceptance. Emulator UI/touch/layout checks were not run by user request and are explicitly deferred to Phases 20-21. No production deployment or physical two-device test is claimed.

### Phase 13 closeout
- [x] Abrupt owner WebSocket loss, atomic owner/publisher transfer, all-member READY-proof invalidation and authoritative ROOM_STATE broadcast verified by real Durable Object SQLite tests.
- [x] Former-owner authenticated reconnect, token rotation, stable player identity, ownership change and complete roster restoration verified by Android JVM regression.
- [x] Local backend, Durable Object SQLite, Android JVM and Debug APK builds pass.
- [x] Commit fbf46ef15a1ec4554710a43894cfa4969c3176a7 pushed to the permitted branch; exact-head Actions run 1272 [https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44149425355] passed all three jobs.
- Emulator-visible host/join/lobby flow remains a Phase 20 task; RTL/touch/layout review remains a Phase 21 task. These are not Phase 13 blockers.

### Acceptance criteria
- Connection alone never means the player is in a playable match.
- The client has a single explicit session state and cannot accidentally start twice or remain half-connected.
- Every failure ends in a truthful error, a safe retry state or a clean exit.
## Phase 14 — Internet/WebSocket Transport (split into 14-A and 14-B)

**Priority:** P0 · **Dependencies:** Phase 13 and the Phase 11–12 protocol/recovery contracts.

This phase is deliberately split at the transport boundary so the wire protocol and deterministic socket behavior can be closed independently from Android lifecycle/thread orchestration.

### Phase 14-A — WebSocket wire transport and protocol correctness

**Status:** CLOSED for implementation and automated acceptance — exact UTF-8 aggregate SNAPSHOT bound, pre-commit rejection, canonical full-snapshot builder, replay retention and local verification. Parent Phase 14 remains OPEN until 14-B.

Scope:
- [x] Verify the client endpoint mapping against Worker source: `/room/{roomCode}/websocket`, `lifecycle=1`, optional player identity assertion, and Bearer session credential only in the Authorization header (never in the URL).
- [x] Validate the complete RFC 6455 HTTP/1.1 upgrade: status 101, Upgrade/Connection tokens, canonical 16-byte request key and exact Sec-WebSocket-Accept; preserve non-101 HTTP status codes for session rejection handling; reject malformed/duplicate headers, unrequested extensions and protocols.
- [x] Harden TCP/TLS setup: explicit connect and upgrade-handshake timeouts, HTTPS hostname verification, and secure-scheme requirement whenever a session token is present; localhost tests verify that credentials are refused on `ws://`.
- [x] Implement bounded server-frame parsing and masked client-frame writing, including canonical 7/16/64-bit lengths, RSV/opcode/mask checks, fragmented text assembly, strict UTF-8, interleaved control frames, PING/PONG, CLOSE validation and bounded payload memory.
- [x] Add deterministic JUnit tests for the handshake/frame codec and an ephemeral localhost WebSocket peer that exercises the full upgrade, PING/PONG, fragmented message and CLOSE exchange (17/17 PASS).
- [x] Run focused transport tests and the full Android test/debug build; verify the client endpoint, lifecycle query and Bearer-header admission contract against Worker source.
- [x] Bound every event-bearing server-built client SNAPSHOT to the newest 200 replay rows while retaining older LifeLink proof rows in SQLite for server-side validation; cover RESYNC and prove the DB evidence is not deleted.
- [x] Stress the client 16 MiB envelope ceiling with a 100×100 level, 512 mobs, maximum per-cell collection counts, four co-op players, 2,060 stored proof/replay rows and a 200-row transmitted replay window; measured complete SNAPSHOT is 15,664,067 bytes.
- [x] Verify exact-head GitHub Actions on the published source-and-evidence SHA `907426a127151dc1acc7517496bd5415a5183526`: [run 1279 / 44329234387](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44329234387), all three jobs passed.

Acceptance for 14-A:
- [x] A valid local compliant endpoint completes the handshake; invalid/non-101 responses, bad accept values, malformed frames and unsupported data frames fail closed.
- [x] Every client frame is masked; server frames are unmasked; fragmentation and interleaved control frames preserve message boundaries.
- [x] Frame/message size, UTF-8 and close-code failures are bounded and deterministic; no attacker-controlled length can overflow an allocation.
- [x] Bearer credentials never appear in the request URL and are rejected on insecure endpoints.
- [x] Local/mock transport tests and exact-head GitHub CI run 1279 pass. A live production Worker smoke test is not claimed by localhost tests.
- [x] Confirm the 16 MiB ceiling is above the tested maximum-dimension/maximum-collection fixture after server replay-window bounding (15,664,067 bytes including the complete escaped SNAPSHOT envelope).
- [x] Enforce a universal accepted-message invariant: every complete client SNAPSHOT is at most 15.5 MiB UTF-8 (16,252,928 bytes), 512 KiB below Android's unchanged 16 MiB cap; oversized combinations are rejected rather than committed or truncated.
- [x] Count nested payload JSON before serialization and the final escaped NetworkMessage envelope before sending; verify exact UTF-8 byte parity and boundary behavior.
- [x] Preflight LEVEL_DATA, ACTION, JOIN_ROOM, READY, MATCH_START and projected floor transitions before their SQLite transaction or authoritative floor change commits.
- [x] Route LEVEL_DATA peer publication, RECONNECT, RESYNC, lifecycle and general snapshots through one bounded builder; filter lifecycle-v1 snapshots to connected room members.
- [x] Reject inbound UTF-8 text frames above 16 MiB before JSON.parse; keep Android MAX_MESSAGE_PAYLOAD unchanged.
- [x] Preserve SQLite replay/proof rows while sending only the newest 200 events in ascending order; prove 515 rows remain after RESYNC.
- [x] Verify local backend (380/380), real Durable Object SQLite (17/17), Android/JVM (159/159) and Debug APK build.

### Phase 14-B - Session lifecycle, Android threading and network transitions
**Status:** IN PROGRESS — 14-B1 callback/transport generation safety and 14-B2 render-thread dispatch are CLOSED with exact-head CI. 14-B3 Android network/background recovery, project endpoint wiring, monitor-generation fencing and safe localized connection-failure feedback are locally verified. Latest forced Android run after the failure-feedback follow-on: 12 JUnit reports / 176 tests / 0 failures / 0 errors / 0 skipped; Debug APK 35,220,632 bytes (SHA-256 `A3AF4DD93CD8606DBF9F9D217343434E3EFD722BA9C168172CED741C9FD953A4`). Exact-head CI for this follow-on is pending until its source+documentation commit is pushed. Hosted Worker room smoke and actual Android framework network/background runtime acceptance remain OPEN. Parent Phase 14-B and Phase 14 remain OPEN.
Scope:
- [x] Make connection callbacks, manager state transitions, reconnect/retry paths and cancellation/generation fencing thread-safe (14-B1).
- [x] Add deterministic manager/callback regressions for session replacement, stale SESSION delivery and cancellation during HTTP Upgrade (14-B1).
- [x] Queue inbound transport messages and disconnect/error callbacks onto the libGDX render thread; recheck transport identity/session generation when the queued callback executes (14-B2).
- [x] Guard deferred MessageRouter native/scene actions with the session generation captured when queued; stale work is discarded after endSession/session replacement (14-B2).
- [x] Marshal callback-caused SESSION/Dungeon.seed, typed MessageRouter native/scene mutations, and disconnect/error state callbacks onto the libGDX render thread with execution-time generation fencing (14-B2).
- [x] Wire Android connectivity monitoring for API 21+ and Activity create/resume/pause/destroy lifecycle; use default-network callbacks on API 24+ and INTERNET request callbacks on API 21–23.
- [x] Fence each Android network callback with a monitor generation and callback identity; invalidate the generation before teardown, clear old network state, and serialize state publication with monitor lifecycle to prevent late callbacks from a destroyed Activity.
- [x] Implement manager offline/background state: preserve authenticated sessions on transient network loss, pause retry/handshake timers, and resume retries after network/foreground recovery; add JVM regressions for offline and background transitions.
- [x] Add heartbeat timeout isolation from blocked socket writes and immediate generation-invalidating disconnect; cover with a backpressured localhost peer test.
- [x] Centralize room URL generation on the configured Worker name/account subdomain and validate room codes before connection.
- [ ] Validate connectivity callback behavior during actual Android network handoff, screen-off and activity recreation on a supported device/runtime.
- [ ] Run hosted Worker room creation/join, authenticated resume/token rotation and failure-visibility smoke tests when explicitly requested by the user (currently intentionally deferred).
Acceptance for 14-B:
- [x] An old socket/callback cannot change the state of a newer session or revive a closed session (manager callback generation/identity gate; JVM race regression).
- [x] No callback-caused scene/UI mutation occurs off the render thread; nested runnables inherit the session generation guard.
- [x] JVM manager regressions show network loss/recovery and background transitions preserve the authenticated session/token and pause retries without corrupting session/replay state.
- [ ] Verify Android framework connectivity callbacks and lifecycle through an actual supported Android runtime network/background cycle.
- [x] Deploy `spd-multiplayer-backend` through `.github/workflows/deploy-server.yml` using GitHub Actions Secrets; exact successful run [44549387460](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44549387460) deployed version `0285e269-b4fb-415b-bf78-03587851ba6c` with `MATCH_ROOM`.
- [ ] Service-level tests prove room creation/join, authenticated resume and failure visibility against the deployed Worker before physical-device acceptance (intentionally deferred by user instruction).

#### 14-B3 — Android network/background recovery and hosted-service wiring (in progress)

Local implementation/evidence: `docs/multiplayer/PHASE14-B3_ANDROID_NETWORK_RECOVERY.md`. Latest forced Android/JVM run: 11 reports / 172 tests / zero failures, errors or skips; 58 Gradle tasks executed successfully. Debug APK 35,219,222 bytes (SHA-256 `F31514F7D57573CAEEBD9633848AF9201DFA364AFD1E2A3CD67E5FD532D8951A`). Default CI no longer launches an Android Emulator; the retained lifecycle smoke script is guarded and NOT RUN. Backend deploy run [44549387460](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44549387460) on `7a4b95c9f260d6cf820b96a78cc771c116fa3f32` passed TypeScript + 380/380 Vitest and deployed Worker `spd-multiplayer-backend` with Durable Object binding `MATCH_ROOM`; version `0285e269-b4fb-415b-bf78-03587851ba6c`.
Exact-head CI for source commit 33513defbabf4bd3e64e0ee9ae9e2e90f2f4a48e passed 3/3 jobs in run 44576949868 (Backend, Durable Object SQLite, Android JVM/debug APK).

#### 14-B3 follow-on — honest setup and lobby failure feedback (2026-11-19)

- `MultiplayerErrorMessages` maps internal manager/transport error codes to safe localized resource keys for offline/background state, session handshake timeout, room-operation timeout/rejection, closed/invalid rooms, rejected/replaced session credentials and unavailable server cases. Unknown/null errors use a generic localized fallback; raw exception/HTTP text is not rendered.
- `MultiplayerSetupScene` catches synchronous `startSession` failures, keeps the player on setup and shows a localized `WndError`; it does not advance to hero selection after failed startup.
- `WndMultiplayerLobby` now uses the same classifier for room/session/lobby errors rather than appending raw `roomLifecycleError`, `sessionError` or `RoomLobbyState` strings.
- English and Arabic bundles contain the same 10 `connection_*` keys. `MultiplayerErrorMessagesTest` adds four JVM cases covering offline/background, session/room timeout, rejected room/session credentials, unreachable server, unknown and empty errors.
- This is failure-message correctness only, not a UI redesign or evidence of a working live room. Phase 20 remains the complete host/join/lobby flow and Phase 21 remains RTL/layout/navigation/cleanup. No emulator or hosted-service smoke ran.

The intended account host `spd-multiplayer-backend.magd.workers.dev` is deployed. GitHub Actions run [44549387460](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44549387460) succeeded; Cloudflare confirms script `spd-multiplayer-backend`, Durable Object binding `MATCH_ROOM`, version `0285e269-b4fb-415b-bf78-03587851ba6c`. `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID` and `MAGD_JWT_SECRET` were read from GitHub Actions Secrets; current code still does not use `MAGD_JWT_SECRET` because the protocol remains opaque random session tokens, not JWT. Per user instruction, hosted create/join/resume/WebSocket smoke is intentionally **deferred** and is not counted as accepted. Actual Android framework network/background runtime verification is also not run.

### Parent Phase 14 acceptance
- Internet sessions either establish the requested room or report a specific visible failure.
- Malformed frames, timeouts and disconnects cannot corrupt gameplay state.
- No UI scene is changed from an unsafe callback thread.
- Phase 14 is not CLOSED until both 14-A and 14-B satisfy their own evidence gates.

## Phase 15 — LAN Transport

**Priority:** P0/P1 · **Dependencies:** Phase 13. Phase 15 is split into two ordered slices. Bluetooth remains Phase 16.

### Phase 15A — TCP host/guest session transport

**Status:** LOCAL SOURCE, TARGETED JVM AND FULL ANDROID/JVM BUILD VERIFIED. Forced `test assembleDebug --rerun-tasks`: 58/58 Gradle tasks, 15 JUnit reports / 192 tests / 0 failures / 0 errors / 0 skipped. Exact-head CI passed 3/3 jobs on `e0a697f33b69783c431d6fafca264ca7505a2a83` ([run 44703924181](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44703924181)). Remote Wi-Fi/device acceptance remains pending. Phase 15A does not claim a playable shared native SPD match.

- [x] Bind the host TCP listener synchronously; a successful host start means the `ServerSocket` is actually bound. Do not route the host through a fake `127.0.0.1` guest connection.
- [x] Validate host/port syntax, require an explicit guest address, use bounded connect/handshake timeouts, and frame canonical JSON as strict UTF-8 with the same 16 MiB limit as the WebSocket transport.
- [x] Add `HELLO`/`SESSION` identity handshake; validate player IDs, reject duplicate identities and client sender spoofing, reserve pending slots, and cap a host at four players total.
- [x] Track accepted-but-not-authenticated sockets and authenticated peers; close them deterministically on startup failure, disconnect or host shutdown. Broadcast peer departure to remaining connected peers.
- [x] Integrate the LAN host endpoint and guest handshake with `MultiplayerManager` without creating a separate LAN gameplay event pipeline.
- [x] Add localhost JVM tests for endpoint parsing, UTF-8 framing and limits, host/guest handshake and bidirectional messages, duplicate identities, four-player capacity, bind conflicts, fake host endpoints, shutdown cleanup, peer departure, sender spoofing, authenticated-guest host shutdown and refused-port failure.
- [ ] Complete the shared native gameplay/session contract: server-authoritative roster/readiness/MATCH_START and native SPD action/snapshot authority are not established by opening a TCP connection. Do not claim this transport foundation alone is a playable co-op room; retain the mode/gameplay gates in Phase 17 and the user-facing lobby flow in Phase 20.

### Phase 15B — UDP discovery and local-network selection

**Status:** LOCAL SOURCE, TARGETED JVM AND FULL ANDROID/JVM BUILD VERIFIED. Targeted 15B/TCP tests: 25/25 pass. Forced `test assembleDebug --rerun-tasks --no-daemon`: 58/58 Gradle tasks; 19 JUnit reports / 208 tests / 0 failures / 0 errors / 0 skipped. Debug APK: 35,234,408 bytes; SHA-256 `FE7C9278E9169B59197323908C623734318EAF89711821A28FB2438931A07AFD`. Exact-head CI passed 3/3 jobs on `13f495b615d58fbecaad21c479aa9aff4201e6dd` ([run 44712869490](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44712869490)). Real same-network Wi-Fi/device acceptance remains pending. Localhost and injected-interface tests do not prove broadcast delivery between physical devices.

- [x] Implement a tracked, cancellable UDP host announcer whose lifetime is owned by the bound host transport and ends on disconnect.
- [x] Implement a bounded five-second discovery window that survives poll timeouts, rejects malformed/oversized/version-mismatched datagrams, deduplicates hosts and validates host name/identity/TCP port. UDP beacons are discovery hints, not cryptographic peer authentication.
- [x] Enumerate up non-loopback/non-virtual IPv4 interfaces, send directed broadcasts from the matching local address, filter unusable/limited-broadcast destinations, and retain manual IPv4 join as a fallback. Physical reachability still requires the Wi-Fi acceptance gate.
- [x] Marshal host-found and search-complete callbacks onto the libGDX render thread; fence both by scene generation and closed/manual-selection state; cancel and close discovery immediately after first-host/manual selection or scene destruction.
- [x] Add JVM tests for packet version/UTF-8/size and invalid values, interface filtering/order, periodic multi-interface announcement, an interface permission/error failure, announcer shutdown, localhost UDP malformed/duplicate hosts, bounded empty results, completion/cancellation notifications, pending TCP host announcer lifecycle and cleanup.

### Phase 15 acceptance criteria

- 15A: listener readiness is truthful; the host is not a loopback guest; every admitted peer has one validated identity; duplicate/over-capacity/spoofed clients are rejected; message framing is bounded; shutdown leaves no listener, accepted socket or pending identity behind.
- 15B automated acceptance: versioned bounded discovery packet; bounded/cancellable search; malformed datagrams do not terminate search; duplicate beacons collapse; announcer lifecycle follows TCP host; UI callbacks are render-thread and scene-generation safe. Physical network reachability is not claimed and is deferred until after Phase 22.
- 15A and 15B implementation and local automated acceptance are complete. Real Wi-Fi/device acceptance remains a deferred gate after Phase 22; do not run physical network tests earlier. Localhost tests do not prove Wi-Fi discovery or two-device play.
## Phase 16 — Bluetooth Transport (split into 16A + 16B)

**Status:** implementation and automated acceptance complete; Android/device/network acceptance is deferred until after Phase 22.

**Priority:** P1 · **Dependencies:** Phase 13.

### 16A — RFCOMM transport foundation (complete — local automated acceptance and exact-head CI green)

- [x] Remove the null-provider fabricated-success path. Missing Android provider now fails as `BLUETOOTH_UNAVAILABLE`; a listening RFCOMM server is not reported as a connected peer.
- [x] Register the Android RFCOMM provider from `AndroidLauncher`; declare Bluetooth as an optional device feature and add legacy API<=30 permissions plus `BLUETOOTH_CONNECT` for API 31+.
- [x] Implement Classic Bluetooth RFCOMM server accept and guest MAC-address connect with one stable service UUID. Connect success is delivered only after socket streams are acquired.
- [x] Add strict UTF-8 newline frame codec capped at 16 MiB, rejecting malformed UTF-8/surrogates, empty/truncated/over-limit frames and delimiter injection.
- [x] Fence stale operations by generation; own and close listener/pending/active sockets and streams; add bounded client-connect timeout, EOF and failure cleanup; serialize stream writes.
- [x] Preserve the manager's transport-only state: raw Bluetooth socket success becomes `TRANSPORT_CONNECTED`, never `ROOM_JOINED` or `PLAYING` without a later protocol/authority transition.
- [x] Add JVM contract/failure tests for provider absence, host/guest starts, invalid MAC, false connected callbacks, stale callback, send before readiness, error/rollback, frame boundaries, canonical message envelope, manager state and localized error mapping.
- [x] Forced full local `test assembleDebug --rerun-tasks --no-daemon --console=plain`: 58/58 Gradle tasks; 21 JUnit reports / 229 tests / 0 failures / 0 errors / 0 skipped; APK 35,241,088 bytes, SHA-256 `09E3F58DB6EC115A3C352C00927517F5C42221973EDA7CA6E64A1664D22066CD`.
- [x] Exact-head CI for `aa152e622ca2b99ad58e290abab184bd98dce2f1` passed **3/3 jobs** in [run 44725344597](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44725344597): Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile.

### 16B — Device discovery, pairing consent and user experience (complete — local automated acceptance and exact-head CI green)

- [x] Add platform-neutral paired/discovered peer model, validated MAC/name sanitization, stable paired/discovered merge, selected-peer state, deterministic ordering and a bounded 32-device catalogue.
- [x] Implement Android Classic Bluetooth discovery with a 20-second bound, cancellation, timeout/error radio stop, receiver unregister, adapter-state handling, stale-generation rejection and scene lifecycle cleanup. Expose only RFCOMM-capable Classic/Dual peers; BLE-only peers are excluded.
- [x] Add Android-version-specific consent: API 31+ CONNECT + SCAN for guests and CONNECT + ADVERTISE for hosts; API 23–30 fine-location runtime permission plus enabled Location services for discovery; API 21–22 legacy permission path. Keep hardware optional and legacy manifest permissions capped at API 30.
- [x] Handle first denial, permanent denial, request failure, user cancellation, Bluetooth enable consent, host discoverability consent, discoverability denial and return/retry with explicit localized errors.
- [x] Require successful Android host discoverability consent before host transport startup; clamp the requested visibility window to 60–300 seconds. Fence the continuation between permission success and the discoverability prompt so a destroyed/replaced scene cannot open a late system dialog.
- [x] Add guest Search/Stop, Choose Device, selected-device state and a six-entry paginated picker. Bluetooth MAC state is separate from LAN IPv4/port fields.
- [x] Handle bond removal, clear a removed selected peer, normalize pairing/peer-unavailable failures, cancel Bluetooth discovery before RFCOMM guest connect when SCAN permission is available, and keep transport callbacks fenced by controller/scene generations.
- [x] Add bilingual messages for device search, empty results, selection, pairing/system consent, permission denial/permanent denial, legacy Location services, adapter enable, host visibility, cancellation and peer loss.
- [x] Add JVM tests for permission-preparation cancellation, stale discovery callbacks, paired/discovered merge, selected-device removal, bounded device catalogue, malformed MAC/display names, host visibility grant/denial and host-scene destruction before discoverability.
- [x] Forced full local `test assembleDebug --rerun-tasks --no-daemon --console=plain`: **BUILD SUCCESSFUL; 58/58 actionable Gradle tasks; 24 JUnit reports / 244 tests / 0 failures / 0 errors / 0 skipped**. Bluetooth-focused classes: 39 tests / 0 failures / 0 errors / 0 skipped. Debug APK: **35,261,178 bytes**; SHA-256 `83E2F714EE4738F5AF4E325EB463C1F048C24F8631DB72D9F8AD1D7FC4509A0B`.
- [x] Push and verify exact-head CI for Phase16B commit `e0d3c48b9be6a07e7b2190d26868cc6ba9d2f0c7`: **3/3 jobs passed** in [run 44750636857](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44750636857).

### Phase 16 acceptance criteria

- [x] Bluetooth is never reported connected before a real RFCOMM peer socket and streams exist; missing adapter/provider, disabled adapter, permission denial, timeout, cancellation and disconnect are truthful and recoverable.
- [x] Framing is bounded, strict UTF-8 and compatible with the canonical network message envelope.
- [x] Transport connection is not conflated with room membership or authoritative native gameplay.
- [x] Exact-head CI passes for the Phase16B implementation commit `e0d3c48b9be6a07e7b2190d26868cc6ba9d2f0c7` in [run 44750636857](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44750636857) (3/3 jobs). Real hardware/network acceptance is deliberately postponed until **after Phase 22**, per user instruction; no Android app/emulator/ADB/physical adapter test is to be run earlier. Physical gameplay remains Phase 23.
## Phase 17 - Co-op Rules and Shared Match Lifecycle

**Priority:** P1; **Dependencies:** phases 12-16. **Status:** IMPLEMENTATION + AUTOMATED ACCEPTANCE COMPLETE; exact-head GitHub Actions passed 3/3 jobs on `e1971328767f55ea4b923e3539827fa7885c6c1d` ([run 44931950879](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44931950879)). Real-service acceptance remains Phase 22; physical-device gameplay remains Phase 23.

### Phase 17-A - Authoritative room and match lifecycle
- [x] Preserve and verify server-owned Co-op capacity, membership, minimum players, shared seed/depth/sequence and start/readiness gates.
- [x] Make allReady depend on connected membership and ready proofs matching current seed/sequence; require a complete current native snapshot and connected current-term publisher before READY.
- [x] Publish one Co-op roomStatus across LOBBY, READY, PLAYING, SUSPENDED, RECOVERING, ENDED and CLOSED while retaining internal gameStatus compatibility.
- [x] Persist publisher loss/successor handoff as SUSPENDED or RECOVERING; restore PLAYING only after a successor's validated rebase and current publisher-ready term commit atomically.
- [x] Make Android validate room/game-state combinations and reject stale MATCH_START or local-sync attempts to bypass recovery.
- [x] Add backend and Android regressions for current/stale proofs, publisher loss/recovery, invalid state combinations and delayed messages.
- [x] Exact-head CI on final commit 63bba7e3505d6743983aef006ed09572253bd099 passed 3/3 jobs in [run 44765157649](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44765157649): Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile.

### Phase 17-B - Player life-state and match-end policy (IMPLEMENTED; EXACT-HEAD CI PASSED 3/3)
- [x] Define death, revive, respawn eligibility, resource/cost rules, spectator state and action availability. No free respawn: native Ankh rules remain authoritative; an unblessed Ankh gates native REVIVE, and a player without a valid unblessed Ankh becomes SPECTATOR.
- [x] Define final-living-player and match-end rules, including dead-player reconnect, voluntary leave and rejoin policy. A transport disconnect preserves membership/life state; explicit LEAVE persists LEFT, removes membership/readiness and blocks stale-session rejoin.
- [x] Make death/revive/lifecycle events exactly-once and define ordering for death/revive, voluntary leave and floor transitions while another player acts. Pending or incoherent revival state blocks floor transition. PLAYER_LEFT precedes MATCH_END; both event and terminal state are committed atomically.
- [x] Add race, persistence, reconnect, leave/rejoin and match-end tests, including missing/orphan member rows, invalid life snapshots, publisher/owner handoff, rollback, Durable Object eviction, and LAN SESSION/PLAYER_LEFT handshake ordering. Local suites: Backend 408/408; Durable Object SQLite 18/18; Android JVM 246/246 across 24 reports; Gradle 58/58 tasks including Debug APK. Final exact-head CI passed Backend, Durable Object SQLite and Android on `e1971328767f55ea4b923e3539827fa7885c6c1d` ([run 44931950879](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44931950879)).

### Parent Phase 17 acceptance
- [x] All co-op participants agree on match state, membership, alive/dead/spectator/left state and allowed actions.
- [x] Death/revive and lifecycle changes are exactly-once events.
- [x] There is no implicit local-only respawn or fake ready state.
- [x] Exact-head CI passed all 3 required jobs (Backend typecheck/tests, Durable Object SQLite rollback/eviction, Android JVM tests + Debug APK) on `e1971328767f55ea4b923e3539827fa7885c6c1d` ([run 44931950879](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44931950879)). Device/emulator/ADB/Bluetooth/real-network tests remain deliberately deferred until after Phase 22.

## Phase 18 - PvP and Deathmatch Enforcement

**Priority:** P1 | **Dependencies:** Phase 17 and the recovery/event rules in Phases 10-12.

### Phase 18-A - Authoritative mode policy and target admission

- [x] Establish one Worker-side mode-rule matrix for supported mode identity, minimum/maximum room size, player-target policy, team policy, friendly fire, revive/respawn capability, shared-map flag and death behavior.
- [x] Apply that matrix when creating rooms, joining rooms, projecting room capacity, starting matches and recovering persisted mode metadata.
- [x] Enforce player-target restrictions server-side: only PvP Arena and Deathmatch permit free-for-all player targets; both identities must be distinct, ALIVE, have positive HP and be verified room members in lifecycle-v1 rooms.
- [x] Keep PvP spectators from submitting normal gameplay actions; Deathmatch normal ACTIONs also require ALIVE state and positive HP until native respawn is implemented in 18-B.
- [x] Preserve native Java SPD combat as the source of damage outcomes; the Worker validates and routes combat requests/results.
- [x] Add positive/negative mode-matrix and real MatchRoom action-admission tests.

**18-A acceptance:** the Worker fails closed for unknown modes, mismatched room capacities, forbidden player targets, non-members, and competitive combatants whose state is not ALIVE or whose HP is not positive. Implementation and automated acceptance are CLOSED on source commit `f81c6bfb1510c22a724dbb11c326ade85d0789c0`; exact-head GitHub Actions run [44943258563](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44943258563) passed all 3 required jobs (Backend, Durable Object SQLite, Android JVM/Debug APK). Team assignment remains unsupported: competitive rooms are free-for-all because no durable team identity exists in the player schema.

### Phase 18-B - Competitive life, scoring, visibility and match resolution

**Status: CLOSED for the agreed current scope and local automated acceptance.** The trusted non-player SPD simulation and participant-private static-map boundary are explicitly deferred until after Phase 22; this closeout does not claim that static map secrecy is implemented.

- [x] Implement and verify actual Deathmatch auto-respawn and PvP spectator/elimination behavior without bypassing SPD's native life flow; real Durable Object MOVE/REVIVE tests verify Deathmatch grants, PvP SPECTATOR outcomes, native Hero merge and rollback/retry.
- [x] Complete exactly-once kill/death scoring, killer attribution, score limits/tiebreaks and durable score persistence; MatchRoom policy/integration and real Durable Object eviction tests verify a single winner/result.
- [x] Resolve simultaneous kills, same-tick attacks, target/attacker locks, duplicate completions, disconnect/rejoin and authority handoff deterministically; real three-/four-client WebSocketPair races cover target locks and terminal scoring, real REVIVE socket retries/competing grants cover one-use consumption, and MatchRoom/SQLite tests cover stale publisher handoff/reconnect.
- [x] Audit all competitive death producers and secondary retaliation/self-death paths. Every `recordCompetitiveDeath()` call in `server/src/match-room/actions.ts` has been mapped to its native action branch and existing focused integration coverage; see the source-to-test matrix in `docs/multiplayer/PHASE18_B_COMPETITIVE_LIFECYCLE_AND_SCORING.md`.
- [x] Audit PvP/Deathmatch dynamic disclosure for movement/from/to/transition positions, player/Mob combat, unseen targets, deleted lethal Mobs, collateral/loot positions, missing origins, per-recipient snapshots, replay and reconnect. Current session token plus connected=1 is required before inbound frames, RESYNC or RECONNECT snapshots; stale/disconnected sockets receive no private room data.
- [x] Verify the existing win conditions and persist/broadcast exactly one final result accepted consistently by all clients; four real WebSocketPair clients race lethal results and SQLite records one MATCH_END while the losing result is rejected.
- [x] Bind Android's client GameMode to the first supported server-authored lifecycle ROOM_STATE, MATCH_START, complete SNAPSHOT or valid terminal result; reject missing/unsupported/conflicting competitive mode data and reset the binding only for a new session. Native restore, direct MATCH_END, EVENT_BATCH, join and mode-drift regressions are added.
- [x] Add positive/negative race, replay, scoring, life-state, visibility-boundary and end-condition tests; include real WebSocketPair target-lock, simultaneous terminal-result, REVIVE retry/grant-contention tests and native SPD Headless deterministic generation tests.

**18-B acceptance within the agreed current scope:** forged payloads cannot alter score or winner; concurrent outcomes converge to one persisted score table and one terminal match result; dynamic entities/events are filtered by native radius + LOS and session identity. Static dungeon tiles, transitions, visited/mapped state, native metadata and shared generation seed remain outside this closeout and are not described as private.

**2026-11-25 closeout evidence:** source/test baseline `b4b08daf9a899791c1d4bb884f33583191139f37`; local branch was clean and seven commits ahead of its tracking branch before this documentation closeout. Backend build PASS; `npm test` 484/484 across 9 files plus all six schema/protocol/routing/payload guards; focused MatchRoom integration 122/122 (mode-policy + MatchRoom 133/133); real Workers Durable Object SQLite/WebSocketPair 28/28; Android `test :core:headlessTest assembleDebug --rerun-tasks` previously passed 60/60 tasks and 263 tests (261 Core JVM + 2 original-SPD Headless), zero failures/errors/skips. The latest closeout reruns confirm Backend and real Workers Durable Object SQLite PASS; the forced Android/Headless rerun also passed: 60/60 tasks, 263 tests, zero failures/errors/skips, APK SHA-256 7143C1844E7748DD1491DEC2D5B527AD659D724DE0D15283F28924DF3DCFA443. No protected Java file is changed. No production Worker smoke, hosted exact-head CI on the unpushed closeout, or physical-device run is claimed.

**Only deferred 18-B scope - resume after Phase 22 closes:** move the original SPD simulation out of participant control into the selected trusted per-room service, then implement recipient-private static-map disclosure and pass the nine end-to-end gates in `docs/multiplayer/PHASE18_B_TRUSTED_SIMULATION_GATE.md`. Until that work passes, the elected Level Publisher still has the complete native map/seed. This is a documented exception, not a completed secrecy feature. Phase 22 remains the automated/deployed-service preflight; this trusted simulation project is ordered after it and before treating competitive static-map privacy as delivered.

### Phase 18 aggregate acceptance

- [x] PvP/Deathmatch cannot bypass target, team-policy, score or win rules through forged payloads; forged inline player-target results are routed to the target authority and score/winner mutations are derived from the accepted authoritative result.
- [x] All clients agree on final scores and exactly one match-end outcome; real four-client WebSocketPair contention persists one MATCH_END and rejects the competing terminal result.
- [deferred until after Phase 22] Full static-map confidentiality: dynamic entities/events are filtered by native radius + LOS, but static tiles/transitions/native metadata/shared seed remain visible until a trusted non-player SPD simulation authority and recipient-private map protocol are implemented and verified. Do not claim the map is currently private.

## Phase 19 - Survival Mode Enforcement

**Priority:** P1 | **Dependencies:** Phase 17 and the shared protocol/recovery path.

**Aggregate status:** COMPLETE for implementation and local automated acceptance (19-A + 19-B, 2026-11-25). Versioned Survival is playable only under survivalRulesVersion=1; legacy descriptor-only rooms remain fail-closed. The later Phase 22 deployed-service preflight and Phase 23 user-led physical-device playtest remain open global project gates.

### Phase 19-A - Fail-closed baseline and safe disabling

**Status:** Implementation and local automated acceptance complete. Android/JVM tests and Debug APK build passed; the initial combined task-graph Headless mismatch and successful isolated rerun are recorded in the Phase 19-A test evidence.

- [x] Preserve SURVIVAL as a recognizable persisted mode descriptor while excluding it from the playable-mode set.
- [x] Reject new Survival room creation with UNSUPPORTED_GAME_MODE; preserve INVALID_GAME_MODE for unknown values.
- [x] Reject joins and match starts for Survival, including rooms recovered from legacy persisted metadata.
- [x] In an authenticated legacy Survival room, permit only PING and safe LEAVE; reject reconnect/resync, readiness, chat, gameplay actions and level/publisher mutation messages.
- [x] Prevent Android local room creation and local match start while Survival is selected; preserve the selected mode and surface UNSUPPORTED_GAME_MODE instead of silently substituting Co-op.
- [x] Add mode-policy, Android lifecycle and actual Workers Durable Object SQLite regressions.

**19-A acceptance boundary:** legacy Survival metadata remains identifiable for safe exit/recovery, but no participant can create, join, start or mutate a Survival run. PING is allowed only after normal active-session authentication; LEAVE remains available for safe exit. This slice does not define or claim Survival progression, scoring, match results or gameplay.

### Phase 19-B - Full authoritative Survival run

- [x] Define the complete rules contract: 2-4 player frozen roster, 100-floor cap, one point per native Mob kill, one-life spectator state, terminal conditions and deterministic tie-break.
- [x] Define Survival-specific death/continuation/spectator/respawn/leave/reconnect/rejoin policy: no respawn or revival; disconnect is recoverable; explicit leave is terminal; only existing cohort members may resume.
- [x] Implement server-authoritative scoring, progression and immutable results; persist reward receipts, counters, terminal events and results transactionally with retry/idempotence and Durable Object recovery. Reuse the existing authenticated reconnect and publisher-handoff lifecycle.
- [x] Implement Android version-1 mode/state validation, immutable result validation, conflicting/stale replay rejection, one-time presentation and Arabic/English terminal results UI.
- [x] Add server rule tests and real Workers Durable Object SQLite tests for versioned admission/legacy rejection, score receipts, transaction rollback/retry, terminal results, eviction and recovery; existing real lifecycle integration tests cover reconnect/session replacement and publisher authority handoff.
- [x] Admit SURVIVAL only when survivalRulesVersion=1; legacy descriptor-only rooms remain restricted to authenticated PING/LEAVE.

**19-B activation gate:** PASSED for local automated acceptance. The server creates and runs only version-1 Survival rooms; older rooms fail closed. TypeScript build, 492 backend tests plus protocol guards, 32 real Workers Durable Object SQLite tests, 264 JUnit tests and Android Debug APK packaging passed. Deployment/hosted exact-head CI and physical-device gameplay are not claimed and remain in later Phase 22/23 scope.

### Aggregate Phase 19 acceptance

- [x] Version-1 Survival is enforced by server and Android; legacy descriptor-only Survival and unknown modes fail closed without Co-op fallback.
- [x] Original participants use one persisted progression/score/result state; committed terminal results survive reconnect and Durable Object recovery.
- [x] Death, spectator, explicit leave, disconnect and existing-session reconnect semantics are explicit and server-enforced.
- [x] Unsupported versions/legacy rooms/unknown modes fail closed; no silent Co-op fallback or client-authored score/result is accepted.



**19-B closeout evidence:** See docs/multiplayer/PHASE19_B_SURVIVAL_AUTHORITATIVE_RUN.md for the complete rules contract, state/result model, security boundaries and local test evidence. Debug APK SHA-256: 6AA5BBF9ACADDBAFC3253B98E8AFA1183196F1AAF93AFE28977F9E5133FBF1E3 (37,106,357 bytes). No Worker deployment, remote smoke test or physical-device playtest is claimed.
## Phase 20 — Truthful Host/Join and Setup UX

**Priority:** P1 · **Dependencies:** phases 13–19.

### Phase 20-A — Truthful transport availability and initial room gate (local automated acceptance)

**Implementation code/test commit:** `9e56ed15028357c16562c2a763ca8aaa276cc515` (local branch only; no exact-head CI claim).

- Audited the TitleScene → transport picker → setup → initial session/room handoff as one connected flow.
- LAN and Bluetooth remain transport-only: their existing TCP/RFCOMM foundations do not supply lifecycle-v1 room roster/readiness/MATCH_START. The picker now labels those choices truthfully and explains the limitation instead of routing into a false playable setup.
- Internet setup exposes distinct connecting, authenticating, opening-room, waiting-room, retrying and failed states. Only a confirmed lifecycle-v1 room member may advance to HeroSelect. Duplicate submit controls are guarded and pending setup sessions are cleaned up if the scene is abandoned before confirmation.
- Added `MultiplayerConnectionFlowTest.java` (6 tests). Focused connection/reconnect run: 35/35. Full forced Gradle `test assembleDebug`: 58/58 tasks, 270 Core JUnit tests / 25 XML reports, zero failures/errors/skips. Debug APK: 35,276,200 bytes; SHA-256 `D5545CC826F92191DCA531FBA836D8680FB8EEA529E4326B37C41E89DD8E0498`.
- Phase 20-A is a local source/test result only: no exact-head CI, deployment/service smoke, emulator/ADB rendering, LAN/Bluetooth pairing, or physical-device match is claimed. Phase 20 and Phase 21 stay OPEN; host/join clipboard UX, full lobby/world readiness states and RTL/layout work are not complete.

### Phase 20-B — Internet host/join room codes and rejection feedback (local automated acceptance)

**Implementation commit:** 5e8323b461bf8bb1a63041cc15af51593518d8d8 (same permitted branch; local only).

- Implemented separate Internet Host/Join choices, host room-code generation/read-only display/copy, join code entry with existing clipboard paste, dynamic Create Room / Join Room action and local code validation.
- Added a shared strict room-code utility. Codes normalize to uppercase ASCII and are canonicalized before the Worker URL path is created, preserving one Durable Object identity for both participants.
- Preserved the real server error code from correlated ERROR payloads. Room-not-found, full, not-joinable, code conflict, closed and invalid-code conditions have distinct localized messages. Host collision/closed-identity responses produce a new code for a user-driven retry; failed join retains its entered code.
- No protocol or server schema/source change. The Worker remains authoritative for existence, lifecycle and capacity. LAN and Bluetooth remain transport-only.
- Final forced local acceptance: 58/58 Gradle tasks, BUILD SUCCESSFUL, 277 Core JVM tests / 26 XML reports / 0 failures/errors/skips. Debug APK 35,278,404 bytes, SHA-256 C96283D21CD4E07396D6A269EFA7715DD69FFBF997F628E01C0E5C19396288BE.
- No exact-head CI, production Worker deployment/live room test, emulator/ADB rendered UI or physical-device match is claimed. Complete lobby/world-sync/readiness acceptance and Phase 21 RTL/layout remain open. See docs/multiplayer/PHASE20_B_HOST_JOIN_ROOM_CODES.md.

### 2026-11-30 — lifecycle-v1 room-entry follow-up (local acceptance only)

- Explicitly request lifecycle-v1 on the Internet room WebSocket upgrade; preserve the query through the WebSocket request target.
- Treat correlated CREATE_ROOM/JOIN_ROOM ACK as acceptance only. Keep the entry operation pending until a lifecycle-v1 ROOM_STATE confirms this player's room membership, and distinguish operation timeout from missing room-state timeout.
- Keep room-code input inside the active setup scene and guard it against destroyed/pending scenes.
- Full Android Core suite: 307 tests / 31 JUnit XML / 0 failures, errors or skips; :android:assembleDebug PASS (46 actionable tasks). Debug APK: 37,160,695 bytes; SHA-256 7F06F3BDB9C99DBCFDE5931CDB2ADE42FE38BD6637197853B44ADF34C2D774A3.
- Backend re-verification: 495/495 Vitest tests across 10 files plus six protocol/schema/routing/payload guards PASS; TypeScript build PASS. Worker/MatchRoom tests verify lifecycle=1 forwarding, lifecycle-v1 SESSION negotiation, correlated CREATE/JOIN ACK then ROOM_STATE, and correlated ROOM_NOT_FOUND rejection. Server production source was not changed.
- No Worker deployment/live create-join smoke, exact-head CI, emulator/ADB, or physical-device acceptance is claimed. Phase 20 remains OPEN.

### 2026-12-01 — Batch 4 LAN peer transport boundary (PARTIAL; Phase 15 and Phase 20 remain OPEN)

- Preserved the prior TCP listener, UDP discovery and manual IPv4 behavior. `LANTransport` now exposes a host-only `PeerListener` seam with a host-generated UUID connection ID for each accepted socket, plus peer connect/message/disconnect callbacks. `transportPlayerId` remains an untrusted HELLO claim and is not a room identity or membership proof.
- Added direct peer delivery by the host-generated socket key through `sendToConnectionId(...)`; the legacy `sendToConnectedPlayer(...)` remains a HELLO-claim compatibility path. A two-peer JVM test proves connection-ID targeting reaches only the selected socket and rejects an unknown connection ID. Both methods remain transport primitives, not authorization. When the peer listener is installed, LEAVE reaches it before socket closure and disconnect is delegated to the listener rather than synthesized as transport `PLAYER_LEFT`; the no-listener compatibility path remains unchanged.
- `MultiplayerManager` no longer promotes LAN SESSION handshakes to `ROOM_JOINED` or `isMultiplayerActive`. `MultiplayerConnectionFlow` requires the same authoritative lifecycle-v1 membership confirmation.
- Forced full Core rerun after the Native SPD adapter and final regression test: **343 tests / 36 JUnit XML reports / 0 failures / 0 errors / 0 skipped**; Gradle BUILD SUCCESSFUL with all 8 actionable tasks executed. The new `SPDNativeRoomAuthorityPortTest` passes 4/4. See `docs/multiplayer/LAN_TRANSPORT_PEER_BOUNDARY.md`.
- The in-process authority now permits only a strict seed-only pre-world lobby (`depth=0`, `branch=0`, `sequence=0`, no snapshot/transition); create/join can proceed, but READY/START remain gated on a complete Native snapshot for depth >= 1. Survival creation waits for a real initial world. Manager adopts ROOM_STATE seed when SESSION omits it and rejects mismatches.
- A production `SPDNativeRoomAuthorityPort` now exists. It uses the real render-thread identity, native `Dungeon.initSeed()` selection/pinning helper, strict pre-world state, live Dungeon/Level/Hero state, complete snapshot and Hero-state validation, Co-op-only admission, exact READY proof checks and the `SNAPSHOT` envelope expected by `MessageRouter`. It rejects in-match leave and publisher handoff until native transactions exist. The seed helper and authority still have no SetupScene/Manager Host installation callsite.
- Android build after the adapter and connected-Host seed gate: `:android:assembleDebug` PASS (46 actionable tasks; 5 executed, 41 up-to-date); APK 37,141,703 bytes; SHA-256 `772AA5752B3B3942815D28A7A690DDEB7775FE47DDDFF83D4A8A90A9B5EBF737`. Build only; no install or runtime test.
- The batch remains non-playable: `MultiplayerConnectionFlow` still enables authoritative lifecycle only for Internet; LAN/Bluetooth screens remain connection probes. No invitation exchange or socket HMAC envelope, connection-to-Session map, Delivery sink, RemoteHero materialization or local gameplay/event sequence route is connected. No push, PR, merge, deployment, emulator/ADB or physical-device test. Keep Batch 4 and Phase 15/20 OPEN.

### Work items
- [x] Audit TitleScene, MultiplayerTransportScene and MultiplayerSetupScene as one end-to-end flow (Phase 20-A).
- [x] Request lifecycle-v1 on the actual Internet room WebSocket upgrade and preserve the query through the handshake.
- [x] Keep CREATE_ROOM/JOIN_ROOM pending through correlated ACK until authoritative lifecycle-v1 ROOM_STATE confirms room membership.
- [x] Distinguish pre-ACK operation timeout from post-ACK room-state timeout and map both to localized feedback.
- [x] Keep the Join room-code dialog attached to the active setup scene and guard destroyed/pending scene state.
- [x] Provide explicit Internet host/join choice, room-code create/join/copy and authoritative rejection feedback (Phase 20-B).
- [ ] Complete remaining transport-specific LAN/Bluetooth integration.
- [x] Present Internet lobby mode, room status, capacity, owner, member life/connection state and readiness from authoritative ROOM_STATE.
- [ ] Show connecting, session-bound, waiting for peer, syncing world, ready, starting, retrying, disconnected and match-ended states distinctly.
- [ ] Disable start/gameplay controls until the selected transport, session and native world are actually ready.
- [x] Add deterministic room-error payload extraction and localized rejection-mapping tests (Phase 20-B).
- [x] Verify Worker forwarding preserves the lifecycle=1 WebSocket upgrade query and MatchRoom advertises lifecycle v1 in SESSION.
- [x] Verify server CREATE_ROOM/JOIN_ROOM correlated ACK ordering, authoritative ROOM_STATE membership and correlated ROOM_NOT_FOUND rejection.
- [x] Gate Internet lobby Ready/Start/Cancel/Leave by server membership, role, pending operations, snapshot readiness and lifecycle status.
- [x] Keep invalid room-code input editable and start JOIN_ROOM directly on valid dialog confirmation.
- [ ] Add UI/state tests for late callbacks, duplicate taps and complete connection-failure flows.
- [ ] Perform emulator/in-app acceptance of the complete host/join/lobby flow: lobby open/close, owner/non-owner controls, retry/failure exit and MATCH_START transition.

### Acceptance criteria
- First-time host/join flow is understandable without implementation knowledge.
- The UI never presents a transport connection as a playable match.
- Every advertised action leads to a real supported operation or an explicit explanation.

## Phase 21 - Localization, RTL/Layout, Navigation and Cleanup

**Priority:** P1 - **Dependencies:** Phase 20. Phase 21 is split into two ordered slices. The unfinished Phase 20 lobby/world-readiness work remains independently OPEN; Phase 21-A is limited to setup/transport UI foundations that can be implemented and tested without claiming lobby completion.

### Phase 21-A - Bilingual copy, mixed-direction text and responsive setup layout

**Status:** LOCAL IMPLEMENTATION AND AUTOMATED ACCEPTANCE PASS on 6c82c9d4622abea5ed0ed8eca2c9edda9a509352. Rendered emulator/device acceptance is deliberately left to 21-B; parent Phase 21 remains OPEN.

- [x] Replace visible hardcoded LAN IP dialog/label and default LAN host display copy with English/Arabic resource keys.
- [x] Use RenderedTextBlock for multiplayer setup titles, dynamic LAN/Bluetooth status/selection labels and room-code text so the existing Arabic shaping, BiDi, wrapping and RTL alignment path is used.
- [x] Preserve left-to-right display for ASCII room codes, IPv4 addresses and ports without forcing non-ASCII device names out of their natural direction.
- [x] Clamp setup/transport horizontal margins, role-button widths, centered button widths and positions to the virtual viewport; allow multiline button labels on narrow layouts.
- [x] Add pure JVM geometry tests across 135/160/240/360/480 virtual widths, mixed-direction text tests and IPv4 validation tests.
- [x] Verify English/Arabic resource bundles have 125 unique keys each, exact key parity and no duplicates.
- [x] Run the forced full Android/Core suite: test assembleDebug --rerun-tasks - 58/58 Gradle tasks; 287 JUnit tests / 29 XML reports / zero failures, errors or skips. Debug APK 35,279,728 bytes; SHA-256 D82D03BB865269EB9F29729B8D3C7D4F85741FF80BEEE69E75BDC8D6704A3914.
- [x] Arabic transport/setup Host/Join visual checks were performed in Phase 21-B on Pixel_7_Pro emulator in portrait and forced landscape. English, tablet, touch-target and full safe-inset/accessibility review remain open Phase 21-B work.

Implementation/evidence: docs/multiplayer/PHASE21_A_LOCALIZATION_RESPONSIVE_LAYOUT.md.

### Phase 21-B - Navigation, cleanup, accessibility and visual acceptance

**Status:** PARTIALLY IMPLEMENTED / LOCAL AUTOMATED ACCEPTANCE PASS / ARABIC EMULATOR VISUAL ACCEPTANCE PARTIAL. Parent Phase 21 remains OPEN.

**Local implementation commit:** `7e1509691c0da232224fc8e2f2aec253637bb39a` (not pushed; documentation checkpoint `d4fffd56113ab53f5050624d4a257bfcae9a6425` is committed locally).

- [x] Rebuild MultiplayerTransportScene and MultiplayerSetupScene around the game's animated TitleBackground, IconTitle header, dark readability overlay and native Chrome panels/buttons. Use stacked cards in portrait and three transport cards in landscape.
- [x] Give room setup a consistent framed surface, responsive Host/Join controls, room-code/copy layout, role-specific guidance and status feedback that does not render an empty frame. Keep unavailable LAN/Bluetooth authoritative-room modes visibly unavailable.
- [x] Add localized English/Arabic descriptions and Host/Join hints; verify 132 unique keys in each bundle, exact parity and no duplicates.
- [x] Harden user exit: leave before teardown when possible; cancel pending CREATE/JOIN; handle disconnected transport; clean up discovery/transports and ignore stale callbacks; clean sessions on relevant gameplay/menu exits.
- [x] Add regressions for lobby Back decisions, old-generation callbacks and BiDi control stripping without removing ZWJ/ZWNJ.
- [x] Run local Android/Core tests and build: 58 actionable Gradle tasks; 299 Core JUnit tests / 30 XML reports / zero failures/errors/skips. Debug APK 37,077,213 bytes; SHA-256 `3D7E67DB03B6E20D379E333E621DE3204E25FE4C8F23D5B29DEF11D7E8171683`.
- [x] Inspect Arabic transport/setup and Host/Join screens on Pixel_7_Pro emulator in portrait (1440x3120) and forced landscape (3120x1440); reset emulator overrides afterward.
- [ ] Verify rendered English text/direction on emulator, including mixed identifiers and long error/status strings.
- [ ] Complete tablet/small-screen layout, physical touch-target and safe-inset review; audit accessibility labels/focus order/screen-reader behavior where supported.
- [ ] Inspect the actual lobby, reconnect, cancel-during-connect/discovery, retry and server-confirmed leave/rejoin paths end-to-end. Current emulator work verified setup navigation only, not a real network session.
- [ ] Audit gameplay/lobby placeholder states, maps, mobs, remote heroes and false-success presentation; test authoritative errors and loading/retry/empty states.
- [ ] Run emulator/in-app acceptance for the full host/join/lobby flow. Emulator evidence is not a physical two-device test; no live Worker smoke, LAN/Bluetooth pairing or physical match is claimed.
- [x] Prevent duplicate/conflicting CREATE_ROOM and JOIN_ROOM requests while an entry operation is pending; cover both host and guest paths in MultiplayerReconnectLifecycleTest.
- [x] Extend multiplayer setup geometry regressions to ten virtual widths (135-1280) and add an automated English/Arabic resource/source-reference contract test (181 keys per bundle).
- [x] Latest local test/build follow-up: 31 Core JUnit XML reports / 302 tests / 0 failures, errors or skips; 58 Gradle tasks; APK 37,086,479 bytes, SHA-256 334F01F021957A18B40DB56E8E17F77E50D51A5AEAEA9043898763345507518B (code/test commit 15a40b6265c703ab655026c8d290db0a4d2e2c2b).

### Phase 21 acceptance criteria

- [ ] UI text/states remain legible and directionally correct in Arabic/RTL and English on the supported rendered layouts.
- [ ] Leaving or cancelling does not leak sockets, listeners, timers, pending operations or room membership.
- [ ] No known false-success or stale-placeholder path remains in the multiplayer setup/lobby flow.
- [ ] Exact visual/runtime evidence is recorded separately from local JVM/build evidence; emulator success is not claimed as physical-device acceptance.

## Phase 21-C - Full Product Audit and Unified Multiplayer Delivery Track

**Status:** Source-review audit complete through Round 27. Implementation is now active at 21-C.1 on the existing feature branch. The current working tree contains uncommitted delegated COMBAT_REQUEST Actor-ingress and request-fencing work; 21-C.1 remains incomplete, Native MOVE remains fail-closed, and no transport/mode is declared playable from this checkpoint. No commit, push, deployment or emulator/device acceptance was performed. This is a side-track under Phase 21; it does not replace original Phase 21-A/21-B UI scope and does not renumber or close Phases 13-23.

**Product target:** a real native SPD match on at least two separate devices, with coherent shared gameplay through all three intended transports (Internet/WebSocket, LAN, Bluetooth) and all four modes (Co-op, PvP Arena, Deathmatch, Survival). A connected socket, room/lobby, fake local port, enum, helper unit test or APK is not a playable match. Every transport x mode cell needs individual proof. Mode capacities are Co-op 4, PvP 4, Deathmatch 6, Survival 4; current one-peer Bluetooth RFCOMM cannot satisfy the upper limits.

**Architecture to preserve:** Java/libGDX SPD remains the gameplay engine. Existing Internet flow executes native SPD actions on a selected client-side Level Publisher, then sends intent and resulting native snapshot to the Cloudflare Durable Object for validation, atomic persistence, sequencing and distribution. Worker is not a headless SPD simulation server. LAN is a separate in-process room/lifecycle implementation and must converge on the same native semantics, not become a second simplified game engine. Bluetooth currently provides raw RFCOMM transport testing, not room/gameplay. Trusted non-player simulation and competitive private-map work retain their documented after-Phase-22 ordering from Phase 18-B.

### 21-C.0 - Audit baseline and capability truth table (source-review closeout)

**Scope:** inspect client, Android bridge, transports, room authority, gameplay dispatch, Worker Durable Object, protocol, UI, modes, tests and CI. This stage records source facts, missing links, stale docs and unverified runtime claims; it does not repair code.

**Required audit work:**
- Map production route from transport choice through permissions/discovery, connect, auth, room create/join, roster, class choice, readiness, match start, native action, authority commit, ordered event/snapshot delivery, client application and cleanup.
- Audit each transport's peer limits, discovery, identity/security, room lifecycle, framing, retry/cancel, app background behavior and actual match-start capability.
- Audit every mode's roster limits, map policy, targeting, friendly fire, team, score/win, death/spectator/respawn/revive, disconnect and match-end behavior for each transport.
- Inventory native gameplay actions and automatic side effects; cross-reference protocol action contract, Worker handlers/validators, Java producers, event application and tests. Distinguish declarations from an executable production route.
- Audit all scenes/windows, navigation, room/invitation UX, errors/loading/retry/cancel/Back, chat, localization, accessibility, responsive layouts and false-success UI.
- Audit identity, idempotency, replay, sequence, publisher epoch, rollback, snapshot, reconnect, restart, rate/size bounds, abuse, persistence and deployment.
- Classify proof as unit, JVM, socket integration, Worker, Durable Object SQLite, APK build, rendered emulator, deployed service or physical multi-device. Never infer higher proof from lower proof.
- Give each finding severity, exact path/class/method/route, impact, dependencies, owning implementation stage and explicit acceptance test.

**Exit:** every domain has a source-indexed report; transport x mode x feature matrix has no blank/implicit cells; findings are assigned to a dependency-ordered stage; original phase statuses and device-test deferral remain unchanged. Root: `docs/multiplayer/PHASE_21_AUDIT.md`; leaves: `docs/multiplayer/phase21-audit/`.

### 21-C.1 - Native gameplay command ingress, actor scheduling and transactional MOVE foundation

**Priority:** P0. **Dependencies:** 21-C.0; existing 11-E/11-F are input evidence, not completion.

**Current implementation checkpoint (2026-12-06; uncommitted):** the working tree has delegated Internet COMBAT_REQUEST through Actor.submitNativeActorCommand() into the RemoteHero Actor scheduler with envelope sequence/branch/session/level/depth/actor-identity fencing. The bounded Native MOVE slice now has a rollback-only NativeMoveStepMutation for adjacent neutral floor cells, deterministic RemoteHero incidental RNG isolation, an after-state witness, and four rollback/cost regression tests. G2 passes Core 471/471, Headless 2/2 and Android Debug APK build (51 tasks; 7 executed). APK 37,200,228 bytes (SHA-256 AF3EF1E0995250A9168999FC5FEAF94F3E65E729688D455E8C08A5F18355F437). G5 remains open: the prepared mutation is not wired to a production mailbox/Actor-thread render-return continuation or room authority commit, correlated receipt, full post-world snapshot, event sequence and peer delivery. It has no commit method and starts no sprite tween. Keep Native MOVE and its UI disabled.


**Required implementation work:**
- Define one authenticated typed gameplay-command ingress bound to exact `RemoteHero`, player/session generation, floor/branch and expected world sequence. Route it through the native Actor scheduler; never mutate Actors directly from network/UI callbacks.
- A production delegated COMBAT_REQUEST caller now reaches NativeActorCommandMailbox.submit() through Actor.submitNativeActorCommand() and MessageRouter; it runs native combat on the exact RemoteHero Actor turn. Extend and verify typed ingress for all other admitted actions; define queue/back-pressure, per-player deduplication, cancellation, stale session/scene behavior and callback ownership. This narrow combat route is present only in the uncommitted working tree and is not a generic action adapter.
- Reconcile `RemoteHero.act()` / `Actor.process()` time accounting: each accepted action spends native time exactly once, respects speed/slow/chill/buffs and permits native Mob turns without an extra TICK.
- Complete the restricted MOVE baseline as a real transaction: typed SPD before-image before mutation, freshness verification on the owner thread, native move, exact result validation, commit one correlated receipt/event, or reverse restoration of every recorded mutation on failure.
- Cover scheduler/cooldown, Hero position, sprite transform/tween/animation, FOV/visibility, doors, terrain, occupancy, traps, plants, heaps, blobs, buffs/timers, search/mapping/discovery, RNG and custom `Level.occupyCell(Char)` side effects. Reject unsupported hazards closed.
- Correct remote presentation: use the RemoteHero FOV, not local `Dungeon.hero` FOV; ensure remote tween completion does not trigger local `GameScene.checkKeyHold`; prove render callback and Actor-thread continuation cannot race.
- The base Hero.canAttack() reach check still reads Dungeon.hero.belongings.attackingWeapon(); the current uncommitted tree adds a RemoteHero override that evaluates reach using that RemoteHero's own belongings. NativeCombatRuntimeIntegrationTest.remoteHeroAttackReachUsesItsOwnWeaponRatherThanTheLocalHeroWeapon is included in the successful focused JVM run. Keep Hero.java protected; verify special reach/ability weapons and downstream action consumers before enabling generic RemoteHero commands.
- Audit native presentation paths such as Char.attack() that compute `visibleFight` from Dungeon.level.heroFOV instead of the attacking/defending RemoteHero fieldOfView. Verify status/sound/visibility feedback uses the correct participant context and does not reveal hidden fights in competitive modes.
- Wire `NativeMoveTransaction` and `NativeMoveMutationJournal` into the actual production adapter. Default-null `commitMove` remains rejecting until a complete executor exists; receipt validation is not execution.
- Successful commit yields exactly one `PLAYER_MOVED` event at the next sequence and the complete resulting snapshot/receipt, delivered to all current peers exactly once. Post-commit send failure is recovered by ACK/reconnect/resync, not by pretending the committed move failed.
- Preserve protected engine files and do not expand the first movement slice to random hazards, traps, secret terrain, bosses or non-floor cells without dedicated transaction coverage.

**Required proof:** actor-thread ordering, two-RemoteHero serialization, no double-spend, stale session/sequence rejection, exact replay behavior, FOV/sprite correctness, fault injection at every mutation boundary, full state equality after rollback, one sequence increment and recipient fan-out. `NativeMoveStepStateWitness` is only a freshness witness, never a rollback image.

**Exit:** a production command reaches the mailbox, runs on the correct native actor turn, mutates SPD, commits next-sequence output and converges across peers; every forced rollback restores state. No MOVE UI is enabled before this gate passes.

#### 2026-12-07 execution update — async authority handoff

- Added CompletionStage-based Actor-to-Render-to-authority-to-Render-to-Actor continuation. The RemoteHero mailbox reservation remains held until the authority stage resolves and the Actor continuation finishes.
- Added explicit Prepared.COMMITTED after owner-Actor witness revalidation. A committed journal cannot be rolled back.
- Added submitAuthoritative orchestration with authenticated player identity, request-context guard, immutable prepared result, explicit ACCEPTED/REJECTED authority outcome, and correlated NativeMoveTransaction.Commit validation.
- Explicit authority rejection rolls back without terminally closing the mailbox. Timeout, transport failure, stale context after submission or malformed ACCEPTED commit rolls back and terminally stops the mailbox to force a resync.
- Verification: focused 171 tests passed; full Core 488/488 + Headless 2/2 passed; Android Debug APK built successfully (37,210,029 bytes; SHA-256 3E69772AFF1C7B186B120724B47F61D7F144D10A71FF0C09FF32BA89A72ADD46). Unlazy G1-G4 PASS; G5/G6 OPEN.
- Still not implemented: LocalRoomAuthority async ingress, MessageRouter wiring, authenticated Session/Member-to-RemoteHero binding, room-wide mutation lease, actual SPDNativeRoomAuthorityPort commitMove implementation, server receipt/EventBatch/post-action Snapshot production, exactly-once all-peer delivery, accepted Sprite tween and two-device proof. MOVE remains disabled.
- Next: add non-blocking LocalRoomAuthority.handleAsync and listener routing; never block Render waiting for Actor. Implement the room-wide mutation lease and only then connect the authority adapter and receipt/snapshot fan-out.

#### 2026-12-07 execution update — room-wide Native mutation lease (21-C.1-B; foundation only)

Implemented in LocalRoomAuthority:
- Added NativeMutationLease and a typed acquisition result. Only one reservation can exist for the entire room, regardless of which member requests it.
- Acquisition binds the exact authenticated Session object to its current connected Member, requires a live player, an active supported COOP_DUNGEON match, the mode minimum number of connected members, a complete non-transitioning world, branch 0, and exact seed/sequence/depth/branch/publisher ID/publisher term.
- The lease exposes two separate checks: isOpenForActorContinuation() is a lock-free revocation token safe for the Actor continuation; isCurrentOnGameThread() revalidates the authenticated session, exact member object, roster, mode and captured world identity on the game/render thread.
- Room lifecycle commands are rejected while the room lease is held. Any authenticated member disconnect or room close revokes commit permission but deliberately retains the reservation until the exact lease is released on the game/render thread. Wrong-thread release and release of an old/different lease fail closed.
- No new message type, ACTION/MOVE allowlist, or gameplay producer was enabled.

Regression coverage added to LocalRoomAuthorityTest:
- A second member cannot acquire while another member owns the room lease; lifecycle LEAVE is rejected without running Native leave cleanup.
- A lease cannot be acquired before match start, from the wrong thread, or with a stale sequence/wrong publisher; a world sequence change invalidates the on-thread recheck.
- A member disconnect revokes the lease, prevents reuse until Actor unwind/release, and a room below the connected-player minimum cannot reacquire.

Verification on this worktree:
- Unlazy G1 focused suites: 193 tests, 0 failures, 0 errors, 0 skipped (LocalRoomAuthorityTest 22, NativeActorCommandMailboxTest 25, NativeCombatRuntimeIntegrationTest 128, NativeMoveTransactionTest 18).
- Unlazy G2: Core 491/491; Headless 2/2; Android Debug BUILD SUCCESSFUL; 51 Gradle tasks (7 executed, 44 up-to-date). APK 37,213,223 bytes, SHA-256 E1830EC768F12875E8EBD592A1C1634EA17C5255C3EE61AFA468DF491A2CB736.
- Unlazy G3 git diff --check and G4 protected-path/branch guard passed. Branch and shared HEAD remain unchanged; no staging, commit, push, CI or deploy.

Still open under 21-C.1/G5:
- The lease is not yet consumed by NativeMoveStepMailboxTransaction.submitAuthoritative() or a production command route. MessageRouter and LANLocalRoomAuthorityPeerListener have not been wired to it.
- LocalRoomAuthority.handleAsync and deferred asynchronous disconnect completion are not implemented. In particular, disconnect currently revokes the token but still follows its existing synchronous room-state path; the next async integration must ensure world-dependent disconnect effects wait for Actor rollback/unwind before they inspect or mutate shared Native state.
- SPDNativeRoomAuthorityPort.commitMove() still has no production commit implementation. Receipt, PLAYER_MOVED, post-action Snapshot, sequence commit, exactly-once all-peer fan-out, accepted Sprite tween and two-device proof remain absent.
- G5 and G6 remain OPEN. ACTION/MOVE remains disabled.
#### 2026-12-07 execution update — deferred asynchronous disconnect completion (21-C.1-C; partial)

Implemented:
- Added LocalRoomAuthority.disconnectAsync(Session), returning CompletionStage<Result>. It validates the exact live Session and game-thread ownership. With no Native lease it performs the existing disconnect and completes immediately on the game thread.
- When a room-wide NativeMutationLease is active, disconnectAsync immediately revokes the lease's commit token, deduplicates repeated notifications by the exact connection/session and queues the disconnect without changing Session membership, connected state, publisher state or world state.
- NativeMutationLease.release() now clears only the exact reservation on the game/render thread, drains queued disconnects after Actor rollback/unwind, applies the existing disconnect lifecycle in order, and completes waiting stages outside the authority monitor. A failed/incorrect-thread release cannot run queued effects.
- The legacy synchronous disconnect(Session) is now fail-closed during an active lease with ROOM_NATIVE_MUTATION_IN_PROGRESS; it no longer revokes and continues mutating room state under an in-flight Actor transaction.
- LANLocalRoomAuthorityPeerListener.handlePeerDisconnected and rejectPeer now use disconnectAsync and route deliveries plus onPeerDisconnected completion through GameThreadDispatcher. LocalRoomAuthorityCommandPort exposes disconnectAsync and its compatibility disconnect() chains delivery handling to completion.
- No raw ACTION/MOVE ingress or gameplay command was enabled.

Regression and verification:
- Updated LocalRoomAuthorityTest to prove synchronous disconnect is rejected while leased; async disconnect is queued and deduplicated; the token is revoked immediately; wrong-thread release cannot complete the disconnect; only the owner lease release on the game thread applies the room-state change and completes the future; connected-player minimum is then enforced.
- Focused Unlazy G1 after handleAsync integration: 203 tests, 0 failures, 0 errors, 0 skipped (LocalRoomAuthorityTest 24, LANLocalRoomAuthorityPeerListenerTest 8, NativeActorCommandMailboxTest 25, NativeCombatRuntimeIntegrationTest 128, NativeMoveTransactionTest 18).
- Full Unlazy G2 after handleAsync integration: Core 493/493; Headless 2/2; Android Debug BUILD SUCCESSFUL; 51 Gradle tasks (9 executed, 42 up-to-date). APK 37,215,425 bytes; SHA-256 3E619C1E9E45CC70F1A1DB85C07500E7403916058BC0A3AC760CDC6CB0C977A0.
- Unlazy G3 git diff --check PASS; G4 branch/protected-path guard PASS. The staging index is clean; no protected paths changed.

Current remaining boundaries (corrected after 2026-12-09 source review):

- LocalRoomAuthority.handleAsync(Session, NetworkMessage, Executor) remains a non-blocking dispatcher for room lifecycle/control messages only; the generic handle() path still rejects NATIVE_MOVE_REQUEST. This is separate from the authenticated LANLocalRoomAuthorityPeerListener special route, which consumes NATIVE_MOVE_REQUEST after frame authentication and exact PeerState/Session binding.
- The narrow LAN guest MOVE path is now wired: the listener checks exact-request replay, LocalRoomAuthority.admitRemoteNativeMoveRequest validates the authenticated guest and acquires the room-wide NativeMutationLease, MultiplayerManager binds the lease to the exact RemoteHero and submits NativeMoveStepMailboxTransaction.submitAuthoritative, and the render finalizer uses SPDNativeRoomAuthorityPort.commitMove plus LocalRoomAuthority.finalizeNativeMoveCommit before the listener publishes results after lease release. The authority result contains the guest-correlated ACTION_ACCEPTED plus room EVENT_BATCH and post-action SNAPSHOT deliveries.
- This is not generic MOVE support: admission is guest-only and COOP_DUNGEON-only; Native preflight remains limited to adjacent visible neutral-floor steps. Host-local LAN movement remains rejected, NATIVE_MOVE_REQUEST is LAN-only/non-inbound to the Internet Worker, and other unsupported actions/effects remain fail-closed.
- No independent live two-peer convergence proof or physical-device gameplay acceptance has been run. G5/G6 remain OPEN. The separate Integrity Hold operator route/replay guard/audit plane remains partial/design-only; held rooms remain quarantined and no repair/clear-hold route exists.
- Do not claim multiplayer gameplay readiness. No Commit, Push, exact-head CI or Deploy was performed in this continuation.

### 21-C.2 - Internet/WebSocket end-to-end gameplay completion

**Priority:** P0. **Dependencies:** 21-C.1 and original Phases 13, 14, 17-20.

**Required implementation work:**
- Trace and harden Internet host/guest through WSS/TLS, session identity, token rotation, room create/join, roster, readiness, initial native snapshot and authorized start.
- Bind every action to authenticated sender, requestId/fingerprint, player/Hero identity, publisher term, floor/branch and expected sequence. Never trust senderId, actor IDs, client cost/mode or snapshot fields without server validation.
- Close action -> native SPD result -> Worker validation -> SQLite commit -> ACK/EVENT_BATCH/SNAPSHOT -> peer reconciliation for every accepted action. Accepted intent is not an executed effect.
- Verify ordinary publisher action and delegated Mob/defender combat paths: hit/miss, ranged projectiles/ammo, procs, defensive buffs, Mob retaliation/AI, death/rewards/loot, periodic damage, items/economy and floor transitions.
- Finish and verify the existing restricted `USE_ABILITY` route for Warrior `Endure` and Huntress `NaturesPower`, including its Worker intent/mutation validator, authoritative snapshot/RESYNC, idempotency and all-recipient convergence; correct the stale `action-data-contracts.json` producer metadata. `WAIT` remains declared/handled by Worker but has no native Android publisher or HeroAction mapping: add it only with a real native wait producer, exact Actor time cost, full pre/post contract, Worker validator, sequenced event/applier and regression proof. Keep all other unsupported abilities/actions fail-closed.
- Test duplicate replay, conflicting requestId reuse, delayed ACK, duplicate/out-of-order events, missing sequence, oversize snapshot, stale publisher/session and dropped connection during mutation.
- Verify capacity, concurrent rooms, room-code uniqueness, owner/guest exit, authority handoff, room expiry and Durable Object restart/eviction.
- Preserve atomic server validation/commit. Do not portray the client-side Level Publisher as a dedicated trusted game server; private competitive map/seed work stays after Phase 22 per Phase 18-B.

**Required proof:** independent two-client Worker/DO scenarios; each action family; exactly one sequence increment per committed action; identical stable world/Hero/inventory/Mob state on peers; tampering/replay negatives; SQLite rollback/restart; exact-head backend + Android CI and deployed fresh-room smoke in Phase 22.

**Exit:** a fresh Internet room can be created, joined, started and played on two or more client instances, with enabled actions converging; reconnect restores the same player/run without duplicating or undoing committed state. Phase 22 verifies deployment; Phase 23 remains physical-device gameplay.

### 21-C.3 - LAN room authority, authenticated peer sessions and complete native gameplay

**Priority:** P0. **Dependencies:** 21-C.1, 21-C.2 common contracts; original Phases 13, 15, 17 and 20.

**Required implementation work:**
- Preserve and harden the existing production LAN Host wiring: `MultiplayerSetupScene` calls `MultiplayerManager.configureLocalLanHost`; the manager creates `SPDNativeRoomAuthorityPort` and `LocalRoomAuthority`, installs `LANLocalRoomAuthorityPeerListener` before accept, and `activateLocalLanHost` prepares the seed, installs `LocalRoomAuthorityCommandPort` and sends CREATE_ROOM after transport connection. Audit its session-generation, seed and teardown edges; do not duplicate the already-connected room lifecycle.
- Complete and prove the already-present production UDP discovery/announcements, invitation, IPv4/manual connect, TCP accept, ticket exchange, challenge-response, authenticated frame and recipient-specific delivery path. Bound peer count and parsing; verify timeout/cancel, reconnect, host change, partial failure and app lifecycle. Separate verified production integration from test-only helper coverage.
- Complete create/join, class selection, remote Hero bootstrap, roster, native ready proof, start/cancel, owner exit, guest leave, abrupt disconnect and publisher handoff.
- Wire the existing LAN guest-resume primitives into a complete Manager/transport/UI recovery flow without rebuilding the cryptography: preserve the rotated credential for the exact room/player after unexpected TCP loss, reconnect to the current host endpoint, authenticate a fresh challenge with the prior stable player ID, re-JOIN, commit the next rotated credential only after authoritative roster confirmation, and restore the latest native snapshot/sequence without duplicate membership or stale-socket authority. `configureLocalLanGuestResumeCredential(...)` currently has no production callsite; normal invitation setup clears the retained resume credential, and Manager retry routes through `InternetTransport` only. Keep the old credential until the new membership proof commits.
- Add the same typed ACTION ingress, Actor scheduling, mutation transaction, receipt, sequence/event, complete snapshot and all-recipient fan-out semantics as Internet. The local authority must never invent game results or world sequence.
- Remove blanket LAN action rejection only after each supported action has a real native commit path. Never enable Start because a room or socket connected.
- Deliver every notification to an explicit recipient; prevent sender echo/duplicate events; handle partial sends and failed peers without corrupting committed game state.
- Reconcile mode-specific player capacities; fixed four-player setup must not contradict the six-player Deathmatch contract.
- Verify discovery/manual IP fallback, subnet/AP client isolation, DHCP/interface address change, Android permission errors, Wi-Fi interruption/rejoin and host foreground/background. `AndroidPlatformSupport` currently monitors a validated default INTERNET network, not local Wi-Fi reachability or subnet changes; add a LAN-specific network/interface/transport health signal and deterministic host-address refresh.

**Required proof:** TCP/UDP + room authentication tests; production local authority integration; 2-6 separate peer sessions as mode policy requires; host/guest gameplay actions; event sequence/fan-out; host loss and new authority recovery; permission/network-loss tests. Actual Wi-Fi acceptance stays Phase 23.

**Exit:** LAN peers play a complete native match; no LAN gameplay-pending state, disabled Start or blanket action rejection remains. Localhost/socket unit tests alone do not close this stage.

### 21-C.4 - Bluetooth RFCOMM room and native gameplay implementation

**Priority:** P0. **Dependencies:** 21-C.1 and shared contracts from 21-C.2/21-C.3; original Phase 16 transport base.

**Required implementation work:**
- Replace raw probe/test setup with real Host/Join room operations, or move transport diagnostics into developer-only tooling.
- Add authenticated RFCOMM session establishment bound to player/room identity; challenge-response, frame integrity, sequence checks, replay protection and bounded payload parsing. OS pairing is not application authentication.
- Replace current one-accepted-peer provider behavior with a bounded multi-peer host supporting each mode's full capacity, or explicitly redesign product capacities before exposing any combination. The target remains all defined modes, not a two-phone echo test.
- Treat the currently reached Bluetooth path as a diagnostic transport probe only. MultiplayerSetupScene.onStart routes Host/Join to startLocalTransportProbe(), while startMultiplayerSession() rejects Bluetooth at its initial supportsAuthoritativeRoom() guard (MultiplayerConnectionFlow admits only INTERNET/LAN); the later Bluetooth startSession branch is unreachable through the current UI. Preserve this fail-closed boundary until a real Bluetooth room port is wired.
- Implement room lifecycle, owner/member roster, readiness proof, Hero bootstrap, publisher authority, match start, native action ingress, scheduler, transactions, event/snapshot fan-out, leave and host-loss behavior through the shared contract.
- Build the Bluetooth room path as a complete authenticated transport adapter, not a wrapper around the current BluetoothTransport: the Manager has a room lifecycle only for supported INTERNET/LAN paths, LAN installs LocalRoomAuthority/peer listener, and Bluetooth has no room command port, invitation/resume credential or recipient-scoped room adapter. Do not use the raw Bluetooth SESSION/test callback as room membership.
- Handle Android 12+ BLUETOOTH_SCAN/CONNECT grants and older API permission paths, disabled/unsupported adapter, discoverability, pairing/consent cancellation, unpairing, socket timeout/read/write errors, process death and retry.
- Audit Android-specific provider registration and no-provider behavior on non-Android targets. Never assume an Android source implementation exists on Desktop/iOS.
- Add clear device selection, pairing, invitation and session/lobby status. A transport connection must never display as room-ready or playing.

**Required proof:** concurrent RFCOMM sockets at all advertised capacities; auth/tamper/replay tests; split/coalesced/oversize frames; create/join/ready/start/action/snapshot/reconnect/leave integration; permission matrix; multi-device acceptance in Phase 23.

**Exit:** Bluetooth fully supports each advertised mode/capacity with the same match invariants as Internet/LAN. One successful RFCOMM connection proves transport only.

### 21-C.5 - Cross-transport game-mode implementation and parity

**Priority:** P0. **Dependencies:** 21-C.1-21-C.4 and original Phases 17-19.

**Required implementation work:**
- Keep one versioned mode contract and prove parity across Java `RoomAuthorityRules`, concrete `GameMode` implementations, protocol fixtures and Worker `mode-rules.ts`. Policy parity does not grant native runtime support.
- Enforce player-target and friendly-fire policy at the local/native action boundary, not only in Worker admission: Java RoomAuthorityRules and GameMode currently expose metadata but no production canPlayerTargetPlayer caller was found; NativeCombatAuthorityPolicy decides publication only. Worker accepts `targetType=PLAYER` only in FFA modes and checks distinct live room members plus matching trusted attacker/defender Hero pre-state before delegating simulation. Keep local Co-op/Survival targeting fail-closed before any optimistic damage/animation, and test exact rollback/resync on prohibited intents.
- Co-op (2-4): shared dungeon/map, no PvP/friendly fire, real native Mob/AI turns and progression, revive/Ankh and game-over rules, leave and publisher recovery.
- PvP Arena (2-4): per-player/private map contract, free-for-all target admission and friendly fire, no revive, eliminated spectator lifecycle, visibility, score, winner and match-end behavior.
- Deathmatch (2-6): free-for-all, automatic respawn, one-use depth/sequence-bound respawn ticket, native Hero/Actor restoration, scoring and score-limit/winner behavior.
- Survival (2-4): shared dungeon, no PvP/revive, spectator/elimination rules, versioned run/depth limit/result, native publisher recovery and durable continuation.
- Reconcile native death presentation with authoritative life-state by mode: Worker admits unblessed-Ankh REVIVE only for Co-op DEAD with a durable unblessed Ankh, and Deathmatch REVIVE only with a matching one-use respawn ticket; PvP/Survival must remain SPECTATOR. Current Hero.die() / GameScene re-show still offer WndResurrect whenever an unblessed Ankh exists, without checking mode, and then send REVIVE for Worker rejection/RESYNC. Gate the local death/Ankh UI from the authoritative game mode/life state without weakening Worker policy.
- Implement actual game-scene/runtime behavior for spectator, target selection, map/LOS visibility, score display, kill feedback, respawn location/protection, end screen and return to lobby.
- Implement real local spectator state after PVP_ARENA/Survival elimination: no game input/REVIVE, clear eliminated status, a spectator camera/follow target (or an explicit product-approved static view), live player/score state, continued synchronization and an allowed return/rejoin path. A room roster label alone is not a spectator experience.
- Align lobby mode picker, player limits, invitation and start gate with the exact transport x mode support matrix. Hide any mode whose native adapter rejects it.
- Test leave, disconnect, reconnect, publisher loss and room owner loss independently for all four modes; do not reuse Co-op/Survival behavior for competitive modes without dedicated rules.
- Verify exact life transitions: Co-op with/without unblessed Ankh, PvP no revive, Deathmatch private-ticket respawn only, Survival permanent spectator, blessed-Ankh native handling, disconnect while DEAD/RESPAWNING/SPECTATOR, and match termination after all eligible participants are terminal.
- Define active PvP/Deathmatch voluntary LEAVE and unexpected disconnect consistently. Worker currently rejects in-match LEAVE for both competitive modes; socket close leaves room membership/life state ALIVE; PvP winner resolution counts ALIVE irrespective of connected; Deathmatch relies on kill limit 10. Add bounded reconnect grace then a durable, sequenced mode-specific forfeit/terminal transition; temporary offline must not be an instant loss.

**Required proof:** 3-transport x 4-mode matrix with a complete independent-client match in every supported cell; min/max roster boundary tests; mode-specific targeting, death, spectator, revive/respawn, visibility and match-end assertions; shared fixture parity. Unsupported modes must never enter PLAYING.

**Exit:** all twelve transport x mode cells are playable at advertised capacity and independently pass their acceptance. A scope exclusion must be a deliberate product decision and hidden from UI; it is not completion of the all-modes objective.

### 21-C.6 - Complete native gameplay feature and state-convergence matrix

**Priority:** P0. **Dependencies:** 21-C.1-21-C.5 and original Phases 5-12.

**Required implementation work:**
- Generate a source -> wire -> Worker -> event -> client matrix for every `HeroAction`, item/weapon/armor ability, shop operation, environmental mutation, turn effect and progression path.
- Cover movement/waiting/pathing, doors, traps, secrets, wells, plants, terrain, mining, alchemy, interaction/quests/keys, pickup/drop/throw/equip/unequip/quickslots, scrolls/potions/food/wands/artifacts/armor abilities, shop/buyback/sell, chest loot, rewards, ranged projectiles and floor transitions.
- Cover Mob AI/targeting/movement, Mob-vs-Hero and Mob-vs-Mob combat, periodic damage/effects, shield/immunity/poison/burning/bleeding, death/removal/loot/RNG, Actor cooldown and native scheduling.
- Cover full Hero inventory/bundles/equipment, challenge modifiers, class/subclass/talents/abilities, buffs/debuffs, currency/rewards and serialization/restoration.
- Cover full Level state: tiles/maps/transitions/mobs/heaps and stable IDs/traps/plants/blobs/doors/visibility/FOV/room state/seed/depth/branch/native metadata. Explicitly implement supported branches/sublevels or document and enforce restrictions.
- Reconcile SPDLevelSnapshot, WorldSnapshot, NativeHeroBootstrapValidator, Worker hasCompleteNativeLevelSnapshot and isValidNativeWorldTurnSnapshot field-by-field: complete unique tile coverage, full dynamic object sets/native bundles, stable Mob/entity IDs and AI state, full Hero inventory/buffs/class state, native metadata/seed, FOV/privacy, and versioned branch/depth. Current accepted schema is branch 0 and depth 1-100; preserve fail-closed rejection for unsupported branches until a complete serializer/validator/restore path is designed.
- For every action document owner, preconditions, simulator, before-image, allowed deltas, event/payload, sequence/idempotency, snapshot scope, recipients and rollback contract.
- Reconcile the 23-entry protocol/action-data-contracts.json with actual producer families: the ten NetworkActionBridge mappings, specialized item/equipment/shop publishers, native combat/Mob/REVIVE publishers, restricted USE_ABILITY, and absent WAIT. Track every producer branch separately; metadata field references are not runtime serialization proof.
- Map every Worker result event to MessageRouter: identify events applied as native scalar deltas, opaque EVENT_SKIPPED sequence receipts, and events intentionally/implicitly falling back to full RESYNC + recipient-scoped SNAPSHOT (including current WORLD_ACTION_RESOLVED and ITEM_PICKUP_INTENT_ACCEPTED). Measure snapshot fan-out/bytes/latency under repeated actions before optimizing; never replace a safe full-snapshot fallback with an unverified partial apply.
- Reconcile action-contract metadata with runtime reality: `WAIT` remains declared but has no native Android multiplayer publisher or `NetworkActionBridge` mapping. `USE_ABILITY` already has a restricted producer in `ArmorAbility.use()` via `Hero.queueNativeWorldMutation()` for Warrior `Endure` and Huntress `NaturesPower`, with dedicated Worker intent/mutation validators. Correct the stale contract/test matrix to describe this narrow support, and add other abilities only with dedicated native producer + validation + deterministic event/snapshot + regression tests. Complete remaining fail-closed item/economy branches without weakening rejection.

**Required proof:** complete action-source coverage report; action-family integration tests; serialization round-trip; deterministic seed/replay; cross-peer equality; rollback/rejection tests; no orphaned server event or client-only mutation.

**Exit:** no advertised gameplay feature is enum-only, Worker-only, producer-present-but-unwired, helper-only, local-only or not replicated. Remaining unsupported SPD systems are explicit and enforced.

### 21-C.7 - Authority integrity, synchronization, security and recovery completion

**Priority:** P0. **Dependencies:** 21-C.1-21-C.6, original Phases 10-13 and Phase 18-B ordering.

**Required implementation work:**
- Define/enforce room identity, authenticated member identity, one live session token, request fingerprint, publisher term/epoch, seed/depth/branch and monotonic world sequence across all transports.
- Audit publisher/owner election, stale frame/socket rejection, one-use invitation tickets, credential rotation/revocation, per-frame authentication, replay, duplicate processing and conflicting player sessions.
- Specify action commit boundaries: intent admitted, native mutation complete, authority validated, persistence committed, sequence advanced, ACK sent and event delivered. Separate pre-commit rollback from post-commit delivery retry.
- Complete snapshot version/completeness, recipient privacy, size bounds, replay retention, missing-event resync, gap repair, stale snapshot rejection and Durable Object restart/eviction recovery.
- Test world snapshot restore as one transaction: MessageRouter parses complete schema v1 data, WorldSnapshot.validateForRestore rejects malformed/incomplete state before mutation, native Hero/Mob/heap/trap/plant/blob/transition bundles restore, RemoteHero bootstrap proof is rechecked, rollbackToLastApplied recovers failed restores, and only then does Manager advance nativeWorldTurnCounter / applied EVENT sequence. Keep nativeWorldTurnCounter distinct from the server event sequence.
- Audit unauthenticated commands, oversize JSON/arrays/bundles, expensive validation, CPU/memory amplification, reconnect/PING/CHAT floods, unbounded state and storage exhaustion. Add app-level quotas/rate controls where platform limits are not sufficient; record platform bounds separately.
- Define room/member/idle/ended expiry, cleanup alarms, stale event/claim pruning, schema migration and backwards compatibility. Verify fail-closed behavior when `transactionSync` or required runtime capability is unavailable.
- Preserve private-state boundaries. Trusted non-player SPD simulation and recipient-private competitive map disclosure remain after Phase 22 as already ordered in Phase 18-B; do not claim publisher confidentiality is solved.
- Add correlated operational logs/metrics for room, player, request, sequence, authority and error while redacting session/bearer secrets.
- Verify local LAN resume token ownership and expiry across Manager re-entry, reconnect races, process recreation, host death and explicit leave; the credential rotation primitive is tested but the app-level reconnect caller is not present. Define whether host restart closes the old room or supports a secure new authority epoch; never let a guest resume token mint a new room or reuse a stale host identity.
- Add a competitive disconnect grace/forfeit state machine: stable member ID and native state stay frozen for a bounded resume window; only the current session credential may reclaim the slot; deadline expiry atomically persists PVP spectator/forfeit or Deathmatch forfeiture, revokes stale session/target/publisher authority, advances one event sequence and resolves score/result. Explicit WndGame Menu/Rankings exits must use the same policy because `endSession()` sends LEAVE and then closes locally even when Worker rejects active competitive LEAVE.

**Required proof:** adversarial and stale-token tests; session/epoch/replay/flood/size tests; crash/eviction/restart and SQL rollback; randomized disconnect/reconnect; private recipient snapshot; bounded storage/room expiry; deployed Worker smoke/observability in Phase 22.

**Exit:** authority and commit model is consistent on all transports; no duplicate mutation or unrecovered sequence gap; stale credentials cannot mutate; queues/frames/replay/persistence are bounded; trust limits are explicit.

### 21-C.8 - Complete player-facing multiplayer UX and platform behavior

**Priority:** P1 release blocker. **Dependencies:** 21-C.2-21-C.7 and original Phases 20-21.

**Required implementation work:**
- Map every scene/window/navigation edge: menu, transport, host/join, discovery/pairing, invitation, mode/capacity, class select, roster/lobby, ready/start, in-game, pause, chat, spectator/respawn/death/end, leave, disconnect/reconnect. Ensure LAN HeroSelect and the pregame-to-GameScene transition are explicitly included, including the current unavailable-start terminal branch.
- Keep current Bluetooth labels/status explicitly diagnostic (`bluetooth_test_host`, `bluetooth_test_connect`, `transport_test_disconnect`): `startLocalTransportProbe()` reports only a real RFCOMM socket, not authenticated ROOM_CONFIRMED membership. `startMultiplayerSession()` fails closed for Bluetooth before its later BT branch. Do not advance to room/hero-select/gameplay UI until the complete room lifecycle and native gameplay bridge are implemented. LAN lobby must not look playable while Start is disabled and world actions reject; transport/mode choices must match verified matrix.
- Complete LAN/Bluetooth Host/Join, discovery/manual address, invite expiry/error, permissions/adapter state, cancel/retry, host changes and truthful pending/error states.
- Do not expose CHAT until the protocol and client UX are complete: Worker currently relays generic CHAT payload JSON, while Android `MessageRouter` intentionally ignores it and no chat composer/message surface exists. Define schema, limits, moderation/rate, recipient/privacy and lifecycle semantics, then add the full UI; otherwise reject/disable CHAT consistently.
- Complete English/Arabic parity, RTL shaping, mixed-direction identifiers, errors/status, pluralization, long strings and fallback. Extend the targeted `MultiplayerResourceBundleContractTest` to include `HeroSelectScene` plus `scenes.properties`/`scenes_ar.properties`; the four LAN HeroSelect strings exist in both locales today, but this targeted Multiplayer test currently does not guard them. Review screen-reader labels, focus, touch targets, contrast, safe insets, keyboard/controller, small/tablet/portrait/landscape.
- Make the LAN pre-match state machine honest and complete: after `ROOM_CONFIRMED`, current setup navigates to `HeroSelectScene`; hero class selection can synchronize, but Start then displays `lan_gameplay_unavailable` and returns. `WndMultiplayerLobby.tick()` is advanced from `GameScene.update()`, which the blocked LAN route never reaches. Once native gameplay is ready, connect class selection -> native seed/InterlevelScene -> initial world/snapshot readiness -> GameScene lobby -> authorized match start as one host/guest-consistent state machine; never remove the present fail-closed message as a UI-only change.
- Make death/spectator/Ankh UI follow the authoritative mode and state. Hero.die() and GameScene currently show WndResurrect for any unblessed Ankh in a multiplayer run; PvP/Survival server policy rejects that REVIVE and the client falls back to RESYNC. Do not offer an impossible revive. Build spectator/watch presentation for PvP/Survival and competitive winner/loser results for PvP/Deathmatch; only WndSurvivalResult currently presents a terminal result, although the Manager/Worker validate PVP/DEATHMATCH results.
- Test duplicate taps, stale callbacks, pending operations, Back/leave/cancel order, socket/listener/timer cleanup, scene replacement, app pause/resume and process recreation.
- Add UI regressions for death by other player/Mob, unblessed and blessed Ankh, server-rejected REVIVE, spectator while peers keep playing, Deathmatch respawn grant, last-player-standing/draw/kill-limit result and reconnect to an already-eliminated member. Result presentation must be idempotent and mode-specific.
- Add a mode-aware in-game exit/disconnect state: WndGame Menu/Rankings currently call `endSession()`; during PvP/Deathmatch show the same explicit forfeit confirmation and reconnect-grace/forfeited outcome as the server policy, rather than silently closing after a rejected LEAVE. Show a reconnect countdown without implying an immediate loss.
- Render every relevant screen/state on Android; keep screenshot/video and exact build SHA. Emulator render does not count as physical multi-device gameplay.

**Required proof:** scene/state transition tests, locale/source-key checks, English/Arabic rendered snapshots, layout-class coverage, accessibility review, each visible control bound to a real success or explicit blocked path.

**Exit:** every visible control leads to a real operation; every unsupported cell is clearly unavailable; players can distinguish connecting/authenticated/in-room/ready/playing/recovering/spectating/disconnected.

### 21-C.9 - Integration proof package and handoff to Phases 22-23

**Priority:** P0 release gate. **Dependencies:** 21-C.0-21-C.8 and original implementation Phases 5-21.

**Required implementation and verification work:**
- Build a reusable harness using independent clients and actual Worker/transport adapters; do not replace the SPD engine with a simplified simulation for acceptance.
- For Bluetooth, test Android RFCOMM against real device sockets (not only the fake NativeBluetoothProvider): pairing, secure service UUID, single/second peer behavior, adapter off, scan/connect permissions, discoverability/scan expiry, device out-of-range, socket close, reconnect, malformed/oversized frames, process background/foreground and no-provider Desktop/iOS. Add full room/auth/gameplay cases only after the transport-neutral local room adapter exists.
- Define scenarios for 2 players, maximum roster, all modes/transports, multiple rooms, publisher/host loss, reconnect, delayed/duplicate/reordered/lost messages and process restart.
- Include active-match explicit exit and unexpected disconnect for PvP/Deathmatch: grace-bound reconnect to same player, new token and complete snapshot, expiry-to-forfeit, no double slot/kill, stale socket rejection, winner/draw resolution, kill-limit plus inactive member, and forfeit SQL rollback. Exercise WndGame Menu/Rankings as real client exit paths.
- For every advertised action compare native pre/post world and Hero, durable Worker records, event sequence, and state on both clients. Fail on hidden divergence, duplicate rewards/loot, extra ticks, missing Mob turns or silently dropped errors.
- Run Core JVM, Headless, Android packaging, server typecheck/tests, real Durable Object, static validators, protocol parity and cross-layer scenarios. Record command, SHA, environment, reports/counts and result; never reuse previous SHA counts as current evidence.
- Keep Phase 22 responsible for exact-head automated cross-layer verification and deployed Worker/service preflight. Phase 23 remains user-led actual-device acceptance: two or more physical Android devices for each enabled transport/mode, max player counts, network interruption and full match completion.
- Produce a release matrix listing transport x mode x player count x action set with evidence; disable any cell not passed instead of advertising it.

**Exit:** every feature claim has end-to-end evidence; exact-head CI and deployed service pass in Phase 22; actual multi-device sessions for all three transports and all four modes pass in Phase 23. Only then is the product goal complete.

### Phase 21-C dependency and execution order

**One path:** 21-C.0 audit baseline -> 21-C.1 native command/scheduler/transaction core -> 21-C.2 Internet completion -> 21-C.3 LAN completion -> 21-C.4 Bluetooth completion -> 21-C.5 cross-transport modes -> 21-C.6 full gameplay feature matrix -> 21-C.7 authority/security/recovery -> 21-C.8 UX -> 21-C.9 integration proof -> Phase 22 deployed-service gate -> Phase 23 physical-device gate. Stages may be split into named sub-batches in their reports, but cannot skip dependencies or be reduced to a one-line task. `ROADMAP.md` and the Unlazy gates are the only execution plan; new findings go into their owning stage with evidence before implementation.

#### Round 7 supplemental gates — competitive leave, disconnect grace and match liveness

**Owning stages:** 21-C.5 (mode lifecycle/result rules), 21-C.7 (durable identity, disconnect grace and forfeit), 21-C.8 (player-facing quit/reconnect/forfeit UI), 21-C.9 (multi-client recovery and terminal-result proof).

**Current source behavior:**
- During active matches, Worker admits explicit voluntary LEAVE only for Co-op and Survival. Active PvP Arena and Deathmatch LEAVE are rejected as `MATCH_ALREADY_STARTED`.
- Unexpected WebSocket close only changes `connected=0` and `ready=0` for the current authenticated session; it leaves the room membership and competitive life state ALIVE. The old socket must not change the row after a replacement session token is installed.
- PvP match resolution counts all room-member rows whose life state is ALIVE; the competitive result resolver has no connected/grace input. A disconnected ALIVE player can therefore remain the last counted survivor and keep the PvP result pending.
- Deathmatch ends at kill limit 10; a disconnected ALIVE player is not converted to a death/forfeit by socket close and cannot be reached by the defender-owned native combat path while offline. Other players can be left without a route to conclude the match.
- `WndMultiplayerLobby` is hidden once session state is PLAYING. `WndGame` menu/rankings exits call `MultiplayerManager.endSession()`, which attempts LEAVE before local teardown; PvP/Deathmatch Worker rejection occurs while the client still closes its session. No in-game forfeit contract or disconnect grace deadline is defined.
- No general room/member TTL, competitive disconnect alarm, terminal forfeit event or expiry rule was found in the inspected Worker room code. The current 30-second alarm is only for a pending floor transition.

**Required implementation:**
1. Define a bounded but fair disconnect grace per competitive mode. A temporary Wi-Fi/app interruption must not immediately award a win. During grace, preserve the player's stable room identity and frozen native state, mark the slot disconnected/non-targetable, and allow exactly one authenticated reconnect/resume to the same player and obtain the latest full snapshot.
2. On valid reconnect before deadline, rotate/rebind credentials, restore the current snapshot/sequence and return the player to the same life state only if the match is not terminal; never create a second member or replay a committed death/kill.
3. On grace expiry, atomically transition the player to the mode-defined terminal state, revoke targeting/publisher eligibility and stale sessions, advance one event sequence, update score/result, and broadcast the authoritative `PLAYER_LEFT`/forfeit/match-end event. A late socket must not rejoin a forfeited match.
4. PvP Arena must resolve the winner after timeout forfeits using a deterministic rule (last eligible ALIVE member or draw); Deathmatch must define how forfeits interact with kill limit, score/death counts and winner selection. Do not simply treat `connected=0` as dead at result-read time; persist the decision and event.
5. Align explicit WndGame Menu/Rankings exit with this same mode-aware policy. Show a clear forfeit confirmation/result, or explicitly block exit until a safe policy is executed; do not send a rejected LEAVE and then silently close the local session.
6. Co-op/Survival keep their existing voluntary LEAVE semantics; test these independently from competitive forfeit. Do not reuse the competitive policy for their owner/publisher handoff.

**Required proof:** deterministic fake-clock Durable Object SQLite tests for disconnect -> resume before deadline, duplicate/stale socket, resume after expiry, explicit WndGame exit, owner/publisher disconnect, two/three-player PvP last-survivor and draw, Deathmatch kill-limit plus forfeits, simultaneous disconnect/death, and reconnect racing final MATCH_END. Inject failure through each forfeit transaction write and assert all rows/event sequence/result remain either wholly pre-timeout or wholly terminal. Require 2+ real clients for final acceptance; never instant-forfeit a temporary network drop.

#### Round 8 supplemental gates — Bluetooth transport is not an authoritative room

**Owning stages:** 21-C.4 (RFCOMM provider, peer model and local room adapter), 21-C.7 (authentication/session/recipient delivery), 21-C.8 (truthful platform and diagnostic UI), 21-C.9 (Android socket and complete match acceptance).

**Verified source facts:**
- Core `BluetoothTransport` is a functioning `NetworkTransport` facade around `NativeBluetoothProvider`, with MAC validation, generation-bound callbacks, UTF-8 framed data, error handling and connected-state verification. Android registers `AndroidBluetoothProvider` only in `AndroidLauncher`; no Desktop/iOS provider was found.
- `AndroidBluetoothProvider` opens Android Classic secure RFCOMM using the product service UUID, accepts one remote socket, activates its streams/read loop, and closes the server listener. `BluetoothTransport.MAX_BLUETOOTH_PLAYERS=2`, and Manager rejects storage above one remote member. This is point-to-point, not a multi-peer server.
- `MultiplayerConnectionFlow.supportsAuthoritativeRoom()` allows only INTERNET and LAN. `MultiplayerSetupScene.startMultiplayerSession()` returns `showUnsupportedTransport()` for Bluetooth before its later Bluetooth branch; that branch cannot be reached from the current UI.
- Current Bluetooth Host/Join actions request discoverability/device discovery and call `startLocalTransportProbe()`. UI labels explicitly say Bluetooth test host/connect and transport-test disconnect. A successful callback proves a socket; it does not create a room or set confirmed membership.
- Manager uses a Worker room lifecycle for Internet and a `LocalRoomAuthority`/authenticated peer listener for LAN. Bluetooth has no `RoomAuthorityCommandPort`, room authority, CREATE/JOIN/member roster/READY/MATCH_START, recipient-scoped delivery, invitation/resume credential or native gameplay bridge. `roomLifecycleSession` is initialized only for Internet; old game frames are Internet-only.
- Tests `BluetoothTransportTest`, `BluetoothFrameCodecTest`, `BluetoothDeviceDiscoveryControllerTest`, `BluetoothHostPreparationControllerTest` and `BluetoothDeviceInfoTest` cover facade/codec/discovery/controller logic with fakes. No Android RFCOMM instrumentation test or physical two-device test was found.

**Required implementation:**
1. Keep `supportsAuthoritativeRoom(BLUETOOTH)` false until a complete local Bluetooth room adapter exists. Do not remove the guard to make the later dead branch execute.
2. Add authenticated stable peer identity, challenge-response bound to the room/player, secure replay-resistant frames, a room command port, owner/member roster, CREATE/JOIN, readiness/Hero proof, host authority, recipient-scoped delivery, disconnect/rejoin and exact shutdown/host-loss semantics.
3. Decide whether Bluetooth remains 2 players total or gains a bounded multi-peer accept loop. If the latter, replace the one-accept/close-listener design and prove simultaneous sockets, per-peer backpressure, recipient routing and one peer disconnect not dropping others.
4. Provide native providers on Desktop/iOS or disable Bluetooth there before enabling the choice. Android permissions/discoverability and failure states must stay explicit.
5. Keep the current test mode labelled as a transport test until complete room flow exists; then add separate room UI and full playable route.

**Required proof:** automated core facade/codec tests; Android instrumentation on adapter absent/off, permission denied/permanent denial, host discoverable expiry, two simultaneous/second peer, client address change, malformed and maximum frames, read/write failure, process pause/kill and retry; real physical two-device connect, authenticated membership, room lifecycle, playable match and abrupt disconnect/reconnect. A socket-connected callback is never sufficient evidence for match support.

### 2026-12-06 initial source-audit findings (not implementation completion)

- **Transport:** Internet/WebSocket is the only path wired to Worker-backed room lifecycle plus client native ACTION/LEVEL_DATA snapshots. LAN has a production TCP/UDP Host/Join path, local `LocalRoomAuthority`, peer authentication/listener, recipient-specific delivery and room lifecycle command port. It reaches a real local room/lobby, but the native world-action path remains deliberately blocked: `MultiplayerActionDispatcher` rejects local-LAN gameplay and `WndMultiplayerLobby` disables Start. Bluetooth has Android Classic RFCOMM/device discovery/test UI, but `MultiplayerConnectionFlow` rejects it as an authoritative room and setup launches only a raw transport probe. Current RFCOMM host accepts one peer, incompatible with four/six-player upper capacities.
- **Modes:** Internet setup picker exposes Co-op, PvP Arena, Deathmatch and Survival. LAN lacks the picker and uses fixed four-player setup. `SPDNativeRoomAuthorityPort.supportsGameMode()` returns true only for `COOP_DUNGEON`; source comment rejects local PvP, Deathmatch and Survival pending native lifecycle/death/leave behavior. Worker policy/contract support does not prove native match support.
- **Client ingress:** `NativeActorCommandMailbox` is bound in `GameScene` and consumed by `Actor.process()` when a `RemoteHero` is selected, but a search found no production caller of `NativeActorCommandMailbox.submit()` under `core/src/main/java`. `NativeRoomAuthorityPort.commitMove()` is default-null; `NativeMoveTransaction` is not a production executor. Local authority dispatcher handles room lifecycle commands, not ACTION/MOVE. Dirty 11-E/11-F changes add preflight/freshness checks only; no MOVE caller, rollback image, commit, sequence event or peer delivery exists.
- **SPD side effects:** `Char.move()` updates occupancy and sets remote sprite visibility from local Hero FOV; inherited `Hero.onMotionComplete()` invokes `GameScene.checkKeyHold()`; five Level subclasses override `occupyCell(Char)` with additional native/visual/random behavior. These are mandatory safe-remote-execution audit boundaries.
- **Worker/protocol:** Worker uses authenticated WebSocket sessions, lifecycle, inbound message admission/size cap, snapshot validation, request replay fingerprints, transactional persistence/events and monotonic sequence. The selected client-side Level Publisher still runs SPD; Worker validates/co-ordinates, not a headless SPD game server. Publisher handoff is mode-specific and must be checked across every transport/mode. `WAIT` is declared but has no Android publisher. `USE_ABILITY` is emitted through a dedicated ArmorAbility path for only two admitted self-buff abilities; `protocol/action-data-contracts.json` incorrectly labels it as not emitted and must be reconciled. Neither an enum nor a narrow producer proves complete event/snapshot/client coverage.
- **UI:** transport screen currently enables all three cards although Bluetooth is raw-probe-only; LAN lobby explicitly disables match start. Worker CHAT relay has no client chat surface and `MessageRouter` does not present CHAT. Phase 21-B documentation says LAN/Bluetooth authoritative modes remain visibly unavailable, conflicting with the currently active transport cards.
- **Verification:** Core has numerous transport/authority/protocol tests; Worker has unit and Durable Object SQLite coverage; CI runs backend tests, DO rollback/eviction and Android JVM/Debug APK. These do not prove deployed Worker play or physical cross-device gameplay. This audit pass did not run tests/build/CI, contact production Worker, render UI, pair devices or test real Wi-Fi/Bluetooth. Phases 20-23 remain OPEN.

**Evidence:** `docs/multiplayer/PHASE_21_AUDIT.md` plus `docs/multiplayer/phase21-audit/`. This matrix remains provisional until all Unlazy audit leaves are reviewed; do not claim the full audit is complete yet.



### 2026-12-06 Round 2 — additional source findings and implementation constraints

- **LAN production integration is already present:** `MultiplayerSetupScene.startMultiplayerSession()` configures Host/Guest; `MultiplayerManager.configureLocalLanHost()` creates `SPDNativeRoomAuthorityPort` and `LocalRoomAuthority`, installs `LANLocalRoomAuthorityPeerListener`; `activateLocalLanHost()` prepares seed and installs `LocalRoomAuthorityCommandPort` after `TRANSPORT_CONNECTED`. The listener authenticates/resumes peer sessions and routes signed delivery to explicit recipients. LAN supports four peers total. Do not rebuild this layer; finish the missing native gameplay ingress/commit/event/snapshot and keep Start disabled until then.
- **Bluetooth is platform- and capacity-limited:** current `BluetoothTransport.MAX_BLUETOOTH_PLAYERS` is 2 total; Android provider accepts one remote socket and closes the accept listener. Provider registration exists in AndroidLauncher only; no Desktop/iOS Bluetooth provider was found. A real multi-mode Bluetooth host needs a multi-peer design and explicit unsupported-platform UX.
- **Mode policies are not mode engines:** Java `RoomAuthorityRules` and Worker `mode-rules.ts` agree on 2–4 Co-op, 2–4 PvP, 2–6 Deathmatch, 2–4 Survival plus team/target/friendly-fire/revive/respawn/map/death rules. `RoomAuthorityRules` does not execute native actions or advance sequence; Worker recognizes these contracts, but `SPDNativeRoomAuthorityPort.supportsGameMode()` admits Co-op only. The Internet picker alone does not prove full runtime support.
- **Action inventory has multiple independent producer paths:** `action-data-contracts.json` contains 23 entries; generic `NetworkActionBridge` maps ten HeroAction families, while item/equipment/shop/combat/REVIVE/world-mutation producers bypass it. `USE_ABILITY` is narrowly produced for Warrior Endure and Huntress NaturesPower and validated by Worker; contract JSON incorrectly marks it absent. `WAIT` has Worker handling but no native Android producer. Contract metadata must be reconciled against actual call sites and tests.
- **Sequenced event fallback:** Worker emits `MOVE_INTENT_ACCEPTED`, `PLAYER_WAITED`, `WORLD_ACTION_RESOLVED`, `ITEM_PICKUP_INTENT_ACCEPTED`; current Android event whitelist omits these, so it requests RESYNC/full recipient snapshot instead of partial application. The full snapshot path exists and commits sequence only after world restoration. Measure snapshot size/fan-out/latency and delivery coalescing before optimizing; do not weaken safe fallback.
- **Event privacy/ordering foundation:** Worker `broadcastWithFOV()` filters concealed competitive events and uses opaque `EVENT_SKIPPED` sequence receipts to avoid leaking hidden coordinates while preserving sequence continuity. Verify all multi-cell/secondary-Mob/death/heap cases with real clients.
- **Worker transaction semantics:** `transactionSync` groups native validation, durable action/event/request state and sequence updates; outbound delivery is deferred after SQL commit. Failed pre-commit work restores in-memory checkpoints; a post-commit socket failure is not reported as mutation rejection and must recover via reconnect/RESYNC. Prove this under actual multi-client disconnect/retry.
- **Resource bounds and gaps:** observed limits are 16 MiB inbound frame, 15.5 MiB snapshot budget, 200 replay events, 513 retained LifeLink damage rows/player, selected `heroStateJson` fields 200,000 characters, 15-second stale combat reservation and 30-second transition alarm. `MatchRoom.alarm()` currently handles pending level transition only; no generic idle/empty-room TTL was found. No application-level rate limiter was found in inspected message admission for PING/CHAT/RESYNC/reconnect/ACTION; compare separately with Cloudflare platform quotas before classifying as exploitable.
- **State breadth:** inspected Worker validators and local native adapter currently constrain world snapshots to branch 0; deeper branches/sublevels need an explicit product boundary or full serializer/protocol support. Do not assume general SPD run parity.
- **Verification inventory:** Core has transport/authority/protocol/JVM and LAN socket tests; Worker has unit + Durable Object SQLite tests; CI builds Android Debug and runs backend/DO suites. None of that is evidence of real Wi-Fi peer reachability, Bluetooth multi-peer room or completed two-device matches. Exact-head deployed Worker and physical device acceptance remain Phase22/23.

Detailed evidence is maintained in `docs/multiplayer/PHASE_21_AUDIT.md` and the seven domain reports. These findings extend the audit register; they do not close 21-C.0 or any implementation stage.
#### Round 9 supplemental gates - LAN authority lifetime, host process loss and Android lifecycle

- Preserve same-instance guest resume, but do not misclassify its 24-hour disconnected-member token window as durable persistence. `LocalRoomAuthority` has a random per-instance authorityId and in-memory member/session/invitation/challenge maps; every host setup constructs a fresh authority.
- Choose a host process-loss policy: terminally close the old room and require a new invitation, or implement a durable checkpoint and secure new authority epoch/election. Bind credentials, invitations, replay and sockets to authority identity/epoch and reject stale data after restart.
- Keep orderly `endSession`, Activity onDestroy, Activity recreation, pause/foreground and OS process death as distinct transitions. Manager teardown exists, but AndroidLauncher.onDestroy does not call endSession and Manager foreground reconnect is Internet-only. Add idempotent teardown and LAN-specific recovery or explicit terminal state.
- Test host/guest Activity recreation, host process kill/relaunch, guest retry with stale credentials, new invitation flow and selected terminal/migration semantics. Physical multi-device acceptance stays Phase23.

#### Round 10 supplemental gates - disconnected LAN member expiry and capacity reclamation

- A non-host guest disconnect remains in `members` as disconnected, not-ready, ALIVE. Its resume hash expires after 24 hours, but `purgeExpiredCredentials()` does not evict the member. Capacity uses `members.size()` and start requires all roster entries connected/ready; add a real disconnected-member terminal expiry/eviction policy, or an explicit host administrative removal operation with authority and race rules.
- Define grace expiry behavior for lobby versus active match, including publisher/owner eligibility, member state/result, roster/capacity update, invitation/session revocation, sequence/notification and reconnect at the deadline. Do not silently reclaim a slot while a valid live session or in-flight resume challenge still owns it.
- Add fake-clock tests for expiry, stale-token rejection, member cleanup, capacity release, replacement join and start readiness; prove no synthetic world tick or duplicated membership.

#### Round 11 supplemental gates - actual host owner loss versus guest publisher handoff

- Keep guest level-publisher handoff distinct from host-owner migration. Current `Role.HOST` disconnect closes the room and returns before the later owner-transfer candidate; existing publisher-election tests disconnect a guest publisher, not the original host owner.
- Explicitly choose host exit = terminal room closure/new invitation, or design a full authenticated host-role/owner transfer with authority epoch, snapshot-before-term ordering, stale-host/session fencing, recipient-bound roster update and room invitation semantics. Do not claim host migration from guest publisher handoff.
- Add a real Role.HOST disconnect test with a connected lobby guest and a separate active-match host-loss test; assert the chosen close/transfer behavior, stale old-host rejection and snapshot/term ordering.

#### Round 12 supplemental gates - native action and item UI producer parity

- Implement or disable multiplayer WAIT consistently. Worker accepts WAIT, but the Android Toolbar calls local `Hero.rest()` without publishing WAIT; rest may create HoldFast/PatientStrike state that changes exact attacker pre-state expected by Worker for a later guest COMBAT_REQUEST. Add WAIT -> talent buffs -> next guest attack proof.
- Make nested item publishing single-owner: Food/Potion execution may publish USE_ITEM internally via NativeItemUse while WndUseItem/QuickSlotButton/Toolbar outer wrapping can publish a second stale USE_ITEM. Ensure exactly one commit across all UI entry points and consistent support/rejection for READ/EQUIP/UNEQUIP/Purity/Stamina.
- Make Alchemize atomic. Current Alchemize sell buttons publish SELL then unconditionally remove the Alchemize scroll locally; rejected sell can still consume the scroll. Energy buttons call WndEnergizeItem, which expressly refuses multiplayer energizing, then still consume the Alchemize scroll. Either implement one validated transaction including the Alchemize source consumption and talent side effects, or disable the whole multiplayer Alchemize path before opening the operation and preserve the scroll on rejection.
- Add same-cell press/trample/plant snapshot ordering tests and independent-client parity checks for WAIT, item routes, Alchemize success/failure, equipment/read and shop actions. No Round12 test/build/device evidence exists yet.

#### Round 13 supplemental gates - restricted armor abilities and contract parity

- Keep ArmorAbility fail-closed for all classes except the exact two existing implementations: Warrior Endure and Huntress Nature's Power. Preserve the class armor identity, equipped state, floor branch/lock, player class, talent-derived charge, tracker Buff, action-cost and one-item charge-delta checks. Do not broaden support by enum alone.
- Correct `protocol/action-data-contracts.json` to describe `USE_ABILITY` as restricted producer support for Endure and Nature's Power, not absent and not general ArmorAbility support.
- Preserve `NATIVE_WORLD_MUTATION` full-snapshot reconciliation unless a complete validated partial applier is implemented. Add independent-client success/failure tests and measure snapshot cost before optimization.
- Existing Worker validator tests are unit evidence, not UI-to-Worker-to-second-client proof. Add publisher contract, two-client convergence, insufficient charge, Combo/Invisibility, wrong-class/wrong-armor and transport-send failure cases. -> 21-C.1 / 21-C.6 / 21-C.9.

#### Round 14 supplemental gates - unify item action policy across UI entry points

- Consolidate the current three divergent item contracts: `NativeItemUse` action/effect safety, `NativeItemActionPublisher` wrapper whitelist, and UI entry point routing. WndUseItem/QuickSlotButton/Toolbar currently use the outer publisher; InventoryPane middle-click and WndQuickBag directly call item.execute. No visible action may become unsupported or double-published merely because a different UI entry point was used.
- Remove nested double publication for Food/Potion: exactly one before/after Hero transaction must be sent for each accepted EAT/DRINK. The outer wrapper must not publish a duplicate after the item-owned `NativeItemUse.finish()` already emitted the same operation.
- Align the narrow ScrollOfRecharging READ and EquipableItem EQUIP/UNEQUIP capabilities across all item UI surfaces. Purity/Stamina may be admitted only when the same native side-effect safety predicate is honoured by every route; otherwise reject consistently before execution. Nested bags must remain fail-closed until parent bundle state is handled.
- Add a table-driven matrix over item class, action, talents/buffs/subclass, branch/locked state and each of the five UI entry points. Assert no local mutation on rejection and exactly one identical USE_ITEM/EQUIP/UNEQUIP transaction on acceptance. -> 21-C.6 / 21-C.8 / 21-C.9.

#### Round 15 supplemental gates - event consumer coverage and native mutation serialization

- Build and maintain a full Worker event -> sender ACTION_ACCEPTED -> peer EVENT_BATCH -> Android apply/skip/RESYNC -> authoritative post-state Snapshot matrix. The current Android allow-list omits MOVE_INTENT_ACCEPTED, PLAYER_WAITED, WORLD_ACTION_RESOLVED and ITEM_PICKUP_INTENT_ACCEPTED; both sender and peers therefore request full RESYNC for those accepted events. NATIVE_WORLD_MUTATION deliberately uses full-Snapshot reconciliation too. Preserve fail-closed behavior until exact incremental appliers are proven; quantify snapshot count, bytes and latency for repeated supported actions.
- The server's native world mutation protocol is two messages: ACTION acceptance advances sequence and records a per-player nativeMutationPending lock, then that player uploads a full LEVEL_DATA post-state with the accepted request/action proof. RESYNC responds immediately with SNAPSHOT stamped at currentSequence and built from persisted current Level state; it does not visibly defer while a native mutation lock exists. Add a controlled peer RESYNC before the originating LEVEL_DATA and prove the sequence/Level payload cannot be mistaken for a committed state, or add an explicit pending-commit snapshot barrier.
- Locks are per player (`nativeMutationPending:<playerId>`), and Worker permits `nativeWorldMutation=true` LEVEL_DATA from non-level-publishers when the exact accepted action proof passes. Define whether snapshot-backed changes are globally serialized or independently commutative. Add action/post-state arrival-order tests for two different players, stale LevelData rejection, requester rollback/RESYNC, sequence correctness and SQL atomicity; do not infer room-wide serialization from a per-player lock.
- Extend the integration harness with ACTION -> event -> peer RESYNC before post-state; A/B simultaneous native mutation in both LevelData arrival orders; publisher loss/timeout after accepted ACTION but before post-state; stale request retries; no partial Hero/Level/claim writes; and repeated unknown-event resync load/size measurements. -> 21-C.2 / 21-C.6 / 21-C.7 / 21-C.9.

#### Round 16 supplemental gates - INTERACT target authority and typed state mutation

- Replace the NPC-only client filter and Worker's position-only INTERACT predicate with an exact target-class/capability contract. The current Worker accepts any living Mob at the adjacent target position; Android only rejects non-Shopkeeper NPC subclasses, allowing non-NPC Mob interactions through the same route. Bind the accepted request/event to the exact stable entityId, native class and depth.
- Do not persist an opaque client replacement for a target Mob serializedBundle. Keep trusted class identity and reward metadata immutable, parse the previous and reported bundles, and admit only a narrow class-specific delta whose preconditions and resulting fields are computed/verified by Worker. Existing visible-field equality does not validate private serialized fields.
- Validate notesBundle and questStateBundle semantically. Their current interaction path permits any non-empty, bounded strings; the helper explicitly allows both to change, mergeNativeHeroState accepts them for INTERACT, and the handler copies them into trusted Hero state. Tie each transition to trusted quest prerequisites, exact target/action and an enumerated legal result; otherwise preserve the trusted value.
- INTERACT is currently excluded from requiresNativeMutationSnapshot and therefore does not create the pending mutation lock. Define no-op/non-mutating interactions separately from state-changing interactions. Give each state-changing operation an exact action-bound post-state commit barrier, timeout, rollback/RESYNC and sequence policy; accepted WORLD_ACTION_RESOLVED alone must not be treated as a durable quest/Mob mutation.
- Add adversarial Worker tests for forged notes/quest state, target bundle mutation, class/reward metadata substitution, non-allowlisted targets, and target identity changes. Add end-to-end cases for supported NPCs plus Mimic, CrystalSpire, GnollGeomancer and Pylon. Prove that Mob-damaging or state-changing callbacks are rejected before lasting local mutation or are committed through a validated typed delta. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.7 / 21-C.9.

Correction from the Round16 client rejection-path check: MultiplayerManager treats an ERROR for an ACTION whose action is INTERACT as a rejected world action and requests RESYNC. It also inspects a rejected LEVEL_DATA request; when its submitted snapshot is marked nativeWorldMutation=true, it requests RESYNC. Therefore an explicit Worker rejection of the action or of its post-state has a source-visible recovery request and should not be described as a silent permanent divergence. This does not supply the missing server pending lock or a deadline for a post-state that never arrives: the outstanding question is the accepted-action / missing-or-delayed-LevelData window, plus multi-client sequence ordering. CrystalSpire and GnollGeomancer resolve their native effects in sprite callbacks before calling Hero.spendAndNext, which advances Hero.next and publishes the queued INTERACT snapshot; their HP/state changes are therefore included in the submitted post-state when those callbacks complete.

#### Round 17 supplemental gates - OPEN_CHEST dispatch reachability and world-action parity

- Correct the Worker ACTION branch order: the generic UNLOCK/MINE/INTERACT/OPEN_CHEST branch currently accepts OPEN_CHEST before the later specialized branch can create claimed_chest_instances and enrich actionResultPayload with heapId/heapType. The LevelData post-state proof requires exactly that claim and those fields, so a valid initial ACTION is accepted but its post-state is rejected and the client resyncs. Route OPEN_CHEST through one specialized handler; do not weaken the proof contract.
- Add a real Durable Object action-to-commit test for CHEST, LOCKED_CHEST and CRYSTAL_CHEST. Assert processed_actions.result_json.action.heapId/heapType, exact claim owner/request, pending native mutation lock, key count and notes result, chest heap contents/type transition, post-state commit, claim/lock cleanup and second-client Snapshot equality. Add duplicate claim, wrong target, forged details and rejected LevelData permutations. Current coverage is helper-only; the SQLite integration file only clears the claim table in a room recovery fixture.
- Cover cursed SkeletonKey distraction as a native no-open result for both OPEN_CHEST and UNLOCK. SPD can spend extra time and modify Hunger without opening the object, whereas Worker currently requires unchanged Buff state for these action families. Introduce a typed result/preflight that cannot commit an unopened target with arbitrary Buff changes; add exact Hunger/cooldown outcome tests for cursed and uncursed cases.
- Preserve the existing narrow UNLOCK/MINE policies: allowed target terrain transitions, exact key deltas (including no key consumption for HERO_LKD_DR), MINE sourceTerrain binding, DarkGold inventory-versus-floor conservation, and the restricted mine Buff mutation. Extend edge-case table tests without broadening the accepted world delta. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.9.

#### Round 18 supplemental gates - stable item claims, inventory identity and shop transaction evidence

- Preserve the validated production controls: item claim scope is depth/branch/heap/item; INSERT OR IGNORE plus exact owner/request read-back is atomic; same request retry is idempotent and a competing player/request loses. ACTION and its receipt/claim/event/sequence/worldTime are committed under the DO transaction, with WebSocket sends deferred until commit. Exact canonical payload fingerprint and authenticated player gate request replay.
- Preserve inventory bundle-tree binding, stable item IDs, native economy value conservation, exact BUY debit and floor outcome, exact SELL source delta/gold credit/Shopkeeper buyback entry, and exact BUYBACK row removal/inventory restore. No source-level price/item forgery found in this review.
- Add actual DO SQLite/WebSocket tests for competing PICKUP/BUY claim and the full claim -> LEVEL_DATA -> claim cleanup -> peer Snapshot flow. Add SELL and BUYBACK transaction flows including partial sale, full backpack, rollback and replay after object eviction. Current claim race evidence is FakeClaimSql/helper-level only; schema/migration tests are not end-to-end mutation tests. -> 21-C.2 / 21-C.6 / 21-C.8.

#### Round 19 supplemental gates - room-wide native mutation sequencing and stale full snapshots

- Current mutation locks are keyed by player ID, not room. This permits Player A's accepted ACTION to await LEVEL_DATA while Player B's stateful ACTION is also accepted from the old shared snapshot. Each accepted ACTION already advances sequence/worldTime; each later LEVEL_DATA replaces the whole persisted world and validates against the snapshot current at arrival. First commit makes the second old-base snapshot stale/rejectable, leaving its accepted action event/time charged but its native world effect uncommitted. INTERACT is also omitted from requiresNativeMutationSnapshot and gets no per-player lock at all. Source-derived, not runtime reproduced.
- Add one room-scoped reservation or a strictly versioned/deterministically mergeable delta protocol. Include every snapshot-based world mutation including INTERACT. Bind base snapshot version, action request, owner, depth and action sequence. Block/queue other players until commit/abort or explicitly resolve the conflict without consuming a turn. RESYNC must not expose pre-mutation world as if it belongs to an already committed sequence.
- Add a two-client real DO regression: accept A ACTION, withhold A LEVEL_DATA, submit B ACTION, try B LevelData first and then A (and reverse order); assert only the accepted/committed state advances, no lost world action/turn, correct sequence/worldTime/events/claims/locks, retry and peer Snapshot equality. Include same-cell/same-item, different-cell, INTERACT and stale timeout cases. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.7.

#### Round 20 supplemental gates - durable session identity and stale socket close ordering

- Preserve current security boundaries: Bearer token only (no URL token), authenticated WebSocket attachment identity, transactional durable token rotation, current-token comparison on every inbound frame, connected=1 lease check, and stale-close early return. No new session takeover or stale-token snapshot bypass was established by source review.
- Add a real Durable Object WebSocketPair race matrix: old socket close before replacement close; replacement close before stale old socket callback; concurrent reconnect/rotation; preflight snapshot failure rollback; exactly-once connected, READY, PLAYER_LEFT and publisher-handoff effects. A helper-level token check is not sufficient evidence for callback order. -> 21-C.2 / 21-C.6 / 21-C.9.

#### Round 21 supplemental gates - server-authoritative competitive FOV radius

- hasCompleteNativeLevelSnapshot() currently does not validate top-level viewDistance; LEVEL_DATA persists that client-supplied field unchanged. PvP/Deathmatch isCompetitiveCellVisible() later accepts the stored field from 1 through 64 and uses it as the radius before LOS. The native SPD values inspected include default 8, Darkness/boss reductions and Tengu/PrisonBoss 12. A modified publisher can submit 64 and widen the event/snapshot visibility gate wherever LOS permits. This is a source-confirmed trust-boundary gap, not a runtime exploit reproduction.
- Derive/validate the allowed radius server-side from trusted level/mode/difficulty rules; do not equate the serializer's 64 clamp with permission. Preserve legitimate native variants, including 12. Reject or normalize out-of-policy values such as 13/64 before storing the snapshot, and make every event and per-recipient snapshot path consume only the trusted value.
- Add Durable Object tests for default/darkness/Tengu values and tampered values, asserting storage normalization/rejection, hidden event payload vs EVENT_SKIPPED, LOS and per-recipient snapshot contents. -> 21-C.1 / 21-C.2 / 21-C.6 / 21-C.9.

#### Round 22 supplemental gates - competitive disconnect and terminal-state policy

- Current in-match voluntary LEAVE is transactional only for COOP_DUNGEON/SURVIVAL; active PVP_ARENA/DEATHMATCH receives MATCH_ALREADY_STARTED. Socket close retains a competitive room member as ALIVE/disconnected and does not start a mode-specific deadline, publish a sequenced forfeit/elimination event, call terminal evaluation or set PvP room state SUSPENDED/RECOVERING. Arena terminal evaluation counts ALIVE regardless of connected, so a disconnected living member can hold last-player-standing open. Deathmatch uses kill-limit 10 and requires a distinct policy/test rather than reusing Arena's terminal condition.
- Decide a fair bounded reconnect grace or explicit competitive suspension. Expiry must be durable and generation/session bound; reconnect before deadline restores only the matching participant, expiry after deadline emits one idempotent sequenced outcome, and stale/late reconnect cannot resurrect a forfeited identity.
- Add real DO tests for leave rejection/intentional exit semantics, socket close/reconnect before and after expiry, publisher loss, Arena terminal resolution, Deathmatch score limit, duplicate callbacks, result replay and eviction. -> 21-C.2 / 21-C.5 / 21-C.6 / 21-C.7 / 21-C.9.
#### Round 23 supplemental gates - production remote-player command ingress and exact action metadata

- The remote Hero mailbox/scheduler is wired and has helper/JVM tests, but no production call to NativeActorCommandMailbox.submit() was found in the main source tree. Do not count mailbox tests or the separate remote combat-request path as a complete ordinary RemoteHero action command adapter. Define one production command ingress and map every advertised player action through it to trusted Worker/native execution.
- Reconcile protocol/action-data-contracts.json: USE_ABILITY is not generally enabled, but exactly Warrior Endure and Huntress Nature's Power have restricted Android producers and Worker validator support. WAIT remains without an Android producer and must remain fail-closed. Add a producer-to-validator-to-event-consumer parity assertion; do not broaden ability support. -> 21-C.1 / 21-C.2 / 21-C.6.

#### Round 24 supplemental gates - capability labels must match transport reachability

- Internet is the only transport passing the current legacy gameplay-frame capability gate. LAN supports TCP/discovery/invitation and authenticated local room/roster foundation but deliberately cannot enter a playable match. Bluetooth is Android Classic RFCOMM diagnostic transport test with a two-peer cap and no authoritative room/session/gameplay. Preserve explicit blocked/test-only status until each path has a complete gameplay adapter and lifecycle.
- Add device acceptance for actual LAN Wi-Fi discovery/connect/recovery and Bluetooth Classic pairing/socket callbacks, plus a real two-device playable match only after implementation. Existing codec/discovery/local TCP/controller tests are not radio acceptance. -> 21-C.3 / 21-C.4 / 21-C.6 / 21-C.9.

#### Round 25 supplemental gates - in-game presentation and localization proof

- Keep the transport chooser truthful; show LAN foundation-only and Bluetooth diagnostic-only rather than playable. WndMultiplayerLobby is a pregame modal and hides in PLAYING. Worker CHAT is currently not a supported client feature because MessageRouter drops it and no chat UI is present. No full multiplayer gameplay HUD, PvP/Deathmatch result screen or spectator/watch screen was found; Survival results do not substitute.
- Add an explicit in-game connection/peer/authority state surface, implement CHAT end-to-end or suppress it from advertised capabilities, and add idempotent PvP/Deathmatch result/spectator UX. Extend resource key parity to HeroSelectScene scene bundles. Add rendered Arabic/English, tablet/small-screen, safe-inset, accessibility and actual full-flow tests. -> 21-C.5 / 21-C.6 / 21-C.8 / 21-C.9.

#### Round 26 supplemental gates - rate limiting, durable retention and abandoned-room cleanup

- Incoming Worker frames are text-only and capped at 16 MiB; message admission validates protocol/envelope/session identity, but no application-level per-session/action rate limit or invalid-frame budget was found. Repository wrangler config has no scheduled cleanup/cron binding. External Cloudflare account controls are outside this audit.
- Normal event replay is capped at 200, plus separately protected LifeLink evidence. processed_actions idempotency receipts and native_mob_reward_claims reward proofs have no production retention/deletion path found. Item/chest claim stale rows are opportunistically deleted at two minutes from related mutation handlers; this is not a scheduled sweeper. The sole Durable Object alarm handles a 30-second floor transition timeout; no generic idle/empty room TTL/cleanup was found.
- Add a safe idempotency horizon, preserve reward proof until duplicate reward is impossible, rate-limit per session/action without breaking legitimate actor bursts, and implement durable fake-clock orphan/idle-room cleanup plus post-eviction retention tests. -> 21-C.2 / 21-C.6 / 21-C.7 / 21-C.9.

#### Round 27 supplemental gates - source audit closeout, exact-head evidence and deployment safety

- Final inventory: 47 Core multiplayer test source files; 12 Worker test/integration source files; three Multiplayer CI jobs (backend typecheck/Vitest, real Durable Object SQLite integration, Android JVM/headless/debug APK). This is source inventory/workflow configuration, not a test run during the audit.
- CI path filters include the active feature branch and the product source trees. deploy-server.yml also includes the active feature branch and automatically provisions/deploys the Worker on pushed server/** changes after tests. Treat any future backend push to this branch as potentially production-deploying; require explicit deployment authorization and a reviewed exact commit. Signed release workflow is manual-dispatch only.
- Five planned final audit rounds (23-27) are complete as source review. Keep all Unlazy gates unchecked pending actual approved checks, manual reconciliation, exact-head CI and device/hosted-service acceptance; do not claim product/runtime completion. -> 21-C.0 / 21-C.6 / 21-C.7 / 21-C.9.

## Phase 22 — Automated End-to-End Verification and Deployed-Service Preflight

**Priority:** Final automated gate · **Dependencies:** phases 5–21.

### Work items
- [ ] Add cross-layer tests that exercise the actual Durable Object room/action lifecycle rather than only helper functions.
- [ ] Run automated multi-client scenarios for supported actions, combat, native Mob turns, items/effects, floor transitions, modes, duplicate/stale messages, reconnect gaps, authority loss and restart.
- [ ] Run backend typecheck/tests, Android JVM tests and debug APK compilation on the exact final code SHA; fix all failures and rerun.
- [ ] Verify deployment configuration and the configured Worker endpoint, then run a fresh-room service smoke test without a physical device.
- [ ] Inspect test and service logs for silent exceptions, stale actors, duplicate drops/rewards, invalid action acceptance, sequence gaps and unrecovered errors; update both project memory files and evidence links.
- [ ] Disable any transport or mode that has not passed its automated/service acceptance rather than marking it supported by implication.

### Acceptance criteria
- All automated jobs pass on the exact recorded SHA and the deployed service accepts a fresh real room/session.
- Automated cross-layer scenarios show coherent state and exactly-once outcomes through reconnect/recovery.
- The remaining gate is the user's physical-device gameplay test in Phase 23. This phase does not claim physical-device coverage.

**Ordered follow-up after Phase 22 closes (outside Phase 22 acceptance):** resume `docs/multiplayer/PHASE18_B_TRUSTED_SIMULATION_GATE.md` to move native SPD simulation to a trusted per-room authority and only then implement/verify participant-private static-map disclosure. This is the one explicitly deferred Phase 18-B scope item; do not start it before Phase 22 is closed.

## Phase 23 — Final Physical-Device Playtest (User-Led, Last Phase)

**Priority:** Last by design · **Owner:** user plays the game and reports actual findings · **Dependencies:** Phase 22.

### Test approach
- [ ] Install/run the exact tested app build on the available real Android device(s), and record device model, Android version, app SHA/build and Worker endpoint/version used.
- [ ] Walk through the actual gameplay matrix: create/join, movement and hazards, Mob turns/combat, pickup/drop/partial stacks, consume/equip, buffs/expiry, shop/keys/chests, floor changes, death/revive, mode rules, disconnect/reconnect and leaving.
- [ ] Test each advertised transport/mode only if Phase 22 leaves it enabled; clearly label any emulator-assisted test and do not call it a two-physical-device test.
- [ ] Record every result as scenario, expected behavior, observed behavior, reproduction steps and logs/screenshots if available.
- [ ] Return the findings to the assistant. Group them into coherent, dependency-aware **new phases 24+**, preserving the original report and implementing fixes only when the resulting phase is requested/started.
- [ ] Update this roadmap with the actual test evidence and do not mark this phase complete until the user confirms what was actually run.

### Acceptance criteria
- The user has exercised the real game and returned a documented result matrix.
- No test run, transport, device count or fix is claimed without evidence from the user or actual execution.
- Any defects become explicit new phases 24+ rather than being hidden in historical notes or silently treated as already fixed.

## Execution Rules for Future Phase Requests

- “Start Phase N” means complete **all** tasks and acceptance criteria in that phase, including its dependent fixes and tests, before reporting completion.
- These phases are deliberately bounded around coherent cross-layer outcomes, normally about 3–6 major work items. Do not split a feature arbitrarily, but do not recombine unrelated transport, gameplay, recovery or UX systems into a single oversized milestone.
- A phase is indivisible for status. If usage limits, network failure or a tool timeout interrupt work, record the exact commit/SHA, changed files, checks run, remaining unchecked items and the next precise action, then resume that same phase later. Never label an interrupted phase complete.
- Re-read the current branch head and affected code before each phase; recent implementation may already satisfy some items. Verify it, extend it, and do not duplicate it.
- Work on `multiplayer-framework-core-14118577486727081892`; never merge into `main` unless explicitly requested.
- Keep original Java/libGDX SPD behavior as the gameplay reference. Trace native action → protocol → validation/persistence → sequenced event → peer reconciliation/resync.
- Run focused automated tests as part of every implementation phase. The broad automated/service-level gate is Phase 22. Physical-device tests are reserved for Phase 23, which is led by the user.
- Update ROADMAP.md and GPT.md with durable status/risk changes. Report exact SHA and actual CI results; never infer a green run for a newer SHA.
- Phase 23 is an evidence-gathering gate. After the user returns findings, append coherent Phase 24+ follow-up work, then implement and verify each requested phase without erasing the original issue report.

## Current Audit and Verification Log

### 2026-10-26 — Dependency-based roadmap restructure

- Re-read the roadmap, project operating notes and current branch metadata. Current branch HEAD at review time was `c20ffb0730c4f8f9c82895faf93b595b7f2280e5`.
- Replaced the former ten oversized phases with a dependency-ordered 23-phase plan. Phases 1–4 remain complete; phases 5–9 isolate identity/pickup, drops, inventory actions, persistence/rewards and timed effects; phases 10–12 cover protocol, ordering and durable recovery; phases 13–16 cover session lifecycle and individual transports; phases 17–19 cover Co-op, PvP/Deathmatch and Survival; phases 20–21 cover UX; Phase 22 is automated/service preflight; Phase 23 is the user-led physical-device playtest.
- Recent branch activity already includes Phase-5-related commits for Hero buff ticks, food effects, partial stack drops and stable item claims. These must be audited against acceptance criteria instead of duplicated.
- The connector returned no commit status or workflow run for exact HEAD `c20ffb0730c4f8f9c82895faf93b595b7f2280e5`. The last previously documented green combined code tip is `ab81c507c5f1ae0b767732a7247cf7afe5afd917` with CI [39859774332](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39859774332); newer changes are not claimed tested by that run.
- No code behavior was changed as part of this roadmap review. No physical-device or deployed-service test was run here.
- Historical log entries below preserve what was recorded under the previous ten-phase numbering. They are context only; the active 23-phase index and sections above are authoritative. In those old entries, “Phase 10” as final physical-device/release gate refers to the old numbering; current Phase 22 is automated/service preflight and current Phase 23 is physical-device testing.

### 2026-10-27 — Phase 6 drops, partial stacks and floor-heap reconciliation completed

- **Tested code SHA:** `859be3d6b1aea3b3fe13802fe9298d2344162edc` (“Cover drop replay and shared-cell missile reconciliation”); exact-SHA GitHub Actions [run 40508581979](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40508581979) passed both jobs.
- **Backend:** TypeScript build passed; Vitest reported 180 tests in each mirrored `index.test.ts` / generated `index.test.js` file (360 executions, 180 mirrored source scenarios). **Android:** JVM tests and debug APK compilation passed; Gradle reported `BUILD SUCCESSFUL`.
- Hardened full/partial DROP validation across trusted inventory pre-state, exact remaining quantities, stack identity, destination heap contents and quickslot updates. Full drops preserve identity; splits use a new identity. Target-heap validation checks every item row and rejects unrelated row/heap additions, changed rows, replayed quantities and ambiguous multiple heaps at one cell.
- Native stack merging follows SPD compatibility semantics and serialized bundle changes. Missile durability merges may keep or lower resulting quantity, so quantity-only detection was replaced with bundle-aware outcome detection and bounded quantity transitions.
- Closed the enemy-target missile gap: the attack report is deferred until native `rangedHit` / `rangedMiss` and PinCushion/floor/consumption resolution finishes. The combat transaction includes source, detached projectile and result identities; server validation binds it to trusted inventory pre-state and the exact post-impact heap. PvE direct/delegated and PvP paths validate/reconcile it, including projectile + death-loot changes on the same cell.
- Added protocol declarations and regressions for full/partial drops, source/quickslot remainder, duplicate DROP replay, shared-cell heap preservation, split projectile identities, landed and durability-merged missiles, and HEAP / PIN_CUSHION / CONSUMED outcomes. Invalid/ambiguous results are rejected and trigger authoritative resync when scalar events cannot express full floor/Mob changes.
- **Limits:** no physical two-device play session and no deployed Worker end-to-end test were run. Phase 22 remains the deployed-service preflight; Phase 23 is the user-led physical-device test. The broader multiplayer project remains unfinished.
- **Next whole phase:** Phase 7 — Inventory Actions and Item Economy.

### 2026-10-26 — Phase 5 stable item identity and pickup claims completed

- Audited the latest Phase 5-related code before adding changes. Existing work for partial stack drops, native item mutations and effect ticks was retained rather than duplicated.
- Hardened native `Item`/`Heap` ID format/restore handling, duplicate/split-instance behavior tests, strict complete-snapshot heap/item identity validation, exact item-row/native-bundle matching in `WorldSnapshot`, required protocol fields, and the client-side duplicate claim guard keyed by depth + branch + heap ID + item ID.
- Added server validation requiring stable IDs on every heap and floor item and rejecting duplicate/missing/malformed identity sets before snapshot admission. Pickup and shop claims now share a transaction-backed reservation helper scoped by room (the per-room Durable Object database), depth, branch, heap ID and item ID.
- Migrated older claim tables transactionally to the branch-aware composite primary key. A legacy table without a branch column is copied to branch zero; prior claim rows are preserved.
- First CI run [40400686224](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40400686224) passed backend build/tests but revealed two new headless graphics test failures and one existing native snapshot test fixture missing required stable IDs. The tests/fixtures were corrected without relaxing production validation.
- The preceding implementation/fixture commit `40592960ac1a1ae93fda37b80adadfeb63d96cc0` passed [CI run 40401131992](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40401131992). A final test-only refinement then made the Java duplicate-ID regression use two distinct items with the same declared ID and their own matching native bundles, so the test proves the duplicate-ID rejection path itself.
- Final tested code/test SHA: `fb722732261823ab2d969ac4e5a5b706b0f53308`. Exact-SHA [CI run 40402007522](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40402007522) passed both jobs: backend TypeScript build + 346 mirrored Vitest executions, Android JVM tests and debug APK build.
- No physical-device or deployed Worker end-to-end test was performed. Phase 22 remains the automated/deployed-service gate; Phase 23 remains the user-led physical-device gameplay test.
- **Next phase:** Phase 6 — drops, partial stacks and floor heap reconciliation.

### 2026-10-21 — Synchronized phase state and execution rules

- Current branch head before this documentation refresh: d335e3917d3038bbc9043be6b18cfb9b0abd191c.
- Latest validated snapshot-consistency code: `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`; exact-SHA CI run 39655327420 passed both jobs.
- Workflow run [39557655189](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39557655189) succeeded for that exact gameplay SHA: backend TypeScript build/tests and Android JVM tests/debug APK build both passed.
- Phase 1 automated acceptance is complete, including cross-generation convergence and rollback-after-resize. Phase 2 native combat implementation/automated acceptance is complete. The whole project is not yet finished.
- Next whole phase: Phase 3, native Mob AI and Actor scheduling from one authority.
- No physical two-device run is claimed. Phase 10 must record real device/Worker test evidence.
- Repository tree contained 2,185 entries during this audit. Critical multiplayer code, native engine entry points, protocol, server tests and CI were reviewed; this is not a claim that every character of every file was manually inspected. Each file affected by a future phase must be reviewed with its callers/tests.
- Older dated checkpoints have been removed because they contradicted current verified phase status. Preserve future updates as dated entries, but never leave obsolete “current” instructions at the end of the file.


## 2026-10-21 consistency-audit update — Phase 1 re-verification

- Audit confirmed a contract mismatch: Android's `WorldSnapshot.validateForRestore()` rejects duplicate tile/entity-map positions and requires the native Mob AI/scheduler fields, but the Worker full-snapshot admission function did not consistently enforce the same checks before persisting a `LEVEL_DATA` replacement.
- Updated `server/src/index.ts` to reject duplicate/out-of-range tile and exploration cells, duplicate heap/trap/plant positions, duplicate Mob IDs/positions/stable IDs, duplicate blob classes, malformed native heap/trap/plant values, and incomplete native Mob runtime fields before persistence.
- Added corresponding negative tests in `server/src/index.test.ts` and aligned `protocol/schema.json` so the Mob AI/scheduler fields captured by the native exporter are required in full snapshots.
- Source commits: [1a5d4c5](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/commit/1a5d4c537ee3c2e8b6da88c126310e1499ff42c), [39f7441](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/commit/39f7441b39874988b3b4293defc48f65ec4745cf), and [81ed967](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/commit/81ed967088aedbfc1bcc65773a8cb5dd0774c087).
- Exact-SHA workflow [39654793671](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39654793671) was superseded by subsequent fixes and CI run 39655327420, which passed both jobs on the final Phase 1 code SHA.
- No physical two-device run is claimed. This audit and CI do not replace Phase 10 live-device release verification.


## 2026-10-21 Phase 1 completion verification — consistency fixes green

- Completed the cross-layer audit that exposed Worker/Android disagreement on full native snapshots.
- `server/src/index.ts` now rejects duplicate/out-of-range tile and exploration cells, duplicate Mob local IDs/positions/stable IDs, duplicate heap/trap/plant positions, duplicate blob classes, malformed native object metadata and incomplete full-snapshot Mob runtime state before SQL persistence. Shared validation also requires numeric version/dimensions/depth/branch/seed/entrance/exit and in-bounds entrance/exit cells; it no longer accepts numeric strings for dimensions.
- `server/src/index.test.ts` adds negative tests for these invalid cases. A first CI run exposed a test fixture missing `defenseSkill`; the fixture was corrected rather than weakening validation. Follow-up exact-SHA run is green.
- `protocol/schema.json` now marks the Mob AI/scheduler state required by the full native snapshot as required contract fields.
- Final code SHA: `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`. Exact-SHA CI [39655327420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420) succeeded for both `Backend typecheck and tests` and `Android debug APK compile`.
- Phase 1 is complete for implementation and automated acceptance. No physical two-device session was performed; real-device/network release verification remains under Phase 10.


## 2026-10-21 Phase 2 re-audit — native combat replication

- User correctly asked where Phase 2 was. The roadmap already described Phase 2 as native SPD combat replication, but its status was not tied to the latest branch verification. Re-read the full Phase 2 acceptance scope and the current Java runtime tests, Worker validation tests, native combat protocol definitions, and CI workflow on branch `multiplayer-framework-core-14118577486727081892`.
- Native runtime integration suite contains 28 tests, including publisher-only shared Actor turns; actual native hit/miss/zero-damage/shield-only outcomes; retaliation and attacker post-state; blessed Ankh; delegated kill XP; Mob-to-player and periodic Mob damage; target-owner PvP/Ankh; secondary-Mob effects and stable-ID/full-bundle deltas; authoritative death removal without replica loot; untrusted reactive damage resync; stale-event protection; and cross-client Actor-ID convergence.
- Backend suite contains 107 tests overall, with explicit combat acceptance/rejection cases for HP/damage consistency, forged healing, finite/ranged values, authority ownership, target geometry, stale pre-state, stable identity, buffs/shields, Ankh inventory/HP, replay/collision protection, secondary Mob state, loot and exactly-once persistence.
- `protocol/schema.json` defines native attack, combat outcome, Mob damage, blessed/unblessed Ankh revival, periodic/environment damage, and complete native Mob/level snapshot contracts.
- Current branch head at re-audit: `0a88887fa01bed79bc317f28d73692c5192b78da`. [CI run 39656587836](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39656587836) passed both required jobs: Backend typecheck and tests; Android debug APK compile (including JVM tests).
- Conclusion: Phase 2 already had its required implementation and automated acceptance; no duplicate implementation was added merely to create activity. Its phase status and verification evidence are now explicit and current. The physical two-device test is intentionally not claimed and remains a Phase 10 release gate.
- At this historical Phase 2 re-audit, Phase 3 was next. Its completion and the current next phase (Phase 4) are recorded above. Keep phase numbering fixed: Phase 1 = snapshots/restoration; Phase 2 = native combat; Phase 3 = Mob AI/Actor scheduler.

## 2026-10-22 Phase 4 completion verification — native movement and floor/world interactions

- Tested code SHA: `c0c231a501bb2996f261e7e9e4e5d66e4136d70b`. Exact-SHA GitHub Actions [run 39850368287](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39850368287) completed successfully: backend TypeScript build and Vitest passed, Android JVM tests and debug APK compilation passed.
- Fixed the native pit-fall gap end-to-end. SPD calls `Chasm.heroFall()` before entering a pit cell, so it cannot be represented as an ordinary MOVE. The publisher now submits a validated FALL intent; peers replay the native Chasm/InterlevelScene path without emitting a duplicate intent; the server admits a complete destination snapshot only if the Hero landing is safe.
- Multiplayer `Level.fallCell()` now selects the same safe destination cell from the generated destination seed and shared source Hero cell. The server requires that landing to be passable, non-solid, non-pit, and free of traps/Mobs; every connected living peer must report the same landing, depth, branch and seed before the atomic commit.
- Added a strict single-transition admission gate and a dedicated test for pending transitions, dead initiators, and missing active publisher. Existing regular stair validation continues independently of FALL-only terrain fields.
- Verified server suite: 242 successful Vitest executions across TypeScript plus the generated JavaScript counterpart (121 mirrored source cases). Verified Android suite: the JVM tests and debug APK compile passed; `NativeCombatRuntimeIntegrationTest` has 37 methods after the deterministic safe-fall regression.
- Existing action-bound native mutation checks remain in place for movement, doors and keys, chest opening, mining, barricades/destructible terrain, secret interactions, wells, plants, traps and eligible NPC interactions. Branch-zero support is explicit; unsupported branches are rejected rather than locally diverging.
- Limit: no physical two-device session or deployed Worker end-to-end test was run here. Keep the live transition/door/reconnect matrix as a Phase 10 release gate. Phase 4 is complete for implementation and automated acceptance; this is not a claim that final release verification is complete.

### 2026-10-28 — Resumed Phase 6 and verified current branch state

- Re-read `GPT.md`, the authoritative Phase 6 scope, the drop/partial-stack/projectile implementation and its Worker/Android tests. The live branch was already beyond the earlier saved checkpoint: Phase 6 was marked complete on `859be3d6b1aea3b3fe13802fe9298d2344162edc`, and later commits had started Phase 7 inventory-economy work.
- Verified branch HEAD `99d4d6e4fdf4aab7487f68b7b13321f1a4e81ea5` and its exact-HEAD workflow [40515866931](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40515866931). Backend TypeScript build passed, 380 Vitest executions passed across mirrored TS/JS files (not 380 unique source scenarios), and Android JVM tests/debug APK compilation passed (`BUILD SUCCESSFUL`).
- Confirmed the current source still has the Phase 6 stable identity and heap-delta validation, the full/partial DROP checks, and the deferred native projectile-impact path for HEAP / PinCushion / consumed outcomes. No duplicate Phase 6 implementation was added because the existing phase is already complete and its regressions pass on the later branch tip.
- No deployed Worker end-to-end test or physical-device match was run. Those remain Phase 22 and Phase 23 respectively. Phase 7 is the next phase and already has partial code on the branch, but stays open until its complete scope is audited and accepted.


### 2026-10-28 — Phase 6 resumption and latest-head CI recovery

- The actual branch had already completed Phase 6 for implementation and automated acceptance. No duplicate DROP/heap/projectile implementation was added. Its code and regression coverage remain in the current tip.
- Repaired `MultiplayerActionDispatcher.java` after CI identified an invalidly escaped JSON literal for native mining's `sourceTerrain` field in commit `3ce9ece02165a0aed8d4097404849930fcb2609c`. Fix commit: `1e9087d8ec02f04879853fc10c2d6748070f1fe1`.
- Exact-HEAD workflow [40729427066](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40729427066) passed both Backend typecheck/tests and Android JVM tests/debug APK compile. No deployed Worker or physical-device test was performed.
- Phase 7 remains open. The next task is a full inventory-action/economy audit against every Phase 7 work item and acceptance criterion, not another Phase 6 implementation pass.


### 2026-10-29 — Phase 6 continuation audit and exact-HEAD regression recovery

- Re-read the current branch’s operating notes and Phase 6 scope, then traced the existing native DROP, stable-heap reconciliation, and missile impact paths across Java, protocol/server validation and regression tests.
- Confirmed Phase 6 was already implemented and met automated acceptance on this branch; no duplicate implementation was added. Existing coverage checks full/partial drops, split/full ID behavior, stack merges, quickslots, shared-cell floor items, replay/ambiguous mutation rejection, and missile HEAP / PIN_CUSHION / CONSUMED outcomes.
- The latest prior HEAD had two mirrored failures in Phase 7’s mining-buff regression. Fixed the argument boundary in `server/src/index.ts`: the unchanged-buff validator now receives the original serialized JSON values rather than parsed objects. Commit: `9c2bf9c520a7f18067a331e14461ff2eefb9b8a6`.
- Exact-HEAD CI [40909964645](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40909964645) passed backend TypeScript build and tests plus Android JVM tests/debug APK compile. Both mirrored backend test files passed 203 tests each; Android ended with `BUILD SUCCESSFUL in 54s`.
- Phase 7 remains open. No deployed Worker end-to-end test or physical-device match was performed; these remain Phase 22 and Phase 23.



### 2026-10-29 — Phase 7 inventory action-cost binding and audited scope

- Added a server-side acceptance check tying the trusted native Hero cooldown delta to the same action cost recorded in the accepted world-time transaction, restricted to native-mutation-lock actions. Added positive/negative unit regressions.
- Code commit [3291bfb](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/commit/3291bfbca20d540aeab8b323c93d2633c473ef4e) passed exact-HEAD workflow [40927978622](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40927978622): backend build/tests and Android JVM tests/debug APK compilation all succeeded. Vitest reported 205 tests in each mirrored TypeScript/JavaScript output (410 executions, not 410 unique scenarios).
- Phase 7 stays **OPEN**: item-action coverage is not yet complete; scroll `READ`, wand `ZAP`, and Shopkeeper buyback remain fail-closed. Continue the end-to-end audit against every Phase 7 acceptance criterion. No deployed Worker or physical two-device verification was performed; Phase 22 and Phase 23 stay open.


### 2026-10-29 — Phase 7 native consumable clock reconciliation

- Audited the original native scheduling contract. `Actor.storeInBundle` includes `Hero.time`, while native item consumption advances Hero time/cooldown. Server validation now permits the native combat-bundle time change only when it matches the trusted-to-reported cooldown delta, and timed `Haste`, `Invisibility`, and `Levitation` buff expiration times must match their remaining cooldown against the same actor clock.
- Positive/negative tests now cover native clock advancement, mismatched cooldown/time, missing clock data, forged timed-buff schedules, and overlong effects. Intermediate CI [40928973468](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40928973468) exposed a missing schedule check in a new negative test; follow-up commit [e4f57ad](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/commit/e4f57ad0d65f9857a346a67879db6182631897d2) implemented the check. Exact-HEAD CI [40929166097](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40929166097) then passed both backend and Android jobs.
- Backend tests: 206 tests in each mirrored TypeScript/JavaScript output (412 reported executions, not 412 unique cases); Android JVM tests and debug APK compilation succeeded. Phase 7 remains **OPEN**: native scroll `READ`, wand `ZAP`, and Shopkeeper buyback are still fail-closed, and remaining item-action/economy acceptance criteria have not all been completed. No deployed Worker or physical two-device validation was run; Phase 22 and Phase 23 remain open.


### 2026-10-30 — Phase 7 completed

- Completed all Phase 7 work items and acceptance criteria. Enabled actions use original native SPD results; server validation binds trusted pre-state, action cost, item identity, inventory/economy/quickslot changes, floor deltas and replay/claim state. Unsupported or ambiguous effects fail closed with visible rejection/resync.
- Final side-effect audit closed Ring identification, unsafe potion side effects, LostBackpack restoration and tipped-dart merge-generated extras through client preflight, Worker validation and positive/negative regressions.
- Exact tested gameplay SHA `744b78cebfae17609dd2b7d43e9d19bd42774056`; exact-HEAD CI [41112954455](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41112954455): schema valid, backend build and 456 tests passed, Android JVM tests and APK compile passed.
- Phase 7 is complete for implementation and automated acceptance. Phase 8 is next. No deployed Worker or physical-device test was performed; Phases 22 and 23 remain open.


## Non-gameplay Source Refactor — Three Stages (2026-11-08)

This is a separate source-organization effort. It does not create, renumber, close, or change any of the 23 gameplay phases above.

### User-preservation contract

- Every original top-level implementation element in `server/src/index.ts` must be moved intact to its new owner or remain in the entry file until its scheduled stage. Do not drop validators, helpers, comments, branches, storage operations, event paths, or Worker behavior.
- Moves may add the exports/imports required for module boundaries, but must not weaken, replace, simplify, stub, duplicate, or silently remove existing behavior.
- `index.ts` remains the official Worker/Durable Object module entry and compatibility facade. Preserve the historical public exports unless a future explicit decision authorizes a migration.
- `Hero.java`, `Mob.java`, and `WorldSnapshot.java` are explicitly out of scope for splitting and must remain unchanged.
- Inspect all affected server tests, Java/client callers, protocol/schema definitions, Wrangler settings, build configuration, and docs after each move. Java changes are only justified by a demonstrated cross-layer contract impact.

### Stage 1 — protocol types, pure validators and deterministic helpers

Move the original type/helper/validator declarations and `SeededRNG` into focused `protocol/`, `validators/`, and `util/` modules. Keep the `MatchRoom` implementation in its single class module and the Worker default handler in its own router module; preserve every original named export through `index.ts` so current tests and consumers do not need import-path changes. Do not change gameplay or wire behavior.

**State:** complete for Stage 1 extraction and automated acceptance. Exact-HEAD source commit `4119263d9cc4dd5b230c551897b37dc4391417cf`; [CI run 42479978278](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42479978278) passed backend TypeScript build/tests and Android JVM tests/debug APK compile.

### Stage 2 — MatchRoom decomposition

Extract the Durable Object's storage/repository operations, lifecycle/snapshot helpers, and protocol/action handlers into cohesive modules. Keep one authoritative MatchRoom class export and preserve the Cloudflare binding name `MATCH_ROOM`, class name `MatchRoom`, existing migration history, SQL behavior, WebSocket attachment/session semantics, sequencing, replay protection, and event payloads. Establish explicit context interfaces instead of copying state or introducing parallel owners.

**State:** complete for source extraction and automated acceptance. Verified source SHA `237577f1e8c68a3f052b36fcac64cd7efc07918d`; [exact-HEAD CI run 42483052104](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42483052104) passed Backend typecheck/tests and Android JVM tests/debug APK compile. The root Worker entry remains stable, and the final named Durable Object export remains `MatchRoom`.

### Stage 3 — Worker entry, integration and parity audit

- Moved the original default Worker request handler intact into `server/src/worker.ts`; `server/src/index.ts` remains the unchanged Wrangler `main` and now re-exports the default handler alongside the historical named API and `MatchRoom`.
- Added `server/src/entrypoint.test.ts` for room-code resolution, exact Request forwarding, `DEFAULT_ROOM` fallback, the non-room information response and the root `MatchRoom` export.
- Reconciled all 200 original pre-`MatchRoom` top-level declarations against their 15 destination modules using normalized declaration-text comparisons: 200/200 matched, with no body-text differences. Verified all 118 original validator/protocol/helper exports and the named `MatchRoom` export remain available (119 named exports total).
- Verified the single `MatchRoom` class definition and the seven-module shared-instance inheritance chain; checked the root Worker route, Wrangler `main`, `MATCH_ROOM` binding, class name and `v1` SQLite migration.
- Confirmed `protocol/schema.json` and the protected Java files `Hero.java`, `Mob.java`, and `WorldSnapshot.java` are unchanged. Existing validator tests continue to import `./index`.
- **Exact-HEAD acceptance:** [GitHub Actions run 42486485451](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42486485451) passed on `a513327caf7e500d8416befae8c04a984a4bbc18`: Backend typecheck/build/full tests and Android JVM/debug-APK jobs both succeeded.
- **State:** Stage 3 is complete for implementation, source parity and automated acceptance. This is not live Worker deployment or physical-device verification.

### Stage completion gate

A stage is complete only when all moved source is accounted for, no original behavior has been omitted, all dependent files/docs are updated, backend build/tests and required Android CI pass at the exact final commit, and the resulting module tree/import graph has been inspected. A failed check keeps the current stage open.

## Latest implementation checkpoint — Phase 17

- **17-A:** accepted; authoritative room lifecycle, readiness and publisher recovery rules.
- **17-B:** implementation and automated acceptance are complete; Backend 408/408, Durable Object SQLite 18/18, Android JVM 246/246 and exact-head CI 3/3 passed on `e1971328767f55ea4b923e3539827fa7885c6c1d` ([run 44931950879](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44931950879)). See [`PHASE17_B_PLAYER_LIFE_AND_MATCH_END.md`](docs/multiplayer/PHASE17_B_PLAYER_LIFE_AND_MATCH_END.md).
- **17-B acceptance boundary:** automated validation only. Real-device, emulator, ADB, Bluetooth pairing and cross-device gameplay checks remain deferred until after Phase 22.
- **Next after Phase 17:** Phase 17 is closed for implementation and automated acceptance. Do not start the next phase until explicitly requested. UI completeness remains assigned to Phases 20–21.

### 2026-11-26 - Phase 21-B UI capability follow-up (PARTIAL; parent remains OPEN)
- Follow-up code commit: db5daa76e6a6b2fa2750a37729c13573fd474d94 (parent b9f6d4f9f335fb4648b0277d4944704b8950a028), local/unpushed on multiplayer-framework-core-14118577486727081892.
- Exposed the current Internet mode/lobby features and clarified the transport boundary. LAN now shows/copies host addresses and uses a shared compact copy/start row. Bluetooth selection explicitly shows a Change device action. Status panel and spacing were tightened for wrapped messages and landscape.
- Local automated acceptance: Gradle BUILD SUCCESSFUL; 300 Core tests / 30 reports / 0 failures/errors/skips; resources 181 EN/AR keys with exact parity; APK 37,086,606 bytes, SHA-256 A230FA296BA40B85AFCF6E5014D63F8DD59EC213C5961917D672C4770FCD07F1.
- Latest rendered acceptance was blocked by ADB unavailability; S9 192.168.137.23:5555 timed out and Pixel_7_Pro package manager did not boot. Do not close Phase 21-B or parent Phase 21 from this local build. No exact-head CI, physical LAN/Bluetooth or two-device match is claimed.
- Remaining Phase 21-B: latest UI rendered on S9/AVD, English rendering, tablet, accessibility/focus/touch audit, full lobby reconnect/leave/cancel path and relevant server-backed exit/rejoin checks. Phase 20 remains OPEN; LAN/Bluetooth room authority remains outside this UI-only follow-up.


### 2026-11-26 - Phase 21-B pending room-entry guard and contract-test follow-up (PARTIAL)
- Local code/test commit: 15a40b6265c703ab655026c8d290db0a4d2e2c2b; branch remains multiplayer-framework-core-14118577486727081892; no push or hosted exact-head CI.
- Added synchronized CREATE/JOIN idempotency guard and host/guest regressions, resource-bundle/source-reference contract tests, and a wider 10-point geometry matrix.
- Latest full local evidence: Gradle BUILD SUCCESSFUL, 58 actionable tasks (2 executed, 56 up-to-date); 31 XML reports / 302 Core tests / 0 failures/errors/skips; EN/AR 181-key parity; APK 37,086,479 bytes, SHA-256 334F01F021957A18B40DB56E8E17F77E50D51A5AEAEA9043898763345507518B.
- No current-revision device/emulator rendering, live Worker room, LAN/Bluetooth pairing or physical two-device match was performed. Phase 21-B and parent Phase 21 remain OPEN; Phase 20 remains OPEN and LAN/Bluetooth remain transport-only.
## 2026-12-01 - Batch 4 continuation: local peer-authentication wire codec

A strict LocalRoomPeerAuthenticationProtocol codec now exists above the current LAN transport seam. It carries the host-generated connection-bound challenge, a one-use invitation HMAC proof (never the ticket), a host-authenticated acceptance containing the authority-assigned guest ID, and signed guest-to-host authority command frames. LANTransport allows the corresponding client proof/command messages and host challenge/acceptance messages through the existing TCP framing; localhost TCP tests exercise all four message types.

The codec verifies that the actual host socket ID matches the challenge/Session, keeps the transport HELLO label separate from the authority identity, validates exact bounded JSON payloads and verifies HMACs before yielding inner commands. It does not encrypt traffic.

Still open: production PeerListener adapter and connection-to-Session map; SetupScene host/guest bootstrap and render-thread dispatch; raw unauthenticated gameplay command rejection; authenticated host-to-guest Delivery/event frames; invitation distribution; guest ID rebinding; RemoteHero materialization; native leave/publisher transactions; actual two-client match. LAN/Bluetooth are not playable from this slice. Batch 4 and Phases 15/20 remain OPEN.

Verification: forced Core suite 346/346, 37 reports, zero failure/error/skip; Android assembleDebug successful (46 tasks, 5 executed). APK 37,145,027 bytes, SHA-256 193FCFDDC5711ECEFEE1B0A183234DBA637041E876CD5B1D2FE57309D4470ACE. No emulator, ADB, physical-device, deployment or live LAN test.
## 2026-12-01 - Batch 4 continuation: host LAN PeerListener adapter

A host-side LANLocalRoomAuthorityPeerListener now binds each accepted LAN socket to one challenge and, after successful proof, one LocalRoomAuthority.Session. Its map is render-thread confined. It marshals connect/message/disconnect callbacks off the ClientHandler workers through the SPD render queue, handles only authenticated frames after proof validation, and rejects legacy raw gameplay messages before authority handling. It closes only the offending socket and revokes its Session on malformed proof, unsigned gameplay, bad HMAC, identity mismatch or adapter shutdown.

LANTransport.disconnectPeerConnectionId removes a selected socket from the routable peer map before closing it. LocalRoomAuthority prevents duplicate pending challenges on one socket and supports exact pending-challenge cancellation.

This is not a playable connection path yet: MultiplayerSetupScene and MultiplayerManager do not install the adapter. Invitation distribution, guest-side Session/key storage and signed command production, host-to-guest authenticated Delivery/event messages, Delivery routing, RemoteHero materialization, transactional leave/publisher handoff and full host/guest lifecycle remain open. The EventHandler receives authority results but this slice does not transmit their Deliveries.

Verification: forced Core suite 352/352, 38 reports, no failures/errors/skips; adapter tests 6/6, LANTransportTest 13/13, LocalRoomAuthorityTest 15/15, LocalRoomPeerAuthenticationProtocolTest 3/3. Android assembleDebug successful (46 tasks, 7 executed). APK 37,148,535 bytes, SHA-256 CAF923B6CDEB3BE3F16F14A31882AD040826F1DE6FB8241EC57C9B24F1C14F86. No emulator/ADB/device/deployment/live multiplayer test.

### LAN authenticated Delivery routing (in progress)

- [x] Guest client session challenge/proof/acceptance and signed command codec.
- [x] Authenticated host-to-guest delivery envelope with exact recipient binding.
- [x] Host adapter resolves authority delivery recipients to live sessions and their exact TCP sockets; local host output is exposed separately.
- [x] Regression coverage for member-only routing and cross-recipient replay rejection.
- [ ] Wire host authority creation/invitation lifecycle and guest ticket entry into `MultiplayerSetupScene`.
- [ ] Integrate the guest session and local-host delivery callback into `MultiplayerManager` and route all authoritative gameplay frames through the authenticated channel.
- [ ] Run full Core tests and Android build after the integration batch; no emulator/device tests before Phase22.

## 2026-12-01 - Batch 4 host command delivery bridge and ACK isolation

Host-originated LocalRoomAuthorityCommandPort callbacks can now pass each Delivery through the
public game-thread-only routeAuthorityDelivery method. The event handler is required to consume
host-addressed messages; a default no-op is no longer allowed. The same internal recipient/session
lookup, HMAC envelope and exact socket ID are used for both local-host and peer-originated commands.

The routing regression now places both guests in the room, then checks that guest B receives its
correlated JOIN ACK while guest A receives only its own direct responses plus shared room updates.

## 2026-12-01 - MultiplayerManager LAN guest authentication bridge

MultiplayerManager now handles LAN guest authentication control frames directly on its
render-thread message path. The expected host identity is taken from the completed LAN client
handshake, invitation proof is sent without exposing the ticket, and verified acceptance adopts
the authority-assigned player ID while preserving the original transport HELLO identity.

The guest command port wraps CREATE/JOIN/READY/MATCH_START/LEAVE only. Manager delivery ingress
verifies the host, recipient and HMAC before passing the inner message to MessageRouter; raw
unauthenticated room/game frames are rejected. Host bootstrap, invite-code UI, and gameplay
message handling remain open.

## 2026-12-01 - Verified LAN delivery dispatch correction

The first guest Manager integration test caught a routing bug where an authenticated inner
delivery re-entered the raw-frame rejection guard. A narrowly scoped verified-delivery dispatch
flag now bypasses only that guard during the recursive Manager processing path and is restored
in a finally block. The regression uses a real authority-generated JOIN ACK and correct pre-world
publisher fixtures.

## 2026-12-01 - Headless Manager delivery regression

The authenticated Manager ingress test verifies the signed SESSION_REPLACED teardown path so
the test does not depend on Gdx.app / MessageRouter's render-thread scheduler in a headless JVM.
The production behavior for ordinary verified room notifications still routes through
MessageRouter on the live render thread.

## 2026-12-01 - LAN Manager host bootstrap preparation seam

MultiplayerManager now exposes an explicit preparation step that creates the local authority and
installs LANLocalRoomAuthorityPeerListener before the LAN TCP server starts. A second step runs
after LAN_HOST connects locally, pins the native seed, installs the host command port and requests
CREATE_ROOM. A fresh one-use invitation ticket can be generated only by the active room owner.
Teardown and setup-abort paths clear the prepared listener/authority.

The new focused bootstrap regression covers pre-server listener installation, duplicate
preparation and rejection of an unprepared LAN host. This is still a Manager-level integration
seam: MultiplayerSetupScene has not been connected to it, LAN remains transport-test-only in the
UI, and authenticated in-match gameplay framing/host processing is not implemented. Do not enable
LAN as a playable match until those remaining pieces have tests.

### Verification - Manager local LAN host bootstrap seam (2026-12-01)

- Full forced Core rerun: BUILD SUCCESSFUL; 41 JUnit XML reports, 362 tests, 0 failures, 0 errors, 0 skipped.
- MultiplayerManagerLocalLanHostBootstrapTest: 3/3; validates listener installation before server startup, duplicate-preparation rejection, and fail-closed LAN host startup without a prepared adapter.
- MultiplayerManagerLocalLanAuthenticationTest: 4/4; LAN guest proof/acceptance, authority-assigned identity, signed JOIN, delivery verification, unexpected-host and raw-message rejection.
- LANLocalRoomAuthorityPeerListenerTest: 7/7; host peer authentication and exact-recipient delivery routing.
- LocalRoomPeerAuthenticationProtocolTest: 4/4; challenge/proof/acceptance, signed commands and recipient-bound signed deliveries.
- LANTransportTest: 13/13; socket-level peer lifecycle and exact-connection control.
- LocalRoomAuthorityTest: 15/15.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (7 executed, 39 up-to-date).
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,153,880 bytes; SHA-256 7F323EF7A25F4880109D44CC0B1880652D84C4A78EE170262F20E6E9E349555D.
- Build/test-only evidence. No emulator, ADB, physical-device, live LAN match, Worker deployment or hosted smoke test.
- SetupScene still uses the LAN transport probe path. No playable LAN claim: invitation input/copy UI and authenticated in-match gameplay command/event processing remain OPEN.


### 2026-12-02 - Batch 4 LAN host/join and invitation UI (PARTIAL; not playable)

- Connected MultiplayerSetupScene to the Manager host bootstrap. The host authority and LANLocalRoomAuthorityPeerListener are prepared before LANTransport.startServer; LAN_HOST then activates the pinned native seed, host command port and CREATE_ROOM. Setup abort/failure paths clear the prepared listener.
- Connected guest setup to the one-use invitation ticket and authenticated guest handshake. LanRoomInvitation serializes up to eight host IPv4 endpoints plus the ticket; paste validation is strict and guests can choose the endpoint belonging to their local Wi-Fi/hotspot.
- The host can copy a fresh invitation from the LAN lobby. LAN lobby controls are truthful and limited to copy/leave; match start is visibly disabled. Guest lobby does not expose Ready. Both roles are explicitly reset to COOP_DUNGEON. This is required because SPDNativeRoomAuthorityPort supports Co-op only and a prior Internet PvP/Deathmatch mode must not leak into a local LAN session.
- The reason match start remains blocked is architectural, not cosmetic: ACTION and LEVEL_DATA still use raw activeTransport.send paths, while LAN peer ingress requires ROOM_AUTHENTICATED_FRAME and the authority currently owns room lifecycle, not Native gameplay transactions. No authenticated Native gameplay event path has been implemented.
- Automated verification: full forced Core suite 370/370 across 42 JUnit XML reports, zero failures/errors/skips. Android :android:assembleDebug PASS (46 actionable tasks, 9 executed). APK 37,157,576 bytes; SHA-256 03F99E6B232D6DCF3ABAA4C4B819EEF4EBACC9E0D58CCECB4F3079622A22EFD4.
- No emulator/ADB, physical device, real two-client LAN session, Worker deployment, hosted smoke or exact-head CI is claimed.
- Phase 15, Phase 20 and Batch 4 remain OPEN. Next bounded work is a dedicated authenticated Native gameplay transaction/event bridge, including recipient-bound ACTION/EVENT_BATCH/LEVEL_DATA handling, guest RemoteHero/snapshot integration, publisher continuity and transactional leave/disconnect before enabling Start.


### 2026-12-02 - Fail-closed legacy gameplay transport gate (GitHub-side; verification pending)

- Added an explicit MultiplayerManager.canSendLegacyGameplayTransportMessage gate that allows the old ACTION/LEVEL_READY/RESYNC/LEVEL_DATA/RECONNECT channel only for active INTERNET sessions. Raw Native gameplay transport frames are blocked for both LAN and Bluetooth from session start, including the pre-authentication gap.
- Room lifecycle messages continue through RoomAuthorityCommandPort; the separate one-time ROOM_AUTH_RESPONSE proof is retained.
- Regression coverage now checks that LAN ACTION/RESYNC attempts are suppressed before authentication and that ACTION, LEVEL_READY, LEVEL_DATA, RESYNC, publisher rebase and RECONNECT attempts emit no raw transport frames after guest authentication.
- GitHub commits: 6e60b4a50f3eb9c36ae4923e5f52acfa284d77c8 (initial gate/test) and 34ad35e4dc60fb2c931fb4da2b48bb3fd4eaabad (Internet-only pre-auth-safe policy and docs).
- **LOCAL VERIFICATION PENDING:** WebGPT terminal calls currently fail internally, so no Gradle tests, Android build or device validation was run for these commits. Parent commit 6ecfe033 previously passed 370/370 Core tests and Android Debug build; that evidence does not cover this follow-up.
- Pull the branch on the local workstation, run focused LAN tests, full Core tests and Android assembleDebug, and record exact results before accepting this slice. Phases 15/20/21 and Batch 4 remain OPEN; do not enable LAN match start.

## ACTIVE CONTINUATION CHECKPOINT - 2026-12-02 (LEGACY GAMEPLAY GATE VALIDATED)

- Branch: multiplayer-framework-core-14118577486727081892; starting remote commit was
  ac1b33444caa2ab4eb0c5e9bce90f8af1b115b05.
- Local worktree was fast-forwarded from 6ecfe033 to ac1b334; the user-preserved untracked
  docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ paths were
  left untouched.
- The first full validation exposed that a strict getTransportType() == INTERNET gate also
  suppressed legacy test doubles labelled TEST. Fixed this with a fail-closed default
  NetworkTransport.supportsLegacyGameplayFrames() capability. Only Internet opts in by default;
  test doubles explicitly opt in, while LAN/Bluetooth/unknown production types remain denied.
- Full forced Core suite: 370 tests / 42 XML reports / 0 failures / 0 errors / 0 skipped.
- Android Debug build: BUILD SUCCESSFUL, 46 actionable tasks (7 executed, 39 up-to-date).
  APK android/build/outputs/apk/debug/android-debug.apk, 37,157,831 bytes, SHA-256
  3205810AA48436586832D289F66B0A863FC582390C446F31E384C7400DA62F10.
- Android SDK was passed to the build process temporarily from
  C:/Users/Magd/AppData/Local/Android/Sdk; no local.properties file or permanent
  environment change was introduced. git diff --check passed.
- No emulator/ADB, physical-device, real two-client LAN, Worker deployment or hosted smoke test.
  Authenticated Native gameplay framing, RemoteHero materialization, snapshot/publisher continuity
  and transactional leave/handoff remain open. Phase 15, Phase 20, Phase 21 and Batch 4 remain OPEN.
- WebGPT token 1acd4a47-af0d-46c1-860c-a3cf8b73bb16 is RUNNING/open. Do not submit or close it.

### 2026-12-02 - Batch 4 authenticated HeroClass lobby projection (PARTIAL; not playable)

- Added local-LAN HERO_SELECT to the authenticated room command protocol, membership gate and
  LocalRoomAuthority. The game build knows six HeroClass values; the current LAN HERO_SELECT and
  Native READY allowlist supports WARRIOR, MAGE, ROGUE, HUNTRESS and DUELIST only. CLERIC is
  recognized as a known roster value but remains unsupported by LAN selection/READY until its
  Native proof contract is implemented.
- A selection is bound to the authenticated principal. A changed class revokes that member's stale
  READY proof, clears only that member's old combat values and emits ROOM_STATE. No Native actor,
  spawn position, world event or sequence tick is fabricated.
- MultiplayerManager waits for the signed authoritative ROOM_STATE before confirming the class and
  permits only one outstanding HERO_SELECT request. HeroSelectScene keeps the prior local class if
  a competing selection is not accepted, and does not start a LAN dungeon after confirmation.
- Full Core verification: 373 tests across 42 JUnit XML reports, zero failures/errors/skips.
  Focused: LocalRoomAuthorityTest 16/16, MultiplayerManagerLocalLanAuthenticationTest 5/5,
  RoomAuthorityContractParityTest 4/4.
- Android assembleDebug PASS; 46 actionable tasks (5 executed, 41 up-to-date). APK
  37,161,975 bytes; SHA-256
  6B6F5176F25EDE300198AA9C66A74A8DE3BEBC7465AC75421A0D91FFE44C8F90.
- No emulator, ADB, physical-device, two-client LAN, Worker deployment or hosted smoke test.
  Batch 4 and Phases 15/20/21 remain OPEN.
- Next: authenticated Native gameplay transactions and ordered EVENT_BATCH/snapshot delivery,
  guest RemoteHero materialization, publisher continuity, then transactional leave/disconnect.
  Only after those paths have direct tests and two-client validation may LAN Start be reconsidered.

### 2026-12-02 - Batch 4 authenticated LAN gameplay boundary fence (LOCAL; gameplay still blocked)

- Kept the LocalRoomAuthority client-command allowlist limited to authenticated room lifecycle operations. Added an explicit protocol comment: legacy ACTION, LEVEL_DATA and LEVEL_READY frames are not Native transactions, and EVENT_BATCH/SNAPSHOT are authority output only.
- Added an authenticated guest regression across ACTION, LEVEL_DATA, LEVEL_READY, RESYNC, RECONNECT, COMBAT_REQUEST, EVENT_BATCH, SNAPSHOT, ACTION_ACCEPTED and LEVEL_PUBLISHER_CHANGED. Each is rejected with a direct `UNSUPPORTED_ROOM_OPERATION`; the Native world sequence remains unchanged. Contract parity tests distinguish client-command permissions from authority-delivery permissions.
- Full forced Core suite: BUILD SUCCESSFUL; 42 JUnit XML reports, 375 tests, 0 failures, 0 errors, 0 skipped. Relevant suites: LocalRoomAuthorityTest 17/17, MultiplayerManagerLocalLanAuthenticationTest 5/5, RoomAuthorityContractParityTest 5/5.
- Android `:android:assembleDebug`: BUILD SUCCESSFUL; 46 actionable tasks (5 executed, 41 up-to-date). APK 37,161,978 bytes; SHA-256 `66F1185F0B27D48B6566C48A4805B67E1D865F4A600C263506BDFA50F151B3C4`.
- The authenticated recipient-bound delivery wrapper is not itself a Native gameplay transaction. No guest ACTION commit, EVENT_BATCH simulation, snapshot restore or RemoteHero instantiation was enabled. LAN Start remains blocked; no emulator/ADB, physical-device, two-client LAN or deployment test was run.
- Next: implement a validated Native gameplay command/commit on the real render thread, generate events only from committed world mutations, enforce contiguous event sequencing, apply snapshots and materialize RemoteHero, then cover publisher handoff/leave/disconnect. Keep `EmbeddedMatchAuthority` out of this production path.

## 2026-12-02 - Batch 4 Native local action fence and lobby leave cleanup (verified; LAN gameplay blocked)

- Hardened the Native Hero.act() entry: when an active Local LAN session reaches the legacy dispatcher without an authenticated Native gameplay-commit bridge, the action is rejected before the Native movement/combat/interact handler runs. Rejected or unmapped Native multiplayer actions now stop the current Hero.act() dispatch rather than clearing the action and continuing into a local-only mutation. The Internet legacy route remains selected by the existing transport capability gate.
- Added a regression for the fail-closed Local LAN action policy.
- Unified recipient-side PLAYER_LEFT cleanup and authority-side lobby LEAVE through MessageRouter.removeRemotePlayerReplica. It detaches the exact RemoteHero Actor, Buff actors, mob target references, sprite/render object, player-to-hero mapping and replica reference; repeated cleanup is safe.
- SPDNativeRoomAuthorityPort.commitPlayerLeave now supports only this no-world-tick lobby cleanup for a non-publisher peer. It rejects in-match leave and rejects publisher leave until an ordered publisher handoff can be committed. No Native world sequence or fake event is produced.
- Focused reports: NativeItemNpcInteractionPolicyTest 6/6; NativeCombatRuntimeIntegrationTest 92/92; LocalRoomAuthorityTest 17/17; MultiplayerManagerLocalLanAuthenticationTest 5/5; RoomAuthorityContractParityTest 5/5.
- Full forced Core suite: BUILD SUCCESSFUL; 42 JUnit XML reports, 377 tests, 0 failures, 0 errors, 0 skipped.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (8 executed, 38 up-to-date). APK 37,162,255 bytes; SHA-256 88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02.
- git diff --check: PASS. No emulator/ADB install, physical-device or real two-client LAN test was run.
- This does not close Batch 4: authenticated guest Native action commits, real Native event generation and recipient-bound ordered EVENT_BATCH, guest snapshot restore/RemoteHero materialization, publisher rebase/handoff, in-match leave/disconnect and two-client convergence remain open. LAN match Start must remain disabled. Batch 5 (Bluetooth) is gated on Batch 4 acceptance.

- Additional Native bootstrap blocker confirmed during source review: JOIN_ROOM intentionally publishes only authenticated ROOM_STATE plus any available Native snapshot; it does not invent a PLAYER_JOINED event or spawn. ROOM_STATE contains the roster class/readiness projection, not a guest Native Hero state. SPDNativeRoomAuthorityPort.validateReadyProof, canStartMatch and buildCurrentSnapshotMessage all require resolveHero(playerId) to return a valid materialized Hero for each member. Without a remote hero this blocks ready proof/full snapshot; without an initial world/validated hero bootstrap the remote hero cannot safely be materialized. Solve the ordering with an authenticated, bounded and validated guest-state bootstrap; never trust raw client bundles or bypass Native validation.


## 2026-12-02 - Follow-up revalidation including lobby-leave authority contract test

- Added and executed LocalRoomAuthorityTest.lobbyGuestLeaveUsesNativeCleanupWithoutWorldTickOrEvent: 18/18.
- Normal full Core test invocation :core:test --no-daemon --console=plain --max-workers=1: BUILD SUCCESSFUL; 42 JUnit XML reports, 378 tests, 0 failures, 0 errors, 0 skipped.
- A separate forced --rerun-tasks attempt failed before test execution in :core:compileTestJava with widespread missing-symbol errors for main classes. The ordinary Gradle invocation then passed using the compiled main/test outputs. Record this forced-recompile issue as an outstanding Gradle clean-rebuild/classpath verification item; it was not a test assertion failure.
- The follow-up changes only a Core test. The Android Debug APK and SHA-256 above still correspond to the latest production-code changes; no production sources changed after that APK build.

### 2026-12-02 - Batch 4 lobby LEAVE authority contract regression (PARTIAL; Batch 4 remains OPEN)

- Added `LocalRoomAuthorityTest.lobbyGuestLeaveUsesNativeCleanupWithoutWorldTickOrEvent`: an explicit non-publisher lobby LEAVE invokes the Native port exactly once, removes the room member, emits `PLAYER_LEFT` to remaining members, creates no `EVENT_BATCH`, and leaves the Native world sequence unchanged. The authenticated transport session remains available for idempotent replay without repeating cleanup.
- Focused `LocalRoomAuthorityTest`: 18/18 passed. Full test output: 42 JUnit XML reports / 378 cases / 0 failed / 0 errors / 0 skipped. Gradle reported `NoSuchFileException` while finalizing its transient in-progress binary after XML creation; a follow-up invocation failed before test start on a local FileLockContentionHandler `BindException`. Do not label that aggregate Gradle task `BUILD SUCCESSFUL`; the JUnit case reports themselves are clean.
- Android Debug assembly had succeeded immediately before this test-only change. APK 37,162,255 bytes; SHA-256 `88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02`. No emulator, physical-device or two-client LAN acceptance was run.
- This is only a lobby leave contract slice. Authenticated guest Native action execution, ordered event generation/delivery, snapshot restore/RemoteHero convergence, publisher continuity/handoff and in-match leave/disconnect remain incomplete. Keep LAN Start disabled. Batch 5 (Bluetooth) remains gated and has not started.

### 2026-12-03 - Batch 4 live LAN TCP/UDP integration regression (VERIFIED; Batch 4 remains OPEN)

- Added LANLocalRoomAuthoritySocketIntegrationTest. Its TCP case uses an actual local TCP listener and two guest sockets: SESSION handshake, one-use invitation challenge/proof/acceptance, authority-bound JOIN_ROOM, correlated ACK and HMAC-protected recipient-bound ROOM_STATE, roster isolation for authenticated non-members, and rejection/isolation of an unsigned READY frame without dropping the host or the other guest. Its UDP case sends a real datagram from the host-announcer seam and verifies the live discovery receiver decodes the host name, source IPv4 and TCP port.
- Full normal :core:test --no-daemon --console=plain --max-workers=1: BUILD SUCCESSFUL; 43 JUnit XML reports, 380 tests, 0 failures, 0 errors, 0 skipped. New live socket integration: 2/2.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (1 executed, 45 up-to-date). APK 37,162,255 bytes; SHA-256 88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02. No production files changed in this continuation.
- This verifies loopback transport integration only; it is not proof of cross-device Wi-Fi broadcast, physical-device behavior, or playable multiplayer. Existing lifecycle authority tests remain separate from actual Native gameplay. LAN Start remains disabled.
- Batch 4 remains OPEN: guest Native actions, authoritative contiguous EVENT_BATCH production/consumption, snapshot restore/RemoteHero convergence, publisher continuity/handoff and in-match leave/disconnect still need implementation and direct validation. Batch 5 Bluetooth has not started.


## 2026-12-05 - Batch 11-A Native MOVE rollback-journal primitive (foundation only; no executor)

- Added `NativeMoveMutationJournal`, a thread-confined rollback coordinator. Each mutation registers
  its complete before-image restoration before the forward mutation executes; rollback runs in
  reverse order and attempts every restoration.
- The journal distinguishes OPEN, COMMITTED, ROLLED_BACK and sticky ROLLBACK_FAILED states. A failed
  compensation prevents later commit and must be treated as an unrecovered Native state.
- Added eight focused unit tests for reverse restoration, partial forward failure, auto-rollback on
  close, commit behavior, best-effort restoration after failure, sticky/idempotent state,
  owner-thread confinement and invalid-entry rejection.
- Boundary: the journal does not capture SPD state automatically and has no production caller.
  No Hero/Char/Level/Mob/WorldSnapshot mutation is performed by this slice. NativeMoveStepPreflight
  remains read-only; NativeRoomAuthorityPort.commitMove remains default-null and the SPD adapter has
  no override. No event, sequence, recipient delivery, ACTION or MOVE was enabled.
- Exact-head GitHub Actions run [47535116134](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47535116134)
  passed all three jobs on code SHA `e603f834a387a8a438270a78931b4dd76be2db75`. Android ran
  `:core:test`, `:core:headlessTest` and `:android:assembleDebug`; Gradle reported
  `BUILD SUCCESSFUL` with 61 actionable tasks. This is not complete rollback or playable Native movement.



## 2026-12-05 - Batch 11-B owner-thread completion handoff (verified)

- NativeActorCommandMailbox.submit() has an optional Actor-thread continuation after Render
  completion. The Render callback validates/prepares the result; the reservation stays in-flight
  until awaitRenderCompletion() resumes on the exact owner Actor thread and executes the
  continuation. Only then is the reservation released and a later scheduler turn admitted.
- This is the intended finalization point for a thread-confined NativeMoveMutationJournal. Render
  validation cannot directly commit/rollback an Actor-thread journal.
- Added tests for Render/Actor thread identity, callback ordering, reservation lifetime and terminal
  handling when the owner-thread continuation throws.
- Parent preflight/Sprite fixture code SHA 0beae62e passed exact-head CI run 47536526131, all three
  jobs. The docs-only pin is c574524f.
- Exact-head CI passed in run 47537048420 on cb7dd50476a31c0cf552e1951c5ead674d8882f3. No actual SPD move caller, complete rollback
  capture, event/sequence commit or peer delivery is enabled.


## 2026-12-05 - Batch 11-B exact-head verification closeout

- Code/test/docs SHA: `cb7dd50476a31c0cf552e1951c5ead674d8882f3`.
- Exact-head Actions run [47537048420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47537048420)
  passed 3/3 jobs: Backend typecheck/tests, Durable Object SQLite rollback/eviction, Android debug APK.
- Android Gradle executed `:core:test`, `:core:headlessTest`, `:android:assembleDebug`;
  `BUILD SUCCESSFUL`, 61 actionable tasks. No aggregate JUnit count was emitted.
- NativeActorCommandMailboxTest declares 17 tests. Two-stage Render/Actor completion is verified;
  a production MOVE caller and complete SPD rollback remain unimplemented.



## 2026-12-05 - Batch 11-C RemoteHero sprite ownership and camera isolation (verified)

- Added `HeroSprite(Hero)` for an explicit local/remote owner; the no-argument constructor remains
  bound to `Dungeon.hero`. Remote construction uses explicit deterministic facing to avoid
  consuming the shared dungeon RNG.
- Armor-tier and animation initialization now read from the linked Hero. Camera pan-follow in
  place/move/jump is restricted to the local `Dungeon.hero`, preventing remote avatars from
  pulling the local camera.
- GameScene remote-sprite refresh uses the explicit owner constructor and no longer relinks a sprite
  that was initially attached to the local Hero.
- Added a headless regression for local/remote sprite pointer isolation and remote Group attachment.
- This is a visual ownership prerequisite only; no movement executor or transaction commit is wired.
- Exact-head CI passed in run 47541104933 on 7243facd00ed4a910e39b96de645cb028d90ec54.

## 2026-12-05 - Batch 11-C follow-up: headless camera fixture correction (verified)

- Exact-head run [47540705042](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47540705042)
  compiled production code but the new sprite-owner regression failed because PixelScene.align()
  requires Camera.main even in a headless Core test. Gradle reported 454 tests completed, 1 failed.
- The test now installs a minimal 1x1, zoom-1 Noosa Camera for the duration of remote sprite
  construction and restores the previous static camera in finally. This is test fixture setup only.
- Production sprite ownership and camera-follow behavior are unchanged. Exact-head CI is pending.

## 2026-12-05 - Batch 11-C exact-head verification closeout

- Final tested code/test/docs SHA: 7243facd00ed4a910e39b96de645cb028d90ec54.
- GitHub Actions run https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47541104933 completed SUCCESS for all three jobs: Android debug APK compile, Backend typecheck/tests, and Durable Object SQLite rollback/eviction.
- The Android job ran :core:test, :core:headlessTest and :android:assembleDebug; Gradle reported BUILD SUCCESSFUL with 61 actionable tasks. No aggregate JUnit count is claimed.
- This closes only the Batch 11-C sprite ownership/headless fixture slice. It does not enable MOVE/ACTION or claim gameplay acceptance.

## 2026-12-05 - Batch 11-D Native MOVE preflight FOV isolation
- Implementation commit: b02492850284acb825f16df1fbae88439f38de7e. Exact-head GitHub Actions run 47548189627 passed all three jobs on this exact SHA.
- Local Gradle: :core:test (455 tests / 49 XML reports), :core:headlessTest (2 tests / 1 XML report), and :android:assembleDebug all passed. 51 actionable tasks: 11 executed, 40 up-to-date.
- Debug APK: 37,189,771 bytes; SHA-256 5541993126D35BC6F5C5E61C58A86ED1D8252240CE79A73B858DE969F3D737FA.


- Source audit found that NativeMoveStepPreflight was documented as read-only but called RemoteHero.refreshNativeFieldOfView(), which rewrote the persistent RemoteHero.fieldOfView array during an admission check.
- The preflight now computes visibility into a request-local boolean[] via Level.updateFieldOfView(actor, scratch) and never replaces or writes the actor's FOV reference.
- Added nativeMovePreflightDoesNotMutateActorOwnedFieldOfView, which starts with an all-false actor-owned buffer, proves a visible adjacent plain-floor step is still accepted, then asserts both exact array identity and all contents remain unchanged.
- Local focused verification: :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest --no-daemon --console=plain --max-workers=1 completed BUILD SUCCESSFUL; JUnit XML reports 107 tests, 0 failures, 0 errors, 0 skipped, including the new regression.
- Full local verification: :core:test, :core:headlessTest and :android:assembleDebug completed BUILD SUCCESSFUL (51 actionable tasks: 11 executed, 40 up-to-date). Core JUnit: 49 XML reports / 455 tests / 0 failures / 0 errors / 0 skipped. Headless JUnit: 1 XML report / 2 tests / 0 failures / 0 errors / 0 skipped.
- Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,189,771 bytes; SHA-256 5541993126D35BC6F5C5E61C58A86ED1D8252240CE79A73B858DE969F3D737FA.
- This is a purity correction to the preflight only. It does not create a MOVE caller, snapshot or rollback the actor/world, advance the room sequence, create PLAYER_MOVED/EVENT_BATCH, or deliver a result. ACTION/MOVE and LAN Start remain disabled.

## 2026-12-05 - Batch 11-E Native automatic-search side-effect fence (preflight only)

- Source audit traced the post-move Hero.search(false) call. It can mutate Level.mapped, reveal secret terrain through Level.discover / ScrollOfMagicMapping.discover, charge TalismanOfForesight, interrupt the Hero, and consume the shared Random stream.
- NativeMoveStepPreflight requires an actor-owned FOV array of the correct length that exactly matches a fresh request-local Level.updateFieldOfView calculation. Missing or stale FOV is rejected.
- It rejects active actors.buffs.Foresight, active TalismanOfForesight.Foresight, and every visible level.secret[cell]. These checks keep automatic search side effects out of the currently admitted candidate slice.
- Extended nativeMovePreflightRejectsAutomaticSearchSideEffectsAndStaleFieldOfView for visible secret terrain, stale actor FOV, active Foresight and an attached real TalismanOfForesight.Foresight passive buff. Focused NativeCombatRuntimeIntegrationTest report: 108 tests, 0 failures, 0 errors, 0 skipped.
- Full local Core/Headless/Android verification from the previous complete run before the final Talisman regression extension: Core 456 tests, Headless 2 tests, Android debug APK built successfully. Do not treat this earlier build as verification of the final added Talisman assertion until the focused test is rerun.
- Previous debug APK from that earlier complete run: 37,189,972 bytes; SHA-256 FF3C98296D2895387C5A24CEEF2AC295BABCF9CE6E2561778E2CAF8F3F8308CA. This APK predates the final test-only Talisman coverage extension.
- Previous branch baseline ccf2f9bde93458a3172ad2ef3e84e1250d012829 passed exact-head CI run 47548548768 attempt 2 (3/3 jobs). Batch 11-E has not been committed/pushed or run through exact-head CI.
- No MOVE caller, actor/world/sprite before-image, rollback execution, room sequence/event commit, or all-recipient delivery was added. ACTION/MOVE and LAN Start remain fail-closed. No emulator, ADB, physical-device or two-peer gameplay test is claimed.
- Next engineering gate: typed SPD before-image and forced-rollback tests for the restricted plain-floor movement path, including Actor time, position, Sprite transform/tween, and all accepted occupancy/search side effects. Do not call legacy Hero.getCloser() unchanged or spend the actor twice.

## 2026-12-05 - Batch 11-F bounded Native MOVE freshness witness (no executor)

- Added `NativeMoveStepStateWitness` as a thread-confined freshness detector for a step already admitted by `NativeMoveStepPreflight`. It observes bounded actor, scheduler, buff, FOV, level/cell, secret/hero visibility, occupancy, interaction-container, target trap/plant/heap, Blob target-volume, and public Sprite linkage/lifecycle/transform/presentation state.
- Explicitly not a rollback snapshot: no restoration, private animation/PosTweener capture, arbitrary world snapshot, scheduler lease, or cross-thread race prevention. The caller must capture and validate on the same serialized owner thread with exclusive mutation access.
- Added plant and heap mutation tests plus Blob target-volume and backing-array replacement tests. Focused `NativeCombatRuntimeIntegrationTest`: 114/114, 0 failures/errors/skips.
- The prior complete Core/Headless/Android run (before the last two test additions) passed Core 460, Headless 2 and Android Debug packaging; APK 37,194,635 bytes, SHA-256 `762FF6C47C9865D012DCF545AE6652C959EA357CE227745054687F76909FA3A5`. The next full-build invocation was blocked by the tool security filter; no alternative execution path was attempted.
- No MOVE executor or rollback was added. No commit, push or exact-head CI for 11-E/11-F yet. `ACTION/MOVE` and LAN Start remain fail-closed.

## 2026-12-07 - Phase 21-C.1-D lease-aware Actor/Render handoff foundation

- NativeActorCommandMailbox adds a Render finalizer after Actor commit/rollback. The in-flight RemoteHero reservation stays held until that Render finalizer has completed.
- Pending command invalidation before Actor starts dispatches only the resource finalizer on Render. No actor operation, authority call, or gameplay completion callback is invoked.
- LocalRoomAuthority.NativeRoomAuthorityPort.isBoundToAuthenticatedActor is fail-closed by default. SPDNativeRoomAuthorityPort proves that the supplied live RemoteHero is the exact RemotePlayer.heroInstance, native-bootstrap-verified and registered in Actor.
- NativeMutationLease.isBoundToRemoteHeroOnGameThread adds that exact-object check. The lease-aware NativeMoveStepMailboxTransaction.submitAuthoritative overload matches the immutable move request against player/request/run seed/sequence/depth/branch/publisher ID+term, checks the Actor-safe lease token before preparation, and revalidates the lease plus exact actor mapping immediately before invoking the AuthorityCommitter.
- The final lease release runs on Render only after Actor continuation. Invalid submissions release the reservation on Render. If rollback compensation fails, the lease is quarantined (revoked, sticky, unreleasable) so no second room mutation can proceed over a potentially corrupted world.
- Added regressions for request/hero binding, pending invalidation resource cleanup, authority-rejection rollback ordering, room-slot reopening only after release, and permanent quarantine after rollback failure.
- Focused tests: LocalRoomAuthorityTest 26/26, NativeActorCommandMailboxTest 28/28, NativeCombatRuntimeIntegrationTest 130/130, NativeMoveTransactionTest 18/18; 202 total, zero failures/errors/skips.
- Full local G2: Core 500/500, Headless 2/2, Android Debug BUILD SUCCESSFUL; 51 Gradle tasks (10 executed, 41 up-to-date).
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,217,906 bytes; SHA-256 BC87ECD9AB986CF101C507560EEBC190F7D7FF12186CCF93142CD748652B39CC.
- G3 git diff --check passed. G4 authorized branch/protected-path/index check passed; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829; staging index empty.
- Remaining: no production caller from MessageRouter/LAN peer listener, SPDNativeRoomAuthorityPort.commitMove() remains default-null, and no Receipt/PLAYER_MOVED/EventBatch/post-action Snapshot/all-peer exactly-once delivery or accepted tween exists. The first bridge is RemoteHero-only; host-local Dungeon.hero needs a separate exact ownership path. Keep ACTION/MOVE and LAN Start disabled. No emulator, physical device, or two-device match was tested.
- Next step: define the authenticated gameplay ingress contract that owns request parsing, exact session-to-actor resolution and lease acquisition, then implement one narrow production Native commit result and prove receipt/event/snapshot/fan-out before enabling even the first MOVE action.
## CURRENT CONTINUATION CHECKPOINT - 2026-12-13 (Phase 21-C.3: Host-local Native MOVE production wiring)

- Repository: `D:\MyApps\shattered-pixel-dungeon-ar`; branch `multiplayer-framework-core-14118577486727081892`; shared HEAD remains `ccf2f9bde93458a3172ad2ef3e84e1250d012829` (`Pin Native MOVE preflight FOV verification`). All work remains local and uncommitted.
- Added the initial Render admission stage to `NativeActorCommandMailbox` for the exact local Hero `HeroAction.Move`. Render admission validates the authenticated current Host session/role/player, room lifecycle and synchronized world, current floor seed, exact local Hero identity, and acquires a Host-bound room lease before Actor-side Native preparation can run.
- Added trusted `LocalRoomAuthority.admitLocalHostNativeMoveRequest` and Host-specific finalization. The Host request is generated from authenticated room/world state rather than a fabricated guest wire envelope. The existing guest signed-wire finalization remains distinct.
- Added `NativeMoveStepMailboxTransaction.submitAuthoritativeLocal`: Render admission -> Actor-thread Native step prepare/journal -> Render authority commit -> Actor-thread commit or rollback -> mandatory Render finalizer for authority result routing and lease release/quarantine.
- `SPDNativeRoomAuthorityPort.commitMove` now resolves the exact authenticated local `Dungeon.hero` for Role.HOST and retains the exact RemoteHero path for Role.GUEST. `MultiplayerActionDispatcher` enters the Host path separately while preserving Guest routing.
- Added `LANLocalRoomAuthorityPeerListener.routeAuthorityResult(Result)` for guarded complete result fanout. The Listener test fixture now exercises this result-level wrapper instead of manually routing each Delivery; recipient-bound Guest deliveries and Host-local delivery use the existing dispatcher.
- Host completion remains pending until the exact authoritative Snapshot sequence is restored. Reconciliation checks exact Hero/action/level/destination, sequence, run seed, current floor seed, depth/branch, publisher identity and term. A one-use proof permits only the original Move action to continue at its final destination; a Host sprite tween begins only after an accepted authority result.
- Test synchronization hardening only (no production behavior change): `actorProcessWaitsForRenderAdmissionBeforeLocalHeroPreparation` now waits boundedly for the Actor in-flight reservation after `Hero.act()` returns; `asyncAuthorityTimeoutReturnsToActorContinuationWithoutTerminalMailboxFailure` waits boundedly for reservation release after the continuation callback returns. Both isolated tests pass.
- Focused regression run: 6 suites / 223 tests / 0 failures / 0 errors / 0 skipped (`LocalRoomAuthorityTest` 32, `NativeActorCommandMailboxTest` 33, `NativeCombatRuntimeIntegrationTest` 139, `SPDNativeRoomAuthorityPortTest` 4, `LANLocalRoomAuthorityPeerListenerTest` 9, `MultiplayerManagerLocalLanHostBootstrapTest` 6).
- Full local verification: `:core:test` BUILD SUCCESSFUL, 50 JUnit XML suites / 531 tests / 0 failures / 0 errors / 0 skipped. `:core:headlessTest` BUILD SUCCESSFUL, 1 suite / 2 tests / 0 failures / 0 errors / 0 skipped. `:android:assembleDebug` BUILD SUCCESSFUL, 46 actionable tasks (10 executed, 36 up-to-date). Android SDK was supplied only to the Gradle process via `ANDROID_HOME` and `ANDROID_SDK_ROOT` = `C:\Users\Magd\AppData\Local\Android\Sdk`; no `local.properties` or persistent environment setting was created.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`, 37,451,914 bytes; SHA-256 `4488158A6BBC400E2DF25955938D8437FBA5C403A12ABED2EA2066DFC952D352`.
- `git diff --check` passes; Git emits existing LF-to-CRLF working-copy notices only. No files are staged; no commit, push, deployment or CI run was performed. Protected source files `Hero.java`, `Mob.java`, and `levels/WorldSnapshot.java` remain unchanged. Preserve all existing modified/untracked content, including `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` and `server/.wrangler/`.
- This is local JVM/headless/build evidence, not proof of playable multiplayer. No emulator/ADB, physical device, two-device LAN session, live gameplay, or end-to-end convergence test was performed. Keep ACTION/MOVE and LAN Start gated until G5 transactional/authority safety and G6 exact-head/CI plus real multi-client convergence acceptance are complete. Existing Phase 21 remediation and Integrity Hold operator-plane gaps remain open.
- WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` on token `652b77e3-a7f9-4139-9b6f-35d6f4e8a923` remains RUNNING/open. Do not close it.## 2026-12-13 - Phase 21-C.3 Host MOVE failure-path verification

- Added Host-local transaction coverage for the successful commit/finalizer path, authority rejection with rollback, and rollback failure with permanent lease quarantine.
- Full Core result: 50 JUnit suites / 534 tests / 0 failures / 0 errors / 0 skipped. Headless: 2/2.
- Focused regression across Native combat, Actor mailbox, Room Authority, SPD Native port, LAN Listener, Manager bootstrap and Native transaction tests passed.
- Listener coverage exercises routeAuthorityResult(Result) and the same exact-recipient fan-out for the local Host and authenticated Guest sessions.
- Android Debug package succeeded only when skipping :android:stripDebugDebugSymbols, because the configured NDK 28.2 installation is missing llvm-strip.exe. Result: 35,379,432 bytes, SHA-256 42B667321CC2D7CC0A0A58FEC5D4487690DCC49926DC62829EC2C752ECDE4DAC; native libraries are unstripped. A normal strip-enabled Debug build is therefore NOT verified.
- No commit/push/deploy/CI/device/emulator/ADB or live multi-client gameplay test. Branch and HEAD remain unchanged; no files staged. Protected source and repair-batch paths remain preserved.
- Host MOVE remains gated. Remaining: direct end-to-end Manager/Dispatcher Host action coverage, real multi-client convergence and G5/G6 acceptance; Integrity Hold operator-plane work remains separate.
