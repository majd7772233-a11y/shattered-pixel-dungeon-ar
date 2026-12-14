# Multiplayer Protocol and Message Catalog

> Phase 10 closeout SHA: f2d79038d1e420461be7a1956471324de5c1ef74; exact-head CI [43618725089 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089). This catalog records the observed Java enums, JSON Schema, Worker routes and Android handlers. Phase 10 is closed for implementation and automated acceptance; see §11.7 for the final typed-route and per-action payload inventory. Verify the live branch HEAD and its exact-head Actions run before editing.

## 1. Protocol version and envelope

protocol/schema.json declares JSON Schema Draft-07 and protocol version 1.0.0.

The top-level NetworkMessage envelope contains:

| Field | Type | Schema requirement | Observed role |
|---|---|---|---|
| protocolVersion | string | required | Wire compatibility marker |
| messageType | string enum | required | Outer message discriminator |
| requestId | string | optional | Idempotency/replay key for requests and responses |
| sequence | integer | optional | Room event/snapshot sequence |
| senderId | string | optional | Sender identity; server replaces inbound senderId with the player ID from the accepted WebSocket attachment |
| payloadJson | string | required | Serialized message-specific JSON body |

Important: payloadJson is itself a JSON string. A message therefore has a JSON envelope containing another encoded JSON payload. Preserve this two-level representation in tests and serializers.

NetworkMessage.java does not default an invalid or missing discriminator to ACTION. Its generic parseJson path requires a JSON object and string protocolVersion/messageType/payloadJson, enforces protocol 1.0.0, validates optional requestId/senderId strings and a non-negative safe-integer sequence (default zero when omitted), and parses the nested payload JSON. Invalid envelopes return ERROR with a specific code. Raw object/array payload compatibility is confined to the exact legacy shapes accepted by parseLanJson and parseBluetoothJson.

## 2. Outer message-type enum

The Java MessageType enum and schema messageType enum currently contain **32 outer message names**:

| Message type | Intended direction / observed use |
|---|---|
| HELLO | Legacy transport greeting; known to the canonical envelope but not an implemented Worker inbound route |
| SESSION | Server → client initial session response; carries player/session token, sequence and publisher status |
| ROOM_AUTH_CHALLENGE | LAN host → peer challenge for invitation-derived peer authentication |
| ROOM_AUTH_RESPONSE | LAN peer → host HMAC response bound to the current transport connection |
| ROOM_AUTH_ACCEPTED | LAN host → authenticated peer confirmation |
| ROOM_AUTHENTICATED_FRAME | LAN peer → host wrapper for one authenticated command; verified before the inner message is routed |
| ROOM_AUTHENTICATED_DELIVERY | LAN host → peer recipient-bound authenticated authority delivery; inner sender/request/sequence metadata is preserved |
| CREATE_ROOM | LAN/local room-authority lifecycle command; not an implemented Worker inbound route |
| JOIN_ROOM | LAN/local room-authority lifecycle command; not an implemented Worker inbound route |
| HERO_SELECT | LAN/local room-authority hero-selection command; not an implemented Worker inbound route |
| ROOM_STATE | Server → clients authoritative room roster/lifecycle projection |
| PLAYER_JOINED | Server → room peers on a player joining |
| PLAYER_LEFT | Server → room peers when a peer leaves or a WebSocket closes |
| READY | Client → server readiness; server marks the player ready and broadcasts readiness |
| MATCH_START | LAN/local room-authority lifecycle command; Worker ingress does not accept it as a standalone message |
| ACTION | Internet Worker client → server action envelope; selected action types have typed server handlers while raw/unimplemented actions fail closed |
| NATIVE_MOVE_REQUEST | LAN peer → host only; strict Native MOVE payload carried inside ROOM_AUTHENTICATED_FRAME, admitted by the exact LocalRoomAuthority session and never accepted by Internet Worker ingress |
| LEVEL_DATA | Client → server native level snapshot or accepted native mutation snapshot |
| LEVEL_READY | Client → server destination-floor readiness report |
| LEVEL_PUBLISHER_CHANGED | Server → room peers after assignment/handoff; carries publisherId (or null), monotonic term and reason |
| ACTION_ACCEPTED | Server → requesting client after an accepted action; includes requestId and sequence |
| COMBAT_REQUEST | LAN/local native authority request path; not an Internet Worker inbound route |
| EVENT_BATCH | Server → clients with ordered event records; message.sequence accompanies payload records |
| SNAPSHOT | Server → client full authoritative room/level state |
| ACK | Server → client acknowledgement, including stable entity mapping acknowledgements |
| RESYNC | Client → server request for a full authoritative snapshot |
| RECONNECT | Client → server last-applied-sequence recovery request; session credential is authenticated separately in the secure WebSocket Authorization header |
| MATCH_END | Server-authored terminal match event; Worker usually carries it inside an EVENT_BATCH event record |
| LEAVE | LAN/local room-authority lifecycle command; not an implemented Worker inbound route |
| PING | Client → server liveness ping; Worker returns a transport-only pong |
| CHAT | Client → server; Worker broadcasts the chat envelope, but the current Android client has no chat surface |
| ERROR | Server → client rejection or invalid-input response |

The following distinction is essential: a message being present in both enum and JSON Schema proves that a name is recognized by the contract, not that the Worker handles it in both directions or that a client path is complete.

### LEVEL_PUBLISHER_CHANGED and NativeLevelSnapshot.publisherRebase

`LEVEL_PUBLISHER_CHANGED` is a server-authored control message. Its payload contains `publisherId` (or null when no eligible replacement exists), a durable monotonic `term`, and the handoff/assignment `reason`. A client accepts only a non-stale term; an older message cannot restore obsolete authority, and a different owner under the same term is not accepted.

A replacement publisher's full `LEVEL_DATA` snapshot may carry `publisherRebase` and `publisherRebaseTerm`. This refreshes process-local Hero/Mob/RemoteHero Actor IDs while preserving shared world state, stable Mob entity IDs and native bundles. The Worker validates LifeLink and SnipersMark references against the trusted stable Mob mapping and does not open the publisher action gate until the current generation is committed. Invalid/stale rebase stays fail-closed.

These fields support Phase 9 authority handoff. Phase 10's enum/schema/handler reconciliation and typed client routing are complete at the closeout recorded in §11.7.

## 3. Explicit Worker inbound routes

MatchRoom.webSocketMessage() explicitly admits and routes these twelve Worker inbound outer types:
1. RECONNECT
2. LEVEL_DATA
3. LEVEL_READY
4. ACTION
5. READY
6. RESYNC
7. PING
8. CHAT
9. CREATE_ROOM
10. JOIN_ROOM
11. MATCH_START
12. LEAVE

All remaining values are explicitly classified as known non-inbound by the Worker. In particular, NATIVE_MOVE_REQUEST is LAN-only and must remain outside Worker admission; it is handled solely by the authenticated LAN peer listener. Do not add an Internet route without separately defining its sender, exact envelope, body schema, authorization, sequence behavior, persistence, client handler, malformed behavior and tests.

## 4. Outer-message processing on Android

### MultiplayerManager

Relevant responsibilities:
- startSession(...), endSession();
- onConnected(), onMessageReceived(), onDisconnected(), onError();
- sessionToken lifecycle in the WebSocket Authorization header and lastSequence recovery-cursor management;
- sendReconnect();
- requestResync(...);
- sendAction(...), sendAuthorityAction(...);
- publishNativeWorldMutation(...), publishCurrentLevel(), sendLevelReady();
- publishNativeWorldActorResult(...);
- stable server entity ID registration and ACK mapping.

The manager removes pending actions when ACTION_ACCEPTED/ACK arrives, handles ERROR and can roll back/reconcile a rejected pending mutation/action. SESSION installs the received token and initial sequence. SNAPSHOT is not considered applied until native restore succeeds.

### MessageRouter

Historical outer routing at the Phase 10-B baseline (superseded by §11.7):
- SESSION → update manager sequence/session state;
- SNAPSHOT → handleSnapshotMessage(...);
- EVENT_BATCH → queue handleEventBatchMessage(...) on the render thread;
- COMBAT_REQUEST → queue native combat resolution on the render thread;
- ACTION_ACCEPTED → update sequence and apply accepted action on render thread;
- ACK → update sequence and resolve stable entity acknowledgement;
- MATCH_END → update sequence;
- ERROR → handle rejection/resync path;
- PLAYER_LEFT → queue native disconnect cleanup on the render thread;
- default → RemotePlayerActionReceiver.handleNetworkMessage(...) for remaining legacy message kinds at that historical baseline only. At the Phase 10-E closeout, all 25 known MessageType values have explicit decisions and unknown future values fail closed without legacy forwarding.

Phase 10-E closeout supersedes the historical transitional-route description: MessageRouter now has one explicit route decision for every canonical MessageType, with no generic default forwarding to RemotePlayerActionReceiver. PLAYER_JOINED, PLAYER_LEFT and READY have typed render-thread handling; PING is transport-only; CHAT is explicitly non-routed on Android because there is no chat surface. See §11.7 for the exact boundary and CI.

## 5. Gameplay NetworkActionType enum

The 23 Java action values are:

| Action | High-level meaning |
|---|---|
| MOVE | Native Hero movement |
| ATTACK | Native Hero attack |
| PICKUP | Take one identified floor item |
| DROP | Drop full/partial native stack |
| THROW | Throw projectile and reconcile native impact |
| EQUIP | Native equipment transaction |
| UNEQUIP | Native equipment transaction |
| OPEN_CHEST | Claim/open a specific chest heap |
| BUY | Shopkeeper purchase |
| BUYBACK | Repurchase a sold item |
| SELL | Sell one exact item instance |
| INTERACT | Native NPC/world interaction |
| UNLOCK | Unlock native target such as a door |
| LVL_TRANSITION | Stair/fall floor transition intent |
| MINE | Native mining interaction |
| ALCHEMY | Native alchemy transaction |
| USE_ITEM | Supported native item consumption/use |
| USE_ABILITY | Native class armor ability |
| WAIT | Native Hero wait action |
| REVIVE | Native revival result |
| SYNC_HERO_STATE | Native Hero/combat state publication |
| SYNC_MOB_STATE | Native Mob state publication |
| SYNC_PLAYER_COMBAT | Native player-combat authority result/state synchronization |

NetworkActionBridge maps only ten explicit HeroAction classes (Move, Attack, PickUp, OpenChest, Buy, Interact, Unlock, LvlTransition, Mine and Alchemy) and returns Optional.empty() for null/unmapped classes. MultiplayerActionDispatcher rejects that result through Hero.rejectUnsupportedMultiplayerWorldAction(); it clears a pending native mutation and warns rather than sending WAIT. Other action families have direct native producers and remain governed by their own support gates.

## 6. Worker action routing observed at baseline

Inside ACTION:
- SYNC_PLAYER_COMBAT;
- SYNC_MOB_STATE;
- SYNC_HERO_STATE;
- REVIVE;
- MOVE;
- LVL_TRANSITION;
- ATTACK;
- WAIT;
- USE_ABILITY;
- ALCHEMY;
- THROW;
- USE_ITEM;
- PICKUP;
- DROP;
- BUY;
- BUYBACK;
- SELL;
- EQUIP / UNEQUIP;
- OPEN_CHEST;
- generic validated native world actions, with the helper allowlist currently including UNLOCK, MINE, INTERACT and OPEN_CHEST.

Some action families have their own validator and inventory/heap/shop state checks. The generic action path is not a blanket permission to accept arbitrary NetworkActionType values. Any unsupported or ambiguous effect must fail closed.

## 7. Event records carried inside EVENT_BATCH

EVENT_BATCH is an outer envelope. Its payloadJson is an array of event records; each record may contain sequence, eventType, depth and action.

Observed server eventType assignments at the baseline include:
- PLAYER_MOVED;
- MOVE_INTENT_ACCEPTED;
- ITEM_PICKUP_INTENT_ACCEPTED;
- WORLD_ACTION_RESOLVED;
- PLAYER_ATTACKED;
- PLAYER_DAMAGED;
- CHAR_DAMAGED;
- HERO_BUFF_TICKED;
- LEVEL_TRANSITION;
- PLAYER_WAITED;
- MATCH_END.

The client router additionally contains handling for other native/legacy event names including MOB_MOVED, MOB_ATTACKED, PLAYER_REVIVED, CHAR_DIED, CHEST_OPENED and NATIVE_WORLD_MUTATION. Treat those as handler strings, not proof that every one is emitted by the current Worker path.

A snapshot or event record sequence must be applied monotonically. Stale/duplicate events are skipped or rejected according to the exact handler, and invalid/incomplete reconciliation must request resync.

## 8. Protocol schema definitions

`protocol/schema.json` is Draft-07 and currently defines the shared envelope, native snapshots/items and combat payloads, including the SpiritArrow-specific extension inside `NativeAttackPayload`.

| Definition | Purpose |
|---|---|
| NetworkActionType | Complete 23-value Java gameplay action vocabulary; declaration does not imply Worker acceptance. |
| NativeUseItemAction | DRINK, EAT, READ action discriminator |
| NativeMobEntity | Stable ID, native Mob state, AI and scheduler fields |
| NativeLevelSnapshot | Version, floor, dimensions, metadata, tiles, transitions and entity collections |
| NativeAttackPayload | Native Hero attack request/result fields, weapon context, secondary/projectile state and SpiritArrow extension |
| NativeTile | Full native traversal/terrain/visibility flags |
| NativeCombatOutcomeEvent | Sequenced combat outcome and native state |
| NativeMobDamagePayload | Native Mob → Hero or related damage transition |
| NativeBlessedAnkhRevivalPayload | Blessed revival before/after state and counts |
| NativeEnvironmentDamagePayload | Native environment damage and state transition |
| NativePeriodicMobDamagePayload | Periodic native Mob damage and full after-state |
| NativeUnblessedAnkhRevivalPayload | Unblessed revival and heap/state result |
| NativeHeap | Heap identity, state and items |
| NativeItem | Stable item ID, class, quantity, serialized bundle, stackability and economic metadata |

### 8.1 SpiritArrow contract inside NativeAttackPayload

SpiritArrow is **not** a new outer `MessageType` and is not a separate `NetworkActionType`. It is an attack weapon mode carried inside the existing native attack request/result contract:

- `attackWeaponMode: "SPIRIT_ARROW"` identifies the original native SpiritBow/SpiritArrow execution.
- `attackWeaponBundle` binds the submitted bow Bundle to the trusted equipped item.
- `engineRanged` must be `true`.
- `spiritArrow` is a strict object with no extra properties and requires `formatVersion`, `markBuffId`, `markBonus`, `targetEntityId` and `bowItemId`.
- The conditional schema requires a Mob target and `attackKind: "RANGED"`, and rejects `projectileMutation` for this mode. Other modes cannot carry `spiritArrow`.

The static contract is checked by `server/scripts/validate-spirit-arrow-schema.mjs`, included in backend `npm test`.

The Phase 10-A parity guard `server/scripts/validate-phase10-protocol-enums.mjs` compares the ordered Java `MessageType` and `NetworkActionType` enums with their JSON Schema definitions, checks `NetworkMessage.PROTOCOL_VERSION` against `schema.version` and the `protocolVersion` default, and ensures the narrower `NativeLevelSnapshot.nativeMutationAction` allowlist contains only declared actions. This proves vocabulary/version parity, not Worker route coverage or end-to-end support.

**Historical 9-C failure snapshot — 2026-11-12; superseded by Phase 9 completion on 2026-11-13.** At gameplay HEAD `9168284e67d353a956fc276e0ea8c00d1c685f1d`, [CI 43290836162](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43290836162) reported 654 passed / 4 failed mirrored Vitest executions. Those failures were subsequently resolved: publisher result commit and requester EVENT_BATCH are now covered, the forged-position negative test asserts the correlated ERROR, and Android accepted-event reconciliation is tested on two client worlds with different local Mob Actor IDs.

The Phase 9 gameplay/test baseline is `bc6c46b03fee040ff20311adb473b19ff78e9bb7`; exact code/test CI [43472587588 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588). The source-level acceptance includes Backend 682/682 executions, Android JVM/Debug APK and three Workers-runtime Durable Object SQLite tests. Phase 9's support boundary and exclusions are recorded in `ROADMAP.md` and `TEST_MATRIX.md`. Phase 10-A source/test SHA `d8938190960af64d6efc70f4625a7411bfa3b7de` passed exact-head CI [43485367695](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43485367695), including the enum/version parity guard; verify any later documentation-only branch commits against their own Actions run.



## 9. Identity and sequence fields

- requestId binds one request/result and is used by processed_actions to prevent replay/conflicting reuse.
- sequence is the monotonically increasing room event/snapshot sequence.
- senderId on inbound client messages is not trusted; the Worker overwrites it from the WebSocket attachment.
- Mob server entityId is stable across clients; Mob mobId/Actor.id is a local publisher/runtime key.
- itemId is a stable item-instance identity; heapId scopes a collection of items.

## 10. Protocol change checklist

For every new message/action/event:
1. Update schema and version compatibility policy.
2. Update Java enum/serializer/parser.
3. Update NetworkActionBridge or native producer where relevant.
4. Add explicit Worker route/validator and define persistence/sequence behavior.
5. Add client typed handler; do not extend legacy string parsing as a shortcut.
6. Define rejection/error/resync behavior.
7. Add positive, negative, stale, replay and malformed payload tests.
8. Update all message/data-flow/security/test docs plus GPT.md and ROADMAP.md.


---

## 11. Phase 10-B cross-layer routing matrix — live source audit 2026-11-13

This section supersedes any earlier "at baseline" route descriptions above. It is grounded in the branch source at the Phase 10-B starting HEAD `fa5f7937eb55145345230de7930be8f860b74694`, not inferred from enum membership.

### 11.1 Outer messages — direction, Worker ingress and Android path

The Worker ingress is `server/src/match-room/messages.ts::webSocketMessage`. At the audited source, it has eight explicit client-input branches. The current Java client decoder is `NetworkMessage.parseJson`; `MultiplayerManager.onMessageReceived` owns session/pending-request/sequence bookkeeping and calls `MessageRouter.routeMessage`. The router explicitly handles ten outer message kinds, including PLAYER_LEFT; the other 15 enum names fall through to `RemotePlayerActionReceiver`.

| Outer type | Direction / sender | Worker ingress / persistence | Java / Android path and current status |
|---|---|---|---|
| HELLO | No active sender found | Not an inbound branch; no current Worker producer found | Enum/parser recognizes it; router default falls through to the legacy receiver. Declared placeholder, not an implemented handshake. |
| SESSION | Worker → newly connected socket; `MatchRoom.fetch` | Server-created welcome after WebSocket attachment/player row setup; carries playerId, sessionToken, seed, depth, game mode and publisher generation | `MultiplayerManager.onMessageReceived` installs session state; `MessageRouter` advances sequence. Not a client-input route. |
| CREATE_ROOM | No outer-message sender observed; room selection currently uses the HTTP/WebSocket room path | No `webSocketMessage` branch | Enum/parser only; default legacy receiver if received. No message-level room creation contract is implemented here. |
| JOIN_ROOM | No outer-message sender observed; connection joins through the room WebSocket URL/query | No `webSocketMessage` branch | Enum/parser only; default legacy receiver if received. No message-level join handler. |
| ROOM_STATE | No active sender found | No Worker input branch or current output found | Enum/parser only; default legacy receiver. Current room state arrives in SESSION/SNAPSHOT instead. |
| PLAYER_JOINED | Worker → existing room peers; `MatchRoom.fetch` | Broadcast after the joining socket/player row is established; no event sequence increment in this broadcast | Router default → legacy receiver, which may create a RemotePlayer from a non-local sender. No dedicated typed PLAYER_JOINED case. |
| PLAYER_LEFT | Worker → room peers; `MatchRoomBase.webSocketClose` | Marks the player disconnected and broadcasts the player ID/reason | Explicit `MessageRouter.handlePlayerLeftMessage` typed case → render thread; preserves Mob target, Buff, Actor, sprite and registry cleanup. Direct legacy receiver delivery refuses reapplication and requests the existing resync path. |
| READY | Client → Worker; Worker also broadcasts READY | Sets the authenticated player's ready flag in SQL and broadcasts the message with senderId overwritten from the WebSocket attachment | Router default → legacy receiver; no explicit READY handler in MessageRouter. |
| MATCH_START | No active outer-message producer found | No Worker ingress branch or current outer output found | Enum/parser only; default legacy receiver if received. Do not confuse with a future match-start event. |
| ACTION | Client → Worker; both local player and delegated combat authority send ACTION envelopes | `MatchRoomActions.handleAction` → transaction/validator dispatch. Valid actions increment room sequence, persist `processed_actions` and `events`, send ACTION_ACCEPTED to the request owner and broadcast the accepted event. Invalid actions return ERROR; unknown/unaccepted action names retain the `INVALID_ACTION` default. | `MultiplayerManager.sendAction/sendAuthorityAction` serialize `action`, `data` and `heroStateJson`; Worker result returns as ACTION_ACCEPTED and/or EVENT_BATCH. Android uses `MessageRouter.applyAcceptedAction/handleEventBatchMessage` and full SNAPSHOT recovery where required. |
| LEVEL_DATA | Level publisher client → Worker | `handleLevelData` validates the complete native floor, publisher authority/rebase or action-bound mutation, stable IDs, native metadata and required mutation lock before persistence; success uses ACK and/or authoritative SNAPSHOT/broadcast paths | `MultiplayerManager.publishCurrentLevel`, `publishNativeWorldActorResult` and `publishNativeWorldMutation` serialize the native SPD level/state. Android applies resulting SNAPSHOT/EVENT_BATCH through MessageRouter. Never treat arbitrary clients as publishers. |
| LEVEL_READY | Each connected living client → Worker, after constructing the destination floor | `handleLevelReady` validates destination depth/branch/seed and native Hero state, persists `transitionReady:{playerId}`; the room opens the barrier only when the publisher's destination snapshot and every living connected peer are valid | `MultiplayerManager.sendLevelReady`; resulting transition completion is communicated by authoritative SNAPSHOT. |
| LEVEL_PUBLISHER_CHANGED | Worker → room peers; `MatchRoomBase.levelPublisherStateMessage` | Server-generated control message with publisherId, monotonic term and reason; not a client route | `MessageRouter.handleLevelPublisherChanged` validates/applies generation and may publish a publisher rebase. |
| ACTION_ACCEPTED | Worker → request owner | Correlated accepted result with requestId and committed sequence; duplicate same-owner request can return its original accepted result | Manager clears pending request; MessageRouter advances sequence and applies immediate accepted result on the render thread. |
| COMBAT_REQUEST | Worker → selected authority client; senderId SERVER | Created by ATTACK delegation after checking attacker pre-state/target identity and reserving pendingCombat; it is not accepted as an outer inbound message | `MessageRouter.handleCombatRequest` dispatches original Java SPD combat on the render thread. Authority reports the result through ACTION with SYNC_MOB_STATE or SYNC_PLAYER_COMBAT; not through an outer COMBAT_REQUEST echo. |
| EVENT_BATCH | Worker -> clients | Ordered persisted event rows, reconnect gap replay and FOV-broadcast accepted events; records carry sequence/eventType/action. In PvP/Deathmatch, hidden events become opaque sequence-skip records; reconnect history uses a recipient-filtered SNAPSHOT. | `MessageRouter.handleEventBatchMessage` owns typed sequenced application; `PLAYER_REVIVED` restores local/remote Hero state and clears the pending ticket only after successful application. |
| SNAPSHOT | Worker -> client | Full room/player/Mob/level state from reconnect, RESYNC or publisher/transition snapshot. PvP/Deathmatch snapshots are recipient-filtered; optional `ownRespawnId` and durable `matchResult` are not shared between recipients. Native level `viewDistance` is retained for the disclosure gate. | After native restore, `MessageRouter.handleSnapshotMessage` may trigger respawn using only the recipient-private `ownRespawnId`. |
| ACK | Worker → requesting publisher/client | Acknowledges accepted level/entity publication and can include stable entity ID mappings | Manager removes pending requests and `MessageRouter` calls `handleServerEntityAck` to register trusted server entity IDs. |
| RESYNC | Client → Worker | Reads authoritative event/player/Mob/level state and responds with SNAPSHOT; no new gameplay event is committed by the request | `MultiplayerManager.requestResync` sends lastSequence and rejectedSnapshotSequence; MessageRouter/WorldSnapshot restore path consumes the response. This audit does not redesign replay/resync. |
| RECONNECT | Client → Worker | The upgrade is authenticated by Authorization: Bearer <sessionToken> and bound to the token owner; the RECONNECT payload contains lastSequence only. The Worker verifies the socket attachment/current DB token, then sends EVENT_BATCH plus publisher state for a complete eligible bounded gap, otherwise full SNAPSHOT plus publisher state | MultiplayerManager.reconnectInternetSession supplies the Bearer header; sendReconnect sends lastSequence only. SESSION returns the rotated token; existing EventBatch/Snapshot paths apply recovery. |
| MATCH_END | No active top-level server sender observed; current Worker emits it as an EVENT_BATCH event record | Stored as an event with eventType MATCH_END; no dedicated outer MATCH_END response path is used by current code | MessageRouter handles MATCH_END as an event inside EVENT_BATCH; outer MATCH_END is only enum vocabulary in this implementation. |
| LEAVE | Client disconnect/close is the active leave mechanism, not this outer enum | No `webSocketMessage` branch; `webSocketClose` persists connected=false and emits PLAYER_LEFT | Enum/parser only; default legacy receiver if sent. Do not infer that sending LEAVE is supported. |
| PING | Client → Worker; Worker → same socket for pong | Explicit inbound branch returns PING with payload `{pong:true}`; no room event sequence/persistence | Network liveness envelope. Router default falls through to legacy receiver; no dedicated typed ping callback identified in MessageRouter. |
| CHAT | Client → Worker → room broadcast | Explicit inbound branch broadcasts the authenticated envelope; inbound senderId is replaced by attachment identity. No gameplay sequence/persistence branch | Router default falls through to legacy receiver; no dedicated typed chat UI handler identified in MessageRouter. |
| ERROR | Worker → request owner/client | Rejection paths carry a stable requestId where available and current sequence; action-specific validators supply error codes | Manager removes pending requests and may request resync for rejected stateful operations; `MessageRouter.handleErrorMessage` itself is intentionally empty. |

**Ingress classification at the 10-B baseline:** inbound = RECONNECT, LEVEL_DATA, LEVEL_READY, ACTION, READY, RESYNC, PING and CHAT. Known but non-inbound = the other 17 names above. The latter set intentionally mixes server outputs and declared-but-unimplemented client message placeholders; it must not be described as 17 server-only messages.

### 11.2 Envelope serializer/parser and rejection behavior

The schema requires `protocolVersion`, `messageType` and `payloadJson`; requestId, sequence and senderId are optional. The outer payload remains an encoded JSON string.

- Java `NetworkMessage.parseJson` now enforces the canonical outer envelope: required string protocolVersion/messageType/payloadJson, exact version 1.0.0, optional string requestId/senderId, non-negative safe-integer sequence (zero only when omitted), and syntactically valid nested JSON. Missing/wrong-typed fields, mismatched versions, non-object roots, malformed outer/nested JSON and unknown message types return explicit ERROR envelopes. Raw object/array payloads are accepted only by the exact transport-specific legacy LAN/Bluetooth parsers, never by the generic Internet parser.
- At the Worker baseline, malformed outer JSON was caught and returned an ERROR containing the runtime exception text; an invalid/no session attachment and binary frames were silently ignored; unknown or known-but-unhandled message types fell through without a response; protocolVersion and nested payload JSON were not checked before dispatch.
- The 10-B Worker admission gate now performs runtime checks before the existing dispatch: authenticated attachment, text frame, object envelope, required field/optional field types, exact protocol 1.0.0, known/inbound message classification and syntactically valid payloadJson. It overwrites senderId only after admission.
- Stable admission errors are SESSION_REQUIRED, UNSUPPORTED_FRAME_TYPE, MALFORMED_MESSAGE_ENVELOPE, INVALID_MESSAGE_ENVELOPE, UNSUPPORTED_PROTOCOL_VERSION, UNKNOWN_MESSAGE_TYPE, UNSUPPORTED_MESSAGE_TYPE and MALFORMED_MESSAGE_PAYLOAD. Unexpected handler exceptions retain their existing exception-message ERROR contract because the rollback/transaction tests assert it; all envelope admission errors are intercepted earlier. A non-empty requestId is echoed on validation errors where it was safely parsed.
- This gate does not replace action-specific validators, authorize the sender beyond the accepted WebSocket attachment, or add any new message/action support. All existing ACTION/LEVEL_DATA/LEVEL_READY handlers keep their existing fail-closed validation and persistence rules.

### 11.3 NetworkActionType — all 23 Worker branches

All actions travel inside the outer ACTION envelope unless noted otherwise. `MultiplayerManager.sendAction/sendAuthorityAction` serialize action name/data/heroStateJson. The server's `handleActionInTransaction` starts with `actionValid = false` and `INVALID_ACTION`; each action branch must prove its own pre-state, owner, target and native result. Many stateful world actions are only intents: they require the matching follow-up LEVEL_DATA native mutation snapshot before the pending native mutation can be committed.

| Action | Java producer / wire path observed | Worker ACTION branch and authority/validation boundary | Android result path |
|---|---|---|---|
| MOVE | `MultiplayerActionDispatcher.onNativeMovementStep` → sendAction(MOVE), followed by `publishNativeWorldMutation` | `isValidNativeMoveIntent` checks geometry/occupancy/root/pre-state; MOVE_INTENT_ACCEPTED is only an intent. Final floor/Hero mutation is checked by native world-mutation and action-cost validators under the player's mutation lock. | ACTION_ACCEPTED then EVENT_BATCH; publisher/native snapshot reconcile through MessageRouter. |
| ATTACK | Native Hero combat path → sendAction(ATTACK); remote-target requests can be delegated to publisher/defender | `isValidNativeAttackIntent`, trusted attacker/target pre-state and pendingCombat authority. Worker sends COMBAT_REQUEST to selected authority; SYNC_MOB_STATE/SYNC_PLAYER_COMBAT result branches validate native outcomes, stable target identity, owner and native bundles. | MessageRouter resolves COMBAT_REQUEST through original SPD Java combat; ACTION_ACCEPTED/EVENT_BATCH apply accepted outcomes; incomplete native Mob/world results request existing SNAPSHOT resync. |
| PICKUP | `MultiplayerActionDispatcher.onHeroPerformAction` queues native PICKUP mutation with heap/item IDs and item bundle | `isValidNativePickupIntent`, complete level snapshot, exact heap/item identity, owner and durable `reserveNativeLootClaim`; accepted pickup intent is finalized by matching LEVEL_DATA inventory/heap mutation validation. | Native local SPD action plus ACTION_ACCEPTED/EVENT_BATCH; MessageRouter applies authoritative world result or snapshot. |
| DROP | Native Item drop/split callback → ACTION(DROP) and native mutation snapshot | `isValidNativeDropIntent` checks source inventory instance, quantity, result identity and destination heap; native mutation lock and follow-up LEVEL_DATA verify final inventory/heap delta. | ACTION_ACCEPTED/EVENT_BATCH and native snapshot reconciliation. |
| THROW | Native MissileWeapon projectile callback → ACTION(THROW), optionally with native impact combat data | `isValidNativeThrowIntent`; projectile hit/impact uses strict projectile combat intent/result, target/heap identity and loot/bundle validation. Publisher/authority rules apply for Mob damage. | Native projectile callback and accepted event; snapshot resync when an exact native world delta cannot be applied. |
| EQUIP | Native equipment action → ACTION(EQUIP) with complete Hero state/equipment identity | Shared EQUIP/UNEQUIP branch calls `isValidNativeEquipmentIntent`; trusted previous Hero bundle, item identity/slot/quickslot and resulting native state must match. | ACTION_ACCEPTED/EVENT_BATCH; native Hero state is reconciled by accepted state/snapshot. |
| UNEQUIP | Native equipment action → ACTION(UNEQUIP) | Same explicit equipment branch and strict native equipment/quickslot validator as EQUIP; not a generic inventory toggle. | ACTION_ACCEPTED/EVENT_BATCH; native Hero state reconciliation. |
| OPEN_CHEST | Dispatcher validates the chest heap and queues a native world mutation | Dedicated OPEN_CHEST validation plus `isValidNativeWorldActionIntent`, exact chest identity and durable `claimed_chest_instances` ownership; final LEVEL_DATA mutation verifies heap/loot state. | ACTION_ACCEPTED/EVENT_BATCH; native snapshot recovery for un-restorable world effects. |
| BUY | Native WndTradeItem result submits ACTION(BUY) after native price/inventory outcome is known | `isValidNativeBuyIntent`, trusted Hero/level state and stable item claim via `reserveNativeLootClaim`; claimed item instance cannot be concurrently purchased. | ACTION_ACCEPTED/EVENT_BATCH and native inventory/heap reconciliation. |
| BUYBACK | Native Shopkeeper buyback result → ACTION(BUYBACK) | `isValidNativeBuybackIntent`; exact shop entity/item identity, quantity/value and durable item claim. | ACTION_ACCEPTED/EVENT_BATCH and native inventory/economy reconciliation. |
| SELL | Native Shopkeeper sale result → ACTION(SELL) | `isValidNativeSellIntent`; exact item instance/quantity/value and result item/shop state are checked against trusted saved inventory/economy state. | ACTION_ACCEPTED/EVENT_BATCH and native inventory/economy reconciliation. |
| INTERACT | `MultiplayerActionDispatcher` native interaction path; only approved Shopkeeper NPC interaction is enabled | Grouped world-action branch calls `isValidNativeWorldActionIntent`; target range/type and restricted inventory side effects are enforced. | ACTION_ACCEPTED/EVENT_BATCH; unsupported NPC/inventory effects reject before native execution or fail closed. |
| UNLOCK | `MultiplayerActionDispatcher` queues the native unlock mutation | Grouped world-action branch calls `isValidNativeWorldActionIntent`; native mutation metadata and post-state snapshot must match. | ACTION_ACCEPTED/EVENT_BATCH and native world snapshot. |
| LVL_TRANSITION | Dispatcher stair transition and `onNativePitFall` send ACTION(LVL_TRANSITION) | `canStartNativeFloorTransition` and `resolveNativeTransitionIntent`; durable pending barrier, publisher destination LEVEL_DATA and per-player LEVEL_READY gate. | ACTION_ACCEPTED/EVENT_BATCH plus authoritative destination SNAPSHOT. |
| MINE | Dispatcher verifies supported native terrain and queues sourceTerrain mutation | Grouped world-action branch calls `isValidNativeWorldActionIntent`; branch/terrain and mutation inventory/buff/heap deltas are validated. Unsupported branch transitions reject. | ACTION_ACCEPTED/EVENT_BATCH and matching native LEVEL_DATA snapshot. |
| ALCHEMY | AlchemyScene/native resolved recipe publisher sends ACTION(ALCHEMY) | `isValidNativeAlchemyIntent` checks ingredients, alchemy energy, output identity/location and inventory/heap mutation. | ACTION_ACCEPTED/EVENT_BATCH; native alchemy result and snapshot. |
| USE_ITEM | `NativeItemActionPublisher.execute` sends only supported native EAT/DRINK consumptions as USE_ITEM; unsupported item effects reject locally | `isValidNativeUseItemIntent` checks supported action, item instance/class/quantity and trusted Hero/level inventory state. | ACTION_ACCEPTED/EVENT_BATCH; supported item consumption only. |
| USE_ABILITY | Native class armor-ability callback sends ACTION(USE_ABILITY) | `isValidNativeAbilityIntent` checks class/armor identity, charge before/after and native action cost. | ACTION_ACCEPTED/EVENT_BATCH and native Hero state reconciliation. |
| WAIT | Explicit WAIT remains a distinct `NetworkActionType`; unsupported/unmapped HeroAction classes are rejected and are never converted into WAIT. | Explicit WAIT branch requires an ALIVE player and assigns the native action cost. Its branch does not prove every local wait-like interaction is a supported producer. | ACTION_ACCEPTED/EVENT_BATCH for an actual WAIT request. |
| REVIVE | Ankh callbacks send ACTION(REVIVE); Phase 18-B also emits `revivalKind=DEATHMATCH_RESPAWN` with the recipient's `respawnId` | Existing Blessed/Unblessed Ankh checks remain. Deathmatch additionally requires `RESPAWNING`/HP0, exact private UUID grant, current depth/sequence, native full-HP Hero state, unchanged Ankh counts and valid/free destination; the grant is consumed inside the accepted-result transaction. | ACTION_ACCEPTED/EVENT_BATCH applies sequenced `PLAYER_REVIVED` through one MessageRouter helper. Rejection rolls back the optimistic local Hero; reconnect retries the same envelope/request ID. |
| SYNC_HERO_STATE | `NativeHeroBuffTickPublisher.publish` emits native BUFF_TICK state; lethal Poison may be enriched with LifeLink deltas | `isValidNativeHeroBuffTick`, source Buff allowlist, actor clock/pre-state, trusted Hero snapshot and LifeLink Mob deltas. Buff/Poison batch uses the atomic native-action transaction wrapper. | ACTION_ACCEPTED/EVENT_BATCH and authoritative Hero/Mob state; invalid or incomplete restoration uses existing resync. |
| SYNC_MOB_STATE | Native Mob damage/combat authority publisher sends the post-SPD Mob result | Validates pending combat identity/authority, stable Mob entity ID, trusted before/after Mob bundle, geometry, Buff/shield state, loot/rewards and secondary Mob deltas. Combat authority result is committed atomically. | ACTION_ACCEPTED/EVENT_BATCH; MessageRouter applies accepted state or requests a full snapshot where scalar data is insufficient. |
| SYNC_PLAYER_COMBAT | Defender/authority client reports native PvP result through sendAuthorityAction/sendAction | Validates pending request and defender authority, attacker/defender trusted Hero before-state, HP/shield/Ankh transitions, Buffs and merged native Hero state. Atomic transaction wrapper applies to delegated combat result. | ACTION_ACCEPTED/EVENT_BATCH applied by MessageRouter to local/remote Hero replicas. |

**Important distinctions:** the 23 rows establish explicit Worker ACTION branches and the validators they call; they do not promise every item, NPC, Buff, class ability, weapon mode or native side effect is supported. The Java source gates unsupported subcases; the server must continue to reject them. The HeroAction bridge now fails closed with Optional.empty() for unmapped classes, but other action families have distinct native publishers; a Worker branch does not establish a legitimate producer or full subcase support.

### 11.4 Historical Phase 10-B baseline (superseded by the current typed routing contract)

The Worker admission gate is implemented in `server/src/protocol/message-admission.ts` and applied at the top of `MatchRoomMessages.webSocketMessage`. `server/scripts/validate-phase10-routing.mjs` and `message-admission.test.ts` verify the 32-way message classification, exact twelve Worker route branches, all 23 explicit Worker action branch names and rejection behavior for malformed/unsupported/unknown envelopes.

At this historical baseline, client receiver consolidation was incomplete. The current router has since been reconciled against all 32 Java MessageType values, with exactly one explicit route decision per type; NATIVE_MOVE_REQUEST is explicitly discarded by the general client router and is consumed only by the authenticated LAN peer listener after HMAC/session binding. This historical paragraph is retained to explain the earlier migration state, not to describe the current source.



### 11.5 Phase 10-C Android envelope, producer and receiver-parity result

The Android parser/producer work was present in the live source/test HEAD 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5 and was audited without replaying or replacing those implementation commits.

- Canonical parseJson enforces the required envelope and protocol 1.0.0, validates optional field types and safe sequence values, parses the encoded nested payload, and rejects invalid/unknown input without defaulting to ACTION.
- parseLanJson and parseBluetoothJson are narrow compatibility boundaries for the exact historical LAN and Bluetooth envelopes. The generic parser and Internet path reject those raw payload forms; legacy shapes with extra fields reject. Bluetooth writes the canonical versioned envelope.
- NetworkActionBridge maps ten explicit HeroAction classes to Optional action values. Unmapped classes return empty; MultiplayerActionDispatcher calls the native reject/warn/abort path and sends no WAIT.
- NetworkProtocolParityTest.java contains 15 JVM tests. NativeCombatRuntimeIntegrationTest.java contains 62 test methods at the audited HEAD, including PLAYER_LEFT cleanup, retained legacy RemoteHero update and EVENT_BATCH duplicate-application guard.
- MessageRouter and RemotePlayerActionReceiver remain in place; no broad typed-path migration was made. The 10-D slice must inventory remaining live legacy behavior and migrate only a tested cohesive subset.
- Exact source/test SHA 2d9a36d6c90ae95a91e6d08dca7a5bc4861c7fa5 passed [CI 43512831773](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43512831773): Backend 10 files / 708 executions, Android JVM/Debug APK and three Durable Object SQLite tests.

### 11.6 Historical Phase 10-D — PLAYER_LEFT typed route evidence

The only behavior migrated in this slice is the top-level PLAYER_LEFT lifecycle message. Its real source is `MatchRoomBase.webSocketClose`; it is not inferred from the enum. The route is explicit in MessageRouter and scheduled on the game/render thread. The full legacy cleanup behavior is covered by an old-path test commit before migration and the same assertions after migration. See ANDROID_NATIVE_INTEGRATION.md §15 and TEST_MATRIX.md for exact test and CI evidence.

Historical 10-D status: at that checkpoint PLAYER_JOINED remained a live message from `MatchRoom.fetch` and continued through the default receiver path. Phase 10-E subsequently replaced that fallback with an identity-checked typed PLAYER_JOINED handler and an exhaustive 25-value route switch. No Worker producer, validator, persistence or message-direction behavior changed during that client migration.


### 11.7 Phase 10-E — final typed-route and ACTION payload closeout

**Exact implementation/test SHA:** f2d79038d1e420461be7a1956471324de5c1ef74; [CI 43618725089](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43618725089) passed Android, backend and Durable Object SQLite jobs.

- Android MessageRouter uses an exhaustive 25-value switch: one explicit decision per canonical MessageType, with no generic default forwarding to RemotePlayerActionReceiver.
- PLAYER_JOINED is a typed render-thread path. The handler validates payload object shape, senderId/playerId equality, finite integral position and active-level bounds; ignores the local player; creates or reuses one RemoteHero; and preserves the actor on duplicate joins.
- PLAYER_LEFT remains typed and retains the tested cleanup of RemoteHero Actor, Mob targets, Buffs, sprite and registry.
- READY is a typed room-metadata update. It validates sender identity and boolean/0/1 state, updates RemotePlayer.isReady, and successful SNAPSHOT restore reapplies the persisted players[].ready values.
- PING is consumed as transport liveness only. CHAT is explicitly non-routed on Android because no chat surface exists. Other client-to-Worker or declared placeholder enum values are explicit non-inbound/no-op decisions; their presence in the enum does not imply a server-originated gameplay path.
- The ACTION payloadJson inner object has the stable required fields action, data and heroStateJson. NativeActionEnvelope.oneOf selects 23 action-specific data-field inventories in protocol/schema.json. protocol/action-data-contracts.json records the Worker handler/validator sources, Java producer files and a split between Java-source-referenced and Worker-only field names.
- The static contract inventories 361 Worker-consumed field names: 346 are source-referenced in the listed Java producer sources and 15 are Worker-only. This static name-presence inventory does not prove runtime serialization on every code branch. The 18 required NativeLevelSnapshot fields are checked against the Java wire model and Worker full-snapshot validator. Worker validators remain authoritative for actual types, requiredness, allowed values and per-subcase support.
- WAIT and USE_ABILITY are declared protocol/Worker action names with no Android producer or NetworkActionBridge mapping; they remain fail-closed. No fabricated native action was added.
- NativeCombatRuntimeIntegrationTest has 67 @Test methods; NetworkProtocolParityTest has 15. Backend CI ran six static guards and 10 Vitest files / 708 executions, Android JVM and Debug APK, and three Durable Object SQLite tests.

**Boundary:** this closes the agreed Phase 10 schema/routing migration and automated acceptance. It does not claim every declared message/action is executable, every optional item/effect subcase is enabled, a Worker was deployed, or two physical devices were play-tested. No replay, sequence, resync, Worker handler, SQL persistence or native SPD gameplay semantics changed in this phase closeout.

## Phase 17-B lifecycle events

`PLAYER_LEFT` is a sequenced server-authored lifecycle event carrying the departing `playerId`; it is applied by Android `MessageRouter` before any later `MATCH_END` event. `MATCH_END` is emitted once only after the authoritative Co-op roster is terminal and is durable across Durable Object eviction. Voluntary leave is not equivalent to transport disconnect: only explicit `LEAVE` emits `PLAYER_LEFT` and marks the member `LEFT`.
