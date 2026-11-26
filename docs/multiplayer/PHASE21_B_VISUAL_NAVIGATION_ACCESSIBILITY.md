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
