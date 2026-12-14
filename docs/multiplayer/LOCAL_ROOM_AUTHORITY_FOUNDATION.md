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
                                      +-- SPDNativeRoomAuthorityPort (production adapter slice; SetupScene wiring still required)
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

## 4. Native SPD integration contract â€” partial production adapter added; local transport wiring remains open

`NativeRoomAuthorityPort` currently defines the production boundary:
- `currentWorld()` and `isOnGameThread()`;
- `supportsGameMode(...)`;
- `claimInitialPublisher(...)`;
- `validateReadyProof(...)`;
- `canStartMatch(...)`;
- `buildCurrentSnapshotMessage()`;
- commitMove(Request) (Batch 8: default returns null; production executor not implemented);
- `commitPlayerLeave(...)`;
- `commitPublisherDisconnect(...)`.

`SPDNativeRoomAuthorityPort` is now the concrete Android/Core adapter for the portion of this contract that can be proven from the current SPD runtime. It uses `Game.isOnRenderThread()`, pins the host-selected native Dungeon seed through `MultiplayerManager`, reads the live Dungeon/Level/Hero state, validates the exported native level and Hero payload, and builds the exact `SNAPSHOT` envelope consumed by `MessageRouter`. It currently advertises only `COOP_DUNGEON`. The adapter deliberately does not invent remote Hero actors, active-match leave events, publisher elections, preserved snapshots or world sequence changes.

Until the adapter is installed and its missing Native transactions and transport integration are complete:
- the authority must keep unsupported modes rejected;
- it must not claim that a local match can actually start and run;
- test FakeNativePort behavior is not production gameplay evidence.

## 5. Explicitly deferred work

| Area | Current boundary | Follow-on |
|---|---|---|
| Real LAN host/peer sockets | TCP host exposes a host-generated peer-listener seam plus direct send by host-generated connection ID; `sendToConnectionId` is not authentication and no socket adapter is connected to the local authority | Batch 4 / Phase 15 |
| Pre-world room state and seed adoption | Authority and Manager contracts are implemented. `prepareHostSeed()` now invokes native `Dungeon.initSeed()` on the game thread and pins the result before world generation; it has no SetupScene callsite yet | Batch 4 / Phase 15 |
| UDP LAN discovery and host selection | Existing discovery is not wired into this authority command flow | Batch 4 / Phase 15 |
| Bluetooth RFCOMM / pairing / permissions | No RFCOMM server/client integration is connected | Batch 5 / Phase 16 |
| Concrete Native SPD adapter | `SPDNativeRoomAuthorityPort` now reads real SPD state and enforces pre-world/snapshot/readiness gates; in-match leave and publisher handoff still fail closed | Finish Native transactions and connect it to the local host flow |
| Setup-scene Host integration | No production callsite installs `LocalRoomAuthorityCommandPort` or invokes `SPDNativeRoomAuthorityPort.prepareHostSeed()` | Follow-on wiring |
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
2. the production `SPDNativeRoomAuthorityPort` installed in the local host flow, with native leave/handoff transactions and correct game-thread dispatch;
3. direct and broadcast delivery mapping to the Manager and all room peers;
4. Native actor materialization and authoritative snapshot/event reconciliation;
5. host/guest lifecycle tests, reconnect/leave/handoff tests and a real two-client match;
6. truthful UI capability gating when any required adapter or native rule is unavailable.

This foundation is a partial architecture milestone, not closure of Phase 15, Phase 16, Phase 20, Phase 21 or Phase 22.

## 8. Addendum â€” 2026-12-01 â€” concrete SPD Native adapter slice

`SPDNativeRoomAuthorityPort.java` now implements the production `NativeRoomAuthorityPort` interface against the real SPD runtime. `Game.isOnRenderThread()` records the thread executing the LibGDX render loop; the adapter refuses Native state reads and writes away from that thread. `prepareHostSeed()` uses the game's `Dungeon.initSeed()` selection and pins that seed in `MultiplayerManager` before the first level exists. It first requires a local non-Internet Host session, `createRoomOnConnect`, a live connected transport and `TRANSPORT_CONNECTED`; pending sockets, Guests and Internet sessions cannot select the run seed. The helper is not yet called by `MultiplayerSetupScene`.

The adapter exposes only `COOP_DUNGEON`, checks the depth-zero/branch-zero/sequence-zero pre-world contract, and reads the actual Dungeon, Level, Hero, publisher and transition state. Snapshot readiness requires the real `SPDLevelSnapshot` schema, matching depth/branch/seed, all required collections, a unique tile for every cell, valid visited/mapped positions and the required native Hero/inventory state. `buildCurrentSnapshotMessage()` emits the wrapper expected by `MessageRouter`, and READY validation compares the submitted native Hero state against the live Hero/RemoteHero state.

Fail-closed limits remain intentional: no remote-Hero is fabricated; a guest without a real `RemoteHero` cannot pass READY or MATCH_START; this adapter rejects in-match voluntary leave; publisher disconnect handoff returns no commit until a native atomic handoff/rebase transaction exists; only Co-op is admitted. No LocalRoomAuthority/command port is installed by SetupScene, LAN/Bluetooth are still transport probes, and the current Manager gameplay/event path is not yet routed through this local authority. This adapter alone does not make local multiplayer playable.

**Current local verification (after the adapter, connected-Host seed gate and final regression suite):**
- Forced Core rerun: `gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1` â€” **BUILD SUCCESSFUL**; 36 JUnit XML reports, **343 tests, 0 failures, 0 errors, 0 skipped**.
- `SPDNativeRoomAuthorityPortTest`: **4/4** (render-thread boundary, off-thread seed refusal, Co-op-only admission, native snapshot identity/schema rejection including duplicate tile positions). `MultiplayerReconnectLifecycleTest`: **38/38**, including the connected local Host seed gate, Guest rejection and the original Bluetooth transport-only regression.
- Android Debug: `:android:assembleDebug` â€” **BUILD SUCCESSFUL**; 46 actionable tasks (5 executed, 41 up-to-date). APK `android/build/outputs/apk/debug/android-debug.apk`, **37,141,703 bytes**, SHA-256 `772AA5752B3B3942815D28A7A690DDEB7775FE47DDDFF83D4A8A90A9B5EBF737`. This is build evidence only; no APK installation, emulator/ADB or physical-device run was performed.

Batch 4 and Phases 15/20 remain OPEN. No push, PR, merge, deployment or exact-head CI is claimed.

## 9. Addendum - 2026-12-01 - local peer-authentication wire codec

A transport-facing codec now exists in core/src/main/java/com/shatteredpixel/shatteredpixeldungeon/multiplayer/LocalRoomPeerAuthenticationProtocol.java. It maps the existing LocalRoomAuthority invitation/challenge/session primitives onto strict local TCP messages; it does not install an authority or admit peers by itself.

### Wire handshake and identity rules

1. The host creates ROOM_AUTH_CHALLENGE from the pending challenge for the host-generated socket connection ID. The payload is limited to authorityId, connectionId, challengeId and nonce.
2. The guest answers with ROOM_AUTH_RESPONSE. Its payload carries the same challenge context plus the HMAC proof. The invitation ticket is never serialized or sent over TCP.
3. The host-side adapter must pass the callback's actual connectionId into parseProofMessage(...). The parser rejects a challenge whose embedded connection ID differs from that socket, and checks the legacy transport HELLO label separately. That HELLO label remains untrusted.
4. After LocalRoomAuthority.authenticatePeer(...) consumes the one-use invitation, the authority-generated Session.playerId is sent in ROOM_AUTH_ACCEPTED. The acceptance contains an HMAC made with the invitation-derived session key; the guest verifies it with the ticket and challenge before trusting the assigned ID. A forged host label or wrong ticket does not establish identity.
5. Guest-to-host room commands use ROOM_AUTHENTICATED_FRAME. The outer senderId remains the HELLO transport label so the existing TCP reader can dispatch the frame; the nested command keeps the authority-assigned player ID and is HMAC-protected. unwrapAuthenticatedCommand(...) requires the same actual socket connection ID, the current Session, an allowed authority command type and a valid frame MAC.

The codec rejects non-exact JSON objects (missing, duplicate, unknown or non-string fields), malformed IDs, wrong message types, invalid control-envelope metadata and oversized payloads. Authentication tags are length-checked; acceptance MAC comparison is constant-time. HMAC provides integrity and proof of possession, not encryption or traffic confidentiality.

### Transport boundary and remaining integration

MessageType now defines ROOM_AUTH_CHALLENGE, ROOM_AUTH_RESPONSE, ROOM_AUTH_ACCEPTED and ROOM_AUTHENTICATED_FRAME. LANTransport's inbound allowlist passes the guest proof and authenticated-command wrapper to its existing PeerListener; the guest-side allowlist accepts the host challenge and signed acceptance. A localhost TCP regression exercises those four message types through the actual transport reader/writer.

This is still a codec and transport-allowlist slice only:
- No production LANTransport.PeerListener adapter currently owns a LocalRoomAuthority instance or maps each host-generated socket ID to exactly one authenticated Session.
- No SetupScene host/guest bootstrap, invitation display/share UX or guest player-ID rebinding is connected.
- LANTransport still retains its pre-existing raw gameplay message allowlist. A future authority adapter must reject unauthenticated gameplay commands and admit only correctly unwrapped commands before calling LocalRoomAuthority; this slice does not silently make those legacy messages safe.
- Only guest-to-host command-frame verification is implemented. An authenticated host-to-guest Delivery/event envelope and its guest-side verification are still required; the server-to-client allowlist deliberately does not pass ROOM_AUTHENTICATED_FRAME yet.
- Listener callbacks remain worker-thread callbacks; a production adapter must marshal authority/native operations onto the SPD game/render thread.
- Invitation distribution remains out-of-band and is not implemented. The TCP connection is not encrypted.

### Verification - 2026-12-01

- Forced full Core rerun: gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1 - BUILD SUCCESSFUL, 37 JUnit XML reports, 346 tests, 0 failures, 0 errors, 0 skipped.
- LocalRoomPeerAuthenticationProtocolTest: 3/3 (ticket omitted from wire, wrong-socket rejection, one-use ticket, signed host acceptance, wrong-secret rejection, HMAC tamper rejection, stale Session rejection and strict-schema rejection).
- LANTransportTest: 13/13, including actual localhost TCP passage of challenge/proof/acceptance/authenticated-frame message types.
- NetworkProtocolParityTest: 20/20; RoomAuthorityContractParityTest: 3/3.
- Android :android:assembleDebug --no-daemon --console=plain --max-workers=1 - BUILD SUCCESSFUL, 46 actionable tasks (5 executed, 41 up-to-date). APK: android/build/outputs/apk/debug/android-debug.apk, 37,145,027 bytes, SHA-256 193FCFDDC5711ECEFEE1B0A183234DBA637041E876CD5B1D2FE57309D4470ACE.
- Build-only evidence: no install, emulator/ADB, physical-device, real LAN multiplayer, Worker deploy or live hosted-room test.

Batch 4 and Phases 15/20 remain OPEN. This slice does not make LAN/Bluetooth playable.
## 10. Addendum - 2026-12-01 - host LAN PeerListener authority adapter

LANLocalRoomAuthorityPeerListener now provides a host-side adapter from LANTransport.PeerListener to LocalRoomAuthority. Install it before starting the server. It owns a game-thread-confined connectionId -> PeerState map and binds each authenticated Session to the exact host-generated socket connection ID.

### Thread and peer lifecycle

- LAN callbacks run on ClientHandler worker threads. The adapter posts every connect/message/disconnect event through a GameThreadDispatcher; the production dispatcher uses Game.runOnRenderThread, and each dispatched task verifies the render-thread predicate before touching authority state.
- Native authority command handling (LocalRoomAuthority.handle) and Session disconnect (LocalRoomAuthority.disconnect) run only on that game/render thread. The peer map and event callbacks are also confined there.
- A newly connected socket receives one host-generated connection-bound challenge. Before authentication, only ROOM_AUTH_RESPONSE is admitted. A valid one-use invitation proof creates a Session bound to that exact connection and sends the HMAC-authenticated ROOM_AUTH_ACCEPTED response.
- After authentication, only ROOM_AUTHENTICATED_FRAME is admitted. The adapter verifies the signed inner command, transport HELLO label, connection ID and active Session before passing it to LocalRoomAuthority.handle. Raw ACTION/READY/CHAT/etc. are rejected before reaching authority handling.
- A malformed proof, raw command, bad frame, identity mismatch, dispatch failure or delivery failure closes only the selected socket. Rejection removes its map entry and revokes any Session. A pending challenge is cancelled if the peer closes before authentication.
- Closing the adapter on the game thread revokes all owned Sessions and closes all owned sockets. LANTransport.disconnectPeerConnectionId removes that peer from the routable connected-client map immediately, then closes the socket; the ClientHandler disconnect callback completes asynchronously.
- LocalRoomAuthority now prevents more than one pending challenge for a single connection and can cancel only the exact challenge that is still pending.

### Explicit integration boundary

This is a production-capable host PeerListener adapter, but it is NOT wired into MultiplayerSetupScene or MultiplayerManager yet. A caller must still create the Native authority, create and distribute the invitation out-of-band, install the listener before starting LANTransport, connect the host's local commands through LocalRoomAuthorityCommandPort, and implement an EventHandler that routes accepted authority Results. The EventHandler receives Delivery objects, but this slice deliberately does not send them as raw or unsigned gameplay messages.

The guest side still needs a production state holder for the invitation ticket/session key, challenge response and signed command creation, plus authenticated host-to-guest Delivery/event framing and verification. There is no invitation UI, host/guest SetupScene lifecycle, RemoteHero materialization, Native leave/publisher recovery, or two-client playable match. Do not treat this adapter as completing Batch 4 or Phases 15/20.

### Verification - 2026-12-01

- Forced full Core rerun: gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1 - BUILD SUCCESSFUL; 38 JUnit XML reports, 352 tests, 0 failures, 0 errors, 0 skipped.
- LANLocalRoomAuthorityPeerListenerTest: 6/6 (background callback dispatch, complete challenge/proof/accepted handshake, connection-bound Session identity, signed JOIN_ROOM, raw READY rejection, selected-socket closure, challenge cancellation/retry, mismatched disconnect cleanup, dispatcher failure and adapter-wide close).
- LANTransportTest: 13/13 including selected peer socket close while a second peer remains connected.
- LocalRoomAuthorityTest: 15/15; LocalRoomPeerAuthenticationProtocolTest: 3/3.
- Android :android:assembleDebug --no-daemon --console=plain --max-workers=1 - BUILD SUCCESSFUL; 46 actionable tasks (7 executed, 39 up-to-date). APK: android/build/outputs/apk/debug/android-debug.apk, 37,148,535 bytes, SHA-256 CAF923B6CDEB3BE3F16F14A31882AD040826F1DE6FB8241EC57C9B24F1C14F86.
- Build-only evidence: no install, emulator/ADB, physical-device, live LAN/Bluetooth match, Worker deployment or hosted smoke test.

Batch 4 and Phases 15/20 remain OPEN.

### LAN delivery boundary

Guest-side `LocalRoomPeerClientSession` verifies the host acceptance before retaining its assigned ID and session key, erases its invitation-ticket buffer after acceptance, signs room commands, and accepts only allowlisted authority deliveries bound to that exact guest ID. The host adapter routes every `Delivery` to its authenticated recipient session and socket; the host-local recipient is reported separately for local Manager integration. This is a protocol/adapter slice, not yet proof that MultiplayerSetupScene or the full gameplay message stream is wired end to end.

## Host command-port delivery hook

The adapter now exposes routeAuthorityDelivery(Delivery) for a LocalRoomAuthorityCommandPort
DeliveryHandler. It must be invoked on the game/render thread. This lets host-originated
authority commands route guest deliveries through the same recipient/session/socket checks as
peer-originated commands; host-targeted messages are sent to the required host-local callback.
The EventHandler must implement onHostAuthorityDelivery so local host output cannot be silently
discarded by a default no-op.

## MultiplayerManager LAN guest authentication integration

MultiplayerManager now accepts a one-use LAN invitation ticket before a guest session starts.
On the first challenge it pins the expected host identity to LANTransport.getRemoteHostId(),
creates LocalRoomPeerClientSession, and sends only ROOM_AUTH_RESPONSE. It never serializes the
ticket. The authenticated acceptance changes the manager's room identity to the authority-
assigned player ID but keeps the original HELLO ID for the TCP envelope.

After acceptance the manager installs AuthenticatedTransportRoomAuthorityCommandPort and sends
JOIN_ROOM as ROOM_AUTHENTICATED_FRAME. Inbound authority messages must arrive inside
ROOM_AUTHENTICATED_DELIVERY; the manager verifies them and only then passes the inner message
to its existing Manager/MessageRouter path. Unauthenticated raw room/game messages are rejected.

This is the guest lifecycle integration seam, not a full playable LAN game: host-side
MultiplayerSetupScene authority bootstrap, invitation ticket UI/distribution, and authenticated
gameplay command/event processing remain separate follow-up work.

## Verified Manager guest-delivery dispatch correction

A signed delivery is now unwrapped and dispatched through the existing Manager/MessageRouter path
under a narrowly scoped internal verification guard. The guard bypasses only the raw-LAN ingress
filter for that already-verified inner message; it is reset in a finally block. The regression
uses a real authority-generated JOIN ACK rather than a hand-written partial ROOM_STATE payload.

## JUnit environment note for verified Manager delivery

The Manager ingress regression uses a signed SESSION_REPLACED control error after proving the
guest and JOIN command. This reaches the Manager's authenticated-message handler and exercises
its teardown path without requiring Gdx.app; MessageRouter's render-thread scheduler is not
available in a headless JUnit process. Ordinary verified room notifications remain routed
through MessageRouter on the live game render thread.

## LAN host bootstrap lifecycle (Manager seam)

The host-side Manager now has a two-step lifecycle. configureLocalLanHost creates the native
authority/session and attaches LANLocalRoomAuthorityPeerListener before a TCP listener starts.
activateLocalLanHost is called only after the local LAN_HOST transport callback has reached
TRANSPORT_CONNECTED; it pins the host seed, installs a LocalRoomAuthorityCommandPort whose
delivery handler delegates to the adapter, then requests CREATE_ROOM. The synthetic host-local
connection identity is not reused for any guest socket.

The Manager can issue a fresh one-use invitation ticket only for the active local authority owner
after room membership is confirmed. endSession, initial-session failure and an explicit setup
abort clear the prepared authority/listener and close bound peer sessions.

This is not wired into MultiplayerSetupScene yet. The LAN setup button still exercises only the
transport probe, and the connection-flow policy intentionally keeps LAN out of playable room
selection until authenticated gameplay frames and their native host processing are implemented.

### Verification - Manager local LAN host bootstrap seam (2026-12-01)

- Full forced Core rerun: BUILD SUCCESSFUL; 41 JUnit XML reports, 362 tests, 0 failures, 0 errors, 0 skipped.
- MultiplayerManagerLocalLanHostBootstrapTest: 3/3; validates listener installation before server startup, duplicate-preparation rejection, and fail-closed LAN host startup without a prepared adapter.
- MultiplayerManagerLocalLanAuthenticationTest: 4/4; LAN guest proof/acceptance, authority-assigned identity, signed JOIN, delivery verification, unexpected-host and raw-message rejection.
- LANLocalRoomAuthorityPeerListenerTest: 7/7; host peer authentication and exact-recipient delivery routing.
- LocalRoomPeerAuthenticationProtocolTest: 4/4; challenge/proof/acceptance, signed commands and recipient-bound signed deliveries.
- LANTransportTest: 13/13; socket-level peer lifecycle and exact-connection control.
- LocalRoomAuthorityTest: 15/15.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (7 executed, 39 up-to-date).
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,153,880 bytes; SHA-256 7F323EF7A25F4880109D44CC0B1880652D84C4A78EE170262F20E6E9E349555D.
- Build/test-only evidence. No emulator, ADB, physical-device, live LAN match, Worker deployment or hosted smoke test.
- SetupScene still uses the LAN transport probe path. No playable LAN claim: invitation input/copy UI and authenticated in-match gameplay command/event processing remain OPEN.


## 2026-12-02 - LAN invitation and SetupScene integration (partial; lifecycle only)

MultiplayerSetupScene now prepares the local host authority and installs the LAN peer listener
before the TCP listener starts. After LAN_HOST reports local transport connection, the Manager
pins the native seed, installs LocalRoomAuthorityCommandPort and requests CREATE_ROOM. A guest
pastes a bounded one-use invitation, chooses one of the advertised host IPv4 endpoints and then
authenticates with the existing challenge/proof/acceptance and HMAC frames before JOIN_ROOM.

The host copies a fresh invitation from the lobby. The host sees invitation copy and a disabled
Start action; the guest may leave. Both roles are explicitly reset to COOP_DUNGEON. The Native
adapter does not admit the other modes.

This remains a lifecycle-only LAN integration. MultiplayerManager still sends game ACTION and
LEVEL_DATA via raw transport sends, which the LAN peer adapter intentionally rejects. There is
not yet a signed Native gameplay transaction/event stream, guest RemoteHero materialization,
snapshot/publisher continuity or transactional leave/handoff. Start is blocked in both UI and
Manager. Do not call LAN playable.

Full forced Core verification: 370 tests / 42 XML reports / zero failures, errors or skips.
Android assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (9 executed, 37 up-to-date).
APK: 37,157,576 bytes; SHA-256 03F99E6B232D6DCF3ABAA4C4B819EEF4EBACC9E0D58CCECB4F3079622A22EFD4.
No emulator, ADB, physical device, live LAN, Worker deployment or hosted smoke test.


## 2026-12-02 - Internet-only legacy gameplay send gate (verification pending)

MultiplayerManager.canSendLegacyGameplayTransportMessage now returns true only for an active
INTERNET transport. This blocks raw legacy ACTION/LEVEL_READY/RESYNC/LEVEL_DATA/publisher-rebase/
RECONNECT sends over LAN and Bluetooth even before local room authentication has completed.
RoomAuthorityCommandPort and the one-time ROOM_AUTH_RESPONSE path remain separate and usable.

The added guest regression verifies a raw ACTION/RESYNC attempt is suppressed immediately after
LAN transport start, then repeats the no-raw-send assertions after the signed acceptance/JOIN path.
Core tests and Android build are NOT_RUN for this GitHub-side update because the WebGPT terminal
connector is returning an internal error. Pull this commit to the local worktree and run the
normal full Core suite plus Android Debug build before treating it as accepted.

## 2026-12-02 - Explicit legacy gameplay transport capability (verified)

The legacy Native gameplay stream is now gated by NetworkTransport.supportsLegacyGameplayFrames()
through MultiplayerManager.canSendLegacyGameplayTransportMessage().

- The interface default is fail-closed: it returns true only when getTransportType() is
  INTERNET. LAN, Bluetooth and unknown transport types remain denied without special cases.
- The LAN and Bluetooth production transports do not override the default. Their legacy raw
  ACTION/LEVEL_DATA/RESYNC/publisher/reconnect routes remain blocked, including before guest
  authentication completes.
- Test-only transports that need to exercise the legacy protocol explicitly opt in through the
  capability override while retaining their TEST transport type. This avoids changing
  startSession() classification or accidentally treating a fake transport as a live Internet
  session. It does not add a production TEST allowance.
- ROOM_AUTH_RESPONSE and RoomAuthorityCommandPort remain separate from this legacy gameplay
  capability; the authenticated LAN lifecycle path is unchanged.

A first type-string-only gate suppressed the older TEST fixtures and caused 38 false failures.
The explicit capability restores those fixtures without weakening the production default. The
LAN guest regression continues to verify that the raw legacy path is denied both before and after
authentication. This is still not an authenticated Native gameplay bridge and does not make LAN
playable.

### Verification - 2026-12-02

- gradlew.bat :core:test --rerun-tasks --console=plain --max-workers=1: BUILD SUCCESSFUL;
  42 JUnit XML reports, 370 tests, 0 failures, 0 errors, 0 skipped.
- gradlew.bat :android:assembleDebug --no-daemon --console=plain --max-workers=1:
  BUILD SUCCESSFUL; 46 actionable tasks (7 executed, 39 up-to-date). The Android SDK was
  supplied to that process through a temporary ANDROID_HOME / ANDROID_SDK_ROOT value; no
  permanent environment or project-local SDK configuration was changed.
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,157,831 bytes;
  SHA-256 3205810AA48436586832D289F66B0A863FC582390C446F31E384C7400DA62F10.
- git diff --check: PASS.
- Build/test evidence only: no install, emulator/ADB, physical-device, real two-client LAN,
  hosted Worker deployment or live-network smoke test was performed.

Batch 4 and Phases 15/20/21 remain OPEN. Do not enable LAN match start or claim LAN is playable.

## 2026-12-02 - Authenticated LAN HeroClass roster selection (Batch 4 slice)

Added HERO_SELECT to the local authority lifecycle:

- The command is admitted only inside the authenticated local-room command frame. The authority
  resolves the actor from the authenticated session principal and requires current room membership
  plus an open lobby lifecycle (including the aggregate READY projection).
- The game build contains WARRIOR, MAGE, ROGUE, HUNTRESS, DUELIST and CLERIC. The current LAN
  HERO_SELECT / Native READY proof allowlist intentionally supports the first five only. CLERIC is
  recognized by roster parsing through isKnownHeroClassName but remains rejected by
  isSupportedHeroClassName until its Native proof contract is implemented.
- A changed class invalidates that member's previous READY proof and clears only the combat values
  tied to the old class. Other members' readiness is retained. The authority returns a direct ACK
  and authoritative ROOM_STATE roster update. It does not manufacture a PLAYER_JOINED event,
  actor, position, world mutation or sequence increment.
- RoomLobbyState rejects a missing or unknown class instead of silently defaulting malformed roster
  entries to WARRIOR. HERO_SELECT itself remains local-LAN-only and was not added to Worker admission.
- MultiplayerManager tracks the request until the signed ROOM_STATE confirms the member's selected
  class. HeroSelectScene rejects unsupported classes before mutating GamesInProgress.selectedClass,
  waits for authoritative confirmation, and never starts a LAN dungeon.

### Verification - 2026-12-02

- Focused suites: BUILD SUCCESSFUL; LocalRoomAuthorityTest 16/16,
  MultiplayerManagerLocalLanAuthenticationTest 5/5, RoomAuthorityContractParityTest 4/4.
- Full forced Core suite: BUILD SUCCESSFUL; 42 JUnit XML reports, 373 tests,
  0 failures, 0 errors, 0 skipped.
- HERO_SELECT is serialized while pending; a second class cannot overtake the first, and the UI
  preserves the previous local selection when a competing request is rejected.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks
  (5 executed, 41 up-to-date). ANDROID_HOME and ANDROID_SDK_ROOT were supplied temporarily to
  Gradle from C:/Users/Magd/AppData/Local/Android/Sdk; no local.properties or persistent
  environment change was made.
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,161,975 bytes;
  SHA-256 6B6F5176F25EDE300198AA9C66A74A8DE3BEBC7465AC75421A0D91FFE44C8F90.
- git diff --check: PASS.
- Build/test evidence only. No emulator/ADB, physical-device, two-client LAN, Worker deployment
  or hosted smoke test was run.

Batch 4 and Phases 15/20/21 remain OPEN. Do not enable local-LAN match start or describe LAN
as playable. The authenticated Native gameplay transaction/event bridge, RemoteHero creation,
snapshot and publisher continuity, and transactional leave/disconnect still remain.

### Additional verification - 2026-12-02 (client gameplay frame rejection)

The `RoomAuthorityProtocol.isClientCommand` allowlist remains restricted to room lifecycle requests. A connected, authenticated member cannot submit `ACTION`, `LEVEL_DATA`, `LEVEL_READY`, `RESYNC`, `RECONNECT`, `COMBAT_REQUEST`, or authority-output `EVENT_BATCH`, `SNAPSHOT`, `ACTION_ACCEPTED`, `LEVEL_PUBLISHER_CHANGED`. The authority returns one direct `UNSUPPORTED_ROOM_OPERATION` ERROR to that session; no Native sequence is advanced. `RoomAuthorityContractParityTest` verifies that EVENT_BATCH/SNAPSHOT/ACTION_ACCEPTED remain authority deliveries, not client commands.

- Full forced Core suite: BUILD SUCCESSFUL; 42 JUnit XML reports, 375 tests, 0 failures, 0 errors, 0 skipped.
- LocalRoomAuthorityTest 17/17; MultiplayerManagerLocalLanAuthenticationTest 5/5; RoomAuthorityContractParityTest 5/5.
- Android `:android:assembleDebug`: BUILD SUCCESSFUL; 46 actionable tasks (5 executed, 41 up-to-date). APK 37,161,978 bytes; SHA-256 `66F1185F0B27D48B6566C48A4805B67E1D865F4A600C263506BDFA50F151B3C4`.
- This is a fail-closed protocol-boundary test only. Native action transactions, ordered event generation/application, snapshot restore, RemoteHero materialization, publisher continuity and transactional leave/handoff remain unimplemented. Do not enable LAN Start.

## 2026-12-02 - Native Local LAN action fence and transactional lobby replica cleanup

The Native action entry now fails closed for an active Local LAN session. Hero.act() asks
MultiplayerActionDispatcher whether the action may enter SPD's Native action switch. While the
authenticated Native gameplay commit bridge is absent, a Local LAN action is rejected before
actMove / actAttack / interaction and other Native action handlers can mutate only the host's
local world. An unmapped or explicitly rejected action also aborts that Hero.act() dispatch.
The guard is intentionally not a gameplay implementation; LAN Start remains disabled.

Lobby leave now uses one idempotent MessageRouter.removeRemotePlayerReplica cleanup path from
both authority-side LEAVE and recipient-side PLAYER_LEFT. It removes the remote Hero Actor,
detaches/removes Buff actors, removes mob target references to that Hero, removes its sprite and
clears the RemotePlayer.heroInstance and Manager player/hero mappings. SPDNativeRoomAuthorityPort
allows this no-sequence-change cleanup only for a non-publisher lobby peer. A publisher departure
is rejected until ordered authority handoff exists; in-match leave still requires a real committed
Native PLAYER_LEFT event and remains rejected. No event or world sequence is fabricated.

### Verification - 2026-12-02

- Focused suites: NativeItemNpcInteractionPolicyTest 6/6; NativeCombatRuntimeIntegrationTest 92/92;
  LocalRoomAuthorityTest 17/17; MultiplayerManagerLocalLanAuthenticationTest 5/5;
  RoomAuthorityContractParityTest 5/5.
- Full forced Core suite: BUILD SUCCESSFUL; 42 JUnit XML reports, 377 tests,
  0 failures, 0 errors, 0 skipped.
- Android :android:assembleDebug: BUILD SUCCESSFUL; 46 actionable tasks (8 executed,
  38 up-to-date). ANDROID_HOME / ANDROID_SDK_ROOT were temporary process values; no persistent
  environment or project-local SDK change was made.
- APK: android/build/outputs/apk/debug/android-debug.apk, 37,162,255 bytes;
  SHA-256 88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02.
- git diff --check: PASS. No emulator/ADB install, physical-device, two-client LAN,
  Worker deployment or hosted smoke test.

Batch 4 remains OPEN. Authenticated Native gameplay command execution, authoritative event
generation/delivery, guest snapshot and RemoteHero convergence, publisher continuity and
transactional in-match leave/handoff remain unfinished. Do not enable LAN Start.

### Newly confirmed guest-Hero bootstrap dependency

Source review found a real dependency cycle which still blocks match readiness: JOIN_ROOM deliberately emits a lobby ROOM_STATE and only an available Native snapshot, but does not invent PLAYER_JOINED or a spawn. The roster projection contains class/readiness metadata, not a complete guest Native Hero. Meanwhile validateReadyProof, canStartMatch and buildCurrentSnapshotMessage call resolveHero for each member and require a valid materialized Hero. The next implementation must establish a secure ordering for initial world bootstrap and the authenticated guest Hero state, validate the state (including inventory/buff/item contracts) before creating the RemoteHero, and only then publish the full roster snapshot. Do not fix this by accepting raw guest state or by fabricating a spawn/event.


### Follow-up verification - lobby LEAVE contract (2026-12-02)

LocalRoomAuthorityTest.lobbyGuestLeaveUsesNativeCleanupWithoutWorldTickOrEvent now
passes (18/18). The normal complete Core run passed with 42 reports, 378 tests,
0 failures, 0 errors and 0 skipped. The new test checks that lobby leave calls the
Native cleanup port once, preserves the Native world sequence, creates no event batch,
delivers authenticated leave state and is idempotent on retry.

A separate invocation with --rerun-tasks failed before test execution in
:core:compileTestJava with widespread unresolved main-project symbols. The normal
:core:test invocation then passed. Treat forced full recompilation/classpath as
an outstanding Gradle verification issue, not as a failing test. The follow-up is
test-only; Android APK evidence above remains current for production code.

### Verification addendum - 2026-12-02 (lobby LEAVE replay contract)

`LocalRoomAuthorityTest.lobbyGuestLeaveUsesNativeCleanupWithoutWorldTickOrEvent` now covers the real authority LEAVE path in the LOBBY state. It asserts the native port is called once with `inMatch=false`, no `EVENT_BATCH` or sequence increment occurs, only remaining room members receive `PLAYER_LEFT`, the departing peer is removed from the room projection, and the authenticated connection remains available for an idempotent request retry (without rerunning cleanup).

The targeted `LocalRoomAuthorityTest` run passed 18/18. The resulting full JUnit XML set contains 42 reports / 378 tests / zero failures, errors or skips. Gradle's test-result finalization then failed to find its transient in-progress binary; a later retry could not initialize the FileLockContentionHandler because of a local bind collision. These are runner/reporting issues after or before test execution, not failed JUnit cases; preserve this caveat when citing the aggregate result. The Android Debug APK remains verified at 37,162,255 bytes, SHA-256 `88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02`.

### Verification addendum - 2026-12-03 (real TCP/UDP transport integration)

LANLocalRoomAuthoritySocketIntegrationTest now exercises the real LAN socket transport against LocalRoomAuthority: two guest TCP sockets complete the server SESSION handshake and out-of-band invitation challenge/proof/acceptance, send authenticated JOIN_ROOM frames, receive correlated ACKs and recipient-keyed signed ROOM_STATE, and demonstrate that a non-member cannot receive another member's roster. The test then sends an unsigned READY frame and verifies only that peer is removed while the host and second guest remain active. The UDP integration sends a real datagram from the announcer seam and checks that the bounded discovery receiver decodes the host advertisement.

The complete normal :core:test invocation passed: 43 JUnit XML reports / 380 cases / zero failures, errors or skips. The new socket integration passed 2/2. Android Debug assembly also succeeded (46 actionable tasks: 1 executed, 45 up-to-date); APK size 37,162,255 bytes and SHA-256 88BE85917E9250C83B138D848F31E3E2284144983B56C64DDF0AAD1283B12B02.

This validates the loopback TCP/UDP socket seam, not cross-device Wi-Fi broadcast. It does not create Native gameplay events or prove snapshot restoration, RemoteHero materialization, publisher handoff, or in-match leave. Keep LAN Start disabled pending those Native gameplay phases and real two-device validation.

### Verification addendum - 2026-12-03 (authenticated guest Native Hero bootstrap)

`SPDNativeRoomAuthorityPort.validateReadyProof` now binds a remote Hero proof to a connected
`RoomMemberInfo` in the current authoritative room roster and rejects class drift. The bounded
`NativeHeroBootstrapValidator` preflights the Hero and serialized class tree before Bundle
restore. A temporary RemoteHero is registered for native Actor/Buff restore and remains isolated
until the resulting class, combat/inventory projection and proof round-trip match. Only then does
the authority replace the roster placeholder, update RemotePlayer HP/HT/position/alive state, and
mark `nativeBootstrapVerified`; unsuccessful candidates are removed and cleaned. Subsequent READY
proofs cannot overwrite the attested Hero.

Room roster synchronization now materializes only RemotePlayer metadata, not an invented Hero.
The host snapshot excludes a guest who has not completed this bootstrap, while still supplying the
initial native floor and already verified players. Snapshot restoration uses the same bounded
validation and proof comparison before marking remote replicas verified. Local quickslot and
Potion/Scroll knowledge remain device-global; remote inventory restore is owner-scoped so it does
not overwrite the host's local QuickSlot map.

Full Core suite: 44 reports / 389 tests / 0 failures / 0 errors / 0 skipped. Combined
`:core:test :android:assembleDebug` passed (49 actionable tasks; 6 executed, 43 up-to-date).
The signed debug APK is 37,171,617 bytes, SHA-256
`3AC094D8324F6AC232CE8FD422BEE5DC8CAB92D84712C347EE32CEE4241AACFF`; v1/v2 signature checks
passed. No emulator/ADB, physical-device or two-client LAN run was performed.

This does not close the Native gameplay action/event bridge, live remote-Hero gameplay convergence,
secure reconnect/resume, publisher handoff, or in-match leave/disconnect. LAN Start stays blocked;
Batch 4 remains OPEN.


## Addendum - 2026-12-03 - production LAN host wiring now present; Native gameplay still absent

The 2026-12-01 Batch 3/adapter snapshots above are historical. Their statements that no
SetupScene callsite installs the local authority or that the production Native adapter is not
wired have been superseded by the current source:

- `MultiplayerSetupScene.startMultiplayerSession()` calls `configureLocalLanHost(...)` before
  the host TCP server starts.
- `MultiplayerManager.onConnected()` calls the local-host activation path, pins the Native seed,
  installs `LocalRoomAuthorityCommandPort`, and creates the room through the in-process authority.
- `WndMultiplayerLobby` exposes a host invitation-copy action; Guest Setup parses the invitation
  and enters through the authenticated LAN peer listener.
- `SPDNativeRoomAuthorityPort` now provides real lobby/world/READY/snapshot Native integration,
  and guest Hero bootstrap is validated before the remote replica becomes authoritative.

The remaining missing production contract is not transport setup; it is Native execution of a
remote member's gameplay intent. The current `Hero.act()`/`MultiplayerActionDispatcher` path is
bound to `Dungeon.hero`, while `RemoteHero.act()` deliberately remains passive. There is no
`commitNativeAction`/equivalent method in `NativeRoomAuthorityPort`, and no local-authority Native
producer for the existing ordered EVENT_BATCH consumer. Do not permit raw ACTION or trust a
client-supplied post-action Hero state. See `docs/multiplayer/LAN_NATIVE_GAMEPLAY_EXECUTION_GATE.md`
for the required actor-scoped execution, rollback, sequence/event, recipient delivery and test
contract. Until it passes, local LAN gameplay and Start remain disabled; in-match leave and
publisher handoff also remain fail-closed.


## Addendum - 2026-12-04 - partial actor-scoped floor-cell effect context

Implementation/test/documentation commit: 8655dd1782801abaee8aacc47fdb1962c97d5581 (local only; not pushed).

Level.occupyCell(Char) now carries the identity of the Hero entering a cell into the private
pressCell(cell, hard, activatingHero) path. For Hero occupants, trap/plant activation resolves
Swiftthistle.TimeBubble and TimekeepersHourglass.timeFreeze on that actor. The two-argument
private route and public pressCell(int) continue to use Dungeon.hero, preserving the existing
semantics for direct/item-driven cell presses and non-Hero occupants.

The trap branch invokes Dungeon.hero.interrupt() only when the activating Hero is that same local
Hero. A RemoteHero entering a trap therefore cannot clear the host's current action, key-hold state
or resting state. NativeCombatRuntimeIntegrationTest adds
remoteHeroTrapPressUsesItsOwnTimeBubbleInsteadOfTheHosts (including the non-interruption check)
and nonHeroCellPressRetainsTheLocalHeroTimeBubbleBehavior.

Verification on this source: full Core suite 44 JUnit XML reports / 394 tests / 0 failures /
0 errors / 0 skipped; :android:assembleDebug BUILD SUCCESSFUL (46 actionable tasks; 5 executed,
41 up-to-date). Debug APK is 37,176,833 bytes, SHA-256
02CBECEAA2EBECF0EDA207B21A1DF154B348E91502D2BD04E51B40EEE611DF53; apksigner v1/v2
verification passes. No device, emulator, ADB or two-client LAN run was performed.

This is only one actor-context extraction in the floor-entry chain. Hero.act() and
MultiplayerActionDispatcher remain Dungeon.hero-bound; other global Hero reads and subclass
occupancy/fall side effects remain; there is still no actor-scoped Native action executor, authority
action commit or EVENT_BATCH producer. Raw ACTION remains rejected and LAN Start remains disabled.
Batch 4 remains OPEN.


## Addendum - 2026-12-04 - actor-owned Rejuvenating Steps in base Level occupancy

Implementation/test/documentation commit: a9be7bfa17d7bb6e26cb4959fe4114e709d07ca5 (local only; not pushed).

The base Level.occupyCell(Char) Rejuvenating Steps branch now derives talent admission and point
counts from the Hero that actually occupies the cell. Furrow counter gain and cooldown duration
are actor-owned. Talent.RejuvenatingStepsCooldown.iconFadePercent() likewise resolves the Hero
owning the Buff through target, not the local process Hero.

The change preserves Native HighGrass.trample() and its class-dependent final terrain (Huntress
retains FURROWED_GRASS; Warrior leaves GRASS). Regeneration.regenOn() remains a shared floor-lock
check. Direct public cell presses and non-Hero occupancy retain the previous local-Hero fallback.

Two Native integration tests cover own talent points/counter/cooldown/icon projection and denial of
host-talent borrowing while preserving local-Hero behavior. The headless fixture creates a Noosa
Game singleton without an active Scene, restores prior Game/platform globals after the test class,
and attaches cursed Native Naturalism to suppress random grass drops in these tests only.

Verification: 44 JUnit XML reports / 396 Core tests / 0 failures / 0 errors / 0 skipped;
:android:assembleDebug BUILD SUCCESSFUL (46 tasks; 5 executed, 41 up-to-date). APK
37176619 bytes, SHA-256 86C591DE5E78B4716AC5997BEE4416D94324CCECA1D2B0BC0DBADC09897DD464; v1/v2 verification passes. No emulator/ADB or two-client LAN
run was performed.

This does not scope chasm/fall, level-specific boss occupancy/transition overrides, full movement,
Hero.act/dispatcher, authority action commit/rollback or EVENT_BATCH production. Raw ACTION remains
rejected, LAN Start remains disabled and Batch 4 remains OPEN.


## Addendum - 2026-12-04 - delayed pitfall victim type guard

Implementation/test commit: 6b52fb663461bdd7b4626757fe4d9f8f4a61a108 (local only; not pushed).
Permanent documentation checkpoint: 5828a900502afba90382a82392c6510148aa5217 (local only).

PitfallTrap.DelayedPit previously cast every non-local-Hero victim to Mob. RemoteHero extends Hero,
not Mob, so a delayed pitfall could throw ClassCastException when a remote player replica occupied
an affected cell. The new handleDelayedPitVictim(Char) method returns true only for the process-local
Dungeon.hero, routes actual Mob actors through the unchanged Chasm.mobFall path, and leaves a
non-local Hero untouched until a per-actor floor transition can be committed safely.

PitfallTrapTest covers remote-Hero no-cast/no-host-transition behavior, unchanged local-Hero fall
handoff and unchanged Mob Chasm death. Full Core: 45 JUnit reports / 399 tests / 0 failures /
0 errors / 0 skipped. Android Debug APK: 37176931 bytes, SHA-256 99F0EBF112823FB58333E33EA3AD1B78EBFB48B13E69E1C3D348B7AB1CE53F2A; v1/v2 verified.

This is a fail-closed crash guard only. It does not add remote fall support, and raw ACTION/LAN
gameplay remain disabled.


## Addendum - 2026-12-04 - Level subclass boss-occupancy identity audit

A source/callsite audit of every Level subclass occupyCell(Char) override found five implementations:

- CavesBossLevel, CityBossLevel and HallsBossLevel require exact ch == Dungeon.hero identity before calling their boss seal() paths.
- PrisonBossLevel requires the same exact identity before calling progress() in either START or FIGHT_PAUSE. progress() directly interrupts/repositions Dungeon.hero, changes the host camera, restores allies relative to the local Hero and performs shared Tengu/level/scene/music mutations.
- PrisonLevel updates Wandmaker quest music only when the occupant is the exact local Dungeon.hero.

These guards already keep a RemoteHero from directly starting a host boss encounter or changing the host prison quest-music branch. No source edit was warranted, and the guard must not be widened to instanceof Hero. Boss seal()/progress() methods still contain process-global and shared-world effects; those need a host-authoritative event/transaction contract before any remote actor is allowed to trigger them.

Each override still delegates to super.occupyCell(ch). The base Level actor context is partial, not a complete movement transaction: selected talent/trap-delay checks are tied to the occupying Hero, while base chasm/fall remains unsupported for non-local Heroes and shared terrain/trap/door effects remain world mutations.

This addendum records static source/callsite analysis only. No dedicated boss-level runtime test was added, and the existing base Level occupancy tests do not prove generated boss-level encounter behavior. No build, device test or exact-head CI is claimed for this documentation-only audit. Raw ACTION and LAN gameplay remain disabled.

## Addendum - 2026-12-04 - actor-aware cell-triggered trap activation

Implementation/test/docs commit: 52c48936440b586bd140b4c42f2572993e74cc6f (local only; not pushed).

The base cell-entry path now forwards the occupying Hero into Trap.trigger(Hero). The no-argument
trigger() remains a compatibility entry point that delegates with Dungeon.hero; the default
activate(Hero) hook calls the pre-existing abstract activate(), so non-opted-in traps preserve
their old Native behavior.

The opted-in effects are deliberately narrow:

- CursingTrap curses the Hero that occupied the trigger cell.
- GuardianTrap directs newly spawned Guardians toward that Hero.
- PitfallTrap attaches its DelayedPit Buff to the activating Hero.
- GeyserTrap recognizes RemoteHero as a Hero for its safe knockback direction selection.
- GrimTrap applies its 90%-HT cap to all Heroes; local-only sound/death/badge flow remains gated on
  exact Dungeon.hero.
- TimeFreeze and TimeBubble delayed callbacks pass their owner from Buff.target directly to the
  trap trigger. Calling Level.pressCell() again would re-enter delay admission and can defer the
  same trap again.

Tests: remoteHeroCellEntryPassesItsIdentityToTrapActivation,
legacyDirectCellPressKeepsTheLocalHeroTrapContext, and
pitfallDelayIsOwnedByTheHeroThatTriggeredTheTrap. Full Core: 45 reports / 402 tests /
0 failures / 0 errors / 0 skipped. Android Debug build passes; APK 37,177,136 bytes,
SHA-256 4F8CB84DDB7805AE8C257E6099A1BE6697C2A83BE59415450F1BDA40108CB355;
v1/v2 signature verification passes. No emulator/device/two-peer run or exact-head CI is claimed.

The actor hook is not a general promise that every trap is safe for RemoteHero. DisarmingTrap uses
process-global quickslot state; WarpingTrap reads Dungeon.hero and resets shared visited/mapped
state; several projectile/rockfall/explosive traps keep local-Hero-only death/badge effects.
Door/terrain mutations and Chasm floor transitions remain shared-world or host-only operations.
Remote pit ownership is correct, but the delayed fall still does not transition a guest. No
Dungeon.hero swap, Native MOVE, authority action transaction, rollback or EVENT_BATCH producer
was introduced. Keep raw ACTION and LAN gameplay disabled.

## Addendum - 2026-12-04 - shared Door and Chasm transition boundary

Audit base HEAD e43c9c921b97a99c588a9cb96926351bdbc0c6d9. Door-close regression commit:
3104ab89eeb2a336becf50e7b35b5ea5fc76a3f9 (local only). Documentation checkpoint: 56b89858e3f8c18600d2417603a077a60b8f21ba.

Door.enter/leave are global terrain changes. The complete native world snapshot contains tile
terrain and flags; the server movement validator permits DOOR-to-OPEN_DOOR only at the destination
cell and OPEN_DOOR-to-DOOR only at the source cell, with native Terrain.flags verification. A
remote PLAYER_MOVED application updates the RemoteHero position/sprite without invoking
Char.move/Level.occupyCell again, so the remote replica does not reopen/close the door locally.
The publisher's accepted full snapshot synchronizes the shared tile.

The new server test covers closing an open door when leaving its source cell. It complements the
existing opening-door, unrelated-terrain rejection and native Chasm fall/safe-landing tests.
Focused tests pass 3/3; full direct Vitest passes 11 files / 509 tests / 0 failures.

Chasm FALL remains a shared floor transition, not individual remote falling. The authenticated
intent is checked against trusted player/level state, a connected publisher must provide the
destination snapshot, and all connected living participants must report compatible transition
readiness and a safe shared landing before the server commits the next depth and player states.
Each client then moves its own local Dungeon.hero to the common transition cell and runs the
existing InterlevelScene fall path.

Chasm jump prompt still uses static UI confirmation; heroFall/heroLand/InterlevelScene are
Dungeon.hero-bound. RemoteHero.act remains passive and base occupancy fails closed for a remote
pit occupant. Do not swap Dungeon.hero or change Door into a per-player action.

At the earlier Batch 5 checkpoint, npm test exited in its pre-Vitest protocol enum validator: protocol/schema.json is
missing ROOM_AUTH_CHALLENGE, ROOM_AUTH_RESPONSE, ROOM_AUTH_ACCEPTED,
ROOM_AUTHENTICATED_FRAME, ROOM_AUTHENTICATED_DELIVERY and HERO_SELECT values present in Java
MessageType. Direct Vitest nevertheless passes all 509 tests. This unrelated enum/schema mismatch
was subsequently resolved in Batch 6 by aligning the schema enum and explicit Worker/Android message direction classifications.

No Door/Chasm source change was necessary. Native MOVE, remote fall and LAN Start/gameplay remain
disabled; no device or two-peer acceptance was performed.

## Addendum - 2026-12-04 - canonical protocol enum and control-message direction

Implementation/test commit: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850 (local only). Documentation checkpoint: e972469829b60a431454157737e999b7e7944629.

The six values added to Java MessageType after the LAN authentication and lobby command work are
now present in protocol/schema.json in exact enum order:
ROOM_AUTH_CHALLENGE, ROOM_AUTH_RESPONSE, ROOM_AUTH_ACCEPTED,
ROOM_AUTHENTICATED_FRAME, ROOM_AUTHENTICATED_DELIVERY and HERO_SELECT.

Their presence in the canonical schema does not make them Worker ingress:
- Worker keeps its 12 explicitly inbound message types unchanged.
- All six are classified as known non-inbound values and receive correlated
  UNSUPPORTED_MESSAGE_TYPE errors if submitted as Worker requests.
- Android MessageRouter explicitly treats them as non-routed control/client-command types. The
  relevant LAN authentication frames are handled by MultiplayerManager or the local peer listener;
  they do not reach RemotePlayerActionReceiver. HERO_SELECT remains unsupported by the Worker.

Regression coverage verifies every known non-inbound Worker type returns a correlated
UNSUPPORTED_MESSAGE_TYPE, and the Android generic router does not create RemoteHero replicas or
request gameplay resync for any of the six.

Verification after the fix: Phase 10 enum contract 31 message types / 23 action types;
routing contract 12 inbound / 19 non-inbound / 23 ACTION branches / 31 Android route decisions;
full server npm test 11 files / 509 tests / 0 failures. Full Core 45 reports / 402 tests /
0 failures/errors/skips. Android Debug APK 37,177,235 bytes,
SHA-256 09CA4F4ED3B51147419E020E67BCC878990BA2E2B97C833CB7701579C3524A08;
apksigner v1/v2 verified. No local.properties, emulator or physical-device run was created/performed.

This is a protocol vocabulary and directionality repair only. It does not implement the HERO_SELECT
Worker handler, enable raw ACTION, create an actor-scoped MOVE transaction or enable LAN gameplay.

## Addendum - 2026-12-04 - Native MOVE actor-context feasibility audit (Batch 7; no implementation)

Audit code baseline: 1d66d015f4e4c0592bd0449ea2f8bb2752fb5850. Documentation commit: 9c648c2f6b37adb8dfebf740ddbd72330d76369f (local only). Documentation-only audit; no Java or
Worker source changes were made.

The current movement producer is not a remote-player executor. Hero.act captures a movement
baseline only for the exact local Dungeon.hero. After SPD performs the local move, it calls
MultiplayerActionDispatcher.onNativeMovementStep, which reads Dungeon.hero again, sends MOVE, and
publishes a full native LEVEL_DATA snapshot. MultiplayerManager guards that legacy frame path with
canSendLegacyGameplayTransportMessage(); this is an Internet legacy path, not the local LAN
authority transaction.

RemoteHero.act remains passive. Hero.getCloser is private and has actor-oriented path selection,
but it requires fieldOfView. The normal Hero.act initializer binds the local Hero to
Dungeon.level.heroFOV; RemoteHero never runs it. getCloser and the subsequent search(false) need
an explicit, actor-owned FOV. search(false) also mutates discovery/mapping state and must be part
of a future world transaction.

The native movement path is not safe to expose directly:
- The pit branch uses static Chasm.jumpConfirmed/heroPos and Chasm.heroFall, which transitions
  Dungeon.hero. There is no per-actor pit/floor transition.
- Level.occupyCell hard-presses cells for every Hero. Actor-aware Trap.trigger(Hero) covers only
  an explicit subset of traps; other traps still have legacy host assumptions.
- Plant.trigger() reads Dungeon.hero for Nature's Aid. Earthroot's Warden path also uses
  Dungeon.hero. Fadeleaf can initiate an InterlevelScene transition. HighGrass, secrets/search,
  terrain and drops can mutate shared state.
- A call to getCloser or Char.move would therefore run Native side effects that are not all
  scoped to the authenticated RemoteHero and are not yet represented in a commit/rollback event.

The LAN room command allowlist still accepts lifecycle commands only. ACTION, LEVEL_DATA and
LEVEL_READY are excluded. LocalRoomAuthority.NativeRoomAuthorityPort currently exposes world,
readiness, snapshot, publisher-disconnect and player-leave operations, but no commitAction method.
LANLocalRoomAuthorityPeerListener authenticates and unwraps messages before passing them to that
lifecycle-only authority. The existing EVENT_BATCH router is a client-side consumer; it is not a
native local authority event producer.

Focused guard verification: LocalRoomAuthorityTest passes 19/19, zero failures/errors/skips.
Its authenticatedMemberCannotSubmitLegacyGameplayOrAuthorityDeliveryFrames regression remains
green, proving raw ACTION and client-forged authority output are still rejected. This is not
movement acceptance and adds no successful MOVE test.

Required seam before enabling a guest MOVE:
1. Bind the authenticated session to its verified RemoteHero and validate alive state, supported
   mode, floor, position, seed and world sequence on the render thread.
2. Execute an actor-scoped Native movement step with explicit FOV and a fail-closed allowlist of
   traps, plants, terrain mutations and transitions that are safe for that actor.
3. Capture the acting Hero and all affected shared world state, including scheduler, buffs,
   terrain, heaps, loot, mappings and sequence; restore the complete baseline on any failure.
4. Produce server-authored contiguous events only after Native execution and side-effect capture
   succeed; atomically commit the receipt and new world sequence.
5. Send a correlated ACTION_ACCEPTED receipt and recipient-bound EVENT_BATCH deliveries to every
   connected player, including the host-local view. Exact retries must be idempotent.

Do not call Hero.act/getCloser on RemoteHero, temporarily replace Dungeon.hero, simulate pathing
in multiplayer glue or enable raw ACTION as a shortcut. Keep RemoteHero.act passive and LAN
Start/gameplay disabled until the full transaction exists and is tested. No device/two-peer LAN or
exact-head CI was run in this audit.

## 11. Addendum - 2026-12-04 - Native MOVE output contract scaffold (no executor)

Implementation/test/docs commit: d021e53eb1471fb61e1170d4aef3ffd9d833449f (local only).

The NativeRoomAuthorityPort now exposes commitMove(NativeMoveTransaction.Request) as a default method returning null. This preserves source compatibility for existing test fakes and keeps every unimplemented production port fail-closed. SPDNativeRoomAuthorityPort does not override it, and LocalRoomAuthority.handle does not call it. ACTION remains outside RoomAuthorityProtocol.isClientCommand() and continues to receive UNSUPPORTED_ROOM_OPERATION.

NativeMoveTransaction.Request binds the authenticated player/request identity to the expected seed, sequence, depth, branch, publisher ID/term and source/destination cells. Commit accepts only a complete post-action WorldState with the same floor and publisher identity, publisherReady true, no transition pending and exactly the next sequence. It also validates a correlated SERVER ACTION_ACCEPTED and a one-row SERVER EVENT_BATCH containing the same PLAYER_MOVED actor/fromPos/pos result.

This is a result-envelope contract, not a native execution or rollback mechanism. It cannot prove the actor was really moved or that all SPD side effects were restored on failure. The production port still needs a verified RemoteHero lookup, actor-owned FOV, pre-mutation hazard admission, a complete mutation journal/rollback boundary, server-authored event construction and recipient-bound delivery. Until then no gameplay ACTION is admitted and the LAN Start/gameplay gate remains closed.

Focused verification: NativeMoveTransactionTest 11/11 and LocalRoomAuthorityTest 19/19 pass together, zero failures/errors/skips. This addendum makes no claim for full Core, Android APK, Worker, device, two-peer LAN or exact-head CI acceptance.

## 12. Addendum - 2026-12-04 - actor-owned FOV and read-only MOVE preflight (no executor)

Implementation/test/docs commit: bfa0ebbbf7fae51a5f7e5e867fda2b8c05c02445 (local only).

RemoteHero now has refreshNativeFieldOfView(), which invokes the real Level.updateFieldOfView() using a dedicated Char.fieldOfView buffer. It does not call Hero.act(), observe the local hero, or mutate Level.heroFOV. The caller must run on the game/render thread and must already have authenticated and bound the RemoteHero to the active Native level.

Level.updateFieldOfView now asks EyeOfNewt.visionRangeMultiplier(Hero) for Hero vision. The overload resolves the trinket from the passed Hero's own belongings, avoiding host inventory leakage into remote FOV. MindVision/heroMindFov remain local-Hero-only, and Item.buffedLvl still contains the original Dungeon.hero-based Degrade behavior.

NativeMoveStepPreflight is a pure read-only precondition check for a single adjacent visible EMPTY/EMPTY_SP floor cell from plain floor to plain floor. It denies unsupported actor state, non-adjacency, unsupported terrain, unseen/occupied cells, traps, plants, heaps and active Blob effects. It calculates target visibility into a request-local scratch array and does not replace or write RemoteHero.fieldOfView. It does not invoke the Native move or occupancy pipeline, spend scheduler time, mutate persistent actor/world state, capture rollback, advance sequence or construct event output. It is not yet called by LocalRoomAuthority or SPDNativeRoomAuthorityPort.

Verification: focused preflight/FOV tests 5/5; full NativeCombatRuntimeIntegrationTest class 104/104, zero failures/errors/skips. This is not movement acceptance. Raw ACTION and LAN Start/gameplay remain disabled pending actor-scoped Native execution, complete mutation journal/rollback, event/sequence commit and recipient-bound delivery.

## 13. Addendum - 2026-12-05 - reject unjournaled Native movement modifiers (no executor)

Batch 10 extends NativeMoveStepPreflight with three actor-state fences:

- ACTOR_VERTIGO_ACTIVE: the Native Char.move() path can redirect the intended step to a randomized neighbor.
- ACTOR_GREATER_HASTE_ACTIVE: the Native Hero.getCloser() path consumes one GreaterHaste charge using spendMove().
- ACTOR_FREERUNNER_MOVEMENT_EFFECT: the Native Hero.getCloser() path grants/updates Momentum for the Freerunner subclass.

The first rollback journal does not yet capture/restore those mutations. Rejecting the state is therefore safer than permitting a transaction whose expected position, buff inventory or buff value could diverge. The regression nativeMovePreflightRejectsUnjournaledMovementModifiers checks each rejection and confirms an otherwise valid actor is accepted after all three modifiers are removed.

Verification: focused preflight/FOV test selection 6/6; full NativeCombatRuntimeIntegrationTest class 105/105, zero failures/errors/skips. This is not the complete Core suite and does not claim movement acceptance.

No Native executor, scheduler spend, Char.move(), Level.occupyCell(), rollback, event/sequence producer or recipient delivery was added. SPDNativeRoomAuthorityPort still inherits commitMove()'s fail-closed null default and raw ACTION remains rejected.

## 14. Addendum - 2026-12-05 - Actor scheduler and render-thread boundary (source audit; no executor)

GameScene.update runs on the Render Thread and starts/notifies a separate SHPD Actor Thread that calls Actor.process(). Actor.process picks current under synchronized(Actor.class) and then runs acting.act() outside that monitor. The scheduler's now is global and Actor time/cooldowns are mutable.

LocalRoomAuthority.handle requires NativeRoomAuthorityPort.isOnGameThread(), which is the render thread. A direct future SPDNativeRoomAuthorityPort.commitMove() would therefore mutate a RemoteHero from the render thread while the Actor Thread can be acting on it or can start a new turn. Actor.processing() is only a read of the volatile current; it is not a lock/reservation and cannot close this race. GameScene.waitForActorThread() only waits for a bounded interval and then checks Actor.processing(); it does not retain a reservation, and GameScene.update can notify the actor thread again.

Hero movement cost is not a pure time calculation: Hero.speed() updates HeroSprite.sprint() presentation, and Hero.spend() applies Slow/Chill/Speed scaling on top of Actor time. The future transaction must perform actor mutation and scheduler spend at a serialized actor-thread boundary, then hand the immutable result back to the render thread to validate room world identity and create/deliver the accepted event.

No code was changed by this audit. Before adding Native MOVE journaling/execution, implement and test an actor-thread mailbox/lease (or equivalent explicit scheduler barrier). Do not treat Actor.processing() as synchronization and do not mutate scheduler time from the render thread.

## 15. Addendum - 2026-12-05 - Native actor command mailbox foundation (standalone; scheduler integration pending)

NativeActorCommandMailbox now provides a bounded, actor-identity-scoped queue for a future native command executor. It accepts at most one pending or in-flight command per RemoteHero, applies a configurable global outstanding-command cap (default 32), and only consumes work when runForActor is invoked by the exact owner Actor thread for the matching object identity.

The operation result is handed to the supplied render-thread executor. Its in-flight slot remains reserved until the completion callback returns, then the slot is released and the Actor thread monitor is notified. Dispatcher rejection also releases the slot and reports the failure. Closing the mailbox rejects later submissions and dispatches cancellation for commands that have not started; already-running work is allowed to finish, so any future caller must still validate scene and session identity before applying a result.

Focused verification:
- NativeActorCommandMailboxTest: 6 tests / 0 failures / 0 errors / 0 skipped.
- Covered exact actor identity, owner-thread enforcement, render-dispatch completion, duplicate/capacity rejection, pending cancellation, operation-failure delivery and render-dispatch rejection cleanup.
- Command: gradlew.bat :core:test --tests com.shatteredpixel.shatteredpixeldungeon.multiplayer.NativeActorCommandMailboxTest --no-daemon --console=plain --max-workers=1.

This is a tested standalone synchronization primitive only. It is **not yet bound to the production Actor.process() scheduler or GameScene lifecycle**; the current Actor.bindNativeActorCommandMailbox method is not called. The mailbox has no production submit path, no movement operation, no rollback journal, and no Native event/sequence/delivery commit. It does not authorize ACTION or MOVE; the existing fail-closed gameplay gates remain unchanged.

## 16. Addendum - 2026-12-05 - conditional Native actor render-completion wait (part 1)

NativeActorCommandMailbox now exposes awaitRenderCompletion(RemoteHero). It is restricted to the exact owner Actor thread and waits on the Actor thread monitor while the matching RemoteHero remains in the in-flight map. A pending-but-not-consumed command is rejected rather than treated as completed.

The wait uses a condition loop: each wake rechecks the actor-specific in-flight reservation while holding the Actor thread monitor. This is necessary because GameScene.update periodically notifies that same monitor; periodic or spurious notifications do not release the Actor thread while the render callback still owns the reservation. On the normal dispatch path, the callback's existing finally block removes the in-flight entry and notifies the Actor thread only after the callback body has returned.

NativeActorCommandMailboxTest adds a concurrency regression that blocks the render callback, sends six monitor notifications, proves the Actor thread remains parked through all six, then allows the callback to return and verifies the Actor thread resumes only after the in-flight reservation reaches zero. The test also rejects waiting from a non-owner thread and verifies that a still-pending command is not mistaken for a completed command.

Scope boundary: this is only the conditional wait primitive. It is not yet wired into Actor.process() or GameScene; no ACTION/MOVE admission, scheduler integration, failure-terminal semantics, session guard, movement, rollback journal, event/sequence commit or recipient delivery is implemented here. Current dispatcher-rejection cleanup still releases the slot and is intentionally left for part 2 (fail-closed completion failure handling).

Verification closeout: follow-up test/documentation commit f06d015f982da399fe994849c9498315611b29fa passed exact-head GitHub Actions run 47525041065 (all three jobs: backend tests/build, Durable Object SQLite rollback/eviction, and Android debug compile). The Android job ran :core:compileTestJava, :core:test, :core:headlessTest and :android:assembleDebug successfully; Gradle reported BUILD SUCCESSFUL with 61 actionable tasks. The first CI attempt e3960daf27e11c154d5186dc54bfbcadf7da759b failed only because the new test lambda did not catch InterruptedException; the follow-up commit added the catch and passed. No aggregate JUnit test count is claimed because the workflow log did not print one.


## 17. Addendum - 2026-12-05 - Native mailbox terminal completion failures (part 2)

The mailbox now distinguishes ordinary closure from an unreliable completion path. It retains the first terminal failure, marks itself closed, atomically clears not-yet-started commands, removes the affected in-flight reservation, and notifies the owner Actor thread. awaitRenderCompletion checks the terminal failure before returning for an empty in-flight slot, so the scheduler receives an explicit IllegalStateException with the original cause instead of treating dispatcher rejection or callback failure as success.

Render dispatch rejection and completion/cancellation callback exceptions enter the same terminal path. Pending commands are returned through cancellation callbacks on the render dispatcher. A secondary failure while dispatching those cancellations is reported without replacing the original terminal cause. A normal operation exception remains a result delivered to the completion callback; it is not automatically classified as a mailbox infrastructure failure because the later transaction layer must decide whether it was safely rolled back.

Regression coverage:
- Dispatcher rejection: closes the mailbox, clears the reservation, causes awaitRenderCompletion to throw with the RejectedExecutionException cause, and rejects retry.
- Completion callback exception: wakes a blocked Actor waiter with the original callback cause, closes the mailbox, cancels queued commands, and rejects subsequent submissions.
- Existing operation-failure delivery remains non-terminal when the completion callback successfully handles the failure.

Scope: part 2 makes mailbox completion fail closed. It is not yet wired into Actor.process() or GameScene. The next integration must deliberately handle the terminal exception by stopping the Actor scheduler rather than allowing normal turns to proceed. No Native MOVE, rollback journal, event/sequence commit, recipient delivery or ACTION/MOVE enablement is introduced.


### Part 2 follow-up - suppress completion callbacks queued before terminal failure

The render dispatcher is the serialized game/render thread. Each queued command completion now checks the retained terminal-failure state immediately before invoking its completion callback. If an earlier callback has already failed, later callbacks that were queued before that failure are skipped and their in-flight reservations are released; they cannot continue mutating room state after the mailbox has failed closed.

NativeActorCommandMailboxTest adds terminalFailureSkipsAlreadyQueuedCompletionCallbacks. It queues two actor completions, forces the first to throw, then proves the second callback body is never invoked, its reservation is released, its waiter observes the original terminal cause, and new commands remain rejected.


### Part 2 concurrency hardening - linearize completion callbacks with terminal failure

Command completion callbacks now enter a shared completionLock. The terminal-state check and callback body are serialized as one section. When another path records a terminal mailbox failure, any completion callback queued behind the currently active callback observes the terminal state before its callback body is invoked and is skipped. A callback that already entered its serialized section is ordered before the terminal transition and is allowed to finish; no later callback may pass the check.


### Part 2 exact-head verification closeout

The terminal-failure propagation and queued-callback admission serialization code at SHA 3ddc7dccdbbb1c19948ce14e46bf4b1e64afe223 passed GitHub Actions run 47526341006. Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile all succeeded. The Android Gradle job ran :core:test, :core:headlessTest and :android:assembleDebug and reported BUILD SUCCESSFUL with 61 actionable tasks. NativeActorCommandMailboxTest contains nine @Test declarations; the workflow did not expose a total JUnit XML count.

Part 2 is complete at the mailbox boundary: dispatcher rejection and completion callback exceptions produce a retained terminal failure, close the mailbox, cancel queued-but-not-started commands, wake waiters with the original cause, and suppress queued completion callbacks that have not begun. Production Actor.process()/GameScene integration remains part 3.


## 18. Addendum - 2026-12-05 - Native mailbox stale-context callback fence (part 4 groundwork)

NativeActorCommandMailbox now accepts an optional BooleanSupplier context guard. Existing constructors
remain source-compatible and default to a valid context. A guarded mailbox checks the supplier before
starting a command and immediately before invoking either its render completion callback or a queued
cancellation callback.

When the guard reports that the owning context is stale, invalidateContext() serializes with callback
admission, permanently closes the mailbox, clears pending and in-flight reservations without invoking
callbacks, and wakes the Actor-thread monitor. Already-queued completion/cancellation runnables also
re-check the guard at execution time, so work queued before invalidation cannot call into the expired
context. Guard exceptions enter the existing terminal-failure path rather than being treated as valid.

NativeActorCommandMailboxTest adds three regressions:
- staleRenderCompletionIsDiscardedAndReleasesReservations: expires the context after an operation is
  queued for render completion and verifies the callback is skipped and all reservations are cleared.
- invalidContextPreventsPendingCommandFromStarting: expires the context before Actor-thread consumption
  and verifies the queued operation never runs.
- staleQueuedCancellationCallbackIsDiscarded: closes with a queued cancellation, expires the context,
  and verifies the cancellation callback is suppressed.

Boundary: this is the mailbox-level stale-context fence. The production GameScene creation path must
still supply a guard that captures both the exact owning GameScene identity and MultiplayerManager
sessionGeneration, and GameScene.destroy() must call invalidateContext() before waiting for Actor-thread
shutdown. That wiring depends on the pending part 3 Actor.process integration; this addendum does not
claim stale-scene/session protection is active in gameplay yet. No movement, rollback journal,
EVENT_BATCH/sequence commit, recipient delivery or ACTION/MOVE enablement is added.


### Part 4 follow-up - make context invalidation observable to Actor waiters

Explicit invalidateContext() now records a distinct contextInvalidated state. awaitRenderCompletion
checks this state before the in-flight predicate and throws
NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED; runForActor likewise rejects consumption after
invalidation. The queued completion/cancellation callbacks check both the current guard and the
explicit invalidation state. This prevents a waiter from treating reservation cleanup during
scene/session teardown as successful completion.

NativeActorCommandMailboxTest adds contextInvalidationWakesActorWaiterAsFailure. It holds the
Actor thread in awaitRenderCompletion, invalidates the mailbox, verifies the waiter wakes with the
dedicated context-invalidated error, and then verifies the completion already queued for rendering
is suppressed.


### Part 4 exact-head verification closeout

- Implementation/test/docs commit `9b27ff781980dd38e4df2158e17e12297f8bb6d6` passed exact-head
  GitHub Actions run [47529873271](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47529873271).
- The context-invalidation waiter hardening commit
  `97636d9bf7fdbab17e16ab389dcaba68b5773f2f` passed exact-head run
  [47530061486](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47530061486).
- Both runs passed Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android
  debug compile. The latest Android log confirms `:core:test`, `:core:headlessTest`,
  `:android:assembleDebug`, `BUILD SUCCESSFUL`, and 61 actionable tasks.
- NativeActorCommandMailboxTest now declares 13 test methods; CI did not provide an aggregate JUnit
  count, so no total is inferred.
- This closes only the mailbox-level stale-context fence. Production GameScene identity and
  sessionGeneration capture, teardown invalidation wiring and Actor.process integration remain
  pending part 3/4 integration. No gameplay ACTION/MOVE was enabled.


## 19. Addendum - 2026-12-05 - Production Actor scheduler and GameScene mailbox binding (part 3)

Actor.process captures the mailbox bound to its owner thread and checks its health before selecting
another actor. After the existing RemoteHero.act() returns true, the scheduler consumes only a
command keyed to that exact RemoteHero identity. RemoteHero.act() itself remains unchanged and
continues to spend exactly TICK. When a command is consumed, Actor.process retains current as the
waiting actor while awaiting the render-thread completion callback; it then yields before selecting
another actor. Interrupted mailbox waits preserve the actor-specific condition and re-enter the wait.

GameScene creates one mailbox for each new Actor thread. Its context guard captures the exact
GameScene instance, current Level identity and MultiplayerManager sessionGeneration. Scene teardown
invalidates the mailbox before waiting for Actor-thread termination. Terminal mailbox failures stop
the scheduler and prevent GameScene.update() from restarting it in the same scene; ordinary context
invalidation stops the old thread without latching a permanent failure. Teardown waits for actual
Actor-thread exit, while pause continues to wait only for the active actor turn to become idle.

Regression coverage:
- actorProcessWaitsForRenderCompletionAfterRemoteHeroTick drives the real Actor.process() loop,
  proves exactly one TICK is spent before operation execution, and verifies Actor.processing stays
  true until the render callback returns.
- actorProcessStopsAfterNativeMailboxTerminalFailure rejects render dispatch and verifies the
  real scheduler stops while preserving the spent TICK.

No production submitter is connected to user/network actions. No Native MOVE/ACTION executor,
rollback journal, EVENT_BATCH/sequence commit, recipient-bound delivery or LAN Start enablement is
added. The scheduler barrier is infrastructure only.


### Part 3 follow-up - preserve the distinct lifecycle invalidation signal

The owner-thread wait now throws NATIVE_ACTOR_COMMAND_CONTEXT_INVALIDATED when the mailbox was
explicitly invalidated by scene/session teardown. The separate
NATIVE_ACTOR_COMMAND_TERMINAL_FAILURE signal remains reserved for a retained infrastructure failure.
This distinction prevents normal scene teardown from being latched as a permanent scheduler failure.
The existing contextInvalidationWakesActorWaiterAsFailure regression asserts the exact lifecycle
message.


### Part 3 concurrency follow-up - linearize actor command admission with lifecycle invalidation

runForActor now serializes the transition from pending to inFlight with invalidateContext() using
the completion lock. This gives scene/session teardown a defined ordering: a stale command is either
rejected before it is admitted, or it was already admitted as in-flight and may finish its Native
operation while its render callback is suppressed by the lifecycle guard. This closes the gap
between the earlier context preflight and the actual pending-to-inFlight transition.


### Part 3 headless scheduler-test compatibility

Actor.process now treats a missing Game singleton as "not currently switching scenes" for its
scene-switch preflight. This is only relevant to isolated/headless Core tests; in the running game
Game.instance is present and the existing Game.switchingScene() guard remains authoritative.
This allows the production scheduler loop itself to be exercised in a plain JVM without
constructing a full LibGDX application.


### Part 3/4 production integration exact-head verification closeout

- Production Actor scheduler / GameScene binding code is at SHA
  `763f41b2a56ed5c58ff081f1198296a0da5fb38a`, with lifecycle signal correction
  `b939dd1c6ea19774249153a1069350b3e2706d4a` and atomic command-admission follow-up
  `a17cecbeec172167607a81ca53ed1a478bfe273b`.
- A first exact-head run on `a17cecbe` exposed two Core test failures because
  `Game.switchingScene()` assumes a non-null Game singleton in isolated tests. Commit
  `f1653321759a9034a83906753bb9d4c07568bbb4` made the Actor scheduler preflight null-safe for
  headless tests while preserving the real runtime switching-scene check.
- Exact-head run [47534074057](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47534074057)
  passed all three jobs: Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android
  debug APK compile. Android Gradle ran `:core:test`, `:core:headlessTest` and
  `:android:assembleDebug`, then reported `BUILD SUCCESSFUL` with 61 actionable tasks.
- NativeActorCommandMailboxTest declares 15 tests. The successful CI log did not print an aggregate
  JUnit count, so no combined total is inferred.
- This verification closes the scheduler/mailbox infrastructure integration only. It does not
  authorize any production multiplayer action submitter, movement, rollback, event commit,
  recipient delivery, or LAN gameplay enablement.


## 20. Addendum - 2026-12-05 - Native MOVE mutation journal primitive (Batch 11-A; no executor)

Added `NativeMoveMutationJournal` as a thread-confined compensation coordinator. A caller supplies
the complete before-image restoration and registers it before running the forward mutation.
Compensations execute in reverse registration order. The journal attempts every compensation;
any failure latches ROLLBACK_FAILED, exposes the failed mutation labels and prevents a later commit.
Closing an open journal rolls it back; committing clears the compensations only after the caller's
full validation path accepts the transaction.

The journal is deliberately confined to its creation thread. An Actor-thread journal cannot be
committed or rolled back from the Render-thread completion callback. A future Native MOVE bridge
must send the Render-thread validation decision back to the owner Actor thread before finalizing.
The class does not capture Native SPD objects automatically; a real caller must register complete
restorations for every changed Hero/Char, Actor scheduler, Level occupancy, Buff, sprite and other
side effect. An incomplete before-image is not a safe transaction.

Eight tests cover reverse-order restoration, a forward mutation that partially changes state and
then throws, automatic rollback on close, commit without rollback, continuing after a failed
restoration, sticky rollback-failure state, owner-thread confinement, and invalid registration.
This is infrastructure only. No production caller is wired, no SPD movement is performed,
NativeMoveStepPreflight remains read-only, NativeRoomAuthorityPort.commitMove remains default-null,
and SPDNativeRoomAuthorityPort still has no executor. No room sequence/event, ACTION_ACCEPTED,
EVENT_BATCH or recipient delivery is produced; raw ACTION/MOVE and LAN gameplay remain disabled.


### Batch 11-A exact-head verification closeout

- Implementation/test/docs SHA: `e603f834a387a8a438270a78931b4dd76be2db75`.
- Exact-head GitHub Actions run
  [47535116134](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47535116134)
  passed Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android debug APK compile.
- Android ran `:core:test`, `:core:headlessTest` and `:android:assembleDebug`; Gradle reported
  `BUILD SUCCESSFUL` with 61 actionable tasks. The log did not print an aggregate JUnit count.
- This closes the journal primitive and its unit-test slice only. No Native SPD state capture,
  production caller, rollback coverage of real actor/world objects, event/sequence or peer delivery
  is implemented. Keep ACTION/MOVE fail-closed.


## 21. Addendum - 2026-12-05 - Native MOVE sprite-state preflight fence (Batch 11-B groundwork)

Source audit of the restricted plain-floor path confirmed that Hero.move() delegates to Char.move(),
which updates the actor position and calls Level.occupyCell(). The occupancy path can execute
environmental effects and pressCell() can trigger terrain, traps, plants and webs. The existing
preflight therefore continues to require plain EMPTY/EMPTY_SP cells, no trap/plant/heap, and no
active blob volume at the destination; Vertigo, Greater Haste and Freerunner remain rejected.

The animation path CharSprite.move() creates a PosTweener and calls parent.add(). It cannot be
invoked safely when the RemoteHero has no live linked sprite, a detached sprite, or an already
running motion. NativeMoveStepPreflight now rejects those cases with
ACTOR_SPRITE_UNAVAILABLE / ACTOR_SPRITE_MOVING. Six focused tests cover missing/detached/destroyed
sprites, wrong actor linkage, an in-progress motion, and a valid live stationary sprite in a Group.

Additional transaction requirements from the audit:
- capture RemoteHero position and its Actor cooldown after the scheduler has already spent the
  normal RemoteHero TICK; a failed MOVE must not refund that tick;
- capture sprite identity, position, visibility, facing and motion state, and cancel any partially
  created tween before restoring the source position;
- restore the RemoteHero's actor-local FOV by recalculating it from the restored source position;
- use a movement path that does not run Hero.speed() as a preflight getter because Hero.speed()
  mutates HeroSprite sprint presentation;
- avoid irreversible movement audio before authoritative acceptance; the future adapter must not
  invoke the travelling sound path while the move is still provisional;
- recheck exact Level/scene/session identity before commit and keep the journal Actor-thread confined.

This is still a preflight safety fence only. No before-image capture, mutation caller, Native MOVE
execution, rollback of real SPD objects, event/sequence commit or peer delivery is implemented.


### Batch 11-B follow-up - preserve preflight rejection priority

The first sprite gate placement ran before terrain/modifier checks and masked their more useful
specific rejections in existing integration tests. The gate now runs last: invalid actor state,
unsupported terrain, occupancy, traps, plants, heaps and blob effects retain their dedicated
rejection values; a sprite-less/moving actor is rejected only when the requested step is otherwise
valid. The two integration cases that expect an otherwise-valid step now attach a live linked
CharSprite to a Group, matching the production requirement. The safety rule itself is unchanged.


### Batch 11-B headless fixture follow-up

The accepted-move fixture for movement-modifier coverage now attaches its CharSprite only after
Vertigo and GreaterHaste have been added/removed. With a sprite present, the native Char.add()
path may emit localized status text; the Core headless integration fixture intentionally does not
load message bundles. Delaying the visual setup keeps the modifier checks focused on preflight,
then validates the live Sprite gate on the final otherwise-accepted path.


### Batch 11-B exact-head verification closeout

- The sprite preflight implementation commit `de82c00ddfb747bb4921ad7243fcf37502a93c42` was
  followed by rejection-priority correction `dfac8cb23e7f87d53e7d7b3cac7134bac0a9f114` and
  headless fixture correction `0beae62e177329b028d18daa119b44e683d9d20c`.
- Exact-head GitHub Actions run
  [47536526131](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47536526131)
  passed Backend typecheck/tests, Durable Object SQLite rollback/eviction and Android debug APK compile.
- Android ran `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`; Gradle reported
  `BUILD SUCCESSFUL` and 61 actionable tasks. No aggregate JUnit count is inferred from the log.
- The sprite requirement remains the final preflight gate: specific movement/terrain/hazard rejections
  retain priority, while an otherwise-valid step still requires a live stationary sprite linked to
  the RemoteHero and attached to a Group.
- This closes only the preflight slice. Native MOVE execution remains disabled and has no production
  rollback caller, authoritative event/sequence creation or peer delivery.


## 25. Addendum - 2026-12-05 - Two-stage Actor/Render mailbox finalization

NativeActorCommandMailbox supports an optional second-stage continuation on the owner Actor
thread. The Render completion callback validates/prepares the result first, while the command
reservation remains in-flight. When awaitRenderCompletion wakes, it invokes the continuation on
the exact Actor thread that owns the operation, then releases the reservation. A continuation
exception enters terminal mailbox failure and stops the scheduler.

This is the correct finalization boundary for a NativeMoveMutationJournal constructed on Actor
thread: the Render callback must not commit/rollback it. The continuation is the only point where
the journal can be finalized without violating thread confinement. Regression tests verify
Render/Actor thread identity and reservation lifetime, and a forced continuation failure.

The parent Sprite/preflight ordering and headless fixture correction passed exact-head CI run
47536526131 at code SHA 0beae62e177329b028d18daa119b44e683d9d20c. The two-stage handoff passed exact-head CI run
47537048420 at implementation SHA cb7dd50476a31c0cf552e1951c5ead674d8882f3. No production Native MOVE caller or full SPD before-image/rollback is added.


### Batch 11-B exact-head verification closeout

- Tested implementation/test/docs SHA: `cb7dd50476a31c0cf552e1951c5ead674d8882f3`.
- Exact-head GitHub Actions run
  [47537048420](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47537048420)
  passed all three jobs: Backend typecheck/tests, Durable Object SQLite rollback/eviction, and
  Android debug APK compile.
- The Android log confirms `:core:test`, `:core:headlessTest`, and
  `:android:assembleDebug`; Gradle reported `BUILD SUCCESSFUL` with 61 actionable tasks.
- NativeActorCommandMailboxTest declares 17 @Test methods. No aggregate JUnit count is claimed.
- The mailbox can now return a Render-prepared decision to the exact owner Actor thread and hold
  the in-flight reservation until that continuation returns. This provides a safe thread boundary
  for future journal finalization.
- No production Native MOVE caller or complete SPD before-image/rollback is implemented. ACTION/MOVE
  remain disabled.


### Batch 11-B failure-path continuation guarantee

The two-stage mailbox preserves in-flight commands with an Actor-thread continuation when Render
dispatch fails, the Render completion callback throws, or the captured scene/session context is
invalidated. It records the first terminal/cancellation cause, wakes the owner Actor thread, invokes
the continuation with that failure, and releases the reservation only after the continuation
returns. This permits an Actor-thread-owned NativeMoveMutationJournal to rollback on failed paths,
not only after a successful Render callback. Commands without continuations retain their previous
fail-closed behavior.

Three regressions register a real NativeMoveMutationJournal, mutate an AtomicInteger on the Actor
thread, and force dispatcher rejection, Render callback failure, or context invalidation. Each proves
rollback completes before awaitRenderCompletion reports the terminal/context failure.


### Batch 11-B compile follow-up

The first failure-path rollback commit exposed a missing helper after the complete execute() method
was replaced: markActorContinuationReady() had been inserted before dispatchCancellation(), then
was removed with the old execute-to-dispatchCancellation range. The helper is now placed after
execute() and before dispatchCancellation(), where both execute and render callback paths can call it.
No behavioral contract is changed by this compile correction.


### Batch 11-B failure-path continuation exact-head verification

- Failure-path implementation commit `02f299c2ff72e6f479c49d68fc9d283f2fcc5c3f` adds Actor-thread
  continuation delivery for Render dispatcher rejection, Render callback exception and context
  invalidation. Three NativeMoveMutationJournal-backed tests prove rollback before the wait reports
  the failure.
- A first compile run exposed a missing helper after a method-range replacement. The helper was
  restored in `c9dcdb773e8b92e9bdf534cbae35e2c372331531`.
- Exact-head GitHub Actions run
  [47538432077](https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47538432077)
  passed all three jobs: Backend typecheck/tests, Durable Object SQLite rollback/eviction and
  Android debug APK compile.
- Android ran `:core:test`, `:core:headlessTest`, and `:android:assembleDebug`; Gradle reported
  `BUILD SUCCESSFUL` with 61 actionable tasks.
- NativeActorCommandMailboxTest declares 20 @Test methods; CI did not print an aggregate JUnit count.
- The continuation is still infrastructure; no production Native MOVE caller or full SPD before-image
  is connected. No event/sequence commit or peer delivery is authorized.



## 22. Addendum - 2026-12-05 - RemoteHero sprite ownership and camera isolation (Batch 11-C)

The previous remote-sprite refresh path called `new HeroSprite()`, whose constructor immediately
linked the new sprite to `Dungeon.hero`, and then re-linked the same sprite to the remote Hero.
That left the local Hero's `sprite` field pointing at a visual whose `ch` pointed to a different
character. HeroSprite also panned the camera on every place/move/jump, including remote actors.

Added an explicit `HeroSprite(Hero)` constructor and retained the no-argument local constructor.
The explicit constructor builds animation frames from the supplied Hero's armor tier and links
directly to that Hero. CharSprite exposes an explicit-facing link overload, allowing remote sprite
construction to avoid consuming the shared dungeon random stream. HeroSprite now follows the camera
only when its linked character is exactly `Dungeon.hero`. GameScene uses the new constructor and
does not re-link the sprite.

A headless regression verifies that constructing a remote HeroSprite leaves the local Hero's sprite
pointer intact, links the exact RemoteHero, assigns its sprite pointer, and attaches it to a Group.
This removes a cross-character visual ownership hazard, but it does not implement Native movement
or prove a complete rollback baseline.

### Batch 11-C follow-up - headless camera fixture

The first exact-head test run found that PixelScene.align(Camera.main, ...) reads Camera.zoom during
CharSprite.place(). The headless Core test had no Camera.main, so it failed before reaching the
sprite ownership assertions. The regression now installs a minimal 1x1, zoom-1 Camera for the
duration of sprite construction and restores the original static Camera.main in a finally block.
This changes test setup only; it does not alter runtime camera behavior.

## 23. Addendum - 2026-12-05 - Batch 11-C and 11-D verification

Batch 11-C exact-head CI was completed on 7243facd00ed4a910e39b96de645cb028d90ec54. GitHub Actions run https://github.com/majd7772233-a11y/shattered-pixel-dungeon-ar/actions/runs/47541104933 passed all three jobs: Backend typecheck/tests, Durable Object SQLite rollback/eviction, and Android debug APK compile. The Android job ran :core:test, :core:headlessTest and :android:assembleDebug; Gradle reported BUILD SUCCESSFUL with 61 actionable tasks.

Batch 11-D implementation commit b02492850284acb825f16df1fbae88439f38de7e passed exact-head GitHub Actions run 47548189627, all three jobs successful. Local Gradle verification also passed :core:test (455), :core:headlessTest (2), and :android:assembleDebug; the Debug APK is 37,189,771 bytes with SHA-256 5541993126D35BC6F5C5E61C58A86ED1D8252240CE79A73B858DE969F3D737FA.

Batch 11-D corrects a mismatch between the preflight implementation and its read-only contract. The previous implementation refreshed RemoteHero.fieldOfView during an admission check. The current implementation computes visibility into a request-local array, preserving the exact actor FOV reference and contents. nativeMovePreflightDoesNotMutateActorOwnedFieldOfView verifies a valid target remains accepted without persistent actor-state mutation. Local focused verification: 107/107 tests, zero failures/errors/skips in NativeCombatRuntimeIntegrationTest. Full local verification also passed: :core:test (455 tests), :core:headlessTest (2 tests), and :android:assembleDebug; 51 actionable tasks, 11 executed, 40 up-to-date. Debug APK: 37,189,771 bytes; SHA-256 5541993126D35BC6F5C5E61C58A86ED1D8252240CE79A73B858DE969F3D737FA.

This remains preflight-only. No actor move, occupancy effects, scheduler charge, full before-image, rollback execution, room event/sequence commit or recipient delivery is implemented by this addendum. ACTION/MOVE and LAN Start remain fail-closed.

## 24. Addendum - 2026-12-05 - Batch 11-E: automatic-search side-effect fence

The original Hero movement path calls search(false) after moving. The audit found several effects that must not be admitted without a tested before-image: Foresight can write the level mapped[] cells, Talisman of Foresight performs checkAwareness(), and visible secret cells can cause RNG consumption followed by discovery/mapping, Talisman charge, logging and Hero interruption.

The preflight now requires the RemoteHero persistent FOV to exist, have the active level exact length, and exactly match a fresh request-local FOV result. It rejects the Foresight buff, the Talisman of Foresight buff, and any secret cell visible in the actor-owned FOV. This proves the legacy unintentional search step has no discovery/RNG side effect for the only currently admitted movement candidate. The check itself remains read-only.

nativeMovePreflightRejectsAutomaticSearchSideEffectsAndStaleFieldOfView covers visible secret terrain, stale FOV, active Foresight and an attached TalismanOfForesight.Foresight passive buff. Focused NativeCombatRuntimeIntegrationTest: 108/108. Full local verification: Core 456 tests, Headless 2 tests, zero failures/errors/skips; Android Debug APK build passed. APK SHA-256: FF3C98296D2895387C5A24CEEF2AC295BABCF9CE6E2561778E2CAF8F3F8308CA.

This is still a preflight fence, not rollback implementation or MOVE execution. It does not capture Actor time, Char position, Sprite tween/transform, Buff state, cell state or search state; it does not create an event/sequence or deliver a result. ACTION/MOVE and LAN Start remain fail-closed. The new SHA still requires exact-head CI.

## 25. Addendum - 2026-12-05 - Batch 11-F bounded Native MOVE state witness (no executor)

`NativeMoveStepStateWitness` captures a bounded freshness baseline after `NativeMoveStepPreflight` admits a direct plain-floor step. The witness detects changes to the exact actor/level context, actor position and selected gameplay state, `Actor.now()`/actor cooldown, actor FOV reference and contents, attached Buff membership and Buff cooldowns, selected level array identities and source/target terrain flags, complete secret and `heroFOV` contents, source/target occupancy, interaction-container identity, target trap/plant/heap values, Blob collection identity/size and each Blob's source/target volume plus backing array identity, and the public Sprite link/parent/camera/lifecycle/moving/transform/presentation fields.

The regression suite now covers stable capture; actor position/scheduler/FOV drift; secret and terrain changes; trap, plant and heap changes; Blob target-volume and backing-array changes; Sprite transform/visibility/parent drift; and wrong-thread use. The focused `NativeCombatRuntimeIntegrationTest` passed 114/114 with zero failures/errors/skips.

This object is deliberately **not** a rollback snapshot. It does not restore any state, capture arbitrary world state, private `CharSprite` animation frames or the active `PosTweener`, and it does not establish a scheduler reservation or prevent another thread from racing the observed objects. The caller must capture and validate on the same serialized owner thread with exclusive mutation access; a mismatch requires discarding the stale request and re-running admission. It is not permission to continue the old request.

The last complete Core/Headless/Android build before the final two test additions passed Core 460, Headless 2 and Android Debug packaging (APK 37,194,635 bytes; SHA-256 `762FF6C47C9865D012DCF545AE6652C959EA357CE227745054687F76909FA3A5`). The subsequent aggregate build attempt was blocked by the tool security filter and was not rerouted; only the focused 114-test run is verified for the latest test source.

No production movement caller, full before-image, native rollback execution, room sequence/event commit or all-recipient delivery is implemented. `ACTION/MOVE` and LAN Start remain fail-closed. No device or two-peer gameplay test is claimed. Batch 11-E/11-F remain uncommitted and have no exact-head CI result.

## 26. Addendum - 2026-12-06 - Actor/Render/Actor Native MOVE staging bridge (no authority integration)

The local Actor command facade now exposes the mailbox's existing owner-thread continuation overload:
Actor.submitNativeActorCommand(actor, operation, renderCompletion, actorContinuation).
This does not add an alternate scheduler. The existing NativeActorCommandMailbox still consumes a command only for the exact RemoteHero scheduler turn and holds its per-actor in-flight reservation until the Actor continuation returns.

NativeMoveStepMailboxTransaction is an isolated rollback-only bridge over that contract:

1. The operation re-runs NativeMoveStepPreflight and calls NativeMoveStepMutation.prepare on the exact owner Actor thread.
2. The Render callback receives only an immutable PreparedResult of source/target cells and cooldown scalars. It must not inspect a live Actor, Level, Sprite, witness or prepared undo handle.
3. The Actor continuation revalidates the prepared state on its owner thread and always rolls back. Even a positive Render validator result is only diagnostic because no authority commit has been implemented.
4. The per-RemoteHero in-flight reservation prevents a second command for the same actor during both the Render callback and Actor continuation. A failed rollback is rethrown from the continuation so the mailbox becomes terminal rather than allowing the scheduler to continue as if rollback succeeded.

The targeted local tests pass: NativeActorCommandMailboxTest 22/22 and the three NativeMoveStepMailboxTransaction integration regressions 3/3, with no failures/errors/skips. These tests exercise the real mailbox class and exact thread handoff under a JVM thread harness; they are not a physical-device or end-to-end production scheduler acceptance test.

No production MessageRouter MOVE ingress calls this bridge. NativeRoomAuthorityPort.commitMove(Request) remains a default method returning null, SPDNativeRoomAuthorityPort has no move override, and LocalRoomAuthority still does not accept raw ACTION. No correlated receipt, complete post-world snapshot, sequence/event production, all-peer delivery or accepted Sprite tween exists. The earlier failure injection also continues to prove that an unjournalled Level terrain mutation is not magically restored: the transaction reports sticky ROLLBACK_FAILED. Keep Native MOVE/UI and LAN gameplay disabled.

## 27. Addendum - 2026-12-07 - Native MOVE Commit now requires an actual complete post-action snapshot (no producer)

The previous NativeMoveTransaction.Commit trusted WorldState.completeSnapshot without carrying a serialized snapshot. The commit envelope now includes postActionSnapshot as a required server-authored NetworkMessage of type SNAPSHOT. The old three-argument constructor remains source-compatible but creates a non-valid commit because its snapshot is null.

The validation requires:
- A server SNAPSHOT envelope at the exact post-action sequence, with a nonempty bounded correlation ID and payload no larger than 16 MiB.
- Outer payload run seed, depth and sequence matching the request/committed room state; the mode must be COOP_DUNGEON, matching SPDNativeRoomAuthorityPort.supportsGameMode (PvP Arena, Deathmatch and Survival are still unsupported by this native port).
- A separately pinned expectedLevelSeed in NativeMoveTransaction.Request, independent of the run seed. The nested Level depth, branch and floor seed must match it. The nested Level JSON then passes the existing SPDNativeRoomAuthorityPort.isCompleteNativeLevelSnapshot validator, including complete tile/object arrays and the native Hero state bundle.
- A 2-4 player roster with unique IDs and in-bounds integral positions; the requesting mover must appear ALIVE at the requested target, and the expected publisher must appear.

Request construction without the separately captured floor seed remains source-compatible but isValid() returns false; a producer must capture Dungeon.seedCurDepth() independently rather than trusting the seed inside the returned snapshot. Tests cover absent/malformed/wrong snapshot envelope, wrong run/floor seed, wrong depth/mode, incomplete tiles, stale/missing/dead mover, missing publisher and duplicate player IDs.

Local verification: NativeMoveTransactionTest 17/17; NativeActorCommandMailboxTest 22/22; NativeCombatRuntimeIntegrationTest 124/124; LocalRoomAuthorityTest 19/19; all zero failures/errors/skips. Full Core/Headless/Android Debug G2 passed: Core 480, Headless 2, zero failures/errors/skips; APK 37,205,970 bytes, SHA-256 6C1E4BCADF888DB11CDAB73F0182CEA45C86DE879F191365460442DE7847A51F.

This is still a validator, not a result producer or gameplay route. NativeRoomAuthorityPort.commitMove(Request) still defaults to null; SPDNativeRoomAuthorityPort has no override; LocalRoomAuthority still rejects raw ACTION. No executed-move snapshot capture, authoritative receipt/event/sequence creation, all-peer delivery, universal rollback or accepted Sprite tween is connected. Keep Native MOVE disabled.

## 28. Addendum - 2026-12-07 - COOP post-action snapshot roster minimum

The Native MOVE post-action snapshot validator previously allowed a single player because its roster lower-bound check was one. That disagreed with the authoritative room mode rules: RoomAuthorityRules.COOP_DUNGEON declares minPlayers=2 and maxPlayers=4.

The validator now rejects roster arrays with fewer than two or more than four entries. Player-ID uniqueness, integral in-bounds positions, the moved player's exact target and ALIVE state, and expected publisher presence remain required.

rejectsSinglePlayerSnapshotEvenWhenMoverIsPublisher builds a one-player test result where the only player is the expected publisher and the accepted mover, and places that player at the requested target. Its rejection therefore exercises the minimum-player condition itself rather than relying on missing-mover or missing-publisher validation.

Verification on 2026-12-07:
- Forced NativeMoveTransactionTest: 18/18, zero failures/errors/skips.
- Full G2: Core 481, Headless 2, 483 total, zero failures/errors/skips; Android Debug packaging succeeded in 51 tasks (7 executed, 44 up-to-date).
- APK: 37,205,955 bytes; SHA-256 C4C56EF0C44B7A00072585157447610B66D0EB9D5E6E1E73FBCD57FECBBACAD9.
- git diff --check passed. Android SDK variables were set for the build process only; no local.properties was created.

This remains validation-only. NativeRoomAuthorityPort.commitMove(Request) still returns null by default; SPDNativeRoomAuthorityPort has no MOVE override. No production MOVE caller, actor/level complete before-image, universal rollback, authoritative receipt/event/sequence producer, post-commit snapshot capture or all-peer broadcast was added. Keep MOVE and LAN gameplay fail-closed.

## 2026-12-07 — asynchronous MOVE authority boundary

NativeMoveStepMailboxTransaction.submitAuthoritative() now defines the client-side Actor/Render/authority handoff contract, but it is not wired into LocalRoomAuthority yet. The handoff requires a caller-supplied authenticated player identity and thread-safe request-context guard; it passes only immutable prepared coordinates/cooldown data to the authority adapter. An explicit authority rejection rolls back normally. A timeout, stale context after submission or malformed ACCEPTED commit rolls back and terminally stops the mailbox because the server outcome may be ambiguous.

Do not implement this by making the current synchronous LocalRoomAuthority.handle() wait for the Actor thread: handle() is Render-owned, and waiting there can deadlock the Actor-to-Render callback. The next server/local-host step must introduce a non-blocking handleAsync/peer-listener path, bind the exact Session/Member to its RemoteHero, acquire a room-wide mutation lease before preparation, then produce one correlated receipt, one PLAYER_MOVED EventBatch, a complete post-action Snapshot and exactly-once delivery to all connected members. Until this exists, commitMove() remains default-null and MOVE stays disabled.

## 2026-12-07 - Phase 21-C.1-C deferred disconnect CompletionStage

LocalRoomAuthority.disconnectAsync(Session) validates the exact current Session and game-thread ownership, then returns a CompletionStage<Result>. If a room-wide NativeMutationLease is active, it revokes commit permission immediately but queues all membership/session/publisher/world state effects by authenticated connection. Duplicate notifications for the same Session share one pending completion.

The exact NativeMutationLease.release() clears the reservation on the game/render thread, applies queued disconnect effects only after Actor rollback/unwind, then completes futures outside the authority monitor. The legacy synchronous disconnect(Session) fails closed with ROOM_NATIVE_MUTATION_IN_PROGRESS while a lease is active.

LANLocalRoomAuthorityPeerListener transport-disconnect and reject paths now consume disconnectAsync and re-enter GameThreadDispatcher before dispatching authority deliveries or EventHandler callbacks. LocalRoomAuthorityCommandPort exposes disconnectAsync and chains its compatibility disconnect callback to the completion stage.

This closes the disconnect ordering gap at the authority/listener boundary, not the whole asynchronous gameplay command path. LocalRoomAuthority.handleAsync, binding Session/Member to RemoteHero, lease integration with submitAuthoritative, production commitMove and all-peer event/snapshot delivery remain open. MOVE remains disabled.

### handleAsync follow-up - 2026-12-07

LocalRoomAuthority.handleAsync(Session, NetworkMessage, Executor) provides a non-blocking CompletionStage entry point for the existing room lifecycle/control command contract. Calls made off the owner game thread must supply an Executor that posts onto that thread. The method returns the CompletionStage immediately; the command runs only after the supplied task executes on the game thread. A dispatcher that runs the task on the wrong thread or rejects the task produces an explicit rejected Result.

LANLocalRoomAuthorityPeerListener now consumes handleAsync after authenticating a peer frame, then re-enters GameThreadDispatcher to route the result and callbacks. This is not an Actor gameplay coordinator: handle() still rejects unsupported gameplay ACTION messages, and handleAsync does not route MOVE to RemoteHero or wait for an Actor transaction. The room lease/Actor mailbox/authority commit integration remains open.

## 2026-12-07 - Phase 21-C.1-D lease-aware Actor binding, finalization and quarantine

NativeActorCommandMailbox now supports a RenderFinalizer for asynchronous commands. The exact RemoteHero command stays in-flight while the final Actor continuation performs its commit/rollback, then the mailbox schedules the finalizer on Render and waits for it before releasing the Actor reservation. This gives the room lease a safe game-thread release point after native compensation has returned.

For a pending command invalidated before Actor starts, invalidateContext() dispatches only the resource finalizer on Render. It does not invoke the async render authority callback or actor gameplay continuation, because no native operation was started. This prevents a room-wide lease from leaking when a queued Actor command is cancelled before consumption.

NativeRoomAuthorityPort.isBoundToAuthenticatedActor(playerId, actor) defaults to false. SPDNativeRoomAuthorityPort implements it by requiring the render/game thread, a live and Actor-registered RemoteHero, a current RemotePlayer for the exact player ID, nativeBootstrapVerified, and exact object identity with remote.heroInstance. NativeMutationLease.isBoundToRemoteHeroOnGameThread revalidates the lease and delegates this proof.

The new lease-aware NativeMoveStepMailboxTransaction.submitAuthoritative overload checks the lease player ID, request ID, run seed, sequence, depth, branch, publisher ID and term against the immutable request. It checks the open lease token on Actor before preparation and rechecks current lease plus exact RemoteHero identity on Render immediately before calling the AuthorityCommitter. The existing no-lease overload remains for isolated transaction tests; it is not a production ingress.

The supplied lease is finalized on Render only after Actor continuation. If submission is rejected before queueing, the reservation is released on the game thread. If any rollback compensation fails, the Actor continuation marks a sticky failure and the Render finalizer quarantines the lease: commit permission is revoked, isQuarantined becomes true, release() refuses, and competing room mutations remain blocked. This is an intentional fail-closed state; recovery requires tearing down/rebuilding the room context rather than continuing over potentially corrupted Native state.

Verification on 2026-12-07:
- LocalRoomAuthorityTest 26/26.
- NativeActorCommandMailboxTest 28/28.
- NativeCombatRuntimeIntegrationTest 130/130.
- NativeMoveTransactionTest 18/18.
- Focused total: 202 tests, 0 failures, 0 errors, 0 skipped.
- Full Core: 49 JUnit XML reports / 500 tests / 0 failures / 0 errors / 0 skipped.
- Headless: 1 JUnit XML report / 2 tests / 0 failures / 0 errors / 0 skipped.
- Android Debug: BUILD SUCCESSFUL; 51 Gradle tasks (10 executed, 41 up-to-date).
- APK: 37,217,906 bytes; SHA-256 BC87ECD9AB986CF101C507560EEBC190F7D7FF12186CCF93142CD748652B39CC.
- git diff --check PASS; authorized branch preserved, protected paths had no diff, staging index empty.

This remains a bridge foundation, not live gameplay. No production ingress from MessageRouter or LANLocalRoomAuthorityPeerListener calls the lease-aware overload. NativeRoomAuthorityPort.commitMove still returns null by default and SPDNativeRoomAuthorityPort has no concrete move executor. No production correlated Receipt, PLAYER_MOVED/EventBatch, post-action Snapshot, exactly-once all-peer fan-out or accepted Sprite tween is connected. The bridge is RemoteHero-specific; host-local Dungeon.hero needs its own identity and scheduler ownership contract. Keep ACTION/MOVE and LAN Start disabled. No two-device or physical-device gameplay test is claimed.
