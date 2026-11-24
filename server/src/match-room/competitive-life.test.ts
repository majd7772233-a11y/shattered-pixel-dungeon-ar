import { describe, expect, it } from "vitest";
import {
  DEATHMATCH_SCORE_LIMIT,
  resolveCompetitiveDeath,
  resolveCompetitiveMatchResult,
  isWithinCompetitiveViewDistance,
  type CompetitiveScoreRow
} from "./competitive-life";

describe("competitive life transitions", () => {
  it("moves a first lethal Deathmatch transition into RESPawning and issues a grant", () => {
    expect(resolveCompetitiveDeath("DEATHMATCH", "ALIVE", 1, 0)).toEqual({
      state: "RESPAWNING", countsDeath: true, issuesRespawn: true
    });
  });

  it("eliminates a PvP player as a spectator without respawn", () => {
    expect(resolveCompetitiveDeath("PVP_ARENA", "ALIVE", 7, 0)).toEqual({
      state: "SPECTATOR", countsDeath: true, issuesRespawn: false
    });
  });

  it("does not count duplicate, forged, healing, or already-eliminated transitions", () => {
    expect(resolveCompetitiveDeath("DEATHMATCH", "RESPAWNING", 0, 0)).toBeNull();
    expect(resolveCompetitiveDeath("PVP_ARENA", "SPECTATOR", 0, 0)).toBeNull();
    expect(resolveCompetitiveDeath("DEATHMATCH", "ALIVE", 0, 0)).toBeNull();
    expect(resolveCompetitiveDeath("DEATHMATCH", "ALIVE", 10, 1)).toBeNull();
    expect(resolveCompetitiveDeath("COOP_DUNGEON", "ALIVE", 1, 0)).toBeNull();
  });
});

describe("competitive FOV radius", () => {
  it("uses the native circular view radius rather than an unbounded line of sight", () => {
    expect(isWithinCompetitiveViewDistance(9, 17, 32, 8)).toBe(true);
    expect(isWithinCompetitiveViewDistance(9, 274, 32, 8)).toBe(false);
    expect(isWithinCompetitiveViewDistance(9, 9 + 8 * 32 + 8, 32, 8)).toBe(false);
  });

  it("fails closed for invalid positions, widths and radii", () => {
    expect(isWithinCompetitiveViewDistance(-1, 9, 32, 8)).toBe(false);
    expect(isWithinCompetitiveViewDistance(9, 10, 0, 8)).toBe(false);
    expect(isWithinCompetitiveViewDistance(9, 10, 32, 0)).toBe(false);
    expect(isWithinCompetitiveViewDistance(9, 10, 32, 65)).toBe(false);
  });
});

describe("competitive match result", () => {
  const row = (playerId: string, kills: number, deaths: number, score: number, state = "ALIVE"): CompetitiveScoreRow =>
    ({ playerId, kills, deaths, score, state });

  it("uses the durable ten-kill limit and returns the complete score table", () => {
    const rows = [row("p1", DEATHMATCH_SCORE_LIMIT, 2, 10), row("p2", 9, 4, 9)];
    expect(resolveCompetitiveMatchResult("DEATHMATCH", rows)).toMatchObject({
      reason: "KILL_LIMIT_REACHED", winnerId: "p1", draw: false, scoreLimit: 10,
      scores: [{ playerId: "p1", kills: 10 }, { playerId: "p2", kills: 9 }]
    });
  });

  it("breaks simultaneous kill-limit ties deterministically", () => {
    const result = resolveCompetitiveMatchResult("DEATHMATCH", [
      row("z-player", 10, 1, 10),
      row("b-player", 10, 1, 10),
      row("a-player", 10, 2, 10)
    ]);
    expect(result?.winnerId).toBe("b-player");
    expect(result?.scores.map(player => player.playerId)).toEqual(["b-player", "z-player", "a-player"]);
  });

  it("prioritizes score, then kills, then fewer deaths, then stable player id", () => {
    const result = resolveCompetitiveMatchResult("DEATHMATCH", [
      row("a", 12, 0, 11),
      row("b", 10, 0, 12),
      row("c", 11, 2, 12),
      row("d", 11, 1, 12)
    ]);
    expect(result?.winnerId).toBe("d");
  });

  it("ends PvP when one living player remains", () => {
    expect(resolveCompetitiveMatchResult("PVP_ARENA", [
      row("winner", 1, 0, 1, "ALIVE"),
      row("eliminated", 0, 1, 0, "SPECTATOR")
    ])).toMatchObject({ reason: "LAST_PLAYER_STANDING", winnerId: "winner", draw: false });
  });

  it("records simultaneous PvP elimination as a draw instead of inventing a winner", () => {
    expect(resolveCompetitiveMatchResult("PVP_ARENA", [
      row("p1", 1, 1, 1, "SPECTATOR"),
      row("p2", 1, 1, 1, "SPECTATOR")
    ])).toMatchObject({ reason: "ALL_PLAYERS_ELIMINATED", winnerId: null, draw: true });
  });

  it("does not end a match before its mode-specific terminal condition", () => {
    expect(resolveCompetitiveMatchResult("DEATHMATCH", [row("p1", 9, 0, 9), row("p2", 8, 0, 8)])).toBeNull();
    expect(resolveCompetitiveMatchResult("PVP_ARENA", [row("p1", 0, 0, 0), row("p2", 0, 0, 0)])).toBeNull();
  });
});
