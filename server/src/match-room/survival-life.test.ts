import { describe, expect, it } from "vitest";
import {
  SURVIVAL_MAX_DEPTH,
  SURVIVAL_MAX_PLAYERS,
  SURVIVAL_MIN_PLAYERS,
  isSurvivalTerminalState,
  resolveSurvivalDeath,
  resolveSurvivalDepthLimitResult,
  resolveSurvivalMatchResult,
  shouldEndSurvivalRun,
  type SurvivalScoreRow
} from "./survival-life";

const row = (playerId: string, kills: number, deaths: number, state = "SPECTATOR"): SurvivalScoreRow => ({
  playerId, kills, deaths, score: kills, state
});

describe("Survival life rules", () => {
  it("turns exactly one positive-HP lethal transition into a permanent spectator", () => {
    expect(resolveSurvivalDeath("ALIVE", 1, 0)).toEqual({
      state: "SPECTATOR", countsDeath: true, issuesRespawn: false
    });
  });

  it("rejects duplicate, forged, healing, and non-lethal death transitions", () => {
    expect(resolveSurvivalDeath("SPECTATOR", 0, 0)).toBeNull();
    expect(resolveSurvivalDeath("ALIVE", 0, 0)).toBeNull();
    expect(resolveSurvivalDeath("ALIVE", 7, 1)).toBeNull();
    expect(resolveSurvivalDeath("ALIVE", 7, -1)).toBeNull();
    expect(resolveSurvivalDeath("DEAD", 7, 0)).toBeNull();
  });

  it("does not mistake a disconnect or unknown state for elimination", () => {
    expect(isSurvivalTerminalState("ALIVE")).toBe(false);
    expect(isSurvivalTerminalState("DISCONNECTED")).toBe(false);
    expect(isSurvivalTerminalState("UNKNOWN")).toBe(false);
    expect(shouldEndSurvivalRun([row("p1", 2, 1), { ...row("p2", 1, 0), state: "ALIVE" }])).toBe(false);
    expect(shouldEndSurvivalRun([row("p1", 2, 1), { ...row("p2", 1, 0), state: "UNKNOWN" }])).toBe(false);
  });

  it("requires the started room roster size and every participant to be eliminated or left", () => {
    expect(SURVIVAL_MIN_PLAYERS).toBe(2);
    expect(SURVIVAL_MAX_PLAYERS).toBe(4);
    expect(shouldEndSurvivalRun([])).toBe(false);
    expect(shouldEndSurvivalRun([row("p1", 0, 1)])).toBe(false);
    expect(shouldEndSurvivalRun([row("p1", 0, 1), { ...row("p2", 0, 1), state: "LEFT" }])).toBe(true);
    expect(shouldEndSurvivalRun(Array.from({ length: 5 }, (_, i) => row("p" + i, 0, 1)))).toBe(false);
  });

  it("selects the winner by score, kills, fewer deaths, then stable player ID", () => {
    const result = resolveSurvivalMatchResult([
      row("Z-player", 8, 1),
      row("a-player", 8, 1),
      row("b-player", 7, 0),
      { ...row("c-player", 4, 0), state: "LEFT" }
    ], 12);

    expect(result).toMatchObject({
      gameMode: "SURVIVAL",
      reason: "ALL_PLAYERS_ELIMINATED",
      winnerId: "Z-player",
      draw: false,
      scoreLimit: null,
      maxDepth: 12,
      totalMobsDefeated: 27,
      tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC"
    });
    expect(result?.scores.map(score => score.playerId)).toEqual(["Z-player", "a-player", "b-player", "c-player"]);
  });

  it("ends successfully at the depth limit with surviving participants ranked by authoritative score", () => {
    const result = resolveSurvivalDepthLimitResult([
      { ...row("p2", 8, 2), state: "ALIVE" },
      { ...row("p1", 8, 1), state: "ALIVE" },
      { ...row("p3", 3, 0), state: "SPECTATOR" }
    ], SURVIVAL_MAX_DEPTH);

    expect(result).toMatchObject({
      gameMode: "SURVIVAL",
      reason: "DEPTH_LIMIT_REACHED",
      winnerId: "p1",
      maxDepth: 100,
      totalMobsDefeated: 19
    });
    expect(resolveSurvivalDepthLimitResult([
      { ...row("p1", 2, 0), state: "SPECTATOR" },
      { ...row("p2", 1, 0), state: "LEFT" }
    ], SURVIVAL_MAX_DEPTH)).toBeNull();
    expect(resolveSurvivalDepthLimitResult([
      { ...row("p1", 2, 0), state: "ALIVE" },
      { ...row("p2", 1, 0), state: "UNKNOWN" }
    ], SURVIVAL_MAX_DEPTH)).toBeNull();
    expect(resolveSurvivalDepthLimitResult([
      { ...row("p1", 2, 0), state: "ALIVE" },
      { ...row("p2", 1, 0), state: "ALIVE" }
    ], 99)).toBeNull();
  });

  it("rejects malformed score rows, duplicate identities, score drift, and invalid run depth", () => {
    expect(resolveSurvivalMatchResult([row("p1", 2, 0), row("p2", 1, 0)], 0)).toBeNull();
    expect(resolveSurvivalMatchResult([row("p1", 2, 0), row("p2", 1, 0)], SURVIVAL_MAX_DEPTH + 1)).toBeNull();
    expect(resolveSurvivalMatchResult([row("p1", 2, 0), row("p1", 1, 0)], 1)).toBeNull();
    expect(resolveSurvivalMatchResult([
      row("p1", 2, 0), { ...row("p2", 1, 0), score: 2 }
    ], 1)).toBeNull();
    expect(resolveSurvivalMatchResult([
      row("p1", Number.MAX_SAFE_INTEGER, 0), row("p2", 1, 0)
    ], 1)).toBeNull();
  });
});
