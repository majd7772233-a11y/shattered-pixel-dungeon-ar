# Phase 21-B - Multiplayer visual redesign, navigation and lifecycle acceptance

**Checkpoint date:** 2026-11-26
**Branch:** `multiplayer-framework-core-14118577486727081892`
**Status:** PARTIAL - local source/build/JUnit acceptance and Arabic emulator visual checks pass; the parent Phase 21 and Phase 21-B remain OPEN.
**Implementation commit:** `7e1509691c0da232224fc8e2f2aec253637bb39a` (local/unpushed; documentation is synchronized separately).

## Visual problem and design target

The previous transport/setup UI used a mostly black background and standalone gray buttons. It did not share the visual language of the rest of Shattered Pixel Dungeon. The title, rankings and settings experiences already use the animated stone/cavern `TitleBackground`, `IconTitle` heading and native `Chrome` frames/buttons. Phase 21-B reuses those existing game components rather than introducing an unrelated UI system.

## Implemented visual work

- `MultiplayerSceneStyle.java` centralizes multiplayer menu styling: animated title background, dark overlay for readability, icon/title and localized subtitle, native Chrome panels and centered captions.
- `MultiplayerTransportScene.java` now presents Internet/LAN/Bluetooth as deliberate choices inside a native framed surface. Portrait stacks the three choices; landscape presents three cards in one row. Each card explains its actual current capability. Only Internet proceeds to the authoritative room setup. LAN/Bluetooth descriptions explicitly state that authoritative rooms are not available yet.
- `MultiplayerSetupScene.java` now uses the same background/header/panel language. The Internet setup has clear Host/Join controls and a framed room-code region. Host mode shows a share hint and copy action; Join mode shows a code-entry action and a join hint. An empty connection-status frame is hidden until a real status message exists. Landscape uses a centered compact panel and aligns room code/copy in one row; portrait preserves a stacked flow.
- The two resource bundles contain 132 unique keys each, with exact key parity and no duplicates. Arabic values for the added strings use Java-properties Unicode escapes so they survive Windows shell/file encoding consistently.
- Existing network/session callbacks and authoritative transport boundaries were preserved; the redesign does not make LAN or Bluetooth playable.

## Navigation and rendering lifecycle work carried in this Phase 21-B slice

- `MultiplayerLobbyBackAction` isolates and tests Back behavior for confirmed members, pending entry operations, failed sessions and disconnected transports. The modal requests LEAVE for a stable connected room member; a pending or disconnected session is cancelled through central teardown.
- `MultiplayerManager.endSession()` requests voluntary room departure before clearing pending room state and disconnecting where the transport is still connected. The manager handles pending CREATE/JOIN as room-entry attempts, not as ordinary disconnects.
- `WndMultiplayerLobby`, `MultiplayerSetupScene`, `HeroSelectScene`, `GameScene` and `WndGame` now cover relevant back/exit/scene-destroy cleanup paths and generation-fence late discovery/UI callbacks.
- `ArabicHandler.stripBidiControlCharacters()` removes directional formatting controls only after visual ordering and before bitmap-font rendering. It deliberately preserves ZWJ/ZWNJ. `MultiplayerTextFormatting` no longer injects unsupported LRM glyphs.

## Local automated verification

Command (process-local Android SDK environment only):

```powershell
$env:ANDROID_HOME='C:\Users\Magd\AppData\Local\Android\Sdk'
$env:ANDROID_SDK_ROOT=$env:ANDROID_HOME
.\gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel
```

Result: `BUILD SUCCESSFUL`; 58 actionable Gradle tasks, 10 executed and 48 up-to-date. Core JUnit produced 30 XML reports: **299 tests, 0 failures, 0 errors, 0 skipped**. `git diff --check` passes. English/Arabic resource parity passes at 132 keys per bundle.

Debug APK: `android/build/outputs/apk/debug/android-debug.apk`
Size: 37,077,213 bytes
SHA-256: `3D7E67DB03B6E20D379E333E621DE3204E25FE4C8F23D5B29DEF11D7E8171683`

## Rendered emulator evidence

- Device profile: Pixel_7_Pro, ADB serial `emulator-5554`.
- Arabic transport selector and room setup were inspected at portrait size 1440x3120.
- Forced landscape was inspected at 3120x1440; the transport choices become three columns and room setup becomes a centered compact panel. The room code and copy action share a row. Host and Join states were inspected.
- The emulator size and rotation overrides were reset after these checks.

This is rendered emulator evidence for the Arabic transport/setup surfaces only. It is not a physical device test, and it does not imply a complete room join or gameplay flow. Phase 21-B remains OPEN until the gaps below are closed.

## Remaining acceptance gaps

- Render the same screens in English and inspect mixed-direction identifiers and longer error/status text.
- Inspect tablet/small-screen sizes, true touch-target dimensions, safe insets and screen-reader/focus order where the framework supports it.
- Inspect the actual lobby modal, reconnect, retry and server-confirmed leave/rejoin transitions; verify cancellation during discovery/connect/join and that no empty/stale modal remains.
- Complete loading/error/empty/placeholder-state audit across the actual lobby/gameplay flow.
- No exact-head GitHub Actions, live Worker room smoke, LAN/Bluetooth pairing or physical two-device match was run. No source changes were pushed or deployed.

Phase 20 remains OPEN for lobby/world-sync/readiness. Phase 21-B remains PARTIAL and parent Phase 21 remains OPEN. Do not mark this phase complete until the remaining acceptance gaps are tested on the exact current code.

## 2026-11-26 follow-up - setup feature visibility and LAN/BT UI refinement (PARTIAL)

Code commit: db5daa76e6a6b2fa2750a37729c13573fd474d94 (parent b9f6d4f9f335fb4648b0277d4944704b8950a028); local/unpushed on the permitted branch, now ahead 20.

- Online transport copy names the server-backed room-code/lobby path and all four modes (Co-op, PvP, Deathmatch, Survival), with the six-player maximum qualified as mode-dependent.
- LAN Host presents IPv4:port endpoints on a separate LTR line and provides one copy action. Copy + Start test share a compact bottom row to avoid stacked controls in landscape. LAN Join retains discovery selection and manual IPv4 entry.
- Bluetooth Join changes its action label after a peer is selected. Existing permission/adapter preparation and discovery continuations remain generation-fenced and delayed until Android's external activity has returned and the scene has settled.
- The dynamic status panel is 20 units high, centers its text after wrapping and leaves a gap under the action row. The three 64x64 connection icon atlases remain in the game assets; original files under D:\MyApps\Resource\icons were not modified.
- Latest local acceptance: BUILD SUCCESSFUL; 58 actionable Gradle tasks (10 executed, 48 up-to-date); 300 Core tests / 30 JUnit reports / 0 failures / 0 errors / 0 skipped; git diff --check passed. EN/AR resources have 181 unique keys each with exact parity. APK 37,086,606 bytes; SHA-256 A230FA296BA40B85AFCF6E5014D63F8DD59EC213C5961917D672C4770FCD07F1.
- ADB returned no attached devices after the final source change. 192.168.137.23:5555 timed out; Pixel_7_Pro AVD did not complete package-manager boot. The latest LAN Host copy/start row was therefore not visually inspected and the latest APK was not installed on either device. No live LAN peer handshake, physical Bluetooth pairing or two-device match was performed.
- Phase 21-B remains PARTIAL; parent Phase 21 remains OPEN. English rendered acceptance, tablet, focus order, screen reader, touch targets, full lobby reconnect/leave and hosted service checks remain outstanding. Phase 20 remains OPEN for full shared lobby/world readiness; LAN/Bluetooth remain transport-only.

## 2026-11-26 follow-up - room-entry idempotency and automated UI/resource contracts (LOCAL PASS; PHASE REMAINS PARTIAL)

Code/test commit: `15a40b6265c703ab655026c8d290db0a4d2e2c2b` (parent `3925b524c947a2b7391771227e10ec380295feaf`), local/unpushed on `multiplayer-framework-core-14118577486727081892`.

- `MultiplayerManager.createRoom()` and `joinRoom()` are synchronized and refuse entry while a CREATE_ROOM or JOIN_ROOM operation is already pending. This suppresses repeated requests and conflicting create-vs-join requests until the pending operation resolves.
- `MultiplayerReconnectLifecycleTest.internetSessionNegotiatesLifecycleAndChoosesCreateOrJoinExplicitly()` now verifies that duplicate/conflicting host and guest requests return false and do not add a second transport message.
- `MultiplayerResourceBundleContractTest` adds two automated checks: English/Arabic property declarations are unique, non-empty and have exact key parity; multiplayer UI/error source references resolve in both bundles. The bundles currently contain 181 unique keys each.
- `MultiplayerScreenLayoutTest` exercises centered and paired role-button geometry at virtual widths 135, 160, 240, 320, 360, 480, 600, 720, 900 and 1280.
- Focused lifecycle + resource contract run: BUILD SUCCESSFUL. The resource contract class was rerun after import cleanup and passed.
- Full local `gradlew.bat test assembleDebug --no-daemon --console=plain --max-workers=1 --no-parallel`: BUILD SUCCESSFUL; 58 actionable Gradle tasks (8 executed, 50 up-to-date). Core JUnit: 31 XML reports, 302 tests, 0 failures, 0 errors, 0 skipped. `git diff --check` passed.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`; 37,086,479 bytes; SHA-256 `334F01F021957A18B40DB56E8E17F77E50D51A5AEAEA9043898763345507518B`.
- No emulator/ADB/device rendering, live Worker, exact-head Actions, LAN/Bluetooth peer or physical two-device test was run for this follow-up. Earlier Arabic emulator evidence applies to its recorded earlier revision only. No push, PR, merge or deployment occurred.

Phase 21-B remains PARTIAL and parent Phase 21 remains OPEN. Phase 20 remains OPEN; LAN/Bluetooth are still transport-only, not authoritative multiplayer rooms. Keep English rendered acceptance, tablet/small-screen, safe-inset, touch-target, focus/screen-reader, lobby reconnect/leave/cancel and current-revision end-to-end checks open.
