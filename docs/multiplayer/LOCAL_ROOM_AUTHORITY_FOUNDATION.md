# Local Room Authority Foundation ? Batch 3

**Checkpoint date:** 2026-12-01
**Repository:** `majd7772233-a11y/shattered-pixel-dungeon-ar`
**Permitted branch:** `multiplayer-framework-core-14118577486727081892`
**Parent HEAD at implementation start:** `58e8be218fbcfe0d5a3a51bb9ec2ab4f10446e3a`
**State:** automated acceptance pass; committed locally as `76a4fdf8e40d43c7061e38eed41797a74b9c3e85`, not pushed or deployed.
**Scope:** architecture and code foundation only. It does **not** close Phase 15/16 or make LAN/Bluetooth playable.

## 1. Purpose and architectural decision

Batch 3 introduces a transport-independent room authority boundary. Room lifecycle commands are expressed through one command-port contract; the authority owns membership, room ownership, capacity, readiness proofs, publisher fencing and lifecycle state. Every local delivery names an explicit player recipient; fan-out is limited to currently connected room members, not every authenticated socket.

The local authority is deliberately not a second simplified game engine. It may not invent Hero actors, Mob state, world snapshots, floor changes, action outcomes or world sequence increments. Those remain responsibilities of the real SPD native runtime through `NativeRoomAuthorityPort`.

The target architecture is:

```text
MultiplayerManager
      |
      +-- RoomAuthorityCommandPort
              |
              +-- TransportRoomAuthorityCommandPort
              |       |
              |       +-- existing NetworkTransport (Internet/LAN/Bluetooth)
              |
              +-- LocalRoomAuthorityCommandPort
                      |
                      +-- LocalRoomAuthority
                              |
                              +-- NativeRoomAuthorityPort
                                      |
                                      +-- real SPD runtime (implementation still required)
```

`MultiplayerManager` now sends lifecycle commands through the command port rather than directly through `NetworkTransport`. It creates the transport adapter when a transport is installed, replaces/restores it during reconnect, and clears it when the session ends. `installLocalRoomAuthorityCommandPort(...)` is the explicit local-host installation seam and rejects a principal that does not match the current local player or an Internet transport.

**Integration boundary:** this method currently has no production setup-scene/transport callsite. A real local Host flow still needs to create the authority, bind the actual local Native port, authenticate accepted peer connections, and install the local command bridge. Guest wire messages continue through the transport adapter.

## 2. Implemented source boundaries

### 2.1 Command-port contract

- `RoomAuthorityCommandPort.java` defines availability, session-credential requirements and sending a `NetworkMessage`.
- `TransportRoomAuthorityCommandPort.java` adapts the current `NetworkTransport` to that contract.
- `LocalRoomAuthorityCommandPort.java` invokes an in-process `LocalRoomAuthority` for one authenticated principal and forwards its typed `Delivery` objects through an injected sink.
- The local bridge is intentionally explicit about its boundary: it does not open a socket, perform UDP discovery or deliver to remote peers by itself.

### 2.2 Typed message routing

`RoomAuthorityProtocol.java` classifies:
- client commands: `CREATE_ROOM`, `JOIN_ROOM`, `READY`, `MATCH_START`, `LEAVE`;
- authority notifications: `ROOM_STATE`, `MATCH_START`, `PLAYER_JOINED`, `PLAYER_LEFT`, `READY`, `LEVEL_PUBLISHER_CHANGED`;
- correlation responses: `ACK`, `ERROR`;
- membership and owner requirements.

`MessageRouter.routeRoomAuthorityNotification(...)` is the single typed dispatch point for these authority notifications. Native/gameplay-affecting handlers still execute through the current-session render-thread guard. Other message types remain in the existing router path.

`server/scripts/validate-phase10-routing.mjs` now inventories both the typed authority dispatcher and the top-level `routeMessage` switch. The guard still asserts that every canonical `MessageType` has exactly one route decision and that unrelated messages are not forwarded into the legacy Hero receiver.

No `MessageType` enum value was added or removed by this batch.

### 2.3 Shared mode and room-status rules

`RoomAuthorityRules.java` mirrors the Worker mode matrix and pure room-status projection. `server/src/match-room/mode-rules.ts` now exports the same pure `projectRoomStatus(...)` helper, and `lifecycle.ts` calls it instead of keeping a second inline copy of that projection.

`protocol/room-authority-contract-v1.json` is the parity fixture for:
- the four known mode-policy rows;
- shared room-status projection cases;
- lifecycle command types;
- authority notifications;
- correlation response types.

The Java parity test reads this resource from the Core test classpath. The Worker contract test checks the same fixture against the server TypeScript definitions and status projection.

This is policy parity, not proof that the local native runtime implements every mode. `NativeRoomAuthorityPort.supportsGameMode(...)` is a mandatory admission gate; the authority rejects modes that the concrete native port does not explicitly support.

## 3. Local authority responsibilities

`LocalRoomAuthority.java` is an in-process state machine. Its mutable room/session operations are synchronized and require `NativeRoomAuthorityPort.isOnGameThread()` before they can mutate room/native state.

It owns:
- authenticated host and guest `Session` identities;
- one-use invitations and connection-bound authentication challenges;
- membership, owner, role, capacity and connected/readiness projections;
- current room/game lifecycle status;
- ready-proof binding to the current native seed and sequence;
- command correlation and bounded idempotency receipts;
- explicit recipient deliveries for the host and currently connected room members; local room messages never use an adapter-wide null recipient.

It does **not** own:
- native Hero/Level/Dungeon state;
- Actor creation, removal, position or visual state;
- gameplay action execution or combat formulas;
- authoritative world snapshots or event sequence increments;
- publisher election without a native-committed result.

### 3.1 Invitation and frame authentication

- Invitation tickets are random, one-use values; only their SHA-256 digest is retained.
- Invitation challenges bind an authority id, host-generated connection id, challenge id and random nonce.
- Proof comparison uses constant-time digest comparison.
- Successful authentication assigns a host-generated player UUID; a guest-supplied player identity is never accepted.
- A per-session HMAC key is derived from the invitation secret and challenge context.
- Each incoming frame is checked against the current connection `Session`, its `senderId`, and an HMAC over the canonical `NetworkMessage` envelope.

The current in-process code exposes these APIs for a future socket adapter. It is not a replacement for transport encryption, platform pairing/consent, or a production peer-authentication UX.

### 3.2 Request identity and replay

Every client lifecycle command must carry a non-empty `requestId` of at most 128 characters. A fixed-size SHA-256 digest of the canonical command envelope is computed before execution:
- an identical retry returns its cached ACK/ERROR receipt and a freshly projected direct `ROOM_STATE`;
- reuse of the same id with a different envelope is rejected as `ROOM_REQUEST_ID_REUSED`;
- new commands after a committed room departure are rejected, while an exact retry of that LEAVE remains answerable;
- each session is limited to 256 processed request ids.

The cache deliberately stores only compact ACK/ERROR receipts. It does not retain the original `Result`, gameplay event batches or potentially large snapshots. Successful retries do not rebroadcast `MATCH_START`, `SNAPSHOT`, `EVENT_BATCH` or other room-wide events.

### 3.3 Room lifecycle and permissions

- CREATE requires the host principal, a supported mode, a valid native world and a native publisher claim matching the host. The local stream emits the initial `LEVEL_PUBLISHER_CHANGED` before `ROOM_STATE`, matching the Worker lifecycle announcement.
- JOIN requires an authenticated guest, an open LOBBY and available capacity. The authoritative `ROOM_STATE` carries membership. The local authority intentionally does not fabricate `PLAYER_JOINED` or a spawn position before the native runtime has materialized and validated a real remote Hero.
- READY is based on a native-validated Hero proof bound to the current seed and sequence; the client cannot advance world sequence by claiming readiness.
- MATCH_START requires owner permission, supported mode, enough connected ready members, a current snapshot, a ready/present publisher, no pending transition and a positive Native preflight. The outgoing snapshot must be the Native snapshot for the exact current sequence.
- CANCEL is limited by the local room lifecycle/owner rules.
- Host LEAVE or host connection loss closes the room, clears the roster and owner, and invalidates guest sessions.
- Guest voluntary LEAVE is distinct from a connection loss; see below.

### 3.4 Native-committed leave semantics

`PlayerLeaveCommit` makes the result of leaving explicit. The authority requires the Native port to report that cleanup committed and return the resulting `WorldState`.

For an in-match Co-op/Survival departure:
- `PLAYER_LEFT` must be a server-authored `EVENT_BATCH` at exactly the next sequence;
- if the game ends because of the departure, `MATCH_END` must be a separate server-authored event batch at the immediately following sequence;
- publisher changes must include the corresponding term/state proof;
- the leaver receives ACK and direct ROOM_STATE; sequenced events, publisher changes and updated room projections are delivered only to remaining connected members, each with an explicit recipient id.

For a lobby departure:
- the native cleanup is still required;
- no world sequence increment is invented;
- an unsequenced `PLAYER_LEFT` room notification and authoritative room state are emitted.

A non-Co-op/Survival mode in active gameplay fails closed until its native leave semantics are implemented.

### 3.5 Connection loss and publisher handoff

Connection loss is not treated as a voluntary leave, player death or world event:
- the member remains in the authoritative roster with `connected=false`;
- readiness is cleared;
- `READY(false)` and a disconnect `PLAYER_LEFT` notice are emitted without advancing native world sequence.

If the disconnected peer held Native level-publisher authority, `PublisherDisconnectCommit` requires the native layer to fence the previous term and atomically return the new publisher/owner projection. The returned term must increment exactly once. A replacement must be a connected, living room member and must have a validated preserved Native snapshot. Snapshot delivery is ordered before the new `LEVEL_PUBLISHER_CHANGED` announcement.

If no eligible publisher exists, the new authority is null and not ready; the Co-op/Survival room projects to `SUSPENDED` while a match is active. During active play, a replacement remains not-ready until the Native recovery/rebase path later validates it. A failed handoff is fail-closed.

## 4. Native integration contract ? still open

`NativeRoomAuthorityPort` currently defines the production boundary:
- `currentWorld()` and `isOnGameThread()`;
- `supportsGameMode(...)`;
- `claimInitialPublisher(...)`;
- `validateReadyProof(...)`;
- `canStartMatch(...)`;
- `buildCurrentSnapshotMessage()`;
- `commitPlayerLeave(...)`;
- `commitPublisherDisconnect(...)`.

The interface is exercised by deterministic test fakes, not yet by a concrete production SPD adapter. The required implementation must inspect the real active Hero, Level, Dungeon, party/roster actors, life state and serialized snapshot on the game thread. It must commit leave/publisher changes through the same Native event/sequence and recovery invariants already enforced by the game.

Until that adapter exists:
- the authority must keep unsupported modes rejected;
- it must not claim that a local match can actually start and run;
- test FakeNativePort behavior is not production gameplay evidence.

## 5. Explicitly deferred work

| Area | Current boundary | Follow-on |
|---|---|---|
| Real LAN host/peer sockets | TCP host exposes a host-generated peer-listener seam plus direct send by host-generated connection ID; `sendToConnectionId` is not authentication and no socket adapter is connected to the local authority | Batch 4 / Phase 15 |
| Pre-world room state and seed adoption | Authority accepts only `depth=0`, `branch=0`, `sequence=0`, no-snapshot/no-transition state for a seed-only LOBBY; READY/START still require a complete Native snapshot. Manager adopts ROOM_STATE seed when SESSION omits it and rejects conflicts. Production Native seed selection and SetupScene installation remain absent | Batch 4 / Phase 15 |
| UDP LAN discovery and host selection | Existing discovery is not wired into this authority command flow | Batch 4 / Phase 15 |
| Bluetooth RFCOMM / pairing / permissions | No RFCOMM server/client integration is connected | Batch 5 / Phase 16 |
| Concrete Native SPD adapter | Only the interface and test fakes exist | Before local gameplay activation |
| Setup-scene Host integration | No production callsite installs `LocalRoomAuthorityCommandPort` | Follow-on wiring |
| Native remote-Hero creation | Local JOIN deliberately does not fabricate `PLAYER_JOINED`/spawn state | Gameplay integration |
| Two-client LAN/Bluetooth match | Not run | User-led later device acceptance |
| Deployed Worker / hosted service smoke | Not run in this batch | Phase 22 |

`EmbeddedMatchAuthority.java` was not reused as a substitute for the new boundary. No simplification of native game behavior is authorized by this foundation.

## 6. Verification evidence ? 2026-12-01

**Android/Core**
- Full Core JVM suite: `gradlew.bat :core:test --console=plain --max-workers=1` ? **BUILD SUCCESSFUL**.
- 35 JUnit XML reports; **329 tests, 0 failures, 0 errors, 0 skipped**.
- `LocalRoomAuthorityTest`: **12/12**.
- `RoomAuthorityCommandPortTest` and `RoomAuthorityContractParityTest` are included in the full run and pass.
- Debug APK: `android/build/outputs/apk/debug/android-debug.apk`; **37,132,969 bytes**; SHA-256 `08D9C9A250472C128D23817755A95E2D2700F2A165A8D685D5BA5139EB4549CE`.
- `:android:assembleDebug` ? **BUILD SUCCESSFUL**, 46 actionable tasks (5 executed, 41 up-to-date).

**Worker**
- `npm test` ? all six validation guards passed; Vitest **508/508** across 11 test files.
- `npm run build` ? TypeScript build passed.
- The routing validator still enforces one route decision per canonical MessageType across both the typed dispatcher and the top-level switch.

**Not run / not claimed**
- No emulator/ADB or physical-device test.
- No real TCP/UDP LAN peer pairing or game.
- No Bluetooth RFCOMM peer pairing or game.
- No production Worker deploy or live hosted-room smoke test.
- No exact-head CI run for this uncommitted Batch 3 work.

## 7. Completion criteria for the next local-network batches

Before LAN or Bluetooth is represented as playable, each transport must provide:
1. an authenticated connection-bound `Session` and per-frame MAC verification;
2. a production `NativeRoomAuthorityPort` backed by real SPD state;
3. direct and broadcast delivery mapping to the Manager and all room peers;
4. Native actor materialization and authoritative snapshot/event reconciliation;
5. host/guest lifecycle tests, reconnect/leave/handoff tests and a real two-client match;
6. truthful UI capability gating when any required adapter or native rule is unavailable.

This foundation is a partial architecture milestone, not closure of Phase 15, Phase 16, Phase 20, Phase 21 or Phase 22.
