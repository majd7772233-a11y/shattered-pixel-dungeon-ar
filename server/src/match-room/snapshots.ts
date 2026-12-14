import type { NetworkMessage, SessionData } from "../protocol/types";
import { MAX_SERVER_SNAPSHOT_BYTES, serializeJsonWithinBudget, serializeSnapshotWithinBudget } from "./snapshot-size";
import { isValidNativeHeroStateJson } from "../validators/combat-state";
import { isValidNativeFallLanding, isValidNativeFallDestinationSnapshot, canFinalizeNativeFloorTransition } from "../validators/floor-transitions";
import { MatchRoomCombat } from "./combat";
import { hasPendingCoopRevival as hasPendingCoopRevivalForRoster, shouldEndCoopMatch, type CoopLifeParticipant } from "./life-state";
import { resolveCompetitiveDeath, resolveCompetitiveMatchResult, type CompetitiveScoreRow } from "./competitive-life";
import { resolveSurvivalDepthLimitResult, resolveSurvivalMatchResult, type SurvivalScoreRow } from "./survival-life";

export class MatchRoomSnapshots extends MatchRoomCombat {
  /** Build and enforce the one canonical full-snapshot wire representation. */
  protected buildSnapshotMessage(
    senderId: string | null = null,
    depth: number = this.currentDepth,
    includeEvents: boolean = true,
    playerOverrides?: Map<string, { heroStateJson: string; hp: number; ht: number; pos: number; state: string }>,
    recipientPlayerId: string | null = null
  ): string {
    const recipientId = recipientPlayerId || (senderId && senderId !== "SERVER" ? senderId : null);
    const connectedPlayerIds = this.connectedPlayerIds();
    // Lifecycle rooms expose player state only for durable room members, not unrelated connected sessions.
    const lifecycleVersion = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?", "roomLifecycleVersion"
    ).toArray()[0]?.value;
    const roomMemberIds = String(lifecycleVersion || "") === "1"
      ? new Set(this.sql.exec(
        "SELECT key,value FROM room_meta WHERE substr(key,1,?) = ?",
        "roomMember:".length, "roomMember:"
      ).toArray().map((row: any) => String(row.key).slice("roomMember:".length)))
      : null;
    const players = this.sql.exec(
      "SELECT player_id,class_name,pos,hp,ht,ready,state FROM players"
    ).toArray().filter((player: any) => connectedPlayerIds.has(String(player.player_id))
      && (!roomMemberIds || roomMemberIds.has(String(player.player_id)))).map((player: any) => {
      const playerId = String(player.player_id);
      const override = playerOverrides?.get(playerId);
      const savedHero = override ? null : this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId
      ).toArray()[0];
      return {
        ...player,
        ...(override ? { hp: override.hp, ht: override.ht, pos: override.pos, state: override.state } : {}),
        hero_state_json: override ? override.heroStateJson
          : savedHero && typeof savedHero.value === "string" ? String(savedHero.value) : ""
      };
    });
    const mobs = this.sql.exec(
      "SELECT mob_id,name,pos,hp,ht FROM mobs WHERE depth = ?", depth
    ).toArray();
    const level = this.getCurrentLevelSnapshot(depth);
    const competitiveVisibility = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH";
    let matchPlayers = players;
    let matchMobs = mobs;
    let snapshotLevel = level;
    let snapshotEvents: any[] | undefined = includeEvents ? this.replayWindowEvents() : undefined;
    let recipientRow: any = null;
    let recipientPos: number | null = null;
    if (competitiveVisibility && recipientId) {
      recipientRow = this.sql.exec(
        "SELECT pos FROM players WHERE player_id = ?", recipientId
      ).toArray()[0] || null;
      const rawPos = Number(recipientRow?.pos);
      recipientPos = Number.isSafeInteger(rawPos) && rawPos >= 0 ? rawPos : null;
    }
    if (competitiveVisibility) {
      const isVisible = (position: unknown): boolean => {
        const pos = Number(position);
        return recipientPos !== null && Number.isSafeInteger(pos) && pos >= 0
          && this.isCompetitiveCellVisible(recipientPos, pos, depth);
      };
      // The owner's own full state is always required for local recovery. Every other
      // participant and world actor is disclosed only when its current cell is visible.
      matchPlayers = players.filter((player: any) =>
        String(player.player_id) === recipientId || isVisible(player.pos));
      matchMobs = mobs.filter((mob: any) => isVisible(mob.pos));
      if (snapshotLevel && typeof snapshotLevel === "object") {
        snapshotLevel = {
          ...snapshotLevel,
          mobs: Array.isArray(snapshotLevel.mobs)
            ? snapshotLevel.mobs.filter((mob: any) => isVisible(mob?.pos)) : [],
          heaps: Array.isArray(snapshotLevel.heaps)
            ? snapshotLevel.heaps.filter((entity: any) => isVisible(entity?.pos)) : [],
          traps: Array.isArray(snapshotLevel.traps)
            ? snapshotLevel.traps.filter((entity: any) => isVisible(entity?.pos)) : [],
          blobs: Array.isArray(snapshotLevel.blobs)
            ? snapshotLevel.blobs.filter((entity: any) => isVisible(entity?.pos)) : [],
          plants: Array.isArray(snapshotLevel.plants)
            ? snapshotLevel.plants.filter((entity: any) => isVisible(entity?.pos)) : []
        };
      }
      // Historical events cannot safely be judged using only the recipient's current FOV.
      // The authoritative current-state snapshot is the recovery source; never replay stale
      // coordinates or identities that may have been outside the player's earlier FOV.
      snapshotEvents = includeEvents ? [] : undefined;
    }
    const payload = {
      sequence: this.currentSequence,
      seed: this.matchSeed,
      depth,
      gameMode: this.gameMode,
      players: matchPlayers,
      mobs: matchMobs,
      ...(includeEvents ? { events: snapshotEvents || [] } : {}),
      worldTime: this.worldTime,
      level: snapshotLevel,
      ...(this.readPersistedMatchResult() ? { matchResult: this.readPersistedMatchResult() } : {}),
      ...(competitiveVisibility && recipientId && this.gameMode === "DEATHMATCH"
        ? { ownRespawnId: this.readPendingDeathmatchRespawn(recipientId) } : {})
    };
    const message: NetworkMessage = {
      protocolVersion: "1.0.0",
      messageType: "SNAPSHOT",
      ...(senderId ? { senderId } : {}),
      sequence: this.currentSequence,
      // Bound the nested JSON before allocating its serialized string; the outer escaped envelope
      // is measured again by serializeSnapshotWithinBudget before it is sent.
      payloadJson: serializeJsonWithinBudget(payload, MAX_SERVER_SNAPSHOT_BYTES)
    };
    return serializeSnapshotWithinBudget(message);
  }

  /**
   * Preflight the actual snapshot shape for every current recipient before a state commit.
   * Competitive snapshots are recipient-specific; building one SERVER snapshot without a
   * recipient would deliberately hide all dynamic actors and undercount the serialized budget.
   */
  protected preflightSnapshotDelivery(
    senderId: string | null = null,
    depth: number = this.currentDepth,
    includeEvents: boolean = true,
    playerOverrides?: Map<string, { heroStateJson: string; hp: number; ht: number; pos: number; state: string }>
  ): void {
    if (this.gameMode !== "PVP_ARENA" && this.gameMode !== "DEATHMATCH") {
      this.buildSnapshotMessage(senderId, depth, includeEvents, playerOverrides);
      return;
    }

    for (const peer of this.state.getWebSockets()) {
      let session: SessionData | null = null;
      try { session = peer.deserializeAttachment() as SessionData | null; } catch (_) { continue; }
      if (!session?.playerId || !session.sessionToken) continue;
      const current = this.sql.exec(
        "SELECT session_token FROM players WHERE player_id = ? AND connected = 1", session.playerId
      ).toArray()[0];
      if (!current || String(current.session_token || "") !== String(session.sessionToken)) continue;
      if (this.isRoomLifecycleEnabled() && !this.isRoomMember(session.playerId)) continue;

      // Do not catch SNAPSHOT_TOO_LARGE here: it must abort the surrounding transaction.
      this.buildSnapshotMessage(senderId, depth, includeEvents, playerOverrides, session.playerId);
    }
  }

  protected broadcastCurrentSnapshot(excludePlayerId: string | null = null) {
    for (const peer of this.state.getWebSockets()) {
      try {
        const peerSession = peer.deserializeAttachment() as SessionData | null;
        if (!peerSession?.playerId || !peerSession.sessionToken
            || (excludePlayerId != null && peerSession.playerId === excludePlayerId)) continue;
        // A stale socket can retain the same player ID after reconnect. Never build a
        // recipient-private snapshot (especially ownRespawnId) until its session token
        // matches the current durable player row.
        const currentSession = this.sql.exec(
          "SELECT session_token FROM players WHERE player_id = ? AND connected = 1", peerSession.playerId
        ).toArray()[0];
        if (!currentSession || String(currentSession.session_token || "") !== String(peerSession.sessionToken)) continue;
        const message = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH"
          ? this.buildSnapshotMessage(null, this.currentDepth, true, undefined, peerSession.playerId)
          : this.buildSnapshotMessage();
        peer.send(message);
      } catch (_) {}
    }
  }

  protected coopLifeParticipants(): CoopLifeParticipant[] {
    if (!this.isRoomLifecycleEnabled() || this.roomMetaValueForLifecycle("roomCreated") !== "1") return [];
    const members = this.sql.exec(
      "SELECT key,value FROM room_meta WHERE substr(key,1,?) = ?", "roomMember:".length, "roomMember:"
    ).toArray();
    const participants: CoopLifeParticipant[] = [];
    for (const member of members) {
      const playerId = String(member.key || "").slice("roomMember:".length);
      if (!playerId) {
        participants.push({ state: "UNKNOWN", heroStateJson: null });
        continue;
      }
      const row = this.sql.exec(
        "SELECT player_id,class_name,pos,ready,state,connected FROM players WHERE player_id = ?", playerId
      ).toArray()[0];
      if (!row) {
        // A persisted member without a player row is unresolved, not an empty roster.
        participants.push({ state: "UNKNOWN", heroStateJson: null });
        continue;
      }
      const hero = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId
      ).toArray()[0];
      participants.push({
        state: String(row.state || "SPECTATOR"),
        heroStateJson: hero && typeof hero.value === "string" ? String(hero.value) : null
      });
    }
    return participants;
  }

  protected roomMetaValueForLifecycle(key: string): string | null {
    const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0];
    return row && row.value !== null && row.value !== undefined ? String(row.value) : null;
  }

  protected hasPendingCoopRevival(): boolean {
    if (this.gameMode !== "COOP_DUNGEON") return false;
    return hasPendingCoopRevivalForRoster(this.coopLifeParticipants());
  }
  protected tryFinalizeLevelTransition() {
    const pendingRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
    if (!pendingRow) return;
    let pending: any = null;
    try { pending = JSON.parse(String(pendingRow.value)); } catch (_) { return; }
    if (!pending || pending.snapshotReady !== true || pending.fromDepth !== this.currentDepth
        || pending.depth === this.currentDepth || Math.abs(pending.depth - this.currentDepth) !== 1
        || pending.targetBranch !== 0
        || (pending.transitionType === "FALL" && pending.depth !== pending.fromDepth + 1)) return;

    // A dead member with an unblessed Ankh must get the original native resurrection choice
    // on the source floor; never commit a destination beneath that pending choice.
    if (this.hasPendingCoopRevival()) {
      this.abortPendingLevelTransition(pending, "COOP_REVIVAL_PENDING");
      return;
    }

    const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${pending.depth}`).toArray()[0];
    let level: any = null;
    try { level = savedRow ? JSON.parse(String(savedRow.value)) : null; } catch (_) { return; }
    if (!level || level.depth !== pending.depth || level.branch !== 0 || !Array.isArray(level.transitions)) return;

    const isFall = pending.transitionType === "FALL";
    let newPos = -1;
    let destinationValid = false;
    if (isFall) {
      if (!isValidNativeFallDestinationSnapshot(level)) return;
      try {
        const publisherHero = JSON.parse(String(level.heroStateJson));
        newPos = Number(publisherHero.pos);
      } catch (_) { return; }
      destinationValid = isValidNativeFallLanding(level, newPos);
    } else {
      const destination = level.transitions.filter((transition: any) =>
        String(transition?.type) === String(pending.targetType) && Number.isInteger(transition?.pos));
      if (destination.length !== 1) return;
      newPos = Number(destination[0].pos);
      const size = Number(level.width) * Number(level.height);
      const destinationTile = Array.isArray(level.tiles)
        ? level.tiles.find((tile: any) => tile?.pos === newPos) : null;
      destinationValid = newPos >= 0 && newPos < size && !!destinationTile
        && destinationTile.passable === true && destinationTile.solid === false && destinationTile.pit === false;
    }
    if (!destinationValid) return;

    const connected = this.sql.exec("SELECT player_id FROM players WHERE state = 'ALIVE' AND connected = 1").toArray();
    const readyStates: Array<{playerId: string; heroStateJson: string; hero: any}> = [];
    for (const player of connected) {
      const playerId = String(player.player_id);
      const readyRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `transitionReady:${playerId}`).toArray()[0];
      if (!readyRow || typeof readyRow.value !== "string") return;
      let ready: any = null;
      try { ready = JSON.parse(String(readyRow.value)); } catch (_) { return; }
      if (!ready || ready.depth !== pending.depth || ready.branch !== 0 || Number(ready.seed) !== Number(level.seed)
          || typeof ready.heroStateJson !== "string") return;
      let hero: any = null;
      try { hero = JSON.parse(ready.heroStateJson); } catch (_) { return; }
      if (!hero || hero.pos !== newPos || !Number.isInteger(hero.hp) || hero.hp < 0
          || !Number.isInteger(hero.ht) || hero.ht < 1 || hero.hp > hero.ht
          || !Number.isInteger(hero.shielding) || hero.shielding < 0
          || !isValidNativeHeroStateJson(ready.heroStateJson, {
            hp: hero.hp, ht: hero.ht, pos: hero.pos, shielding: hero.shielding
          })
          || (isFall && !isValidNativeFallLanding(level, hero.pos))) return;
      readyStates.push({ playerId, heroStateJson: ready.heroStateJson, hero });
    }

    // Keep the barrier closed until the shared destination and every connected living player's
    // native Hero state agree on branch, seed, landing cell and serialized progression.
    if (!canFinalizeNativeFloorTransition(this.currentDepth, pending, pending.snapshotReady,
        destinationValid, readyStates.length, connected.length)) return;

    // Validate the exact post-transition wire snapshot before changing the authoritative floor.
    const projectedPlayers = new Map(readyStates.map(ready => [ready.playerId, {
      heroStateJson: ready.heroStateJson,
      hp: ready.hero.hp,
      ht: ready.hero.ht,
      pos: newPos,
      state: ready.hero.hp > 0 ? "ALIVE" : "DEAD"
    }]));
    this.preflightSnapshotDelivery(null, pending.depth, true, projectedPlayers);

    // Commit room depth and all player states together only after the destination is proven ready.
    this.currentDepth = pending.depth;
    this.sql.exec("INSERT INTO room_meta (key,value) VALUES ('depth',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
      String(this.currentDepth));
    if (this.gameMode === "SURVIVAL") {
      const previousMaxDepth = Number(this.roomMetaValueForLifecycle("survivalMaxDepth"));
      if (!Number.isSafeInteger(previousMaxDepth) || previousMaxDepth < 1 || previousMaxDepth > 100) {
        throw new Error("SURVIVAL_DEPTH_CHECKPOINT_INVALID");
      }
      const maxDepth = Math.max(previousMaxDepth, this.currentDepth);
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "survivalMaxDepth", String(maxDepth)
      );
    }
    for (const ready of readyStates) {
      this.sql.exec("UPDATE players SET pos = ?, hp = ?, ht = ?, state = ? WHERE player_id = ?",
        newPos, ready.hero.hp, ready.hero.ht, ready.hero.hp > 0 ? "ALIVE" : "DEAD", ready.playerId);
      this.sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        `heroState:${ready.playerId}`, ready.heroStateJson);
    }

    this.sql.exec("DELETE FROM room_meta WHERE key = 'transitionPending'");
    this.sql.exec("DELETE FROM room_meta WHERE key LIKE 'transitionReady:%'");
    this.state.storage.deleteAlarm().catch(() => {});
    if (this.gameMode === "SURVIVAL" && this.currentDepth === 100) {
      const resultMessage = this.state.storage.transactionSync((): NetworkMessage => {
        const result = this.checkMatchEndCondition(true);
        if (!result) throw new Error("SURVIVAL_DEPTH_LIMIT_RESULT_UNAVAILABLE");
        return result;
      });
      this.broadcast(resultMessage);
      this.onMatchEndCommitted();
      return;
    }
    this.broadcastCurrentSnapshot(null);
  }

  protected getCurrentLevelSnapshot(depth: number = this.currentDepth) {
    const level = this.sql.exec(`SELECT depth,width,height,entrance_pos,exit_pos,seed FROM levels WHERE depth = ?`, depth).toArray()[0];
    if (!level) return null;
    const saved = this.sql.exec(`SELECT value FROM room_meta WHERE key = ?`, `levelSnapshot:${depth}`).toArray()[0];
    let original: any = {};
    if (saved && typeof saved.value === "string") {
      try { original = JSON.parse(String(saved.value)); } catch (_) { original = {}; }
    }
    // Hero inventory/buffs belong to an individual player, never to the shared level snapshot.
    const { heroStateJson: _sharedHeroState, ...originalWorld } = original;
    const originalMobs = new Map<number, any>(
      (Array.isArray(original.mobs) ? original.mobs : []).map((mob: any) => [Number(mob.mobId), mob])
    );
    const originalTiles = new Map<number, any>(
      (Array.isArray(original.tiles) ? original.tiles : []).map((tile: any) => [Number(tile.pos), tile])
    );
    const liveMobs = this.sql.exec(`SELECT mob_id,name,pos,hp,ht,str,dmg_max,next_act_at,state FROM mobs WHERE depth = ?`, depth).toArray();
    const acceptedTurnRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = ?`, "nativeWorldTurnCounter").toArray()[0];
    const acceptedTurn = Math.max(0, Number.isSafeInteger(Number(acceptedTurnRow?.value))
      ? Number(acceptedTurnRow.value) : 0);
    return {
      ...originalWorld,
      // The world schema keeps this legacy field empty; player Hero state is stored per member.
      heroStateJson: "",
      nativeWorldTurnCounter: acceptedTurn,
      depth: Number(level.depth), width: Number(level.width), height: Number(level.height),
      entrancePos: Number(level.entrance_pos), exitPos: Number(level.exit_pos), seed: Number(level.seed),
      tiles: this.sql.exec(`SELECT pos,terrain,passable,solid,pit,los_blocking FROM level_tiles WHERE depth = ? ORDER BY pos`, depth).toArray().map((tile: any) => {
        const savedTile = originalTiles.get(Number(tile.pos)) || {};
        return {
          ...savedTile, ...tile,
          pos: Number(tile.pos), terrain: Number(tile.terrain),
          passable: Number(tile.passable) !== 0, solid: Number(tile.solid) !== 0,
          pit: Number(tile.pit) !== 0, losBlocking: Number(tile.los_blocking) !== 0,
          flammable: Boolean(savedTile.flammable), secret: Boolean(savedTile.secret),
          avoid: Boolean(savedTile.avoid), water: Boolean(savedTile.water),
          discoverable: Boolean(savedTile.discoverable), openSpace: Boolean(savedTile.openSpace)
        };
      }),
      transitions: Array.isArray(original.transitions) ? original.transitions :
        this.sql.exec(`SELECT transition_id,pos,type,target_depth FROM level_transitions WHERE depth = ? ORDER BY pos`, depth).toArray(),
      mobs: liveMobs.map((mob: any) => {
        const savedMob = originalMobs.get(Number(mob.mob_id)) || {};
        return {
          ...savedMob, ...mob,
          entityId: typeof savedMob.entityId === "string" ? savedMob.entityId : "",
          state: typeof savedMob.state === "string" ? savedMob.state : mob.state,
          defenseSkill: Number(savedMob.defenseSkill) || 0,
          baseSpeed: Number(savedMob.baseSpeed) || 1,
          cooldown: Number(savedMob.cooldown) || 0
        };
      }),
      // Keep every serialized dynamic-world collection in the authoritative resync payload.
      // Omitting these fields made plants and timed blobs disappear after a reconnect.
      heaps: Array.isArray(original.heaps) ? original.heaps : [],
      traps: Array.isArray(original.traps) ? original.traps : [],
      blobs: Array.isArray(original.blobs) ? original.blobs : [],
      plants: Array.isArray(original.plants) ? original.plants : []
    };
  }

  protected recordCompetitiveDeath(
    playerId: string,
    previousState: unknown,
    previousHp: unknown,
    nextHp: unknown,
    killerId: string | null = null
  ): { state: string; respawnId: string | null } | null {
    const transition = resolveCompetitiveDeath(this.gameMode, previousState, Number(previousHp), Number(nextHp));
    if (!transition) return null;

    this.sql.exec("UPDATE players SET deaths = deaths + 1 WHERE player_id = ?", playerId);
    if (killerId && killerId !== playerId) {
      this.sql.exec("UPDATE players SET kills = kills + 1, score = score + 1 WHERE player_id = ?", killerId);
    }

    let respawnId: string | null = null;
    if (transition.issuesRespawn) {
      respawnId = crypto.randomUUID();
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "pendingRespawn:" + playerId,
        JSON.stringify({ respawnId, depth: this.currentDepth, issuedAtSequence: this.currentSequence + 1 })
      );
    }
    return { state: transition.state, respawnId };
  }

  protected readPendingDeathmatchRespawn(playerId: string): string | null {
    if (this.gameMode !== "DEATHMATCH" || this.gameStatus === "ENDED") return null;
    const player = this.sql.exec(
      "SELECT state,hp FROM players WHERE player_id = ?", playerId
    ).toArray()[0];
    if (!player || String(player.state) !== "RESPAWNING" || Number(player.hp) !== 0) return null;
    const row = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId
    ).toArray()[0];
    if (!row || typeof row.value !== "string") return null;
    try {
      const pending = JSON.parse(String(row.value));
      return typeof pending?.respawnId === "string" && /^[0-9a-f-]{36}$/i.test(pending.respawnId)
        && Number(pending.depth) === this.currentDepth
        && Number.isSafeInteger(Number(pending.issuedAtSequence))
        && Number(pending.issuedAtSequence) <= this.currentSequence ? pending.respawnId : null;
    } catch (_) {
      return null;
    }
  }

  /** Atomically consume the private, depth-bound, one-use Deathmatch respawn grant. */
  protected consumePendingDeathmatchRespawn(playerId: string, respawnId: unknown): boolean {
    if (this.gameMode !== "DEATHMATCH" || typeof respawnId !== "string"
        || !/^[0-9a-f-]{36}$/i.test(respawnId)) return false;
    const player = this.sql.exec(
      "SELECT state,hp FROM players WHERE player_id = ?", playerId
    ).toArray()[0];
    if (!player || String(player.state) !== "RESPAWNING" || Number(player.hp) !== 0) return false;
    const key = "pendingRespawn:" + playerId;
    const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0];
    if (!row || typeof row.value !== "string") return false;
    try {
      const pending = JSON.parse(String(row.value));
      if (pending?.respawnId !== respawnId || Number(pending.depth) !== this.currentDepth
          || !Number.isSafeInteger(Number(pending.issuedAtSequence))
          || Number(pending.issuedAtSequence) > this.currentSequence) return false;
    } catch (_) { return false; }
    this.sql.exec("DELETE FROM room_meta WHERE key = ? AND value = ?", key, String(row.value));
    return this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray().length === 0;
  }

  /** Deliver a full, recipient-filtered snapshot only to the player holding the grant. */
  protected sendCompetitiveRespawnSnapshot(playerId: string): void {
    if (this.gameMode !== "DEATHMATCH" || this.gameStatus === "ENDED"
        || this.readPendingDeathmatchRespawn(playerId) == null) return;
    const player = this.sql.exec(
      "SELECT session_token FROM players WHERE player_id = ? AND connected = 1", playerId
    ).toArray()[0];
    const expectedToken = String(player?.session_token || "");
    if (!expectedToken) return;
    const message = this.buildSnapshotMessage(null, this.currentDepth, true, undefined, playerId);
    for (const peer of this.state.getWebSockets()) {
      try {
        const attached = peer.deserializeAttachment() as SessionData | null;
        if (attached?.playerId === playerId && attached.sessionToken === expectedToken) {
          this.sendRoomSocketMessage(peer, message);
        }
      } catch (_) {}
    }
  }

  protected readPersistedMatchResult(): Record<string, unknown> | null {
    const row = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?", "matchResult"
    ).toArray()[0];
    if (!row || typeof row.value !== "string") return null;
    try {
      const result = JSON.parse(String(row.value));
      return result && typeof result === "object" && !Array.isArray(result) ? result : null;
    } catch (_) {
      return null;
    }
  }

  private survivalScoreRows(): SurvivalScoreRow[] | null {
    const roster = this.sql.exec(
      "SELECT key,value FROM room_meta WHERE substr(key,1,20) = ? ORDER BY key ASC", "survivalParticipant:"
    ).toArray();
    if (roster.length < 2 || roster.length > 4) return null;
    const rows: SurvivalScoreRow[] = [];
    const seen = new Set<string>();
    for (const item of roster) {
      const key = String(item.key || "");
      const playerId = key.startsWith("survivalParticipant:")
        ? key.slice("survivalParticipant:".length) : "";
      if (!playerId || playerId.length > 128 || String(item.value || "") !== "1" || seen.has(playerId)) return null;
      seen.add(playerId);
      const player = this.sql.exec(
        "SELECT player_id,kills,deaths,score,state FROM players WHERE player_id = ?", playerId
      ).toArray()[0];
      if (!player || String(player.player_id || "") !== playerId) return null;
      rows.push({
        playerId,
        kills: Number(player.kills),
        deaths: Number(player.deaths),
        score: Number(player.score),
        state: String(player.state || "UNKNOWN")
      });
    }
    return rows;
  }

  protected checkMatchEndCondition(survivalDepthLimitReached: boolean = false): NetworkMessage | null {
    if (this.gameStatus === "ENDED") return null;
    let matchEndPayload: Record<string, unknown> | null = null;
    if (this.gameMode === "DEATHMATCH" || this.gameMode === "PVP_ARENA") {
      const lifecycleRoom = this.isRoomLifecycleEnabled()
        && this.roomMetaValueForLifecycle("roomCreated") === "1";
      const scoreRows = this.sql.exec(
        "SELECT player_id,kills,deaths,score,state FROM players ORDER BY player_id ASC"
      ).toArray().filter((row: any) => !lifecycleRoom || this.isRoomMember(String(row.player_id)))
        .map((row: any): CompetitiveScoreRow => ({
          playerId: String(row.player_id),
          kills: Number(row.kills),
          deaths: Number(row.deaths),
          score: Number(row.score),
          state: String(row.state || "UNKNOWN")
        }));
      const result = resolveCompetitiveMatchResult(this.gameMode, scoreRows);
      if (result) matchEndPayload = result as unknown as Record<string, unknown>;
    } else if (this.gameMode === "COOP_DUNGEON" && this.isRoomLifecycleEnabled()
        && this.roomMetaValueForLifecycle("roomCreated") === "1") {
      const participants = this.coopLifeParticipants();
      if (shouldEndCoopMatch(participants)) {
        matchEndPayload = {
          reason: participants.length === 0 ? "NO_ACTIVE_PLAYERS" : "ALL_PLAYERS_ELIMINATED"
        };
      }
    }

    if (this.gameMode === "SURVIVAL" && this.isRoomLifecycleEnabled()
        && this.roomMetaValueForLifecycle("roomCreated") === "1"
        && this.roomMetaValueForLifecycle("survivalRulesVersion") === "1") {
      const rows = this.survivalScoreRows();
      const maxDepth = Number(this.roomMetaValueForLifecycle("survivalMaxDepth"));
      const result = rows && (survivalDepthLimitReached
        ? resolveSurvivalDepthLimitResult(rows, maxDepth)
        : resolveSurvivalMatchResult(rows, maxDepth));
      if (result) matchEndPayload = result as unknown as Record<string, unknown>;
    }

    if (!matchEndPayload) return null;
    const previousSequence = this.currentSequence;
    const previousGameStatus = this.gameStatus;
    try {
      // A terminal result invalidates every outstanding combat, respawn and native-mutation reservation.
      // Keep their cleanup in the same transaction as the persisted MATCH_END so eviction cannot
      // resurrect a request that was still pending when the match became terminal.
      this.sql.exec("DELETE FROM room_meta WHERE key LIKE 'pendingCombat:%' OR key LIKE 'pendingCombatAttacker:%' OR key LIKE 'pendingCombatTarget:%' OR key LIKE 'pendingRespawn:%' OR key LIKE 'nativeMutationPending:%' OR key = 'nativeRoomMutationPending'");
      if (this.isRoomLifecycleEnabled()) {
        this.sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "roomLifecycleState", "ENDED"
        );
        if (this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") {
          const currentPublisherTerm = this.currentLevelPublisherTerm();
          if (currentPublisherTerm < 0 || currentPublisherTerm >= Number.MAX_SAFE_INTEGER) {
            throw new Error("INVALID_LEVEL_PUBLISHER_TERM");
          }
          this.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisher");
          this.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisherReadyTerm");
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "levelPublisherTerm", String(currentPublisherTerm + 1)
          );
        }
      }
      this.currentSequence++;
      if (this.gameMode === "DEATHMATCH" || this.gameMode === "PVP_ARENA" || this.gameMode === "SURVIVAL") {
        this.sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "matchResult", JSON.stringify(matchEndPayload)
        );
      }
      this.sql.exec(
        "INSERT INTO events (sequence, sender_id, event_type, payload) VALUES (?, ?, ?, ?)",
        this.currentSequence, "SERVER", "MATCH_END", JSON.stringify(matchEndPayload)
      );
      this.gameStatus = "ENDED";
      this.persistEventLogState();
    } catch (error) {
      this.currentSequence = previousSequence;
      this.gameStatus = previousGameStatus;
      if (this.gameMode === "DEATHMATCH" || this.gameMode === "PVP_ARENA" || this.gameMode === "SURVIVAL") {
        this.sql.exec("DELETE FROM room_meta WHERE key = ?", "matchResult");
      }
      throw error;
    }
    return {
      protocolVersion: "1.0.0",
      messageType: "EVENT_BATCH",
      senderId: "SERVER",
      sequence: this.currentSequence,
      payloadJson: JSON.stringify([{
        sequence: this.currentSequence,
        eventType: "MATCH_END",
        depth: this.currentDepth,
        action: matchEndPayload
      }])
    };
  }
}
