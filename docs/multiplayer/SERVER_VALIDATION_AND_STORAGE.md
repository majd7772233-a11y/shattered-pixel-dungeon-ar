# Server Validation, Durable Object, and Storage Reference

> Historical monolithic source baseline: server/src/index.ts at commit 719dd5869a781d1c0eece2f1a7edd682bd02b9c5. The current source has since completed Stage 1 validator extraction and Stage 2 MatchRoom decomposition; the historical line map below is retained only for tracing the original implementation.

## 1. Backend shape

At the baseline, server/src/index.ts is 658,825 bytes and 10,095 lines. It contains:
- exported TypeScript wire interfaces;
- pure validation and merge helpers;
- stable entity/item identity helpers;
- native snapshot and transition validation;
- combat, item, ability, inventory, Buff and world mutation validators;
- SeededRNG;
- the MatchRoom Durable Object;
- SQLite schema/migration and per-room state;
- WebSocket session and request routing;
- event sequencing and broadcasts;
- the Worker fetch entry point.

This describes the original pre-extraction baseline. Stage 1 moved the validator/type/helper declarations into focused modules. Stage 2 has now moved the MatchRoom implementation into the inheritance chain documented in section 1.2; the root Worker entry remains in `server/src/index.ts`.

## 1.1 Current source layout after Stage 1

The original validator declarations have been moved out of `server/src/index.ts` into these focused modules. The original function bodies and domain behavior are retained; helpers required across module boundaries are exported internally, while `index.ts` keeps the former public named exports.

| Module | Responsibility |
|---|---|
| `server/src/protocol/types.ts` | Env, NetworkMessage and SessionData declarations |
| `server/src/validators/entity-identity.ts` | Stable server entity identity mapping |
| `server/src/validators/floor-transitions.ts` | Movement, stair/fall validation and transition barriers |
| `server/src/validators/equipment.ts` | Quickslots, equipment slots, equipment and chest validation |
| `server/src/validators/item-state.ts` | Item Buff/bundle safety, buyback, item status and use validation |
| `server/src/validators/abilities.ts` | Ability identities, intent and mutation validation |
| `server/src/validators/shop.ts` | Buy, sell, buyback and Shopkeeper state |
| `server/src/validators/world-actions.ts` | Native world action admission and movement heap deltas |
| `server/src/validators/inventory-claims.ts` | Stable loot identity, durable claim helpers, mutation locks and inventory bundle tree checks |
| `server/src/validators/inventory-economy.ts` | Inventory/economy indexing and mining deltas |
| `server/src/validators/world-items.ts` | DROP/PICKUP/THROW/projectile/alchemy helpers and mutations |
| `server/src/validators/hero-buffs.ts` | Hero Buff tick, wand charge, shield and damage-recovery validation |
| `server/src/validators/world-state.ts` | Action cost, native world mutations, full level snapshot and Mob Buff expiry validation |
| `server/src/validators/combat-state.ts` | World turn, HP/damage, Ankh, combat, Hero state, Mob deltas and combat event validation |
| `server/src/util/seeded-rng.ts` | Deterministic SeededRNG utility |
| `server/scripts/validate-phase10-protocol-enums.mjs` | Static ordered Java/schema message/action enum and protocol-version parity guard, invoked by `npm test` |

The grouping follows source cohesion and the observed helper dependencies. Some validator modules import shared helpers from other validator modules; imports are explicit. Do not create duplicate copies to avoid imports. The exact source SHA `4119263d9cc4dd5b230c551897b37dc4391417cf` passed the full backend TypeScript build and test job plus Android JVM/debug-APK job in [CI run 42479978278](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42479978278).

`server/src/index.ts` is now the stable 35-line Wrangler Worker entry and compatibility facade. It re-exports the original validator API and the final `MatchRoom` class from `server/src/match-room/index.ts`, plus the default handler from `server/src/worker.ts`. The Worker router lives in `worker.ts`; the room implementation lives under `server/src/match-room/`. Existing validator tests continue to import through `./index`; `entrypoint.test.ts` exercises the default route through that same facade. Original line ranges in sections 2–4 describe the pre-extraction baseline, not current line numbers.

## 2. Top-level validator domains

The following line ranges are approximate source regions at the baseline and are intended for navigation, not permanent API contracts.

| Source region | Domain | Representative functions |
|---|---|---|
| 1–246 | Envelope/session types, stable Mob IDs, movement and floor transitions | assignStableEntityIds, resolveServerMobIdByEntityId, isValidNativeMoveIntent, resolveNativeTransitionIntent, isValidNativeFallLanding, canStart/Abort/FinalizeNativeFloorTransition |
| 247–622 | Quickslots, equipment and chest heap validation | parseNativeQuickslotIndex, isValidNativeEquipmentIntent, isValidNativeEquipmentMutation, isValidNativeChestHeapMutation |
| 623–1,032 | Native item Buff/bundle safety and pickup side-effect policy | isValidNativeUseItemBuffMutation, isNativeFoodUseSafe, isNativeRechargingScrollReadSafe, isNativePotionUseSafe |
| 1,033–1,650 | Buyback, item status, item use and ability validation | isValidNativeBuybackIntent, isValidNativeItemStatusMutation, isValidNativeUseItemIntent, isValidNativeUseItemMutation, isValidNativeAbilityIntent, isValidNativeAbilityMutation |
| 1,651–2,130 | Shop buy/sell and Shopkeeper state | isValidNativeBuyIntent, isValidNativeSellIntent, isValidNativeSellInventoryMutation, isValidNativeBuybackShopkeeperMutation |
| 2,131–2,286 | Native world action admission and local movement-generated heap delta | isValidNativeWorldActionIntent, isValidNativeMovementHeapMutation |
| 2,287–2,570 | Stable identity, durable loot claims, native mutation locks and inventory indexing | isValidStableMultiplayerId, reserveNativeLootClaim, classifyNativeMutationLock, isValidNativeInventoryBundleIndex |
| 2,571–3,774 | Inventory economy, mining, DROP/PICKUP/THROW/projectile and alchemy deltas | isValidNativeItemEconomyIndexMutation, isValidNativeMineInventoryMutation, isValidNativeDropIntent, isValidNativePickupIntent, isValidNativeThrowIntent, isValidNativeProjectileCombatResult, isValidNativeAlchemyIntent |
| 3,775–4,810 | Hero Buff tick, wand charge, shield and damage-recovery transitions | isValidNativeHeroBuffTick, isValidNativeUnchangedBuffState, isValidNativeMineBuffMutation, isValidNativeInteractInventoryMutation |
| 4,811–5,655 | Native action-cost/world-mutation validation, complete level snapshots and Mob Buff expiry | isValidNativeMutationActionCost, isValidNativeWorldMutation, hasCompleteNativeLevelSnapshot, isValidNativeMobBuffExpiryTurn |
| 5,656–6,481 | World-turn snapshots, HP/damage, Ankh, attack requests/events, stable Mob reward IDs and secondary Mob deltas | isValidNativeWorldTurnSnapshot, isValidNativeDamageAccounting, isValidNativeAttackIntent, mergeNativeCombatAttackerState, parseAndValidateNativeSecondaryMobDeltas, isValidNativeCombatEvent |
| 6,482–6,503 | SeededRNG | deterministic helper used by server-side logic |
| 6,504–10,095 | Historical MatchRoom class and default Worker fetch in the pre-extraction source | storage, session, room state, WebSocket, actions, snapshots, transitions, FOV and routing; now split into `server/src/match-room/` |

The validator layer is deliberately strict and fail-closed. It checks native state transitions and action intents; it does not re-run the Java SPD engine.

## 3. MatchRoom method map

| Method | Approx. line | Responsibility observed |
|---|---:|---|
| constructor(state, env) | 6,514 | Bind DurableObjectState and SQLite storage; initialize the room database/state |
| alarm() | 6,521 | Enforce a timeout for pending floor transitions |
| abortPendingLevelTransition(...) | 6,542 | Abort a matching pending destination transition, clear readiness keys, sequence/broadcast an abort event |
| reconcileCombatAttackerState(...) | 6,583 | Compare trusted attacker state with the submitted native before/after state |
| clearPendingCombat(...) | 6,605 | Remove combat request, attacker and target reservations |
| reservePendingCombat(...) | 6,619 | Reserve one native combat per attacker/target, replacing stale locks |
| migrateClaimedItemInstances() | 6,647 | Migrate older item claims to include branch identity while preserving legacy rows |
| initDatabase() | 6,674 | Create tables and restore sequence/seed/depth/mode/world time |
| ensureLevelGenerated(depth) | 6,811 | Create a fallback 32x32 server level record if no level record exists |
| isMeleeAdjacent(...) | 6,863 | Check target adjacency using trusted dimensions/terrain |
| isCombatDestinationFree(...) | 6,881 | Prevent combat displacement into occupied player/Mob positions |
| isValidCombatTargetPosition(...) | 6,894 | Validate target cell against stored map flags |
| hasLineOfSight(...) | 6,903 | Server LOS check |
| fetch(request) | 6,942 | Handle WebSocket upgrade and allocate a per-connection session |
| webSocketMessage(ws, message) | 7,001 | Main inbound message handler; contains the majority of room protocol/action logic |
| broadcastCurrentSnapshot(...) | 9,783 | Assemble and broadcast room/player/Mob/events/level state |
| tryFinalizeLevelTransition() | 9,803 | Commit a pending floor transition after destination and participant readiness |
| getCurrentLevelSnapshot() | 9,885 | Build the server's current stored snapshot view |
| checkMatchEndCondition() | 9,944 | Evaluate the implemented competitive end conditions |
| webSocketClose(...) | 10,001 | Mark a player disconnected and broadcast PLAYER_LEFT |
| broadcastWithFOV(...) | 10,014 | Filter competitive event visibility using recipient LOS |
| broadcast(...) | 10,069 | Broadcast a message to room sockets |
| default fetch(request, env) | 10,082 | Resolve /room/{roomCode}/... to the named Durable Object |

`webSocketMessage` is now the dispatcher in `server/src/match-room/messages.ts`. The original RECONNECT, LEVEL_DATA, LEVEL_READY and ACTION branch bodies are in `actions.ts`; ACTION remains a single ordered handler. The extracted branch bodies were checked against the original source, and the outer parse/error boundary is retained.

## 4. Inbound message handling

webSocketMessage explicitly handles these inbound message types:
- RECONNECT;
- LEVEL_DATA;
- LEVEL_READY;
- ACTION;
- READY;
- RESYNC;
- PING;
- CHAT.

Other schema/Java enum message values are not explicit top-level inbound branches in this method at the baseline. Some are generated as server responses/events; some appear to be protocol placeholders or legacy entries. See PROTOCOL_MESSAGE_CATALOG.md before adding or repurposing a message.

The received WebSocket attachment supplies the server-side player session. The server overwrites the client-supplied senderId with the attachment's playerId before routing.

### 4.1 Initial WebSocket session

Current MatchRoom.fetch() session admission (Phase 12-A):
- requires an Upgrade: websocket request to the match room;
- rejects sessionToken in the query string; an existing session must present Authorization: Bearer <sessionToken> on the secure WebSocket upgrade;
- resolves the Bearer token to its single persisted player owner; an optional playerId query is only an equality assertion and cannot choose another player;
- permits a credential-free connection to create a new player ID only; it rejects an unauthenticated attempt to claim an existing ID instead of upserting over that player;
- accepts the socket and serializes {playerId, sessionToken} into its attachment before rotating the persisted reconnect token;
- verifies and rotates the existing player's token transactionally while preserving player state/position, then sends SESSION with the new token;
- chooses the level publisher if no publisher key exists and can broadcast player-join state.

The token authenticates possession of a room session, not a user account. The token remains stored as plaintext in the players table; see SESSION_RECOVERY_AND_SECURITY.md for security boundaries and deferred controls.

### 4.2 RECONNECT

The session credential is authenticated in the WebSocket Authorization header before the socket is bound to its token owner. The RECONNECT message carries lastSequence only. The server rechecks the attached player/token against the current players row and then:
- marks the attachment player connected;
- calculates currentSequence - lastSequence;
- when the gap is positive and at most 50, loads the missing event rows;
- sends EVENT_BATCH only when the number of retrieved rows exactly equals the sequence gap;
- otherwise sends a full SNAPSHOT containing room state, player states, live Mob rows and the current level snapshot.

The client must not advance its applied sequence before event/snapshot reconciliation succeeds.

### 4.3 LEVEL_DATA

LEVEL_DATA is publisher-authorized for normal snapshots. A native world-mutation snapshot follows a separate admission path and must be bound to an accepted request, owned mutation lock and native before/after state.

The server validates:
- snapshot dimensions/depth/branch/seed and bounds;
- complete tile/transition/exploration arrays and uniqueness;
- native Mob fields and stable entity IDs;
- heaps/items, traps, plants and blobs;
- pending floor destination/landing rules;
- accepted native world mutation and related item/chest claims;
- trusted player/Hero pre-state, action identity, cooldown/action cost and replay state.

The full path is deliberately more than a generic JSON shape check. Never weaken it to make a malformed snapshot pass.

### 4.4 ACTION

The ACTION branch:
1. blocks new actions while a floor transition is pending or the match has ended;
2. checks processed_actions by requestId;
3. rejects a request ID reused by a different player;
4. replays an accepted result for the same existing request instead of applying it again;
5. reads action and data payload fields;
6. validates the action against trusted player, Hero and Level state;
7. coordinates native combat ownership/pending combat where required;
8. uses native mutation locks and durable claims for relevant mutations;
9. increments currentSequence only after the relevant validation/commit path succeeds;
10. persists the processed request and event;
11. sends ACTION_ACCEPTED and broadcasts the sequenced event.

Observed action branches include native combat sync, REVIVE, MOVE, LVL_TRANSITION, ATTACK, WAIT, USE_ABILITY, ALCHEMY, THROW, USE_ITEM, PICKUP, DROP, BUY, BUYBACK, SELL, EQUIP/UNEQUIP, OPEN_CHEST and native world actions. UNLOCK, MINE, INTERACT and OPEN_CHEST have a dedicated native world-action intent validator. Do not infer support for every NetworkActionType merely from enum membership.

### 4.5 READY, RESYNC, PING and CHAT

- READY marks the current player ready and broadcasts readiness.
- RESYNC sends a full SNAPSHOT assembled from stored room state. Android's complete-snapshot gate also depends on the native level serializer preserving default-valued schema fields and explicit empty collections; `SPDLevelSnapshot.buildLevelJson()` now disables libGDX prototype elision so version/branch/default flags and required arrays reach the client.
- PING returns a PING response.
- CHAT is broadcast to room sockets.
- Unknown/unhandled messages do not gain implicit gameplay authority.


### 4.6 Android full-snapshot envelope regression

After a non-publisher Poison/LifeLink Hero tick is rejected, Android requests RESYNC and must not acknowledge the optimistic state. A JVM integration now constructs a full server-format `SNAPSHOT` envelope, routes it through the real `MessageRouter`, and verifies that `WorldSnapshot` restores the saved Hero HP/native Buff clocks and the same stable Mob actor/HP. This test confirms client application behavior but does not call the live Worker `RESYNC` endpoint or Cloudflare Durable Object SQLite.


## 5. SQLite schema

Tables are now created by `MatchRoomPersistence.initDatabase()` in `server/src/match-room/persistence.ts`. The table names and columns below reflect the SQL definitions inspected at the historical baseline; Stage 2 relocated them without changing the schema or migration statements.

### room_meta

| Column | Type | Meaning |
|---|---|---|
| key | TEXT PRIMARY KEY | Named room state / lock / snapshot key |
| value | TEXT | Serialized state value |

Observed key families include:
- gameMode, seed, depth, worldTime, levelPublisher;
- heroState:{playerId};
- levelSnapshot:{depth};
- transitionPending and transitionReady:{playerId};
- nativeWorldTurnCounter;
- nativeMutationPending:{playerId};
- pendingCombat:{requestId};
- pendingCombatAttacker:{playerId};
- pendingCombatTarget:{targetLockKey}.

### players

| Column | Type / default | Meaning |
|---|---|---|
| player_id | TEXT PRIMARY KEY | Network player ID |
| session_token | TEXT | Current reconnect token |
| class_name | TEXT DEFAULT 'WARRIOR' | Selected class |
| pos | INTEGER DEFAULT 0 | Current cell |
| hp / ht | INTEGER DEFAULT 20 | Health and maximum health |
| str | INTEGER DEFAULT 10 | Stored strength field |
| weapon_dmg_max | INTEGER DEFAULT 8 | Stored weapon damage field |
| armor_val | INTEGER DEFAULT 2 | Stored armor field |
| kills / deaths / score | INTEGER DEFAULT 0 | Match counters |
| next_act_at | REAL DEFAULT 0.0 | Server action-time field |
| ready | INTEGER DEFAULT 0 | Lobby/floor readiness |
| state | TEXT DEFAULT 'ALIVE' | Alive/dead/spectator-like room state |
| connected | INTEGER DEFAULT 1 | Current connection flag |

### levels

| Column | Type | Meaning |
|---|---|---|
| depth | INTEGER PRIMARY KEY | Floor depth |
| width / height | INTEGER DEFAULT 32 | Stored floor dimensions |
| entrance_pos / exit_pos | INTEGER | Stored transition coordinates |
| seed | INTEGER | Stored floor seed |

### level_tiles

| Column | Type / default | Meaning |
|---|---|---|
| depth | INTEGER | Floor key |
| pos | INTEGER | Cell position |
| terrain | TEXT | Native terrain numeric/string representation |
| passable | INTEGER DEFAULT 1 | Traversal flag |
| solid | INTEGER DEFAULT 0 | Solid flag |
| pit | INTEGER DEFAULT 0 | Pit flag |
| los_blocking | INTEGER DEFAULT 0 | LOS flag |

Primary key: (depth, pos).

### mobs

| Column | Type / default | Meaning |
|---|---|---|
| mob_id | INTEGER PRIMARY KEY | Publisher-local/server row key |
| depth | INTEGER DEFAULT 1 | Floor |
| name | TEXT | Mob class/name representation |
| pos | INTEGER DEFAULT 0 | Position |
| hp / ht | INTEGER DEFAULT 10 | Health and maximum health |
| str | INTEGER DEFAULT 8 | Stored strength |
| dmg_max | INTEGER DEFAULT 6 | Stored damage |
| next_act_at | REAL DEFAULT 0.0 | Stored next-action time |
| state | TEXT DEFAULT 'HUNTING' | Stored AI state |

### claimed_item_instances

Columns:
- depth INTEGER NOT NULL;
- branch INTEGER NOT NULL DEFAULT 0;
- heap_id TEXT NOT NULL;
- item_id TEXT NOT NULL;
- claimed_by TEXT NOT NULL;
- request_id TEXT NOT NULL;
- created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP.

Primary key: (depth, branch, heap_id, item_id). This is a durable item-instance claim, not the in-memory Java LootClaimManager.

### claimed_chest_instances

Columns:
- depth INTEGER NOT NULL;
- heap_id TEXT NOT NULL;
- claimed_by TEXT NOT NULL;
- request_id TEXT NOT NULL;
- created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP.

Primary key: (depth, heap_id).

### level_transitions

Columns: transition_id TEXT PRIMARY KEY, depth INTEGER, pos INTEGER, type TEXT, target_depth INTEGER.

### processed_actions

Columns: request_id TEXT PRIMARY KEY, player_id TEXT, sequence INTEGER, result_json TEXT, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP.

This is the durable request-id replay/result record.

### native_mob_reward_claims

Columns: reward_id TEXT PRIMARY KEY, player_id TEXT NOT NULL, request_id TEXT NOT NULL, depth INTEGER NOT NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP.

This provides a stable reward-claim identity separate from local Actor IDs.

### events

Columns: sequence INTEGER PRIMARY KEY, sender_id TEXT, event_type TEXT, payload TEXT, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP.

This is the durable ordered event log used by reconnect/snapshot paths.

## 6. Migrations and transaction boundaries

The current explicit claimed_item_instances migration:
1. reads PRAGMA table_info;
2. detects whether branch exists;
3. renames the old table;
4. creates the current branch-aware table;
5. copies prior rows using the original branch or zero;
6. drops the legacy table.

This migration is wrapped in state.storage.transactionSync(...).

The reusable reserveNativeLootClaim helper also uses transactionSync for the claim reservation path. Do not assume every multi-statement action path in the 10,095-line file is wrapped in one SQLite transaction merely because the Durable Object serializes its events. Inspect the exact write sequence and failure path for every mutation being changed.

The currentSequence is restored from MAX(events.sequence) during initialization. The server then increments it when accepting a new event, writes the event row, stores processed_actions where a request ID exists, and sends the corresponding response/broadcast. Verify that the exact write order and retry behavior remain correct after any refactor.


### 6.1 Atomic native Hero Buff ticks and Poison LifeLink batches

There is an action-level transaction boundary in addition to the older claim/migration transactions. `MatchRoomActions.handleAction()` detects:
- every `SYNC_HERO_STATE` native `BUFF_TICK` carrying a string `buffClass`, a safe integer Buff ID and the trusted `heroStateBeforeJson` pre-state; and
- a lethal Poison `SYNC_HERO_STATE` environment-death action carrying the captured Hero pre-state and secondary Mob batch.

Those requests run `handleActionInTransaction()` inside `state.storage.transactionSync(...)`. For every Hero Buff tick, the transaction includes Hero state/player HP, processed request, event row, sequence and world-time updates. When the Poison LifeLink payload contains Mob changes, it also includes Mob SQL updates/deletions, the authoritative level snapshot/heap, and stable reward claims. The handler restores its in-memory sequence/world-time checkpoint if the transaction callback throws. If `transactionSync` is unavailable, the server sends `ATOMIC_NATIVE_BATCH_UNAVAILABLE` rather than accepting split writes.

This broader transaction wrapper does not widen the effect allowlist. Each request still passes `isValidNativeHeroBuffTick()` and its source-specific state transition validator; an unsupported or malformed Buff tick is rejected without becoming accepted state. The publisher batches LifeLink Mob callbacks generated by native Poison instead of publishing them as separate `SYNC_MOB_STATE` requests. The server maps local Actor IDs to stable Mob entities only through trusted Hero and level snapshots; non-publishers cannot author linked Mob state. For Mob deaths, the heap array is checked against the previous snapshot and only dead Mob positions are mutable. Reward metadata is derived from the trusted saved Mob.

Even an empty `secondaryMobDeltas` list is not sufficient for a non-publisher Poison tick when the trusted Hero pre-state contains LifeLink references. MatchRoom resolves those Actor IDs against the trusted level snapshot and requires the level publisher for the tick; otherwise it returns `BUFF_TICK_MOB_AUTHORITY_REQUIRED` without persisting Hero/Mob state or advancing sequence.

The in-memory integration adapter verifies rollback for both Poison LifeLink and a non-Poison Healing tick. The Healing regression forces final event insertion to fail after the Hero/player HP and Buff state are written, then checks that the stored Hero, player HP, event, processed request, sequence and world time return to their pre-request values. This is deterministic handler-level evidence, not a substitute for Cloudflare Durable Object SQLite, storage restart semantics or a deployed Worker.

The WebSocket boundary in `MatchRoomMessages.webSocketMessage()` preserves the parsed request ID before dispatch and includes it plus the current room sequence in its outer `ERROR` response when a handler throws. During these native Hero Buff transactions, `ACTION_ACCEPTED`, FOV event delivery and room broadcasts are deferred until `transactionSync` succeeds. The original sender socket is restored as the FOV exclusion after leaving the proxy-based transaction context; a rollback cannot leak an acceptance or phantom event.


### 6.1.1 Source-specific Hero FlavourBuff expiry: SnipersMark

`SnipersMark` is admitted through the existing simple-expiry branch only as its own native Hero `BUFF_TICK`. It must be due at the authoritative Hero actor clock, absent from the post-state, and the request must preserve HP, shielding and the stable Hero inventory/state checks performed by the common validator. Its target Actor ID and bonus remain unchanged in the serialized pre-state, and SnipersMark is intentionally absent from the cross-tick `expirable` set. Consequently, a Haste or other unrelated Buff event cannot silently remove the mark. This validates cleanup of the Hero-side action indicator only; it does not authorize a SpiritArrow action or client-asserted Mob target/damage.




### 6.1.2 SpiritArrow result commit and publisher rebase — Phase 9 complete

Strict SpiritArrow intent is validated against trusted Hero/Bow/SnipersMark/Mob state and a pending request reservation. Only the active level publisher may return the matching native result. Validation binds request ID, publisher identity/generation, stable target entity ID, attacker/target positions, native pre-state and post-bundle; missing/forged position, stale generation, wrong target and wrong mark-to-Mob identity are rejected.

The supported publisher result enters the scoped native combat transaction. Mob SQL state, full level snapshot, processed request, event and sequence are committed together. ACTION_ACCEPTED and FOV/EVENT_BATCH delivery are deferred until commit. On failure the SQL transaction and in-memory sequence/world-time checkpoint roll back; the requester receives a correlated error.

The requester receives the accepted sequenced PLAYER_ATTACKED event. Android resolves it by stable server entity ID and asks for a full snapshot when the native Mob bundle is present. A dedicated JVM regression verifies reconciliation across two client worlds with different local Mob Actor IDs.

Publisher disconnect handoff uses a durable generation. Its SQL transaction transfers or clears the owner, advances the term and cancels combat reservations tied to the old publisher. A replacement does not gain write authority until its restored persisted snapshot and `publisherRebase` are accepted as a lossless shared-world reserialization. Mob stable IDs/bundles and gameplay state remain fixed; process-local Hero/RemoteHero/Mob Actor IDs are refreshed and checked. LifeLink/SnipersMark references must point to the exact stable Mob; unsupported remote references fail closed.

The Workers runtime suite exercises real Durable Object SQLite rollback, replay, eviction/reconstruction and publisher handoff after a persisted snapshot. Gameplay/test baseline `bc6c46b03fee040ff20311adb473b19ff78e9bb7` passed exact-code CI [43472587588 — all three jobs passed](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43472587588). The test runtime is local Workers emulation, not a deployed production Worker smoke test; verify later documentation-only commits with their own exact-head Actions run.

### 6.2 Poison damage against a native Hero Barrier

The Hero Buff validator also accounts for a bounded secondary row mutation during a Poison tick: `Char.damage()` may invoke `ShieldBuff.processDamage()`, which consumes a Hero's active `Barrier` before HP changes. This exception is Poison-only; native Hunger damage explicitly bypasses shield buffs.

Java writes the Barrier decay remainder under the native Bundle key `partial_lost_shield`; both the Poison-damage side-effect validator and the standalone Barrier tick validator read that exact name, not a camelCase alias.

For a surviving Barrier, the row must retain its ID, time/cooldown and all fields other than `shielding`; its shield can only decrease and `partial_lost_shield` must remain unchanged. When the Barrier reaches zero and detaches, the validator permits the row removal only if the outer Hero shield total falls by exactly the Barrier's full prior shield amount. This conservation check prevents unrelated/second shield changes from being hidden inside the Barrier exception. Hero HP and all unrelated Buff rows still pass the ordinary Poison validator.

The matching tests cover full Barrier absorption/detachment, partial consumption, and rejection of a vanished Barrier without aggregate shield loss, excess total shield loss, and a forged partial-decay remainder. The Java runtime test executes Poison against a two-point Barrier and checks the native Hero HP/shield result. Hunger's shield bypass remains separately enforced.



### 6.3 Native Poison ShieldBuff priority conservation

The current native ShieldBuff rows use these descending priorities in `ShieldBuff.processDamage()`:

- **2:** `BrokenSeal$WarriorShield`, `Blocking$BlockBuff`.
- **1:** `AscendedForm$AscendBuff`, `DivineIntervention$DivineShield`.
- **0:** `Barrier` and generic shields.

For a Poison Hero tick, the validator derives the integer incoming damage from `HP_before + aggregateShield_before - HP_after - aggregateShield_after`, adding the exact native WarriorShield shield activation if that callback occurred. It aggregates capacity/consumption within each tier and requires the higher tier to absorb its full capacity before a lower tier can change. It does not accept a client-selected distribution merely because the aggregate Hero shield total balances.

The per-row validator still verifies identity, time/cooldown and every immutable Bundle field. Zero-shield lifecycle is native-specific: WarriorShield and AscendBuff stay attached at zero; BlockBuff, DivineShield and Barrier detach. Equal-priority rows are treated as a tier aggregate to avoid imposing an order not guaranteed by Java's same-priority comparator. Any unrecognized ShieldBuff class is rejected as a Poison side effect until its priority and lifecycle are added deliberately.

Backend tests cover valid priority-tier consumption and forged attempts to spend Barrier before priority-2 or priority-1 capacity. The Android JVM regression executes the actual Poison actor with all tiers active. Exact-head CI at `3291698d1fbbb6bc37611d1a8276bb2477c50b58` passed [run 42703880852](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42703880852).


## Phase 14-A — Bounded complete SNAPSHOT wire size and atomic rejection (2026-11-18)

- `server/src/match-room/snapshot-size.ts` defines the unchanged Android receive ceiling (16 MiB / 16,777,216 UTF-8 bytes) and the server complete SNAPSHOT ceiling (15.5 MiB / 16,252,928 bytes; 512 KiB reserve).
- The JSON size walker matches `JSON.stringify` UTF-8 behavior including quote/backslash/control escaping, Arabic/non-ASCII text, supplementary pairs and lone surrogates. It counts nested payload JSON before materializing its serialized string, then measures the complete outer envelope with the nested `payloadJson` escaped as a JSON string.
- Full SNAPSHOT construction is canonical in `MatchRoomSnapshots.buildSnapshotMessage`. Native LEVEL_DATA peer publication, RECONNECT, RESYNC, room lifecycle broadcasts, general broadcasts and projected floor transitions all use the bounded message.
- Initial WebSocket handshake and authenticated reconnect in `index.ts` preflight the recovery snapshot before rotating a session token or accepting the new connection; `SNAPSHOT_TOO_LARGE` returns HTTP 413 and preserves previous token/connection state.
- LEVEL_DATA, ACTION, JOIN_ROOM, READY and MATCH_START preflight inside their current `transactionSync` before commit. Projected floor-transition snapshots are checked before depth/participant state becomes authoritative. Over-budget results throw `SNAPSHOT_TOO_LARGE`, rolling back rather than truncating.
- Lifecycle-v1 full snapshots filter player records to connected durable room members. Other connected sessions are excluded.
- Incoming text frames larger than 16 MiB UTF-8 receive `MESSAGE_TOO_LARGE` before JSON parsing.
- Replay sends newest 200 events in ascending order without deleting older SQLite proof/evidence rows. RESYNC regression confirms 515 remain stored while 200 are sent.
- Local acceptance: backend 380/380 tests, TypeScript build PASS, real Workers SQLite 17/17, Android/JVM 159/159 and Debug APK build PASS. Full details: `PHASE14A_CLOSEOUT.md`.

**Boundary:** the universal bound applies to every snapshot the server accepts and publishes; it does not claim every theoretical maximum native Bundle/item combination fits. Over-budget states are rejected atomically. No production Worker or physical-device playtest is implied.

## 7. Pending locks and deadlines

- Pending native combat is reserved by request, attacker and optional target keys. A previous reservation older than 15 seconds may be cleared; a fresh conflicting reservation is rejected.
- Pending native world mutations use a per-player key under room_meta and bind playerId, requestId and action type.
- Floor transitions use transitionPending and per-player transitionReady entries.
- MatchRoom.alarm() uses a 30-second destination readiness deadline. It reschedules while the deadline has not expired and aborts only when the pending transition is still the one that started on the current source depth.
- Loot/chest claims are durable and scoped by their primary keys.

Do not change timeout values or lock semantics without updating server tests, recovery documentation and the relevant roadmap acceptance criteria.

## 8. Fallback world generation is not native SPD generation

ensureLevelGenerated() creates a simple 32x32 server-side border/empty map with fallback Mob rows. It is a storage/bootstrap fallback for the Durable Object. It is not a substitute for SPD's native randomized level generator, room/painter logic, special rooms, terrain features, traps, items, blobs and all native metadata.

The full native level is published by the client. Never describe the fallback map as a real native dungeon.

## 9. Visibility and end conditions

Competitive event delivery first matches the socket `sessionToken` to the current durable player row; stale/tokenless and token-current-but-disconnected sockets receive no traffic, not even a sequence-skip marker; all live-recipient gates require both an exact token match and `connected=1`. Current sessions use `isCompetitiveCellVisible()`, which combines native circular `viewDistance` and authoritative tile LOS for every known source/attacker/target/destination/collateral coordinate. `connectedPlayerIds()` also requires a live durable token match so stale sockets cannot remain visible as remote players in another client's snapshot or publisher rebase. Competitive snapshots are built per authenticated recipient and filter player, Mob and dynamic-entity positions; historical event replay is not reused as an FOV event stream. Connection/JOIN/READY/MATCH_START/floor-transition size preflights serialize each current recipient's actual filtered snapshot before commit. Co-op retains the shared snapshot path; Survival remains outside this Phase 18 policy.

`checkMatchEndCondition()` resolves PvP/Deathmatch from persisted player score rows. Deathmatch uses the ten-kill score limit with deterministic order (score descending, kills descending, deaths ascending, stable player ID); PvP ends at one remaining ALIVE player and simultaneous elimination is a draw. The complete result is stored as `room_meta.matchResult` with one sequenced MATCH_END and terminal room state in the existing `transactionSync` boundary. Survival has no Phase 18 result policy and remains Phase 19 scope.

### Phase 18-A - Mode policy enforcement

`server/src/match-room/mode-rules.ts` is the Worker-side source of truth for the four known mode identities and their min/max player counts, target policy, team policy, friendly fire, revive/respawn capability, shared-map flag and death behavior. The lifecycle path reads the matrix for room creation, join-capacity validation, room-state projection and MATCH_START minimums; persistence validates restored mode identity against the same matrix.

Player targets are accepted only in PVP_ARENA and DEATHMATCH. Both attacker and defender must be distinct, ALIVE and have positive HP; in lifecycle-v1 rooms, both must also have durable room membership. Co-op and Survival player-target attempts fail closed. PvP SPECTATOR members cannot submit normal gameplay ACTIONs. PvP Arena and Deathmatch normal ACTION admission requires ALIVE state and strictly positive HP. Deathmatch zero-HP players may submit only the existing REVIVE action when the server-issued depth/sequence-bound `respawnId` exactly matches their pending grant; the Worker validates the native Hero transition and a valid/free destination, then consumes that grant atomically with ALIVE state and `PLAYER_REVIVED`. PvP SPECTATOR players remain eliminated and cannot respawn. The Worker still routes native combat to the defender; it does not synthesize damage.

The Deathmatch REVIVE path, kill/death score accounting, persisted result/grant handling and recipient-private dynamic-entity/event disclosure are implemented and locally covered. The MatchRoom lethal fixtures now cover delegated PvP, delegated Mob retaliation, publisher-authoritative Mob damage, direct Level-Publisher Mob ATTACK retaliation and Poison/LifeLink environmental death. They also cover two concurrent lethal authority results with one first-winner MATCH_END and queued MATCH_ALREADY_ENDED rejection, plus stale publisher completion after handoff through the old and successor sockets. The real Workers runtime suite also connects three WebSocketPair clients to verify abrupt publisher disconnect, durable term advancement, snapshot-before-authority-notification order, cancellation of pending combat/native-mutation reservations, authenticated former-publisher reconnect, stale-term rebase rejection and successful successor rebase back to PLAYING, then stale former-publisher mutation rejection after recovery. A cross-ticket regression now creates two simultaneous publisher tickets from different attackers against different Mobs, rejects the result routed under the other ticket, cancels/notifies only the misrouted ticket, and successfully completes the independent ticket. The 2026-11-25 dynamic FOV audit additionally covers native from/to/transitionPos aliases, a confirmed lethal Mob target after post-commit deletion, unknown living Mob fail-closed behavior, connected-session admission for every inbound frame, and a second connected=1 check before RECONNECT snapshot/replay. Real two-client WebSocketPair/SQLite tests prove token-current but disconnected RESYNC/RECONNECT return SESSION_NOT_ACTIVE without revealing the full snapshot or consuming a respawn grant. Remaining Phase 18-B items are a final producer-specific secondary-retaliation/self-death audit and static-map fog-of-war; the latter requires a trusted per-room SPD simulation process and recipient-private map protocol. Cloudflare Containers is unavailable to this account without Workers Paid, and local Docker CLI is absent; see PHASE18_B_TRUSTED_SIMULATION_GATE.md. Dedicated headless Android respawn accept/reject/retry JVM tests now pass. Survival run/end-condition enforcement remains Phase 19.

## 10. Default Worker entry

The default Worker fetch handler is implemented in `server/src/worker.ts` and re-exported unchanged by `server/src/index.ts`:
- parses the URL pathname;
- for `/room/{roomCode}/...`, obtains the Durable Object namespace ID by `roomCode` (or `DEFAULT_ROOM` when the segment is empty);
- delegates the same Request object to that Durable Object stub;
- otherwise returns the existing informational response.

`server/wrangler.jsonc` still uses `src/index.ts` as `main`, binds `MATCH_ROOM` to the `MatchRoom` class and declares SQLite Durable Object migration tag `v1`. The deploy workflow is separate from multiplayer branch validation.

## 11. Historical documentation-batch boundary

The earlier documentation batches described the pre-refactor monolith and are historical. The separate three-stage source refactor is now implemented: pure declarations are in focused protocol/validator/helper modules, the Durable Object uses the single shared-instance inheritance chain under `server/src/match-room/`, and the default Worker router is in `server/src/worker.ts`. The root `server/src/index.ts` remains the configured Worker entry and compatibility facade. The preservation audit and current ownership map below supersede any pre-extraction source-layout wording.


## 1.2 MatchRoom responsibility modules — Stage 2

The Durable Object class is split into an internal inheritance chain. Only `server/src/match-room/index.ts` defines and exports the final `MatchRoom` class; the root `server/src/index.ts` re-exports the class for Wrangler's existing `class_name: MatchRoom` binding and re-exports the default Worker fetch handler from `server/src/worker.ts`.

| Module | Responsibility | Preservation notes |
|---|---|---|
| `match-room/base.ts` | Shared room state and SQL handle; WebSocket close and broadcast primitives | Keeps the same mutable fields on one shared instance; no duplicated room state |
| `match-room/persistence.ts` | Claimed-item migration, DB initialization/schema setup and fallback level generation | SQL statements, table names, migration sequence and initialization order are retained |
| `match-room/combat.ts` | Pending combat reservation/cleanup, attacker reconciliation, geometry/LOS and FOV broadcast | Lock keys, 15-second stale reservation rule, target checks and FOV filtering retained |
| `match-room/snapshots.ts` | Current snapshot, transition finalization and match-end checks | Snapshot payload, sequence ordering and transition events retained |
| `match-room/actions.ts` | RECONNECT, LEVEL_DATA, LEVEL_READY and ACTION request handlers | Original branch bodies are moved intact; ACTION remains one ordered handler to preserve shared state mutations |
| `match-room/messages.ts` | WebSocket message admission/dispatch | Keeps the original outer parse/error boundary and awaits extracted handlers |
| `match-room/index.ts` | Single exported Durable Object class, constructor, alarm and per-room HTTP fetch | Class name remains `MatchRoom`; it extends internal layers and initializes the same database |

The only intended source changes are method relocation, changing internal `private` methods to `protected` where derived layers must call them, and replacing the monolithic message handler's four large branches with awaited handler calls. Message types, payload JSON, SQL mutations, request replay semantics, event/sequence behavior and Durable Object state ownership are not intentionally changed.

The root Worker entry and `wrangler.jsonc` main/binding remain stable. Stage 3 moved the unchanged default request handler into `server/src/worker.ts`, added entrypoint integration regressions and completed declaration-by-declaration parity checks.


## 1.3 Stage 2 exact-HEAD verification

The final Stage 2 source SHA `237577f1e8c68a3f052b36fcac64cd7efc07918d` passed [GitHub Actions run 42483052104](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/42483052104):

| Job | Result |
|---|---|
| Backend TypeScript build and full tests | Success |
| Android JVM tests and debug APK compile | Success |

The 20 relocated MatchRoom method bodies and the four large WebSocket branch bodies were checked against the original Stage 2 parent source. The Worker default fetch body is retained. No Java sources, `protocol/schema.json`, `server/wrangler.jsonc`, SQLite schema or migration configuration were changed. This CI result is not a deployed Durable Object smoke test.

## 1.4 Stage 3 Worker integration and parity audit

- The original default Worker fetch implementation was relocated intact to `server/src/worker.ts`; the root `server/src/index.ts` remains the Wrangler `main` and re-exports that default handler.
- `server/src/entrypoint.test.ts` verifies the root `MatchRoom` export, room-code routing through `MATCH_ROOM.idFromName/get`, forwarding the exact original Request, empty-code fallback to `DEFAULT_ROOM`, and the unchanged non-room information response.
- The 200 original top-level declarations before `MatchRoom` were reconciled against the 15 destination modules; normalized declaration-text comparison found 200/200 matches and no text differences. All 118 original validator/protocol/helper exports plus the named `MatchRoom` export remain available.
- The final class remains uniquely defined in `match-room/index.ts`. `wrangler.jsonc` still uses `src/index.ts`, binding `MATCH_ROOM`, class name `MatchRoom` and migration tag `v1`. No protocol/schema or Java source changes were needed.
- This is source and automated-test evidence only; it is not a live Worker deployment, Durable Object runtime smoke test or physical multiplayer test.


---

## 8. Phase 10-B WebSocket ingress admission

**Live implementation:** `server/src/match-room/messages.ts` delegates the outer envelope to `server/src/protocol/message-admission.ts::validateWorkerInboundEnvelope` before any request handler is called.

The Worker now distinguishes three message-type classes:

- Eight implemented client inputs: RECONNECT, LEVEL_DATA, LEVEL_READY, ACTION, READY, RESYNC, PING and CHAT.
- Seventeen known canonical names that are not client-to-Worker routes. This includes server output types and declared-but-unimplemented placeholders; the names are deliberately not labelled all "server-only".
- Unknown names outside the canonical Java/schema vocabulary.

Admission is fail-closed. It requires an authenticated WebSocket attachment with non-empty playerId/sessionToken, a text frame, a JSON object envelope, required `protocolVersion/messageType/payloadJson`, correct optional requestId/sequence/senderId types, exact protocol version 1.0.0, a known implemented inbound type and syntactically valid JSON inside payloadJson. The Worker overwrites senderId only after this check, using the accepted socket attachment.

| Rejection | Wire error code | State effect |
|---|---|---|
| Missing/invalid attachment | SESSION_REQUIRED | No request is dispatched |
| Binary frame | UNSUPPORTED_FRAME_TYPE | No request is dispatched |
| Invalid outer JSON | MALFORMED_MESSAGE_ENVELOPE | No request is dispatched |
| Non-object/missing/wrong-typed fields | INVALID_MESSAGE_ENVELOPE | No request is dispatched |
| Protocol mismatch | UNSUPPORTED_PROTOCOL_VERSION | No request is dispatched |
| Unknown message type | UNKNOWN_MESSAGE_TYPE | No request is dispatched |
| Known but non-inbound type | UNSUPPORTED_MESSAGE_TYPE | No request is dispatched |
| Invalid nested payload JSON | MALFORMED_MESSAGE_PAYLOAD | No request is dispatched |
| Unexpected handler exception | Existing handler exception message (unchanged) | Preserves the established transaction rollback/error contract; admission rejections use the stable codes above |

When a non-empty requestId was parsed safely, the rejection echoes it; each error includes the current room sequence. Sending an error to a closed WebSocket is best-effort and does not affect room state.

This is an envelope-level gate only. It does not replace domain validators, change who may publish a level or resolve combat, loosen native action admission, or introduce a new action. The existing `handleActionInTransaction` still starts with `actionValid = false` and `INVALID_ACTION`; all 23 canonical action names are checked against explicit Worker branch tokens by `server/scripts/validate-phase10-routing.mjs`.

### 8.1 Sequence and persistence remain unchanged

- Valid ACTIONs retain their existing transaction/deduplication/event sequence path: accepted actions persist `processed_actions` and `events`, increment sequence only after validation, return ACTION_ACCEPTED and broadcast the accepted event.
- LEVEL_DATA remains publisher/native-snapshot and action-bound mutation ingress; existing authority, stable identity, snapshot completeness, native mutation lock and action-specific validators remain authoritative.
- LEVEL_READY validates the per-player destination state and updates the transition-ready record; the existing room barrier still decides when the destination can be committed.
- READY, PING and CHAT retain their existing lightweight SQL/broadcast behavior; RESYNC and RECONNECT retain their current SNAPSHOT/EVENT_BATCH paths.

No replay or resync algorithm was modified by the admission gate or Phase 10-E. The Android envelope parser and fail-closed HeroAction producer mapping remain complete. Phase 10-E closed the client route migration and field-name inventory: MessageRouter now has 25 explicit decisions (PLAYER_JOINED/PLAYER_LEFT/READY/PING typed; CHAT explicitly non-routed without an Android chat surface), with no generic default forwarding to RemotePlayerActionReceiver. The schema includes the ACTION inner envelope and 23 action-specific field inventories; a static guard reconciles 361 Worker field names with 346 source-referenced in Java producer files and 15 Worker-only fields plus the 18 required native snapshot fields. This did not change any Worker message producer/handler, inbound route, validator rule, SQL persistence path, sequence behavior, event ordering or EVENT_BATCH replay/resync semantics. Phase 10 closeout SHA f2d79038d1e420461be7a1956471324de5c1ef74 passed exact-head CI 43618725089.


## Historical Phase 11-A — request replay and reconnect characterization (2026-11-14; superseded by Phase 11-B)

The current `processed_actions` replay key is `request_id`. `classifyRequestReplay(existing, playerId)` compares only the stored player ID. The same player receives the original `ACTION_ACCEPTED` sequence/result even when the incoming action and payload differ; a different player gets `REQUEST_ID_CONFLICT`. Phase 11-A adds a MatchRoom handler test for the changed-action/payload collision without changing the classifier or SQL schema.

`MatchRoomActions.handleReconnect` replays at most 50 events only for a non-current level publisher. It requires the ordered query's row count to equal the sequence gap; otherwise it falls back to a full snapshot. Phase 11-A adds exact 50/51 boundary and incomplete-retention tests. The threshold is current source policy, not a protocol constant.

RESYNC remains a full-SNAPSHOT response. Its payload includes stored event rows in addition to authoritative player/Mob/level state; it is not an EVENT_BATCH replay path. The new test pins that distinction. No Worker action validator, event insert, SQL schema or request-replay algorithm changed in Phase 11-A.

Phase 11-A test evidence: code/test SHA `1aa62a881dfef122256be253e2c96fd94eddcdea` passed exact-head CI [43641719063](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43641719063): Backend 10 files / 718 executions, Android JVM + Debug APK, Durable Object SQLite 3/3. This test-only slice did not change request replay classification, event insertion, SQL schema or recovery behavior.

## Phase 11-B — request fingerprinting and atomic ACTION transaction (2026-11-15)

At code/test SHA `2574489ff25e6f1fedc1e21718161bc5a7a1b230`, [exact-head CI 43731016036](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/43731016036) passed all three jobs.

- The processed_actions migration now idempotently adds request_fingerprint, authority_id and completion_fingerprint without discarding legacy receipts.
- requestPayloadFingerprint canonicalizes the accepted request payload before fingerprinting. The replay classifier distinguishes NEW, exact REPLAY and CONFLICT. Exact retry requires the same player and same action/payload identity; changed payload/action or cross-player requestId reuse returns REQUEST_ID_CONFLICT.
- Delegated combat completion is separately bound to the authority and completion fingerprint; it does not permit another player to reuse the original request identity.
- The ACTION entry point runs the covered mutation path inside state.storage.transactionSync. Persistent action state, related claims, the processed receipt, event row, sequence and world-time accounting participate in the same transaction. The in-memory checkpoint is restored on failure.
- WebSocket ACKs and room broadcasts are queued until the transaction commits; an exception before commit cannot leak an accepted response or event. If the runtime lacks transactionSync, the operation fails closed.
- Existing action-specific validators remain authoritative for pre-state, depth, ownership, stable target identity, native result and action cost. This closeout does not loosen validator rules or add support for a previously unsupported native action.

## Phase 12-B — Durable room rehydration and bounded event recovery (2026-11-16)

`MatchRoomBase.persistEventLogState()` now writes the room's monotonic `currentSequence` and `gameStatus` into `room_meta`, then compacts old `events` rows. The persistence constructor validates and restores `worldTime`, `gameMode`, `seed`, `depth`, and `gameStatus`. For legacy rooms whose `worldTime` row was never written because no ACTION had advanced the clock, it preserves the historical zero default; present values must be finite and nonnegative. For legacy databases without `currentSequence`, `MAX(events.sequence)` is a one-time backfill source; after retention begins the durable cursor key, not the retained event maximum, is authoritative. Invalid/missing critical metadata for an existing room fails closed instead of silently inventing seed/depth/mode defaults.

### Event retention is split between replay and proof evidence

- Keep the newest 200 events as the ordinary reconnect replay window.
- In a separate protected evidence window, keep up to 513 `CHAR_DAMAGED` events per sender after that sender's newest `HERO_BUFF_TICKED`, plus the sender's latest `HERO_BUFF_TICKED` and `PLAYER_DAMAGED` rows.
- The 513th LifeLink damage row is intentional: existing validation treats more than 512 matching events as too many and must continue to fail closed instead of seeing an artificially truncated proof set.
- Consequently, the table is bounded per sender but may contain more than 200 rows overall. The protected evidence rows are not all advertised as replay history; RECONNECT still replays only a complete contiguous range of at most 50 events and otherwise uses SNAPSHOT.

Persistence/retention is invoked after accepted ACTION events, committed native world-turn/mutation events, transition-abort events and MATCH_END records. MATCH_END also persists the terminal status. Legacy rooms without `gameStatus` derive `ENDED` from MATCH_END, `PLAYING` only from a complete native snapshot for the current depth, or `LOBBY` when no complete run snapshot exists.

### Missing-level recovery is fail-closed

`ensureLevelGenerated(depth)` may generate the deterministic fallback level only for a genuinely empty/new room. If the current `levels` row is missing while player/event/processed-action/snapshot/publisher/non-default room_meta/level-tile/transition/Mob or depth-scoped item/chest/reward-claim data remains, construction throws `ROOM_RECOVERY_INCOMPLETE`. This prevents replacement generation from erasing or silently bypassing saved player/loot/reward history.

### Verification and boundaries

The real Workers Durable Object SQLite integration file contains 14 passing tests. In addition to eviction/reconstruction, contiguous replay, full snapshot fallback, retention, legacy status recovery and missing-level refusal, the new Phase 12 tests force a late LEVEL_DATA write failure and prove full rollback/no ACK before a successful retry; upgrade a legacy database through schema versions 1–2 while preserving branchless item claims and an existing processed-action receipt; and revoke a disconnected publisher without electing or broadcasting from a missing native snapshot. The existing real SQLite publisher rebase, request receipt and authenticated-session regressions also pass.

Historical Phase 12 local checkpoint (2026-11-16, before the Phase 13 room-lifecycle continuation): TypeScript noEmit PASS; backend Vitest 5 files / 372 reported executions; real Durable Object SQLite 14/14; Android core JVM 132/132 (zero failures/errors/skips) and assembleDebug PASS. Phase 12 exact-head Actions run 43921670336 passed all three jobs on dec3c0b6c66beb9d3a742ae4f12f6fd2160d56a8. This historical checkpoint is superseded by the Phase 13 closeout evidence below.

Phase 12 includes versioned migrations 1–2, complete cross-table LEVEL_DATA transactionality and token-fenced native publisher loss/election/rebase. The accepted implementation adds no protocol/schema vocabulary: 25 message types and 23 action types remain unchanged. Production Worker deployment and physical two-device testing remain separate release gates.

## Phase 13 - Room lifecycle (2026-11-17; CLOSED for implementation and automated acceptance)

The lifecycle-v1 implementation is isolated in `server/src/match-room/lifecycle.ts`, composed above the existing MatchRoom message/action layers. It is opt-in through the Internet upgrade query `lifecycle=1`; a populated legacy room cannot be retrofitted in place. The existing 25-message / 23-action protocol vocabulary is unchanged; the admission classifier now explicitly routes 12 Worker-inbound message types.

### Durable room metadata

- `roomLifecycleVersion`: lifecycle contract version (`1`).
- `roomCreated`, `roomClosed`, `roomLifecycleState`: durable room creation/closure and LOBBY/PLAYING/CLOSED state.
- `roomOwnerId`, `roomCapacity`: lobby owner and mode-specific capacity.
- `roomMember:<playerId>`: durable member record and join order.
- `roomReady:<playerId>`: ready flag tied to the exact world seed and sequence the client acknowledged.
- `roomStartedAt`: start timestamp for an accepted MATCH_START.

Membership is independent of an authenticated WebSocket session. A session is not a room member until CREATE_ROOM or JOIN_ROOM commits. ACTION requires authenticated membership; while in LOBBY it is rejected with MATCH_NOT_STARTED. A room's capacity and minimum player count are validated server-side.

### Start and handoff invariants

MATCH_START is accepted only for the room owner who is also the active level publisher; all members must be connected and ready; each READY proof must match the current seed and sequence; the current-depth native level snapshot must be complete; publisher readiness must match its current term; and no floor transition may be pending. Start/cancel/leave mutations use `transactionSync` so a failed operation does not leave partially updated membership, ready state or owner metadata.

An owner explicitly leaving in LOBBY transfers owner and publisher authority to the earliest connected remaining member (falling back to the earliest durable member only when all remaining members are offline), and clears all remaining readiness proofs. An abrupt owner WebSocket loss with an eligible connected successor and persisted native snapshot now performs the same all-member READY-proof reset atomically with owner/publisher transfer; player ready flags and durable roomReady proofs are both reset before ROOM_STATE is broadcast. The final member leaving closes the room permanently. New and resumed members receive a typed roster and the authoritative snapshot when one exists. The first native snapshot may be published while still in LOBBY so every participant can synchronize before setting READY.

### Compatibility and verification boundary

Rooms without lifecycleVersion=1 retain the legacy path. The Android in-game lobby consumes the lifecycle-v1 ROOM_STATE roster and sends Ready/Unready, owner Start/readiness-reset and Leave requests; the Worker remains authoritative for membership, readiness, publisher and start/cancel transitions. Current local evidence: backend TypeScript build PASS; 10 Vitest files / 744 reported executions (372 unique TypeScript scenarios) PASS; real Durable Object SQLite 17/17 PASS; Android core JVM 141/141 PASS; forced full test assembleDebug PASS. The Android former-owner reconnect regression checks token rotation, stable identity, transferred ownership and fresh connected/offline roster restoration. Exact-head Actions run 1272 passed Backend, Android and Durable Object SQLite on fbf46ef15a1ec4554710a43894cfa4969c3176a7. Emulator UI/touch acceptance is deferred to Phases 20-21 by user direction.

## Phase 17-B — life-state and terminal persistence

Co-op action admission is life-state aware: only `ALIVE` members submit normal gameplay actions; `DEAD` is restricted to a validated native unblessed-Ankh `REVIVE`; `SPECTATOR` and `LEFT` cannot act. Life transitions use validated native Hero HP and Ankh counts. Pending or incoherent dead/spectator state blocks a floor transition and cannot be mistaken for an all-eliminated roster. Match completion persists the sequenced event, `gameStatus`, lifecycle state, and publisher revocation/term advance atomically.


## Phase 18-B - competitive life, respawn, scoring and disclosure (current-scope implementation closed; trusted map boundary deferred)

`competitive-life.ts` is the shared pure policy layer. Only a persisted `ALIVE` player with positive prior HP transitioning to zero HP is a new competitive death. The transition resolves to `RESPAWNING` in Deathmatch or `SPECTATOR` in PvP Arena. The old generic death increments remain separately gated to noncompetitive modes; PvP/Deathmatch score/death writes go through `recordCompetitiveDeath()` to avoid counting the same lethal result twice.

The current native result branches call that transition for delegated PvP defender and retaliation attacker states, delegated Mob retaliation, direct player-vs-player attacks, Mob-originated player damage and native timed/environmental player damage. Killer credit is attached only to validated player-vs-player combat; Mob/environment deaths do not fabricate a player killer. Kill/score/death rows remain in the durable `players` table. Deathmatch ends at ten kills; the score tiebreak is score descending, kills descending, deaths ascending and stable player ID. PvP last-player-standing and all-eliminated draw are resolved from the persisted roster.

Deathmatch respawn uses the existing `REVIVE` action and a private UUID grant stored under `room_meta.pendingRespawn:<playerId>`. The grant is bound to current depth and lethal event sequence. Only the matching recipient snapshot carries `ownRespawnId`. The server validates `RESPAWNING`/zero HP, native pre/post Hero state, full HP/HT, unchanged Ankh counters, current depth/sequence, a valid/free destination and the exact grant. The merge preserves trusted cooldown, inventory and run progression. The grant is conditionally deleted in the same `transactionSync` as the ALIVE Hero state and PLAYER_REVIVED event; rollback restores both grant and player state. Deathmatch respawn merges with `preserveCooldown`, `preserveInventory` and forced run-progress preservation, so a legacy prior state that lacks `runProgressBundle` cannot be populated from client input. The end-to-end REVIVE regression deliberately forges inventory/economy/quickslots/keys/knowledge/cooldown/run-progress and verifies the persisted row retains server values. This does not replace the unblessed-Ankh LostBackpack inventory transition.

`SPDLevelSnapshot` exports native `Level.viewDistance`. Competitive snapshots filter remote players, Mobs and dynamic entities by that circular radius + LOS; event fan-out validates known source/attacker/target/destination/collateral-Mob/heap positions and fails closed for malformed coordinates or missing recipient position. Hidden sequenced events are opaque skip rows; reconnect takes a recipient-filtered full snapshot rather than replaying old coordinates. Fan-out also verifies each socket's current durable `session_token`. Co-op snapshot delivery remains shared and unfiltered.

**Static-map limitation:** `tiles`, `transitions`, `visitedPositions`, `mappedPositions` and the native metadata bundle are still included in full. The current protected `WorldSnapshot` client contract requires a complete tile matrix and restores its terrain/collision arrays and exploration lists from those fields. Filtering them now would reject or corrupt native snapshot restoration. Therefore the present Phase 18-B FOV protects dynamic actors and event payload coordinates, but does not provide complete static-map fog-of-war.

**Latest local evidence at the 2026-11-24 worktree checkpoint:** backend build PASS; 481/481 Vitest PASS across 9 files plus protocol/schema/routing/payload guards; focused competitive/MatchRoom 130/130; actual Workers Durable Object SQLite 27/27. Real WebSocketPair coverage now includes three-client target locking, four-client simultaneous lethal PvP results with one MATCH_END, post-end LEVEL_DATA/LEVEL_READY rejection, actual authenticated REVIVE rollback/retry/replay/fresh-ID grant contention, and three-client publisher disconnect/handoff/reconnect with stale former-publisher rejection; the lethal and REVIVE races each passed three repeated targeted runs. Android Gradle `test :core:headlessTest assembleDebug --no-daemon --rerun-tasks` BUILD SUCCESSFUL (60/60 tasks; 261 Core JVM + 2 Native SPD Headless tests, 263 total/25 XML reports, no failures/errors/skips; Debug APK 35,268,168 bytes; SHA-256 `7143C1844E7748DD1491DEC2D5B527AD659D724DE0D15283F28924DF3DCFA443`). The new Headless suite proves original SPD floor generation and deterministic Mob/terrain setup locally; it is not a deployed trusted simulation service. `.github/workflows/multiplayer-ci.yml` now runs the Headless task. No exact-head CI, Worker live smoke, deployment or device test is claimed. Remaining gaps: residual producer-specific secondary-retaliation/self-death permutations; move native Level Publisher/simulation authority out of player clients to a trusted non-player SPD service before claiming static-map confidentiality, because the current participant-publisher model exposes the full level and shared seed. Physical-device execution remains Phase 23.
