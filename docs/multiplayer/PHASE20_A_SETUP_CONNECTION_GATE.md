# Phase 20-A — Truthful Transport Availability and Authoritative Room Gate

**Status:** Implemented locally; automated Android acceptance PASS. This is a bounded Phase 20 slice, not closure of Phase 20.

**Implementation code/test commit:** `9e56ed15028357c16562c2a763ca8aaa276cc515` (`Gate setup on authoritative room confirmation (Phase 20-A)`). A later documentation-only commit records the continuation checkpoint.

## Scope

Phase 20-A audits the title → transport selection → setup → initial session/room transition. It corrects two false-success paths without changing the server protocol:

1. A raw TCP/RFCOMM socket must not be presented as a playable multiplayer room.
2. Starting an Internet transport must not advance to hero selection merely because the transport connected or the session handshake began.

The slice does not implement the full host/join/lobby UX, room-code clipboard workflow, authoritative LAN/Bluetooth rooms, lobby/world synchronization UI, RTL/layout acceptance, or any deployment/device gate.

## Verified transport boundary

- **Internet:** currently supports the server-backed lifecycle-v1 room path. It remains the only transport offered as the playable authoritative-room route.
- **LAN:** Phase 15 provides discovery/manual endpoint and a tested TCP transport foundation. It does not provide the shared authoritative roster, readiness proofs, or lifecycle `MATCH_START`; it is now clearly labeled transport-only and opens an explanation rather than entering a misleading setup path.
- **Bluetooth:** Phase 16 provides a tested two-device RFCOMM transport foundation and Android discovery/permission flows. A connected socket is not a joined authoritative room; Bluetooth is now clearly labeled transport-only and opens an explanation rather than implying a playable match.

These boundaries agree with `PHASE15_LAN_PREFLIGHT.md` and `PHASE16_BLUETOOTH_TRANSPORT.md`. No LAN/Bluetooth authority or protocol support is inferred from transport presence.

## Connection flow policy

`MultiplayerConnectionFlow` is a pure, deterministic policy helper. It distinguishes:

- `CONNECTING` — transport/session establishment is in progress;
- `AUTHENTICATING` — the transport connected, but the session handshake is not yet bound;
- `OPENING_ROOM` — an authoritative create/join operation is pending;
- `WAITING_ROOM` — the session is bound, but no authoritative room membership has been confirmed;
- `RETRYING` — the manager is reconnecting/recovering/suspended;
- `ROOM_CONFIRMED` — lifecycle version 1 and actual room membership are both present;
- `UNSUPPORTED_ROOM_LIFECYCLE` — legacy/missing/future lifecycle version or incomplete room state;
- `FAILED` — terminal session state or an explicit session/room error.

Only `ROOM_CONFIRMED` permits the setup scene to move to `HeroSelectScene`. A transport connection, legacy session, pending create/join, or server rejection cannot pass that gate. The existing in-game lobby/world synchronization and `PLAYING` gameplay gate remain responsible for later native-world readiness; this slice does not claim world synchronization is complete before hero selection.

The setup UI now shows localized connection progress, disables repeated start/host/join/room-code taps while the request is pending, re-enables controls after handled failure, and ends a still-pending session when the setup scene is destroyed before successful room confirmation. Status text uses the wrapping `RenderedTextBlock` so Arabic/English messages are not forced into a single line.

## Changed source and tests

- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerConnectionFlow.java` — authoritative-room support policy and initial room transition state machine.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerTransportScene.java` — explicit Internet route; truthful LAN/Bluetooth transport-only explanations.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerSetupScene.java` — connection states, duplicate-submit guard, Lifecycle-v1 membership gate, error cleanup and localized wrapped status.
- `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerConnectionFlowTest.java` — six deterministic tests for transport capability, handshake states, room operation/wait states, membership gate, legacy rejection, retry and failure.
- `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerReconnectLifecycleTest.java` — existing reconnect lifecycle suite re-run unchanged as a focused companion regression.
- `core/src/main/assets/messages/ui/multiplayer.properties` and `multiplayer_ar.properties` — English and Arabic labels/explanations/status keys. Both resources contain 102 keys, no duplicate keys, and all 13 new keys are present.

No wire message, schema, Worker, SQL migration, or server lifecycle behavior changed in this slice.

## Local acceptance evidence

- Focused: `:core:test --tests ...MultiplayerConnectionFlowTest --tests ...MultiplayerReconnectLifecycleTest` — BUILD SUCCESSFUL; 35 JUnit tests, zero failures/errors/skips.
- Full: `gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks` — **BUILD SUCCESSFUL; 58/58 Gradle tasks executed**.
- Full Core JUnit: **270 tests across 25 XML reports; 0 failures, 0 errors, 0 skipped**.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`; **35,276,200 bytes**; SHA-256 `D5545CC826F92191DCA531FBA836D8680FB8EEA529E4326B37C41E89DD8E0498`.
- `git diff --check` passed; protected `Hero.java`, `Mob.java`, and `WorldSnapshot.java` remained unchanged.
- Backend was not modified or rerun in this client-only slice. The preceding Phase 19-B base `ae110ee3dd8afad36aff9989a796a9d7b6308658` had local TypeScript build PASS, Vitest 492/492 and real Workers Durable Object SQLite 32/32; those are predecessor-HEAD evidence, not tests of this client worktree's eventual commit.

## Explicitly not claimed

- No hosted exact-HEAD CI run (branch changes are local and unpushed).
- No Worker deployment or live hosted room create/join smoke.
- No emulator/ADB launch, rendered UI acceptance, Wi-Fi/LAN discovery session, Bluetooth pairing, or physical two-device match.
- No completion of Phase 20 or Phase 21. RTL, touch targets, responsive layouts, lobby presentation and in-app acceptance remain open.

## Next bounded work

Continue Phase 20-B with the actual host/join presentation and room-code create/join/copy flow, verified against lifecycle-v1 server operations and the existing lobby owner/member contract. Keep LAN/Bluetooth in the transport-only state until an authoritative local room protocol and its tests exist. Do not start Phase 21 layout/RTL or Phase 22 deployment work as part of this slice.