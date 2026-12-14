# Integrity Operator Guard — global Durable Object contract

**Phase:** 21-C.1-O.4  
**Status:** DESIGN ONLY — no class, binding, migration, route, or guard table exists.

## 1. Verified current deployment shape

The current server/wrangler.jsonc declares only MATCH_ROOM to class MatchRoom. Migration v1 creates the MatchRoom SQLite class. Env has no INTEGRITY_OPERATOR_GUARD binding, audit sink binding or guard service credential. The current auth helper returns JWT jti but does not consume it.

The guard must be a new SQLite Durable Object class and a new monotonic migration:
- Add an INTEGRITY_OPERATOR_GUARD namespace binding to a future IntegrityOperatorGuard class.
- Add a migration after v1 that creates IntegrityOperatorGuard as a SQLite class.
- Never edit/rewrite migration v1 or rename/rebind MATCH_ROOM.
- Use one stable service-wide object identity, e.g. idFromName("spd-integrity-operator-guard:v1"). Never derive it from a room code, operator, token or caller input.
- Do not expose the guard through a public Worker URL. Only the authenticated operator Worker path calls this binding.
- Add a dedicated Cloudflare Vitest Durable Object integration suite for the guard; do not weaken or repurpose MatchRoom migration tests.

These are proposed changes only; none has been made.

## 2. Responsibilities and independent keys

The guard serializes two decisions globally across Worker isolates and all rooms:
1. Consume the operator JWT identity exactly once.
2. Apply one per-subject request budget.

It does not replace ES256 verification, select a room, inspect room SQL, consume the room-local HMAC nonce or write the external audit log. The Worker verifies the JWT first, then sends verified identity and operation through an authenticated private guard call. The guard never trusts identity fields from an unauthenticated request.

Keep these key purposes independent:
- JWT issuer private signing key, held only by the issuer.
- Worker-to-guard request-authentication key.
- Pseudonymous index key used only to derive HMAC fingerprints for persisted identities.
- Worker-to-MatchRoom HMAC key.

Never reuse the room HMAC key for guard authentication. Never store raw JWTs, Authorization headers, player reconnect credentials, room HMAC keys, guard service keys or issuer private keys in guard SQL or responses.

## 3. Private command contract

Proposed private operation: POST /__internal/integrity-operator-guard/v1/consume

Required fields:
- schemaVersion = 1
- guardRequestId: fresh random correlation value
- issuedAtMs: exact 13-digit millisecond timestamp
- guardNonce: fresh random nonce, at least 128 bits
- issuer, keyId, subject, tokenId (jti), tokenExpiresAtSeconds
- required scope and operation name
- targetRoomFingerprint derived by the Worker from the canonical roomCode
- policyVersion

The exact method/path/timestamp/guardNonce/guardRequestId and SHA-256 of exact raw body bytes are bound by a private request MAC or equivalently authenticated binding. Reject queries, unexpected fields, malformed headers and oversized bodies. Enforce a bounded stream read before parsing JSON.

The guard nonce is neither operator jti nor room DO nonce. It prevents replay of the Worker-to-guard envelope. A duplicate guardNonce/guardRequestId is rejected without reissuing a grant or double-charging the budget.

## 4. Durable SQLite schema

Minimum logical schema (exact SQL to be reviewed against Workers SQLite API):

### used_operator_tokens
- token_fingerprint TEXT PRIMARY KEY
- subject_fingerprint TEXT NOT NULL
- key_fingerprint TEXT NOT NULL
- expires_at_ms INTEGER NOT NULL
- first_seen_at_ms INTEGER NOT NULL
- policy_version TEXT NOT NULL

token_fingerprint = HMAC(indexKey, issuer || separator || kid || separator || jti). It is unique across all rooms. Retain it beyond exp plus the maximum verifier clock-skew allowance and a documented safety margin.

### subject_rate_buckets
- subject_fingerprint TEXT PRIMARY KEY
- available_units INTEGER NOT NULL
- last_refill_at_ms INTEGER NOT NULL
- policy_version TEXT NOT NULL
- updated_at_ms INTEGER NOT NULL

Use bounded integer/fixed-point arithmetic, not floating-point token accumulation. Check arithmetic overflow and enforce configured ranges. A missing, malformed, future-dated or unknown-policy bucket is an integrity failure, not a reason to reset the subject to a full bucket.

### consumed_guard_requests
- request_fingerprint TEXT PRIMARY KEY
- expires_at_ms INTEGER NOT NULL
- first_seen_at_ms INTEGER NOT NULL

This protects the private Worker-to-guard envelope itself and is separate from used_operator_tokens. Retain beyond the complete accepted timestamp window and clock-skew margin.

Never persist raw subject, jti, JWT, nonce, room code or bearer material when a keyed fingerprint is sufficient.

## 5. Atomic decision semantics

All state-dependent operations execute inside one synchronous state.storage.transactionSync callback. No await, network call, timer or unconsumed SQL cursor is allowed inside it.

For every valid, authenticated and previously unseen guard request:
1. Validate schema/policy version, timestamp, request MAC and nonce syntax before SQL mutation.
2. Inside the transaction, uniquely insert the guard-request fingerprint. A duplicate is rejected as an internal-request replay and does not grant dispatch or charge budget again.
3. Read and validate the subject bucket; refill with bounded integer arithmetic.
4. Debit one unit when available. If empty, preserve zero and classify the attempt as rate-limited.
5. Attempt the unique insert of the operator token fingerprint even if rate-limited. This burns a valid first-use jti so it cannot become usable when the bucket refills.
6. If jti already exists, classify as replay. If budget was available, the duplicate-jti attempt still consumes one unit. If budget is empty, return rate-limited without exposing more identity information.
7. Commit the bucket update, consumed guard request and first-use jti together. Duplicate jti is a typed decision, not an exception that rolls back the budget debit. Any unrelated SQL/storage error rolls back all mutations and returns UNAVAILABLE.

Decision values:
- ACCEPTED: first use of jti and one budget unit available. Return a short-lived, one-operation grant bound to guardRequestId, requestId, operation, target room fingerprint and policy version.
- REPLAY: jti was already consumed, or the internal guard request was replayed. Never dispatch to a room.
- RATE_LIMITED: the first authenticated jti is nevertheless consumed; no room dispatch. Return only a bounded retryAfterMs hint.
- UNAVAILABLE: storage/configuration/schema/transaction is uncertain. Never dispatch.

The grant is not a player credential and is not sufficient to authorize MatchRoom by itself. The Worker must verify all grant correlations and still perform the separate target-bound Worker-to-DO HMAC + one-use nonce hop.

If the guard call times out or the response cannot be validated, the Worker fails closed. It must not retry the same guard request and reuse a possibly lost ACCEPTED grant. The jti remains consumed if the transaction committed; a later attempt requires a fresh token.

## 6. Rate, retention and capacity

Production capacity, refill amount/interval, clock-skew allowance, max JWT lifetime, max outstanding jti rows and cleanup batch size are explicit reviewed config, not guessed source constants.

Every unique authenticated guard call consumes a unit if available, including duplicate-jti replays and first-use requests later denied by rate policy. Every first authenticated jti is consumed even when rate-limited. Exact replay of the same guard envelope is rejected at the guard-request nonce gate and does not charge twice.

Cleanup is bounded and transactional. Delete a used token only after it is outside the verifier acceptance horizon. Never delete unexpired fingerprints to create room. Cleanup may use a bounded alarm, but failure/capacity exhaustion must fail closed and alert operators. Do not silently weaken replay retention.

One global SQLite DO serializes low-volume administrative operations. Do not shard by room or subject without a proof of globally linearizable jti consumption and rate accounting.

## 7. Required integration tests

1. The same issuer/kid/jti is accepted once and rejected for every other room.
2. Concurrent requests through separate Worker requests and different room IDs yield exactly one ACCEPTED result for the same jti.
3. Different jti values for one subject consume a shared bucket across rooms.
4. A first-use token received while rate-limited is burned and cannot be accepted after refill.
5. Duplicate-jti attempts consume budget when available; exact replay of the same guard envelope does not double-charge.
6. Eviction/reconstruction preserves jti consumption, rate state and guard-request replay records.
7. Cleanup never removes a token while the Worker verifier could still accept it.
8. Clock rollback, invalid bucket fields, policy mismatch, overflow, storage full, schema error and transaction failure all fail closed.
9. Missing binding/key, wrong MAC, wrong path/method, query, body mismatch, malformed nonce and oversized request reject before room dispatch.
10. Worker rejects guard results with wrong target, operation, request ID, policy version, signature or grant expiry.
11. Two room routes resolve to the same stable guard instance.
12. No raw jti, JWT, subject string, room code, bearer token or secret appears in SQL, responses or logs.

Use actual SQLite Durable Object transaction tests for uniqueness, concurrency and eviction. Helper-only tests do not close these requirements.

## 8. Current result

No IntegrityOperatorGuard class, SQL migration, Wrangler binding, service credential, runtime route or guard integration test exists. This document is the O.4 design and acceptance contract only. Do not expose the current helpers until O.2 room-bound nonce protection, this global guard, and O.5 immutable audit acknowledgement are implemented and tested.
