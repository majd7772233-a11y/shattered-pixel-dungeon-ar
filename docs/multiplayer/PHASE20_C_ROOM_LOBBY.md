# Phase 20-C - Room-code input and authoritative lobby UX

**Status:** Local implementation and automated acceptance PASS. Parent Phase 20 remains OPEN.

- **Repository:** majd7772233-a11y/shattered-pixel-dungeon-ar
- **Branch:** multiplayer-framework-core-14118577486727081892
**Parent code checkpoint:** 8cd4b829e (local, unpushed)
**Implementation commit:** 44568df3419329776e3c7c636c4d71ace898074b (local, unpushed)

## Scope delivered

- The Join room-code dialog now uses a close-decision hook in WndTextInput. Existing WndTextInput callers retain the original close-after-selection behavior.
- Invalid room codes show localized feedback and keep the editor open with the entered value intact. Valid input is normalized, displayed in the setup scene and immediately starts JOIN_ROOM from the dialog's Join action; users no longer have to confirm the code and then press Join a second time.
- Clipboard paste continues to use the existing WndTextInput controls. A null guard protects clipboard-change callbacks that may arrive before the paste button has been initialized.
- The room code is rendered with explicit left-to-right isolation in the Arabic lobby.
- Before server-confirmed membership, the lobby does not present a local mode, fake 0/capacity roster, or local readiness as authoritative. It reports that it is waiting for the host's mode and server membership.
- After authoritative ROOM_STATE membership, the lobby displays the server-selected game mode, room status, member count/capacity, ready count, owner, each member's class and life state, connection state, and readiness. World-snapshot and all-member readiness waits remain visible.
- Room and player protocol states map to bilingual UI keys through RoomLobbyPresentation; unknown future states fail closed to a neutral "unknown" label instead of displaying raw protocol strings.
- Owner Cancel now follows the same pre-start rule as MultiplayerManager: enabled in LOBBY and READY, disabled after PLAYING or in other states. Pending operations and RECONNECTING continue to disable lobby actions; Ready and Start remain gated by synchronization, membership, owner and all-ready state.

## Tests and build evidence

Focused local command:

    gradlew.bat :core:test --tests "com.shatteredpixel.shatteredpixeldungeon.multiplayer.RoomLobbyPresentationTest" --tests "com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerResourceBundleContractTest" --tests "com.shatteredpixel.shatteredpixeldungeon.scenes.MultiplayerSetupSceneTest" --tests "com.shatteredpixel.shatteredpixeldungeon.multiplayer.MultiplayerLobbyBackActionTest" --console=plain --max-workers=1 --no-daemon

Result: BUILD SUCCESSFUL. The new RoomLobbyPresentationTest covers all supported room states, member life states and owner-cancel gating. The resource contract verifies unique, non-empty, matching English/Arabic keys and referenced UI keys.

Full Core command:

    gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1

Result: BUILD SUCCESSFUL; 32 JUnit XML reports / 310 tests / 0 failures / 0 errors / 0 skipped.

Android Debug APK:

- Path: android/build/outputs/apk/debug/android-debug.apk
- Size: 35,304,581 bytes
- SHA-256: 7DF0ED3BBF48E7D240BB9AEE6FDCBBA06B4BE6E8886AC00055418021373EAC71

Build command:

    set ANDROID_HOME=C:\Users\Magd\AppData\Local\Android\Sdk
    set ANDROID_SDK_ROOT=C:\Users\Magd\AppData\Local\Android\Sdk
    gradlew.bat :android:assembleDebug --rerun-tasks --console=plain --max-workers=1

Result: BUILD SUCCESSFUL; 46 actionable Gradle tasks (all 46 executed with --rerun-tasks). SDK variables were process-scoped; no local.properties was created.

## Explicitly not claimed

- No emulator/ADB launch, keyboard/IME interaction, clipboard interaction, rendered layout review, tablet/safe-inset review or accessibility/touch audit was performed.
- No Worker deployment, live create/join smoke or production service change was performed.
- No exact-head CI, physical-device match, LAN/Bluetooth room authority or native world-play validation is claimed.
- The UI changes are source-level and automated acceptance only. Confirm actual visuals and device keyboard behavior in the later permitted UI/service acceptance gates.
- Phase 20 remains OPEN; LAN/Bluetooth are still transport-only and Phase 22 deployed-service preflight remains open.
