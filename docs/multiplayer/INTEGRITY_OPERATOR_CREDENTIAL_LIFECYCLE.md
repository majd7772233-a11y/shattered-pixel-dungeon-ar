# Integrity Hold operator credential lifecycle and global replay guard

**Status:** Phase 21-C.1-O.3 design-only. This document does not add a Durable Object binding, authentication endpoint, rate limit, audit integration, or credential issuer.

## Finding from the current helper

The current ES256 verifier validates issuer, audience membership, scope, bounded iat/exp, optional nbf, signature and JWKS key ID. It returns sub, kid and jti as an IntegrityOperatorIdentity. It does not persist or consume jti, revoke a token, enforce a per-subject request budget, or record an external audit acknowledgement. The Env interface currently contains MATCH_ROOM and optional operator JWKS/issuer/audience/HMAC strings only; there is no global operator-control binding.

This means signature verification alone cannot stop a still-valid signed token from being reused to create multiple newly signed internal requests, including requests to different rooms. A room-local nonce cannot solve that: the same JWT can be replayed at the Worker boundary and each new request can receive a fresh internal nonce.

## Required separation of the three identities

1. Operator token identity: issuer + key ID + subject + jti + exp + scope. This is verified at the Worker boundary and consumed globally.
2. Worker-to-DO request identity: exact canonical room target + method + path + timestamp + one-use random nonce + raw body digest. This is verified and consumed by the target room DO.
3. Inspection correlation: a distinct requestId used to correlate the accepted attempt and final result in the audit stream. It is not a credential and must not substitute for either jti or nonce.

Never reuse a player reconnect session token, game-room bearer token, jti, or internal nonce across these layers.

## Proposed global operator guard

Add a dedicated Durable Object namespace binding named INTEGRITY_OPERATOR_GUARD in a future reviewed implementation. A single stable object identity (one service-wide name, not roomCode) is responsible for all operator token consumption and rate decisions across Worker isolates and all MatchRoom instances.

The object is not publicly routed. Only the Worker uses its binding. Its internal request format must be versioned and authenticated by a dedicated Worker-to-guard service credential or an equivalent binding-authenticated design. Do not reuse the room HMAC key for unrelated purposes. If the binding or authentication material is absent, the operator route is disabled and rejects before calling MATCH_ROOM.

The global guard performs one synchronous SQLite transaction per verified operator request. It must atomically:
- Check the active per-subject token-bucket policy and refill state.
- Reject when the subject has no remaining budget, without dispatching to a room.
- Insert a one-use token-consumption record under a unique key derived from issuer, kid and jti.
- Debit the subject's token bucket for every authenticated attempt, including duplicate-jti attempts, so repeated replays do not bypass the rate budget.
- Return a typed decision (accepted, replay, rate-limited or unavailable) without leaking whether a particular operator account exists.

A unique constraint is the concurrency gate. Across simultaneous Worker isolates, rooms and requests, exactly one use of the same issuer/kid/jti tuple may be accepted. The global guard must persist its data across Durable Object eviction/reconstruction. It must not fall back to a Worker isolate cache, in-memory Map, per-room database, or timestamp-only decision.

Hash identifiers before persistence. Prefer keyed HMAC fingerprints using a dedicated index key to avoid storing raw jti or human-identifying subject strings. The index key must be separate from the JWT signing private key, room HMAC secret, and Worker-to-guard credential. Never persist the raw JWT, authorization header, player reconnect token or signing secrets.

Token-consumption rows must be retained until after exp plus the maximum allowed verifier/clock-skew margin. Pruning may delete only rows whose token can no longer pass JWT validation. The cleanup path must be bounded and transactional; if the guard cannot establish a safe retention boundary or has a schema/storage error, it fails closed. Put an explicit storage-capacity limit and operational alert on the global guard; never silently discard still-valid jti rows to make room.

## One-use token and retry behavior

The operator issuer must mint a fresh unpredictable jti for every inspection call (at least 128 bits of randomness; a canonical base64url representation is preferred) and a short-lived token. The inspection route accepts a token once, globally. Reusing the same token for another request or another room is a replay and is rejected.

Because a one-use token is consumed before the room DO is called, failures after consumption do not make that token reusable. A client must obtain a new token for a retry. This intentionally prefers replay safety over transparent retry of a potentially ambiguous request. The route should return a clear retryable service error for guard/audit/DO unavailability but must never retry with the already consumed token or synthesize a new token itself. No idempotent response cache is included in this phase.

## Rate policy

Use a per-subject token bucket in the global guard, not a per-room counter. Store only the subject fingerprint, remaining token count, and last-refill timestamp. Define capacity, refill rate, policy version, and maximum outstanding jti rows in reviewed deployment configuration before the route is enabled. Avoid guessing a production limit in source without an agreed operator workload.

All authenticated attempts consume budget, including duplicate jti attempts. Missing/invalid JWTs may be rejected before the guard; any coarse edge protection for unauthenticated traffic is a separate platform-level control. Clock rollback, malformed stored bucket state, integer overflow, storage failure, or unknown policy version must fail closed. The response may include a bounded retry hint but must not expose token fingerprints or internal counters.

## Audit acknowledgement boundary

The global guard is a replay/rate gate, not an immutable audit sink. Local SQLite rows in a Durable Object are durable storage but are not, by themselves, an independently immutable audit record.

Before dispatching an authorized inspection to MATCH_ROOM, append a metadata-only authorization-attempt event to a separately administered immutable audit sink and require a positive acknowledgement. Record the operator subject fingerprint, key ID, token fingerprint, target room fingerprint, operation, policy version, decision, requestId and timestamp. Do not send raw JWTs, player credentials, internal HMAC values, full room snapshots or diagnostic payloads to the audit sink.

After the DO inspection completes, append the outcome (NO_GO/inspection result status plus a digest/correlation value) and require acknowledgement before returning the diagnostic DTO. If the sink is unavailable at either required point, fail closed and do not expose diagnostic details. A token already consumed remains consumed. The sink must have independent access controls, retention, tamper-evidence/immutability guarantees and a documented operator review process. No such binding is configured today.

## JWT and JWKS parser hardening requirements

Before public route exposure, add negative tests and strict parsing for:
- Duplicate JSON member names in JWT header or claims; reject rather than accept parser-dependent duplicate semantics.
- Unsupported JOSE header extensions (including crit/b64 semantics not explicitly implemented) and unexpected algorithm/type forms. No algorithm negotiation.
- Non-canonical base64url segments and malformed UTF-8/JSON.
- Exact audience policy for this dedicated operator API; do not accept a token with unrelated additional audiences unless that sharing is explicitly approved.
- Canonical subject identifiers (bounded, stable, nonblank and non-PII where possible); jti must be opaque, high-entropy and globally unique.
- exp strictly greater than iat; nbf integer and consistent with exp; bounded iat age, short maximum lifetime and a single documented clock-skew rule.
- Public-only ES256 JWK material. If key_ops is present, enforce the documented verify-only policy rather than accepting malformed or unexpected operation lists. Reject ambiguous/duplicate kid values and private key parameters.
- Key rotation and emergency key revocation: retain only the minimum overlap of trusted public keys; removing a compromised kid must immediately make newly presented tokens fail. The issuer's private signing key never belongs in Worker bindings or source control.

The current helper has not yet been changed to implement these requirements. These are acceptance criteria, not claims about deployed behavior.

## Required acceptance tests

1. A valid token is accepted once; the exact same jti is rejected when replayed against a second room.
2. Two simultaneous requests using the same issuer/kid/jti across different Worker isolates and room IDs produce exactly one accepted guard decision.
3. A token with a new jti but the same subject consumes the shared per-subject budget across multiple room IDs.
4. Repeated duplicate-jti attempts consume the configured attempt budget and cannot evade throttling.
5. Guard storage eviction/reconstruction preserves used-jti decisions and token-bucket state.
6. Expired jti rows are pruned only after the token can no longer pass verifier time checks; still-valid jti rows are never pruned.
7. Missing binding, missing service credential, malformed response, timeout, transaction rollback or SQLite failure prevents room DO dispatch.
8. Audit sink rejects/unavailable/timeout before dispatch prevents room DO dispatch; outcome-ack failure prevents the diagnostic DTO from being returned.
9. Guard storage capacity exhaustion fails closed and triggers an observable operator alarm rather than deleting valid replay records.
10. Parser regressions reject duplicate JSON fields, unsupported JOSE headers, noncanonical encodings, extra audiences outside policy, malformed jti/sub, inconsistent time claims, invalid key_ops, duplicate kids and private JWK parameters.
11. Player reconnect tokens and room credentials never satisfy the operator JWT verifier.
12. Tests prove no bearer/JWT/index key/internal HMAC material is persisted or returned.

Use real Durable Object SQLite transaction tests for concurrency, persistence and eviction, plus Worker routing tests proving that every room path shares the same guard. Helper-only tests are insufficient.

## Current evidence and phase result

- Current complete Worker suite: 521/521 Vitest tests across 13 files; all six schema/protocol/routing/action validators passed.
- Current auth helper coverage remains six tests; it does not test jti consumption, cross-room replay, per-subject rate limits, audit acknowledgement, strict duplicate-field parsing or the parser requirements above.
- No global guard class/binding, audit sink binding, JWT issuer, token-consumption table, or rate limit has been implemented or configured.
- This phase is design-only. No runtime source, schema, Wrangler config, secret, room state, publisher state or Integrity Hold marker was changed. Keep the operator helpers unreachable until O.1/O.2/O.3 controls have been implemented and integration-tested through an approved editing path.
