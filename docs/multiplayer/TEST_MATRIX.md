## 2026-12-09 - Phase 21-C.1 Native MOVE JSON integer precision regression

- Regression proved that expectedLevelSeed=444.00000000000001 was rounded by the old double conversion and accepted as the live floor seed 444.
- NativeMoveRequestParser.integer now requires JsonValue.isLong() and reads asLong() directly before applying the safe-integer bound. Decimal/exponent JSON numeric tokens are rejected for all identity and cell-index fields.
- NativeMoveRequestParserTest.rejectsFractionalNumbersThatDoubleRoundingWouldMatchToCurrentWorld covers fractional floor seed, run seed and source position. Red/green: failed against the old parser, passed after the fix. Parser suite: 8/8.
- Full Core: 519/519 tests in 50 XML suites; 0 failures/errors/skips. Android Debug assemble: PASS, 46 tasks (5 executed, 41 up-to-date). APK 35,456,795 bytes; SHA-256 F71A7F37DBBADBA01A101C4D3D3F3B5291364828F27295993B13C14752370C8E.
- Parser-only validation. No move was executed; generic ACTION/MOVE remains gated, Internet MOVE is not established, and there is no two-device gameplay claim.
## 2026-12-09 - Phase 21-C.1-O.3 global operator credential lifecycle (DESIGN-ONLY)

- Added INTEGRITY_OPERATOR_CREDENTIAL_LIFECYCLE.md: global one-use jti consumption, cross-room/per-subject rate limiting, dedicated key separation, retry behavior, audit-sink acknowledgement and strict JOSE/JWT/JWKS requirements.
- The proposed global operator guard is distinct from room-local nonce replay protection. Neither is implemented.
- Full Worker baseline: 521/521 across 13 files; six schema/protocol/routing/action validators PASS. Current auth tests still do not cover jti consumption, global limits, audit acknowledgement or strict duplicate-field parsing.
- No runtime code/config or new tests changed. Integrity Hold remains unchanged.
## 2026-12-09 - Phase 21-C.1-O.2 target-bound inspect route contract (DESIGN-ONLY)

- Added INTEGRITY_OPERATOR_INSPECT_ROUTE_CONTRACT.md with the proposed authenticated Worker inspect route and private DO route. Both are design names only; neither exists.
- Added the required cross-room binding: exact canonical roomCode in the internal HMAC pathname must be the same value used in MATCH_ROOM.idFromName(roomCode). A per-DO nonce table by itself does not prevent cross-room request redirection.
- Specified one-use nonce consumption in durable per-room SQLite, atomic unique-key insert in transactionSync, bounded body reads, exact route dispatch, fail-closed behavior and separate operator JWT subject/jti replay-rate controls.
- Current baseline tests: auth + inspection helpers 9/9; TypeScript noEmit PASS. No new nonce or Worker/DO integration tests were added; route, concurrency, room isolation and eviction behavior remain unproven.
- No runtime source/schema/config changed. Integrity Hold unchanged; no repair/clear endpoint exists.
## 2026-12-09 - Phase 21-C.1-O.1 private route/replay guard (BLOCKED)

- No runtime source or tests changed in this attempt; WebGPT security checks blocked the code edit. No alternative editing path was used.
- Read-only review confirms Worker routes only /room/{roomCode} to MatchRoom; MatchRoom.fetch currently accepts WebSocket requests only. Operator helpers are not connected.
- Current internal HMAC lacks a nonce and durable replay consumption; do not expose it until an atomic DO-local nonce consumer is implemented and tested.
- No route/DO integration test, nonce store, audit sink, archive restore or hold clear exists. Integrity Hold unchanged. This is NOT a passing route test.
## 2026-12-09 - Phase 21-C.1-N.1 read-only Integrity Hold inspection invariants

- Added server/src/admin/integrity-hold-inspection.test.ts with three helper-level tests.
- Verified a valid persisted hold with missing original receipt/event/archive controls remains NO_GO; a malformed marker is rejected; an absent marker also remains NO_GO.
- The fake SqlStorage throws on every non-SELECT statement, so the tests assert that the inspection helper does not write room state, clear reservations/claims, or alter lifecycle.
- Focused result: 3/3. Full Worker npm test: 521/521 across 13 Vitest files; all six schema/protocol/routing/action validators pass. TypeScript tsc --noEmit passes.
- This does not test a live operator endpoint: Worker/DO route integration remains blocked/unimplemented, no endpoint bindings are configured, and no archive/audit sink or repair transaction exists. No hold was cleared and no room was modified.
## 2026-12-09 - Phase 21-C.1-N operator authentication primitives (PARTIAL)

- Added ES256/P-256 JWT validation against a strict configured JWKS with issuer, audience, scope, bounded token lifetime, not-before/issued-at, subject, key ID, and token ID checks.
- Added HMAC-SHA-256 request signing/verification primitive binding timestamp, method, exact path, and body digest for a future private Worker-to-Durable-Object operator hop.
- Added tests for valid ES256 tokens; expired/wrong issuer/wrong audience/insufficient scope; tampered signatures and duplicate key IDs; valid internal request signatures; and modified body/wrong path/stale timestamp rejection; plus missing configuration fail-closed. Focused result: 6/6.
- Full Worker npm test: 518/518 across 12 Vitest files. All six schema/protocol/routing/action validators PASS. TypeScript npm exec -- tsc --noEmit PASS.
- Important limitation: no Worker operator route or MatchRoom internal command was connected; worker.ts remains unchanged. Helpers are currently unused/unreachable, no live operator plane is proven, and no Durable Object integration test was run. No secret/JWKS or external audit sink configured; no repair is implemented.
- This is not a repair test. The hold marker, reservations, claims and room lifecycle are untouched.

## 2026-12-09 - Phase 21-C.1-M audited Integrity Hold repair design (documentation-only)

- Reviewed the Worker entry, Env contract, Durable Object WebSocket authentication, Integrity Hold gate, handoff mismatch handling, persistent room schema, and C.1-L SQLite regression boundaries.
- Recorded the verified security boundary: there is no administrator role/route/repair command or application repair audit log; the existing Bearer credential is a player reconnect session and must never authorize a repair.
- Added the design-only recovery runbook with exact evidence requirements, NO-GO classification, immutable archive prerequisite, two-person approval, compare-and-swap transaction contract, shared handoff cancellation requirement, and after-state checks.
- No runtime source/schema/test files changed, so no runtime test suite was rerun for this documentation-only phase. git diff --check and documentation reference checks are the applicable checks.
- This is not a repair acceptance test. No marker was cleared, no Durable Object data was written, and no room was made playable. Executable recovery remains blocked on a separately reviewed operator control plane.
- Follow-on exact-head CI: run 44576949868 passed 3/3 jobs on commit 33513defbabf4bd3e64e0ee9ae9e2e90f2f4a48e (Backend TypeScript/Vitest, Durable Object SQLite, Android JVM/debug APK).
# Multiplayer Automated Test Matrix

## 2026-12-07 - Enforce minimum COOP_DUNGEON snapshot roster (validator only)

- NativeMoveTransaction post-action snapshot roster cardinality is now 2-4, matching RoomAuthorityRules.COOP_DUNGEON minPlayers=2 and maxPlayers=4.
- Added rejectsSinglePlayerSnapshotEvenWhenMoverIsPublisher. The sole player is the publisher and also the accepted mover at the target, so the test fails only when the minimum roster count is not enforced.
- Focused forced NativeMoveTransactionTest: 18/18, zero failures/errors/skips.
- Full G2 after this source change: Core 49 XML / 481 tests; Headless 1 XML / 2 tests; 483 total, zero failures/errors/skips. Android Debug packaging passed; 51 tasks (7 executed / 44 up-to-date).
- APK: android/build/outputs/apk/debug/android-debug.apk; 37,205,955 bytes; SHA-256 C4C56EF0C44B7A00072585157447610B66D0EB9D5E6E1E73FBCD57FECBBACAD9.
- This closes a cardinality mismatch only; no MOVE producer, full transaction rollback, authority sequence/receipt/event generation or peer broadcast was added. Keep MOVE disabled.

## 2026-12-07 - Native MOVE commit requires an actual post-action snapshot (contract only)

- NativeMoveTransaction.Commit now includes postActionSnapshot. The old three-argument constructor is retained for source compatibility but is non-committable because no actual SNAPSHOT is present.
- The snapshot must be server-authored, at the exact commit sequence, have a nonempty bounded correlation ID, and fit the 16 MiB bound. Payload run seed/depth/sequence must match the request/world and game mode must be COOP_DUNGEON, matching the only mode currently admitted by SPDNativeRoomAuthorityPort.
- Request now requires the independently pinned expectedLevelSeed in addition to the run seed. Nested Level depth/branch/floor seed must match the request, and the actual Level JSON must pass SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot (complete tile set, interaction/entity arrays, native metadata and Hero state bundle).
- Snapshot players must be 2-4 unique IDs with integer in-bounds positions; the moved player must be ALIVE at the exact requested destination; the expected publisher must be present. The old Request constructor without a pinned floor seed remains source-compatible but isValid() returns false.
- Regressions cover missing/malformed/wrong snapshot type/sender/sequence/correlation, run seed/depth/floor seed/mode mismatch, incomplete tile map, stale/missing/dead mover, missing publisher and duplicate roster IDs. NativeMoveTransactionTest: 17/17, 0 failures/errors/skips.
- Related focused test classes also passed: NativeActorCommandMailboxTest 22/22, NativeCombatRuntimeIntegrationTest 124/124, LocalRoomAuthorityTest 19/19.
- Full G2 after these changes: Core 49 XML reports / 480 tests, Headless 1 XML / 2 tests; zero failures/errors/skips. Android Debug build passed in the same BUILD SUCCESSFUL run (51 tasks, 9 executed / 42 up-to-date). APK 37,205,970 bytes; SHA-256 6C1E4BCADF888DB11CDAB73F0182CEA45C86DE879F191365460442DE7847A51F.
- This only validates the shape/content of a claimed commit result; no producer or production commit path exists. It does not execute movement, roll back the complete SPD world, create receipt/events/sequences or broadcast snapshots to peers. Keep MOVE disabled.


## 2026-12-06 - Native MOVE Actor/Render/Actor mailbox bridge (rollback-only)

- Added Actor.submitNativeActorCommand(actor, operation, renderCompletion, actorContinuation) as a facade over the existing owner-thread continuation overload; the existing three-argument facade is unchanged.
- Added NativeMoveStepMailboxTransaction: preflight and NativeMoveStepMutation.prepare run inside the exact actor mailbox operation; only immutable scalar-only PreparedResult crosses to Render; the prepared journal/witness and RemoteHero are dereferenced only in the owner Actor continuation.
- The per-RemoteHero mailbox in-flight reservation acts as an operation lease throughout the Render callback and Actor continuation. Same-actor overlapping submissions are rejected in both windows.
- Both a positive and a negative Render validation verdict cause rollback. Positive validation is diagnostic only: there is no authority commit yet. Rollback failure is escalated through the actor continuation as a terminal mailbox failure so the Actor scheduler cannot continue as if the world were restored.
- Regressions: nativeMoveStepMailboxTransactionCompletesActorRenderActorThenRollsBack, nativeMoveStepMailboxTransactionRollsBackWhenRenderRejects, nativeMoveStepMailboxTransactionStopsSchedulerWhenPreparationRollbackFails. Targeted run: NativeActorCommandMailboxTest 22 tests and the three matching NativeCombatRuntimeIntegrationTest cases; zero failures/errors/skips; BUILD SUCCESSFUL.
- Final G2 aggregate after these additions: Core 49 XML / 474 tests and Headless 1 XML / 2 tests; zero failures/errors/skips. Android Debug packaging passed in the same BUILD SUCCESSFUL run (51 tasks, 10 executed / 41 up-to-date); APK 37,204,280 bytes, SHA-256 73C1A27A9AA502FDCC03142120825EA0D5BADF23A708703188DFEC9C81E7F8D0. This validates the mailbox handoff contract with a test harness; it does not wire MessageRouter/MOVE ingress, invoke LocalRoomAuthority.commitMove, create a receipt/snapshot/sequence/event, deliver to peers or accept a sprite tween. The earlier unjournalled terrain injection remains a visible ROLLBACK_FAILED. Keep MOVE disabled.
## 2026-12-06 - neutral-floor Native MOVE rollback staging (Unlazy G5; still fail-closed)

- Added package-private NativeMoveStepMutation as a rollback-only prepared mutation for a preflight-admitted adjacent EMPTY / EMPTY_SP floor step by a RemoteHero with a live HeroSprite.
- It captures NativeMoveStepStateWitness, runs SPD's RemoteHero.move / real scaled action-cost / search(false) path without starting PosTweener, and only accepts the exact post-delta observed by the witness: RemoteHero source-to-target occupancy, cooldown delta and expected FOV-derived sprite visibility. Actor FOV, Level arrays, secret cells, interactions, blobs, buffs, scheduler clock and all other checked sprite state must remain unchanged.
- The journal restores RemoteHero position, the exact pre-move cooldown, visibility and derived speed presentation. The state remains PREPARED until an owner-thread decision; close() defaults to rollback. There is intentionally no commit/accept method, no event publisher and no Worker/LocalRoomAuthority wiring.
- Regressions: nativeMoveStepMutationStagesNeutralFloorStepAndRestoresOnRollback, nativeMoveStepMutationCloseDefaultsToRollback, nativeMoveStepMutationFailsClosedWhenOccupancyChangesUnexpectedTerrain, and nativeMoveStepMutationUsesActualScaledCooldownDelta. The last verifies Cripple changes one neutral-floor step to a 2-tick cost and that rollback restores its exact pre-move cooldown.
- Focused selection NativeCombatRuntimeIntegrationTest.nativeMoveStepMutation*: BUILD SUCCESSFUL; 8 Gradle tasks executed. Final G2 combined run: Core 471 tests / 0 failures / 0 errors / 0 skipped; Headless 2 / 0 failures / 0 errors / 0 skipped; Debug APK build PASS. 51 Gradle tasks, 7 executed / 44 up-to-date.
- Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,200,228 bytes; SHA-256 AF3EF1E0995250A9168999FC5FEAF94F3E65E729688D455E8C08A5F18355F437.
- Failure-injection test intentionally adds an unjournalled target-cell terrain mutation after occupyCell; actor-owned state is compensated but the journal reports ROLLBACK_FAILED and does not claim world restoration. This demonstrates fail-closed diagnosis, not universal rollback.
- G5 remains OPEN: the prepared mutation is not yet enforced by or wired into a production NativeActorCommandMailbox continuation; the Render verdict/Actor continuation contract is documented but not integrated, there is no authority receipt/complete snapshot/sequence/peer delivery, and no visual tween is committed. Native MOVE remains disabled. No emulator/ADB/device/Worker/CI acceptance is claimed.


## 2026-12-06 - RemoteHero movement RNG isolation (Unlazy native MOVE safety)

- Implementation remains uncommitted on branch multiplayer-framework-core-14118577486727081892 at HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829.
- Source review found Hero.move() consumes the process-wide SPD RNG to vary footstep pitch even on ordinary floor. RemoteHero.move() now wraps inherited movement in a deterministic scoped Random generator and restores the shared generator in finally while holding the Random class monitor.
- Regression: NativeCombatRuntimeIntegrationTest.remoteHeroPlainFloorMoveDoesNotAdvanceSharedDungeonRandom proves an allowed plain-floor step updates RemoteHero.pos but does not advance the next value of a seeded shared-world RNG.
- Focused RNG regression and the full NativeCombatRuntimeIntegrationTest selection both passed after forced recompilation (8 Gradle tasks each).
- Unlazy G2 combined verification: Core 467 tests / 0 failures / 0 errors / 0 skipped; Headless 2 tests / 0 failures / 0 errors / 0 skipped; Android Debug build PASS. Combined result BUILD SUCCESSFUL; 51 Gradle tasks (10 executed, 41 up-to-date).
- Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,197,428 bytes; SHA-256 948F63DFEE479E40ADB8CF7FCCF56E6C78D046DBDA5B62EBE5DC59A8CB46610D.
- This only isolates incidental RNG. It does not provide a complete movement rollback image, Level.occupyCell/pressCell side-effect transaction, asynchronous sprite/tween rollback, room-sequence commit/event or peer delivery. Native MOVE remains fail-closed; no exact-head CI, emulator, ADB, APK installation, Worker, LAN/Bluetooth or physical multi-device acceptance is claimed.


## 2026-12-04 - Actor-owned FOV and fail-closed Native MOVE preflight (Batch 9; no execution)

- Source parent: 03bdd47bb6dc668618767e441f8c171227448f3e. Implementation/test/docs commit: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 (local only). New file: NativeMoveStepPreflight.java. Modified RemoteHero.java, EyeOfNewt.java, Level.java and NativeCombatRuntimeIntegrationTest.java.
- Focused command: .\gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.nativeMovePreflight* --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.remoteHeroFieldOfViewIsActorOwnedAndUsesItsOwnEyeOfNewt --no-daemon --console=plain --max-workers=1.
- Focused result: BUILD SUCCESSFUL; NativeCombatRuntimeIntegrationTest selection 6 tests / 0 failures / 0 errors / 0 skipped. The selection covers an allowed adjacent visible plain-floor step and rejects non-adjacent, rooted, unsupported terrain, trap, plant, heap, occupied and Blob-affected cells, plus host/remote FOV independence.
- Full class command: .\gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest --no-daemon --console=plain --max-workers=1.
- Full class result: BUILD SUCCESSFUL in 2m 1s; 104 tests / 0 failures / 0 errors / 0 skipped. This validates the entire NativeCombatRuntimeIntegrationTest class, not the complete Core suite.
- RemoteHero.refreshNativeFieldOfView() calculates FOV into actor.fieldOfView and leaves Level.heroFOV unchanged. EyeOfNewt's owner overload is applied to the Hero being viewed. MindVision/heroMindFov remain local-Hero-only and Item.buffedLvl keeps its existing Dungeon.hero-based Degrade check.
- NativeMoveStepPreflight performs read-only checks only. It allows direct adjacent visible EMPTY/EMPTY_SP floor cells for a registered/live/unrooted/unparalyzed RemoteHero and rejects unsupported terrain, other actors, traps, plants, heaps and active Blob effects. It does not execute movement, mutate position, spend scheduler time, call occupyCell, capture rollback, create events or deliver messages.
- No full Core suite, Android APK, Worker, emulator/device, two-peer LAN or exact-head CI result is claimed. Keep ACTION disabled.


## 2026-12-04 - Native MOVE transaction output contract (Batch 8; no execution path)

- Source parent: 4d742cb147920a89a3c325f8951ebba53430e3c9. Implementation/test/docs commit: d021e53eb1471fb61e1170d4aef3ffd9d833449f (local only). New files: NativeMoveTransaction.java and NativeMoveTransactionTest.java; LocalRoomAuthority.NativeRoomAuthorityPort gained a default commitMove(Request) returning null.
- Focused command: .\gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeMoveTransactionTest --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.LocalRoomAuthorityTest --no-daemon --console=plain.
- Final combined run after adding the fail-closed default-port regression: BUILD SUCCESSFUL in 53s; NativeMoveTransactionTest 11 tests / 0 failures / 0 errors / 0 skipped; LocalRoomAuthorityTest 19 tests / 0 failures / 0 errors / 0 skipped.
- The contract validator checks one contiguous PLAYER_MOVED event, exact actor/request/from/to fields, correlated ACTION_ACCEPTED, one matching EVENT_BATCH row, server message identity, complete post-world snapshot, matching seed/depth/branch/publisher/term, publisher readiness and no pending transition.
- The new default commitMove test ensures a NativeRoomAuthorityPort implementation that has not opted into production execution returns null. The production SPDNativeRoomAuthorityPort does not override the default. LocalRoomAuthorityTest protects raw ACTION/forged delivery rejection.
- This is positive validation of a synthetic success-shaped envelope only, not successful game movement. No actor-scoped executor, rollback, output producer, recipient delivery, Worker test, full Core suite, Android build, emulator/device, two-peer LAN or exact-head CI is claimed.


## 2026-12-04 - Native MOVE actor-context audit (Batch 7; source audit, no move implementation)

Source baseline: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850. Documentation commit: 9c648c2f6b37adb8dfebf740ddbd72330d76369f. Audit made no Java/Worker source changes.

- Confirmed the Hero.act movement snapshot publisher is gated to the exact local Dungeon.hero and publishes after native movement through the Internet legacy ACTION/LEVEL_DATA path. It is not a host-side RemoteHero executor.
- RemoteHero.act remains passive. Hero.getCloser is private, expects actor fieldOfView, and includes static Dungeon.hero-bound Chasm handling. RemoteHero does not run the local Hero.act FOV initializer; getCloser/search would not have a valid actor FOV without a new scoped setup.
- Level.occupyCell hard-presses cells for every Hero. Trap activation context is only partially converted; Plant.trigger and selected plant paths still use Dungeon.hero or shared scene transitions. Chasm/remote floor fall remains unsupported.
- LocalRoomAuthority's client command allowlist still excludes ACTION, LEVEL_DATA and LEVEL_READY. NativeRoomAuthorityPort has no commitAction method. Existing EVENT_BATCH handling is client-side consumption only; no local action producer exists.
- Focused guard command: .\gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.LocalRoomAuthorityTest --no-daemon --console=plain.
- Result: BUILD SUCCESSFUL; LocalRoomAuthorityTest 19 tests / 0 failures / 0 errors / 0 skipped. The regression authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames passed and confirms raw gameplay/forged authority output remain rejected.
- This is rejection-boundary coverage, not MOVE acceptance. No movement code/test was added, no full build was re-run after the audit, and no emulator/device/two-peer LAN/exact-head CI was performed.
- Keep ACTION excluded and LAN Start/gameplay disabled until actor-scoped Native execution, FOV/hazard admission, rollback, contiguous event production, correlated receipt and all-recipient delivery exist and pass tests.

## 2026-12-04 - canonical message enum and routing parity repair

Implementation/test commit: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850. Documentation checkpoint: e972469829b60a431454157737e999b7e7944629 (local only).

- Added five ROOM_AUTH_* local transport/authentication frame values and HERO_SELECT to protocol/schema.json in exact Java MessageType order. Canonical enum parity: 31 message values / 23 action values / protocol 1.0.0.
- Worker inbound allowlist stays at 12. The six added values are explicitly known non-inbound types; attempts to submit them receive a correlated UNSUPPORTED_MESSAGE_TYPE response.
- Android MessageRouter now includes explicit non-routed decisions for HERO_SELECT and all five ROOM_AUTH_* values. MultiplayerManager/local peer listener handles applicable LAN authentication envelopes before the generic router; the six cannot fall through to RemotePlayerActionReceiver.
- Worker admission regression loops over all 19 known non-inbound values, verifying correlated UNSUPPORTED_MESSAGE_TYPE. The Android generic-route regression passes all six new enum values and verifies no RemoteHero is constructed and no gameplay RESYNC is sent.
- Static contracts pass: Phase 10 enum 31/23, routing 12 inbound / 19 known non-inbound / 23 ACTION branches / 31 Android route decisions, and 23 action payload contracts.
- Full server npm test: **11 Vitest files / 509 tests / 0 failures**.
- Full Core: **45 JUnit XML reports / 402 tests / 0 failures / 0 errors / 0 skipped**; NativeCombatRuntimeIntegrationTest 99/99.
- Android Debug: :android:assembleDebug PASS, 46 tasks (5 executed, 41 up-to-date); APK 37,177,235 bytes; SHA-256 09CA4F4ED3B51147419E020E67BCC878990BA2E2B97C833CB7701579C3524A08; apksigner v1/v2 verified; Debug cert SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
- This repairs protocol vocabulary and routing classification only. HERO_SELECT is still not handled by Worker; raw ACTION remains rejected, Native MOVE remains unimplemented and LAN Start/gameplay stays disabled. No device/two-peer LAN or exact-head CI acceptance is claimed.

## 2026-12-04 - shared Door terrain and Chasm group transition audit

Door validator regression commit: 3104ab89eeb2a336becf50e7b35b5ea5fc76a3f9 (local only). Documentation checkpoint: 56b89858e3f8c18600d2417603a077a60b8f21ba.

- Existing accepts the original engine opening a door during an adjacent move covers DOOR (5) to OPEN_DOOR (6) at the move target.
- New accepts the original engine closing an open door when leaving its source cell covers OPEN_DOOR (6) to DOOR (5) at the move source, with all native terrain flags checked.
- Existing remote-terrain-edit test rejects unrelated tile mutations in a full movement snapshot.
- Existing validates native pit falls separately from regular stair transitions and uses a safe landing covers the trusted pit intent and destination landing constraints.
- Focused run: 3 tests passed (door open, door close, Chasm FALL safe landing).
- Full direct Vitest: 11 files / 509 tests / 0 failures.
- Initial validation exposed six missing protocol enum values; Batch 6 repaired protocol/schema.json, Worker message direction classification and Android non-routed decisions. The latest complete npm test now passes all static guards and 11 Vitest files / 509 tests (see the newer Batch 6 result above).
- No Door/Chasm source was changed. The audit establishes shared terrain synchronization and group floor transition; it does not implement independent RemoteHero pit falls, client-side Chasm UI, or a Native movement transaction. No emulator/device/two-peer or exact-head CI is claimed.

## 2026-12-04 - actor-aware trap activation (partial; no Native MOVE)

Base HEAD before slice: 80fc1c8d774c9b8db5641048f451f7f55f7b9c58. Implementation/test/docs commit: 52c48936440b586bd140b4c42f2572993e74cc6f (local only).

- NativeCombatRuntimeIntegrationTest.remoteHeroCellEntryPassesItsIdentityToTrapActivation proves that a RemoteHero entering a trap cell is the exact actor passed to Trap.activate(Hero) and that Dungeon.hero remains unchanged.
- NativeCombatRuntimeIntegrationTest.legacyDirectCellPressKeepsTheLocalHeroTrapContext proves the public Level.pressCell(int) path still supplies the local Hero context.
- PitfallTrapTest.pitfallDelayIsOwnedByTheHeroThatTriggeredTheTrap proves the delayed pit Buff is attached to RemoteHero and not the host.
- Existing Native/Pitfall suites: 99/99 and 4/4 PASS. Full Core: 45 JUnit XML reports / 402 tests / 0 failures / 0 errors / 0 skipped; :core:test BUILD SUCCESSFUL.
- Actor-aware trap behavior is deliberately opt-in through the default Trap.activate(Hero) fallback. CursingTrap, GuardianTrap and PitfallTrap use the activating Hero; GeyserTrap includes Hero subclasses in its safe knockback branch; GrimTrap applies the Hero-specific 90%-HT cap to all Hero instances but retains exact-local-Hero death handling.
- TimeFreeze and TimeBubble pass their owning Buff target directly into Trap.trigger(Hero) when releasing a delayed press. This avoids re-entering Level.pressCell() and being deferred again.
- Android Debug: :android:assembleDebug BUILD SUCCESSFUL (46 tasks; 7 executed, 39 up-to-date). APK 37,177,136 bytes; SHA-256 4F8CB84DDB7805AE8C257E6099A1BE6697C2A83BE59415450F1BDA40108CB355; apksigner v1/v2 verified. Debug certificate SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1. SDK was passed through process environment; no local.properties was created.
- This does not make every trap actor-scoped: DisarmingTrap still depends on global quickslot state; WarpingTrap depends on Dungeon.hero/shared exploration state; projectile/rockfall/explosive traps retain host-only game-over behavior. Door and Chasm remain shared-world/host operations. Remote pitfall Buff ownership does not support remote floor transitions.
- No emulator/device/ADB, two-peer LAN or exact-head CI test is claimed. Raw ACTION and LAN Start/gameplay remain gated.


## 2026-12-04 - boss-level occupancy guard audit (source-only; no new runtime tests)

Audit base HEAD: b93161c9865a53da2834136dcad943d6486a2955. Documentation-only; no Java source or test files changed.

- Source review covered all five Level subclass overrides: CavesBossLevel, CityBossLevel, HallsBossLevel, PrisonBossLevel and PrisonLevel.
- The four boss entry/progression branches and the PrisonLevel quest-music branch all use exact ch == Dungeon.hero identity. RemoteHero therefore cannot directly invoke these host-only branches through occupyCell.
- PrisonBossLevel.progress() is reached from the START/FIGHT_PAUSE occupancy paths after the identity guard; its implementation uses Dungeon.hero for interruption, position, sprite and camera operations.
- All overrides call the base Level.occupyCell(ch) afterward. Existing NativeCombatRuntimeIntegrationTest cases verify selected base-level actor context (TimeBubble, trap interruption and Rejuvenating Steps), not boss-level generation, seal or progress behavior.
- No dedicated boss-level runtime test was added because the current behavior was already guarded and safely changing/triggering generated boss encounter state would broaden this audit. This is source inspection, not runtime acceptance.
- No build/device/exact-head CI claim is made for this documentation-only audit. Native MOVE and LAN Start remain blocked.

## 2026-12-04 - PitfallTrap delayed-victim type guard (partial; remote floor fall disabled)

Implementation/test commit: 6b52fb663461bdd7b4626757fe4d9f8f4a61a108 (local only; no exact-head CI).
Documentation/checkpoint commit: 5828a900502afba90382a82392c6510148aa5217 (local only).

- PitfallTrapTest.remoteHeroIsNotCastToMobOrSentThroughHostFallTransition verifies that a RemoteHero is not cast to Mob, is not mutated/killed, and does not trigger the local Dungeon.hero floor transition.
- PitfallTrapTest.localHeroStillRequestsTheNativeFloorFall protects the existing local-Hero InterlevelScene fall handoff.
- PitfallTrapTest.mobStillUsesNativeChasmFallDeath protects the original Mob -> Chasm.mobFall death path.
- Production behavior: PitfallTrap.DelayedPit.handleDelayedPitVictim(Char) returns the room-transition flag only for the local Dungeon.hero; Mob uses Chasm.mobFall; non-local Hero instances remain on the current floor until actor-scoped transitions exist.
- Full Core: 45 JUnit XML reports / 399 tests / 0 failures / 0 errors / 0 skipped. PitfallTrapTest: 3/3 PASS. :core:test BUILD SUCCESSFUL.
- Android Debug build PASS: APK 37176931 bytes, SHA-256 99F0EBF112823FB58333E33EA3AD1B78EBFB48B13E69E1C3D348B7AB1CE53F2A; apksigner v1/v2 verified.
- This is a type-safety guard, not RemoteHero falling support. No emulator/device/two-peer run or exact-head CI is claimed.

## 2026-12-04 - actor-owned Rejuvenating Steps floor-cell foundation (partial; LAN gameplay disabled)

Implementation/test commit: a9be7bfa17d7bb6e26cb4959fe4114e709d07ca5 (local only; no exact-head CI).

- NativeCombatRuntimeIntegrationTest.remoteHeroRejuvenatingStepsUsesItsOwnTalentPointsAndCooldown verifies a two-point Remote Huntress receives the Native furrow count of 1, five-turn Rejuvenating Steps cooldown and owner-specific cooldown icon projection, without leaking talent Buffs to the local Hero. Final terrain is FURROWED_GRASS, as preserved by Native HighGrass.trample().
- NativeCombatRuntimeIntegrationTest.remoteHeroCannotBorrowLocalRejuvenatingStepsTalent gives the local Hero the talent while the RemoteHero has none; the RemoteHero must leave grass unchanged and receive no talent Buffs, while the local Warrior retains Native behavior and final GRASS terrain.
- Level.occupyCell derives talent admission, points, furrow counter and cooldown from the actual occupying Hero. Talent.RejuvenatingStepsCooldown.iconFadePercent() resolves the owner from Buff.target. The shared Regeneration.regenOn() floor-lock check and Native HighGrass.trample() are unchanged.
- Test fixture: a Noosa Game singleton with no active Scene is installed for this headless integration class and previous Game/platform globals are restored after the suite. Cursed Native Sandals of Nature Naturalism suppresses random grass loot in the two tests so the real no-loot HighGrass.trample() path runs without a visual ItemSprite; the Native movement/talent logic is not mocked.
- NativeCombatRuntimeIntegrationTest.java currently has **97 @Test declarations**. Full Core: **44 JUnit XML reports / 396 tests / 0 failures / 0 errors / 0 skipped**. :core:test PASS; isolated LanHostAnnouncerTest PASS after a one-off timing failure in an earlier full-suite attempt.
- Android Debug build PASS: APK 37176619 bytes, SHA-256 86C591DE5E78B4716AC5997BEE4416D94324CCECA1D2B0BC0DBADC09897DD464; apksigner v1/v2 verified.
- This is not Native MOVE or complete actor-scoped occupancy. Chasm/fall and boss-level transition/occupancy paths remain unscoped; Hero.act()/dispatcher remain Dungeon.hero-bound; no Native authority action commit/rollback or EVENT_BATCH producer exists. No emulator/device/two-peer run or exact-head CI is claimed.

## 2026-12-04 - Native actor-context floor-cell foundation (partial; LAN gameplay disabled)

Implementation/test commit: 8655dd1782801abaee8aacc47fdb1962c97d5581 (local only; no exact-head CI).

- NativeCombatRuntimeIntegrationTest.remoteHeroTrapPressUsesItsOwnTimeBubbleInsteadOfTheHosts verifies that a remote Hero uses its own TimeBubble, a host-only TimeBubble cannot delay the remote trap, and remote trap activation cannot interrupt the local Hero even when their test positions overlap.
- NativeCombatRuntimeIntegrationTest.nonHeroCellPressRetainsTheLocalHeroTimeBubbleBehavior protects the pre-existing rule for a non-Hero occupant (Rat) while the local Hero owns TimeBubble.
- At the 2026-12-04 trap-only slice, NativeCombatRuntimeIntegrationTest had 95 @Test declarations. That historical slice covered floor-cell TimeBubble ownership/non-interruption; the newer 97-declaration source and Rejuvenating Steps coverage are recorded above.
- Full local Core result: 44 JUnit XML reports / 394 tests / 0 failures / 0 errors / 0 skipped, :core:test BUILD SUCCESSFUL. :android:assembleDebug BUILD SUCCESSFUL (46 tasks: 5 executed, 41 up-to-date).
- Debug APK: 37,176,833 bytes; SHA-256 02CBECEAA2EBECF0EDA207B21A1DF154B348E91502D2BD04E51B40EEE611DF53; v1/v2 signature verification passed.
- This is not Native MOVE or complete actor-scoped occupancy. Hero.act(), dispatcher, other global Level reads, Chasm/fall and subclass paths remain unscoped. No authority action commit or EVENT_BATCH producer exists. No emulator/device/two-peer run or exact-head CI is claimed.

## Batch 3 ? Shared local room authority foundation (2026-12-01; local automated acceptance)

Implementation source and tests are committed locally as `76a4fdf8e40d43c7061e38eed41797a74b9c3e85` on `multiplayer-framework-core-14118577486727081892`, based on parent HEAD `58e8be218fbcfe0d5a3a51bb9ec2ab4f10446e3a`.

- `LocalRoomAuthorityTest.java`: **12 tests** cover invitation/HMAC identity, room lifecycle, stale readiness, wrong-thread rejection, native-committed leave, duplicate requestId replay, offline roster retention, publisher handoff with snapshot ordering, no-replacement suspension and unsupported native-mode rejection.
- `RoomAuthorityCommandPortTest.java`: validates the in-process bridge, transport-adapter contract, protocol classifications and parity of lifecycle outcomes across local/transport command ports.
- `RoomAuthorityContractParityTest.java`: checks the shared four-mode matrix, pure room-status projection cases and message classifications against `protocol/room-authority-contract-v1.json`.
- Full Core result after the request-replay cache hardening: **329 tests / 35 XML reports / 0 failures / 0 errors / 0 skipped**; `gradlew.bat :core:test` BUILD SUCCESSFUL.
- Worker full suite: **508/508 Vitest executions across 11 files**; all six schema/routing validators pass; TypeScript build passes.
- Android Debug APK: `:android:assembleDebug` BUILD SUCCESSFUL, 46 actionable tasks (5 executed, 41 up-to-date); APK 37,132,969 bytes; SHA-256 `08D9C9A250472C128D23817755A95E2D2700F2A165A8D685D5BA5139EB4549CE`.
- These are local automated results, not exact-head CI. No production Worker deploy, live room smoke, emulator/ADB, physical-device, LAN/UDP peer or Bluetooth RFCOMM match is claimed. The production SPD Native port and local transport integrations remain follow-on work; see `LOCAL_ROOM_AUTHORITY_FOUNDATION.md`.

## Phase 21-B - Multiplayer visuals, navigation and lifecycle regressions

Implementation commit: `7e1509691c0da232224fc8e2f2aec253637bb39a` (local/unpushed).

- `MultiplayerLobbyBackActionTest.java`: covers Back for an idle connected room member, duplicate in-flight operation suppression, pending room entry cancellation, authenticated but not-yet-joined teardown, failed session exit, disconnected confirmed member exit, error-driven teardown and idle/no-session no-op behavior.
- `MultiplayerReconnectLifecycleTest.java`: regression that a callback captured from an old session generation cannot restore room membership, active state or roster after `endSession()`.
- `ArabicHandlerTest.java`: verifies BiDi formatting controls are removed after visual ordering while ZWJ/ZWNJ survive unchanged.
- `MultiplayerTextFormattingTest.java`: verifies visible room codes/endpoints contain no unsupported directional glyph controls.
- Latest full Core result (2026-11-26 follow-up): 302 tests / 31 XML reports / 0 failures / 0 errors / 0 skipped. Gradle `test assembleDebug` BUILD SUCCESSFUL; 58 actionable tasks (2 executed, 56 up-to-date). See the latest room-entry idempotency/resource-contract section below and `PHASE21_B_VISUAL_NAVIGATION_ACCESSIBILITY.md`.
- Rendered UI checks were manual on Pixel_7_Pro emulator for Arabic transport/setup Host/Join in portrait and forced landscape. These checks are not automated screenshot assertions and do not claim English/tablet/physical device or real network room acceptance.

## Phase 21-A - Localization, RTL identifiers and responsive setup geometry

Implementation commit: 6c82c9d4622abea5ed0ed8eca2c9edda9a509352 (local only).

- MultiplayerScreenLayoutTest.java: 5 tests cover bounded margins and centered geometry across virtual widths 135, 160, 240, 360 and 480; preferred button width; role-button spacing; tiny/invalid dimensions.
- MultiplayerTextFormattingTest.java: 3 tests cover LTR marks on ASCII identifiers, natural Unicode/Arabic device-name direction and null/empty input.
- MultiplayerSetupSceneTest.java: 2 tests cover strict IPv4 acceptance/rejection including trim, octet boundaries, malformed address count and invalid host text.
- Focused Phase 21-A run: 10/10 tests, zero failures/errors/skips.
- Forced full local gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks: 58/58 actionable Gradle tasks, BUILD SUCCESSFUL; 287 Core JUnit tests / 29 XML reports / 0 failures / 0 errors / 0 skipped. Debug APK 35,279,728 bytes; SHA-256 D82D03BB865269EB9F29729B8D3C7D4F85741FF80BEEE69E75BDC8D6704A3914.
- English/Arabic multiplayer resource bundles contain 125 unique keys each, exact key-set parity and no duplicates. No Worker/server/protocol/schema source changed.
- Local automated evidence only. No exact-head CI, emulator/ADB rendered UI, touch/safe-inset/tablet acceptance, LAN/Bluetooth pairing or physical-device match is claimed. Those visual/navigation/cleanup acceptance items are Phase 21-B.


> Gameplay/test baseline: bc6c46b03fee040ff20311adb473b19ff78e9bb7; exact gameplay/test CI [43472587588 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588).
> Phase 10-A protocol contract SHA: d8938190960af64d6efc70f4625a7411bfa3b7de; exact-head CI [43485367695 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43485367695). Counts distinguish source declarations from mirrored CI executions. This is not a formal security certification or physical-device result. Always inspect the live branch HEAD and exact-head CI before future edits.

## Phase 20-B — Internet host/join room-code UX and server rejection handling

**Implementation commit:** 5e8323b461bf8bb1a63041cc15af51593518d8d8 (local only).

- MultiplayerRoomCodeTest.java: 4 tests cover trim/uppercase canonicalization, strict ASCII and length boundaries, invalid input, null handling and generated eight-character readable codes.
- InternetTransportProtocolTest.java adds uppercase canonical endpoint routing and invalid path-separator rejection.
- MultiplayerErrorMessagesTest.java adds distinct authoritative room-error mapping and JSON extraction of ROOM_NOT_FOUND, ROOM_FULL and ROOM_ALREADY_EXISTS from server operation responses, including safe fallbacks for malformed payloads.
- Existing WndTextInput clipboard paste is reused for join entry. Host code copy uses the libGDX clipboard API.
- Final forced local Android/Core acceptance: gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks — **58/58 Gradle tasks, BUILD SUCCESSFUL, 277 Core JUnit tests / 26 XML reports / 0 failures, errors or skips**. APK 35,278,404 bytes; SHA-256 C96283D21CD4E07396D6A269EFA7715DD69FFBF997F628E01C0E5C19396288BE.
- Both multiplayer EN/AR bundles contain 119 unique keys. No backend source or protocol schema changed; server remains authoritative for room existence and capacity.
- Local automated evidence only. No exact-head CI, Worker deploy/live room smoke, emulator/ADB UI or clipboard acceptance, LAN/Bluetooth pairing or physical two-device match is claimed. Full lobby/readiness/world-sync acceptance remains open.

## Phase 20-A — Initial connection and authoritative-room gate

**Implementation code/test SHA:** `9e56ed15028357c16562c2a763ca8aaa276cc515` (local automated evidence; exact-head CI not run).

- `MultiplayerConnectionFlowTest.java`: **6 deterministic Core JVM tests** — Internet-only authoritative-room capability, separating transport connect from session authentication, create/join pending and waiting states, lifecycle-v1 membership-only advancement, legacy/missing/future lifecycle rejection, and retry/error/disconnect handling.
- `MultiplayerReconnectLifecycleTest.java`: the existing **29-test** reconnect/session lifecycle suite was re-run alongside the new policy tests; total focused run **35/35**.
- Forced full local Android/Core acceptance on the Phase 20-A worktree: `gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks` — **58/58 Gradle tasks; BUILD SUCCESSFUL; 270 Core JUnit tests across 25 XML reports; 0 failures/errors/skips**. Debug APK is 35,276,200 bytes, SHA-256 `D5545CC826F92191DCA531FBA836D8680FB8EEA529E4326B37C41E89DD8E0498`.
- This is local test evidence only. No exact-head Actions run, Worker deployment/live service test, emulator/ADB acceptance, LAN/Bluetooth pairing or physical-device match is claimed. Backend was unchanged and not rerun in Phase 20-A; Phase 19-B's predecessor-HEAD backend evidence is recorded in its own closeout.
- The policy prevents transport-only LAN/Bluetooth from being presented as playable and blocks HeroSelect until an authenticated lifecycle-v1 room membership is present. It does not claim native world sync or lobby readiness; those remain later Phase 20 work.


## Source-refactor compatibility

Stage 1 keeps the existing backend test files and their `./index` import path. The facade must continue exporting all names originally exported by `server/src/index.ts`; the suite is an important compile-time guard against accidental export loss. New direct-module tests may be added where they improve isolation, but do not rewrite tests merely to follow internal paths.

## 1. Evidence levels and counts

| Layer | Source evidence at baseline | Meaning |
|---|---|---|
| Backend main suite | server/src/index.test.ts: 305 source it/test declarations | Generated/mirrored JavaScript is also run in CI; execution count is not a unique-scenario count |
| Backend focused pickup suite | server/src/native-pickup-side-effect.test.ts | Focused negative/positive side-effect policy |
| Core native integration | NativeCombatRuntimeIntegrationTest.java: 60 @Test declarations | Native SPD integration including SpiritArrow reconciliation on distinct local Actor IDs |
| Other multiplayer JVM tests | Five files, 19 @Test methods combined at the historical inventory baseline | Stable IDs, level metadata, authority and NPC/item safety |
| Phase 20-A setup flow | MultiplayerConnectionFlowTest.java: 6 @Test methods | Transport capability and lifecycle-v1 room handoff policy |
| Arabic text handler | ArabicHandlerTest.java | Separate Arabic handler tests; not general multiplayer acceptance |

Gameplay/test baseline `bc6c46b03fee040ff20311adb473b19ff78e9bb7`; exact code/test CI [43472587588 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588). Backend 682 executions across eight Vitest files passed. The number includes generated/mirrored JavaScript and is not a unique-case count. Android JVM/Debug APK and three Workers-runtime SQLite tests also passed. Verify live branch HEAD and its exact-head Actions run before the next change.

## Phase 18-A - Mode policy and target-admission coverage

- `server/src/match-room/mode-rules.test.ts`: 10 cases cover the four supported mode descriptors, unknown/malformed modes, permitted/forbidden player-target policy, self-targeting, non-living combatants, positive-HP checks and strict room-membership booleans.
- `server/src/match-room/lifelink-death.integration.test.ts`: six new MatchRoom regressions cover Co-op PLAYER-target rejection, a PvP target absent from lifecycle-v1 membership, valid member-to-member PvP forwarding after native pre-state checks, PvP Arena zero-HP action rejection, and Deathmatch zero-HP/contradictory-DEAD action rejection.
- Local full backend acceptance after Phase 18-A changes: 8 Vitest files / 424 tests passed; `npm run build` passed; all static protocol/schema/routing/payload guards passed. Real Workers Durable Object SQLite: 1 file / 19 tests passed, including the Deathmatch capacity/room-state contract.
- Exact-head GitHub Actions is still required for the final pushed source/documentation HEAD. Local test results are not a CI or deployed-service claim.

## 2. Backend suite map — server/src/index.test.ts

The 57 describe groups are grouped below by their primary coverage domain. Their names are retained to make source lookup easier.

### Envelope, snapshot and entity identity
1. Server Network Message Parsing and Validation
2. Native combat HP transition validation
3. Native level snapshot contract
4. Stable native entity identity
5. Snapshot identity idempotency
6. Stable entity target resolution
7. Native combat event contract
8. Native combat buff payload validation
9. Native kill loot snapshot validation
10. Strict native combat wire fields
11. Native hero state merge safety
12. Native mob damage wire contract

### Combat authority, pre-state and revival
13. Combat request idempotency contract
14. Native combat pre-state binding
15. Native mob shield pre-state validation
16. Native hero buff pre-state validation
17. Native combat miss immutability
18. Blessed-Ankh revival validation
19. Native environmental and periodic damage validation
20. Native secondary mob combat deltas
21. Dead native mob snapshot reconciliation
22. Native mob bundle validation
23. Native mob damage owner authorization
24. Authoritative native hero pre-state
25. Native hero buff snapshot and Ankh merge
26. Native attack intent contract
27. Publisher-authoritative mob-to-player outcomes
28. Unblessed Ankh revival contract
29. Unblessed Ankh native LostBackpack loot contract

### Movement, transitions and native world mutations
30. Authoritative native movement and floor transition validation
31. Native movement mutation snapshot admission

### Inventory, equipment, loot and item economy
32. Native item DROP ownership validation
33. Native pickup inventory transaction validation
34. Native equipment, quickslot, and chest transactions
35. Native inventory economic value index
36. Native mine and non-effect action buff integrity
37. Generic native NPC interaction inventory boundary
38. Native mining inventory and floor economy reconciliation
39. Native mutation lock admission
40. Unsupported native item actions remain fail-closed
41. Native shop SELL transactions
42. Native self-buff armor ability transactions
43. Native Hero Buff tick reconciliation
44. Native alchemy transaction validation
45. Stable item-instance claim idempotency
46. Strict stable floor item and heap identities
47. Atomic stable item claims scoped by room, depth, branch, heap, and item
48. Partial stack DROP transactions
49. Native missile throw transaction validation
50. Thrown missile floor impact reconciliation
51. Native mutation action-cost binding
52. Native item consumption transaction validation
53. Native Shopkeeper buyback transactions
54. Native shop purchase transaction validation
55. Stable native pickup transactions
56. Native inventory container ownership and safe Bag pickup
57. Native run-progress persistence and exactly-once reward identity

These groups cover many individual positive and negative cases, but the suite is primarily a set of helper/validator tests. Do not describe a pure function test as a complete real Durable Object lifecycle or live two-device test unless the test actually constructs and exercises that lifecycle.

## 3. Focused backend pickup policy tests

File: server/src/native-pickup-side-effect.test.ts

The three declarations are:
1. Requires trusted talent state when a Ring can trigger native identification.
2. Rejects LostBackpack pickup because it restores several native systems at once.
3. Rejects a same-class dart merge while allowing a non-merging pickup.

This is a focused fail-closed regression suite for native pickup callbacks that can mutate unrelated systems or create implicit stack consequences.

## 4. Core JVM test files

### InternetTransportProtocolTest.java — Phase 14-A suite (17 tests; PASS)

Coverage remains the strict HTTP/WebSocket upgrade, TLS/credential contract, RFC 6455 frame parsing, masking, fragmentation, UTF-8, PING/PONG, CLOSE and localhost peer exchange described in the historical detailed matrix. Phase 14-A closeout adds these server aggregate-snapshot regressions:

- `snapshot-size.test.ts`: **5 tests** — exact JSON UTF-8 parity (Arabic/accent/emoji/lone-surrogate/control escaping), complete outer envelope, exact 15.5 MiB acceptance, one-byte-over rejection and oversized nested JSON rejection before serialization.
- `lifelink-death.integration.test.ts`: ACTION snapshot-preflight rollback, explicit RECONNECT oversize response and replay-window regression (515 retained DB rows / newest 200 sent).
- `durable-object-sqlite.integration.do.mjs`: **17 real Workers + SQLite tests** pass, including durable recovery, room-member-only snapshots and handshake/reconnect overflow rejection before token rotation (HTTP 413).
- `NativeCombatRuntimeIntegrationTest.nativeLevelSnapshotFitsWebSocketBudgetAtServerValidationCeilings`: maximum-collection fixture; complete SNAPSHOT 15,664,067 bytes, below server cap 16,252,928 and Android cap 16,777,216.

**Aggregate policy:** a complete accepted server SNAPSHOT is at most 15.5 MiB UTF-8. Oversized candidates are rejected with `SNAPSHOT_TOO_LARGE` before related SQLite transaction/floor state commits. This is a universal bound on accepted snapshots, not a promise that all theoretical maximum native Bundle/item combinations fit. No state is silently truncated. All full snapshot sends use the same builder; inbound text frames above 16 MiB are rejected before JSON parsing.

**Latest local evidence:** Backend `npm test` **380/380 across 6 files**, TypeScript build PASS, Durable Object SQLite **17/17**, Android Debug build **BUILD SUCCESSFUL** with **159/159 core JVM tests** across 11 reports. APK SHA-256 `A05D0A2B1FE4A0C8AD36402935594E548222CCF533939DE7DF9355836BE5190C`. Exact-head CI on `0f0d84e24ecbdc3253ae17d6a2d613c4513cac28` passed all three jobs in [run 1285 / 44353955443](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44353955443). No production Worker or physical-device test is claimed.

### NativeCombatRuntimeIntegrationTest.java — 79 tests

Coverage includes:
- Hero Buff tick capture and audited flavour expiry;
- deterministic native fall landing;
- NO_HEALING preflight for healing/shielding potions;
- RemoteHero restore isolation;
- snapshot inclusion of RemoteHero actor IDs;
- publisher-only shared Actor turns;
- disconnect removal from native Actor/Mob target structures;
- native Mob AI, speed, target identity and cooldown round-trip;
- Mob pathing using original SPD rules;
- deferred publication after animation/attack callbacks;
- missing/stale Mob restore, stable identity, idempotency and rollback after resize;
- convergence between independently generated local worlds;
- malformed snapshot preflight before live mutation;
- native heap/trap/plant/timed-blob idempotent restore;
- Hero/Mob timed-effect cooldown restoration;
- run-progress/inventory restore;
- native hit/miss/zero-damage/shield-only results;
- retaliation, Ankh revival and delegated Mob kill rewards;
- Mob-to-Hero native damage;
- non-publisher optimistic-damage prevention;
- target-owner native PvP;
- secondary Mob damage procs and full bundle deltas;
- replica death without a second loot/reward pipeline;
- rejected reactive damage/resync;
- stale combat event protection;
- convergence across different local Actor IDs.

The test method names and exact current methods are in core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java. Read individual setup and assertions before using one of these tests as evidence for an unrelated behavior.

### Other multiplayer JVM suites — 19 tests

| File | Test count | Coverage |
|---|---:|---|
| MultiplayerEntityIdentityTest.java | 3 | Mapping stable server entity IDs to local Actor IDs, mapping cleanup, malformed IDs |
| MultiplayerItemIdentityTest.java | 4 | Item ID bundle round-trip, split identity, heap ID, stable floor item IDs and scoped local claims |
| MultiplayerLevelMetadataTest.java | 4 | Native metadata round-trip, empty collections, duplicate-safe visuals, respawner type validation |
| NativeCombatAuthorityPolicyTest.java | 3 | Local attacker, target-owner delegated authority, invalid/inactive authority |
| NativeItemNpcInteractionPolicyTest.java | 5 | Shopkeeper path, ring knowledge side effects, potion preflight, compound pickup rejection, NPC reward/transform rejection |

Total across these six multiplayer test classes: 98 source test methods (79 native runtime + 19 identity/metadata/policy).

## 5. Mapping tests to roadmap phases

- **Phase 14-A:** `InternetTransportProtocolTest.java` (17 tests; PASS locally): handshake/status/credential rules, RFC 6455 framing, masking, fragmentation, UTF-8, control frames and localhost mock peer. The new payload-budget method is included in the full 159-test baseline across 11 JUnit reports; its focused execution also passes 1/1. CI proof remains exact-SHA-specific.

- Phase 14-A: `InternetTransportProtocolTest.java` (strict HTTP upgrade, RFC 6455 frame/fragment/control behavior and localhost mock peer). It complements, but does not replace, a live Worker service smoke test, which remains in Phase 14-B.

| Roadmap phase | Relevant tests |
|---|---|
| 1 — full snapshots and restore | Native level snapshot contract; stable snapshot identity; rollback/idempotency/convergence tests; MultiplayerLevelMetadataTest |
| 2 — native combat | Combat HP transition, native attack, damage, shields, Ankh, secondary Mob delta, combat runtime tests |
| 3 — Mob AI and Actor scheduler | Mob AI/scheduler/cooldown/targeting and publisher-only Actor turn tests |
| 4 — movement/floors/world interactions | movement, fall landing, transition and native world mutation snapshot tests |
| 5–8 — identity, drops, inventory and exactly-once rewards | stable identity/claims, pickup/drop/throw, inventory/economy, shop, Bag, run-progress and reward tests |
| 9 — timed Buffs and item effects | Hero Buff tick, Wand.Charger, shield actors, Mob Buff expiry, Potion/Scroll/Alchemy and native effect side-effect tests |
| 10–12 — protocol, sequencing and recovery | current parser, request replay, sequence, snapshot/resync and malformed-state suites; expanded cross-message/lifecycle acceptance remains open |
| 13–21 — lifecycle, transports, modes and UX | limited isolated validation only; do not infer end-to-end transport or mode coverage from the current pure validator suite |
| 22 — automated/deployed preflight | CI jobs cover backend build/tests and JVM tests/debug APK compile; live deployed Worker tests remain open |
| 23 — physical playtest | no CI test substitutes for the user's real multi-device playtest |

## 6. CI workflow to test mapping

File: .github/workflows/multiplayer-ci.yml

### Backend job
- Node 20;
- npm ci;
- npm run build;
- npm test;
- npm test runs six static protocol/schema/routing/payload contracts before Vitest: native mutation metadata, SpiritArrow, publisher handoff, Phase 10 Java/schema enum plus protocol-version parity, Phase 10-B message/action route coverage, and Phase 10-E action-payload/source parity.

### Android job
- Temurin Java 17;
- ./gradlew test assembleDebug --no-daemon;
- participating JVM tests and Android debug APK compilation.

The workflow now includes docs/multiplayer/** under both push and pull_request path filters. A docs-only commit therefore runs the full backend and Android jobs. It verifies the project still builds/tests at that SHA, not that the docs were semantically parsed.

## 7. Required test patterns for future changes

For every state-changing server validator or native publisher, add where relevant:
- valid exact native transition;
- forged field or unexpected extra field;
- wrong player/owner/authority;
- stale pre-state;
- invalid target/geometry/range/depth/branch;
- duplicate request/replay/collision;
- malformed/oversized JSON or native bundle;
- duplicate stable ID/position;
- missing versus explicit-empty collection;
- unrelated inventory/Buff/Actor side effect;
- snapshot restore/idempotency/rollback;
- event sequence gap/stale response;
- rejection/resync behavior.

For transport/platform code, add framing, handshake, timeout, close, reconnect, concurrent send/receive, permissions, discovery, and physical-device cases. Current CI does not prove those transports.


## MatchRoom module extraction regression gate

Existing backend tests must continue importing the root compatibility surface from `./index`; they must not be rewritten solely to follow internal module moves. Exact-HEAD CI must run the TypeScript build and full backend tests after each stage. Android JVM tests/debug APK compile remain required to prove no cross-layer contract regression, even though MatchRoom extraction should not need Java changes. Stage 2 moved handler bodies without changing the Java/client wire contract. Exact source SHA `237577f1e8c68a3f052b36fcac64cd7efc07918d` passed [CI run 42483052104](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42483052104): Backend typecheck/full tests and Android JVM/debug APK jobs both succeeded. This does not claim a real Durable Object runtime/deployment or two-device smoke test.


## Worker entry integration regression gate — Stage 3

`server/src/entrypoint.test.ts` imports the default Worker and named `MatchRoom` through the root `./index` facade. It verifies:

- the canonical `MatchRoom` class remains available from the root named export;
- `/room/{roomCode}/...` resolves the expected Durable Object ID and calls its stub;
- the exact incoming `Request` object is forwarded without replacement;
- an empty room-code segment uses `DEFAULT_ROOM`;
- non-room paths preserve the existing HTTP 200 informational response.

These are deterministic Worker-handler integration tests. They do not instantiate a Cloudflare Durable Object runtime, deploy a Worker or prove a physical two-device match. The root test suites continue to use the public `./index` compatibility path.


## Phase 9 — Native buffs, timed effects, SpiritArrow and publisher recovery (complete 2026-11-13)

### Backend and MatchRoom coverage

`server/src/index.test.ts` contains 305 source test declarations. CI also executes generated/mirrored JavaScript, so the 682 workflow executions are not 682 unique scenarios. Coverage includes:
- authoritative entity resolution, trusted native pre-state, malformed/oversized payloads, stale sequence, replay and duplicate request identity;
- native Hero/Mob Buff timing, exact expiry actor clocks and source-specific side effects;
- Poison LifeLink batching, linked Mob tombstones, reward/loot receipts, non-publisher rejection and empty-delta rejection;
- Barrier/ShieldBuff priority conservation, concurrent Healing+Barrier, Hunger/WellFed, Drowsy/MagicalSleep, Haste, Amok, Terror, Dread, SnipersMark and approved timer expiry;
- supported Wand.Charger/Recharging and approved food/potion/scroll side effects; unsupported actions remain fail-closed;
- exact non-level-up XP and MonkEnergy caps; level-up/item callbacks and advanced Monk bonuses are rejected;
- SpiritArrow publisher result, requester EVENT_BATCH, transaction rollback, stable Mob FOV lookup, stale/forged position and mark-target rejection;
- publisher rebase identity/lock gate, disconnect/handoff, stale socket close, no eligible replacement and correlated pending-combat cancellation.

### Android / native JVM coverage

`NativeCombatRuntimeIntegrationTest.java` contains 60 JUnit declarations at this source baseline. It executes native Java SPD effects and projectile callbacks. Coverage includes:
- exactly-once SpiritArrow MissileSprite completion and target-invalidation cancellation;
- RemoteHero result serialization and accepted-event reconciliation on two test clients with distinct local Mob Actor IDs;
- full Mob bundle triggers authoritative snapshot RESYNC;
- local Poison/LifeLink rejection restore, Hero/Mob HP and identity, Buff actor clocks;
- shield priority/detach, Amok/FlavourBuff expiry and bounded native damage/reward transitions.
These are headless JVM tests, not rendered projectile animation or physical-device matches.

### Real Durable Object SQLite runtime

`server/src/match-room/durable-object-sqlite.integration.do.mjs` contains three Workers-runtime integration tests:
1. real Poison LifeLink action rollback/replay across Durable Object eviction;
2. publisher authority transfer only after a persisted snapshot, including pending-combat closure;
3. transaction rollback plus reload of committed room state after eviction.
This uses real Durable Object SQLite under local Cloudflare Workers runtime, not a deployed production Worker.

### Exact-head CI

- Gameplay/test baseline SHA: `bc6c46b03fee040ff20311adb473b19ff78e9bb7`.
- Gameplay/test baseline: `bc6c46b03fee040ff20311adb473b19ff78e9bb7`; exact code/test workflow [43472587588 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588).
- Backend: TypeScript build passed; 8 Vitest files; **682 executions passed** (mirrored TS/JS).
- Android: `./gradlew test assembleDebug --no-daemon`; JVM tests and Debug APK passed (`BUILD SUCCESSFUL`).
- Workers runtime: one integration file; **3/3 tests passed** against real Durable Object SQLite.

### Explicit exclusions

Fail-closed and tested, not supported multiplayer effects:
- XP transitions crossing a level-up (`Hero.updateHT()`, `onHeroGainExp` item callbacks);
- Monk Unencumbered Spirit and UnarmedAbilityTracker callbacks/bonuses beyond verified base MonkEnergy;
- RemoteHero/player LifeLink and cross-device local Buff references without same-Mob stable-ID rebind;
- unsupported scroll READ, generic Wand ZAP, unsupported consumable effects and unsupported Buff callbacks;
- SpiritArrow SPEED volleys and non-Mob targets.

Phase 9 is complete for the enabled implementation and automated acceptance under this explicit support boundary. Production deployment and physical-device playtest remain Phases 22 and 23.


## Phase 10-A — Canonical protocol enum/version parity

The server/scripts/validate-phase10-protocol-enums.mjs script is invoked by server/package.json's npm test command. It reads the Java source enums and checks exact value and order parity against protocol/schema.json:

- All 25 MessageType names must match the schema envelope enum.
- All 23 NetworkActionType values must match the schema's canonical definitions.NetworkActionType.
- The schema version and protocolVersion default must match NetworkMessage.PROTOCOL_VERSION (1.0.0).
- Every entry in the narrower NativeLevelSnapshot.nativeMutationAction allowlist must be a declared Java action.

At the Phase 10-A checkpoint, the guard intentionally did not claim that every enum value had a Worker route or a complete client handler. Handler/direction/authorization/sequence parity and the single typed event path remained outstanding then; Phase 10-E later closed the agreed client route and field-name inventory scope.

Exact implementation SHA d8938190960af64d6efc70f4625a7411bfa3b7de passed [CI 43485367695](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43485367695): Backend TypeScript build, four static protocol/schema checks and 682 Vitest executions passed; Android JVM/Debug APK and three Durable Object SQLite runtime tests also passed.

## 9. Phase 10-B — cross-layer routing and Worker admission

### Worker message admission tests
File: `server/src/protocol/message-admission.test.ts`

The suite covers:
- all eight explicit client-to-Worker message types classify as inbound;
- all 17 remaining canonical outer message names classify as known but non-inbound;
- unknown, empty and non-string message discriminators remain distinct;
- valid ACTION envelope admission preserves requestId;
- non-object envelopes, missing required fields and wrong optional field types reject;
- negative/non-integer sequence and unsupported protocol versions reject;
- known output/placeholder types return UNSUPPORTED_MESSAGE_TYPE;
- unknown types return UNKNOWN_MESSAGE_TYPE;
- malformed nested payloadJson returns MALFORMED_MESSAGE_PAYLOAD with safe request correlation.

These tests exercise the pure admission helper called by `MatchRoomMessages.webSocketMessage`; they do not construct a live Durable Object WebSocket lifecycle. Worker dispatch still authenticates using the accepted socket attachment and overwrites the client senderId.

### Static cross-layer routing guard
File: `server/scripts/validate-phase10-routing.mjs`

The script cross-checks:
- Java MessageType, schema messageType and the disjoint Worker inbound/non-inbound classifications cover the exact same 25 names;
- the eight listed inbound values exactly match the eight explicit Worker dispatch branches;
- all 23 Java NetworkActionType values have a corresponding explicit Worker ACTION branch token;
- the Worker action dispatcher still defaults to actionValid=false / INVALID_ACTION.

At the historical 10-C checkpoint, this was source-route coverage, not proof that every action subcase was supported or that the Android event path had been consolidated. Phase 10-E later completed the agreed typed-route migration and added the per-action source field inventory; Worker validators still define supported action subcases.

### Scope and exclusions
No change was made to action validator semantics, native SPD gameplay, message sequencing, persistence/replay policy, or resync behavior. RemotePlayerActionReceiver remains in place; its PLAYER_LEFT native Actor/Mob cleanup is required until equivalent typed-path tests prove parity.


### Exact-head verification for Phase 10-B

Implementation/fix SHA: `d16be138d74bb9930777f5352efbeae3291070c6`. Exact-head CI [43494769215 — all three required jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43494769215):
- Backend TypeScript build passed; **10 Vitest files / 708 executions passed**. The static log confirmed 8 Worker inbound message types, 17 known non-inbound message types and 23 explicit Worker ACTION branches.
- Android JVM tests and Debug APK compilation passed.
- Three Durable Object SQLite rollback/eviction tests passed.

The first implementation run exposed an accidental change to the existing handler-exception message contract. The implementation was corrected to preserve transaction rollback error messages; no regression assertion was weakened. The successful run above is the corrected exact SHA.


## Phase 10-C — Android envelope, producer and legacy receiver behavior

### NetworkProtocolParityTest.java — 15 JVM tests

The suite checks:
- canonical protocol 1.0.0 envelope parsing, nested JSON string payload and serializer round-trip;
- required protocolVersion/messageType/payloadJson presence and types;
- optional requestId/senderId types and sequence safe-integer/range behavior, including omitted sequence default and integral-decimal parity;
- wrong/unsupported protocol version, unknown MessageType, malformed outer/nested JSON and non-object roots;
- generic rejection of raw payload objects/arrays and JSON-null optional strings;
- the exact LAN six-field legacy envelope and Bluetooth two-field unversioned legacy envelope only through transport-specific parsers, including extra-field rejection;
- all ten mapped HeroAction values plus null/unmapped action rejection with Optional.empty();
- canonical Bluetooth serialization and strict LAN action discriminator parsing.

### NativeCombatRuntimeIntegrationTest.java — receiver regressions

At the Phase 10-C audited source HEAD this class contained 62 @Test methods. Phase 10-C added targeted behavior checks for:
1. PLAYER_LEFT: RemotePlayer registry removal, RemoteHero Actor scheduler removal and Mob target-reference cleanup. Explicit multi-Buff detach, sprite-parent/reference removal, malformed-payload senderId fallback and local-player no-op assertions were added in the Phase 10-D pre-migration baseline.
2. Historical legacy remote-player updates: before 10-E, the default route updated supported RemoteHero position/HP and retained its Actor registration.
3. EVENT_BATCH single path: MessageRouter applies Mob state once, duplicate sequence does not reapply it, and direct legacy receiver delivery refuses a second application and requests the existing recovery path.

### Exact-HEAD acceptance

Code/test SHA 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5 passed [CI 43512831773](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43512831773): Backend TypeScript build and 10 Vitest files / 708 executions passed; Android JVM tests and Debug APK compilation passed; all three Durable Object SQLite integration tests passed.

### Scope and exclusions

No MessageRouter/RemotePlayerActionReceiver relocation or deletion occurred. No Worker action route/validator, replay/resync algorithm, event ordering, or native SPD gameplay formula changed. A green CI run does not prove production deployment or physical-device play.

## Historical Phase 10-D — typed PLAYER_LEFT equivalence

### Pre-migration behavior baseline

The PLAYER_LEFT cleanup test was expanded while the old MessageRouter default/RemotePlayerActionReceiver path was still active. It covered:
- RemotePlayer registry removal plus both player-to-Hero and Hero-to-player lookup cleanup;
- RemoteHero Actor scheduler removal;
- all active Mob target references cleared while preserving the last-known target cell required by SPD's native lost-target behavior;
- multiple Buffs detached and removed from Actor scheduling;
- sprite removed from its parent group and the RemoteHero sprite reference set to null;
- malformed payload fallback to the Worker-authored senderId;
- ignoring PLAYER_LEFT for the local player.

Pre-migration test-only SHA `6e5ea7c88ba0238d46c3d728ca0fb4437d3f3630` passed [CI 43521307026](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43521307026), all three jobs green, before any route migration.

### Typed-path result and anti-double-application

- The same full cleanup test now passes via the explicit `MessageRouter` PLAYER_LEFT case, which dispatches on the render thread.
- A direct call to `RemotePlayerActionReceiver` with PLAYER_LEFT is refused and requests exactly one existing resync; it does not reapply cleanup.
- EVENT_BATCH remains typed; duplicate event sequence still does not apply Mob state twice, and its legacy receiver guard continues to request recovery rather than parse/apply again.
- At the historical 10-D checkpoint, PLAYER_JOINED remained an actual Worker output handled by the legacy default route; Phase 10-E later migrated it to an identity-checked typed route.

At the historical 10-D source/test SHA, NativeCombatRuntimeIntegrationTest had 64 @Test methods. At the Phase 10-E closeout SHA it has 67; NetworkProtocolParityTest remains at 15.

### Exact implementation/test CI

Final implementation/test SHA `cc61c68625f587576ca530aef3354bfaffe9e140` passed [CI 43522055301](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43522055301):
- Backend typecheck/build: 10 test files and 708 executions passed;
- Android JVM tests and `./gradlew test assembleDebug --no-daemon`: `BUILD SUCCESSFUL`;
- Durable Object SQLite: 3/3 integration tests passed.

The first typed-path attempt exposed a missing retained TestTransport local in the new test fixture. That compile-only defect was corrected in the final SHA; no behavior assertion was weakened or removed.

### Scope and phase boundary

That sentence described the bounded Phase 10-D state. Phase 10-E subsequently added typed PLAYER_JOINED/READY handling, an exhaustive 25-value client route switch and source-backed per-action payload inventory. At that Phase 10-D checkpoint, Phase 11 had not started; the subsequent Phase 11-A/11-B work is recorded below.


## Historical Phase 11-A — event ordering and replay characterization (test-only; superseded by Phase 11-B)

Starting audited HEAD `3a1924c7e482757543b2500dda86b1d3e94960af`; final code/test SHA `1aa62a881dfef122256be253e2c96fd94eddcdea` passed exact-head CI [43641719063](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43641719063): Backend 10 Vitest files / 718 executions, Android JVM + Debug APK, and Durable Object SQLite 3/3.

### Worker MatchRoom coverage

Five additional scenarios were added to `server/src/match-room/lifelink-death.integration.test.ts`:
1. Reconnect at a 50-sequence gap replays exactly 50 retained rows in ascending order.
2. A 51-sequence gap uses full SNAPSHOT fallback.
3. A replay-sized gap with missing retained rows uses full SNAPSHOT fallback.
4. RESYNC returns one full SNAPSHOT; bundled event history does not turn it into EVENT_BATCH replay.
5. Reusing one requestId from the same player with a different action/payload currently returns the stored ACTION_ACCEPTED result. This documents a replay-binding gap, not accepted final behavior.

The in-memory MatchRoom SQL adapter gained only the exact query responses needed by these tests. They exercise MatchRoom handlers with a deterministic adapter, not a production Durable Object deployment. The separate real local Durable Object SQLite CI remains the transactional/eviction gate.

### Android JVM coverage

Three additional tests were added to `NativeCombatRuntimeIntegrationTest.java` (67 → 70 methods):
- Sequence 2 followed by sequence 1 from a zero watermark advances to 2 and does not request gap RESYNC under current behavior.
- A malformed event with a new sequence advances the watermark before requesting RESYNC; the malformed event itself does not mutate native Hero state.
- A structurally valid full snapshot older than the applied sequence is rejected without changing live Hero state, level dimensions or applied watermark.

Existing stale/duplicate combat-event suppression, snapshot validation-before-mutation, idempotency and rollback tests remain intact. `NetworkProtocolParityTest.java` remains at 15 methods.

### Known limitations retained for Phase 11-B

This slice is intentionally characterization-only and is verified at exact-head CI `43641719063`. It does not fix non-contiguous EVENT_BATCH acceptance, watermark advancement before validation/application, same-player requestId reuse with a changed action/payload, or the current bounded reconnect replay policy. The parent Phase 11 remains OPEN. Passing these tests is not event-reliability acceptance.

## 9. Phase 10-E exact-head closure evidence

Implementation/test SHA: f2d79038d1e420461be7a1956471324de5c1ef74. Exact-head [CI 43618725089](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089) passed all three jobs.

- Backend: TypeScript build passed, all six static guards ran, and 10 Vitest files / 708 executions passed. The routing guard reported 25 explicit Android message decisions, eight Worker inbound routes, 17 known non-inbound types and 23 Worker action branches. The payload guard reported 23 action envelopes, 361 per-action Worker field names (346 source-referenced in the listed Java producer files, 15 Worker-only; static name presence does not prove runtime serialization on each branch) and 18 required native snapshot fields. The 708 executions include mirrored/generated TS/JS files and are not 708 unique scenarios.
- Android: JVM tests and Debug APK compile passed (BUILD SUCCESSFUL). NetworkProtocolParityTest has 15 @Test methods; NativeCombatRuntimeIntegrationTest has 67.
- Durable Object Workers runtime: 3 SQLite rollback/eviction integration tests passed.

New Android behavior regressions cover PLAYER_JOINED, duplicate joins, sender/payload identity mismatch, READY true/false, PING/CHAT/non-inbound no-phantom-player handling and readiness restore after SNAPSHOT. Existing PLAYER_LEFT cleanup and EVENT_BATCH single-application tests remain enabled.

At this historical Phase 10-E closeout checkpoint, these tests validated source and local/CI runtimes only; they did not prove production Worker deployment, live production WebSocket operation or a physical two-device session. WAIT and USE_ABILITY remained non-emitted Android action declarations; CHAT remained non-routed without a client chat surface. Phase 10 was closed at that checkpoint; Phase 11 had not yet started. The later Phase 11-A/11-B evidence is recorded above.

## Phase 11-B — event ordering, replay identity and atomicity (2026-11-15)

**Exact source/test SHA:** `2574489ff25e6f1fedc1e21718161bc5a7a1b230`; [CI 43731016036](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43731016036) passed all three jobs.

### Android JVM regressions
At the Phase 11-B baseline, NativeCombatRuntimeIntegrationTest.java had 74 @Test methods (the Phase 11-A snapshot recorded 70). Current Phase 12-A source count is 78; NetworkProtocolParityTest has 20 tests and MultiplayerReconnectLifecycleTest has 3.
- staleEventCannotRollBackNewerNativeMobPosition: a stale event cannot move a Mob backward.
- eventBatchSortsOutOfOrderRowsBeforeContiguousApplication: out-of-order rows are sorted before ordered application.
- eventArrivingAheadOfMissingSequenceRequestsSnapshotWithoutAdvancingWatermark: a sequence gap requests RESYNC without watermark advance.
- opaqueSkippedEventConsumesSequenceWithoutChangingWorld: an intentionally skipped event consumes only its sequence.
- malformedNewEventDoesNotAdvanceAppliedSequenceBeforeRequestingResync: malformed state is rejected without committing sequence or changing the Hero.
- staleFullSnapshotIsRejectedWithoutChangingLiveWorldOrAppliedSequence and incompleteFullSnapshotIsRejectedWithoutChangingLiveWorldOrSequence: invalid/stale full-state recovery preserves live state.
- actionAcceptedAndEventBatchDuplicateSequenceApplyOnlyOnce: overlapping acceptance/event delivery cannot apply one sequence twice.

NetworkProtocolParityTest.java remains at 15 tests.

### Worker and Durable Object regressions
The MatchRoom suite verifies changed same-player request payload/action and cross-player requestId reuse conflict; exact retry replay with canonical key-order equivalence; idempotent processed-action fingerprint migration preserving legacy receipts; separate delegated authority completion identity; concurrent exact retry committing one event/sequence/world-time charge; and atomic rollback with no success broadcast on failure. Existing reconnect 50/51/incomplete-retention and RESYNC full-SNAPSHOT behavior remain regression constraints.

### Phase 12-A — session identity and reconnect credential regression gate (2026-11-16)

- Reject sessionToken in the WebSocket URL and malformed/non-Bearer Authorization credentials.
- Reject unknown credentials and playerId assertions that do not match the token owner; an unauthenticated new session cannot claim an existing player ID.
- Preserve player state/position during an authenticated reconnect; rotate the token only after the replacement WebSocket has been accepted and its attachment serialized.
- Reject a previous token on a later upgrade and reject messages arriving on a superseded socket with SESSION_REPLACED.
- Confirm unexpected Internet disconnect/error starts an authenticated reconnect; stale callbacks from a superseded transport cannot trigger duplicate reconnects or deliver late messages.
- Confirm resumed SESSION preserves player identity, requires a replacement token, and does not advance the applied event watermark before event/snapshot recovery.
- Confirm permanent 401/403/409 resume rejection and SESSION_REPLACED clear the stale client session; failed handshakes release their sockets.
- Confirm a reconnect already in flight suppresses another attempt; malformed replacement credentials fail closed.

### Historical Phase 12-A-only local verification before Phase 12-B (2026-11-16)
- TypeScript noEmit: PASS.
- Backend source-only Vitest: 5 files / 372 tests PASS.
- Cloudflare Workers Durable Object SQLite runtime: 1 file / 5 tests PASS.
- Android core JVM: 132 tests PASS, 0 failures/errors/skips; Debug APK assembleDebug PASS.
- Protocol schema guards: 25 messages / 23 actions unchanged.
- At the initial Phase 12-A checkpoint, exact-head CI was still pending; the subsequent exact-head Phase 12-A/B run is recorded below. No deployment or physical-device acceptance is implied.

### Exact-head CI — historical Phase 11-B baseline
Historical Phase 11-B baseline evidence: Backend TypeScript build + 10 Vitest files / 740 reported executions passed; Android JVM tests + Debug APK passed; Durable Object SQLite integration passed 4/4. The 740 reported executions include mirrored/generated TS/JS outputs, not 740 unique source scenarios. This evidence applies only to the Phase 11-B baseline SHA and predates the then-uncommitted Phase 12-A/12-B changes.

## Phase 12-B — Durable Object eviction, replay retention and snapshot recovery (2026-11-16)

### Real Workers Durable Object SQLite integration

The real-runtime file `server/src/match-room/durable-object-sqlite.integration.do.mjs` now contains 14 tests total (five pre-existing tests plus nine Phase 12 regressions). The nine new regression scenarios verify:

1. Room cursor/status/worldTime survive `evictDurableObject` and constructor rehydration; retained history contains the latest 200 ordinary events plus protected LifeLink/last-damage proof rows.
2. A client at sequence 980 receives the exact contiguous 981–1000 EVENT_BATCH after eviction; a cursor at 0 falls back to SNAPSHOT and restores player position/HP/Hero JSON, depth, game mode, world time and the 1024-tile level.
3. A room with player/item/reward claim state but no current-level row rejects reconstruction with `ROOM_RECOVERY_INCOMPLETE`.
4. Legacy rooms without `gameStatus` derive `ENDED` from MATCH_END; a complete current-depth native snapshot derives `PLAYING`, while absent/incomplete run evidence remains `LOBBY`.
5. Orphaned level-table rows with missing gameMode/seed/depth fail closed before constructor defaults are inserted (`ROOM_RECOVERY_MISSING_GAME_MODE`).
6. A lone non-default `room_meta` state key (`worldTime`) prevents replacement level generation even when player/event/level tables are empty, while default `currentSequence=0` and `gameStatus=LOBBY` do not falsely mark a new room as corrupt.
7. A forced late `mobs` insert failure during `LEVEL_DATA` rolls back level metadata, all tiles, mobs, snapshot and in-memory cursor; no ACK is sent. Retrying after removing the trigger commits the complete replacement.
8. Legacy databases upgrade transactionally through schema versions 1 and 2, adding processed-action fingerprint columns and branch-aware claim keys while preserving both old item claims and a pre-existing processed-action receipt.
9. A disconnected publisher with no valid native snapshot is revoked and its term advances; no replacement is elected and no fabricated SNAPSHOT is broadcast.

### Initial local verification checkpoint before commit/push — Phase 12-A / Phase 12-B worktree

- TypeScript `npx tsc --noEmit --pretty false`: PASS.
- Backend `npm test`: 5 files / 372 tests PASS; static guards still confirm 25 outer message types and 23 actions.
- Workers runtime `npx vitest run --config vitest.durable-objects.config.mjs src/match-room/durable-object-sqlite.integration.do.mjs`: 1 file / 14 tests PASS against real SQLite and Durable Object eviction, migration, transactional LEVEL_DATA replacement and publisher-loss recovery.
- Android `.\gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks`: BUILD SUCCESSFUL; 10 core JVM XML reports / 132 tests / 0 failures / 0 errors / 0 skipped; Debug APK generated.
- At this initial checkpoint, exact-head CI had not yet run for the uncommitted Phase 12-A/12-B worktree; the subsequent verified Actions run is recorded below. No production Worker deploy, live production WebSocket test or physical two-device acceptance is implied.

The compaction count is not a strict global 200-row cap: latest replay rows plus protected per-sender validation evidence are retained. Schema versioning, complete `LEVEL_DATA` atomicity and token-fenced publisher handoff are implemented and tested; exact-head CI 43921670336 passed all three jobs. The requested final review found no remaining Phase 12 implementation or automated-acceptance item. Phase 12 is CLOSED; production deployment/device gates remain Phases 22/23.

## Phase 12 exact-head GitHub Actions confirmation - 2026-11-16

Commit `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8` passed exact-head workflow [43921670336](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43921670336): Backend typecheck/tests PASS; Android Java tests/debug APK compile PASS; actual Durable Object SQLite rollback/eviction PASS. All three jobs concluded `success`. Local final tree also passed TypeScript noEmit, backend 372 unique source scenarios / 744 mirrored executions, Durable Object SQLite 14/14, Android core JVM 132/132 (zero failures/errors/skips) and Debug APK build. The requested final source review is complete; Phase 12 is CLOSED for implementation and automated acceptance. No production Worker or physical two-device test is claimed.


## Phase 13 - Room, lobby and session lifecycle (2026-11-17, CLOSED: implementation + automated acceptance)

### Automated coverage

- Backend: `npm run build` and `npm test` PASS; 10 Vitest files / 744 reported executions, representing 372 unique TypeScript source scenarios (generated JavaScript mirrors are not separate unique scenarios).
- Real Workers Durable Object SQLite: 1 file / 17 tests PASS. Coverage includes concurrent JOIN_ROOM/MATCH_START, readiness reset/cancel, synchronized start, authoritative broadcasts, late-join/post-start-cancel refusal, and abrupt owner WebSocket loss with atomic owner/publisher transfer, publisher-term advance, reset of every READY flag and durable roomReady proof, and ROOM_STATE broadcast.
- Debug APK: 35,202,307 bytes; SHA-256 `C2E40AA02A5161082EE2A196312F7B24AABDB82857019EFA1F20F50277C3C05B`.
- MultiplayerReconnectLifecycleTest contains 12 test methods. The new former-owner reconnect case checks authenticated resume, bearer-token rotation, retained player identity after owner transfer, server-authoritative owner ID and complete roster replacement including an offline member.

### Implementation under test

- `WndMultiplayerLobby` appears from GameScene after native-level publication and displays room/member/ready counts, host/local identity and per-member class/readiness/connectivity.
- `RoomLobbyState` is the single validated server roster source. Its revision refreshes the modal after roster, local snapshot, pending operation, ACK/ERROR and timeout changes.
- Owner Start requires a synchronized native snapshot, local/server readiness and LOBBY status; the server repeats all checks transactionally. The cancel operation is presented as readiness reset because the server clears every member proof.
- MessageRouter applies ROOM_STATE and MATCH_START on the render thread. GameScene blocks native actor-turn processing and cell selection before authoritative PLAYING.
- Reconnecting disables room operations; retry exhaustion clears pending requests and exposes explicit local exit. Internet lifecycle gating remains fail-closed until `endSession()`.

### Not yet proven

- Android instrumentation/manual emulator UI acceptance has not been run. By user direction the visible lobby flow is deferred to Phase 20 and RTL/touch/layout review to Phase 21; no emulator session was used for this continuation.
- Abrupt owner WebSocket loss, atomic owner/publisher transfer, readiness-proof reset, former-owner reconnect and fresh connected/offline roster restoration are now covered by real Durable Object SQLite and Android JVM regressions.
- Exact-head GitHub Actions run 1272 [https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44149425355] completed SUCCESS on fbf46ef15a1ec4554710a43894cfa4969c3176a7: Backend typecheck/tests, Android JVM tests + Debug APK compile, and Durable Object SQLite rollback/eviction all passed.
- Current checkpoint: backend 10 Vitest files / 744 reported executions (372 unique TypeScript source scenarios plus generated JavaScript mirrors); Durable Object SQLite 17/17; Android core JVM 10 XML files / 141 tests / zero failures, errors or skips; forced full test assembleDebug PASS. Exact-head Actions run 1272 is green for the implementation SHA. Phase 13 is CLOSED for implementation and automated acceptance. Emulator UI/touch/layout acceptance is deferred to Phases 20-21; no production Worker deployment or physical two-device match is claimed.

## Phase 14-B1 - callback and transport lifecycle safety (2026-11-18)

### Android/JVM regressions

- MultiplayerReconnectLifecycleTest.java now contains 13 tests; transportCallbackWaitsForSessionReplacementAndCannotReviveTheOldSession deliberately holds the manager transition monitor while a callback thread attempts to deliver an old SESSION. It proves the callback cannot slip between generation check and state dispatch; after the manager closes and opens a replacement session, the old callback is rejected and cannot install its token or player identity, advance the replacement sequence, or change Dungeon.seed.
- InternetTransportProtocolTest.java now contains 18 tests; disconnectCancelsAnInFlightHttpUpgradeWithoutLateCallbacks stalls a localhost peer after receiving the HTTP Upgrade request. Disconnect must close the pending TCP socket and emit no connected/disconnected/message/error callback for a WebSocket that never reached HTTP 101.
- PONG and CLOSE control-frame writes are fenced by the owning InternetTransport generation so a listener from a cancelled connection cannot write into a later attempt's stream. The callback connection-state guard is scoped to InternetTransport; LAN/Bluetooth callback timing remains unchanged.
- Full local forced verification: gradlew.bat test assembleDebug --rerun-tasks --no-daemon --console=plain - BUILD SUCCESSFUL; 11 JUnit XML reports / 161 tests / zero failures, errors or skips. Debug APK: 35,210,270 bytes; SHA-256 C1789E2DC63CD543ECFDF461A202D96B5BD5A59D580B9E90B3320BAC44F59D18.

### Boundary

This closes only the 14-B1 manager/callback and InternetTransport-attempt safety slice. Render-thread dispatch, Android network/background/screen-off behavior, deployed Worker room smoke, emulator UI and physical-device play remain unverified and open.

## Phase 14-B2 - generation-safe render-thread dispatch (2026-11-19)

### Android/JVM regression

- `NativeCombatRuntimeIntegrationTest.queuedSessionCallbackCannotMutateReplacementSessionAfterEndSession` blocks the headless libGDX render queue, delivers a SESSION through the captured transport callback, ends the old session, starts a replacement session, then releases the render queue. The queued old callback must not install its player/token/sequence or overwrite `Dungeon.seed` in the replacement session.
- The test transport deliberately remains logically connected after `disconnect()` so the regression exercises session-generation/transport-identity fencing rather than only an `isConnected()` check.
- `NativeCombatRuntimeIntegrationTest.nestedRenderCallbacksInheritSessionGenerationGuard` queues a nested render callback under a live session guard, invalidates the session while the outer callback is held, and proves the nested callback is discarded.
- Full local `test assembleDebug`: 11 JUnit XML reports / 163 tests / 0 failures / 0 errors / 0 skipped; Debug APK 36,956,011 bytes, SHA-256 `2950A2140658B544C129E1B4B30354E42240E30EF0D03BA98B0E7B023508AD35`.

### Implementation boundary

- `MultiplayerManager` queues transport-delivered messages and disconnect/error callbacks to the render thread and rechecks the captured transport identity and session generation inside the queued runnable.
- `MessageRouter` captures the active session generation for every deferred native/scene action and discards work whose session has ended or been replaced before execution.
- `Game.runWithRenderThreadGuard` propagates the validity predicate into nested `Game.runOnRenderThread` callbacks through a thread-local context; the snapshot and remote-sprite nested callbacks inherit the fence without editing `WorldSnapshot.java`.
- Android connectivity/background/screen-off behavior, live Worker room smoke, emulator UI, and physical-device gameplay remain outside this B2 slice.
- Exact-head Actions run [44487454618](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44487454618) passed all 3 jobs on `11b5c79d207e21798ff7e441744cb422a43e4d8c`. The CI SQLite suite is not a deployment or live Worker room smoke.
## Phase 14-B3 — network/background and transport recovery regressions

The current B3 local working tree adds these targeted JVM cases:

- `MultiplayerReconnectLifecycleTest.endSessionClearsAnInFlightInitialHandshake` verifies explicit session end clears initial SESSION-handshake ownership and later foreground transitions cannot revive it.
- `networkLossPreservesInternetSessionAndDoesNotConsumeRetryBudget`, `backgroundedInternetSessionPausesRetriesUntilForegrounded`, `backgroundedInitialHandshakeTimeoutPausesUntilForegrounded` and `cannotStartInternetSessionWhileNetworkIsKnownOffline` cover offline/background gates, token retention, retry-budget preservation and initial-handshake timer suspension.
- `InternetTransportProtocolTest.buildsRoomEndpointsFromTheConfiguredWorkerAndNormalizedRoomCode` and `rejectsInvalidRoomCodesBeforeBuildingAWorkerEndpoint` cover the configured host/room contract.
- `disconnectInterruptsABackpressuredApplicationWrite` stalls a localhost peer during a large application frame and verifies immediate disconnect, blocked-sender release and suppression of a stale write error.

Current local aggregate: 11 JUnit XML reports / 172 tests / 0 failures / 0 errors / 0 skipped. Backend unchanged: 380 Vitest tests across 6 files and TypeScript build passed. These checks do not exercise a deployed room service or an actual Android framework network handoff.

## Phase 14-B3 follow-on — Android callback-generation fence (2026-11-19)

- This follow-on changes Android platform adapter code, not the common protocol/Worker contracts. Local forced command `gradlew.bat test assembleDebug --rerun-tasks --no-daemon --console=plain` completed **BUILD SUCCESSFUL** with 58/58 Gradle tasks executed.
- Current core JVM suite: **11 JUnit XML files / 172 tests / 0 failures / 0 errors / 0 skipped**. Debug APK: 35,219,222 bytes; SHA-256 `F31514F7D57573CAEEBD9633848AF9201DFA364AFD1E2A3CD67E5FD532D8951A`.
- Source-level callback fence: callbacks reject stale monitor generation/identity; teardown invalidates the generation before unregister; state publication is serialized with monitor start/stop. Existing `MultiplayerReconnectLifecycleTest` exercises manager offline/background semantics, but the Android framework callback implementation itself has NOT been runtime-exercised in this follow-on.
- The Emulator smoke helper remains manual and guarded by `ALLOW_DEFERRED_ANDROID_RUNTIME_SMOKE=1`; it was NOT run. No app launch, ADB, network handoff, screen-off, Activity recreation, hosted Worker room flow or physical-device match is claimed. These runtime/service acceptance gates remain open.
- Base exact-head validation before the follow-on is [run 44550669826](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44550669826) on parent `9904aa120b60f195a2df76b48f901862254ce65f`; rerun exact-head CI after pushing the current source+documentation commit.
## Phase 14-B3 follow-on — connection failure localization (2026-11-19)

`core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerErrorMessagesTest.java` contains four JVM test methods:

1. `mapsOfflineAndBackgroundStatesToLocalizedMessages` — NETWORK_UNAVAILABLE and APP_BACKGROUND.
2. `mapsHandshakeAndRoomTimeoutsToLocalizedMessages` — SESSION_HANDSHAKE_TIMEOUT and ROOM_OPERATION_TIMEOUT.
3. `mapsRejectedRoomsAndSessionCredentialsToLocalizedMessages` — ROOM_OPERATION_REJECTED, ROOM_CLOSED, HTTP 401 and SESSION_REPLACED.
4. `mapsUnavailableServerAndUnknownErrorsSafely` — socket timeout, unknown host, HTTP 404, exhausted reconnects, and safe null/blank/unknown fallbacks.

`MultiplayerSetupScene` uses this classifier for synchronous startup exceptions. `WndMultiplayerLobby` uses the same classifier instead of exposing raw manager/lobby error strings. The English and Arabic `multiplayer.properties` bundles have identical sets of ten `connection_*` keys.

Local verification for the final source state: forced `test assembleDebug` — **BUILD SUCCESSFUL**, 12 JUnit XML reports / **176 tests / 0 failures / 0 errors / 0 skipped**; Debug APK 35,220,632 bytes, SHA-256 `A3AF4DD93CD8606DBF9F9D217343434E3EFD722BA9C168172CED741C9FD953A4`. This is a source/JVM/build result only: no app launch, emulator/ADB run, live Worker room smoke or physical-device test is implied. Exact-head CI must be checked on the commit containing this source and documentation.
## Phase 15A — TCP LAN host/guest foundation (2026-11-20)

### Targeted JVM acceptance

The 15A targeted command selected the following four classes and completed `:core:test` successfully:

| Test class | Test methods | Result |
|---|---:|---|
| `LanEndpointTest` | 3 | PASS |
| `LanFrameCodecTest` | 4 | PASS |
| `LANTransportTest` | 9 | PASS |
| `NetworkProtocolParityTest` | 20 | PASS |
| **Total selected** | **36** | **0 failures / 0 errors / 0 skipped** |

Coverage includes IPv4/IPv6 endpoint parsing and invalid ports, strict UTF-8 framing/CRLF/truncation/malformed input/16 MiB bounds, real localhost host/guest HELLO/SESSION exchange, bidirectional messages, duplicate identity rejection, four-player capacity, false host endpoint rejection, bind conflict, pending-socket shutdown, peer departure notification, spoofed sender rejection, authenticated-guest host shutdown and refused TCP port reporting. These tests use real localhost TCP sockets; they do not exercise Wi-Fi interface discovery or two physical devices.

### Implementation boundary

- `LANTransport.startServer` binds synchronously. A host starts on `LAN_HOST`, not by connecting to `127.0.0.1` as an ordinary peer.
- Guests have bounded connect/handshake timeouts and receive a validated SESSION identity before the manager marks their session joined. Pending sockets and pending identity reservations count toward the four-person limit and are closed on teardown.
- `LanFrameCodec` uses strict UTF-8 newline JSON frames capped at 16 MiB, matching `WebSocketFrameCodec`. This change does not create a LAN-only gameplay event protocol.
- 15A establishes a transport/identity foundation only. It does not yet establish an authoritative shared native SPD game, complete room roster/readiness/MATCH_START lifecycle, or full host/join/lobby UI. The legacy `EmbeddedMatchAuthority` is not accepted as a complete native game authority.
- At the Phase 15A checkpoint, UDP announcement/discovery and local network-interface selection were not yet complete; those items are covered by the Phase 15B acceptance section below. Manual IPv4 join was the interim path. Bluetooth remains Phase 16.
- Latest forced full local command `test assembleDebug --rerun-tasks --no-daemon` completed **BUILD SUCCESSFUL; 58/58 Gradle tasks executed; 15 JUnit reports / 192 tests / 0 failures / 0 errors / 0 skipped**. Debug APK: 35,226,738 bytes; SHA-256 `FB719C5F4EB592E6E7A8952ADAD15AFAAB3EEAB6AA210C2E0DEFA1C991940626`. Exact-head CI after push, real Wi-Fi acceptance and physical-device match remain separate gates and are not inferred from the localhost tests.
## Phase 15B — UDP LAN advertisement and discovery (2026-11-20)

### Targeted JVM acceptance

The latest targeted command selected the following five classes and completed `:core:test` successfully:

| Test class | Test methods | Result |
|---|---:|---|
| `LanDiscoveryPacketTest` | 4 | PASS |
| `LanNetworkInterfacesTest` | 2 | PASS |
| `LanHostAnnouncerTest` | 4 | PASS |
| `LanHostDiscoveryTest` | 5 | PASS |
| `LANTransportTest` | 10 | PASS |
| **Total selected** | **25** | **0 failures / 0 errors / 0 skipped** |

Coverage includes bounded/versioned UTF-8 beacon round-trip, malformed and unsupported packets, fractional port/version rejection, packet size and identity limits, local/directed-broadcast IPv4 filtering (including limited broadcast), deterministic interface ordering, repeated announcements per interface, isolation of a failing or permission-blocked interface, announcement shutdown, real localhost UDP malformed/duplicate datagrams, bounded empty search, distinct normal completion versus cancellation, receiver closure, and host-advertiser lifecycle with TCP bind/disconnect.

### Runtime and UI boundaries

- The host advertises only after its TCP listener is bound and includes the same host ID and actual TCP port. UDP announcement is tied to the `LANTransport` lifecycle; a missing/blocked interface does not make TCP hosting claim failure because manual IP remains available.
- Discovery is bounded to five seconds, polls on 250 ms timeouts, ignores malformed/untrusted packets, deduplicates by host ID/source address/TCP port, and caps the result set at 32.
- Setup callbacks are marshalled to the libGDX render thread and fenced by scene generation, screen destruction and explicit/manual selection. Empty-result and unavailable states are localized in English and Arabic. First-host/manual-IP selection and scene destruction cancel the receive socket.
- A UDP beacon is untrusted locator metadata. It does not authenticate a host, establish room membership, or make the TCP socket an authoritative game session.
- The 25 selected tests are localhost/injected-provider checks. They do not prove directed Wi-Fi broadcast crosses a real AP, survives AP client isolation, or works between physical Android devices. Real-network acceptance stays open for later device testing.
- Forced full local Android/JVM command `test assembleDebug --rerun-tasks --no-daemon --console=plain`: **BUILD SUCCESSFUL; 58/58 Gradle tasks; 19 JUnit reports / 208 tests / 0 failures / 0 errors / 0 skipped**. Debug APK: 35,234,408 bytes; SHA-256 `FE7C9278E9169B59197323908C623734318EAF89711821A28FB2438931A07AFD`. Exact-head CI after the 15B commit/push remains a separate gate.
- Exact-head CI for the 15B source+documentation commit and real-network Wi-Fi/physical-device acceptance remain separate pending gates.
### Exact-head GitHub Actions — Phase 15B

Commit `13f495b615d58fbecaad21c479aa9aff4201e6dd` passed **3/3** jobs in [Multiplayer Branch Validation run 44712869490](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44712869490): Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile. This is exact-head CI evidence for the Phase 15B source+documentation commit. It does not replace real same-network Wi-Fi/device acceptance.

## Phase 16A — Bluetooth Classic RFCOMM foundation (2026-11-20)

| Test class / scope | Test methods | Result |
|---|---:|---|
| `BluetoothFrameCodecTest` | 7 | PASS |
| `BluetoothTransportTest` | 12 | PASS |
| `MultiplayerErrorMessagesTest` | 5 (entire class) | PASS |
| `MultiplayerReconnectLifecycleTest.bluetoothSocketIsTransportConnectedButNotRoomJoined` | 1 selected method | PASS |
| `NetworkProtocolParityTest.bluetoothTransportWritesTheCanonicalVersionedEnvelope` | 1 selected method | PASS |
| `NativeCombatRuntimeIntegrationTest.nestedRenderCallbacksInheritSessionGenerationGuard` | 1 selected regression | PASS |
| **Focused selected set** | **27** | **0 failures / 0 errors / 0 skipped** |

Codec coverage includes strict UTF-8, Arabic/emoji payload, LF/CRLF, clean EOF versus truncation, malformed UTF-8 and surrogate rejection, delimiter injection, empty input and exact/over-16-MiB limits. Facade coverage includes missing provider, host listener versus actual peer acceptance, client MAC validation, shared service UUID, false-connected callback rejection, stale generation suppression, send-before-ready, canonical envelope serialization, provider error teardown, startup rollback/retry and idempotent disconnect. Manager coverage confirms raw Bluetooth socket success becomes `TRANSPORT_CONNECTED`, never `ROOM_JOINED`.

### Full forced local Android/JVM verification

- Command: `gradlew.bat test assembleDebug --rerun-tasks --no-daemon --console=plain`.
- Result: **BUILD SUCCESSFUL; 58/58 actionable Gradle tasks executed; 21 JUnit XML reports / 229 tests / 0 failures / 0 errors / 0 skipped**.
- Debug APK: **35,241,088 bytes**; SHA-256 `09E3F58DB6EC115A3C352C00927517F5C42221973EDA7CA6E64A1664D22066CD`.
- The Android RFCOMM provider and merged manifest compiled and packaged successfully. This does not launch the app or prove runtime permissions or hardware transport.
- Exact-head CI: commit `aa152e622ca2b99ad58e290abab184bd98dce2f1` passed **3/3 jobs** in [run 44725344597](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44725344597): Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android debug APK compile.
- No Android app launch, emulator/ADB, physical Bluetooth adapter, real Wi-Fi peer or two-device session was run. Per user instruction, hardware/network acceptance is deferred until after Phase22; physical gameplay remains Phase23.
## Phase 16B — Bluetooth runtime consent and device discovery (2026-11-20)

### Bluetooth-specific JVM coverage

| Test class | Methods | Result |
|---|---:|---|
| `BluetoothDeviceDiscoveryControllerTest` | 8 | PASS |
| `BluetoothDeviceInfoTest` | 2 | PASS |
| `BluetoothHostPreparationControllerTest` | 5 | PASS |
| `BluetoothFrameCodecTest` | 7 | PASS |
| `BluetoothTransportTest` | 12 | PASS |
| `MultiplayerErrorMessagesTest` | 5 | PASS |
| **Total Bluetooth-focused classes** | **39** | **0 failures / 0 errors / 0 skipped** |

New controller tests exercise permission-preparation rejection/cancellation, stale discovery callbacks after cancel/restart, paired/discovered duplicate merge, paired metadata precedence, selected-peer removal, search failure, and the 32-entry catalogue cap. Device metadata tests cover canonical MAC formatting, invalid MAC rejection and safe display names. Host-preparation tests prove that permission denial or Android discoverability denial does not report a ready host; the requested duration is bounded to 60–300 seconds; a missing platform provider fails closed; and a setup scene destroyed while the permission prompt is open cannot trigger a later discoverability prompt. Error-mapper assertions cover normal/permanent denial, legacy Location-services requirement, host cancellation/visibility errors, adapter enable errors, discovery failure, device loss and pairing/peer-unavailable failure.

### Full local Android/JVM verification

Command: `gradlew.bat test assembleDebug --rerun-tasks --no-daemon --console=plain`, with `ANDROID_HOME`/`ANDROID_SDK_ROOT` set to `C:\Users\Magd\AppData\Local\Android\Sdk` and `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true`.

- **BUILD SUCCESSFUL; 58/58 actionable Gradle tasks executed.**
- **24 JUnit XML reports / 244 tests / 0 failures / 0 errors / 0 skipped.**
- Debug APK: **35,261,178 bytes**; SHA-256 `83E2F714EE4738F5AF4E325EB463C1F048C24F8631DB72D9F8AD1D7FC4509A0B`.
- `git diff --check` passed; English/Arabic multiplayer message bundles each contain the same 75 unique keys.

### Android behavior exercised by source/build, but not hardware-tested

The Android adapter compiles with permission-specific request handling, adapter enable intent, host discoverability result, paired-device enumeration, Classic/Dual filtering, bounded receiver registration, receiver teardown, discovery timeout radio cancellation and Activity callback forwarding. Android 13+ receiver registration is `RECEIVER_EXPORTED` to receive broadcasts from the privileged Bluetooth companion application. The Core/controller tests do not prove that an OEM Bluetooth stack delivers those broadcasts, displays its permission/pairing sheets as expected, or establishes a physical RFCOMM connection.

Exact-head CI for Phase16B commit `e0d3c48b9be6a07e7b2190d26868cc6ba9d2f0c7` passed **3/3 jobs** in [run 44750636857](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44750636857): Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android debug APK compile. No Android app launch, emulator/ADB, runtime permission UI, pairing prompt, physical Bluetooth, physical Wi-Fi peer, two-device session or gameplay test was run. Per user instruction, hardware/network acceptance remains deferred until after Phase 22; physical gameplay remains Phase 23.

## Phase 17-A - authoritative Co-op lifecycle regressions

- server/src/match-room/lifelink-death.integration.test.ts: derives READY and gameplay recovery states only from authoritative Co-op proofs; publisher handoff coverage asserts RECOVERING when a successor is elected and SUSPENDED when no publisher remains. It also rejects READY when a stale levelPublisher key references a removed/non-member player even when the term value matches.
- core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerReconnectLifecycleTest.java: coopRoomRecoveryStateCannotBeOverriddenByDelayedMatchStartOrSnapshotCallback; roomStateRejectsInconsistentCoopLifecycleCombinations.
- The existing real Durable Object SQLite suite in server/src/match-room/durable-object-sqlite.integration.do.mjs is part of acceptance for durable rollback, session/room lifecycle and eviction recovery; local result for this slice: 17/17 passed. This suite does not replace the focused state-projection tests above.
- Latest local results: backend build + 381 Vitest tests passed; real Workers Durable Object SQLite 17/17; Android test assembleDebug BUILD SUCCESSFUL with 58 Gradle tasks / 246 JVM tests / 0 failures / 0 errors / 0 skipped. Debug APK SHA-256: 34EF9C4A2660B03444CB3DF8B986008B05C58EC9C2909A1815EA23145BD14FFD.
- Exact-head CI for final SHA 63bba7e3505d6743983aef006ed09572253bd099 passed 3/3 jobs in [run 44765157649](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44765157649): Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android debug APK compile. Phase 17-A is accepted for implementation and automated validation; Phase 17-B remains NOT STARTED. Parent Phase 17 remains OPEN.
- The push unintentionally triggered deployment workflow [run 44765157842](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44765157842), which provisioned MAGD_JWT_SECRET and deployed Worker version a9653524-1f5e-4014-ac58-5aa324d93183. This deployment is not a live service smoke; no hosted room create/join/resume/failure or device gameplay test was run. Physical/network acceptance remains Phase 22/23.

## Phase 17-B automated acceptance matrix

| Area | Automated coverage | Device acceptance |
|---|---|---|
| Native life/Ankh | ALIVE/DEAD/SPECTATOR/LEFT classification, Ankh eligibility/consumption, invalid state handling | Deferred after Phase 22 |
| Gameplay rules | DEAD/SPECTATOR action rejection and pending-revival floor-transition guard | Deferred after Phase 22 |
| Publisher lifecycle | Publisher death, lobby owner/publisher alignment, current-term readiness, no false-ready handoff | Deferred after Phase 22 |
| Leave/reconnect | PLAYER_LEFT ordering, LEFT membership removal, reconnect only for retained membership | Deferred after Phase 22 |
| LAN handshake | SESSION is delivered before queued frames; a peer departure immediately after SESSION reaches all remaining guests | Deferred real-network acceptance after Phase 22 |
| Match completion | Exactly-once MATCH_END, terminal-state predicate, rollback on event persistence failure, persistence after DO eviction | Deferred after Phase 22 |


## Phase 18-B - competitive life, scoring, FOV and match resolution (local closeout, 2026-11-25)

| Test area | Automated coverage | Current local result | Remaining acceptance |
|---|---|---:|---|
| Pure competitive life/result policy | Deathmatch ALIVE->RESPAWNING and PvP ALIVE->SPECTATOR; duplicate/dead/healing transitions; native circular view radius; ten-kill limit; deterministic score tie-break; PvP survivor/draw | `competitive-life.test.ts`: 11/11 | Add property coverage if result-ordering policy expands |
| MatchRoom grant/scoring/result integration | Delegated lethal PvP authority result and replay; Mob retaliation lethal to attacker after SpiritArrow; publisher Mob-to-player lethal damage; direct Level-Publisher Mob ATTACK with lethal retaliation in Deathmatch/PvP; one-use respawn grant/private ownRespawnId and SPECTATOR/no grant; Poison/LifeLink environmental lethal transition; attacker-only defensive retaliation; simultaneous draw/one MATCH_END; REVIVE rollback/retry/replay and forged grant rejection; cross-ticket isolation; recipient FOV, hidden coordinate skip, deleted lethal-Mob event, from/to/transitionPos aliases, disconnected-session RESYNC/RECONNECT denial before Snapshot; terminal write rejection/cleanup rollback | `lifelink-death.integration.test.ts`: 122/122; combined policy + MatchRoom: 133/133; real DO SQLite: 28/28 | All eight `recordCompetitiveDeath()` source call sites mapped to focused tests in the Phase 18-B producer matrix. Static-map confidentiality explicitly deferred until after Phase 22; no secrecy claim |
| Android authoritative mode binding | Default-Co-op join to PvP/Deathmatch; lifecycle mode missing/unsupported/conflicting; MATCH_START drift; per-session reset; full native SNAPSHOT restore; nested matchResult; direct MATCH_END and EVENT_BATCH server-mode binding | MultiplayerReconnectLifecycleTest 26/26; NativeCombatRuntimeIntegrationTest 91/91; full Android 261/261 with zero failures/errors/skips | Requires exact-head CI after committing |
| Competitive FOV | Native circular radius + LOS on recipient snapshots/event fan-out; source/attacker/target/destination/from/to/transitionPos/collateral Mob/heap coordinates; confirmed lethal Mob after deletion; unknown living Mob fails closed; missing recipient origin; opaque hidden-event skip; current token plus connected=1; direct RECONNECT and real WebSocketPair RESYNC/RECONNECT reject disconnected sockets before snapshot creation; reconnect/replay recipient filters | Full backend 484/484; MatchRoom 122; Durable Object SQLite 28/28 | Dynamic/event/session disclosure audit complete for current producers; static tiles/transitions/visited state/native metadata/shared seed remain exposed until trusted per-room SPD simulation authority exists |
| Durable Object SQLite | Actual Workers runtime lifecycle, rollback, handoff and eviction; score tie-break/MATCH_END; environmental death; target-lock and four-client lethal-result races; authenticated REVIVE rollback/retry/replay/grant contention; post-end mutation rejection; terminal reservation cleanup; publisher disconnect/handoff/rebase/reconnect; two real clients prove token-current but connected=0 RESYNC and RECONNECT get SESSION_NOT_ACTIVE without full snapshot/grant disclosure | 28/28 | Dynamic event/session FOV audit covered locally; full static-map privacy requires trusted non-player simulation authority |
| Native SPD Headless generation | Original libGDX Headless runtime loads core assets, initializes SPD, creates a native 30x30 SewerLevel, generates transitions/Mobs, registers Hero/Mobs with Actor scheduler, and reproduces terrain/Mob roster from identical seed | 2/2 in isolated `:core:headlessTest` | Proves local original-engine generation/scheduler registration only; not yet a deployed trusted non-player multi-room simulation host |
| Android/native client | Native respawn orchestration, ACTION_ACCEPTED/EVENT_BATCH PLAYER_REVIVED, strict JSON REVIVE, native safe-cell selection, same-request retry/reject rollback, authoritative GameMode join/MATCH_START/SNAPSHOT/MATCH_END binding and unsupported/conflicting mode rejection | Gradle `test :core:headlessTest assembleDebug --rerun-tasks`: BUILD SUCCESSFUL, 60/60 tasks; 261 Core JVM + 2 Headless tests, 263 total across 25 XML reports; zero failures/errors/skips; Debug APK 35,268,168 bytes; SHA-256 `7143C1844E7748DD1491DEC2D5B527AD659D724DE0D15283F28924DF3DCFA443` | Rendered respawn and two-client/device acceptance remains Phase 23; Android instrumentation remains NO-SOURCE |

**Full local checks (2026-11-25):** backend TypeScript build PASS; npm test 484/484 across 9 files plus all six protocol/schema/routing/payload guards; MatchRoom integration 122/122; real Workers Durable Object SQLite 28/28, including disconnected-session RESYNC/RECONNECT denial, publisher handoff and lethal-match races. Android Gradle forced re-run: BUILD SUCCESSFUL, 60/60 tasks; 25 JUnit XML reports / 263 tests / zero failures / zero errors / zero skipped; Debug APK 35,268,168 bytes; SHA-256 `7143C1844E7748DD1491DEC2D5B527AD659D724DE0D15283F28924DF3DCFA443`. The closeout reran all three local groups: Backend build/Vitest, real Workers Durable Object SQLite/WebSocketPair and the forced Android/Headless Gradle build. Exact-head hosted Actions, production Worker smoke and physical-device run are not claimed. Trusted simulation/static-map secrecy is explicitly deferred until after Phase 22; see `PHASE18_B_TRUSTED_SIMULATION_GATE.md`.

**Disclosure limitation:** competitive snapshot filtering removes remote players/Mobs/dynamic objects outside native radius + LOS and suppresses event coordinates unless every known coordinate is visible. It does not hide static tiles, transitions, visitedPositions, mappedPositions, native metadata or the shared generation seed. The elected Level Publisher is a participating player who must receive the full native world for SPD AI/pathfinding/mutations and may hand off to another participant. Full fair fog-of-war is impossible under the current client-publisher trust model; a trusted non-player native SPD simulation authority is required. See PHASE18_B_MAP_CONFIDENTIALITY_ARCHITECTURE.md.

No live Worker/WebSocket smoke, app launch, emulator, ADB, LAN, Wi-Fi, Bluetooth or physical two-device match was run. Hardware/network acceptance remains Phase 23 by user direction.


## Phase 19-A - Survival fail-closed coverage

- server/src/match-room/mode-rules.test.ts: 11/11; proves Survival remains a known persisted mode but is excluded from playability, while current supported modes remain playable.
- server/src/match-room/durable-object-sqlite.integration.do.mjs: real Workers Durable Object SQLite/WebSocketPair suite 29/29; covers new-room rejection, legacy-room join/start and message rejection, authenticated PING, safe LEAVE and unchanged durable state for rejected messages.
- npm test: 9 Vitest files / 485 tests passed; all six protocol/schema/routing/payload guards passed. npm run build: PASS.
- Android/JVM command gradlew.bat test assembleDebug --no-daemon --rerun-tasks --console=plain: PASS; 24 JUnit XML reports, 262 tests, 0 failures/errors/skips; includes selectedSurvivalModeCannotCreateOrStartAnUnsupportedRoom. Debug APK generated (35,268,324 bytes; SHA-256 87528B25671EB241ED6AC9012D12AC728544DA7D6B8A0DB51336DB7FE04D058A).
- Native Headless affected class rerun separately: PASS, 2/2 using gradlew.bat :core:headlessTest --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeHeadlessGenerationIntegrationTest --no-daemon --console=plain. An earlier combined forced task-graph run had one same-seed terrain mismatch at cell 43 (expected 12, actual 4); the isolated full class rerun passed and no SPD source was modified. Cause of the combined-run mismatch remains unconfirmed.

## Phase 21-B UI completeness follow-up - 2026-11-26 (local acceptance)

- Tested code commit: db5daa76e6a6b2fa2750a37729c13573fd474d94; parent b9f6d4f9f335fb4648b0277d4944704b8950a028; local/unpushed.
- Command: gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel.
- Result: BUILD SUCCESSFUL; 58 actionable Gradle tasks (10 executed, 48 up-to-date); 30 Core JUnit XML reports / 300 tests / 0 failures / 0 errors / 0 skipped.
- Multiplayer resource parity: 181 EN keys / 181 AR keys; no duplicates or missing keys.
- Debug APK: 37,086,606 bytes; SHA-256 A230FA296BA40B85AFCF6E5014D63F8DD59EC213C5961917D672C4770FCD07F1.
- git diff --check passed before docs update. Protected Hero.java, Mob.java and WorldSnapshot.java are unchanged.
- Not performed for this revision: rendered UI on ADB, S9 install, emulator install, English/tablet/a11y pass, LAN peer connection, physical Bluetooth pairing, authoritative LAN/BT room or gameplay. ADB had no devices; the S9 connection timed out and AVD did not finish package-manager boot.

## Phase 21-B room-entry idempotency and UI/resource contract follow-up - 2026-11-26

- Code/test commit: `15a40b6265c703ab655026c8d290db0a4d2e2c2b` (local/unpushed; parent `3925b524c947a2b7391771227e10ec380295feaf`).
- `MultiplayerReconnectLifecycleTest`: pending CREATE rejects repeat CREATE and conflicting JOIN; pending JOIN rejects repeat JOIN and conflicting CREATE; the transport message count remains one in both cases.
- `MultiplayerResourceBundleContractTest`: 2 tests check duplicate/empty/missing EN/AR properties and references from multiplayer setup/transport/lobby/error sources. Both bundles have 181 unique matching keys.
- `MultiplayerScreenLayoutTest`: the existing centered and paired-role geometry cases now cover ten virtual widths from 135 through 1280.
- Focused lifecycle + resource contract: PASS. Resource contract rerun after cleanup: PASS.
- Full Gradle `test assembleDebug`: BUILD SUCCESSFUL; 58 actionable tasks (2 executed, 56 up-to-date); Core JUnit 31 XML reports / 302 tests / 0 failures / 0 errors / 0 skipped.
- Debug APK: 37,086,479 bytes; SHA-256 `334F01F021957A18B40DB56E8E17F77E50D51A5AEAEA9043898763345507518B`.
- No current-revision emulator/ADB rendering, device test, exact-head CI, live Worker smoke, LAN/Bluetooth pairing or physical multiplayer match is claimed. Phase 21-B and parent Phase 21 stay OPEN.

## 2026-11-30 — Internet lifecycle-v1 CREATE/JOIN acceptance follow-up

- `MultiplayerReconnectLifecycleTest`: correlated CREATE/JOIN ACK remains pending until authoritative ROOM_STATE confirms membership; ACK without ROOM_STATE expires as `ROOM_STATE_TIMEOUT`; an unrelated request ID cannot complete an operation; an ACK naming the wrong operation is rejected.
- `MultiplayerErrorMessagesTest`: maps room-state timeout and invalid/mismatched ACK conditions to the existing localized timeout/rejection messages and validates accepted CREATE/JOIN ACK payloads.
- `InternetTransportProtocolTest`: endpoint includes `?lifecycle=1`; request-target construction preserves the URL query.
- `MultiplayerSetupScene`: room-code dialog is opened in the current scene and is guarded against a destroyed scene or pending connection.
- Android Core full suite re-verification: 307 tests / 31 JUnit XML reports / 0 failures / 0 errors / 0 skipped.
- Backend test-only lifecycle integration coverage added: npm test passed 495 tests across 10 files plus six protocol/schema/routing/payload guards; npm run build passed. No backend production source was changed.
- Debug APK android/build/outputs/apk/debug/android-debug.apk: 37,160,695 bytes; SHA-256 7F06F3BDB9C99DBCFDE5931CDB2ADE42FE38BD6637197853B44ADF34C2D774A3; assembleDebug 46 tasks (5 executed, 41 up-to-date) passed.
- Local automated evidence only. No deployed Worker smoke/deploy, exact-head CI, emulator/ADB, rendered UI, LAN/Bluetooth, or physical two-device match is claimed.

### 2026-11-30 — Server room-entry lifecycle verification

- entrypoint.test.ts: verifies that the Worker routes the named room and forwards the same WebSocket Request with the lifecycle=1 query intact.
- lifelink-death.integration.test.ts: exercises the real MatchRoom.fetch() upgrade path; confirms lifecycle v1 is persisted and advertised in SESSION. Room-entry tests verify correlated CREATE_ROOM/JOIN_ROOM ACK ordering, authoritative ROOM_STATE membership/roster updates, and correlated ROOM_NOT_FOUND rejection.
- Full local acceptance after this coverage: Backend 495/495 across 10 files plus six protocol/schema/routing/payload guards; TypeScript build PASS. Android Core: 307 tests / 31 XML reports / no failures, errors or skips; Debug APK build PASS.
- Local results only; they do not replace deployed Worker smoke, exact-head CI, rendered UI/device acceptance, or a two-device match.

### 2026-11-30 - Phase 20-C room-code and lobby presentation
- Implementation commit: 44568df3419329776e3c7c636c4d71ace898074b (local/unpushed).

- RoomLobbyPresentationTest: 3 tests for supported server room states, player life-state mappings (including unknown future values) and owner Cancel eligibility in LOBBY/READY only.
- Focused command also passed MultiplayerResourceBundleContractTest, MultiplayerSetupSceneTest and MultiplayerLobbyBackActionTest.
- Full Android Core: 310 tests / 32 JUnit XML reports / 0 failures / 0 errors / 0 skipped.
- Android Debug APK: 35,304,581 bytes; SHA-256 7DF0ED3BBF48E7D240BB9AEE6FDCBBA06B4BE6E8886AC00055418021373EAC71; :android:assembleDebug --rerun-tasks PASS (46/46 actionable tasks executed).
- EN/AR resource contract: exact key parity, no duplicate/blank keys, and no missing UI resource references.
- Local automated/source-level results only; no actual keyboard/IME/clipboard rendering, landscape/tablet/accessibility presentation, live Worker or device gameplay is claimed.

## 2026-12-05 - Batch 10 Native MOVE actor movement-modifier fence

Focused command:

.gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.nativeMovePreflight* --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.remoteHeroFieldOfViewIsActorOwnedAndUsesItsOwnEyeOfNewt --no-daemon --console=plain --max-workers=1

Result: BUILD SUCCESSFUL; JUnit XML for NativeCombatRuntimeIntegrationTest selection: 6 tests / 0 failures / 0 errors / 0 skipped.

Full class command:

.gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest --no-daemon --console=plain --max-workers=1

Result: BUILD SUCCESSFUL; JUnit XML: 106 tests / 0 failures / 0 errors / 0 skipped. This is one Core test class, not the complete :core:test suite.

The added nativeMovePreflightRejectsUnjournaledMovementModifiers regression proves rejection of Vertigo, GreaterHaste and Freerunner movement effects, then verifies NONE after returning the actor to a neutral subclass/buff state. No gameplay move was executed. Gradle/JDK emitted the existing native-access and Gradle 10 deprecation warnings; neither prevented a successful build.

## 2026-12-05 - Native actor command mailbox standalone tests

- Command: gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeActorCommandMailboxTest --no-daemon --console=plain --max-workers=1.
- Result: BUILD SUCCESSFUL; NativeActorCommandMailboxTest JUnit XML: 6 tests / 0 failures / 0 errors / 0 skipped.
- The six tests cover exact RemoteHero identity selection, operation execution on the owner Actor thread, completion via the supplied render dispatcher, in-flight reservation through callback completion, non-owner thread rejection, capacity/duplicate rejection, close cancellation, operation-failure delivery, and render-dispatch rejection cleanup.
- This is not an Actor.process() or GameScene integration test, and it does not exercise movement or enable network gameplay.
## 2026-12-05 - Full Core test suite after Native MOVE/mailbox preparation

- Command: gradlew.bat :core:test --no-daemon --console=plain --max-workers=1.
- Result: BUILD SUCCESSFUL; 47 Core JUnit XML reports / 425 tests / 0 failures / 0 errors / 0 skipped.
- This run includes NativeActorCommandMailboxTest (6/6) and NativeCombatRuntimeIntegrationTest (105/105).
- Local JVM/Core verification only. It is not an Android APK build, emulator/device run, LAN pair test, or live Native gameplay acceptance.
### Android Debug packaging - 2026-12-05

- Command: set process-scoped ANDROID_HOME to C:\Users\Magd\AppData\Local\Android\Sdk, then run gradlew.bat :android:assembleDebug --no-daemon --console=plain --max-workers=1.
- Result: BUILD SUCCESSFUL; 46 actionable tasks (7 executed, 39 up-to-date).
- APK: android/build/outputs/apk/debug/android-debug.apk; 37,183,235 bytes; SHA-256 3B8A905F70FE887FCEC4A043DFCBEBB0EAB74F693237AEEED52F0791F361FE6D.
- Packaging and Java compilation passed. No install, emulator, ADB rendering, device, or multiplayer gameplay run is claimed.

## 2026-12-05 - Part 1: conditional Native actor render-completion wait

- Added NativeActorCommandMailbox.awaitRenderCompletion(RemoteHero), restricted to the owner Actor thread. It waits in a condition loop on the same monitor used by GameScene's periodic notifications and rejects a pending command that was not consumed.
- Added awaitRenderCompletionIgnoresPeriodicActorThreadNotifications. The regression holds the render completion callback, sends six monitor notifications, verifies the Actor thread does not resume, then releases the callback and verifies resumption occurs only after the in-flight reservation is released.
- Extended the non-owner-thread regression to cover awaitRenderCompletion. NativeActorCommandMailboxTest now declares seven tests in total (the earlier 6/6 record above predates this addition).
- Initial exact-head CI run 47524848555 on e3960daf27e11c154d5186dc54bfbcadf7da759b failed during :core:compileTestJava: the pending-command guard lambda did not catch the checked InterruptedException declared by awaitRenderCompletion. This was a test-source compilation issue; no runtime test executed in that run.
- Follow-up code/test/docs commit: `f06d015f982da399fe994849c9498315611b29fa`. Exact-head GitHub Actions run [47525041065](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47525041065) completed **SUCCESS** on that SHA: Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile all passed. The Android log confirms `:core:compileTestJava`, `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`; Gradle reported `BUILD SUCCESSFUL`, 61/61 actionable tasks. The workflow log did not emit a JUnit aggregate count; no count is claimed.
- Scope: conditional wait primitive only. No Actor.process/GameScene binding, no move execution, no scheduler time spend, no transaction journal/rollback, no event/sequence creation or delivery, and no ACTION/MOVE enablement.


## 2026-12-05 - Part 2: Native mailbox terminal completion failures

- Added a retained first-failure terminal state to NativeActorCommandMailbox. Render-dispatch rejection and render completion/cancellation callback exceptions now close the mailbox, clear pending commands, release the affected in-flight reservation as part of the failure transition, and wake the owner Actor thread.
- awaitRenderCompletion now checks terminalFailure before the in-flight predicate and throws NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE with the original failure as its cause. New submissions are rejected after the transition.
- Added dispatcherRejectionClosesMailboxAndFailsActorWait and completionCallbackFailureClosesMailboxAndFailsWaitingActor. The callback-failure regression also proves queued commands are cancelled and the mailbox remains closed.
- Existing operationFailureIsReturnedToCompletionWithoutEscapingActorThread remains deliberately non-terminal when the completion callback handles the operation error and returns normally; transaction rollback/acceptance is a later layer.
- Verification for this exact commit: pending exact-head GitHub Actions. Do not claim success before :core:compileTestJava, :core:test, :core:headlessTest and :android:assembleDebug pass.
- Scope: mailbox failure semantics only; no Actor.process/GameScene integration, Native move or scheduler mutation, rollback, event/sequence commit, recipient delivery or ACTION/MOVE enablement.


### Part 2 follow-up regression: suppress already-queued completions

- Added terminalFailureSkipsAlreadyQueuedCompletionCallbacks. It verifies a callback queued behind a failing completion is skipped after terminal failure, its in-flight slot is released, and its waiter observes the original terminal cause.
- NativeActorCommandMailboxTest now declares nine tests.
- This exact follow-up SHA's GitHub Actions result is pending; see the next checkpoint.


### Part 2 concurrency hardening: serialize callback admission

- Added a shared completionLock around the terminal-state check and each command completion callback. This closes the race where a terminal failure could be recorded from Actor Thread while another queued completion callback concurrently passed its preflight check.
- This follow-up keeps callback execution serialized and ensures callbacks queued after a terminal transition are skipped. No new @Test declaration was needed; the existing terminalFailureSkipsAlreadyQueuedCompletionCallbacks regression covers queued callback suppression.
- Commit 12320a33e8dfceefcaf7ac11a7d951f58dc87660 passed GitHub Actions run 47526124001 (all three jobs; see its exact-head verification entry). This additional lock hardening requires its own exact-head CI before acceptance.


### Part 2 exact-head verification closeout

- Code SHA: `3ddc7dccdbbb1c19948ce14e46bf4b1e64afe223`.
- GitHub Actions run [47526341006](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47526341006): **SUCCESS** for Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android debug APK compile.
- Android Gradle log: `:core:test`, `:core:headlessTest`, and `:android:assembleDebug` completed; `BUILD SUCCESSFUL`, 61 actionable tasks executed.
- NativeActorCommandMailboxTest contains nine @Test methods. The workflow did not print an aggregate JUnit XML count; no aggregate count is claimed.
- This closes part 2's mailbox failure semantics only. The Actor scheduler is not yet wired to the mailbox; stop-on-terminal behavior in Actor.process() is part 3.


## 2026-12-05 - Part 4 groundwork: Native mailbox stale-context callback fence

- Added an optional BooleanSupplier context guard to NativeActorCommandMailbox while preserving the
  existing constructors and default behavior.
- Guard checks run before a command starts and immediately before render completion/cancellation
  callbacks. A stale context invalidates the mailbox, clears pending/in-flight reservations, wakes
  waiters and suppresses callbacks rather than invoking old scene/session code.
- Added three tests: staleRenderCompletionIsDiscardedAndReleasesReservations,
  invalidContextPreventsPendingCommandFromStarting, and staleQueuedCancellationCallbackIsDiscarded.
- Focused command: gradlew.bat :core:test --tests
  com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeActorCommandMailboxTest
  --no-daemon --console=plain --max-workers=1.
- This is mailbox-layer groundwork only. GameScene must still inject exact scene identity plus
  sessionGeneration and invalidate the mailbox at the beginning of destroy(); that production
  wiring is coupled to part 3. No Native movement or multiplayer gameplay is enabled.


### Part 4 follow-up regression - context invalidation is not success

- Added a distinct contextInvalidated state. awaitRenderCompletion now fails with
  NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED after teardown instead of treating cleared in-flight
  state as successful completion.
- Added contextInvalidationWakesActorWaiterAsFailure; it proves invalidation wakes a blocked
  Actor waiter and suppresses the render completion that was already queued.
- NativeActorCommandMailboxTest now declares 13 tests. The new test is included in the existing
  focused command above; exact-head CI remains the acceptance signal.


## 2026-12-05 - Part 4 exact-head verification closeout

- Code/test/docs commit `9b27ff781980dd38e4df2158e17e12297f8bb6d6`:
  [GitHub Actions 47529873271](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47529873271)
  **SUCCESS** across Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android debug compile.
- Follow-up commit `97636d9bf7fdbab17e16ab389dcaba68b5773f2f`:
  [GitHub Actions 47530061486](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47530061486)
  **SUCCESS** across all three jobs.
- The latest Android log confirms `:core:test`, `:core:headlessTest`, and
  `:android:assembleDebug`, with `BUILD SUCCESSFUL` and 61 actionable tasks executed.
- NativeActorCommandMailboxTest declares 13 @Test methods. The CI log did not emit aggregate JUnit XML
  counts; no aggregate test total is claimed.
- Mailbox-level stale-context protection is verified. GameScene/session-generation injection and
  teardown wiring remain pending; no Native MOVE or ACTION acceptance is inferred.


## 2026-12-05 - Part 3: production Actor scheduler and GameScene mailbox binding

- Actor.process captures the mailbox bound to its owner thread, checks health before selecting
  actors, and consumes commands only for the exact selected RemoteHero after its normal act().
- RemoteHero.act() remains unchanged and spends exactly TICK. The scheduler preserves current and
  Actor.processing throughout the render completion wait, then yields to the render loop.
- GameScene creates the mailbox before starting the Actor thread. The guard captures exact
  GameScene identity, Level identity, sessionGeneration and teardown state. destroy() invalidates
  before waiting for Actor-thread termination.
- Terminal mailbox failures stop the real scheduler and block automatic restart in that scene;
  context invalidation stops the old scheduler without treating teardown as success.
- Added two real Actor.process regressions for render-completion gating and terminal-stop behavior.
- No production user/network command submitter, movement, rollback, event/sequence commit,
  recipient delivery or ACTION/MOVE enablement is introduced.
- Exact-head Core/Headless/Android CI is required before acceptance.


### Part 3 follow-up - lifecycle error classification

- Corrected awaitRenderCompletion() to report NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED for ordinary
  context invalidation; NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE remains reserved for infrastructure
  failures with a retained cause.
- Existing contextInvalidationWakesActorWaiterAsFailure covers the exact lifecycle error and ensures
  stale callbacks remain suppressed.


### Part 3 concurrency follow-up - atomic command admission versus invalidation

- Serialized runForActor pending-to-inFlight admission with invalidateContext() on completionLock.
- This linearizes start versus teardown: a command cannot cross from pending to execution after
  invalidation has won the lock; an already-admitted operation remains in-flight and its stale
  render callback is discarded.
- Existing stale-context regressions cover pending-command suppression and old callback rejection.


### Part 3 headless Actor.process test support

- Made Actor.process scene-switch preflight null-safe when no Game.instance exists in isolated
  Core tests. Runtime GameScene scheduling still uses Game.switchingScene() whenever the game
  singleton is present.
- Added thread-failure details to the two Actor.process integration-test wait assertions for
  actionable diagnostics if scheduler startup regresses.


## 2026-12-05 - Part 3/4 exact-head production scheduler verification

- Tested code SHA: `f1653321759a9034a83906753bb9d4c07568bbb4`.
- Exact-head GitHub Actions run
  [47534074057](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47534074057)
  completed **SUCCESS** across all jobs: Backend typecheck/tests, Durable Object SQLite
  rollback/eviction and Android debug APK compile.
- Android verification ran `:core:test`, `:core:headlessTest` and
  `:android:assembleDebug`; Gradle reported `BUILD SUCCESSFUL`, 61 actionable tasks.
- NativeActorCommandMailboxTest contains 15 @Test declarations. The workflow log did not print a
  JUnit aggregate count; no total is claimed.
- First scheduler test run exposed the missing Game singleton in headless Core tests; the latest
  code guards Game.switchingScene() when no Game.instance exists. Production GameScene behavior
  remains guarded by the actual scene-switch request.
- This is scheduler/mailbox infrastructure verification only. No actual multiplayer command
  submitter, movement, transaction rollback, event/sequence commit, recipient delivery or
  network gameplay was enabled.


## 2026-12-05 - Batch 11-A Native MOVE mutation journal primitive (foundation only)

- Added `NativeMoveMutationJournal`, confined to the constructing thread.
- `apply(label, mutation, restoration)` registers restoration before the forward mutation executes.
  `rollback()` runs all restorations in reverse order; any failed restoration latches
  ROLLBACK_FAILED and prevents commit. Closing an open journal rolls back; commit clears undo state.
- Added `NativeMoveMutationJournalTest` with eight focused cases:
  - reverse-order restoration of multiple state fields;
  - restoration remains registered when forward mutation changes state and throws;
  - close rolls back uncommitted state;
  - commit prevents close from undoing accepted local state;
  - every restoration is attempted after an earlier restoration fails;
  - rollback failure is sticky and cannot be committed/retried as clean;
  - wrong-thread access is rejected;
  - invalid journal entries are rejected before mutation.
- This is not an SPD snapshot or production executor. No Hero/Char/Level/Mob source is touched, no
  mutation caller is wired, NativeMoveStepPreflight remains read-only, commitMove remains default-null,
  and no event/sequence/recipient delivery or ACTION/MOVE enablement is added.
- Exact-head CI passed in run 47535116134 on e603f834a387a8a438270a78931b4dd76be2db75.


### Batch 11-A exact-head CI verification

- Code/test/docs SHA: `e603f834a387a8a438270a78931b4dd76be2db75`.
- GitHub Actions run
  [47535116134](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47535116134)
  completed **SUCCESS** for Backend typecheck/tests, Durable Object SQLite rollback/eviction and
  Android debug APK compile.
- Android ran `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`; Gradle reported
  `BUILD SUCCESSFUL`, 61 actionable tasks. No aggregate JUnit test count is claimed.
- NativeMoveMutationJournalTest declares eight @Test methods. This verifies only the generic
  thread-confined journal primitive; it does not prove complete rollback of SPD Native objects or
  enable a MOVE executor.


## 2026-12-05 - Batch 11-B groundwork: Native MOVE sprite-state preflight

- NativeMoveStepPreflight now rejects an absent/destroyed/detached sprite, a sprite linked to a
  different RemoteHero, and a sprite with an active movement tween.
- Added six NativeMoveStepPreflightTest cases for sprite lifecycle, ownership, movement and valid
  stationary scene attachment.
- The source audit records the other bounded-step side effects that a future before-image/adapter
  must account for: RemoteHero position, post-TICK cooldown, sprite tween/presentation and actor FOV.
- Movement audio and Hero.speed() presentation mutation must not occur before authoritative commit.
- This is a rejection/preflight layer only. No before-image or MOVE executor is wired.


### Batch 11-B follow-up - sprite rejection priority and test fixture

- Moved the sprite lifecycle check to the final preflight gate. Specific movement/environment
  rejection causes now retain priority; sprite-unavailable/moving is returned only after the
  Native step otherwise passes.
- Updated NativeCombatRuntimeIntegrationTest's two otherwise-valid RemoteHero fixtures to attach
  a live linked CharSprite in a Group. Unsafe-terrain/modifier/occupancy fixtures remain sprite-less
  and continue to assert their more specific rejection reasons.
- The production requirement is unchanged: no otherwise-valid Native MOVE may proceed without a
  live, stationary, correctly linked sprite attached to a Group.


### Batch 11-B headless fixture follow-up

- Delayed CharSprite attachment in nativeMovePreflightRejectsUnjournaledMovementModifiers until
  after Vertigo/GreaterHaste setup and cleanup. The live visual remains present for the final
  accepted-preflight assertion.
- This avoids invoking UI localized status text while the headless fixture is manipulating buffs;
  it does not change any runtime preflight behavior.


### Batch 11-B exact-head verification closeout

- Final code/test/docs head: `0beae62e177329b028d18daa119b44e683d9d20c`.
- GitHub Actions [47536526131](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47536526131)
  completed **SUCCESS** across Backend typecheck/tests, Durable Object SQLite rollback/eviction and
  Android debug APK compile.
- Android log confirms `:core:test`, `:core:headlessTest`, `:android:assembleDebug`,
  `BUILD SUCCESSFUL`, 61 actionable tasks. No aggregate JUnit test count is claimed.
- Native MOVE is still preflight-only, with no before-image capture/production executor/event/sequence/
  recipient delivery. ACTION/MOVE stay fail-closed.


## 2026-12-05 - Batch 11-B owner Actor-thread completion handoff (verified)

- NativeActorCommandMailbox now supports an optional Actor-thread continuation after the Render
  completion callback. In-flight remains held until awaitRenderCompletion runs that continuation
  on the exact owner Actor thread.
- Added tests for Render completion before Actor continuation, exact thread identity, reservation
  retention during finalization and terminal failure when the continuation throws.
- NativeActorCommandMailboxTest declares 17 @Test methods on the combined new head.
- Parent Sprite/preflight code SHA 0beae62e passed exact-head CI run 47536526131 (all jobs);
  docs-only pin c574524f records that checkpoint.
- Exact-head CI passed in run 47537048420 on cb7dd50476a31c0cf552e1951c5ead674d8882f3. No actual SPD movement, rollback capture,
  event/sequence commit or recipient delivery is implemented.


### Batch 11-B exact-head CI verification

- Implementation/test/docs SHA: `cb7dd50476a31c0cf552e1951c5ead674d8882f3`.
- GitHub Actions run
  [47537048420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47537048420)
  completed **SUCCESS** across Backend typecheck/tests, Durable Object SQLite rollback/eviction and
  Android debug APK compile.
- Android completed `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`; Gradle
  reported `BUILD SUCCESSFUL`, 61 actionable tasks.
- NativeActorCommandMailboxTest declares 17 @Test methods; the workflow did not print an aggregate
  JUnit count.
- The Render-to-Actor continuation and reservation lifetime are verified. This does not prove
  actual Native SPD rollback or authorize MOVE.


### Batch 11-B failure-path continuation regressions

- In-flight commands with Actor-thread continuations are retained through Render dispatch rejection,
  Render completion callback failure and scene/session context invalidation.
- Each failure is passed to the continuation on the exact owner Actor thread; the reservation is
  released only after the continuation returns.
- Added three NativeMoveMutationJournal-backed tests forcing each failure path and proving the
  before-image is restored before awaitRenderCompletion reports the error.
- Commands without continuations retain their prior fail-closed behavior. No Native MOVE caller,
  live SPD before-image, event/sequence commit or recipient delivery is introduced.


### Batch 11-B compile follow-up

- Restored markActorContinuationReady() after execute(); it records the first handoff failure,
  marks the optional owner-thread continuation ready, and notifies the Actor thread.
- The prior code commit did not compile because the replacement range removed this helper. The new
  exact-head CI must compile Core and run the three journal rollback regressions before acceptance.
- Removed a duplicate Javadoc marker introduced at the await/health-check boundary.


### Batch 11-B failure-path continuation exact-head closeout

- Final code/test SHA: `c9dcdb773e8b92e9bdf534cbae35e2c372331531`; exact-head GitHub Actions run
  [47538432077](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47538432077)
  completed **SUCCESS** across Backend typecheck/tests, Durable Object SQLite rollback/eviction
  and Android debug APK compile.
- Android executed `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`;
  `BUILD SUCCESSFUL`, 61 actionable tasks.
- NativeActorCommandMailboxTest declares 20 @Test methods. No aggregate JUnit test total is claimed.
- New NativeMoveMutationJournal-backed tests verify Actor-thread rollback after dispatcher rejection,
  Render callback failure and context invalidation. The mailbox keeps the continuation reservation
  until rollback/finalization returns.
- This does not implement a production Native SPD movement caller or complete Hero/Level/Sprite
  before-image. No MOVE/ACTION activation, event/sequence commit or recipient delivery is inferred.



## 2026-12-05 - Batch 11-C RemoteHero sprite ownership regression (verified)

- HeroSprite has an explicit Hero owner constructor; default construction remains bound to
  Dungeon.hero. Remote construction no longer temporarily steals the local Hero sprite pointer.
- Armor/animation setup uses the linked Hero's own tier and alive state.
- Remote sprite place/move/jump no longer pans Camera.main; only the local Hero sprite may pan-follow.
- CharSprite explicit-facing link supports deterministic remote visual creation without consuming
  the shared dungeon random stream.
- GameScene.refreshRemotePlayerSprites uses the owner constructor exactly once.
- Added `remoteHeroSpriteConstructionKeepsTheLocalHeroSpriteOwnedByTheLocalHero`.
- Exact-head CI passed in run 47541104933 on 7243facd00ed4a910e39b96de645cb028d90ec54; no Native MOVE executor enabled.

### Batch 11-C follow-up - headless camera initialization (verified)

- First run 47540705042 failed only the new sprite regression because Camera.main was null in Core
  headless tests; Gradle reported 454 tests completed, 1 failed.
- The test now uses a minimal zoom-only Camera and restores the original Camera.main in finally.
- Production camera/sprite code is unchanged by this follow-up. Exact-head CI passed in run 47541104933 on SHA 7243facd00ed4a910e39b96de645cb028d90ec54.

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

## 2026-12-05 - Batch 11-E automatic-search side-effect fence

- Added rejection coverage for missing/stale actor FOV, active Foresight, active TalismanOfForesight.Foresight and visible secret terrain.
- Focused NativeCombatRuntimeIntegrationTest report: 108 tests, 0 failures, 0 errors, 0 skipped. The latest full Core/Headless/Android build recorded in the preceding checkpoint predates the Talisman assertion and does not verify this final test-only addition.
- Native MOVE remains admission-only; no actor move, before-image, rollback execution, room event/sequence commit or peer delivery has been implemented. ACTION/MOVE and LAN Start remain fail-closed.

## 2026-12-05 - Batch 11-F Native MOVE freshness witness regressions

- Added bounded witness checks for actor position/scheduler/FOV/buff drift; secret and terrain drift; trap/plant/heap changes; Blob target-volume and backing-array changes; Sprite transform/presentation/parent drift; and wrong-thread access.
- Focused `NativeCombatRuntimeIntegrationTest`: 114 tests / 0 failures / 0 errors / 0 skipped. The two newest cases specifically verify plant/heap and Blob volume/backing-array mutation detection.
- The last complete full run predates those two latest tests: Core 460, Headless 2, Android Debug packaging passed. The subsequent full-build request was blocked by the tool security filter, so no aggregate result is claimed for the latest test sources.
- The witness is not a rollback snapshot or scheduler lease. No Native MOVE executor, rollback execution, event/sequence commit or peer delivery was enabled; `ACTION/MOVE` and LAN Start remain fail-closed.

## 2026-12-07 — asynchronous authority and commit lifecycle

| Test suite | New/verified coverage | Result |
|---|---|---|
| NativeActorCommandMailboxTest | Deferred CompletionStage holds RemoteHero reservation; overlapping command rejected; owner Actor continuation resumes only after Render-dispatched authority reply; timeout propagation; late reply after context invalidation suppressed. | 25/25 |
| NativeCombatRuntimeIntegrationTest | Prepared mutation reaches COMMITTED only after actor revalidation; explicit authority rejection rolls back without terminal close; malformed ACCEPTED receipt rolls back and terminally stops scheduler; authority timeout rolls back and terminally stops scheduler. | 128/128 |
| NativeMoveTransactionTest | Actual snapshot/receipt identity, run/level seed, depth, sequence, player location and status validation. | 18/18 |
| Full Core + Headless | All current project JVM and Headless tests. | 488/488 + 2/2 |

All focused tests above passed with forced Gradle task execution. MOVE remains disabled because the authority seam is not yet connected to the production LocalRoomAuthority/MessageRouter path.

## 2026-12-07 - Phase 21-C.1-C deferred asynchronous disconnect

LocalRoomAuthorityTest verifies synchronous disconnect fail-closed during an active room lease, immediate token revocation, queued CompletionStage completion, duplicate notification coalescing, wrong-thread release rejection, and room-state effects only after the exact lease is released on the game/render thread.
LANLocalRoomAuthorityPeerListenerTest was rerun after the peer disconnect and reject paths were changed to CompletionStage handling and GameThreadDispatcher re-entry.

Focused Unlazy G1: 201 tests, 0 failures, 0 errors, 0 skipped:
- LocalRoomAuthorityTest 22/22
- LANLocalRoomAuthorityPeerListenerTest 8/8
- NativeActorCommandMailboxTest 25/25
- NativeCombatRuntimeIntegrationTest 128/128
- NativeMoveTransactionTest 18/18

Full G2: Core 491/491, Headless 2/2, zero failures/errors/skips. Android Debug packaging succeeded. Local automation only; no two-device multiplayer gameplay proof is claimed.

## 2026-12-07 - Phase 21-C.1-C non-blocking handleAsync follow-up

Two LocalRoomAuthorityTest cases exercise handleAsync:
- A worker-originated room command returns before the queued game-thread task runs; the command is applied only when the supplied executor runs it on the game thread.
- An executor that invokes the task on the wrong thread and an executor that rejects dispatch both return explicit errors without mutating the room.

LANLocalRoomAuthorityPeerListener now consumes handleAsync for authenticated authority commands and re-enters GameThreadDispatcher for result delivery and callbacks. This is still room lifecycle/control ingress; unsupported gameplay ACTION frames remain rejected.

Focused Unlazy G1 after this addition: 203 tests / 0 failures / 0 errors / 0 skipped (LocalRoomAuthority 24, LAN peer listener 8, Mailbox 25, Combat 128, MoveTransaction 18).
Full G2 after this addition: Core 493/493, Headless 2/2, Android Debug build successful.

## 2026-12-07 - Phase 21-C.1-D lease-aware Actor/Render tests

- LocalRoomAuthorityTest.nativeMutationLeaseBindsOneExactAuthenticatedMoveEnvelopeAndRemoteHero: checks request/player/world/publisher identity and rejects a different RemoteHero object.
- LocalRoomAuthorityTest.nativeMutationLeaseQuarantinesRoomAfterNativeRollbackFailure: quarantine is Render/game-thread-only, revokes the Actor continuation token, refuses lease release and prevents a second room lease.
- NativeActorCommandMailboxTest.asyncRenderFinalizerRunsAfterActorContinuationBeforeReservationRelease: Actor finalization precedes Render cleanup, with the Actor slot still held throughout.
- NativeActorCommandMailboxTest.asyncRenderFinalizerReceivesActorContinuationFailureBeforeTerminalStop: Render finalizer receives the Actor failure before mailbox terminal stop.
- NativeActorCommandMailboxTest.pendingAsyncInvalidationRunsOnlyTheRenderResourceFinalizer: pending invalidation calls only the resource finalizer on Render, never operation/authority/gameplay callbacks.
- NativeCombatRuntimeIntegrationTest.authoritativeMoveRoomLeaseReleasesOnRenderOnlyAfterActorRollback: explicit authority rejection returns to Actor, rollback restores position and cooldown, then Render release reopens the room slot.
- NativeCombatRuntimeIntegrationTest.pendingAuthoritativeMoveInvalidationReleasesRoomLeaseWithoutStartingActorMutation: a never-started command does not mutate actor state and releases its resource from Render.
- Focused G1: 202 tests / 0 failures / 0 errors / 0 skipped across LocalRoomAuthority 26, Mailbox 28, Combat 130 and MoveTransaction 18.
- Full G2: Core 500/500, Headless 2/2, Android Debug BUILD SUCCESSFUL.
- These are JVM/runtime harness tests, not a two-device match or proof of production ingress. commitMove() remains default-null and ACTION/MOVE remain disabled.
