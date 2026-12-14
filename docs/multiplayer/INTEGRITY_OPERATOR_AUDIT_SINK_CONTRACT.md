# Integrity Hold operator audit sink — append and acknowledgement contract

**Phase:** 21-C.1-O.5  
**Status:** DESIGN ONLY — no audit provider, binding, credential, retention lock or immutable receipt has been provisioned.

## 1. Purpose and separation

The audit sink is a separately administered record of operator access decisions and outcomes. It is not:
- the global operator replay/rate guard;
- the room-local HMAC nonce table;
- the Durable Object room database;
- a copy of full diagnostic payloads;
- the independent immutable archive needed to restore exact original processed_actions and events rows.

A successful audit append does not prove that the original room receipt/event archive exists. A Durable Object SQLite row or local log is not an independently immutable external acknowledgement.

This contract is provider-neutral. The future adapter must target a separately administered immutable/append-only service with independent access controls, enforced retention, tamper evidence and a verifiable durable-write acknowledgement. Callers cannot select a destination, tenant, bucket, collection, URL or credential.

## 2. Sink adapter contract

Logical operation: append(eventEnvelope) -> signed durable receipt.

Each event includes:
- schemaVersion and eventType;
- eventId, globally unique and idempotent for one event;
- requestId, shared by authorization and outcome events;
- eventCreatedAt and policyVersion;
- operation and decision/outcome;
- operator subject fingerprint, key fingerprint and token fingerprint;
- target room fingerprint;
- evidence/diagnostic digest where applicable;
- prior eventId or correlation reference.

Do not include raw JWTs, Authorization headers, player reconnect credentials, room HMAC values, guard service keys, full room codes, snapshots, event payloads, inventory data, player names or unrestricted error stacks. Use keyed pseudonymous fingerprints and minimized reason codes.

### Idempotency and conflict rules

The sink enforces eventId as a unique idempotency key:
- Same eventId + same canonical event digest returns the original durable receipt and creates no duplicate.
- Same eventId + different digest is a hard conflict and never overwrites the original.
- Retry after network uncertainty uses the exact same eventId and exact same canonical bytes.
- A new attempt gets a new requestId and eventIds.

The Worker verifies the receipt cryptographically against a pinned audit receipt public key or equivalent authenticated provider proof. TLS/HTTP 2xx alone is not proof of immutable retention.

A valid receipt binds eventId, canonical event digest, sink record/version ID, append sequence or immutable object version, acceptedAt timestamp, retention-policy identifier, immutability/lock state and provider signature. Reject missing fields, digest mismatch, wrong key, expired proof, mutable retention, duplicate conflict or ambiguous acceptance.

## 3. Read-only inspection event state machine

For the only permitted future operation in this scope, inspect, use this ordered protocol.

### A. Authorization attempt — before MatchRoom dispatch

1. Verify the operator ES256 token and integrity:inspect scope.
2. Obtain ACCEPTED from the global guard. The jti is now consumed.
3. Validate grant correlation, operation, target room fingerprint and expiry.
4. Build a metadata-only event integrity.inspect.authorized with stable eventId derived from requestId and event phase.
5. Append to the external sink and verify the immutable receipt.
6. Only after receipt verification may the Worker construct the distinct target-bound Worker-to-DO HMAC request and one-use room nonce, then call MatchRoom.

If the sink is unavailable, rejects, times out, returns a malformed receipt, has a digest conflict or cannot prove immutable retention, do not call MatchRoom and do not expose diagnostics. The consumed jti stays consumed; the operator needs a fresh token for another attempt.

### B. Inspection outcome — before returning diagnostics

1. Receive and validate MatchRoom response against requestId, room fingerprint, operation and allowlisted diagnostic schema.
2. Build integrity.inspect.outcome with decision (including NO_GO), bounded reason codes, response DTO digest and correlation to the authorization event.
3. Append the outcome and verify the immutable receipt.
4. Only after receipt verification may the Worker return the diagnostic DTO.

If MatchRoom times out or the Worker cannot determine whether inspection ran, append integrity.inspect.outcome_unknown with a bounded reason when the sink is reachable. Never return an unacknowledged diagnostic payload. Do not retry an ambiguous dispatch with the consumed token or same requestId. A new attempt needs a new token and requestId.

If the sink fails after MatchRoom returns, suppress the diagnostic DTO and return a generic service-unavailable response. Do not persist a plaintext fallback in room metadata, Worker logs, local files or response cache. The authorization event remains evidence that the attempt was approved and dispatched.

## 4. Event chain and evidence integrity

For each request, require:
- integrity.inspect.authorized
- exactly one terminal outcome: integrity.inspect.completed, integrity.inspect.no_go, integrity.inspect.failed or integrity.inspect.outcome_unknown

Every event references the same requestId and prior eventId. The immutable receipt binds the canonical event digest. A missing terminal event is an alertable incomplete request, not proof that inspection did not occur.

Never edit or delete an earlier event to reflect a later state. Append a correction event with a new eventId and a reference to the original. Corrections require an operator identity and reason. Reusing an eventId with different content is an integrity incident.

## 5. Operational and retention requirements

Before enablement, the audit owner defines:
- separate service/account ownership from the game Worker and room Durable Objects;
- append-only Worker identity with no overwrite/delete/retention-bypass permission;
- independent reviewer identity and protected emergency administration;
- immutable retention mode, retention duration and legal-hold policy;
- encryption at rest, receipt-signing key custody, rotation and emergency revocation;
- maximum append latency, timeout, availability objective, capacity and cost alerts;
- clock source and tolerated skew;
- incident alert destinations and operator review cadence;
- tested export and receipt-verification procedures.

Never make the sink writable by players, publishers or client devices. Never put sink credentials in APKs, preferences, room rows, public config or source control.

No silent buffer-and-forward mode is allowed for a request whose response reveals diagnostics. The Worker fails closed when acknowledgement is absent or unverifiable. Do not replace an unavailable sink with console logs or the guard DO SQLite database.

## 6. Future repair operations require a separate two-phase audit barrier

Inspection is read-only. A later repair is a separate higher-risk state machine; this document does not authorize or implement repair.

A cross-service transaction cannot atomically commit an external sink and a room SQLite transaction. Therefore a future repair must not clear the hold in the same transaction that changes room evidence and merely hope an external append succeeds afterward.

The future repair barrier is:
1. Append and verify integrity.repair.prepared, binding two distinct operator identities, ticket/reason, room/hold/evidence/plan digests, expiry and one-use approval IDs.
2. In the room DO, execute the exact CAS-protected repair transaction. If successful, commit the exact local audit row and a durable repair-finalization-pending marker while keeping publisher readiness disabled and the Integrity Hold effective. On mismatch, roll back every room write and retain the hold.
3. Append integrity.repair.committed_pending_release (or integrity.repair.aborted) to the external sink and verify its immutable receipt.
4. Only after the committed-pending-release receipt is verified may a second room transaction compare the pending marker, evidence/plan hashes and receipt identity, then remove the hold and pending marker atomically. Keep publisher-ready term absent until normal successor rebase succeeds.
5. If sink acknowledgement or final compare-and-swap fails, retain quarantine. Retries must be idempotent against the same repair ID and exact plan digest.

The local audit row, external receipts and pending marker must remain correlatable. This is a future repair requirement; no current command performs these steps.

## 7. Failure matrix

- Invalid token/scope: reject before guard and room dispatch.
- Guard replay/rate decision: reject; no room dispatch.
- Guard unavailable or ambiguous: fail closed; no room dispatch.
- Authorization audit append/receipt failure: no room dispatch; jti remains consumed.
- Room DO rejects/fails: append bounded outcome if possible; never reveal raw room state.
- Room DO timeout with uncertain completion: append outcome_unknown if possible; suppress diagnostics; no automatic redispatch.
- Outcome append/receipt failure: suppress diagnostics; return generic service unavailable.
- Invalid, mutable or mismatched receipt: integrity failure; never return diagnostics.
- Audit capacity/retention unknown: disable operator route and alert; no local-log fallback.
- Future repair audit failure at any stage: preserve Integrity Hold and publisher-not-ready state.

## 8. Required tests before enabling inspect

1. Valid authorization event is acknowledged before any MatchRoom stub or real DO is called.
2. Sink outage, timeout, error response, malformed receipt, digest mismatch, invalid signature, wrong eventId, mutable retention or ID/body conflict prevents room dispatch.
3. Same eventId and same body is idempotent; same eventId with different body hard-fails.
4. Valid MatchRoom diagnostics are not returned until outcome append has a valid immutable receipt.
5. Outcome append outage suppresses diagnostic body and does not persist fallback copies in room metadata, Worker logs or cache.
6. Timeout after dispatch records outcome_unknown and does not redispatch with old token/requestId.
7. Event order, requestId correlation and exactly-one-terminal-outcome are checked across Worker restart/retry scenarios.
8. Receipt tampering, wrong signer, expired receipt, wrong digest, wrong retention mode and duplicate-event conflict are rejected.
9. Audit events contain no raw room code, JWT, jti, credentials, player PII, snapshot or event payload.
10. Audit writer cannot overwrite/delete prior records or weaken retention; reviewer identity is distinct and read-only.
11. Sink unavailability at every future repair barrier retains the hold and publisher-not-ready state.
12. Tests prove the audit service is independent from the trusted original room archive used to restore receipt/event evidence.

## 9. Current result

No external sink, binding, signing key, retention lock, immutable receipt verifier or operational alert is configured. The inspection builder reports EXTERNAL_IMMUTABLE_AUDIT_SINK_NOT_CONFIGURED and must remain NO_GO. This is a contract only: it does not authorize a live inspect route, repair, hold removal, publisher promotion or gameplay.
