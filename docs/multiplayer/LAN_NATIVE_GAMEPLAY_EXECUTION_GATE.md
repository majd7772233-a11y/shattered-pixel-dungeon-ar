# LAN Native Gameplay Execution Gate

**Checkpoint:** 2026-12-04 (Native MOVE actor-context audit complete; shared protocol/room guards intact; no action commit exists yet)
**Actor-aware trap activation commit:** 52c48936440b586bd140b4c42f2572993e74cc6f (local only)
**Door closure regression commit:** 3104ab89eeb2a336becf50e7b35b5ea5fc76a3f9 (local only)
**Door/Chasm documentation checkpoint:** 56b89858e3f8c18600d2417603a077a60b8f21ba (local only)
**Protocol enum/routing repair commit:** 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850 (local only)
**Batch 7 Native MOVE audit documentation:** 9c648c2f6b37adb8dfebf740ddbd72330d76369f (local only)
**Protocol enum/routing documentation:** e972469829b60a431454157737e999b7e7944629 (local only)
**Implementation slice commit:** a9be7bfa17d7bb6e26cb4959fe4114e709d07ca5 (local only)
**Implementation slice commit:** 8655dd1782801abaee8aacc47fdb1962c97d5581 (local only)
**Branch:** `multiplayer-framework-core-14118577486727081892`
**Status:** Batch 4 OPEN ? authenticated room transport and guest Native Hero bootstrap exist; authoritative guest gameplay execution does not. Keep the LAN gameplay-unavailable gate enabled.

## 1. Correct current integration state

The production host/lobby wiring is present; older Batch 3 notes that say there is no SetupScene callsite are historical and superseded by the current source:

- `scenes/MultiplayerSetupScene.startMultiplayerSession()` calls `MultiplayerManager.configureLocalLanHost(lan, playerId)` before `LANTransport.startServer(...)`. The host listener therefore exists before the TCP socket begins accepting peers.
- `MultiplayerManager.onConnected()` activates the prepared LAN host: it selects/pins the Native Dungeon seed, installs `LocalRoomAuthorityCommandPort`, and creates the room through the in-process authority.
- Guest Setup parses the out-of-band `LanRoomInvitation`, selects its endpoint, configures the one-use invitation ticket, then starts the LAN session.
- `windows/WndMultiplayerLobby` exposes the host-only ?copy LAN invite? action. It calls `createLocalLanHostInvitationTicket()`, packages the ticket with local host addresses/port, and copies the invitation to the clipboard.
- `LANLocalRoomAuthorityPeerListener` binds a host-generated socket connection ID to an authenticated `LocalRoomAuthority.Session`; it verifies HMAC-authenticated frames and sends recipient-bound signed deliveries. Worker-thread peer callbacks are dispatched to the game/render thread.
- `SPDNativeRoomAuthorityPort` is the production adapter for the implemented Native lobby/readiness/snapshot boundary. It is not a gameplay action executor.

Therefore, transport bootstrap, ticket sharing, authenticated guest membership, Native guest Hero bootstrap, and lobby UI are not the current missing seams. This is still not a playable LAN match.

## 2. Why an authenticated ACTION frame is not enough

The current SPD runtime exposes a single local-player execution context:

1. `Hero.act()` marks multiplayer tracking active only when `this == Dungeon.hero`.
2. The action dispatcher entry point and its validation/mutation helpers read `Dungeon.hero` directly rather than accepting the acting `Hero` as an argument.
3. `RemoteHero.act()` intentionally overrides the base implementation and only spends `TICK`; it does not invoke Native `HeroAction` execution.
4. Calling the base `Hero.act()` for a `RemoteHero` is not a safe shortcut. It would still enter global dungeon observation, UI/indicator and action-dispatch paths; the dispatcher would validate against the host's `Dungeon.hero`, and the base action path is not designed as an independent second player context.
5. `LocalRoomAuthority.NativeRoomAuthorityPort` currently has lifecycle/readiness/snapshot/leave/publisher methods but no Native guest-action commit method. No production method accepts a guest intent, executes the actual SPD rule, and returns the committed world transition.

A guest-supplied `heroStateJson`, `from`/`to`, action cost, item bundle, or event list cannot substitute for that missing execution. Those values are claims from an untrusted client. The authenticated HMAC proves which session sent a request; it does not make the requested gameplay outcome authoritative.

Do not temporarily overwrite `Dungeon.hero` with a `RemoteHero` as a shortcut. That global is consumed by combat, action validation, observations, UI state, item/economy hooks and other Native code. The full call graph must be made actor-scoped and tested before any such execution is considered.

### 2.1 First actor-context extraction: floor-cell trap/plant effects (2026-12-04; partial)

A narrow prerequisite has been implemented in Level.occupyCell(Char):

- When the occupant is a Hero (including a verified RemoteHero), occupyCell passes that exact Hero into a private pressCell(cell, hard, activatingHero) overload.
- Trap/plant delay logic resolves Swiftthistle.TimeBubble and TimekeepersHourglass.timeFreeze from activatingHero, not unconditionally from Dungeon.hero.
- The existing private two-argument route delegates with Dungeon.hero, so public pressCell(int) and non-Hero occupants preserve their prior local-Hero behavior.
- The trap path interrupts the local Hero only when the activating actor is that same local Dungeon.hero. A remote actor cannot clear the host's current action, reset its key-hold state or clear its resting flag through Hero.interrupt().
- NativeCombatRuntimeIntegrationTest.remoteHeroTrapPressUsesItsOwnTimeBubbleInsteadOfTheHosts covers host/remote TimeBubble ownership and local-Hero non-interruption; nonHeroCellPressRetainsTheLocalHeroTimeBubbleBehavior protects the existing Mob behavior.

This does not establish a general actor-scoped Native executor. The direct global reads in Hero.act() and MultiplayerActionDispatcher remain. Level.occupyCell still has other actor-sensitive paths (including chasm/fall handling and the level-specific occupancy overrides), and Level subclasses have their own occupancy overrides. Door/terrain side effects, pathing, movement cost, scheduler/Mob turns, action rollback and world-event production have not been made actor-scoped by this slice. In particular, a RemoteHero entering a pit does not yet have a fully supported Native fall/transition path. Do not treat this as MOVE support.

Current source verification for this foundation: full Core 394/394 across 44 JUnit XML reports, zero failures/errors/skips; Android Debug APK assembly PASS. APK size 37,176,833 bytes, SHA-256 02CBECEAA2EBECF0EDA207B21A1DF154B348E91502D2BD04E51B40EEE611DF53; v1/v2 signatures verified. No emulator/ADB, Wi-Fi, physical-device or two-device validation was performed.

### 2.2 Second actor-context extraction: Rejuvenating Steps (2026-12-04; partial)

The base Level.occupyCell(Char) Rejuvenating Steps branch now binds its player-specific work to
the actual occupying Hero:

- Talent admission checks occupyingHero.hasTalent(REJUVENATING_STEPS); it no longer requires
  ch == Dungeon.hero.
- Furrow counter gain (3 - pointsInTalent) and cooldown duration (15 - 5 * pointsInTalent)
  use that same Hero.
- Talent.RejuvenatingStepsCooldown.iconFadePercent() resolves the Hero owning the Buff through
  target, not the process-local Dungeon.hero.
- Native HighGrass.trample() remains untouched and determines the final Huntress/Warrior terrain.
  The shared Regeneration.regenOn() check remains tied to the shared floor lock; it was not
  converted into per-player state.
- Public direct pressCell(int) and non-Hero cell occupants retain the existing local-Hero fallback.

NativeCombatRuntimeIntegrationTest.remoteHeroRejuvenatingStepsUsesItsOwnTalentPointsAndCooldown
checks a two-point Remote Huntress, native furrow counter, five-turn cooldown, owner-specific icon
fade and Buff isolation from the host. remoteHeroCannotBorrowLocalRejuvenatingStepsTalent proves
a RemoteHero cannot borrow a host-only talent, while the local Hero continues to use its own talent.
The headless fixture initializes a Noosa Game singleton with no active Scene and restores prior
Game/platform globals after the test class. A cursed Native Sandals of Nature Naturalism Buff
disables random grass loot in these two tests so the original HighGrass.trample() path can run
without attempting a visual ItemSprite drop; the gameplay path itself is not mocked.

Current verification: full Core 396/396 across 44 JUnit XML reports, zero failures/errors/skips;
Android Debug APK assembly PASS. APK size 37176619 bytes, SHA-256 86C591DE5E78B4716AC5997BEE4416D94324CCECA1D2B0BC0DBADC09897DD464; v1/v2 signatures
verified. Isolated LanHostAnnouncerTest passed after a one-off timing failure during an earlier
full-suite attempt. No device/emulator/ADB/Wi-Fi/two-peer validation was performed.

This remains a floor-cell effect extraction, not a movement executor. Chasm/fall and Level-specific
boss occupancy/transition paths still lack actor-scoped authority. Hero.act() and
MultiplayerActionDispatcher remain bound to Dungeon.hero; there is no Native action commit,
rollback transaction or EVENT_BATCH producer. Do not treat the slice as MOVE support or open LAN
Start.

### 2.3 Delayed pitfall victim type guard (2026-12-04; fail-closed, not remote fall support)

Implementation/test commit: 6b52fb663461bdd7b4626757fe4d9f8f4a61a108 (local only; not pushed).
Permanent documentation checkpoint: 5828a900502afba90382a82392c6510148aa5217 (local only).

PitfallTrap.DelayedPit previously treated every non-Dungeon.hero victim as a Mob and cast it to
Mob before calling Chasm.mobFall(). This is invalid for RemoteHero, which extends Hero rather than
Mob, and could throw ClassCastException when a delayed pitfall affected a remote player replica.

The delayed-pitfall path now delegates victim classification to
PitfallTrap.DelayedPit.handleDelayedPitVictim(Char):

- The exact local Dungeon.hero returns the existing hero-fall flag, so DelayedPit still processes
  the local player last and calls Chasm.heroFall() through the unchanged Native sequence.
- Actual Mob instances still call the original Chasm.mobFall((Mob) ch) path.
- A non-local Hero/RemoteHero is neither cast to Mob nor passed to Chasm.heroFall(). It remains on
  its current floor cell until a separate actor-scoped floor-transition transaction exists.
- No Dungeon.hero swapping, no InterlevelScene reuse for a remote actor, and no new fall claim were
  introduced.

PitfallTrapTest covers remote-Hero type safety and no host transition, local-Hero fall-flag
preservation, and unchanged Native Mob Chasm death. Full verification for this slice:
45 JUnit XML reports / 399 Core tests / 0 failures / 0 errors / 0 skipped; PitfallTrapTest 3/3.
Android Debug APK: 37176931 bytes, SHA-256 99F0EBF112823FB58333E33EA3AD1B78EBFB48B13E69E1C3D348B7AB1CE53F2A; v1/v2 signatures verified.

This is only a type-safety/crash guard. Chasm.heroFall(), Chasm.heroLand() and InterlevelScene FALL
still operate on Dungeon.hero. Level.occupyCell chasm handling and pitfall-induced remote floor
transition remain unsupported. Do not interpret this as remote fall support or MOVE support; keep
raw ACTION rejected and LAN Start disabled.

### 2.4 Boss-level occupancy guard audit (2026-12-04; host-only entry remains intentional)

The source audit enumerated every Level subclass occupyCell(Char) override. It found five:

| Override | Entry-side condition | Actor/global effects behind the condition |
|---|---|---|
| CavesBossLevel | ch == Dungeon.hero, plus pylon/gate checks | seal() closes the entrance, relocates an entrance occupant, creates DM300 and changes shared scene/music/statistics state. |
| CityBossLevel | ch == Dungeon.hero, plus door-position checks | seal() restores allies relative to Dungeon.hero.pos, creates Dwarf King and beckons it toward the local Hero. |
| HallsBossLevel | ch == Dungeon.hero, plus entrance/exit/distance checks | seal() creates Yog and may displace a Char occupying the boss spawn cell as a shared-world operation. |
| PrisonBossLevel | ch == Dungeon.hero before START/FIGHT_PAUSE progression checks | progress() interrupts/repositions the local Hero, moves the camera and mutates the Tengu encounter, level geometry, allies, statistics and music. Its two occupancy call sites are behind this guard. |
| PrisonLevel | ch == Dungeon.hero | Wandmaker quest-music transition is updated only for the process-local Hero. |

No source change was justified: these guards already prevent a RemoteHero from directly triggering the host boss encounter or the prison quest-music branch. Do not replace exact identity with ch instanceof Hero. In particular, CityBossLevel.seal() and PrisonBossLevel.progress() contain explicit Dungeon.hero assumptions and are unsafe to call as remote-actor entry points.

All five overrides still call super.occupyCell(ch), so ordinary cell effects continue through the base occupancy pipeline. That pipeline has actor context for selected Hero-owned talent and delay effects, but it is not a complete actor-scoped movement/authority transaction; chasm/fall remains fail-closed for RemoteHero, and shared map/trap/door effects still require authority/event handling.

This was a source/callsite audit only. No dedicated boss-level runtime test or generated-encounter test was added, and no build/device/CI result is claimed for this documentation-only audit. Existing NativeCombatRuntimeIntegrationTest coverage for base occupancy must not be presented as boss-level acceptance.

Before Native MOVE can be enabled, future work must preserve the current local-Hero behavior while introducing an explicit host-authoritative shared-world event/transaction for any boss encounter, geometry, spawn displacement, statistics, scene or music effects. Raw ACTION and LAN Start remain gated.

### 2.5 Actor-aware floor-cell trap activation (2026-12-04; partial, not Native MOVE)

The cell-entry path used to preserve Hero identity for trap-delay admission but discard it at
Trap.trigger(). That made actor-sensitive trap implementations fall back to the process-local
Dungeon.hero, even when a RemoteHero had entered the trap cell.

The bounded extraction now carries actor identity through the trap activation boundary:

- Trap.trigger(Hero) accepts the Hero responsible for the cell press. The legacy no-argument
  trigger() continues to pass Dungeon.hero.
- The default activate(Hero) hook delegates to the existing abstract activate(). Traps that do
  not explicitly opt into actor-owned behavior therefore retain their old Native activation path.
- Level.occupyCell(Char) sends its already-resolved activatingHero to trap.trigger(...).
  Public Level.pressCell(int) and its local-Hero fallback remain unchanged.
- CursingTrap curses the Hero that occupied the trigger cell; GuardianTrap beckons spawned
  Guardians toward that Hero; and PitfallTrap attaches DelayedPit to that Hero.
- GeyserTrap now selects its Hero-safe knockback direction for any Hero, including RemoteHero.
  GrimTrap applies the Native 90%-HT damage cap to any Hero, while its death/badge/run-ending
  branch remains restricted to exact Dungeon.hero.
- The TimeFreeze and TimeBubble delayed-press callbacks pass their owning Buff.target to
  Trap.trigger(Hero) directly. They do not route through Level.pressCell() again: that would
  re-enter the delay admission path and could defer the same trap a second time.
- Other trap implementations inherit the default actor hook and have not been silently converted
  to guest behavior. In particular, DisarmingTrap still depends on process-global quickslot
  state; WarpingTrap still checks Dungeon.hero and clears shared exploration maps; projectile,
  rockfall and explosive traps retain local-Hero-only game-over/badge handling where required.

Regression coverage:
NativeCombatRuntimeIntegrationTest.remoteHeroCellEntryPassesItsIdentityToTrapActivation
proves the exact RemoteHero reaches the trap; legacyDirectCellPressKeepsTheLocalHeroTrapContext
preserves the original public press behavior; and
PitfallTrapTest.pitfallDelayIsOwnedByTheHeroThatTriggeredTheTrap proves delayed pit ownership.
Full Core passes: 45 JUnit XML reports / 402 tests / 0 failures / 0 errors / 0 skipped.
NativeCombatRuntimeIntegrationTest has 99 tests and PitfallTrapTest has 4.

Android Debug build passes (:android:assembleDebug, 46 tasks: 7 executed, 39 up-to-date).
APK: 37,177,136 bytes; SHA-256
4F8CB84DDB7805AE8C257E6099A1BE6697C2A83BE59415450F1BDA40108CB355.
apksigner v1/v2 verification passes; Debug certificate SHA-256 remains
5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
No repository local.properties was created.

This remains a narrow activation-context extraction, not a complete actor-scoped movement transaction.
Door opening/closing, shared terrain/trap mutations, process-global inventory/exploration state,
Chasm transitions and boss encounter effects remain world/host operations. The earlier delayed-pit
type guard still leaves a RemoteHero on the current floor: Chasm.heroFall(), heroLand() and
InterlevelScene remain local-Dungeon.hero-bound. Do not temporarily swap Dungeon.hero.

Hero.act() and MultiplayerActionDispatcher remain singleton-bound. There is no actor-scoped
Native MOVE transaction, rollback or production EVENT_BATCH producer. Keep raw ACTION rejected
and LAN Start/gameplay disabled. No emulator/ADB install, physical device, two-peer LAN or exact-head
CI test was run.

### 2.6 Shared Door terrain and Chasm floor transitions (2026-12-04; source audit + validator regression; no individual remote fall)

Door open/close is a shared map mutation. Native Door.enter changes a cell from DOOR (5) to
OPEN_DOOR (6); Door.leave changes it back only when there is no heap and no other character
remaining on the cell. These methods write Level terrain and update the shared map; they are not
per-player visual effects.

The authoritative movement snapshot carries the complete tile list. Server isValidNativeWorldMutation
allows only the Native door transition at its expected location:
- MOVE target: DOOR (5) to OPEN_DOOR (6);
- MOVE source: OPEN_DOOR (6) to DOOR (5).

The validator also checks resulting passable/solid/pit/LOS/flammable/secret/avoid/water flags
against the native Terrain table. Unrelated tile edits are rejected. The new regression accepts
the close-on-departure source-tile transition alongside the existing open-on-arrival and
remote-terrain-rejection cases.

MessageRouter remote PLAYER_MOVED handling updates RemoteHero position/sprite directly; it does
not execute Char.move or Level.occupyCell again. It therefore does not produce a second local
Door.enter/leave side effect. The publisher's accepted full world snapshot carries the authoritative
terrain change to every peer.

Chasm FALL is a shared room floor transition, not independent RemoteHero movement. The server
validates the authenticated player intent against trusted player position and level snapshot,
requires a connected publisher and no existing pending transition, and records the initiator in
LEVEL_TRANSITION. Every receiver moves its own local Dungeon.hero to the initiator source cell
and calls heroFallFromNetwork. The destination snapshot must provide a safe landing. The server
waits for every connected living participant's compatible transition readiness before committing
depth and player states together.

This group transition does not create per-actor falling support:
- Chasm.heroJump uses static confirmation/position state and a local render-thread prompt.
- Chasm.heroFall/heroLand and InterlevelScene still read Dungeon.hero.
- RemoteHero.act remains passive; Level.occupyCell does not route a remote pit occupant into
  Chasm.heroFall.
- PitfallTrap remote delayed Buff ownership does not independently transition that guest.

Regression results: Door open + Door close + native Chasm safe landing = 3/3 focused tests.
Full direct server Vitest: 11 files / 509 tests / 0 failures.
The first validation attempt in this audit exposed six MessageType values missing from protocol/schema.json.
Batch 6 added the five ROOM_AUTH_* local transport frames and HERO_SELECT to the canonical enum,
classified them as known non-inbound Worker messages (still rejected with correlated
UNSUPPORTED_MESSAGE_TYPE), and added explicit Android non-route decisions. They are not admitted
as Worker inbound gameplay traffic and are not routed to RemotePlayerActionReceiver.

After the repair:
- Phase 10 enum contract: 31 message types, 23 action types, protocol 1.0.0.
- Phase 10 routing contract: 12 Worker inbound types, 19 known non-inbound types, 23 explicit
  Worker ACTION branches, 31 explicit Android MessageType route decisions.
- npm test passes all static guards and 11 Vitest files / 509 tests / 0 failures.
- Core passes 45 JUnit XML reports / 402 tests / 0 failures / 0 errors / 0 skipped; the
  NativeCombatRuntimeIntegrationTest control-envelope regression passes within its 99 tests.
- Android Debug build passes (46 tasks; 5 executed, 41 up-to-date). APK 37,177,235 bytes,
  SHA-256 09CA4F4ED3B51147419E020E67BCC878990BA2E2B97C833CB7701579C3524A08; apksigner v1/v2 true.
  Debug certificate SHA-256 remains 5273123e52c6e77ea662ea1ca5fad3c3f417dbc5d23495e53728190d3e10c8f1.
  No repository local.properties was created.

No Door or Chasm source changes were needed. Do not add a Hero parameter to Door.enter/leave or
pretend a shared group FALL is a RemoteHero-specific fall. The Native MOVE gate, raw ACTION
rejection and LAN Start/gameplay disable remain in force. No emulator/ADB, physical-device,
two-peer LAN or exact-head CI test was run.

### 2.7 Native MOVE transaction output contract scaffold (2026-12-04; no executor)

Batch 8 implementation/test/docs commit: d021e53eb1471fb61e1170d4aef3ffd9d833449f (local only). It introduces a typed contract for the first narrow local-room Native MOVE result, without admitting gameplay commands:

- NativeMoveTransaction.Request pins the authenticated player and request ID to the expected Native seed, sequence, depth, branch, publisher ID/term and from/to cells.
- NativeMoveTransaction.Commit accepts only a complete post-action snapshot with the same seed/depth/branch/publisher/term, publisher ready, no pending transition and sequence exactly expectedSequence + 1.
- The accepted receipt must be a SERVER ACTION_ACCEPTED correlated to the same request ID and sequence. Its result and the one-row SERVER EVENT_BATCH must both describe the same PLAYER_MOVED player/fromPos/pos. Multi-event and non-MOVE batches are rejected by this first narrow contract.
- NativeRoomAuthorityPort.commitMove(Request) currently has a default null implementation. SPDNativeRoomAuthorityPort does not override it. No authority handler invokes it, and RoomAuthorityProtocol still excludes ACTION, LEVEL_DATA and LEVEL_READY.
- NativeMoveTransactionTest validates a synthetic well-formed envelope and its rejection boundaries, plus the null default. This does not prove that a native move occurred or that any result was produced from the live dungeon.

Do not infer rollback safety from Commit validation. Before a production override exists, it must bind the authenticated session to a verified RemoteHero on the render thread, validate world identity and actor position, execute real SPD movement with actor-owned FOV, fence unsupported occupancy/effects before mutation, capture and restore every changed Native object on failure, and construct the event/result only after success. It must also deliver the request receipt and event batch to the correct room recipients. Until those steps are integrated and tested, raw ACTION and LAN Start/gameplay remain disabled.


### 2.8 Actor-owned RemoteHero FOV and fail-closed MOVE preflight (2026-12-04; no execution)

Batch 9 implementation/test/docs commit: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 (local only). It introduces two Native preconditions without enabling gameplay:

- RemoteHero.refreshNativeFieldOfView() recalculates the remote actor's own Char.fieldOfView array through Level.updateFieldOfView(this, fieldOfView). It does not alias Level.heroFOV, call Hero.act(), invoke Dungeon.observe() or mutate discovery/UI state. It must be invoked on the game/render thread after the caller verifies that this RemoteHero is authenticated and bound to the active level.
- EyeOfNewt.visionRangeMultiplier(Hero) resolves the trinket from the supplied Hero's belongings. Level.updateFieldOfView passes the Hero being evaluated, preventing a RemoteHero from borrowing the host's Eye of Newt range.
- NativeMoveStepPreflight is read-only. It allows only one adjacent visible EMPTY/EMPTY_SP step from a registered, live, unrooted and unparalyzed RemoteHero whose source is also plain floor. The target must be passable, non-avoid, non-solid and non-pit, with no other Char, trap, plant, heap or active Blob effect. The FOV calculation uses a request-local buffer and leaves RemoteHero.fieldOfView untouched. Anything else is rejected before a movement caller can mutate the world.
- The focused selection passes 5/5; the full NativeCombatRuntimeIntegrationTest class passes 104/104 with zero failures/errors/skips (see TEST_MATRIX.md).

This is not movement execution. NativeMoveStepPreflight never calls Char.move(), Level.occupyCell() or Hero.getCloser(); it does not spend Actor scheduler time, capture/restore a mutation journal, advance world sequence, create PLAYER_MOVED/EVENT_BATCH or deliver a room message. No production port or authority handler invokes it yet.

Remaining FOV boundaries: Level's MindVision/heroMindFov handling is still exact-local-Dungeon.hero-only. Item.buffedLvl retains its existing Dungeon.hero-based Degrade check, so the new EyeOfNewt owner lookup is not a claim that every item/buff modifier has been actor-scoped. Do not infer full vision parity or enable guest pathfinding from this prerequisite.

Keep RemoteHero.act() passive, raw ACTION rejected and LAN Start/gameplay disabled. Before any movement execution, implement Native scheduler timing, actor-scoped movement/occupancy effects, complete rollback, event/sequence commit and recipient-bound delivery to every peer.

### 2.9 Native MOVE actor movement-modifier preflight fence (2026-12-05; no execution)

Batch 10 tightens the read-only admission decision. A plain-floor destination alone is not enough: the existing Native Hero movement path has actor-state effects that the first transaction journal does not capture.

- Vertigo is rejected as ACTOR_VERTIGO_ACTIVE: the legacy Char.move() branch can replace the requested adjacent destination with a random neighbor.
- GreaterHaste is rejected as ACTOR_GREATER_HASTE_ACTIVE: Hero.getCloser() consumes one charge through spendMove().
- HeroSubClass.FREERUNNER is rejected as ACTOR_FREERUNNER_MOVEMENT_EFFECT: Hero.getCloser() creates/updates the Hero's Momentum buff.
- The new integration test checks all three explicit rejections, removes the modifiers, then verifies that the otherwise-valid plain-floor step returns NONE.

Verification: focused preflight/FOV selection 6/6; the full NativeCombatRuntimeIntegrationTest class 105/105; zero failures, errors or skipped tests. Exact commands are in TEST_MATRIX.md.

These are preflight-only fences, not implemented Native movement semantics. No journal, actor cooldown update, cell occupancy, Sprite movement, event creation, sequence advance or room delivery is performed. ACTION remains excluded; keep RemoteHero.act() passive and LAN Start/gameplay disabled until rollback and the full event/delivery transaction are proven.
## 3. Existing EVENT_BATCH consumer contract

`MessageRouter.handleEventBatchMessage()` already provides the client-side ordered application boundary:

- payload must be an array of at most 128 rows;
- every row has a safe positive integer sequence;
- duplicate sequence rows are tolerated only when byte-equivalent after JSON normalization;
- new rows must form the complete contiguous range beginning at `lastAppliedSequence + 1`;
- the envelope sequence must match the highest new row / batch tail;
- supported event types and event-specific action payloads are validated before application;
- each state-changing event is applied against a captured `WorldSnapshot` rollback baseline;
- the applied-world watermark and manager sequence are committed only after successful Native reconciliation;
- invalid, conflicting, missing or out-of-order rows request resynchronization rather than advancing sequence;
- `EVENT_SKIPPED` may consume a valid sequence without changing world state.

The consumer understands event families such as `PLAYER_MOVED`, `PLAYER_ATTACKED`, `PLAYER_DAMAGED`, `MOB_MOVED`, `MOB_ATTACKED`, `CHAR_DAMAGED`, `CHAR_DIED`, `PLAYER_REVIVED`, `HERO_BUFF_TICKED`, `NATIVE_WORLD_MUTATION`, `ITEM_PICKED_UP`, `CHEST_OPENED`, `LEVEL_TRANSITION`, `LEVEL_TRANSITION_ABORTED`, `MATCH_END` and `PLAYER_LEFT`.

That is a consumer, not a producer. The local LAN authority currently rejects client `ACTION`, `LEVEL_DATA`, `LEVEL_READY`, `RESYNC`, `RECONNECT` and `COMBAT_REQUEST`, and rejects client-forged `EVENT_BATCH`, `SNAPSHOT`, `ACTION_ACCEPTED` and publisher-change messages. Preserve this boundary until a real Native transaction produces those outputs.

## 4. Required architecture before accepting a guest action

### 4.1 Actor-scoped Native execution

Introduce a narrowly scoped execution context that identifies the authenticated room member and its already-bootstrapped `RemoteHero`, while retaining the one shared Native Dungeon/Level as the world. The executor must not resolve the acting player through `Dungeon.hero` implicitly.

The first implementation should support one minimal Native action family only (movement is the candidate), and should execute the existing SPD rules rather than duplicating pathing, collision, traps, doors, plants, wells, speed, rooted/paralysis, cooldown or Mob AI rules in a second simulator. If the Native code cannot execute that action with a per-actor context, stop and extract the relevant engine routine into an actor-scoped API; do not emulate it in the multiplayer layer.

### 4.2 Request contract and preconditions

The authenticated command should contain only intent and concurrency preconditions, such as:

- protocol version and unique request ID;
- expected room seed and current world sequence;
- a whitelisted Native action type;
- minimal typed intent (for example destination cell for MOVE).

The server binds player ID to the authenticated session. It resolves the `RemoteHero`, class, inventory and current state from its own room roster/Native world. It must ignore or reject client-supplied post-action Hero state, world deltas, event rows, cooldown/action-cost claims and item results.

Require: connected member, verified Native bootstrap, alive Hero, matching seed/sequence, active supported mode, no transition/level lock, one outstanding action per player, and request-ID idempotency. A request against a stale world sequence must return a direct resync/rejection without Native mutation.

### 4.3 Atomic Native commit and event production

A production `NativeRoomAuthorityPort` action-commit method must:

1. capture a complete rollback baseline for the authoritative Native world and acting RemoteHero;
2. validate intent against current server-side Native state;
3. execute the real SPD action and all native side effects on the game thread;
4. capture the resulting Hero, inventory, Buff, Mob, heap, terrain, transition, cooldown and world state affected by that action;
5. create server-authored event rows with contiguous sequence numbers starting at the previous sequence + 1;
6. ensure the batch envelope sequence equals the final event sequence and that every event carries stable player/item/mob identifiers needed by clients;
7. roll back the complete Native baseline if any validation, effect capture, event construction or commit step fails;
8. commit request receipt, new world sequence, Native world state and event batch as one logical transaction.

The authority then sends a correlated `ACTION_ACCEPTED` only to the requesting member and recipient-bound ordered `EVENT_BATCH` deliveries to every connected room member, including the local host. No null-recipient transport broadcast is permitted. Exact retries replay the original receipt without re-executing the Native action or re-broadcasting a second event batch.

### 4.4 Client reconciliation and recovery

Every peer, including the host-local view, must apply the same authoritative event stream. The existing `MessageRouter` rollback/sequence contract is the target; do not add a second EVENT_BATCH path through `RemotePlayerActionReceiver`. If an action produces a Native side effect that cannot be represented by a supported event, return a committed full snapshot or fail/roll back the action. Never advance the sequence without a representable commit.

### 4.5 Acceptance before enabling Start

Minimum automated coverage before the UI gate may change:

- authentic guest can submit only the whitelisted typed intent; raw/forged ACTION, LEVEL_DATA, EVENT_BATCH and SNAPSHOT remain rejected;
- identity is bound to the authenticated player and the bootstrapped RemoteHero, not HELLO or client JSON;
- valid movement obeys Native pathing, collision, speed, rooted/paralysis, doors/traps/plants and Mob scheduling;
- invalid/stale target, sequence mismatch, disconnected/dead/unverified player, unsupported action and replay leave the Native world unchanged;
- exact retry is idempotent and conflicting request-ID reuse is rejected;
- host and all guests apply each committed event exactly once, in contiguous order;
- snapshot fallback restores the same world after a deliberately unsupported event effect;
- rollback restores Hero/RemoteHero, Mobs, items, heaps, Buffs, Actor scheduler and sequence if event construction fails;
- publisher loss/rebase, guest leave and match-end remain fail-closed until their Native transactions are implemented.

Only after these tests, the existing in-game UI may expose Ready/Start for the specifically implemented action/mode scope. A successful socket, lobby or Hero bootstrap is not gameplay acceptance.

### 4.6 Batch 7 source audit - current Native MOVE boundary (2026-12-04; no implementation)

This section records a source/callsite audit against source implementation baseline
1d66d015f4e4c0592bd0449ea2f8bb2752fb5850. It made no Java or Worker source changes.

#### Existing movement code is a publisher path, not a remote executor

- Hero.act only captures a multiplayer movement baseline when the acting object is exactly Dungeon.hero. It runs the native action first, then calls MultiplayerActionDispatcher.onNativeMovementStep if that local Hero changed cells.
- onNativeMovementStep reads Dungeon.hero again, creates a MOVE action envelope, then asks MultiplayerManager to publish a full native LEVEL_DATA snapshot marked with the same action request ID. This preserves the already-executed local player's action for the Internet legacy publisher flow.
- publishNativeWorldMutation is guarded by canSendLegacyGameplayTransportMessage(). LAN and Bluetooth are intentionally outside that legacy ACTION/LEVEL_DATA stream.
- RemoteHero.act is a deliberate passive override: it spends a tick and returns without calling Hero.act. There is no existing host-side movement executor for a guest replica.

#### Native movement routine has actor-aware pieces, but not a complete safe entry point

- Hero.actMove and Hero.getCloser are private. getCloser uses the supplied Hero instance for path position, movement buffs, speed, and Dungeon.findPath(this,...). The successful step then runs sprite movement, Char.move, native cooldown spending and search(false).
- Hero.act normally points fieldOfView at Dungeon.level.heroFOV. RemoteHero never runs that initialization. getCloser path selection and search(false) both rely on an actor FOV array; search(false) can also reveal secrets and mutate shared mapped/discovered state. A future actor-scoped entry point must initialize and own the RemoteHero FOV explicitly, not borrow or overwrite the local Hero's FOV.
- The pit branch is not actor-safe: it uses static Chasm.jumpConfirmed/heroPos, Chasm.heroJump checks Dungeon.hero.pos, and Chasm.heroFall always transitions Dungeon.hero. Level.occupyCell intentionally calls Chasm.heroFall only for the exact local Hero and does not provide an individual RemoteHero floor transition. A first MOVE executor must reject pit steps until a separate actor-scoped floor-transition transaction exists.
- Level.occupyCell passes the occupying Hero into trap.trigger(Hero), but every Hero causes a hard cell press. Only a subset of trap classes has been opted into actor-aware behavior; unsupported trap implementations still contain host assumptions. Plant.trigger itself reads Dungeon.hero for Nature's Aid, Earthroot's Warden branch uses Dungeon.hero, and Fadeleaf can initiate a shared InterlevelScene transition. HighGrass, secrets/search, terrain, drops and blobs can mutate shared world state. No generic call to getCloser/Char.move is safe without explicit side-effect admission and capture.

#### LAN authority currently has no ACTION commit seam

- RoomAuthorityProtocol.isClientCommand currently accepts only CREATE_ROOM, JOIN_ROOM, HERO_SELECT, READY, MATCH_START and LEAVE. ACTION, LEVEL_DATA and LEVEL_READY are excluded.
- LocalRoomAuthority.handle dispatches only those lifecycle commands; ACTION reaches UNSUPPORTED_ROOM_OPERATION. The regression authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames confirms legacy gameplay and forged authority output remain rejected.
- LocalRoomAuthority.NativeRoomAuthorityPort exposes world/readiness/snapshot/publisher/leave/disconnect methods, but no commitAction or Native movement method.
- LANLocalRoomAuthorityPeerListener unwraps the authenticated frame and invokes LocalRoomAuthority.handle on the render thread. Authentication is present; gameplay transaction execution is not.
- The existing MessageRouter EVENT_BATCH handler is a consumer with rollback/sequence checks. It does not create a Native commit or produce a batch for this local authority.

#### Decision

Do not make RemoteHero call Hero.act. Do not call getCloser on a RemoteHero without FOV and side-effect admission. Do not route an authenticated ACTION until a NativeRoomAuthorityPort commit method can:
1. bind the authenticated session to its already-verified RemoteHero and validate alive/mode/sequence/position on the render thread;
2. execute an actor-scoped Native MOVE step with an explicit per-actor FOV and fail-closed exclusions for unsupported pit/trap/plant/transition effects;
3. capture and restore the acting Hero plus complete affected Native world, scheduler, terrain, heaps, items, Buffs and sequence on any failure;
4. build contiguous server-authored movement/world events and a new sequence only after native execution succeeds;
5. return a correlated ACTION_ACCEPTED receipt and recipient-bound EVENT_BATCH deliveries to every connected player, including the host-local view, with idempotent exact retries.

No source patch was made because adding only an exposed Hero movement method would permit shared-world mutation without the missing transaction, rollback and event producer.

Current verification: LocalRoomAuthorityTest 19/19 (0 failures/errors/skips), including the explicit legacy gameplay rejection regression. This is guard verification only, not movement acceptance. Keep RemoteHero.act passive, RoomAuthorityProtocol's ACTION exclusion, the raw ACTION rejection and LAN Start/gameplay gate. No emulator/device/two-peer LAN or exact-head CI was run.
## 5. Current safe behavior ? keep it

- `MultiplayerActionDispatcher.shouldRejectUncommittedLocalLanAction(true)` remains true.
- `RemoteHero.act()` remains passive until an actor-scoped Native executor exists.
- `LocalRoomAuthority` continues rejecting legacy raw gameplay commands and client-forged authority output.
- `HeroSelectScene` / lobby gameplay-unavailable gating remains active; `WndMultiplayerLobby` exposes only invitation copy and disabled LAN Start.
- `EmbeddedMatchAuthority` is not a production fallback and must not be used to simulate gameplay.
- Physical LAN, Wi-Fi and two-device validation remains deferred to the planned device phase.

## 6. Evidence references

- `scenes/MultiplayerSetupScene.java`: production host/guest LAN setup callsites.
- `windows/WndMultiplayerLobby.java`: invitation copy and disabled LAN Start.
- `MultiplayerManager.java`: host activation, `LocalRoomAuthorityCommandPort` installation and legacy gameplay transport gate.
- `SPDNativeRoomAuthorityPort.java`: current production Native lobby/readiness/snapshot implementation; no Native action-commit method yet.
- `actors/hero/Hero.java`: local `Dungeon.hero`-scoped action path.
- `actors/hero/RemoteHero.java`: passive remote replica `act()` override.
- `MultiplayerActionDispatcher.java`: reads `Dungeon.hero` instead of an explicit acting-hero context and rejects uncommitted local LAN actions.
- `MessageRouter.java`: validated contiguous EVENT_BATCH consumer; no local authority batch producer exists yet.
- `LocalRoomAuthorityTest.authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames`: regression proving gameplay output/legacy commands remain rejected before a Native commit implementation exists.

### 2.10 Actor scheduler concurrency boundary (2026-12-05; source audit, no executor)

The Native MOVE executor has an additional threading prerequisite beyond render-thread validation:

- GameScene.update runs on the Render Thread, creates a separate "SHPD Actor Thread", and notifies that thread to continue Actor.process().
- Actor.process selects its current Actor under synchronized(Actor.class), but calls acting.act() after leaving that monitor. Actor.now is global, and actor times/cooldowns are mutable scheduler state.
- LocalRoomAuthority.handle requires the Native port's game-thread check. A synchronous commitMove() would therefore execute on the Render Thread while the Actor Thread may be in (or about to enter) another actor turn.
- Actor.processing() only observes whether the volatile current actor is non-null; it does not reserve the scheduler or prevent a new act() call after a check. GameScene.waitForActorThread() is only a bounded wait followed by the same check; it does not hold a reservation and GameScene.update can notify the actor thread again.
- Hero.speed() has a presentation side effect through HeroSprite.sprint(), while Hero.spend() applies actor Buff scaling. Directly invoking these on the Render Thread is not a safe substitute for a Native actor turn.

Before a mutation journal or executor is added, implement a real actor-thread mailbox/lease or equivalent scheduler boundary, and test that no Actor.act() overlaps a requested Native MOVE. Return the actor-thread result to the Render Thread before validating WorldState, advancing the room sequence, constructing the one-event PLAYER_MOVED receipt/batch and delivering it to recipients. Do not rely on Actor.processing() as a concurrency lock.
