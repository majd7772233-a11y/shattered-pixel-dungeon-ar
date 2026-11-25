export const SURVIVAL_MIN_PLAYERS = 2;
export const SURVIVAL_MAX_PLAYERS = 4;
export const SURVIVAL_MAX_DEPTH = 100;
export const SURVIVAL_POINTS_PER_MOB = 1;

export interface SurvivalScoreRow {
  readonly playerId: string;
  readonly kills: number;
  readonly deaths: number;
  readonly score: number;
  readonly state: string;
}

export type SurvivalMatchEndReason = "ALL_PLAYERS_ELIMINATED" | "DEPTH_LIMIT_REACHED";

export interface SurvivalMatchResult {
  readonly gameMode: "SURVIVAL";
  readonly reason: SurvivalMatchEndReason;
  readonly winnerId: string;
  readonly draw: false;
  readonly scoreLimit: null;
  readonly maxDepth: number;
  readonly totalMobsDefeated: number;
  readonly tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC";
  readonly scores: readonly SurvivalScoreRow[];
}

export interface SurvivalDeathTransition {
  readonly state: "SPECTATOR";
  readonly countsDeath: true;
  readonly issuesRespawn: false;
}

/** Survival has one life per participant. A real lethal transition becomes a permanent spectator. */
export function resolveSurvivalDeath(
  previousState: unknown,
  previousHp: unknown,
  nextHp: unknown
): SurvivalDeathTransition | null {
  if (previousState !== "ALIVE"
      || typeof previousHp !== "number" || !Number.isSafeInteger(previousHp) || previousHp <= 0
      || typeof nextHp !== "number" || !Number.isSafeInteger(nextHp) || nextHp !== 0) return null;
  return { state: "SPECTATOR", countsDeath: true, issuesRespawn: false };
}

/** Disconnect is recoverable; only death or voluntary LEAVE eliminates a run participant. */
export function isSurvivalTerminalState(state: unknown): boolean {
  return state === "SPECTATOR" || state === "LEFT";
}

/** Unknown or malformed participant state must never be treated as proof that a run has ended. */
export function shouldEndSurvivalRun(rows: readonly SurvivalScoreRow[]): boolean {
  return rows.length >= SURVIVAL_MIN_PLAYERS
    && rows.length <= SURVIVAL_MAX_PLAYERS
    && rows.every(row => isSurvivalTerminalState(row.state));
}

function compareSurvivalRows(a: SurvivalScoreRow, b: SurvivalScoreRow): number {
  return b.score - a.score
    || b.kills - a.kills
    || a.deaths - b.deaths
    || (a.playerId < b.playerId ? -1 : a.playerId > b.playerId ? 1 : 0);
}

function buildSurvivalMatchResult(
  rows: readonly SurvivalScoreRow[],
  maxDepthValue: unknown,
  reason: SurvivalMatchEndReason,
  allowedStates: readonly string[]
): SurvivalMatchResult | null {
  const maxDepth = Number(maxDepthValue);
  if (rows.length < SURVIVAL_MIN_PLAYERS || rows.length > SURVIVAL_MAX_PLAYERS
      || !Number.isSafeInteger(maxDepth) || maxDepth < 1 || maxDepth > SURVIVAL_MAX_DEPTH) return null;

  const seen = new Set<string>();
  const scores = rows.map(row => {
    if (typeof row.playerId !== "string" || row.playerId.length < 1 || row.playerId.length > 128
        || seen.has(row.playerId)
        || !Number.isSafeInteger(row.kills) || row.kills < 0
        || !Number.isSafeInteger(row.deaths) || row.deaths < 0
        || !Number.isSafeInteger(row.score) || row.score < 0
        || row.score !== row.kills
        || !allowedStates.includes(row.state)) return null;
    seen.add(row.playerId);
    return {
      playerId: row.playerId,
      kills: row.kills,
      deaths: row.deaths,
      score: row.score,
      state: row.state
    };
  });
  if (scores.some(row => row == null)) return null;

  const normalized = (scores as SurvivalScoreRow[]).sort(compareSurvivalRows);
  const totalMobsDefeated = normalized.reduce((sum, row) => sum + row.kills, 0);
  if (!Number.isSafeInteger(totalMobsDefeated)) return null;

  return {
    gameMode: "SURVIVAL",
    reason,
    winnerId: normalized[0].playerId,
    draw: false,
    scoreLimit: null,
    maxDepth,
    totalMobsDefeated,
    tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC",
    scores: normalized
  };
}

/** Ends only after every original participant has died or explicitly left. */
export function resolveSurvivalMatchResult(
  rows: readonly SurvivalScoreRow[],
  maxDepthValue: unknown
): SurvivalMatchResult | null {
  if (!shouldEndSurvivalRun(rows)) return null;
  return buildSurvivalMatchResult(
    rows, maxDepthValue, "ALL_PLAYERS_ELIMINATED", ["SPECTATOR", "LEFT"]
  );
}

/** Reaching floor 100 is a shared run victory; surviving participants are ranked by the same score contract. */
export function resolveSurvivalDepthLimitResult(
  rows: readonly SurvivalScoreRow[],
  maxDepthValue: unknown
): SurvivalMatchResult | null {
  if (Number(maxDepthValue) !== SURVIVAL_MAX_DEPTH
      || !rows.some(row => row.state === "ALIVE")) return null;
  return buildSurvivalMatchResult(
    rows, maxDepthValue, "DEPTH_LIMIT_REACHED", ["ALIVE", "SPECTATOR", "LEFT"]
  );
}
