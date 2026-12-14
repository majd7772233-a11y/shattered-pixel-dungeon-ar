# Multiplayer Repository Source-File Reference

> Inventory baseline: branch HEAD eb2075b3f09ca4779773140b7e6539a6655f6824. This document maps project areas and multiplayer-critical paths. It does not claim that every one of the repository's 1,963 tracked files has been manually reviewed line by line.

## 0. Publisher handoff Integrity Hold recovery design

- PUBLISHER_HANDOFF_INTEGRITY_REPAIR_RUNBOOK.md defines the design-only operator evidence and repair contract. It is not an active command or endpoint.
- server/src/worker.ts is the public Worker router; it forwards /room/ requests to the named Durable Object.
- server/src/protocol/types.ts defines MATCH_ROOM plus optional operator JWKS/issuer/audience and internal HMAC bindings; these values are not configured, and no administrator role is wired.
- server/src/match-room/index.ts authenticates WebSocket reconnects with player session tokens, rotates those tokens, and contains the publisher-handoff mismatch/quarantine transaction.
- server/src/match-room/base.ts reads the durable hold marker and blocks publisher readiness.
- server/src/match-room/messages.ts rejects mutation frames while held; server/src/match-room/actions.ts also blocks LEVEL_DATA under the hold.
- server/src/match-room/persistence.ts defines room SQLite records, including processed_actions and events. There is no application-level integrity-repair audit table or operator command.
## 0. Integrity Hold operator-plane partial implementation

- server/src/admin/integrity-operator-auth.ts: standalone ES256/P-256 operator JWT verification and HMAC Worker-to-Durable-Object request-signing primitives. It is currently not wired into server/src/worker.ts or MatchRoom.fetch().
- server/src/admin/integrity-operator-auth.test.ts: six focused crypto/authentication tests; these verify primitives only, not a live operator endpoint.
- server/src/admin/integrity-hold-inspection.ts: read-only Durable Object SQL inspection builder for hold metadata, exact reservation correlation, processed receipt/event hashes, snapshot digest/completeness, claims and NO-GO reasons. It is currently not called by MatchRoom. server/src/admin/integrity-hold-inspection.test.ts adds three helper-level read-only/fail-closed tests.
- server/src/protocol/types.ts: optional operator JWKS/issuer/audience and Worker-to-DO HMAC secret bindings. They are not configured in the current Wrangler deployment.
- server/src/worker.ts and server/src/match-room/index.ts: no operator route or internal command is connected yet. Do not claim operator access is live; Phase 21-C.1-N remains PARTIAL.

## 0.1 Integrity Hold inspect route security contract (design-only)

- INTEGRITY_OPERATOR_INSPECT_ROUTE_CONTRACT.md specifies proposed public Worker and private DO inspect route shapes, canonical roomCode binding, HMAC+nonce envelope, durable replay consumption, bounded body handling, separate JWT jti rate/audit policy and required integration regressions. It is a design document, not an active route.
- server/src/admin/integrity-operator-auth.ts remains nonce-free and unconnected; server/src/admin/integrity-hold-inspection.ts remains a read-only builder that is not called by MatchRoom.
- server/src/worker.ts and server/src/match-room/index.ts still have no operator dispatch. MatchRoom currently responds generically to non-WebSocket paths; future dispatch must be exact and fail closed.
- Current helper baseline: 9 tests pass across the two admin test files; TypeScript noEmit passes.

## 0.2 Integrity Hold operator credential lifecycle (design-only)

- INTEGRITY_OPERATOR_CREDENTIAL_LIFECYCLE.md defines the proposed global INTEGRITY_OPERATOR_GUARD, one-use token jti consumption, cross-room subject rate limiting, audit-ack boundary, token retry semantics and strict JOSE/JWT/JWKS parser requirements.
- Current integrity-operator-auth.ts validates ES256 claims/signature and returns jti but does not consume it, revoke tokens or enforce rate limits. The proposed guard and its binding are absent.
- Global jti consumption is separate from the room-local HMAC nonce specified in INTEGRITY_OPERATOR_INSPECT_ROUTE_CONTRACT.md. Both gates are required before the Worker/DO route can be exposed.
- Current full Worker baseline is 521/521; no guard/audit/parser hardening tests exist.

## 1. Repository structure

> The top-level counts below are the historical source-audit baseline, not a live recount of the current tree.

The audited Git tree contains 1,963 tracked blobs at the baseline. Main top-level areas:

| Path | Approx. tracked files | Responsibility |
|---|---:|---|
| SPD-classes/ | 81 | Shared game/engine support classes |
| android/ | 55 | Android application, launcher, platform adapter, resources and native dependencies |
| core/ | 1,695 | Main game engine, assets, multiplayer Java, and JVM tests |
| desktop/ | 16 | Desktop launcher/platform module |
| ios/ | 63 | iOS/RoboVM platform module |
| docs/ | 6 at the original source audit plus new multiplayer docs | Contributor/platform docs and this maintained engineering guide |
| gradle/ | 2 | Gradle wrapper support |
| protocol/ | 1 | Shared JSON Schema |
| server/ | 8 | Cloudflare Worker/Durable Object source, tests, package and deployment config |
| services/ | 17 | News/update service modules |
| .github/ | 3 | Workflow automation |

The directory counts are a repository-tree snapshot. Recalculate them after source additions, moves or removals.

## 2. Gradle and runtime modules

settings.gradle includes:
- :SPD-classes;
- :core;
- :android;
- :ios;
- :desktop;
- :services;
- :services:updates:debugUpdates;
- :services:updates:githubUpdates;
- :services:news:debugNews;
- :services:news:shatteredNews.

Root build variables at the audited commit:
- Android Gradle Plugin 9.1.0;
- Java compatibility 11;
- Android compile/target SDK 36 and minimum SDK 21;
- libGDX 1.14.0;
- Controllers extension 2.2.4;
- RoboVM 2.3.24;
- app ID com.magd.shatteredpixeldungeon.

These are observed baseline values. Re-check before modifying build configuration.

## 3. Root and project-memory Markdown files

At the pre-Batch-2 baseline there were 15 tracked Markdown files:

| Path | Role |
|---|---|
| GPT.md | AI continuation rules/checkpoint and historical implementation notes |
| ROADMAP.md | Authoritative 23-phase plan, dependencies and acceptance gates |
| MULTIPLAYER_CONTINUATION_NOTES.md | Superseded historical checkpoint; not current phase authority |
| docs/PULL_REQUEST_TEMPLATE.md | PR contribution template |
| docs/getting-started-android.md | Android build/setup instructions |
| docs/getting-started-desktop.md | Desktop build/setup instructions |
| docs/getting-started-ios.md | iOS build/setup instructions |
| docs/recommended-changes.md | App branding/version/translation customization guidance |
| docs/multiplayer/README.md | Multiplayer documentation index/source-of-truth contract |
| docs/multiplayer/PROJECT_OVERVIEW.md | Product scope and terminology |
| docs/multiplayer/SYSTEM_ARCHITECTURE.md | High-level project/runtime/server architecture |
| docs/multiplayer/COMPONENT_AND_FILE_MAP.md | Component responsibilities/change impact |
| docs/multiplayer/AUTHORITATIVE_DATA_FLOWS.md | Native-to-server-to-client paths |
| docs/multiplayer/BUILD_TEST_AND_CI.md | Build/test/deployment/CI evidence |


Batch 2 adds:
- ANDROID_NATIVE_INTEGRATION.md;
- SERVER_VALIDATION_AND_STORAGE.md;
- PROTOCOL_MESSAGE_CATALOG.md;
- TEST_MATRIX.md;
- SESSION_RECOVERY_AND_SECURITY.md;
- SOURCE_FILE_REFERENCE.md.

The temporary rollout tracker is retained while Batch 3 is pending; it must be deleted after that plan has been reviewed and the permanent reference index/checkpoint are finalized.

## 4. Multiplayer Java package inventory

Base path: core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/

The package has 49 Java files at the Phase16B local-acceptance checkpoint:

| File | Main responsibility |
|---|---|
| BluetoothTransport.java | Core Bluetooth facade with injected provider, validated endpoint and generation-fenced state |
| BluetoothFrameCodec.java | Strict UTF-8 newline frame codec with a 16 MiB bound |
| BluetoothDeviceAccess.java | Platform boundary for Android Bluetooth permissions, paired peers, search and host visibility |
| BluetoothDeviceAccessRegistry.java | Application-level access point for the active Android device manager |
| BluetoothDeviceInfo.java | Validated MAC and sanitized device metadata shared by discovery and setup |
| BluetoothDeviceDiscoveryController.java | Generation-fenced paired/nearby catalogue, 20-second search lifecycle, selection and removal |
| BluetoothHostPreparationController.java | Permission/adapter readiness + lifecycle-gated host discoverability before startup |
| CoopMode.java | Co-op rule descriptor |
| DeathmatchMode.java | Deathmatch rule descriptor |
| EmbeddedMatchAuthority.java | Small embedded/local authority helper; not a Worker replacement |
| GameMode.java | Mode descriptor interface |
| InternetTransport.java | Generation-fenced TCP/TLS/WebSocket client; cancellable in-flight HTTP Upgrade; synchronized socket/stream ownership and generation-scoped control frames |
| LANTransport.java | Phase 15A TCP host/guest plus lifecycle-bound Phase 15B UDP announcement/discovery API |
| LanEndpoint.java | LAN direct endpoint parser |
| LanFrameCodec.java | Bounded strict UTF-8 TCP frame codec |
| LanDiscoveryPacket.java | Versioned bounded UDP discovery packet codec |
| LanNetworkInterfaces.java | Usable IPv4 local/directed-broadcast interface selection |
| LanHostAnnouncer.java | Host UDP advertisement lifecycle worker |
| LanHostDiscovery.java | Bounded cancellable UDP discovery receiver |
| LootClaimManager.java | In-memory claim helper |
| MessageRouter.java | Exhaustive 31-value outer-message router; typed gameplay/lifecycle routes plus explicit non-routed decisions for ROOM_AUTH_* and HERO_SELECT control messages |
| MessageType.java | 31-value outer protocol enum, aligned with protocol/schema.json |
| MultiHeroManager.java | Native Hero enumeration/nearest-hero helper |
| MultiplayerActionDispatcher.java | Native Hero action dispatch bridge |
| MultiplayerManager.java | Client session/reconnect, lifecycle gate, room operations, sequence, identities and publication |
| MultiplayerLobbyBackAction.java | Pure policy for safe lobby Back behavior and pending/disconnected room flows |
| MultiplayerSceneStyle.java | Shared animated title background, IconTitle, native Chrome frames and captions for multiplayer scenes |
| MultiplayerScreenLayout.java | Pure virtual-viewport horizontal margins, centered control sizing and role-button geometry |
| MultiplayerTextFormatting.java | Keeps protocol identifiers free of visible BiDi control glyphs; RenderedTextBlock handles mixed-direction layout |
| RoomLobbyState.java | Validated authoritative ROOM_STATE roster and revision for the lobby |
| RoomMemberInfo.java | Immutable member identity/class/state/readiness/connectivity model |
| MultiplayerRunProgress.java | Run progress state serialization/restore |
| NativeCombatAuthorityPolicy.java | Authority selection helper for native combat |
| NativeCombatJson.java | Strict JSON writer for combat payloads |
| NativeHeroBuffTickPublisher.java | Native Hero Buff tick capture/publish |
| SpiritBow.java | Native SpiritArrow projectile and optional multiplayer completion context; verify asynchronous `MissileSprite.onComplete()` and native Hero report lifecycle. |
| SnipersMark.java | Native SnipersMark expiry and `doAction()` Bow/marked-target selection. |
| NativeItemActionPublisher.java | Selected native item action publication |
| NativeItemUse.java | Item-use preflight and fail-closed allowlist |
| NativeMobCombatDelta.java | Secondary native Mob delta capture |
| NativeMoveTransaction.java | Request/Commit validator for one-event Native PLAYER_MOVED plus a required server post-action SNAPSHOT. Validates independent run/floor seed, exact sequence, COOP mode, complete Native Level arrays, a 2-4 unique-player roster, mover destination/life state and publisher identity; no executor or rollback. |
| NativeMoveRequestParser.java | Strict authenticated LAN Native MOVE envelope parser. Requires exact fields/session/sender/world identity and accepts numeric identity/index fields only as bounded JSON long integer tokens; decimal/exponent tokens are rejected to avoid floating-point rounding. |
| NativeMoveRequestParserTest.java | Parser regressions for session/world binding, exact/duplicate/malformed fields, integer bounds, and fractional seed/position tokens that previously rounded to live integer values. |
| EyeOfNewt.java | Owner-aware visionRangeMultiplier(Hero) resolves the trinket using the Hero supplied by Level.updateFieldOfView; no-argument legacy helper preserved. |
| NativeMoveStepPreflight.java | Read-only admission guard for a direct adjacent visible EMPTY/EMPTY_SP move. Requires actor-owned FOV to match request-local FOV, rejects Vertigo/GreaterHaste/Freerunner and automatic-search side effects (Foresight, Talisman, visible secrets), and performs no persistent actor/world mutation or action commit. |
| NativeMoveStepMutation.java | Actor-thread-confined rollback-only prepared movement using NativeMoveStepStateWitness and NativeMoveMutationJournal; no commit method or Sprite tween. |
| NativeMoveStepMailboxTransaction.java | Actor/Render/Actor Native MOVE transaction handoff; the lease-aware overload is used by MultiplayerManager for authenticated LAN guest NATIVE_MOVE_REQUEST and retains the room lease through Actor commit/rollback and Render finalization. Narrow LAN guest path only; not generic Internet ACTION routing or proof of two-peer gameplay. |
| Actor.java | Four-argument submitNativeActorCommand overload exposes the existing NativeActorCommandMailbox owner-thread continuation stage. |
| NetworkActionBridge.java | Native HeroAction → network action mapping |
| NetworkActionType.java | Gameplay action enum |
| NetworkMessage.java | Outer envelope and parser |
| NetworkTransport.java | Common transport interface |
| PlayerFOV.java | Local field-of-view calculation |
| PvPMode.java | PvP rule descriptor |
| RemotePlayer.java | Remote participant model, local Hero replica and server-authored isReady room metadata |
| RemotePlayerActionReceiver.java | Explicit RemoteHero setup/legacy helper; no longer a generic top-level default receiver for outer message kinds |
| SPDLevelSnapshot.java | Native snapshot exporter |
| SurvivalMode.java | Survival rule descriptor |
| TransportCallback.java | Transport callback interface |
| WorldSnapshot.java | Snapshot validation, restore, entity reconciliation and rollback |

For line/method responsibilities, use COMPONENT_AND_FILE_MAP.md and the Phase 10-E protocol, Android and test closeout references.


## 4.1 Phase 10-C JVM protocol/receiver tests

| Test path | Current source evidence |
|---|---|
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NetworkProtocolParityTest.java | 15 JVM tests for canonical envelope parser/serializer, strict required and optional fields, version/sequence, malformed JSON, unknown types, scoped LAN/Bluetooth legacy compatibility, HeroAction Optional mapping and transport framing/action parsing. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java | Historical Phase 11-B baseline: 74 @Test methods at SHA `2574489`; current 2026-12-04 source has 99 declarations. Current additions cover RemoteHero trap TimeBubble ownership/non-interruption, actor-aware Trap.trigger identity, legacy local press fallback, non-Hero fallback, Rejuvenating Steps talent-point/cooldown/icon ownership, and denial of host-talent borrowing. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/levels/traps/PitfallTrapTest.java | 4 tests: RemoteHero delayed-pit type guard/no host fall, local-Hero fall flag preservation, Mob Chasm death preservation and guest-owned delayed-pit Buff |

These are automated JVM tests. They do not prove a production Worker deployment or a physical two-device session.

## 5. Native engine integration paths

| File | Why it matters |
|---|---|
| actors/Actor.java | Scheduler, Actor time/cooldown, shared actor gating and deferred result publication |
| actors/Char.java | Native shared combat/buff/damage behavior inherited by Hero and Mob |
| actors/hero/Hero.java | Main local player action, native combat, item mutation, death/revival and action publisher hooks |
| actors/hero/RemoteHero.java | Delegated native Hero representation with passive act(); refreshNativeFieldOfView() calculates an actor-owned Char.fieldOfView array without aliasing Level.heroFOV. |
| actors/hero/Talent.java | Hero talent definitions and Buff presentation; Rejuvenating Steps cooldown projection resolves from Buff.target Hero |
| actors/mobs/Mob.java | Native AI, Mob scheduling, Hero target ownership and Mob damage reports |
| levels/Level.java | Native world geometry/metadata, respawner, cell occupancy and actor-based FOV. updateFieldOfView uses the supplied Hero for EyeOfNewt range; cell occupancy/traps/Chasm remain only partially actor-scoped. |
| levels/features/Door.java | Native shared DOOR/OPEN_DOOR terrain changes; server movement validation permits opening at MOVE target and closing at MOVE source only |
| levels/features/Chasm.java | Native jump prompt, room-wide FALL and landing; heroFall/heroLand remain bound to local Dungeon.hero |
| multiplayer/MessageRouter.java | PLAYER_MOVED updates remote position/sprite without invoking occupancy; LEVEL_TRANSITION applies shared floor transitions to each peer local Hero |
| server/src/validators/world-state.ts | Validates exact native tile terrain changes, including door open at target and close at source, and checks all Terrain flags |
| server/src/validators/floor-transitions.ts | Resolves trusted native FALL intent and requires safe destination snapshot/landing for the room transition |
| server/src/index.test.ts | Door open/close movement snapshot validation, unrelated terrain mutation rejection, and Chasm FALL safe-landing validation |
| levels/traps/Trap.java | Legacy trigger() retains Dungeon.hero context; actor-aware trigger(Hero) forwards explicit cell activator; default activate(Hero) falls back to existing activate() implementations |
| levels/traps/CursingTrap.java | Curses the activating Hero when it occupies the trap cell; shared heap-item curse remains |
| levels/traps/GuardianTrap.java | Beckons newly spawned Guardians toward the activating Hero; Mob/world spawn changes remain shared |
| levels/traps/GeyserTrap.java | Uses the Hero-safe knockback direction selection for all Hero subclasses |
| levels/traps/GrimTrap.java | Applies the Native 90%-HT safety cap to any Hero while preserving host-only death/game-over handling |
| plants/Swiftthistle.java | TimeBubble delayed trap presses retain their owner when Trap.trigger is finally called |
| items/artifacts/TimekeepersHourglass.java | TimeFreeze delayed trap presses retain their owner when Trap.trigger is finally called |
| levels/traps/PitfallTrap.java | DelayedPit Buff belongs to the activating Hero; victim dispatch remains type-safe: local Hero retains room-wide fall, Mob retains Native Chasm death, RemoteHero remains on the current floor until actor-scoped transitions exist |
| Dungeon.java | Run seed, generation, depth and floor lifecycle; seed is injected before generation through HeroSelectScene |
| scenes/TitleScene.java | Multiplayer entry point |
| scenes/MultiplayerTransportScene.java | Shared game-menu visual system; responsive portrait cards and three-column landscape transport selector |
| scenes/MultiplayerSetupScene.java | Shared game background/header/Chrome room setup; responsive role/code/copy/start controls, localized hints, LAN/Bluetooth discovery and lifecycle cleanup |
| scenes/HeroSelectScene.java | Applies the authoritative seed before native game creation |
| scenes/GameScene.java | Publishes current native level, ticks the lobby and gates native turns/cell input until PLAYING |
| windows/WndMultiplayerLobby.java | In-game lifecycle lobby: authoritative roster/readiness, owner Start/readiness reset, Leave and reconnect/failure exit |
| scenes/InterlevelScene.java | Native floor and revival transition lifecycle |

## 6. Android platform files

| Path | Role / current finding |
|---|---|
| android/src/main/java/com/shatteredpixel/shatteredpixeldungeon/android/AndroidLauncher.java | Android startup; registers the RFCOMM provider and Activity-owned Bluetooth device manager; forwards permission/system-activity results and disposes the manager |
| android/src/main/java/com/shatteredpixel/shatteredpixeldungeon/android/AndroidPlatformSupport.java | Platform support utilities; no Bluetooth provider registration was found |
| android/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/AndroidBluetoothProvider.java | Classic RFCOMM provider; server/client socket ownership, bounded connect timeout, pre-connect discovery cancellation, pairing failure reporting, strict frame reader, serialized writes and generation-fenced cleanup |
| android/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/AndroidBluetoothDeviceManager.java | Activity-bound runtime permission/adapter consent, paired peer enumeration, bounded Classic discovery receiver, host discoverability result and receiver lifecycle |
| android/src/main/AndroidManifest.xml | Bluetooth hardware optional; legacy BLUETOOTH/ADMIN through API30, BLUETOOTH_CONNECT/SCAN/ADVERTISE for API31+, ACCESS_FINE_LOCATION capped at API30 |

Phase16B adds the paired/discovered Classic peer catalogue, platform runtime consent/adapter enabling, host visibility consent, separate Bluetooth MAC selection, paginated picker, bilingual error handling and scene/controller generation fences. API33+ registers the discovery receiver as EXPORTED for Bluetooth privileged-companion broadcasts; timeout and failure stop adapter discovery and unregister the receiver. See ANDROID_NATIVE_INTEGRATION.md and PHASE16_BLUETOOTH_TRANSPORT.md.

## 7. Backend file inventory after the three-stage source refactor

`server/src/index.ts` remains the official 35-line Cloudflare Worker entry and compatibility facade; it re-exports the default router from `server/src/worker.ts`, all original public named exports, and `MatchRoom`, whose single class definition is in `server/src/match-room/index.ts`. Its moved implementations are under:

- `server/src/protocol/types.ts`;
- `server/src/validators/` — entity identity, floor transitions, equipment, item state, abilities, shop, world actions, inventory claims/economy, world items, Hero buffs, world state and combat state;
- `server/src/util/seeded-rng.ts`.

The original `server/src/index.test.ts` and `server/src/native-pickup-side-effect.test.ts` remain on the existing `./index` import path. `server/src/entrypoint.test.ts` covers Worker routing through the root facade. The Worker handler is in `server/src/worker.ts`; the root `index.ts` keeps the original Wrangler main path and re-exports the default handler. Wrangler `main`, `MATCH_ROOM` binding, `MatchRoom` class name and migration tag remain unchanged. Historical sizes: 3,635 lines after Stage 1; 51 lines after Stage 2; 35 lines after Stage 3.



server/ contains:
- package.json and package-lock.json;
- tsconfig.json;
- wrangler.jsonc;
- scripts/validate-phase7-native-mutation-schema.mjs;
- scripts/validate-spirit-arrow-schema.mjs (strict NativeAttackPayload SpiritArrow metadata/conditional schema parity);
- scripts/validate-publisher-handoff-schema.mjs (publisher handoff/rebase schema contract);
- scripts/validate-phase10-protocol-enums.mjs (ordered Java/schema enum and protocol-version parity);
- scripts/validate-phase10-routing.mjs (31-message classification, 12 Worker inbound routes, 19 known non-inbound values, 31 Android route decisions and 23 explicit ACTION branches).
- src/index.ts (35-line Worker entry + compatibility facade);\r\n- src/worker.ts (default Worker request router);
- src/match-room/ (base, persistence, combat, snapshots, actions, messages, final MatchRoom class);
- src/protocol/types.ts;
- src/protocol/message-admission.ts and src/protocol/message-admission.test.ts (Worker envelope classification, fail-closed admission and regressions);
- src/validators/ (14 domain modules);
- src/util/seeded-rng.ts;
- src/index.test.ts;
- src/native-pickup-side-effect.test.ts;
- src/protocol/message-admission.test.ts;\r\n- src/entrypoint.test.ts (Worker root-entry/routing integration).

`server/src/index.ts` is the Worker entry and compatibility facade; `server/src/worker.ts` owns default request routing; the complete `MatchRoom` class lives in `server/src/match-room/index.ts`. Pure validator implementations live in the focused modules listed above. See SERVER_VALIDATION_AND_STORAGE.md.

## 8. Protocol and automation files

| Path | Responsibility |
|---|---|
| protocol/schema.json | Draft-07 schema, protocol 1.0.0, envelope and native payload definitions, including `SPIRIT_ARROW`/`spiritArrow` conditional contract |
| .github/workflows/multiplayer-ci.yml | Backend build/tests and Android JVM tests/debug APK compile |
| .github/workflows/deploy-server.yml | Cloudflare Worker deployment from master/main or manual dispatch |
| .github/workflows/release.yml | Release workflow; inspect before release changes |
| server/wrangler.jsonc | Worker main entry, Durable Object binding and SQLite migration tag |
| build.gradle / settings.gradle | Shared app metadata, toolchain and included Gradle projects |
| core/build.gradle / android/build.gradle | Core and Android module dependencies/build configuration |
| gradle.properties / gradlew / gradlew.bat / gradle/wrapper | Gradle runtime/tooling |

## 9. Large source files and remaining refactor scope

The following sizes are historical source-baseline values. The approved three-stage source refactor is limited to `server/src/index.ts`. `Hero.java`, `Mob.java` and `WorldSnapshot.java` are explicitly protected and must remain unchanged; their rows below are inventory only.

| File | Historical bytes | Historical responsibility / current decision |
|---|---:|---|
| server/src/index.ts | Historical baseline: 658,825 bytes / 10,095 lines | Stage 1 extracted validator/type/helper declarations; after Stage 2 it is the 51-line Worker entry and compatibility facade, not the MatchRoom class owner |
| core/.../actors/hero/Hero.java | 117,061 | Protected by the user: do not split or modify as part of this work |
| core/.../multiplayer/WorldSnapshot.java | 83,795 | Protected by the user: do not split or modify as part of this work |
| core/.../multiplayer/MessageRouter.java | 68,021 | Message parsing, combat, snapshot, accepted action and event application |
| core/.../actors/mobs/Mob.java | 66,010 | Protected by the user: do not split or modify as part of this work |
| core/.../scenes/GameScene.java | 60,874 | Scene lifecycle, render-thread integration, sprites and game UI |
| core/.../levels/Level.java | 55,788 | Geometry, generation, native metadata, transitions and shared world state |
| core/.../multiplayer/MultiplayerManager.java | 30,457 | Session, transport, sequence, identity and publication coordinator |
| server/src/index.test.ts | 337,158 | 5,556-line test file with 57 describe groups and 277 test declarations |
| core/.../NativeCombatRuntimeIntegrationTest.java | See Git tree/source | 2,648-line integration test with 46 methods |

The user explicitly excluded Hero.java, Mob.java and WorldSnapshot.java from splitting; leave them unchanged. Their sizes are retained as historical inventory only. Stage 2 and Stage 3 focus on MatchRoom and Worker/storage integration. Do not move gameplay engine files into this refactor.

## 10. Three-stage source refactor

### Stage 1 — validators/types/helpers
- Move every original declaration before MatchRoom into focused TypeScript modules.
- Keep all original public exports available through index.ts.
- Keep the full MatchRoom class and Worker default fetch code in index.ts.
- Preserve function bodies, validators, comments, constants and type definitions; promote only cross-module private helpers to internal exports.
- **State:** complete. Exact source SHA `4119263d9cc4dd5b230c551897b37dc4391417cf`; [CI run 42479978278](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42479978278) passed both backend and Android jobs.

### Stage 2 — MatchRoom responsibilities
- Split storage/schema helpers, session lifecycle, message routing/action handlers, combat coordination, snapshots/transitions and broadcasts into cohesive modules.
- Preserve one MatchRoom class export and its Cloudflare identity.
- Preserve SQLite SQL, migrations, alarms, replay/locks, event sequencing and WebSocket protocol exactly.
- **State:** complete for source extraction and automated acceptance. Exact source SHA `237577f1e8c68a3f052b36fcac64cd7efc07918d`; [CI run 42483052104](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42483052104) passed Backend typecheck/tests and Android JVM/debug APK compile.

### Stage 3 — Worker integration and parity
- Relocate the unchanged default Worker request handler to `server/src/worker.ts` and retain `server/src/index.ts` as Wrangler's stable 35-line main and compatibility facade.
- Add `server/src/entrypoint.test.ts` to exercise root exports, room routing, exact Request forwarding, default-room fallback and the non-room response.
- Reconcile all 200 original declarations before `MatchRoom` to the 15 owner modules; normalized text comparison found 200/200 matches without differences.
- Preserve all 118 original validator/protocol/helper named exports and the named `MatchRoom` export (119 named exports total).
- Recheck Java/client call sites, schema, tests, Wrangler, workflows, deployment docs and import/export compatibility.
- Keep Hero.java, Mob.java and WorldSnapshot.java untouched throughout.
- **Exact-HEAD acceptance:** [GitHub Actions run 42486485451](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42486485451) passed on `a513327caf7e500d8416befae8c04a984a4bbc18`: Backend typecheck/full tests and Android JVM/debug-APK CI both succeeded.
- **State:** complete for implementation, source parity and automated acceptance; no live Worker deployment or physical-device session is implied.

These stages are source organization only. They do not change or renumber gameplay phases 1–23.


## 11. MatchRoom Stage 2 modules

| Path | Responsibility |
|---|---|
| `server/src/match-room/base.ts` | Authoritative shared Durable Object instance state and foundational WebSocket close/broadcast |
| `server/src/match-room/persistence.ts` | SQLite initialization, item-claim migration, fallback level generation |
| `server/src/match-room/combat.ts` | Pending combat reservation/reconciliation, geometry, LOS and FOV |
| `server/src/match-room/snapshots.ts` | Snapshot reads/broadcasts, floor transition commit and match-end rules |
| `server/src/match-room/actions.ts` | RECONNECT, LEVEL_DATA, LEVEL_READY and ACTION handlers |
| `server/src/match-room/messages.ts` | WebSocket envelope parsing/dispatch/error handling |
| `server/src/match-room/index.ts` | Final single exported MatchRoom class; constructor, alarm and room HTTP fetch |

- `server/src/match-room/index.ts` — handshake/reconnect session admission; preflights the canonical recovery snapshot before changing session tokens or accepting a socket and returns HTTP 413 on `SNAPSHOT_TOO_LARGE`.
- `server/src/match-room/snapshot-size.ts` — JSON.stringify-compatible UTF-8 byte counter and bounded serialization for the 15.5 MiB complete SNAPSHOT envelope and 16 MiB inbound text guard.
- `server/src/match-room/snapshot-size.test.ts` — exact JSON/UTF-8 parity, escaping, Unicode, exact limit, one-byte-over and pre-allocation rejection.
- `server/src/match-room/lifelink-death.integration.test.ts` — replay retention, ACTION preflight rollback and explicit RECONNECT oversize errors.
- `server/src/match-room/durable-object-sqlite.integration.do.mjs` — real Workers SQLite lifecycle/recovery and room-member snapshot checks.

All layers share one instance through inheritance. This is not a new Durable Object per layer.

## 4.2 Historical Phase 10-D typed PLAYER_LEFT lifecycle regression

| Test/source path | Current source evidence |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MessageRouter.java | Explicit PLAYER_LEFT route and render-thread cleanup handler; actual Worker producer is MatchRoomBase.webSocketClose. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/RemotePlayerActionReceiver.java | No longer owns PLAYER_LEFT cleanup; direct duplicate delivery is refused through the existing resync request path. The class remains for explicitly invoked native Hero setup and legacy helper behavior; it is no longer the top-level catch-all route. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java | 64 @Test methods at implementation/test SHA cc61c68625f587576ca530aef3354bfaffe9e140. PLAYER_LEFT tests prove old-route baseline, typed-path equivalence, Mob target/Actor/Buff/sprite/registry cleanup, invalid payload fallback, local-player no-op and legacy duplicate rejection. |
| server/src/match-room/base.ts | Real PLAYER_LEFT producer in webSocketClose; not modified by the client migration. |

Exact implementation/test SHA `cc61c68625f587576ca530aef3354bfaffe9e140` passed CI 43522055301. That was the bounded 10-D state; Phase 10-E subsequently closed the parent phase.


## 4.3 Phase 10-E typed routing and payload contract closeout

| Test/source path | Current source evidence |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MessageRouter.java | Exact 25-value switch, typed PLAYER_JOINED/PLAYER_LEFT/READY/PING handlers, snapshot readiness restoration and explicit CHAT/non-inbound decisions; no generic default-to-legacy receiver. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/RemotePlayer.java | Server-authored isReady metadata for the remote participant. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/RemotePlayerActionReceiver.java | setupRemoteHeroInstanceOnRenderThread creates the native Actor and attaches HeroSprite only in GameScene; receiver retained, not a generic outer-message route. |
| protocol/schema.json | NativeActionEnvelope.oneOf plus 23 NativeActionData_<ACTION> definitions; required NativeLevelSnapshot fields remain declared. |
| protocol/action-data-contracts.json | 23 action rows; 361 Worker field names, 346 source-referenced in listed Java producer sources and 15 Worker-only (static name presence is not proof of runtime serialization on every branch); per-action validators and producer references. |
| server/scripts/validate-phase10-action-contracts.mjs | CI static parity guard for action enums, schema field inventories, Worker fields, Java-source-referenced/Worker-only split and native snapshot required fields. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java | 67 @Test methods at SHA f2d79038d1e420461be7a1956471324de5c1ef74; join identity, duplicate join, READY, CHAT/PING/non-inbound rejection and snapshot readiness regression coverage. |

Exact source/test SHA f2d79038d1e420461be7a1956471324de5c1ef74 passed CI 43618725089 across Backend (six guards + 708 executions), Android JVM/Debug APK and three Durable Object SQLite tests. WAIT and USE_ABILITY remain explicitly non-emitted by Android; CHAT remains non-routed without a client UI. This closeout does not claim production deployment or physical-device validation.

## 4.4 2026-12-04 canonical MessageType and direction-parity repair

Implementation/test commit: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850 (local only).

| File | Current responsibility and verified boundary |
|---|---|
| protocol/schema.json | Canonical ordered enum parity: 31 Java MessageType names, 23 NetworkActionType names and protocol version 1.0.0. |
| server/src/protocol/message-admission.ts | Keeps the Worker inbound allowlist at 12 and classifies 19 known non-inbound message types, including five ROOM_AUTH_* frames and HERO_SELECT. |
| server/src/protocol/message-admission.test.ts | Verifies every known non-inbound type returns correlated UNSUPPORTED_MESSAGE_TYPE instead of becoming Worker ingress. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MessageRouter.java | Exhaustive 31-value switch; five ROOM_AUTH_* frames and HERO_SELECT are explicit non-routed controls and never reach RemotePlayerActionReceiver. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java | 99 tests at this source HEAD; the control-message regression sends all six new enum values through MessageRouter and asserts no RemoteHero creation or RESYNC. |
| server/scripts/validate-phase10-protocol-enums.mjs | Confirms ordered Java/schema message/action enum parity and protocol version. |
| server/scripts/validate-phase10-routing.mjs | Confirms 12 Worker inbound values, 19 known non-inbound values, 23 Worker ACTION branches and 31 explicit Android route decisions. |

Full verification at commit 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850:
server npm test passes six static guards and 11 Vitest files / 509 tests / 0 failures;
Core passes 45 JUnit reports / 402 tests / 0 failures/errors/skips; Android Debug APK
build/signature passes. This restores message vocabulary/direction parity only: HERO_SELECT has
no Worker handler, raw ACTION remains rejected and LAN gameplay remains disabled.
## Phase 11-B source references — current verified inventory

| File | Phase 11-B responsibility |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MessageRouter.java | EVENT_BATCH sequence validation, duplicate/order normalization, render-thread application, rollback and commit-after-success; ACTION_ACCEPTED contiguous handling. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerManager.java | Last-applied sequence commit and pending recovery gate. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/WorldSnapshot.java | Full snapshot validation/restore and stale sequence rejection. |
| server/src/match-room/actions.ts | Canonical request fingerprint, NEW/REPLAY/CONFLICT classification and ACTION transaction boundary. |
| server/src/match-room/persistence.ts | Idempotent processed_actions migration with request and delegated-completion identity fields. |
| server/src/match-room/messages.ts | Reconnect and RESYNC routing. |
| server/src/match-room/lifelink-death.integration.test.ts | Request replay identity, concurrent retries, migration and transaction rollback regressions. |

Exact code/test SHA `2574489ff25e6f1fedc1e21718161bc5a7a1b230` passed [CI 43731016036](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43731016036). Current integration test inventory is 74 Android @Test methods; the separate parity suite remains at 15.

| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerReconnectLifecycleTest.java | Phase 12-A/B1: authenticated reconnect lifecycle, generation-atomic manager callback dispatch, stale-session replacement race and retry/timeout behavior. |

## Phase 12-B source additions/ownership — 2026-11-16

| File | Phase 12-B responsibility |
|---|---|
| `server/src/match-room/base.ts` | Defines replay/evidence retention limits and `persistEventLogState()` for durable sequence/status checkpoints plus protected LifeLink/player-damage event evidence. |
| `server/src/match-room/persistence.ts` | Restores/validates persisted room metadata, derives legacy terminal status, performs bounded event compaction on initialization and rejects a missing current level when related durable state remains. |
| `server/src/match-room/actions.ts` | Persists cursor/status and runs event retention after accepted ACTION and native world turn/mutation event inserts. ACTION path remains within the existing `transactionSync` boundary. |
| `server/src/match-room/combat.ts` | Persists sequence/status after the level-transition-abort event. |
| `server/src/match-room/snapshots.ts` | Persists the terminal `ENDED` status and MATCH_END sequence for both supported match-end paths. |
| `server/src/match-room/lifelink-death.integration.test.ts` | Keeps the in-memory MatchRoom SQL adapter behavior aligned with UPSERT and evidence-aware retention SQL. |
| `server/src/match-room/durable-object-sqlite.integration.do.mjs` | Real Workers SQLite eviction/restart, replay, snapshot, retention, legacy terminal status and missing-level regression tests. |

No Android or protocol-schema source changed for the final Phase 12-B closeout. `protocol/schema.json` remains at 25 messages / 23 actions. The multi-table LEVEL_DATA write path is covered by a single Durable Object `transactionSync` boundary with rollback tests; the 14-test real SQLite suite verifies no partial level state or publisher ACK escapes a failed commit.


## Phase 13 lobby integration source map (2026-11-17)

- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerManager.java`: sticky Internet lifecycle gate, validated roster access, local snapshot synchronization, room-operation correlation/timeouts and reconnect-exhaustion cleanup.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/RoomLobbyState.java`: sole ROOM_STATE parser/store/revision; validates count/capacity, unique IDs, owner reference and allReady consistency.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/RoomMemberInfo.java`: immutable member identity/class/state/readiness/connectivity model.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MessageRouter.java`: render-thread ROOM_STATE and MATCH_START handling; ROOM_STATE is applied once.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/windows/WndMultiplayerLobby.java`: modal room/ready UI, owner Start/readiness reset, Leave and reconnect/failure exit.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/GameScene.java`: modal tick seam and native turn/cell-input gate before PLAYING.
- `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerReconnectLifecycleTest.java`: lifecycle regressions for failed Internet gate and duplicate roster rejection.
- `server/src/match-room/durable-object-sqlite.integration.do.mjs`: real SQLite race, cancel/reset, successful-start, late-join and post-start-cancel acceptance.

No Android instrumentation/UI automation currently proves rendered layout or touch behavior; manual emulator acceptance remains open.
### Phase 16B source and test ownership

| Path | Responsibility / current evidence |
|---|---|
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/BluetoothDeviceAccess.java` | Platform-neutral access contract for permission preparation, paired peers, discovery cancellation and discoverability |
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/BluetoothDeviceDiscoveryController.java` | Generation-fenced discovery state machine, paired/discovered merge, 32-peer bound, selection and selected-peer removal |
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/BluetoothHostPreparationController.java` | Testable host permission/adapter + visibility sequence, guarded against a destroyed/replaced setup scene |
| `android/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/AndroidBluetoothDeviceManager.java` | Runtime permission request/result state, legacy Location services gate, adapter enable consent, Classic peer enumeration, bounded receiver and system visibility result |
| `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/BluetoothDeviceDiscoveryControllerTest.java` | 8 tests: cancellation, stale callbacks, paired merge, removal, failure and device bound |
| `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/BluetoothDeviceInfoTest.java` | 2 tests: MAC canonicalization, name sanitization and invalid MAC rejection |
| `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/BluetoothHostPreparationControllerTest.java` | 5 tests: permission/visibility success and denial, bounded duration, missing provider and destroyed-scene cancellation |

The latest full local Android/JVM acceptance is 24 XML reports / 244 tests / 0 failures / 0 errors / 0 skipped with all 58 Gradle tasks executed. The Bluetooth-focused class inventory is 39 methods. This is JVM/build evidence only; Android system permission/broadcast/pairing sheets and physical RFCOMM remain deferred until after Phase 22. Exact-head CI for Phase16B commit `e0d3c48b9be6a07e7b2190d26868cc6ba9d2f0c7` passed 3/3 jobs in [run 44750636857](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44750636857).

## Phase 17-A changed-source index

- server/src/match-room/lifecycle.ts - hasCurrentRoomReadyProof, authoritative roomStatus projection and committed publisher-recovery broadcast hook.
- server/src/match-room/index.ts - publisher disconnect/owner handoff durability and authorized Co-op publisher promotion on reconnect.
- server/src/match-room/actions.ts / base.ts - validated rebase transaction and post-commit lifecycle extension point.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/RoomLobbyState.java - strict room/game lifecycle state checks.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerManager.java - explicit recovery session states and stale-message gameplay gate.
- Focused regressions live alongside existing backend lifecycle and Android reconnect-lifecycle tests; see TEST_MATRIX.md.

## Phase 17-B source map

- `server/src/match-room/life-state.ts`: native Hero/Ankh state parsing, life-state, pending revival, terminal-player and match-end predicates.
- `server/src/match-room/actions.ts`: action admission, publisher election/eligibility and life-state change handling.
- `server/src/match-room/lifecycle.ts`: voluntary leave, membership cleanup, reconnect distinction and lobby owner/publisher alignment.
- `server/src/match-room/snapshots.ts`: exactly-once MATCH_END persistence and authority revocation.
- `server/src/match-room/index.ts`: reconnect admission requires current room membership.
- `server/src/match-room/life-state.test.ts`, `lifelink-death.integration.test.ts`, `durable-object-sqlite.integration.do.mjs`: unit, integration and persistent SQLite coverage.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MessageRouter.java`: sequenced PLAYER_LEFT handling and remote-player cleanup.
- `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LANTransport.java`: guest SESSION handshake, bounded pre-session broadcast queue and PLAYER_LEFT delivery ordering; `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LANTransportTest.java` proves departure reaches remaining guests.

## Phase 21-B UI follow-up - current setup capabilities (2026-11-26)
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerTransportScene.java: transport cards for Internet, LAN and Bluetooth, using the game title background, native panel/button style and 64x64 transport icons.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/MultiplayerSetupScene.java: Host/Join selection; online room-code generate/enter/copy; Co-op/PvP/Deathmatch/Survival selection; LAN discovered/manual IPv4 endpoint selection and host-address clipboard action; Bluetooth paired/nearby device selection, selected-peer change and delayed post-permission discovery/host start; single dynamic status panel and cancel/cleanup guards.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LANTransport.java: TCP host/client, manual endpoint connect, UDP discovery and announced interface addresses. LAN remains transport-only until authoritative shared-room lifecycle is integrated.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/BluetoothDeviceDiscoveryController.java and android/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/AndroidBluetoothDeviceManager.java: paired/nearby device lifecycle, explicit peer selection, Android permissions/adapter readiness and stale callback fences. Bluetooth remains transport-only until authoritative room lifecycle is integrated.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/Assets.java and core/src/main/assets/interfaces/multiplayer_wifi.png, multiplayer_lan.png, multiplayer_bluetooth.png: transport icon atlas registration/assets.
- core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/windows/WndMultiplayerLobby.java: mode/member/readiness/start/leave/reconnect details remain in the in-room lobby; the setup screen does not duplicate controls that only exist after entering an authoritative Internet room.

## Batch 7 - Native MOVE actor-context and authority boundary (2026-12-04)

Audit source baseline: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850; documentation commit 9c648c2f6b37adb8dfebf740ddbd72330d76369f. This is source/callsite evidence,
not a MOVE implementation or end-to-end acceptance.

| Source path | Current behavior / limitation established by audit |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/hero/Hero.java | Hero.act movement tracking is enabled only for the exact local Dungeon.hero and publishes after the Native move. Private getCloser uses fieldOfView and its pit path is Dungeon.hero-bound. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/hero/RemoteHero.java | act() remains passive and does not call Hero.act; it does not receive the local Hero.act FOV initialization. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerActionDispatcher.java | onNativeMovementStep reads Dungeon.hero and sends MOVE after local execution; this is not a guest RemoteHero execution entry point. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerManager.java | publishNativeWorldMutation creates the post-move LEVEL_DATA snapshot path, guarded by canSendLegacyGameplayTransportMessage; the legacy path is Internet-only rather than the LAN room commit. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/levels/Level.java | occupyCell forwards Hero identity to some trap effects but hard-presses cells for every Hero; pit fall is only invoked for exact Dungeon.hero. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/levels/features/Chasm.java | jumpConfirmed/heroPos are static; heroJump validates Dungeon.hero.pos and heroFall transitions Dungeon.hero. No individual RemoteHero floor transition. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/plants/Plant.java | trigger() applies Nature's Aid using Dungeon.hero; plant activation is not fully actor-scoped. Earthroot and Fadeleaf have additional host/shared-scene assumptions. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/RoomAuthorityProtocol.java | Client command allowlist contains lifecycle commands only; ACTION, LEVEL_DATA and LEVEL_READY remain excluded. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LocalRoomAuthority.java | Authenticated LAN authority routes lifecycle commands, rejects ACTION with UNSUPPORTED_ROOM_OPERATION, and exposes a default null NativeRoomAuthorityPort.commitMove seam not invoked by the handler. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/SPDNativeRoomAuthorityPort.java | Provides Native world/readiness/snapshot/publisher/leave/disconnect operations and inherits the default null commitMove; no production MOVE executor exists. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LANLocalRoomAuthorityPeerListener.java | Authenticates and unwraps guest frames, then passes commands to LocalRoomAuthority on the render thread; authentication does not execute gameplay. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MessageRouter.java | EVENT_BATCH is a validated client consumer with ordering/rollback, not an authority producer for the LAN local room. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LocalRoomAuthorityTest.java | 19 tests pass; authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames confirms raw gameplay and forged authority output remain rejected. |

The implementation boundary is therefore explicit: do not call Hero.act/getCloser on RemoteHero, swap
Dungeon.hero, or open ACTION without actor-scoped FOV/effect admission, full Native rollback, a
NativeRoomAuthorityPort action-commit seam, contiguous EVENT_BATCH production and recipient-bound
delivery to all room members. Batch 7 did not modify source code or add a positive movement test.
The focused LocalRoomAuthorityTest run passed 19/19 with no failures/errors/skips; this is rejection
guard coverage only. No device/two-peer LAN or exact-head CI was run.

## Batch 8 - Native MOVE result contract scaffold (2026-12-04)

Batch 8 starts from 4d742cb147920a89a3c325f8951ebba53430e3c9; implementation/test/docs commit d021e53eb1471fb61e1170d4aef3ffd9d833449f (local only). It adds a strict output DTO/validator plus a fail-closed Native port seam. It does not execute or admit gameplay.

| Source path | Current behavior / limitation |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeMoveTransaction.java | Request binds player/request identity, expected world/publisher identity and positions. Commit validates a single contiguous PLAYER_MOVED receipt/event result against a complete post-world snapshot; it does not perform Native movement or prove rollback. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LocalRoomAuthority.java | NativeRoomAuthorityPort.commitMove(Request) is a default null method. The lifecycle command handler does not invoke it and still rejects ACTION. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/SPDNativeRoomAuthorityPort.java | Inherits the default null method; no actor-scoped Native movement, rollback or event producer is implemented. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeMoveTransactionTest.java | Tests well-formed synthetic one-event commits, malformed/mismatched outputs, world/publisher drift and the fail-closed default port. |

Final combined focused Gradle run: BUILD SUCCESSFUL in 53s; NativeMoveTransactionTest 11/11 and LocalRoomAuthorityTest 19/19, zero failures/errors/skips. This validates the synthetic output contract and the existing gameplay rejection guard only. No full suite, Android APK, Worker, device, two-peer LAN or exact-head CI result is claimed.
## Batch 9 - Actor-owned FOV and fail-closed Native MOVE preflight (2026-12-04)

Batch 9 starts from 03bdd47bb6dc668618767e441f8c171227448f3e; implementation/test/docs commit bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 (local only). It adds actor-identity prerequisites only; no native movement is executed.

| Source path | Current behavior / limitation |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/hero/RemoteHero.java | refreshNativeFieldOfView() creates/resizes the actor's own FOV buffer and asks the active Level to calculate into it. Does not run Hero.act(), Dungeon.observe() or alter Level.heroFOV. Caller must be on the render thread and validate session/level identity. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/items/trinkets/EyeOfNewt.java | Owner overload looks up Eye of Newt in the supplied Hero's belongings; no-argument legacy overload remains. Item.buffedLvl still has global Dungeon.hero-based Degrade behavior. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/levels/Level.java | updateFieldOfView now uses the supplied Hero's Eye of Newt range, so a RemoteHero no longer inherits the host's trinket. MindVision/heroMindFov branches remain exact-local-Hero-only. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeMoveStepPreflight.java | Read-only rejection/allow decision for an adjacent visible EMPTY/EMPTY_SP cell. Verifies active level, registered/live actor, rooted/paralysed state, plain source/destination floor, passability, occupancy, traps, plants, heaps, Blob volumes, current actor-owned FOV and no automatic-search side effects. Visibility is computed into a per-evaluation buffer; no persistent position/actor/world/scheduler mutation. |
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeMoveStepStateWitness.java` | Bounded thread-confined freshness witness for actor/scheduler/FOV, selected level arrays/cells, occupancy, target trap/plant/heap, Blob volumes, and public Sprite state. Not a rollback snapshot, full world capture, or scheduler lease. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java | Batch 9 historical checkpoint: four preflight regressions and one actor-owned FOV regression; the full class passed 104/104 at that point. Later regression totals are recorded in their respective continuation checkpoints. |

This does not invoke Char.move(), occupyCell(), Hero.getCloser(), Actor.spend() or any scheduler tick. It does not capture rollback, create a server-authoritative sequence/event or deliver messages. No ACTION handler invokes this preflight. Full-Core, Android APK, Worker, emulator/device, LAN peer and exact-head CI were not run for Batch 9.
## Batch 10 - Native MOVE actor-effect preflight fence (2026-12-05; no executor)

Parent code HEAD: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445. This slice adds no action executor.

| Source path | Current behavior / limitation |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeMoveStepPreflight.java | Additionally rejects Vertigo, GreaterHaste and FREERUNNER because the original Native movement path redirects the target, consumes a buff charge or gains Momentum. These effects are not journaled yet. |
| core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java | Adds nativeMovePreflightRejectsUnjournaledMovementModifiers; tests all three rejections and the neutral state returning to NONE. |

Verification: focused preflight/FOV selection 6/6; full NativeCombatRuntimeIntegrationTest class 105/105, zero failures/errors/skips. The preflight remains read-only and is not called by LocalRoomAuthority or SPDNativeRoomAuthorityPort. No scheduler, occupancy, rollback, event producer or recipient delivery is implemented.

## Batch 10 scheduler concurrency boundary audit (2026-12-05; no implementation)

| Source path | Verified behavior / integration constraint |
|---|---|
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/Actor.java | Actor.process selects under synchronized(Actor.class), then calls acting.act() outside the monitor. Actor.now is global and actor times/cooldowns are mutable scheduler state. Actor.processing() is only a current-actor observation. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/GameScene.java | GameScene.update runs on the Render Thread and creates/notifies the dedicated SHPD Actor Thread. waitForActorThread() is only a bounded wait followed by Actor.processing(); it does not retain a scheduler reservation. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LocalRoomAuthority.java | handle() requires NativeRoomAuthorityPort.isOnGameThread(), binding room command handling to the Render Thread. |
| core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/actors/hero/Hero.java | Hero.speed() updates HeroSprite sprint presentation; Hero.spend() delegates to Char time scaling for Slow/Chill/Speed. Do not treat speed/cost calculation as a pure read on another thread. |

This source audit did not change these files and adds no runtime test claim. A future Native MOVE must execute its actor mutation at a serialized actor-thread mailbox/lease boundary, then return an immutable outcome to the Render Thread for world identity validation, sequence/event commit and recipient delivery. Neither Actor.processing() nor waitForActorThread() alone is sufficient.


## Batch 11-A - Native MOVE mutation journal primitive (2026-12-05; no executor)

| Source path | Responsibility / boundary |
|---|---|
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeMoveMutationJournal.java` | Thread-confined mutation/compensation coordinator. Registers complete before-image restoration before forward mutation, rolls back in reverse order, attempts every compensation, and latches ROLLBACK_FAILED. It does not capture SPD objects automatically. |
| `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeMoveMutationJournalTest.java` | Eight tests for reverse rollback, partially failing forward mutation, close rollback, successful commit, failed restoration, terminal state, owner-thread confinement and invalid entries. |

NativeMoveStepMailboxTransaction now exercises the Actor/Render/Actor staging handoff in an isolated JVM integration harness, but no production MessageRouter MOVE caller is wired. NativeRoomAuthorityPort.commitMove still defaults to null, SPDNativeRoomAuthorityPort has no move override, and ACTION/MOVE remain fail-closed.


## Batch 11-B - Owner Actor-thread completion handoff (2026-12-05)

| Source path | Responsibility / boundary |
|---|---|
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeActorCommandMailbox.java` | Optional Render completion followed by exact owner Actor-thread continuation. The in-flight reservation remains held across both stages; a thrown continuation is terminal. |
| `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeActorCommandMailboxTest.java` | Tests Render-to-Actor ordering/thread identity, reservation lifetime and fail-closed continuation failure. |

The two-stage handoff enables correct finalization of an Actor-thread-owned journal. It does not
connect an SPD MOVE caller or establish complete native state rollback.



## Batch 11-C - RemoteHero sprite ownership and camera isolation (2026-12-05)

| Source path | Responsibility / boundary |
|---|---|
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/sprites/HeroSprite.java` | Explicit Hero owner constructor, owner-specific armor tier, and local-Hero-only camera follow. |
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/sprites/CharSprite.java` | Explicit-facing link overload to avoid consuming dungeon RNG while creating remote visuals. |
| `core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/scenes/GameScene.java` | Constructs remote visuals with the exact RemoteHero owner instead of relinking a local HeroSprite. |
| `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/NativeCombatRuntimeIntegrationTest.java` | Verifies local/remote sprite pointer isolation and remote Group attachment in headless Core tests. |

This is a visual identity prerequisite only. It does not enable Native movement.


## 2026-12-07 source reference additions

- NativeActorCommandMailbox.java: asynchronous CompletionStage Render completion; keeps actor reservation until the owner Actor continuation finishes.
- Actor.java: submitNativeActorCommandAsync() facade.
- NativeMoveStepMutation.java: explicit Prepared.COMMITTED; commits undo journal only after Actor-thread witness revalidation.
- NativeMoveStepMailboxTransaction.java: the lease-aware submitAuthoritative path is wired to the authenticated LAN guest NATIVE_MOVE_REQUEST route through MultiplayerManager; the exact room lease survives Actor commit/rollback and Render finalization. This is a narrow guest/COOP/plain-floor path, not generic Internet MOVE or proof of two-peer gameplay.
