import { readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
import { getMatchModeRules, projectRoomStatus } from "./mode-rules";
import { KNOWN_NON_INBOUND_MESSAGE_TYPES, WORKER_INBOUND_MESSAGE_TYPES } from "../protocol/message-admission";

interface SharedMode {
  name: string;
  minPlayers: number;
  maxPlayers: number;
  playerTargetPolicy: string;
  teamPolicy: string;
  friendlyFireAllowed: boolean;
  reviveAllowed: boolean;
  autoRespawnAllowed: boolean;
  sharedMap: boolean;
  deathBehavior: string;
}

interface ProjectionCase {
  id: string;
  gameMode: string;
  gameStatus: string;
  storedRoomStatus: string;
  roomClosed: boolean;
  enoughPlayers: boolean;
  allReady: boolean;
  snapshotReady: boolean;
  publisherPresent: boolean;
  publisherReady: boolean;
  expected: string;
}

const contract = JSON.parse(readFileSync(
  new URL("../../../protocol/room-authority-contract-v1.json", import.meta.url),
  "utf8"
)) as {
  version: number;
  modes: SharedMode[];
  roomStatusProjectionCases: ProjectionCase[];
  clientOperations: string[];
  authorityNotifications: string[];
  correlationResponses: string[];
};

describe("shared Java/Worker room-authority contract v1", () => {
  it("keeps client commands and authority notifications inside the Worker wire admission contract", () => {
    expect(contract.clientOperations).toEqual([
      "CREATE_ROOM", "JOIN_ROOM", "READY", "MATCH_START", "LEAVE"
    ]);
    expect(contract.authorityNotifications).toEqual([
      "ROOM_STATE", "MATCH_START", "PLAYER_JOINED", "PLAYER_LEFT", "READY",
      "LEVEL_PUBLISHER_CHANGED"
    ]);
    expect(contract.correlationResponses).toEqual(["ACK", "ERROR"]);
    for (const operation of contract.clientOperations) {
      expect(WORKER_INBOUND_MESSAGE_TYPES).toContain(operation);
    }
    const inboundTypes = new Set<string>(WORKER_INBOUND_MESSAGE_TYPES);
    for (const notification of contract.authorityNotifications) {
      // READY and MATCH_START are bidirectional in protocol 1.0.0.
      if (inboundTypes.has(notification)) {
        expect(WORKER_INBOUND_MESSAGE_TYPES).toContain(notification);
      } else {
        expect(KNOWN_NON_INBOUND_MESSAGE_TYPES).toContain(notification);
      }
    }
    for (const response of contract.correlationResponses) {
      expect(KNOWN_NON_INBOUND_MESSAGE_TYPES).toContain(response);
    }
  });

  it("has the expected supported contract version and complete mode matrix", () => {
    expect(contract.version).toBe(1);
    expect(contract.modes).toHaveLength(4);
    for (const mode of contract.modes) {
      expect(getMatchModeRules(mode.name)).toEqual({
        minPlayers: mode.minPlayers,
        maxPlayers: mode.maxPlayers,
        playerTargetPolicy: mode.playerTargetPolicy,
        teamPolicy: mode.teamPolicy,
        friendlyFireAllowed: mode.friendlyFireAllowed,
        reviveAllowed: mode.reviveAllowed,
        autoRespawnAllowed: mode.autoRespawnAllowed,
        sharedMap: mode.sharedMap,
        deathBehavior: mode.deathBehavior
      });
    }
  });

  it.each(contract.roomStatusProjectionCases)(
    "projects $id identically to the shared contract",
    testCase => {
      expect(projectRoomStatus(testCase)).toBe(testCase.expected);
    }
  );
});
