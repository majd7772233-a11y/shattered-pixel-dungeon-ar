# Integrity Hold read-only operator route security contract

**Status:** design-only checkpoint for Phase 21-C.1-O.2. This document does not create an endpoint, authorize an operator, configure secrets, or make a held room repairable.

## Verified runtime boundary

- server/src/worker.ts currently routes /room/{roomCode} to MATCH_ROOM using idFromName(roomCode). It has no operator route.
- MatchRoom.fetch() currently accepts the WebSocket path and returns a generic 200 response for other paths. It has no private operator command dispatch.
- integrity-operator-auth.ts contains ES256 operator-token verification and an HMAC helper, but the helper binds only timestamp, method, path and body digest. It has no nonce.
- integrity-hold-inspection.ts is a read-only SQL inspection builder. It is not called by the Worker or MatchRoom.
- No operator keys/HMAC secret, durable nonce table, external immutable audit sink, archive ingestion path, repair command or hold-removal route is configured.

## Proposed route shape (not implemented)

Public Worker route:

POST /admin/rooms/{roomCode}/integrity-hold/inspect

Private Worker-to-DO route:

POST /__internal/rooms/{roomCode}/integrity-hold/inspect

The Worker must validate the exact public path and method, verify a short-lived ES256 Bearer token with integrity:inspect, derive one canonical roomCode, and select the DO using that same canonical value. It then constructs a new internal request; it must not forward the caller's Authorization header or player reconnect credentials.

The internal path includes the exact canonical room identifier. The signer must bind that full path into HMAC, and the receiving DO must require the exact same path. This binds the cryptographic request to the selected room: a signature for room A cannot be replayed against room B. The Worker must use the same parsed room identifier for both idFromName(roomCode) and the signed internal path.

The room-code parser must enforce the repository's actual room-code rules and a single canonical path-segment representation. Reject empty values, whitespace aliases, encoded separators, dot-segment forms, duplicate or trailing path segments, unexpected query parameters and non-canonical encodings. Do not trim, case-fold, decode/re-encode, or otherwise normalize a room code after selecting the DO.

## Internal request authentication

The HMAC input must be versioned and bind all of the following, in an unambiguous canonical encoding:

1. Protocol/version identifier.
2. Exact 13-digit millisecond timestamp, within the configured short acceptance window.
3. A fresh cryptographically random nonce (at least 128 bits, base64url encoded).
4. Exact HTTP method (POST).
5. Exact canonical internal pathname, including the room identifier; query strings are forbidden.
6. SHA-256 digest of the exact raw request-body bytes.

The nonce must be carried in a dedicated internal header and included in the HMAC input. Do not sign parsed-and-reserialized JSON: both sides must hash the exact body bytes. Reject duplicate/ambiguous headers, empty or malformed nonce values, stale/future timestamps, wrong methods, path mismatches, queries, oversized bodies and invalid signatures.

Enforce the body limit before buffering the full body. A post-request.text() size check alone is not a bounded read. Require the expected content type and use a bounded stream read (or equivalent hard byte cap) before decoding/parsing JSON.

## Durable one-use nonce consumption

After the HMAC, timestamp, path, method, body bound and payload shape are valid, the receiving DO must consume the nonce in its own durable SQLite database:

- Store a hash of the nonce, not the raw nonce, under a unique/primary-key constraint.
- Retain each accepted nonce longer than the maximum possible signature-validity interval, including clock-skew margin.
- Remove only expired nonce rows and insert the new nonce inside one state.storage.transactionSync() callback.
- The unique insert is the concurrency gate: for two concurrent requests carrying the same signed nonce, exactly one may proceed.
- Perform only synchronous SQL work inside transactionSync; do not await or leave a SQL cursor unconsumed inside the callback.
- A missing SQL store, schema error, transaction error, duplicate nonce or uncertain insert result must fail closed. Never fall back to an in-memory set, isolate-local cache or timestamp-only acceptance.
- The nonce store is per room DO. Room binding in the HMAC path is therefore mandatory; the nonce table alone is not a cross-room replay defense.

Nonce consumption is the only intended write performed by the inspect request path. The inspection builder itself must remain read-only and must not modify room_meta, publisher state, locks, reservations, claims, receipts, events, snapshots or lifecycle state.

## Operator-token replay is a separate control

The present JWT verifier returns jti as tokenId but does not durably consume or revoke it. Therefore, a valid operator token can be presented repeatedly until expiry; the internal nonce only prevents replay of one Worker-to-DO request and does not prevent a client from asking the Worker to create a new signed request with the same JWT.

Before exposing the route, define bounded request-rate controls and an auditable policy keyed to operator subject/token ID. Do not mistake internal nonce consumption for operator-token one-time use. Player reconnect Bearer tokens must never authorize operator access.

## Response and non-goals

The only allowed operation in this phase is inspect. The response must be an allowlisted diagnostic DTO, preserve inspectionOnly: true and repairCommitEnabled: false, report missing evidence as NO_GO, and never disclose player session tokens, internal HMAC secrets or private key material.

No repair, restore, clear, unquarantine, raw SQL, archive import or arbitrary operation selector is allowed. No request may remove the C.1-L Integrity Hold marker or change publisher/lifecycle state. The external immutable audit sink and trusted original archive are still absent; this contract does not waive those prerequisites for any later repair design.

## Required acceptance tests before route exposure

1. Worker rejects missing/malformed/expired ES256 tokens, wrong issuer/audience, insufficient scope and missing operator configuration before calling the DO. A player session token is not accepted.
2. Worker rejects wrong method, unknown path, extra/trailing segments, non-canonical room code, query parameters and invalid body before DO dispatch. Unknown MatchRoom paths return explicit 404/405, not a generic 200.
3. A valid inspect request reaches only the DO selected by the same canonical room code that is included in the signed internal path.
4. A signature generated for room A fails when presented to room B, even with identical body and timestamp.
5. Missing, malformed, altered, expired or future nonce/timestamp; changed method/path/body; query string; wrong signature; and oversized body are rejected.
6. Replaying the same valid signed request in one room fails. Two concurrent deliveries of the same nonce produce exactly one accepted inspection.
7. Replaying after Durable Object eviction/reconstruction still fails, proving the nonce record is durable.
8. Missing nonce storage, SQLite failure, transaction failure or ambiguous insert outcome causes a fail-closed response and no inspection.
9. SQL assertions prove that only the nonce table changes; the inspection builder's existing SELECT-only invariant remains true. The response contains no sessionToken or secret.
10. A repeated operator JWT with a newly signed nonce is counted/rate-limited according to the separate subject/jti policy.

These tests must exercise Worker routing and real Durable Object SQLite/WebSocketPair or equivalent DO integration, not only helper functions. Until they pass, keep the helpers unreachable.

## Current verification for this checkpoint

- Existing auth and inspection helper tests: 9/9 passed (6 auth/signature + 3 read-only inspection).
- npm exec -- tsc --noEmit: passed.
- These are baseline tests for the current helpers only. No nonce, route, cross-room, concurrency, eviction, rate-limit or real operator HTTP/DO integration test exists.
- No runtime source, schema, secret configuration or repair state was changed in this checkpoint.
