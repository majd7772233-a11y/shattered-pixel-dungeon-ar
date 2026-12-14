## Current continuation checkpoint - 2026-12-09 - Phase 21-C.1 Native MOVE integer parser hardening

- NativeMoveRequestParser now rejects decimal/exponent numeric tokens and accepts only bounded JSON long integer tokens. The prior double conversion could round a fractional floor seed such as 444.00000000000001 to 444.
- Added red/green parser regression for fractional floor seed, run seed and source position; NativeMoveRequestParserTest 8/8.
- Full Core 519/519 across 50 suites, zero failures/errors/skips; Android Debug assemble PASS. APK 35,456,795 bytes, SHA-256 F71A7F37DBBADBA01A101C4D3D3F3B5291364828F27295993B13C14752370C8E.
- Parser hardening only. 21-C.1, G5/G6 and the Integrity Hold operator plane remain open. No generic ACTION/MOVE enablement or real multiplayer/gameplay claim.

## Current continuation checkpoint - 2026-12-09 - Phase 21-C.1-O.3 (DESIGN-ONLY)

- Added INTEGRITY_OPERATOR_CREDENTIAL_LIFECYCLE.md defining one-use operator jti consumption and a global per-subject rate guard, independent of the room-local internal HMAC nonce.
- Proposed service-wide INTEGRITY_OPERATOR_GUARD binding is not implemented. No operator issuer or global guard/audit binding exists.
- Requires external immutable audit acknowledgement before room dispatch and before returning inspection diagnostics; strict JWT/JWKS parsing and key-revocation tests are still missing.
- Full Worker suite currently passes 521/521; this is only the existing baseline, not proof of the proposed guard.
- No runtime code/config changed. Integrity Hold remains active and the WebGPT task remains RUNNING/open.
## Current continuation checkpoint - 2026-12-09 - Phase 21-C.1-O.2 (DESIGN-ONLY)

- Added Integrity Hold Inspect Route Security Contract (INTEGRITY_OPERATOR_INSPECT_ROUTE_CONTRACT.md), including exact proposed Worker/DO routes and target-room binding inside HMAC.
- The internal signature must bind the same canonical roomCode used for MATCH_ROOM.idFromName(roomCode); per-DO nonce storage alone is not sufficient for cross-room replay resistance.
- Durable nonce consumption, bounded body reading, strict route dispatch, and separate JWT jti rate/audit policy are requirements only. No runtime implementation or route exists.
- Current baseline: helper tests 9/9 and TypeScript noEmit PASS. No nonce/replay or Worker/DO integration tests ran or exist.
- C.1-L Integrity Hold unchanged; no repair/clear route. WebGPT task remains RUNNING/open.
## Current continuation checkpoint - 2026-12-09 - Phase 21-C.1-O.1 (BLOCKED/PARTIAL)

- Worker/DO operator inspect route remains unconnected. WebGPT security checks blocked the attempt to add nonce/replay protection; no code or tests changed and no alternate editing path was used.
- The existing internal HMAC still lacks a nonce and persistent replay guard. Keep helpers unexposed. Integrity Hold remains active; no repair command exists.
## Current continuation checkpoint - 2026-12-09 - Phase 21-C.1-N operator-plane foundation (PARTIAL)

- Added an ES256/P-256 operator-token validation primitive and HMAC signing/verification for private Worker-to-Durable-Object requests. Six focused tests cover valid/invalid claims, signatures, key ambiguity, tampered bodies, route binding, and expired internal signatures.
- Added a read-only Integrity Hold inspection builder that emits marker/publisher/lifecycle metadata, reservation match status, receipt/event/snapshot digests, claim counts, and NO-GO reasons without returning session tokens or mutating room data.
- Added three helper-level inspection tests (3/3): valid hold with missing independent recovery controls, malformed marker, and absent marker; each proves NO_GO, repairCommitEnabled=false, and SELECT-only SQL. TypeScript compilation passes; full Worker suite passes 521/521 across 13 files plus all protocol/schema/routing/action validators.
- This is PARTIAL: WebGPT security filtering blocked Worker route integration; worker.ts and MatchRoom.fetch remain unchanged, and the new code is not reachable through an endpoint. No operator keys, HMAC secret or external audit sink are configured. No Durable Object route integration test or repair transaction exists.
- Keep the hold in place. Do not claim an active operator channel or repair capability.

## Current continuation checkpoint - 2026-12-09 - Phase 21-C.1-M audited Integrity Hold repair design

- Added the design-only [Publisher Handoff Integrity Hold Recovery Runbook](PUBLISHER_HANDOFF_INTEGRITY_REPAIR_RUNBOOK.md).
- The current Worker/Durable Object has no administrator role, operator route, repair command, supported storage export path, or application-level repair audit log. A Bearer token is a player reconnect credential, not administrative authorization.
- The only candidate in-place recovery is exact restoration of the original receipt and event from an independent immutable archive, then exact-owner handoff cancellation under two-person approval, CAS checks, and an atomic audit transaction. Otherwise the room remains quarantined.
- No unquarantine or runtime code change was performed. This phase designs the future procedure; it does not make a held room repairable or playable.
## Current continuation checkpoint - 2026-12-07 - COOP snapshot roster minimum corrected

- Enforced a minimum of two players (maximum four) in NativeMoveTransaction post-action snapshots, matching RoomAuthorityRules.COOP_DUNGEON.
- Added rejectsSinglePlayerSnapshotEvenWhenMoverIsPublisher; the sole player is both the expected publisher and the accepted mover, so the regression isolates the roster-size guard.
- Forced NativeMoveTransactionTest: 18/18. Full G2: Core 481/481, Headless 2/2, zero failures/errors/skips; Android Debug APK 37,205,955 bytes, SHA-256 C4C56EF0C44B7A00072585157447610B66D0EB9D5E6E1E73FBCD57FECBBACAD9.
- No production MOVE route exists: commitMove remains default-null and no receipt/event/sequence producer, complete rollback or all-peer delivery was connected. Keep ACTION/MOVE and LAN gameplay fail-closed.
## Current continuation checkpoint - 2026-12-07 - Native MOVE requires a complete post-action snapshot (contract only)

- Added an actual server SNAPSHOT message to NativeMoveTransaction.Commit; the legacy three-argument constructor fails closed without it.
- The SNAPSHOT must be server authored at the exact committed sequence, with bounded payload/correlation ID, expected run seed/depth and COOP_DUNGEON (the only mode currently supported by SPDNativeRoomAuthorityPort).
- Request now binds a separate expected floor seed. The nested Level depth/branch/floor seed must match; the complete Level JSON passes isCompleteNativeLevelSnapshot. The roster must contain 2-4 unique players, the mover must be ALIVE at the requested target and the publisher must be present.
- NativeMoveTransactionTest passes 17/17. Related mailbox/combat/authority tests pass 22/22, 124/124 and 19/19. Full G2: Core 480/480, Headless 2/2, zero failures/errors/skips; Android Debug APK 37,205,970 bytes, SHA-256 6C1E4BCADF888DB11CDAB73F0182CEA45C86DE879F191365460442DE7847A51F.
- This closes only a validation contract gap. No production MOVE caller, commitMove implementation, receipt/event/sequence producer, actual post-move snapshot capture, all-peer delivery, universal rollback or accepted sprite tween exists. Keep MOVE/UI and LAN gameplay fail-closed; no Worker/device/two-peer test or exact-head CI is claimed.
## Current continuation checkpoint - 2026-12-06 - Native MOVE Actor/Render/Actor bridge (rollback-only)

- Added a four-argument Actor.submitNativeActorCommand facade over the existing mailbox continuation feature.
- Added NativeMoveStepMailboxTransaction: exact owner Actor operation re-runs the narrow preflight and prepares the native neutral-floor step; Render sees only an immutable scalar PreparedResult; the Prepared handle and journal stay on Actor and are revalidated/rolled back in the owner continuation.
- The per-RemoteHero in-flight reservation is held across the complete Render/Actor continuation window and rejects a second command for the same actor. Rollback failure escalates to a terminal mailbox/scheduler failure.
- Targeted JVM checks passed: NativeActorCommandMailboxTest 22/22; all three matching NativeCombatRuntimeIntegrationTest bridge cases 3/3; zero failures/errors/skips. Full G2 passed: Core 474/474, Headless 2/2, zero failures/errors/skips; Android Debug APK 37,204,280 bytes, SHA-256 73C1A27A9AA502FDCC03142120825EA0D5BADF23A708703188DFEC9C81E7F8D0. See TEST_MATRIX.md and BUILD_TEST_AND_CI.md.
- This remains an isolated handoff/rollback harness, not a production MOVE route. MessageRouter does not call it; LocalRoomAuthority.commitMove is still default-null and the production SPD adapter has no override. No receipt, complete post-world snapshot, sequence/event, all-peer delivery or accepted sprite tween exists. MOVE/UI and LAN gameplay remain fail-closed; no device/two-peer test or exact-head CI is claimed.
## Current continuation checkpoint - 2026-12-05 - Batch 11-F: bounded Native MOVE state witness

- Base: branch `multiplayer-framework-core-14118577486727081892`, HEAD `ccf2f9bde93458a3172ad2ef3e84e1250d012829`.
- Batch 11-E preflight rejects missing/stale actor FOV, active Foresight/Talisman Foresight, and visible secret cells to keep automatic `Hero.search(false)` side effects outside the admitted candidate slice.
- Batch 11-F adds `NativeMoveStepStateWitness`, a bounded freshness detector rather than a rollback snapshot. It detects actor/scheduler/FOV/buff changes, level/cell/visibility drift, occupancy and target interaction changes, Blob target-volume/array drift, and public Sprite linkage/lifecycle/transform/presentation changes.
- It does not restore state, capture private animation/PosTweener or arbitrary world state, acquire a scheduler lease, or prevent cross-thread races. Capture and validation require the same serialized owner thread with exclusive mutation access.
- Focused `NativeCombatRuntimeIntegrationTest`: 114/114, zero failures/errors/skips, including plant, heap and Blob drift regressions.
- Last complete full build before those two latest tests: Core 460, Headless 2, Android Debug build passed. APK: 37,194,635 bytes; SHA-256 `762FF6C47C9865D012DCF545AE6652C959EA357CE227745054687F76909FA3A5`. The next aggregate build was blocked by the tool security filter and was not retried through another route.
- No commit, push, or 11-E/11-F exact-head CI yet. No Native MOVE executor, rollback execution, event/sequence commit, or all-peer delivery exists; `ACTION/MOVE` and LAN Start remain fail-closed. No device/two-peer test is claimed.
- Protected untracked paths remain untouched. WebGPT task remains RUNNING/open.

## Current continuation checkpoint - 2026-12-05 - Native MOVE rollback-journal primitive (foundation only; no executor)

- Batch 11-A introduces a thread-confined journal that registers a complete restoration before each
  Native mutation, rolls back in reverse order, attempts every restoration and latches
  ROLLBACK_FAILED rather than claiming recovery if any restoration fails.
- Eight focused tests cover partial forward failure, reverse restoration, commit/close semantics,
  failed compensations and thread confinement.
- This is not yet a real SPD rollback baseline: no Native source object is captured and there is no
  production caller. Native MOVE preflight stays read-only, commitMove stays default-null, and raw
  ACTION / MOVE / LAN gameplay remain disabled.
- Exact-head CI run [47535116134](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47535116134)
  passed 3/3 jobs on `e603f834a387a8a438270a78931b4dd76be2db75`. Android completed
  `:core:test`, `:core:headlessTest`, and `:android:assembleDebug` with Gradle
  `BUILD SUCCESSFUL` (61 actionable tasks).

## Current continuation checkpoint - 2026-12-05 - Native MOVE movement-modifier fence; no executor

- Batch 10 is based on code HEAD bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445. It extends NativeMoveStepPreflight to reject active Vertigo, active GreaterHaste and FREERUNNER subclass moves until those actor-state mutations are represented in a tested rollback journal.
- Vertigo may redirect the cell selected by the legacy Char.move path; GreaterHaste is consumed by Hero.getCloser; Freerunner gains Momentum there. The preflight does not allow those effects to be silently skipped or mutated without capture.
- Focused preflight/FOV selection passes 6/6; full NativeCombatRuntimeIntegrationTest passes 105/105, with zero failures/errors/skips. See TEST_MATRIX.md.
- This is still read-only. No Native move, occupancy, scheduler action, rollback, event/sequence production or delivery exists. SPDNativeRoomAuthorityPort still inherits commitMove's null default; LocalRoomAuthority still rejects ACTION. Keep RemoteHero.act passive and LAN Start/gameplay disabled.
- The next gate is a mutation journal with forced-failure rollback tests, not action-handler wiring.
# Multiplayer Engineering Documentation

## Current continuation checkpoint - 2026-12-04 - actor-owned RemoteHero FOV and Native MOVE preflight; no move execution

- Batch 9 started at 03bdd47bb6dc668618767e441f8c171227448f3e on branch multiplayer-framework-core-14118577486727081892. Implementation/test/docs commit: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 (local only).
- RemoteHero.refreshNativeFieldOfView() calculates a private actor FOV array through Level.updateFieldOfView. It does not alias or mutate Level.heroFOV, run Hero.act(), call Dungeon.observe() or update UI. Invoke it only on the game/render thread for an authenticated RemoteHero bound to the active level.
- EyeOfNewt.visionRangeMultiplier(Hero) resolves from the supplied Hero's inventory; Level.updateFieldOfView passes the Hero being observed. MindVision/heroMindFov remain local-Hero-only; existing Item.buffedLvl Degrade handling still reads Dungeon.hero.
- NativeMoveStepPreflight is read-only and allows only one adjacent visible EMPTY/EMPTY_SP step from a registered/live/unrooted/unparalyzed RemoteHero. It rejects all other terrain and targets with other actors, traps, plants, heaps or active Blob effects. Its FOV check uses a per-evaluation scratch array and does not mutate RemoteHero.fieldOfView.
- Focused five-test selection passes 5/5; full NativeCombatRuntimeIntegrationTest passes 104/104, zero failures/errors/skips. See TEST_MATRIX.md for commands and test reports.
- Preflight does not move, tick the scheduler, invoke occupyCell, mutate the world, commit sequence/events, roll back or deliver anything. No producer or action handler calls it. Keep raw ACTION and LAN Start/gameplay disabled.

## Current continuation checkpoint - 2026-12-04 - Native MOVE commit contract scaffold; executor still fail-closed

- Batch 8 started at 4d742cb147920a89a3c325f8951ebba53430e3c9 on branch multiplayer-framework-core-14118577486727081892. Implementation/test/docs commit: d021e53eb1471fb61e1170d4aef3ffd9d833449f (local only; no push/PR/merge/deploy).
- NativeMoveTransaction.java adds a request/result validator for the initial one-event PLAYER_MOVED contract. It checks player/request identity, from/to positions, next sequence, complete snapshot, unchanged seed/depth/branch/publisher term, publisher readiness, no pending transition, a correlated SERVER ACTION_ACCEPTED and exactly one matching SERVER EVENT_BATCH event.
- NativeRoomAuthorityPort.commitMove(Request) is only a default fail-closed seam returning null. SPDNativeRoomAuthorityPort has no executor override. LocalRoomAuthority command admission is unchanged; ACTION, LEVEL_DATA and LEVEL_READY remain excluded.
- NativeMoveTransactionTest validates the success-shaped envelope and rejection cases, including the default null port. The combined focused tests are documented in TEST_MATRIX.md.
- This does not execute Native SPD movement and does not implement actor FOV, side-effect fencing, rollback, event production or peer delivery. It is not positive MOVE acceptance. Keep RemoteHero.act passive, raw ACTION rejected and LAN Start/gameplay disabled.

## Current continuation checkpoint - 2026-12-04 - Native MOVE actor-context audit; no action commit

- Audit code baseline: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850; docs baseline at audit start: 089cba91a30d4c835304d6cc212769dc8f7dcc57. Batch 7 docs commit: 9c648c2f6b37adb8dfebf740ddbd72330d76369f. No source code changed.
- The current Hero.act movement publisher is local-only: it captures and publishes a move only when this == Dungeon.hero, after SPD has already moved that Hero. It sends MOVE and then a full LEVEL_DATA snapshot through the Internet legacy gameplay transport gate; this is not a host-side RemoteHero executor and is not available to LAN.
- RemoteHero.act intentionally remains passive. Hero.getCloser uses the supplied actor for Native path finding but is private and requires a per-actor fieldOfView that RemoteHero never initializes. Its pit path uses static Chasm.jumpConfirmed/heroFall state tied to Dungeon.hero; post-step search(false) also depends on fieldOfView and mutates shared discovery state.
- Level.occupyCell hard-presses cells for every Hero. Some traps preserve Hero identity, but trap coverage is partial. Plant.trigger still applies Nature's Aid to Dungeon.hero; Earthroot Warden and Fadeleaf contain local-Hero/shared-scene behavior. HighGrass, search, terrain and loot effects also mutate the shared world.
- LocalRoomAuthority allows lifecycle commands only. ACTION/LEVEL_DATA remain excluded; NativeRoomAuthorityPort has no commitAction method. MessageRouter EVENT_BATCH is a consumer, not a producer.
- Focused guard: LocalRoomAuthorityTest 19/19, 0 failures/errors/skips, including authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames. This proves the refusal boundary remains active; it is not Native MOVE acceptance.
- Do not call Hero.act/getCloser on RemoteHero, swap Dungeon.hero, or enable raw ACTION. A valid implementation needs actor-scoped Native execution/FOV, fail-closed hazard admission, complete rollback, contiguous event creation, and correlated receipt plus recipient-bound EVENT_BATCH delivery to every peer. Keep LAN Start/gameplay disabled until that entire transaction is tested. No device/two-peer LAN or exact-head CI was run.

## Current continuation checkpoint - 2026-12-04 - protocol enum parity and explicit routing restored; Native gameplay still gated

- Implementation/test commit: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850. Documentation checkpoint: e972469829b60a431454157737e999b7e7944629 (local only). Previous Door close test: 3104ab89eeb2a336becf50e7b35b5ea5fc76a3f9; Door/Chasm docs: 56b89858e3f8c18600d2417603a077a60b8f21ba.
- protocol/schema.json now matches all 31 Java MessageType values in order and retains all 23 action values. The five ROOM_AUTH_* transport/authentication values plus HERO_SELECT are classified as known non-inbound Worker messages; they are not added to Worker inbound handling.
- Android MessageRouter explicitly treats all six as control/client-side envelopes that do not reach RemotePlayerActionReceiver or trigger an unnecessary gameplay resync. MultiplayerManager/local LAN listener handles the relevant authentication envelopes before this generic router.
- Full server npm test passes: six static contract guards and 11 Vitest files / 509 tests / 0 failures. Phase 10 routing: 12 Worker inbound types, 19 known non-inbound types, 23 action branches and 31 explicit Android route decisions.
- Full Core: 45 reports / 402 tests / 0 failures/errors/skips; NativeCombatRuntimeIntegrationTest 99/99. Android Debug build PASS; APK 37,177,235 bytes, SHA-256 09CA4F4ED3B51147419E020E67BCC878990BA2E2B97C833CB7701579C3524A08; v1/v2 verified; Debug cert SHA-256 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1. No local.properties was created.
- This restores schema and routing checks, not multiplayer gameplay. HERO_SELECT remains unsupported by Worker, raw ACTION is rejected, Native MOVE remains unimplemented and LAN Start/gameplay stays disabled. No emulator/device/two-peer LAN or exact-head CI was run.

## Current continuation checkpoint - 2026-12-04 - Door and Chasm shared-world boundary; Native gameplay still gated

- Branch multiplayer-framework-core-14118577486727081892. Door closure regression commit 3104ab89eeb2a336becf50e7b35b5ea5fc76a3f9; docs checkpoint 56b89858e3f8c18600d2417603a077a60b8f21ba (local only); actor-aware trap commits 52c48936440b586bd140b4c42f2572993e74cc6f and e43c9c921b97a99c588a9cb96926351bdbc0c6d9.
- Door is a shared tile mutation. Server movement validation accepts opening at MOVE target (DOOR 5 -> OPEN_DOOR 6) and closing at MOVE source (OPEN_DOOR 6 -> DOOR 5), validates native terrain flags and rejects unrelated map edits. Remote PLAYER_MOVED reconciliation does not re-run occupancy; the publisher snapshot syncs the door tile.
- Chasm FALL is a shared room transition. Server validates trusted intent and safe landing, then waits for all connected living players to be ready before committing the depth and player states. This is not individual RemoteHero falling: Chasm/InterlevelScene still operate on local Dungeon.hero.
- Door open + close + Chasm safe landing tests pass 3/3. At this audit point npm test had exposed missing protocol enum values; Batch 6 above corrected schema and routing parity. Full npm test now passes all static guards and 11 Vitest files / 509 tests.
- No Door/Chasm source change was required. Keep remote pit fall unsupported, raw ACTION rejected and LAN Start/gameplay disabled. No device/two-peer LAN or exact-head CI.

## Current continuation checkpoint - 2026-12-04 - actor-aware trap activation; Native gameplay still gated

- Branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892; implementation/test/docs commit 52c48936440b586bd140b4c42f2572993e74cc6f (local only).
- Trap.trigger(Hero) now preserves the Hero that caused cell activation; legacy trigger() still uses Dungeon.hero. The default actor hook falls back to the original activation method.
- Cell entry, delayed TimeFreeze and TimeBubble presses, CursingTrap, GuardianTrap and PitfallTrap now preserve the activating Hero for their opted-in effects. GeyserTrap treats any Hero as a Hero for safe knockback; GrimTrap's 90%-HT cap applies to all Heroes while game-over handling remains host-only.
- Regressions cover remote trap actor identity, old direct cell-press fallback and RemoteHero delayed-pit ownership. Full Core: 402 tests / 45 XML / 0 failures/errors/skips. Android Debug build PASS; APK 37,177,136 bytes, SHA-256 4F8CB84DDB7805AE8C257E6099A1BE6697C2A83BE59415450F1BDA40108CB355; v1/v2 verified.
- Not every trap is actor-scoped: DisarmingTrap reads global quickslot state; WarpingTrap uses Dungeon.hero and shared map exploration; projectile/rockfall/explosive traps retain host-only game-over behavior. Door and Chasm remain shared-world/host operations. Remote delayed pitfall ownership does not support remote floor transitions.
- No device/two-peer LAN or exact-head CI test. Keep raw ACTION rejected and LAN Start/gameplay disabled. See LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md.

## Current continuation checkpoint - 2026-12-04 - boss-level occupancy guards audited; Native gameplay still gated

- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892; audit base HEAD b93161c9865a53da2834136dcad943d6486a2955. Documentation-only; no Java source/tests changed, no push or deploy.
- All five Level subclass occupyCell(Char) overrides were inspected. CavesBossLevel, CityBossLevel, HallsBossLevel and PrisonBossLevel require exact local Dungeon.hero identity before boss seal/progression; PrisonLevel applies the same rule to Wandmaker quest music.
- The existing guards correctly prevent RemoteHero from directly starting these host-specific scene/encounter effects. Do not widen to instanceof Hero: CityBossLevel.seal() and PrisonBossLevel.progress() read/mutate Dungeon.hero, scene and camera state.
- This is a source/callsite audit, not a boss-level runtime test. Existing base occupancy tests do not prove boss encounter generation or progression. Shared effects still need an authority/event transaction.
- Base chasm/fall remains unsupported for RemoteHero; selected trap-delay and Rejuvenating Steps effects use actor context, but the overall occupancy pipeline is not a complete Native movement transaction. Keep raw ACTION rejected and LAN Start/gameplay unavailable.
- Follow-on actor-context work now carries the activating Hero through explicitly opted-in trap effects; remaining global trap effects and Door/Chasm still need a shared-world actor/event contract before Native MOVE.

## Current continuation checkpoint - 2026-12-04 - delayed pitfall victim type guard; remote floor fall still gated

- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892; parent checkpoint 753813ceaeb2da2450d867f212afda9506ebdf2a.
- Implementation/test commit: 6b52fb663461bdd7b4626757fe4d9f8f4a61a108 (local only; no push).
- Permanent-documentation/checkpoint commit: 5828a900502afba90382a82392c6510148aa5217 (local only).
- PitfallTrap.DelayedPit now preserves the local Hero's Native room-wide fall, preserves Chasm.mobFall for Mob actors, and does not cast a RemoteHero/non-local Hero to Mob. Unsupported remote falls are intentionally left in place; this prevents a crash but does not implement per-player floor transition.
- PitfallTrapTest: 3/3 pass. Full Core: 399 tests / 45 JUnit XML / 0 failures/errors/skips. Android Debug build PASS; APK 37176931 bytes, SHA-256 99F0EBF112823FB58333E33EA3AD1B78EBFB48B13E69E1C3D348B7AB1CE53F2A; v1/v2 verified.
- Level/Chasm/InterlevelScene floor transitions remain Dungeon.hero-bound; Hero.act()/dispatcher remain singleton-bound. Keep raw ACTION rejected and LAN Start/gameplay unavailable.
- No emulator/ADB, physical-device, Wi-Fi/two-device or exact-head CI acceptance was run. Batch 4 remains PARTIAL/OPEN.

## Current continuation checkpoint - 2026-12-04 - actor-owned Rejuvenating Steps foundation; Native gameplay still gated

- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892; parent checkpoint 36c37e28e253d65a0e394ccbcfaa4e3ed530ff55. Source/test/docs changes for this slice are local only.
- Implementation/test/permanent-documents commit: a9be7bfa17d7bb6e26cb4959fe4114e709d07ca5 (local only; no push).
- Level.occupyCell(Char) and Talent.RejuvenatingStepsCooldown.iconFadePercent() now resolve Rejuvenating Steps ownership, talent points, cooldown and icon projection from the actual Hero, including a RemoteHero. Native HighGrass.trample() and shared floor-lock Regeneration.regenOn() are preserved.
- Regressions cover a two-point Remote Huntress (furrow count 1, cooldown 5, icon fade 1, own Buffs), and prove a RemoteHero without the talent cannot borrow the host's talent. NativeCombatRuntimeIntegrationTest has 97 declarations.
- Full Core: 396 tests / 44 JUnit reports / 0 failures/errors/skips. Android Debug build PASS; APK 37176619 bytes, SHA-256 86C591DE5E78B4716AC5997BEE4416D94324CCECA1D2B0BC0DBADC09897DD464, v1/v2 verified.
- This is not Native movement execution. Base Chasm/fall remains unsupported for RemoteHero; boss-level occupancy guards have since been source-audited and remain host-only, while their shared encounter effects still lack an actor-scoped authority transaction. Hero.act()/dispatcher still use Dungeon.hero; no authority action commit, rollback or EVENT_BATCH producer exists. Keep raw ACTION rejected and LAN Start/gameplay unavailable.
- No emulator/ADB, physical-device, Wi-Fi/two-device or exact-head CI acceptance was run. Batch 4 remains PARTIAL/OPEN. See LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md.

## Current continuation checkpoint - 2026-12-04 - partial actor-scoped floor-cell context; Native gameplay still gated

- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892; source parent e836a7183a92427a1a20c6cc93e34b16c526aa0d. Changes are local only; no push, PR, merge or deploy.
- Implementation/test/permanent-documents commit: 8655dd1782801abaee8aacc47fdb1962c97d5581 (local only; no push).
- Level.occupyCell(Char) now passes a Hero occupant into the private pressCell overload. Time Bubble / Time Freeze are resolved from that Hero; public direct cell presses and non-Hero occupancy preserve local-Hero behavior. Remote Hero trap activation cannot interrupt the local Hero.
- Focused tests cover RemoteHero/local TimeBubble separation, local Hero non-interruption, and unchanged Mob behavior. Full Core: 394 tests / 44 JUnit reports / 0 failures/errors/skips. Android Debug build PASS; APK 37,176,833 bytes, SHA-256 02CBECEAA2EBECF0EDA207B21A1DF154B348E91502D2BD04E51B40EEE611DF53; v1/v2 signatures verified.
- This is not Native movement execution: Hero.act() and dispatcher remain Dungeon.hero-bound; remaining Level/chasm/fall/subclass effects still need actor-context audit; no authority action commit or EVENT_BATCH producer exists. Keep raw ACTION rejected and LAN Start/gameplay unavailable.
- No emulator/ADB, physical-device, Wi-Fi/two-device or exact-head CI acceptance was run. Batch 4 remains PARTIAL/OPEN. Detailed contract: LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md.

## Current continuation checkpoint - 2026-12-03 - lobby resume committed; Native gameplay execution gate open

- Repository: `majd7772233-a11y/shattered-pixel-dungeon-ar`; branch: `multiplayer-framework-core-14118577486727081892`. Current code parent `487ba2f7b2814e602b161ee463f73c6097abe0a5`; lobby-only resume implementation `f9cdd81dbed262cc604f4baa6c18bbe734c3649e`; continuation checkpoint `47a398e58d19be9ace4e264b9baa910a36080d82`; Native gameplay audit/gate docs `cd662edd9e07a6c9ccb443bed96d769e938e336f`. These are local commits; no push, PR, merge or deploy.
- Production LAN host/guest wiring now exists: Setup installs the local host authority before TCP server start; host connection activates Native seed/command-port/room creation; Guest Setup parses `LanRoomInvitation`; `WndMultiplayerLobby` copies a one-use invitation with host addresses and authority ticket. The 2026-12-01 checkpoint below is historical and its ?no SetupScene/invite wiring? statement is superseded.
- Authenticated lobby and guest Native Hero bootstrap are implemented. Lobby-only reconnect uses a fresh challenge and HMAC bound to stable player identity, with one-active-session enforcement, 24-hour disconnected token expiry, 60-second previous-token grace and secret zeroization. Guest token and authority hashes are process-memory only; app/host restart and in-match resume are unsupported.
- Full Core verification: 392 tests / 44 JUnit reports / 0 failures/errors/skips; `:core:test :android:assembleDebug` BUILD SUCCESSFUL. Debug APK: 37,176,808 bytes; SHA-256 `B8FD17EEB6EA989297BEC254692CC9209ABB0E46468FCA6ACD6C464F2B53A272`; APK v1/v2 signatures verified. No ADB/emulator/Wi-Fi/two-device acceptance was run.
- **Gameplay remains disabled:** `Hero.act()` and `MultiplayerActionDispatcher` use the singleton `Dungeon.hero`; `RemoteHero.act()` is passive. There is no actor-scoped Native action executor or production `NativeRoomAuthorityPort` action commit / EVENT_BATCH producer. `MessageRouter` already has the strict ordered/rollback EVENT_BATCH consumer. Preserve the LAN gameplay-unavailable/Start gate until the full Native producer path and tests pass. See `LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md`.

## Historical checkpoint - 2026-12-01 - Batch 4 Native SPD adapter slice (superseded by 2026-12-03 audit)

- Parent HEAD at this slice start: `bda3d98649fbbc7559bafeede0b84fcdccf53421` on `multiplayer-framework-core-14118577486727081892`. Batch 3 remains committed locally; the current Native adapter work is local/unpushed with no PR, merge or deployment.
- Current local Native adapter commit: `489a2847e` (`Implement fail-closed SPD room authority adapter`); branch is ahead 36 and remains unpushed.
- Introduces the common command-port seam and local in-process room authority, connection-bound invite/HMAC proofs, bounded requestId replay receipts, native-commit contracts for leave/publisher handoff, a shared Java/Worker policy fixture and unified typed authority routing.
- Verification: Core 329/329 (35 JUnit XML; 0 failures/errors/skips); Worker 508/508 across 11 Vitest files plus six validators; TypeScript build PASS; Android Debug APK build PASS. APK 37,132,969 bytes; SHA-256 `08D9C9A250472C128D23817755A95E2D2700F2A165A8D685D5BA5139EB4549CE`.
- Batch 4 partial: LAN TCP now exposes a host-generated peer connection ID, typed host-side peer lifecycle callbacks and direct delivery by that host-generated connection ID. Manager no longer promotes a LAN SESSION handshake to room membership. The in-process authority now accepts only a strict seed/sequence-zero pre-world lobby state for create/join; READY and MATCH_START remain blocked until a complete Native snapshot exists. Survival creation is deferred until an initial world exists. ROOM_STATE now supplies the authoritative seed when SESSION omitted it, while seed conflicts fail closed.
- Latest forced Core rerun after the Native adapter and final regression test: **343/343 tests** across 36 JUnit XML reports; 0 failures/errors/skips. `SPDNativeRoomAuthorityPortTest` is 4/4; `MultiplayerReconnectLifecycleTest` is 38/38, including the connected-Host-only seed gate and the retained Bluetooth transport-state test.
- Android build verification after the Native adapter: `:android:assembleDebug` PASS (46 tasks: 5 executed, 41 up-to-date). APK size 37,141,703 bytes; SHA-256 `772AA5752B3B3942815D28A7A690DDEB7775FE47DDDFF83D4A8A90A9B5EBF737`. Build only; no install or device runtime test.
- Added `SPDNativeRoomAuthorityPort` backed by live SPD Dungeon/Level/Hero state, render-thread identity and validated full snapshots. It currently admits only `COOP_DUNGEON`; READY/START require genuine native Hero instances. It fails closed for in-match leave and publisher handoff. Critical boundary: no SetupScene/Manager local-authority installation, no host seed helper callsite, no invitation exchange or socket HMAC envelope, no connection-to-Session mapping/Delivery sink, no remote-Hero materialization and no local gameplay sequence route. LAN/Bluetooth remain transport probes, not playable multiplayer. See `LAN_TRANSPORT_PEER_BOUNDARY.md` and `LOCAL_ROOM_AUTHORITY_FOUNDATION.md`.
- No exact-head CI, emulator/ADB, physical-device, live Worker or deployment evidence is claimed. Phases 15/16/20/21/22 remain open; Phase 23 remains user-led. Full design and evidence: `LOCAL_ROOM_AUTHORITY_FOUNDATION.md`. Keep WebGPT task `214b5ac4-d6a7-46b4-b46c-40bdc45328fe` RUNNING/open.

## Current continuation checkpoint - 2026-11-30 - Phase 20-C room-code and lobby UX

- Repository/branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892; Batch 2 parent: 8cd4b829e; implementation commit: 44568df3419329776e3c7c636c4d71ace898074b (local/unpushed); no push or deployment.
- Join room-code dialog preserves invalid input and starts JOIN_ROOM directly for valid confirmation. Existing WndTextInput clipboard-paste controls are reused.
- Lobby waits for authoritative membership before displaying server-selected mode or roster. It then presents room status, capacity, owner, readiness, member life/connection state and sync waits. Ready/Start/Cancel/Leave respect roles, pending operations, room state and snapshot readiness.
- Local acceptance: Core 310/310 (32 JUnit XML reports; no failures/errors/skips); Debug APK forced rebuild PASS (46/46 actionable tasks executed); EN/AR resource contract PASS (197 keys each, exact parity).
- APK: 35,304,581 bytes; SHA-256 7DF0ED3BBF48E7D240BB9AEE6FDCBBA06B4BE6E8886AC00055418021373EAC71.
- Evidence: PHASE20_C_ROOM_LOBBY.md. No rendered UI/keyboard/clipboard acceptance, Worker deploy/live room smoke, exact-head CI, emulator/ADB, LAN/Bluetooth peer gameplay or physical-device match is claimed. Phase 20 remains OPEN. Keep WebGPT task 36c31e97-dd6b-46c2-a6c1-34f2371a586f RUNNING/open; do not submit or terminate.
---

> Source-grounded documentation for the multiplayer implementation in Shattered Pixel Dungeon AR. Batch 1 architecture baseline: 1c48f0e5c70c9e774a3931ee08e332c7c79d8220. Batch 2 detailed-source baseline: eb2075b3f09ca4779773140b7e6539a6655f6824. The pages describe observed source and evidence; they do not imply every feature is complete.

## Purpose

This directory is the persistent technical map for the multiplayer project. It reduces repeated repository discovery, preserves cross-layer knowledge across interrupted sessions, and identifies the right source files, callers, tests, and documentation to update.

All engineering pages in this set are written in English for consistency with source identifiers, protocol values, build output and the project roadmap.

## Current continuation checkpoint - 2026-11-26 - Phase 21-B partial UI/lifecycle acceptance

- Repository: majd7772233-a11y/shattered-pixel-dungeon-ar; only permitted branch: multiplayer-framework-core-14118577486727081892.
- Phase 21-B source implementation commit: `7e1509691c0da232224fc8e2f2aec253637bb39a` (local/unpushed), based on the Phase 21-A documentation checkpoint `4a2208597897e403ff364024b8a46bbff6de30de`. This page and the matching documentation updates are committed locally in docs checkpoint `d4fffd56113ab53f5050624d4a257bfcae9a6425`. No push, PR, merge, deployment or exact-head CI is claimed.
- Redesigned transport/setup scenes use the animated TitleBackground, IconTitle, native Chrome styling and portrait/landscape-specific layouts. Room setup includes role-specific localized guidance and a responsive room code/copy row. LAN/Bluetooth remain visibly transport-only; Internet remains the only authoritative lifecycle-v1 room path.
- Lifecycle changes cover lobby Back/Leave, pending room-entry cancellation, stale callbacks, scene resource cleanup and session cleanup on game/menu exits. BiDi controls are removed before bitmap glyph rendering; ZWJ/ZWNJ are preserved.
- Local Android/Core result: BUILD SUCCESSFUL; 58 actionable Gradle tasks (10 executed, 48 up-to-date); 300 tests / 30 JUnit XML reports / 0 failures/errors/skips. EN/AR resources: 181 keys each, exact parity. APK 37,086,606 bytes; SHA-256 `A230FA296BA40B85AFCF6E5014D63F8DD59EC213C5961917D672C4770FCD07F1`.
- Arabic transport/setup/Host/Join screens inspected on Pixel_7_Pro emulator in portrait and forced landscape. English, tablet, full accessibility/focus/touch audit, server-backed lobby/reconnect, Worker smoke, LAN/Bluetooth pairing and physical two-device testing remain unverified. Phase 20 stays OPEN; Phase 21-B and parent Phase 21 remain OPEN (partial only).

## Reading order

1. PROJECT_OVERVIEW.md — product scope, boundaries, terminology and current evidence.
2. SYSTEM_ARCHITECTURE.md — Gradle modules, native runtime, networking, Worker/Durable Object, storage and trust boundaries.
3. COMPONENT_AND_FILE_MAP.md — current responsibilities and change impact for multiplayer files.
4. AUTHORITATIVE_DATA_FLOWS.md — startup, actions, combat, snapshots, recovery and transitions.
5. ANDROID_NATIVE_INTEGRATION.md — method-level Java/libGDX and Android integration.
6. SERVER_VALIDATION_AND_STORAGE.md — validator domains, MatchRoom methods, SQLite schema and request paths.
7. PROTOCOL_MESSAGE_CATALOG.md — outer message types, actions, event records and payload definitions.
8. TEST_MATRIX.md — source test files, suite inventory, coverage limits and CI mapping.
9. SESSION_RECOVERY_AND_SECURITY.md — session token, replay, authority, reconnect, locks, FOV and risk notes.
10. SOURCE_FILE_REFERENCE.md — module/file inventory, source-refactor stages and protected native files.
11. BUILD_TEST_AND_CI.md — exact build/test commands, workflow behavior, deployment boundary and evidence limits.
12. PHASE14-B3_ANDROID_NETWORK_RECOVERY.md — current Android network/background lifecycle, heartbeat, endpoint and hosted-service gate evidence.
14. PHASE15_LAN_PREFLIGHT.md — Phase 15 TCP/UDP implementation and network acceptance boundaries.
14. PHASE16_BLUETOOTH_TRANSPORT.md — 16A/16B RFCOMM, discovery, permission/host visibility consent, peer picker, tests and deferred hardware acceptance.
15. PHASE17_A_AUTHORITATIVE_COOP_LIFECYCLE.md - 17-A authoritative room status, readiness proofs, publisher recovery and Android gameplay gating.
16. PHASE18_A_MODE_POLICY_AND_TARGET_ADMISSION.md - closed 18-A mode matrix and authoritative player-target admission.
17. PHASE18_B_COMPETITIVE_LIFECYCLE_AND_SCORING.md - closed current-scope Phase 18-B implementation, local evidence and full producer-to-test audit; one named static-map privacy exception is deferred after Phase 22.
18. PHASE18_B_TRUSTED_SIMULATION_GATE.md - post-Phase-22 trusted per-room native simulation gate, privacy contract and nine required acceptance tests.
19. PHASE19_B_SURVIVAL_AUTHORITATIVE_RUN.md - closed Survival lifecycle-v1 contract and local acceptance.
20. PHASE20_A_SETUP_CONNECTION_GATE.md - truthful transport availability and authenticated authoritative-room handoff.
21. PHASE20_B_HOST_JOIN_ROOM_CODES.md - Internet host/join controls, canonical room codes, server error feedback and local test evidence.
22. PHASE20_C_ROOM_LOBBY.md - validated room-code submission, authoritative lobby presentation, localized states and final local test/build evidence.
23. PHASE21_A_LOCALIZATION_RESPONSIVE_LAYOUT.md - EN/AR setup copy, Arabic-capable text rendering, LTR identifiers, responsive controls and local acceptance.
24. PHASE21_B_VISUAL_NAVIGATION_ACCESSIBILITY.md - shared game-menu styling, portrait/landscape visual acceptance, Back/Leave lifecycle cleanup, tests and remaining acceptance gaps.
25. LAN_TRANSPORT_PEER_BOUNDARY.md - current production host/guest wiring, authenticated peer sessions, invitation/resume boundaries, pre-world lifecycle constraint and remaining Native gameplay integration.
26. LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md - actor-scoped Native gameplay execution, authenticated action commits, ordered EVENT_BATCH production, rollback and acceptance gates before enabling LAN Start.

## Historical checkpoint — 2026-11-25 — Phase 18 closeout (superseded by the Phase 20-A continuation checkpoint above)

- Repository / only permitted branch: majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892.
- Source/test baseline for this closeout: `b4b08daf9a899791c1d4bb884f33583191139f37`; the worktree was clean and the local branch was seven commits ahead of its tracking branch at closeout start. Documentation closeout is being committed locally; no push, deployment or hosted exact-head CI is claimed.
- Phase 18-A remains closed. Phase 18-B is now CLOSED for the agreed current scope: competitive life/respawn, scoring, deterministic match resolution, dynamic FOV and all competitive death producers are mapped to tests.
- Producer-specific audit enumerated all eight live `recordCompetitiveDeath()` call sites in `server/src/match-room/actions.ts`, mapped each to its native result branch and focused integration evidence, and verified the separate noncompetitive death-count fallback paths. No source producer remains unmapped; details are in `PHASE18_B_COMPETITIVE_LIFECYCLE_AND_SCORING.md`.
- Backend TypeScript build PASS; npm test 484/484 across 9 files plus six protocol/schema/routing/payload guards; MatchRoom integration 122/122 (mode-policy + MatchRoom 133/133); real Workers Durable Object SQLite/WebSocketPair 28/28.
- Android forced rerun: Gradle `test :core:headlessTest assembleDebug --no-daemon --rerun-tasks --console=plain` BUILD SUCCESSFUL, 60/60 tasks; 263 tests (261 Core JVM + 2 original-SPD Headless), zero failures/errors/skips; Debug APK 35,268,168 bytes; SHA-256 `7143C1844E7748DD1491DEC2D5B527AD659D724DE0D15283F28924DF3DCFA443`.
- Explicit exception: static tiles, transitions, visited/mapped state, native metadata and shared seed remain exposed to the participant-elected Level Publisher. No static-map secrecy claim. Trusted per-room SPD simulation and recipient-private map disclosure are deferred until AFTER Phase 22; resume `PHASE18_B_TRUSTED_SIMULATION_GATE.md` then, before declaring that security property delivered.
- Phase 22 keeps its exact-SHA and deployed-service preflight; no hosted exact-head Actions result or production Worker smoke is claimed because this closeout is not pushed. Phase 23 physical-device/network acceptance remains user-led.
- No Android app launch/emulator/ADB, LAN/Wi-Fi, Bluetooth or physical two-device test was run. Protected `Hero.java`, `Mob.java` and `WorldSnapshot.java` remain untouched.

## Historical checkpoint — Phase 14-B3 local follow-on; runtime gates deferred

- Phase 14-A is CLOSED. Phase 14-B1 callback/transport ownership and 14-B2 render-thread dispatch are CLOSED with exact-head CI. Phase 14-B3 implementation and local automated verification are current; parent 14-B and Phase 14 remain OPEN.
- Android API 21+ connectivity monitoring is integrated with Activity create/resume/pause/destroy. API 24+ tracks the exact default network and API 21–23 use an INTERNET request. Callback identity + monitor-generation fencing prevents callbacks from a stopped/recreated Activity monitor from publishing late state. Start/stop and state publication share the monitor lock.
- Current forced local Android/JVM: **58/58 Gradle tasks executed; BUILD SUCCESSFUL; 11 JUnit XML reports / 172 tests / 0 failures / 0 errors / 0 skipped**. Debug APK: 35,219,222 bytes; SHA-256 `F31514F7D57573CAEEBD9633848AF9201DFA364AFD1E2A3CD67E5FD532D8951A`.
- The regular multiplayer CI workflow runs Backend, Durable Object SQLite and Android JVM/debug-APK validation only; the Android Emulator job was removed. A later manual runtime helper is kept behind `ALLOW_DEFERRED_ANDROID_RUNTIME_SMOKE=1`, but it has NOT been run and must remain disabled until the user authorizes that later phase.
- Worker `spd-multiplayer-backend` remains deployed at `https://spd-multiplayer-backend.magd.workers.dev`; deployment run [44549387460](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44549387460) bound `MATCH_ROOM`. `MAGD_JWT_SECRET` was provisioned but current session auth is still opaque random tokens, not JWT.
- No Android app/Emulator/ADB runtime test and no hosted room create/join/resume/WebSocket/failure smoke has been run in this follow-on. These service/platform gates remain open; emulator-visible host/join/lobby work remains Phase 20, RTL/touch/layout remains Phase 21, and physical multi-device gameplay remains Phase 23.
- Base exact-head CI before this follow-on: [run 44550669826](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44550669826) passed three jobs on `9904aa120b60f195a2df76b48f901862254ce65f`; it predates these local changes. Re-verify exact-head CI after pushing the follow-on commit.
- Follow-on exact-head CI run 44576949868 passed 3/3 jobs on source commit 33513defbabf4bd3e64e0ee9ae9e2e90f2f4a48e (Backend, Durable Object SQLite and Android JVM/debug APK).
## Current source-refactor state

The three-stage source refactor is complete for implementation and automated acceptance. Exact-HEAD CI [run 42486485451](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42486485451) passed on `a513327caf7e500d8416befae8c04a984a4bbc18`: Backend typecheck/full tests and Android JVM/debug-APK jobs both succeeded.

Stage 1 moved all 200 original top-level declarations before the original `MatchRoom` class into 15 focused protocol/validator/helper modules. A normalized declaration-text comparison verified 200/200 matches with no body-text differences. All 118 historical validator/protocol/helper named exports remain available through the root facade.

Stage 2 moved the Durable Object into seven responsibility modules under `server/src/match-room/`. One final `MatchRoom` class is exported from `match-room/index.ts`; all internal layers share the same instance and mutable state.

Stage 3 moved the original default Worker router unchanged into `server/src/worker.ts`. The 35-line `server/src/index.ts` remains Wrangler's configured `main`, re-exports the default Worker handler, all 118 historical exports, and the named `MatchRoom` class. `server/src/entrypoint.test.ts` checks the room route, same-Request forwarding, `DEFAULT_ROOM` fallback, non-room response, and root `MatchRoom` export.

The Stage 2 baseline root had 51 lines; after Stage 3 it has 35 lines. `protocol/schema.json`, `server/wrangler.jsonc` binding/class identity and migration, and protected Java files `Hero.java`, `Mob.java`, and `WorldSnapshot.java` remain unchanged. The refactor does not alter gameplay phases 1–23. No live Worker deployment or physical two-device session is claimed.

## Historical checkpoint — 2026-11-15 — Phase 11-B closed

- **Repo/branch:** majd7772233-a11y/shattered-pixel-dungeon-ar / multiplayer-framework-core-14118577486727081892.
- **Code/test SHA:** `2574489ff25e6f1fedc1e21718161bc5a7a1b230`; exact-head CI [43731016036 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43731016036).
- **Phase 10:** closed for implementation and automated acceptance.
- **Phase 11-A:** historical characterization baseline retained as regression evidence; it is no longer the current behavior description.
- **Phase 11-B:** event ordering, contiguous sequence acceptance, requestId/action/payload binding, fail-closed conflict handling, atomic ACTION transaction behavior and regression coverage are complete for the accepted scope.
- **Android:** EVENT_BATCH rejects gaps/conflicting duplicate sequences, sorts out-of-order contiguous rows, applies behind rollback baselines and commits the watermark only after success. Phase 11-B baseline had 74 NativeCombatRuntimeIntegrationTest methods and 15 NetworkProtocolParityTest tests; current Phase 12-A source counts are 78 and 20, with 3 reconnect lifecycle tests.
- **Worker:** canonical request fingerprints allow exact retry replay and reject changed payload/action or cross-player requestId reuse. Transactional ACTION writes roll back together; success messages are emitted only after commit.
- **CI:** Backend 10 files / 740 reported executions, Android JVM tests + Debug APK, Durable Object SQLite 4/4. Mirrored TS/JS executions are not unique source scenario counts.
- **Boundaries at the 2026-11-15 Phase 11-B checkpoint:** protocol remained 25 messages / 23 actions; Phase 12 had not yet been authorized at that timestamp. Phase 12-A/B completion, exact-head CI and later review are recorded in the current 2026-11-16 checkpoint below.

## Current checkpoint - 2026-11-17 - Phase 13 CLOSED (implementation + automated acceptance)

Phase 12 remains closed. Phase 13 is CLOSED for implementation and automated acceptance: lifecycle-v1 server authority, WndMultiplayerLobby, validated room roster, render-thread ROOM_STATE/MATCH_START handling, reconnect/failure exit and native gameplay gating until PLAYING are implemented. Local evidence: backend 372 unique TypeScript source scenarios / 744 reported executions, real Durable Object SQLite 17/17, Android core JVM 141/141 and forced full test assembleDebug PASS. Abrupt owner WebSocket loss, atomic owner/publisher handoff, all-member readiness reset and former-owner reconnect/roster restoration have server and Android regression coverage. Exact-head Actions run 1272 [https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44149425355] passed all three jobs on fbf46ef15a1ec4554710a43894cfa4969c3176a7. Visible emulator host/join/lobby checks are deferred to Phase 20 and RTL/touch/layout checks to Phase 21. Production deployment and physical two-device test remain unclaimed.

## Superseded pre-closeout checkpoint - 2026-11-18 - Phase 14-A

Phase 13 remains CLOSED for implementation and automated acceptance at its previous documented boundary. Phase 14 is split into two independently accepted slices:

- **14-A — WebSocket wire transport:** endpoint/Worker source-contract verification, secure upgrade and status handling, TLS hostname verification and timeouts, RFC 6455 frame parsing/writing, masking, fragmentation, UTF-8, control frames and deterministic localhost tests.
- **14-B — Android/session lifecycle:** manager/callback/retry thread safety, render-thread UI, Android connectivity/background/screen-off handling and live Worker room lifecycle smoke tests. This slice is NOT STARTED.

**14-A local evidence at HEAD `11955c577eec4ebbb09075a7f60263fa72d6d12a`:** 17/17 `InternetTransportProtocolTest` tests passed; full Gradle `test assembleDebug` completed BUILD SUCCESSFUL (57 tasks, 6 executed / 51 up-to-date); 11 JUnit XML reports / 158 core tests / 0 failures / 0 errors / 0 skipped. Debug APK: 36,949,486 bytes; SHA-256 `A83DCAC35975C328E12423D4A2967C1B870370D72B1992B6B0AB9970A3EDE329`.

The client preserves 401/403/409 HTTP status lines for rejected-session handling, validates the canonical 16-byte Sec-WebSocket-Key and Bearer header syntax, and refuses session credentials on insecure `ws://`. Exact-head Actions for the final source+documentation commit are still pending; the 16 MiB payload cap still needs a compatibility comparison against the largest supported serialized native level/run snapshot.

A localhost mock verifies the WebSocket wire path, but it does not establish production Worker availability or a live service smoke test. No production deployment or physical-device connection is claimed. Phase 14-B and emulator visual acceptance remain separate gates.

## Source-of-truth hierarchy

1. The exact source tree at the active branch HEAD is implementation truth.
2. Protocol schema, Java serializers/parsers, server validators and client handlers jointly define the wire contract.
3. ROADMAP.md is the authority for phase scope, dependencies, acceptance criteria and phase status.
4. GPT.md is the authority for user rules, current continuation state, verified findings, decisions, risks and next action.
5. docs/multiplayer/ explains current architecture, responsibility, data flow, tests and file impact. It is maintained reference material, not executable truth.
6. CI/test output proves only behavior actually exercised at the exact tested commit. It does not prove live deployment or physical device networking.

If source and documentation disagree, verify the active code and repair the documentation in the same logical work unit. Never edit code by blindly trusting an old document.

## Continuous documentation contract

Update documentation while implementation is being changed, not retrospectively at phase end. This applies to every edit, including one-character fixes, import changes, message strings, constants, conditions, schema fields, test assertions, build settings, file moves and deletions.

For each edit:
- identify the affected behavior and docs;
- update the relevant deep reference and any file/data-flow/test map;
- update GPT.md with new verified continuation state, risks, evidence and next action;
- update ROADMAP.md whenever phase scope/status, acceptance, dependency or project-level risk changes;
- record small changes in the same work log;
- repair inbound links after renames/deletions;
- keep implementation and explanatory docs in the same logical commit whenever possible.

If interrupted, record the exact remaining documentation update and complete it before unrelated work resumes.

## Audit baseline and evidence

| Item | Value |
|---|---|
| Repository | majd7772233-a11y/shattered-pixel-dungeon-ar |
| Working branch | multiplayer-framework-core-14118577486727081892 |
| Batch 1 commit | eb2075b3f09ca4779773140b7e6539a6655f6824 |
| Gameplay code parent | b9ad0739d10d6a4125fb6ea084d6d072b2699810 |
| Batch 1 exact-HEAD CI | [Run 42470021358](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42470021358) — success |
| Source tree blobs | 1,963 at the Batch 2 baseline |
| Tracked Markdown files | 15 before Batch 2; 21 after its six new files |
| Multiplayer Java package | 34 files (including Phase 13 room state/member models) |
| Backend entry | Historical baseline: 10,095 lines / 658,825 bytes; after Stage 1: 3,635 lines; after Stage 2: root `server/src/index.ts` was 51 lines; after Stage 3: root facade is 35 lines, router is `server/src/worker.ts`, and `MatchRoom` is in `server/src/match-room/index.ts` |
| Phase state | Phases 1-13 closed for implementation and automated acceptance; Phase 20 host/join/lobby UX, Phase 21 RTL/layout, Phase 22 deployment/service gate and Phase 23 physical-device gate remain open |
| Live Worker smoke test | Not claimed |
| Physical two-device match | Not performed / not claimed |

Batch 1 and Batch 2 were documentation-only. The separate source-refactor Stage 1 is recorded above; gameplay phases 1–23 remain unchanged.

## Repository at a glance

- SPD-classes/ — shared SPD engine support.
- core/ — main Java/libGDX game, multiplayer client integration, assets and JVM tests.
- android/ — Android app and platform adapters.
- desktop/ and ios/ — platform modules; Android CI does not prove multiplayer readiness there.
- services/ — news and update integrations.
- server/ — Cloudflare Worker/Durable Object and TypeScript tests.
- protocol/ — shared JSON Schema.
- .github/workflows/ — branch validation, deployment and release automation.
- GPT.md — continuation rules and technical working memory.
- ROADMAP.md — authoritative 23-phase implementation plan.

## How to resume

1. Read active branch HEAD.
2. Read the latest GPT.md checkpoint and ROADMAP.md current phase state.
3. Read the relevant page in this directory.
4. Reopen the actual source, all affected callers, tests and config at active HEAD.
5. Trace the complete native → wire → Worker → persisted event/snapshot → client apply path.
6. Implement and test the smallest coherent behavior.
7. Update every affected doc immediately, including one-character changes.
8. Verify exact-commit CI, and separately record deployment/device evidence.
9. Never mark a phase, mode, transport or feature complete based only on source presence or compilation.

The three-stage source refactor is complete for implementation, source parity and automated acceptance; its permanent status and module map are recorded above and in SOURCE_FILE_REFERENCE.md. Hero.java, Mob.java and WorldSnapshot.java remain unchanged.


## 2026-11-14 — Phase 9 revalidation

The Phase 9 roadmap and source/test evidence were re-audited. All 11 completion items remain satisfied, including Poison/LifeLink atomic batching, supported timed Buff effects, Wand.Charger/Recharging, SpiritArrow authority result and requester reconciliation, and durable publisher handoff/rebase. Unsupported effects remain deliberate, regression-tested fail-closed exclusions. No Phase 9 implementation task remains open under the accepted scope. Stale technical-reference descriptions were reconciled; no game or Worker source changed.

## Historical 2026-11-14 — Phase 11-A dependency preflight (blocked at that time)

At parent HEAD `cf3714c82a210eace79614ab7c575acb04b8aebb`, matching CI [43523497982](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43523497982) passed all three jobs. That audit found Phase 10 still OPEN and intentionally did not start Phase 11-A. Phase 10-E subsequently closed the route and payload-inventory dependency at implementation/test SHA `f2d79038d1e420461be7a1956471324de5c1ef74` / CI [43618725089](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089). The sequence/replay/resync findings remain audit-only Phase 11-A targets; no Phase 11 implementation is included in the Phase 10 closeout.

## Current continuation checkpoint — 2026-11-16 — Phase 12 CLOSED

- **Repo / only branch:** `majd7772233-a11y/shattered-pixel-dungeon-ar` / `multiplayer-framework-core-14118577486727081892`.
- **Phase 12 implementation commit:** `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8`, pushed on the permitted branch and covered by exact-head CI 43921670336. The branch subsequently advanced through documentation-only status commit `41f27293214134ce5c9a11ad1ea816b3ae3f2c61`; this continuation adds another docs-only synchronization. No PR or merge was created.
- **Phase 12-A:** CLOSED for implementation/automated acceptance — authenticated Bearer-header session binding, token rotation, stale-socket rejection and Android reconnect lifecycle are implemented and tested.
- **Phase 12-B:** CLOSED for implementation/automated acceptance — persists/restores `currentSequence` and `gameStatus`, validates persisted room metadata, keeps 200 recent replay events plus separately protected LifeLink/player-damage evidence, and rejects a missing current level when related durable state remains. Legacy rooms without a gameStatus key derive `ENDED` from MATCH_END, `PLAYING` only from a complete current-depth native snapshot, or `LOBBY` when no full run snapshot exists.
- **Verified local evidence:** TypeScript build/noEmit PASS; backend 5 TypeScript source test files / 372 unique cases PASS (10 reported files / 744 executions including emitted JS mirrors); actual Cloudflare Workers Durable Object SQLite integration 1 file / 14 tests PASS (eviction/replay, retention, legacy room recovery, schema versions 1–2 and preservation of old claims, atomic LEVEL_DATA rollback/retry, publisher loss without a valid snapshot). Android forced `test assembleDebug --rerun-tasks` completed BUILD SUCCESSFUL: 10 XML reports / 132 core JVM tests / 0 failures, errors or skips; Debug APK generated at `android/build/outputs/apk/debug/android-debug.apk` (35,187,190 bytes).
- **Boundaries:** total retained event rows can exceed 200 to preserve up to 513 LifeLink damage proof rows per sender plus last buff/damage boundary rows. The replay path sends only complete contiguous gaps up to 50; otherwise it uses SNAPSHOT. Schema migrations v1–2, atomic LEVEL_DATA replacement and token-fenced Level Publisher loss/election/rebase are implemented and locally tested. Protocol remains 25 messages / 23 actions.
- **Exact-head CI:** [GitHub Actions 43921670336](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43921670336) passed all three jobs for `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8`. The requested final source review is complete; Phase 12 is CLOSED for implementation and automated acceptance. Production Worker deployment and physical two-device gameplay remain Phase 22/23 gates.

## Phase 17 — Authoritative co-op lifecycle

- [Phase 17-A: authoritative co-op room lifecycle](PHASE17_A_AUTHORITATIVE_COOP_LIFECYCLE.md)
- [Phase 17-B: player life, revival, leave and match completion](PHASE17_B_PLAYER_LIFE_AND_MATCH_END.md)

Phase 17-B defines Ankh-based revival, spectator restrictions, voluntary-leave/reconnect distinction, publisher handoff and exactly-once match completion. Device-level acceptance remains deferred until after Phase 22.

## Phase 18 - PvP and Deathmatch enforcement

- [Phase 18-A: authoritative mode policy and target admission](PHASE18_A_MODE_POLICY_AND_TARGET_ADMISSION.md)
- Phase 18-B: CLOSED for the agreed current scope and local automated acceptance. Trusted non-player SPD simulation and participant-private static-map disclosure are explicitly deferred until after Phase 22; see `PHASE18_B_COMPETITIVE_LIFECYCLE_AND_SCORING.md`.


## Phase 19 - Survival Mode Enforcement

- [Phase 19-A: Survival fail-closed baseline](PHASE19_A_SURVIVAL_FAIL_CLOSED.md)
- Phase 19-B: full authoritative Survival run - not started.

The parent Phase 19 remains open; Survival is recognized for legacy recovery but is not playable until 19-B passes its full acceptance gate.


## Phase 21 - Localization, RTL/layout, navigation and cleanup

- Phase 21-A: PHASE21_A_LOCALIZATION_RESPONSIVE_LAYOUT.md - local implementation and automated acceptance are complete at the documented boundary.
- Phase 21-B: not started; owns emulator-visible Arabic/English layout, safe-inset/touch/modal acceptance, navigation/back/cancel/leave cleanup, accessibility/focus and stale-placeholder review.

Phase 20 lobby/world-sync/readiness remains open. Phase 21-A does not claim a visually accepted lobby or complete the parent Phase 21.
## 2026-12-01 - Batch 4 local peer-authentication codec checkpoint

- Added LocalRoomPeerAuthenticationProtocol: strict challenge/proof/accepted wire messages and guest-to-host authenticated command envelopes, using the existing one-use invitation and HMAC Session primitives.
- The ticket stays off the wire. The proof and accepted identity are connection/challenge-bound; host acceptance is authenticated with the invitation-derived key. Inner gameplay sender identity is the authority-generated Session ID; the outer LAN sender remains only the transport HELLO label.
- Extended the LAN TCP message allowlists and socket regression coverage for challenge, proof, accepted identity and authenticated command envelopes.
- Full forced Core run: 346 tests / 37 JUnit reports / 0 failures / 0 errors / 0 skipped. Android Debug build passed. APK 37,145,027 bytes, SHA-256 193FCFDDC5711ECEFEE1B0A183234DBA637041E876CD5B1D2FE57309D4470ACE.
- This is not production LAN integration: no PeerListener-to-Session map, SetupScene bootstrap, render-thread handoff, raw-message rejection, outbound authenticated Delivery envelope, invitation UI or actual multiplayer match. Batch 4 and Phases 15/20 remain OPEN. No device test or deployment.
- Code/docs commit: 96a8e354c669439d5b041dba957f523ffccf67f7 (Add local room peer authentication wire codec). Branch was ahead 38 immediately after this commit; the following checkpoint-doc commit is separate.
## 2026-12-01 - Host LAN PeerListener adapter checkpoint

- Added LANLocalRoomAuthorityPeerListener, a host-side LANTransport.PeerListener adapter with a connectionId-bound Session map.
- ClientHandler callbacks are marshalled to the SPD render thread. Authority handle/disconnect, the peer map and callbacks are game-thread confined.
- Unauthenticated peers may only send invitation proofs; authenticated peers may only send HMAC-wrapped authority commands. Raw legacy gameplay frames are rejected before authority handling. Disconnect/invalid proof/unsigned command closes only the affected socket and revokes or cancels its authority state.
- Added exact per-socket close support to LANTransport and duplicate pending-challenge protection/cancellation to LocalRoomAuthority.
- Full forced Core rerun: 352 tests / 38 JUnit reports / 0 failures / 0 errors / 0 skipped. Adapter tests 6/6; LANTransportTest 13/13. Android Debug build passed. APK 37,148,535 bytes; SHA-256 CAF923B6CDEB3BE3F16F14A31882AD040826F1DE6FB8241EC57C9B24F1C14F86.
- Not wired into SetupScene or Manager. No invitation distribution UI, guest auth lifecycle, host-to-guest signed Delivery/event channel, Delivery routing, RemoteHero creation, transactional leave/handoff or playable LAN session. Batch 4 and Phases 15/20 remain OPEN. Build only; no device test or deployment.

### Latest LAN peer boundary slice

Recipient-bound authenticated output is now implemented in the host adapter. The client-side session codec verifies challenge/acceptance, wraps commands with the authority-assigned player ID, and verifies HMAC-protected deliveries addressed to that ID. Host deliveries use a separate local callback. The integration into `MultiplayerManager` and `MultiplayerSetupScene` remains a separate milestone; do not describe LAN co-op as playable until those lifecycle and gameplay paths are wired and tested.

## Host command-port delivery hook

The adapter now exposes routeAuthorityDelivery(Delivery) for a LocalRoomAuthorityCommandPort
DeliveryHandler. It must be invoked on the game/render thread. This lets host-originated
authority commands route guest deliveries through the same recipient/session/socket checks as
peer-originated commands; host-targeted messages are sent to the required host-local callback.
The EventHandler must implement onHostAuthorityDelivery so local host output cannot be silently
discarded by a default no-op.

## MultiplayerManager LAN guest authentication integration

MultiplayerManager now accepts a one-use LAN invitation ticket before a guest session starts.
On the first challenge it pins the expected host identity to LANTransport.getRemoteHostId(),
creates LocalRoomPeerClientSession, and sends only ROOM_AUTH_RESPONSE. It never serializes the
ticket. The authenticated acceptance changes the manager's room identity to the authority-
assigned player ID but keeps the original HELLO ID for the TCP envelope.

After acceptance the manager installs AuthenticatedTransportRoomAuthorityCommandPort and sends
JOIN_ROOM as ROOM_AUTHENTICATED_FRAME. Inbound authority messages must arrive inside
ROOM_AUTHENTICATED_DELIVERY; the manager verifies them and only then passes the inner message
to its existing Manager/MessageRouter path. Unauthenticated raw room/game messages are rejected.

This is the guest lifecycle integration seam, not a full playable LAN game: host-side
MultiplayerSetupScene authority bootstrap, invitation ticket UI/distribution, and authenticated
gameplay command/event processing remain separate follow-up work.

## Verified Manager guest-delivery dispatch correction

A signed delivery is now unwrapped and dispatched through the existing Manager/MessageRouter path
under a narrowly scoped internal verification guard. The guard bypasses only the raw-LAN ingress
filter for that already-verified inner message; it is reset in a finally block. The regression
uses a real authority-generated JOIN ACK rather than a hand-written partial ROOM_STATE payload.

## LAN host bootstrap preparation

MultiplayerManager can now prepare a local LAN authority and attach its peer listener before the
TCP server starts, then activate the native seed/room after LAN_HOST connects locally. It exposes
a one-use invitation ticket factory for the future room-lobby copy action. SetupScene wiring,
invitation entry/copy controls, and authenticated in-match gameplay messages are still pending;
LAN remains transport-test-only in the user interface.

## Local LAN host bootstrap verification

The Manager-level host preparation seam passed the complete Core suite (362/362 across 41 JUnit
reports) and Android Debug build. APK: 37,153,880 bytes; SHA-256
7F323EF7A25F4880109D44CC0B1880652D84C4A78EE170262F20E6E9E349555D.

SetupScene still uses the LAN transport probe; invitation UI and authenticated in-match gameplay
processing are incomplete. LAN is not ready to be exposed as a playable mode.


## LAN invitation UI status - 2026-12-02 (partial)

SetupScene now invokes the host/guest LAN lifecycle and supports copy/paste one-use invitations
with a selectable host IPv4 endpoint. The host lobby copies fresh invitations; LAN roles are
forced to Co-op. Match start remains disabled in the UI and Manager because authenticated Native
gameplay ACTION/LEVEL_DATA processing is not implemented yet.

Full Core: 370/370 tests across 42 reports; Android Debug build passed (46 actionable tasks, 9
executed). This is not a playable LAN match and has no live two-device acceptance.

## Batch 10 scheduler-thread boundary audit

The Native MOVE integration must bridge two existing threads: GameScene.update()/LocalRoomAuthority.handle() run on the Render Thread, while Actor.process() runs on the dedicated SHPD Actor Thread. Actor.process() calls acting.act() outside its actor-set monitor; Actor.processing() is only a current-actor observation, not a lock. GameScene.waitForActorThread() is a bounded wait followed by that observation, not a retained scheduler reservation. Hero speed/spend also has Sprite and Buff/scheduler side effects. A proper actor-thread mailbox/lease and Render Thread result handoff must precede mutation journaling or a production MOVE executor. No source change or test result is claimed for this source audit.


### Batch 11-B exact-head verification

The two-stage NativeActorCommandMailbox handoff passed exact-head GitHub Actions run
[47537048420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47537048420)
on SHA `cb7dd50476a31c0cf552e1951c5ead674d8882f3`. All three jobs passed. Android ran
`:core:test`, `:core:headlessTest`, and `:android:assembleDebug`, with `BUILD SUCCESSFUL`
and 61 actionable tasks. This verifies the owner-thread continuation contract only; no actual SPD
movement or complete rollback is enabled.
