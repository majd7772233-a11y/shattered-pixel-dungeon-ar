# 02 — Connection modes and transport audit

**Audit pass:** 2026-12-06 / Round 1 (source inspection only)  
**Inspected HEAD:** `ccf2f9bde93458a3172ad2ef3e84e1250d012829`  
**State:** IN PROGRESS — no transport was run on devices in this audit.

## Capability truth table (source review)

| Transport | Physical/network transport | Room lifecycle | Native gameplay | Mode coverage | Current classification |
|---|---|---|---|---|---|
| Internet / WebSocket | Custom WebSocket over TCP, TLS/WSS supported; heartbeat and reconnect generation handling | Worker `MatchRoom` lifecycle and session-token path present | Client-side native SPD action + snapshot publication and server validation/event sequencing exist; remote actor ingress and full feature parity still need proof | Server contracts have four modes; native local adapter still advertises Co-op only | PARTIAL PLAYABLE PATH; no current end-to-end device proof |
| LAN | Production TCP peer transport plus UDP discovery/announcements; IPv4/manual address and invitation | Production `LocalRoomAuthority`, authenticated peer listener, room command port and recipient-specific delivery wired through the host flow | Local LAN gameplay actions are explicitly rejected; Start is disabled; no native MOVE commit executor | Setup lacks mode picker; local `SPDNativeRoomAuthorityPort` supports Co-op only | ROOM LIFECYCLE WIRED / NATIVE GAMEPLAY NOT WIRED |
| Bluetooth | Android Classic RFCOMM provider, discovery and frame transport | No authoritative room lifecycle in the current setup flow | Setup runs raw transport probe; `MultiplayerConnectionFlow` rejects authoritative room for Bluetooth | Current provider accepts one peer; cannot meet mode maximums of 4/6 | TRANSPORT TEST ONLY; NOT PLAYABLE |

## Evidence and details

### Internet/WebSocket

- `MultiplayerTransportScene.java` exposes INTERNET choice; `MultiplayerSetupScene.java` selects the Internet connection path.
- `InternetTransport.java` performs WebSocket handshake, supports secure `wss`, connection/handshake timeout, TLS endpoint identification, heartbeat and frame parsing.
- `MultiplayerManager` carries room commands, ACTION envelope, `LEVEL_DATA` snapshot publication, request correlation and reconnect state.
- `server/src/match-room/index.ts` creates a per-room Durable Object WebSocket and rotates reconnect session tokens. `messages.ts` admits authenticated member messages; `actions.ts` validates and commits accepted actions.
- This is a native client Level Publisher design with Worker validation/coordination, not a dedicated SPD simulation server. No production Worker or two-device test was performed in this audit.

### LAN

- `LANTransport.java` provides production TCP peer transport, UDP discovery, host announcement/invitation and the local authenticated-peer transport.
- `MultiplayerSetupScene` and `MultiplayerManager` wire a production LAN host to `LocalRoomAuthority`, `SPDNativeRoomAuthorityPort`, `LANLocalRoomAuthorityPeerListener` and `LocalRoomAuthorityCommandPort`; CREATE_ROOM/JOIN_ROOM and local room lifecycle are connected. However `SPDNativeRoomAuthorityPort.commitMove()` remains default-null and `LocalRoomAuthority` gameplay command dispatch does not include ACTION/MOVE.
- `MultiplayerActionDispatcher` deliberately rejects uncommitted Local LAN actions; `WndMultiplayerLobby` displays a LAN gameplay-pending state and disables host Start.
- LAN is therefore not missing its room lifecycle: it is missing native SPD action execution/commit, world event and snapshot fan-out, playable Start and gameplay recovery. Its current lobby remains non-playable. Localhost socket tests do not prove actual Wi-Fi reachability.

### Bluetooth

- `BluetoothTransport.java` / `AndroidBluetoothProvider.java` implement Classic RFCOMM, device discovery and runtime permission handling.
- `MultiplayerConnectionFlow.supportsAuthoritativeRoom()` returns false for Bluetooth. The setup button branches to `startLocalTransportProbe` / test host-connect copy, not `startMultiplayerSession`.
- `startMultiplayerSession` rejects unsupported authoritative transports. Thus successful RFCOMM connectivity is not a match or room.
- Android provider accepts one remote peer on its current host listener path. Mode maxima require up to six players. Multi-peer host architecture is a prerequisite, not a later polish item.

## Cross-mode implications

The product target needs twelve separately accepted combinations: three transports × Co-op, PvP, Deathmatch and Survival. The current source state does not satisfy the LAN or Bluetooth columns; Internet mode source support is not the same as live multi-device proof. Capacity boundaries must be honored (Co-op 2–4, PvP 2–4, Deathmatch 2–6, Survival 2–4).

## Next audit coverage still required

Full LAN socket-adapter call graph, invitation lifecycle and live Wi-Fi reachability, Bluetooth multi-peer/thread/provider lifecycle, TLS endpoint configuration and cert handling, Wi-Fi discovery across subnets/AP isolation, reconnect behavior per transport, desktop/iOS fallback/provider registrations, and exact lifecycle teardown/callback races. Do not mark this leaf VERIFIED until every path is mapped.

## Additional verified integration evidence (LAN production lifecycle correction)

A deeper call-site inspection confirms LAN's host room lifecycle is not merely a test seam:

- `MultiplayerSetupScene.startMultiplayerSession()` calls `MultiplayerManager.configureLocalLanHost(lan, playerId)` before `LANTransport.startServer(...)` on Host; guest validates IPv4 and invitation ticket, then calls `configureLocalLanGuestInvitationTicket(...)` before starting its transport session.
- `MultiplayerManager.configureLocalLanHost()` calls `prepareLocalLanCoopMode()`, constructs `SPDNativeRoomAuthorityPort` and `LocalRoomAuthority`, installs `LANLocalRoomAuthorityPeerListener` on the transport before accepting peers, and retains the host authority/adapter.
- `LANLocalRoomAuthorityPeerListener` enforces a bound connection, challenge/response, resume authentication, authenticated frames, recipient-specific signed deliveries and disconnect cleanup. Delivery is posted to the game thread, and a null/unknown recipient is not widened into a broadcast.
- Once the local host transport callback reaches `TRANSPORT_CONNECTED`, `MultiplayerManager.activateLocalLanHost()` prepares the native seed, creates and installs `LocalRoomAuthorityCommandPort`, then sends CREATE_ROOM. `MultiplayerManager` invokes this from its host session flow.
- LAN permits four total players (host + up to three guests) with TCP listen backlog and accepted-peer cap based on `LANTransport.MAX_PLAYERS - 1`.

Therefore LAN's production path includes real transport, local authentication and room lifecycle commands. The missing critical bridge is gameplay: the local authority command switch is still limited to room lifecycle operations; `MultiplayerActionDispatcher` rejects every local-LAN world action; `commitMove()` has no native executor; and lobby Start intentionally remains disabled until native gameplay commits exist. This is **ROOM LIFECYCLE WIRED / NATIVE GAMEPLAY NOT WIRED**, not “no LAN room path”.


## Additional Bluetooth capacity/platform finding

`BluetoothTransport.MAX_BLUETOOTH_PLAYERS` is explicitly 2 total players; `AndroidBluetoothProvider` retains one `activeSocket`, closes the listener after the first accept and logs “waiting for one peer”. This is a real two-device transport test limit, not merely an unverified guess about an accept loop. The provider is registered only in `android/.../AndroidLauncher.java`; Core has no Bluetooth platform provider for Desktop/iOS. Android manifest declares legacy BLUETOOTH/ADMIN up to API 30, BLUETOOTH_CONNECT/SCAN/ADVERTISE, and FINE_LOCATION through API 30; runtime permission/adapter handling exists but requires rendered/device acceptance.


## Cross-layer game-mode contract parity snapshot

`RoomAuthorityRules.java` and Worker `mode-rules.ts` currently agree on these policy values:

| Mode | Min/max | Player targeting / team | Friendly fire | Revive | Auto-respawn | Map | Death result |
|---|---:|---|---:|---:|---:|---|---|
| Co-op | 2–4 | Disabled / cooperative | No | Yes | No | Shared | Revive or game over |
| PvP Arena | 2–4 | Free-for-all | Yes | No | No | Private | Spectator |
| Deathmatch | 2–6 | Free-for-all | Yes | No | Yes | Private | Automatic respawn |
| Survival | 2–4 | Disabled / no team | No | No | No | Shared | Spectator |

These are policy descriptors, not complete game mode engines. `GameMode` implementations expose mode name, friendly fire, revive/respawn, shared-map and death policy; `RoomAuthorityRules` explicitly says it does not execute native actions or advance world sequence. Worker `isPlayableMatchGameMode()` considers all known modes playable under the server contracts, with Survival additionally requiring the versioned durable-run contract. In contrast, `SPDNativeRoomAuthorityPort.supportsGameMode()` admits only Co-op. This is a significant boundary between shared policy/schema support and actual local native gameplay. The current Internet picker can select all four modes, but each mode still needs full native SPD runtime, action/targeting/visibility/lifecycle, score/winner and device proof.

## Round 3 — LAN resume orchestration, session lifecycle and Android network boundary

### Local LAN resume has a real cryptographic protocol and helper-level tests

Do not classify the local resume protocol as absent:

- `LocalRoomAuthority` supports `authenticateResumePeer`, issues a new challenge per accepted socket, binds resume proof to the stable prior player identity, rejects a second concurrent socket, rotates the credential, and expires disconnected credentials after 24 hours.
- `LocalRoomPeerClientSession` has invitation and resume constructors; retains the old credential until the next JOIN_ROOM is confirmed; commits a rotated credential only after membership confirmation; zeroes credential/session arrays on close.
- `LANLocalRoomAuthorityPeerListener` authenticates the exact socket/transport identity and rebinds a resumed Session; authenticated deliveries still go to an explicit recipient.
- Unit tests exist: `LocalRoomAuthorityTest.lobbyResumeRotatesCredentialAndExpiresPreviousAndDisconnectedSecrets`, `LocalRoomPeerAuthenticationProtocolTest.guestCanResumeWithStableIdentityUsingFreshChallengeAndRotatedCredential`, and `MultiplayerManagerLocalLanAuthenticationTest.guestHeroSelectionWaitsForAuthenticatedRosterConfirmation`.

### The guest resume token is not wired into a complete automatic reconnect path

The Manager stores `localLanGuestResumeCredential` / `localLanGuestResumePlayerId` and exposes `configureLocalLanGuestResumeCredential(...)`; the LAN challenge handler can construct `LocalRoomPeerClientSession` with that credential. However:

- Repository search found no production caller of `configureLocalLanGuestResumeCredential(...)`.
- The normal setup path uses `configureLocalLanGuestInvitationTicket(...)`, which clears the prior resume credential and begins a new invitation join.
- `MultiplayerManager.onDisconnected()` schedules automatic retry only when `sessionToken != null` (the Internet Worker token); otherwise it calls `failInitialSession`. `scheduleReconnectRetry`, `onNetworkAvailabilityChanged` and `onAppForegrounded` all route their reconnect behavior through `InternetTransport` specifically.
- `AndroidPlatformSupport` reports `isInternetAvailable()` from the validated default INTERNET network capability and calls `onNetworkAvailabilityChanged`. It does not publish LAN Wi-Fi connectivity, interface-address/subnet changes, DHCP host address changes or local-network reachability as a separate state.
- `AndroidLauncher.onPause/onResume` forwards app background/foreground, but Manager's foreground reconnect flow only handles `InternetTransport`.

**Accurate classification:** local resume credential/authentication primitives are implemented and unit-tested; guest manager re-entry, reconnect/re-authentication orchestration, host listener/session continuity, snapshot resynchronization and UI recovery after actual Wi-Fi loss/process recreation are not proven and do not form a complete automatic LAN reconnect experience. Do not delete the working primitives or rebuild them; integrate and test the missing lifecycle path in 21-C.3 with a shared, transport-neutral recovery state contract.

### Android local networking evidence

- Manifest includes `INTERNET` and `ACCESS_NETWORK_STATE`; Bluetooth permissions include BLUETOOTH/ADMIN for API <=30, CONNECT/SCAN/ADVERTISE on newer Android and FINE_LOCATION through API30 for Classic discovery.
- `AndroidPlatformSupport` registers a `ConnectivityManager` default-network callback on API >=24 or an INTERNET-capability callback earlier; it defines validated Internet as INTERNET plus VALIDATED capability on API >=23. This is intentionally Internet reachability, not evidence that the two devices share a reachable broadcast domain.
- `LanHostAnnouncer` enumerates each usable IPv4 broadcast address and sends a UDP broadcast every second on UDP 8991, bound to the interface's local address; each interface failure is isolated. `LanHostDiscovery` listens on UDP 8991 for a bounded five-second search and caps discovered hosts at 32. TCP host listener is on port 8990 and accepts up to three remote peers (four total players).
- Manual IPv4 endpoint entry remains the fallback when UDP broadcast is blocked. Broadcast discovery does not prove Wi-Fi AP isolation is disabled or that client-to-client TCP is allowed.

**Physical cases still needed:** two devices on the same open Wi-Fi LAN, guest Wi-Fi/client isolation, phone hotspot, different subnets, DHCP/address/interface change, Wi-Fi-to-mobile switch while in a room, app pause/process kill, permissions denial, UDP broadcast blocked with manual-IP fallback, and host exit/restart. No device traffic was sent in this audit.

## Round 8 — Bluetooth RFCOMM reality and authoritative-room gap

### A real point-to-point Bluetooth transport exists

- Core `BluetoothTransport` is a real `NetworkTransport` facade around an injected `NativeBluetoothProvider`. It validates the host sentinel/device MAC, guards stale callbacks with a generation, reports connected only when the provider confirms an active socket, bounds/encodes UTF-8 frames through `BluetoothFrameCodec`, and propagates send/read/disconnect errors.
- Android `AndroidBluetoothProvider` uses secure Classic RFCOMM service UUID `7f3a9d42-6c81-4e55-b7d2-3e9a1f64c820`, opens a server socket, accepts one socket, obtains input/output streams, and runs a framed read loop. `activateConnection()` moves the accepted socket to `activeSocket` and closes the listener; `acceptPeer()` then exits and its `finally` closes the RFCOMM server socket. This is intentionally one remote peer per host session, not a multi-peer listener.
- `BluetoothTransport.MAX_BLUETOOTH_PLAYERS` is 2 total. Manager limits remote-player storage to one remote. Current capacity is therefore one host + one guest, even though Java mode rules define larger rosters for Internet/Worker modes.
- Provider registration exists only in AndroidLauncher (`new AndroidBluetoothProvider(...)`); no Desktop/iOS `NativeBluetoothProvider` implementation or registration was found. Android permissions, adapter enablement, discoverability, paired-device enumeration and Classic discovery are implemented through `AndroidBluetoothDeviceManager`; the device manager uses a 20-second discovery timeout and host visibility request is capped at 300 seconds.
- Bluetooth unit tests cover facade callbacks, delayed real-provider acknowledgement, invalid MAC, frame encoding, error/stale-callback handling, send-failure races and idempotent disconnect. These use a fake `NativeBluetoothProvider`; no Android RFCOMM socket integration test or physical two-device run was found.

### Bluetooth is not wired as an authoritative multiplayer room

- `MultiplayerConnectionFlow.supportsAuthoritativeRoom()` returns true only for `INTERNET` and `LAN`. Bluetooth is explicitly excluded.
- `MultiplayerSetupScene.startMultiplayerSession()` immediately rejects any transport not allowed by that method. It contains a later Bluetooth branch constructing `BluetoothTransport`, but the earlier guard means this branch is currently unreachable through this product flow.
- The actual Bluetooth Host/Join buttons call `startLocalTransportProbe()`, not `startMultiplayerSession()`. Host first requests Bluetooth discoverability, waits the configured delay, then starts RFCOMM listener; Guest performs Classic discovery, selects a device MAC and opens RFCOMM client. On connection the UI reports `transport_test_connected` / `bluetooth_host_waiting_peer`, and its control is labelled `transport_test_disconnect` / `bluetooth_test_host` / `bluetooth_test_connect`.
- The probe callback recognizes only generic transport callbacks and an optional `SESSION` frame. It does not perform `ROOM_AUTH_RESPONSE`, room CREATE/JOIN, membership confirmation, class selection, roster, READY, MATCH_START, native seed/Level creation or authoritative snapshot. It is closed when the user leaves the scene.
- Manager's `roomLifecycleSession` is initialized from `transportType == INTERNET`; LAN installs its own authenticated local room adapter. Bluetooth has no `LocalRoomAuthority`, no `RoomAuthorityCommandPort`, no invitation/resume credential contract and no Bluetooth-specific remote gameplay bridge. `canSendLegacyGameplayTransportMessage()` is explicitly described as Internet-only; native frames over Bluetooth are not an approved gameplay path.
- The Bluetooth branch in `startMultiplayerSession()` therefore must not be described as partial room lifecycle support; as reached from the current UI it is dead setup code. Transport-level connection tests do not imply room authorization.

### Required delivery boundary

Do not simply remove the `supportsAuthoritativeRoom()` guard. Bluetooth needs a complete room architecture first: authenticated peer/session identity over RFCOMM, explicit authority ownership, host/guest room creation/join and invitation/room binding, recipient-scoped delivery, lifecycle and roster, disconnect/rejoin policy, one or more peer sockets, gameplay ingress and native before-image/rollback/commit/event/snapshot path, mode/capacity fences and a full teardown contract. The single-active-socket provider must be replaced or explicitly scoped if more than 2 players are promised. Desktop/iOS must either receive a real native provider or keep Bluetooth unavailable on those platforms.

**Current classification:** point-to-point Bluetooth transport and Android discovery are implemented/tested at facade/controller level; authoritative multiplayer room/gameplay is absent; current Host/Join UI is a transport probe, not a room. Physical RFCOMM compatibility and permission behavior remain unverified on real devices.

## Round 9 - LAN authority lifetime, host process loss and Android lifecycle

### Source evidence

- LocalRoomAuthority.java:404 creates a random per-instance authorityId. Lines 408-411 keep sessions, invitations, pending challenges and room members in in-memory maps. The room authority has no durable store/checkpoint in this implementation.
- MultiplayerManager.java:707-760 creates a new SPDNativeRoomAuthorityPort, a fresh host connection identity and a new LocalRoomAuthority whenever configureLocalLanHost prepares a host. It installs the peer listener against that new authority; it does not restore an earlier authority instance or reload its member/invitation/challenge maps.
- LocalRoomAuthorityTest.java:642-688 proves a disconnected guest can resume against the same still-live authority object, with the authority retaining the member record and rotating the credential. This is not host-process restart, durable restore or host migration evidence.
- MultiplayerManager.java:972-1002 provides orderly teardown: endSession sends LEAVE, clears the host bootstrap, closes the peer listener, then disconnects the prior transport. clearLocalLanHostBootstrap at line 2693 clears Manager references and closes the listener.
- LANTransport.java:777-812 provides transport teardown: lifecycle generation advances, the announcer and accepted/pending peer sockets close, maps clear, and the listening server socket closes.
- AndroidLauncher.java:177-194 forwards onResume/onPause to MultiplayerManager. Manager.onAppBackgrounded at line 518 cancels reconnect/handshake timers; onAppForegrounded at line 525 only enters its reconnect path when activeTransport is InternetTransport. It does not rejoin a dropped LAN guest or restore a LAN host listener.
- AndroidLauncher.java:211-221 onDestroy stops connectivity monitoring and disposes the Bluetooth device manager, but does not call MultiplayerManager.endSession or explicitly close the LAN transport/authority. Normal in-game exit can call endSession; Activity destruction itself is not a proven graceful LAN teardown path.

### Findings and classification

- LAN guest resume credentials are scoped in practice to the lifetime of the original LocalRoomAuthority instance. The 24-hour disconnected-member window is an in-memory retention policy, not durable persistence across host process death.
- A host process restart creates a different random authorityId and empty authority maps. The previous room membership and invitations are not restored, so existing guest resume credentials cannot recover the old room through the current create-host path. No host election or authority migration path was found.
- The current implementation therefore supports guest resume only while the original host authority survives. It does not support transparent same-room recovery after host-process loss. Product behavior must explicitly choose terminal room closure plus a new invitation, or implement durable checkpoints and a secure new authority epoch/election. Never treat a guest resume credential as permission to create a replacement room or reuse a stale host identity.
- App pause/background and process death are distinct. onPause does not explicitly close the LAN listener; the OS may leave the process alive or reclaim it. onResume does not add LAN recovery. Do not describe backgrounding as guaranteed disconnect or as successful recovery.
- Activity destruction lacks an explicit Manager teardown call. Ensure normal navigation invokes endSession and define an idempotent lifecycle fallback for host and guest transports.

### Required follow-up proof

Test graceful host exit, guest leave, host Activity recreation, host process kill/relaunch while guests retain old invitations and resume credentials, guest process recreation, background/foreground with and without TCP loss, stale authority/credential rejection, new-room invitation flow, and the selected host-loss terminal or authority-migration policy. No Android socket/device or process-kill test was run in this audit round.

## Round 10 - local LAN disconnected-member expiry and room lifecycle

`LocalRoomAuthority.disconnect(Session)` distinguishes the host from ordinary guests. A `Role.HOST` disconnect calls `closeRoom()`, notifies remaining connected peers that the room is CLOSED, clears sessions/invitations/challenges and revokes transient host credentials. An ordinary guest disconnect instead leaves its `Member` row in the room, marks `connected=false`, clears readiness, retains `state=ALIVE`, and starts the 24-hour resume credential TTL. The existing `nonPublisherDisconnectRetainsRosterEntryAndClearsReadinessWithoutWorldTick` test explicitly asserts that the disconnected guest remains in the authoritative roster. The `lobbyResumeRotatesCredentialAndExpiresPreviousAndDisconnectedSecrets` test proves the resume secret expires after 24 hours.

The expiry implementation does not expire membership. `purgeExpiredCredentials()` only zeroes and nulls `resumeSecretHash` and its deadline; it iterates `members.values()` without removing the disconnected member. The join capacity check uses `members.size()`, and start readiness is based on the complete member set. No KICK/REMOVE_MEMBER/EXPIRE_MEMBER command or other administrative eviction path was found in the inspected local-room protocol/authority. An expired disconnected member can therefore remain a permanent ghost roster entry: it cannot authenticate with the expired credential, continues to consume a room slot, and remains disconnected/not-ready, potentially preventing the host from starting. The existing expiry test does not assert roster removal, capacity release or ability to start after the TTL.

**Classification:** guest resume-secret expiry is implemented; disconnected-member expiry/eviction and capacity reclamation are absent in the inspected authority. This is separate from host-process restart: ordinary host disconnect intentionally closes the current room and notifies peers. Add a deterministic membership-expiry policy (including grace, cleanup trigger, member/owner/publisher constraints and terminal result) rather than merely deleting the credential hash.

## Round 11 - local LAN owner transfer versus publisher handoff

The source contains a publisher-disconnect commit contract with `ownerDisconnected` and lobby state, and a branch that can return a replacement owner when the owner disconnects in the lobby. However `LocalRoomAuthority.disconnect()` handles `principal.role == Role.HOST` first: it closes the room and returns before reaching the guest-publisher `commitPublisherDisconnect(...)` path. The initial owner is the original host. No alternate owner mutation command or production role transition that makes the original host a guest was found in the inspected authority. The tests `publisherDisconnectElectsLiveNativeReplacementAndPublishesSnapshotBeforeTerm` and `publisherDisconnectWithoutReplacementKeepsSnapshotAndSuspendsActiveMatch` exercise a guest that owns the publisher term, not the real Role.HOST owner. `hostLeaveClosesRoomAndNotifiesConnectedGuestBeforeRevokingItsSession` proves the real host path closes the room.

**Classification:** guest publisher handoff is implemented at helper/authority level and has focused tests; actual host-owner handoff is not demonstrated and appears unreachable through the current Role.HOST disconnect branch. Do not advertise host migration or owner transfer from the guest-publisher tests. The product policy must explicitly choose host exit = close room/new invitation, or change the host role/lifecycle and add an end-to-end ownership-transfer protocol with tests.

## Round 20 - durable WebSocket session identity and stale socket lifecycle

The current Worker binds the authenticated identity to the WebSocket attachment and checks the attachment token against the latest durable players.session_token on every inbound frame. It additionally requires connected=1, rejects URL-carried session tokens, ignores untrusted payload sender identity, and returns explicit SESSION_REPLACED/SESSION_NOT_ACTIVE errors. A stale socket close whose token has been replaced cannot mark the current player session disconnected. The publisher handoff path separately validates the current publisher, live candidate socket token, preserved full level snapshot and Hero bundle inside the durable transaction.

No session takeover or old-token RESYNC bypass was identified. Add a real DO close-order race test for old/new socket callbacks (old closes before and after the new socket closes), simultaneous reconnect/rotation, exactly-once leave notification and rollback when preflight snapshot delivery fails. This round was source-only; no test was run.

## Round 22 - PvP/Deathmatch disconnect and exit policy

The shared lifecycle explicitly grants in-match voluntary LEAVE only to Co-op/Survival. An active Arena/Deathmatch LEAVE is rejected as MATCH_ALREADY_STARTED. Socket loss is different: it marks the session disconnected but retains the room member and ALIVE state. Unlike Co-op/Survival, competitive room status does not project to SUSPENDED/RECOVERING, and the inspected Worker code has no competitive reconnect grace alarm, forfeit transition or disconnect-driven terminal evaluation.

For Arena, the terminal resolver counts ALIVE rows without considering their connected status. A departed-but-still-ALIVE opponent can hold a last-player-standing match open until reconnect or later elimination. Deathmatch continues to use its score limit, so its result mechanics are not identical; it still lacks an explicit disconnect/forfeit policy. Define a durable, visible and mode-specific reconnect grace or suspension policy, then test reconnect on both sides of its deadline and the final result after object eviction.
## Round 24 - transport capability versus playable mode

The final capability matrix is: Internet is the only transport allowed through the current legacy gameplay-frame gate; LAN implements direct TCP/discovery/invitation and authenticated room membership/roster but stops before a native playable match; Bluetooth is Android Classic RFCOMM with a two-device diagnostic probe and no authoritative room/gameplay session. A raw LAN/Bluetooth transport connection must not be presented as a playable match.

Current automated coverage includes Internet WebSocket/protocol behavior, LAN framing/discovery/invitation and local TCP authority helpers/integration, plus Bluetooth codec/controller/facade/provider logic. Physical Wi-Fi reachability, Android Bluetooth radio pairing, LAN host restart and complete cross-device gameplay remain unverified. No device or radio run was performed in Round 24.