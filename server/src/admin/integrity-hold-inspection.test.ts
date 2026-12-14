import { describe, expect, it } from "vitest";
import { buildIntegrityHoldInspection } from "./integrity-hold-inspection";

type FakeCursor = { toArray: () => unknown[] };

function readOnlySql(rows: Record<string, string>) {
  const statements: string[] = [];
  const sql = {
    exec(statement: string, ...bindings: unknown[]): FakeCursor {
      statements.push(statement);
      if (!/^SELECT\b/i.test(statement.trim())) {
        throw new Error("Inspection attempted a non-read SQL statement");
      }

      if (statement.includes("FROM room_meta WHERE key = ?")) {
        const key = String(bindings[0] ?? "");
        return { toArray: () => Object.prototype.hasOwnProperty.call(rows, key)
          ? [{ key, value: rows[key] }]
          : [] };
      }
      if (statement.includes("FROM room_meta WHERE key LIKE")) {
        return { toArray: () => [] };
      }
      if (statement.includes("FROM processed_actions")) {
        return { toArray: () => [] };
      }
      if (statement.includes("FROM claimed_item_instances")
          || statement.includes("FROM claimed_chest_instances")) {
        return { toArray: () => [] };
      }
      return { toArray: () => [] };
    }
  } as unknown as SqlStorage;

  return { sql, statements };
}

function validHoldRows(): Record<string, string> {
  const hold = {
    schemaVersion: 1,
    reason: "NATIVE_MUTATION_RESERVATION_RECEIPT_MISMATCH",
    publisherId: "publisher-1",
    publisherTerm: 4,
    mutationOwnerId: "native-owner",
    requestId: "request-1",
    actionType: "MOVE",
    depth: 9,
    recordedAt: 1_800_000_000_000
  };
  const reservation = {
    playerId: "native-owner",
    requestId: "request-1",
    actionType: "MOVE",
    depth: 9,
    createdAt: 1_800_000_000_000
  };
  return {
    publisherHandoffIntegrityHold: JSON.stringify(hold),
    levelPublisher: "publisher-1",
    levelPublisherTerm: "4",
    roomOwnerId: "room-owner",
    roomLifecycleState: "SUSPENDED",
    gameStatus: "PLAYING",
    gameMode: "COOP_DUNGEON",
    currentSequence: "1",
    depth: "9",
    nativeRoomMutationPending: JSON.stringify(reservation),
    "nativeMutationPending:native-owner": JSON.stringify(reservation)
  };
}

describe("Integrity Hold inspection is strictly read-only and fail-closed", () => {
  it("reports a hashed diagnostic but keeps dry-run NO_GO without independent recovery controls", async () => {
    const { sql, statements } = readOnlySql(validHoldRows());

    const report = await buildIntegrityHoldInspection(sql, 1, ["operator-alpha"]);

    expect(report.inspectionOnly).toBe(true);
    expect(report.repairCommitEnabled).toBe(false);
    expect((report.hold as { present: boolean; valid: boolean; digest: string }).present).toBe(true);
    expect((report.hold as { present: boolean; valid: boolean; digest: string }).valid).toBe(true);
    expect((report.hold as { digest: string }).digest).toMatch(/^[a-f0-9]{64}$/);
    expect((report.mutation as { roomReservationMatches: boolean }).roomReservationMatches).toBe(true);
    expect((report.mutation as { ownerReservationMatches: boolean }).ownerReservationMatches).toBe(true);

    const dryRun = report.dryRun as { decision: string; reasons: string[] };
    expect(dryRun.decision).toBe("NO_GO");
    expect(dryRun.reasons).toContain("ORIGINAL_ACCEPTED_RECEIPT_NOT_VERIFIED");
    expect(dryRun.reasons).toContain("ORIGINAL_ACCEPTED_EVENT_NOT_VERIFIED");
    expect(dryRun.reasons).toContain("TRUSTED_LEVEL_SNAPSHOT_MISSING_OR_INCOMPLETE");
    expect(dryRun.reasons).toContain("INDEPENDENT_ARCHIVE_NOT_CONFIGURED");
    expect(dryRun.reasons).toContain("EXTERNAL_IMMUTABLE_AUDIT_SINK_NOT_CONFIGURED");
    expect(dryRun.reasons).toContain("ATOMIC_REPAIR_COMMIT_NOT_IMPLEMENTED");

    expect(statements.length).toBeGreaterThan(0);
    expect(statements.every(statement => /^SELECT\b/i.test(statement.trim()))).toBe(true);
    expect(JSON.stringify(report)).not.toContain("sessionToken");
  });

  it("rejects a malformed persisted hold marker without treating it as repairable", async () => {
    const { sql, statements } = readOnlySql({
      publisherHandoffIntegrityHold: "{invalid-json",
      roomLifecycleState: "SUSPENDED"
    });

    const report = await buildIntegrityHoldInspection(sql, 0, ["operator-beta"]);

    expect(report.inspectionOnly).toBe(true);
    expect(report.repairCommitEnabled).toBe(false);
    expect((report.hold as { present: boolean; valid: boolean; marker: unknown }).present).toBe(true);
    expect((report.hold as { valid: boolean }).valid).toBe(false);
    expect((report.hold as { marker: unknown }).marker).toBeNull();
    expect((report.dryRun as { decision: string; reasons: string[] }).decision).toBe("NO_GO");
    expect((report.dryRun as { reasons: string[] }).reasons).toContain("INTEGRITY_HOLD_MARKER_INVALID");
    expect(statements.every(statement => /^SELECT\b/i.test(statement.trim()))).toBe(true);
  });

  it("keeps an absent hold in NO_GO and never promotes inspection into a mutation", async () => {
    const { sql, statements } = readOnlySql({});

    const report = await buildIntegrityHoldInspection(sql, 0, []);

    expect((report.hold as { present: boolean }).present).toBe(false);
    expect(report.inspectionOnly).toBe(true);
    expect(report.repairCommitEnabled).toBe(false);
    expect((report.dryRun as { decision: string; reasons: string[] }).decision).toBe("NO_GO");
    expect((report.dryRun as { reasons: string[] }).reasons).toContain("INTEGRITY_HOLD_NOT_PRESENT");
    expect(statements.every(statement => /^SELECT\b/i.test(statement.trim()))).toBe(true);
  });
});

