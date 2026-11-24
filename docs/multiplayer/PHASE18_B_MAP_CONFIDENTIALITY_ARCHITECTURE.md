# Phase 18-B map confidentiality architecture gate

**Status: BLOCKING; no masking implementation is accepted.** This note records why the current client-publisher model cannot provide competitive static-map secrecy and the architecture required to do so.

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

## Current decision

Do not change the existing full native snapshot into a fake complete array of placeholder cells. Keep the present limited FOV guarantee accurately described as dynamic-entity/event filtering only. Phase 18-B and aggregate Phase 18 remain open until the non-player native simulation boundary and recipient-private map contract are implemented and verified.
