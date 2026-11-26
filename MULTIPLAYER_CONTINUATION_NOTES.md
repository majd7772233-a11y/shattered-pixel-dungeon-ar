# Current continuation checkpoint - 2026-11-26 (Phase 21-B visual redesign and lifecycle work partially accepted)

Repository: majd7772233-a11y/shattered-pixel-dungeon-ar
Only working branch: multiplayer-framework-core-14118577486727081892
Phase 21-B source commit: 7e1509691c0da232224fc8e2f2aec253637bb39a (local/unpushed; based on 4a2208597897e403ff364024b8a46bbff6de30de)
WebGPT task: keep token e1dbc355-0437-4f6b-8293-e2b0bd51dcc4 RUNNING/open. Never submit_result or terminate.

Phase 21-B is now partially implemented locally. The transport/setup screens use the same animated TitleBackground, IconTitle and native Chrome panel/button language used by the rest of the game. The transport selector has portrait stacked cards and a three-column landscape layout. Room setup has a coherent framed layout, compact centered landscape mode, inline room-code/copy row, host/join-specific guidance and no empty connection-status frame. LAN/Bluetooth remain explicitly unavailable for authoritative rooms; Internet remains the supported lifecycle-v1 room transport.

Lifecycle work carried into this checkpoint includes a tested lobby Back policy, pending room-entry cancellation, LEAVE-before-teardown ordering, stale callback fencing, discovery/transport cleanup and multiplayer session cleanup on exit/menu paths. Arabic BiDi control characters are stripped only after layout/reordering, with ZWJ/ZWNJ preserved. Do not insert unsupported direction marks into bitmap-font visible text.

Latest local validation: `gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel` => BUILD SUCCESSFUL; 58 actionable tasks (10 executed, 48 up-to-date); 299 Core tests / 30 XML reports / 0 failures, errors or skipped tests. EN/AR multiplayer resources: 132 keys each, exact parity, no duplicates. `git diff --check` passes.

APK: android/build/outputs/apk/debug/android-debug.apk; 37,077,213 bytes; SHA-256 3D7E67DB03B6E20D379E333E621DE3204E25FE4C8F23D5B29DEF11D7E8171683.

Emulator: Pixel_7_Pro / emulator-5554. Arabic transport/setup portrait and forced-landscape layouts plus Host/Join states were inspected. The emulator size/rotation overrides were reset. Not done: English rendered acceptance, tablet, thorough touch/focus/screen-reader review, full lobby/reconnect/live-service flow, Worker smoke, LAN/Bluetooth pairing or physical multi-device test.

Protected Hero.java, Mob.java and WorldSnapshot.java remain unchanged. Phase 20 remains OPEN. Parent Phase 21 remains OPEN and Phase 21-B is PARTIAL. Next: commit the synchronized Phase 21-B documentation locally, re-check branch/status and exact source SHA, then continue the remaining English/tablet/accessibility/lobby/service acceptance gaps in this same phase. Do not push/PR/merge/deploy.
---

---
# Current continuation checkpoint — 2026-11-19 (Phase 14-B3 callback fencing; app/runtime tests deferred)

**Repository:** `majd7772233-a11y/shattered-pixel-dungeon-ar`
**Only working branch:** `multiplayer-framework-core-14118577486727081892`
**Follow-up start parent:** `9904aa120b60f195a2df76b48f901862254ce65f`
**WebGPT task:** keep token `d8ff20f1-780c-4e55-acc5-ed2dfe8d71be` RUNNING/open.

Phase 14-A, 14-B1 and 14-B2 are closed. Phase 14-B3 Android/session source, local tests/build and backend deployment are in place, but hosted room acceptance and actual Android framework network/background runtime acceptance remain open. Parent Phase 14 remains OPEN.

## Android follow-up

- `AndroidPlatformSupport` tracks the exact default network on API 24+ and per-network INTERNET callback state on API 21–23; API 23+ also requires VALIDATED capability.
- Each registered callback captures a monitor generation and checks both generation and callback identity. `stopConnectivityMonitoring()` invalidates the generation before unregistering, clears network state, and synchronized publication serializes with teardown. Stale callbacks from an old Activity monitor cannot publish a late state change.
- `AndroidLauncher` has DEBUG-only Activity lifecycle logs; `AndroidPlatformSupport` has DEBUG-only callback/availability logs. BuildConfig generation is explicitly enabled in `android/build.gradle`.
- Current forced local verification: 58/58 Gradle tasks executed; BUILD SUCCESSFUL; 11 JUnit XML reports / **172 tests / 0 failures / 0 errors / 0 skipped**. APK 35,219,222 bytes; SHA-256 `F31514F7D57573CAEEBD9633848AF9201DFA364AFD1E2A3CD67E5FD532D8951A`.
- Default branch CI no longer runs the Android app in an Emulator. The deferred script `scripts/ci/android-network-lifecycle-smoke.sh` requires `ALLOW_DEFERRED_ANDROID_RUNTIME_SMOKE=1`; it has NOT been run. Do not enable it before explicit user approval in the later phase.

## Worker deployment result (unchanged)

- Deploy run [44549387460](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44549387460) succeeded for Worker `spd-multiplayer-backend` at `https://spd-multiplayer-backend.magd.workers.dev` with Durable Object binding `MATCH_ROOM`, version `0285e269-b4fb-415b-bf78-03587851ba6c`.
- TypeScript build and 380 Vitest tests passed in that deploy workflow. The configured `MAGD_JWT_SECRET` is not consumed by current code; sessions remain opaque random tokens, not JWT.
- Base branch CI at follow-up start: [44550669826](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44550669826) passed Backend, Durable Object SQLite and Android APK jobs on `9904aa120b60f195a2df76b48f901862254ce65f`. It does not include this follow-up's local changes.
- Exact-head CI after the source follow-on commit: [44576949868](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44576949868) passed all 3 jobs on `33513defbabf4bd3e64e0ee9ae9e2e90f2f4a48e`: Backend, Durable Object SQLite and Android JVM/debug APK; no Emulator runtime job is included.

## Deferred by user instruction

No emulator/app launch, ADB, Android network toggle, screen-off/runtime lifecycle check, hosted room create/join/resume, WebSocket gameplay or live failure-path smoke was run. Deployment is not equivalent to hosted room acceptance. Phase 14-B3 and parent Phase 14 remain OPEN until their service and Android runtime gates are explicitly authorized and passed.
---

# Multiplayer Continuation Notes — Phase 12 CLOSED; Phase 13 next (2026-11-16)

**Repository:** `majd7772233-a11y/shattered-pixel-dungeon-ar`
**Only working branch:** `multiplayer-framework-core-14118577486727081892`
**Phase 12 implementation/test commit:** `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8` (pushed to the only allowed branch and verified against `origin` before this documentation-only closeout).
**Current worktree:** code implementation was clean at the verified Phase 12 commit; this continuation adds a documentation-only closeout commit on the same branch. No PR, merge, production deployment or physical two-device test was performed.
**WebGPT task:** keep token `d8ff20f1-780c-4e55-acc5-ed2dfe8d71be` RUNNING/open; never call submit_result or terminate it unless the user explicitly asks.

## 2026-11-16 — Final Phase 12 closeout checkpoint

- **Phase 12-A:** CLOSED for implementation/automated acceptance — Bearer-header session authentication, persisted token-owner binding, safe credential rotation, stale-socket fencing and Android automatic reconnect lifecycle.
- **Phase 12-B recovery:** CLOSED for implementation/automated acceptance — SQLite persists/restores `currentSequence` and `gameStatus`; constructor validates/restores `worldTime`, mode, seed and depth; legacy `MATCH_END` backfills `ENDED`; complete native current-depth snapshots recover `PLAYING`; otherwise the legacy room remains `LOBBY`. Replay keeps the newest 200 ordinary events plus protected per-sender LifeLink/player-damage evidence; damaged persisted worlds fail closed.
- **Schema migrations:** `room_meta.schemaVersion` tracks versions 1 and 2. Each migration and its version checkpoint share one SQLite transaction. The steps add processed-action fingerprint/authority columns and convert legacy item claims to branch-aware composite keys without losing existing claims.
- **LEVEL_DATA atomicity:** every cross-table write for level replacement (tiles, transitions, mobs, levels, claims, native snapshot/metadata and event/cursor state) executes inside one `transactionSync`. On failure, SQLite rolls back, the in-memory cursor/world time are restored, and the publisher receives a correlated ERROR; no ACK or new world snapshot escapes before commit.
- **Level Publisher recovery:** disconnect and election are fenced by the persisted session token. A replacement must have a live socket with the exact persisted token and a complete native snapshot; generation/term gates require rebase before the replacement can publish. When the old publisher disconnects and no valid snapshot exists, its term is advanced and authority/ready state are revoked; no replacement or fabricated snapshot is broadcast.
- **Backend verification:** `npm run build` / TypeScript noEmit PASS; 5 TypeScript source test files / **372 unique source tests PASS**. The runner reports 10 files / 744 executions because emitted JavaScript mirrors the TypeScript sources. All protocol guards remain 25 outer messages / 23 ACTION types.
- **Real Workers runtime:** Durable Object SQLite 1 file / **14 tests PASS**. Added real SQLite checks for failed/successful LEVEL_DATA rollback/retry, schema upgrade/preservation of old claims, and lost-publisher revocation when native snapshot is missing. Existing eviction/replay/valid handoff tests also pass.
- **Debug APK:** 35,202,307 bytes; SHA-256 `C2E40AA02A5161082EE2A196312F7B24AABDB82857019EFA1F20F50277C3C05B`.
- **Exact-head CI:** GitHub Actions run [43921670336](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43921670336) for `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8` passed Backend, Android and Durable Object SQLite jobs. The requested final source review and local re-verification are complete. No production Worker deployment or physical two-device gameplay test is claimed; these remain Phase 22/23 gates.

## Phase 12 final status and boundaries

Phase 12-A, Phase 12-B, parent Phase 12 and Phase 13 are CLOSED for implementation and automated acceptance. Phase 13 exact-head CI run 1272 passed all three jobs on fbf46ef15a1ec4554710a43894cfa4969c3176a7. The earlier dated notes below are historical checkpoints and are superseded by this current status.

## Next phase and preserved execution rules

1. Do not reopen or duplicate Phase 12 work; it is closed at the verified implementation/CI scope.
2. At that historical checkpoint Phase 13 still required separate authorization; the user has since authorized it and the current worktree implements part of it.
3. Phase 22 production/service preflight and Phase 23 physical-device playtest remain later release gates; neither is claimed complete.
4. Keep the WebGPT task token RUNNING/open; do not call submit_result or shutdown.
5. Preserve one source of truth in ROADMAP.md, GPT.md and docs/multiplayer/; update those documents alongside future code changes and commit each coherent change.
6. Keep the WebGPT task token RUNNING/open; do not call submit_result or shutdown.

## Historical Phase 10-E final closure

- Phase 10-A through 10-E are complete for implementation and automated acceptance at the SHA above. The Phase 10 dependency for Phase 11 is satisfied; Phase 11 implementation/tests remain untouched.
- Android MessageRouter now contains one explicit decision for all 25 canonical outer message types. There is no generic fallback into RemotePlayerActionReceiver.
- PLAYER_JOINED, PLAYER_LEFT, READY and PING are explicit typed paths. Join validates senderId/playerId equality and a finite integral in-level position; duplicate join reuses the same RemoteHero. READY validates identity/state and updates RemotePlayer.isReady; successful snapshot restore applies the persisted ready flag. PING only consumes pong. CHAT is explicitly non-routed because Android has no chat UI.
- Remote Hero registration now has a render-thread-owned synchronous setup method. It creates a sprite only when a GameScene is present; this avoids scene-dependent sprite initialization inside a queued headless test callback.
- The ACTION envelope has a canonical action-specific schema for all 23 actions. protocol/action-data-contracts.json inventories 361 per-action Worker field names (346 source-referenced in the listed Java producer files, 15 Worker-only) and 18 required NativeLevelSnapshot fields. The Java-source reference count is a static name-presence check, not proof that every field is serialized on every branch; Worker validators remain authoritative for actual field value types, requiredness and supported variants.
- WAIT and USE_ABILITY are declared Worker/schema action names with no Android native producer or bridge; both remain fail-closed. This is explicit scope, not an unfinished implicit fallback.
- CI 43618725089: Backend build + six static guards + 10 Vitest files / 708 executions passed; Android JVM tests and Debug APK passed; Durable Object SQLite integration 3/3 passed. No deployed Worker smoke test or physical multi-device session is claimed.
- No Worker producer/validator/SQL, sequence/replay/resync, event ordering or native SPD gameplay semantics changed.

## Historical next handoff — verify Phase 11-A exact-head CI (superseded by the Phase 11-B closeout above)

Historical handoff text retained from the Phase 11-A checkpoint; its Phase 12-not-started instruction is superseded by the active Phase 12-A checkpoint above.

## Historical records

The entries below preserve the evidence and decisions at the time each bounded slice was completed. Statements that Phase 10 remained open or PLAYER_JOINED still used the default route are historical and superseded by the Phase 10-E closeout above.

**Repository:** majd7772233-a11y/shattered-pixel-dungeon-ar
**Only working branch:** multiplayer-framework-core-14118577486727081892
**Latest implementation/test SHA:** `cc61c68625f587576ca530aef3354bfaffe9e140`
**Exact-HEAD CI:** [43522055301 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43522055301)

## 2026-11-14 — Phase 9 revalidation and documentation reconciliation

- Re-read the live Phase 9 requirements in ROADMAP.md and verified all 11 completed-work items remain checked. Phase 9 is already complete for implementation and automated acceptance under its explicit fail-closed support boundary.
- Confirmed the Phase 9 code/test baseline `bc6c46b03fee040ff20311adb473b19ff78e9bb7` with CI 43472587588 (Backend, Android JVM/Debug APK, three Durable Object SQLite tests). Current live branch HEAD before this doc correction was `11baec7ad870f666b61424a2638220355f4113cb`, with exact-head CI 43611989142 passing all three jobs.
- Inspected NativeHeroBuffTickPublisher, hero-buffs validator, SpiritBow asynchronous completion, Worker SpiritArrow/Poison LifeLink paths, native JVM regressions, backend LifeLink/SpiritArrow suite and real Durable Object SQLite tests. No missing in-scope Phase 9 behavior was identified.
- Corrected stale technical-reference statements that mislabeled completed publisher handoff/SpiritArrow behavior as unfinished Phase 9 work, and corrected the outdated 10-D-next status row. Unsupported RemoteHero/player LifeLink, XP level-ups/item callbacks, advanced Monk callbacks, unapproved item/Buff effects, and SpiritArrow SPEED/non-Mob targets remain explicitly fail-closed exclusions. The older 2026-11-09 and October ROADMAP continuation entries were also explicitly tagged as historical/superseded so their former Phase 9 backlog is not mistaken for current work.
- No gameplay Java/Worker or test source changed; no Phase 10 or 11 behavior was started.

## 2026-11-14 — Historical Phase 11-A preflight (blocked at that time by Phase 10)

- Verified live branch HEAD before documentation: `cf3714c82a210eace79614ab7c575acb04b8aebb`.
- Exact matching CI: [43523497982](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43523497982) — all three jobs succeeded (Backend, Durable Object SQLite, Android).
- Phase 10 is not closed. The Worker still broadcasts a real `PLAYER_JOINED` from `MatchRoom.fetch`; Android still reaches `RemotePlayerActionReceiver` through MessageRouter's default branch. `READY`, `CHAT` and `PING` response behavior also remains on that default route and needs an explicit support decision.
- Per-action and snapshot payload/serializer parity is not complete. Phase 10-D only migrates the proven `PLAYER_LEFT` cleanup behavior; it does not close the parent phase.
- Source audit found Phase 11 risks without changing them: EVENT_BATCH advances the client sequence before event application and does not detect skipped sequence values; same-player requestId replay returns the old result without binding the ID to the incoming action/payload; RECONNECT replays only a bounded complete-count event slice and otherwise snapshots; RESYNC is a full-snapshot response.
- **Stop condition:** no Phase 11-A source/tests, no Worker validator/persistence edits, no changes to event ordering, replay or resync, and no Phase 11-B. Continue with Phase 10 closure work first. The detailed evidence and exact source paths are in ROADMAP.md and docs/multiplayer/SESSION_RECOVERY_AND_SECURITY.md.

## Verified starting state

- Before 10-D edits, live HEAD was `c51872ac0f3ce52513fcace478ba188456cb943e`; exact matching CI [43518516010](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43518516010) passed all three jobs.
- All 21 tracked Markdown files were reread before source changes, including GPT.md, ROADMAP.md, this file and PROJECT_EXECUTION_PROTOCOL_AR.md.
- The exact pre-migration behavior-test commit `6e5ea7c88ba0238d46c3d728ca0fb4437d3f3630` passed CI [43521307026 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43521307026) while PLAYER_LEFT still used the old MessageRouter default/legacy route.
- Final source/test commit `cc61c68625f587576ca530aef3354bfaffe9e140` passed [CI 43522055301 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43522055301). Backend: 10 test files / 708 executions; Android JVM tests and Debug APK: BUILD SUCCESSFUL; Durable Object SQLite: 3/3.

## Phase 10-D delivered behavior: PLAYER_LEFT

### Source-backed route

- The real producer is `server/src/match-room/base.ts::webSocketClose`; on the authenticated socket close it persists connected=false and broadcasts PLAYER_LEFT with the session player as senderId and playerId in payload.
- `MessageRouter.routeMessage` now has an explicit PLAYER_LEFT case and queues the cleanup on `Game.runOnRenderThread(...)`.
- `MessageRouter.handlePlayerLeftMessage` preserves the old behavior: string payload.playerId wins; invalid/non-string payload ID falls back to senderId; null/empty/local IDs do nothing; a missing registry entry is removed; and a known player causes every Mob to forget that RemoteHero target, all attached Buffs to detach, the Hero to leave Actor scheduling, its sprite to be removed and nulled, and the player/hero registry association to disappear.
- `RemotePlayerActionReceiver` still exists and handles the remaining default paths. Direct PLAYER_LEFT delivery to it is rejected with the existing `requestResync(message.sequence)` behavior, preventing a second application.
- `EVENT_BATCH` remains exclusively typed in MessageRouter. The existing receiver guard still refuses it and requests recovery; duplicate sequence protection and event application semantics were not changed.
- `PLAYER_JOINED` is a real Worker output from `MatchRoom.fetch` and intentionally remains on the default/legacy route. Other message names were not declared supported just because they appear in MessageType.

### Equivalence evidence and tests

- Before changing route ownership, the expanded PLAYER_LEFT regression passed through the old route on SHA `6e5ea7c88ba0238d46c3d728ca0fb4437d3f3630` / CI 43521307026. It proves player registry/reverse identity cleanup, RemoteHero Actor removal, Mob target clearing while preserving the last-known cell, multiple Buff detach + Actor removal, sprite parent/reference removal, malformed-payload senderId fallback and local-player leave rejection.
- After migration the same full cleanup assertions run through the typed route. The test also directly calls the legacy receiver and verifies it requests one resync without reapplying cleanup.
- NetworkProtocolParityTest.java remains 15 tests. NativeCombatRuntimeIntegrationTest.java now contains 64 @Test methods.
- The first typed-route CI run (43521714424) exposed only a compile-time test fixture defect: a TestTransport local was not retained for the new resync assertions. The fixture was fixed in the final SHA; no assertion was deleted or weakened.

## Scope explicitly not changed

- No Worker message producer, admission/routing validator, 25-message inventory, 23-action inventory, protocol schema, action subcase or persistence logic changed.
- No EVENT_BATCH replay, event order, sequence semantics, resync algorithm or snapshot recovery algorithm changed.
- No Hero, RemoteHero, Mob, Actor, Buff, sprite or native SPD gameplay implementation was changed beyond calling the existing cleanup operations from the typed router.
- No receiver deletion/whole-class move, branch creation, main/master update, merge or PR.
- No production Worker deployment or physical two-device match is claimed.

## Phase status and next checkpoint

- Phase 9: complete for implementation and automated acceptance within its explicit fail-closed boundaries.
- Phase 10-A: complete.
- Phase 10-B: complete.
- Phase 10-C: complete.
- Phase 10-D: the bounded PLAYER_LEFT typed-path unit is complete. The broader Phase 10 remains **OPEN** because PLAYER_JOINED and any other supported default-route behaviors still require a separate producer/consumer audit and equivalence work; field-level payload/serializer parity also remains outstanding.
- Phase 11 has **not** started. ROADMAP.md declares Phase 11 dependent on Phase 10. Do not silently bypass that dependency. A later Phase 11-A request must first recheck whether Phase 10 has since been formally closed and document any unmet prerequisite rather than claiming it is complete.

## Exact next-chat guard

On a new task, re-fetch the live branch HEAD and exact matching CI, reread every Markdown file and the current PROJECT_EXECUTION_PROTOCOL_AR.md before editing. Work only on the named branch, do not create branches or PRs, and stay within the explicitly requested phase/slice. Do not begin any next phase/slice automatically; use the active continuation checkpoint and explicit user request.

## 2026-11-21 — Phase 17-B checkpoint

Resume from local changes on `multiplayer-framework-core-14118577486727081892`, based on committed `f462e00ebd496b9d2f1426ff680d1416970f979f`. Phase 17-A is complete. Phase 17-B changes are not yet committed: life-state classifier, Ankh-only revival eligibility, invalid-state floor-transition blocking, owner/publisher alignment in LOBBY, terminal match persistence and publisher-term revocation, explicit LEAVE state/close, reconnect membership guard, Android `PLAYER_LEFT` cleanup, and tests. Read `docs/multiplayer/PHASE17_B_PLAYER_LIFE_AND_MATCH_END.md` first. Finish final server + Durable Object SQLite + Android JVM/APK + GitHub CI verification before commit. Do not use emulator/ADB or physical devices before post-Phase-22 acceptance. Keep WebGPT task RUNNING.
