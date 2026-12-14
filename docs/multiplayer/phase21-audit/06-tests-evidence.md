# 06 — Tests, build and verification evidence audit

**Audit pass:** 2026-12-06 / Round 1. This is an inventory only; no tests/build/CI/deploy were run in this pass.

## Repository inventory observed

- 2,131 tracked files in this branch at audit start.
- 1,266 tracked Core Java source files.
- 49 tracked Core Java test files.
- 6 tracked Android Java source files.
- 56 tracked files under `server/` (includes sources/config/resources).

## Relevant Core test inventory

`AuthenticatedTransportRoomAuthorityCommandPortTest`, `BluetoothDeviceDiscoveryControllerTest`, `BluetoothDeviceInfoTest`, `BluetoothFrameCodecTest`, `BluetoothHostPreparationControllerTest`, `BluetoothTransportTest`, `InternetTransportProtocolTest`, `LANLocalRoomAuthorityPeerListenerTest`, `LANLocalRoomAuthoritySocketIntegrationTest`, `LANTransportTest`, `LanDiscoveryPacketTest`, `LanEndpointTest`, `LanFrameCodecTest`, `LanHostAnnouncerTest`, `LanHostDiscoveryTest`, `LanNetworkInterfacesTest`, `LanRoomInvitationTest`, `LocalRoomAuthorityTest`, `LocalRoomPeerAuthenticationProtocolTest`, `MultiplayerConnectionFlowTest`, `MultiplayerEntityIdentityTest`, `MultiplayerErrorMessagesTest`, `MultiplayerItemIdentityTest`, `MultiplayerLevelMetadataTest`, `MultiplayerLobbyBackActionTest`, `MultiplayerManagerAuthorityHandoffTest`, `MultiplayerManagerLocalLanAuthenticationTest`, `MultiplayerManagerLocalLanHostBootstrapTest`, `MultiplayerReconnectLifecycleTest`, `MultiplayerResourceBundleContractTest`, `MultiplayerRoomCodeTest`, `MultiplayerScreenLayoutTest`, `MultiplayerTextFormattingTest`, `NativeActorCommandMailboxTest`, `NativeCombatAuthorityPolicyTest`, `NativeCombatRuntimeIntegrationTest`, `NativeHeroBootstrapValidatorTest`, `NativeItemNpcInteractionPolicyTest`, `NativeMoveMutationJournalTest`, `NativeMoveStepPreflightTest`, `NativeMoveTransactionTest`, `NetworkProtocolParityTest`, `RoomAuthorityCommandPortTest`, `RoomAuthorityContractParityTest`, `RoomLobbyPresentationTest`, `SPDNativeRoomAuthorityPortTest`, `MultiplayerSetupSceneTest`.

These names prove a meaningful unit/contract/socket-test foundation exists. They do not by themselves prove one complete independent-device match. `NativeActorCommandMailboxTest` now includes an Actor.submitNativeActorCommand() facade regression proving the public wrapper delegates to the bound mailbox and preserves Actor-thread operation / Render-thread completion. The current MessageRouter delegated COMBAT_REQUEST route is a separate production caller, but this facade test is not a Worker-to-Android route test and does not prove full gameplay parity. A source check also found `protocol/action-data-contracts.json` is stale about `USE_ABILITY`: `ArmorAbility.use()` publishes the two explicitly admitted self-buff variants (`Endure`, `NaturesPower`) through `Hero.queueNativeWorldMutation`, while `WAIT` remains without a production publisher. Treat contract metadata parity as an audit finding, not as proof of either feature being complete end to end.

## Relevant Worker test inventory

`entrypoint.test.ts`, `index.test.ts`, `competitive-life.test.ts`, `life-state.test.ts`, `lifelink-death.integration.test.ts`, `mode-rules.test.ts`, `room-authority-contract.test.ts`, `snapshot-size.test.ts`, `survival-life.test.ts`, `protocol/message-admission.test.ts`, `native-pickup-side-effect.test.ts`, plus Durable Object SQLite integration test `durable-object-sqlite.integration.do.mjs` under its dedicated Vitest configuration.

## CI workflows inspected

- `.github/workflows/multiplayer-ci.yml`: Backend TypeScript build/tests on Node 20; real Durable Object SQLite rollback/eviction runner on Node 22.16; Android JVM tests + debug APK packaging on Java 17.
- `.github/workflows/deploy-server.yml`: server install/build/tests, Wrangler secret provisioning and deploy after matching push/workflow dispatch.
- Workflow does not provide native Desktop/iOS build coverage. It does not establish actual Wi-Fi peer reachability, Bluetooth pairing, rendered UI acceptance, a production service smoke test unless the separate deployed-service workflow is executed, or physical multiplayer acceptance.

## Existing evidence in project records (historical, not freshly reproduced)

- Phase 21-A/B records earlier Core/JVM and Android debug builds, resource-bundle checks and a limited Arabic emulator view. English/tablet/accessibility/full lobby flow remain open in the phase text.
- Prior Worker reports describe large Vitest totals and Durable Object SQLite integration counts, but counts are tied to historical commits and test runs; they are not current HEAD results.
- Batch 11-E focused NativeCombatRuntimeIntegrationTest is recorded as 108/108 on dirty working-tree work; Batch 11-F focused suite as 114/114. Complete Core/Headless/Android report predates the final 11-E/11-F test additions. Latest full-build command was blocked by tool security filter in prior work; no alternate route was attempted.
- Batch 11-E/F are uncommitted and no exact-head CI exists for those changes. The current HEAD `ccf2f9b...` is the 11-D docs pin; older CI reports must not be relabelled as CI for the dirty tree.

## Proof gaps

- No confirmed live Worker / deployed fresh-room test in this pass.
- No automated end-to-end two-independent-client complete match was observed as a current passing acceptance report.
- No real Wi-Fi/LAN peer connectivity test or multi-peer Bluetooth room test was performed.
- No physical 2+ device game test; user policy reserves this for Phase 23.
- No comprehensive rendered English/Arabic lobby/gameplay, screen-reader/accessibility or full responsive UI proof was performed in this pass.
- No Desktop/iOS build/provider coverage was demonstrated by the inspected CI workflow.

## Evidence handling requirements

For every future run record exact branch + code SHA, command, toolchain versions, job/test suite, XML/report location, unique tests vs repeated executions, failures/errors/skips and output APK hash where relevant. CI evidence must refer to exact current code SHA. A local helper test is never labelled a multi-device integration test.


## Round 3 — client resume integration and tests evidence

- `LocalRoomAuthorityTest` has `lobbyResumeRotatesCredentialAndExpiresPreviousAndDisconnectedSecrets`; `LocalRoomPeerAuthenticationProtocolTest` has `guestCanResumeWithStableIdentityUsingFreshChallengeAndRotatedCredential`. These prove the low-level resume protocol/authority helper with in-memory test sessions, including stable identity, challenge freshness, token rotation and 24-hour disconnected TTL.
- `MultiplayerManagerLocalLanAuthenticationTest` covers initial guest handshake, signed JOIN_ROOM and authenticated hero selection/credential retention; a repository search did not find an integration test for an unexpected LAN TCP disconnect followed by Manager restart/resume using the prior credential.
- `MultiplayerReconnectLifecycleTest`'s reconnect lifecycle scenarios use `RecordingInternetTransport` and test Worker session token/Internet retries/background handling. Its Local transport test asserts Bluetooth socket is transport-connected but not room-joined; it does not exercise full LAN reconnection or guest resume orchestration.
- `MultiplayerManager.configureLocalLanGuestResumeCredential(...)` has no production caller in the current source tree. Thus resume-helper tests cannot be described as manager/UI automatic LAN reconnect coverage.
- Four HeroSelect LAN strings are present in default/Arabic `scenes` bundles, but the multiplayer-specific `MultiplayerResourceBundleContractTest` does not scan HeroSelectScene or scene bundles. Add a targeted parity assertion in the future UI/contract batch.
- Worker CHAT broadcast has no Core/Android chat surface; `MessageRouter` deliberately ignores it. Message admission currently checks frame size and generic envelope JSON but the CHAT branch relays the message without a separate text payload schema/length/normalization, per-user rate or moderation policy. Treat as an audit and abuse-control gap; do not expose CHAT in UI before the server/client contract is complete.

## Round 4 — test gap: RemoteHero weapon reach / mode admission

The current native integration suite includes direct native RemoteHero attack and target-owner PvP authority tests, plus RemoteHero FOV/trap/talent/bootstrap tests. The inspected suite contains no `canAttack()` or ranged weapon reach regression for a RemoteHero with equipment different from local `Dungeon.hero`. `Hero.canAttack()` currently looks up the reach weapon from `Dungeon.hero.belongings`; this branch requires a dedicated native test before a real remote Hero command path is enabled.

The Java `RoomAuthorityRules` mode target policy is not consumed by a Java gameplay target guard in the inspected source set; Worker `canPlayerTargetPlayer()` is called in `actions.ts` before reserving a remote player defender. This proves the server rejects the wrong mode when it reaches the Worker, but no cross-layer test proves Co-op/Survival clients avoid local PVP effects before rejection, or that an error restores the attacker/defender pair exactly. Add local mode gating + negative/rollback scenarios to the mode/action suite before advertising player targeting.

## Round 5 — missing life-state UX regression coverage

Add negative tests for PvP Arena and Survival with unblessed Ankh: authoritative death marks SPECTATOR, native `Hero.die` does not open `WndResurrect`, `GameScene` recreation does not re-show it, no `InterlevelScene.RESURRECT` begins and no local Ankh is consumed. Verify Co-op still allows exactly one valid Ankh flow; Deathmatch ignores Ankh revival and requires the one-use grant; blessed Ankh is reconciled according to its native consumption rules before terminal state is set.

Add complete spectator acceptance: eliminated local player sees a spectator-only state, cannot send gameplay actions/revive, can follow/watch live players if product design requires, remains synchronized with other peers and can return/rejoin only through an explicit allowed transition. Add 2+ clients playing while one observes.

Add PvP Arena and Deathmatch match-result UI tests/screenshots: exact winner/score/death/tie-break, idempotent result presentation, no duplicate modal on reconnect and a valid return-to-lobby/rematch policy. Current `WndSurvivalResult` coverage is not equivalent to competitive results.

## Round 6 — transition send failure and finalization test gap

`MultiplayerActionDispatcher` ordinary stair branch marks local floor transition pending, calls `sendAction(LVL_TRANSITION,...)`, ignores its nullable requestId and returns true; the native `Hero.actTransition()` then invokes `Dungeon.level.activateTransition()` and can enter `InterlevelScene`. The separate pit-fall branch checks requestId and clears pending/returns false. Add equivalent failure handling for stair intent before enabling multiplayer floor transitions; tests must prove a refused send leaves the source floor/action state intact and clears local pending.

Tests found: `server/src/index.test.ts` pure transition validator suite and `server/src/match-room/life-state.test.ts` pending Ankh/member proofs; no full DO SQLite two-client stair/fall transition test. The Core `NetworkProtocolParityTest` only checks that `HeroAction.LvlTransition` maps to `LVL_TRANSITION`; local authority tests carry `transitionPending` flags generically. No tests for null send requestId, regular stair error/TRANSITION_PENDING, local Interlevel return on abort, finalizer write-fault rollback or simultaneous two-client readiness.

## Round 7 — competitive disconnect proof gap

Current tests cover voluntary in-match `LEAVE` for Co-op/Survival and publisher/owner handoff, and they cover competitive death/score/match result. The `webSocketClose` integration tests cover Co-op/authority handoff, stale old sockets and disconnected recipients. No dedicated PvP/Deathmatch test was found for an ALIVE member's socket loss, bounded reconnect grace, exact same identity rejoin before deadline, timeout-to-forfeit/elimination at deadline, result resolution after forfeiture, or rejection of reconnect after terminal forfeit.

The pure `resolveCompetitiveMatchResult` has no connected/grace input. The existing `resolveCompetitiveMatchResult` unit tests prove that `ALIVE` rows remain alive regardless of whether a socket exists, because the helper input includes state but not connection. Add deterministic fake-clock Durable Object tests for all disconnect/reconnect/grace outcomes; no wall-clock sleep.

## Round 8 — Bluetooth test evidence boundary

Core tests under `BluetoothTransportTest`, `BluetoothFrameCodecTest`, `BluetoothDeviceDiscoveryControllerTest`, `BluetoothHostPreparationControllerTest` and `BluetoothDeviceInfoTest` verify transport facade, codec, device models, discovery controller and host-visibility state using fake provider/device access. They do not invoke Android `BluetoothServerSocket` / `BluetoothSocket` on real platform APIs. No Android instrumentation/RFCOMM integration test or physical host+guest acceptance was found.

`AndroidBluetoothProvider.acceptPeer()` accepts one remote socket then reads on that connection; `activateConnection()` closes the listener; no second accept is possible within that provider session. There is no test for a second peer, reconnect after first peer disconnect or listener re-arming. Manager's `MAX_BLUETOOTH_PLAYERS=2` and `addRemotePlayer` cap of one remote match this current implementation. Current tests prove a point-to-point transport facade only, not multi-player room or authenticated gameplay.

`MultiplayerConnectionFlowTest` / setup-flow coverage must explicitly preserve the negative invariant: Bluetooth remains `supportsAuthoritativeRoom=false` until a real room port is installed; a connected RFCOMM socket must never route to HeroSelectScene/PLAYING. Add a positive full-room case only when the actual implementation exists.

## Round 9 - host-process recovery test evidence

The targeted LocalRoomAuthority resume test (LocalRoomAuthorityTest.lobbyResumeRotatesCredentialAndExpiresPreviousAndDisconnectedSecrets, lines 642-688) covers a peer disconnect/rejoin against the same in-memory authority instance. It does not recreate the host process or authority, reload a checkpoint, migrate authority epochs, restore a listener, or prove that stale guest credentials are rejected after a host restart. The inspected LAN listener/transport tests likewise do not provide Android Activity/process-death acceptance. Treat host-process recovery as unverified; add deterministic same-process and process-boundary tests separately, then retain real Android process-kill/relaunch and multi-device cases for Phase 23. No test, build, emulator, device, or Worker command was run for Round 9.

## Round 12 - action/UI integration proof gaps

Source tests exist for server-side native ALCHEMY intent and inventory/heap mutation validation in `server/src/index.test.ts` (Native alchemy transaction validation: exact ownership/depth/energy, unsupported branch/locked floor/duplicate source identity, exact ingredient decrement/output, and exact output heap). Shop and native combat validators also have helper-level tests. These do not prove the client UI path or multiple independent clients.

No dedicated end-to-end regression was found for a guest using Toolbar WAIT with HoldFast/PatientStrike followed by a non-publisher attack; same-cell self-press on HighGrass/Plant followed by a converged world snapshot; duplicate `USE_ITEM` publication through WndUseItem/QuickSlotButton/Toolbar versus direct inventory/quick-bag routes; or UI-path parity for READ/EQUIP/UNEQUIP/Purity/Stamina. The source exposes different entry paths into item execution and different wrapper whitelists, so method-level publisher tests alone cannot close this gap.

No test was found proving Alchemize sell/energize is atomic with consuming its source scroll, or that a rejected/unsupported sale/energize preserves the scroll. This is particularly important because source ordering shows `WndTradeItem.multiplayerSell()` publishes its own before/after mutation before the Alchemize UI unconditionally consumes the spell, while `WndEnergizeItem` explicitly refuses multiplayer energizing and the caller still consumes Alchemize afterwards. Add UI-level tests for both accepted and rejected outcomes, then independent-client state equality. No Round 12 tests, build, emulator, device or deployed Worker execution was performed.

## Round 13 - armor ability validation evidence

The Worker has dedicated `isValidNativeAbilityIntent` and `isValidNativeAbilityMutation` validation for exactly Warrior Endure and Huntress Nature's Power. `server/src/index.test.ts` contains tests for valid equipped armor/class/talent-derived charge, exact charge decrement and tracker Buff, rejection of forged charge/Buff/inventory, and a positive Nature's Power case. This is direct validator evidence only. No client-to-Worker end-to-end ability action, second-client snapshot convergence, transport-send rejection, emulator, physical device or build test was run. The 23-action metadata still marks `USE_ABILITY` as producer-absent and must be reconciled to the exact two-class restricted scope.

## Round 14 - item UI route tests are absent

Search found helper tests for `NativeItemUse.supportsNativePotionUseState()` in `NativeItemNpcInteractionPolicyTest` and `NativeCombatRuntimeIntegrationTest`, but no direct test for `NativeItemActionPublisher.execute()` or for the same item executed through WndUseItem, QuickSlotButton, Toolbar, InventoryPane middle-click and WndQuickBag. Current production UI paths are not equivalent: three routes pass through an outer publisher, while two direct routes invoke item.execute; Food/Potion also own an inner publisher. These gaps need UI/route-level tests, not just more tests of the shared validator helper. No tests were run in this audit round.

## Round 15 - event fallback and native mutation interleaving evidence

Existing direct evidence includes `lifelink-death.integration.test.ts` test `characterizes RESYNC as a full SNAPSHOT response rather than incremental EVENT_BATCH`, which asserts a generic replay/snapshot result. Other tests insert a `nativeMutationPending:<playerId>` key to verify cleanup on publisher disconnect or MATCH_END success/rollback. These do not exercise the pending native mutation handshake with a second peer's RESYNC or with two independent players submitting snapshot-backed mutations concurrently.

Source review confirms Worker sends ACTION_ACCEPTED/EVENT_BATCH after accepting the action and before the required client LEVEL_DATA post-state commit. Android requests RESYNC for sender ACTION_ACCEPTED and peer EVENT_BATCH when the event type is unsupported; NATIVE_WORLD_MUTATION also intentionally requests full Snapshot. Worker RESYNC immediately builds a Snapshot using currentSequence plus persisted current Level state. No test was found that holds a nativeMutationPending lock, delays its LEVEL_DATA, forces a second peer RESYNC, and asserts sequence-to-Level consistency. No independent-client interleaving test was found for two different `nativeMutationPending:<playerId>` keys and their competing LevelData posts. Mark those ordering guarantees unverified; do not convert helper lock cleanup tests into multi-peer commit evidence. No tests/build/emulator/device run was performed in Round 15.

## Round 16 - INTERACT proof inventory and missing adversarial cases

Existing direct Worker evidence includes the helper test under Generic native NPC interaction inventory boundary that explicitly expects an updated notesBundle and questStateBundle to pass when inventory/economy stay unchanged. Companion tests reject inventory removal/quantity loss, currency injection, quickslot changes and forged combatBundle changes. This proves the intended inventory boundary but not that the accepted quest/notes payload is a legitimate native progression transition.

The Worker world-action intent tests exercise an adjacent living Mob by position/entityId; no class allowlist assertion was found. The native world mutation loop permits a changed serializedBundle at the target Mob while checking visible HP/position/state/AI/target/Buff equality. No dedicated test was found for forged target Mob bundles, class substitution/reward metadata coherence, target stable-entity binding, or a complete accepted ACTION -> LEVEL_DATA persist -> second-client Snapshot round trip.

The existing mutation-lock suite asserts requiresNativeMutationSnapshot("INTERACT") is false. There is no test for INTERACT acceptance followed by missing/rejected/delayed LevelData, a peer RESYNC during that interval, or concurrent interactions. Client unit coverage for the Shopkeeper-only NPC predicate does not cover non-NPC Mob subclasses that bypass the NPC-only type gate. No full client-to-Worker test exists for the Mimic, CrystalSpire, GnollGeomancer or Pylon native callback paths.

**Required tests:** table-drive the client and Worker target-class contract; forge notes/quest changes without satisfying a quest prerequisite; mutate Mob serializedBundle while keeping visible fields constant; change class/reward metadata; test legitimate Shopkeeper and each explicitly supported NPC/Mob interaction; prove damage/state-changing Mob callbacks are rejected before local mutation or committed through an exact native delta; and test action/event/LEVEL_DATA/RESYNC/timeout ordering with two clients. No Round16 tests or builds were executed.

Correction from the Round16 client rejection-path check: MultiplayerManager treats an ERROR for an ACTION whose action is INTERACT as a rejected world action and requests RESYNC. It also inspects a rejected LEVEL_DATA request; when its submitted snapshot is marked nativeWorldMutation=true, it requests RESYNC. Therefore an explicit Worker rejection of the action or of its post-state has a source-visible recovery request and should not be described as a silent permanent divergence. This does not supply the missing server pending lock or a deadline for a post-state that never arrives: the outstanding question is the accepted-action / missing-or-delayed-LevelData window, plus multi-client sequence ordering. CrystalSpire and GnollGeomancer resolve their native effects in sprite callbacks before calling Hero.spendAndNext, which advances Hero.next and publishes the queued INTERACT snapshot; their HP/state changes are therefore included in the submitted post-state when those callbacks complete.

## Round 17 - chest branch-order and UNLOCK edge-case test gap

The current index.test.ts evidence is helper-level only:
- isValidNativeWorldActionIntent("OPEN_CHEST", ...) accepts an exact heap ID/type at the adjacent target and rejects a mismatched heap ID.
- isValidNativeChestHeapMutation(...) accepts a correctly opened stable chest with exact key consumption and unchanged contents, and rejects forged heap identity, removed contents and unspent key.
These prove the validators in isolation, not the reachable ACTION handler route.

Search of the Durable Object integration files found no OPEN_CHEST ACTION -> claim reservation -> accepted result -> LEVEL_DATA post-state test. The inspected SQLite integration file only deletes claimed_chest_instances while constructing an orphaned-room recovery fixture. Therefore no existing test would catch the generic branch consuming OPEN_CHEST before the claim/payload branch.

No source-level regression test was found for cursed SkeletonKey distraction during UNLOCK/OPEN_CHEST. The current unchanged-Buff gate conflicts with SPD's Hunger change in that callback. Required evidence includes (1) a real DO request path and the saved processed-action result, (2) chest claim ownership/request correlation, (3) exact LevelData validation and cleanup, (4) two-client committed Snapshot, and (5) cursed-key no-open outcomes. No tests or builds were executed in this round.

## Round 18 - claims/shop test inventory

Existing evidence includes detailed pure tests for stable floor item identities, exact item instance selection, pickup/drop/throw heap and inventory deltas, inventory-tree binding to native bundle contents, value conservation, BUY exact debit/floor result, SELL exact source quantity/gold/Shopkeeper buyback mutation, and BUYBACK identity/quantity/value. reserveNativeLootClaim has a FakeClaimSql test for exact owner/request retry and competing player/request rejection, including depth/branch/room scope.

Durable Object integration tests exist for ACTION transaction rollback, exact replay after Durable Object eviction and Survival reward receipts. They demonstrate that an exact request replay does not duplicate a committed effect. However, the DO SQLite integration search found only claim table cleanup/migration references; it did not show a complete live PICKUP/BUY/SELL/BUYBACK claim -> native LEVEL_DATA -> claim cleanup -> peer Snapshot case. This needs real database proof, especially for competing players.

## Round 19 - missing cross-player mutation serialization regression

Existing DO tests cover a single native MOVE post-state transaction, rollback on a forced SQLite write failure, and replay/eviction for representative ACTION types. There are also helper tests for per-player mutation locks and two competing item claims using a fake SQL implementation. Those prove local helper contracts, not the shared-room two-stage concurrency case.

No inspected DO integration test submits Player A's world ACTION, withholds A's LEVEL_DATA, submits Player B's world ACTION, then interleaves their two complete full-level snapshots. No test covers the reversed arrival order, INTERACT's lack of mutation lock, ACTION sequence/worldTime charge when post-state is rejected, or a resync during the accepted-action/uncommitted-snapshot window. Add a real Durable Object WebSocketPair test with two authenticated clients and inspect persisted state, processed-action receipts, claims, events, locks, room sequence/worldTime and both players' final snapshots. This must fail against the current per-player-only lock implementation and pass only after room-wide serialization or deterministic versioned delta handling.

## Round 20 - session close-order test gap

Source and current DO coverage support token rotation, rejection of disconnected authenticated RESYNC/RECONNECT, session attachment identity and publisher stale-generation fencing. The remaining focused test gap is not a demonstrated token bypass: no inspected DO case deliberately permutes both old/new WebSocket close callbacks around replacement, closes the replacement before the stale callback runs, races simultaneous credential rotations, and asserts durable connected state and exactly-once PLAYER_LEFT/publisher notifications. Add real WebSocketPair tests for those permutations and forced transaction rollback. No tests were run during this audit.

## Round 21 - competitive visibility test gap

Existing tests cover event redaction to EVENT_SKIPPED, sequence continuity, radius/LOS visibility and per-recipient competitive snapshots, and reconnect avoids raw unfiltered historical replay. The inspected validator does not cover viewDistance, however, and there is no test proving that a publisher-supplied oversized radius is rejected/normalized before it is stored and consumed by both event and snapshot filters. Add a real DO test with native values 8 and 12, the Darkness value, plus tampered 13 and 64. Assert exact persisted value, visible/invisible event body and recipient snapshot contents. No runtime exploit or test run was performed here.

## Round 22 - competitive disconnect integration test gap

The existing disconnect terminal-state example found in the DO suite is for Survival: it intentionally proves that a disconnected but still ALIVE frozen participant keeps that Survival run open until its state changes. That is not PvP Arena coverage. Inspected tests cover PvP terminal results from death and Deathmatch score-limit persistence, but no live WebSocketPair test was found for Arena/Deathmatch LEAVE rejection, abrupt disconnection, reconnect deadlines, expiry/forfeit, room status, or a match result after eviction. Add deterministic fake-clock DO integration tests for both competitive modes and distinguish Arena last-player-standing from Deathmatch's kill-limit rule.
## Round 23 - final client producer test inventory

The repository inventory contains 47 Core multiplayer-focused test source files. They cover transports, room/session helpers, protocol parity, action policy, RemoteHero mailbox scheduling, native move/combat helpers and UI state/layout/resource contracts. The existence of NativeActorCommandMailboxTest does not prove production submission: the Round 23 search missed the Actor.submitNativeActorCommand() wrapper that now calls the mailbox for delegated COMBAT_REQUEST. A new facade regression exercises that wrapper. The remaining gap is end-to-end coverage from the Worker COMBAT_REQUEST to the exact Android Actor turn/result and peer convergence. The protocol metadata mismatch for restricted USE_ABILITY is also not covered by a producer-versus-contract assertion. Add one source-driven matrix test that maps each Android producer to exact Worker admission and documents intentionally absent actions such as WAIT.

## Round 24 - transport/device acceptance evidence

The test inventory contains Internet protocol tests, LAN invitation/discovery/frame/authority tests (including local socket integration), and Bluetooth codec/controller/facade/provider tests. These are not proof of Android Classic Bluetooth pairing, two-device LAN discovery on real Wi-Fi, host process restart or a complete native playable session over LAN/Bluetooth. Keep radio/physical-device acceptance as a distinct required proof tier.

## Round 25 - rendered UX evidence

Core includes tests for MultiplayerSetupScene, connection flow, lobby back action, RoomLobbyPresentation, screen layout/text formatting and resource contracts. They do not establish rendered full-flow acceptance, screen-reader behavior, tablet/small-screen touch targets or in-game chat/spectator/PvP/Deathmatch results. No current emulator or physical-device render was inspected during this round.

## Round 26 - backend retention and ingress evidence gaps

The server test inventory contains 12 source test/integration files, including message admission, snapshot size, lifecycle/life-state, combat, and a real Durable Object SQLite/WebSocketPair suite. No existing test was found for sustained per-session message rates, invalid-frame floods, processed_actions retention/compaction, native_mob_reward_claims cleanup, idle-room TTL or orphan cleanup after object eviction. Add fake-clock/large-volume DO integration cases, but do not execute them until test approval.

## Round 27 - cross-domain test and CI reconciliation

There are 47 Core multiplayer test source files and 12 Worker test/integration source files. The CI workflow runs three jobs: backend TypeScript/Vitest, Durable Object SQLite integration, and Android JVM/headless/debug APK validation. Workflow path filters include core, android, server, protocol, docs and the active feature branch. The deploy-server workflow also includes the active feature branch and deploys on pushed server/** changes after build/tests; this is a future operational hazard for source repair, not a deployment performed here. The signed APK release workflow is manual-dispatch only.

No current-head CI run was executed or established for the dirty working tree. Prior CI evidence in BUILD_TEST_AND_CI.md predates the current uncommitted 11-E/11-F modifications. There was no deployment, hosted room smoke, emulator run, ADB walkthrough, physical Bluetooth/Wi-Fi, or two-device match in Rounds 23-27. Do not infer these from the existing workflow definitions or unit/integration test files.

## R23 corrective test evidence

The following focused command was forced to recompile and execute after the new facade test and MessageRouter guards were added: :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeActorCommandMailboxTest --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest --no-daemon --rerun-tasks. Result: BUILD SUCCESSFUL; all eight Gradle tasks executed. This is Core JVM test evidence only, not Worker, hosted-service, emulator, radio, physical-device or two-peer acceptance.

