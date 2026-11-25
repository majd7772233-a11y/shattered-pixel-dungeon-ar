# Phase 18-B — Trusted native simulation gate

**Status: DEFERRED UNTIL AFTER PHASE 22.** Architecture and acceptance requirements are documented, but no trusted simulation service exists. Do not start provisioning or deployment as part of the Phase 18-B current-scope closeout.

## Why the current Level Publisher cannot satisfy competitive map secrecy

The current Co-op/native-world protocol elects a connected player as the Level Publisher. That player runs the original SPD engine and has the complete native level in process memory. Worker-side per-recipient FOV can filter dynamic entities and event coordinates, but it cannot conceal static terrain, transitions, native level metadata, or a world-generation seed that the participant already possesses.

Removing those fields from a PvP/Deathmatch snapshot without moving simulation authority would not be a valid fix. The client still runs the original SPD Level, Actor scheduler, pathfinding, Mob AI, traps, terrain interactions, and floor transitions. A client with a partial or fabricated map cannot be treated as an authoritative native SPD runtime. Likewise, generating a second map locally from a shared seed does not conceal the map.

The existing core Headless test is deliberately narrower: it proves that the original core assets initialize under libGDX Headless, a real Sewer floor and Mob roster can be generated, actors register with the scheduler, and a fixed seed reproduces terrain and the initial roster. It does **not** prove an authoritative per-room turn loop, network command execution, persistent simulation process, or competitive map confidentiality.

## Selected architecture: one native SPD process per room

Use Cloudflare's Durable Object Container API when the account/runtime prerequisites are met:

1. MATCH_ROOM remains the room/session/transport boundary. It authenticates each socket, enforces room membership and mode rules, persists scoring and MATCH_END, owns sequence/idempotency, and performs recipient-specific disclosure.
2. A dedicated container-bound Durable Object is addressed by a stable room identity. Its getByName(roomId) mapping owns exactly one native simulation container for that room. Do not use a shared singleton simulation process for multiple rooms.
3. Each container runs one isolated Java process using the original SPD core engine with the libGDX Headless backend. A process-per-room boundary is intentional because SPD Dungeon, Actor, Level, RNG, and other engine services are process-global/static. Different rooms must never share those globals.
4. The Java process owns seed generation, complete native terrain/transitions, Actor scheduling, Mob AI, traps, buffs, combat outcomes/RNG, floor changes, loot, and the canonical world tick. A connected participant may send an intent but is never the native-world authority.
5. The room Durable Object persists the latest committed engine checkpoint/revision and its own lifecycle metadata in durable storage. On container exit/restart, it restores the process from the last committed checkpoint before accepting another state-changing intent. A term/revision fence prevents a stale or duplicate process from committing the same turn twice.
6. The Worker only commits a command after the native service returns a validated canonical result for the expected room, revision, sequence, and command identity. Result persistence, event append, score/life-state changes, and recipient fan-out remain transactional and idempotent.

The intended Cloudflare routing primitive is a container associated with a Durable Object. The current Containers documentation describes named Durable Object instances for scaling/routing and ctx.container.start() for starting the instance:
- https://developers.cloudflare.com/containers/configuration/scaling-and-routing/
- https://developers.cloudflare.com/containers/api/durable-object-container/
- https://developers.cloudflare.com/containers/configuration/wrangler/

The design is explicitly one room per container-bound Durable Object, not one global Java server. Cloudflare notes that the Durable Object controls the container lifecycle and routes requests to its process; a stopped container may restart, so the room's durable checkpoint must remain authoritative.

## Required native simulation contract (to implement after the runtime is available)

The following are proposed service operations, not existing endpoints:

- GET /health — process readiness, engine build/version, room identity, active simulation revision.
- POST /v1/room/restore — load a durable checkpoint and verify its room/revision/hash before becoming ready.
- POST /v1/command — accept one authenticated-by-Worker, idempotent player intent against an expected revision; run the original SPD logic and return the canonical result/events/new checkpoint revision.
- GET /v1/snapshot — return a canonical server snapshot for server-side persistence/recovery only. This full snapshot must never be forwarded wholesale to competitive clients.
- POST /v1/shutdown — graceful checkpoint/stop handshake when the room is idle or being retired.

The actual protocol must be versioned and bounded. It must reject wrong-room commands, stale revisions, duplicate command IDs with altered payloads, illegal actor turns, non-ALIVE players, invalid floor transitions, and results that do not advance from the exact expected state. Worker event sequence and engine revision must commit together or not at all.

## Competitive disclosure rule after authority migration

PvP Arena and Deathmatch clients receive only:
- Their own authoritative Hero state and authorized roster/life-state/score information.
- Cells and static features currently revealed to that recipient by the native SPD radius-and-LOS policy (plus only the minimal remembered-map representation the game explicitly supports).
- Dynamic Mobs, players, heaps, traps, blobs, plants, and event details only when every disclosed coordinate is visible to that recipient.
- Opaque sequence-skip markers for hidden sequenced events, never the hidden event's type, target identity, coordinates, rewards, or payload.

They must **not** receive the complete level tile array, undiscovered transitions, native level metadata bundle, room/world seed, complete Mob roster, or unfiltered snapshots through initial join, LEVEL_DATA, LEVEL_READY, RESYNC, reconnect, or any fallback/error path. Snapshot and replay code must have one shared recipient-specific policy, not separate weaker paths.

Co-op and Survival may retain their documented shared-map behavior; mode policy must decide disclosure on the server, not a client-supplied flag.

## Required release/acceptance tests

The trusted simulation and static-map privacy property cannot be marked complete until these run against the actual Java container and real Worker/Durable Object path after Phase 22:

1. Two named rooms run concurrently with different fixed seeds and prove there is no cross-room Dungeon/Actor/RNG/world-state contamination.
2. A room generates a real SPD floor, processes player intents and Mob/AI turns on the server, and returns deterministic results for fixed seed + command sequence.
3. Killing/restarting the container restores the exact committed world and scheduler state; replaying the last command does not advance time, award loot, score, death, or events twice.
4. A former process/authority with an old revision cannot commit after restart or handoff.
5. A malicious participant cannot fabricate Mob HP, Hero HP, hit/miss, loot, XP, kill credit, respawn state, terrain, transition, or winner by sending a client-computed result.
6. Two/four-player simultaneous lethal commands converge to one serialized score table and one MATCH_END, including draw/tiebreak and attacker/defender self-death permutations.
7. A capture of every outbound frame for two competitive recipients proves hidden static cells/transitions/metadata/seed and hidden dynamic entities are absent from join, action fan-out, LEVEL_DATA, RESYNC, reconnect, replay, and terminal snapshots.
8. A recipient's visible/unseen boundary, LOS obstruction, movement aliases, collateral deaths/loot, Mob death after deletion, and missing position all fail closed without suppressing valid visible events.
9. Native engine, Worker, schema, Durable Object SQLite, container image build, restart/rollback, and exact-HEAD CI all pass.

## Current external blockers (verified 2026-11-25)

- The Cloudflare Containers API request for this account returned HTTP 401 with the explicit entitlement message: **“Deploying containers requires the Workers Paid plan.”** No plan was changed and no purchase was made.
- Cloudflare's official pricing documentation states that Containers are available through the Workers Paid plan (minimum USD $5/month) with additional active memory/CPU/disk usage charges. The account API response independently confirms the current entitlement block. See https://developers.cloudflare.com/containers/platform/pricing/ and https://developers.cloudflare.com/workers/platform/pricing/.
- The development machine has no Docker-compatible CLI/engine, so local Container development and building a Dockerfile-backed image are unavailable. Cloudflare can deploy an already-published registry image without Docker at deploy time, but no prebuilt SPD image exists or has been published. See https://developers.cloudflare.com/containers/guides/local-dev/ and https://developers.cloudflare.com/containers/guides/deploy/.
- No container application, Java simulation service, image, or live service was deployed or created during this phase.

**Deferred completion rule:** Phase 18-B may close for the explicitly agreed current scope, with static-map confidentiality marked unavailable and deferred. After Phase 22 closes, this gate becomes active again. Do not claim competitive static-map secrecy or close this security property until the trusted native simulation, recipient-private map disclosure and the real container/Worker acceptance suite above are implemented and verified. Local Headless generation and player-publisher FOV tests are prerequisite evidence only, not substitutes for that service.