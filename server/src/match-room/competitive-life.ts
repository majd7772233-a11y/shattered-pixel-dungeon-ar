export type CompetitiveMode = "PVP_ARENA" | "DEATHMATCH";
export type CompetitiveEliminatedState = "SPECTATOR" | "RESPAWNING";

export interface CompetitiveDeathTransition {
  readonly state: CompetitiveEliminatedState;
  readonly countsDeath: true;
  readonly issuesRespawn: boolean;
}

export interface CompetitiveScoreRow {
  readonly playerId: string;
  readonly kills: number;
  readonly deaths: number;
  readonly score: number;
  readonly state: string;
}

export interface CompetitiveMatchResult {
  readonly gameMode: CompetitiveMode;
  readonly reason: "KILL_LIMIT_REACHED" | "LAST_PLAYER_STANDING" | "ALL_PLAYERS_ELIMINATED";
  readonly winnerId: string | null;
  readonly draw: boolean;
  readonly scoreLimit: number | null;
  readonly tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC";
  readonly scores: readonly CompetitiveScoreRow[];
}

export const DEATHMATCH_SCORE_LIMIT = 10;

/** A death is committed only for a real ALIVE + positive-HP to zero-HP transition. */
export function resolveCompetitiveDeath(
  mode: unknown,
  previousState: unknown,
  previousHp: unknown,
  nextHp: unknown
): CompetitiveDeathTransition | null {
  if ((mode !== "PVP_ARENA" && mode !== "DEATHMATCH")
      || previousState !== "ALIVE"
      || typeof previousHp !== "number" || !Number.isSafeInteger(previousHp) || previousHp <= 0
      || typeof nextHp !== "number" || !Number.isSafeInteger(nextHp) || nextHp !== 0) return null;

  return {
    state: mode === "DEATHMATCH" ? "RESPAWNING" : "SPECTATOR",
    countsDeath: true,
    issuesRespawn: mode === "DEATHMATCH"
  };
}

function compareScoreRows(a: CompetitiveScoreRow, b: CompetitiveScoreRow): number {
  return b.score - a.score
    || b.kills - a.kills
    || a.deaths - b.deaths
    || a.playerId.localeCompare(b.playerId);
}

/** Resolves a single durable result. Durable Object serialization makes the stable tie-break deterministic. */
export function resolveCompetitiveMatchResult(
  mode: unknown,
  rows: readonly CompetitiveScoreRow[],
  scoreLimit = DEATHMATCH_SCORE_LIMIT
): CompetitiveMatchResult | null {
  if (mode !== "PVP_ARENA" && mode !== "DEATHMATCH") return null;
  const scores = rows
    .filter(row => typeof row.playerId === "string" && row.playerId.length > 0)
    .map(row => ({
      playerId: row.playerId,
      kills: Number.isSafeInteger(row.kills) && row.kills >= 0 ? row.kills : 0,
      deaths: Number.isSafeInteger(row.deaths) && row.deaths >= 0 ? row.deaths : 0,
      score: Number.isSafeInteger(row.score) && row.score >= 0 ? row.score : 0,
      state: typeof row.state === "string" ? row.state : "UNKNOWN"
    }))
    .sort(compareScoreRows);

  if (scores.length < 2) return null;

  if (mode === "DEATHMATCH") {
    const winner = scores.find(row => row.kills >= scoreLimit);
    if (!winner) return null;
    return {
      gameMode: mode,
      reason: "KILL_LIMIT_REACHED",
      winnerId: winner.playerId,
      draw: false,
      scoreLimit,
      tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC",
      scores
    };
  }

  const alive = scores.filter(row => row.state === "ALIVE");
  if (alive.length === 1) {
    return {
      gameMode: mode,
      reason: "LAST_PLAYER_STANDING",
      winnerId: alive[0].playerId,
      draw: false,
      scoreLimit: null,
      tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC",
      scores
    };
  }
  if (alive.length === 0) {
    return {
      gameMode: mode,
      reason: "ALL_PLAYERS_ELIMINATED",
      winnerId: null,
      draw: true,
      scoreLimit: null,
      tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC",
      scores
    };
  }
  return null;
}

/** SPD ShadowCaster uses a circular radius; line-of-sight blocking is checked separately. */
export function isWithinCompetitiveViewDistance(
  fromPosition: number,
  toPosition: number,
  levelWidth: number,
  viewDistance: number
): boolean {
  if (!Number.isSafeInteger(fromPosition) || fromPosition < 0
      || !Number.isSafeInteger(toPosition) || toPosition < 0
      || !Number.isSafeInteger(levelWidth) || levelWidth < 1
      || !Number.isSafeInteger(viewDistance) || viewDistance < 1 || viewDistance > 64) return false;
  const dx = (toPosition % levelWidth) - (fromPosition % levelWidth);
  const dy = Math.floor(toPosition / levelWidth) - Math.floor(fromPosition / levelWidth);
  return dx * dx + dy * dy <= viewDistance * viewDistance;
}
