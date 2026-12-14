# Latest checkpoint - 2026-12-12 (Phase 21-C.2 foundation: Host-local Hero step adapter and prepared rollback; Host MOVE remains gated)

- Added an exact Actor-turn ownership guard in Actor: the currently selected Actor must match the calling thread running Actor.process. Added guarded non-yielding native action-cost spending and exact cooldown restoration APIs so the native MOVE mailbox can hold this same Actor turn through its Render/Actor handoff.
- Reused and verified the pre-existing local-Hero mailbox scheduler handoff rather than duplicating it: Hero.act() returns false after interception; Actor.process consumes only the exact Dungeon.hero command; the actor thread remains reserved through Render completion, Actor continuation and mandatory Render finalizer. The integration fixture had to clear its never-rendered initial WelcomeScene switch request on a temporary Game instance, then restores the original Game.instance.
- Added NativeLocalHeroMoveStepAdapter as a Host-only, neutral-floor logical movement adapter. It requires the exact Dungeon.hero and exact Actor turn, uses the original Hero.move occupancy behavior without starting a sprite tween, isolates the incidental footstep pitch draw in a request-local Random generator, spends one SPD movement cost while retaining Char speed scaling, and verifies Hero.search(false) is a no-op.
- Generalized NativeMoveStepStateWitness and NativeMoveStepMutation to the Hero base type with strict role separation: RemoteHero remains the guest path; prepareLocal accepts only the exact local Dungeon.hero and runs only on that Hero's current Actor turn. Rollback restores the Host actor clock and validates the captured witness. No Render code reads the Actor-thread-owned Prepared handle.
- Added an integration test that drives the real Actor.process/mailbox handoff for a local Hero, runs the staged step, executes the CompletionStage Render settlement callback, rolls back on the owning Actor thread, waits for the Render finalizer, and verifies position/cooldown restoration, no premature sprite tween, unchanged terrain and unchanged world RNG.
- Verification: LocalRoomAuthorityTest 30/30; NativeActorCommandMailboxTest 31/31; NativeCombatRuntimeIntegrationTest 139/139; full :core:test 526/526 across 50 suites, 0 failures, 0 errors and 0 skipped. git diff --check PASS; only existing LF-to-CRLF notices remain.
- Explicit boundary: this is a movement-adapter and rollback foundation, not working Host multiplayer gameplay. No production Host Native MOVE caller has been connected from MultiplayerActionDispatcher/Hero action dispatch to prepareLocal; Host request admission remains fail-closed with NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE. No one-use Host movement proof, authenticated room receipt, EventBatch, complete post-world Snapshot, local sequence finalizer or accepted movement tween is wired. Keep LAN Start disabled.
- C.1 remains OPEN; C.2 Internet remains dependent on C.1; G5/G6 remain OPEN. Guest Native MOVE remains the narrow authenticated LAN path. No live socket/two-device gameplay, emulator, ADB or physical-device test was run. Integrity Hold/operator-plane work remains separate and incomplete.
- Branch multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829 (Pin Native MOVE preflight FOV verification). No staged files, commit, push, deploy or CI. All pre-existing modifications and untracked files were preserved. Protected Hero.java, Mob.java, levels/WorldSnapshot.java, TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched. WebGPT task remains RUNNING/open.

# Latest checkpoint - 2026-12-11 (Phase 21-C.1: Host-local Actor scheduler handoff foundation; Host MOVE still gated)

- Generalized NativeActorCommandMailbox internal pending/in-flight identity maps and command ownership from RemoteHero to Actor while preserving the existing public guest submit APIs as RemoteHero-only. Added a distinct submitLocalHeroAsync API that accepts only the exact live Dungeon.hero (never RemoteHero), its exact current HeroAction.Move object, and non-null async Render completion, Actor continuation and mandatory Render finalizer.
- Added Actor.submitNativeLocalHeroCommandAsync as the scheduler facade. Actor.process now consumes a pending local-Hero command only after the exact Dungeon.hero act() returned false, while preserving the existing RemoteHero path when act() returns true. It holds current/Actor processing and the in-flight reservation until the Render completion, Actor continuation and Render finalizer have completed.
- Action identity is rechecked at Actor consumption. If curAction changes after submission, the Native operation is never executed; the command becomes an in-flight cancellation handoff and its continuation/finalizer complete before the scheduler can resume.
- Added a pre-selection stale-local-Hero sweep at the beginning of Actor.process. If the queued Hero dies, the current action changes, or Dungeon.hero is replaced before the old Hero can be selected, the scheduler consumes the stale reservation, runs cancellation continuation and Render finalizer, and only then selects another Actor. This prevents a pending host lease from remaining stranded while world Actor turns advance.
- Added three scheduler/mailbox regressions: actorProcessHandsOffInterceptedLocalHeroMoveBeforeSleeping; localHeroMoveMailboxRequiresExactCurrentHeroActionAndCancelsWithoutRunning; actorProcessFinalizesReplacedLocalHeroBeforeSelectingAnotherActor. The tests cover Actor/Render/Actor/Render ordering, wrong-Hero/RemoteHero/stale-action rejection, action change after enqueue, replaced Dungeon.hero before selection, no Native operation on cancellation, and no next Actor turn before finalizer cleanup.
- Verification: NativeActorCommandMailboxTest 31/31; NativeCombatRuntimeIntegrationTest 138/138; LocalRoomAuthorityTest 30/30; full :core:test 525/525 across 50 JUnit suites, 0 failures, 0 errors, 0 skipped. git diff --check PASS with existing LF-to-CRLF warnings.
- This is scheduler plumbing only and is not an enabled Host gameplay path. No production caller was wired from MultiplayerActionDispatcher/Hero action dispatch to submitNativeLocalHeroCommandAsync; Host Native MOVE admission still rejects with NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE, and Host-local/unsupported LAN actions remain fail-closed. No deterministic Hero movement adapter/RNG isolation, native move mutation, rollback witness, one-use completion proof, room receipt/EventBatch/Snapshot, local sequence finalization or accepted movement tween was implemented. Keep LAN Start disabled and do not claim Host MOVE works.
- C.1 remains OPEN; C.2 Internet still depends on C.1; G5/G6 remain OPEN. Guest Native MOVE remains the narrow authenticated LAN path. No live socket/two-device gameplay, emulator, ADB or physical-device test was run. Integrity Hold/operator-plane work remains separate and incomplete.
- Branch multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829 (Pin Native MOVE preflight FOV verification). No staged files, commit, push, deploy or CI. All pre-existing modifications/untracked files preserved. Protected Hero.java, Mob.java, levels/WorldSnapshot.java, TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ were not changed. WebGPT task remains RUNNING/open.
# Latest checkpoint - 2026-12-11 (Phase 21-C.1: Host-local Hero identity-bound lease foundation; movement still gated)

- Added a separate fail-closed local-Hero identity contract to LocalRoomAuthority.NativeRoomAuthorityPort and NativeMutationLease. HOST leases can resolve/bind only a local Hero through the dedicated local-Hero methods; GUEST leases can resolve/bind only RemoteHero. Cross-role resolution is rejected before reaching the port.
- SPDNativeRoomAuthorityPort binds the Host local Hero only when the call is on the game/render thread, the actor is alive and registered as the exact Actor instance, the active manager is a local LAN host, the authenticated player ID equals the manager's local player ID, and the supplied actor is exactly Dungeon.hero. Port defaults return null/false, so non-production/test adapters remain fail-closed unless they explicitly implement the contract.
- Corrected the existing RemoteHero lease test and NativeRoomMoveLeaseFixture to use the authenticated GUEST session rather than incorrectly treating a RemoteHero replica as the HOST actor. Added nativeMutationLeaseBindsHostOnlyToExactLocalHero, including exact identity, wrong-player and cross-role rejection checks.
- Verification: LocalRoomAuthorityTest 30/30; NativeActorCommandMailboxTest 28/28; NativeCombatRuntimeIntegrationTest 138/138; complete :core:test 522/522 across 50 JUnit suites, 0 failures, 0 errors, 0 skipped. git diff --check PASS; only existing LF-to-CRLF warnings.
- This is identity/lease foundation only. Host Native MOVE admission still rejects with NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE; MultiplayerActionDispatcher still rejects Host-local movement. No local-Hero Actor scheduler handoff, deterministic Hero movement adapter, Native mutation transaction, rollback witness, one-use completion proof, host receipt/EventBatch/Snapshot finalization, or sequence-commit path was implemented. Do not mark Host MOVE playable or open LAN Start.
- C.1 remains OPEN; C.2 Internet remains dependent on C.1; G5/G6 remain OPEN. Guest Native MOVE remains the narrow authenticated LAN path already described below; no two-device gameplay proof was performed. Integrity Hold/operator-plane work remains separate and incomplete.
- Branch multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829 (Pin Native MOVE preflight FOV verification). No staged files, commit, push, deploy or CI. All pre-existing modifications/untracked files preserved. Protected Hero.java, Mob.java, levels/WorldSnapshot.java, TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ were not changed. No emulator, ADB, physical device or gameplay test. WebGPT task remains RUNNING/open.
# Latest checkpoint - 2026-12-11 (Phase 21-C.1: Native LAN guest MOVE production-path verification)

- Restored the split between authoritativeNativeMoveCommitFinalizesRoomBeforeReleasingGuestLease and productionNativeMoveAuthorityBuildsNativeReceiptAndAdvancesNativeSequence in NativeCombatRuntimeIntegrationTest.java. The accidental admission-parser splice was removed; no production source file was changed during recovery.
- The room finalizer test verifies an exact authenticated guest lease, room finalization, guest-only ACTION_ACCEPTED, one EVENT_BATCH/SNAPSHOT/ROOM_STATE per connected member, and exact-request replay without a second sequence commit. It asserts the lease remains held through finalization and is released by its mailbox owner afterward.
- The production Native integration test boots a real RemoteHero from its Native proof, validates the real level snapshot, runs the Actor mailbox handoff and SPDNativeRoomAuthorityPort.commitMove, then finalizes the room result and verifies sequence 7 -> 8, recipient fanout and replay deduplication.
- Verification after recovery: the two targeted tests PASS; complete NativeCombatRuntimeIntegrationTest 138/138; full Core 521/521 across 50 JUnit suites, 0 failures, 0 errors, 0 skipped. git diff --check PASS with only the existing LF-to-CRLF warning.
- Confirmed production guest callback wiring: configureLocalLanHost binds EventHandler.onNativeMoveRequest to submitLocalLanNativeMoveRequest; the listener admits only an authenticated signed guest request, the Manager transfers the exact lease into NativeMoveStepMailboxTransaction, and the Render finalizer calls finalizeNativeMoveCommit. This is source-path inspection plus headless integration coverage, not a live socket/two-device gameplay proof.
- Host-local LAN MOVE remains explicitly unsupported and fail-closed: admitRemoteNativeMoveRequest rejects the Host role with NATIVE_MOVE_LOCAL_HERO_PATH_UNAVAILABLE, submitLocalLanNativeMoveStep is guest-session-only, and MultiplayerActionDispatcher rejects Host-local and unsupported LAN world actions before native mutation. Do not reuse the guest RemoteHero lease contract for Dungeon.hero; the host path needs its own exact actor ownership, sequence, rollback and receipt contract.
- C.1 remains OPEN; C.2 Internet remains dependent on C.1; G5/G6 remain OPEN. The Integrity Hold/operator plane remains separate and incomplete; no inspect/repair/clear route, durable operator nonce/replay store or external immutable audit acknowledgement is live.
- Branch remains multiplayer-framework-core-14118577486727081892, HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829; all existing unrelated changes/untracked files are preserved, nothing staged. Protected Hero.java, Mob.java, WorldSnapshot.java and TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md were not edited. No commit, push, deploy, CI, emulator, ADB, device or gameplay test. WebGPT task remains RUNNING/open.
# Latest checkpoint - 2026-12-09 (Phase 21-C.1 Native MOVE integer parser hardening)

- Fixed NativeMoveRequestParser precision loss: its previous double-based numeric conversion accepted fractional JSON values when they rounded to the current seed/cell value (regression reproduced with expectedLevelSeed=444.00000000000001).
- Numeric world-identity and position fields now require JsonValue.isLong()/asLong() and remain bounded by MAX_SAFE_INTEGER. Decimal and exponent tokens are rejected instead of being rounded; normal integer-token requests remain accepted.
- Added rejectsFractionalNumbersThatDoubleRoundingWouldMatchToCurrentWorld, covering fractional floor seed, run seed, and source cell index. Red/green evidence: it failed against the old implementation by receiving a valid Request, then passed after the parser change.
- Verification: NativeMoveRequestParserTest 8/8; complete Core 519/519 across 50 JUnit XML suites, zero failures/errors/skips; Android :android:assembleDebug BUILD SUCCESSFUL (46 actionable tasks, 5 executed, 41 up-to-date). Debug APK 35,456,795 bytes, SHA-256 F71A7F37DBBADBA01A101C4D3D3F3B5291364828F27295993B13C14752370C8E.
- git diff --check PASS with existing LF-to-CRLF warnings; protected Hero.java/Mob.java/WorldSnapshot.java/worker.ts/wrangler.jsonc unchanged; no staged files. Branch multiplayer-framework-core-14118577486727081892, HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829.
- This hardens parsing only. It does not complete 21-C.1, close G5/G6, enable generic ACTION/MOVE, prove Internet MOVE, or establish two-device gameplay. NATIVE_MOVE_REQUEST remains the narrow authenticated LAN guest protocol; the Integrity Hold/operator route remains separate and incomplete. No emulator/device/ADB/gameplay/commit/push/deploy/CI was run. WebGPT task remains RUNNING/open.

# Latest checkpoint - 2026-12-09 (Phase 21-C.1-O.3: global operator credential guard design-only)

- Added docs/multiplayer/INTEGRITY_OPERATOR_CREDENTIAL_LIFECYCLE.md. It separates one-use operator JWT jti consumption, per-subject global rate limiting, room-bound internal HMAC nonce consumption, and request audit correlation.
- Proposed one service-wide INTEGRITY_OPERATOR_GUARD Durable Object for global jti consumption and subject token-bucket decisions across rooms/Worker isolates. It has no binding/class/route in the current runtime. Room-local nonce remains an independent second replay gate.
- Added failure semantics for one-use tokens, retries after a consumed token, retention/capacity of jti records, dedicated index-key separation, external immutable audit acknowledgement before dispatch and before returning diagnostics, and strict JOSE/JWT/JWKS parser regression criteria.
- Current complete Worker suite: 521/521 across 13 Vitest files; all six schema/protocol/routing/action validators PASS. This verifies the existing baseline only, not the proposed guard.
- No global guard, audit binding, credential issuer, token-consumption table, parser hardening, runtime route or secret configuration was implemented. Operator helpers remain unconnected; Integrity Hold unchanged. This is design-only because the runtime editing attempt remains security-blocked. G5/G6 OPEN; gameplay gated.
- WebGPT task 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 / 736e12e9-b54c-4b2a-a654-9d28b6d23a50 remains RUNNING/open.
# Latest checkpoint - 2026-12-09 (Phase 21-C.1-O.2: route security contract, implementation blocked)

- Added docs/multiplayer/INTEGRITY_OPERATOR_INSPECT_ROUTE_CONTRACT.md as a design-only contract. It defines proposed public and internal inspect routes, canonical room binding in the HMAC path, mandatory nonce validation/one-use durable consumption, bounded body reading, separate operator-JWT replay/rate controls, and fail-closed acceptance tests.
- The new review found that path binding must include the exact canonical room identifier used in MATCH_ROOM.idFromName(roomCode). A fixed internal path plus a per-DO nonce table is insufficient to stop a signed request from being redirected to another room.
- Current MatchRoom.fetch() returns a generic 200 for non-WebSocket paths; the future route must use exact dispatch and explicit 404/405 behavior. No endpoint is currently connected.
- Baseline current helper verification: auth + inspection 9/9; npm exec -- tsc --noEmit PASS. The first TypeScript invocation used an invalid CLI delimiter and was immediately rerun correctly; the corrected invocation passed.
- No runtime source/schema/auth configuration/nonce store/route tests changed. Existing HMAC still has no nonce, inspection/auth helpers remain unreachable, and the C.1-L Integrity Hold remains active. No repair/archive/audit acknowledgement/hold removal exists. G5/G6 OPEN; gameplay gated.
- WebGPT task 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 / 736e12e9-b54c-4b2a-a654-9d28b6d23a50 remains RUNNING/open.
# Latest checkpoint - 2026-12-09 (Phase 21-C.1-O partial: private route/replay gate blocked)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing working changes are preserved; no stage, commit, push, deploy, CI, device, emulator, ADB or gameplay action.
- Memory MCP was checked live/ready. Read the dedicated project, operator-plane, remediation-roadmap and Native MOVE memory records. The O continuation decision is to connect only a private inspect/dry-run route; never add a repair/clear-hold route in this phase.
- Reviewed current worker.ts and MatchRoom.fetch(): worker.ts only forwards /room/{roomCode} to MATCH_ROOM; the Durable Object fetch path currently only handles WebSocket endpoints. The operator JWT/HMAC helpers and inspection builder remain unreachable.
- A write attempt for a mandatory one-use internal nonce contract and SQLite-backed nonce-consumption helper was blocked by OpenAI/WebGPT security checks. The blocked write did not change files. No alternate edit path was used. No code or tests were added for C.1-O in this attempt.
- Security design requirement remains: internal HMAC must bind timestamp, nonce, POST method, exact path and body digest. Verification must require an atomic Durable Object-local nonce consumer, using a unique nonce key and short expiry inside transactionSync; absent/failing nonce storage rejects the request. The nonce must be consumed only after HMAC validation. This is a design requirement, not an implemented capability.
- Cloudflare SQLite-backed Durable Object documentation confirms SQL operations are transactional, transactionSync wraps synchronous SQL work in a transaction, and SQL cursors must be consumed before awaiting. This supports the proposed durable nonce-store design but does not mean the project implements it.
- Current HMAC primitive still has no nonce header/consumption and permits replay within its 30-second timestamp window if a signed request is captured. Do not expose it through a route until replay protection is implemented and tested.
- No route integration, route test, durable nonce store, external audit acknowledgement, archive validation, repair command, or hold removal exists. C.1-L quarantine is unchanged. G5/G6 remain OPEN; ACTION/MOVE, LAN Start and gameplay remain gated. WebGPT task 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 / task 736e12e9-b54c-4b2a-a654-9d28b6d23a50 remains RUNNING/open.

# Latest checkpoint - 2026-12-09 (Phase 21-C.1-N partial: read-only inspection invariants)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Preserve all existing edits and untracked files. No staging, commit, push, deploy, CI, device, emulator, ADB, or game action.
- Memory MCP was used before and during this continuation. The local:memory tunnel reported live/ready. Read the dedicated project entity, Phase 21 remediation roadmap, Native MOVE workstream and Integrity Hold Operator Plane workstream. Graphify recall for this repository returned no records. Do not mix this project memory with Tanweer or other repositories.
- Continued the pre-existing Phase 21-C.1-N operator-plane foundation. Added server/src/admin/integrity-hold-inspection.test.ts with three tests: valid hold marker plus missing independent evidence, malformed hold marker, and absent hold marker. Each verifies inspectionOnly=true, repairCommitEnabled=false, NO_GO, and that every SQL statement is SELECT-only.
- Verification: focused inspection tests 3/3; full Worker npm test 521/521 across 13 Vitest files and all six schema/protocol/routing/action validators; server npm exec -- tsc --noEmit PASS; git diff --check PASS with existing LF-to-CRLF warnings only.
- Critical limitation remains: WebGPT security filtering previously blocked connecting the private route in server/src/worker.ts. server/src/worker.ts and MatchRoom.fetch() remain unchanged. Authentication and inspection helpers remain unreachable; no live operator endpoint or Durable Object admin-route integration test exists. Operator JWKS/issuer/audience/HMAC values and an external immutable audit sink are not configured. Do not claim operator access is live.
- No nonce/replay-consumption store, archive ingestion, durable audit write, repair command, hold removal, or unquarantine was implemented. C.1-L quarantine behavior is unchanged. All new tests are helper-level only; they do not prove HTTP/Worker/DO integration or room repair.
- G5/G6 remain OPEN; ACTION/MOVE, LAN Start and gameplay remain gated. Keep WebGPT token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 / task 736e12e9-b54c-4b2a-a654-9d28b6d23a50 RUNNING/open.

# Latest checkpoint - 2026-12-09 (Phase 21-C.1-M audited Integrity Hold repair design)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing workspace edits and untracked files remain preserved. No stage, commit, push, deploy, CI, device, emulator, ADB, or game action.
- Designed docs/multiplayer/PUBLISHER_HANDOFF_INTEGRITY_REPAIR_RUNBOOK.md. This is design-only: no repair endpoint, command, supported room-storage export path, operator role, administrator binding, or application audit log currently exists. Worker Env contains MATCH_ROOM only; /room routes to the Durable Object; the DO Bearer token authenticates/rotates a player reconnect session and is not administrator authorization.
- The runbook prohibits improvised storage edits, player-session repair, inferred receipt reconstruction, lock/claim deletion, Native action replay, and unverified unquarantine. The only candidate in-place repair is exact restoration of complete original processed_actions/event rows from an independent immutable archive, followed by shared exact-owner publisher-handoff cancellation, two-person approval, CAS checks, atomic audit, and normal successor rebase. Without these prerequisites, keep the hold and treat the room as unavailable.
- Document index updated in docs/multiplayer/README.md, SOURCE_FILE_REFERENCE.md, and TEST_MATRIX.md; ROADMAP.md records the C.1-M design boundary and follow-on admin-plane prerequisite. No runtime source or test files changed. No runtime tests were run for this documentation-only phase; git diff --check and documentation reference checks are the applicable verification.
- Phase status: audited recovery procedure designed; executable recovery remains NOT IMPLEMENTED. Existing C.1-L hold behavior remains unchanged. G5/G6 remain OPEN; ACTION/MOVE, LAN Start and gameplay remain gated.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.
# Latest checkpoint - 2026-12-09 (Phase 21-C.1-L durable publisher handoff integrity quarantine)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing workspace edits and untracked files are preserved; no stage, commit, push, deploy or CI.
- After the publisher-handoff transactionSync rolls back specifically with NATIVE_MUTATION_RESERVATION_RECEIPT_MISMATCH, a separate transaction writes room_meta.publisherHandoffIntegrityHold with schema, reason, former publisher/term, mutation owner/request/action/depth and timestamp. It never repairs or removes the corrupted receipt, Native room/per-player reservation or claims.
- The hold deletes levelPublisherReadyTerm; in lifecycle COOP_DUNGEON/SURVIVAL PLAYING rooms it sets roomLifecycleState=SUSPENDED. isLevelPublisherReady() returns false while held. A shared persisted-marker predicate gates inbound mutation messages (only PING/RESYNC/RECONNECT/CHAT remain available), directly rejects LEVEL_DATA, and prevents reconnect auto-promotion if the publisher pointer is absent.
- The real DO/WebSocketPair regression applies all eight C.1-K receipt/event corruption variants. For each it verifies the publisher pointer/term, holds, legacy/per-player/room reservation, pending combat locks, claims, receipt, event history and sequence stay preserved; there is no successor snapshot, authority change, normal recovery/unavailable state or correlated cancellation.
- The missing-receipt case additionally sends ACTION and Native LEVEL_DATA while held, deletes only the publisher pointer in the test fixture, evicts the DO, reconnects the former publisher with its original bearer token (rotating the connection session), then verifies publisher rebase and ACTION are still denied, the pointer stays absent (no auto-election), the hold remains SUSPENDED and Native locks/event history survive reconstruction.
- The fixture clears the marker/restores the publisher/ready term/PLAYING state only between corruption cases so the successful valid-receipt handoff and C.1-J cancellation replay can still be tested. This is direct test-only SQLite fixture setup, not a production/API recovery route. A real room with this hold remains quarantined until an audited manual repair process is designed; do not suggest reconnect/rebase will clear it.
- Verification: focused corrupted-receipt/quarantine handoff regression PASS; full Durable Object SQLite 33/33; Worker npm test 512/512 across 11 files and all protocol/schema/routing/action validators; TypeScript tsc --noEmit PASS; git diff --check PASS (LF-to-CRLF warnings only). DO negative recovery tests still log expected ROOM_RECOVERY_* uncaught exceptions while the suite exits successfully.
- No live game, emulator, ADB, S9, physical device or two-peer gameplay test was performed. G5/G6 remain OPEN; ACTION/MOVE, LAN Start and gameplay remain gated. Existing protected files/untracked directories were left untouched. The older server/src/match-room/actions.ts text reflow from C.1-H remains a separate review item.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.
# Latest checkpoint - 2026-12-09 (Phase 21-C.1-K corrupted Native cancellation receipt fails closed)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. All existing local work remains uncommitted and unstaged; no commit, push, deploy or CI was triggered.
- Extended the real Durable Object SQLite/WebSocketPair publisher-handoff regression with eight corrupt-receipt cases: missing processed_actions row, wrong player, wrong receipt sequence, wrong receipt eventType, wrong persisted event sender, wrong persisted event type, non-ACCEPTED result status, and malformed result_json.
- For each corrupted case, the publisher close reaches the same transaction path. The exact active-session close fixture excludes the intentionally open former socket from live peers, so it tests the current publisher close rather than the stale-session replacement guard. The transaction catches the receipt mismatch and rolls back its tentative publisher/term/ready-term/lifecycle/owner/combat cleanup.
- Verified that after each failed handoff the former publisher ID, term 4, ready term 4, PLAYING lifecycle and owner remain unchanged; the per-player Native lock, room-wide Native lock, legacy publisher lock, pending combat/attacker/target locks, item/chest claims, processed-action row (including the injected corrupt state), event payload/history and sequence 1 remain unchanged. The player disconnect flag itself is expected to be updated by the base close handler before the handoff transaction; it is not part of that transaction rollback.
- Verified no successor SNAPSHOT, LEVEL_PUBLISHER_CHANGED, PUBLISHER_RECOVERY_REQUIRED/PUBLISHER_UNAVAILABLE room state or correlated Native cancellation ERROR is emitted for any failed receipt. After each case the fixture restores the canonical ACCEPTED receipt; the existing valid receipt path then completes normal publisher handoff, successor rebase and the C.1-J cancelled replay-after-eviction assertions.
- No production logic changed in C.1-K. The actual transaction already fails closed by throwing on receipt/event mismatch inside transactionSync and returning without post-commit broadcasts; this phase proves its rollback boundary under eight corruption forms.
- Verification: focused real handoff regression passed; full Durable Object SQLite suite 33/33; Worker npm test 512/512 across 11 files with all protocol/schema/routing/action validators; TypeScript tsc --noEmit PASS; git diff --check PASS with only existing LF-to-CRLF working-copy warnings.
- No live game, emulator, ADB, S9, physical device or two-peer gameplay test was performed. G5/G6 remain OPEN; ACTION/MOVE, LAN Start and gameplay remain gated. Existing protected files and untracked directories remain untouched. The older server/src/match-room/actions.ts text reflow warning from C.1-H remains a separate review item.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.
# Latest checkpoint - 2026-12-09 (Phase 21-C.1-J durable cancellation replay after DO eviction)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing local work remains uncommitted; nothing staged, committed, pushed, deployed or sent to CI.
- Added real Durable Object eviction coverage to the C.1-I publisher-handoff WebSocketPair scenario. After owner reconnect and successor publisher recovery, the test evicts the DO, reconnects the mutation owner with the same bearer session token, and replays the request against the reconstructed instance.
- After eviction, a modified payload reusing the same requestId is rejected as REQUEST_ID_CONFLICT; the exact original canonical payload returns the persisted NATIVE_MUTATION_PUBLISHER_CHANGED error, never ACTION_ACCEPTED. This verifies that requestFingerprint and the CANCELLED result survive SQLite-backed DO reinitialization.
- Post-replay SQLite assertions confirm the exact processed_actions row remains CANCELLED, its player/sequence/fingerprint remain intact, the original WORLD_ACTION_RESOLVED event is present exactly once, currentSequence remains 1, world/mob state is unchanged, and both per-player and room-wide Native reservations remain absent.
- Corrected the handoff test fixture to persist gameStatus=PLAYING in room_meta as well as setting the in-memory status, so eviction recovery reconstructs a realistic playing room instead of correctly falling back to MATCH_NOT_STARTED when the fixture omitted durable state.
- Verification: Worker npm test 512/512 across 11 files and all protocol/schema/routing/action validators; Durable Object SQLite suite 33/33 including the expanded eviction/replay regression; TypeScript `tsc --noEmit` PASS. `git diff --check` pending final workspace verification.
- C.1-J required no production logic changes: C.1-I's persisted CANCELLED receipt already survives DO eviction; this phase proves the behavior through a fresh authenticated WebSocket and exact request fingerprint. The terminal cancellation prevents duplicate native side effects/events.
- No live game, emulator, ADB, S9, physical device or two-peer gameplay test was performed. G5/G6 remain OPEN; ACTION/MOVE, LAN Start and gameplay remain gated. Existing protected files and untracked directories remain untouched. WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.
# Latest checkpoint - 2026-12-09 (Phase 21-C.1-I publisher handoff with pending Native mutation)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing local work remains uncommitted; nothing staged, committed, pushed, deployed or sent to CI.
- Publisher handoff now treats a valid room-wide Native mutation reservation as an unresolved intent tied to its exact playerId/requestId/actionType. Inside the same SQLite transaction, it verifies the matching processed_actions ACCEPTED receipt and exact persisted event sequence/sender/type. Any mismatch aborts the handoff transaction and leaves the reservation fenced.
- On a verified match, only the exact owner's per-player reservation and matching item/chest claims are released; the exact processed_actions receipt is changed to CANCELLED with NATIVE_MUTATION_PUBLISHER_CHANGED, and the room-wide reservation is removed. The accepted event and sequence remain as durable history; they are not re-issued as a fresh action.
- After transaction commit, the replacement snapshot is sent first, then a correlated ERROR for the cancelled request to any live owner socket, then publisher-authority and room-lifecycle notifications. Replaying a cancelled requestId now returns its durable correlated ERROR rather than ACTION_ACCEPTED.
- Extended the real WebSocketPair/SQLite publisher handoff regression: a non-publisher mutation owner disconnects, its exact reservation and ACCEPTED receipt remain while the publisher is unchanged, the owner reconnects with the same session token, then publisher disconnection cancels only that exact unresolved Native intent; the successor rebases immediately, sequence/event history is preserved, and the resumed owner receives the correlated cancellation. A unit regression verifies cancelled request replay.
- Verification: Worker npm test 512/512 across 11 files and all protocol/schema/routing/action validators; Durable Object SQLite suite 33/33; targeted handoff and replay regressions passed; TypeScript compiler (`tsc --noEmit`) passed; `git diff --check` passed (line-ending warnings only).
- A non-publisher mutation owner's disconnect by itself deliberately does not free the room reservation: the accepted owner intent is retained for same-session recovery. If no matching post-state arrives and the reservation expires, the client must resync; only a publisher-generation change cancels the exact request in the handoff transaction. A corrupted/mismatched receipt fails closed.
- No live game, emulator, ADB, S9, physical device or two-peer gameplay test was performed. G5/G6 remain OPEN; ACTION/MOVE, LAN Start and gameplay remain gated. Existing protected files and untracked directories remain untouched. WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.
# Latest checkpoint - 2026-12-08 (Phase 21-C.1-H exact-owner room reservation cleanup)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing local work remains uncommitted; nothing staged, committed, pushed, deployed or sent to CI.
- Closed the C.1-G stale-window edge case in both Native LEVEL_DATA rejection paths. The per-player reservation is still deleted only when its player/request/action identity matches; the room-wide nativeRoomMutationPending reservation is now checked and deleted independently, and only when the same player/request/action tuple matches.
- A missing per-player lock no longer strands the exact room reservation for the 30-second stale timeout. A competitor, a different request ID, or a different action cannot clear it.
- Extended the real Durable Object SQLite OPEN_CHEST/INTERACT integration scenario: accept a second INTERACT, deliberately delete only its per-player lock row, submit the exact request's Native post-state, expect fail-closed INVALID_NATIVE_WORLD_MUTATION, verify the room reservation is removed without a sequence/event commit, then verify a subsequent WAIT is accepted immediately.
- Final verification on the current Worker source: Durable Object SQLite 33/33; npm test 511/511 across 11 files plus all protocol/action contract validators; TypeScript compiler (npm exec -- tsc) PASS. The focused regression passed 1/1. The test's ROOM_RECOVERY_* uncaught logs are expected outputs of existing corruption/recovery negative cases; the Durable Object suite completed successfully.
- Existing fences remain: ACTION admission rejects every action while another room reservation is pending; ordinary/publisher LEVEL_DATA is rejected until the exact matching native post-state; disconnect cleanup removes only a reservation owned by the disconnecting player; MATCH_END removes the room key transactionally. Floor-transition actions remain behind the same ACTION reservation gate.
- Boundary for next audit: test owner disconnect and publisher replacement while an accepted Native mutation awaits its post-state, including recovery/reconnect and room lifecycle notification ordering. No live game, emulator, ADB, S9, physical device or two-peer gameplay test was performed.
- G5/G6 remain OPEN. Do not enable ACTION/MOVE, LAN Start or gameplay, and do not describe multiplayer as playable.
- Branch/HEAD remain unchanged; the index is empty. Protected Hero.java, Mob.java and levels/WorldSnapshot.java are unchanged; protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ were left untouched.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.

---
# Latest checkpoint - 2026-12-08 (Phase 21-C.1-G room-wide Native full-snapshot reservations)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. The current workspace contains local uncommitted work from earlier phases and this continuation. Nothing was staged, committed, pushed, deployed or sent to CI.
- Fixed the Worker ACTION dispatch shadow for OPEN_CHEST, so valid chest requests reach the claim-aware branch. A real Durable Object SQLite regression verifies the exact claim/receipt, idempotent replay, and competing-player rejection.
- Unified the outer protocol at 32 message types. NATIVE_MOVE_REQUEST is declared as a LAN-only message with a strict payload definition; Worker Internet ingress classifies it as known-but-non-inbound, and the generic Android MessageRouter explicitly fails closed for it. Do not route this message through the Internet Worker.
- requiresNativeMutationSnapshot() now covers every full-world Native mutation in the current contract, including MOVE and INTERACT alongside UNLOCK/MINE/OPEN_CHEST and the inventory/economy mutation families.
- Added the room-wide nativeRoomMutationPending reservation. It captures playerId, requestId, actionType, depth and creation time. Its classifier separates FREE, exact OWNED, competing PENDING and malformed/expired STALE states; another player is a competitor, not a corrupt lock.
- ACTION admission checks both the player's lock and the room-wide lock. A valid snapshot-backed action reserves the room before its acceptance is committed. Competing player requests fail with NATIVE_MUTATION_PENDING.
- LEVEL_DATA has an early fail-closed gate: while a room reservation exists, only the exact owner's matching nativeWorldMutation request/action is admitted. A normal full-level upload from the current publisher, or a mismatched player's/action's upload, is rejected before the snapshot tables are changed.
- The subsequent Native mutation proof also requires the exact room reservation. Successful SQLite commit releases the per-player and room reservations only for the matching player/request/action; failed post-state validation cleans only its matching reservation. Disconnect/handoff cleanup revokes the disconnected owner's reservation, and MATCH_END clears the room-wide key transactionally.
- Durable Object integration now covers OPEN_CHEST contention/replay, publisher LEVEL_DATA blocking while a mutation is pending, INTERACT admission → competing WAIT rejection → exact post-state commit → both locks released → next WAIT accepted, and MOVE reservation retention across rollback followed by release after successful Deathmatch/PvP snapshot commit.
- Verification after the Worker changes: npm test passed 511/511 (11 files); vitest.durable-objects.config.mjs passed 33/33; npm run build (TypeScript) passed. The focused lethal environmental MOVE DO tests passed 2/2. Earlier in this continuation, the five focused Java suites passed 187/187; no Java source changed during the Worker reservation work.
- git diff --check has no whitespace errors; remaining output is LF-to-CRLF working-copy warnings. The index is empty. HEAD and branch are unchanged. Protected Hero.java, Mob.java and levels/WorldSnapshot.java were not modified; protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ were left untouched.
- Historical C.1-G boundary, closed by C.1-H above: one validation-failure cleanup path could leave the room reservation until its 30-second stale window if the player's matching lock had independently disappeared.
- Worker-side serialization does not make multiplayer playable. No game launch, emulator, ADB, S9, physical device or two-peer gameplay test was run. Keep G5/G6 OPEN; do not enable ACTION/MOVE, LAN Start or gameplay, and do not claim playable multiplayer.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.

---
# Latest checkpoint - 2026-12-08 (Phase 21-C.1-F guest Native MOVE egress and exact action reconciliation)

- Repository: D:\\MyApps\\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing workspace changes and untracked files remain local; no files were staged, committed, pushed, deployed or sent to CI.
- Added an asynchronous Native MOVE completion overload to LANLocalRoomAuthorityPeerListener.EventHandler while retaining the legacy default-false overload. The listener now transfers the admitted room lease to an async handler, accepts completion once, always posts result publication through GameThreadDispatcher, and revalidates the exact PeerState and Session before dispatch. A callback cannot publish inline before the mailbox's Render finalizer returns and releases the lease. The false-return path checks isReleased/isQuarantined to avoid a double-release or accidentally clearing a quarantined lease.
- MultiplayerManager.configureLocalLanHost now overrides the async callback and routes the authenticated guest NATIVE_MOVE_REQUEST into the exact lease-bound RemoteHero through NativeMoveStepMailboxTransaction.submitAuthoritative. It validates Render thread, transport/authority/nativePort identity, connection/session/sender/request IDs, request and lease binding, current run/floor seed, sequence/depth/branch/publisher term, exact RemoteHero and current Level. It captures sessionGeneration and revalidates live context on Actor and Render.
- The authority committer runs on Render and calls SPDNativeRoomAuthorityPort.commitMove for the immutable PreparedResult. The Actor continuation performs only Actor-side rollback/commit and does not publish socket results. The final Render callback calls LocalRoomAuthority.finalizeNativeMoveCommit; success completes with recipient-bound receipt/EventBatch/Snapshot/room-state deliveries. Non-committed outcomes map to stable recipient-bound errors. Any post-Actor-commit finalization failure is rethrown so the mailbox quarantines the still-owned room lease.
- The listener's completion callback always enqueues publication, then rechecks that the original connection maps to the identical PeerState and Session and that the authority Session is still current. Completion is guarded once; stale/replaced/disconnected connections do not receive a queued result.
- Added listener coverage proving callback completion is not delivered inline, duplicate callback calls publish only once, the exact room lease remains held until the simulated final Render release, and the authenticated recipient receives only its own signed ERROR delivery. Existing pre-start MOVE and unsigned gameplay rejection tests remain intact.
- Previous C.1-E full forced Core verification: `:core:test --rerun-tasks` passed with 513 tests, 0 failures, 0 errors and 0 skipped.
- Previous C.1-E whitespace check passed; the current C.1-F diff check is recorded below after the new documentation and action-identity test.
- Important unverified boundary: the new MultiplayerManager host callback compiles but has not yet been exercised inside a live GameScene. The listener test proves the async ownership/publication contract, not actual dungeon movement or peer gameplay. No emulator, ADB, S9, second-device or two-peer LAN run was performed.
- Correction to the earlier guest-egress audit: `MultiplayerManager.submitLocalLanNativeMoveStep(...)` now constructs and sends the production guest `NATIVE_MOVE_REQUEST`; `AuthenticatedTransportRoomAuthorityCommandPort.send(...)` wraps it through `LocalRoomPeerClientSession.wrapCommand(...)`, binding the authority-assigned player ID and invitation-derived HMAC. The request carries the current run/floor seed, depth/branch, sequence, publisher ID/term and one adjacent source/target step.
- Guest movement is single-flight and bound to the active authenticated LAN session generation, transport, command port, Hero and Level. The original local Hero action stays paused before `actMove()` so this client does not optimistically mutate position/cooldown. The guest waits for both the matching recipient-authenticated `ACTION_ACCEPTED` receipt and the complete authority Snapshot at the contiguous next sequence; failures or mismatches stall safely.
- The one-use completion permission is bound to the exact original `HeroAction.Move` object as well as session generation and destination. A replacement Move to the same cell cannot consume the permit; Render reconciliation verifies the original action reference before releasing the Actor scheduler turn.
- Verification for C.1-F: `:core:compileJava` and `:core:compileTestJava` BUILD SUCCESSFUL; six focused suites 226/226 (LANLocalRoomAuthorityPeerListener 9, LocalRoomAuthority 29, LocalRoomPeerAuthenticationProtocol 6, NativeActorCommandMailbox 28, NativeCombatRuntimeIntegration 136, NativeMoveTransaction 18).
- Forced full Core verification: `:core:test --rerun-tasks` BUILD SUCCESSFUL; 50 JUnit XML reports, 518 tests, 0 failures, 0 errors, 0 skipped.
- Final Git checks: `git diff --check` clean; branch and HEAD unchanged; index has no staged changes; protected Hero.java, Mob.java, levels/WorldSnapshot.java, TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler remain untouched.
- Automated egress/reconciliation verification now passes, but G5/G6 remain OPEN. Do not enable ACTION/MOVE, LAN Start or LAN gameplay and do not describe multiplayer as playable. Physical S9 + second-device LAN testing is still required to prove the live RemoteHero Actor move, host sequence/EventBatch/Snapshot convergence, recipient-bound delivery, reconnect/stale-session fencing and accepted visual tween.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.

---

## Previous checkpoint — 2026-12-08 (Phase 21-C.1-D local Native MOVE sequence finalization)

- Repository: D:\\MyApps\\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. All changes remain local and uncommitted; no staging, commit, push, deploy or CI workflow was triggered.
- Added fail-closed NativeRoomAuthorityPort.commitLocalNativeMoveSequence(expectedSequence, committedSequence). The default returns false. The production SPDNativeRoomAuthorityPort implementation requires the exact contiguous next sequence, current stable complete Native world, current manager watermark and game/render thread.
- Production local sequence commit captures WorldSnapshot.captureLocalRollbackBaseline() after the Actor move has committed, marks the post-move world applied at the next sequence, and advances MultiplayerManager.commitAppliedSequence(). If manager sequence advancement or post-advance world identity validation fails, it restores the old local sequence and the post-move checkpoint; inability to restore throws NATIVE_MOVE_LOCAL_SEQUENCE_ROLLBACK_FAILED.
- LocalRoomAuthority.finalizeNativeMoveCommit() now constructs the recipient-bound receipt/EventBatch/Snapshot/room-state result, commits the host-local sequence before caching the receipt, then caches only the ACTION_ACCEPTED receipt. Exact retry therefore does not rebroadcast the EVENT_BATCH or post-action snapshot.
- Delivery construction or local sequence finalization failure after Actor commit now propagates as ROOM_NATIVE_MOVE_FINALIZATION_FAILED; the Native mailbox Render finalizer quarantines the still-held room lease on a post-Actor-commit finalization failure. It does not convert an ambiguous committed move into a normal denial or release the lease.
- Added tests for the default fail-closed contract, contiguous local sequence commit before receipt caching, receipt-only replay/no duplicate fanout, terminal sequence-commit failure/no receipt cache/lease quarantine, and Render-finalizer failure after Actor commit preventing any subsequent room mutation.
- Verification: forced full gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1 — BUILD SUCCESSFUL, 50 JUnit XML reports, 512 tests, 0 failures, 0 errors, 0 skipped. Targeted move/authority/Actor integration suites: 178/178, zero failures/errors/skips. git diff --check passes; remaining Git output is LF-to-CRLF working-copy warnings only.
- Scope boundary remains important: the asynchronous production LAN NATIVE_MOVE_REQUEST callback is NOT wired yet. LANLocalRoomAuthorityPeerListener.EventHandler.onNativeMoveRequest() still defaults to false and MultiplayerManager.configureLocalLanHost() has no override, so the listener remains fail-closed with NATIVE_MOVE_EXECUTOR_NOT_CONNECTED. The local sequence hook does not by itself make remote gameplay usable.
- G5/G6 remain OPEN. ACTION/MOVE, LAN Start/gameplay enablement and any claim of playable multiplayer remain disabled. No physical S9, second-device, emulator, ADB or two-peer test was performed. The next slice is to connect the authenticated LAN MOVE admission/lease to the exact RemoteHero Actor mailbox through an async completion callback, retain final Render ownership until room finalization/delivery, and add listener/manager integration tests before any enablement.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.

---

## Previous checkpoint — 2026-12-07 (Phase 21-C.1-C deferred disconnect)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; shared HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829.
- LocalRoomAuthority.disconnectAsync(Session) returns CompletionStage<Result>. During an active room-wide NativeMutationLease it immediately revokes commit permission, deduplicates repeated disconnect notifications per authenticated connection, and queues all room/member/publisher/world effects until the exact lease is released after Actor rollback/unwind on the game/render thread.
- Lease release drains queued disconnects on the game thread and completes their futures outside the authority monitor. Wrong-thread/stale lease release cannot apply deferred room changes. Legacy synchronous disconnect fails closed during a lease with ROOM_NATIVE_MUTATION_IN_PROGRESS.
- LANLocalRoomAuthorityPeerListener uses disconnectAsync from peer disconnect and reject paths, then dispatches final deliveries/events through GameThreadDispatcher. LocalRoomAuthorityCommandPort now offers disconnectAsync and chains its compatibility disconnect callback to completion.
- LocalRoomAuthority.handleAsync(Session, NetworkMessage, Executor) now provides non-blocking dispatch of the existing lifecycle/control contract to the owner game thread; wrong-thread execution and rejected dispatch fail closed. LAN authenticated command handling consumes this CompletionStage and re-enters GameThreadDispatcher before callbacks/delivery.
- Latest Unlazy G1 after handleAsync: 203 focused tests, 0 failures/errors/skips (LocalRoomAuthority 24, LAN peer listener 8, Mailbox 25, Combat 128, MoveTransaction 18). G2: Core 493/493, Headless 2/2; Android Debug BUILD SUCCESSFUL; 51 Gradle tasks (9 executed, 42 up-to-date). APK 37,215,425 bytes; SHA-256 3E619C1E9E45CC70F1A1DB85C07500E7403916058BC0A3AC760CDC6CB0C977A0.
- G3 diff check and G4 branch/protected-path guard passed. Staging index remains clean. No protected paths or server source changed.
- Partial boundary only: handleAsync/Actor-authority command coordinator, lease use from submitAuthoritative, integrated Actor-thread rollback/commit and game-thread lease release, production commitMove, Receipt/PLAYER_MOVED/Snapshot/EventBatch, exactly-once peer fan-out, Sprite tween and two-device test remain open. ACTION/MOVE is disabled.
- Dedicated project memory: D:\Tools\MCP\Memory\data\projects\المشروع\memory.jsonl (separate from primary data\memory.jsonl). Update this file after each verified stage.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.

---
# Previous checkpoint — 2026-12-07 (Phase 21-C.1-B room-wide Native mutation lease)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; shared HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829.
- New implementation slice: LocalRoomAuthority.NativeMutationLease is one exclusive lease for the whole room, bound to the exact authenticated Session and Member plus current Co-op world identity (seed, sequence, depth, branch, publisher ID and term).
- The lease admits only a live connected member in an active COOP_DUNGEON match with enough connected members and a complete stable branch-0 world. Lifecycle messages are rejected while the reservation is held.
- Disconnect/room close revokes the continuation token but does not clear the room reservation. The exact lease must be released on the game/render thread after the owning Actor has unwound. Actor-side validation uses only volatile token state; full world/session revalidation is game-thread-only.
- Focused Unlazy G1: 193/193 tests, zero failures/errors/skips (LocalRoomAuthority 22, Mailbox 25, Combat 128, MoveTransaction 18).
- Unlazy G2: Core 491/491, Headless 2/2, Android Debug BUILD SUCCESSFUL; 51 tasks, 7 executed and 44 up-to-date. APK 37,213,223 bytes; SHA-256 E1830EC768F12875E8EBD592A1C1634EA17C5255C3EE61AFA468DF491A2CB736.
- Unlazy G3/G4 passed. No protected source files changed. No staging, commit, push, CI or deploy.
- This is a reservation foundation only. It is not wired to submitAuthoritative, MessageRouter or the LAN peer listener; handleAsync, deferred disconnect, production commitMove, Receipt/EventBatch/Snapshot fan-out and two-device proof remain open. ACTION/MOVE stays disabled.
- Dedicated project memory is separate at D:\Tools\MCP\Memory\data\projects\المشروع\memory.jsonl. Keep this project file independent from the primary D:\Tools\MCP\Memory\data\memory.jsonl and update the project file after each verified stage.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.

---
# Previous checkpoint — 2026-12-07 (Phase 21-C.1 async authority handoff)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; last shared HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829.
- Worktree contains extensive uncommitted source, test and documentation changes. Do not reset, clean, stash, overwrite, stage unrelated files, commit, push or deploy without explicit user authorization. A server/** push may trigger deployment; inspect deploy-server.yml before any future push.
- NativeActorCommandMailbox now supports AsyncRenderCompletion<T> and submitAsync(). It retains the per-RemoteHero reservation while a CompletionStage is pending, then re-dispatches completion through Render before the owner Actor continuation. Actor.submitNativeActorCommandAsync() exposes this path.
- NativeMoveStepMutation.Prepared.commit() revalidates the owner-thread witness before closing the undo journal; rollback after COMMITTED is rejected.
- NativeMoveStepMailboxTransaction.submitAuthoritative() requires authenticated player identity and a request-context guard, sends an immutable PreparedResult to AuthorityCommitter, distinguishes ACCEPTED from explicit REJECTED, and commits only a NativeMoveTransaction.Commit that passes isValidFor(request). Rejection rolls back normally. Timeout, transport failure, stale context or malformed accepted commit rolls back and terminally fails the mailbox.
- Focused tests: NativeActorCommandMailboxTest 25/25; NativeCombatRuntimeIntegrationTest 128/128; NativeMoveTransactionTest 18/18 = 171 tests, zero failures/errors/skips. Full G2: Core 488/488; Headless 2/2; Android Debug APK BUILD SUCCESSFUL, 37,210,029 bytes, SHA-256 3E69772AFF1C7B186B120724B47F61D7F144D10A71FF0C09FF32BA89A72ADD46.
- Unlazy native MOVE safety: G1-G4 PASS; G5/G6 OPEN. git diff --check passes; the exact protected-path guard passes.
- Critical remaining boundary: submitAuthoritative() is not wired into LocalRoomAuthority or MessageRouter; SPDNativeRoomAuthorityPort.commitMove() still defaults to null. No production MOVE ingress, room-wide mutation lease, server receipt/EventBatch/post-action Snapshot, all-peer delivery, accepted Sprite tween or two-device proof exists. MOVE/ACTION remains disabled.
- Next implementation: asynchronous LocalRoomAuthority.handleAsync plus peer-listener routing; bind authenticated Session/Member to the exact RemoteHero; implement a room-wide mutation lease; then create the actual asynchronous SPDNativeRoomAuthorityPort result and exactly-once peer fan-out. Never synchronously block Render waiting for Actor.
- Dedicated project memory is maintained through Magd Local MCP at D:\Tools\MCP\Memory\data\memory.jsonl, separate from the main memory. Continue recording verified milestones, exact test counts and SHA values.
- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task id 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open.

---
## ACTIVE PROJECT CHECKPOINT - 2026-12-07 (COOP SNAPSHOT ROSTER MINIMUM + POST-ACTION CONTRACT)

- Repository: majd7772233-a11y/shattered-pixel-dungeon-ar. Branch: multiplayer-framework-core-14118577486727081892. HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829; source/test/docs work is local, unstaged and uncommitted.
- Added a required Commit.postActionSnapshot (NetworkMessage) to NativeMoveTransaction. The old three-argument constructor remains source-compatible but deliberately cannot validate a commit without the snapshot.
- Commit validation now requires a server-authored SNAPSHOT envelope at the exact committed sequence, a nonempty bounded snapshot correlation ID, and a bounded payload. Its payload must match the pinned run seed, depth, sequence and the currently supported COOP_DUNGEON mode.
- Request now carries the independently captured expectedLevelSeed as well as the pinned run seed. The legacy constructor without a floor seed is invalid for Native commit validation. The snapshot's inner Level depth/branch/floor seed must match the request; the actual Level JSON is then checked by SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot.
- The post-action snapshot must contain 2-4 unique player IDs, bounded valid positions, the moved player at the requested target in ALIVE state, and the expected publisher. This closes the prior gap where WorldState.completeSnapshot == true was accepted without any serialized snapshot.
- The post-action roster lower bound now enforces 2-4 players, matching RoomAuthorityRules.COOP_DUNGEON minPlayers=2. Added rejectsSinglePlayerSnapshotEvenWhenMoverIsPublisher, which constructs a fully correlated single-player case where the mover is also the publisher so rejection isolates the minimum-roster guard. NativeMoveTransactionTest: 18/18, zero failures/errors/skips. Earlier related focused classes remain at NativeActorCommandMailboxTest 22, NativeCombatRuntimeIntegrationTest 124, LocalRoomAuthorityTest 19.
- Full G2 after the roster correction: :core:test :core:headlessTest :android:assembleDebug BUILD SUCCESSFUL; 51 tasks (7 executed, 44 up-to-date). Core 49 XML reports / 481 tests; Headless 1 report / 2 tests; 483 total, zero failures/errors/skips. Android Debug APK android/build/outputs/apk/debug/android-debug.apk, 37,205,955 bytes; SHA-256 C4C56EF0C44B7A00072585157447610B66D0EB9D5E6E1E73FBCD57FECBBACAD9. ANDROID_HOME/ANDROID_SDK_ROOT were set only in the build process; no local.properties was created. git diff --check passed.
- This is still a result-contract validator only. No production MOVE ingress calls it; NativeRoomAuthorityPort.commitMove remains default-null and SPDNativeRoomAuthorityPort has no override. No action execution/rollback-to-authority integration, receipt/event creation, sequence advancement, recipient broadcast or accepted Sprite tween exists. Keep ACTION/MOVE and LAN gameplay fail-closed.
- Previous rollback-only NativeMoveStepMutation / Actor-Render-Actor harness remains diagnostic only. Injected unjournalled Level terrain mutation still yields ROLLBACK_FAILED; no universal world rollback is claimed.
- Protected Hero.java, Mob.java and WorldSnapshot.java remain unchanged; protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain present. server/src unchanged; no staging, commit, push, deploy, emulator, ADB, install, device or two-peer test. WebGPT task 736e12e9-b54c-4b2a-a654-9d28b6d23a50 remains RUNNING/open.

---


## ACTIVE PROJECT CHECKPOINT - 2026-12-06 (PHASE 21-C.1 DELEGATED COMBAT ACTOR INGRESS)

- Repository: majd7772233-a11y/shattered-pixel-dungeon-ar.
- Branch: multiplayer-framework-core-14118577486727081892.
- HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. All work described below is in the existing uncommitted working tree; no commit was created.
- The current working tree contains a production delegated COMBAT_REQUEST route: MessageRouter prepares the exact RemoteHero on Render and submits executeCombatRequestOnActorThread through Actor.submitNativeActorCommand(), which delegates to NativeActorCommandMailbox.submit(). This is a narrow combat ingress, not a generic adapter for every RemoteHero action and not a native MOVE executor.
- Added stale-request fencing: capture the COMBAT_REQUEST envelope sequence and Dungeon branch before queueing; revalidate them with session generation, level/depth, exact RemotePlayer/RemoteHero identity and Actor membership when the Actor operation begins and immediately before restoring attacker state. A mismatch fails closed and requests RESYNC.
- Added NativeActorCommandMailboxTest.actorSubmissionFacadeDelegatesToBoundMailbox to verify that the Actor facade submits to the bound mailbox, the operation runs on the owner Actor thread, and completion is dispatched through the Render executor.
- Current dirty RemoteHero implementation also overrides ranged reach to use that RemoteHero's own weapon rather than Dungeon.hero's weapon; NativeCombatRuntimeIntegrationTest has a local-vs-remote equipment regression. Existing Native MOVE preflight/witness work remains read-only/freshness-only and has no rollback image or commit executor.
- Forced targeted run: :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeActorCommandMailboxTest --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest --no-daemon --rerun-tasks. BUILD SUCCESSFUL; 8 Gradle tasks executed. JUnit XML: NativeActorCommandMailboxTest 22 tests, NativeCombatRuntimeIntegrationTest 115 tests; 137 total, 0 failures, 0 errors, 0 skipped.
- git diff --check passed. Protected tracked Hero.java, Mob.java and WorldSnapshot.java had no diff. Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain present and untouched.
- No Worker test, full CI workflow, hosted service, deploy, emulator, ADB, physical device or two-peer test was run. No staging, commit, push or deployment occurred. WebGPT task 736e12e9-b54c-4b2a-a654-9d28b6d23a50 remains RUNNING/open.

---

## VERIFIED PROJECT CHECKPOINT - 2026-12-05 (REMOTE SPRITE HEADLESS CAMERA FIX)

- Parent: `3659e2239156442a566661b09f6e07f18f749e8c`.
- Exact-head run [47540705042](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47540705042)
  compiled production sources but failed the new sprite ownership test because Camera.main was null
  in Core headless mode. Gradle reported 454 tests completed, 1 failed; Backend and Durable Object
  jobs passed.
- The test fixture now supplies a minimal 1x1, zoom-1 Noosa Camera while constructing the remote
  HeroSprite and restores the previous Camera.main in finally. This is test-only setup; production
  sprite and camera behavior are unchanged by the correction.
- Remote sprite ownership implementation remains at `3659e2239156442a566661b09f6e07f18f749e8c`.
  The follow-up test/docs correction is 7243facd00ed4a910e39b96de645cb028d90ec54; exact-head run 47541104933 passed all three jobs.
- WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` remains RUNNING/open.

---

## VERIFIED PROJECT CHECKPOINT - 2026-12-05 (REMOTE HERO SPRITE OWNERSHIP / CAMERA ISOLATION)

- Parent HEAD: `2d979da4fdb207eeab27594df4311cc5bb02a6db`.
- Added an explicit `HeroSprite(Hero)` constructor. The no-argument constructor remains the
  local `Dungeon.hero` path; remote sprites now link directly to their supplied RemoteHero.
- HeroSprite armor/animation initialization reads the linked Hero's tier and alive state. Camera
  pan-follow on place/move/jump is restricted to the exact local Hero, so remote movement cannot
  pull Camera.main away from the local player.
- Added `CharSprite.link(Char,int)` for explicit facing. Remote sprite construction uses this
  overload to avoid consuming the shared dungeon RNG stream.
- GameScene.refreshRemotePlayerSprites no longer constructs a local HeroSprite and re-links it to
  the remote actor. It creates the sprite for the exact RemoteHero owner once.
- Added `remoteHeroSpriteConstructionKeepsTheLocalHeroSpriteOwnedByTheLocalHero`, a headless
  regression for local/remote sprite pointer isolation and remote Group attachment.
- This repairs a visual ownership hazard required before MOVE animation. It does not implement
  Native MOVE execution, a complete SPD before-image, authority commit, room sequence/event
  advancement or peer delivery. ACTION/MOVE and LAN gameplay remain fail-closed.
- Exact-head CI run 47541104933 passed all three jobs on 7243facd00ed4a910e39b96de645cb028d90ec54. WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` remains RUNNING/open.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (ACTOR CONTINUATION FAILURE-PATH ROLLBACK VERIFIED)

- Code/test/docs implementation SHA: `02f299c2ff72e6f479c49d68fc9d283f2fcc5c3f`.
- The first exact-head run [47538254434](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47538254434)
  exposed a compile error: the markActorContinuationReady helper was removed by the execute()
  replacement range. The follow-up compile correction is `c9dcdb773e8b92e9bdf534cbae35e2c372331531`.
- Exact-head run [47538432077](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47538432077)
  completed **SUCCESS** on `c9dcdb77`: Backend typecheck/tests, Durable Object SQLite rollback/eviction,
  and Android debug APK compile all passed.
- Android log confirms `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`;
  Gradle reported `BUILD SUCCESSFUL` with 61 actionable tasks.
- NativeActorCommandMailboxTest declares 20 @Test methods (the CI log did not print an aggregate
  JUnit total). Three new regressions construct a NativeMoveMutationJournal, mutate a test state,
  and force dispatcher rejection, Render callback failure, or context invalidation. Each verifies
  the Actor-thread continuation rolls back the state before the owner wait reports the failure.
- Failure/invalidation now preserve in-flight commands with Actor-thread continuations and deliver
  the first terminal/cancellation cause to the continuation. Reservations release only after the
  continuation returns. Continuation failures remain terminal.
- This is still mailbox/journal infrastructure only. No production SPD MOVE caller, complete
  Hero/Level/Sprite before-image, authoritative event/sequence commit or peer delivery exists.
  ACTION/MOVE and LAN gameplay remain fail-closed.
- WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` remains RUNNING/open.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (CONTINUATION FAILURE-PATH COMPILE FIX)

- Parent: `02f299c2ff72e6f479c49d68fc9d283f2fcc5c3f`.
- Exact-head run [47538254434](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47538254434)
  failed at `:core:compileJava`: three unresolved markActorContinuationReady(Command, Throwable)
  references. The new tests did not run.
- Cause: replacing the complete execute() block also removed the helper that had been inserted
  immediately before dispatchCancellation(). The next commit restores it after execute() and removes
  the duplicated Javadoc marker.
- Failure-path design remains: Render dispatch rejection, Render callback failure and context
  invalidation must reach the exact owner Actor-thread continuation; only after it returns may the
  reservation release. Three journal rollback tests are present but still await compilation/testing.
- No production MOVE caller or playable Native movement is enabled. WebGPT remains RUNNING/open.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (ACTOR CONTINUATION FAILURE-PATH ROLLBACK)

- Parent: `f02d8e4bad8beff75d714ee4c020cc665388e6e4`. The ordinary two-stage Render-to-Actor handoff passed exact-head CI run
  [47537048420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47537048420)
  on `cb7dd50476a31c0cf552e1951c5ead674d8882f3`; docs-only pin
  `f02d8e4bad8beff75d714ee4c020cc665388e6e4` passed run
  [47537307289](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47537307289).
- Review found the first handoff draft skipped the continuation on Render dispatch rejection,
  Render callback failure and context invalidation. Those paths could strand an Actor-thread-owned
  NativeMoveMutationJournal.
- Follow-up retains those in-flight commands, passes the first terminal/cancellation failure to the
  owner-thread continuation, and releases the reservation only after it returns. Continuation
  failure remains terminal.
- Added three NativeMoveMutationJournal-backed tests forcing dispatcher rejection, Render callback
  failure and context invalidation; each proves rollback before the wait reports failure.
- This is still mailbox infrastructure only. No actual SPD MOVE caller, complete before-image,
  event/sequence commit or recipient delivery is enabled. Exact-head CI required.
- WebGPT task remains RUNNING/open.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (TWO-STAGE ACTOR/RENDER HANDOFF VERIFIED)

- Branch: `multiplayer-framework-core-14118577486727081892`.
- Code/test/docs SHA: `cb7dd50476a31c0cf552e1951c5ead674d8882f3`.
- Exact-head GitHub Actions run
  [47537048420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47537048420)
  completed **SUCCESS** on that SHA. Backend typecheck/tests, Durable Object SQLite rollback/eviction,
  and Android debug APK compile all passed.
- Android ran `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`; Gradle reported
  `BUILD SUCCESSFUL` with 61 actionable tasks. The workflow did not print an aggregate JUnit count.
- `NativeActorCommandMailboxTest` declares 17 @Test methods. The two new cases prove:
  - Render completion callback runs first on the supplied render dispatcher, then an optional
    continuation runs on the exact owner Actor thread.
  - The in-flight reservation remains held through that continuation and is released only after it
    returns.
  - A throwing Actor continuation fails closed, closes the mailbox, releases the reservation and
    wakes the Actor waiter with the terminal cause.
- This returns the decision to the Actor thread so a future thread-confined
  `NativeMoveMutationJournal` may commit/rollback on its creating thread, never from Render callback.
- Scope remains infrastructure only: no production Native MOVE caller, no complete SPD Hero/Level
  before-image, no rollback of live game state, no event/sequence commit and no all-recipient delivery.
  `NativeMoveStepPreflight` remains read-only, `commitMove` remains unimplemented, ACTION/MOVE/LAN
  gameplay remain fail-closed.
- Parent Sprite/preflight correction at code SHA `0beae62e177329b028d18daa119b44e683d9d20c`
  also passed run 47536526131.
- Protected sources `Hero.java`, `Mob.java`, `WorldSnapshot.java` and protected untracked paths
  `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` / `server/.wrangler/` remain untouched.
- WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` remains RUNNING/open. Do not close it.

---

## VERIFIED PROJECT CHECKPOINT - 2026-12-05 (TWO-STAGE ACTOR/RENDER RETURN)

- Current parent: `c574524f4878c76017f1e85dc352eaa7e772c31c` on
  `multiplayer-framework-core-14118577486727081892`.
- Parent preflight fix code SHA `0beae62e177329b028d18daa119b44e683d9d20c` passed exact-head run
  [47536526131](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47536526131)
  across all three jobs. The docs-only pin is `c574524f4878c76017f1e85dc352eaa7e772c31c`.
- NativeActorCommandMailbox is extended with an optional Actor-thread continuation after the
  Render-thread completion callback. The Render callback validates/prepares the result; the mailbox
  retains the in-flight reservation until awaitRenderCompletion() executes the continuation on the
  exact owner Actor thread. Only that continuation may commit/rollback an Actor-thread-owned
  NativeMoveMutationJournal. A thrown continuation is terminal.
- Added renderDecisionReturnsToOwnerActorThreadBeforeReservationRelease and
  actorContinuationFailureClosesMailboxAndFailsWaiter. NativeActorCommandMailboxTest declares
  17 @Test methods on the new code head.
- Sprite preflight remains a final check after logical legality. The headless modifier fixture
  attaches its Sprite only after Buff setup/cleanup; parent exact-head tests pass with this ordering.
- Exact-head CI for this combined mailbox follow-up passed in run 47537048420 on cb7dd50476a31c0cf552e1951c5ead674d8882f3.
- No production MOVE caller, complete SPD before-image/rollback, event/sequence commit or recipient
  delivery is enabled. ACTION/MOVE/LAN remain fail-closed.
- WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` remains RUNNING/open.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (NATIVE MOVE PREFLIGHT SPRITE GATE VERIFIED)

- Code/test/docs commit: `de82c00ddfb747bb4921ad7243fcf37502a93c42` added the live linked CharSprite
  and stationary-tween checks to NativeMoveStepPreflight with six focused tests.
- Exact-head run [47535963414](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47535963414)
  exposed five legacy fixture assertions masked by an early sprite check. The follow-up
  `dfac8cb23e7f87d53e7d7b3cac7134bac0a9f114` moved the sprite check to the final gate and
  preserved specific terrain/modifier/occupancy rejection results.
- Follow-up `0beae62e177329b028d18daa119b44e683d9d20c` moved the test Sprite attachment until after
  Vertigo/GreaterHaste setup so Char.add() does not invoke localized status UI in the Core headless
  fixture. The final otherwise-valid test still has a live linked Sprite.
- Exact-head GitHub Actions run
  [47536526131](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47536526131)
  completed **SUCCESS** for Backend typecheck/tests, Durable Object SQLite rollback/eviction and
  Android debug APK compile. Android ran `:core:test`, `:core:headlessTest` and
  `:android:assembleDebug`; Gradle reported `BUILD SUCCESSFUL` with 61 actionable tasks.
- This remains a preflight fence only: no before-image of live SPD objects, no production caller,
  no MOVE executor, no Native world mutation, no rollback of a real move, no event/sequence commit,
  and no recipient delivery. Keep ACTION/MOVE and LAN Start disabled.
- WebGPT task remains RUNNING/open.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (HEADLESS SPRITE FIXTURE ORDER)

- Parent: `dfac8cb23e7f87d53e7d7b3cac7134bac0a9f114`.
- The first rejection-priority fix moved the Sprite check to the final preflight condition and
  restored the existing movement rejection assertions. The next exact-head CI then exposed one
  test-fixture-only issue: adding Vertigo/GreaterHaste after attaching a CharSprite invoked the
  normal localized status path, but the headless Core fixture does not load message bundles.
- The integration test now attaches the CharSprite after buff setup/cleanup and before the final
  otherwise-valid evaluation. Runtime behavior and the Sprite safety gate are unchanged.
- Exact-head CI is still required. No movement executor, real rollback capture, event/sequence
  commit or peer delivery is enabled.
- WebGPT task remains RUNNING/open.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (NATIVE MOVE PREFLIGHT REJECTION PRIORITY FIX)

- Parent: `de82c00ddfb747bb4921ad7243fcf37502a93c42`.
- The exact-head run [47535963414](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47535963414)
  failed five existing NativeCombatRuntimeIntegrationTest assertions because the newly added
  sprite gate ran before terrain/modifier/occupancy checks and masked their specific rejection
  reasons.
- Follow-up: move sprite validation to the final preflight gate, after all actor-state, geometry,
  FOV and environment checks. Attach a live linked CharSprite to a Group only in the two fixtures
  that assert a legal move; invalid-case fixtures retain their expected specific errors.
- The sprite requirement is not weakened: otherwise-valid movement remains rejected if the exact
  RemoteHero has no live stationary linked sprite attached to a Group.
- No executor, Native SPD mutation, rollback capture, commit/event/sequence or peer delivery is
  added. Exact-head CI is the acceptance gate.
- WebGPT task remains RUNNING/open.
  
---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (NATIVE MOVE SPRITE PREFLIGHT FENCE; NO EXECUTOR)

- Parent: `65928f37480ee47f055d2de4d018dd7572c88855` on `multiplayer-framework-core-14118577486727081892`.
- Added sprite-lifecycle checks to NativeMoveStepPreflight: the exact RemoteHero must have a live,
  non-destroyed CharSprite linked back to that actor and attached to a Group; an already-moving
  sprite is rejected. Rejections are ACTOR_SPRITE_UNAVAILABLE and ACTOR_SPRITE_MOVING.
- Added six isolated NativeMoveStepPreflightTest cases. The movement path source audit confirms
  Hero.move() delegates to Char.move()/Level.occupyCell(), while CharSprite.move() creates a
  PosTweener under sprite.parent. The test gate protects against missing/overlapping visual motion.
- This does not create a before-image or move executor. Existing NativeMoveMutationJournal remains
  a generic actor-thread rollback primitive only. No real SPD object rollback, ACTION, MOVE,
  EVENT_BATCH, sequence commit or peer delivery was enabled.
- Exact-head CI is required before acceptance. WebGPT task remains RUNNING/open.
  
---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (NATIVE MOVE ROLLBACK JOURNAL FOUNDATION VERIFIED)

- Branch: `multiplayer-framework-core-14118577486727081892`.
- Starting parent: `9be16637976f26f7289cd13b6075dd9226a73f24`.
- Implementation/test/docs commit: `e603f834a387a8a438270a78931b4dd76be2db75`.
- Exact-head GitHub Actions run [47535116134](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47535116134)
  completed **SUCCESS** on that SHA. Backend typecheck/tests, Durable Object SQLite rollback/eviction
  and Android debug APK compile all passed. Android ran `:core:test`, `:core:headlessTest` and
  `:android:assembleDebug`; Gradle reported `BUILD SUCCESSFUL` with 61 actionable tasks. The log
  did not print an aggregate JUnit count.
- Added `NativeMoveMutationJournal` with eight focused tests. It is owner-thread confined, registers
  before-image restoration before forward mutation, rolls back in reverse order, attempts all
  compensations, and latches ROLLBACK_FAILED if any restore fails.
- This is only a journal primitive. It has no production caller and captures no Native SPD state
  automatically. NativeMoveStepPreflight remains read-only, NativeRoomAuthorityPort.commitMove
  remains default-null, SPDNativeRoomAuthorityPort has no move override, and no ACTION/MOVE,
  sequence/event or recipient delivery is enabled.
- The next docs-only checkpoint pins this code SHA and exact-head CI. Protected source/untracked paths
  remain untouched. WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` remains RUNNING/open.

---

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (PRODUCTION ACTOR SCHEDULER BARRIER VERIFIED)

- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`.
- Working branch: `multiplayer-framework-core-14118577486727081892`.
- Latest tested code SHA: `f1653321759a9034a83906753bb9d4c07568bbb4`.
- Latest exact-head GitHub Actions run:
  [47534074057](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47534074057)
  completed **SUCCESS** on that exact SHA. Backend typecheck/tests, Durable Object SQLite rollback/
  eviction and Android debug compile all passed. Android job ran `:core:test`,
  `:core:headlessTest`, and `:android:assembleDebug`; Gradle reported `BUILD SUCCESSFUL`
  with 61 actionable tasks. The successful log does not print an aggregate JUnit count, so no total
  test count is claimed.
- Current `NativeActorCommandMailboxTest` contains 15 @Test methods, including real
  `Actor.process()` regressions for:
  - consuming a command only on the exact scheduled `RemoteHero` turn after its normal `act()`;
  - keeping `Actor.processing()` true while waiting for render-thread completion;
  - preserving the one-`TICK` cooldown increase before executing the command;
  - stopping the production scheduler on terminal mailbox infrastructure failure.
- Production binding:
  - `Actor.process()` captures the mailbox bound to its exact Actor thread, validates it before
    selecting another actor, and consumes a mailbox command only for the selected RemoteHero.
  - `RemoteHero.act()` remains unchanged: spends exactly `TICK` and returns true.
  - The scheduler retains `current` during the render completion barrier; interruption does not
    release the reservation or admit another turn.
  - `GameScene` creates the mailbox before starting Actor Thread. Its context guard captures the
    exact GameScene object, current Level object, sessionGeneration and teardown state.
  - `GameScene.destroy()` invalidates the mailbox before requesting thread exit and waits for the
    Actor thread to terminate. Terminal failures block automatic restart and disable cell input for
    that scene; lifecycle invalidation is distinct and does not poison a subsequent scene/session.
  - `runForActor()` admission is serialized with context invalidation, so stale pending work cannot
    cross into in-flight execution after invalidation wins the lock.
- Follow-up commits after the previous mailbox checkpoint:
  - `763f41b2a56ed5c58ff081f1198296a0da5fb38a` — production Actor/GameScene binding and tests.
  - `b939dd1c6ea19774249153a1069350b3e2706d4a` — preserve distinct context-invalidated error.
  - `a17cecbeec172167607a81ca53ed1a478bfe273b` — serialize actor command admission with invalidation.
  - `f1653321759a9034a83906753bb9d4c07568bbb4` — headless Game singleton guard and improved diagnostics.
- Earlier lifecycle mailbox groundwork at `9b27ff781980dd38e4df2158e17e12297f8bb6d6` and
  `97636d9bf7fdbab17e16ab389dcaba68b5773f2f` also passed exact-head CI runs 47529873271 and
  47530061486 respectively.
- Scope boundary: scheduler/mailbox infrastructure is wired and tested, but no production command
  submitter is connected to actual multiplayer actions. No Native MOVE/ACTION executor, transaction
  rollback journal, EVENT_BATCH/sequence commit, recipient-bound delivery or LAN Start enablement
  was introduced. Network gameplay remains fail-closed pending those layers.
- No emulator/ADB/physical-device/two-client gameplay acceptance is claimed.
- Protected untracked `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` and
  `server/.wrangler/` remain excluded and untouched. Protected sources `Hero.java`, `Mob.java`
  and `WorldSnapshot.java` were not modified.
- WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` /
  token `652b77e3-a7f9-4139-9b6f-35d6f4e8a923` remains RUNNING/open. Never close it unless explicitly
  instructed.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (NATIVE MAILBOX LIFECYCLE-CONTEXT FENCE)

- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`; branch:
  `multiplayer-framework-core-14118577486727081892`.
- Starting parent: `fe8e3a5b775a51b553270b78ccce33d73bbfed2c`.
- Part 4 groundwork implementation commit:
  `9b27ff781980dd38e4df2158e17e12297f8bb6d6` — adds an optional
  `BooleanSupplier` context guard to `NativeActorCommandMailbox`, checks it before
  command consumption and immediately before render completion/cancellation callbacks, and
  invalidates stale mailboxes without invoking callbacks into an expired context.
- Follow-up hardening commit:
  `97636d9bf7fdbab17e16ab389dcaba68b5773f2f` — makes context invalidation a distinct state.
  `awaitRenderCompletion()` and `runForActor()` now reject an invalidated context with
  `NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED`; queued callbacks are suppressed after explicit
  invalidation. Added a regression proving a blocked Actor waiter wakes with that error.
- `NativeActorCommandMailboxTest` now declares 13 test methods. No aggregate test count is
  claimed; the workflow does not print a JUnit aggregate count.
- Exact-head CI run [47529873271](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47529873271)
  passed for commit `9b27ff7`: Backend typecheck/tests, Durable Object SQLite rollback/eviction,
  and Android debug compile all succeeded.
- Exact-head CI run [47530061486](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47530061486)
  passed for commit `97636d9`: all three jobs succeeded. Android job ran
  `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`; Gradle reported
  `BUILD SUCCESSFUL` with 61 actionable tasks.
- **Scope boundary:** this is a tested mailbox-level context fence, not yet active GameScene/session
  protection. Part 3 still must bind the mailbox to Actor.process(); then GameScene must supply
  a guard capturing the exact owning GameScene identity and MultiplayerManager
  `sessionGeneration`, and call `invalidateContext()` at the start of `destroy()`.
  No movement executor, rollback journal, EVENT_BATCH/sequence commit, recipient delivery or
  ACTION/MOVE enablement was added.
- No emulator/ADB/physical-device or two-client gameplay test was run. LAN Start remains gated.
- Protected untracked paths `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` and
  `server/.wrangler/` remain excluded and untouched. Protected source files Hero.java,
  Mob.java and WorldSnapshot.java were not edited.
- WebGPT token `652b77e3-a7f9-4139-9b6f-35d6f4e8a923` remains RUNNING/open. Do not submit or close it.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (PART 2 CALLBACK ADMISSION SERIALIZATION)

- Parent: 12320a33e8dfceefcaf7ac11a7d951f58dc87660 on multiplayer-framework-core-14118577486727081892. The terminal-failure path already closes the mailbox, clears pending work, releases the failed actor reservation, retains the first cause and wakes waiters.
- This follow-up adds completionLock around each command callback's terminal check and callback body. The shared lock serializes callbacks and linearizes their admission against terminal failure recorded from another thread. Any queued callback entering after the failure observes terminal state, is skipped and releases its reservation.
- Existing nine NativeActorCommandMailboxTest cases cover dispatch rejection, completion callback failure, queued-callback suppression, wait wakeups, owner identity and pending cancellation. This lock-only hardening adds no new test declaration.
- Exact-head GitHub Actions run [47526341006](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47526341006) passed on code SHA `3ddc7dccdbbb1c19948ce14e46bf4b1e64afe223`: Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile all succeeded. Android Gradle log confirms `:core:test`, `:core:headlessTest`, `:android:assembleDebug`, `BUILD SUCCESSFUL`, and 61/61 tasks.
- No Actor.process/GameScene integration, movement, rollback journal, event/sequence delivery or ACTION/MOVE enablement. Next integration must stop Actor scheduling on terminal wait failure while preserving RemoteHero.act TICK semantics.
- Protected temporary batch plan and server/.wrangler remain untracked and untouched.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (PART 2 FOLLOW-UP: SUPPRESS QUEUED COMPLETIONS AFTER TERMINAL FAILURE)

- Parent: df111685b2be3fbe70b6790e3f5a7771889cbc13 on multiplayer-framework-core-14118577486727081892. Part 2 terminal failure state and failure propagation are in place.
- Follow-up hardening: before a queued render completion invokes its callback, it checks whether an earlier callback has already put the mailbox into terminal failure. If so, it skips the callback body and releases only that queued command's in-flight reservation.
- New regression terminalFailureSkipsAlreadyQueuedCompletionCallbacks queues two completions, forces the first callback to fail, and verifies the second callback cannot execute after terminal failure and its waiter observes the original failure.
- NativeActorCommandMailboxTest declares nine tests. Exact-head CI for this follow-up is pending.
- No Actor.process/GameScene integration yet; scheduler stop-on-terminal failure is next. No movement, rollback, event/sequence, recipient delivery or ACTION/MOVE enablement.
- Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (PART 2 MAILBOX TERMINAL FAILURE SEMANTICS)

- Branch: multiplayer-framework-core-14118577486727081892; parent checkpoint: 584d1859662a25fc5b23439ad9748ac93e2118cb. Part 1's conditional awaitRenderCompletion primitive is complete and passed exact-head CI run 47525041065 at f06d015f982da399fe994849c9498315611b29fa.
- Part 2 adds a retained first terminal failure. Render-dispatch rejection and completion/cancellation callback exceptions close the mailbox, clear unstarted commands, remove the affected in-flight reservation as part of the failure transition, notify Actor Thread waiters and make awaitRenderCompletion throw NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE with the original cause. New submissions are rejected.
- Added regression coverage for dispatcher rejection and render completion callback failure, including queued-command cancellation and suppression of already-queued completion callbacks. Operation exceptions delivered to a successful completion callback remain non-terminal by design. NativeActorCommandMailboxTest declares nine tests.
- Exact-head GitHub Actions verification for this part is PENDING. This remains mailbox-level behavior only: no Actor.process/GameScene binding, no movement, no rollback, no event/sequence creation/delivery, and ACTION/MOVE remain fail-closed.
- Next: exact-head CI, then inspect and implement production Actor.process integration with scheduler stop-on-terminal-failure and preserve RemoteHero.act TICK semantics.
- Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain excluded and untouched.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (PART 1 CONDITIONAL NATIVE MAILBOX WAIT)

- GitHub branch: multiplayer-framework-core-14118577486727081892; implementation parent: b4c090187f7aa04285e6b263a6ad8cb4bf4bb46e. This change is limited to the first sub-step of the actor/render barrier; keep the WebGPT task RUNNING/open.
- NativeActorCommandMailbox.awaitRenderCompletion(RemoteHero) is restricted to the exact owner Actor thread. It loops on the actorThread monitor while that actor remains inFlight, rejects a pending command that was not consumed, and rechecks after every wake.
- The new regression holds the render completion callback, sends six repeated actorThread notifications, verifies the Actor thread remains blocked, then releases the callback and verifies the Actor thread resumes only after inFlight is cleared. The owner-thread-only and pending-command contracts are also tested.
- NativeActorCommandMailboxTest declares seven tests. The initial exact-head run 47524848555 on e3960daf27e11c154d5186dc54bfbcadf7da759b exposed a checked-InterruptedException compile error in the pending-command test lambda; it was fixed in follow-up commit f06d015f982da399fe994849c9498315611b29fa.
- Exact-head GitHub Actions run 47525041065 for f06d015f982da399fe994849c9498315611b29fa completed SUCCESS: Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile all passed. Android log confirms :core:compileTestJava, :core:test, :core:headlessTest and :android:assembleDebug; BUILD SUCCESSFUL, 61/61 Gradle tasks. CI did not emit a JUnit aggregate count, so no count is inferred.
- Part 1 is complete as a tested conditional wait primitive only. It is not yet wired into Actor.process() or GameScene. Dispatcher rejection still releases the reservation in the current implementation; part 2 must convert failed dispatch/callback completion into a terminal fail-closed state. No movement, rollback, sequence/event, delivery or ACTION/MOVE enablement.
- This is not yet wired into Actor.process() or GameScene. Dispatcher rejection still releases the reservation in the current implementation; part 2 must convert failed dispatch/callback completion into a terminal fail-closed state. No movement, rollback, sequence/event, delivery or ACTION/MOVE enablement.
- Next: part 2 (terminal failure propagation for dispatcher/callback failures), followed by part 3 (production Actor.process() integration) and part 4 (GameScene/session lifecycle guards).
- Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched and excluded from all commits.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-05 (BATCH 10 MOVEMENT-MODIFIER PREFLIGHT FENCE; NO EXECUTOR)

- WebGPT task token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 / task 736e12e9-b54c-4b2a-a654-9d28b6d23a50: keep RUNNING/open; do not submit or terminate.
- Repository D:MyAppsshattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; parent HEAD bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445. No push, PR, merge, deploy or main-branch operation.
- Batch 10 narrows NativeMoveStepPreflight before any future mutation: reject Vertigo (the legacy Char.move path may redirect the intended cell), GreaterHaste (Hero.getCloser consumes a charge), and FREERUNNER subclass (Hero.getCloser grants Momentum). These actor-state mutations are not covered by a rollback journal.
- NativeCombatRuntimeIntegrationTest adds nativeMovePreflightRejectsUnjournaledMovementModifiers. It checks each rejection and confirms a neutral RemoteHero returns to Rejection.NONE after removing the unsupported modifiers.
- Focused command (preflight + actor-owned FOV): BUILD SUCCESSFUL; 6 tests / 0 failures / 0 errors / 0 skipped. Full NativeCombatRuntimeIntegrationTest class: BUILD SUCCESSFUL; 105 tests / 0 failures / 0 errors / 0 skipped. This is one JUnit class, not the full Core suite.
- This remains a read-only admission guard. No Char.move/occupyCell, Hero.getCloser, scheduler spend, rollback, event creation, sequence commit, delivery or action-handler wiring was added. RemoteHero.act remains passive; LocalRoomAuthority still rejects raw ACTION; LAN Start/gameplay stays disabled.
- Actor-specific scheduler cost, full buff/item effects, Sprite/scene effects, mutation capture/restore, server-authored PLAYER_MOVED/EVENT_BATCH creation and all-recipient room delivery remain open. Next safe increment is to specify/test a bounded mutation journal and prove rollback of every admitted mutation before writing an executor.
- Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched and unstaged.

---
## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 9 ACTOR-OWNED FOV + FAIL-CLOSED MOVE PREFLIGHT; NO MOVE EXECUTOR)

- WebGPT token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923, task 736e12e9-b54c-4b2a-a654-9d28b6d23a50: keep RUNNING/open; do not submit or terminate.
- Repository D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892. Batch 9 started from HEAD 03bdd47bb6dc668618767e441f8c171227448f3e. Implementation/test/docs commit: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 (local only); no push, PR, merge, deploy or main operation.
- RemoteHero.refreshNativeFieldOfView() now recalculates the actor's FOV into its own Char.fieldOfView array. It does not call Hero.act(), Dungeon.observe(), UI updates or write Level.heroFOV. It must be called on the game/render thread and after verifying the RemoteHero belongs to the active level/session.
- EyeOfNewt.visionRangeMultiplier(Hero) calculates the trinket modifier from the supplied Hero's own belongings. Level.updateFieldOfView uses this actor overload for Hero instances; local Hero behavior remains covered. MindVision and heroMindFov branches remain explicitly local-Hero-only; Item.buffedLvl still has existing Dungeon.hero-based Degrade semantics.
- NativeMoveStepPreflight is a read-only, fail-closed preflight. It requires active Dungeon.level, registered/live/unrooted/unparalyzed RemoteHero, source and target on EMPTY/EMPTY_SP floor, adjacent visible target, no other Char, trap, plant, heap or active Blob at the target. It computes visibility into a request-local scratch buffer and leaves the RemoteHero.fieldOfView reference and contents unchanged. It does not call Char.move, change position, spend scheduler time, press a cell, create events, advance sequence or perform rollback.
- Focused command: .\gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.nativeMovePreflight* --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.remoteHeroFieldOfViewIsActorOwnedAndUsesItsOwnEyeOfNewt --no-daemon --console=plain --max-workers=1. Result: BUILD SUCCESSFUL; 5 tests / 0 failures / 0 errors / 0 skipped.
- Full class regression: .\gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest --no-daemon --console=plain --max-workers=1. Result: BUILD SUCCESSFUL in 2m 1s; 104 tests / 0 failures / 0 errors / 0 skipped. This is the full NativeCombatRuntimeIntegrationTest class only, not the entire Core suite.
- No actual Native MOVE execution, scheduler action, occupancy mutation, rollback journal, Native event producer or room delivery exists. SPDNativeRoomAuthorityPort does not override commitMove; LocalRoomAuthority still rejects ACTION; keep RemoteHero.act passive, raw ACTION rejected and LAN Start/gameplay disabled.
- No Android APK, Worker suite, emulator/ADB, device/two-peer LAN or exact-head CI was run in Batch 9. Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched and unstaged.
- Next: design the complete actor-scoped mutation journal and exact Native scheduler/occupancy rollback boundary around this narrow preflight. Do not execute RemoteHero.move or wire ACTION until rollback, event creation and recipient delivery are implemented and tested.

---
## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 8 NATIVE MOVE COMMIT CONTRACT; EXECUTOR STILL FAIL-CLOSED)

- WebGPT token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923, task 736e12e9-b54c-4b2a-a654-9d28b6d23a50: keep RUNNING/open; do not submit or terminate.
- Repository D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892. Batch 8 started from HEAD 4d742cb147920a89a3c325f8951ebba53430e3c9. Implementation/test/docs commit: d021e53eb1471fb61e1170d4aef3ffd9d833449f (local only). No push, PR, merge, deploy or main operation.
- Added NativeMoveTransaction.java as a strict output-contract validator for a single sequenced PLAYER_MOVED commit. Request binds authenticated player/request ID, expected seed/sequence/depth/branch/publisher+term and from/to cells. Commit requires complete post-world snapshot, unchanged world/publisher identity, publisher ready/no pending transition, one contiguous sequence, correlated SERVER ACTION_ACCEPTED and exactly one matching SERVER EVENT_BATCH event.
- Added NativeRoomAuthorityPort.commitMove(Request) as a default method returning null. The production SPDNativeRoomAuthorityPort does not override it. A new test explicitly verifies the default rejects. LocalRoomAuthority's client allowlist and handle path are unchanged: ACTION/LEVEL_DATA/LEVEL_READY remain excluded and raw gameplay remains rejected.
- NativeMoveTransactionTest covers matching commit, malformed identity/coordinates, altered request ID/actor/cells, invalid receipts, wrong message source/type/sequence, empty/duplicate/non-MOVE event batches, world/publisher drift, and fail-closed default port. No Hero/RemoteHero movement or world mutation was executed.
- Focused test command: .\gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeMoveTransactionTest --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.LocalRoomAuthorityTest --no-daemon --console=plain. Final combined run after the default-port regression: BUILD SUCCESSFUL; NativeMoveTransactionTest 11/11 and LocalRoomAuthorityTest 19/19, with zero failures/errors/skips in both reports.
- This is contract scaffolding only, not a playable MOVE implementation or a claim of rollback safety. There is no actor-scoped SPD executor, action snapshot/rollback capture, Native event producer, all-member delivery, or positive movement acceptance test. Do not call Hero.act/getCloser on RemoteHero or swap Dungeon.hero. Keep ACTION rejected and LAN Start/gameplay disabled.
- No full Core suite, Android APK, Worker suite, device/emulator/ADB, two-peer LAN or exact-head CI was run in Batch 8. The Batch 6 full verification listed below remains historical, not current-head evidence.
- Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched and unstaged.
- Next: build an actor-scoped Native step that preserves per-actor FOV and explicitly rejects hazardous occupancy/effects before mutation; add a real rollback boundary and only then let SPDNativeRoomAuthorityPort produce the commit and room deliveries. Do not wire ACTION before all of those behaviors are tested.

---
## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 7 NATIVE MOVE ACTOR-CONTEXT AUDIT; NO ACTION COMMIT)

- WebGPT token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923, task 736e12e9-b54c-4b2a-a654-9d28b6d23a50: keep RUNNING/open; do not submit or terminate.
- Branch multiplayer-framework-core-14118577486727081892. Current docs HEAD: 9c648c2f6b37adb8dfebf740ddbd72330d76369f (Batch 7 documentation commit). Previous docs baseline before the audit: 089cba91a30d4c835304d6cc212769dc8f7dcc57. Latest source implementation commit: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850; Batch 6 docs commit: e972469829b60a431454157737e999b7e7944629. Batch 7 is a source audit only; no implementation code changed. No push/PR/merge/deploy/main operation.
- Door enter/leave are shared tile mutations. Server movement validation allows DOOR(5)->OPEN_DOOR(6) at MOVE target and OPEN_DOOR(6)->DOOR(5) at MOVE source, verifies native tile flags, and rejects unrelated map edits. Remote PLAYER_MOVED updates remote position/sprite only; the publisher snapshot syncs the shared tile.
- Added test for closing the open door when leaving its source cell. Focused door-open, door-close and Chasm safe-landing tests pass 3/3.
- Chasm FALL is a room-wide transition. The server validates authenticated intent against trusted player/level state, requires a connected publisher and no pending transition, validates a safe destination, and waits for all connected living players to become transition-ready before committing depth and player states. Every peer runs the native fall path on its own local Dungeon.hero.
- RemoteHero does not have individual fall support. Chasm jump uses static UI confirmation; heroFall/heroLand/InterlevelScene remain Dungeon.hero-bound. RemoteHero.act stays passive. Do not swap Dungeon.hero.
- Protocol parity is repaired: protocol/schema.json now contains all 31 Java MessageType values in order and all 23 NetworkActionType values. The five ROOM_AUTH_* transport frames and HERO_SELECT are known non-inbound Worker types, not newly accepted requests; Android MessageRouter has explicit non-routed decisions for all six.
- Current verification: server npm test passes all six static contract guards plus Vitest 11 files / 509 tests / 0 failures. Core :core:test passes 45 JUnit reports / 402 tests / 0 failures/errors/skips; NativeCombatRuntimeIntegrationTest is 99/99 and the expanded non-inbound router regression passes. Android :android:assembleDebug passes (46 tasks: 5 executed, 41 up-to-date); APK 37,177,235 bytes, SHA-256 09CA4F4ED3B51147419E020E67BCC878990BA2E2B97C833CB7701579C3524A08; apksigner v1/v2 true; Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1. No local.properties created.
- Keep raw ACTION rejected and LAN gameplay disabled. No actor-scoped MOVE transaction, rollback or EVENT_BATCH producer exists. No physical device/two-peer or exact-head CI run.
- Batch 7 Native MOVE audit (source implementation baseline 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850; audit began at docs HEAD 089cba91a30d4c835304d6cc212769dc8f7dcc57): Hero.act movement tracking is exact-local-Dungeon.hero-only and publishes after the move through the Internet legacy ACTION + LEVEL_DATA snapshot path. RemoteHero.act remains passive. Hero.getCloser is private and has Chasm static/global fall handling; Hero.fieldOfView is normally initialized by local Hero.act, while getCloser/search require it. Level.occupyCell hard-presses all Hero cells; Plant.trigger and several plants still read/mutate Dungeon.hero or shared scenes. LocalRoomAuthority.handle rejects ACTION through its lifecycle-only allowlist, and NativeRoomAuthorityPort has no commitAction API.
- Decision: do not call Hero.act/getCloser on RemoteHero, do not swap Dungeon.hero, do not expose ACTION or Start. A safe implementation must first introduce actor-scoped movement/FOV and explicitly fenced world effects, then a render-thread NativeRoomAuthorityPort action transaction with rollback, contiguous EVENT_BATCH creation, correlated receipt and recipient-bound delivery to host plus guests. Pit/chasm, traps, plants and other unaudited side effects remain out of scope until each is actor-safe.
- Current focused regression: LocalRoomAuthorityTest 19/19, including authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames (raw ACTION/forged authority output stays rejected). No movement implementation/test/build was added in Batch 7; Batch 6 verification remains the latest full verification baseline.
- Protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched and unstaged.
- Next: design and implement the smallest actor-scoped Native MOVE step plus the missing LocalRoomAuthority/NativeRoomAuthorityPort atomic action-commit contract. First define rollback and event-output shape; do not wire ACTION until actor-safe execution, event capture and all-recipient delivery are tested.

---
## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 4 ACTOR-AWARE TRAP ACTIVATION; NATIVE MOVE STILL BLOCKED)

- WebGPT task token: 652b77e3-a7f9-4139-9b6f-35d6f4e8a923; task ID 736e12e9-b54c-4b2a-a654-9d28b6d23a50. Keep RUNNING/open. Do not submit, terminate or close unless explicitly requested.
- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892. Base HEAD before this slice: 80fc1c8d774c9b8db5641048f451f7f55f7b9c58. Implementation/test/docs commit: 52c48936440b586bd140b4c42f2572993e74cc6f (local only; no push, PR, merge, deploy or main-branch operation).
- Trap.trigger(Hero) now carries the Hero responsible for a cell-triggered activation. The old no-argument method still delegates with Dungeon.hero; the default activate(Hero) fallback calls the original abstract activate(), so trap implementations not explicitly opted in preserve their Native behavior.
- Level.occupyCell(Char) passes its activatingHero into trap.trigger(activatingHero). The public Level.pressCell(int) keeps its original route. TimekeepersHourglass.timeFreeze and Swiftthistle.TimeBubble pass their Buff owner to the delayed trigger callback directly; they deliberately do not call Level.pressCell() again, which would re-enter time-delay admission and could defer the same trap a second time.
- Actor-aware Native effects: CursingTrap applies its curse to the Hero that entered the cell; GuardianTrap beckons newly spawned Guardians to that Hero; PitfallTrap attaches DelayedPit to that Hero; GeyserTrap uses the Hero-safe knockback direction branch for any Hero; GrimTrap applies the Hero 90%-HT damage cap to any Hero. GrimTrap's game-over/badge branch remains exact-local-Hero-only.
- Legacy and actor-context regression coverage added: remoteHeroCellEntryPassesItsIdentityToTrapActivation, legacyDirectCellPressKeepsTheLocalHeroTrapContext, and pitfallDelayIsOwnedByTheHeroThatTriggeredTheTrap. NativeCombatRuntimeIntegrationTest now has 99 @Test declarations; PitfallTrapTest has 4 tests.
- Full Core verification: :core:test PASS; 45 JUnit XML reports / 402 tests / 0 failures / 0 errors / 0 skipped. Focused Native/Pitfall suites also PASS (99/99 and 4/4).
- Android Debug build: :android:assembleDebug PASS (46 actionable tasks: 7 executed, 39 up-to-date). APK android/build/outputs/apk/debug/android-debug.apk, 37,177,136 bytes, SHA-256 4F8CB84DDB7805AE8C257E6099A1BE6697C2A83BE59415450F1BDA40108CB355. apksigner v1/v2 verify; Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1. SDK path was supplied to the build process through environment variables only; no repository local.properties was created.
- This is a limited trap-activation actor-context extraction, not complete per-player world simulation. DisarmingTrap still relies on process-global quickslot state; WarpingTrap still consults Dungeon.hero and mutates shared exploration maps; several projectile/rockfall traps retain host-only game-over/badge branches. Shared terrain/trap/door mutations remain world effects.
- Remote pitfall ownership is now correct, but its delayed fall still intentionally does not transition the guest: Chasm.heroFall(), heroLand() and InterlevelScene remain local-Dungeon.hero-bound. Door open/close and Chasm shared-level handling are unchanged. No Dungeon.hero swapping, remote floor transition or native action commit was introduced.
- Keep raw ACTION rejected, RemoteHero.act() passive and LAN gameplay-unavailable/Start gate enabled. Hero.act() and MultiplayerActionDispatcher remain singleton-bound; no actor-scoped MOVE transaction, rollback or production EVENT_BATCH producer exists. No emulator/ADB install, physical-device/two-peer LAN or exact-head CI test was run.
- Preserve protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ untouched and unstaged. No push/PR/merge/deploy.
- Next bounded step: audit the remaining trap/world effects and the shared Door/Chasm actor-versus-world-event boundary, then design a transactional first Native action without swapping Dungeon.hero.

---
## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 4 BOSS-LEVEL OCCUPANCY GUARD AUDIT; NATIVE MOVE STILL BLOCKED)

- Current WebGPT task token: 652b77e3-a7f9-4139-9b6f-35d6f4e8a923; task ID 736e12e9-b54c-4b2a-a654-9d28b6d23a50. Keep RUNNING/open. Do not call submit_result, terminate or close unless explicitly requested.
- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892. Audit base HEAD: b93161c9865a53da2834136dcad943d6486a2955. All work remains local; no push, PR, merge, deploy or main-branch operation.
- Source audit covered all five Level subclass occupyCell(Char) overrides: CavesBossLevel, CityBossLevel, HallsBossLevel, PrisonBossLevel and PrisonLevel. The four boss encounter/sequence triggers require exact identity ch == Dungeon.hero; PrisonLevel updates Wandmaker quest music under the same local-Hero check. No remote Hero can directly call these transition/music branches through occupancy.
- Do not widen the guards to ch instanceof Hero. CityBossLevel.seal() and PrisonBossLevel.progress() explicitly use Dungeon.hero for ally restoration/beckoning, interruption, repositioning and camera movement. CavesBossLevel/HallsBossLevel seals create global boss/world effects; HallsBossLevel can displace an occupant of the Yog spawn cell as a shared-world operation.
- PrisonBossLevel.progress() is called from the START and FIGHT_PAUSE occupancy branches, both behind the exact local-Hero guard. The boss-specific checks run before super.occupyCell(ch); all five overrides still delegate ordinary cell effects to the base Level implementation.
- Base Level occupancy is only partially actor-contextual: Hero talent and trap/plant delay checks use the occupying Hero, but chasm/fall remains fail-closed for non-local Hero actors and shared terrain/trap effects are not yet a complete actor-scoped authority transaction. Existing NativeCombatRuntimeIntegrationTest covers the base cell context, not dedicated boss-level trigger behavior.
- Decision: no Java source/test change was justified because the audited boss entry guards already fail closed for RemoteHero. This is a source/callsite audit only, not a dedicated runtime test of boss-level generation or encounter sequences. No build was run for this documentation-only slice.
- Next bounded investigation: trace Trap.trigger() and Door/Chasm occupancy side effects for implicit Dungeon.hero assumptions and define the smallest actor-scoped world-event contract before attempting Native MOVE. Keep raw ACTION rejected, RemoteHero.act() passive and LAN gameplay-unavailable/Start gate enabled.
- Preserve protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ untouched and unstaged. No emulator/ADB, physical-device, Wi-Fi/two-device test or exact-head CI was run.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 4 PITFALL DELAYED-VICTIM TYPE GUARD; REMOTE FLOOR FALL STILL UNSUPPORTED)

- Current WebGPT task token: 652b77e3-a7f9-4139-9b6f-35d6f4e8a923; task ID 736e12e9-b54c-4b2a-a654-9d28b6d23a50. Keep RUNNING/open. Do not call submit_result, terminate or close unless explicitly requested.
- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892. Parent checkpoint: 753813ceaeb2da2450d867f212afda9506ebdf2a. Source/test changes remain local; no push, PR, merge, deploy or main-branch operation.
- Implementation/test commit: 6b52fb663461bdd7b4626757fe4d9f8f4a61a108 (Guard pitfall victim dispatch for remote heroes), local only.
- Permanent-documentation/checkpoint commit: 5828a900502afba90382a82392c6510148aa5217 (Document delayed pitfall victim guard), local only.
- PitfallTrap.DelayedPit no longer casts every non-Dungeon.hero victim to Mob. Its handleDelayedPitVictim(Char) returns true only for the local Dungeon.hero (preserving the room-wide InterlevelScene fall), routes actual Mob instances through the original Chasm.mobFall, and leaves non-local Hero/RemoteHero instances untouched. This fixes the RemoteHero ClassCastException without pretending a remote floor transition is supported or affecting the local Hero.
- Added PitfallTrapTest with three regressions: remote Hero cannot be cast to Mob or trigger host floor fall; local Hero still requests the Native floor-fall path; Mob still dies through Native Chasm.mobFall.
- Full verification: :core:test PASS; 45 JUnit XML reports / 399 tests / 0 failures / 0 errors / 0 skipped. PitfallTrapTest specifically: 3/3 PASS. :android:assembleDebug PASS (46 tasks: 7 executed, 39 up-to-date). APK android/build/outputs/apk/debug/android-debug.apk, 37176931 bytes; SHA-256 99F0EBF112823FB58333E33EA3AD1B78EBFB48B13E69E1C3D348B7AB1CE53F2A; apksigner v1/v2 verified. Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
- Scope remains fail-closed: RemoteHero stays on its current floor cell when caught in a delayed pitfall until per-actor floor transitions exist. Level.occupyCell chasm fall, Chasm.heroFall and InterlevelScene FALL remain local-Dungeon.hero operations. Hero.act() and MultiplayerActionDispatcher remain Dungeon.hero-bound; no Native guest-action commit/rollback or EVENT_BATCH producer exists. Keep raw ACTION rejected and LAN gameplay-unavailable/Start gate enabled.
- No emulator/ADB, physical-device, Wi-Fi/two-device test or exact-head CI was run. Preserve protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ untouched and unstaged. No push/PR/merge/deploy.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 4 ACTOR-SCOPED FLOOR-CELL TALENT FOUNDATION; NATIVE MOVE STILL BLOCKED)

- Current WebGPT task token: 652b77e3-a7f9-4139-9b6f-35d6f4e8a923; task ID 736e12e9-b54c-4b2a-a654-9d28b6d23a50. Keep RUNNING/open. Do not call submit_result, terminate or close unless explicitly requested.
- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892. Parent checkpoint: 36c37e28e253d65a0e394ccbcfaa4e3ed530ff55 (Pin Native floor-cell actor context checkpoint). All changes remain local; no push, PR, merge, deploy or main-branch operation.
- Implementation/test/permanent-documentation commit: a9be7bfa17d7bb6e26cb4959fe4114e709d07ca5 (Scope Rejuvenating Steps to its owning Hero), based on 36c37e28e253d65a0e394ccbcfaa4e3ed530ff55. Local only; not pushed.
- Actor-owned Rejuvenating Steps: Level.occupyCell(Char) now resolves talent ownership and point count from the actual Hero occupying the cell, including a bootstrapped RemoteHero. Furrow count (3 - points) and cooldown duration (15 - 5 * points) are derived from that Hero. Talent.RejuvenatingStepsCooldown.iconFadePercent() now reads the Hero that owns the Buff (target) instead of Dungeon.hero.
- Native rules are retained: after the talent effects, existing HighGrass.trample() still determines final terrain (Huntress retains FURROWED_GRASS; Warrior leaves GRASS). Shared Regeneration.regenOn() floor-lock check remains shared-world state. Existing public pressCell(int) and non-Hero occupancy retain the local-Hero fallback.
- Added Native regressions: remoteHeroRejuvenatingStepsUsesItsOwnTalentPointsAndCooldown checks RemoteHero talent points, furrow count, cooldown, icon fade and no Buff leakage to host; remoteHeroCannotBorrowLocalRejuvenatingStepsTalent proves a RemoteHero without the talent cannot borrow the host's talent and the local Hero retains Native behavior. NativeCombatRuntimeIntegrationTest now has 97 @Test declarations.
- Headless fixture uses a Noosa Game with no active Scene and restores prior Game/platform globals after the test class. A cursed Native Sandals of Nature Naturalism Buff disables random grass loot only in these two tests so HighGrass.trample() executes its genuine no-loot path without trying to create a missing headless ItemSprite. No Native gameplay rule was mocked.
- Verification on this source: full :core:test PASS; 44 JUnit XML reports / 396 tests / 0 failures / 0 errors / 0 skipped. Isolated LanHostAnnouncerTest also passed after one timing-related failure in an earlier full-suite attempt. :android:assembleDebug PASS (46 tasks: 5 executed, 41 up-to-date). APK android/build/outputs/apk/debug/android-debug.apk, 37176619 bytes; SHA-256 86C591DE5E78B4716AC5997BEE4416D94324CCECA1D2B0BC0DBADC09897DD464; apksigner v1/v2 verified. Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
- Scope remains partial: chasm/fall and level-specific boss occupancy overrides still lack an actor-scoped transition contract; Hero.act() and MultiplayerActionDispatcher remain Dungeon.hero-bound; no Native action executor/authority commit/rollback or EVENT_BATCH producer exists. Keep raw ACTION rejected, RemoteHero.act() passive and LAN gameplay-unavailable/Start gate enabled.
- No emulator/ADB, physical-device, Wi-Fi or two-device test was run. Exact-head CI was not run. Preserve protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ untouched and unstaged. No push/PR/merge/deploy.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-04 (BATCH 4 ACTOR-SCOPED FLOOR-CELL FOUNDATION; NATIVE MOVE STILL BLOCKED)

- Current WebGPT task token: 652b77e3-a7f9-4139-9b6f-35d6f4e8a923; task ID 736e12e9-b54c-4b2a-a654-9d28b6d23a50. Keep RUNNING/open. Do not call submit_result, terminate or close unless explicitly requested.
- Repository: majd7772233-a11y/shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892. This bounded source slice is based on e836a7183a92427a1a20c6cc93e34b16c526aa0d (Record Native gameplay gate checkpoint). Keep changes local; no push, PR, merge, deploy or main-branch operation.
- Implementation/test/permanent-documentation commit: 8655dd1782801abaee8aacc47fdb1962c97d5581 (Scope floor cell effects to the activating Hero), parent e836a7183a92427a1a20c6cc93e34b16c526aa0d. Local only; not pushed.
- Implemented foundation: Level.occupyCell(Char) now passes an explicit Hero actor into its private cell-press path when a Hero occupies a cell. The cell-press path resolves Swiftthistle.TimeBubble and TimekeepersHourglass.timeFreeze from that actor, rather than always reading Dungeon.hero. Existing public pressCell(int) and non-Hero occupant behavior retain the prior local-Hero context. A remote Hero triggering an unprotected trap no longer calls Dungeon.hero.interrupt() or resets the unrelated local input/rest state.
- Regression coverage in NativeCombatRuntimeIntegrationTest: remoteHeroTrapPressUsesItsOwnTimeBubbleInsteadOfTheHosts proves host/remote TimeBubble isolation and that remote trap activation does not interrupt the local Hero; nonHeroCellPressRetainsTheLocalHeroTimeBubbleBehavior preserves existing Mob behavior. The class currently has 95 @Test declarations.
- Verification on this source: :core:test BUILD SUCCESSFUL; 44 JUnit XML reports / 394 tests / 0 failures / 0 errors / 0 skipped. :android:assembleDebug BUILD SUCCESSFUL (46 actionable tasks: 5 executed, 41 up-to-date). Debug APK android/build/outputs/apk/debug/android-debug.apk, 37,176,833 bytes, SHA-256 02CBECEAA2EBECF0EDA207B21A1DF154B348E91502D2BD04E51B40EEE611DF53; apksigner verifies v1 and v2. Android Debug certificate SHA-256 remains 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
- Scope is deliberately narrow: this does not make Hero.act() or MultiplayerActionDispatcher actor-scoped, does not implement Native MOVE, does not resolve remaining Dungeon.hero use in Rejuvenating Steps, chasm/fall, level-specific occupancy overrides or other downstream effects, and does not add an authority action-commit or EVENT_BATCH producer. Keep raw ACTION rejected, RemoteHero.act() passive and the LAN gameplay-unavailable/Start gate enabled.
- No emulator/ADB, physical-device, Wi-Fi or two-device test was run. Exact-head CI was not run. Preserve protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ untouched and unstaged. No push/PR/merge/deploy.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-03 (BATCH 4 GUEST HERO BOOTSTRAP + LOBBY RESUME PARTIAL; GAMEPLAY BRIDGE OPEN)

- Current WebGPT task token: `652b77e3-a7f9-4139-9b6f-35d6f4e8a923`. Keep RUNNING/open. Do not call `submit_result`, terminate, or close the task unless explicitly requested.
- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`; only working branch: `multiplayer-framework-core-14118577486727081892`. Parent commit: `487ba2f7b2814e602b161ee463f73c6097abe0a5` (`Bootstrap authenticated LAN guest Heroes`). Lobby-only resume implementation/tests/docs: `f9cdd81dbed262cc604f4baa6c18bbe734c3649e`; prior continuation checkpoint: `47a398e58d19be9ace4e264b9baa910a36080d82`; current Native gameplay execution audit/gate documentation commit: `cd662edd9e07a6c9ccb443bed96d769e938e336f`. All are local; the branch was ahead of origin by three commits at this latest audit. No push was made. Preserve branch history; no force-push, merge, PR, main-branch change or deploy.
- Batch 4 guest bootstrap progress: `NativeHeroBootstrapValidator` performs bounded JSON preflight and Native class allowlist checks before Bundle restore. READY validation binds the proof to a connected authenticated room-roster member and the same selected Hero class. The host builds a temporary `RemoteHero`, registers it for Actor/Buff restore, validates the restored Native state against the proof, and only then replaces the placeholder and records `nativeBootstrapVerified`. A later READY proof cannot overwrite an already verified Hero. Failed candidates have Buffs, belongings, Actor and sprite state cleaned up.
- `MultiplayerManager` reconciles remote-player models from authoritative ROOM_STATE membership without fabricating a Hero. Snapshot generation omits not-yet-bootstrapped guests rather than inventing a spawn or publishing a fake Hero row; once the guest supplies its authenticated Native proof, the host can materialize that Hero. Client snapshot restore tags a remote Hero as verified only after bounded validation, class agreement and a Native round-trip comparison.
- Native proof comparison normalizes only process-local Actor identity/time and item `quickslotpos`; inventory ownership, item state/economy, stats, Buff state/cooldowns and combat state remain compared. Remote proofs intentionally exclude device-global potion/scroll status and QuickSlot UI projections. Belongings restore carries a nested-safe owner context so a remote inventory cannot overwrite the host's `Dungeon.quickslot`.
- Lobby-only resume is now implemented in this local slice: invitation-authenticated sessions derive an opaque resume credential; the guest retains it only after an authenticated JOIN/ROOM_STATE roster confirmation. Reconnect uses a fresh host-bound challenge and an HMAC bound to the stable player ID. The authority stores only the credential hash, enforces one active connection, accepts only a disconnected lobby member while the room is in LOBBY, expires credentials 24 hours after disconnect, and allows the previous token for 60 seconds after rotation to recover a lost membership-state acknowledgement. Guest cache and authority rotation commit only after JOIN and authenticated roster confirmation. Voluntary LEAVE and room closure clear the local credential; temporary key material is zeroed where held in mutable arrays.
- **Persistence boundary:** the resume credential is retained in `MultiplayerManager` process memory only; it is not written to disk. Authority hashes are also in-memory. This supports unexpected socket loss while both app and host authority remain alive, not guest-app restart or host-authority restart. In-match resume remains rejected.
- Final local verification on the current source: full Core **392 tests / 44 JUnit XML reports / 0 failures / 0 errors / 0 skipped**; `:core:test :android:assembleDebug` BUILD SUCCESSFUL (49 tasks; 7 executed, 42 up-to-date). Debug APK: `android/build/outputs/apk/debug/android-debug.apk`, 37,176,808 bytes; SHA-256 `B8FD17EEB6EA989297BEC254692CC9209ABB0E46468FCA6ACD6C464F2B53A272`; `apksigner` verified v1 and v2; Android Debug certificate SHA-256 `5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1`. `git diff --check` passes after preserving ROADMAP's CRLF convention. No emulator/ADB, physical-device, Wi-Fi or two-device test was run.
- Current production LAN integration is present: `MultiplayerSetupScene.startMultiplayerSession()` configures the host Native authority/listener before starting `LANTransport`; `MultiplayerManager.onConnected()` activates the seed/command-port/create-room sequence; Guests parse the out-of-band invite; `WndMultiplayerLobby` copies a one-use invite composed from local addresses and the authority ticket. The 2026-12-01 notes below saying SetupScene wiring does not exist are historical and superseded.
- Native gameplay execution remains OPEN. `Hero.act()` and `MultiplayerActionDispatcher` use the singleton `Dungeon.hero`; `RemoteHero.act()` deliberately only spends `TICK`. There is no actor-scoped Native action executor or production `NativeRoomAuthorityPort` action commit/batch producer. `MessageRouter` has the ordered EVENT_BATCH consumer (bounded/contiguous/rollback), but no local LAN Native producer. An authenticated frame alone does not authorize a client-proposed Hero state or event batch.
- The current continuation after resume is a source-grounded Native gameplay audit/documentation slice only; no gameplay source/test was modified. `docs/multiplayer/LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md` defines why authenticated frames cannot yet execute a RemoteHero safely, how the existing EVENT_BATCH consumer works, and the actor-scoped Native transaction/rollback/event-producer acceptance contract. `docs/multiplayer/README.md` and both LAN authority deep references now reflect the corrected production SetupScene/host invitation callsites; older 2026-12-01 statements are explicitly historical.
- These changes do not complete LAN gameplay. Authenticated typed Native action transactions/commits, ordered `EVENT_BATCH` generation and delivery, ongoing guest-to-host state convergence, publisher handoff, transactional in-match leave/disconnect and two-device LAN acceptance remain OPEN. `HeroSelectScene`'s `lan_gameplay_unavailable` gate must remain. Follow `docs/multiplayer/LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md` as the source-specific implementation gate. Batch 4 and Phases 15/16/20/21/22 remain OPEN; Phase 23 remains user-led.
- Keep protected untracked `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` and `server/.wrangler/` untouched and unstaged. No push, PR, merge, Worker deploy or main-branch operation is part of this continuation.

---

## ACTIVE PROJECT CHECKPOINT - 2026-12-01 (BATCH 4 LAN PEER TRANSPORT BOUNDARY PARTIAL; ROOM AUTHENTICATION/NATIVE INTEGRATION OPEN)

- Current WebGPT task: `214b5ac4-d6a7-46b4-b46c-40bdc45328fe`. Keep RUNNING/open; do not submit or terminate it.
- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`; only permitted branch: `multiplayer-framework-core-14118577486727081892`. Batch 3 parent HEAD at start: `58e8be218fbcfe0d5a3a51bb9ec2ab4f10446e3a`; implementation commit: `76a4fdf8e40d43c7061e38eed41797a74b9c3e85` (local-only); subsequent Batch 4 work is committed locally only. Use `git status` for the live ahead count. No push, PR, merge or deploy has been performed. Do not touch main, create branches, fetch/reset/rebase or rewrite history.
- Batch 3 adds a common `RoomAuthorityCommandPort`, transport adapter, in-process `LocalRoomAuthorityCommandPort`, local room state machine, connection-bound invitation/HMAC frame proof, bounded requestId idempotency receipts, shared Java/Worker mode/status rules, a versioned protocol parity fixture, and unified typed authority-notification routing. Worker `projectRoomStatus` is extracted as a pure helper and checked against the same projection cases.
- Native SPD gameplay is **not** simulated by the local authority. The `NativeRoomAuthorityPort` contract requires current-world access, supported-mode admission, native ready proof, start preflight, snapshot generation, native-committed player leave and publisher-disconnect handoff. Only deterministic test fakes exist; no production SPD Native adapter or setup-scene installation callsite exists yet.
- Local authority safety includes one-use invitation tickets and connection-bound challenges, session HMAC per-frame verification, requestId fingerprint/collision detection, 256-request per-session cap, compact ACK/ERROR-only replay cache and fresh ROOM_STATE on successful retries. Leave and publisher-loss sequence/term changes are accepted only when returned as validated native commits.
- Join deliberately does not fabricate PLAYER_JOINED/spawn state before a real Native Hero is materialized. Batch 4 now has a LAN TCP host peer-listener seam and direct delivery by the host-generated socket `connectionId`; the old HELLO-claim route remains compatibility-only. Peer callbacks run on worker threads, and the guest HELLO identity remains untrusted. `MultiplayerManager` no longer treats a LAN SESSION handshake as membership.
- Verification after the pre-world/seed slice: forced full `:core:test --rerun-tasks` PASS, 338 tests / 35 JUnit XML reports / 0 failures/errors/skips; `LANTransportTest` 13/13, `MultiplayerConnectionFlowTest` 7/7, `LocalRoomAuthorityTest` 15/15 and `MultiplayerReconnectLifecycleTest` 37/37. This covers transport callbacks/targeting, the false-success gate, strict seed-only pre-world room creation/join, snapshot-gated READY/START, Survival pre-world rejection, authoritative ROOM_STATE seed adoption and seed-conflict rejection. No peer listener is connected to a production `LocalRoomAuthority`; no invite exchange, per-frame HMAC envelope, authenticated socket/session map, production Native port or SetupScene host integration exists. UDP discovery remains a hint; Bluetooth RFCOMM remains out of scope.
- The startup constraint is now reflected in the local authority contract: only a seed-only depth-0/branch-0/sequence-0 lobby is accepted before Native world creation; it cannot report a snapshot or READY/PLAYING. `MultiplayerManager` adopts the validated ROOM_STATE seed when SESSION omits it and rejects disagreements. Survival waits for a real initial world. The production Native adapter still must choose the host seed using game settings and expose this pre-world state before SetupScene can install the authority. No Level, Hero or complete snapshot is fabricated. Details: `docs/multiplayer/LAN_TRANSPORT_PEER_BOUNDARY.md`.
- Latest local-only implementation commit: `c514bb83d56eda80cadd0ca6b90e991fc1ac3616` (`Add pre-world lobby and authoritative seed contract`); earlier LAN transport delivery commit: `7225cffbd531c816f1f953387f41badae5e759bd`. Preserve local history. Keep `server/.wrangler/` and `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` untracked and untouched. Do not push or deploy.
- Latest current-source verification on 2026-12-01: forced Core suite **338/338** across 35 JUnit XML reports (0 failures/errors/skips); `LocalRoomAuthorityTest` 15/15; `MultiplayerReconnectLifecycleTest` 37/37; `LANTransportTest` 13/13; `MultiplayerConnectionFlowTest` 7/7. `:android:assembleDebug` PASS (46 tasks: 7 executed, 39 up-to-date). APK `android/build/outputs/apk/debug/android-debug.apk`: 37,133,625 bytes; SHA-256 `616F5685F4174FE92E29BE0D2380644A71D27227822DA5372C20E98956BEE027`. SDK path was supplied through process-only `ANDROID_HOME`/`ANDROID_SDK_ROOT`; no device install or runtime test was run.
- Verification on 2026-12-01: Core 329 tests / 35 XML reports / 0 failures/errors/skips; LocalRoomAuthorityTest 12/12; backend npm test 508/508 across 11 Vitest files plus all six validation guards; TypeScript build PASS; Android Debug APK build PASS (46 tasks, 5 executed, 41 up-to-date). APK 37,132,969 bytes; SHA-256 `08D9C9A250472C128D23817755A95E2D2700F2A165A8D685D5BA5139EB4549CE`.
- No exact-head CI, emulator/ADB, physical-device test, LAN/Bluetooth pairing/game, live hosted-room smoke or Worker deployment was run. Phase 15/16 remain OPEN; Phase 20/21/22 remain OPEN. Phase 23 remains user-led. Detailed status: `docs/multiplayer/LOCAL_ROOM_AUTHORITY_FOUNDATION.md`.
- Preserve `server/.wrangler/` and `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` as untracked. Protected native files `Hero.java`, `Mob.java` and `WorldSnapshot.java` remain untouched.

---

## ACTIVE PROJECT CHECKPOINT - 2026-11-30 (PHASE 20-C ROOM-CODE/LOBBY UX; LOCAL ACCEPTANCE PASS; SERVICE/RENDERED GATES OPEN)

- Current WebGPT task: `36c31e97-dd6b-46c2-a6c1-34f2371a586f`. Keep RUNNING/open; do not submit or terminate it.
- Repository: majd7772233-a11y/shattered-pixel-dungeon-ar; only permitted branch: multiplayer-framework-core-14118577486727081892. Batch 2 parent: 8cd4b829e; implementation commit: 44568df3419329776e3c7c636c4d71ace898074b (local/unpushed); Phase 20-C source/docs remain on the permitted branch; keep the task RUNNING/open and do not push. Do not touch main, create branches, fetch/reset/rebase, push, open PR, merge or deploy without explicit authorization.
- Batch 1 repaired the Internet room client path: request `?lifecycle=1`, correlated CREATE/JOIN ACK validation, pending-until-authoritative ROOM_STATE membership, distinct operation/state timeout codes, and room-code dialog ownership by the active setup scene.
- Batch 1 evidence: Android Core 307 tests / 31 XML reports; Backend 495/495; TypeScript build PASS; Debug APK 37,160,695 bytes. Batch 2 evidence: Android Core 310 tests / 32 XML reports / 0 failures/errors/skips; Debug APK 35,304,581 bytes; SHA-256 7DF0ED3BBF48E7D240BB9AEE6FDCBBA06B4BE6E8886AC00055418021373EAC71.
- Batch 2 local changes: invalid Join codes keep the editor open; valid dialog confirmation starts JOIN directly; lobby waits for authoritative membership and displays server mode/status/capacity/owner/roster/readiness/life/connection/world-sync state. Owner Cancel matches LOBBY/READY manager rules. EN/AR resource contract and RoomLobbyPresentation tests pass.
- No live Worker create/join smoke, Worker deploy, exact-head CI, emulator/ADB, rendered UI, LAN/Bluetooth integration, or physical-device match was run. Production service compatibility is not claimed. Parent Phase 20 remains OPEN.
- Backend follow-up changes are test-only: Worker request forwarding preserves lifecycle=1; MatchRoom handshake advertises lifecycle v1 in SESSION; CREATE/JOIN verify correlated ACK then authoritative ROOM_STATE and missing-room rejection. No server production source was changed. Keep server/.wrangler/ and docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md untracked and untouched.
- Protected native files `Hero.java`, `Mob.java`, and `WorldSnapshot.java` remain untouched. Continue within the bounded batch only; defer physical device acceptance to the later planned phase.

---
## ACTIVE PROJECT CHECKPOINT - 2026-11-26 (PHASE 21-B PARTIAL; ROOM ENTRY GUARD + LOCAL TEST ACCEPTANCE PASS; DEVICE ACCEPTANCE OPEN)
### Latest Phase 21-B follow-up (2026-11-26)
- Latest code/test commit: `15a40b6265c703ab655026c8d290db0a4d2e2c2b` (`Guard pending room entry and expand UI contract tests`), parent `3925b524c947a2b7391771227e10ec380295feaf`; local/unpushed. Documentation checkpoint is being updated separately. Current branch is ahead 22 commits of its configured origin at this code commit; no exact-head CI exists.
- `MultiplayerManager.createRoom()` and `joinRoom()` are synchronized and both reject a repeated or conflicting room-entry operation while CREATE_ROOM/JOIN_ROOM is pending. Host and guest regression assertions prove return false and no second message is emitted.
- `MultiplayerResourceBundleContractTest` verifies unique/non-empty EN/AR properties, exact key parity and source references across setup/transport/lobby/error mapping. Both bundles have 181 keys. `MultiplayerScreenLayoutTest` expands geometry coverage to virtual widths 135, 160, 240, 320, 360, 480, 600, 720, 900 and 1280.
- Full local `gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel`: BUILD SUCCESSFUL; 58 actionable tasks (2 executed, 56 up-to-date); 31 Core JUnit XML reports / 302 tests / 0 failures / 0 errors / 0 skipped. Focused lifecycle + resource contract passed; resource contract passed again after import cleanup. `git diff --check` passed.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`; 37,086,479 bytes; SHA-256 `334F01F021957A18B40DB56E8E17F77E50D51A5AEAEA9043898763345507518B`.
- Protected `Hero.java`, `Mob.java`, and `WorldSnapshot.java` remain unchanged. No current-revision emulator/ADB rendering, physical-device test, live Worker smoke, LAN/Bluetooth peer pairing or match was run. Earlier Arabic emulator screenshots apply only to their recorded older revision. No push, PR, merge or deploy.
- LAN/Bluetooth remain transport-only; Internet is the sole authoritative room path. Phase 20 remains OPEN; Phase 21-B remains PARTIAL and parent Phase 21 remains OPEN. Outstanding: English rendered acceptance, tablet/small-screen, safe-inset, touch/focus/screen-reader audit, full lobby/reconnect/cancel/leave end-to-end and current-revision rendered validation.
- Current WebGPT token: `35b11319-ce77-4997-abdd-ac2737a9dc4f`. Keep this task RUNNING/open; do not call `submit_result` or terminate it.

Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`. Only permitted branch: `multiplayer-framework-core-14118577486727081892`. Never create another branch or touch `main`. Do not push, open PR, merge, deploy, fetch/reset/rebase or rewrite history without explicit authorization.
---
## HISTORICAL CHECKPOINT — 2026-11-25 (PHASE 20-A; SUPERSEDED BY PHASE 20-B)

- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`; only permitted branch: `multiplayer-framework-core-14118577486727081892`. Never create another branch or touch `main`.
- Phase 19-B implementation parent: `ae110ee3dd8afad36aff9989a796a9d7b6308658`. Phase 20-A code/test commit: `9e56ed15028357c16562c2a763ca8aaa276cc515` (`Gate setup on authoritative room confirmation (Phase 20-A)`). A documentation-only checkpoint commit follows this implementation commit. Keep all changes local; do not push, PR, merge or deploy.
- Phase 20-A truthful transport boundary: Internet is the only currently advertised authoritative lifecycle-v1 room transport. LAN (TCP/discovery) and Bluetooth (RFCOMM) remain transport-only; their buttons explain that the shared authoritative room, readiness and MATCH_START layers are not available yet.
- `MultiplayerConnectionFlow` separates CONNECTING, AUTHENTICATING, OPENING_ROOM, WAITING_ROOM, RETRYING, ROOM_CONFIRMED, UNSUPPORTED_ROOM_LIFECYCLE and FAILED. Only a lifecycle-v1 room member can move from setup to HeroSelect. Setup has localized progress, duplicate-submit guards, failure cleanup and pending-session cleanup on early exit. This gate does not claim native world sync or lobby readiness.
- Android local acceptance on the final Phase 20-A source: forced `gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks` PASS; 58/58 Gradle tasks; 270 Core JUnit tests / 25 XML reports / 0 failures, errors or skips. Focused connection-flow + reconnect run: 35/35. APK `android/build/outputs/apk/debug/android-debug.apk`: 35,276,200 bytes; SHA-256 `D5545CC826F92191DCA531FBA836D8680FB8EEA529E4326B37C41E89DD8E0498`.
- Predecessor Phase 19-B server-only evidence (not rerun for this client-only commit): TypeScript build PASS; Vitest 492/492; real Workers Durable Object SQLite 32/32. No Worker/protocol/schema changes in Phase 20-A.
- Protected files remain untouched: `Hero.java`, `Mob.java`, `WorldSnapshot.java`. No hosted exact-head CI, Worker deployment/live service smoke, emulator/ADB launch/rendered UI acceptance, LAN/Bluetooth pairing, or physical two-device match is claimed.
- Phase 20-A is one accepted local slice; Phase 20 remains OPEN (host/join/room-code UX and full lobby states still outstanding). Phase 21 RTL/layout/navigation remains OPEN. Next bounded work is Phase 20-B only after the new checkpoint is reviewed; do not start Phase 21 or Phase 22 as part of that slice.
- WebGPT task must remain RUNNING/open; do not submit/terminate it unless explicitly requested.
---

## HISTORICAL CHECKPOINT — 2026-11-25 (PHASE 19-B CLOSED; SUPERSEDED BY PHASE 20-A)

- Repository: majd7772233-a11y/shattered-pixel-dungeon-ar; only permitted branch: multiplayer-framework-core-14118577486727081892. Never create another branch or touch main.
- Phase 19-A remains the committed fail-closed baseline (b834ebd80b36551e6e619ae419065f652ee92a53). Phase 19-B is implemented and committed locally on the same branch. Do not push, open a PR, merge or deploy.
- Survival version 1 contract: 2-4 player frozen cohort; max depth 100; one point per authoritative native Mob kill; kills=score; one life; death becomes SPECTATOR (no respawn/revival); voluntary LEAVE becomes LEFT; temporary disconnect remains ALIVE and recoverable; no new member joins after start.
- Terminal rules: ALL_PLAYERS_ELIMINATED when all original participants are SPECTATOR/LEFT, or DEPTH_LIMIT_REACHED on committed floor 100 with survivors. Deterministic ordering: score desc, kills desc, deaths asc, player ID ordinal asc. Server persists one immutable MATCH_END and result transactionally; score receipts prevent duplicate awards.
- Legacy descriptor-only Survival remains fail-closed (authenticated PING/LEAVE only). New room/start/room-state acceptance requires survivalRulesVersion=1; Android rejects missing/conflicting versions/results and shows a localized Arabic/English result window once.
- Backend local evidence: npm run build PASS; npm test PASS 492 tests / 10 files plus six protocol/schema/routing/payload guards; real Workers Durable Object SQLite PASS 32/32.
- Android local evidence: gradlew.bat test assembleDebug --no-daemon --console=plain PASS; 264 JUnit tests / 0 failures, errors or skips. APK android/build/outputs/apk/debug/android-debug.apk, 37,106,357 bytes; SHA-256 6AA5BBF9ACADDBAFC3253B98E8AFA1183196F1AAF93AFE28977F9E5133FBF1E3.
- Phase 19-B closeout: docs/multiplayer/PHASE19_B_SURVIVAL_AUTHORITATIVE_RUN.md. ROADMAP.md marks Phase 19 complete for local implementation/automated acceptance.
- Protected files remain untouched: Hero.java, Mob.java, WorldSnapshot.java. Protocol schema was not expanded. Phase 18 trusted non-player simulation authority and static-map confidentiality remain deferred until after Phase 22.
- Not performed: remote Worker deployment/smoke, hosted exact-head CI, or a physical-device/emulator gameplay test. Global Phase 22/23 gates remain open. Continue with Phase 20 only after this Phase 19 commit is verified; do not claim the full multiplayer project is complete.
---
## ACTIVE PROJECT CHECKPOINT — 2026-11-19 (PHASE 14-B3 FOLLOW-UP; SERVICE/ANDROID RUNTIME GATES DEFERRED)

- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`; only permitted branch: `multiplayer-framework-core-14118577486727081892`. Never create a branch or touch `main`.
- Follow-up start parent: `9904aa120b60f195a2df76b48f901862254ce65f` (remote branch matched this exact SHA before local edits). Base exact-head validation: [run 44550669826](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44550669826), Backend, Durable Object SQLite and Android debug APK jobs all SUCCESS. This run predates the current local changes and is not evidence for them.
- Exact-head CI for the Android callback-fencing follow-on: [run 44576949868](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44576949868) passed 3/3 jobs on `33513defbabf4bd3e64e0ee9ae9e2e90f2f4a48e`: Backend TypeScript/Vitest, Durable Object SQLite and Android JVM/debug APK. The default workflow contains no Emulator runtime job.
- Phase 14-A, 14-B1 and 14-B2 remain CLOSED. Phase 14-B3 source/build/JVM work is locally verified, but B3 remains IN PROGRESS; parent Phase 14 remains OPEN until hosted room create/join/resume/failure smoke and an actual supported Android network/background runtime cycle are accepted.
- Android minimum SDK is 21 and `ACCESS_NETWORK_STATE` is present. API 24+ tracks the exact default Network and only admits it after INTERNET + VALIDATED capabilities; API 21–23 tracks INTERNET request callbacks; API 23+ checks VALIDATED on the currently active Network. Activity create/resume/pause/destroy hooks start, refresh, pause and unregister monitoring.
- New callback lifecycle fence: each registered Android connectivity callback captures `connectivityMonitorGeneration`; stale callbacks are rejected by identity + generation before mutating state. `startConnectivityMonitoring`/`stopConnectivityMonitoring` and synchronized state publication serialize with that fence; teardown increments the generation and clears per-network state. This prevents callbacks queued by an old Activity monitor from notifying MultiplayerManager after teardown/recreation.
- `AndroidLauncher` and `AndroidPlatformSupport` include DEBUG-only lifecycle/network diagnostics; `android/build.gradle` explicitly enables generated BuildConfig. These are diagnostics, not runtime acceptance evidence.
- Android local verification after the generation fence: `gradlew.bat test assembleDebug --rerun-tasks --no-daemon --console=plain` — BUILD SUCCESSFUL, all 58 actionable tasks executed. 11 JUnit XML reports / **172 tests / 0 failures / 0 errors / 0 skipped**. Debug APK: 35,219,222 bytes; SHA-256 `F31514F7D57573CAEEBD9633848AF9201DFA364AFD1E2A3CD67E5FD532D8951A`.
- The default `.github/workflows/multiplayer-ci.yml` now contains only Backend, real Durable Object SQLite and Android JVM/debug-APK validation; the Android Emulator job was removed. `scripts/ci/android-network-lifecycle-smoke.sh` is retained for a later, explicitly approved runtime pass and refuses to run unless `ALLOW_DEFERRED_ANDROID_RUNTIME_SMOKE=1`. It has NOT been run. The generated `android-network-lifecycle.log` is ignored and is not committed.
- Worker deployment remains successful: [run 44549387460](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44549387460), Worker `spd-multiplayer-backend`, Durable Object binding `MATCH_ROOM`, version `0285e269-b4fb-415b-bf78-03587851ba6c`. Current authentication still uses opaque random session tokens; provisioned `MAGD_JWT_SECRET` is not used for JWT signing/verification.
- **Intentionally NOT RUN:** emulator/app launch, ADB, network toggle, screen-off/Activity runtime smoke, hosted room creation, second-client join, authenticated resume/token rotation, room WebSocket gameplay and live failure-path tests. Keep all of these deferred until the user explicitly advances the project to the appropriate later phase.
- Next: finish affected MD references, review exact source/worktree diffs, commit only to the permitted branch, push, then verify exact-head CI. Do not deploy the Worker again or close Phase 14/B3 based only on this local run.
- WebGPT task `d8ff20f1-780c-4e55-acc5-ed2dfe8d71be` must remain RUNNING/open; do not submit or terminate it unless explicitly asked.
## Historical Phase 13 continuation checkpoint - 2026-11-17 (superseded by the active 2026-11-19 checkpoint)

- Full implementation/evidence: `docs/multiplayer/PHASE13_ROOM_SESSION_LIFECYCLE.md`.
- Remaining Phase 13 visual acceptance is intentionally deferred: host/join/lobby interactions to Phase 20 and RTL/touch/layout checks to Phase 21. Do not use the emulator before the user requests that phase.
- Historical status at this checkpoint only: Phase 14-B had not yet been requested. It was subsequently started and is tracked by the active checkpoint above. Keep emulator UI/runtime checks deferred until the user authorizes the later phase.
- Keep WebGPT task RUNNING/open; do not submit/terminate it.

**Source-of-truth hierarchy:** PROJECT_EXECUTION_PROTOCOL_AR.md governs workflow; ROADMAP.md governs phase scope/status/acceptance; exact source and exact-head CI govern implementation evidence; docs/multiplayer/ is the maintained architecture/test reference.
Historical execution-log note: the dated Phase 10-A through 10-D entries below preserve their intermediate status statements. They are superseded by the current Phase 10-E closeout at the active checkpoint above.

## Phase 10 execution log — 2026-11-13 (bounded slice 10-A)

- Start HEAD: `032453bf31f722fceb41b9d164987a7f0763502f`; all 21 tracked Markdown files were read before code changes. Exact start-HEAD CI `43479458418` passed all three jobs.
- Implementation chain: `2a8094a47c88bdf17e123b216f9ce8a77cdb5533` (canonical action enum + test integration), `847333c92d8b24c670c93305e54bd2544a621ed8` (validator syntax correction), `d8938190960af64d6efc70f4625a7411bfa3b7de` (align schema message enum ordering with Java).
- Final exact-head CI `43485367695` passed Backend, Android and Durable Object SQLite jobs. Backend output confirmed 25 message types, 23 action types, protocol 1.0.0 and 682 Vitest executions across eight files (mirrored TS/JS outputs are not unique source scenarios).
- The initial CI exposed two real defects in the new contract guard: an invalid comment-stripping regex and a message enum order mismatch. Both were fixed without weakening exact ordered parity; the final run is green.
- Remaining: comprehensive message/action routing matrix, inbound unsupported-message behavior, typed client event path, and parity-tested `RemotePlayerActionReceiver` migration. Keep Phase 11 replay/resync redesign out of scope.


## Phase 10 execution log — 2026-11-13 (bounded slice 10-B — routing matrix and Worker ingress)

- Start HEAD: `fa5f7937eb55145345230de7930be8f860b74694`; branch was re-fetched and exactly matched the documented HEAD before changes. The exact start-HEAD CI run `43488066751` passed Backend typecheck/tests, Android debug APK compile and Durable Object SQLite rollback/eviction.
- Read all 21 Markdown files in the live branch before editing, including GPT.md, ROADMAP.md and MULTIPLAYER_CONTINUATION_NOTES.md.
- Audited all 25 outer MessageType values and all 23 NetworkActionType values against Java enums, protocol/schema.json, Worker route/action branches, the native Java senders/publishers, MultiplayerManager, MessageRouter and RemotePlayerActionReceiver.
- Confirmed eight explicit Worker inbound types; the other 17 canonical outer names are classified as known but non-inbound (a mix of server outputs and unimplemented/unused message declarations). Confirmed all 23 actions have explicit Worker ACTION branch tokens, while per-action validators and follow-up native LEVEL_DATA/authority behavior remain distinct.
- Added `server/src/protocol/message-admission.ts` and `message-admission.test.ts`; Worker validates authenticated attachment, text frame, envelope fields/types, protocol 1.0.0, inbound classification and nested JSON before dispatch. Admission rejections have stable ERROR codes and safely echo a parsed requestId. Unexpected handler exceptions preserve their existing exception-message contract for transaction rollback compatibility. The client-provided senderId remains overwritten by the socket attachment.
- Added `server/scripts/validate-phase10-routing.mjs` to npm test. It compares the 25-value Java/schema vocabulary with inbound/non-inbound classification, the eight exact route branches and all 23 Worker ACTION branches, while retaining the INVALID_ACTION fail-closed default.
- Updated protocol catalog, server validation/storage guide, test matrix, build/CI guide, multiplayer README and active roadmap/checkpoint/continuation docs. The catalog explicitly documents all 25 message directions and 23 action validation paths.
- No Java/gameplay action validator, message sequence, persistence, replay/resync behavior, MessageRouter route or RemotePlayerActionReceiver code was changed. RemotePlayerActionReceiver remains necessary for PLAYER_LEFT Actor/Mob cleanup and legacy handling; do not move/delete it without parity tests.
- Historical Phase 10-B baseline finding (superseded by 10-C): NetworkActionBridge then fell back to WAIT for unmapped HeroAction classes. Phase 10-C replaced that behavior with Optional.empty() and native rejection; see the 2026-11-14 execution log above.
- Implementation/fix commit: `d16be138d74bb9930777f5352efbeae3291070c6`; exact-head CI [43494769215 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43494769215). Backend TypeScript build and 708 Vitest executions across 10 files passed, Android JVM/Debug APK passed, and the three Durable Object SQLite rollback/eviction tests passed. The first run on `8cd15d8fc9645fe0906b30b66c06063a18dbc0b4` exposed a change to transaction error text; the follow-up retained the existing contract without weakening tests. Phase 10 remains OPEN; Phase 11 is not started.

## Phase 10 execution log — 2026-11-14 (bounded slice 10-C — Android envelope and producer parity)

- The supplied checkpoint was c8998912005e458fac7a8776618b073f33f4d642, but live branch verification found the newer code/test HEAD 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5. The intervening commits already contained the Phase 10-C implementation and targeted regressions; this audit did not duplicate or overwrite them.
- Re-read all 21 Markdown files from the live branch before any repository write, including GPT.md, ROADMAP.md, MULTIPLAYER_CONTINUATION_NOTES.md and PROJECT_EXECUTION_PROTOCOL_AR.md.
- NetworkMessage.parseJson requires a JSON object with string protocolVersion, messageType and payloadJson; enforces protocol 1.0.0; validates optional requestId/senderId types and non-negative safe-integer sequence; parses nested payload JSON; and returns typed ERROR envelopes for malformed, missing, mismatched, non-object and unknown-type input. It does not coerce bad input into ACTION.
- Preserved only source-backed compatibility: parseLanJson accepts the exact six-field historical LAN raw object/array payload shape, while parseBluetoothJson accepts the exact two-field unversioned Bluetooth legacy envelope. Both normalize to the canonical string-payload envelope and then use the strict parser. Internet/generic parsing remains canonical-only; extra legacy fields reject.
- NetworkActionBridge returns Optional<NetworkActionType> for the ten explicitly mapped HeroAction classes and Optional.empty() for null or unknown actions. MultiplayerActionDispatcher handles an empty mapping by calling the native Hero rejection path, clearing pending mutation and showing an unsupported-action warning; it never sends a fabricated WAIT.
- Added NetworkProtocolParityTest.java (15 JVM tests) for canonical envelope parsing/serialization, required/optional field types, sequence bounds, protocol mismatch, nested/outer JSON errors, unknown message types, LAN/Bluetooth compatibility scoping, mapped/unsupported HeroActions and transport serialization/action parsing.
- Added three Phase 10-C behavior-specific regressions to NativeCombatRuntimeIntegrationTest.java: PLAYER_LEFT covers RemotePlayer registry/RemoteHero Actor scheduler removal and Mob target-reference cleanup; the tested legacy remote-Hero movement/HP route remains covered; typed EVENT_BATCH applies once, duplicate sequence does not update twice, and direct legacy-receiver delivery refuses a second application and requests its existing recovery path. Explicit multi-Buff detach, sprite-parent/reference cleanup, malformed-payload fallback and local-player no-op assertions were added later in the Phase 10-D pre-migration expansion.
- MessageRouter and RemotePlayerActionReceiver were not moved, deleted or restructured. The default route remains a known migration boundary. No replay/resync algorithm or event ordering policy was redesigned.
- Source/test acceptance baseline: 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5. Exact-HEAD CI [43512831773 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43512831773): Backend typecheck/build and 10 Vitest files / 708 executions passed; Android JVM tests and Debug APK passed; three Durable Object SQLite tests passed. Android job log ended with BUILD SUCCESSFUL.
- **10-C acceptance is complete within this slice.** Remaining Phase 10 work is not repeat parser/producer hardening; it is the next bounded typed-path convergence slice. Continue with Phase 10-D only in the next conversation. Do not start Phase 11.

## Source refactor checkpoint — Stage 3 complete (2026-11-08; exact-HEAD CI verified)

- **Repository/branch:** `majd7772233-a11y/shattered-pixel-dungeon-ar` / `multiplayer-framework-core-14118577486727081892`. No new branch and no merge to `main`.
- **Stage 1 source parent:** `4b1a321539bd828014b4194c3104bfb556d4d0a1`.
- **Stage 1 implementation:** `8a0a9f4f275f1a450aec066865d182de0f21125b`; import-path correction: `4119263d9cc4dd5b230c551897b37dc4391417cf`.
- **Stage 1 parity result:** all 200 original top-level declarations before the original `MatchRoom` class are present in the 15 protocol/validator/helper modules. A normalized source-text comparison found 200/200 matching declaration bodies and no mismatches. The 118 original validator/protocol/helper named exports remain on the root facade.
- **Stage 2 source chain:** `78e80177d9fb508f90c99879a0097e97c0fb929c`, `0651fb1ab97cb6006d41f8916e7daa5fb8058fc7`, `92661b809a84cc524ee76ce092061a87855721c0`, `237577f1e8c68a3f052b36fcac64cd7efc07918d`.
- **Stage 2 architecture:** one `MatchRoom` class is defined in `server/src/match-room/index.ts` and inherits the shared state through base → persistence → combat → snapshots → actions → messages. No per-layer Durable Object or duplicated mutable state was introduced. The original 20 method bodies and the four RECONNECT/LEVEL_DATA/LEVEL_READY/ACTION branch bodies were checked against the pre-extraction source; required private-to-protected visibility changes support inheritance.
- **Stage 2 exact-HEAD CI:** [run 42483052104](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42483052104) passed Backend typecheck/tests and Android JVM/debug-APK compilation on `237577f1e8c68a3f052b36fcac64cd7efc07918d`.
- **Stage 3 implementation commits:** root router extraction `0224d8eef0015212af3e6922b9a7c9404adddd17`; `worker.ts` creation `839cf2977eb239c77544c9c2baf0efc3eec4fde2`; Worker integration tests `c8a60f27b9e9af2a18cce511e546a8467a86ead4`.
- **Stage 3 Worker boundary:** the original default Worker fetch body is now in `server/src/worker.ts`. `server/src/index.ts` remains `server/wrangler.jsonc`'s stable `main`, the root compatibility facade, and re-exports the default Worker plus all historical named exports and `MatchRoom`. The root is 35 lines.
- **Stage 3 integration tests:** `server/src/entrypoint.test.ts` covers the root `MatchRoom` export, forwarding a room request to `MATCH_ROOM.idFromName/get`, forwarding the exact original Request, the `DEFAULT_ROOM` fallback, and the existing non-room information response.
- **Cross-layer parity:** baseline declaration names/text and root exports were checked; all 118 validator/protocol/helper exports plus the `MatchRoom` named export remain available (119 named exports total). Existing backend tests retain their `./index` imports. `protocol/schema.json`, `server/wrangler.jsonc`, the `MATCH_ROOM` binding, `class_name: MatchRoom`, migration tag `v1`, and all Java source contracts remain unchanged.
- **Protected files:** `Hero.java`, `Mob.java`, and `WorldSnapshot.java` were not modified or split.
- **Stage 3 exact-HEAD acceptance:** [GitHub Actions run 42486485451](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42486485451) passed on `a513327caf7e500d8416befae8c04a984a4bbc18`: Backend TypeScript build and full tests succeeded (568 reported mirrored TS/JS executions across six files, not 568 unique source scenarios); Android JVM tests and debug APK compilation succeeded.
- **Stage 3 status:** complete for implementation, parity and automated acceptance. CI is not a Worker deployment or physical-device test.
- **No deployment/device claim:** no live Worker smoke test and no physical two-device multiplayer session is claimed. The deploy workflow now also triggers on pushes to `multiplayer-framework-core-14118577486727081892` and supports manual dispatch.
- **Gameplay status is unchanged:** gameplay Phases 1–8 remain complete for implementation/automated acceptance; Phase 9 remains open/in progress; Phases 10–23 remain open. The three source-refactor stages are separate from gameplay phases.

## Historical documentation foundation checkpoint — 2026-11-08 (superseded source-layout observations; READ WITH THE CURRENT CODE)

- **Audit branch HEAD:** 1c48f0e5c70c9e774a3931ee08e332c7c79d8220; this is a documentation-only descendant of gameplay code SHA b9ad0739d10d6a4125fb6ea084d6d072b2699810.
- **Exact-HEAD validation:** [GitHub Actions run 41490481958](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41490481958) succeeded.
- **Phase status is unchanged:** phases 1–8 complete for implementation and automated acceptance; phase 9 in progress and incomplete; phases 10–23 open. No Worker deployment smoke test or physical two-device match is claimed.
- **Batch 1 documentation:** start at docs/multiplayer/README.md, then use the architecture, file map, data-flow, and build/CI pages. These describe source as inspected at the audit HEAD.
- **Historical temporary documentation tracker:** `docs/multiplayer/DOCUMENTATION_ROLLOUT_PLAN.md` coordinated the original documentation batches and source refactor; it has been retired after the permanent architecture/status was transferred into README.md, GPT.md, ROADMAP.md and SOURCE_FILE_REFERENCE.md.
- **Important audit findings:** the multiplayer package contains 32 Java files; server/src/index.ts is a 10,095-line combined validator/Worker/Durable Object implementation; MessageRouter still has a default route to RemotePlayerActionReceiver; the deploy workflow only auto-deploys master/main server changes or manual dispatch. Inspect current source before relying on any description.
- **No gameplay source was changed by this documentation foundation.** The exact tested gameplay SHA remains the parent listed above.


## Historical Batch 2 documentation checkpoint — 2026-11-08 (source-layout observations superseded by Stage 3)

- **Branch:** multiplayer-framework-core-14118577486727081892.
- **Documentation parent/source baseline:** eb2075b3f09ca4779773140b7e6539a6655f6824.
- **Gameplay code/test SHA remains:** b9ad0739d10d6a4125fb6ea084d6d072b2699810. Batch 2 is Markdown-only; it does not change gameplay or phase status.
- **Exact-HEAD CI for Batch 1 parent:** [42470021358](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42470021358) passed backend typecheck/tests and Android JVM tests/debug APK compilation.
- **Batch 2 documents:** ANDROID_NATIVE_INTEGRATION.md, SERVER_VALIDATION_AND_STORAGE.md, PROTOCOL_MESSAGE_CATALOG.md, TEST_MATRIX.md, SESSION_RECOVERY_AND_SECURITY.md and SOURCE_FILE_REFERENCE.md under docs/multiplayer/.
- **Verified current phase state unchanged:** phases 1–8 complete for implementation and automated acceptance; phase 9 in progress/open; phases 10–23 open. No deployed Worker smoke test or physical two-device multiplayer match is claimed.
- **Test inventory:** server/src/index.test.ts has 57 describe groups and 277 test declarations; server/src/native-pickup-side-effect.test.ts has 3. NativeCombatRuntimeIntegrationTest.java has 46 @Test methods; five other multiplayer JVM classes contribute 19 more (65 methods across six multiplayer JVM test files). Mirrored TypeScript/JavaScript test executions must not be described as unique scenarios.
- **Historical large-source findings at the Batch 2 baseline:** server/src/index.ts was 658,825 bytes / 10,095 lines; Hero.java 117,061 bytes; WorldSnapshot.java 83,795; MessageRouter.java 68,021; Mob.java 66,010; GameScene.java 60,874; Level.java 55,788; MultiplayerManager.java 30,457. The user-protected Hero.java, Mob.java and WorldSnapshot.java remain untouched.
- **Historical Android Bluetooth gap (2026-10 audit; superseded by Phase 16A implementation):** at that baseline the provider was unregistered, the null-provider facade could fake success, and the manifest lacked permissions. Phase16A now registers the real RFCOMM provider, removes fake success and declares API-appropriate permissions; runtime consent/discovery/selection were subsequently implemented in Phase16B. Hardware testing is intentionally deferred until after Phase22.
- **Server/protocol findings:** Worker webSocketMessage explicitly handles RECONNECT, LEVEL_DATA, LEVEL_READY, ACTION, READY, RESYNC, PING and CHAT. MessageRouter default cases still route to RemotePlayerActionReceiver. See PROTOCOL_MESSAGE_CATALOG.md.
- **Historical next action at the Batch 2 checkpoint:** Stage 3 was then next. It is now implemented and recorded in the current source-refactor checkpoint at the top of this file; no gameplay phase status was changed. Keep Hero.java, Mob.java and WorldSnapshot.java unchanged.

## Permanent execution protocol

Follow PROJECT_EXECUTION_PROTOCOL_AR.md in every conversation. The user requires one coherent bounded subphase per conversation, complete Markdown re-read and exact HEAD/CI verification at its start, continuous documentation and an Arabic handoff prompt at its end. Do not start the next slice in the same conversation.

This does not weaken the parent-phase acceptance rule: a phase remains open until every Roadmap requirement is complete. A successful subphase is not a completed parent phase.

## Historical continuation checkpoint — 2026-10-24 (superseded by 2026-10-26 roadmap restructure)

The detailed checkpoint that followed this heading described the previous ten-phase roadmap and is superseded. Use the authoritative 2026-10-26 checkpoint below and the current phase map in ROADMAP.md for all future phase numbering. Technical facts from the older append-only logs remain historical context only.

---


## Historical continuation checkpoint — superseded on 2026-11-12

The former checkpoint referred to SHA 644c221 and is historical only. Use the active checkpoint at the top of GPT.md and the conversation workflow in PROJECT_EXECUTION_PROTOCOL_AR.md. Verify live HEAD before every edit.

## 1. Project Identity and Main Goal

- **Repository:** `majd7772233-a11y/shattered-pixel-dungeon-ar`
- **Working branch:** `multiplayer-framework-core-14118577486727081892`
- **Game:** Arabic Shattered Pixel Dungeon codebase, based on the original Java/libGDX SPD engine.
- **Primary objective:** real multiplayer gameplay between two or more devices. Players should share a coherent match and world, perform actions, fight native mobs/other players, collect and drop items, preserve inventory and temporary effects, move between floors, and recover from disconnects without duplicated/lost actions.
- **Target transports represented in code:** Internet/WebSocket, LAN, and Bluetooth. Do not advertise any transport as working until it is actually wired and verified.
- **Internet Worker endpoint currently hardcoded in setup:** `https://spd-multiplayer.majd7772233.workers.dev/room/{roomName}/websocket`.
- **Phase 2 native combat re-audit:** current branch head `0a88887fa01bed79bc317f28d73692c5192b78da`; CI [39656587836](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39656587836) passed both jobs. Verified 28 native runtime integration tests and 107 backend tests overall; see the 2026-10-21 Phase 2 re-audit in `ROADMAP.md`.
- **Final verified snapshot-consistency code:** `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`; exact-SHA CI [39655327420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420) succeeded for backend TypeScript build/tests and Android JVM tests/debug APK compilation.
- **Phase 3 native Mob AI/scheduler completion:** tested code SHA `a5565ea05ae677104f3eccfa428e99c5b5e787bb`; exact-SHA CI [39670992419](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39670992419) passed backend TypeScript/Vitest and Android JVM/debug APK jobs.
- **Phase 4 movement/floors/world-interactions completion:** tested phase-specific code SHA `c0c231a501bb2996f261e7e9e4e5d66e4136d70b`; exact-SHA CI [39850368287](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39850368287) passed both required jobs. A follow-on combined branch tip `ab81c507c5f1ae0b767732a7247cf7afe5afd917` also passed both jobs in [CI 39859774332](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39859774332). Phase 4 remains complete for implementation and automated acceptance.
- **Phase 5 stable item identity and pickup claims:** final code/test SHA `fb722732261823ab2d969ac4e5a5b706b0f53308`; exact-SHA CI [40402007522](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40402007522) passed backend TypeScript build/tests and Android JVM/debug APK compilation. Phase 5 is complete for implementation and automated acceptance.
- **Phase 6 drops, partial stacks and floor-heap reconciliation:** tested code/test SHA `859be3d6b1aea3b3fe13802fe9298d2344162edc`; exact-SHA CI [40508581979](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40508581979) passed backend and Android jobs. Full/partial drops, ID preservation/splitting, exact heap deltas, quickslots, replay rejection and native missile impact outcomes are complete for implementation and automated acceptance.
- **Test boundaries:** Phase 22 is the automated/deployed-service preflight; the user-led physical-device gameplay test is reserved for Phase 23.
- **Roadmap:** read `ROADMAP.md` before starting a task. Its 23-phase dependency map is authoritative. Phases 1–9 are complete for implementation and automated acceptance under the explicit fail-closed support boundary; Phase 10, Canonical Protocol Schema and One Typed Event Path, is next and OPEN. Old phase numbers in historical logs refer to the former ten-phase plan.

## 2. Non-Negotiable Product and Engineering Rules

1. **Original SPD Java gameplay is the specification.** Combat hit chance, damage, defense, weapon/armor behavior, procs, buffs, actor timing, mob AI, item behavior and level generation must come from the original engine. Do not invent a TypeScript formula and call it SPD-equivalent.
2. **Do not lie to the player.** Never display placeholder maps/mobs as real game data, fake connection success, or report a transport/mode as functional without evidence.
3. **One authority per state transition.** Every movement, attack, mob turn, item transfer, death, floor change and temporary effect must have a single authoritative outcome. Local prediction is acceptable only with acknowledgement/reconciliation and rollback.
4. **No duplicate event pipelines.** There must be one typed parser and one sequence-aware state application path. Do not keep legacy string parsing alive alongside the structured router once migrated.
5. **No silent corruption.** Empty catch blocks around network, serialization or restoration errors are a defect. Preserve the last known-good state, emit diagnostics, and request resync when appropriate.
6. **Snapshots must be idempotent and complete.** Applying the same full snapshot twice must not duplicate actors, buffs, drops, inventory or visuals. An explicit empty collection means “remove all entities of this category”; a missing field must be handled according to a documented partial/full-snapshot contract.
7. **Use stable network entity identities.** Native `Actor.id()` is a local runtime/scheduler identity and must not be the sole cross-device mob identity. Use stable server/entity IDs and maintain a local ID mapping.
8. **Validate all untrusted payloads.** A client flag such as `engineResult: true` does not prove the reported combat outcome is honest. Validate action identity, target, range, state transition, sequence, request freshness and replay resistance.
9. **Keep the user’s requested branch.** Continue on `multiplayer-framework-core-14118577486727081892` unless explicitly told otherwise. Do not merge to the default branch or create unrelated branches as a workaround.
10. **Execute directly.** Avoid unnecessary questions, overlong preambles and repeating plans instead of doing the work. Inspect the latest code, implement the requested task, run the appropriate validation, commit with an English message, and report concrete results and remaining limitations.
11. **Parent phase acceptance is indivisible; conversations are sliced.** Implement one bounded subphase per conversation as defined in PROJECT_EXECUTION_PROTOCOL_AR.md. Do not mark the parent phase complete until every Roadmap acceptance item across all slices is complete.
12. **Update project memory.** Keep `GPT.md` and `ROADMAP.md` synchronized when code findings, phase status, architecture or acceptance criteria change.
13. **No Wrangler CLI suggestions for Android.** The user has explicitly said `npx wrangler` does not work on their Android environment and does not want it suggested. Use GitHub-based edits/Actions and the available Cloudflare dashboard/workflows where appropriate.
14. **Do not claim unperformed tests.** Distinguish static review, backend tests, Android compilation, deployment smoke tests and real two-device play. A green compile is not proof of working multiplayer.
15. **Avoid unrelated rewrites.** Respect the existing SPD architecture and the smallest coherent set of files needed for the phase. If a cross-cutting redesign is necessary, explain the concrete reason in the code/docs and keep it aligned with the roadmap.
16. **Re-check the live state before resuming a phase.** A user request naming a phase does not prove it is still open. Compare the current roadmap, branch source and exact-SHA CI; if it is already complete, avoid duplicate code and explicitly record the verified state before moving to the next open phase, unless the user asks for a distinct follow-up.
17. **Report mirrored tests honestly.** If `index.test.ts` and generated `index.test.js` execute mirrored cases, distinguish executions from unique source scenarios and do not describe the sum as unique tests.
18. **Continuous live documentation, every edit.** Every source/test/protocol/config/build/workflow/resource/docs change—including a one-character change—must update the relevant reference and log immediately in the same logical work unit. Keep GPT.md and ROADMAP.md synchronized; update deep-dive pages whenever responsibilities, dependencies, data flows, test evidence, or paths change. Do not accumulate documentation debt until phase completion.
19. **Document-first discovery, source-first editing.** Read the documentation index and relevant component/data-flow page before broad exploration, then verify the actual files/callers/tests at the active HEAD before changing code. Source is implementation truth; stale docs must be corrected, never blindly trusted. The Batch 2 tracker is temporary and must be removed after Batch 2 is completed.

## 3. Architecture Map — Read These Before Editing

The maintained deep reference starts at docs/multiplayer/README.md. Read its source-of-truth and continuous-documentation contract, then consult PROJECT_OVERVIEW.md, SYSTEM_ARCHITECTURE.md, COMPONENT_AND_FILE_MAP.md, AUTHORITATIVE_DATA_FLOWS.md, ANDROID_NATIVE_INTEGRATION.md, SERVER_VALIDATION_AND_STORAGE.md, PROTOCOL_MESSAGE_CATALOG.md, TEST_MATRIX.md, SESSION_RECOVERY_AND_SECURITY.md, SOURCE_FILE_REFERENCE.md, and BUILD_TEST_AND_CI.md. The file map accelerates discovery but never replaces opening source at the active HEAD. Large-source decomposition is a separate Batch 3 assessment; do not move source files during documentation work.

### Android / Java game engine

- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/Char.java`
  - Native hit calculation, attack pipeline, damage mitigation, defense, actor speed and base combat semantics. This is essential before changing combat replication.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/hero/Hero.java`
  - Player action execution, inventory/equipment, hero stats/talents/buffs, native attack result replication and hero damage sync.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/mobs/Mob.java`
  - Native mob AI states and transitions, native speed, attack/damage behavior, death and drop/reward lifecycle.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/Actor.java`
  - Actor IDs, scheduler ordering, cooldowns, `Actor.add/remove`, `spend`, `timeToNow`. Do not restore a scheduler object without understanding these semantics.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/levels/Level.java`
  - Native tile arrays and mutable world collections: transitions, mobs, heaps, blobs, plants, traps, custom tiles/walls, level lock and other level metadata.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/Dungeon.java`
  - Run seed, depth/branch, initialization and level switching. Multiplayer seed changes must happen before native generation, and floor switching must follow native lifecycle rules.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/GameScene.java`
  - Multiplayer level publishing is currently hooked into scene creation. This is also where render-thread/UI and map updates matter.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/TitleScene.java`
  - Multiplayer entry button.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerTransportScene.java`
  - Internet/LAN/Bluetooth transport choice.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerSetupScene.java`
  - Current transport setup, host/join assumptions, room/IP defaults and start-session behavior. Review this before claiming a transport is usable.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/HeroSelectScene.java`
  - Applies the authoritative seed before run generation; verify ordering whenever seed/session startup changes.

### Multiplayer Java package

Path: `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/`

- `MultiplayerManager.java`: session lifecycle, transport ownership, player registry, sequence tracking, pending requests, sending actions, seed reception and level publishing.
- `NetworkTransport.java`, `TransportCallback.java`, `NetworkMessage.java`, `MessageType.java`, `NetworkActionType.java`: protocol and transport contracts.
- `InternetTransport.java`: custom socket/TLS/WebSocket implementation; verify handshake, framing, fragmentation, ping/pong, timeouts and close handling.
- `LANTransport.java`: LAN discovery and socket host/client behavior; host setup currently needs correction/real-device verification.
- `BluetoothTransport.java`: provider interface and 2-player limit. It is not a complete native Bluetooth integration merely because the class exists.
- `EmbeddedMatchAuthority.java`: legacy/simple LAN authority; current behavior is only a rudimentary approximation and must not be treated as native SPD authority.
- `MultiplayerActionDispatcher.java` and `NetworkActionBridge.java`: convert native hero actions to network actions. An enum mapping alone does not mean the server implements that action.
- `MessageRouter.java`: structured message parsing and application of accepted actions/events/snapshots. This should become the sole typed event reconciliation path.
- `RemotePlayerActionReceiver.java`: legacy receiver with substring/unescape parsing. It overlaps with `MessageRouter` and is a known source of duplicate/wrong state changes; remove or refactor only after all behavior is covered by the typed path.
- `RemotePlayer.java` and `MultiHeroManager.java`: remote player model/instances. Remote hero identity and state must not be inferred from string fragments.
- `PlayerFOV.java`: local calculation of a hero's field of view; shared/competitive visibility policy needs mode-specific verification.
- `SPDLevelSnapshot.java`: exports state from the actual native SPD world. Extend this as the native snapshot schema evolves.
- `WorldSnapshot.java`: restores/reconciles the snapshot into a locally generated SPD level. This is a critical P0 subsystem.
- `CoopMode.java`, `PvPMode.java`, `DeathmatchMode.java`, `SurvivalMode.java`: rule descriptors. Check server enforcement as well; these classes alone do not implement a mode.
- `LootClaimManager.java`: in-memory position-only claim helper; do not rely on it as durable or depth-safe item ownership.

### Server, protocol and CI

- `server/src/index.ts`: 35-line stable Wrangler Worker main and compatibility facade; it re-exports historical named validators/types, `MatchRoom`, and the default handler from `server/src/worker.ts`.
- `server/src/worker.ts`: default Cloudflare Worker router; it maps `/room/{roomCode}/...` to the `MATCH_ROOM` Durable Object stub and retains the non-room informational response.
- `server/src/match-room/`: one `MatchRoom` Durable Object implementation split into seven inherited responsibility modules sharing the same state/SQLite instance.
- `server/src/index.test.ts` and `server/src/native-pickup-side-effect.test.ts`: existing backend contract/validator suites remain on `./index`; `server/src/entrypoint.test.ts` adds direct Worker-handler routing regression tests. These tests still do not instantiate a deployed Cloudflare Durable Object runtime.
- `server/package.json`, `server/tsconfig.json`, `server/wrangler.jsonc`: backend scripts/build/deployment configuration.
- `protocol/schema.json`: protocol schema; it must match `MessageType` and actual payloads. The current schema includes `LEVEL_DATA`; native Mob full-snapshot AI/scheduler fields were synchronized with server preflight during the 2026-10-21 Phase 1 audit.
- `.github/workflows/multiplayer-ci.yml`: on pushes to the permitted multiplayer branch, runs backend dependency install/typecheck/tests, Durable Object SQLite integration tests and Android JVM tests/`assembleDebug` when configured paths change. Its push/PR path filters explicitly include `core/**`, `android/**`, `server/**`, `protocol/**`, the workflow file, `ROADMAP.md`, `GPT.md`, `MULTIPLAYER_CONTINUATION_NOTES.md` and `docs/multiplayer/**`; edits to those docs do trigger CI, while unrelated root/platform docs do not trigger it by themselves.
- `.github/workflows/deploy-server.yml`, `.github/workflows/release.yml`: inspect before changing deployment/release behavior.

## 4. Current Verified State and Implemented Architecture

### Exact branch and current Phase 12 implementation baseline

- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`.
- Only working branch: `multiplayer-framework-core-14118577486727081892`. Never create another branch, merge, open a PR, or write to main/master.
- Phase 12 implementation/test SHA: `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8`; pushed and verified against the only allowed remote branch; exact-head CI 43921670336 passed Backend, Android and Durable Object SQLite jobs.
- **Phase 12 closeout source:** implementation/test SHA `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8`; the current documentation closeout is committed immediately after it on the same permitted branch.
- Backend evidence at Phase 12 closeout: 10 Vitest files / 744 reported executions (372 unique source scenarios; generated/mirrored TS/JS are not unique source tests).
- Historical Phase 11-B Android baseline evidence: JVM tests and Debug APK compilation passed; NativeCombatRuntimeIntegrationTest had 74 @Test methods and NetworkProtocolParityTest had 15 at that baseline. Current Phase 12-A sources have 78 and 20 respectively, plus 3 reconnect lifecycle tests.
- Durable Object evidence at Phase 12 closeout: 14 real Workers Durable Object SQLite integration tests passed.
- Phases 1–12 are complete for implementation and automated acceptance under their documented support boundaries. Phase 11-A characterization remains historical regression evidence; Phase 11-B and Phase 12-A/B closeouts are retained in the dated logs below.
- Android applies validated contiguous EVENT_BATCH rows with rollback-before-commit sequencing. The Worker binds requestId to authenticated player and canonical action/payload fingerprints, replays exact requests, rejects conflicting reuse, and commits the covered ACTION state/claims/receipt/event/sequence/world-time atomically with after-commit network delivery.
- Reconnect authentication uses a Bearer credential in the secure WebSocket upgrade header; identity is bound to the token owner, the token rotates, and each socket message checks that its attachment token remains current. The RECONNECT payload contains lastSequence only. Recovery replay policy remains complete contiguous ranges up to 50 events for eligible non-current publishers, otherwise full SNAPSHOT; RESYNC remains full SNAPSHOT.
- Protocol remains 25 message values and 23 action values. No production Worker deployment or physical two-device match is claimed.

### Phase status

- **Phases 1–9:** complete for implementation and automated acceptance under the limits recorded in ROADMAP.md.
- **Phase 10:** complete for implementation and automated acceptance; see the Phase 10-E closeout and historical records below.
- **Phase 11:** CLOSED for the accepted event ordering, request identity/replay, sequence safety, rollback and resynchronization scope at code/test SHA `2574489ff25e6f1fedc1e21718161bc5a7a1b230` / CI `43731016036`.
- **Phase 12-A / 12-B (CLOSED for implementation and automated acceptance):** authenticated token-owner sessions, credential rotation and Android reconnect; durable room rehydration and protected replay evidence; room schema migrations v1–2; atomic cross-table `LEVEL_DATA` replacement; persisted-session-token publisher loss/election/rebase with fail-closed missing-snapshot handling. Backend 372 unique source tests / 744 mirrored executions, real Durable Object SQLite 14/14, Android 132/132 + Debug APK and exact-head CI 43921670336 all pass. Production deployment and physical-device validation remain Phases 22/23.
- **Phase 13:** transport-independent room/session lifecycle.
- **Phases 14–16:** Internet/WebSocket, LAN, Bluetooth (or explicitly unavailable).
- **Phases 17–19:** Co-op lifecycle, PvP/Deathmatch, Survival.
- **Phases 20–21:** truthful host/join UX; localization, RTL/layout, accessibility and cleanup.
- **Phase 22:** automated cross-layer/multi-client scenarios, exact-SHA CI and deployed-service smoke checks.
- **Phase 23:** user-led physical-device gameplay test, deliberately last.

### Verified Phase 1 facts
- SPDLevelSnapshot exports schema/depth/branch/seed/dimensions/entrance/exit, tile and collision flags, transitions/exploration state, native metadata, stable Mob identities/bundles/state/buffs/cooldowns, heaps/items/heap flags, traps, plants, timed blobs and hero/inventory/combat/buff state. The Worker preflight now rejects repeated/out-of-range tile and exploration cells, duplicate Mob IDs/positions/stable identities, duplicate heap/trap/plant positions, duplicate blob classes, malformed item/trap/plant/blob fields, incomplete native Mob runtime state, invalid entrance/exit coordinates, missing/invalid seed and coerced string dimensions before persistence.
- WorldSnapshot preflights full snapshots and bounds values/bundles before live state mutation. Full snapshots use explicit empty arrays to remove stale objects. Restore/reconcile occurs on the render/game thread.
- Stable server entity IDs are distinct from local Actor IDs. Missing Mobs are rebuilt from serialized native bundles and registered with the Actor scheduler; stale Mobs are removed without rerunning local loot/reward death logic.
- Ordered heaps preserve item state/order without merge-causing drop semantics. Custom tile/wall visuals and native Level metadata are restored. FOV recomputation must not invent visited cells.
- Same-active-depth/branch dimensions can be replaced using the proper native Level type. A forced mid-restore failure verifies rollback. The rollback baseline is captured from live native objects instead of a JSON round trip that may omit primitive zero defaults.
- Runtime test names include worldSnapshotReconstructsMissingStableMobAndRepeatedRestoreIsIdempotent, firstSnapshotFailureAfterResizeRollsBackToLocalNativeWorld, sameSnapshotConvergesAcrossTwoLocallyDifferentGeneratedWorlds, snapshotPreflightRejectsMalformedHeroBuffBeforeChangingLiveWorld and worldSnapshotRestoresNativeHeapTrapPlantAndTimedBlobIdempotently.
- MultiplayerLevelMetadataTest covers custom tile/wall Bundle round-trip, empty metadata, idempotent visual application and invalid respawner metadata.

### Verified Phase 2 facts and trust boundary
- Native runtime coverage includes hit/miss, zero damage, shield-only hits, actual defense/retaliation, attacker post-state, blessed Ankh, delegated kill XP attribution, periodic Mob damage, Mob-to-player outcomes, native PvP/Ankh, secondary Mob procs with stable IDs/full bundles, stale events, duplicate-death prevention and convergence across different local Actor IDs.
- NativeMobCombatDelta must keep explicit complete/deltas and zero-valued HP/HT/position/shield fields. libGDX prototype/default optimization can omit primitive zeros; map-based JSON serialization was rejected because type metadata broke decode.
- Worker is TypeScript/Cloudflare and cannot directly execute the Java SPD engine. A designated level-publisher native SPD engine resolves Mob combat; the PvP target owner resolves incoming PvP. Worker validates authority/request/identity/depth/geometry/trusted pre-state/native transitions/bundles/loot/replay, then persists and broadcasts.
- Client-sent engineResult=true is not proof of an honest engine. The implemented trust model uses one elected Java SPD publisher as the shared Mob/Actor execution authority, with Worker validation/sequencing and resync on rejected native turns. This is not cheat-proof; stronger integrity would require a server-side engine that independently executes the Java SPD rules.
- Do not call native Mob.die() on a replica just to set its state; that can duplicate loot/reward. Use the authoritative tombstone/removal path.

## 5. Open Risks and Work After Phase 11

The current authoritative scope is the 23-phase plan in ROADMAP.md. Phases 1–12 are complete for implementation and automated acceptance within their documented support boundaries; Phase 12 final review and exact-head CI are complete. Phase 13 was the next not-yet-started implementation phase at this 2026-11-16 snapshot; it is now ACTIVE/PARTIAL as documented at the top of this file:

- **Phase 12 — durable recovery:** CLOSED for implementation and automated acceptance at `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8` / exact-head CI 43921670336. Session identity/reconnect, bounded event recovery, atomic room-schema migrations, complete transactional `LEVEL_DATA` replacement, and token-fenced publisher loss/election/rebase are implemented and tested (372 unique Backend source tests, 14 real DO SQLite tests, Android 132/132 + Debug APK). No production deployment or physical two-device claim; those are Phase 22/23 gates.
- **Phase 13 — session lifecycle:** common room/readiness state and failure-safe start/leave behavior.
- **Phases 14–16 — transports:** Internet/WebSocket, LAN, Bluetooth with an honest unavailable state if necessary.
- **Phases 17–19 — modes:** Co-op lifecycle, PvP/Deathmatch, Survival.
- **Phases 20–21 — UI:** truthful host/join/setup flow followed by localization, RTL/layout, accessibility, cancellation and cleanup.
- **Phase 22 — automated/service preflight:** real room/action lifecycle tests, multi-client scenarios, exact-SHA CI, deployment configuration and fresh-room Worker smoke test.
- **Phase 23 — user-led physical-device playtest:** final only. The user reports actual results; append coherent Phase 24+ fixes afterward and preserve symptoms/reproduction steps.

Phase 12-A and Phase 12-B are CLOSED for implementation and automated acceptance. This was the 2026-11-16 authorization boundary. The user has since explicitly authorized and begun Phase 13; do not treat this historical sentence as current. Do not begin Phases 14-16 until Phase 13 acceptance is verified.

Never assume a later phase is complete because a class or enum exists. Check current source and tests. Keep automated tests inside the phase that implements the behavior; only physical-device gameplay is reserved for Phase 23.

## 6. Recommended Work Method

1. Fetch the current branch head and verify it is still `multiplayer-framework-core-14118577486727081892`. Never assume the audit SHA is still current.
2. Read `ROADMAP.md` and identify the requested phase. Fetch the latest version of every affected file, including helper classes and tests.
3. Trace the flow end-to-end: native action -> dispatcher -> protocol payload -> server validation/persistence -> sequenced event -> typed client router -> native state reconciliation -> reconnect snapshot.
4. Before changing code, identify which existing implementation should be extended and which legacy path conflicts with it.
5. Implement the complete phase, including dependent code paths, schema, migration and tests. Do not stop after adding an enum, field or event name.
6. Run appropriate validation. For server changes, run the workflow's TypeScript build and tests. For Java changes, run Android debug compilation. For protocol/world changes, add focused automated tests. Reserve physical-device gameplay testing for Phase 23, after automated and service preflight.
7. Inspect the latest GitHub Actions run for the exact final SHA. If it fails, fetch the failing job logs, fix the cause and rerun. Do not report a prior commit's green status as proof for a newer commit.
8. Commit with a concise English message on `multiplayer-framework-core-14118577486727081892`.
9. Update phase status in `ROADMAP.md` and add a dated note here with changed files, exact commit, test status and remaining gaps.
10. In the final user response, report what actually changed, exact commit link, actual CI status, and what remains. Be direct; do not pad the answer with a long plan or claim unperformed real-device testing.

## 7. Definition of “Done”

The project is not done when it compiles or when two clients merely connect. Done means:

- Two physical devices can join the same real room and initialize a consistent native SPD run.
- Each gameplay action has one accepted/rejected result, one sequence, and consistent reconciliation.
- Native SPD combat, mob AI, actor timing, items, buffs and floor transitions remain correct.
- Snapshots reconstruct the complete gameplay-relevant world after reconnect or local divergence without duplicates or missing objects.
- Inventory/loot/death/revive/mode rules are consistent and exactly-once.
- Each advertised transport works on real devices; unsupported transports do not fake success.
- Backend integration tests, Java/build checks and deployed-service preflight pass for the exact release commit in Phase 22; physical-device play is separately recorded in Phase 23 and is never inferred from CI.
- The roadmap has no unresolved P0 items and known limitations are documented honestly.

## 8. Append-Only Working Log (Keep This Section Open)

### 2026-11-13 — Phase 9 final closeout audit and Phase 10 handoff

- Re-read the live branch history, all 21 Markdown files, Phase 9/10 scope, source/test baseline and exact CI evidence. Confirmed Phase 9 is complete for implementation and automated acceptance under its explicit support boundary; unsupported XP level-up/item callbacks, advanced Monk callbacks, RemoteHero/player LifeLink, unsupported item/Buff callbacks, SpiritArrow SPEED volleys and non-Mob targets remain fail-closed.
- Verified gameplay/test baseline `bc6c46b03fee040ff20311adb473b19ff78e9bb7` and exact CI run 43472587588: Backend 682 executions across eight Vitest files, Android JVM/Debug APK and three local Workers-runtime Durable Object SQLite tests passed.
- Real SQLite tests cover rollback/replay across eviction, persisted-snapshot publisher handoff with pending-combat closure, and committed-state reconstruction after eviction. This is local Workers runtime evidence, not a deployed production Worker.
- Corrected stale Phase 9 status/history references and synchronized the Phase 10 entry across GPT.md, ROADMAP.md, continuation notes and technical references. No gameplay source change was needed during final closeout.
- Historical note: at the 2026-11-13 Phase 9 closeout, Phase 10 was the next phase. The later 10-A through 10-E execution logs superseded that handoff; Phase 10 is now closed and Phase 11-A is eligible only after a fresh audit and explicit user request.



### 2026-10-29 — Explicit handoff before switching conversations

- The user asked to resume Phase 6, then explicitly asked to record the exact stopping point, remaining work and next action before moving to a new conversation.
- Rechecked the live branch and found Phase 6 already complete for implementation and automated acceptance; no gameplay changes were made during this read-only continuation audit.
- Read-only paths traced included native `Item.execute(AC_DROP)`, item split/merge ID behavior, `Hero`'s queued/published native mutation flow, `Item.cast` projectile setup, `MissileWeapon.resolveMultiplayerProjectileImpact`, and Worker DROP/THROW/heap-mutation validators. Current code captures source inventory state, checks destination identity/heap deltas, treats ambiguity as resync, and resolves projectile outcomes as `HEAP`, `PIN_CUSHION` or `CONSUMED`; Phase 6 already has focused regressions for these paths.
- Phase 7 is the active work area. Diff from Phase 6 checkpoint `859be3d6b1aea3b3fe13802fe9298d2344162edc` to tested source `9c2bf9c520a7f18067a331e14461ff2eefb9b8a6` shows ongoing item-use/food/potion/scroll/wand, shop, alchemy, inventory snapshot, protocol, Worker validation and backend-test work. Files are enumerated in the authoritative checkpoint above.
- The last source fix is `9c2bf9c520a7f18067a331e14461ff2eefb9b8a6`; exact-SHA CI [40909964645](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40909964645) passed backend TypeScript build/tests and Android JVM tests/debug APK compile. The mirrored test files each ran 203 cases (203 source scenarios mirrored; 406 total executions).
- **Resume with Phase 7, not Phase 6.** First compare all existing Phase 7 code to every item in `ROADMAP.md`, then finish gaps and add regressions; do not claim the phase done until exact final SHA CI passes. Keep Phase 22 deployed-service verification and Phase 23 physical-device testing open.



### 2026-10-29 — User-requested Phase 6 continuation completed by current-state verification

- Re-read the current branch head, the full execution rules, Phase 6 roadmap criteria, native DROP and stack split/merge behavior, destination-heap validation, missile-impact lifecycle, server mutation validators and focused regression tests.
- Confirmed Phase 6 was already complete on tested code/test SHA `859be3d6b1aea3b3fe13802fe9298d2344162edc`; exact-SHA CI [40508581979](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40508581979) succeeded for backend typecheck/tests and Android JVM/debug APK compilation. Its final regression commit adds tests for DROP replay/shared-cell heap reconciliation, quickslot quantity, and projectile outcomes.
- Verified current branch head `dd1e488306e1214fa266d1abd12ebcfb745c7183`. Its latest code/test ancestor `9c2bf9c520a7f18067a331e14461ff2eefb9b8a6` passed exact-HEAD CI [40909964645](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40909964645); the two later commits only edit GPT.md and ROADMAP.md. That latest green workflow reported 203 mirrored test executions per TS/JS file (406 executions, 203 mirrored source cases).
- No duplicate implementation was added: all Phase 6 acceptance items, including full/partial inventory-to-floor accounting, stack-compatible merge rules, stable IDs, item-by-item heap reconciliation, duplicate/replay rejection and native projectile `HEAP`/`PIN_CUSHION`/`CONSUMED` outcomes, are present and covered.
- Corrected the stale status in this document: Phase 6 is complete; the next whole phase is Phase 7 — Inventory Actions and Item Economy, which remains open. `ROADMAP.md` already records Phase 6 complete.
- No physical-device multiplayer match or deployed Worker end-to-end test was run; retain those gates at Phase 23 and Phase 22 respectively.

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

- The implementation/fixture SHA `40592960ac1a1ae93fda37b80adadfeb63d96cc0` first passed exact-SHA CI [40401131992](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40401131992). A final test-only refinement then made the Java duplicate-ID regression use two distinct items with the same declared ID and their own matching native bundles; final tested code/test SHA is `fb722732261823ab2d969ac4e5a5b706b0f53308`, and exact-SHA GitHub Actions [40402007522](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40402007522) passed both backend and Android jobs.
- Stable `Item`/`Heap` identifiers have bounded validation; native snapshot restoration requires unique heap/item IDs and exact identity/metadata agreement with decoded native Item bundles. Split/duplicate item IDs are tested.
- Durable item claims now include depth and branch plus stable heap/item IDs; room scope is the per-room Durable Object DB. The reservation uses `transactionSync`, allows only exact player/request retries, and migrates old claim schemas transactionally without dropping prior reservations.
- Regression coverage includes conflicting claims, exact retries, different depths/branches/rooms, malformed or duplicate identity fields, legacy schema recognition, and strict native heap restore. The first Android run exposed headless graphics initialization in a new test and an old hand-built snapshot fixture missing stable IDs; both were fixed without weakening production validation.
- Backend output: 173 tests in each mirrored `index.test.ts`/`index.test.js` file (346 executions, not 346 distinct source tests). Android JVM tests and debug APK compilation passed.
- No physical-device match or deployed Worker end-to-end test was run; Phase 22/23 boundaries remain unchanged. **Next whole phase: Phase 6 — Drops, Partial Stacks and Floor Heap Reconciliation.**

### 2026-10-26 — Dependency-based roadmap restructure

- Reorganized the former ten-phase plan into 23 dependency-based phases; active phase scope is in ROADMAP.md.
- Phases 1–4 remain complete. Phase 5 is next and must start with an audit of the item/effect changes already present on the branch.
- Latest checked branch HEAD: `c20ffb0730c4f8f9c82895faf93b595b7f2280e5`; no exact-HEAD workflow run/status was returned. The previously documented green tip `ab81c507c5f1ae0b767732a7247cf7afe5afd917` predates the newest Phase 5 code.
- The user explicitly reserved physical-device gameplay for Phase 23 and will report issues afterward; record those as new phases 24+.


### 2026-10-21 — Current state supersedes older checkpoints

- Verified snapshot-consistency code SHA: `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`. Exact-SHA CI run [39655327420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420) passed both backend and Android jobs.
- Historical baseline CI run 39557655189 passed its then-current gameplay SHA; the latest Phase 1 follow-up passed exact-SHA run 39655327420 on `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`.
- Phase 1 automated acceptance is complete after the final snapshot consistency audit: stable-ID Mob reconstruction, stale cleanup, idempotency, rollback after forced resize failure, native heap/trap/plant/timed-blob restore, independent-world convergence and strict server/Android preflight parity are covered by tests.
- Phase 2 implementation and automated acceptance are complete: native hit/miss/shield/retaliation/Ankh/reward/Mob-to-player/periodic/PvP/secondary-Mob paths are covered by runtime and backend contract tests.
- At the time of this earlier checkpoint, Phase 3 was next. Its completion is recorded in the 2026-10-21 Phase 3 verification entry below; Phases 4–10 remain open.
- No physical two-device run is claimed. Phase 10 must record it.
- Historical dated entries below preserve previous checkpoints; do not use their old phase status as current status.


### 2026-10-16 — Baseline audit and roadmap creation

- Audited the branch tree (2,174 entries; 1,320 Java files, 2 TypeScript files, 6 XML files, 35 paths matching test/spec naming) and reviewed the multiplayer package, key SPD engine integration points, server action/snapshot code, protocol schema, setup/title scenes, backend tests and CI workflow.
- Baseline commit: `657ce010edb03b55707d2b6d496abbb07b36fa7a`.
- GitHub Actions run `38759441278` succeeded for that exact SHA. This is compile/current-check evidence only, not real-device proof.
- Created `ROADMAP.md` with ten phases beginning with snapshot/reconstruction correctness and proceeding through native combat, native AI/scheduling, movement/transitions, inventory/effects, transport, game modes, protocol/recovery, UI and final end-to-end validation.
- Risks confirmed at the 2026-10-16 baseline included generic server Mob AI, overlapping event handlers, shallow backend tests, LAN/Bluetooth integration, depth-unsafe item claims, client-reported combat trust and premature setup readiness. `LEVEL_DATA` is present in the current schema. Open implementation work is tracked by Phases 3–10; do not treat historical risks as fixed unless the relevant current phase is verified.
- At this 2026-10-16 checkpoint, the next work started at Phase 1. This historical direction is superseded by the 2026-10-21 Phase 1 completion verification and is not the current next action.

### 2026-10-16 — Continuation checkpoint for native world restoration/combat

- User's active request: continue implementation of missing-world-entity reconstruction, dropped items/heaps, inventory, traps and timed effects, then match combat hit/miss, defense, damage and actor/action timing to original SPD Java engine. The user is moving to a new conversation because this one is lagging; use `MULTIPLAYER_CONTINUATION_NOTES.md` as the handoff document and do not ask the user to repeat context.
- Current branch head at checkpoint: `ba97f1b71605bec2e5642355fe0fcbc1add08f68` (documentation checkpoint); latest gameplay code commit before docs: `657ce010edb03b55707d2b6d496abbb07b36fa7a`.
- Last known green workflow run: `38759441278`, success for exact gameplay SHA `657ce010edb03b55707d2b6d496abbb07b36fa7a`. Recheck Actions for later runs before relying on this status. It does not prove two-device play.
- Added `MULTIPLAYER_CONTINUATION_NOTES.md` containing the exact resume branch, commit/workflow state, known code already present, specific unresolved gaps, next execution sequence and a copy-paste prompt for the next conversation.
- Current code already contains native snapshot export/restore scaffolding for mobs and buffs, heaps/items, traps, plants, blobs, hero combat/inventory/buffs, and native hero attack/damage outcome replication. Extend and test these paths; do not recreate parallel implementations.
- Critical gaps remain: stable network entity/item IDs; full and idempotent restoration contract; safe exact native bundle restoration without swallowed errors; durable depth-aware item claims; inventory and item lifecycle completeness; client-reported combat trust/replay validation; native effective speed and Actor scheduler/action costs; generic TypeScript mob AI is not native SPD AI. Phases 1, 2 and 3 in `ROADMAP.md` are NOT complete until their acceptance criteria and tests pass.
- Immediate continuation: inspect latest head and Actions; read `ROADMAP.md` and `MULTIPLAYER_CONTINUATION_NOTES.md`; audit current `WorldSnapshot.java`, `SPDLevelSnapshot.java`, `MessageRouter.java`, `RemotePlayerActionReceiver.java`, `Hero.java`, `Char.java`, `Mob.java`, `Actor.java`, `Level.java`, and `server/src/index.ts`; implement/fix tests; run backend typecheck/tests and Android `assembleDebug` on the exact code SHA; update the roadmap and report exact results.
- Durable execution rules reinforced: no unnecessary discussion, no false claims, no merge to main, no Wrangler CLI suggestions for Android, and no claim of physical two-device testing unless it occurred.

### Future notes

Append new dated sections here whenever a phase starts/completes, architecture changes, the user gives a durable rule, or verification reveals a new issue. Keep this file open-ended; do not replace this log with a closed summary.


## Historical checkpoint — 2026-10-16 execution update (superseded by 2026-10-21 verification)

Code changes on `multiplayer-framework-core-14118577486727081892` are currently at `25955a6d8e21f1947a4ac5c7afe7d3971cc76c4c` (the code commit; subsequent documentation-only commits may advance branch HEAD). GitHub Actions run [38809893294](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/38809893294) was pending when recorded; do not claim its tests passed until its final conclusion is checked.

Changes made:
- `WorldSnapshot.java`: removed constructor-default fallback objects when native serialized bundles are missing/invalid for mobs, items, traps, plants and blobs. Previously empty restore catches now log diagnostics instead of silently swallowing failures.
- `server/src/index.ts`: added `isValidNativeHpTransition` and applied it to player/mob attack reports. It rejects target HP increases and reported damage inconsistent with the HP delta; this is validation, not proof of an honest client-side native result.
- `server/src/index.test.ts`: added focused tests for hit/miss transitions, reported healing, mismatched damage and invalid numbers.

At the time of this historical checkpoint, these items were still open. Subsequent commits completed Phase 1 and Phase 2 automated acceptance. The 2026-10-21 consistency re-audit found a server/Android snapshot-preflight mismatch; it has since been fixed and verified by exact-SHA CI run 39655327420. Native Mob AI/Actor scheduling and end-to-end real-device verification remain tracked in later phases. No physical two-device test was performed.


## Historical verification correction — 2026-10-16 (superseded)

- A first Android compilation of the strict-bundle/logging changes failed because five catch clauses still listed `ReflectiveOperationException` after constructor fallback code had been removed. This failure was inspected from Actions logs, and the obsolete checked exception types were removed in commit `63da31501485255c4ebae7b9f6bd04f4ae511fdb`.
- The new validation run for that fix is [38810085987](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/38810085987), pending at the time of this update. Do not report the Android build as passing until that exact run completes.
- The earlier backend job passed on code SHA `25955a6d8e21f1947a4ac5c7afe7d3971cc76c4c`, including TypeScript build and tests; that is not a passing full-workflow result for the latest code SHA.


## Historical Phase 2 continuation checkpoint — 2026-10-16 (superseded by later automated acceptance)

- Gameplay code checkpoint: `e911d7a7e76f85a1c3a7b10675715f2ee62d1ef1`; CI run [38937930225](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/38937930225) had backend tests green while Android validation was still running at checkpoint time.
- Native mob-to-hero damage and PvP attacks now include and validate target buff pre-state against saved authoritative hero/mob state; protocol schema now describes the native mob damage payload and conditional combat outcome fields.
At the time of this checkpoint Phase 2 remained open. Later commits added native runtime tests for secondary/periodic effects, PvP/Ankh and replay handling, and the current phase status records its automated acceptance baseline. The broader trust boundary still matters: the Worker cannot independently prove all client-reported Java RNG/combat decisions, and the absence of a physical two-device test is unchanged.
- Continue implementation and tests directly; do not report Phase 2 complete merely because CI is green or scaffolding exists.


## 2026-10-21 Phase 1 consistency-audit log

- Re-read `ROADMAP.md` and this notebook, then compared `server/src/index.ts` native snapshot admission with Android `WorldSnapshot.validateForRestore()` and the `NativeLevelSnapshot` protocol definition.
- Confirmed a real interoperability defect: server validation did not uniformly reject duplicate positions/identity collisions and omitted Mob runtime fields that Android restore requires. Such a snapshot could be persisted by the Worker and subsequently rejected by Android, causing unnecessary resynchronization.
- Hardened server validation before persistence; added regression tests for duplicate tile/exploration cells, heap/trap/plant positions, Mob local IDs/positions/stable IDs, duplicate blob classes, out-of-range values and incomplete native scheduler fields. Updated protocol schema requirements to match actual native snapshot fields.
- Commits: `1a5d4c537ee3c2e8b6da88c126310e1499ff42c4` (validator), `39f7441b39874988b3b4293defc48f65ec4745cf` (tests), `81ed967088aedbfc1bcc65773a8cb5dd0774c087` (protocol schema).
- CI run [39654793671](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39654793671) was superseded during iteration. After correcting the test fixture and adding strict entrance/exit/seed validation, exact-SHA workflow [39655327420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420) passed both required jobs on `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`.
- No real two-device Android session has been executed by this workflow. Keep that as a Phase 10 release gate.


## 2026-10-21 Phase 1 completion — server/Android snapshot consistency verified

- Current code SHA: `73cf9c76c936f0dd0eade1689c8f9e8bbdb1af30`.
- Exact-SHA workflow [39655327420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39655327420) passed both jobs: backend TypeScript build plus Vitest, and Android JVM tests plus debug APK compilation.
- The cross-layer audit found the server could admit snapshots with duplicate tile/exploration/heap/trap/plant/Mob positions, duplicate identities/blob classes, incomplete native Mob scheduler fields, and invalid entrance/exit/seed fields that the Android side would reject or rely on. The validator now performs shared strict checks before persistence.
- Tests cover duplicate conflicts, incomplete Mob scheduler state, out-of-range cells, invalid entrance/exit coordinates, missing seed and string-coerced dimensions. The fixture for valid native Mob-turn snapshots now includes `defenseSkill`; strict validation was not weakened to make the tests pass.
- `protocol/schema.json` now requires native Mob scheduler/AI fields for a complete full snapshot.
- Phase 1 is complete for implementation and automated acceptance. This does not claim a physical two-device test; Phase 10 remains responsible for real-device and deployed Worker verification.
- Next whole phase: Phase 3 — native Mob AI and Actor scheduling. Do not start it until the phase scope and current repository are re-read from the latest branch head.


## 2026-10-21 Phase 2 re-audit — current verified status

- Phase numbering is fixed: Phase 1 = lossless native snapshots/restoration; Phase 2 = native combat replication; Phase 3 = native Mob AI/Actor scheduler.
- Re-read Phase 2's acceptance criteria, `NativeCombatRuntimeIntegrationTest.java` (28 native runtime tests), `NativeCombatAuthorityPolicyTest.java`, `server/src/index.test.ts` (107 backend tests total), `server/src/index.ts`, `protocol/schema.json`, and `.github/workflows/multiplayer-ci.yml` on the current branch.
- Verified coverage includes native hit/miss/zero-damage/shield-only, retaliation and attacker post-state, blessed Ankh and kill reward attribution, Mob-to-player/periodic damage, target-owner PvP, secondary Mob deltas with stable IDs and full bundles, duplicate-death prevention, replay/stale-state checks, authority ownership, buffs/shields, loot and resync on untrusted reactive damage.
- Exact current branch-head CI [39656587836](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39656587836) passed both backend and Android jobs on `0a88887fa01bed79bc317f28d73692c5192b78da`.
- Phase 2 remains complete for implementation and automated acceptance. Do not add duplicate code to make the phase appear newly implemented; keep the evidence current. Physical two-device validation remains Phase 10 and is not claimed.
- At the time of this Phase 2 re-audit, Phase 3 was next. The later 2026-10-21 Phase 3 completion entry supersedes that status; Phase 4 is now next. Phase 2 must never be skipped in user-facing summaries.

### 2026-10-21 — Phase 3 native Mob AI and Actor scheduler completed

- **Tested code SHA:** a5565ea05ae677104f3eccfa428e99c5b5e787bb. Exact-SHA GitHub Actions run [39670992419](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39670992419) completed successfully: backend TypeScript build and Vitest passed; Android JVM tests and debug APK compilation passed.
- **Single native execution authority:** the elected Java SPD level publisher executes the original shared Actor scheduler. Other clients skip independent shared Mob/Blob/Mob-target Buff/respawner turns. The TypeScript Worker validates, persists and sequences resolved native state; it does not replace SPD Mob AI with generic pathing.
- **Callback timing:** shared actor results are committed only after original action completion. When shared act() returns false, the scheduler defers publication until the callback calls Actor.next(); this covers animated attacks and delayed/special projectile callbacks. Native damage/procs/cooldown still use the original SPD path.
- **Snapshot/AI convergence:** Mob AI state (target type/stable target ID/target cell, state, alert/visibility, effective speed, cooldown and buffs) restores after remote Hero replicas exist. This fixes the first-snapshot PLAYER target loss. Worker native-turn counters must increase by exactly one and the accepted counter is restored through full resync.
- **Runtime scenarios:** NativeCombatRuntimeIntegrationTest contains 36 test methods at this checkpoint. Phase 3 coverage includes sleeping/fleeing/out-of-sight state, stable target rebinding, disconnected targets, native obstacle/diagonal pathing and fleeing, Haste/effective-speed/cooldown round trips, animated attack deferral and special callback-driven effects. Existing native combat tests preserve authoritative/idempotent death, reward and loot behavior.
- **Backend tests:** CI reported 220 successful Vitest executions across index.test.ts and its generated index.test.js counterpart; those files exercise corresponding test cases, so this is not 220 distinct source scenarios.
- **Limits:** no physical two-device match or deployed Worker end-to-end test has been performed. Keep both as Phase 10 release verification. Publisher disconnect/authority handoff remains Phase 9 work, not Phase 3.
- At this historical Phase 3 checkpoint, Phase 4 was the next whole phase. That status is superseded by the Phase 4 completion entry below.

### 2026-10-22 — Phase 4 movement, floor and world-interaction completion

- **Tested code SHA:** c0c231a501bb2996f261e7e9e4e5d66e4136d70b. Exact-SHA GitHub Actions [run 39850368287](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39850368287) passed both required jobs: backend TypeScript build/tests and Android JVM tests/debug APK compilation.
- **Native FALL path closed:** SPD calls Chasm.heroFall() before entering a pit. Multiplayer now sends a separate FALL intent, peers replay the native Chasm/InterlevelScene path, and Level.fallCell() chooses a deterministic safe destination from the generated floor seed and shared source Hero cell. The Worker waits for the publisher destination snapshot plus every connected living peer's matching LEVEL_READY state before committing.
- **Regular stairs and recovery:** destination floor data must come from the publisher; depth, branch, seed, landing cell and ready Hero snapshots must agree. The room remains at source depth until atomic commit. Timeout/abort returns through native loading. A separate admission gate rejects concurrent transitions and invalid/dead/unpublished initiators.
- **World actions:** constrained native snapshots preserve legitimate doors/keys, secret terrain, barricades/destructible terrain, mining, movement-triggered traps/plants/wells, NPC interactions and chest changes while rejecting unrelated terrain/object/loot/inventory edits. Unsupported nonzero branches are rejected.
- **Tests:** Vitest reported 242 successful executions across index.test.ts and its generated JavaScript counterpart (121 mirrored source test cases); NativeCombatRuntimeIntegrationTest has 37 methods, including deterministic safe multiplayer fall landing and hazard-exclusion coverage.
- **Limits:** no physical two-device session or deployed Worker end-to-end test was performed. Those are still Phase 10 release checks; Phase 4 is complete for implementation and automated acceptance, not complete final-release verification.
- **Next whole phase:** Phase 5 — items and effects. Publisher handoff remains Phase 9; real-device/deployment evidence remains Phase 10.

### 2026-10-23 — Phase 4 resumed audit and current-branch verification

- Re-read the complete current Worker action branches and Android world-action/transition paths. The server has a shared accepted-action branch for `UNLOCK`, `MINE`, `INTERACT` and `OPEN_CHEST`; peer `MessageRouter` handling for `LEVEL_TRANSITION`/abort is present. The earlier suspicion that those entire handlers were absent came from a partial excerpt and is superseded by this full-source audit.
- The phase's specific implementation and acceptance remains recorded against `c0c231a501bb2996f261e7e9e4e5d66e4136d70b` and CI `39850368287`. The later branch tip `ab81c507c5f1ae0b767732a7247cf7afe5afd917`, which includes follow-up stable item identity/pickup/drop work, passed both CI jobs in [39859774332](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/39859774332).
- Branch HEAD before this documentation-only audit was `ab81c507c5f1ae0b767732a7247cf7afe5afd917`. No two-device or deployed Worker run is claimed; those remain Phase 10 checks.
- Phase 4 remains complete for implementation and automated acceptance. The next whole phase is Phase 5 — items and effects.

### 2026-10-28 — Resumed Phase 6 and verified current branch state

- Re-read `GPT.md`, the authoritative Phase 6 scope, the drop/partial-stack/projectile implementation and its Worker/Android tests. The live branch was already beyond the earlier saved checkpoint: Phase 6 was marked complete on `859be3d6b1aea3b3fe13802fe9298d2344162edc`, and later commits had started Phase 7 inventory-economy work.
- Verified branch HEAD `99d4d6e4fdf4aab7487f68b7b13321f1a4e81ea5` and its exact-HEAD workflow [40515866931](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40515866931). Backend TypeScript build passed, 380 Vitest executions passed across mirrored TS/JS files (not 380 unique source scenarios), and Android JVM tests/debug APK compilation passed (`BUILD SUCCESSFUL`).
- Confirmed the current source still has the Phase 6 stable identity and heap-delta validation, the full/partial DROP checks, and the deferred native projectile-impact path for HEAP / PinCushion / consumed outcomes. No duplicate Phase 6 implementation was added because the existing phase is already complete and its regressions pass on the later branch tip.
- No deployed Worker end-to-end test or physical-device match was run. Those remain Phase 22 and Phase 23 respectively. Phase 7 is the next phase and already has partial code on the branch, but stays open until its complete scope is audited and accepted.


### 2026-10-28 — Phase 6 continuation and Phase 7 CI recovery

- Resumed from the actual branch state instead of recreating Phase 6: `ROADMAP.md` and the latest code confirm Phase 6 is already complete for implementation and automated acceptance, including exact full/partial DROP source remainders, floor heap item-by-item reconciliation, native missile impact outcomes, and regression coverage.
- Audited the current branch's Phase 7 entry work. The commit `3ce9ece02165a0aed8d4097404849930fcb2609c` had a Java string-escaping error in `MultiplayerActionDispatcher.java` for the `sourceTerrain` mining detail. Fixed it in `1e9087d8ec02f04879853fc10c2d6748070f1fe1` using valid JSON string construction.
- Exact-HEAD CI [40729427066](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40729427066) passed backend TypeScript build/tests and Android JVM tests/debug APK compilation. This verifies the latest code tip but is not a Phase 7 acceptance claim.
- No deployed Worker end-to-end test or physical-device match was run. Phase 7 remains open; the next whole-phase work is to audit and finish its native inventory actions/economy acceptance criteria.


### 2026-10-29 — Phase 6 continuation audit and exact-HEAD regression recovery

- Resumed from the current branch and re-read `GPT.md`, the Phase 6 entry in `ROADMAP.md`, and the native DROP, heap reconciliation, and missile combat-impact paths.
- Confirmed Phase 6 had already met its implementation and automated-acceptance criteria on this branch: exact full/partial DROP accounting, stable IDs, quickslot deltas, shared-cell heap reconciliation, replay rejection, and native missile landing/PinCushion/consumption are implemented and tested. No duplicate Phase 6 implementation was added.
- The latest prior HEAD had two mirrored failures in a Phase 7 mining-buff regression. Fixed the validator wiring in `server/src/index.ts` by passing serialized values to `isValidNativeUnchangedBuffState` instead of already-parsed objects. Fix commit: `9c2bf9c520a7f18067a331e14461ff2eefb9b8a6`.
- Exact-HEAD CI [40909964645](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40909964645) passed backend TypeScript build and tests (203 tests in each mirrored TS/JS test file; 406 executions, not unique scenarios) and Android JVM tests/debug APK compilation (`BUILD SUCCESSFUL in 54s`).
- Phase 7 remains open. No deployed Worker end-to-end test or physical-device match was performed; keep those at Phase 22 and Phase 23 respectively.


### 2026-10-29 — Phase 7 inventory action-cost binding and audited scope

- Continued from the actual Phase 7 checkpoint rather than repeating Phase 6. Re-read the operating notes and Phase 7 acceptance criteria, then traced native item consumption, the fail-closed scroll/wand paths, equipment, shop transactions, alchemy, and the action-bound world-mutation submission/acceptance path.
- Added `isValidNativeMutationActionCost` in `server/src/index.ts`. For actions protected by the native-mutation lock, the server now compares the cooldown delta from the trusted Hero pre-state to the reported native post-state with the exact `actionCost` accepted and added to world time. A snapshot cannot be committed when its native cooldown cost disagrees with the accepted world-time cost.
- Added positive/negative regressions in `server/src/index.test.ts` for matching costs, zero/negative/clamped deltas, mismatched costs, invalid values, and missing cooldowns.
- Exact-source CI [40927978622](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40927978622) passed backend TypeScript build/tests and Android JVM tests/debug APK compilation. Vitest reported 205 tests in each mirrored TypeScript/JavaScript output (410 executions, not 410 unique scenarios).
- Phase 7 remains **OPEN**. Scroll `READ`, wand `ZAP`, and Shopkeeper buyback are intentionally rejected rather than accepted without complete native transaction validation. The remaining work is to finish auditing the full supported/unsupported item-action matrix and implement additional native paths only where their complete before/after state can be validated. No deployed Worker end-to-end or physical two-device match was run; Phase 22 and Phase 23 remain open.
- Code commit: [3291bfb](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/commit/3291bfbca20d540aeab8b323c93d2633c473ef4e). Follow-up item-clock verification and its exact-HEAD acceptance are recorded below.


### 2026-10-29 — Phase 7 native consumable clock reconciliation

- Traced the original Java engine: `Actor.storeInBundle` serializes `Hero.time`, and native food/potion code calls `Hero.spend()` before publishing the resolved item transaction. The previous server comparison treated that time field as immutable, although native cooldown advances along with it. Updated the consumable validator to allow `time` only when the Hero actor-time delta equals the top-level cooldown delta.
- Tightened timed `Haste`, `Invisibility`, and `Levitation` validation: the serialized buff expiration time must agree with `buffCooldown` when evaluated against the same native Hero actor clock. Added positive native-clock fixtures and negative tests for mismatched or missing clock/cooldown fields and forged buff duration.
- Intermediate CI [40928973468](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40928973468) caught the new mismatch-clock regression before the buff-schedule check was implemented. The follow-up fix is [e4f57ad](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/commit/e4f57ad0d65f9857a346a67879db6182631897d2); exact-HEAD CI [40929166097](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/40929166097) passed backend build/tests (206 mirrored source cases executed twice, 412 reported executions) and Android JVM tests/debug APK compilation.
- Phase 7 remains **OPEN**. Scroll `READ`, wand `ZAP`, and Shopkeeper buyback still fail closed until their native outcomes can be validated completely. The broader acceptance work remains outstanding, and no deployed Worker end-to-end or physical-device two-player test was run; Phase 22 and Phase 23 remain open.


### 2026-10-30 — Phase 7 inventory actions and item economy completed

- Completed the full Phase 7 acceptance scope. Enabled item actions use original native SPD resolution; the Worker validates trusted pre-state, accepted action identity/cost, inventory/economy/quickslot changes, floor results, stable IDs and replay/claim state.
- Enabled paths include supported food/potions/scroll reading, regular equipment actions, Shopkeeper BUY/SELL/BUYBACK, Gold/EnergyCrystal/key/chest transactions, alchemy, DarkGold mining and the supported Endure/Nature's Power abilities. Unsupported scrolls/wands, conditional or transformed equipment, quest rewards, non-whitelisted abilities and ambiguous bag/item changes fail closed.
- Final audit fixes: blocked pickup effects that would desynchronize run-global Ring knowledge; blocked unsupported potion side effects before consumption; rejected LostBackpack's multi-system restore callback; and rejected tipped-dart merging when it would spawn extra ordinary darts. Java and backend regressions cover each boundary.
- Exact tested gameplay SHA `744b78cebfae17609dd2b7d43e9d19bd42774056`; exact-HEAD CI [41112954455](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41112954455) passed schema validation, backend build, 456 Vitest executions, Android JVM tests and debug APK compilation.
- Phase 7 is **COMPLETE for implementation and automated acceptance**. Phase 8 is next. No deployed Worker end-to-end smoke test or physical two-device match was run; those remain Phases 22 and 23.


### 2026-10-31 — Phase 8 inventory persistence, restoration and exactly-once rewards completed

- Completed Phase 8 on `multiplayer-framework-core-14118577486727081892`; exact tested gameplay commit: `e36bc8030755050e3eae3d45ccab4db1040a65f5`.
- Added bounded, versioned `MultiplayerRunProgress` capture/restore for native statistics, catalog state, local badges, generator decks, limited drops, special/secret-room state, ring knowledge, chapters, generated floors, pending floor drops and quickslot placeholders. Hero/inventory bundles retain exact nested ownership, item IDs, partial stacks, equipment and quickslots; restore bypasses normal pickup auto-packing/stack merging.
- Closed accepted-state persistence gaps for native combat results, Ankh consumption/revival and validated world mutations. Trusted pre-state matching binds notes, key counts, quests and Potion/Scroll identification so unaccepted intents cannot rewrite them. Native bundles are bounded and preflighted before any world mutation.
- Added stable per-depth/Mob kill-reward receipts; the same kill cannot be claimed again under a different request ID. Inventory/drop/heap/quest/statistics regression coverage includes full snapshot reapplication, nested containers, remains/skeleton heaps, dew, keys, quest items and LostBackpack after Ankh revival. Inactive NPC quests now clear stale flags/rewards during restore.
- Exact-head CI [41230208577](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41230208577) passed backend typecheck, **472/472** Vitest tests, Java tests and Android Debug APK compilation (`BUILD SUCCESSFUL`).
- Scope note: individual co-op death intentionally does not invoke the single-player `Hero.reallyDie()/Bones.leave()` final-run path; that would delete a local run and write a device-global Bones file. Multiplayer persists existing skeleton/remains heaps and the authoritative LostBackpack heap instead. Physical two-device and deployed Worker end-to-end checks remain Phases 22/23.
- Phase 8 is **COMPLETE for implementation and automated acceptance**. Next: **Phase 9 — Native Buffs, Consumable Effects and Timed State**. Do not infer Phase 9 completion from Phase 8's Hero/run-state persistence.



### 2026-10-31 — Phase 9 native Hero Buff reconciliation checkpoint

- Exact tested gameplay code/test SHA: `d1c2f180f29846ce16d20c010a38805754b9b70f`; exact-HEAD CI [41240428476](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41240428476) passed Backend typecheck/tests and Android JVM tests/debug APK compilation.
- Fixed native Hero Buff state parsing for nested Java Buff classes outside `actors.buffs` (including `BrokenSeal.WarriorShield`, `Blocking.BlockBuff` and `Wand.Charger`). Their rows are parseable and remain immutable unless a dedicated source-tick validator explicitly supports them.
- Added narrow validation for `Char.damage()` side effects: only native `Frost` and `MagicalSleep` removal is permitted during an HP/shield-damaging Hunger/Poison tick; all other unrelated buff rows must remain unchanged. Poison ticks are rejected when `LifeLink` exists because the current single-Hero result omits the linked target's mutation.
- Removed `Levitation` from background-expiry admission. Its native `detach()` calls `Level.occupyCell()`, so treating that as a simple missing buff could hide tile/trap/world effects.
- Phase 9 remains OPEN. Wand.Charger item charge synchronization, Recharging interaction/order, other shield actors, broader periodic effects and potion/scroll lifetime coverage, exactly-once/replay, death handling and reconnect-expiry behavior remain mandatory work.

## Historical Phase 10 execution log — 2026-11-14 (bounded slice 10-D — typed PLAYER_LEFT path)

- Start HEAD was rechecked as `c51872ac0f3ce52513fcace478ba188456cb943e`; exact matching CI 43518516010 had all three jobs green. All 21 tracked Markdown files were reread before source changes.
- Audited MessageRouter, RemotePlayerActionReceiver, Java message types, manager identity lookups, render-thread scheduling and actual Worker outputs. `MatchRoomBase.webSocketClose` is the real PLAYER_LEFT producer; `MatchRoom.fetch` also produces PLAYER_JOINED, which intentionally remains on the default legacy route. Enum-only names and EVENT_BATCH inner event names were not treated as outer-message implementations.
- Expanded the PLAYER_LEFT regression first, while the original default route was still active. It proved registry and reverse identity removal, Actor scheduler removal, every Mob target reference cleanup (while preserving SPD's last-known target cell), multiple Buff detach/Actor removal, sprite parent/reference removal, malformed-payload senderId fallback and ignoring a local-player leave. Pre-migration test-only SHA `6e5ea7c88ba0238d46c3d728ca0fb4437d3f3630` passed all three jobs in CI 43521307026.
- Added an explicit MessageRouter PLAYER_LEFT case, dispatched through Game.runOnRenderThread(...), and moved the same cleanup behavior without changing its identity/fallback/side-effect semantics. RemotePlayerActionReceiver retains its other responsibilities and now refuses direct PLAYER_LEFT reapplication with the existing requestResync call. No PLAYER_LEFT server producer or Worker validator was changed.
- The full PLAYER_LEFT regression now runs through the typed path and directly exercises the legacy refusal guard. NetworkProtocolParityTest remains at 15 tests; NativeCombatRuntimeIntegrationTest is now at 64 @Test methods. EVENT_BATCH tests and receiver guard were retained unchanged.
- Intermediate typed-path CI 43521714424 exposed only a compile-time test fixture omission (the new assertions referenced a TestTransport variable not retained by the fixture). The fixture was corrected in `cc61c68625f587576ca530aef3354bfaffe9e140`; no assertion was removed or weakened.
- Final implementation/test SHA `cc61c68625f587576ca530aef3354bfaffe9e140` passed exact-head CI 43522055301: Backend 10 files / 708 executions, Android JVM tests and Debug APK (`BUILD SUCCESSFUL`), and three Durable Object SQLite runtime tests all passed.
- Phase 10 remains OPEN because this was one bounded convergence unit, not a claim that every supported outer message has migrated. PLAYER_JOINED and other remaining default/legacy paths, plus field-level contract parity, require separate evidence. Phase 11 was not started; do not start it automatically.

## Latest checkpoint — Phase 17-B

- Current branch remains `multiplayer-framework-core-14118577486727081892`; last committed baseline before this work is `f462e00ebd496b9d2f1426ff680d1416970f979f`.
- Phase 17-A is accepted. Phase 17-B code now covers Ankh-gated revival, spectator/action gates, unresolved-life floor-transition protection, voluntary leave vs reconnect, lobby owner/publisher alignment, terminal MATCH_END, and Durable Object persistence/rollback.
- Local source changes and `docs/multiplayer/PHASE17_B_PLAYER_LIFE_AND_MATCH_END.md` are not committed yet. Re-run the complete server suite and Android `test assembleDebug`, then run Durable Object SQLite and CI before committing.
- Do not launch emulator, ADB or real-device/network tests. Real runtime acceptance stays after Phase 22. Multiplayer UI rebuild remains Phases 20–21.
- Keep WebGPT task `d8ff20f1-780c-4e55-acc5-ed2dfe8d71be` RUNNING; do not finish the task unless explicitly requested.


## 2026-11-22 - Phase 18-B latest local worktree checkpoint

- Last committed source/docs baseline is `d4bec2d3218bfbb67e66e03a04d1f03f499da68e`; all Phase 18-B modifications remain uncommitted on the only permitted branch.
- Backend: TypeScript build PASS; Vitest 477/477; focused competitive/MatchRoom integration 126/126 (11 competitive policy + 115 MatchRoom). Real Durable Object SQLite 24/24 (including Deathmatch private-respawn and PvP Arena spectator/MATCH_END native MOVE cases). Android `test assembleDebug --no-daemon --rerun-tasks` BUILD SUCCESSFUL (58/58 tasks; JUnit reports 249/249 across 24 XML reports, zero failures/errors/skips; NativeCombatRuntimeIntegrationTest 91/91; Debug APK 35,268,168 bytes).
- Work includes server competitive life/score/result policy, identified lethal paths, private one-use Deathmatch ticket/REVIVE consumption, native client respawn request and rejection/reconnect handling, recipient-filtered competitive snapshots/events with native view radius/LOS, durable matchResult and one terminal event.
- Historical note superseded by the 2026-11-25 closeout: Phase 18-B had not yet been accepted on this date; static-map privacy remains deferred until after Phase 22. The initial same-tick competing-kill transaction and stale publisher-result-after-handoff cases are now covered, at that time, the producer-specific retaliation/self-death audit was still pending and was completed in the 2026-11-25 closeout; cross-ticket publisher results across simultaneous tickets are now covered by a two-attacker/two-Mob integration regression; static-map fog-of-war redesign remains open. Server MatchRoom tests cover delegated lethal PvP, direct Level-Publisher Mob ATTACK, first-winner/one-MATCH_END serialization and stale handoff result rejection, plus MatchRoom Deathmatch REVIVE accept/reject/replay plus actual DO ACTION/REVIVE session dispatch, transaction rollback, retry and idempotent replay. Real DO SQLite covers Deathmatch scoring/MATCH_END and grant persistence/rollback/one-use consume across eviction. Headless JVM tests cover native safe-cell selection, strict REVIVE JSON, same-request retry, rejection rollback and mode/session/ticket gating. Current FOV filters dynamic actors/events but not static terrain/transitions/native metadata because the protected native restore contract requires a complete world snapshot. No exact-head CI, production smoke or device test has been run.
- Continue from this same worktree and inspect Git status/diff before edits. Keep WebGPT task `d8ff20f1-780c-4e55-acc5-ed2dfe8d71be` open.

## Latest checkpoint — 2026-12-01 — Batch 4 Native SPD adapter slice (local only)

- Current branch: `multiplayer-framework-core-14118577486727081892`; current local commit: `489a2847e` (`Implement fail-closed SPD room authority adapter`). Branch is **ahead 36** of its origin tracking ref. No push, PR, merge, deploy or CI run was performed.
- Added `SPDNativeRoomAuthorityPort` against live SPD `Dungeon`, `Level`, Hero/RemoteHero, `SPDLevelSnapshot` and `RoomLobbyState`. `Game.isOnRenderThread()` identifies the thread executing the LibGDX render loop; all Native authority reads/operations fail closed off-thread.
- `prepareHostSeed()` selects the host run seed only after a local non-Internet Host has a connected transport and `TRANSPORT_CONNECTED`, with `createRoomOnConnect=true`. Pending sockets, Guests and Internet sessions are rejected before `Dungeon.initSeed()` can change the seed. The chosen seed is pinned in `MultiplayerManager`; the helper is not yet invoked by `MultiplayerSetupScene`.
- Adapter admits only `COOP_DUNGEON`. It validates the strict pre-world state, actual Hero proof, matching full native level snapshot identity/schema, all tile positions and required world/Hero/inventory fields; it builds the `SNAPSHOT` envelope consumed by `MessageRouter`. A Guest without a genuine `RemoteHero` cannot pass READY/START. In-match leave and publisher-disconnect handoff remain fail-closed until native transactional commits exist.
- **Latest forced Core rerun:** `gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1` — BUILD SUCCESSFUL, 36 JUnit XML reports, **343 tests / 0 failures / 0 errors / 0 skipped**. Focused counts: LocalRoomAuthorityTest 15/15; MultiplayerReconnectLifecycleTest 38/38 (includes connected Host seed gate and the existing Bluetooth transport-state regression); LANTransportTest 13/13; MultiplayerConnectionFlowTest 7/7; SPDNativeRoomAuthorityPortTest 4/4.
- **Android Debug build:** `:android:assembleDebug --no-daemon --console=plain --max-workers=1` — BUILD SUCCESSFUL, 46 actionable tasks (5 executed, 41 up-to-date). APK: `android/build/outputs/apk/debug/android-debug.apk`, 37,141,703 bytes, SHA-256 `772AA5752B3B3942815D28A7A690DDEB7775FE47DDDFF83D4A8A90A9B5EBF737`. Build evidence only; no install, emulator, ADB, physical-device, deployed Worker or LAN/Bluetooth runtime test.
- **Still not playable local multiplayer:** `MultiplayerSetupScene` does not install `LocalRoomAuthorityCommandPort` or invoke `prepareHostSeed()`. LAN/Bluetooth remain transport probes; missing work includes secure invite distribution, challenge/HMAC per socket, authenticated connection-to-Session mapping, authorized direct/broadcast delivery, genuine RemoteHero materialization, local gameplay/event sequence routing and native leave/publisher recovery. Batch 4 and Phases 15/20 remain OPEN; Phase 22/23 device acceptance remains deferred.
- Protected untracked paths remain untouched: `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` and `server/.wrangler/`. Protected source files `Hero.java`, `Mob.java`, `WorldSnapshot.java` were not modified. No emulator/ADB/physical device was used.
- WebGPT task `214b5ac4-d6a7-46b4-b46c-40bdc45328fe` remains **RUNNING/open**. Never call `submit_result` or close it unless the user explicitly requests that.
## Latest checkpoint - 2026-12-01 - Batch 4 local peer-authentication wire codec (local only)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar
- Branch: multiplayer-framework-core-14118577486727081892
- Latest code/docs commit: 96a8e354c669439d5b041dba957f523ffccf67f7 (Add local room peer authentication wire codec). Parent: 7854d4a69 (Record Native room authority checkpoint). Branch was ahead 38 immediately after the code/docs commit. No push, PR, merge, deploy, fetch/reset/rebase, main-branch work or hosted CI was performed.
- Added LocalRoomPeerAuthenticationProtocol.java: exact bounded challenge/proof/acceptance messages, invitation ticket never placed on the wire, challenge bound to the accepting host's generated socket ID, one-use proof consumed by LocalRoomAuthority, host acceptance HMAC verified with the invitation-derived key, and guest-to-host authority command envelope verified against the actual socket, active Session and frame HMAC. The legacy transport HELLO label is kept separate from authority player identity.
- MessageType now has ROOM_AUTH_CHALLENGE, ROOM_AUTH_RESPONSE, ROOM_AUTH_ACCEPTED and ROOM_AUTHENTICATED_FRAME. LANTransport passes guest proof and signed-command envelopes to the existing PeerListener, and accepts host challenge and signed acceptance. LANTransportTest uses actual localhost TCP sockets to exercise all four message types.
- Security scope is intentionally incomplete: this is a codec/transport seam, not a production adapter. No production PeerListener-to-Session map exists; SetupScene host/guest bootstrap, invitation UI/distribution and guest player-ID rebinding are not connected; worker-thread callbacks are not marshalled onto the SPD render thread; LANTransport legacy raw gameplay message allowlist is unchanged and must be rejected by the eventual adapter before authority use; host-to-guest authenticated Delivery/event framing is missing and ROOM_AUTHENTICATED_FRAME is not admitted on the guest-side server message allowlist. HMAC integrity does not encrypt traffic. Do not describe LAN/Bluetooth as playable.
- Forced complete Core rerun: gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1 - BUILD SUCCESSFUL; 37 JUnit XML reports, 346 tests, 0 failures, 0 errors, 0 skipped. LocalRoomPeerAuthenticationProtocolTest 3/3; LANTransportTest 13/13; NetworkProtocolParityTest 20/20; RoomAuthorityContractParityTest 3/3.
- Android Debug: :android:assembleDebug --no-daemon --console=plain --max-workers=1 - BUILD SUCCESSFUL; 46 actionable tasks (5 executed, 41 up-to-date). APK android/build/outputs/apk/debug/android-debug.apk, 37,145,027 bytes, SHA-256 193FCFDDC5711ECEFEE1B0A183234DBA637041E876CD5B1D2FE57309D4470ACE. Build only; no install, emulator, ADB, physical device or real LAN/Bluetooth match.
- Keep Batch 4 and Phases 15/20 OPEN. Next bounded work: inspect LANTransport.PeerListener, socket lifecycle and callback thread contracts; design a connectionId -> authenticated LocalRoomAuthority.Session owner and game-thread dispatcher; ensure all legacy raw gameplay commands are rejected until a socket-bound Session is authenticated; then implement host/guest bootstrap and an authenticated outbound Delivery path with tests. Do not wire the setup UI before those trust boundaries are proven.
- Protected untracked paths remain untouched and unstaged: docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/. Protected source files Hero.java, Mob.java and WorldSnapshot.java remain untouched.
- Do not run emulator/ADB/physical-device tests before Phase 22; Phase 23 remains user-led.
- WebGPT task 214b5ac4-d6a7-46b4-b46c-40bdc45328fe remains RUNNING/open. Never call submit_result or close it unless the user explicitly requests that.
## Latest checkpoint - 2026-12-01 - host-side LAN PeerListener adapter (STAGED, NOT COMMITTED)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar
- Branch: multiplayer-framework-core-14118577486727081892
- HEAD remains 6dc3125a2 (Record peer authentication codec checkpoint). Branch remains ahead 39. The latest adapter slice is staged across 9 files and awaits a local commit. A git commit command was attempted once and blocked by the tool's security screening; do not bypass that block. No push, PR, merge, deploy, fetch/reset/rebase, main-branch work or hosted CI was performed.
- New production file: core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LANLocalRoomAuthorityPeerListener.java. It implements LANTransport.PeerListener, binds host-generated socket connection IDs to Pending challenge / authenticated LocalRoomAuthority.Session, uses Game.runOnRenderThread for worker callbacks, verifies each task is on the render thread before applying it, admits only ROOM_AUTH_RESPONSE before auth and ROOM_AUTHENTICATED_FRAME after auth, rejects raw gameplay commands before LocalRoomAuthority.handle, and revokes/cancels state while closing only the affected socket.
- LANTransport now exposes disconnectPeerConnectionId(connectionId), which removes the selected peer from the routable map before closing the socket. LocalRoomAuthority prevents duplicate pending challenges per socket and exposes package-private cancellation for the exact still-pending challenge. Disconnect identity mismatch now revokes its Session instead of leaking it.
- New LANLocalRoomAuthorityPeerListenerTest.java has 6 tests: full challenge/proof/accept handshake, game-thread dispatch, signed JOIN_ROOM handling, raw READY rejection and selected socket close, invalid proof cleanup/retry while another peer stays open, disconnect identity mismatch cleanup, dispatcher-post failure, adapter close revoking all sessions. LANTransportTest now verifies exact peer socket close without dropping another peer.
- Forced full Core rerun after the final Java source: gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1 - BUILD SUCCESSFUL; 38 JUnit XML reports, 352 tests, 0 failures, 0 errors, 0 skipped. New adapter suite 6/6; LANTransportTest 13/13; LocalRoomAuthorityTest 15/15; LocalRoomPeerAuthenticationProtocolTest 3/3.
- Android Debug after the final Java source: :android:assembleDebug --no-daemon --console=plain --max-workers=1 - BUILD SUCCESSFUL; 46 actionable tasks (5 executed, 41 up-to-date). APK android/build/outputs/apk/debug/android-debug.apk, 37,148,535 bytes, SHA-256 CAF923B6CDEB3BE3F16F14A31882AD040826F1DE6FB8241EC57C9B24F1C14F86. Build only; no install, emulator, ADB, physical-device or real LAN match.
- Current staged files (9 total): ROADMAP.md; LANLocalRoomAuthorityPeerListener.java; LANTransport.java; LocalRoomAuthority.java; LANLocalRoomAuthorityPeerListenerTest.java; LANTransportTest.java; docs/multiplayer/LAN_TRANSPORT_PEER_BOUNDARY.md; docs/multiplayer/LOCAL_ROOM_AUTHORITY_FOUNDATION.md; docs/multiplayer/README.md. Run git diff --cached --check before any future commit.
- The protected untracked paths remain untouched and unstaged: docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/. Protected source files Hero.java, Mob.java and WorldSnapshot.java remain untouched.
- Not wired into MultiplayerSetupScene or MultiplayerManager yet. Guest auth state/handshake, invite distribution, host-to-guest authenticated Delivery/event envelope, delivery routing, guest ID rebinding, RemoteHero materialization, native transactional leave/publisher handoff and playable LAN match remain open. Batch 4 and Phases 15/20 remain OPEN.
- No Emulator/ADB/physical-device tests before Phase 22; Phase 23 remains user-led.
- WebGPT task 214b5ac4-d6a7-46b4-b46c-40bdc45328fe is still RUNNING/open. Never call submit_result or close it unless the user explicitly requests that.

### 2026-12-01 — Recipient-bound LAN authority delivery checkpoint

- Added host-side dispatch of `LocalRoomAuthority.Delivery` only to the authenticated Session whose authority-assigned player ID matches the recipient.
- Guest deliveries are wrapped with `ROOM_AUTHENTICATED_DELIVERY`, HMAC-protected using the exact recipient Session key, and sent by the host-generated socket connection ID. Local-host deliveries use a dedicated EventHandler callback.
- Added a two-guest regression test proving an authenticated non-member receives no room-state delivery and cannot unwrap the other guest's signed frame.
- Verification is recorded separately after the focused and full Core test runs. This is not yet end-to-end LAN gameplay integration; `MultiplayerManager` and `MultiplayerSetupScene` still need wiring.

## ACTIVE PROJECT CHECKPOINT - 2026-12-01 (HOST COMMAND DELIVERY PORT)

- Parent: 66e8b6d42ceef34d6c930741d6a78b94b31e05e3.
- Exposed routeAuthorityDelivery(Delivery) as the explicit game-thread bridge for host-local LocalRoomAuthorityCommandPort.DeliveryHandler callbacks. Host and guest recipients now share the same recipient lookup, HMAC wrapping and exact socket send path.
- EventHandler.onHostAuthorityDelivery is now mandatory rather than an optional no-op.
- Strengthened LAN routing regression test so both guests become room members; guest B's correlated JOIN ACK must reach B and must not appear on A's socket. Shared room updates remain deliverable to A.
- Tests and Android Debug build still must be rerun on the resulting commit. SetupScene invite distribution and MultiplayerManager send/receive interception remain pending.

## ACTIVE PROJECT CHECKPOINT - 2026-12-01 (MULTIPLAYER MANAGER LAN GUEST AUTHENTICATION)

- Parent checkpoint: d12720b67586b4be65639c300dc604ba166e0d8a.
- Added AuthenticatedTransportRoomAuthorityCommandPort. It wraps only the allowlisted lifecycle commands with the guest session key and retains the original transport HELLO identity in the outer envelope.
- MultiplayerManager now accepts a one-use invitation ticket before LAN guest start, pins the expected host to LANTransport.getRemoteHostId(), sends proof on challenge, verifies acceptance, adopts only the authority-assigned room player ID, and automatically sends JOIN_ROOM through the authenticated command port.
- ROOM_AUTHENTICATED_DELIVERY is verified before recursive dispatch to the existing message path. Raw room/game messages from the LAN host fail closed. The transport identity remains separate for LAN socket compatibility.
- Added manager integration tests for valid handshake/JOIN, recipient-bound verified delivery, unexpected host rejection, missing invitation and unauthenticated raw message rejection.
- Host SetupScene bootstrap, ticket copy/paste UI, and authenticated gameplay command/event support remain pending. Do not claim playable LAN.
- 354 prior Core tests and Android Debug build passed on d12720b; this new slice must be verified on its own commit.
- Keep task RUNNING/open; protected sources and user-preserved untracked paths remain untouched.

## ACTIVE PROJECT CHECKPOINT - 2026-12-01 (VERIFIED DELIVERY DISPATCH CORRECTION)

- Parent: ef9dc1c9be9c8b5b1639b9cca3537d253dd99994.
- The first Manager integration test run exposed that the verified inner message re-entered the raw LAN ingress filter. Added a narrowly scoped, synchronized dispatch guard that is set only around dispatch of an already-unwrapped HMAC-verified delivery and reset in finally.
- The manager integration test now exercises a real LocalRoomAuthority-generated JOIN ACK. Test authority world fixtures now use the same publisher claim semantics as the protocol suite and include CREATE_ROOM request IDs.
- Focused tests must be rerun before considering this correction verified.

## ACTIVE PROJECT CHECKPOINT - 2026-12-01 (HEADLESS VERIFIED DELIVERY TEST)

- Parent: a91a7203afb7677588bcfcfeefc0954c42e4016e.
- The Manager ingress regression now uses a signed SESSION_REPLACED response to verify delivery dispatch and orderly teardown without relying on a Gdx.app instance in headless JUnit. Normal room notification routing remains on the render-thread MessageRouter path.

## ACTIVE PROJECT CHECKPOINT - 2026-12-01 (LOCAL LAN HOST BOOTSTRAP SEAM)

- Current task token remains 214b5ac4-d6a7-46b4-b46c-40bdc45328fe and must stay RUNNING/open.
- Parent repository checkpoint: c3b0215841b9995baac9bc98a0e1da7dd1f0816b on multiplayer-framework-core-14118577486727081892.
- MultiplayerManager.configureLocalLanHost creates the LocalRoomAuthority and installs LANLocalRoomAuthorityPeerListener before the TCP server can start. This avoids a race where an accepted socket could bypass authentication.
- activateLocalLanHost is a separate render-thread step after the local LAN_HOST callback: prepare/pin the Native seed, install the LocalRoomAuthorityCommandPort, then request CREATE_ROOM. The host-local authority connection uses a synthetic ID, not a peer socket ID.
- Added Manager APIs for active-host identification and generating a fresh one-use invitation ticket for the future lobby copy action. Prepared bootstrap state is cleared on session teardown, failed initial session, or explicit pre-start abort.
- Added MultiplayerManagerLocalLanHostBootstrapTest for listener-before-server ordering, duplicate preparation rejection, and fail-closed startup when a LAN host has no prepared adapter.
- IMPORTANT: SetupScene has not invoked this bootstrap yet. Its LAN start action still starts the transport probe, MultiplayerConnectionFlow.supportsAuthoritativeRoom remains Internet-only, and there is no user-facing LAN invitation copy/paste UI or authenticated in-match gameplay handling. Do not claim playable LAN.
- No emulator/ADB/physical-device tests; no Worker deployment. Protected files and user-preserved untracked paths remain untouched.

## ACTIVE PROJECT CHECKPOINT - 2026-12-01 (LOCAL LAN HOST BOOTSTRAP VERIFICATION)

- Parent commit: c3b0215841b9995baac9bc98a0e1da7dd1f0816b on multiplayer-framework-core-14118577486727081892.
- Current local work adds MultiplayerManager host bootstrap APIs and the focused MultiplayerManagerLocalLanHostBootstrapTest. The full verification results are recorded in LOCAL_ROOM_AUTHORITY_FOUNDATION.md.
- Full forced Core suite: 362 tests / 41 JUnit reports / 0 failures / 0 errors / 0 skipped. New host bootstrap test: 3/3.
- Android assembleDebug passed (46 actionable tasks, 7 executed). APK: 37,153,880 bytes; SHA-256 7F323EF7A25F4880109D44CC0B1880652D84C4A78EE170262F20E6E9E349555D.
- SetupScene has not invoked the bootstrap; LAN remains transport-test-only in the UI. Invitation copy/paste controls and authenticated in-match gameplay processing are still pending. Do not claim playable LAN.
- WebGPT token 214b5ac4-d6a7-46b4-b46c-40bdc45328fe remains RUNNING/open. No emulator/ADB/device testing or Worker deployment. Protected sources and user-preserved untracked paths remain untouched.


## ACTIVE PROJECT CHECKPOINT - 2026-12-02 (LAN HOST/JOIN AND INVITATION UI PARTIAL)

- Branch: multiplayer-framework-core-14118577486727081892. Parent remote/local HEAD before this work: da36463d0287a345d9113de9cc8ce2817c59effe.
- Connected the existing host Manager bootstrap to MultiplayerSetupScene: install LANLocalRoomAuthorityPeerListener before startServer; start LAN_HOST only after the listener/server are ready; activate the host Native seed, local authority command port and CREATE_ROOM on the local connected callback.
- Connected guest setup to the one-use invitation ticket and the already implemented challenge/proof/acceptance/session-HMAC pipeline. LAN is admitted by MultiplayerConnectionFlow only after this authentication path and lifecycle-v1 room membership; a TCP SESSION alone remains insufficient.
- Added LanRoomInvitation paste format: SPD-LAN-INVITE-1|IPv4:port[,IPv4:port...]|one-use-ticket. It validates address/port/ticket bounds, caps the list at eight addresses, and lets the guest choose which host interface belongs to the same Wi-Fi/hotspot.
- The host lobby can copy a fresh invitation. LAN host/guest lobby controls are deliberately limited to copy/leave; Start match is shown disabled. Both host and guest are forced to COOP_DUNGEON because SPDNativeRoomAuthorityPort admits Co-op only, avoiding stale PvP/Deathmatch mode inheritance from an earlier Internet session.
- MultiplayerManager.requestRoomMatchStart also rejects Local LAN, so UI state cannot bypass the gate. The reason is deliberate: ordinary ACTION and LEVEL_DATA publishing still uses raw activeTransport.send; LANLocalRoomAuthorityPeerListener admits only authenticated command frames and the authority currently owns membership/lifecycle, not native gameplay transactions.
- Previous C.1-E full forced Core verification: `:core:test --rerun-tasks` passed with 513 tests, 0 failures, 0 errors and 0 skipped.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (9 executed, 37 up-to-date). APK: android/build/outputs/apk/debug/android-debug.apk; 37,157,576 bytes; SHA-256 03F99E6B232D6DCF3ABAA4C4B819EEF4EBACC9E0D58CCECB4F3079622A22EFD4.
- Evidence is automated Core/build only. No emulator, ADB, physical device, real two-client LAN session, Worker deployment or hosted smoke test was performed. Do not claim playable LAN.
- Still open: authenticated gameplay ACTION/EVENT_BATCH/LEVEL_DATA processing, Native remote-Hero materialization, snapshot/publisher sequencing, native leave/publisher handoff and full two-client LAN acceptance. Phase 15, Phase 20, Phase 21 and Batch 4 remain OPEN.
- Protected/untracked paths docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ remain untouched. Hero.java, Mob.java and WorldSnapshot.java remain unchanged.
- WebGPT task 214b5ac4-d6a7-46b4-b46c-40bdc45328fe remains RUNNING/open. Do not submit/close the task unless explicitly requested.


## ACTIVE CONTINUATION CHECKPOINT - 2026-12-02 (LEGACY GAMEPLAY SEND GATE; LOCAL VALIDATION PENDING)

- Current branch: multiplayer-framework-core-14118577486727081892. Latest GitHub commit: 34ad35e4dc60fb2c931fb4da2b48bb3fd4eaabad. The preceding LAN invitation/UI commit is 6ecfe03341b176b4ddbcff6ed644c798c1429bc5.
- Added a shared MultiplayerManager gate which permits the legacy Native gameplay message stream only on an active INTERNET transport. LAN and Bluetooth are blocked before and after room authentication; the ROOM_AUTH_RESPONSE proof exchange and RoomAuthorityCommandPort lifecycle operations remain separate.
- Gated raw ACTION, LEVEL_READY, RESYNC, LEVEL_DATA mutations/snapshots, publisher rebase, native actor publication, Deathmatch legacy retry and RECONNECT paths. Added regression assertions before guest authentication and after signed acceptance/JOIN to verify that these raw frames do not leave the LAN transport.
- Updated docs/multiplayer/LAN_TRANSPORT_PEER_BOUNDARY.md and LOCAL_ROOM_AUTHORITY_FOUNDATION.md in the same source follow-up commit; this checkpoint records the continuation.
- **Verification for commits 6e60b4a and 34ad35e: NOT RUN locally.** WebGPT exec_command/get_task calls currently return an internal tool error. No claim of Gradle Core tests or Android assembleDebug for these commits. The existing 370/370 Core and APK evidence belongs to parent commit 6ecfe033 only.
- The local device worktree may still be at 6ecfe033. Pull origin/multiplayer-framework-core-14118577486727081892 before running validation. Run the focused LAN/authentication suites, the full forced Core suite and Android :android:assembleDebug; fix failures and append the exact evidence.
- No emulator, ADB, physical-device, live two-client LAN, Worker deploy, or hosted smoke test was run.
- Phase 15, Phase 20, Phase 21 and Batch 4 remain OPEN. LAN is still not a playable match; authenticated Native ACTION/event/snapshot sequencing, RemoteHero materialization, publisher continuity and transactional leave/handoff remain unfinished.
- WebGPT task 214b5ac4-d6a7-46b4-b46c-40bdc45328fe must remain RUNNING/open. Do not submit or close it.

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

## ACTIVE CONTINUATION CHECKPOINT - 2026-12-02 (BATCH 4 AUTHENTICATED LAN LOBBY + GAMEPLAY BOUNDARY)

- Repository: `D:\MyApps\shattered-pixel-dungeon-ar`; branch: `multiplayer-framework-core-14118577486727081892`.
- Base for this continuation: `ede8a4b7d3c5a4e8d58a1df7aee90a6f8c3c4997`.
- First local commit: `6c8a34f334d6427e310e03fdec97a587600eeba4` — `Synchronize authenticated LAN hero selection`.
- Added local-LAN-only authenticated HERO_SELECT. The authority binds class selection to the authenticated principal/current membership, invalidates only the member's prior READY proof, and does not fabricate actor, position, event or sequence. Manager waits for signed ROOM_STATE and serializes pending selections. HeroSelectScene rejects unsupported classes before local mutation and preserves the previous class when a competing request is rejected.
- The game knows six HeroClass values. LAN HERO_SELECT/Native READY allowlist supports WARRIOR, MAGE, ROGUE, HUNTRESS and DUELIST. CLERIC is known for roster parsing but unsupported by LAN proof until wired.
- Second local slice: protocol comments explicitly document the client-command boundary; tests prove a signed guest cannot submit legacy ACTION/LEVEL_DATA/LEVEL_READY/RESYNC/RECONNECT/COMBAT_REQUEST or forge authority-output EVENT_BATCH/SNAPSHOT/ACTION_ACCEPTED/LEVEL_PUBLISHER_CHANGED. Every such attempt gets a direct UNSUPPORTED_ROOM_OPERATION rejection; Native sequence stays unchanged. EVENT_BATCH/SNAPSHOT remain authority delivery only, never client commands.
- Full forced Core suite: BUILD SUCCESSFUL; 42 JUnit XML reports, 375 tests, 0 failures, 0 errors, 0 skipped. Current focused suite counts: LocalRoomAuthorityTest 17/17, MultiplayerManagerLocalLanAuthenticationTest 5/5, RoomAuthorityContractParityTest 5/5.
- Android `:android:assembleDebug`: BUILD SUCCESSFUL; 46 actionable tasks (5 executed, 41 up-to-date). APK `android/build/outputs/apk/debug/android-debug.apk`, 37,161,978 bytes; SHA-256 `66F1185F0B27D48B6566C48A4805B67E1D865F4A600C263506BDFA50F151B3C4`.
- Build/test evidence only: no emulator/ADB install, physical-device, two-client LAN, Worker deployment or hosted smoke test. Batch 4 and Phases 15/20/21 remain OPEN. LAN gameplay Start must remain blocked.
- Next Native work is a real authenticated Native gameplay transaction/commit path, ordered EVENT_BATCH and snapshot application, guest RemoteHero materialization, publisher continuity, and transactional leave/disconnect. Do not use the obsolete EmbeddedMatchAuthority simulator to enable gameplay.
- `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` and `server/.wrangler/` remain user-protected untracked paths: do not edit or stage them.
- WebGPT token `d32bbabf-cc5f-4ae0-99e7-bfca30f23c13` must remain RUNNING/open. Do not submit or close it unless explicitly instructed.


## ACTIVE CONTINUATION CHECKPOINT - 2026-12-02 (BATCH 4 NATIVE ACTION FENCE + LOBBY REMOTE REPLICA LEAVE CLEANUP)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch: multiplayer-framework-core-14118577486727081892.
- Starting HEAD for this verified local slice: 27ece056f541bebac769796dca4df75b4ee0b35c (branch was two local commits ahead of origin before this slice).
- The Local LAN authenticated lobby, invitation flow, HERO_SELECT and client-command boundary are present, but Batch 4 is not complete. The user-preserved temporary batch plan was inspected and not changed. Batch 5 (Bluetooth) remains gated on Batch 4 acceptance.
- Added a fail-closed check at the Hero.act() Native action-dispatch boundary. A live Local LAN session cannot enter the legacy SPD Native move/attack/interact handlers while authenticated Native action commits are absent. Unmapped and explicitly rejected multiplayer actions now abort the current Hero.act() dispatch. This prevents host-only world mutation through a stale/bypassed LAN scene; it does not implement guest action execution.
- Added an idempotent MessageRouter.removeRemotePlayerReplica path shared by PLAYER_LEFT notification and lobby LEAVE. It cleans the RemoteHero Actor, Buff actors, mob targets, sprite/render references, RemotePlayer.heroInstance and Manager player/hero mappings.
- SPDNativeRoomAuthorityPort allows this teardown only for a non-publisher lobby member, with unchanged Native world sequence and no fabricated event. Publisher leave/handoff and in-match leave remain fail-closed until ordered Native publisher/leave commits exist.
- Added regression coverage: Local LAN Native action policy rejection and full remote Hero/Buff/target/sprite/Manager teardown with idempotent repeated cleanup.
- Focused report results: NativeItemNpcInteractionPolicyTest 6/6; NativeCombatRuntimeIntegrationTest 92/92; LocalRoomAuthorityTest 17/17; MultiplayerManagerLocalLanAuthenticationTest 5/5; RoomAuthorityContractParityTest 5/5.
- Full forced Core suite: BUILD SUCCESSFUL; 42 JUnit XML reports, 377 tests, 0 failures, 0 errors, 0 skipped.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (8 executed, 38 up-to-date). APK android/build/outputs/apk/debug/android-debug.apk, 37,162,255 bytes; SHA-256 88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02.
- git diff --check: PASS. No emulator/ADB install, physical-device, two-client LAN, Worker deploy or hosted smoke test was run.
- Additional confirmed bootstrap blocker: LocalRoomAuthority.joinRoom intentionally emits a roster ROOM_STATE and only an available Native snapshot; it does not fabricate PLAYER_JOINED or a spawn. ROOM_STATE lacks the full guest Native Hero. SPDNativeRoomAuthorityPort.validateReadyProof, canStartMatch and buildCurrentSnapshotMessage require resolveHero(playerId) to return a valid materialized RemoteHero for every member. This creates an initial-world-snapshot / guest-Hero-bootstrap dependency. The next work must design a bounded authenticated guest-state bootstrap and validate inventory/buffs/equipment before creating RemoteHero; do not trust raw client bundles or guess a spawn.
- Still open for Batch 4: authenticated guest Native action transaction and actual SPD host-side commit, authoritative EVENT_BATCH creation and recipient-bound contiguous delivery, guest snapshot restore and RemoteHero convergence, publisher rebase/handoff, in-match leave/disconnect, and real two-client convergence/acceptance. LAN match Start must remain disabled. Do not use EmbeddedMatchAuthority to simulate production gameplay.
- The seven source/test files and four permanent docs (GPT.md, ROADMAP.md, LOCAL_ROOM_AUTHORITY_FOUNDATION.md, LAN_TRANSPORT_PEER_BOUNDARY.md) are committed locally in this checkpoint; branch is three commits ahead of origin. No push, PR, merge, deploy or branch change was performed. Never stage or edit docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md or server/.wrangler/.
- WebGPT token d32bbabf-cc5f-4ae0-99e7-bfca30f23c13 must remain RUNNING/open. Do not submit or close it unless explicitly instructed.


## FOLLOW-UP VERIFICATION - 2026-12-02 (lobby LEAVE contract test)

- Added LocalRoomAuthorityTest.lobbyGuestLeaveUsesNativeCleanupWithoutWorldTickOrEvent, covering one native cleanup call, unchanged world sequence, no fabricated EVENT_BATCH, authenticated ACK/ROOM_STATE/PLAYER_LEFT delivery, and cached idempotent leave retry.
- Normal full Core command :core:test --no-daemon --console=plain --max-workers=1: BUILD SUCCESSFUL; 42 JUnit reports, 378 tests, 0 failures, 0 errors, 0 skipped. LocalRoomAuthorityTest is 18/18.
- One additional explicit --rerun-tasks attempt failed in :core:compileTestJava before test execution with widespread missing-symbol errors for project main classes. The subsequent normal full Core invocation passed using available class outputs. Preserve this as a Gradle forced-recompile/classpath issue to investigate; do not report it as a test failure or as a passing forced rebuild.
- This follow-up adds a test only; no production source changed after the Android Debug APK build recorded above.
- The previously noted Batch 4 RemoteHero bootstrap dependency and missing authenticated Native action/event bridge remain unresolved. Batch 4 stays OPEN; Batch 5 is not started.

## ACTIVE CONTINUATION CHECKPOINT - 2026-12-02 (BATCH 4 LOBBY LEAVE CONTRACT REGRESSION)

- Repository: `D:\MyApps\shattered-pixel-dungeon-ar`; branch `multiplayer-framework-core-14118577486727081892`; base implementation commit `fd3dce123815951731e4309a5d2198a8c68cc55e` (`Fence LAN Native actions and clean lobby replicas`). Branch was three local commits ahead of origin; no push or other remote operation was performed.
- Added `LocalRoomAuthorityTest.lobbyGuestLeaveUsesNativeCleanupWithoutWorldTickOrEvent`. It verifies a non-publisher lobby guest's explicit LEAVE calls the native cleanup port once, emits no world event and advances no Native sequence, notifies only remaining peers, and allows same-request idempotent replay while preserving the authenticated TCP connection.
- Focused LocalRoomAuthorityTest passed 18/18. Full JUnit XML output: 42 reports / 378 cases / 0 failures / 0 errors / 0 skipped. The Gradle task then hit a `NoSuchFileException` collecting its transient `in-progress-results` binary; the follow-up invocation could not start due a local `BindException` in FileLockContentionHandler. Do not misstate the full Gradle task as successful; all produced JUnit XML reports show zero failed cases.
- Android `:android:assembleDebug` passed before this test-only follow-up; 46 actionable tasks (1 executed, 45 up-to-date). APK 37,162,255 bytes; SHA-256 `88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02`.
- Batch 4 remains OPEN. No authenticated guest Native action transaction, authoritative ordered EVENT_BATCH generation/delivery, snapshot restoration/RemoteHero convergence, publisher handoff or in-match leave/disconnect. LAN Start stays blocked. Batch 5 is not started.
- Do not edit or stage `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` or `server/.wrangler/`; preserve the former user-protected batch plan. No push, PR, merge, deploy, or branch switch.
- WebGPT token `d32bbabf-cc5f-4ae0-99e7-bfca30f23c13` must remain RUNNING/open. Do not submit or close it.

## ACTIVE CONTINUATION CHECKPOINT - 2026-12-03 (BATCH 4 LIVE LAN SOCKET INTEGRATION)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; HEAD 3fd2054c5d52e6370d9ea1da8f47134e680c7601 (Fence LAN Native actions and clean lobby replicas). Branch remains three local commits ahead of origin; no remote operation was performed.
- Added LANLocalRoomAuthoritySocketIntegrationTest with two live loopback integrations: (1) real TCP host plus two guests complete SESSION and invitation challenge/proof/acceptance, JOIN_ROOM, correlated ACK and recipient-bound signed ROOM_STATE, enforce that a non-member receives no roster, and reject an unsigned READY frame while isolating only that peer and preserving the host/other guest; (2) a real UDP datagram from the host-announcer seam is decoded by the live bounded discovery receiver.
- Full normal :core:test --no-daemon --console=plain --max-workers=1: BUILD SUCCESSFUL. 43 JUnit XML reports, 380 tests, 0 failures, 0 errors, 0 skipped. The new socket integration class passed 2/2.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (1 executed, 45 up-to-date). The output APK is 37,162,255 bytes; SHA-256 88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02. No production sources changed after the APK's production-code build; this continuation adds test and documentation only.
- The loopback test proves socket integration, not discovery across physical Wi-Fi interfaces. No emulator/ADB, physical-device, two-device LAN, or deployment validation was run. Existing authority tests cover lifecycle rules; the new socket test does not claim Native gameplay is ready.
- Batch 4 remains OPEN and LAN Start stays disabled. Authenticated Native guest-action commit, committed ordered EVENT_BATCH generation/delivery, snapshot restore and RemoteHero convergence, publisher handoff/continuity, and in-match leave/disconnect remain unresolved. Batch 5 (Bluetooth) has not started.
- Do not edit or stage docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md or server/.wrangler/. No push, PR, merge, deploy, or branch switch.
- WebGPT token d32bbabf-cc5f-4ae0-99e7-bfca30f23c13 must remain RUNNING/open. Do not submit or close it.

### Batch 10 scheduler-concurrency audit (2026-12-05; source audit, no code change)

- GameScene.update runs the Render Thread and creates/notifies a separate "SHPD Actor Thread" that calls Actor.process().
- Actor.process chooses current under synchronized(Actor.class), then invokes acting.act() outside that monitor. Actor.now is a shared static clock and the actor's private time/cooldowns are read/written by the scheduler.
- LocalRoomAuthority.handle requires NativeRoomAuthorityPort.isOnGameThread(), which is the render thread. A future synchronous commitMove implementation would therefore mutate RemoteHero on the render thread while Actor.process may be active on the actor thread.
- Actor.processing() only reports current != null. GameScene.waitForActorThread() is a bounded wait followed by the same observation; it does not retain a scheduler reservation, and GameScene.update can notify the actor thread again. Neither API is a lease that prevents the next turn.
- Hero.getCloser's speed path is not a pure calculation: Hero.speed() calls HeroSprite.sprint(), and Hero.spend() applies Slow/Chill/Speed time scaling. The action also interacts with actor-relative cooldown and global Actor.now.
- Do not mutate RemoteHero position, Sprite, Buff membership or scheduler time from the render thread until an explicit actor-thread mailbox/lease (or equivalent scheduler boundary) is implemented and tested. A proper future flow must hand the completed Native result back to the render thread for room state/event commit and delivery.

## CURRENT CONTINUATION CHECKPOINT - 2026-12-05 (Batch 11-D: Native MOVE preflight FOV isolation)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch: multiplayer-framework-core-14118577486727081892.
- Previous exact GitHub head: 7243facd00ed4a910e39b96de645cb028d90ec54. Local branch was fast-forwarded from fe8e3a5b to this exact remote SHA before work; no force update, main operation, PR, merge or deploy occurred.
- Batch 11-C exact-head CI run 47541104933 passed all three jobs. The Android workflow ran :core:test, :core:headlessTest and :android:assembleDebug; Gradle reported BUILD SUCCESSFUL, 61 actionable tasks.
- Batch 11-D source correction: NativeMoveStepPreflight no longer calls RemoteHero.refreshNativeFieldOfView(). It computes target visibility into a request-local boolean array, so preflight does not mutate the actor's existing FOV buffer.
- Added nativeMovePreflightDoesNotMutateActorOwnedFieldOfView. Focused NativeCombatRuntimeIntegrationTest: 107 tests / 0 failures / 0 errors / 0 skipped, BUILD SUCCESSFUL; the new case is present and passed in JUnit XML.
- The new work consists of NativeMoveStepPreflight.java, NativeCombatRuntimeIntegrationTest.java and corresponding permanent documentation. Full local verification passed: Core 455 tests, Headless 2 tests, Android debug APK build; 51 actionable tasks (11 executed, 40 up-to-date). APK: 37,189,771 bytes; SHA-256 5541993126D35BC6F5C5E61C58A86ED1D8252240CE79A73B858DE969F3D737FA. Implementation commit b02492850284acb825f16df1fbae88439f38de7e passed exact-head GitHub Actions run 47548189627 (3/3 jobs).
- Movement remains deliberately unavailable. No production MOVE caller, full actor/level/sprite before-image, transaction rollback of native occupancy/search/sprite effects, authoritative commitMove, event/sequence production or recipient-bound delivery was added. ACTION/MOVE and LAN Start remain fail-closed.
- Important next design constraints: Actor.process() runs the mailbox operation after RemoteHero.act() has already spent TICK, while the original private Hero.getCloser() additionally calls spend(delay / speed()); calling it unchanged from a mailbox command can double-charge the actor. It also invokes Char.move()/Level.occupyCell(), Hero.move() sound/RNG presentation and search(false). Do not bypass these effects with a simplified movement implementation. Audit and journal each effect, then prove the action is charged exactly once.
- Preserve RemoteHero.act() passive tick behavior unless an exact scheduler redesign proves otherwise. Keep ACTION/MOVE disabled until before-image, forced rollback, event/sequence commit and all-recipient delivery pass.
- Protected untracked paths remain untouched and unstaged: docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/. Protected source files Hero.java, Mob.java and WorldSnapshot.java were not modified.
- WebGPT token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 (task 736e12e9-b54c-4b2a-a654-9d28b6d23a50) remains RUNNING/open. Do not close or submit it unless explicitly requested.

## CURRENT CONTINUATION CHECKPOINT - 2026-12-05 (Batch 11-E: Native automatic-search side-effect fence)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; code/documentation base HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829.
- Source audit: Hero.getCloser() calls search(false) after movement. Hero.search(false) can write Level.mapped, reveal secrets, charge a Talisman, interrupt the Hero and consume the shared Random stream.
- Batch 11-E updates NativeMoveStepPreflight: persistent actor FOV must exist and exactly equal a fresh request-local FOV; active Foresight, active TalismanOfForesight.Foresight and any visible secret cell are rejected. This keeps automatic search a no-op in the currently admitted movement slice.
- Extended nativeMovePreflightRejectsAutomaticSearchSideEffectsAndStaleFieldOfView to cover visible secret terrain, stale actor FOV, active Foresight and an attached TalismanOfForesight.Foresight passive buff.
- Focused NativeCombatRuntimeIntegrationTest: 108/108 tests, 0 failures/errors/skips.
- Full local verification passed: Core 456 tests (49 reports), Headless 2 tests (1 report), Android android:assembleDebug; 458 combined tests, zero failures/errors/skips. Gradle BUILD SUCCESSFUL, 51 actionable tasks, 8 executed / 43 up-to-date.
- Debug APK 37,189,972 bytes; SHA-256 FF3C98296D2895387C5A24CEEF2AC295BABCF9CE6E2561778E2CAF8F3F8308CA.
- Previous baseline ccf2f9b exact-head CI run 47548548768 attempt 2 passed 3/3; new Batch 11-E code has not yet been committed/pushed or run through exact-head CI.
- This is still preflight-only: no production MOVE caller, actor/level/sprite before-image, rollback execution, event/sequence commit or all-recipient delivery. ACTION/MOVE and LAN Start remain disabled. No emulator/ADB/physical/two-peer test is claimed.
- Next engineering gate: typed SPD before-image and forced rollback tests for the restricted plain-floor move path. Capture Actor time, Char position, Sprite transform/tween and every accepted occupancy/search effect; do not call Hero.getCloser() unchanged or double-charge RemoteHero.
- Protected untracked paths remain untouched: docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/. Do not stage them. Protected source files Hero.java, Mob.java and WorldSnapshot.java remain unmodified.
- WebGPT token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 / task 736e12e9-b54c-4b2a-a654-9d28b6d23a50 remains RUNNING/open; do not close it unless explicitly requested.

## CURRENT CONTINUATION CHECKPOINT - 2026-12-05 (Batch 11-F: bounded Native MOVE state witness)

- Repository: `D:\MyApps\shattered-pixel-dungeon-ar`; branch `multiplayer-framework-core-14118577486727081892`; baseline HEAD `ccf2f9bde93458a3172ad2ef3e84e1250d012829`.
- Batch 11-E remains active in `NativeMoveStepPreflight`: actor-owned FOV must match a fresh request-local FOV; active Foresight/Talisman Foresight and visible secret cells are rejected so automatic `Hero.search(false)` discovery/RNG side effects are excluded from the currently admitted slice.
- Batch 11-F adds `NativeMoveStepStateWitness`, a thread-confined freshness detector (not a rollback snapshot). It observes the admitted actor's position/gameplay/scheduler/FOV/buffs, selected level arrays/cells, secret and hero FOV contents, source/target occupancy, interaction-container identity and target trap/plant/heap, Blob collection/target volumes, and public sprite linkage/lifecycle/transform/presentation.
- The witness does not restore state, capture arbitrary world state/private animation or `PosTweener` state, provide an actor-thread scheduler lease, or prevent another thread racing the observed objects. Capture and validation must occur on the same serialized owner thread with exclusive mutation access. A mismatch means discard the stale request and re-run admission.
- Added focused regressions for stable capture; actor position/scheduler/FOV drift; secret/terrain/trap drift; plant/heap drift; Blob target-volume and array-reference drift; Sprite transform/visibility/parent drift; and wrong-thread rejection.
- Latest focused `NativeCombatRuntimeIntegrationTest`: 114 tests, 0 failures, 0 errors, 0 skipped (`BUILD SUCCESSFUL`). This includes the two latest plant/heap/blob regression additions.
- Last complete local Core/Headless/Android build before those two latest tests: Core 460 tests across 49 XML reports, Headless 2 tests, `:android:assembleDebug` passed. APK 37,194,635 bytes; SHA-256 `762FF6C47C9865D012DCF545AE6652C959EA357CE227745054687F76909FA3A5`. The subsequent complete-build command was blocked by the tool's security filter; no alternate execution route was used. Do not claim that the aggregate suite or Android package was rerun after the latest two test additions.
- No implementation/docs commit or push has been made for 11-E/11-F; exact-head CI has not run for these batches. Previous baseline exact-head CI run `47548548768` attempt 2 passed 3/3 before 11-E/11-F.
- No production MOVE caller, complete before-image, rollback execution, room sequence/event commit, or all-recipient delivery was added. `ACTION/MOVE` and LAN Start remain fail-closed. No emulator, ADB, device, or two-peer gameplay test is claimed.
- Protected untracked paths remain untouched and unstaged: `docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md` and `server/.wrangler/`. Protected source files `Hero.java`, `Mob.java`, and `WorldSnapshot.java` remain unmodified. WebGPT token `652b77e3-a7f9-4139-9b6f-35d6f4e8a923` / task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` remains RUNNING/open.
- Next gate: obtain a permitted full Core/Headless/Android run on the current source, review the complete diff and EOLs, then make the implementation commit, push only this feature branch, and use exact-head CI before a docs-only SHA pin. Do not close the WebGPT task.

## CURRENT CONTINUATION CHECKPOINT - 2026-12-07 (Phase 21-C.1-D lease-aware Actor/Render foundation)

- Repository: D:\MyApps\shattered-pixel-dungeon-ar; branch multiplayer-framework-core-14118577486727081892; shared HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829.
- Added NativeActorCommandMailbox.RenderFinalizer: Actor continuation completes first, Render finalizer runs second, and only then is the in-flight actor reservation released. Pending invalidation before Actor execution runs a resource-only Render finalizer without invoking gameplay callbacks.
- Added fail-closed NativeRoomAuthorityPort.isBoundToAuthenticatedActor; SPD production port checks exact RemotePlayer.heroInstance, native bootstrap verification and Actor registration. NativeMutationLease exposes full Render-thread binding verification.
- Lease-aware NativeMoveStepMailboxTransaction.submitAuthoritative validates request identity against the lease, validates exact RemoteHero mapping on Render, checks the open token on Actor before prepare, and fully revalidates lease/hero immediately before calling the authority adapter.
- Lease release is handed back to Render only after Actor commit/rollback. A rollback-compensation failure quarantines the room lease permanently (revoked and unreleasable), leaving the room-wide slot occupied to prevent further mutation over an untrusted world.
- Added tests: LocalRoomAuthorityTest 26, NativeActorCommandMailboxTest 28, NativeCombatRuntimeIntegrationTest 130, NativeMoveTransactionTest 18; 202/202 pass, zero failures/errors/skips.
- Full local Core/Headless/Android Debug: Core 500/500, Headless 2/2, Android assembleDebug BUILD SUCCESSFUL; 51 tasks (10 executed, 41 up-to-date).
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,217,906 bytes, SHA-256 BC87ECD9AB986CF101C507560EEBC190F7D7FF12186CCF93142CD748652B39CC.
- G3 git diff --check PASS; G4 branch/protected-path/index check PASS. No changes in protected Hero.java, Mob.java, levels/WorldSnapshot.java or protected temporary repair batch; no staging/commit/push/deploy.
- Important remaining boundary: no production call from MessageRouter or LANLocalRoomAuthorityPeerListener invokes the new overload; SPDNativeRoomAuthorityPort.commitMove() remains inherited default-null. No production request ingress, correlated Receipt, sequenced PLAYER_MOVED EventBatch, post-action Snapshot, exactly-once all-peer delivery or accepted Sprite tween is implemented. This first bridge is RemoteHero-only; host-local Dungeon.hero requires a separate identity/authority contract.
- ACTION/MOVE and LAN Start remain disabled. No emulator/ADB, physical-device or two-device gameplay result is claimed. No exact-head CI was run.
- WebGPT token 652b77e3-a7f9-4139-9b6f-35d6f4e8a923 / task 736e12e9-b54c-4b2a-a654-9d28b6d23a50 remains RUNNING/open; do not close it.
- Next: implement the authenticated production ingress that parses an accepted move, resolves exact Session and actor, acquires this room lease, and calls the lease-aware bridge; then implement the real Native commit result and event/snapshot/fan-out. Do not enable gameplay until each G5 proof and a two-device convergence test passes.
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
- WebGPT task `736e12e9-b54c-4b2a-a654-9d28b6d23a50` on token `652b77e3-a7f9-4139-9b6f-35d6f4e8a923` remains RUNNING/open. Do not close it.## CURRENT CONTINUATION CHECKPOINT - 2026-12-13 (Phase 21-C.3 Host MOVE failure-path verification)

- Continued from the existing WebGPT task/token without creating or stopping a task. Repository remains on branch multiplayer-framework-core-14118577486727081892, HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829 (Pin Native MOVE preflight FOV verification).
- Added three Host-local transaction regressions to NativeCombatRuntimeIntegrationTest:
  - nativeLocalHostMoveTransactionFinalizesOnlyAfterActorCommitAndReleasesLease: successful Actor prepare -> Render authority commit -> Actor COMMIT -> Render finalizer; verifies accepted Host result, recipient-bound deliveries, sequence advance 7->8, final Hero position/cooldown, and lease release.
  - nativeLocalHostMoveAuthorityRejectionRollsBackAndReleasesLease: authority rejection causes Actor rollback, restores source position/cooldown, leaves room sequence unchanged at 7, and releases the lease.
  - nativeLocalHostMoveRollbackFailureQuarantinesTheRoomLease: witness drift makes rollback fail; lease is quarantined and unreleasable, follow-up admission is blocked, and Actor scheduler enters terminal fail-closed state.
- The tests use a deterministic FakeNativePort room fixture and exercise NativeMoveStepMailboxTransaction.submitAuthoritativeLocal; this is transaction/authority JVM coverage, not a live multi-device session. LANLocalRoomAuthorityPeerListenerTest exercises routeAuthorityResult(Result) and verifies exact Host-local and signed Guest recipient fan-out.
- Corrected a test synchronization race in the Render-admission mailbox assertion by waiting boundedly for Actor in-flight reservation; no production scheduler behavior was changed for that timing fix. The existing async authority-timeout test also uses bounded waiting for lease release after Actor continuation.
- Verification: the three new Host tests PASS; focused seven-suite regression PASS (NativeCombatRuntimeIntegrationTest, NativeActorCommandMailboxTest, LocalRoomAuthorityTest, SPDNativeRoomAuthorityPortTest, LANLocalRoomAuthorityPeerListenerTest, MultiplayerManagerLocalLanHostBootstrapTest, NativeMoveTransactionTest).
- Full verification: :core:test PASS, 50 JUnit suites / 534 tests / 0 failures / 0 errors / 0 skipped. :core:headlessTest PASS, 1 suite / 2 tests / 0 failures / 0 errors / 0 skipped.
- Android Debug packaging: the combined full run reached :android:stripDebugDebugSymbols and failed because C:\Users\Magd\AppData\Local\Android\Sdk\ndk\28.2.13676358\toolchains\llvm\prebuilt\windows-x86_64\bin\llvm-strip.exe is absent. Re-ran :android:assembleDebug with only -x :android:stripDebugDebugSymbols; BUILD SUCCESSFUL. Resulting Debug APK contains unstripped native libraries: android/build/outputs/apk/debug/android-debug.apk, 35,379,432 bytes, SHA-256 42B667321CC2D7CC0A0A58FEC5D4487690DCC49926DC62829EC2C752ECDE4DAC. Android SDK path was supplied to the Gradle process only; no persistent environment or local.properties change was made.
- git diff --check PASS (only existing LF-to-CRLF working-copy notices); index remains empty. No commit, push, deployment or CI was run. Protected Hero.java, Mob.java and levels/WorldSnapshot.java remain unchanged; protected untracked docs/multiplayer/TEMPORARY_MULTIPLAYER_REPAIR_BATCHES.md and server/.wrangler/ were preserved.
- Host MOVE is still not accepted as ready for real play. No emulator/ADB, physical device, two-device LAN session, live gameplay or end-to-end convergence run was performed. Keep ACTION/MOVE and LAN Start gated; G5 transactional/authority safety and G6 exact-head/CI plus multi-client convergence remain OPEN. The Integrity Hold operator-plane remediation also remains separate and incomplete.
- Next: add/verify direct Manager/Dispatcher-to-authority integration coverage for Host MOVE and multi-client convergence, then repair/install the missing NDK llvm-strip toolchain (or choose a project-approved NDK) before claiming a normally stripped Android Debug build. Keep this WebGPT task RUNNING/open.
