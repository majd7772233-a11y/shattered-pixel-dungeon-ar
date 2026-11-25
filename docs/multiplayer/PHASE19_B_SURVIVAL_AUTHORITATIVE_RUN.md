# Phase 19-B - Authoritative Survival run

**Status:** Implemented; local backend and Android automated acceptance passed on 2026-11-25. Aggregate Phase 19 is complete for the implementation/local-test scope. This does not close the later Phase 22 service/deployment preflight or Phase 23 user-led physical-device playtest.

## Rules contract (survivalRulesVersion = 1)

- A run starts with **2-4** connected, ready, alive participants. The start transaction freezes the original cohort in survivalParticipant:<playerId> rows and resets each participant's kills, deaths and score.
- Maximum run depth is **100**. Progress is shared through the existing level-publisher/native-world workflow. The server persists the greatest reached depth and ends the run with DEPTH_LIMIT_REACHED on a committed transition to floor 100.
- Every server-validated native Mob death receipt awards its original participant **one kill and one point**. score equals kills; clients cannot set score directly. A unique reward receipt, the player counters and the accepted action event share the same SQLite transaction.
- Each participant has one life. A genuine positive-HP to zero-HP transition from ALIVE becomes SPECTATOR and increments deaths once. There is no Survival respawn or revival; Blessed Ankh consumption cannot turn a lethal result back into a living Survival participant.
- Voluntary LEAVE changes the participant to LEFT, removes room membership and is terminal for this run. A disconnected socket is **not** a death or leave: the participant remains in the frozen cohort as ALIVE and the run cannot finish while that participant is the only non-terminal member.
- The original cohort cannot be expanded after start. A participant who explicitly left cannot rejoin; an authenticated reconnect by a still-member participant resumes the existing player/session row and saved state.

## Result contract

Only two terminal reasons exist:

- ALL_PLAYERS_ELIMINATED: every original participant is SPECTATOR or LEFT.
- DEPTH_LIMIT_REACHED: floor 100 has been committed and at least one original participant remains ALIVE.

The server creates one immutable result with gameMode=SURVIVAL, draw=false, scoreLimit=null, maxDepth, totalMobsDefeated, a winner and the final score rows. Ranking is deterministic: score descending, kills descending, deaths ascending, then player ID ascending by ordinal string comparison. There are no draws; the first row wins under that tie-break.

The result, gameStatus=ENDED, sequence advancement, terminal event and cleanup/fencing of outstanding native/combat reservations are committed transactionally. The committed MATCH_END is broadcast once. On recovery, the stored result is re-used rather than recomputed or emitted again. Room state includes the persisted result for clients that reconnect after the terminal event.

## Server and protocol enforcement

- SURVIVAL is a playable mode only with survivalRulesVersion=1. New versioned rooms are tagged at creation; the frozen roster and initial run values are committed at MATCH_START.
- Legacy descriptor-only Survival rooms remain fail-closed. After ordinary active-session authentication they retain only the safe PING and LEAVE path; gameplay, resync/reconnect and state mutation are rejected as unsupported.
- JOIN_ROOM is restricted to the lobby. Started runs cannot admit new participants. Reconnect requires the existing bearer/session token and existing room membership; a LEFT participant is not a member and cannot resume.
- Existing publisher authority handoff, session replacement and ordered event replay/snapshot recovery remain the common lifecycle mechanisms. Survival run counters and result receipts are durable room state, not transient publisher memory.
- Native world simulation remains under the existing elected native publisher model. This phase does **not** claim trusted non-player SPD simulation authority or static-map confidentiality; those Phase 18 architecture gates remain deferred until after Phase 22.

## Android behavior

- MultiplayerManager recognizes Survival, but accepts authoritative room/match state only when survivalRulesVersion is exactly 1; unsupported/missing versions fail closed.
- MATCH_END results are validated against the active Survival mode, expected fields, roster size, score invariants, depth, terminal reason, winner and deterministic row ordering. Conflicting replays are rejected.
- A validated result is retained across room-state recovery and is claimed for presentation once per session. The gameplay scene opens a dedicated results window showing terminal reason, depth, monsters defeated, winner and ranked kills/deaths/points.
- User-facing result strings are externalized in the English and Arabic multiplayer message bundles. The terminal lobby window is dismissed before showing the result.

## Automated evidence (local, exact working tree at closeout)

| Check | Result |
|---|---:|
| npm run build (TypeScript) | PASS |
| npm test | PASS — 492 tests / 10 Vitest files; all six protocol/schema/routing/payload guards passed |
| Real Workers Durable Object SQLite integration | PASS — 32/32 |
| :core:test / full JUnit XML reports | PASS — 264 tests, 0 failures, 0 errors, 0 skipped |
| gradlew.bat test assembleDebug | PASS |
| Debug APK | android/build/outputs/apk/debug/android-debug.apk |
| APK size / SHA-256 | 37,106,357 bytes / 6AA5BBF9ACADDBAFC3253B98E8AFA1183196F1AAF93AFE28977F9E5133FBF1E3 |
| git diff --check | PASS |

The real Durable Object tests exercise versioned room admission and legacy rejection, transactional exactly-once Mob scoring across injected event failure/retry and DO eviction, one-time elimination result persistence/recovery, and floor-100 victory persistence/recovery. Existing real WebSocket/SQLite lifecycle tests cover session replacement, reconnect, publisher handoff and authority fencing used by the versioned Survival path.

## Explicitly not claimed

- No production Worker deployment, hosted exact-head CI run or remote service smoke test was performed.
- No physical Android device/emulator gameplay smoke test was performed; that remains a later project gate.
- This milestone does not close global multiplayer phases 20-23 or change the previously recorded Phase 18 trust/confidentiality deferrals.
- The Hero.java, Mob.java and WorldSnapshot.java protected files remain untouched; the protocol schema was not expanded.