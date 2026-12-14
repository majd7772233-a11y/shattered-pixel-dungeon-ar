# Publisher Handoff Integrity Hold — Audited Recovery Runbook

**Status: DESIGN ONLY — NOT AN EXECUTABLE OPERATOR PROCEDURE.** The current Worker/Durable Object implementation has no authenticated administrator plane, repair command, supported room-storage export path, or application-level repair audit log. Until those capabilities exist and are reviewed, the supported outcome is to preserve the quarantine. Do not alter the marker through a player session or an improvised storage interface.

## 1. Scope

This procedure is for the durable room metadata key publisherHandoffIntegrityHold, schema version 1, written after the publisher-handoff transaction rolls back with NATIVE_MUTATION_RESERVATION_RECEIPT_MISMATCH.

The marker contains schemaVersion, reason, publisherId, publisherTerm, mutationOwnerId, requestId, actionType, depth, and recordedAt.

The objective is to recover one exact previously committed journal state and then complete the existing publisher-handoff cancellation semantics without running the Native action again. If the original journal cannot be proven from independent evidence, the room remains quarantined.

## 2. Verified current access boundary

- server/src/worker.ts forwards /room/{roomCode}/... to the named Durable Object. Other paths return the public API information response.
- server/src/protocol/types.ts defines Env with MATCH_ROOM only. There is no administrator binding, role, secret, or application audit-store binding.
- MatchRoom.fetch() accepts the /websocket upgrade. Its optional Bearer credential is a player reconnect token: the Durable Object matches it to players.session_token, identifies that player, and rotates the token after accepting the socket. It does not authenticate an operator or administrator.
- A room code, player ID, room owner, level publisher, or player Bearer token is not administrative authorization.
- While held, messages.ts rejects mutation frames with PUBLISHER_HANDOFF_INTEGRITY_HOLD. PING, RESYNC, RECONNECT, and CHAT remain protocol-allowed. actions.ts also rejects LEVEL_DATA under the hold. None of these paths repairs or clears the marker.
- The marker prevents publisher readiness and reconnect auto-promotion, and survives Durable Object eviction/reconstruction.

Therefore, no current Worker route or player WebSocket is a repair channel. Do not improvise a dashboard, generic storage console, player client, test fixture, or ad-hoc deployed route as an operator interface.

### Current Phase 21-C.1-N implementation status

- server/src/admin/integrity-operator-auth.ts now contains isolated ES256/P-256 operator token verification and HMAC Worker-to-Durable-Object request-signing primitives, with six unit tests. These are not wired into the Worker or Durable Object fetch handlers.
- server/src/admin/integrity-hold-inspection.ts contains a read-only SQL inspection builder for the marker, publisher/lifecycle metadata, exact Native reservation tuple, processed receipt/event digests, snapshot digest/completeness, claims, and NO-GO reasons. It is not called by a live route.
- Env declares optional operator JWKS/issuer/audience and internal HMAC bindings, but no keys/secrets are configured and no external audit sink exists.
- The Worker route integration was blocked by the WebGPT security filter. worker.ts and MatchRoom.fetch() remain unchanged. Therefore, there is no live operator control plane, no authenticated inspect/dry-run endpoint, and no Durable Object integration test for it.

This partial implementation does not change the recovery safety rules below. Keep the hold in place.


## 3. Required read-only evidence

A future operator must obtain a platform-supported read-only Durable Object storage export or backup. It must be independent of the affected player/client, immutable for the incident, hashed, and retained without modifying the source room.

Capture full values for:

**Hold and authority**
- publisherHandoffIntegrityHold.
- roomLifecycleVersion, roomLifecycleState, gameMode, gameStatus, depth, currentSequence.
- levelPublisher, levelPublisherTerm, levelPublisherReadyTerm, roomOwnerId.
- Exact room/Durable Object identity and storage schema version.

**Pending Native intent and idempotency**
- nativeRoomMutationPending and nativeMutationPending:<mutationOwnerId>.
- The complete processed_actions row for requestId: player_id, sequence, result_json, request_fingerprint, authority_id, completion_fingerprint, created_at.
- The complete events row for the receipt sequence: sequence, sender_id, event_type, payload, created_at.
- Any rows conflicting with that request ID or sequence.

The handoff verifier expects MOVE_INTENT_ACCEPTED for MOVE, ITEM_PICKUP_INTENT_ACCEPTED for PICKUP, and WORLD_ACTION_RESOLVED for other Native mutation actions. The exact ACCEPTED receipt and event must agree. An event alone cannot reconstruct the original request fingerprint or all receipt fields.

**World and related reservations**
- levelSnapshot:<depth> and relevant heroState:<playerId> rows.
- Matching claimed_item_instances or claimed_chest_instances row, when applicable.
- Related pending combat/attacker/target rows, transitionPending, pending respawn rows, reward-claim rows, and relevant player rows.

Preserve complete values, not counts. Event history can be compacted: absence from the current replay window does not prove that an event never existed. If authoritative receipt/event bytes cannot be obtained from an independent archive, stop.

## 4. NO-GO conditions

Keep the room quarantined if the marker is malformed or unknown; its publisher/request/owner/action/depth do not match durable state; archived receipt/event data is absent, incomplete, mutable, untrusted, or from another room generation; any request fingerprint, authority ID, completion fingerprint, result, event payload, sender, type, or sequence cannot be recovered exactly; the request ID or sequence conflicts with another record; room cursor, snapshot, term, claim, reservation, player identity, or schema has unexplained drift; there is no eligible successor under existing live-session, membership, life-state, and trusted-Hero checks; or an immutable evidence package and durable audit destination are unavailable.

Do not partially repair a NO-GO room. Preserve the marker, rows, claims, reservations, and event history.

## 5. The only candidate in-place repair

The only candidate is **RESTORE_EXACT_ARCHIVED_RECEIPT_AND_EVENT**:

1. An immutable independent archive must contain the complete original processed_actions row and exact matching event row(s), captured after the Native intent was durably accepted and before the corruption that caused the hold.
2. The archive must bind to the same room and schema generation, request ID, mutation owner, action type, depth, event sequence, and lock/claim context.
3. The current room must still match the archived state for every field the operation will touch. Any unexplained drift makes the case NO-GO.
4. Restore original bytes only. Never synthesize, normalize, or infer receipt fields; never invent a sequence.
5. In one atomic Durable Object transaction, invoke the existing exact-owner publisher-handoff cancellation semantics: mark only that exact pending receipt CANCELLED with the publisher-changed result; release only its matching per-player and room reservations; and release only claims tied to the exact owner/request/action. Preserve the historical event and sequence; do not replay the Native action.
6. Clear the hold only after cancellation, authority, audit, and successor-selection writes all succeed. Keep levelPublisherReadyTerm absent. The selected successor must still pass normal trusted snapshot rebase before readiness.
7. If the cancellation operation cannot be reused as a shared, tested transaction routine, do not duplicate its SQL logic in an ad-hoc handler. Keep the hold.

No other form of in-place repair is authorized by this design.

## 6. Future operator authorization and audit contract

Any implementation must provide:

- Dedicated operator identity and roles, separate from player sessions and room ownership. Player Bearer credentials never authorize inspection or repair.
- Room-scoped least-privilege inspect and repair permissions.
- Two-person approval by distinct requester and approver. Approval binds room identity, hold digest, evidence digest, exact repair-plan digest, expiry, and one-use nonce.
- A private Worker-to-Durable-Object command. The Durable Object verifies a signed, short-lived, audience-bound command and consumes the nonce exactly once. No repair parameters enter the public game WebSocket protocol.
- Read-only dry run with evidence digest, exact before-state, proposed archived row restorations, cleanup tuple, successor candidate, and expected after-state. Any changed hold, cursor, term, lock, claim, or receipt invalidates approval.
- One transactionSync commit with compare-and-swap checks for the hold and every affected row. Validate everything before writing. Any mismatch or failed audit write rolls back the whole operation.
- An application-level append-only audit record committed in the same Durable Object transaction. Record repair ID, room identity, requester/approver identities, ticket/reason, evidence and plan digests, original hold, before/after row hashes, operation/version, timestamp, outcome, and external audit correlation ID. Never store tokens, secrets, or raw credentials.
- An external immutable audit sink for approval and final outcome. If it cannot durably acknowledge the operation, retain the hold.

The audit record and hold removal must be part of the same Durable Object transaction. The external audit trail separately records approval and committed/aborted outcome.

## 7. Required post-repair invariants

The eventual implementation must use a shared handoff-cancellation routine, not duplicate cleanup. It must re-read/CAS the hold, publisher and term, currentSequence, lifecycle, room/owner reservations, processed receipt, event and claims; verify the independent archive; restore only exact archived journal rows; cancel the exact Native intent; create no new event; keep currentSequence unchanged; release only matching Native reservations/claims; preserve unrelated combat locks, transitions, claims, and player data; advance publisher term exactly once; keep ready term absent; select a valid successor; write audit; and only then remove the marker.

After commit verify: marker absent; one audit row; receipt CANCELLED with original request fingerprint/identity; historical event unchanged and present exactly once; sequence unchanged; only exact locks/claims released; publisher term advanced once; ready term absent; successor passes normal rebase/readiness. Repair itself does not enable gameplay.

## 8. Current incident handling

Until the operator plane and transaction above exist:

1. Leave publisherHandoffIntegrityHold untouched.
2. Do not use former-publisher/mutation-owner reconnect, rebase, or replay as a repair technique.
3. Do not delete nativeRoomMutationPending, nativeMutationPending:<playerId>, pending combat locks, or claims.
4. Preserve the room evidence and original error/hold metadata.
5. Treat the room as unavailable for gameplay. If it cannot be proven repairable from an independent archive, do not reuse its room code; a replacement room is a new run, not restoration of the old run.

**Present capability: design and evidence requirements only.** There is no supported command to export, adjudicate, repair, or unquarantine a live room in the current code. This phase performs no repair and makes no held room playable.
