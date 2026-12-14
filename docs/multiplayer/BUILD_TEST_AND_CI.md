## Latest Phase 21-C.1 local verification - 2026-12-07 (COOP snapshot roster minimum)

- Branch: multiplayer-framework-core-14118577486727081892; HEAD: ccf2f9bde93458a3172ad2ef3e84e1250d012829. Existing working tree only; no staged changes, commit, push or deploy.
- Source correction: NativeMoveTransaction now rejects a post-action COOP_DUNGEON snapshot roster with fewer than two players, matching RoomAuthorityRules.COOP_DUNGEON minPlayers=2; maximum remains four.
- New regression: rejectsSinglePlayerSnapshotEvenWhenMoverIsPublisher creates a fully correlated one-player snapshot whose sole player is both publisher and mover. This isolates the roster minimum predicate.
- Forced focused command: :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeMoveTransactionTest --no-daemon --console=plain --max-workers=1 --rerun-tasks. BUILD SUCCESSFUL; 8 tasks executed; NativeMoveTransactionTest 18 tests / 0 failures / 0 errors / 0 skipped.
- Full G2 command: :core:test :core:headlessTest :android:assembleDebug --no-daemon --console=plain --max-workers=1 with process-local ANDROID_HOME and ANDROID_SDK_ROOT set to C:\Users\Magd\AppData\Local\Android\Sdk. BUILD SUCCESSFUL in 1m 44s; 51 actionable tasks (7 executed, 44 up-to-date).
- Core JUnit: 49 XML reports / 481 tests / 0 failures / 0 errors / 0 skipped. Headless: 1 XML report / 2 tests / 0 failures / 0 errors / 0 skipped. Total: 483 tests / zero failures, errors or skipped.
- Android Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,205,955 bytes; SHA-256 C4C56EF0C44B7A00072585157447610B66D0EB9D5E6E1E73FBCD57FECBBACAD9.
- git diff --check passed. No local.properties was created. No exact-head CI, Worker, deployment, emulator/ADB, app install or physical two-device test is claimed. ACTION/MOVE remains fail-closed.
## Latest Phase 21-C.1 local verification - 2026-12-07 (actual Native MOVE post-action snapshot contract)

- Branch multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829. Working tree only; no staging/commit/push/deploy.
- Focused forced run: :core:test --tests NativeMoveTransactionTest --no-daemon --console=plain --max-workers=1 --rerun-tasks. BUILD SUCCESSFUL; NativeMoveTransactionTest 17/17, no failures/errors/skips.
- Related forced focused run: NativeMoveTransactionTest, NativeActorCommandMailboxTest, NativeCombatRuntimeIntegrationTest, LocalRoomAuthorityTest; BUILD SUCCESSFUL. JUnit counts: 17, 22, 124 and 19 tests respectively, zero failures/errors/skips.
- Final G2 command: :core:test :core:headlessTest :android:assembleDebug --no-daemon --console=plain --max-workers=1. BUILD SUCCESSFUL in 3m 11s; 51 actionable tasks (9 executed, 42 up-to-date). Core: 49 XML reports / 480 tests / 0 failures / 0 errors / 0 skipped. Headless: 1 XML / 2 tests / 0 failures / 0 errors / 0 skipped.
- Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,205,970 bytes; SHA-256 6C1E4BCADF888DB11CDAB73F0182CEA45C86DE879F191365460442DE7847A51F.
- git diff --check passed; only normal working-copy LF-to-CRLF warnings. No exact-head CI, Worker, deploy, emulator/ADB, app install or physical multi-device test.
## Latest Phase 21-C.1 local verification - 2026-12-06 (Actor/Render/Actor mailbox bridge; rollback-only)

- Branch: multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829. Working tree only; no stage/commit/push/deploy.
- Forced focused build/test after the bridge implementation: :core:test --tests NativeCombatRuntimeIntegrationTest.nativeMoveStepMailboxTransaction* --tests NativeActorCommandMailboxTest --no-daemon --console=plain --max-workers=1 --rerun-tasks. BUILD SUCCESSFUL in 4m 4s; 8 tasks executed. JUnit: NativeActorCommandMailboxTest 22/22 and the two new transaction tests present at that point, 2/2.
- After adding the rollback-failure terminal regression, reran the focused selection incrementally without --rerun-tasks: BUILD SUCCESSFUL in 36s; 8 actionable tasks (3 executed, 5 up-to-date). Latest JUnit XML: NativeActorCommandMailboxTest 22 tests, 0 failures/errors; NativeCombatRuntimeIntegrationTest 3 matching bridge tests, 0 failures/errors/skips.
- git diff --check passed; output included only normal working-copy LF-to-CRLF warnings.
- Final G2 command on this tree: :core:test :core:headlessTest :android:assembleDebug --no-daemon --console=plain --max-workers=1. BUILD SUCCESSFUL in 1m 58s; 51 actionable tasks (10 executed, 41 up-to-date). Core: 49 XML reports / 474 tests / 0 failures / 0 errors / 0 skipped. Headless: 1 XML / 2 tests / 0 failures / 0 errors / 0 skipped. Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,204,280 bytes; SHA-256 73C1A27A9AA502FDCC03142120825EA0D5BADF23A708703188DFEC9C81E7F8D0.
## Latest Phase 21-C.1 local verification - 2026-12-06 (neutral-floor rollback staging)

- Branch: multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. All changes remain in the uncommitted working tree.
- Focused command: :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.nativeMoveStepMutation* --no-daemon --console=plain --max-workers=1 --rerun-tasks; BUILD SUCCESSFUL, 8 Gradle tasks executed. Four regressions cover staging/rollback, close-default rollback, unexpected unjournalled occupancy mutation, and Cripple-scaled cooldown accounting.
- Final G2 command: :core:test :core:headlessTest :android:assembleDebug --no-daemon --console=plain --max-workers=1; BUILD SUCCESSFUL, 51 tasks (7 executed, 44 up-to-date).
- Core JUnit: 49 XML reports / 471 tests / 0 failures / 0 errors / 0 skipped. Headless: 1 XML report / 2 tests / 0 failures / 0 errors / 0 skipped.
- Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,200,228 bytes; SHA-256 AF3EF1E0995250A9168999FC5FEAF94F3E65E729688D455E8C08A5F18355F437.
- The prior G2 run had six LAN UDP ephemeral-bind errors in the full suite; LanHostDiscoveryTest and the live UDP integration test both passed separately, and this final complete G2 run passed without UDP failures.
- Evidence is local JVM/headless/APK-build only. No exact-head CI, live Worker, deployment, emulator, ADB, app install, LAN/Bluetooth pairing or physical multi-device playtest is claimed. MOVE remains fail-closed: the prepared mutation has rollback only and is not connected to the authority commit/receipt/snapshot/all-peer delivery path.

## Latest Phase 21-C.1 local verification - 2026-12-06 (Unlazy RemoteHero movement RNG isolation)

- Branch: multiplayer-framework-core-14118577486727081892; HEAD remains ccf2f9bde93458a3172ad2ef3e84e1250d012829. Source/test/docs changes are uncommitted.
- Focused RNG regression: :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest.remoteHeroPlainFloorMoveDoesNotAdvanceSharedDungeonRandom --no-daemon --console=plain --max-workers=1 --rerun-tasks. Result: BUILD SUCCESSFUL; 8 Gradle tasks executed.
- Full NativeCombatRuntimeIntegrationTest selection after the change: forced recompilation/execution; BUILD SUCCESSFUL; 8 Gradle tasks executed.
- Unlazy G2 combined verification: :core:test :core:headlessTest :android:assembleDebug --no-daemon --console=plain --max-workers=1. Result: BUILD SUCCESSFUL; 51 tasks, 10 executed / 41 up-to-date.
- Core JUnit: 49 XML reports / 467 tests / 0 failures / 0 errors / 0 skipped. Headless: 1 XML report / 2 tests / 0 failures / 0 errors / 0 skipped.
- Android Debug APK: android/build/outputs/apk/debug/android-debug.apk; 37,197,428 bytes; SHA-256 948F63DFEE479E40ADB8CF7FCCF56E6C78D046DBDA5B62EBE5DC59A8CB46610D.
- Gradle startup had a transient BindException on an earlier attempt before any tasks began. The final run used process-local GRADLE_OPTS including -Djava.net.preferIPv4Stack=true and succeeded. An earlier full Core attempt on the pre-RNG-isolation tree had two Actor cooldown assertions; the later complete run on the current tree passed all 467 Core tests.
- Evidence is local JVM/headless/APK-build only. No exact-head CI, hosted Worker, deploy, emulator, ADB, app install, LAN/Bluetooth pairing or physical multi-device acceptance is claimed. MOVE remains disabled pending G5 transactional side-effect/rollback/commit proof.

## Latest Phase 21-B local verification - room-entry guard and contract tests (2026-11-26)

- Branch: `multiplayer-framework-core-14118577486727081892`; code/test commit `15a40b6265c703ab655026c8d290db0a4d2e2c2b` (local only, unpushed).
- Command: `gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel`, using process-local `ANDROID_HOME` and `ANDROID_SDK_ROOT` set to the configured Android SDK.
- Result: `BUILD SUCCESSFUL`; 58 actionable Gradle tasks (2 executed, 56 up-to-date).
- Core JUnit: 31 XML reports / 302 tests / 0 failures / 0 errors / 0 skipped. Focused lifecycle + resource-contract tests passed; resource-contract suite passed again after unused-import cleanup.
- EN/AR multiplayer resource bundles: 181 unique keys each with exact parity. The new source/resource contract test checks duplicates, empty values, unmatched keys and referenced UI/error keys.
- APK: `android/build/outputs/apk/debug/android-debug.apk`; 37,086,479 bytes; SHA-256 `334F01F021957A18B40DB56E8E17F77E50D51A5AEAEA9043898763345507518B`.
- `git diff --check` passed before the source/test commit. Protected `Hero.java`, `Mob.java` and `WorldSnapshot.java` remain unchanged.
- This is local JVM/build evidence only. No exact-head Actions, emulator/ADB rendering, app install, live Worker, LAN/Bluetooth pairing or physical two-device acceptance is claimed.

## Phase 21-B local Android/Core verification - 2026-11-26

- Branch: `multiplayer-framework-core-14118577486727081892`; source implementation commit `7e1509691c0da232224fc8e2f2aec253637bb39a` is local/unpushed. No exact-head Actions result, push or deployment is claimed.
- Command: `gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel` (process-local `ANDROID_HOME`/`ANDROID_SDK_ROOT`).
- Result: BUILD SUCCESSFUL; 58 actionable Gradle tasks (10 executed, 48 up-to-date).
- Core JUnit: 299 tests / 30 XML reports / 0 failures / 0 errors / 0 skipped.
- EN/AR multiplayer resource bundles: 132 unique keys each, exact parity, no duplicate keys.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`; 37,077,213 bytes; SHA-256 `3D7E67DB03B6E20D379E333E621DE3204E25FE4C8F23D5B29DEF11D7E8171683`.
- `git diff --check` passes. Protected `Hero.java`, `Mob.java` and `WorldSnapshot.java` are unchanged.
- Arabic rendered emulator inspection: Pixel_7_Pro in portrait and forced landscape for transport/setup Host/Join surfaces. English, tablet, comprehensive touch/accessibility, full server-backed lobby/reconnect, live Worker, LAN/Bluetooth and physical two-device acceptance remain NOT RUN.

## Phase 21-A local Android/Core verification - 2026-11-25

- Branch: multiplayer-framework-core-14118577486727081892; implementation commit 6c82c9d4622abea5ed0ed8eca2c9edda9a509352. Source and docs remain local/unpushed; no hosted exact-head Actions result is claimed.
- Command: gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks.
- Result: BUILD SUCCESSFUL; 58/58 actionable Gradle tasks executed.
- Core JUnit: 287 tests / 29 XML reports / zero failures / zero errors / zero skipped.
- Focused Phase 21-A: layout 5/5, mixed-direction formatter 3/3 and setup IPv4 validation 2/2; 10/10 total.
- Debug APK: android/build/outputs/apk/debug/android-debug.apk; 35,279,728 bytes; SHA-256 D82D03BB865269EB9F29729B8D3C7D4F85741FF80BEEE69E75BDC8D6704A3914.
- SDK discovery used process-only ANDROID_HOME/ANDROID_SDK_ROOT pointing at the configured local SDK; no local.properties or machine-wide environment change was added.
- git diff --check passed. EN/AR multiplayer bundles have 125 unique keys each with exact parity. No Worker/protocol/server source changed.
- This is local JVM/build evidence only. It does not prove rendered UI, Android touch/safe-inset behavior, a live Worker room, LAN/Bluetooth pairing or a physical two-device session. Emulator-visible RTL/English and cleanup acceptance remain Phase 21-B.

## Phase 18 current-scope closeout verification - 2026-11-25

- Branch: `multiplayer-framework-core-14118577486727081892`. Source/test baseline: `b4b08daf9a899791c1d4bb884f33583191139f37`; the documentation closeout remains local and unpushed. No hosted exact-head CI result is claimed.
- Backend: npm run build PASS; npm test PASS, 484/484 Vitest tests across 9 files plus schema/protocol/routing/payload guards.
- MatchRoom: 122 integration tests, included in the 484 full backend count; competitive policy suite adds 11 tests.
- Actual Workers Durable Object SQLite: 28/28 PASS. Real WebSocketPair regressions cover target-lock contention, four-client simultaneous lethal PvP results with one MATCH_END, terminal write rejection, one-use REVIVE rollback/retry/replay/contention, publisher disconnect/handoff/rebase/reconnect and two authenticated-but-disconnected sockets denied RESYNC/RECONNECT with SESSION_NOT_ACTIVE.
- FOV/session audit: current token plus connected=1 is required at message admission and again inside RECONNECT before snapshot creation. Dynamic event coordinates include from/to/transitionPos; visible lethal Mob events survive post-commit Mob deletion, while hidden/unknown positions fail closed. Recipient-specific snapshots, event replay suppression, reconnect and stale/disconnected sessions are covered.
- Android/Gradle forced re-run for closeout: `test :core:headlessTest assembleDebug --no-daemon --rerun-tasks --console=plain` - BUILD SUCCESSFUL, 60/60 actionable tasks; Core JVM 261/261 across 24 XML reports and original-SPD Headless 2/2 in one additional XML report; 263 total tests, zero failures/errors/skips. Debug APK 35,268,168 bytes; SHA-256 `7143C1844E7748DD1491DEC2D5B527AD659D724DE0D15283F28924DF3DCFA443`. No Java/Android source changed.
- Headless integration proves original SPD generation and Actor scheduler registration, not a deployed per-room simulation service.
- Trusted simulation gate: PHASE18_B_TRUSTED_SIMULATION_GATE.md describes the selected one-container-bound-Durable-Object/one-native-Java-process-per-room architecture and acceptance suite. Cloudflare Containers API returned HTTP 401 requiring Workers Paid; Docker CLI is absent locally. No plan upgrade, purchase, container image or service was created.
- Static tiles, transitions, visited/mapped state, native metadata and shared seed remain exposed under participant-elected Level Publisher authority. This is the single explicit Phase 18 exception: trusted simulation and recipient-private static-map disclosure are deferred until after Phase 22; current FOV does not provide static-map secrecy.
- No production Worker smoke, deployment, Android app launch, emulator/ADB, LAN/Wi-Fi, Bluetooth or physical two-device test is claimed. Exact-head CI remains required after commit; device/network acceptance remains Phase 23.
## 1. Scope

This document records commands and workflow configuration inspected at the documentation audit HEAD. It distinguishes local source checks, backend compilation/tests, Android JVM tests/debug APK compilation, live Cloudflare Worker deployment/smoke test, and physical two-device playtest. These are different evidence levels.

## Current Phase 14-A Closeout Verification — 2026-11-18

This section records local and exact-head CI evidence for the closed Phase 14-A implementation. Final source/test HEAD `0f0d84e24ecbdc3253ae17d6a2d613c4513cac28` passed all three jobs in [GitHub Actions run 1285 / 44353955443](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44353955443): Backend typecheck/tests, Android Debug APK compilation and real Durable Object SQLite rollback/eviction.

- **Branch:** `multiplayer-framework-core-14118577486727081892`; no other branch, PR or merge is part of this work.
- **Complete SNAPSHOT byte policy:** Android's unchanged limit is **16,777,216 bytes**. Server cap is **16,252,928 UTF-8 bytes (15.5 MiB)**, leaving 512 KiB. `snapshot-size.ts` counts JSON.stringify-compatible UTF-8 bytes; it pre-counts nested payload before serialization and checks the complete escaped outer envelope before sending. Oversize fails with `SNAPSHOT_TOO_LARGE`.
- **Atomic preflight:** LEVEL_DATA, ACTION, JOIN_ROOM, READY, MATCH_START and projected floor transitions are measured before their transaction/floor state commits. Initial WebSocket handshake and authenticated reconnect admission also preflight before token rotation or accepting the socket; oversize returns HTTP 413 `SNAPSHOT_TOO_LARGE`. Oversized candidates roll back. RECONNECT/RESYNC and room-resume failure paths surface explicit errors. Lifecycle-v1 snapshots are restricted to connected durable room members.
- **Inbound frame guard:** text frames above 16 MiB UTF-8 are rejected before JSON parsing. Android cap is unchanged.
- **Replay:** full snapshots contain the newest 200 events in ascending sequence order; older LifeLink proof/evidence rows remain in SQLite. Regression keeps all 515 stored rows while RESYNC sends 200.
- **Backend:** `npm test` — all schema/routing/protocol guards and **380 Vitest tests / 6 files passed**. `npm run build` / TypeScript passes. `server/tsconfig.json` uses `noEmit:true` to avoid generated JS in the source tree.
- **Real Durable Object:** Workers + Durable Object SQLite integration — **17/17 passed**.
- **Android:** `gradlew.bat test assembleDebug --no-daemon --console=plain` — **BUILD SUCCESSFUL**, 57 tasks; 11 core JUnit XML reports / **159 tests / 0 failures / 0 errors / 0 skipped**.
- **Debug APK:** `android/build/outputs/apk/debug/android-debug.apk`; 36,949,480 bytes; SHA-256 `A05D0A2B1FE4A0C8AD36402935594E548222CCF533939DE7DF9355836BE5190C`.
- **SDK environment:** process-local `ANDROID_HOME` and `ANDROID_SDK_ROOT` used `C:\\Users\\Magd\\AppData\\Local\\Android\\Sdk`; no global environment or `local.properties` changed.
- **Maximum-collection fixture:** 100×100 cells, 512 mobs, 10,000 heaps/traps/plants/visited/mapped positions, four players, 2,060 stored events and 200 transmitted replay events. Inner level JSON **13,631,699 bytes**, complete LEVEL_DATA **14,613,062 bytes**, complete SNAPSHOT **15,664,067 bytes**; 588,861 bytes below server cap and 1,113,149 bytes below Android cap.
- **Byte boundary regressions:** exact 15.5 MiB accepted and one-byte-over rejected; oversized nested JSON rejected before serialization; JSON/UTF-8 parity verified for Arabic, accents, emoji, lone surrogates and escaped controls.
- **Evidence boundary:** no production Worker, hosted live room/session, emulator UI or physical two-device match is claimed.

## Phase 14-B1 local verification - 2026-11-18

- Command: gradlew.bat test assembleDebug --rerun-tasks --no-daemon --console=plain.
- Environment: process-local ANDROID_HOME and ANDROID_SDK_ROOT pointed to the configured Android SDK. No repository local.properties or machine-wide environment variable was written.
- Result: BUILD SUCCESSFUL, 57 Gradle tasks executed. Core JUnit reports: 11 XML files / 161 tests / 0 failures / 0 errors / 0 skipped.
- Debug APK: android/build/outputs/apk/debug/android-debug.apk, 35,210,270 bytes; SHA-256 C1789E2DC63CD543ECFDF461A202D96B5BD5A59D580B9E90B3320BAC44F59D18.
- Targeted forced run of MultiplayerReconnectLifecycleTest and InternetTransportProtocolTest also passed before the full suite.
- This is local JVM/build evidence only. No exact-head GitHub Actions run exists until this change is committed and pushed. The command does not test a deployed Worker, Android radio/network transitions, background/screen-off behavior, or rendered UI.
## Phase 18-A local verification - 2026-11-21

- Branch: `multiplayer-framework-core-14118577486727081892`; implementation is based on the exact parent HEAD at Phase 17 closeout.
- `cd server && npm run build` - PASS.
- `cd server && npm test` - PASS: protocol/schema/routing/payload guards and **424 Vitest tests across 8 files**.
- Focused PvP/mode policy tests: **84/84** across `mode-rules.test.ts` and `lifelink-death.integration.test.ts`.
- The integration cases verify Co-op player-target rejection; rejection of a non-member PvP defender in a lifecycle-v1 room; valid native PvP forwarding only after both members and their native pre-states are validated; and rejection of ordinary PvP Arena/Deathmatch actions when persisted state is not ALIVE or HP is not positive.
- `cd server && npx vitest run --config vitest.durable-objects.config.mjs` - PASS: real Workers Durable Object SQLite, 1 file / 19 tests, including the Phase 18-A Deathmatch min/max/room-state/capacity-integrity regression.
- **Exact-source-head CI:** [run 44943258563](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44943258563) passed 3/3 jobs on `f81c6bfb1510c22a724dbb11c326ade85d0789c0`: Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android JVM tests + Debug APK. Deployment workflow [run 44943258545](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44943258545) succeeded on the same source commit; no live Worker/WebSocket smoke test is claimed.
- **Scope boundary:** no actual Deathmatch auto-respawn, kill/death scoring, winner resolution, FOV audit or production Worker smoke test is claimed. Those remain 18-B (live service acceptance remains the later service gate).

## 2. Backend package

Working directory: server/

Inspected server/package.json:

| Script | Command | Purpose |
|---|---|---|
| build | tsc | Compile/type-check TypeScript according to tsconfig.json. |
| test | node scripts/validate-phase7-native-mutation-schema.mjs && node scripts/validate-spirit-arrow-schema.mjs && node scripts/validate-publisher-handoff-schema.mjs && node scripts/validate-phase10-protocol-enums.mjs && node scripts/validate-phase10-routing.mjs && vitest run | Run six static native/schema/protocol/routing/payload contracts, then Vitest. |

Normal backend validation sequence from repository root:

1. cd server
2. npm ci
3. npm run build
4. npm test

npm ci is the CI installation command and uses package-lock.json. Use the package scripts rather than inventing a second command path. Run the full suite after changing shared validators, action admission, protocol shape, or persistence behavior.

Backend dependencies inspected:
- Runtime dependencies: none declared in dependencies.
- Development dependencies: Cloudflare Worker type definitions, TypeScript, Vitest.
- Node version in CI: 20.

## 3. Android / Java build

From repository root, the CI Android job executes:

    ./gradlew test assembleDebug --no-daemon

The job:
- uses Temurin Java 17;
- makes the Gradle wrapper executable;
- runs participating JVM tests;
- assembles the Android debug APK;
- uses the multi-module Gradle graph (:SPD-classes, :core, :android, platform/service modules).

The core module is a Java library and uses libGDX headless runtime for JVM tests. Android is an application module depending on :core and includes native libGDX libraries during packaging.

Run focused tests only when the relevant Gradle task/test filter is known and appropriate; the full workflow command remains the baseline acceptance check.

## 4. Branch CI workflow

File: .github/workflows/multiplayer-ci.yml
Workflow name: Multiplayer Branch Validation.

### Triggers

- Push to multiplayer-framework-core-14118577486727081892.
- Pull requests with configured path filters.
- Relevant source, schema, Gradle, workflow, project-memory, and multiplayer documentation paths are included.
- Batch 1 adds docs/multiplayer/** to both push and pull-request path filters so edits to this documentation set receive the branch validation workflow.

### Jobs

| Job | Environment | Steps | Evidence produced |
|---|---|---|---|
| server — Backend typecheck and tests | Ubuntu, Node 20 | npm ci, npm run build, npm test in server/ | Backend typecheck, static schema check, Vitest suite |
| android — Android debug APK compile | Ubuntu, Temurin Java 17 | Enable wrapper, ./gradlew test assembleDebug --no-daemon | JVM tests and debug APK compilation |
| durable-object-sqlite — Durable Object SQLite rollback and eviction | Ubuntu, Node + Workers runtime test runner | Run server/src/match-room/durable-object-sqlite.integration.do.mjs | Real DO SQLite commit/rollback, eviction/reconstruction and publisher-handoff evidence under local Workers runtime |

Concurrency group is branch/ref-scoped and cancels an older in-progress run when a newer run for the same ref starts. Permissions are read-only contents: read.

### Documentation-triggered runs

A docs-only commit can trigger backend and Android jobs. That confirms the repository still builds/tests at that exact commit and the workflow path configuration includes the docs. It does not mean the docs are parsed by tests or every statement in them has been semantically proven.

## 5. Deployment workflow boundary

File: .github/workflows/deploy-server.yml

Observed triggers:
- push to `master`, `main`, or `multiplayer-framework-core-14118577486727081892` when `server/**` or `.github/workflows/deploy-server.yml` changes;
- manual workflow_dispatch.

It runs `npm ci`, backend build/tests, provisions `MAGD_JWT_SECRET` through `wrangler secret bulk`, then runs `wrangler deploy` for Worker `spd-multiplayer-backend` using the Cloudflare API/account secrets.

A push to `multiplayer-framework-core-14118577486727081892` that changes `server/**` automatically triggers this deployment workflow; a green multiplayer CI run and a Worker deployment are separate workflows. This was observed after push of `7eb49092a7b61ed88e2db94d3976a7b33aef65a9`: deployment run [44930275971](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44930275971) completed successfully, including `wrangler deploy`. No live Worker health check, hosted-room WebSocket smoke, or compatibility test was run; production/service acceptance remains incomplete until Phase 22. Do not infer live functionality from a successful deployment.

## 6. Historical evidence captured at the 2026-11-08 documentation audit (superseded by Section 9)

| Item | Value |
|---|---|
| Documentation audit HEAD | 1c48f0e5c70c9e774a3931ee08e332c7c79d8220 |
| Parent / gameplay code tested SHA | b9ad0739d10d6a4125fb6ea084d6d072b2699810 |
| Exact HEAD branch workflow | [41490481958](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41490481958) — success |
| Previous gameplay SHA workflow | [41489794307](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/41489794307) — success |
| Phase 8 | Complete for implementation and automated acceptance |
| Phase 9 | Complete for implementation and automated acceptance under the explicit fail-closed support boundary |
| Phases 10–23 | Open |
| Live Worker smoke test | Not claimed |
| Physical two-device playtest | Not claimed |

The 2026-11-02 GPT checkpoint records 560 backend test executions across four files with mirrored TypeScript/JavaScript suites. Do not report that number as 560 unique test scenarios. The exact-HEAD workflow above is the current documentation commit's CI result.

## 6.1 Source-refactor Stage 1 verification

| Item | Evidence |
|---|---|
| Source implementation commit | `8a0a9f4f275f1a450aec066865d182de0f21125b` |
| Import correction commit | `4119263d9cc4dd5b230c551897b37dc4391417cf` |
| Exact-HEAD CI | [Run 42479978278](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42479978278) — success |
| Backend job | TypeScript build and full backend tests — success |
| Android job | JVM tests and debug APK compile — success |
| Source preservation | 200 declarations moved; all 118 previously public named exports retained through `index.ts`; MatchRoom and Worker default fetch retained |
| Protected files/config | Hero.java, Mob.java, WorldSnapshot.java, protocol/schema.json and Wrangler config unchanged |
| Deployment/device evidence | No live Worker deployment or physical multiplayer test claimed |

The first Stage 1 CI attempt exposed invalid relative imports from the new `index.ts` facade. Those 14 paths were corrected in the import-fix commit above; the successful run is tied to the corrected exact source SHA, not the failed intermediate commit.

## 7. Minimum validation matrix by change type

| Change | Minimum check before completion |
|---|---|
| Worker validator/action admission | TypeScript build, full backend tests, positive/negative tests, replay/malformed/stale pre-state tests |
| SQL schema/migration | Backend tests for schema migration and legacy rows; idempotent initialization; action/claim/event consistency |
| Message envelope/schema | Static schema script, backend build/tests, Java tests, parser/serializer parity and exact routing |
| Native Hero/Mob/Actor behavior | Core JVM tests, native runtime integration tests, backend validator tests, Android debug build |
| Snapshot capture/restore | Snapshot validation, round-trip/idempotency/rollback tests, Worker full-snapshot validation |
| Transport implementation | Framing/handshake/failure tests, matching-server integration, physical-device tests for device APIs |
| Connection/setup UX | Navigation and validation tests, failure/timeout/permission handling, truthful connection-state check |
| Mode enforcement/FOV | Server rule tests, client reconciliation/render tests, cross-client visibility and end-condition tests |
| Deployment config | Authorized deployment, deployed health/WebSocket smoke test, compatibility check and rollback plan |
| Documentation-only change | Verify exact files/references at HEAD; branch workflow should remain green when docs path filters match |

## 8. What CI does not prove

The current branch workflow does not:
- deploy a Cloudflare Worker;
- test the Worker endpoint currently hardcoded in setup against the exact branch code;
- verify Android Bluetooth runtime permissions or device pairing;
- verify LAN discovery across actual network interfaces/subnets;
- verify Internet WebSocket handshake through real network intermediaries;
- create a room from two physical devices;
- verify complete Co-op, PvP, Deathmatch, or Survival playability;
- prove every schema enum or action enum is implemented end to end.

Use separate deployment and user-led device-test records for those criteria. Phase 22 is the broad automated/deployed-service preflight; Phase 23 is the final physical-device playtest led by the user.


## 6.2 MatchRoom Stage 2 source extraction

Stage 2 separates the MatchRoom implementation into `server/src/match-room/` internal layers and retains `server/src/index.ts` as the stable Worker main and compatibility facade. The final exported Durable Object class is still named `MatchRoom`; the Wrangler binding/class_name and SQLite migration configuration are unchanged. The initial TypeScript attempts exposed a surplus class-closing brace, duplicate protocol-type imports and missing type imports; those were corrected without changing the extracted method bodies or handlers.

| Item | Evidence |
|---|---|
| Stage 2 source parent | `8b679910fcc76e6474c7ca81d066da8bc670735d` |
| Stage 2 implementation chain | `78e80177d9fb508f90c99879a0097e97c0fb929c`, `0651fb1ab97cb6006d41f8916e7daa5fb8058fc7`, `92661b809a84cc524ee76ce092061a87855721c0`, `237577f1e8c68a3f052b36fcac64cd7efc07918d` |
| Exact-HEAD CI | [Run 42483052104](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42483052104) — success |
| Backend job | TypeScript build and full Backend tests — success |
| Android job | JVM tests and debug APK compile — success |
| Root Worker entry | `server/src/index.ts` — 51 lines; default Worker fetch and public re-exports retained |
| Durable Object class | One exported `MatchRoom`, defined in `server/src/match-room/index.ts` |
| Protected source/config | No Java files, `protocol/schema.json` or `server/wrangler.jsonc` changed |
| Deployment/device evidence | No live Worker deployment or physical multiplayer test claimed |

A green branch CI run does not mean the Worker was deployed or a live room was tested.


## 6.3 Worker entry integration and Stage 3 parity

Stage 3 keeps `server/wrangler.jsonc`'s `main: src/index.ts` stable while moving the default request router into `server/src/worker.ts`. The root facade re-exports the default handler and retains all original named validator/helper exports plus `MatchRoom`. `server/src/entrypoint.test.ts` checks room routing, exact Request forwarding, `DEFAULT_ROOM` fallback, the non-room information response and the root Durable Object export.

The source-preservation audit reconciled all 200 original top-level declarations before the original `MatchRoom` class against the 15 destination modules using normalized declaration-text comparisons: 200/200 matched without text differences. The 118 historical validator/protocol/helper exports and the `MatchRoom` named export remain available. The separate Stage 2 inheritance chain still contains a single `MatchRoom` class and shares one Durable Object instance.

Exact-HEAD Stage 3 CI [run 42486485451](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42486485451) passed on `a513327caf7e500d8416befae8c04a984a4bbc18`: the Backend typecheck/build and full tests (including schema validation) succeeded, and Android JVM tests plus debug APK compilation succeeded. Backend reported 568 executions across six test files; generated/mirrored TypeScript and JavaScript outputs mean this is not 568 unique source scenarios. A green workflow is not a live Worker deployment or a physical-device multiplayer result. The deploy workflow remains scoped to `master`/`main` pushes or manual dispatch.

## 9. Historical verified branch checkpoint — 2026-11-13

- Repository/branch: `majd7772233-a11y/shattered-pixel-dungeon-ar` / `multiplayer-framework-core-14118577486727081892`.
- Gameplay/test baseline: `bc6c46b03fee040ff20311adb473b19ff78e9bb7`; exact code/test workflow [43472587588 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588).
- Backend: 8 Vitest files, 682 executions passed (mirrored JS output is not a unique-source count).
- Android: JVM tests and Debug APK passed.
- Workers runtime: 3 real Durable Object SQLite integration tests passed.
- Re-run CI on the live branch HEAD before any later edits; green branch CI does not deploy the production Worker.
- Backend: TypeScript build passed; 8 Vitest files; 682 test executions passed. Generated/mirrored TS/JS outputs mean this is not a count of unique source scenarios.
- Android: `./gradlew test assembleDebug --no-daemon`; JVM tests passed and `assembleDebug` completed with `BUILD SUCCESSFUL`.
- Workers runtime: one integration file, 3 tests passed against real Durable Object SQLite, covering rollback/replay across eviction, publisher handoff after persisted snapshot and pending-combat closure, and reconstruction after eviction.
- Phase 9: complete for implementation and automated acceptance. XP level-up/item callbacks, advanced Monk callbacks, RemoteHero/player LifeLink and unsupported item/Buff effects remain fail-closed.
- Phase 10: closed at exact-head SHA f2d79038d1e420461be7a1956471324de5c1ef74 / CI 43618725089. At that historical Phase 10 checkpoint, Phase 11 was eligible but had not started.
- CI does not deploy this branch. The deploy workflow is scoped to master/main changes or manual dispatch. A green branch run is not a production Worker smoke test, rendered projectile evidence or physical two-device gameplay; Phases 22–23 own those checks.



## 10. Phase 10-A canonical protocol enum/version check

The backend npm test command now invokes server/scripts/validate-phase10-protocol-enums.mjs before Vitest. The script compares Java MessageType and NetworkActionType to the ordered schema enums, checks the 1.0.0 protocol version/default against NetworkMessage.java, and verifies that the existing nativeMutationAction allowlist remains a subset of declared Java actions. It is a static contract guard, not proof that every message/action has a Worker handler or an end-to-end client path.

Exact implementation SHA d8938190960af64d6efc70f4625a7411bfa3b7de passed [GitHub Actions run 43485367695](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43485367695): Backend build and tests, Android JVM/debug-APK compilation, and Durable Object SQLite rollback/eviction tests all succeeded.

## Phase 10-B — outer-message routing admission

Backend `npm test` now runs six static guards before Vitest. The added `validate-phase10-routing.mjs` compares the exact Java/schema 25-message vocabulary with the Worker’s eight explicit inbound and 17 known non-inbound classifications, checks that the route list matches the Worker dispatch branches, checks explicit Worker branch tokens for all 23 actions, and protects the fail-closed INVALID_ACTION default. `message-admission.test.ts` covers malformed envelopes, optional field types, version mismatch, nested malformed payloads, unknown messages and known non-inbound messages.

The gate is part of the ordinary `npm test` path, not a separate CI-only check. The Android workflow continues to run `./gradlew test assembleDebug --no-daemon`; this Phase 10-B slice did not change Java code. Exact-head Actions status must be checked after every resulting commit. A pure admission-helper test is not a deployed Durable Object WebSocket lifecycle test.


### Phase 10-B exact-head CI result

Corrected implementation SHA `d16be138d74bb9930777f5352efbeae3291070c6` passed [Actions run 43494769215 — all three required jobs succeeded](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43494769215). Backend TypeScript build and 708 Vitest executions across 10 files passed; the routing guard reported eight Worker inbound types, 17 known non-inbound types and 23 explicit Worker ACTION branches. Android JVM/Debug APK and all three Durable Object SQLite rollback/eviction tests passed. The successful SHA also preserves the established handler exception message contract used by transaction rollback tests.


## 10-C exact-head CI result

The Phase 10-C source/test baseline 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5 passed [GitHub Actions run 43512831773](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43512831773). All three jobs completed successfully:
- Backend typecheck/build and 10 Vitest files / 708 executions passed.
- Android JVM tests and ./gradlew test assembleDebug --no-daemon completed with BUILD SUCCESSFUL.
- Three Durable Object SQLite runtime integration tests passed.
The 708 backend executions include mirrored generated TypeScript/JavaScript tests and are not 708 unique source scenarios. These results do not represent a production Worker deployment or a physical-device test.

## 10-D exact-head verification — typed PLAYER_LEFT route

The expanded PLAYER_LEFT behavior test first passed through the original default/legacy route on pre-migration test-only SHA `6e5ea7c88ba0238d46c3d728ca0fb4437d3f3630`, CI [43521307026](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43521307026), with all three jobs green. This is the old-behavior proof required before changing route ownership.

Final implementation/test SHA `cc61c68625f587576ca530aef3354bfaffe9e140` passed exact-head CI [43522055301](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43522055301):
- Backend typecheck/build: 10 Vitest files / 708 executions passed;
- Android: JVM test suite and Debug APK compilation passed; log ends with `BUILD SUCCESSFUL in 1m 1s`;
- Durable Object local Workers runtime: 1 test file / 3 SQLite integration tests passed.

An intermediate implementation/test run (43521714424) failed at Java test compilation because the new legacy-refusal assertions referenced a TestTransport fixture that had not been retained in the test method. The fixture was corrected in the final SHA and the exact-head full CI rerun passed. No assertion was removed or relaxed.

At that historical 10-D implementation SHA, the Android test class contained 64 @Test methods and verified the bounded PLAYER_LEFT migration. The later 10-E closeout contains 67 @Test methods and completes the agreed route/payload acceptance; see §11. Production Worker deployment and physical-device gameplay are still not claimed.


## 11. Phase 10-E exact-head closure verification — 2026-11-14

Exact implementation/test SHA f2d79038d1e420461be7a1956471324de5c1ef74 passed [Actions run 43618725089](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089), with all three required jobs successful:

- Backend typecheck/build, six static guards and 10 Vitest files / 708 executions passed. Routing contract output: eight Worker inbound message types, 17 known non-inbound types, 23 Worker ACTION branches and 25 explicit Android route decisions. ACTION field contract output: 23 per-action envelopes, 361 Worker-consumed field names (346 source-referenced in Java producer files and 15 Worker-only), 18 required native snapshot fields.
- Android JVM suite and ./gradlew test assembleDebug --no-daemon passed; build log ends with BUILD SUCCESSFUL. NetworkProtocolParityTest contains 15 tests; NativeCombatRuntimeIntegrationTest contains 67 @Test methods.
- Durable Object Workers runtime passed all three SQLite rollback/eviction integration tests.

The 708 backend executions include mirrored/generated TypeScript/JavaScript and are not 708 unique source scenarios. CI does not deploy the production Worker and does not count as a physical two-device test. Phase 10 is closed for implementation/automated acceptance; at this historical CI checkpoint, Phase 11-A had not started. WAIT/USE_ABILITY are declared but non-emitted by Android and remain fail-closed; Android CHAT remains explicitly non-routed.


## Phase 11-A characterization test gate — 2026-11-14 (exact-head CI verified)

Starting audited branch HEAD `3a1924c7e482757543b2500dda86b1d3e94960af`; final Phase 11-A code/test SHA `1aa62a881dfef122256be253e2c96fd94eddcdea` passed exact-head [CI 43641719063](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43641719063), all three jobs green:
- Backend TypeScript build + six static guards + 10 Vitest files / 718 executions passed.
- Android JVM suite and Debug APK compilation passed (`BUILD SUCCESSFUL`).
- Durable Object Workers runtime: 3 SQLite integration tests passed.

The test-only change adds five Worker MatchRoom scenarios in `server/src/match-room/lifelink-death.integration.test.ts` and three Android JVM tests in `NativeCombatRuntimeIntegrationTest.java` (67 → 70 methods); `NetworkProtocolParityTest` remains at 15 methods. CI run 43641470951 on the earlier intermediate test commit exposed malformed Java JSON escaping; commit `1aa62a88` fixed the literals and added explicit Hero HP/position non-mutation assertions. No Worker handler/validator/SQL, Android runtime class, protocol or native game source changed. This closes only the Phase 11-A characterization gate; parent Phase 11 remains OPEN.

## Phase 11-B — event reliability and idempotent ACTION closeout (2026-11-15)

Code/test SHA `2574489ff25e6f1fedc1e21718161bc5a7a1b230` passed exact-head [CI 43731016036](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43731016036); all three jobs succeeded.

- **Backend:** TypeScript build and 10 Vitest files / 740 reported executions passed.
- **Android:** latest local full-suite run: 132 core JVM tests, 0 failures/errors/skips; Debug APK assembleDebug passed. Current test inventories: NativeCombatRuntimeIntegrationTest.java 78 @Test methods, NetworkProtocolParityTest.java 20, MultiplayerReconnectLifecycleTest.java 3.
- **Durable Object Workers runtime:** four real SQLite integration tests passed.
- **Coverage added/updated:** contiguous replay ordering, gap/malformed-row rejection without watermark advance, stale/incomplete snapshot safety, exact-request fingerprint replay, changed/cross-player request conflict, migration compatibility, delegated authority completion identity, concurrent exact retry and atomic rollback/after-commit broadcast behavior.
- Historical Phase 12-A-only checkpoint before Phase 12-B: Phase 11 remains closed; TypeScript noEmit PASS; backend source-only Vitest 5 files / 370 tests PASS; Cloudflare Workers Durable Object SQLite runtime 1 file / 5 tests PASS; protocol guards 25 messages / 23 actions; Gradle core JVM tests and assembleDebug PASS. The Phase 12 local evidence is recorded immediately below, including the forced 132-test Android rerun and the additional migration/atomicity/publisher-loss runtime regressions.

## 12. Phase 12-A / Phase 12-B local verification checkpoint — 2026-11-16 (worktree, not CI)

Initial Phase 12-A/12-B worktree checkpoint before commit/push: baseline `836d4e4739bba3877a1ce04df75b8a30ab0655ee` on `multiplayer-framework-core-14118577486727081892`, matching `origin` at start. At that initial checkpoint the changes were uncommitted and exact-head branch CI had not yet run; the later commit and exact-head CI result are recorded below.

- Backend TypeScript noEmit: PASS.
- Backend npm test: 5 Vitest files / 372 tests PASS; all six protocol/routing/payload guards pass, including 25 outer message types and 23 ACTION types.
- Real Cloudflare Workers Durable Object SQLite runtime: 1 file / 14 tests PASS. Includes eviction/reconstruction, cursor/status/worldTime restore, contiguous replay, snapshot fallback, retention, legacy schema upgrade, atomic LEVEL_DATA rollback/retry and publisher revocation when the native snapshot is missing.
- Android forced rerun: `.\gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks` completed BUILD SUCCESSFUL. XML reports: 10 files / 132 core JVM tests / 0 failures / 0 errors / 0 skipped. `android/build/outputs/apk/debug/android-debug.apk` was generated.
- Gradle reported pre-existing deprecated API/unchecked-operation notices and that it will not be compatible with Gradle 10; there were no build/test failures.

At that initial pre-commit worktree checkpoint, local green tests did not yet establish exact-head CI, deployed Worker readiness or physical-device multiplayer acceptance. Phase 12 implementation (versioned migrations, full LEVEL_DATA transactionality and token-fenced publisher loss/handoff) was subsequently committed and pushed; exact-head CI 43921670336 passed all three required jobs, and the final requested source review closed Phase 12 for implementation/automated acceptance.

## Phase 12 exact-head CI confirmation - 2026-11-16

Implementation/test commit `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8` on `multiplayer-framework-core-14118577486727081892` passed exact-head GitHub Actions [run 43921670336](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43921670336), triggered by push; all three required jobs completed successfully:

- **Backend typecheck and tests:** TypeScript build and backend test job PASS.
- **Android debug APK compile:** Java unit tests and debug APK compile PASS.
- **Durable Object SQLite rollback and eviction:** real Workers SQLite rollback/eviction recovery job PASS, including schema migration, atomic LEVEL_DATA and publisher recovery regressions.

The same committed tree passed local TypeScript noEmit, backend 5 files / 372 unique source tests (744 reported executions including mirrored/generated JS), real Durable Object SQLite 1 file / 14 tests, Android 10 XML reports / 132 core JVM tests (0 failures/errors/skips) and `assembleDebug` (`BUILD SUCCESSFUL`). This is exact-head automated CI, not a production Worker deployment or physical two-device gameplay test. The requested final Phase 12 source review is complete; Phase 12 is CLOSED for implementation and automated acceptance.

## Phase 13 current local verification (2026-11-17; partial worktree)

The following local checks apply to the Phase 13 source/test commit `7a75b493124f99a773b23d089a2ee8d3ded2ebd6` on the permitted branch:

- Backend TypeScript `npx tsc --noEmit --pretty false`: PASS.
- Backend `npm test`: 10 files / 744 reported executions, representing 372 unique TypeScript source scenarios plus generated JavaScript mirrors: PASS.
- Real Cloudflare Workers Durable Object SQLite integration `src/match-room/durable-object-sqlite.integration.do.mjs`: 1 file / 15 tests: PASS.
- Android `:core:test --no-daemon --console=plain --rerun-tasks`: BUILD SUCCESSFUL; 10 JUnit XML reports / 137 tests / 0 failures / 0 errors / 0 skipped.
- The full `test assembleDebug --no-daemon --console=plain --rerun-tasks` command passed on 2026-11-17: 57 actionable tasks, 137 core JVM tests with zero failures/errors/skips, and Debug APK assembled. APK is 35,197,092 bytes; SHA-256 `83C3104CBCA9B31B0C01D6F8A80F1A6C27B8984C2B5BB33938AC6570720EE371`. Re-run after the in-game lobby UI is integrated.
- Exact-head GitHub Actions [44100890572](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44100890572) passed Backend, Android and Durable Object SQLite jobs for commit `7a75b493124f99a773b23d089a2ee8d3ded2ebd6`.
- No production Worker deployment or physical two-device test is claimed.


## Historical intermediate Phase 13 lobby integration checkpoint (2026-11-17; superseded below)

This was the intermediate lobby-only checkpoint before owner-loss/rejoin acceptance was added. It is superseded by the current owner-loss/rejoin continuation below. The earlier APK/hash and CI run remain historical evidence for commit `7a75b493124f99a773b23d089a2ee8d3ded2ebd6` only.

- Backend `npm run build`: PASS. `npm test`: PASS, 10 Vitest files / 744 reported executions (372 unique TypeScript source scenarios; generated JavaScript mirrors are build outputs).
- Real Workers Durable Object SQLite integration: PASS, 16/16 tests. Phase 13 additions cover simultaneous JOIN_ROOM/MATCH_START, cancellation with all-member READY reset, successful synchronized start, MATCH_START/ROOM_STATE broadcasts, late-join refusal and post-start cancellation refusal.
- Debug APK: 35,202,307 bytes; SHA-256 `C2E40AA02A5161082EE2A196312F7B24AABDB82857019EFA1F20F50277C3C05B`.
- This is an intermediate pre-handoff checkpoint; the later owner-loss/rejoin continuation below contains the superseding final test totals and exact-head CI result.
- No production Worker deployment or physical two-device test was performed.
## Phase 13 owner-loss/rejoin continuation — 2026-11-17 (verified implementation commit and exact-head CI)

This record supersedes the previous lobby checkpoint for current local verification only. Previous APK hashes and CI runs remain attached to their original commit/SHA and must not be reused as evidence for the new worktree.

- Backend npm run build: PASS (TypeScript compiler exit 0).
- Backend npm test: PASS, 10 Vitest files / 744 reported executions. This is 372 unique TypeScript source scenarios plus generated JavaScript mirrors emitted by tsc; mirrors are not additional unique scenarios.
- Worker protocol guards: PASS — 25 message types, 23 action types, 12 inbound message types, 13 known non-inbound types, and 23 explicit Worker ACTION branches.
- Real Workers Durable Object SQLite: PASS, 1 file / 17 tests, including abrupt owner WebSocket loss, transactional owner/publisher transfer, publisher-term advance, all-member player READY reset and durable READY-proof invalidation, and authoritative ROOM_STATE broadcast.
- Android core JVM: forced :core:test --rerun-tasks PASS; 10 JUnit XML files / 141 tests / 0 failures / 0 errors / 0 skipped. The new resumedMemberAppliesTransferredOwnerAndFreshRosterAfterNetworkHandoff test verifies authenticated resume, rotated credential, stable former-owner identity, successor owner and complete roster replacement containing connected and offline members.
- Full Android build: test assembleDebug --rerun-tasks --no-daemon --console=plain PASS; 57 actionable Gradle tasks, all 57 executed. JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true was applied to this process only to avoid a local Gradle loopback file-lock listener bind conflict; no global environment/network configuration was changed.
- Debug APK: android/build/outputs/apk/debug/android-debug.apk, 35,202,307 bytes; SHA-256 C2E40AA02A5161082EE2A196312F7B24AABDB82857019EFA1F20F50277C3C05B.
- git diff --check: PASS after final documentation and source review. TypeScript-generated .js mirrors were removed from the worktree after testing; .ts sources and .mjs Durable Object test remain the maintained source files.
- Exact-head GitHub Actions run 1272 [https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44149425355] completed SUCCESS on fbf46ef15a1ec4554710a43894cfa4969c3176a7: Backend typecheck/tests, Android JVM tests + Debug APK compile, and Durable Object SQLite rollback/eviction all passed.
- Manual emulator UI/touch/layout acceptance: NOT_RUN by explicit user request; emulator remains available. Move visible lobby flow to Phase 20 and RTL/touch/layout checks to Phase 21. No production Worker deployment or physical two-device test is claimed.


## Phase 14-B1 exact-head CI - 2026-11-18

- Commit: `d9bff9e0aa8b5b3be7b34c2e7f9bb7a201c8d609` — Harden WebSocket session lifecycle for Phase 14-B1.
- GitHub Actions run [44391529189](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44391529189) completed with **3/3 jobs successful**: Backend typecheck/tests, Android debug APK compile and Durable Object SQLite rollback/eviction.
- This exact-head CI result complements the forced local Android run (57 tasks; 161 JUnit tests; zero failures/errors/skips; APK 35,210,270 bytes, SHA-256 `C1789E2DC63CD543ECFDF461A202D96B5BD5A59D580B9E90B3320BAC44F59D18`).
- CI does not deploy the Worker or prove a hosted room smoke, Android background/network transition, emulator UI or physical-device match; those remain open.

## Phase 14-B2 closeout - 2026-11-19 (commit `11b5c79d207e21798ff7e441744cb422a43e4d8c`; local and exact-head CI passed)

- Command: `gradlew.bat test assembleDebug --no-daemon --console=plain`.
- Environment: process-local `ANDROID_HOME` and `ANDROID_SDK_ROOT` set to `C:\Users\Magd\AppData\Local\Android\Sdk`; no repository `local.properties` or machine-wide environment variable was written. An initial invocation without the SDK variables failed during Android task dependency discovery; the corrected process-local invocation passed.
- Result: **BUILD SUCCESSFUL**, 57 actionable Gradle tasks (13 executed, 44 up-to-date). Core JUnit: 11 XML reports / **163 tests / 0 failures / 0 errors / 0 skipped**.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`, **36,956,011 bytes**, SHA-256 `2950A2140658B544C129E1B4B30354E42240E30EF0D03BA98B0E7B023508AD35`.
- The B2 regressions `queuedSessionCallbackCannotMutateReplacementSessionAfterEndSession` and `nestedRenderCallbacksInheritSessionGenerationGuard` are included in the 81-test `NativeCombatRuntimeIntegrationTest` class. They exercise stale SESSION delivery and inherited nested render-queue fencing.
- `Game.runWithRenderThreadGuard` propagates session validity into nested `Game.runOnRenderThread` callbacks; the guard uses a project-local interface rather than `java.util.function` to avoid a minSdk API-level dependency.
- `git diff --check` must be run with CRLF-aware whitespace handling on this Windows worktree; final source/docs review and exact-head Actions are still pending.
- This is local Android/JVM/APK evidence only. It does not prove deployed Worker room smoke, Android background/network/screen-off behavior, emulator UI, or physical two-device gameplay.
## Phase 14-B3 local verification and service boundary — 2026-11-19

- Android command: `gradlew.bat test assembleDebug --no-daemon --console=plain`, using process-local `ANDROID_HOME` and `ANDROID_SDK_ROOT` at `C:\Users\Magd\AppData\Local\Android\Sdk`. Current JUnit reports: **11 / 172 tests / 0 failures / 0 errors / 0 skipped**.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`, **36,960,212 bytes**, SHA-256 `758AB119002EE2E79D1DDFE1EBBA169570C5405FEA5DFA3194A7D15477613F56`.
- Backend unchanged: `npm test` **380 Vitest tests / 6 files PASS**; `npm run build` TypeScript PASS.
- Working-tree `git diff --check` passes with CRLF-aware handling. These are local results; there is no exact-head CI result until the final source+documentation commit is pushed.
- Cloudflare account subdomain is `magd`; configured script name is `spd-multiplayer-backend`. The account script inventory currently lacks that script. The separate `spd-multiplayer` script is the stock Hello World Worker; the configured backend hostname resolves but currently returns HTTP 404. No deployment/remote mutation was performed.
- Consequently live create-room, join-room, authenticated resume/token rotation and room WebSocket smoke are **NOT RUN**. Source/JVM coverage does not substitute for a hosted Worker test. Actual Android framework network handoff/screen-off/Activity recreation is also not physically tested.

## GitHub Actions Cloudflare deployment credentials

`.github/workflows/deploy-server.yml` accepts pushes to `multiplayer-framework-core-14118577486727081892` and retains production branch/manual dispatch triggers. It runs pinned `wrangler@4.165.0` from `server/` with explicit `--config wrangler.jsonc` for both secret provisioning and deployment. `CLOUDFLARE_API_TOKEN` and `CLOUDFLARE_ACCOUNT_ID` are environment variables sourced from GitHub Actions Secrets. `MAGD_JWT_SECRET` is JSON-encoded by Node and piped to `wrangler secret bulk --name spd-multiplayer-backend --config wrangler.jsonc`; its value never enters a command argument, file or log. The workflow runs backend `npm ci`, `npm run build` and `npm test` before either remote operation.

Current authentication uses an opaque random session token stored/rotated by the Durable Object; `MAGD_JWT_SECRET` is currently not consumed by application code, so provisioning it does not mean JWT signing has been implemented. Hosted room create/join/reconnect smoke is intentionally deferred per the current task instruction.

## Successful Worker deployment — 2026-11-19

GitHub Actions deploy run [44549387460](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44549387460) succeeded on `7a4b95c9f260d6cf820b96a78cc771c116fa3f32`. Deployed URL: `https://spd-multiplayer-backend.magd.workers.dev`; script `spd-multiplayer-backend`; Durable Object binding `MATCH_ROOM`; deployment version `0285e269-b4fb-415b-bf78-03587851ba6c`. `MAGD_JWT_SECRET` was uploaded from GitHub Actions Secrets. The server code currently does not consume that secret; session auth remains opaque random-token based, not JWT.

The deployment pipeline passed TypeScript build and 380/380 Vitest tests. Per user instruction, hosted room creation, join, authenticated resume and live WebSocket failure tests were not run and remain deferred.
## Phase 14-B3 follow-on — local forced verification and deferred Android runtime (2026-11-19)

- Command: `gradlew.bat test assembleDebug --rerun-tasks --no-daemon --console=plain` from the repository root. `ANDROID_HOME`/`ANDROID_SDK_ROOT` pointed to the existing local SDK and `JAVA_HOME` to the installed JDK 21 for this process only. After one Gradle file-lock UDP bind collision, the successful rerun used process-only `JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true`; no machine-wide environment variable, repository `local.properties` or project Gradle setting was changed.
- Result: **BUILD SUCCESSFUL; 58/58 actionable Gradle tasks executed**. Core JUnit reports: **11 files / 172 tests / 0 failures / 0 errors / 0 skipped**.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`, **35,219,222 bytes**, SHA-256 `F31514F7D57573CAEEBD9633848AF9201DFA364AFD1E2A3CD67E5FD532D8951A`.
- Base exact-head CI before this follow-on: [run 44550669826](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44550669826) passed Backend typecheck/tests, Durable Object SQLite and Android debug APK jobs on parent `9904aa120b60f195a2df76b48f901862254ce65f`. It does not cover the current local changes; run exact-head CI after the source+documentation commit is pushed.
- Exact-head CI for source commit `33513defbabf4bd3e64e0ee9ae9e2e90f2f4a48e`: [run 44576949868](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44576949868) completed 3/3 jobs successfully: Backend TypeScript/Vitest, Durable Object SQLite rollback/eviction and Android JVM/debug APK compile. It contains no Emulator runtime job.
- `.github/workflows/multiplayer-ci.yml` no longer contains the Android Emulator runtime job. The default workflow validates backend TypeScript/Vitest, Durable Object SQLite and Android JVM/debug-APK build only.
- `scripts/ci/android-network-lifecycle-smoke.sh` is a later manual helper. It exits unless `ALLOW_DEFERRED_ANDROID_RUNTIME_SMOKE=1` is explicitly supplied; it was NOT run. No app launch, ADB command, network toggle, screen-off, Activity recreation, room creation/join/resume or hosted WebSocket test is claimed. `android-network-lifecycle.log` is ignored by Git.
- The DEBUG-only platform/Activity logs are observability aids, not runtime evidence. `AndroidPlatformSupport` now checks both callback identity and monitor generation, invalidates queued callback generations before unregister, clears per-network state and synchronizes publication with monitor start/stop.
- This is still local JVM/build evidence only. Do not mark Phase 14-B3/Phase 14 closed until hosted Worker create/join/resume/failure and supported Android framework lifecycle acceptance are explicitly authorized and pass.

## Phase 17-B local verification — 2026-11-21

- Backend build and protocol/schema guards: PASS; 7 Vitest source files / 408 tests PASS.
- Durable Object SQLite integration: 1 file / 18 tests PASS. Malformed recovery exception logs are expected rejection fixtures.
- Forced Gradle `test assembleDebug --rerun-tasks --no-daemon`: BUILD SUCCESSFUL; 58 actionable tasks, 24 JUnit reports / 246 tests PASS, 0 failures, 0 errors, 0 skipped. Debug APK: 35,262,158 bytes; SHA-256 `9FDE2B71BAF9F99B8817EE423C883226CA3746AAD579B2CCB6AEB6184026E1CE`.
- Exact-head GitHub Actions passed **3/3 required jobs** on `e1971328767f55ea4b923e3539827fa7885c6c1d`: Backend typecheck/tests, real Durable Object SQLite rollback/eviction, and Android JVM tests + Debug APK. Evidence: [run 44931950879](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44931950879). `git diff --check`: PASS. This closes Phase 17 implementation and automated acceptance; live-service smoke remains Phase 22 and physical-device gameplay remains Phase 23.
## Phase 17-B verification boundary

Phase 17-B uses TypeScript build/unit tests, Durable Object SQLite integration, Android JVM tests and Debug APK assembly. Final counts and CI run links must be recorded only after the final source commit is pushed and the exact remote HEAD is green. Do not run emulator/ADB, Bluetooth pairing, real LAN, or cross-device gameplay verification before post-Phase-22 acceptance.


## Phase 19-A local verification

- Backend from server/: npm run build PASS; focused mode-policy tests 11/11 PASS; real Workers Durable Object SQLite integration 29/29 PASS; npm test 485/485 across 9 files PASS plus all six schema/protocol/routing/payload guards PASS.

- Android/JVM: gradlew.bat test assembleDebug --no-daemon --rerun-tasks --console=plain PASS; 24 JUnit XML reports, 262 tests, 0 failures, 0 errors and 0 skipped; Debug APK packaged successfully (35,268,324 bytes; SHA-256 87528B25671EB241ED6AC9012D12AC728544DA7D6B8A0DB51336DB7FE04D058A).

- Native Headless: gradlew.bat :core:headlessTest --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeHeadlessGenerationIntegrationTest --no-daemon --console=plain PASS; both methods passed (2/2).

- Verification caveat: an earlier combined forced command test :core:headlessTest assembleDebug reported one same-seed terrain mismatch (terrain cell 43 expected 12, actual 4). The whole affected headless class passed when rerun separately after the Android/JVM/APK build. The cause of the combined-run mismatch is unconfirmed; no native SPD gameplay code was modified to mask it.

## Phase 21-B setup UI capability follow-up - 2026-11-26
- Source commit: db5daa76e6a6b2fa2750a37729c13573fd474d94; local/unpushed; parent b9f6d4f9f335fb4648b0277d4944704b8950a028.
- Exact local command: set ANDROID_HOME and ANDROID_SDK_ROOT to C:\Users\Magd\AppData\Local\Android\Sdk, then gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel.
- Result: BUILD SUCCESSFUL; 58 actionable Gradle tasks (10 executed, 48 up-to-date); Core JUnit 300 tests / 30 XML reports / 0 failures / 0 errors / 0 skipped.
- EN/AR multiplayer resources: 181 keys each, exact parity, no duplicate or missing keys. git diff --check passed.
- Debug APK: 37,086,606 bytes; SHA-256 A230FA296BA40B85AFCF6E5014D63F8DD59EC213C5961917D672C4770FCD07F1.
- No GitHub Actions exact-head run exists for this unpushed commit. No hosted Worker smoke or deployment was performed.
- ADB was unavailable at the end: the S9 endpoint 192.168.137.23:5555 timed out and Pixel_7_Pro did not complete package-manager boot. The latest APK was not installed or visually rendered after the final LAN shared-action-row adjustment.

## 2026-11-30 — Internet lifecycle-v1 room-entry follow-up

- Forced focused command: `gradlew.bat :core:test --tests ...InternetTransportProtocolTest --tests ...MultiplayerReconnectLifecycleTest --tests ...MultiplayerErrorMessagesTest --tests ...MultiplayerRoomCodeTest --tests ...MultiplayerSetupSceneTest --rerun-tasks --no-daemon --console=plain --max-workers=1`.
- Result: BUILD SUCCESSFUL; five JUnit XML files / 73 tests / 0 failures / 0 errors / 0 skipped.
- Backend `npm test`: 492/492 across 10 Vitest files plus six protocol/schema/routing/payload guards; `npm run build` TypeScript PASS.
- `gradlew.bat :android:assembleDebug --rerun-tasks`: BUILD SUCCESSFUL, 46/46 actionable tasks executed. Android SDK path was supplied only as process-scoped ANDROID_HOME/ANDROID_SDK_ROOT; no repository local.properties was written.
- Debug APK: 35,303,207 bytes; SHA-256 `81DB8F934CD809DABB14BBAA20A4EE08319C24A502C52D29E49C92D1ED429479`.
- No Worker deployment or live room smoke, exact-head CI, emulator/ADB, or physical-device testing is included in this result.

## 2026-12-05 - Batch 11-D Native MOVE preflight FOV isolation

- Implementation commit: b02492850284acb825f16df1fbae88439f38de7e.
- Local Gradle command: set ANDROID_HOME and ANDROID_SDK_ROOT for the process only, then run :core:test :core:headlessTest :android:assembleDebug --no-daemon --console=plain --max-workers=1.
- Result: BUILD SUCCESSFUL; 51 actionable tasks (11 executed, 40 up-to-date). Core JUnit: 49 reports / 455 tests / 0 failures / 0 errors / 0 skipped. Headless JUnit: 1 report / 2 tests / 0 failures / 0 errors / 0 skipped.
- Debug APK: 37,189,771 bytes; SHA-256 5541993126D35BC6F5C5E61C58A86ED1D8252240CE79A73B858DE969F3D737FA.
- Exact-head GitHub Actions run 47548189627 passed all three required jobs on the same SHA: Android debug APK compile, Durable Object SQLite rollback/eviction and Backend typecheck/tests.
- No emulator launch, ADB/device test, live Worker test, or multiplayer gameplay acceptance is claimed.

## 2026-12-05 - Batch 11-E Native automatic-search side-effect fence

- NativeMoveStepPreflight rejects missing or stale actor FOV, active Foresight, active Talisman of Foresight, and visible secret cells that can make Hero.search(false) mutate discovery state or consume RNG.
- The focused regression attaches a real TalismanOfForesight.Foresight passive buff and verifies rejection, in addition to visible-secret, stale-FOV and active-Foresight cases.
- Focused NativeCombatRuntimeIntegrationTest report: 108 tests, 0 failures, 0 errors, 0 skipped. This report is the verification available for the latest test source; a subsequent command-line build still needs a clean confirmed exit.
- The last complete local build predates the additional Talisman assertion: Core 456 tests, Headless 2 tests, Android debug APK succeeded. It must not be presented as a build of the final test source.
- No emulator launch, ADB/device test, live Worker test, two-peer gameplay acceptance or exact-head CI for Batch 11-E is claimed. The baseline ccf2f9b exact-head CI passed before this batch.

## 2026-12-05 - Batch 11-F bounded Native MOVE freshness witness

- Focused command: `:core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeCombatRuntimeIntegrationTest --no-daemon --console=plain --max-workers=1`.
- Result after the plant/heap/Blob regressions: `BUILD SUCCESSFUL`; focused JUnit XML: 114 tests / 0 failures / 0 errors / 0 skipped.
- The immediately preceding complete local Core/Headless/Android build was run before those final two test additions: Core 460 tests / 49 XML reports, Headless 2 tests / 1 XML report, and `:android:assembleDebug` succeeded. APK: 37,194,635 bytes; SHA-256 `762FF6C47C9865D012DCF545AE6652C959EA357CE227745054687F76909FA3A5`.
- A later attempt to rerun `:core:test :core:headlessTest :android:assembleDebug` was blocked by the tool security filter. It was not retried through another execution path. Therefore the 114-test focused result is verified, but the aggregate Core/Headless/Android build is not claimed for the latest source state.
- No emulator/ADB/device/two-peer test or exact-head CI for 11-E/11-F is claimed. The prior baseline `ccf2f9b` exact-head CI passed run 47548548768 attempt 2 before these batches.

## 2026-12-07 — asynchronous Native MOVE authority handoff

- Focused forced rerun: NativeActorCommandMailboxTest 25/25, NativeCombatRuntimeIntegrationTest 128/128, NativeMoveTransactionTest 18/18; 171 tests, zero failures/errors/skips; all focused Gradle tasks executed.
- Full G2: core:test 488/488, core:headlessTest 2/2, android:assembleDebug BUILD SUCCESSFUL; 51 Gradle tasks, 10 executed and 41 up-to-date.
- Android SDK was provided to this process only using ANDROID_HOME=E:\Android\Sdk and ANDROID_SDK_ROOT=E:\Android\Sdk; no local.properties was created.
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,210,029 bytes; SHA-256 3E69772AFF1C7B186B120724B47F61D7F144D10A71FF0C09FF32BA89A72ADD46.
- This is local validation only; no GitHub CI, Commit, Push or Deploy has occurred.

## 2026-12-07 - Phase 21-C.1-C async disconnect verification

- Focused Unlazy G1: LocalRoomAuthorityTest, LANLocalRoomAuthorityPeerListenerTest, NativeActorCommandMailboxTest, NativeCombatRuntimeIntegrationTest and NativeMoveTransactionTest; 201 tests, zero failures/errors/skips.
- Full Unlazy G2: :core:test, :core:headlessTest and :android:assembleDebug completed BUILD SUCCESSFUL; Core 491/491, Headless 2/2; 51 Gradle tasks (9 executed, 42 up-to-date).
- Android Debug APK: 37,214,838 bytes; SHA-256 643B5838AE9511797BBE8D9C003DE49311FCC5F75800E528315B1522C34FE6E2.
- Unlazy G3 git diff --check PASS; G4 branch/protected-path guard PASS. Branch multiplayer-framework-core-14118577486727081892; HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829; staging index clean.
- No exact-head CI, commit, push, deployment, emulator run or two-device match was performed.

## 2026-12-07 - Phase 21-C.1-C handleAsync follow-up verification

- Focused Unlazy G1 rerun after adding handleAsync and LAN listener integration: 203 tests, 0 failures/errors/skips; 8 Gradle tasks executed.
- Full Unlazy G2: core:test 493/493, core:headlessTest 2/2, android:assembleDebug BUILD SUCCESSFUL; 51 tasks (9 executed, 42 up-to-date).
- Android Debug APK: 37,215,425 bytes; SHA-256 3E619C1E9E45CC70F1A1DB85C07500E7403916058BC0A3AC760CDC6CB0C977A0.
- G3/G4 were rerun after code/documentation edits and passed; staging index remained clean.
- No commit, push, exact-head CI, deployment, emulator run or two-device match was performed.

## 2026-12-07 - Phase 21-C.1-D verification

- Focused forced rerun: :core:test --tests ...LocalRoomAuthorityTest --tests ...NativeActorCommandMailboxTest --tests ...NativeCombatRuntimeIntegrationTest --tests ...NativeMoveTransactionTest --no-daemon --console=plain --rerun-tasks.
- Focused XML counts: LocalRoomAuthority 26, NativeActorCommandMailbox 28, NativeCombatRuntimeIntegration 130, NativeMoveTransaction 18; 202 total / 0 failures / 0 errors / 0 skipped.
- Full local command: set process-only ANDROID_HOME=E:\Android\Sdk, ANDROID_SDK_ROOT=E:\Android\Sdk, JAVA_TOOL_OPTIONS=-Djava.net.preferIPv4Stack=true; run :core:test :core:headlessTest :android:assembleDebug --no-daemon --console=plain.
- Result: BUILD SUCCESSFUL; 51 tasks (10 executed, 41 up-to-date). Core 49 JUnit XML reports / 500 tests, zero failures/errors/skips. Headless 1 report / 2 tests, zero failures/errors/skips.
- Android Debug APK: android/build/outputs/apk/debug/android-debug.apk, 37,217,906 bytes; SHA-256 BC87ECD9AB986CF101C507560EEBC190F7D7FF12186CCF93142CD748652B39CC.
- G3 git diff --check PASS; G4 branch/protected-path/index check PASS. Branch multiplayer-framework-core-14118577486727081892, HEAD ccf2f9bde93458a3172ad2ef3e84e1250d012829; staging index empty.
- No commit, push, exact-head CI, deployment, emulator, ADB, physical-device or two-peer gameplay test was performed.
