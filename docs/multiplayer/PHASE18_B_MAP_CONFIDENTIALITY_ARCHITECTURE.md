# Phase 18-B map confidentiality architecture gate

**Status: DEFERRED UNTIL AFTER PHASE 22; no masking implementation is accepted.** Phase 18-B is closed for its agreed current scope, but this page remains the explicit future gate for competitive static-map secrecy. The current client-publisher model cannot provide it.

## Verified properties of the current implementation

- Competitive snapshots are generated per authenticated recipient and filter remote players, Mobs, dynamic entities and known event coordinates using native view radius plus server-side line-of-sight.
- The same snapshots still carry the complete tiles matrix, transitions, visitedPositions, mappedPositions, nativeLevelMetadataBundle, level dimensions and entrance/exit information.
- nativeLevelMetadataBundle is not merely cosmetic. The native bundle contains custom tiles/walls and other generation/runtime metadata; SPDLevelSnapshot serializes it as part of the native level state.
- The room handshake shares the authoritative match seed. Android stores the seed in authoritativeSeed and assigns it to Dungeon.seed, so removing the tile matrix alone would not prevent a participant with the same SPD generator from deriving seed-dependent layout.
- The Level Publisher is currently a connected player. It is elected from connected room participants, receives the complete native world required to run the original SPD actor scheduler, and can later be replaced by another player. The publisher therefore has omniscient map knowledge during its tenure.

## Why a partial mask is unsafe

WorldSnapshot.validateForRestore requires a complete tile matrix and native level metadata. WorldSnapshot.restoreWorld replaces native terrain and collision arrays and restores visited/mapped state. Replacing unknown cells with arbitrary walls, floor or placeholder terrain changes pathfinding, collision, line-of-sight, Mob AI and native mutation validation. Removing custom metadata or changing the shared seed can likewise diverge the publisher's native world from the persisted room state. The protected WorldSnapshot.java contract is intentionally unchanged.

Masking snapshots only for non-publishers is also insufficient: the current publisher is a player in the same competitive match, and publisher handoff moves that privileged view to another participant. No participant is a neutral trust boundary.

## Required architecture for a fair competitive privacy guarantee

1. Move native level simulation and Level Publisher authority out of player clients into a trusted non-player service running the same versioned SPD Java engine (headless or server-side runtime). It owns the full seed, level, native actor scheduler, Mob state, transitions and authoritative world mutations.
2. Keep the Worker as authenticated room gateway, transaction coordinator, persistence and match/scoring authority. It accepts validated player intents and forwards them to the trusted simulation authority; it does not approximate SPD combat or Mob AI in TypeScript.
3. Never send the full seed, complete tile matrix, full native metadata bundle or hidden transition layout to participants. Send only recipient-specific visible tiles, actors and map-reveal deltas, while retaining complete state solely inside the trusted simulation boundary.
4. Reconnect must restore only each participant's authorized discovered/visible view. Floor transitions, secret doors, traps, hidden actors and dynamic mutations must preserve the same visibility policy.

An alternative is an explicitly omniscient trusted-host game mode, but that changes the PvP fairness promise and is not equivalent to participant-private fog of war. It must not be silently treated as a successful Phase 18-B privacy implementation.

## Native headless feasibility evidence - 2026-11-24

A new isolated Gradle source set `core/src/headlessTest` proves that the original SPD Java/libGDX engine can initialize without a graphics backend on the local development JVM. `NativeHeadlessGenerationIntegrationTest` starts `HeadlessApplication`, loads the real core assets, initializes the original SPD platform/message support and generates the actual 30x30 SewerLevel. It asserts the native terrain matrix, transitions, Mob roster and Hero/Mob Actor scheduler registration, then regenerates the same depth from the same seed and compares terrain plus the initial Mob roster for deterministic equality. The isolated suite passes 2/2 and is included in `.github/workflows/multiplayer-ci.yml`.

This is an important feasibility proof for a future trusted JVM simulation host, but it is not that host: it does not yet provide a long-running per-room simulation process, isolated room state, authenticated Worker RPC, actor-tick orchestration, crash/recovery semantics or production deployment. It does not remove the current participant Level Publisher's access to the complete map and shared seed. The architecture gate remains BLOCKING until the non-player simulation authority and recipient-private map protocol are implemented and end-to-end tested.

## Acceptance tests required after the authority migration

- Assert that participant HELLO/WELCOME/ROOM_STATE/MATCH_START/SNAPSHOT/LEVEL_DATA/RESYNC contain no shared generation seed or complete hidden map/metadata.
- Verify the publisher role is never assigned to a participant and cannot be transferred to a participant during disconnect/reconnect.
- Verify two recipients at different positions receive different visible map subsets and that hidden terrain, transitions, metadata, actors and events cannot be recovered from payloads or replay.
- Verify reconnect and floor transition preserve each recipient's discovered map without exposing another participant's discoveries.
- Compare the trusted native world state with persisted Worker state across movement, Mob turns, combat, death, respawn and level transition.
- Run real end-to-end tests against the trusted simulation service and Durable Object, including authority failure/recovery and concurrent actions.

## 2026-11-25 selected runtime architecture and verified blockers

The concrete architecture selected for the trusted service is one isolated original-SPD Java Headless process per room, hosted by one container-bound Durable Object per room identity. The room Durable Object remains responsible for session/room identity, lifecycle, event sequencing, score/MATCH_END transactions, checkpoint revision and idempotency. The Java process owns the actual SPD Dungeon/Level/Actor/RNG/Mob simulation. A global shared JVM is rejected because engine state is process-global/static and would allow room state contamination.

The intended Cloudflare integration uses the Durable Object Container API and a stable per-room named Durable Object mapping. The complete simulation snapshot/checkpoint is private to the service and Durable Object storage; competitive clients receive recipient-private map-reveal data and only dynamic/event payloads whose coordinates are visible. The service contract, proposed command/restore/snapshot/shutdown operations, revision fencing and full acceptance list are documented in PHASE18_B_TRUSTED_SIMULATION_GATE.md. That document is the authoritative implementation gate for this migration.

**Current verified prerequisites:** on 2026-11-25 the account Containers Applications API returned HTTP 401 with an explicit message that deploying containers requires the Workers Paid plan. The local development machine has no Docker-compatible CLI/engine, so local Container development and building a Dockerfile-backed SPD image are unavailable. A prebuilt registry image could avoid Docker at deployment time, but no such SPD image exists or has been published. No billing plan was changed, no purchase was made, and no container application, image, Worker binding or Java simulation service was created. The current core Headless integration remains feasibility evidence only, not a trusted host.

The dynamic FOV audit has continued independently of the static-map blocker: native from/to/transitionPos positions are now included in event checks; confirmed lethal-Mob events remain visible after the Mob has been removed from committed world storage; token-current but disconnected sockets cannot request RESYNC/RECONNECT snapshots; and handleReconnect repeats the connected-state guard before replay/snapshot construction. These improvements do not change the static-world confidentiality decision.
## Current decision

Do not change the existing full native snapshot into a fake complete array of placeholder cells. Keep the present limited FOV guarantee accurately described as dynamic-entity/event filtering only, with the 2026-11-25 coordinate-alias, deleted-lethal-Mob and disconnected-session gates documented above. The agreed Phase 18-B closeout does not mark this privacy property complete. Resume the non-player native simulation boundary and recipient-private map contract only after Phase 22 closes; keep static-map privacy explicitly unavailable until the implementation and real acceptance tests pass.
