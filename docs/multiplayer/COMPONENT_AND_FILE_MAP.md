# Multiplayer Component and File Map

## 1. How to use this map

This document identifies the main files that carry multiplayer behavior and explains relationships that matter when changing them. It is not a claim that every file in the 1,956-file repository has been documented at symbol level; Batch 2 adds a broader source-file reference.

All paths are repository-relative. Reopen each source file at the active branch HEAD before editing because this is a maintained index, not a replacement for code review.

## 2. Multiplayer Java package

Base path: core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/

The multiplayer package contains 55 Java files at the Phase 21-B local checkpoint:

| File | Responsibility observed in source | Related components / change impact |
|---|---|---|
| BluetoothTransport.java | Core Bluetooth facade; required injected provider, SERVER/validated-MAC endpoint, generation-fenced callbacks and canonical framed send; missing provider fails closed. | NetworkTransport, BluetoothFrameCodec, AndroidBluetoothProvider and MultiplayerManager; raw socket success is transport-only, not room membership. |
| CoopMode.java | Co-op GameMode rule descriptor. | GameMode, Worker rules, UI labels; descriptor alone does not enforce a room rule. |
| DeathmatchMode.java | Deathmatch GameMode rule descriptor. | GameMode, Worker match-end/scoring/FOV rules; validate all rules on server/client. |
| EmbeddedMatchAuthority.java | Small embedded/local authority with start() and processAction(...). | LAN/local host assumptions; not the Worker or a complete native authority. |
| GameMode.java | Common interface for mode descriptors. | All mode implementations and UI/serialization mappings. |
| InternetTransport.java | TCP/TLS WebSocket client implementing NetworkTransport; performs bounded connect/upgrade, verifies TLS hostname, validates the upgrade, reads/writes RFC 6455 frames and dispatches typed messages. | Worker endpoint and TransportCallback; 14-A covers wire correctness, while manager callback/retry/thread lifecycle stays in 14-B. |
| WebSocketHandshake.java | Strict HTTP/1.1 WebSocket upgrade request/response helper, request-target construction, Bearer header validation and Sec-WebSocket-Accept calculation. | InternetTransport, Worker `fetch()` room path and session-token admission; test positive and negative upgrade responses. |
| WebSocketFrameCodec.java | Bounded RFC 6455 server-frame parser, text-fragment assembler, strict UTF-8/close validation and masked client-frame writer. | InternetTransport; tests must cover lengths, masking, RSV/opcodes, fragmentation, interleaved controls, ping/pong and close. |
| LANTransport.java | Phase 15A TCP host/guest transport plus lifecycle-owned Phase 15B UDP host advertisement and cancellable discovery API. | Setup scene, MultiplayerManager, peer identities, render-thread-fenced discovery callbacks and LAN tests; transport readiness is not a playable authoritative match. |
| LanEndpoint.java | Strict host/port endpoint parser, including bracketed IPv6 and validated numeric ports. | LANTransport direct-address connections and endpoint parser tests. |
| LanFrameCodec.java | Strict UTF-8 newline framing with truncated/malformed input rejection and a 16 MiB message bound shared with the Internet transport. | LANTransport streams; framing tests and payload-size compatibility. |
| LanDiscoveryPacket.java | Versioned, 512-byte-bounded strict UTF-8 UDP host-announcement codec with host ID/name/TCP-port validation. | LanHostAnnouncer/LanHostDiscovery; packet schema and malformed-datagram tests. |
| LanNetworkInterfaces.java | Enumerates ordered usable IPv4 local/directed-broadcast pairs, filtering loopback/virtual/limited-broadcast destinations. | LanHostAnnouncer; interface-selection/filter tests. |
| LanHostAnnouncer.java | Repeating, closeable host advertisement bound to each local broadcast interface; one interface failure is isolated. | LANTransport host lifecycle; repeated-advertise and shutdown tests. |
| LanHostDiscovery.java | Bounded/cancellable UDP receiver, strict validation, dedupe and distinct completion/cancel callback. | LANTransport discovery API and MultiplayerSetupScene render-thread/scene-generation fence. |
| LootClaimManager.java | In-memory claim/release/clear helper scoped by depth/branch and heap/item/player. | Server durable claims and pickup/drop logic; not a substitute for durable Worker claims. |
| MessageRouter.java | Exhaustive 32-value client router with typed gameplay/lifecycle delivery and one explicit decision per outer message; the general router fails closed for LAN-only NATIVE_MOVE_REQUEST. | NetworkMessage, MultiplayerManager, authenticated LAN peer listener, Worker and schema; keep all message directions disjoint. |
| MessageType.java | Java message-type enum. | NetworkMessage, MessageRouter, Worker and protocol schema; additions/removals require cross-layer parity audit. |
| protocol/schema.json | Canonical ordered 32-value messageType enum, 23-value NetworkActionType enum and strict NativeMoveRequest payload definition. | NATIVE_MOVE_REQUEST is LAN-only inside an authenticated peer frame; Worker ingress must keep it known-but-non-inbound. |
| MultiHeroManager.java | Gets all active Heroes and nearest Hero for native behavior. | Dungeon, local Hero, remote Hero registry and Mob AI target selection. |
| MultiplayerActionDispatcher.java | Dispatches supported native Hero actions; a local-LAN guest Move is held before optimistic actMove() and submitted as a single-flight authenticated Native MOVE step. | The exact original Move action is released only after matching authenticated receipt and applied authority Snapshot; gameplay enablement remains gated. |
| MultiplayerManager.java | Client session singleton, transport/reconnect lifecycle, room operations, sticky lifecycle gate, player/hero registry, sequence/resync, action sends and native level publication. | Broad client integration impact; room operations and local snapshot readiness must remain distinct and be regression-tested. |
| MultiplayerLobbyBackAction.java | Pure decision policy for lobby Back handling across membership, pending room operations, session and transport state. | Keep Back safe and testable; do not bypass authoritative LEAVE/teardown ordering. |
| MultiplayerSceneStyle.java | Shared TitleBackground, IconTitle, native Chrome panel and caption helpers for multiplayer menu scenes. | Reuse game-native visuals; rendered portrait/landscape evidence is recorded separately in the Phase 21-B acceptance page. |
| MultiplayerScreenLayout.java | Display-independent horizontal margins, content widths, centered button geometry and paired Host/Join button sizing for the virtual viewport. | Keep calculations pure and JVM-tested across narrow and wide virtual widths; this is geometry evidence, not rendered emulator acceptance. |
| MultiplayerTextFormatting.java | Direction helper for ASCII room codes, IPv4 addresses and ports; Unicode/non-ASCII names remain unwrapped. | Apply LTR marks only to ASCII identifiers; do not force Arabic device names into an LTR base direction. |
| RoomLobbyState.java | Validated authoritative ROOM_STATE roster and revision shared by the lobby UI. | Keep parsing fail-closed; validate member count/capacity, unique IDs, owner identity and allReady consistency. |
| RoomMemberInfo.java | Immutable client-side room roster member data. | Do not treat roster state as local native snapshot application or infer authority from display data. |
| RoomAuthorityProtocol.java | Strict client-to-authority allowlist for room lifecycle commands; ACTION, LEVEL_DATA and LEVEL_READY remain excluded. | Keep gameplay closed until a Native transaction commits and emits authoritative events. |
| LocalRoomAuthority.java | Authenticated LAN lifecycle authority, room-wide Native mutation lease, guest Native MOVE admission/finalization, idempotency and recipient-bound delivery construction. | Raw ACTION remains excluded; the listener owns the authenticated Native MOVE path and retains/quarantines the exact lease across asynchronous commit. |
| SPDNativeRoomAuthorityPort.java | Production Native room adapter for world/readiness/snapshot/publisher/leave/disconnect plus Native MOVE commit and contiguous host-local sequence finalization. | Commit is Render-thread/world-identity guarded; failed post-Actor finalization stays fail-closed and quarantines the lease. |
| LANLocalRoomAuthorityPeerListener.java | Authenticated LAN peer handshake, HMAC unwrap, exact session binding, Native MOVE admission and asynchronous lease-preserving completion dispatch. | Completion is queued, one-shot and recipient-bound; stale/replaced sessions cannot receive results. Raw ACTION remains rejected. |
| MultiplayerRunProgress.java | Serialize/validate/restore run progression: statistics, catalog, badges, generator/limited drops, rooms, ring identification, chapters, generated levels, dropped items and quickslot placeholders. | Snapshot/reconnect persistence; preserve native Bundle semantics. |
| NativeCombatAuthorityPolicy.java | Policy for native combat path selection. | Hero, MessageRouter, MultiplayerManager; align ownership rules with Worker authorization. |
| NativeCombatJson.java | Strict JSON writer/helper for native combat payloads. | Hero, Mob, combat schema and Worker parser; wire changes require schema and negative tests. |
| NativeHeroBuffTickPublisher.java | Captures native Hero timed-effect tick state and publishes before/after information. | Actor, Hero, Worker buff validators, NativeCombatRuntimeIntegrationTest; newly allowed effects need full side-effect coverage. |
| NativeMoveRequestParser.java | Strict parser for one LAN-only authenticated Native MOVE envelope. | Derives player identity from the current authority Session; rejects stale sequence/depth/branch/seed/publisher identity and unknown payload fields before lease admission. |
| NativeMoveTransaction.java | Strict Native MOVE request/commit validator requiring the actual complete post-action Native snapshot. | Binds run/floor seed, sequence, depth/branch, COOP roster (2-4 unique players), mover position and publisher identity; used by the production Native authority commit boundary. |
| EyeOfNewt.java | Owner-aware visionRangeMultiplier(Hero) resolves Eye of Newt from the Hero being observed; the original no-argument helper remains. | Item.buffedLvl retains existing global Degrade handling; this does not establish full actor-scoped item/buff semantics. |
| NativeMoveStepPreflight.java | Read-only fail-closed admission for direct adjacent visible plain-floor RemoteHero steps; requires current actor-owned FOV and rejects Vertigo, GreaterHaste, Freerunner, Foresight, Talisman and visible secret-search side effects. | Uses request-local FOV scratch storage; does not move, tick, mutate persistent actor/world state, rollback, sequence or emit events. |
| NativeMoveStepStateWitness.java | Thread-confined freshness witness for one admitted plain-floor step; detects bounded actor/scheduler/FOV/cell/interaction/Blob/Sprite drift. Not a rollback snapshot or scheduler lease. | Requires capture and validation on the same serialized owner thread with exclusive mutation access; does not restore or prevent cross-thread races. |
| NativeMoveStepMutation.java | Actor-thread-only, rollback-only preparation of a narrowly admitted neutral-floor RemoteHero step using a bounded state witness and undo journal. | Never exposes commit/accept, never starts the Sprite tween, and does not claim universal Level rollback. |
| NativeMoveStepMailboxTransaction.java | Actor -> Render -> Actor continuation transaction used by the authenticated LAN Native MOVE path. | Carries immutable results across threads, retains the mailbox reservation and room lease through authoritative Render finalization, and quarantines on ambiguous post-commit failure. |
| Actor.java | Exposes a four-argument submitNativeActorCommand facade for an owner Actor-thread continuation after Render completion. | Existing NativeActorCommandMailbox remains the lease/scheduler barrier; callers must keep native handles thread-confined and fail closed on rollback failure. |
| SpiritBow.java | Native SpiritArrow generation and asynchronous projectile completion; multiplayer callback context is optional so solo SPD remains native. | SnipersMark, Hero pending report, stable Bow/Mob IDs; publisher authority result, correlated event commit and stable-ID requester reconciliation are covered by Backend/JVM regressions. SPEED volleys and non-Mob targets remain fail-closed. |
| SnipersMark.java | Local mark action/expiry, SpiritBow selection, marked target selection and bonus. | `Hero.beginNativeSpiritArrowAttack`, `SpiritArrow.cast`, stable entity mapping, cancel/resync; expiry and action are separate behaviors. |
| NativeItemActionPublisher.java | Executes/wraps selected native item actions and publishes resulting state. | Hero, NativeItemUse, item classes, inventory and Worker mutation validators. |
| NativeItemUse.java | Multiplayer native item-action context, support allowlist, preflight/rejection/finalization. | Food/Potion/Scroll/Wand/Item actions, NativeItemActionPublisher, Worker; ambiguous side effects stay fail-closed. |
| NativeMobCombatDelta.java | Captures/serializes secondary Mob changes during native combat. | Hero, Mob, WorldSnapshot, Worker combat delta validators, rewards/loot. |
| NetworkActionBridge.java | Optional mapping for ten explicitly supported HeroAction classes; null/unmapped actions return empty. | MultiplayerActionDispatcher rejects an empty mapping through the native Hero warning/abort path; no WAIT fallback. Worker branch presence does not prove every action subcase. |
| NetworkActionType.java | Gameplay action enum. | Native hooks, Manager, schema, Worker dispatcher and tests; every action needs end-to-end mapping or explicit rejection. |
| NetworkMessage.java | Canonical protocol 1.0.0 envelope, strict generic parser/serializer and explicitly scoped LAN/Bluetooth legacy parsers. | Internet uses parseJson; LAN/Bluetooth use only their tested compatibility methods; Worker and schema remain canonical. |
| NetworkTransport.java | Common connect/send/disconnect/connected/type interface. | All transport implementations and MultiplayerManager; interface changes require every implementation and tests. |
| PlayerFOV.java | Calculates local player field of view. | Hero, Level, competitive visibility policy, server broadcastWithFOV. |
| PvPMode.java | PvP rule descriptor. | GameMode, server ownership/target rules, FOV and UI. |
| RemotePlayer.java | Remote participant model, native Hero replica and server-authored isReady room metadata |
| RemotePlayerActionReceiver.java | Retained native RemoteHero setup/legacy helper boundary; no longer the top-level default handler for unrelated outer messages |
| SPDLevelSnapshot.java | Captures native level, tiles, transitions, Mobs, buffs, items, inventory, quickslots, heaps, plants, traps and blobs. | Level, Hero, Mob, Worker full-snapshot validator, protocol definitions and WorldSnapshot. |
| SurvivalMode.java | Survival GameMode rule descriptor. | GameMode, Worker lifecycle/score/rules and UI; enforce rather than merely expose properties. |
| TransportCallback.java | Transport connected/disconnected/message/error callbacks. | Every transport and MultiplayerManager; callback threading/order must remain explicit. |
| WorldSnapshot.java | Native snapshot validation, world reconciliation, runtime identity preservation, rollback baseline and failure restore. | SPDLevelSnapshot, Level, Actor, Mobs, heaps, traps, plants, blobs and render thread; high-risk cross-cutting file. |

## 3. Native engine integration points

These files are outside the multiplayer package but part of the feature.

| File | Multiplayer integration observed | Change impact |
|---|---|---|
| core/.../actors/Actor.java | Shared-actor classification, publisher/replica scheduler gates, deferred actor-result publication, multiplayer cooldown restoration, timed-buff hooks. | Any scheduler, spend, actor add/remove, cooldown or tick callback edit may change all shared turns/effects. Run runtime integration and server tick tests. |
| core/.../actors/Char.java | Base native combat, damage, shields, buffs and movement; Hero/Mob integrations extend its behavior. | Combat/buff changes can alter Hero and Mob side effects even without direct multiplayer imports in Char. |
| core/.../actors/hero/Hero.java | Native local-player actions; Hero.act captures/publishes movement only for the exact Dungeon.hero after SPD already moved it. | getCloser is private, FOV-dependent and has Dungeon.hero-bound pit handling; do not expose as RemoteHero execution without actor context and rollback/event capture. |
| core/.../actors/hero/RemoteHero.java | Native remote-Hero representation with passive act(); refreshNativeFieldOfView() calculates actor.fieldOfView without aliasing Level.heroFOV. | FOV refresh is a render-thread prerequisite only; MindVision remains local-Hero-only, Chasm remains Dungeon.hero-bound and no movement executor exists. |
| core/.../actors/hero/Talent.java | Native Hero talent definitions and Buff projections; Rejuvenating Steps cooldown icon resolves its owning Hero rather than Dungeon.hero. | Talent point/owner semantics must remain actor-local; Buff UI/cooldown, serialization and shared-world dependencies need regression coverage. |
| core/.../actors/mobs/Mob.java | Native Mob AI/targeting includes remote Heroes; restore AI/timing; queue/flush Hero damage; publish combat/periodic changes. | High impact across AI, scheduler, damage authority, loot and secondary effects. |
| core/.../levels/Level.java | Native Level metadata/occupancy and updateFieldOfView(Char, boolean[]) now uses the supplied Hero for EyeOfNewt range. | Remote FOV is actor-buffer-only; MindVision remains local-Hero-only. Geometry, cell pressure, HighGrass, Chasm and other shared effects still require a transaction before movement. |
| core/.../levels/features/Door.java | Native opening/closing of shared door terrain through Level.set; Door.leave closes only when the departing Char is alone and no heap remains. | Not an actor-owned effect. Server movement snapshot validation permits open-at-target and close-at-source transitions only, and validates native terrain flags. |
| core/.../levels/features/Chasm.java | Native jump confirmation, shared FALL floor transition, landing effects and Mob pit death. | heroJump static UI state and heroFall/heroLand remain Dungeon.hero-bound; collective FALL is supported, an individual RemoteHero fall is not. |
| core/.../multiplayer/MessageRouter.java | Applies PLAYER_MOVED position-only replica updates and sequenced LEVEL_TRANSITION group fall events. | Remote position reconciliation does not re-run Char.move/occupyCell; each peer runs shared floor fall on its own local Dungeon.hero after validated event delivery. |
| core/.../levels/CavesBossLevel.java | Caves boss entry override; exact local Dungeon.hero identity gates seal/DM300 encounter entry. | Seal mutates shared terrain, boss actors, scene, statistics and music; remote-triggered entry remains disabled pending host-authoritative world events. |
| core/.../levels/CityBossLevel.java | City boss entry override; exact local Dungeon.hero identity gates sealing and Dwarf King entry. | Seal reads Dungeon.hero for ally restoration and boss targeting; do not call it as a RemoteHero-specific trigger. |
| core/.../levels/HallsBossLevel.java | Halls boss entry override; exact local Dungeon.hero identity gates Yog encounter sealing. | Seal creates the boss and may displace a Char from its spawn cell; shared-world effect requires authority/event handling. |
| core/.../levels/PrisonBossLevel.java | Tengu encounter progression through occupyCell; exact local Dungeon.hero identity gates START/FIGHT_PAUSE progress. | progress() interrupts/repositions Dungeon.hero and changes camera, allies, mobs, level geometry and music; do not widen the actor guard. |
| core/.../levels/PrisonLevel.java | Prison cell occupancy and Wandmaker quest-music tracking. | Quest music update is gated on exact local Dungeon.hero; remains a host presentation/world-state effect. |
| core/.../levels/traps/Trap.java | Shared trap state, Native activation and actor-aware trigger(Hero) / default activate(Hero) compatibility hook. | No-argument callers remain local-Hero-bound; only explicitly overridden trap effects are actor-aware. Other trap effects can still read process-global Hero, inventory or exploration state. |
| core/.../levels/traps/CursingTrap.java | Applies curse effects to the Hero responsible for cell activation while retaining shared heap-item curses. | EquipableItem.equipCursed and visual side effects still assume a renderable Hero sprite; no general trap transaction is implied. |
| core/.../levels/traps/GuardianTrap.java | New Guardians beckon toward the Hero that triggered the trap. | Guardian spawns and Mob beckons mutate the shared level and need host-authoritative world-event handling. |
| core/.../levels/traps/PitfallTrap.java | DelayedPit Buff is attached to the activating Hero; delayed victim dispatch keeps local Hero fall and Mob Chasm death, and avoids casting RemoteHero to Mob. | Remote Hero fall remains unsupported; guest-owned delay does not transition floors. |
| core/.../levels/traps/GeyserTrap.java | Hero subclasses, including RemoteHero, use the Hero-safe random knockback direction branch. | Knockback still changes shared actor positions and invokes shared Level occupancy; this is not standalone remote movement authority. |
| core/.../levels/traps/GrimTrap.java | Hero-specific 90%-HT cap applies to all Hero instances. | Host game-over/badge handling remains exact-Dungeon.hero-only; projectile-target death ownership is not changed by trigger ownership. |
| core/.../plants/Swiftthistle.java | TimeBubble delayed presses pass their owning Hero from Buff.target directly into Trap.trigger(Hero). | Direct trigger avoids re-entering Level.pressCell delay admission; non-Hero owner retains legacy local-Hero fallback. |
| core/.../items/artifacts/TimekeepersHourglass.java | TimeFreeze delayed presses pass their owning Hero from Buff.target directly into Trap.trigger(Hero). | Direct trigger avoids re-entering Level.pressCell delay admission; non-Hero owner retains legacy local-Hero fallback. |

| core/.../Dungeon.java | Seed, run and level lifecycle are central despite no direct MultiplayerManager reference in inspected Dungeon.java. | Initialization, seed timing, depth/branch, save/load and switchLevel affect full session. |
| core/.../scenes/TitleScene.java | Multiplayer entry navigation. | Entry visibility, localization, scene navigation. |
| core/.../scenes/MultiplayerTransportScene.java | Shared TitleBackground/IconTitle/Chrome transport selector; portrait stacked choices and landscape three-card layout with localized capability descriptions. | Only Internet enters the authoritative room flow; LAN/Bluetooth remain visibly transport-only. Emulator Arabic checks are partial; English/tablet/touch-accessibility review remains open. |
| core/.../multiplayer/MultiplayerConnectionFlow.java | Pure setup policy for supported authoritative transport and lifecycle-v1 room confirmation. | Keep raw transport, authenticated session, room membership, retry and terminal failure distinct; only ROOM_CONFIRMED may advance to HeroSelect. |
| core/.../scenes/MultiplayerSetupScene.java | Shared game background/header/Chrome setup panel; responsive Host/Join room code/copy controls, localized role hints, LAN discovery/manual IP, Bluetooth peer picker and connection status. | Preserve lifecycle-v1 room gate; cleanup/fence discovery callbacks. Portrait/landscape Arabic emulator layout is partially accepted; English/tablet/full accessibility and server-backed flow remain open. LAN/Bluetooth remain transport-only. |
| core/.../scenes/HeroSelectScene.java | Applies authoritative seed before native run generation. | Preserve ordering relative to Dungeon generation when startup changes. |
| core/.../scenes/GameScene.java | Publishes current level/LEVEL_READY, ticks `WndMultiplayerLobby`, and gates native turns/cell input until authoritative PLAYING. | Render-thread safety, scene recreation, FOV, map visuals, snapshot publication and gameplay gating. |
| core/.../windows/WndMultiplayerLobby.java | In-game room modal: roster/readiness, host Start/readiness reset, Leave, connection errors and retry/exit state. | Keep every action bound to manager requests and authoritative roster state; do not make client display state authoritative. |
| core/.../scenes/InterlevelScene.java | Completes a multiplayer unblessed-Ankh revival continuation in the inspected flow. | Death/revive and scene transition correctness. |
| android/.../multiplayer/AndroidBluetoothProvider.java | Phase16A Classic RFCOMM listener/client provider, framed reader/writer and generation-scoped socket lifecycle; registered by AndroidLauncher. | Runtime permission request, pairing/discovery/device selection and user cancel/retry are Phase16B; hardware acceptance is after Phase22. |
| android/.../android/AndroidLauncher.java | Android Activity lifecycle owner; registers AndroidBluetoothProvider with application context, creates platform support and owns connectivity monitor lifecycle. | Keep Bluetooth provider registration and manager foreground/background transitions in lifecycle review. |
| android/.../android/AndroidPlatformSupport.java | Android connectivity monitor; API 24+ default-network callback, API 21–23 INTERNET request callback, VALIDATED state, Activity monitor generation and stale-callback fence. | Recheck callback identity/generation, default Network replacement, unregister/teardown and API-specific connectivity semantics; Android framework runtime acceptance remains a separate gate. |

## 4. Backend, protocol, build and CI map

| Path | Role | Change impact |
|---|---|---|
| server/src/index.ts | 35-line stable Wrangler Worker entry and compatibility facade; re-exports the default router, historical public API and final `MatchRoom` class. | Preserve root path, default/named exports and Wrangler `main`. |
| `server/src/worker.ts` | Default Cloudflare Worker fetch router; resolves `/room/{roomCode}/...` to the `MATCH_ROOM` Durable Object and preserves the default API response. | Keep the handler behavior aligned with `entrypoint.test.ts`; do not change the Wrangler main path. |
| `server/src/entrypoint.test.ts` | Worker entry integration tests for Durable Object routing, Request forwarding, default-room fallback and the root `MatchRoom` export. | Keep these separate from claims of live Worker/deployment testing. |
| server/src/protocol/types.ts | Env, NetworkMessage and SessionData declarations moved from the original entry; Env now has optional Integrity Hold operator JWKS/issuer/audience and internal HMAC bindings. | The operator bindings are not configured and do not establish a live admin route by themselves. |
| server/src/admin/integrity-operator-auth.ts | Partial cryptographic primitives for ES256/P-256 operator JWT verification and HMAC Worker-to-Durable-Object request signing/verification. | Currently unused by worker.ts and MatchRoom.fetch(); the route integration is blocked and must not be described as live. |
| server/src/admin/integrity-operator-auth.test.ts | Six focused tests for signed token claims, expiry, key ambiguity, HMAC integrity, path binding and replay-window timeout. | Primitive-level tests only; they do not prove an HTTP operator route or a Durable Object repair operation. |
| server/src/admin/integrity-hold-inspection.ts | Read-only diagnostic builder for Integrity Hold metadata, publisher/lifecycle state, Native reservations, receipt/event hashes, snapshot completeness/digest, claims and NO-GO reasons. | Not currently called by MatchRoom; it never writes room state and is not a repair tool. |
| server/src/protocol/message-admission.ts | Worker outer-message classifier and fail-closed envelope admission. | Keep the exact 12 inbound and 13 known non-inbound classifications, required/optional field checks, version check and nested payload validation aligned with live routes. |
| server/src/protocol/message-admission.test.ts | Focused tests for route classification, envelope shape/types, version, malformed payload and safe request correlation. | Add positive/negative cases whenever the admission contract changes. |
| server/src/match-room/base.ts | Shared room state/SQL fields and foundational WebSocket close/broadcast methods. | Do not duplicate room state between layers. |
| server/src/match-room/persistence.ts | SQLite schema/init, claimed item migration and fallback level generation. | Preserve schema, migrations, SQL and initialization order. |
| server/src/match-room/combat.ts | Pending combat reservation/reconciliation, combat position checks, LOS and FOV. | Preserve authority checks, lock expiry and FOV behavior. |
| server/src/match-room/snapshots.ts | Canonical full-SNAPSHOT builder, UTF-8 budget admission, floor-transition finalization and match-end rules. | Every full snapshot must pass the 15.5 MiB preflight; preserve replay evidence and room-member filtering. |
| server/src/match-room/actions.ts | Reconnect, LEVEL_DATA/LEVEL_READY and native ACTION handlers. | Keep snapshot preflight inside the existing transaction so over-budget updates roll back before ACK/publication. |
| server/src/match-room/messages.ts | WebSocket session/frame admission, 16 MiB UTF-8 inbound guard, fail-closed dispatch, bounded RESYNC and error boundary. | Keep the size gate before JSON.parse and preserve routes/authenticated sender identity. |
| server/src/match-room/lifecycle.ts | Lifecycle-v1 membership and room snapshots, create/join/leave/ready/start/cancel, capacity and owner/publisher handoff. | Preflight JOIN/READY/START before commit; send snapshots only to durable room members; preserve lifecycle transactions. |
| server/src/match-room/index.ts | The single exported MatchRoom Durable Object class; owns constructor/alarm/HTTP fetch and bounded handshake/reconnect admission. | Preflight recovery snapshot before rotating session tokens or accepting the new socket; preserve the HTTP 413 rejection contract and class name. |
| server/src/match-room/snapshot-size.ts | Exact JSON-compatible UTF-8 byte counting and bounded serialization for incoming frames and complete outgoing SNAPSHOT envelopes. | Keep Android at 16 MiB and complete server SNAPSHOT ceiling at 15.5 MiB; reject before parse/commit/send. |
| server/src/match-room/snapshot-size.test.ts | Exact JSON/UTF-8 parity, escaping/Unicode, 15.5 MiB boundary and pre-allocation rejection. | Keep byte-boundary and Unicode cases synchronized with the wire serializer.
| server/src/validators/entity-identity.ts and floor-transitions.ts | Stable entity mapping, movement and floor transition validation. | Keep the original fail-closed rules and native transition assumptions. |
| server/src/validators/equipment.ts, item-state.ts and abilities.ts | Quickslots, equipment, item/buff bundle safety, use/status and ability validation. | Shared helper imports are explicit; avoid weakening item ownership or mutation checks. |
| server/src/validators/shop.ts and world-actions.ts | Buy/sell/buyback/shopkeeper and world action admission validators. | Preserve exact inventory, heap and action-cost transitions. |
| server/src/validators/inventory-claims.ts and inventory-economy.ts | Stable item/heap identity, durable claim helpers, locks, inventory tree/economy and mining validation. | Preserve branch scope, request idempotency, locks and item conservation. |
| server/src/validators/world-items.ts | DROP/PICKUP/THROW/projectile/alchemy validation and mutation helpers. | Keep all before/after comparisons and native side-effect checks. |
| server/src/validators/hero-buffs.ts, world-state.ts and combat-state.ts | Hero/Mob Buff ticks, world snapshots/turns, HP/damage, Ankh and combat deltas/events. | Preserve fail-closed native state contracts and existing test coverage. |
| server/src/util/seeded-rng.ts | Original deterministic SeededRNG helper. | Keep deterministic sequence compatibility.
| server/scripts/validate-spirit-arrow-schema.mjs | Static contract test for `SPIRIT_ARROW`, strict `spiritArrow` metadata and conditional ranged Mob rules. | Run in `npm test`; proves schema structure, not local projectile runtime or authority roundtrip. |
| server/scripts/validate-phase10-routing.mjs | Static guard for 32 Android route decisions, 12 Worker inbound types, 20 known non-inbound values and 23 Worker ACTION branches. | Run in npm test; proves declared routing coverage, not implementation of every non-inbound command. |
| server/scripts/validate-phase10-action-contracts.mjs | Static Java/schema/Worker contract guard for all 23 action field inventories, Java-source-referenced versus Worker-only fields and native snapshot required fields |
| server/src/index.test.ts | Main backend validator/contract test suite, retained on the root `./index` import path. | Add focused positive/negative cases beside the affected validator/action domain. |
| server/src/native-pickup-side-effect.test.ts | Focused pickup side-effect policy regressions. | Update for pickup preflight/side-effect changes. |
| server/scripts/validate-phase7-native-mutation-schema.mjs | Static action-metadata/schema validation. | Update alongside schema/validator contract when necessary. |
| server/package.json and package-lock.json | Backend scripts and dependency lock. | Lockfile changes must correspond to manifest changes; npm ci must work. |
| server/tsconfig.json | TypeScript compilation configuration. | Affects backend source/test typing. |
| server/wrangler.jsonc | Worker entry, Durable Object binding and SQLite migration config. | Class/binding/migration changes need deploy and storage compatibility review. |
| protocol/schema.json | Shared 32-type outer message envelope, LAN-only NativeMoveRequest, NativeActionEnvelope.oneOf and 23 action-specific data-field schemas. | Schema changes require Java parser/serializer, Worker validator, tests and docs updates. |
| protocol/action-data-contracts.json | Source-backed per-action Worker field, validator, native producer and Java/Worker field-origin inventory. | Keep synchronized with the matching Worker branch, Java producer and schema definitions. |
| .github/workflows/multiplayer-ci.yml | Backend and Android branch-validation workflow. | Trigger path/toolchain/job changes affect exact commit evidence. |
| .github/workflows/deploy-server.yml | Cloudflare Worker deployment automation. | Auto-deploy currently only from master/main server changes or manual dispatch; not this branch push. |
| settings.gradle, build.gradle, core/build.gradle, android/build.gradle, gradle.properties, gradlew and wrapper files | Gradle module/toolchain/native dependency configuration. | Affects CI and all application targets. |
| android/src/main/AndroidManifest.xml | Android permissions and application entry. | Transport/permission work must update manifest and runtime permission handling where required. |

## 5. Test-file map

- `core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/InternetTransportProtocolTest.java` — Phase 14-A RFC 6455 plus Phase 14-B1 in-flight upgrade cancellation suite; 18 tests PASS. Full core test run: 161/161 across 11 JUnit XML reports.
- `server/src/match-room/snapshot-size.test.ts` — complete UTF-8 JSON budget, exact 15.5 MiB boundary, escaping/Unicode parity and pre-serialization rejection; 5 tests.
- `server/src/match-room/durable-object-sqlite.integration.do.mjs` — real Workers Durable Object + SQLite lifecycle/recovery; 17 tests PASS.

### Core JVM tests

- core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/MultiplayerEntityIdentityTest.java — stable entity identity.
- .../MultiplayerItemIdentityTest.java — stable item identity.
- .../MultiplayerLevelMetadataTest.java — level metadata export/restore.
- .../NativeCombatAuthorityPolicyTest.java — native combat authority policy.
- .../NativeCombatRuntimeIntegrationTest.java — large native runtime integration suite; inspect individual tests and fixtures rather than treating the file-level pass as proof of every possible runtime path.
- .../NativeItemNpcInteractionPolicyTest.java — native item/NPC interaction policy.
- core/src/test/java/com/shatteredpixel/shatteredpixeldungeon/messages/ArabicHandlerTest.java — Arabic handler regression tests, not general multiplayer acceptance.

### Backend tests

- server/src/index.test.ts — broad validation/combat/world snapshot/item/economy/claims/Mob state tests.
- server/src/native-pickup-side-effect.test.ts — focused native pickup side-effect policy.
- server/src/protocol/message-admission.test.ts — focused Worker envelope admission and message-direction tests.
- server/scripts/validate-phase7-native-mutation-schema.mjs, `validate-phase10-protocol-enums.mjs` and `validate-phase10-routing.mjs` — static native/schema/protocol/route contracts run before Vitest.

Mirrored TypeScript/JavaScript outputs may execute the same source cases more than once. Report executions separately from unique source scenarios.

## 6. Dependency/change-impact map

| If changing… | At minimum inspect… |
|---|---|
| Message envelope/type | NetworkMessage, MessageType, NetworkActionType, MessageRouter, transport serializers, Worker message branches, protocol schema, server tests |
| Transport connect/framing | NetworkTransport, all transports, TransportCallback, MultiplayerManager, MultiplayerSetupScene, server fetch/WebSocket methods, platform permission/provider setup |
| Snapshot fields | SPDLevelSnapshot, WorldSnapshot, Level/Hero/Mob bundles, Worker full-snapshot validator/storage, schema, snapshot tests |
| Native combat | Char, Hero, Mob, Actor, combat authority helpers, MessageRouter, Worker pending-combat/validators, runtime integration tests |
| Buff/timed effect | Native Buff class, Actor, Char/Mob/Hero tick path, NativeHeroBuffTickPublisher, serialization, Worker buff validators, positive/negative runtime tests |
| Inventory/item/economy | Native item class/action hook, NativeItemUse, NativeItemActionPublisher, MultiplayerActionDispatcher, SPDLevelSnapshot, Worker intent/delta validators, stable IDs/claims, schema/tests |
| Floor transition | Hero, Level, Dungeon, InterlevelScene, MultiplayerManager, MessageRouter, Worker pending-transition/alarm, schema/tests |
| Player visibility/PvP | PlayerFOV, Hero, Mob, broadcastWithFOV, mode descriptors, Worker rule admission, scene updates, FOV tests |
| Setup/UX | TitleScene, transport/setup scenes, message resources, transports, connection callbacks, platform permissions, physical multi-device evidence |
| Persistence/reconnect | MultiplayerRunProgress, SPDLevelSnapshot, WorldSnapshot, Worker SQL/migrations, event/sequence logic, reconnect/snapshot handlers, idempotency/restore tests |
| Gradle/platform build | settings.gradle, root build.gradle, core/platform module build files, manifest/native packaging, CI workflow, platform setup docs |

## 7. High-risk files

- `server/src/index.ts` — stable Wrangler entry and compatibility facade; `server/src/worker.ts` owns default request routing; `server/src/match-room/` owns the shared Durable Object class layers.
- WorldSnapshot.java — complex native restore, entity reconciliation and rollback.
- MultiplayerManager.java — session, authority, sequence and stable player/entity identity hub.
- MessageRouter.java — exhaustive 32-value typed outer-message route; RemotePlayerActionReceiver.java — explicit native Hero setup/legacy helper only, not a generic message fallback.
- Hero.java, Mob.java, Actor.java, Level.java — native engine callbacks and scheduler behavior.
- protocol/schema.json — contracts can drift unless parser/validator tests enforce parity.

Do not make a large refactor of these files merely to improve documentation. Plan structural refactors separately and preserve active gameplay phase scope.


## Phase 10-E closeout (2026-11-14)

At SHA f2d79038d1e420461be7a1956471324de5c1ef74 / CI 43618725089, MessageRouter has 25 explicit route decisions and no catch-all forwarding to RemotePlayerActionReceiver. PLAYER_JOINED, PLAYER_LEFT, READY and PING are typed; CHAT is explicitly not routed to game state. RemotePlayer adds server-backed isReady metadata. The receiver remains available for explicit native Hero setup and legacy helper duties, including the render-thread-only setup helper that defers HeroSprite creation until GameScene exists.

The ACTION schema now has 23 action-specific field definitions. The source inventory tracks 361 Worker-consumed field names (346 source-referenced in the listed Java producer files, 15 Worker-only; static name presence is not proof of runtime serialization on every branch) and checks 18 required NativeLevelSnapshot fields. The ordinary npm test path runs the new validate-phase10-action-contracts.mjs guard. WAIT and USE_ABILITY remain declared but non-emitted by Android and fail-closed.

## Phase 11-B current responsibility map (2026-11-15)

- core/.../multiplayer/MessageRouter.java: render-thread EVENT_BATCH ordering, duplicate/conflict detection, contiguous watermark checks, per-event rollback and sequenced ACTION_ACCEPTED handling.
- core/.../multiplayer/MultiplayerManager.java: owns the last-applied sequence and contiguous commit API; RESYNC gates further incremental application until recovery.
- core/.../multiplayer/WorldSnapshot.java: validates/restores full world state and rejects stale snapshots before live mutation.
- server/src/match-room/actions.ts: canonical request fingerprinting, replay classification and ACTION transaction orchestration.
- server/src/match-room/persistence.ts: idempotent processed-action schema migration and request/authority receipt persistence.
- server/src/match-room/messages.ts and snapshots.ts: reconnect/RESYNC recovery paths and authoritative snapshot generation.
- server/src/match-room/lifelink-death.integration.test.ts: deterministic MatchRoom request replay/conflict/rollback tests, including regression constraints for reconnect behavior.

Phase 11-B remains closed at SHA `2574489ff25e6f1fedc1e21718161bc5a7a1b230` / CI 43731016036. Phase 12-A/B is CLOSED at `dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8` / CI 43921670336. Phase 13 is ACTIVE/PARTIAL: lifecycle-v1 room membership, Android session state, in-game `WndMultiplayerLobby`, validated roster, render-thread routing and native gameplay gate until PLAYING are implemented locally. Current evidence: backend 372 unique TypeScript source scenarios / 744 reported Vitest executions, real Durable Object SQLite 16/16, Android core JVM 140/140 and full Debug APK PASS. Remaining owner WebSocket-loss/member-rejoin and rendered emulator UI acceptance are open, as is exact-head CI for the next commit. Historical CI [44100890572](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/44100890572) applies only to `7a75b493124f99a773b23d089a2ee8d3ded2ebd6`; Phase 22/23 production/device checks remain separate.

### Phase 14-B1 current test additions

- MultiplayerReconnectLifecycleTest.java: deterministic stale callback/session replacement race; the suite now includes the B1 regression alongside authenticated resume, retry budget and timeout cases.
- InternetTransportProtocolTest.java: cancellation while HTTP Upgrade is pending; the suite now has 18 tests, including localhost WebSocket lifecycle/framing behavior.

## 2026-11-26 multiplayer setup UI follow-up
The current Phase 21-B follow-up keeps feature controls grouped by the real transport boundary:
- Internet: room code, Host/Join, four game modes, server-backed lobby/readiness and mode-dependent capacity.
- LAN: Host/Join, host IPv4:port display/copy, UDP discovery, manual IPv4 fallback, TCP test start/stop. No authoritative local room is advertised.
- Bluetooth: discoverability/Host, paired and nearby peer search, explicit device selection/change, RFCOMM test start/stop. No authoritative local room is advertised.
- Status and action layout use one connection-state area; LAN Host copy and start-test actions share the bottom row in compact landscape.

## Batch 9 actor-owned FOV and movement preflight

RemoteHero.refreshNativeFieldOfView() calculates the remote actor's own FOV array. EyeOfNewt.visionRangeMultiplier(Hero) scopes the trinket lookup to the observed Hero. NativeMoveStepPreflight is a read-only fence for the first adjacent plain-floor candidate and is not wired to an action path. The full NativeCombatRuntimeIntegrationTest class passes 104/104; no full Core/APK/device or gameplay acceptance is implied.
## Batch 10 movement-modifier fence

NativeMoveStepPreflight now rejects three known Native movement side effects until a transaction journal can capture them: Vertigo destination redirection in Char.move(), GreaterHaste charge consumption in Hero.getCloser(), and Freerunner Momentum gain in Hero.getCloser(). The dedicated regression covers the rejection and neutral recovery. Focused preflight/FOV is 6/6 and the full NativeCombatRuntimeIntegrationTest class is 105/105; this is not movement execution or full Core acceptance.

## Batch 10 scheduler boundary audit

The runtime has two relevant threads: GameScene.update on the Render Thread and Actor.process on the dedicated SHPD Actor Thread. Actor.process invokes acting.act() outside its actor-set monitor. Actor.processing() is an observation only, and GameScene.waitForActorThread() is a bounded wait with no retained reservation. Do not let a render-thread room handler mutate RemoteHero, Buff membership, Sprite state or scheduler time while Actor.process may run. The next prerequisite is a tested actor-thread mailbox/lease with a Render Thread result handoff.


## Batch 11-A - Native MOVE mutation journal primitive

- `NativeMoveMutationJournal.java`: owner-thread-confined undo journal. Each forward Native mutation
  has a complete restoration registered first; rollbacks execute in reverse order. If any
  compensation fails, the journal latches ROLLBACK_FAILED and cannot later commit.
- `NativeMoveMutationJournalTest.java`: focused forced-failure and lifecycle tests for the journal.
- The utility has no production caller and does not snapshot SPD objects itself. Do not infer that
  Native movement or full rollback is implemented.

## 2026-12-07 — Native MOVE asynchronous authority seam

- Actor.submitNativeActorCommandAsync() -> NativeActorCommandMailbox.submitAsync() exposes a CompletionStage-based Render handoff while keeping the owner RemoteHero reserved until Actor continuation.
- NativeMoveStepMutation.Prepared.commit() is Actor-thread-only and finalizes the undo journal only after witness revalidation.
- NativeMoveStepMailboxTransaction.submitAuthoritative() bridges authenticated request context, immutable prepared descriptor, AuthorityCommitter response, Commit validation and Actor-thread commit/rollback.
- This orchestration seam is not yet connected to LocalRoomAuthority/MessageRouter; SPDNativeRoomAuthorityPort.commitMove() remains default-null. No production MOVE route is enabled.

## Phase 21-C.1-D Actor/Render/room-lease handoff

- NativeActorCommandMailbox.RenderFinalizer is the final game-thread handoff after Actor commit/rollback. The owner Actor reservation persists until the Render finalizer completes.
- LocalRoomAuthority.NativeMutationLease proves exact player/request/world/publisher identity and exact native RemoteHero object identity through NativeRoomAuthorityPort.isBoundToAuthenticatedActor.
- SPDNativeRoomAuthorityPort checks RemotePlayer.nativeBootstrapVerified, exact heroInstance, Actor registration and game-thread ownership.
- NativeMoveStepMailboxTransaction.submitAuthoritative(..., lease, ...) consumes the lease-aware bridge contract, revalidates before calling the authority adapter, releases on Render after Actor completion, and quarantines the room lease after rollback-compensation failure.
- Pending invalidation before Actor execution runs resource-only cleanup and cannot start authority/gameplay work.
- Still no production request caller, no SPDNativeRoomAuthorityPort.commitMove() override, receipt/event/snapshot/fan-out/tween path or two-device proof. The first bridge is RemoteHero-only; local Dungeon.hero needs an explicit parallel identity/scheduler contract.
