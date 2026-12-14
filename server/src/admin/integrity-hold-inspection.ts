import { hasCompleteNativeLevelSnapshot } from "../validators/world-state";

function readMeta(sql: SqlStorage, key: string): any | null {
  return sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0] || null;
}

function parseJson(value: unknown): any | null {
  if (typeof value !== "string") return null;
  try { return JSON.parse(value); } catch (_) { return null; }
}

async function hashText(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest), byte => byte.toString(16).padStart(2, "0")).join("");
}

function expectedEventType(actionType: string): string {
  if (actionType === "MOVE") return "MOVE_INTENT_ACCEPTED";
  if (actionType === "PICKUP") return "ITEM_PICKUP_INTENT_ACCEPTED";
  return "WORLD_ACTION_RESOLVED";
}

export async function buildIntegrityHoldInspection(
  sql: SqlStorage,
  currentSequence: number,
  operatorSubjects: string[]
): Promise<Record<string, unknown>> {
  const holdRow = readMeta(sql, "publisherHandoffIntegrityHold");
  const holdRaw = typeof holdRow?.value === "string" ? String(holdRow.value) : "";
  const hold = parseJson(holdRaw);
  const held = !!holdRow;
  const holdValid = !!hold && hold.schemaVersion === 1
    && hold.reason === "NATIVE_MUTATION_RESERVATION_RECEIPT_MISMATCH"
    && typeof hold.publisherId === "string" && hold.publisherId.length > 0
    && Number.isSafeInteger(hold.publisherTerm) && hold.publisherTerm >= 0
    && typeof hold.mutationOwnerId === "string" && hold.mutationOwnerId.length > 0
    && typeof hold.requestId === "string" && hold.requestId.length > 0
    && typeof hold.actionType === "string" && hold.actionType.length > 0
    && Number.isSafeInteger(hold.depth) && hold.depth >= 0
    && Number.isFinite(hold.recordedAt);

  const publisherRow = readMeta(sql, "levelPublisher");
  const publisherTermRow = readMeta(sql, "levelPublisherTerm");
  const readyTermRow = readMeta(sql, "levelPublisherReadyTerm");
  const roomOwnerRow = readMeta(sql, "roomOwnerId");
  const lifecycleRow = readMeta(sql, "roomLifecycleState");
  const gameStatusRow = readMeta(sql, "gameStatus");
  const gameModeRow = readMeta(sql, "gameMode");
  const cursorRow = readMeta(sql, "currentSequence");
  const depthRow = readMeta(sql, "depth");

  const mutationOwnerId = holdValid ? String(hold.mutationOwnerId) : "";
  const requestId = holdValid ? String(hold.requestId) : "";
  const actionType = holdValid ? String(hold.actionType) : "";
  const depth = holdValid ? Number(hold.depth) : -1;
  const expectedEvent = holdValid ? expectedEventType(actionType) : "";

  const roomReservationRow = readMeta(sql, "nativeRoomMutationPending");
  const ownerReservationRow = mutationOwnerId
    ? readMeta(sql, "nativeMutationPending:" + mutationOwnerId) : null;
  const roomReservation = parseJson(roomReservationRow?.value);
  const ownerReservation = parseJson(ownerReservationRow?.value);
  const roomReservationMatches = !!roomReservation && roomReservation.playerId === mutationOwnerId
    && roomReservation.requestId === requestId && roomReservation.actionType === actionType
    && Number(roomReservation.depth) === depth;
  const ownerReservationMatches = !!ownerReservation && ownerReservation.playerId === mutationOwnerId
    && ownerReservation.requestId === requestId && ownerReservation.actionType === actionType
    && Number(ownerReservation.depth) === depth;

  const receiptRow = requestId ? sql.exec(
    "SELECT request_id,player_id,sequence,result_json,request_fingerprint,authority_id,completion_fingerprint,created_at FROM processed_actions WHERE request_id = ?",
    requestId
  ).toArray()[0] : null;
  const receiptResult = parseJson(receiptRow?.result_json);
  const receiptSequence = receiptRow ? Number(receiptRow.sequence) : -1;
  const eventRow = receiptRow && Number.isSafeInteger(receiptSequence) ? sql.exec(
    "SELECT sequence,sender_id,event_type,payload,created_at FROM events WHERE sequence = ?",
    receiptSequence
  ).toArray()[0] : null;
  const receiptMatches = !!receiptRow && !!receiptResult
    && String(receiptRow.player_id) === mutationOwnerId
    && receiptResult.status === "ACCEPTED"
    && receiptResult.eventType === expectedEvent
    && Number(receiptResult.sequence) === receiptSequence
    && typeof receiptRow.request_fingerprint === "string"
    && String(receiptRow.request_fingerprint).length > 0;
  const eventMatches = !!eventRow
    && Number(eventRow.sequence) === receiptSequence
    && String(eventRow.sender_id) === mutationOwnerId
    && String(eventRow.event_type) === expectedEvent;

  const itemClaims = requestId ? sql.exec(
    "SELECT depth,branch,heap_id,item_id,claimed_by,request_id,created_at FROM claimed_item_instances WHERE claimed_by = ? AND request_id = ?",
    mutationOwnerId, requestId
  ).toArray() : [];
  const chestClaims = requestId ? sql.exec(
    "SELECT depth,heap_id,claimed_by,request_id,created_at FROM claimed_chest_instances WHERE claimed_by = ? AND request_id = ?",
    mutationOwnerId, requestId
  ).toArray() : [];

  const snapshotRow = depth >= 0 ? readMeta(sql, "levelSnapshot:" + depth) : null;
  const snapshotRaw = typeof snapshotRow?.value === "string" ? String(snapshotRow.value) : "";
  const snapshot = parseJson(snapshotRaw);
  const snapshotComplete = !!snapshot && hasCompleteNativeLevelSnapshot(snapshot);
  const combatLocks = sql.exec(
    "SELECT key,value FROM room_meta WHERE key LIKE 'pendingCombat:%' OR key LIKE 'pendingCombatAttacker:%' OR key LIKE 'pendingCombatTarget:%'"
  ).toArray();
  const transitionPending = readMeta(sql, "transitionPending");

  const holdDigest = holdRaw ? await hashText(holdRaw) : null;
  const receiptDigest = receiptRow ? await hashText([
    receiptRow.request_id, receiptRow.player_id, receiptRow.sequence, receiptRow.result_json,
    receiptRow.request_fingerprint, receiptRow.authority_id, receiptRow.completion_fingerprint,
    receiptRow.created_at
  ].map(value => String(value ?? "")).join("\n")) : null;
  const eventDigest = eventRow ? await hashText([
    eventRow.sequence, eventRow.sender_id, eventRow.event_type, eventRow.payload, eventRow.created_at
  ].map(value => String(value ?? "")).join("\n")) : null;
  const snapshotDigest = snapshotRaw ? await hashText(snapshotRaw) : null;
  const roomReservationDigest = roomReservationRow
    ? await hashText(String(roomReservationRow.value ?? "")) : null;
  const ownerReservationDigest = ownerReservationRow
    ? await hashText(String(ownerReservationRow.value ?? "")) : null;

  const reasons: string[] = [];
  if (!held) reasons.push("INTEGRITY_HOLD_NOT_PRESENT");
  if (held && !holdValid) reasons.push("INTEGRITY_HOLD_MARKER_INVALID");
  if (!roomReservationMatches) reasons.push("ROOM_NATIVE_RESERVATION_MISMATCH");
  if (!ownerReservationMatches) reasons.push("OWNER_NATIVE_RESERVATION_MISMATCH");
  if (!receiptMatches) reasons.push("ORIGINAL_ACCEPTED_RECEIPT_NOT_VERIFIED");
  if (!eventMatches) reasons.push("ORIGINAL_ACCEPTED_EVENT_NOT_VERIFIED");
  if (!snapshotComplete) reasons.push("TRUSTED_LEVEL_SNAPSHOT_MISSING_OR_INCOMPLETE");
  if (String(lifecycleRow?.value || "") !== "SUSPENDED") reasons.push("ROOM_NOT_SUSPENDED");
  if (readyTermRow !== null) reasons.push("PUBLISHER_READY_TERM_PRESENT");
  reasons.push("INDEPENDENT_ARCHIVE_NOT_CONFIGURED");
  reasons.push("EXTERNAL_IMMUTABLE_AUDIT_SINK_NOT_CONFIGURED");
  reasons.push("ATOMIC_REPAIR_COMMIT_NOT_IMPLEMENTED");

  return {
    schemaVersion: 1,
    inspectionOnly: true,
    repairCommitEnabled: false,
    hold: {
      present: held,
      valid: holdValid,
      digest: holdDigest,
      marker: holdValid ? {
        reason: hold.reason,
        publisherId: hold.publisherId,
        publisherTerm: hold.publisherTerm,
        mutationOwnerId: hold.mutationOwnerId,
        requestId: hold.requestId,
        actionType: hold.actionType,
        depth: hold.depth,
        recordedAt: hold.recordedAt
      } : null
    },
    room: {
      lifecycleState: String(lifecycleRow?.value || ""),
      gameStatus: String(gameStatusRow?.value || ""),
      gameMode: String(gameModeRow?.value || ""),
      depth: Number(depthRow?.value ?? -1),
      currentSequence,
      persistedSequence: Number(cursorRow?.value ?? -1),
      publisherId: String(publisherRow?.value || ""),
      publisherTerm: Number(publisherTermRow?.value ?? -1),
      readyTermPresent: readyTermRow !== null,
      roomOwnerId: String(roomOwnerRow?.value || "")
    },
    mutation: {
      expectedEventType: expectedEvent || null,
      roomReservationPresent: !!roomReservationRow,
      roomReservationMatches,
      roomReservationDigest,
      ownerReservationPresent: !!ownerReservationRow,
      ownerReservationMatches,
      ownerReservationDigest
    },
    journal: {
      receiptPresent: !!receiptRow,
      receiptMatches,
      receiptStatus: typeof receiptResult?.status === "string" ? receiptResult.status : null,
      receiptSequence: Number.isSafeInteger(receiptSequence) ? receiptSequence : null,
      requestFingerprintPresent: typeof receiptRow?.request_fingerprint === "string"
        && String(receiptRow.request_fingerprint).length > 0,
      receiptDigest,
      eventPresent: !!eventRow,
      eventMatches,
      eventDigest,
      eventSenderId: eventRow ? String(eventRow.sender_id || "") : null,
      eventType: eventRow ? String(eventRow.event_type || "") : null
    },
    world: {
      snapshotPresent: !!snapshotRow,
      snapshotComplete,
      snapshotDigest,
      itemClaimCount: itemClaims.length,
      chestClaimCount: chestClaims.length,
      pendingCombatLockCount: combatLocks.length,
      transitionPending: !!transitionPending
    },
    operators: operatorSubjects,
    dryRun: {
      decision: "NO_GO",
      reasons: Array.from(new Set(reasons))
    }
  };
}
