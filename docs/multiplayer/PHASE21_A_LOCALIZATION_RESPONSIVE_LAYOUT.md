# Phase 21-A - Multiplayer localization, RTL text and responsive setup layout

**Status:** Local implementation and automated acceptance PASS. Parent Phase 21 remains OPEN; Phase 21-B has not started.

**Repository:** majd7772233-a11y/shattered-pixel-dungeon-ar
**Branch:** multiplayer-framework-core-14118577486727081892
**Implementation commit:** 6c82c9d4622abea5ed0ed8eca2c9edda9a509352 (Improve multiplayer Arabic layout and localization, Phase 21-A)

## Scope delivered

Phase 21-A covers bilingual copy, text direction and responsive layout behavior in the transport selector and multiplayer setup scenes. It does not claim emulator visual acceptance or close the complete Phase 21.

- Replaced visible hardcoded LAN IP label/dialog copy and the default LAN host display name with English/Arabic resource keys.
- Replaced BitmapText usage for multiplayer setup titles/status/selection/room-code labels with RenderedTextBlock, reusing the game's existing Arabic shaping, BiDi layout, wrapping and language-aware alignment.
- Added MultiplayerTextFormatting to wrap ASCII identifiers such as room codes, IPv4 addresses and ports with left-to-right marks. Non-ASCII names are left unchanged so Arabic/Unicode device names retain their natural direction.
- Added MultiplayerScreenLayout for bounded horizontal margins, content widths, centered button widths/positions and paired Host/Join role-button geometry. Transport/setup controls clamp to the virtual viewport and allow multiline labels instead of retaining fixed widths that could overflow narrow layouts.
- Kept server/protocol behavior unchanged. No Worker, schema, SQL, transport implementation, session lifecycle or native gameplay behavior was modified. LAN/Bluetooth remain transport-only; this phase does not make them authoritative playable transports.

## Changed source and resources

- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerTransportScene.java
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerSetupScene.java
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerScreenLayout.java
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerTextFormatting.java
- core/src/main/assets/messages/ui/multiplayer.properties
- core/src/main/assets/messages/ui/multiplayer_ar.properties

Both multiplayer resource bundles contain 125 unique keys with exact key-set parity and no duplicates. The six new LAN IP/default-host entries are present in both files. Arabic values were checked as UTF-8 Unicode text without replacement-question-mark corruption.

## Automated tests

- MultiplayerScreenLayoutTest: 5 tests for narrow/medium/wide viewport bounds, safe margins, preferred widths, balanced role-button spacing and tiny/invalid dimensions.
- MultiplayerTextFormattingTest: 3 tests for LTR marks on ASCII identifiers, preservation of non-ASCII/Arabic device names and null/empty input.
- MultiplayerSetupSceneTest: 2 tests for valid and invalid IPv4 input, including whitespace and boundary octets.
- Focused run: 10/10 tests, zero failures/errors/skips.
- Final forced command: gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks - BUILD SUCCESSFUL, 58/58 actionable Gradle tasks; 287 Core JUnit tests across 29 XML reports, zero failures, zero errors and zero skipped tests.
- git diff --check passed. Hero.java, Mob.java and WorldSnapshot.java remain unchanged.

## Debug APK evidence

- Path: android/build/outputs/apk/debug/android-debug.apk
- Size: 35,279,728 bytes
- SHA-256: D82D03BB865269EB9F29729B8D3C7D4F85741FF80BEEE69E75BDC8D6704A3914

The Android SDK was supplied to the Gradle process through ANDROID_HOME and ANDROID_SDK_ROOT; no local.properties or machine-wide environment setting was added.

## Explicitly not claimed

- No exact-head GitHub Actions run exists for this local, unpushed commit.
- No Android app launch, emulator/ADB inspection, screenshot/layout measurement, touch-target runtime check, safe-inset runtime check, tablet/phone visual acceptance or actual Arabic/English modal walkthrough was performed.
- Navigation/back/cancel/leave cleanup, listener/transport teardown acceptance, accessibility focus order, and stale/fake lobby/gameplay placeholder review are reserved for Phase 21-B.
- The local JVM geometry tests validate pure layout calculations; they do not substitute for rendered emulator/device acceptance.

## Phase 21 split and continuation

Phase 21-A is accepted for local source and automated-test scope. The parent Phase 21 remains OPEN.

Phase 21-B - navigation, cleanup, accessibility and visual acceptance - owns:
1. Emulator-visible Arabic/RTL and English checks for portrait/landscape and representative phone/tablet virtual sizes, including safe insets, touch targets, long identifiers, dialogs and modal transitions.
2. Back/cancel/leave cleanup for transports, discovery/listeners, pending room operations, timers and session membership; prove no stale callback or leaked connection remains.
3. Empty/loading/error/retry state review, available accessibility labels/focus order, and stale/fake lobby/gameplay placeholder review.
4. Final end-to-end scene navigation and reconnect/exit acceptance without changing the server-authoritative room contract.

Continue on the same branch from 6c82c9d4622abea5ed0ed8eca2c9edda1a509352. Do not push, open a PR, merge, deploy, create another branch or touch main without explicit authorization. Keep the WebGPT task RUNNING/open.
