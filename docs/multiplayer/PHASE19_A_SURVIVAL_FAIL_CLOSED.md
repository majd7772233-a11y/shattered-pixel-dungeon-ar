# Phase 19-A - Survival fail-closed baseline

**Status:** Implementation and local automated acceptance complete. Android/JVM and isolated Headless verification passed; see the caveat below for one non-reproducible mismatch from an earlier combined task-graph run.

## Why this slice exists

The existing SURVIVAL mode descriptor is not a complete game mode. It does not define a Survival run lifecycle, progression or score authority, terminal conditions, death/continuation semantics, or exactly-once durable recovery. Treating the descriptor as playable would expose an incomplete path and risk inheriting unrelated Co-op behavior.

Phase 19 is split into two slices. 19-A makes the current limitation explicit and safe. 19-B (not started) will implement the complete authoritative Survival run. Parent Phase 19 remains open until both slices meet their acceptance gates.

## Mode identity versus playability

The server keeps two separate questions:

- isMatchGameMode("SURVIVAL") remains true. The mode is known, so persisted legacy room metadata can be interpreted and recovered.
- isPlayableMatchGameMode("SURVIVAL") returns false. A known descriptor is not automatically a mode that can create or run matches.

Co-op, PvP Arena and Deathmatch remain in the playable set. Unknown values remain invalid rather than being mapped to another mode.

## Server enforcement

### New rooms and lifecycle

- CREATE_ROOM rejects SURVIVAL with UNSUPPORTED_GAME_MODE.
- Unknown mode values retain INVALID_GAME_MODE.
- JOIN_ROOM rejects a room whose persisted mode is not playable.
- MATCH_START rejects non-playable mode metadata, including recovered legacy Survival rooms.

### Existing legacy Survival rooms

The message ingress keeps normal authentication/session checks first. Once a session is authenticated, unsupported-mode room traffic is rejected with UNSUPPORTED_GAME_MODE, except for:

- PING, so the client may test the active connection without gaining gameplay access.
- LEAVE, so a member can safely leave an old room.

Reconnect/resync, READY, CHAT, ACTION, LEVEL_DATA, LEVEL_READY, publisher operations and all other message types remain blocked. The real Durable Object test verifies no membership/state mutation occurs for rejected traffic, PING succeeds, and LEAVE clears membership safely.

## Android behavior

MultiplayerManager preflights the selected mode before sending CREATE_ROOM or requesting MATCH_START. When Survival is selected:

- no room-create or match-start message is sent;
- roomLifecycleError becomes UNSUPPORTED_GAME_MODE and lobby state observers are notified;
- the selected GameMode remains Survival, so the UI cannot misrepresent the selection as Co-op;
- the client does not silently fall back to Co-op.

This is a local guard in addition to server authority, not a replacement for server validation.

## Changed files

- server/src/match-room/mode-rules.ts ? known-mode/playable-mode distinction.
- server/src/match-room/mode-rules.test.ts ? mode-gate regression.
- server/src/match-room/lifecycle.ts ? create/join/start enforcement.
- server/src/match-room/messages.ts ? legacy-room message allowlist.
- server/src/match-room/durable-object-sqlite.integration.do.mjs ? actual Workers SQLite/WebSocketPair coverage.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerManager.java ? Android create/start preflight.
- core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerReconnectLifecycleTest.java ? no-send/local-error regression.

No protocol schema expansion was required. Protected native files Hero.java, Mob.java and WorldSnapshot.java were not modified.

## Backend verification

- npm run build ? PASS.
- npx vitest run src/match-room/mode-rules.test.ts ? PASS, 11/11.
- npx vitest run --config vitest.durable-objects.config.mjs src/match-room/durable-object-sqlite.integration.do.mjs ? PASS, 29/29 in real Workers Durable Object SQLite.
- npm test ? PASS, 485/485 across 9 Vitest files; all six protocol/schema/routing/payload guards passed.

The Durable Object test emits expected exception logs from existing malformed-recovery fixtures (ROOM_RECOVERY_MISSING_GAME_MODE and ROOM_RECOVERY_INCOMPLETE); the full DO suite exits successfully.

## 19-A acceptance and limits

19-A is accepted only as a fail-closed safety baseline: no new Survival room, no joining/starting an old Survival room, no gameplay mutation through old rooms, and a safe authenticated exit path. It does not claim Survival gameplay exists or is enabled.

## Phase 19-B prerequisites

Before enabling Survival, implement and verify the rules contract, death/continuation/rejoin semantics, server-authoritative progression and score, exactly-once result persistence/recovery, Android state/result handling, and real Durable Object tests covering replay, terminal races, reconnect, handoff and eviction. Only then may SURVIVAL enter the playable-mode allowlist.


## Android and native verification

- Android/JVM plus Debug APK: gradlew.bat test assembleDebug --no-daemon --rerun-tasks --console=plain ? PASS; 262 JUnit tests across 24 XML reports, 0 failures/errors/skips. APK: android/build/outputs/apk/debug/android-debug.apk (35,268,324 bytes; SHA-256 87528B25671EB241ED6AC9012D12AC728544DA7D6B8A0DB51336DB7FE04D058A).
- Headless native generation test class: gradlew.bat :core:headlessTest --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeHeadlessGenerationIntegrationTest --no-daemon --console=plain ? PASS, 2/2.
- Caveat: an earlier combined forced invocation including test, :core:headlessTest and assembleDebug produced a same-seed terrain mismatch at cell 43 (expected 12, actual 4). The entire affected Headless class passed separately afterwards. The combined-run cause is not established; no native gameplay code was changed to conceal or bypass it.
