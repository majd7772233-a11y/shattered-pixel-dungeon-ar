# 03 — Multiplayer UI and player-experience audit

**Audit pass:** 2026-12-06 / Round 1 (source inspection only)  
**State:** IN PROGRESS — no rendered UI was inspected during this pass.

## Screen and state map inspected

- `MultiplayerTransportScene`: INTERNET, LAN and BLUETOOTH cards are all currently emitted as selectable choices (`unavailableKey=null`).
- `MultiplayerSetupScene`: Internet host/join/room-code and mode picker; LAN manual-IP/discovery/invitation path; Bluetooth test host/scan/connect path with permission/device discovery.
- `WndMultiplayerLobby`: room title, status, roster, ready/start/leave/cancel, back/exit behavior and explicit Local LAN pending behavior.
- `MultiplayerConnectionFlow`, `RoomLobbyPresentation`, `RoomLobbyState`, `MultiplayerErrorMessages`, `MultiplayerSceneLayout` and resource bundle tests.

## Findings

### UX-P0-01 — The transport chooser overstates current support

All three transport cards are active in the current `MultiplayerTransportScene`. Bluetooth routes to test/probe UI rather than an authoritative room; LAN can create/join local room foundation but match Start is disabled and gameplay commands reject. Existing Phase 21-B notes say unavailable LAN/Bluetooth authoritative-room modes should be visibly unavailable, so the docs and current source behavior disagree. The initial selection must communicate distinct states such as playable, transport-test-only, implementation-pending or disabled. Do not display a green-like connected/ready success for a raw socket.

### UX-P0-02 — LAN lobby is a room foundation, not a playable lobby

`WndMultiplayerLobby` has explicit local-LAN handling: host invite display, disabled Start/gameplay-pending state and guest Leave. This is safer than false success but means the common lobby UI is incomplete for LAN. Do not simply remove this guard until LAN gameplay transactions and native session lifecycle pass 21-C.3.

### UX-P0-03 — Bluetooth setup uses test language and cannot progress to match

The Bluetooth setup branch uses `bluetooth_test_host` / `bluetooth_test_connect`, scans and calls `startLocalTransportProbe`; the main session path rejects Bluetooth via `supportsAuthoritativeRoom`. Replace this with real room UX only after 21-C.4; otherwise preserve a clearly labelled diagnostic state and keep it out of normal playable transport selection.

### UX-P1-04 — Game-mode picker is Internet-only

`addGameModeControls` / `showGameModePicker` provide four choices in the Internet setup branch. LAN has no matching picker and uses a fixed four-player setup; Bluetooth is only a test. Mode and capacity choice must be driven by the transport × mode verified matrix, not duplicated hard-coded UI branches.

### UX-P1-05 — Server relays CHAT but the client has no chat surface

Worker `messages.ts` accepts and broadcasts CHAT; `MessageRouter` drops it because no player-facing chat UI is connected. Either finish the feature (client router, presentation, lifecycle, locale, message limits/moderation/abuse policy) or suppress it from supported protocol surface until it exists.

### UX-P1-06 — Existing visual proof is narrow and stale for full flow

Phase 21-A/B records English/Arabic keys, mixed-direction handling and Arabic transport/setup visual checks on Pixel_7_Pro portrait/landscape at older code revisions. Phase 21-B still has open English rendering, tablet/small-screen, touch-target, safe inset, accessibility, actual lobby, reconnect, cancel, retry and server-backed exit/rejoin. That evidence cannot be used to claim the complete user journey.

## Required screen/state acceptance inventory

Menu entry and back; all three transport states; platform permissions; device/IP discovery and invitation; host/join; duplicate/pending operation; loading/timeout/offline/retry; room code invalid/expired/full; roster and class selection; unready/ready/owner; start disabled/enabled; initial world loading; in-game connection status; pause; chat; action rejection; disconnect/reconnect/recovery; publisher changed; death/spectator/respawn; match end; leave/host exit; app pause/process recreation. Each must be tied to real server/native state or an explicit blocked/unsupported state.

## Remaining review

Need inspect every multiplayer screen and relevant gameplay overlay at all layout breakpoints; test actual input/Back/clipboard/copy/address validation; resource-key parity and fallback; safe-area/accessibility, screen readers/focus/controller/keyboard, English/Arabic RTL/LTR; and rendered UI on multiple Android form factors. No visual claim is made in this audit pass.


## Mode capacity and picker evidence

All four mode policy objects require 2 players minimum. Maximums are Co-op 4, PvP Arena 4, Deathmatch 6 and Survival 4. Internet setup derives the displayed max from `GameMode.getMaxPlayers()` after its mode picker; LAN host is fixed to Co-op and uses a four-player cap, and its setup has no equivalent mode picker. Bluetooth accepts only two devices today. Do not copy the Deathmatch six-player cap into a transport unless the transport can actually accept six authenticated peers and the game adapter can run the mode.

## Round 3 — UX sequence, chat and pre-match transition correction

### Actual LAN pregame route

The source-level flow is now traced more precisely:

1. LAN transport choice -> LAN Host/Join setup; Host creates the local authority/listener and TCP transport; Guest connects to the supplied invitation/IP and completes challenge-response.
2. Authenticated `CREATE_ROOM` / `JOIN_ROOM` reaches lifecycle v1; Manager receives authoritative ROOM_STATE and confirms membership.
3. `MultiplayerSetupScene`'s connection flow treats ROOM_CONFIRMED as success and switches to `HeroSelectScene`.
4. In `HeroSelectScene`, each supported class selection sends `HERO_SELECT` through authenticated local authority and waits for roster confirmation; supported local classes are Warrior, Mage, Rogue, Huntress and Duelist (Cleric is known by the wider game roster but excluded from current LAN ready proof).
5. After the class selection is confirmed, pressing the apparent Start control does not start `InterlevelScene`: it displays the explicit `lan_gameplay_unavailable` message and returns. Thus LAN reaches a synchronized room and class-pick state, not a playable match.

This is distinct from the Internet route: class selection/start transitions to `InterlevelScene`; after native Level creation, `GameScene.create()` sends initial `LEVEL_DATA` and `LEVEL_READY`; `WndMultiplayerLobby.tick()` is called from `GameScene.update()` and displays the authoritative Ready/Start lobby. LAN currently cannot reach that GameScene/start path.

### Lobby and chat surfaces

- `WndMultiplayerLobby.tick()` is invoked by `GameScene.update()`, not by the pre-match transport/hero-select scenes. It controls the Internet room's ready/start flow and includes a LAN-specific disabled-start/pending presentation if the game scene is somehow reached, but normal LAN pregame is stopped earlier at HeroSelectScene.
- `MessageRouter` explicitly drops `CHAT` with a comment that Android has no chat surface. Worker `messages.ts` accepts CHAT and broadcasts it to lifecycle room members; no player-facing text composer, message list, notification or moderation UX was found under the inspected Android/Core scenes, windows or UI.
- No dedicated multiplayer in-game HUD/connection overlay was found in the inspected `GameScene`, UI and windows source set. Existing game actor/sprite presentation may show RemoteHero characters but does not supply a robust multiplayer status/latency/peer roster indicator.

### Localization coverage detail

The four LAN-specific `HeroSelectScene` strings (`lan_gameplay_unavailable`, `lan_hero_selection_pending`, `lan_hero_selection_failed`, `lan_hero_not_supported`) exist in both `scenes.properties` and `scenes_ar.properties`; this is not a confirmed missing translation. However `MultiplayerResourceBundleContractTest` checks the English/Arabic `ui/multiplayer.properties` bundles and source references only in MultiplayerSetupScene, MultiplayerTransportScene, WndMultiplayerLobby and MultiplayerErrorMessages. It does not include HeroSelectScene or `scenes.properties/scenes_ar.properties` in that targeted multiplayer contract, so these new LAN messages do not receive the same targeted key parity guard. Add HeroSelectScene + scene bundle assertions to that contract, or create a scoped scene-message test.

### Screen/render proof still absent

Source tests exercise layout calculators, screen state/presentation and localization key contracts. No fresh rendered screen capture or actual Android UI walkthrough was performed in this audit. The source-level presence of portrait/landscape layouts and safe-area calculations is not rendered acceptance; tablet/very-small screens, accessibility, full Arabic/English route, modal focus/Back and orientation changes still need device/emulator screenshots and inspection.

## Round 5 — exact life-state and result UI evidence

- Worker unit/integration tests cover `resolveCompetitiveDeath`, `resolveCompetitiveMatchResult`, `resolveSurvivalDeath`, Survival terminal/depth result and Co-op Ankh life-state parsing, plus Manager competitive/Survival result JSON validation and one-time Survival presentation. Native integration tests include blessed Ankh in a remote-authority PvP retaliation path.
- No targeted Core test found for PvP/Survival unblessed-Ankh presentation (`Hero.die`, GameScene re-show or `WndResurrect`) and rejection/RESYNC state recovery.
- `GameScene.update()` invokes `WndSurvivalResult.showIfNeeded()` every frame; that screen is gated to SURVIVAL. No PvP/Deathmatch result screen source or show call was found despite Manager terminal result validation.
- No dedicated spectator scene/overlay/test found; current `RoomLobbyPresentation` only maps a roster state to a localized label, while `MessageRouter.applyPlayerDeath` marks native/remote actors dead.
- These are source-coverage findings only. No in-game rendering or two-peer elimination scenario was executed.

## Round 7 — competitive disconnect/leave UX

`WndMultiplayerLobby.tick()` hides the modal when `MultiplayerManager.SessionState.PLAYING`; its explicit Leave options are therefore lobby-only. The Worker explicitly rejects `LEAVE` for active PvP Arena and Deathmatch, while it handles voluntary in-match `LEAVE` only for Co-op/Survival. No separate in-game PvP/Deathmatch forfeit/leave control was found in the inspected Windows/scenes/UI search. An Android process/background/network loss is therefore treated as socket disconnect, not an explicit competitive retirement.

The UI must expose the actual policy: connection lost → reconnect grace countdown → resumed or forfeited/eliminated; and where an explicit quit is possible, obtain a clear confirmation that leaving will count as a forfeit. This UI depends on the durable mode-specific Worker policy and cannot implement its own client-only timer.

## Round 8 — Bluetooth screen is a transport test, not a room flow

The Bluetooth controls are intentionally labelled `bluetooth_test_host`, `bluetooth_test_connect` and `transport_test_disconnect`. Host setup requests up to 300 seconds of discoverability, then calls `startLocalTransportProbe`; Guest runs a Classic Bluetooth discovery session, shows a paged device picker and calls the same probe with the selected MAC. When RFCOMM socket callbacks report a real connection, the screen displays transport-connected status. It does not transition to HeroSelect or a room lobby because `startMultiplayerSession()` rejects Bluetooth through `supportsAuthoritativeRoom()` before its later Bluetooth branch.

This is more accurately a diagnostic transport test than a false in-room screen. Keep this distinction visible in future UI; do not accidentally promote a successful RFCOMM socket to an authenticated match. A full Bluetooth room UI should start only after room identity/membership/roster and native gameplay routes are implemented.

## Round 25 - in-match UX and capability disclosure closure

The transport chooser still presents Internet, LAN and Bluetooth as active choices although only Internet reaches a playable match. LAN proceeds through authenticated room/class selection but HeroSelect deliberately displays gameplay-unavailable rather than entering InterlevelScene. Bluetooth controls are diagnostic probes. WndMultiplayerLobby is a pregame modal and hides in PLAYING state.

The inspected in-match client has no player-facing CHAT surface (Worker relays it but MessageRouter drops it), no complete multiplayer connection/peer HUD, no PvP/Deathmatch result screen and no dedicated spectator/watch screen. Survival result presentation is not proof of competitive result UX. Existing screen tests cover state/presentation/layout/localization helpers rather than a current rendered walk through every route. Four LAN HeroSelect strings exist in English and Arabic scene resources, but the focused multiplayer resource-contract guard does not comprehensively cover this scene bundle path. Add locale parity assertions and real rendered accessibility/responsive acceptance; do not solve server policy gaps with client-only timers or fake outcomes.