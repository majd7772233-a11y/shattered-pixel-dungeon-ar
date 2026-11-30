# Phase 20-B — Internet Host/Join and Room Codes

**Status:** Implementation and local automated acceptance committed on the permitted branch. Phase 20 remains OPEN.

**Repository:** majd7772233-a11y/shattered-pixel-dungeon-ar
**Branch:** multiplayer-framework-core-14118577486727081892
**Implementation commit:** 5e8323b461bf8bb1a63041cc15af51593518d8d8

## Scope delivered

- Replaced the single host/join toggle with two explicit role choices in Internet setup.
- Host mode generates a fresh, read-only room code and exposes a dedicated clipboard-copy action.
- Join mode exposes a room-code entry dialog. The existing WndTextInput already provides clipboard paste, so no parallel clipboard-input implementation was added.
- Switching to Host creates a new code; switching to Join clears the previous host code. Reopening setup initializes the code according to the selected role.
- The primary action is labeled Create Room or Join Room according to the selected role.
- Room codes are trimmed, uppercased with Locale.ROOT and validated as strict ASCII values matching [A-Z0-9_-] with a length from 3 through 32. Generated codes are eight characters and omit visually ambiguous letters and digits.
- The same canonical code is used in the WebSocket path. This is significant because the Worker routes the path room identifier to Durable Object identity through idFromName(roomCode); differently cased paths would select different room identities.
- Invalid codes are rejected locally before a network session is started.

## Server rejection handling

The server remains the source of truth for room existence, lifecycle and capacity. No client-side room-existence database, room-list endpoint or synthetic capacity calculation was added.

The client now reads the server error field from the correlated ERROR payload instead of replacing every rejection with a generic ROOM_OPERATION_REJECTED value. Known error codes have distinct localized messages:

- ROOM_NOT_FOUND
- ROOM_FULL
- ROOM_NOT_JOINABLE and MATCH_ALREADY_STARTED
- ROOM_ALREADY_EXISTS
- ROOM_CLOSED
- INVALID_ROOM_CODE

When a host receives a room-code collision or a closed Durable Object identifier, the client generates a replacement and asks the user to retry Create Room. It does not silently retry. When a join attempt fails, the entered code is preserved for correction or another attempt.

The server lifecycle implementation and protocol catalog were not changed. The known server room-capacity rules remain authoritative; this UI slice does not add or claim a new mode/capacity selector.

## Localization

Both multiplayer.properties and multiplayer_ar.properties contain the new role, room-code, clipboard and error-message keys. Both files were checked for duplicate keys and contain 119 keys each. Arabic text was read as UTF-8 and verified as Unicode text, not inferred from terminal glyph rendering.

## Tests and build evidence

Focused tests for room-code validation/generation, endpoint normalization, invalid path characters, server error extraction and error-to-message mapping passed.

Final full local command:

    gradlew.bat test assembleDebug --no-daemon --console=plain --rerun-tasks

Result: BUILD SUCCESSFUL; 58/58 Gradle tasks executed. Core JVM test reports: 26 XML reports, 277 tests, zero failures, zero errors and zero skipped tests.

Debug APK:
- Path: android/build/outputs/apk/debug/android-debug.apk
- Size: 35,278,404 bytes
- SHA-256: C96283D21CD4E07396D6A269EFA7715DD69FFBF997F628E01C0E5C19396288BE

Android SDK discovery for this run used the existing SDK at C:\Users\Magd\AppData\Local\Android\Sdk through process-scoped ANDROID_HOME and ANDROID_SDK_ROOT values. No local.properties file was added to the repository.

## Explicitly not claimed

- No exact-head GitHub Actions run exists for this unpushed local commit.
- No Worker deployment, live room create/join smoke or production service change was performed.
- No emulator/ADB launch, rendered UI inspection, clipboard interaction on a device, LAN/Bluetooth pairing or physical two-device match was performed.
- LAN and Bluetooth remain transport-only; Phase 20-B only improves the Internet lifecycle-v1 route.
- Full lobby state UX, native world synchronization/readiness acceptance and MATCH_START visual acceptance remain open work. Phase 21 RTL/layout/navigation was not started.
- Protected Hero.java, Mob.java and WorldSnapshot.java were not modified.

## Continuation boundary

Continue from client implementation commit cb2e5605819511bac5ce4a983f4742b6bb000d83 on the same branch. Do not create branches, touch main, fetch/reset/rebase/merge, push, open a PR, merge or deploy without explicit authorization. Keep the WebGPT task RUNNING/open; do not submit or terminate it.
## Follow-up — 2026-11-30 — lifecycle-v1 room-entry acknowledgement repair

This is a bounded client-side follow-up to the previously committed Host/Join UI. It does not close Phase 20 or claim that a deployed room was exercised.

### Source changes

- The canonical Internet room endpoint now requests lifecycle-v1 explicitly with `?lifecycle=1`. The WebSocket HTTP request-target builder preserves the query string, and the Worker forwards the original request to the Durable Object. The Durable Object's initial `SESSION` reports `roomLifecycleVersion: 1` when this flag is active.
- `CREATE_ROOM` and `JOIN_ROOM` now validate the correlated ACK payload: `accepted` must be true and `operation` must match the pending operation. Unrelated request IDs do not release the pending entry operation.
- A successful ACK is provisional for room entry. The client keeps CREATE/JOIN pending until a lifecycle-v1 `ROOM_STATE` confirms that this client is a room member in a created room. The pending timeout now distinguishes `ROOM_OPERATION_TIMEOUT` (no accepted ACK) from `ROOM_STATE_TIMEOUT` (ACK accepted but no authoritative room state).
- READY, MATCH_START and LEAVE retain their ACK-completed behavior. Server ERROR codes remain correlated and are surfaced through the existing localized rejection mapper.
- The Join room-code dialog is attached to the active setup scene rather than switching through `GameScene.show`; it refuses to open after the setup scene is destroyed or while connection submission is pending.

### Local verification

- Focused Android/Core run: five JUnit XML reports / **73 tests / 0 failures / 0 errors / 0 skipped**. Classes: `InternetTransportProtocolTest` (23), `MultiplayerErrorMessagesTest` (9), `MultiplayerReconnectLifecycleTest` (35), `MultiplayerRoomCodeTest` (4), and `MultiplayerSetupSceneTest` (2). The run used `--rerun-tasks`.
- Backend: `npm test` — **492 tests across 10 files passed**, along with all six protocol/schema/routing/payload guards. `npm run build` (TypeScript) passed. No backend source change was required in this follow-up.
- Android Debug APK: `android/build/outputs/apk/debug/android-debug.apk`, **35,303,207 bytes**, SHA-256 `81DB8F934CD809DABB14BBAA20A4EE08319C24A502C52D29E49C92D1ED429479`. The forced `:android:assembleDebug --rerun-tasks` completed 46/46 tasks.
- `git diff --check` passed.

### Not verified / continuation boundary

- No deployed Worker create/join smoke, no Worker deployment, no exact-head CI, no emulator/ADB or rendered UI inspection, and no physical-device test was performed. The endpoint and request/response contract are verified locally; live service compatibility still requires the later deployed-service preflight.
- LAN/Bluetooth, native world sync, lobby readiness/MATCH_START acceptance, and gameplay modes were not changed. Protected native SPD files remain outside this slice.
- Parent Phase 20 remains OPEN. This is local client implementation and automated acceptance only; it is not proof that the production room service currently accepts a host and a second client.

### Re-verification — 2026-11-30 — test-only lifecycle negotiation coverage

- Backend full suite: 495/495 Vitest tests across 10 files passed, with all six protocol/schema/routing/payload guards. TypeScript build passed.
- Worker entrypoint test verifies that the same WebSocket Request, including lifecycle=1, reaches the named Durable Object. MatchRoom integration tests exercise the real fetch upgrade path and verify lifecycle v1 is persisted and advertised in SESSION.
- MatchRoom room-entry tests verify correlated CREATE_ROOM and JOIN_ROOM ACK order, authoritative ROOM_STATE membership/roster updates, and correlated ROOM_NOT_FOUND rejection. Server production source was not changed by this follow-up.
- Android Core full suite: 307 tests across 31 JUnit XML reports; zero failures, errors or skipped tests. Debug APK build passed (46 actionable tasks; 5 executed, 41 up-to-date). APK: 37,160,695 bytes; SHA-256 7F06F3BDB9C99DBCFDE5931CDB2ADE42FE38BD6637197853B44ADF34C2D774A3.
- These are local automated results only. No Worker deploy/live room smoke, exact-head CI, emulator/ADB rendering, or physical-device match is claimed. Phase 20 remains OPEN.
