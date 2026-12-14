import { describe, it, expect, vi } from "vitest";
import { isValidNativePublisherRebase } from "../validators/publisher-rebase";
import { MatchRoom } from "./index";
import { isValidNativeHeroBuffTick, nativeHeroBuffLifeLinkMobEntityIds,
  validateNativeLifeLinkDeathRewardTransition } from "../validators/hero-buffs";
import { buildNativeLifeLinkMobDamageEvents, parseAndValidateNativeLifeLinkMobDeltas,
  isValidNativeHeroStateJson, requestPayloadFingerprint, classifyRequestReplay } from "../validators/combat-state";
import { hasCompleteNativeLevelSnapshot } from "../validators/world-state";

const PLAYER_ID = "publisher-player-001";
const ENTITY_ID = "stable-linked-mob-0001";
const RAT_CLASS = "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat";
const LIFE_LINK_CLASS = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink";
const POISON_CLASS = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison";

type Row = Record<string, any>;

class MemoryMatchRoomSql {
  roomMeta = new Map<string, string>();
  players = new Map<string, Row>();
  mobs = new Map<number, Row>();
  processedActions = new Map<string, Row>();
  processedActionColumns = new Set<string>([
    "request_id", "player_id", "sequence", "result_json", "created_at"
  ]);
  events: Row[] = [];
  rewardClaims = new Set<string>();
  mobUpdates = 0;
  mobDeletes = 0;
  rewardClaimInsertAttempts = 0;
  failEventInsert = false;
  unexpectedQueries: string[] = [];

  transactionCalls = 0;

  transactionSync<T>(callback: () => T): T {
    this.transactionCalls++;
    const snapshot = {
      roomMeta: new Map(this.roomMeta),
      players: new Map(Array.from(this.players, ([key, value]) => [key, { ...value }])),
      mobs: new Map(Array.from(this.mobs, ([key, value]) => [key, { ...value }])),
      processedActions: new Map(Array.from(this.processedActions, ([key, value]) => [key, { ...value }])),
      processedActionColumns: new Set(this.processedActionColumns),
      events: this.events.map(event => ({ ...event })),
      rewardClaims: new Set(this.rewardClaims),
      mobUpdates: this.mobUpdates,
      mobDeletes: this.mobDeletes,
      rewardClaimInsertAttempts: this.rewardClaimInsertAttempts
    };
    try {
      return callback();
    } catch (error) {
      this.roomMeta = snapshot.roomMeta;
      this.players = snapshot.players;
      this.mobs = snapshot.mobs;
      this.processedActions = snapshot.processedActions;
      this.processedActionColumns = snapshot.processedActionColumns;
      this.events = snapshot.events;
      this.rewardClaims = snapshot.rewardClaims;
      this.mobUpdates = snapshot.mobUpdates;
      this.mobDeletes = snapshot.mobDeletes;
      this.rewardClaimInsertAttempts = snapshot.rewardClaimInsertAttempts;
      throw error;
    }
  }

  private cursor(rows: Row[] = []) {
    return { toArray: () => rows.map(row => ({ ...row })) };
  }

  exec(queryValue: string, ...args: any[]) {
    const query = String(queryValue).replace(/\s+/g, " ").trim();
    if (query === "SELECT entrance_pos FROM levels WHERE depth = ?") return this.cursor([]);

    if (query === "PRAGMA table_info(processed_actions)") {
      return this.cursor(Array.from(this.processedActionColumns).map(name => ({ name })));
    }
    if (query.startsWith("ALTER TABLE processed_actions ADD COLUMN ")) {
      const name = query.slice("ALTER TABLE processed_actions ADD COLUMN ".length).split(" ")[0];
      this.processedActionColumns.add(name);
      return this.cursor();
    }
    if (query === "SELECT value FROM room_meta WHERE key = 'transitionPending'") {
      const value = this.roomMeta.get("transitionPending");
      return this.cursor(value === undefined ? [] : [{ value }]);
    }
    if (query === "SELECT value FROM room_meta WHERE key = 'levelPublisher'") {
      const value = this.roomMeta.get("levelPublisher");
      return this.cursor(value === undefined ? [] : [{ value }]);
    }
    if (query === "SELECT key,value FROM room_meta WHERE substr(key,1,?) = ?") {
      const prefix = String(args[1] || "");
      return this.cursor(Array.from(this.roomMeta.entries())
        .filter(([key]) => key.startsWith(prefix))
        .map(([key,value]) => ({ key, value })));
    }
    if (query === "SELECT player_id,class_name,pos,ready,state,connected FROM players WHERE player_id = ?"
        || query === "SELECT player_id,class_name,pos,hp,ready,state,connected FROM players WHERE player_id = ?"
        || query === "SELECT player_id,class_name,pos,ready,state,connected,hp FROM players WHERE player_id = ?") {
      const player = this.players.get(String(args[0]));
      return this.cursor(player ? [{
        player_id: player.player_id, class_name: player.class_name, pos: player.pos,
        ready: player.ready, state: player.state, connected: player.connected, hp: player.hp
      }] : []);
    }
    if (query === "SELECT player_id,pos,hp,ht,session_token FROM players WHERE state = 'ALIVE' AND connected = 1 ORDER BY player_id ASC") {
      return this.cursor(Array.from(this.players.values())
        .filter(player => String(player.state) === "ALIVE" && Number(player.connected) === 1)
        .sort((a,b) => String(a.player_id).localeCompare(String(b.player_id)))
        .map(player => ({ player_id: player.player_id, pos: player.pos, hp: player.hp,
          ht: player.ht, session_token: player.session_token })));
    }
    if (query === "SELECT connected FROM players WHERE player_id = ?") {
      const player = this.players.get(String(args[0]));
      return this.cursor(player ? [{ connected: player.connected }] : []);
    }
    if (query === "SELECT state,connected FROM players WHERE player_id = ?") {
      const player = this.players.get(String(args[0]));
      return this.cursor(player ? [{ state: player.state, connected: player.connected }] : []);
    }
    if (query === "SELECT player_id FROM players LIMIT 1") {
      const first = this.players.values().next().value;
      return this.cursor(first ? [{ player_id: first.player_id }] : []);
    }
    if (query === "SELECT player_id FROM players WHERE player_id = ?") {
      const player = this.players.get(String(args[0]));
      return this.cursor(player ? [{ player_id: player.player_id }] : []);
    }
    if (query === "INSERT INTO players (player_id, session_token, pos, connected) VALUES (?, ?, ?, 1)" || query === "INSERT OR IGNORE INTO players (player_id, session_token, pos, connected) VALUES (?, ?, ?, 1)") {
      const [playerId, sessionToken, pos] = args;
      this.players.set(String(playerId), {
        player_id: String(playerId),
        session_token: String(sessionToken),
        pos: Number(pos),
        connected: 1,
        class_name: "WARRIOR",
        hp: 20,
        ht: 20,
        ready: 0,
        state: "ALIVE",
        kills: 0,
        deaths: 0,
        score: 0
      });
      return this.cursor();
    }
    if (query === "SELECT player_id FROM players WHERE session_token = ?") {
      const rows = Array.from(this.players.values())
        .filter(player => String(player.session_token) === String(args[0]));
      return this.cursor(rows.map(row => ({ player_id: row.player_id })));
    }
    if (query === "SELECT player_id,pos,hp,ht,session_token FROM players WHERE state = 'ALIVE' AND connected = 1 ORDER BY player_id ASC") {
      return this.cursor(Array.from(this.players.values())
        .filter(player => String(player.state) === "ALIVE" && Number(player.connected) === 1)
        .sort((a,b) => String(a.player_id).localeCompare(String(b.player_id)))
        .map(player => ({ player_id: player.player_id, pos: player.pos, hp: player.hp, ht: player.ht, session_token: player.session_token })));
    }
    if (query === "UPDATE players SET ready = 0, connected = 1 WHERE player_id = ?") {
      const player = this.players.get(String(args[0]));
      if (player) { player.ready = 0; player.connected = 1; }
      return this.cursor();
    }
    if (query === "UPDATE players SET ready = 0 WHERE player_id = ?") {
      const player = this.players.get(String(args[0]));
      if (player) player.ready = 0;
      return this.cursor([]);
    }
    if (query === "SELECT session_token FROM players WHERE player_id = ? AND connected = 1") {
      const row = this.players.get(String(args[0]));
      return this.cursor(row && Number(row.connected) === 1 ? [{ session_token: row.session_token }] : []);
    }
    if (query === "SELECT session_token,connected FROM players WHERE player_id = ?") {
      const row = this.players.get(String(args[0]));
      return this.cursor(row ? [{
        session_token: row.session_token, connected: row.connected === undefined ? 1 : row.connected
      }] : []);
    }
    if (query === "SELECT player_id,session_token,connected FROM players WHERE player_id = ?") {
      const row = this.players.get(String(args[0]));
      return this.cursor(row ? [{
        player_id: row.player_id, session_token: row.session_token,
        connected: row.connected === undefined ? 1 : row.connected
      }] : []);
    }
    if (query === "SELECT session_token FROM players WHERE player_id = ?") {
      const row = this.players.get(String(args[0]));
      return this.cursor(row ? [{ session_token: row.session_token }] : []);
    }
    if (query === "SELECT player_id FROM players WHERE player_id = ? AND session_token = ?") {
      const row = this.players.get(String(args[0]));
      return this.cursor(row && String(row.session_token) === String(args[1])
        ? [{ player_id: row.player_id }] : []);
    }
    if (query === "SELECT player_id FROM players ORDER BY player_id ASC") {
      return this.cursor(Array.from(this.players.values())
        .sort((a,b) => String(a.player_id).localeCompare(String(b.player_id)))
        .map(player => ({ player_id: player.player_id })));
    }
    if (query === "SELECT player_id FROM players WHERE connected = 1 ORDER BY player_id ASC") {
      return this.cursor(Array.from(this.players.values())
        .filter(player => Number(player.connected) === 1)
        .sort((a,b) => String(a.player_id).localeCompare(String(b.player_id)))
        .map(player => ({ player_id: player.player_id })));
    }
    if (query === "SELECT key,value FROM room_meta WHERE key LIKE 'pendingCombat:%'") {
      return this.cursor(Array.from(this.roomMeta.entries())
        .filter(([key]) => key.startsWith("pendingCombat:"))
        .map(([key,value]) => ({ key, value })));
    }
    if (query === "SELECT player_id,pos,hp,ht,session_token FROM players WHERE state = 'ALIVE' AND connected = 1 ORDER BY player_id ASC") {
      return this.cursor(Array.from(this.players.values())
        .filter(player => String(player.state) === "ALIVE" && Number(player.connected) === 1)
        .sort((a,b) => String(a.player_id).localeCompare(String(b.player_id)))
        .map(player => ({ player_id: player.player_id, pos: player.pos, hp: player.hp, ht: player.ht, session_token: player.session_token })));
    }
    if (query === "SELECT player_id,pos,hp,ht FROM players WHERE state = 'ALIVE' AND connected = 1 ORDER BY player_id ASC") {
      return this.cursor(Array.from(this.players.values())
        .filter(player => String(player.state) === "ALIVE" && Number(player.connected) === 1)
        .sort((a,b) => String(a.player_id).localeCompare(String(b.player_id)))
        .map(player => ({
          player_id: player.player_id, pos: player.pos, hp: player.hp, ht: player.ht
        })));
    }
    if (query === "SELECT value FROM room_meta WHERE key = 'levelPublisherTerm'") {
      const value = this.roomMeta.get("levelPublisherTerm");
      return this.cursor(value === undefined ? [] : [{ value }]);
    }
    if (query === "SELECT value FROM room_meta WHERE key = ?") {
      const value = this.roomMeta.get(String(args[0]));
      return this.cursor(value === undefined ? [] : [{ value }]);
    }
    if (query === "SELECT state,hp FROM players WHERE player_id = ?") {
      const row = this.players.get(String(args[0]));
      return this.cursor(row ? [{ state: row.state, hp: row.hp }] : []);
    }
    if (query === "SELECT player_id,kills,deaths,score,state FROM players ORDER BY player_id ASC") {
      return this.cursor(Array.from(this.players.values())
        .sort((a,b) => String(a.player_id).localeCompare(String(b.player_id)))
        .map(player => ({ player_id: player.player_id, kills: player.kills || 0,
          deaths: player.deaths || 0, score: player.score || 0, state: player.state })));
    }
    if (query.startsWith("SELECT player_id, sequence, result_json, request_fingerprint, authority_id, completion_fingerprint FROM processed_actions WHERE request_id = ?")) {
      const row = this.processedActions.get(String(args[0]));
      return this.cursor(row ? [row] : []);
    }
    if (query === "SELECT depth,width,height,entrance_pos,exit_pos,seed FROM levels WHERE depth = ?") {
      // This focused SQL double has no levels table; full snapshots correctly carry level: null.
      return this.cursor([]);
    }
    if (query.startsWith("SELECT width,height FROM levels WHERE depth = ?")
        || query.startsWith("SELECT width, height FROM levels WHERE depth = ?")) {
      return this.cursor([{ width: 32, height: 32 }]);
    }
    if (query === "SELECT width FROM levels WHERE depth = ?") return this.cursor([{ width: 32 }]);
    if (query === "SELECT height FROM levels WHERE depth = ?") return this.cursor([{ height: 32 }]);
    if (query === "SELECT mob_id, hp, ht, pos FROM mobs WHERE mob_id = ? AND depth = ?") {
      const row = this.mobs.get(Number(args[0]));
      return this.cursor(row && Number(row.depth) === Number(args[1])
        ? [{ mob_id: row.mob_id, hp: row.hp, ht: row.ht, pos: row.pos }] : []);
    }
    if (query.startsWith("SELECT hp,ht,pos FROM mobs WHERE mob_id = ? AND depth = ?")
        || query.startsWith("SELECT hp, ht, pos FROM mobs WHERE mob_id = ? AND depth = ?")) {
      const row = this.mobs.get(Number(args[0]));
      return this.cursor(row && Number(row.depth) === Number(args[1])
        ? [{ hp: row.hp, ht: row.ht, pos: row.pos }] : []);
    }
    if (query === "SELECT pos, hp, ht FROM mobs WHERE mob_id = ? AND depth = ?") {
      const row = this.mobs.get(Number(args[0]));
      return this.cursor(row && Number(row.depth) === Number(args[1])
        ? [{ pos: row.pos, hp: row.hp, ht: row.ht }] : []);
    }
    if (query.startsWith("SELECT pos FROM players WHERE player_id = ?")) {
      const row = this.players.get(String(args[0]));
      return this.cursor(row ? [{ pos: row.pos }] : []);
    }
    if (query === "SELECT pos FROM players WHERE player_id <> ? AND state = 'ALIVE'") {
      return this.cursor(Array.from(this.players.values())
        .filter(player => String(player.player_id) !== String(args[0]) && String(player.state) === "ALIVE")
        .map(player => ({ pos: player.pos })));
    }
    if (query === "SELECT pos FROM mobs WHERE depth = ? AND hp > 0") {
      return this.cursor(Array.from(this.mobs.values())
        .filter(mob => Number(mob.depth) === Number(args[0]) && Number(mob.hp) > 0)
        .map(mob => ({ pos: mob.pos })));
    }
    if (query.startsWith("SELECT solid, los_blocking FROM level_tiles WHERE depth = ? AND pos = ?")) {
      return this.cursor([]);
    }
    if (query.startsWith("SELECT passable, solid FROM level_tiles WHERE depth = ? AND pos = ?")) {
      const level = JSON.parse(String(this.roomMeta.get("levelSnapshot:" + Number(args[0])) || "null"));
      const tile = Array.isArray(level?.tiles) ? level.tiles.find((entry: Row) => Number(entry.pos) === Number(args[1])) : null;
      return this.cursor(tile ? [{ passable: tile.passable ? 1 : 0, solid: tile.solid ? 1 : 0 }] : []);
    }
    if (query === "SELECT player_id FROM players WHERE state = 'ALIVE' AND pos = ? AND player_id != ?") {
      return this.cursor(Array.from(this.players.values())
        .filter(player => String(player.state) === "ALIVE" && Number(player.pos) === Number(args[0])
          && String(player.player_id) !== String(args[1]))
        .map(player => ({ player_id: player.player_id })));
    }
    if (query === "SELECT mob_id FROM mobs WHERE depth = ? AND hp > 0 AND pos = ?") {
      return this.cursor(Array.from(this.mobs.values())
        .filter(mob => Number(mob.depth) === Number(args[0]) && Number(mob.hp) > 0 && Number(mob.pos) === Number(args[1]))
        .map(mob => ({ mob_id: mob.mob_id })));
    }
    if (query === "SELECT pos, state FROM players WHERE player_id = ?") {
      const row = this.players.get(String(args[0]));
      return this.cursor(row ? [{ pos: row.pos, state: row.state }] : []);
    }
    if (query.startsWith("SELECT pos, hp, ht, state FROM players WHERE player_id = ?")
        || query.startsWith("SELECT pos,hp,ht,state FROM players WHERE player_id = ?")) {
      const row = this.players.get(String(args[0]));
      return this.cursor(row ? [{ pos: row.pos, hp: row.hp, ht: row.ht, state: row.state }] : []);
    }
    if (query.startsWith("SELECT reward_id FROM native_mob_reward_claims WHERE reward_id = ?")) {
      const rewardId = String(args[0]);
      return this.cursor(this.rewardClaims.has(rewardId) ? [{ reward_id: rewardId }] : []);
    }
    if (query.startsWith("SELECT sequence FROM events WHERE sender_id = ? AND event_type = 'HERO_BUFF_TICKED'")) {
      const row = this.events.filter(event => event.sender_id === String(args[0])
        && event.event_type === "HERO_BUFF_TICKED")
        .sort((a,b) => Number(b.sequence) - Number(a.sequence))[0];
      return this.cursor(row ? [{ sequence: row.sequence }] : []);
    }
    if (query === "SELECT sequence, sender_id, event_type, payload FROM events ORDER BY sequence DESC LIMIT ?") {
      const rows = this.events.slice()
        .sort((a,b) => Number(b.sequence) - Number(a.sequence))
        .slice(0, Number(args[0]));
      return this.cursor(rows);
    }
    if (query === "SELECT sequence, sender_id, event_type, payload FROM events ORDER BY sequence ASC") {
      return this.cursor(this.events.slice().sort((a,b) => Number(a.sequence) - Number(b.sequence)));
    }
    if (query.startsWith("SELECT sequence, sender_id, event_type, payload FROM events WHERE sequence > ? AND sequence <= ? ORDER BY sequence ASC")) {
      const rows = this.events.filter(event => Number(event.sequence) > Number(args[0])
          && Number(event.sequence) <= Number(args[1]))
        .sort((a,b) => Number(a.sequence) - Number(b.sequence));
      return this.cursor(rows);
    }
    if (query === "SELECT player_id, class_name, pos, hp, ht, ready, state FROM players"
        || query === "SELECT player_id,class_name,pos,hp,ht,ready,state FROM players") {
      return this.cursor(Array.from(this.players.values()).map(player => ({
        player_id: player.player_id, class_name: player.class_name, pos: player.pos,
        hp: player.hp, ht: player.ht, ready: player.ready, state: player.state
      })));
    }
    if (query === "SELECT mob_id, name, pos, hp, ht FROM mobs WHERE depth = ?"
        || query === "SELECT mob_id,name,pos,hp,ht FROM mobs WHERE depth = ?") {
      return this.cursor(Array.from(this.mobs.values())
        .filter(mob => Number(mob.depth) === Number(args[0]))
        .map(mob => ({ mob_id: mob.mob_id, name: mob.name, pos: mob.pos, hp: mob.hp, ht: mob.ht })));
    }
    if (query.startsWith("SELECT sequence,sender_id,event_type,payload FROM events WHERE sequence > ?")) {
      const rows = this.events.filter(event => Number(event.sequence) > Number(args[0])
        && event.sender_id === String(args[1]) && event.event_type === "CHAR_DAMAGED")
        .sort((a,b) => Number(a.sequence) - Number(b.sequence)).slice(0,513);
      return this.cursor(rows);
    }

    if (query.startsWith("UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?")) {
      const row = this.mobs.get(Number(args[3]));
      if (row && Number(row.depth) === Number(args[4])) {
        row.hp = Number(args[0]); row.ht = Number(args[1]); row.pos = Number(args[2]);
        this.mobUpdates++;
      }
      return this.cursor();
    }
    if (query.startsWith("DELETE FROM mobs WHERE mob_id = ? AND depth = ?")) {
      const id = Number(args[0]), row = this.mobs.get(id);
      if (row && Number(row.depth) === Number(args[1])) {
        this.mobs.delete(id);
        this.mobDeletes++;
      }
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET connected = 0, ready = 0, state = 'LEFT' WHERE player_id = ?")) {
      const row = this.players.get(String(args[0]));
      if (row) { row.connected = 0; row.ready = 0; row.state = "LEFT"; }
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET connected = 0, ready = 0 WHERE player_id = ? AND session_token = ?")) {
      const row = this.players.get(String(args[0]));
      if (row && String(row.session_token || "") === String(args[1])) {
        row.connected = 0;
        row.ready = 0;
      }
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET connected = 0 WHERE player_id = ? AND session_token = ?")) {
      const row = this.players.get(String(args[0]));
      if (row && String(row.session_token || "") === String(args[1])) row.connected = 0;
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET connected = 0 WHERE player_id = ?")) {
      const row = this.players.get(String(args[0]));
      if (row) row.connected = 0;
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET connected = 1 WHERE player_id = ?")) {
      const row = this.players.get(String(args[0]));
      if (row) row.connected = 1;
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET hp = ? WHERE player_id = ?")) {
      const row = this.players.get(String(args[1]));
      if (row) row.hp = Number(args[0]);
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?")) {
      const row = this.players.get(String(args[4]));
      if (row) {
        row.hp = Number(args[0]); row.ht = Number(args[1]); row.pos = Number(args[2]); row.state = String(args[3]);
      }
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET hp = ?, ht = ?, pos = ?, state = 'ALIVE' WHERE player_id = ?")) {
      const row = this.players.get(String(args[3]));
      if (row) {
        row.hp = Number(args[0]); row.ht = Number(args[1]); row.pos = Number(args[2]); row.state = "ALIVE";
      }
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET deaths = deaths + 1 WHERE player_id = ?")) {
      const row = this.players.get(String(args[0]));
      if (row) row.deaths = Number(row.deaths || 0) + 1;
      return this.cursor();
    }
    if (query.startsWith("UPDATE players SET kills = kills + 1, score = score + 1 WHERE player_id = ?")) {
      const row = this.players.get(String(args[0]));
      if (row) { row.kills = Number(row.kills || 0) + 1; row.score = Number(row.score || 0) + 1; }
      return this.cursor();
    }
    if (query.startsWith("DELETE FROM room_meta WHERE key LIKE 'pendingCombat:%'")) {
      const prefixes = [
        "pendingCombat:", "pendingCombatAttacker:", "pendingCombatTarget:",
        "pendingRespawn:", "nativeMutationPending:"
      ];
      for (const key of Array.from(this.roomMeta.keys())) {
        if (prefixes.some(prefix => key.startsWith(prefix))) this.roomMeta.delete(key);
      }
      return this.cursor();
    }
    if (query.startsWith("DELETE FROM room_meta WHERE key = ? AND value = ?")) {
      const key = String(args[0]);
      if (this.roomMeta.get(key) === String(args[1])) this.roomMeta.delete(key);
      return this.cursor();
    }
    if (query.startsWith("DELETE FROM room_meta WHERE key = ?")) {
      this.roomMeta.delete(String(args[0]));
      return this.cursor();
    }
    if (query.startsWith("INSERT INTO room_meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value")) {
      this.roomMeta.set(String(args[0]), String(args[1]));
      return this.cursor();
    }
    if (query.startsWith('INSERT INTO room_meta (key,value) VALUES (?,?)')
        || query.startsWith("INSERT INTO room_meta (key, value) VALUES (?,?)")) {
      this.roomMeta.set(String(args[0]), String(args[1]));
      return this.cursor();
    }
    if (query.startsWith("INSERT INTO room_meta (key, value) VALUES ('worldTime', ?)")) {
      this.roomMeta.set("worldTime", String(args[0]));
      return this.cursor();
    }
    if (query.startsWith("INSERT OR IGNORE INTO room_meta (key,value) VALUES (?,?)")) {
      const key = String(args[0]);
      if (!this.roomMeta.has(key)) this.roomMeta.set(key, String(args[1]));
      return this.cursor();
    }
    if (query.startsWith("INSERT OR IGNORE INTO native_mob_reward_claims")) {
      this.rewardClaimInsertAttempts++;
      this.rewardClaims.add(String(args[0]));
      return this.cursor();
    }
    if (query.startsWith("INSERT INTO processed_actions")) {
      this.processedActions.set(String(args[0]), {
        request_id: String(args[0]), player_id: String(args[1]),
        sequence: Number(args[2]), result_json: String(args[3]),
        request_fingerprint: String(args[4]),
        authority_id: args[5] == null ? null : String(args[5]),
        completion_fingerprint: args[6] == null ? null : String(args[6])
      });
      return this.cursor();
    }
    if (query.startsWith("WITH ranked_lifelink_damage AS")) {
      const maxEvidence = Number(args[0]);
      const maxRecent = Number(args[1]);
      const sorted = this.events.slice().sort((a,b) => Number(b.sequence) - Number(a.sequence));
      const keep = new Set(sorted.slice(0, maxRecent).map(event => Number(event.sequence)));
      const latestBySender = (eventType: string) => {
        const latest = new Map<string, number>();
        for (const event of this.events) {
          if (event.event_type !== eventType) continue;
          const sender = String(event.sender_id || "");
          latest.set(sender, Math.max(latest.get(sender) || 0, Number(event.sequence)));
        }
        return latest;
      };
      const latestBuff = latestBySender("HERO_BUFF_TICKED");
      for (const eventType of ["HERO_BUFF_TICKED", "PLAYER_DAMAGED"]) {
        for (const sequence of latestBySender(eventType).values()) keep.add(sequence);
      }
      const evidenceBySender = new Map<string, Row[]>();
      for (const event of sorted) {
        const sender = String(event.sender_id || "");
        if (event.event_type !== "CHAR_DAMAGED"
            || Number(event.sequence) <= (latestBuff.get(sender) || 0)) continue;
        const rows = evidenceBySender.get(sender) || [];
        if (rows.length < maxEvidence) rows.push(event);
        evidenceBySender.set(sender, rows);
      }
      for (const rows of evidenceBySender.values()) {
        for (const event of rows) keep.add(Number(event.sequence));
      }
      this.events = this.events.filter(event => keep.has(Number(event.sequence)));
      return this.cursor();
    }
    if (query.startsWith("INSERT INTO events")) {
      if (this.failEventInsert) throw new Error("forced event insert failure");
      this.events.push({
        sequence: Number(args[0]), sender_id: String(args[1]),
        event_type: String(args[2]), payload: String(args[3])
      });
      return this.cursor();
    }

    this.unexpectedQueries.push(query + " " + JSON.stringify(args));
    throw new Error("Unexpected MatchRoom SQL in integration test: " + query + " " + JSON.stringify(args));
  }
}

function nativeMobBundle(hp: number, pos: number = 25): string {
  return JSON.stringify({ mob: {
    __className: RAT_CLASS, id: 7, time: 9, HP: hp, HT: 20, pos, max_lvl: 29, buffs: []
  }});
}

function makeHeroBefore(): Row {
  const poison = JSON.stringify({ buff: {
    __className: POISON_CLASS, id: 44, time: 9, left: 9
  }});
  const link = JSON.stringify({ buff: {
    __className: LIFE_LINK_CLASS, id: 45, time: 9, object: 7
  }});
  const combat = {
    id: 21, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
    HP: 9, HT: 20, pos: 9, items: "native-inventory", buffs: [],
    talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
  };
  return {
    hp: 9, ht: 20, pos: 9, shielding: 0, gold: 0, alchemyEnergy: 5,
    inventoryBundle: "native-inventory", inventoryItemsJson: "[]", quickslotsJson: "[]",
    notesBundle: "notes", questStateBundle: "quests", ankhCount: 0, blessedAnkhCount: 0,
    cooldown: 1, combatBundle: JSON.stringify(combat), buffCount: 2,
    buff_0: poison, buffCooldown_0: 0,
    buff_1: link, buffCooldown_1: 0
  };
}

function makeHeroAfterDeath(before: Row): { state: Row; targetBuffsBefore: string; targetBuffs: string } {
  const poison = String(before.buff_0);
  const buffsBefore = [
    { serializedBundle: poison, cooldown: 0 },
    { serializedBundle: String(before.buff_1), cooldown: 0 }
  ];
  const buffsAfter = [{ serializedBundle: poison, cooldown: 0 }];
  const combatBefore = JSON.parse(String(before.combatBundle));
  const combatAfter = { ...combatBefore, HP: 0, HT: 20, pos: 9, exp: 2 };
  const state = {
    ...before, hp: 0, buffCount: 1,
    buff_0: poison, buffCooldown_0: 0,
    combatBundle: JSON.stringify(combatAfter)
  };
  delete (state as any).buff_1;
  delete (state as any).buffCooldown_1;
  return {
    state,
    targetBuffsBefore: JSON.stringify(buffsBefore),
    targetBuffs: JSON.stringify(buffsAfter)
  };
}

function makeNonlethalPoisonFixture() {
  const sql = new MemoryMatchRoomSql();
  const beforeHero = makeHeroBefore();
  const afterHero = JSON.parse(JSON.stringify(beforeHero));
  afterHero.hp = 8;
  afterHero.buff_0 = JSON.stringify({ buff: {
    __className: POISON_CLASS, id: 44, time: 10, left: 8
  }});
  afterHero.buffCooldown_0 = 1;
  const afterCombat = JSON.parse(String(beforeHero.combatBundle));
  afterCombat.HP = 8;
  afterHero.combatBundle = JSON.stringify(afterCombat);

  const mobBefore = nativeMobBundle(20);
  const mobAfter = nativeMobBundle(19);
  const savedMob = {
    mobId: 7, entityId: ENTITY_ID, name: "Rat", pos: 25, hp: 20, ht: 20, shielding: 0,
    state: "Hunting", serializedBundle: mobBefore, buffs: [],
    defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
    targetCell: -1, targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
    rewardClassName: RAT_CLASS, rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
    rewardSpawningWeight: 1, rewardMonkEnergy: 1
  };
  const levelSnapshot = {
    schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
    entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
    levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
    heroStateJson: JSON.stringify(beforeHero), nativeLevelMetadataBundle: "native-level-metadata",
    tiles: Array.from({ length: 1024 }, (_, pos) => ({
      pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
      flammable: false, secret: false, avoid: false, water: false,
      discoverable: false, openSpace: false
    })),
    transitions: [], heaps: [], traps: [], blobs: [], plants: [],
    mobs: [savedMob], visitedPositions: [], mappedPositions: []
  };
  sql.roomMeta.set("levelPublisher", PLAYER_ID);
  sql.roomMeta.set("heroState:" + PLAYER_ID, JSON.stringify(beforeHero));
  sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
  sql.players.set(PLAYER_ID, {
    player_id: PLAYER_ID, session_token: "session-token",
    pos: 9, hp: 9, ht: 20, state: "ALIVE", deaths: 0, connected: 1
  });
  sql.mobs.set(7, { mob_id: 7, depth: 1, hp: 20, ht: 20, pos: 25 });

  const mobDelta = {
    entityId: ENTITY_ID, actorId: 7,
    hpBefore: 20, htBefore: 20, posBefore: 25, shieldBefore: 0,
    buffsBefore: "[]", serializedBundleBefore: mobBefore,
    hpAfter: 19, htAfter: 20, posAfter: 25, shieldAfter: 0,
    buffsAfter: "[]", serializedBundleAfter: mobAfter
  };
  const tickData = {
    sourceType: "BUFF_TICK", buffClass: POISON_CLASS, buffId: 44,
    actorClockBefore: 9, sequenceBefore: 0,
    heroStateBeforeJson: JSON.stringify(beforeHero),
    secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta] })
  };
  const room = makeRoom(sql);
  const ws = { send: vi.fn() };
  const session = { playerId: PLAYER_ID, sessionToken: "session-token" };
  return {
    sql, beforeHero, afterHero, mobBefore, mobAfter, savedMob, levelSnapshot,
    mobDelta, tickData, room, ws, session
  };
}

function makeNonlethalHealingFixture() {
  const sql = new MemoryMatchRoomSql();
  const previousHero = makeHeroBefore();
  const previousCombat = JSON.parse(String(previousHero.combatBundle));
  previousHero.hp = 8;
  previousHero.cooldown = 2;
  previousHero.buffCount = 1;
  previousHero.buff_0 = JSON.stringify({ buff: {
    __className: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Healing",
    id: 52, time: 9, left: 22, percent: 0.2, flat: 0, healing_limited: false
  }});
  previousHero.buffCooldown_0 = 1;
  delete previousHero.buff_1;
  delete previousHero.buffCooldown_1;
  previousCombat.HP = 8;
  previousHero.combatBundle = JSON.stringify(previousCombat);

  const beforeHero = JSON.parse(JSON.stringify(previousHero));
  beforeHero.cooldown = 1;
  beforeHero.buffCooldown_0 = 0;

  const afterHero = JSON.parse(JSON.stringify(beforeHero));
  afterHero.hp = 12;
  afterHero.buff_0 = JSON.stringify({ buff: {
    __className: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Healing",
    id: 52, time: 10, left: 18, percent: 0.2, flat: 0, healing_limited: false
  }});
  afterHero.buffCooldown_0 = 1;
  const afterCombat = JSON.parse(String(beforeHero.combatBundle));
  afterCombat.HP = 12;
  afterHero.combatBundle = JSON.stringify(afterCombat);

  const levelSnapshot = {
    schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
    entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
    levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
    heroStateJson: JSON.stringify(beforeHero), nativeLevelMetadataBundle: "native-level-metadata",
    tiles: Array.from({ length: 1024 }, (_, pos) => ({
      pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
      flammable: false, secret: false, avoid: false, water: false,
      discoverable: false, openSpace: false
    })),
    transitions: [], heaps: [], traps: [], blobs: [], plants: [],
    mobs: [], visitedPositions: [], mappedPositions: []
  };
  sql.roomMeta.set("levelPublisher", PLAYER_ID);
  sql.roomMeta.set("heroState:" + PLAYER_ID, JSON.stringify(previousHero));
  sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
  sql.players.set(PLAYER_ID, {
    player_id: PLAYER_ID, session_token: "session-token",
    pos: 9, hp: 8, ht: 20, state: "ALIVE", deaths: 0, connected: 1
  });

  const tickData = {
    sourceType: "BUFF_TICK",
    buffClass: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Healing",
    buffId: 52, actorClockBefore: 9, sequenceBefore: 0,
    heroStateBeforeJson: JSON.stringify(beforeHero),
    secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [] })
  };
  const room = makeRoom(sql);
  const ws = { send: vi.fn() };
  const session = { playerId: PLAYER_ID, sessionToken: "session-token" };
  return { sql, previousHero, beforeHero, afterHero, levelSnapshot, tickData, room, ws, session };
}

const ATTACKER_ID = "spirit-arrow-attacker-001";
const PUBLISHER_ID = "spirit-arrow-publisher-001";
const SPIRIT_BOW_CLASS = "com.shatteredpixel.shatteredpixeldungeon.items.weapon.SpiritBow";
const SNIPERS_MARK_CLASS = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SnipersMark";

function makeSpiritArrowForwardFixture() {
  const sql = new MemoryMatchRoomSql();
  const targetMobBundle = nativeMobBundle(20, 17);
  const targetMob = {
    mobId: 7, entityId: ENTITY_ID, name: "Rat", pos: 17, hp: 20, ht: 20, shielding: 0,
    state: "Hunting", serializedBundle: targetMobBundle, buffs: [],
    defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
    targetCell: -1, targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false
  };
  const bowItemId = "stable-spirit-bow-001";
  const bowBundle = JSON.stringify({ item: {
    __className: SPIRIT_BOW_CLASS, multiplayer_item_id: bowItemId, augment: "DAMAGE"
  }});
  const markBuffId = 77;
  const markBundle = JSON.stringify({ buff: {
    __className: SNIPERS_MARK_CLASS, id: markBuffId, time: 5, object: 42,
    bonus: 0.5, server_entity_id: ENTITY_ID
  }});
  const heroBefore = {
    hp: 20, ht: 20, pos: 9, shielding: 0, cooldown: 1,
    combatBundle: JSON.stringify({ id: 11, time: 10, STR: 10, buffs: [JSON.parse(markBundle).buff] }),
    inventoryBundle: JSON.stringify({ weapon: JSON.parse(bowBundle).item, inventory: [] }),
    inventoryItemsJson: JSON.stringify([{
      itemId: bowItemId, className: SPIRIT_BOW_CLASS, quantity: 1, level: 0,
      cursed: false, cursedKnown: false, stackable: false, equipped: true,
      serializedBundle: bowBundle
    }]),
    buffCount: 1, buff_0: markBundle, buffCooldown_0: 1,
    notesBundle: "{}", questStateBundle: "{}",
    ironKeyCount: 0, crystalKeyCount: 0, wornKeyCount: 0, goldenKeyCount: 0
  };
  const levelSnapshot = {
    schemaVersion: 1, depth: 1, width: 32, height: 32, viewDistance: 8, branch: 0,
    entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
    levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
    heroStateJson: JSON.stringify(heroBefore), nativeLevelMetadataBundle: "{}",
    tiles: Array.from({ length: 1024 }, (_, pos) => ({
      pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
      flammable: false, secret: false, avoid: false, water: false,
      discoverable: false, openSpace: false
    })),
    transitions: [], heaps: [], traps: [], blobs: [], plants: [],
    mobs: [targetMob], visitedPositions: [], mappedPositions: []
  };
  const spiritArrow = {
    formatVersion: 1, markBuffId, markBonus: 0.5,
    targetEntityId: ENTITY_ID, bowItemId
  };
  const attackData = {
    targetType: "MOB", targetId: 42, targetEntityId: ENTITY_ID,
    targetPos: 17, attackerPos: 9,
    attackerStateBefore: JSON.stringify(heroBefore),
    attackWeaponMode: "SPIRIT_ARROW", attackWeaponBundle: bowBundle,
    damageMultiplier: 1, damageBonus: 0, accuracyMultiplier: 1,
    engineRanged: true, spiritArrow
  };
  sql.roomMeta.set("levelPublisher", PUBLISHER_ID);
  sql.roomMeta.set("heroState:" + ATTACKER_ID, JSON.stringify(heroBefore));
  sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
  sql.players.set(ATTACKER_ID, {
    player_id: ATTACKER_ID, session_token: "attacker-session",
    pos: 9, hp: 20, ht: 20, state: "ALIVE", deaths: 0, connected: 1
  });
  sql.players.set(PUBLISHER_ID, {
    player_id: PUBLISHER_ID, session_token: "publisher-session",
    pos: 9, hp: 20, ht: 20, state: "ALIVE", deaths: 0, connected: 1
  });
  sql.mobs.set(7, { mob_id: 7, depth: 1, hp: 20, ht: 20, pos: 17 });
  const room = makeRoom(sql);
  const attackerSession = { playerId: ATTACKER_ID, sessionToken: "attacker-session" };
  const publisherSession = { playerId: PUBLISHER_ID, sessionToken: "publisher-session" };
  const senderWs = {
    send: vi.fn(),
    deserializeAttachment: () => attackerSession
  };
  const authorityWs = {
    send: vi.fn(),
    deserializeAttachment: () => publisherSession
  };
  room.state.getWebSockets = () => [authorityWs, senderWs];
  return {
    sql, room, attackerSession, publisherSession, senderWs, authorityWs,
    heroBefore, levelSnapshot, bowBundle, spiritArrow, attackData, targetMobBundle
  };
}


const PVP_DEFENDER_ID = "spirit-arrow-pvp-defender-001";

function makePlayerCombatRollbackFixture() {
  const fixture = makeSpiritArrowForwardFixture();
  const { sql, room, heroBefore } = fixture;
  const defenderBefore: Record<string, any> = { ...heroBefore, pos: 10 };
  const defenderAfter = { ...defenderBefore, hp: 15 };
  const attackerBefore = JSON.stringify(heroBefore);
  const defenderBeforeJson = JSON.stringify(defenderBefore);
  const defenderAfterJson = JSON.stringify(defenderAfter);
  const buffRows = Array.from({ length: Number(defenderBefore.buffCount) }, (_, index) => ({
    serializedBundle: defenderBefore["buff_" + index],
    cooldown: defenderBefore["buffCooldown_" + index]
  }));
  const buffsJson = JSON.stringify(buffRows);
  const requestId = "delegated-player-combat-rollback-001";
  const now = Date.now();
  const originalAttackPayload = {
    action: "ATTACK",
    data: {
      targetType: "PLAYER", targetId: PVP_DEFENDER_ID, attackerPos: 9,
      attackerStateBefore: attackerBefore, attackWeaponMode: "EQUIPPED",
      attackWeaponBundle: fixture.bowBundle, damageMultiplier: 1,
      damageBonus: 0, accuracyMultiplier: 1
    },
    heroStateJson: attackerBefore
  };
  const pending = {
    requestId, requestFingerprint: requestPayloadFingerprint(originalAttackPayload),
    attackerId: ATTACKER_ID, authorityId: PVP_DEFENDER_ID,
    targetType: "PLAYER", targetId: PVP_DEFENDER_ID,
    attackerPos: 9, targetPos: 10, targetLockKey: "PLAYER:" + PVP_DEFENDER_ID,
    depth: 1, createdAt: now,
    attackWeaponMode: "EQUIPPED", attackWeaponBundle: fixture.bowBundle,
    damageMultiplier: 1, damageBonus: 0, accuracyMultiplier: 1,
    attackerStateBefore: attackerBefore, attackerStateAfter: attackerBefore,
    targetHeroStateBefore: defenderBeforeJson
  };
  sql.roomMeta.set("levelPublisher", PVP_DEFENDER_ID);
  sql.roomMeta.set("heroState:" + ATTACKER_ID, attackerBefore);
  sql.roomMeta.set("heroState:" + PVP_DEFENDER_ID, defenderBeforeJson);
  sql.roomMeta.set("pendingCombat:" + requestId, JSON.stringify(pending));
  sql.roomMeta.set("pendingCombatAttacker:" + ATTACKER_ID, requestId);
  sql.roomMeta.set("pendingCombatTarget:PLAYER:" + PVP_DEFENDER_ID, requestId);
  sql.players.set(PVP_DEFENDER_ID, {
    player_id: PVP_DEFENDER_ID, session_token: "pvp-defender-session",
    pos: 10, hp: 20, ht: 20, state: "ALIVE", deaths: 0, connected: 1
  });
  const attackData = {
    combatRequestId: requestId, attackerId: ATTACKER_ID, attackerPos: 9,
    targetType: "PLAYER", targetId: PVP_DEFENDER_ID,
    targetHpBefore: 20, targetHtBefore: 20, targetHp: 15, targetHt: 20, damage: 5,
    targetPos: 10, targetPosAfter: 10,
    targetShieldBefore: 0, targetShieldAfter: 0,
    targetHeroStateBefore: defenderBeforeJson, targetHeroStateJson: defenderAfterJson,
    targetBuffsBefore: buffsJson, targetBuffs: buffsJson,
    engineResult: true, engineHit: true, engineRanged: true,
    attackKind: "RANGED", engineDistance: 1, engineActionCost: 1,
    combatSchemaVersion: 1, combatDepth: 1,
    secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [] }),
    attackWeaponMode: "EQUIPPED", attackWeaponBundle: fixture.bowBundle,
    damageMultiplier: 1, damageBonus: 0, accuracyMultiplier: 1
  };
  room.hasLineOfSight = vi.fn().mockReturnValue(true);
  room.state.getWebSockets = () => [fixture.authorityWs, fixture.senderWs];
  fixture.authorityWs.deserializeAttachment = () => ({
    playerId: PVP_DEFENDER_ID, sessionToken: "pvp-defender-session"
  });
  return { ...fixture, defenderBefore, defenderAfter, defenderBeforeJson, defenderAfterJson,
    attackerBefore, requestId, attackData, pending };
}

function makeLethalPlayerCombatFixture(mode: "DEATHMATCH" | "PVP_ARENA") {
  const fixture = makePlayerCombatRollbackFixture();
  const defenderAfter = { ...fixture.defenderBefore, hp: 0 };
  fixture.defenderAfter = defenderAfter;
  fixture.defenderAfterJson = JSON.stringify(defenderAfter);
  fixture.attackData.targetHp = 0;
  fixture.attackData.damage = Number(fixture.attackData.targetHpBefore);
  fixture.attackData.targetHeroStateJson = fixture.defenderAfterJson;
  fixture.attackData.secondaryMobDeltas = JSON.stringify({ complete: true, deltas: [] });
  fixture.room.gameMode = mode;
  fixture.room.gameStatus = "PLAYING";
  fixture.sql.roomMeta.set("gameMode", mode);
  for (const playerId of [ATTACKER_ID, PVP_DEFENDER_ID]) {
    const row = fixture.sql.players.get(playerId);
    if (!row) throw new Error("Missing competitive test player: " + playerId);
    row.kills = 0;
    row.deaths = 0;
    row.score = 0;
  }
  fixture.room.broadcastWithFOV = vi.fn();
  fixture.room.sendCompetitiveRespawnSnapshot = vi.fn();
  fixture.room.checkMatchEndCondition = vi.fn();
  return fixture;
}

function makeDeathmatchRespawnActionFixture() {
  const fixture = makeSpiritArrowForwardFixture();
  const { sql, room, heroBefore } = fixture;
  const player = sql.players.get(ATTACKER_ID);
  if (!player) throw new Error("Missing Deathmatch respawn fixture player");

  const deadHero = JSON.parse(JSON.stringify(heroBefore));
  deadHero.ankhCount = 0;
  deadHero.blessedAnkhCount = 0;
  deadHero.cooldown = 7;
  deadHero.inventoryBundle = "server-trusted-respawn-inventory";
  deadHero.nativeInventoryTreeVersion = 1;
  deadHero.inventoryItemsJson = '[{"itemId":"server-trusted-item","quantity":1}]';
  deadHero.nativeItemEconomyJson = '[{"itemId":"server-trusted-item","nativeValue":25}]';
  deadHero.quickslotsJson = '[{"slot":0,"itemId":"server-trusted-item"}]';
  deadHero.gold = 50;
  deadHero.alchemyEnergy = 4;
  deadHero.runProgressBundle = "server-trusted-respawn-run-progress";
  deadHero.potionStatusBundle = "server-trusted-potion-knowledge";
  deadHero.scrollStatusBundle = "server-trusted-scroll-knowledge";
  deadHero.notesBundle = "server-trusted-notes";
  deadHero.questStateBundle = "server-trusted-quests";
  deadHero.ironKeyCount = 1;
  deadHero.crystalKeyCount = 2;
  deadHero.wornKeyCount = 3;
  deadHero.goldenKeyCount = 4;
  deadHero.hp = 0;
  const deadCombat = JSON.parse(String(deadHero.combatBundle));
  deadCombat.HP = 0;
  deadHero.combatBundle = JSON.stringify(deadCombat);
  sql.roomMeta.set("heroState:" + ATTACKER_ID, JSON.stringify(deadHero));
  player.hp = 20;
  player.state = "ALIVE";
  room.gameMode = "DEATHMATCH";
  room.gameStatus = "PLAYING";
  sql.roomMeta.set("gameMode", "DEATHMATCH");
  sql.roomMeta.set("gameStatus", "PLAYING");

  const transition = (room as any).recordCompetitiveDeath(ATTACKER_ID, "ALIVE", 20, 0, null);
  if (!transition?.respawnId) throw new Error("Deathmatch transition did not issue a respawn grant");
  player.hp = 0;
  player.state = "RESPAWNING";
  room.currentSequence = 1;
  room.worldTime = 1;
  sql.roomMeta.set("currentSequence", "1");

  const spawnPos = 10;
  const revivedHero = JSON.parse(JSON.stringify(deadHero));
  revivedHero.hp = 20;
  revivedHero.pos = spawnPos;
  // Deliberately forge every durable/non-respawn-owned field; the accepted native
  // respawn may update HP/position/buffs only, never inventory or run progress.
  revivedHero.cooldown = 999;
  revivedHero.inventoryBundle = "client-forged-respawn-inventory";
  revivedHero.nativeInventoryTreeVersion = 999;
  revivedHero.inventoryItemsJson = "client-forged-inventory-index";
  revivedHero.nativeItemEconomyJson = "client-forged-item-economy";
  revivedHero.quickslotsJson = "client-forged-quickslots";
  revivedHero.gold = 999999;
  revivedHero.alchemyEnergy = 999999;
  revivedHero.runProgressBundle = "client-forged-run-progress";
  revivedHero.potionStatusBundle = "client-forged-potion-knowledge";
  revivedHero.scrollStatusBundle = "client-forged-scroll-knowledge";
  revivedHero.notesBundle = "client-forged-notes";
  revivedHero.questStateBundle = "client-forged-quests";
  revivedHero.ironKeyCount = 999;
  revivedHero.crystalKeyCount = 999;
  revivedHero.wornKeyCount = 999;
  revivedHero.goldenKeyCount = 999;
  const revivedCombat = JSON.parse(String(revivedHero.combatBundle));
  revivedCombat.HP = 20;
  revivedCombat.pos = spawnPos;
  revivedHero.combatBundle = JSON.stringify(revivedCombat);
  const targetBuffs = JSON.stringify([{
    serializedBundle: revivedHero.buff_0,
    cooldown: Number(revivedHero.buffCooldown_0)
  }]);
  const reviveData = {
    revivalKind: "DEATHMATCH_RESPAWN",
    respawnId: transition.respawnId,
    combatDepth: 1,
    targetHpBefore: 0, targetHtBefore: 20, targetPosBefore: 9,
    targetHp: 20, targetHt: 20, targetPosAfter: spawnPos,
    targetShieldBefore: 0, targetShieldAfter: 0,
    targetBuffsBefore: targetBuffs, targetBuffs,
    ankhCountBefore: 0, ankhCountAfter: 0,
    blessedAnkhCountBefore: 0, blessedAnkhCountAfter: 0
  };
  const ws = {
    send: vi.fn(),
    deserializeAttachment: () => ({ playerId: ATTACKER_ID, sessionToken: "attacker-session" })
  };
  room.state.getWebSockets = () => [ws];
  room.buildSnapshotMessage = vi.fn(() => JSON.stringify({ messageType: "SNAPSHOT" }));
  room.broadcastWithFOV = vi.fn();
  room.checkMatchEndCondition = vi.fn();
  return { ...fixture, player, transition, deadHero, revivedHero, targetBuffs, reviveData, ws,
    session: { playerId: ATTACKER_ID, sessionToken: "attacker-session" } };
}

function makeSpiritArrowAuthorityResult(fixture: any, requestId: string, overrides: Record<string, any> = {}) {
  return {
    combatRequestId: requestId, attackerId: ATTACKER_ID, attackerPos: 9,
    targetType: "MOB", targetEntityId: ENTITY_ID, targetPos: 17, targetPosAfter: 17,
    targetHpBefore: 20, targetHtBefore: 20, targetHp: 15, targetHt: 20, damage: 5,
    targetShieldBefore: 0, targetShieldAfter: 0, targetBuffsBefore: "[]", targetBuffs: "[]",
    targetMobBundleAfter: nativeMobBundle(15, 17),
    engineResult: true, engineHit: true, engineRanged: true, attackKind: "RANGED",
    engineDistance: 8, engineActionCost: 1, combatSchemaVersion: 1, combatDepth: 1,
    secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [] }),
    attackWeaponMode: "SPIRIT_ARROW", attackWeaponBundle: fixture.bowBundle,
    damageMultiplier: 1, damageBonus: 0, accuracyMultiplier: 1,
    spiritArrow: fixture.spiritArrow, ...overrides
  };
}

function makeRoom(sql: MemoryMatchRoomSql): any {
  // Exercise the real MatchRoom prototype/handler without invoking the production
  // Durable Object constructor or its level-generation/migration side effects.
  const room = Object.create(MatchRoom.prototype) as any;
  room.sql = sql as any;
  const currentPublisher = sql.roomMeta.get("levelPublisher");
  if (currentPublisher) {
    const term = sql.roomMeta.get("levelPublisherTerm") || "1";
    sql.roomMeta.set("levelPublisherTerm", term);
    sql.roomMeta.set("levelPublisherReadyTerm", term);
  }
  room.currentSequence = 0;
  room.currentDepth = 1;
  room.worldTime = 0;
  room.gameMode = "COOP_DUNGEON";
  room.gameStatus = "PLAYING";
  room.state = {
    id: { toString: () => "lifelink-match-test" },
    getWebSockets: () => [],
    storage: { transactionSync: <T>(callback: () => T) => sql.transactionSync(callback) }
  };
  room.broadcastWithFOV = vi.fn();
  room.checkMatchEndCondition = vi.fn();
  return room;
}

function actionMessage(requestId: string, payload: Row): Row {
  return {
    protocolVersion: "1.0.0", messageType: "ACTION", requestId,
    payloadJson: JSON.stringify(payload)
  };
}

function acceptedMessage(ws: any, index: number): Row {
  const message = JSON.parse(String(ws.send.mock.calls[index][0]));
  expect(message.messageType).toBe("ACTION_ACCEPTED");
  return JSON.parse(String(message.payloadJson));
}

describe("MatchRoom lethal Poison LifeLink event pipeline", () => {
  it("rolls back an ACTION when its resulting complete SNAPSHOT exceeds the server byte budget", async () => {
    const fixture = makeNonlethalPoisonFixture();
    const sequenceBefore = fixture.room.currentSequence;
    const worldTimeBefore = fixture.room.worldTime;
    const gameStatusBefore = fixture.room.gameStatus;

    fixture.room.handleActionInTransaction = vi.fn(() => {
      fixture.sql.roomMeta.set("snapshot-size-rollback-probe", "must-not-commit");
      fixture.room.currentSequence++;
      fixture.room.worldTime++;
      fixture.room.gameStatus = "ENDED";
    });
    fixture.room.buildSnapshotMessage = vi.fn(() => {
      throw new Error("SNAPSHOT_TOO_LARGE");
    });

    await expect(fixture.room.handleAction(
      fixture.ws,
      actionMessage("snapshot-too-large-action-001", { action: "MOVE", data: { to: 10 } }),
      fixture.session
    )).rejects.toThrowError("SNAPSHOT_TOO_LARGE");

    expect(fixture.sql.roomMeta.has("snapshot-size-rollback-probe")).toBe(false);
    expect(fixture.room.currentSequence).toBe(sequenceBefore);
    expect(fixture.room.worldTime).toBe(worldTimeBefore);
    expect(fixture.room.gameStatus).toBe(gameStatusBefore);
    expect(fixture.room.buildSnapshotMessage).toHaveBeenCalledTimes(1);
    expect(fixture.ws.send).not.toHaveBeenCalled();
  });

  it("forwards the exact trusted SnipersMark SpiritArrow intent to the level publisher", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    expect(hasCompleteNativeLevelSnapshot(fixture.levelSnapshot)).toBe(true);
    const requestId = "spirit-arrow-authority-request-001";

    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK",
      data: fixture.attackData,
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);
    const forwarded = JSON.parse(String(fixture.authorityWs.send.mock.calls[0][0]));
    expect(forwarded.messageType).toBe("COMBAT_REQUEST");
    expect(forwarded.requestId).toBe(requestId);
    const payload = JSON.parse(String(forwarded.payloadJson));
    expect(payload.attackWeaponMode).toBe("SPIRIT_ARROW");
    expect(payload.attackWeaponBundle).toBe(fixture.bowBundle);
    expect(payload.spiritArrow).toEqual(fixture.spiritArrow);
    expect(payload.targetType).toBe("MOB");
    expect(payload.targetEntityId).toBe(ENTITY_ID);

    const pending = JSON.parse(String(fixture.sql.roomMeta.get("pendingCombat:" + requestId)));
    expect(pending.attackWeaponMode).toBe("SPIRIT_ARROW");
    expect(pending.spiritArrow).toEqual(fixture.spiritArrow);
    expect(pending.attackWeaponBundle).toBe(fixture.bowBundle);
    expect(pending.targetEntityId).toBe(ENTITY_ID);
    expect(pending.authorityId).toBe(PUBLISHER_ID);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 17 });
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.senderWs.send).not.toHaveBeenCalled();
  });

  it.each([
    { mode: "DEATHMATCH", expectedState: "RESPAWNING", hasRespawnGrant: true },
    { mode: "PVP_ARENA", expectedState: "SPECTATOR", hasRespawnGrant: false }
  ])("records lethal Mob retaliation from a delegated SpiritArrow result as one $mode death", async ({ mode, expectedState, hasRespawnGrant }) => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = mode;
    fixture.room.gameStatus = "PLAYING";
    fixture.sql.roomMeta.set("gameMode", mode);
    fixture.sql.roomMeta.set("gameStatus", "PLAYING");
    const attackerRow = fixture.sql.players.get(ATTACKER_ID);
    if (!attackerRow) throw new Error("Missing SpiritArrow attacker fixture row");
    attackerRow.kills = 0;
    attackerRow.deaths = 0;
    attackerRow.score = 0;
    fixture.room.sendCompetitiveRespawnSnapshot = vi.fn();
    fixture.room.checkMatchEndCondition = vi.fn();
    const requestId = "spirit-arrow-" + mode.toLowerCase() + "-mob-retaliation-001";

    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK",
      data: fixture.attackData,
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);
    const attackerAfter = JSON.parse(JSON.stringify(fixture.heroBefore));
    attackerAfter.hp = 0;
    const combatAfter = JSON.parse(String(attackerAfter.combatBundle));
    combatAfter.HP = 0;
    attackerAfter.combatBundle = JSON.stringify(combatAfter);
    const afterMobBundle = nativeMobBundle(15, 17);
    const authorityResult = makeSpiritArrowAuthorityResult(fixture, requestId, {
      targetMobBundleAfter: afterMobBundle
    });
    const resultMessage = JSON.stringify(actionMessage(requestId, {
      action: "SYNC_MOB_STATE",
      data: authorityResult,
      heroStateJson: JSON.stringify(attackerAfter)
    }));

    await fixture.room.webSocketMessage(fixture.authorityWs, resultMessage);

    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({
      hp: 0, ht: 20, pos: 9, state: expectedState, deaths: 1, kills: 0, score: 0
    });
    if (hasRespawnGrant) {
      expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toEqual(expect.any(String));
      expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledTimes(1);
      expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledWith(ATTACKER_ID);
    } else {
      expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toBeNull();
      expect(fixture.room.sendCompetitiveRespawnSnapshot).not.toHaveBeenCalled();
    }
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 15, ht: 20, pos: 17 });
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({
      sequence: 1, sender_id: PUBLISHER_ID, event_type: "PLAYER_ATTACKED"
    });
    expect(fixture.sql.processedActions.get(requestId)).toMatchObject({
      player_id: ATTACKER_ID, sequence: 1
    });

    await fixture.room.webSocketMessage(fixture.authorityWs, resultMessage);
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({
      hp: 0, state: expectedState, deaths: 1, kills: 0, score: 0
    });
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledTimes(hasRespawnGrant ? 1 : 0);
  });

  it.each([
    { mode: "DEATHMATCH", expectedState: "RESPAWNING", hasRespawnGrant: true },
    { mode: "PVP_ARENA", expectedState: "SPECTATOR", hasRespawnGrant: false }
  ])("records a lethal publisher-authoritative Mob-to-player hit as one $mode death", async ({ mode, expectedState, hasRespawnGrant }) => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = mode;
    fixture.room.gameStatus = "PLAYING";
    fixture.sql.roomMeta.set("gameMode", mode);
    fixture.sql.roomMeta.set("gameStatus", "PLAYING");
    const playerRow = fixture.sql.players.get(ATTACKER_ID);
    if (!playerRow) throw new Error("Missing Mob damage target fixture row");
    playerRow.kills = 0;
    playerRow.deaths = 0;
    playerRow.score = 0;
    fixture.room.hasLineOfSight = vi.fn(() => true);
    fixture.room.sendCompetitiveRespawnSnapshot = vi.fn();
    fixture.room.checkMatchEndCondition = vi.fn();
    fixture.room.broadcastWithFOV = vi.fn();

    const deadHero = JSON.parse(JSON.stringify(fixture.heroBefore));
    deadHero.hp = 0;
    const deadCombat = JSON.parse(String(deadHero.combatBundle));
    deadCombat.HP = 0;
    deadHero.combatBundle = JSON.stringify(deadCombat);
    const targetBuffs = JSON.stringify([{
      serializedBundle: fixture.heroBefore.buff_0,
      cooldown: fixture.heroBefore.buffCooldown_0
    }]);
    const requestId = mode.toLowerCase() + "-mob-player-lethal-001";
    const data = {
      sourceType: "MOB", targetType: "PLAYER", targetPlayerId: ATTACKER_ID,
      sourceEntityId: ENTITY_ID, sourcePos: 17, sourceAttackKind: "RANGED", sourceActionCost: 1,
      combatSchemaVersion: 1, combatDepth: 1, engineHit: true, engineDamageResult: true,
      targetHpBefore: 20, targetHtBefore: 20, targetHp: 0, targetHt: 20, damage: 20, effectiveDamage: 20,
      targetPosBefore: 9, targetPosAfter: 9, targetShieldBefore: 0, targetShieldAfter: 0,
      targetBuffsBefore: targetBuffs, targetBuffs,
      sourceMobHpBefore: 20, sourceMobHtBefore: 20, sourceMobHpAfter: 20, sourceMobHtAfter: 20,
      sourceMobShieldBefore: 0, sourceMobShieldAfter: 0,
      sourceMobPosBefore: 17, sourceMobPosAfter: 17, sourceMobDamage: 0,
      sourceMobBuffsBefore: "[]", sourceMobBuffs: "[]",
      sourceMobBundleAfter: fixture.targetMobBundle
    };
    const message = JSON.stringify(actionMessage(requestId, {
      action: "SYNC_HERO_STATE", data, heroStateJson: JSON.stringify(deadHero)
    }));

    await fixture.room.webSocketMessage(fixture.authorityWs, message);

    expect(playerRow).toMatchObject({ hp: 0, ht: 20, pos: 9, state: expectedState, deaths: 1, kills: 0, score: 0 });
    if (hasRespawnGrant) {
      expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toEqual(expect.any(String));
      expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledTimes(1);
      expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledWith(ATTACKER_ID);
    } else {
      expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toBeNull();
      expect(fixture.room.sendCompetitiveRespawnSnapshot).not.toHaveBeenCalled();
    }
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 17 });
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({ sequence: 1, sender_id: PUBLISHER_ID, event_type: "PLAYER_DAMAGED" });
    expect(fixture.sql.processedActions.has(requestId)).toBe(true);
    expect(fixture.sql.unexpectedQueries).toEqual([]);

    await fixture.room.webSocketMessage(fixture.authorityWs, message);
    expect(playerRow).toMatchObject({ hp: 0, state: expectedState, deaths: 1, kills: 0, score: 0 });
    expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID) != null).toBe(hasRespawnGrant);
    expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledTimes(hasRespawnGrant ? 1 : 0);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.sql.unexpectedQueries).toEqual([]);
  });

  it.each([
    { mode: "DEATHMATCH", expectedState: "RESPAWNING", hasRespawnGrant: true },
    { mode: "PVP_ARENA", expectedState: "SPECTATOR", hasRespawnGrant: false }
  ])("records lethal Mob retaliation for a direct native Level Publisher attack in $mode", ({ mode, expectedState, hasRespawnGrant }) => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = mode;
    fixture.room.gameStatus = "PLAYING";
    fixture.sql.roomMeta.set("gameMode", mode);
    fixture.sql.roomMeta.set("gameStatus", "PLAYING");
    const publisherRow = fixture.sql.players.get(PUBLISHER_ID);
    if (!publisherRow) throw new Error("Missing direct Mob attacker row");
    publisherRow.kills = 0;
    publisherRow.deaths = 0;
    publisherRow.score = 0;

    const publisherBefore = JSON.parse(JSON.stringify(fixture.heroBefore));
    publisherBefore.pos = 9;
    const publisherCombatBefore = JSON.parse(String(publisherBefore.combatBundle));
    publisherCombatBefore.id = 21;
    publisherBefore.combatBundle = JSON.stringify(publisherCombatBefore);
    fixture.sql.roomMeta.set("heroState:" + PUBLISHER_ID, JSON.stringify(publisherBefore));

    const publisherAfter = JSON.parse(JSON.stringify(publisherBefore));
    publisherAfter.hp = 0;
    const publisherCombatAfter = JSON.parse(String(publisherAfter.combatBundle));
    publisherCombatAfter.HP = 0;
    publisherAfter.combatBundle = JSON.stringify(publisherCombatAfter);

    const requestId = mode.toLowerCase() + "-direct-publisher-mob-retaliation-001";
    const data = {
      ...fixture.attackData,
      targetType: "MOB", targetId: 42, targetEntityId: ENTITY_ID,
      targetPos: 17, targetPosAfter: 17,
      attackerId: PUBLISHER_ID, attackerPos: 9,
      attackerStateBefore: JSON.stringify(publisherBefore),
      attackWeaponMode: "EQUIPPED", attackWeaponBundle: fixture.bowBundle,
      spiritArrow: undefined,
      targetHpBefore: 20, targetHtBefore: 20, targetHp: 15, targetHt: 20, damage: 5,
      targetShieldBefore: 0, targetShieldAfter: 0,
      targetBuffsBefore: "[]", targetBuffs: "[]",
      targetMobBundleAfter: nativeMobBundle(15, 17),
      engineResult: true, engineHit: true, engineRanged: true,
      attackKind: "RANGED", engineDistance: 8, engineActionCost: 1,
      combatSchemaVersion: 1, combatDepth: 1,
      secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [] })
    };

    (fixture.room as any).handleActionInTransaction(
      fixture.authorityWs,
      actionMessage(requestId, { action: "ATTACK", data, heroStateJson: JSON.stringify(publisherAfter) }),
      fixture.publisherSession
    );

    fixture.room.checkMatchEndCondition = vi.fn();
    const acceptedDirectAttack = fixture.authorityWs.send.mock.calls
      .map((call: any[]) => JSON.parse(String(call[0])))
      .find((message: any) => message.messageType === "ACTION_ACCEPTED" && message.requestId === requestId);
    expect(acceptedDirectAttack, "direct Level Publisher Mob attack must be accepted").toBeDefined();
    expect(publisherRow).toMatchObject({ hp: 0, ht: 20, state: expectedState, deaths: 1, kills: 0, score: 0 });
    const respawnId = (fixture.room as any).readPendingDeathmatchRespawn(PUBLISHER_ID);
    expect(respawnId != null).toBe(hasRespawnGrant);
    if (hasRespawnGrant) expect(respawnId).toEqual(expect.any(String));
    const publisherSnapshots = fixture.authorityWs.send.mock.calls
      .map((call: any[]) => JSON.parse(String(call[0])))
      .filter((message: any) => message.messageType === "SNAPSHOT")
      .map((message: any) => JSON.parse(String(message.payloadJson)));
    const attackerSnapshots = fixture.senderWs.send.mock.calls
      .map((call: any[]) => JSON.parse(String(call[0])))
      .filter((message: any) => message.messageType === "SNAPSHOT")
      .map((message: any) => JSON.parse(String(message.payloadJson)));
    if (hasRespawnGrant) {
      expect(publisherSnapshots.some((snapshot: any) => snapshot.ownRespawnId === respawnId)).toBe(true);
      expect(attackerSnapshots.every((snapshot: any) => snapshot.ownRespawnId == null)).toBe(true);
    } else {
      expect(publisherSnapshots.every((snapshot: any) => snapshot.ownRespawnId == null)).toBe(true);
      expect(attackerSnapshots.every((snapshot: any) => snapshot.ownRespawnId == null)).toBe(true);
    }
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 15, ht: 20, pos: 17 });
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({
      sequence: 1, sender_id: PUBLISHER_ID, event_type: "PLAYER_ATTACKED"
    });
    expect(fixture.sql.processedActions.get(requestId)).toMatchObject({
      player_id: PUBLISHER_ID, sequence: 1
    });
    expect(fixture.room.currentSequence).toBe(1);

    (fixture.room as any).handleActionInTransaction(
      fixture.authorityWs,
      actionMessage(requestId, { action: "ATTACK", data, heroStateJson: JSON.stringify(publisherAfter) }),
      fixture.publisherSession
    );
    expect(publisherRow).toMatchObject({ hp: 0, state: expectedState, deaths: 1, kills: 0, score: 0 });
    expect((fixture.room as any).readPendingDeathmatchRespawn(PUBLISHER_ID) != null).toBe(hasRespawnGrant);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
  });

  it("binds simultaneous Level Publisher combat tickets to their own attacker and Mob", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const secondAttackerId = "spirit-arrow-attacker-002";
    const secondEntityId = "stable-linked-mob-0002";
    const firstRequestId = "spirit-arrow-cross-ticket-first-001";
    const secondRequestId = "spirit-arrow-cross-ticket-second-001";

    const secondHero = JSON.parse(JSON.stringify(fixture.heroBefore));
    secondHero.pos = 41;
    const secondMark = JSON.parse(String(secondHero.buff_0));
    secondMark.buff.id = 78;
    secondMark.buff.server_entity_id = secondEntityId;
    secondHero.buff_0 = JSON.stringify(secondMark);
    const secondCombat = JSON.parse(String(secondHero.combatBundle));
    secondCombat.buffs[0].id = 78;
    secondCombat.buffs[0].server_entity_id = secondEntityId;
    secondHero.combatBundle = JSON.stringify(secondCombat);

    const secondBowBundle = JSON.stringify({ item: {
      __className: SPIRIT_BOW_CLASS, multiplayer_item_id: "stable-spirit-bow-002", augment: "DAMAGE"
    }});
    const secondInventory = JSON.parse(String(secondHero.inventoryBundle));
    secondInventory.weapon = JSON.parse(secondBowBundle).item;
    secondHero.inventoryBundle = JSON.stringify(secondInventory);
    const secondInventoryItems = JSON.parse(String(secondHero.inventoryItemsJson));
    secondInventoryItems[0].itemId = "stable-spirit-bow-002";
    secondInventoryItems[0].serializedBundle = secondBowBundle;
    secondHero.inventoryItemsJson = JSON.stringify(secondInventoryItems);

    const secondSpiritArrow = {
      formatVersion: 1, markBuffId: 78, markBonus: 0.5,
      targetEntityId: secondEntityId, bowItemId: "stable-spirit-bow-002"
    };
    const secondAttackData = {
      ...fixture.attackData,
      targetId: 43,
      targetEntityId: secondEntityId,
      targetPos: 49,
      attackerPos: 41,
      attackerStateBefore: JSON.stringify(secondHero),
      attackWeaponBundle: secondBowBundle,
      spiritArrow: secondSpiritArrow
    };

    const secondMob = {
      ...fixture.levelSnapshot.mobs[0],
      mobId: 8,
      entityId: secondEntityId,
      pos: 49,
      serializedBundle: nativeMobBundle(20, 49)
    };
    fixture.levelSnapshot.mobs.push(secondMob);
    fixture.sql.roomMeta.set("levelSnapshot:1", JSON.stringify(fixture.levelSnapshot));
    fixture.sql.roomMeta.set("heroState:" + secondAttackerId, JSON.stringify(secondHero));
    fixture.sql.players.set(secondAttackerId, {
      player_id: secondAttackerId, session_token: "attacker-session-002",
      pos: 41, hp: 20, ht: 20, state: "ALIVE", deaths: 0, connected: 1
    });
    fixture.sql.mobs.set(8, { mob_id: 8, depth: 1, hp: 20, ht: 20, pos: 49 });

    const secondAttackerSession = { playerId: secondAttackerId, sessionToken: "attacker-session-002" };
    const secondSenderWs = {
      send: vi.fn(),
      deserializeAttachment: () => secondAttackerSession
    };
    fixture.room.state.getWebSockets = () => [fixture.authorityWs, fixture.senderWs, secondSenderWs];

    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(firstRequestId, {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    await fixture.room.webSocketMessage(secondSenderWs, JSON.stringify(actionMessage(secondRequestId, {
      action: "ATTACK", data: secondAttackData, heroStateJson: JSON.stringify(secondHero)
    })));

    const forwarded = fixture.authorityWs.send.mock.calls
      .map((call: any[]) => JSON.parse(String(call[0])))
      .filter((message: any) => message.messageType === "COMBAT_REQUEST");
    expect(forwarded.map((message: any) => message.requestId)).toEqual([firstRequestId, secondRequestId]);

    const firstPending = JSON.parse(String(fixture.sql.roomMeta.get("pendingCombat:" + firstRequestId)));
    const secondPending = JSON.parse(String(fixture.sql.roomMeta.get("pendingCombat:" + secondRequestId)));
    expect(firstPending).toMatchObject({
      requestId: firstRequestId, attackerId: ATTACKER_ID, authorityId: PUBLISHER_ID,
      targetType: "MOB", targetEntityId: ENTITY_ID, targetPos: 17
    });
    expect(secondPending).toMatchObject({
      requestId: secondRequestId, attackerId: secondAttackerId, authorityId: PUBLISHER_ID,
      targetType: "MOB", targetEntityId: secondEntityId, targetPos: 49
    });

    const firstMobBefore = { ...fixture.sql.mobs.get(7) };
    const secondMobBefore = { ...fixture.sql.mobs.get(8) };
    const firstAttackerBefore = { ...fixture.sql.players.get(ATTACKER_ID) };
    const secondAttackerBefore = { ...fixture.sql.players.get(secondAttackerId) };
    const crossTicketResult = makeSpiritArrowAuthorityResult(fixture, secondRequestId);

    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(secondRequestId, {
      action: "SYNC_MOB_STATE",
      data: crossTicketResult,
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    const crossTicketResponse = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(crossTicketResponse.messageType).toBe("ERROR");
    expect(JSON.parse(String(crossTicketResponse.payloadJson)).error).toBe("INVALID_ACTION");
    expect(fixture.sql.mobs.get(7)).toEqual(firstMobBefore);
    expect(fixture.sql.mobs.get(8)).toEqual(secondMobBefore);
    expect(fixture.sql.players.get(ATTACKER_ID)).toEqual(firstAttackerBefore);
    expect(fixture.sql.players.get(secondAttackerId)).toEqual(secondAttackerBefore);
    expect(fixture.sql.processedActions.has(secondRequestId)).toBe(false);
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
    // The rejected B completion cancels/notifies only B; A's independent ticket and locks remain live.
    expect(fixture.sql.roomMeta.has("pendingCombat:" + firstRequestId)).toBe(true);
    expect(fixture.sql.roomMeta.has("pendingCombat:" + secondRequestId)).toBe(false);
    expect(fixture.sql.roomMeta.get("pendingCombatAttacker:" + ATTACKER_ID)).toBe(firstRequestId);
    expect(fixture.sql.roomMeta.has("pendingCombatAttacker:" + secondAttackerId)).toBe(false);
    expect(fixture.sql.roomMeta.get("pendingCombatTarget:MOB:" + ENTITY_ID)).toBe(firstRequestId);
    expect(fixture.sql.roomMeta.has("pendingCombatTarget:MOB:" + secondEntityId)).toBe(false);
    expect(secondSenderWs.send).toHaveBeenCalledTimes(1);
    const secondAttackerError = JSON.parse(String(secondSenderWs.send.mock.calls[0][0]));
    expect(secondAttackerError.messageType).toBe("ERROR");
    expect(secondAttackerError.requestId).toBe(secondRequestId);

    const firstResult = makeSpiritArrowAuthorityResult(fixture, firstRequestId, {
      targetMobBundleAfter: nativeMobBundle(15, 17)
    });
    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(firstRequestId, {
      action: "SYNC_MOB_STATE", data: firstResult, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    const accepted = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(accepted.messageType).toBe("ACTION_ACCEPTED");
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 15, ht: 20, pos: 17 });
    expect(fixture.sql.mobs.get(8)).toEqual(secondMobBefore);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.room.worldTime).toBe(1);
  });
  it("commits the publisher's native SpiritArrow result and returns its sequenced event to the requester", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    // Use the real inherited FOV broadcaster so the accepted event is delivered to the
    // requester socket while the publisher socket is excluded as the sender.
    delete fixture.room.broadcastWithFOV;
    const requestId = "spirit-arrow-authority-roundtrip-001";

    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK",
      data: fixture.attackData,
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);
    const forwarded = JSON.parse(String(fixture.authorityWs.send.mock.calls[0][0]));
    expect(forwarded.messageType).toBe("COMBAT_REQUEST");
    expect(forwarded.requestId).toBe(requestId);

    const afterMobBundle = nativeMobBundle(15, 17);
    const authorityResult = makeSpiritArrowAuthorityResult(fixture, requestId, {
      targetMobBundleAfter: afterMobBundle
    });

    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_MOB_STATE",
      data: authorityResult,
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    // The publisher receives its own correlated ACTION_ACCEPTED; the requester receives only
    // the sequenced result event. It must not receive a second copy of the publisher's request.
    const publisherMessages = fixture.authorityWs.send.mock.calls
      .map(call => JSON.parse(String(call[0])) as { messageType: string; requestId?: string; sequence?: number; payloadJson?: string });
    expect(publisherMessages.map(message => message.messageType)).toEqual(["COMBAT_REQUEST", "ACTION_ACCEPTED"]);
    const publisherAck = publisherMessages[1];
    expect(publisherAck.messageType, "Publisher authority result rejected: " + String(publisherAck.payloadJson || "")).toBe("ACTION_ACCEPTED");
    expect(publisherAck.requestId).toBe(requestId);
    expect(publisherAck.sequence).toBe(1);

    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const eventMessage = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(eventMessage.messageType).toBe("EVENT_BATCH");
    expect(eventMessage.sequence).toBe(1);
    const events = JSON.parse(String(eventMessage.payloadJson));
    expect(events).toHaveLength(1);
    expect(events[0].eventType).toBe("PLAYER_ATTACKED");
    expect(events[0].sequence).toBe(1);
    expect(events[0].action).toMatchObject({
      combatRequestId: requestId,
      attackerId: ATTACKER_ID,
      targetId: ENTITY_ID,
      targetType: "MOB",
      targetPos: 17,
      targetHpBefore: 20,
      targetHp: 15,
      targetHt: 20,
      damage: 5,
      attackKind: "RANGED",
      engineResolved: true
    });
    expect(events[0].action.attackerStateJson).toBeTruthy();

    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 15, ht: 20, pos: 17 });
    const savedLevel = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs).toHaveLength(1);
    expect(savedLevel.mobs[0]).toMatchObject({
      mobId: 7, entityId: ENTITY_ID, hp: 15, ht: 20, pos: 17, serializedBundle: afterMobBundle
    });
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombatAttacker:" + ATTACKER_ID)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombatTarget:MOB:" + ENTITY_ID)).toBe(false);
    expect(fixture.sql.processedActions.get(requestId)).toMatchObject({
      player_id: ATTACKER_ID, sequence: 1
    });
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({
      sequence: 1, sender_id: PUBLISHER_ID, event_type: "PLAYER_ATTACKED"
    });
    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.room.worldTime).toBe(1);
  });





  it("accepts only lossless publisher rebase snapshots with stable Mob and Hero Actor identities", () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { levelSnapshot, heroBefore } = fixture;
    const ownHero = JSON.parse(JSON.stringify(heroBefore));
    ownHero.combatBundle = JSON.stringify({ id: 11, time: 10, STR: 10, buffs: [] });
    ownHero.buffCount = 0;
    delete ownHero.buff_0;
    delete ownHero.buffCooldown_0;
    const ownJson = JSON.stringify(ownHero);
    const connected = [{ playerId: ATTACKER_ID, heroStateJson: ownJson }];
    const rebase = JSON.parse(JSON.stringify(levelSnapshot));
    rebase.heroStateJson = ownJson;
    rebase.nativeRemoteHeroActorIds = [];
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, ownJson, connected)).toBe(true);

    const changedMobActor = JSON.parse(JSON.stringify(rebase));
    changedMobActor.mobs[0].mobId += 100;
    expect(isValidNativePublisherRebase(levelSnapshot, changedMobActor, ATTACKER_ID, ownJson, connected)).toBe(false);

    const changedTerrain = JSON.parse(JSON.stringify(rebase));
    changedTerrain.tiles[20].terrain = 4;
    expect(isValidNativePublisherRebase(levelSnapshot, changedTerrain, ATTACKER_ID, ownJson, connected)).toBe(false);

    const changedHero = JSON.parse(JSON.stringify(ownHero));
    changedHero.hp--;
    expect(isValidNativePublisherRebase(levelSnapshot, {
      ...rebase, heroStateJson: JSON.stringify(changedHero)
    }, ATTACKER_ID, ownJson, connected)).toBe(false);
  });

  it("requires the exact Actor IDs of every connected RemoteHero", () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { levelSnapshot, heroBefore } = fixture;
    const ownHero = JSON.parse(JSON.stringify(heroBefore));
    ownHero.combatBundle = JSON.stringify({ id: 11, time: 10, STR: 10, buffs: [] });
    ownHero.buffCount = 0;
    delete ownHero.buff_0;
    delete ownHero.buffCooldown_0;
    const remoteHero = JSON.parse(JSON.stringify(ownHero));
    remoteHero.combatBundle = JSON.stringify({ id: 21, time: 10, STR: 10, buffs: [] });
    remoteHero.buffCount = 1;
    remoteHero.buff_0 = JSON.stringify({ buff: {
      __className: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison", id: 88, time: 10
    }});
    remoteHero.buffCooldown_0 = 1;
    const ownJson = JSON.stringify(ownHero), remoteJson = JSON.stringify(remoteHero);
    const rebase = JSON.parse(JSON.stringify(levelSnapshot));
    rebase.heroStateJson = ownJson;
    rebase.nativeRemoteHeroActorIds = [21, 88];
    const connected = [
      { playerId: ATTACKER_ID, heroStateJson: ownJson },
      { playerId: "remote-player-identity-002", heroStateJson: remoteJson }
    ];
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, ownJson, connected)).toBe(true);
    rebase.nativeRemoteHeroActorIds = [21];
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, ownJson, connected)).toBe(false);

    // A connected player that has not created a Hero yet gets one fresh RemoteHero Actor,
    // but no persisted Buff IDs. Rebase admits exactly one such extra ID, not an arbitrary set.
    rebase.nativeRemoteHeroActorIds = [21, 88, 99];
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, ownJson, connected, 1)).toBe(true);
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, ownJson, connected, 0)).toBe(false);
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, ownJson, connected, 2)).toBe(false);

    // RemoteHero LifeLink.object belongs to another device. This fixture deliberately
    // collides it with the publisher's Mob Actor ID (7); numeric equality is not identity.
    const remoteLinkedHero = JSON.parse(JSON.stringify(remoteHero));
    remoteLinkedHero.buffCount = 2;
    remoteLinkedHero.buff_1 = JSON.stringify({ buff: {
      __className: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink", id: 89, time: 10, object: 7
    }});
    remoteLinkedHero.buffCooldown_1 = 1;
    const linkedRemoteJson = JSON.stringify(remoteLinkedHero);
    const linkedRemoteSet = [
      { playerId: ATTACKER_ID, heroStateJson: ownJson },
      { playerId: "remote-player-identity-002", heroStateJson: linkedRemoteJson }
    ];
    rebase.nativeRemoteHeroActorIds = [21, 88, 89];
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, ownJson, linkedRemoteSet)).toBe(false);
  });



  it("rebinds publisher SnipersMark only when its local Actor and stable Mob identity agree", () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { levelSnapshot, heroBefore } = fixture;
    const markedHero = JSON.parse(JSON.stringify(heroBefore));
    markedHero.combatBundle = JSON.stringify({ id: 11, time: 10, STR: 10, buffs: [] });
    markedHero.buffCount = 1;
    markedHero.buff_0 = JSON.stringify({ buff: {
      __className: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SnipersMark",
      id: 51, time: 10, object: 7, bonus: 0.5, server_entity_id: ENTITY_ID
    }});
    markedHero.buffCooldown_0 = 1;
    const markedJson = JSON.stringify(markedHero);
    const connected = [{ playerId: ATTACKER_ID, heroStateJson: markedJson }];
    const rebase = JSON.parse(JSON.stringify(levelSnapshot));
    rebase.heroStateJson = markedJson;
    rebase.nativeRemoteHeroActorIds = [];
    expect(isValidNativePublisherRebase(levelSnapshot, rebase, ATTACKER_ID, markedJson, connected)).toBe(true);

    const forgedEntity = JSON.parse(JSON.stringify(markedHero));
    const forgedBundle = JSON.parse(String(forgedEntity.buff_0));
    forgedBundle.buff.server_entity_id = "another-linked-mob-009";
    forgedEntity.buff_0 = JSON.stringify(forgedBundle);
    const forgedEntityJson = JSON.stringify(forgedEntity);
    expect(isValidNativePublisherRebase(levelSnapshot, {
      ...rebase, heroStateJson: forgedEntityJson
    }, ATTACKER_ID, forgedEntityJson, [{ playerId: ATTACKER_ID, heroStateJson: forgedEntityJson }])).toBe(false);

    const forgedActor = JSON.parse(JSON.stringify(markedHero));
    const forgedActorBundle = JSON.parse(String(forgedActor.buff_0));
    forgedActorBundle.buff.object = 8;
    forgedActor.buff_0 = JSON.stringify(forgedActorBundle);
    const forgedActorJson = JSON.stringify(forgedActor);
    expect(isValidNativePublisherRebase(levelSnapshot, {
      ...rebase, heroStateJson: forgedActorJson
    }, ATTACKER_ID, forgedActorJson, [{ playerId: ATTACKER_ID, heroStateJson: forgedActorJson }])).toBe(false);

    const missingStableId = JSON.parse(JSON.stringify(markedHero));
    const missingBundle = JSON.parse(String(missingStableId.buff_0));
    delete missingBundle.buff.server_entity_id;
    missingStableId.buff_0 = JSON.stringify(missingBundle);
    const missingJson = JSON.stringify(missingStableId);
    expect(isValidNativePublisherRebase(levelSnapshot, {
      ...rebase, heroStateJson: missingJson
    }, ATTACKER_ID, missingJson, [{ playerId: ATTACKER_ID, heroStateJson: missingJson }])).toBe(false);

    // A RemoteHero's object ID belongs to the remote device and cannot be resolved locally.
    const remoteJson = JSON.stringify({ ...markedHero, combatBundle: JSON.stringify({ id: 21, time: 10, STR: 10, buffs: [] }) });
    const remoteRebase = JSON.parse(JSON.stringify(rebase));
    remoteRebase.nativeRemoteHeroActorIds = [21, 51];
    expect(isValidNativePublisherRebase(levelSnapshot, remoteRebase, ATTACKER_ID, markedJson, [
      { playerId: ATTACKER_ID, heroStateJson: markedJson },
      { playerId: "remote-player-identity-002", heroStateJson: remoteJson }
    ])).toBe(false);
  });

  it("derives READY and gameplay recovery states only from authoritative Co-op proofs", () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, levelSnapshot } = fixture;
    room.matchSeed = levelSnapshot.seed;
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "LOBBY";
    room.getCurrentLevelSnapshot = vi.fn(() => levelSnapshot);
    for (const playerId of [ATTACKER_ID, PUBLISHER_ID]) {
      const player = sql.players.get(playerId)!;
      player.class_name = "WARRIOR";
      player.ready = 1;
      sql.roomMeta.set("roomMember:" + playerId, JSON.stringify({ joinedAt: playerId === ATTACKER_ID ? 1 : 2 }));
      sql.roomMeta.set("roomReady:" + playerId, JSON.stringify({
        ready: true, seed: levelSnapshot.seed, sequence: room.currentSequence
      }));
    }
    for (const [key,value] of [
      ["roomLifecycleVersion", "1"], ["roomLifecycleState", "LOBBY"],
      ["gameMode", "COOP_DUNGEON"], ["roomCapacity", "4"],
      ["roomCreated", "1"], ["roomOwnerId", ATTACKER_ID],
      ["levelPublisher", PUBLISHER_ID], ["levelPublisherTerm", "3"],
      ["levelPublisherReadyTerm", "3"]
    ]) sql.roomMeta.set(key, value);

    expect((room as any).roomStatePayload("test-ready").roomStatus).toBe("READY");
    expect((room as any).isLevelPublisherReady()).toBe(true);
    room.gameStatus = "PLAYING";
    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    const publisherPlayer = sql.players.get(PUBLISHER_ID)!;
    publisherPlayer.state = "DEAD";
    expect((room as any).isLevelPublisherReady()).toBe(false);
    expect((room as any).roomStatePayload("dead-publisher").roomStatus).toBe("SUSPENDED");
    publisherPlayer.state = "ALIVE";
    publisherPlayer.connected = 0;
    expect((room as any).isLevelPublisherReady()).toBe(false);
    expect((room as any).roomStatePayload("disconnected-publisher").roomStatus).toBe("SUSPENDED");
    publisherPlayer.connected = 1;
    room.gameStatus = "LOBBY";
    sql.roomMeta.set("roomLifecycleState", "LOBBY");

    // A matching publisher term is not enough when the stored publisher is no longer a room member.
    sql.roomMeta.set("levelPublisher", "removed-room-member");
    const missingPublisherState = (room as any).roomStatePayload("publisher-not-a-member");
    expect(missingPublisherState.roomStatus).toBe("LOBBY");
    expect(missingPublisherState.allReady).toBe(true);
    sql.roomMeta.set("levelPublisher", PUBLISHER_ID);

    sql.roomMeta.set("roomReady:" + PUBLISHER_ID, JSON.stringify({
      ready: true, seed: levelSnapshot.seed, sequence: room.currentSequence - 1
    }));
    const staleReadyState = (room as any).roomStatePayload("stale-ready-proof");
    expect(staleReadyState.roomStatus).toBe("LOBBY");
    expect(staleReadyState.allReady).toBe(false);
    expect(staleReadyState.members.find((member: any) => member.playerId === PUBLISHER_ID).ready).toBe(false);
    sql.roomMeta.set("roomReady:" + PUBLISHER_ID, JSON.stringify({
      ready: true, seed: levelSnapshot.seed, sequence: room.currentSequence
    }));

    room.gameStatus = "PLAYING";
    sql.roomMeta.set("roomLifecycleState", "RECOVERING");
    sql.roomMeta.delete("levelPublisherReadyTerm");
    expect((room as any).roomStatePayload("publisher-recovering").roomStatus).toBe("RECOVERING");

    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    expect((room as any).roomStatePayload("publisher-not-ready").roomStatus).toBe("RECOVERING");
    sql.roomMeta.delete("levelPublisher");
    expect((room as any).roomStatePayload("publisher-missing").roomStatus).toBe("SUSPENDED");

    sql.roomMeta.set("levelPublisher", PUBLISHER_ID);
    sql.roomMeta.set("levelPublisherReadyTerm", "3");
    expect((room as any).roomStatePayload("publisher-restored").roomStatus).toBe("PLAYING");
  });

  it("blocks native actions until the active publisher generation has committed its rebase", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.sql.roomMeta.set("levelPublisherTerm", "9");
    fixture.sql.roomMeta.set("levelPublisherReadyTerm", "8");

    await fixture.room.handleActionInTransaction(
      fixture.senderWs,
      actionMessage("publisher-rebase-gate-action-001", { action: "WAIT", data: {} }),
      fixture.attackerSession
    );

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(response.requestId).toBe("publisher-rebase-gate-action-001");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("PUBLISHER_REBASE_REQUIRED");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.size).toBe(0);
    expect(fixture.room.currentSequence).toBe(0);
  });

  it("rejects a stale publisher rebase generation without opening the action gate", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.sql.roomMeta.set("levelPublisherTerm", "9");
    fixture.sql.roomMeta.set("levelPublisherReadyTerm", "8");
    const staleRebase = {
      publisherRebase: true,
      publisherRebaseTerm: 8,
      depth: 1
    };

    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify({
      protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: "publisher-rebase-stale-001",
      payloadJson: JSON.stringify(staleRebase)
    }));

    const response = JSON.parse(String(fixture.authorityWs.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("INVALID_PUBLISHER_REBASE_GENERATION");
    expect(fixture.sql.roomMeta.get("levelPublisherReadyTerm")).toBe("8");
  });

  it("hands Level Publisher authority to a connected living player and cancels its pending combat", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const oldPublisher = "publisher-z-old-001";
    const nextPublisher = "publisher-a-next-001";
    const attackerId = "publisher-y-attacker-001";
    const requestId = "publisher-handoff-pending-combat-001";
    const heroJson = JSON.stringify(heroBefore);

    sql.roomMeta.set("levelPublisher", oldPublisher);
    sql.roomMeta.set("levelPublisherTerm", "4");
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    sql.roomMeta.set("gameMode", "COOP_DUNGEON");
    for (const playerId of [oldPublisher, nextPublisher, attackerId]) {
      sql.roomMeta.set("roomMember:" + playerId, JSON.stringify({ joinedAt: 1 }));
      sql.roomMeta.set("heroState:" + playerId, heroJson);
      sql.players.set(playerId, {
        player_id: playerId, session_token: playerId === oldPublisher ? "old-publisher-token"
          : playerId === nextPublisher ? "next-publisher-token" : "attacker-token",
        pos: 9, hp: 20, ht: 20, state: "ALIVE", connected: 1
      });
    }
    sql.roomMeta.set("pendingCombat:" + requestId, JSON.stringify({
      requestId, attackerId, authorityId: oldPublisher, targetType: "MOB",
      targetLockKey: "MOB:" + ENTITY_ID, createdAt: Date.now()
    }));
    sql.roomMeta.set("pendingCombatAttacker:" + attackerId, requestId);
    sql.roomMeta.set("pendingCombatTarget:MOB:" + ENTITY_ID, requestId);
    sql.roomMeta.set("nativeMutationPending:" + oldPublisher, JSON.stringify({
      playerId: oldPublisher, requestId: "old-publisher-mutation-001", actionType: "ATTACK"
    }));

    const closingSocket = {
      deserializeAttachment: () => ({ playerId: oldPublisher, sessionToken: "old-publisher-token" }),
      send: vi.fn()
    };
    const nextPublisherSocket = {
      deserializeAttachment: () => ({ playerId: nextPublisher, sessionToken: "next-publisher-token" }),
      send: vi.fn()
    };
    const attackerSocket = {
      deserializeAttachment: () => ({ playerId: attackerId, sessionToken: "attacker-token" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [nextPublisherSocket, attackerSocket];
    room.broadcastCurrentSnapshot = vi.fn();
    room.broadcastRoomState = vi.fn();

    await room.webSocketClose(closingSocket, 1006, "publisher disconnected", false);

    expect(sql.players.get(oldPublisher)).toBeDefined();
    expect(sql.players.get(oldPublisher)?.connected).toBe(0);
    expect(sql.roomMeta.get("levelPublisher")).toBe(nextPublisher);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("5");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("RECOVERING");
    expect(room.broadcastRoomState).toHaveBeenCalledWith("PUBLISHER_RECOVERY_REQUIRED");
    expect(sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(sql.roomMeta.has("pendingCombatAttacker:" + attackerId)).toBe(false);
    expect(sql.roomMeta.has("pendingCombatTarget:MOB:" + ENTITY_ID)).toBe(false);
    expect(sql.roomMeta.has("nativeMutationPending:" + oldPublisher)).toBe(false);
    expect(room.broadcastCurrentSnapshot).toHaveBeenCalledTimes(1);

    const requesterError = attackerSocket.send.mock.calls
      .map(call => JSON.parse(String(call[0])))
      .find(message => message.messageType === "ERROR" && message.requestId === requestId);
    expect(requesterError).toBeTruthy();
    expect(JSON.parse(String(requesterError.payloadJson)).error).toBe("NATIVE_COMBAT_AUTHORITY_CHANGED");

    const publisherChange = nextPublisherSocket.send.mock.calls
      .map(call => JSON.parse(String(call[0])))
      .find(message => message.messageType === "LEVEL_PUBLISHER_CHANGED");
    expect(publisherChange).toBeTruthy();
    expect(publisherChange.sequence).toBe(room.currentSequence);
    expect(JSON.parse(String(publisherChange.payloadJson))).toMatchObject({
      publisherId: nextPublisher, term: 5, reason: "PUBLISHER_DISCONNECTED"
    });

    // The old authority may still deliver a delayed socket frame after its lease is revoked.
    // The new authority must not be able to reuse the cancelled combatRequestId either.
    const staleMobResult = actionMessage(requestId, {
      action: "SYNC_MOB_STATE",
      data: { combatRequestId: requestId, targetEntityId: ENTITY_ID, targetHp: 0, targetHt: 20 },
      heroStateJson: heroJson
    });
    const oldEvents = sql.events.length;
    const oldSequence = room.currentSequence;
    const oldMob = { ...sql.mobs.get(7) };
    const oldPlayer = { ...sql.players.get(attackerId) };

    await room.webSocketMessage(closingSocket, JSON.stringify(staleMobResult));
    await room.webSocketMessage(nextPublisherSocket, JSON.stringify(staleMobResult));

    expect(sql.events).toHaveLength(oldEvents);
    expect(room.currentSequence).toBe(oldSequence);
    expect(sql.mobs.get(7)).toEqual(oldMob);
    expect(sql.players.get(attackerId)).toEqual(oldPlayer);
    expect(nextPublisherSocket.send.mock.calls
      .map(call => JSON.parse(String(call[0])))
      .some(message => message.messageType === "ACTION_ACCEPTED" && message.requestId === requestId)).toBe(false);
    expect(sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(sql.roomMeta.get("levelPublisher")).toBe(nextPublisher);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("5");
  });

  it("does not elect a live socket whose token is no longer authoritative", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const oldPublisher = "token-fenced-old-publisher";
    const staleCandidate = "token-fenced-stale-candidate";
    sql.roomMeta.set("levelPublisher", oldPublisher);
    sql.roomMeta.set("levelPublisherTerm", "8");
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    sql.roomMeta.set("heroState:" + staleCandidate, JSON.stringify(heroBefore));
    sql.players.set(oldPublisher, { player_id: oldPublisher, session_token: "closing-token", pos: 9, hp: 20, ht: 20, state: "ALIVE", connected: 1 });
    sql.players.set(staleCandidate, { player_id: staleCandidate, session_token: "current-token", pos: 9, hp: 20, ht: 20, state: "ALIVE", connected: 1 });
    const closingSocket = { deserializeAttachment: () => ({ playerId: oldPublisher, sessionToken: "closing-token" }), send: vi.fn() };
    const staleSocket = { deserializeAttachment: () => ({ playerId: staleCandidate, sessionToken: "stale-token" }), send: vi.fn() };
    room.state.getWebSockets = () => [staleSocket];
    room.broadcastCurrentSnapshot = vi.fn();
    await room.webSocketClose(closingSocket, 1006, "publisher disconnected", false);
    expect(sql.roomMeta.has("levelPublisher")).toBe(false);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("9");
    const change = staleSocket.send.mock.calls.map(call => JSON.parse(String(call[0])))
      .find(message => message.messageType === "LEVEL_PUBLISHER_CHANGED");
    expect(JSON.parse(String(change.payloadJson))).toMatchObject({ publisherId: null, term: 9 });
  });

  it("ignores an old WebSocket close after the same player has reconnected", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room } = fixture;
    const playerId = "replacement-socket-player-001";
    sql.players.set(playerId, {
      player_id: playerId, pos: 9, hp: 20, ht: 20, state: "ALIVE", connected: 1
    });
    const closingSocket = {
      deserializeAttachment: () => ({ playerId, sessionToken: "old-session-token" }),
      send: vi.fn()
    };
    const replacementSocket = {
      deserializeAttachment: () => ({ playerId, sessionToken: "new-session-token" }),
      send: vi.fn()
    };
    const otherSocket = {
      deserializeAttachment: () => ({ playerId: "other-live-player-001", sessionToken: "other-session-token" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [replacementSocket, otherSocket];

    await room.webSocketClose(closingSocket, 1006, "late old socket close", false);

    expect(sql.players.get(playerId)?.connected).toBe(1);
    expect(replacementSocket.send).not.toHaveBeenCalled();
    expect(otherSocket.send).not.toHaveBeenCalled();
  });

  it("clears Level Publisher authority when no connected living replacement exists", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, levelSnapshot } = fixture;
    const oldPublisher = "last-publisher-001";
    sql.roomMeta.set("levelPublisher", oldPublisher);
    sql.roomMeta.set("levelPublisherTerm", "2");
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    sql.roomMeta.set("gameMode", "COOP_DUNGEON");
    room.broadcastRoomState = vi.fn();
    sql.players.set(oldPublisher, {
      player_id: oldPublisher, pos: 9, hp: 0, ht: 20, state: "DEAD", connected: 1
    });

    const closingSocket = {
      deserializeAttachment: () => ({ playerId: oldPublisher, sessionToken: "last-publisher-token" }),
      send: vi.fn()
    };
    const spectatorSocket = {
      deserializeAttachment: () => ({ playerId: "spectator-001", sessionToken: "spectator-token" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [spectatorSocket];
    room.broadcastCurrentSnapshot = vi.fn();

    await room.webSocketClose(closingSocket, 1006, "publisher disconnected", false);

    expect(sql.roomMeta.has("levelPublisher")).toBe(false);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("3");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("SUSPENDED");
    expect(room.broadcastRoomState).toHaveBeenCalledWith("PUBLISHER_UNAVAILABLE");
    const publisherChange = spectatorSocket.send.mock.calls
      .map(call => JSON.parse(String(call[0])))
      .find(message => message.messageType === "LEVEL_PUBLISHER_CHANGED");
    expect(publisherChange).toBeTruthy();
    expect(JSON.parse(String(publisherChange.payloadJson))).toMatchObject({
      publisherId: null, term: 3, reason: "PUBLISHER_DISCONNECTED"
    });
  });

  it("revokes a disconnected publisher without electing from a missing native snapshot", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room } = fixture;
    const oldPublisher = "snapshot-missing-publisher";
    sql.roomMeta.set("levelPublisher", oldPublisher);
    sql.roomMeta.set("levelPublisherTerm", "12");
    sql.roomMeta.delete("levelSnapshot:1");
    sql.players.set(oldPublisher, { player_id: oldPublisher, session_token: "closing-token", pos: 9, hp: 20, ht: 20, state: "ALIVE", connected: 1 });
    const closingSocket = { deserializeAttachment: () => ({ playerId: oldPublisher, sessionToken: "closing-token" }), send: vi.fn() };
    const spectatorSocket = { deserializeAttachment: () => ({ playerId: "snapshot-spectator", sessionToken: "spectator-token" }), send: vi.fn() };
    room.state.getWebSockets = () => [spectatorSocket];
    room.broadcastCurrentSnapshot = vi.fn();
    await room.webSocketClose(closingSocket, 1006, "publisher disconnected", false);
    expect(sql.roomMeta.has("levelPublisher")).toBe(false);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("13");
    expect(sql.roomMeta.has("levelPublisherReadyTerm")).toBe(false);
    // Do not broadcast a replacement world when its authoritative native snapshot is missing.
    expect(room.broadcastCurrentSnapshot).not.toHaveBeenCalled();
    const change = spectatorSocket.send.mock.calls.map(call => JSON.parse(String(call[0])))
      .find(message => message.messageType === "LEVEL_PUBLISHER_CHANGED");
    expect(JSON.parse(String(change.payloadJson))).toMatchObject({
      publisherId: null, term: 13, reason: "PUBLISHER_DISCONNECTED_SNAPSHOT_UNAVAILABLE"
    });
  });

  it("serializes two concurrent delegated PvP attacks onto one target lock before authority resolution", async () => {
    const fixture = makePlayerCombatRollbackFixture();
    const { sql, room } = fixture;
    room.gameMode = "DEATHMATCH";
    room.gameStatus = "PLAYING";
    sql.roomMeta.set("gameMode", "DEATHMATCH");
    sql.roomMeta.set("gameStatus", "PLAYING");

    // This helper normally starts from a pending authority request; remove that seed so the
    // two real incoming ATTACK messages contend for the same target lock from an empty state.
    for (const key of [
      "pendingCombat:" + fixture.requestId,
      "pendingCombatAttacker:" + ATTACKER_ID,
      "pendingCombatTarget:PLAYER:" + PVP_DEFENDER_ID
    ]) sql.roomMeta.delete(key);

    const secondAttackerId = "spirit-arrow-second-pvp-attacker-001";
    const secondHero = JSON.parse(fixture.attackerBefore);
    secondHero.pos = 12;
    const secondHeroJson = JSON.stringify(secondHero);
    sql.players.set(secondAttackerId, {
      player_id: secondAttackerId, session_token: "second-attacker-session",
      pos: 12, hp: 20, ht: 20, state: "ALIVE", connected: 1,
      kills: 0, deaths: 0, score: 0
    });
    sql.roomMeta.set("heroState:" + secondAttackerId, secondHeroJson);

    const secondWs = {
      send: vi.fn(),
      deserializeAttachment: () => ({ playerId: secondAttackerId, sessionToken: "second-attacker-session" })
    };
    room.state.getWebSockets = () => [fixture.authorityWs, fixture.senderWs, secondWs];

    const firstRequestId = "delegated-pvp-target-race-first-001";
    const secondRequestId = "delegated-pvp-target-race-second-002";
    const makeAttack = (attackerId: string, attackerPos: number, heroStateJson: string) => ({
      action: "ATTACK",
      data: {
        targetType: "PLAYER", targetId: PVP_DEFENDER_ID, attackerPos,
        attackerStateBefore: heroStateJson, targetHeroStateBefore: fixture.defenderBeforeJson,
        attackWeaponMode: "EQUIPPED", attackWeaponBundle: fixture.bowBundle,
        damageMultiplier: 1, damageBonus: 0, accuracyMultiplier: 1
      },
      heroStateJson
    });

    await Promise.all([
      room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(
        firstRequestId, makeAttack(ATTACKER_ID, 9, fixture.attackerBefore)
      ))),
      room.webSocketMessage(secondWs, JSON.stringify(actionMessage(
        secondRequestId, makeAttack(secondAttackerId, 12, secondHeroJson)
      )))
    ]);

    const authorityRequests = fixture.authorityWs.send.mock.calls
      .map((call: any[]) => JSON.parse(String(call[0])))
      .filter((message: any) => message.messageType === "COMBAT_REQUEST");
    expect(authorityRequests).toHaveLength(1);
    expect(authorityRequests[0].requestId).toBe(firstRequestId);
    expect(JSON.parse(String(authorityRequests[0].payloadJson))).toMatchObject({
      attackerId: ATTACKER_ID, targetPlayerId: PVP_DEFENDER_ID
    });

    const firstPending = JSON.parse(String(sql.roomMeta.get("pendingCombat:" + firstRequestId)));
    expect(firstPending).toMatchObject({
      requestId: firstRequestId, attackerId: ATTACKER_ID, authorityId: PVP_DEFENDER_ID,
      targetLockKey: "PLAYER:" + PVP_DEFENDER_ID
    });
    expect(sql.roomMeta.has("pendingCombat:" + secondRequestId)).toBe(false);
    expect(sql.roomMeta.has("pendingCombatAttacker:" + secondAttackerId)).toBe(false);
    expect(sql.roomMeta.get("pendingCombatTarget:PLAYER:" + PVP_DEFENDER_ID)).toBe(firstRequestId);

    const secondErrors = secondWs.send.mock.calls
      .map((call: any[]) => JSON.parse(String(call[0])))
      .filter((message: any) => message.messageType === "ERROR" && message.requestId === secondRequestId);
    expect(secondErrors).toHaveLength(1);
    expect(JSON.parse(String(secondErrors[0].payloadJson)).error).toBe("NATIVE_COMBAT_ALREADY_PENDING");
    expect(fixture.sql.events).toHaveLength(0);
    expect(room.currentSequence).toBe(0);
  });

  it("serializes simultaneous lethal PvP results so only the first winning result persists MATCH_END", async () => {
    const fixture = makeLethalPlayerCombatFixture("DEATHMATCH");
    const { sql, room } = fixture;
    const firstAttackerRow = sql.players.get(ATTACKER_ID);
    if (!firstAttackerRow) throw new Error("Missing first concurrent Deathmatch attacker row");
    firstAttackerRow.kills = 9;
    firstAttackerRow.deaths = 0;
    firstAttackerRow.score = 9;
    room.hasLineOfSight = vi.fn().mockReturnValue(true);
    room.broadcastWithFOV = vi.fn();
    room.sendCompetitiveRespawnSnapshot = vi.fn();
    // The generic lethal fixture suppresses match-end side effects; restore the real
    // implementation here because terminal ordering is the subject of this concurrency test.
    room.checkMatchEndCondition = (MatchRoom.prototype as any).checkMatchEndCondition.bind(room);

    const secondAttackerId = "deathmatch-race-second-attacker";
    const secondDefenderId = "deathmatch-race-second-defender";
    const secondRequestId = "deathmatch-concurrent-lethal-result-second";
    const secondAttackerToken = "deathmatch-race-second-attacker-token";
    const secondDefenderToken = "deathmatch-race-second-defender-token";
    const secondAttackerBefore: any = { ...fixture.defenderBefore, pos: 12 };
    const secondDefenderBefore: any = { ...fixture.defenderBefore, pos: 13 };
    const secondAttackerJson = JSON.stringify(secondAttackerBefore);
    const secondDefenderJson = JSON.stringify(secondDefenderBefore);
    const secondDefenderAfter = { ...secondDefenderBefore, hp: 0 };
    const secondDefenderAfterJson = JSON.stringify(secondDefenderAfter);
    const secondBuffs = JSON.stringify(Array.from({ length: Number(secondDefenderBefore.buffCount) }, (_, index) => ({
      serializedBundle: secondDefenderBefore["buff_" + index],
      cooldown: secondDefenderBefore["buffCooldown_" + index]
    })));

    for (const [playerId, token, pos, heroState] of [
      [secondAttackerId, secondAttackerToken, 12, secondAttackerJson],
      [secondDefenderId, secondDefenderToken, 13, secondDefenderJson]
    ] as const) {
      sql.players.set(playerId, {
        player_id: playerId, session_token: token, pos, hp: 20, ht: 20,
        state: "ALIVE", connected: 1, kills: 9, deaths: 0, score: 9
      });
      sql.roomMeta.set("heroState:" + playerId, heroState);
      sql.roomMeta.set("roomMember:" + playerId, JSON.stringify({ joinedAt: 1 }));
    }

    const secondOriginalAttack = {
      action: "ATTACK",
      data: {
        targetType: "PLAYER", targetId: secondDefenderId, attackerPos: 12,
        attackerStateBefore: secondAttackerJson, attackWeaponMode: "EQUIPPED",
        attackWeaponBundle: fixture.bowBundle, damageMultiplier: 1,
        damageBonus: 0, accuracyMultiplier: 1
      },
      heroStateJson: secondAttackerJson
    };
    const secondPending = {
      ...fixture.pending,
      requestId: secondRequestId,
      requestFingerprint: requestPayloadFingerprint(secondOriginalAttack),
      attackerId: secondAttackerId,
      authorityId: secondDefenderId,
      targetType: "PLAYER",
      targetId: secondDefenderId,
      attackerPos: 12,
      targetPos: 13,
      targetLockKey: "PLAYER:" + secondDefenderId,
      createdAt: Date.now(),
      attackerStateBefore: secondAttackerJson,
      attackerStateAfter: secondAttackerJson,
      targetHeroStateBefore: secondDefenderJson
    };
    sql.roomMeta.set("pendingCombat:" + secondRequestId, JSON.stringify(secondPending));
    sql.roomMeta.set("pendingCombatAttacker:" + secondAttackerId, secondRequestId);
    sql.roomMeta.set("pendingCombatTarget:PLAYER:" + secondDefenderId, secondRequestId);

    const secondDefenderWs = {
      send: vi.fn(),
      deserializeAttachment: () => ({ playerId: secondDefenderId, sessionToken: secondDefenderToken })
    };
    const secondAttackerWs = {
      send: vi.fn(),
      deserializeAttachment: () => ({ playerId: secondAttackerId, sessionToken: secondAttackerToken })
    };
    room.state.getWebSockets = () => [
      fixture.authorityWs, fixture.senderWs, secondDefenderWs, secondAttackerWs
    ];

    const secondAttackData = {
      ...fixture.attackData,
      combatRequestId: secondRequestId,
      attackerId: secondAttackerId,
      attackerPos: 12,
      targetType: "PLAYER",
      targetId: secondDefenderId,
      targetHpBefore: 20,
      targetHtBefore: 20,
      targetHp: 0,
      targetHt: 20,
      damage: 20,
      targetPos: 13,
      targetPosAfter: 13,
      targetHeroStateBefore: secondDefenderJson,
      targetHeroStateJson: secondDefenderAfterJson,
      targetBuffsBefore: secondBuffs,
      targetBuffs: secondBuffs,
      engineDistance: 1
    };

    await Promise.all([
      room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(fixture.requestId, {
        action: "SYNC_PLAYER_COMBAT", data: fixture.attackData, heroStateJson: fixture.attackerBefore
      }))),
      room.webSocketMessage(secondDefenderWs, JSON.stringify(actionMessage(secondRequestId, {
        action: "SYNC_PLAYER_COMBAT", data: secondAttackData, heroStateJson: secondAttackerJson
      })))
    ]);

    const matchEndRows = sql.events.filter(event => event.event_type === "MATCH_END");
    expect(matchEndRows).toHaveLength(1);
    expect(room.gameStatus).toBe("ENDED");
    const matchEnd = JSON.parse(String(matchEndRows[0].payload));
    expect(matchEnd.reason).toBe("KILL_LIMIT_REACHED");
    // Durable Object transaction serialization decides which lethal result commits first.
    // Once that result reaches the kill limit and MATCH_END commits, the queued result must reject.
    const lethalRows = sql.events.filter(event => event.event_type === "PLAYER_ATTACKED");
    expect(lethalRows).toHaveLength(1);
    const acceptedPayload = JSON.parse(String(lethalRows[0].payload));
    const winnerId = String(matchEnd.winnerId);
    const acceptedRequestId = String(acceptedPayload.combatRequestId);
    expect(acceptedPayload.attackerId).toBe(winnerId);
    expect([[ATTACKER_ID, fixture.requestId], [secondAttackerId, secondRequestId]])
      .toContainEqual([winnerId, acceptedRequestId]);
    const losingAttackerId = winnerId === ATTACKER_ID ? secondAttackerId : ATTACKER_ID;
    const losingRequestId = winnerId === ATTACKER_ID ? secondRequestId : fixture.requestId;
    const losingAuthority = winnerId === ATTACKER_ID ? secondDefenderWs : fixture.authorityWs;
    expect(sql.players.get(winnerId)).toMatchObject({ kills: 10, score: 10 });
    expect(sql.players.get(losingAttackerId)).toMatchObject({ kills: 9, score: 9 });

    const winningVictimId = winnerId === ATTACKER_ID ? PVP_DEFENDER_ID : secondDefenderId;
    const losingVictimId = winnerId === ATTACKER_ID ? secondDefenderId : PVP_DEFENDER_ID;
    expect(sql.players.get(winningVictimId)).toMatchObject({ hp: 0, state: "RESPAWNING", deaths: 1 });
    expect(sql.players.get(losingVictimId)).toMatchObject({ hp: 20, state: "ALIVE", deaths: 0 });
    expect(losingAuthority.send.mock.calls.map(call => JSON.parse(String(call[0])))
      .some(message => message.messageType === "ERROR" && message.requestId === losingRequestId
        && JSON.parse(String(message.payloadJson)).error === "MATCH_ALREADY_ENDED")).toBe(true);
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(1);
    expect(room.currentSequence).toBe(2);
    expect(sql.roomMeta.get("matchResult")).toBeTruthy();
  });

  it("rolls back delegated SYNC_PLAYER_COMBAT atomically when event persistence fails", async () => {
    const fixture = makePlayerCombatRollbackFixture();
    const requestId = fixture.requestId;
    fixture.sql.failEventInsert = true;
    const beforeSequence = fixture.room.currentSequence;
    const beforeWorldTime = fixture.room.worldTime;

    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_PLAYER_COMBAT",
      data: fixture.attackData,
      heroStateJson: fixture.attackerBefore
    })));

    expect(fixture.sql.transactionCalls).toBe(1);
    const authorityMessages = fixture.authorityWs.send.mock.calls.map(call =>
      JSON.parse(String(call[0])) as { messageType: string; requestId?: string; sequence?: number; payloadJson?: string });
    expect(authorityMessages.map(message => message.messageType)).toEqual(["ERROR"]);
    expect(authorityMessages[0].requestId).toBe(requestId);
    expect(authorityMessages[0].sequence).toBe(beforeSequence);
    expect(JSON.parse(String(authorityMessages[0].payloadJson)).error).toBe("forced event insert failure");

    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const requesterError = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(requesterError.messageType).toBe("ERROR");
    expect(requesterError.requestId).toBe(requestId);
    expect(requesterError.sequence).toBe(beforeSequence);
    expect(JSON.parse(String(requesterError.payloadJson)).error).toBe("forced event insert failure");

    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ hp: 20, ht: 20, pos: 9, state: "ALIVE" });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({ hp: 20, ht: 20, pos: 10, state: "ALIVE" });
    expect(fixture.sql.roomMeta.get("heroState:" + ATTACKER_ID)).toBe(fixture.attackerBefore);
    expect(fixture.sql.roomMeta.get("heroState:" + PVP_DEFENDER_ID)).toBe(fixture.defenderBeforeJson);
    expect(fixture.sql.roomMeta.get("pendingCombat:" + requestId)).toBe(JSON.stringify(fixture.pending));
    expect(fixture.sql.roomMeta.get("pendingCombatAttacker:" + ATTACKER_ID)).toBe(requestId);
    expect(fixture.sql.roomMeta.get("pendingCombatTarget:PLAYER:" + PVP_DEFENDER_ID)).toBe(requestId);
    expect(fixture.sql.processedActions.has(requestId)).toBe(false);
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(beforeSequence);
    expect(fixture.room.worldTime).toBe(beforeWorldTime);
  });

  it("rejects delegated PvP completion when envelope requestId differs from combatRequestId", async () => {
    const fixture = makePlayerCombatRollbackFixture();
    const wrongRequestId = fixture.requestId + "-alias";
    const sequenceBefore = fixture.room.currentSequence;
    const worldTimeBefore = fixture.room.worldTime;

    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(wrongRequestId, {
      action: "SYNC_PLAYER_COMBAT",
      data: fixture.attackData,
      heroStateJson: fixture.attackerBefore
    })));

    const response = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("REQUEST_ID_CONFLICT");
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ hp: 20, pos: 9, state: "ALIVE" });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({ hp: 20, pos: 10, state: "ALIVE" });
    expect(fixture.sql.roomMeta.get("pendingCombat:" + fixture.requestId)).toBe(JSON.stringify(fixture.pending));
    expect(fixture.sql.processedActions.has(wrongRequestId)).toBe(false);
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(sequenceBefore);
    expect(fixture.room.worldTime).toBe(worldTimeBefore);
  });
  it.each([
    { mode: "DEATHMATCH", attackerState: "RESPAWNING", grant: true },
    { mode: "PVP_ARENA", attackerState: "SPECTATOR", grant: false }
  ])("records an attacker-only native retaliation death with a living PvP defender in $mode", async ({ mode, attackerState, grant }) => {
    const fixture = makePlayerCombatRollbackFixture();
    fixture.room.gameMode = mode;
    fixture.room.gameStatus = "PLAYING";
    fixture.sql.roomMeta.set("gameMode", mode);
    fixture.sql.roomMeta.set("gameStatus", "PLAYING");
    for (const id of [ATTACKER_ID, PVP_DEFENDER_ID]) {
      const row = fixture.sql.players.get(id);
      if (!row) throw new Error("Missing attacker-only retaliation player: " + id);
      row.kills = 0;
      row.deaths = 0;
      row.score = 0;
    }
    fixture.room.sendCompetitiveRespawnSnapshot = vi.fn();
    fixture.room.checkMatchEndCondition = vi.fn();

    const attackerAfter = JSON.parse(fixture.attackerBefore);
    attackerAfter.hp = 0;
    const combatAfter = JSON.parse(String(attackerAfter.combatBundle));
    combatAfter.HP = 0;
    attackerAfter.combatBundle = JSON.stringify(combatAfter);
    const requestId = fixture.requestId;
    const resultMessage = JSON.stringify(actionMessage(requestId, {
      action: "SYNC_PLAYER_COMBAT",
      data: fixture.attackData,
      heroStateJson: JSON.stringify(attackerAfter)
    }));

    await fixture.room.webSocketMessage(fixture.authorityWs, resultMessage);

    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({
      hp: 0, state: attackerState, deaths: 1, kills: 0, score: 0
    });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({
      hp: 15, state: "ALIVE", deaths: 0, kills: 1, score: 1
    });
    expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID) != null).toBe(grant);
    expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledTimes(grant ? 1 : 0);
    if (grant) expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledWith(ATTACKER_ID);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({ sequence: 1, event_type: "PLAYER_ATTACKED" });
    expect(fixture.sql.processedActions.get(requestId)).toMatchObject({ player_id: ATTACKER_ID, sequence: 1 });
    expect(fixture.room.currentSequence).toBe(1);

    await fixture.room.webSocketMessage(fixture.authorityWs, resultMessage);
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({
      hp: 0, state: attackerState, deaths: 1, kills: 0, score: 0
    });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({
      hp: 15, state: "ALIVE", deaths: 0, kills: 1, score: 1
    });
    expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID) != null).toBe(grant);
    expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledTimes(grant ? 1 : 0);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
  });

  it("commits one delegated lethal PvP result to Deathmatch score and a private respawn grant", async () => {
    const fixture = makeLethalPlayerCombatFixture("DEATHMATCH");
    const requestId = fixture.requestId;

    const sendResult = () => fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_PLAYER_COMBAT",
      data: fixture.attackData,
      heroStateJson: fixture.attackerBefore
    })));
    await sendResult();

    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ state: "ALIVE", hp: 20, kills: 1, deaths: 0, score: 1 });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({ state: "RESPAWNING", hp: 0, deaths: 1, kills: 0, score: 0 });
    expect((fixture.room as any).readPendingDeathmatchRespawn(PVP_DEFENDER_ID)).toEqual(expect.any(String));
    expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toBeNull();
    expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledTimes(1);
    expect(fixture.room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledWith(PVP_DEFENDER_ID);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({ sequence: 1, event_type: "PLAYER_ATTACKED" });
    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.room.worldTime).toBe(1);

    const killsBeforeReplay = fixture.sql.players.get(ATTACKER_ID)!.kills;
    const deathsBeforeReplay = fixture.sql.players.get(PVP_DEFENDER_ID)!.deaths;
    await sendResult();
    expect(fixture.sql.players.get(ATTACKER_ID)!.kills).toBe(killsBeforeReplay);
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)!.deaths).toBe(deathsBeforeReplay);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
  });

  it("rejects a completed delegated PvP result replayed under a fresh request ID", async () => {
    const fixture = makePlayerCombatRollbackFixture();
    fixture.room.gameMode = "DEATHMATCH";
    fixture.room.gameStatus = "PLAYING";
    fixture.sql.roomMeta.set("gameMode", "DEATHMATCH");
    fixture.sql.roomMeta.set("gameStatus", "PLAYING");
    const requestId = fixture.requestId;
    const sendResult = (envelopeRequestId: string, combatRequestId: string) => fixture.room.webSocketMessage(
      fixture.authorityWs,
      JSON.stringify(actionMessage(envelopeRequestId, {
        action: "SYNC_PLAYER_COMBAT",
        data: { ...fixture.attackData, combatRequestId },
        heroStateJson: fixture.attackerBefore
      }))
    );

    await sendResult(requestId, requestId);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
    const attackerAfter = { ...fixture.sql.players.get(ATTACKER_ID) };
    const defenderAfter = { ...fixture.sql.players.get(PVP_DEFENDER_ID) };
    const replayRequestId = requestId + "-new-id";

    await sendResult(replayRequestId, replayRequestId);

    const response = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("INVALID_ACTION");
    expect(fixture.sql.players.get(ATTACKER_ID)).toEqual(attackerAfter);
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toEqual(defenderAfter);
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombat:" + replayRequestId)).toBe(false);
    expect(fixture.sql.processedActions.has(requestId)).toBe(true);
    expect(fixture.sql.processedActions.has(replayRequestId)).toBe(false);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.room.worldTime).toBe(1);
  });
  it("commits a delegated lethal PvP Arena result as spectator elimination with no respawn grant", async () => {
    const fixture = makeLethalPlayerCombatFixture("PVP_ARENA");
    const requestId = fixture.requestId;

    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_PLAYER_COMBAT",
      data: fixture.attackData,
      heroStateJson: fixture.attackerBefore
    })));

    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ state: "ALIVE", hp: 20, kills: 1, deaths: 0, score: 1 });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({ state: "SPECTATOR", hp: 0, deaths: 1, kills: 0, score: 0 });
    expect((fixture.room as any).readPendingDeathmatchRespawn(PVP_DEFENDER_ID)).toBeNull();
    expect(fixture.room.sendCompetitiveRespawnSnapshot).not.toHaveBeenCalled();
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({ sequence: 1, event_type: "PLAYER_ATTACKED" });
    expect(fixture.room.currentSequence).toBe(1);
  });

  it("commits simultaneous PvP attacker and defender deaths as one durable draw", async () => {
    const fixture = makeLethalPlayerCombatFixture("PVP_ARENA");
    delete (fixture.room as any).checkMatchEndCondition;
    fixture.sql.players.delete(PUBLISHER_ID);
    fixture.sql.roomMeta.delete("heroState:" + PUBLISHER_ID);
    const attackerAfter = JSON.parse(fixture.attackerBefore);
    attackerAfter.hp = 0;
    const attackerCombat = JSON.parse(String(attackerAfter.combatBundle));
    attackerCombat.HP = 0;
    attackerAfter.combatBundle = JSON.stringify(attackerCombat);
    const attackerAfterJson = JSON.stringify(attackerAfter);
    const requestId = fixture.requestId;
    const sendResult = () => fixture.room.webSocketMessage(
      fixture.authorityWs,
      JSON.stringify(actionMessage(requestId, {
        action: "SYNC_PLAYER_COMBAT",
        data: fixture.attackData,
        heroStateJson: attackerAfterJson
      }))
    );

    await sendResult();

    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({
      hp: 0, state: "SPECTATOR", kills: 1, deaths: 1, score: 1
    });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({
      hp: 0, state: "SPECTATOR", kills: 1, deaths: 1, score: 1
    });
    expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toBeNull();
    expect((fixture.room as any).readPendingDeathmatchRespawn(PVP_DEFENDER_ID)).toBeNull();
    expect(fixture.room.sendCompetitiveRespawnSnapshot).not.toHaveBeenCalled();
    expect(fixture.room.gameStatus).toBe("ENDED");
    const matchResult = JSON.parse(String(fixture.sql.roomMeta.get("matchResult")));
    expect(matchResult).toMatchObject({
      gameMode: "PVP_ARENA", reason: "ALL_PLAYERS_ELIMINATED", winnerId: null, draw: true
    });
    expect(fixture.sql.events.map(event => event.event_type)).toEqual(["PLAYER_ATTACKED", "MATCH_END"]);
    expect(fixture.sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(1);
    expect(JSON.parse(String(fixture.sql.events[1].payload))).toMatchObject({
      reason: "ALL_PLAYERS_ELIMINATED", winnerId: null, draw: true
    });
    expect(fixture.room.currentSequence).toBe(2);

    await sendResult();
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ deaths: 1, kills: 1, score: 1 });
    expect(fixture.sql.players.get(PVP_DEFENDER_ID)).toMatchObject({ deaths: 1, kills: 1, score: 1 });
    expect(fixture.sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(2);
  });
  it("sends only an opaque sequence marker when a PvP event is hidden by FOV", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "PVP_ARENA";
    fixture.room.currentSequence = 9;
    delete fixture.room.broadcastWithFOV;
    vi.spyOn(fixture.room, "hasLineOfSight").mockReturnValue(false);

    fixture.room.broadcastWithFOV(ATTACKER_ID, "PLAYER_ATTACKED", {
      targetId: ENTITY_ID, targetType: "MOB", targetPos: 17, damage: 5
    }, fixture.authorityWs);

    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const message = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(message.sequence).toBe(9);
    expect(message.senderId).toBe("SERVER");
    expect(JSON.parse(String(message.payloadJson))).toEqual([
      { sequence: 9, eventType: "EVENT_SKIPPED" }
    ]);
    expect(message.payloadJson).not.toContain("PLAYER_ATTACKED");
    expect(message.payloadJson).not.toContain(ENTITY_ID);
  });

  it("withholds otherwise unobstructed PvP events outside the native level view radius", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "PVP_ARENA";
    fixture.room.currentSequence = 10;
    fixture.levelSnapshot.viewDistance = 4;
    fixture.sql.roomMeta.set("levelSnapshot:1", JSON.stringify(fixture.levelSnapshot));
    delete fixture.room.broadcastWithFOV;
    const lineOfSight = vi.spyOn(fixture.room, "hasLineOfSight").mockReturnValue(true);

    fixture.room.broadcastWithFOV(ATTACKER_ID, "PLAYER_ATTACKED", {
      targetId: ENTITY_ID, targetType: "MOB", targetPos: 17
    }, fixture.authorityWs);

    expect(lineOfSight).not.toHaveBeenCalled();
    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const message = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(JSON.parse(String(message.payloadJson))).toEqual([
      { sequence: 10, eventType: "EVENT_SKIPPED" }
    ]);
    expect(message.payloadJson).not.toContain(ENTITY_ID);
  });

  it("resolves a stable Mob entity ID before applying the PvP target FOV gate", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "PVP_ARENA";
    delete fixture.room.broadcastWithFOV;
    const lineOfSight = vi.spyOn(fixture.room, "hasLineOfSight").mockReturnValue(true);

    fixture.room.broadcastWithFOV(ATTACKER_ID, "PLAYER_ATTACKED", {
      targetId: ENTITY_ID, targetType: "MOB", targetPos: 17
    }, fixture.authorityWs);

    expect(lineOfSight).toHaveBeenCalledWith(9, 17, 1);
    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const event = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(event.messageType).toBe("EVENT_BATCH");
  });

  it("keeps a visible lethal Mob event visible after the committed target is removed from the world", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "PVP_ARENA";
    delete fixture.room.broadcastWithFOV;
    const lineOfSight = vi.spyOn(fixture.room, "hasLineOfSight").mockReturnValue(true);

    const snapshot = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    snapshot.mobs = [];
    fixture.sql.roomMeta.set("levelSnapshot:1", JSON.stringify(snapshot));
    fixture.sql.mobs.delete(7);

    fixture.room.broadcastWithFOV(ATTACKER_ID, "PLAYER_ATTACKED", {
      attackerId: ATTACKER_ID, attackerPos: 9, sourcePos: 9,
      targetId: ENTITY_ID, targetType: "MOB",
      targetPos: 17, targetPosAfter: 17, targetHpBefore: 1, targetHp: 0
    }, fixture.authorityWs);

    expect(lineOfSight).toHaveBeenCalledWith(9, 17, 1);
    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const event = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(event.messageType).toBe("EVENT_BATCH");
    expect(JSON.parse(String(event.payloadJson))).toMatchObject([
      { eventType: "PLAYER_ATTACKED", action: { targetId: ENTITY_ID, targetHp: 0, targetPos: 17 } }
    ]);
  });
  it("applies native from, to and transition positions to competitive event visibility", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "PVP_ARENA";
    delete fixture.room.broadcastWithFOV;
    const visible = vi.spyOn(fixture.room, "isCompetitiveCellVisible")
      .mockImplementation((_origin, position) => position !== 501);

    fixture.room.broadcastWithFOV(ATTACKER_ID, "PLAYER_MOVED", {
      from: 9, to: 12, transitionPos: 501
    }, fixture.authorityWs);

    expect(visible).toHaveBeenCalledWith(9, 12, 1);
    expect(visible).toHaveBeenCalledWith(9, 501, 1);
    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(JSON.parse(String(response.payloadJson))).toEqual([
      { sequence: fixture.room.currentSequence, eventType: "EVENT_SKIPPED" }
    ]);
  });
  it("rejects a changed requestId payload while native combat is pending", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "phase11b-pending-request-id-001";
    const originalPayload = {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    };
    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, originalPayload)));
    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);

    const changedPayload = {
      action: "ATTACK",
      data: { ...fixture.attackData, damageBonus: Number(fixture.attackData.damageBonus || 0) + 1 },
      heroStateJson: JSON.stringify(fixture.heroBefore)
    };
    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, changedPayload)));

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("REQUEST_ID_CONFLICT");
    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);
    expect(fixture.sql.events).toHaveLength(0);
    const pending = JSON.parse(String(fixture.sql.roomMeta.get("pendingCombat:" + requestId)));
    expect(pending.requestFingerprint).toBe(requestPayloadFingerprint(JSON.stringify(originalPayload)));
  });

  it("does not forward the same native combat request twice while its authority result is pending", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "phase11b-exact-pending-request-001";
    const originalPayload = {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    };
    const frame = JSON.stringify(actionMessage(requestId, originalPayload));
    await fixture.room.webSocketMessage(fixture.senderWs, frame);
    await fixture.room.webSocketMessage(fixture.senderWs, frame);

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("NATIVE_COMBAT_ALREADY_PENDING");
    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);
  });

  it("rejects pending requestId reuse from another player before forwarding a second combat request", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "phase11b-cross-player-pending-001";
    const originalPayload = {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    };
    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, originalPayload)));
    fixture.sql.players.set("foreign-player-002", {
      player_id: "foreign-player-002", session_token: "foreign-token",
      pos: 11, hp: 20, ht: 20, state: "ALIVE", deaths: 0, connected: 1
    });
    const foreignWs = {
      send: fixture.senderWs.send,
      deserializeAttachment: () => ({ playerId: "foreign-player-002", sessionToken: "foreign-token" })
    };
    await fixture.room.webSocketMessage(foreignWs as any, JSON.stringify(actionMessage(requestId, originalPayload)));

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("REQUEST_ID_CONFLICT");
    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);
    expect(fixture.sql.events).toHaveLength(0);
  });

  it("rolls back a publisher SpiritArrow result when the event insert fails and correlates ERROR to both clients", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "spirit-arrow-sql-rollback-001";

    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    expect(JSON.parse(String(fixture.authorityWs.send.mock.calls[0][0])).messageType).toBe("COMBAT_REQUEST");

    fixture.sql.failEventInsert = true;
    const afterMobBundle = nativeMobBundle(15, 17);
    const authorityResult = makeSpiritArrowAuthorityResult(fixture, requestId, {
      targetMobBundleAfter: afterMobBundle
    });
    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_MOB_STATE", data: authorityResult, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    const publisherMessages = fixture.authorityWs.send.mock.calls.map(call =>
      JSON.parse(String(call[0])) as { messageType: string; requestId?: string; sequence?: number; payloadJson?: string });
    expect(publisherMessages.map(message => message.messageType)).toEqual(["COMBAT_REQUEST", "ERROR"]);
    expect(publisherMessages[1].requestId).toBe(requestId);
    expect(publisherMessages[1].sequence).toBe(0);
    expect(JSON.parse(String(publisherMessages[1].payloadJson)).error).toBe("forced event insert failure");

    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const requesterError = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(requesterError.messageType).toBe("ERROR");
    expect(requesterError.requestId).toBe(requestId);
    expect(requesterError.sequence).toBe(0);
    expect(JSON.parse(String(requesterError.payloadJson)).error).toBe("forced event insert failure");

    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.has(requestId)).toBe(false);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 17 });
    const savedLevel = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs[0]).toMatchObject({ hp: 20, ht: 20, pos: 17 });
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(true);
    expect(fixture.sql.roomMeta.get("pendingCombatAttacker:" + ATTACKER_ID)).toBe(requestId);
    expect(fixture.sql.roomMeta.get("pendingCombatTarget:MOB:" + ENTITY_ID)).toBe(requestId);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
  });

  it("rejects a publisher Mob completion when envelope requestId differs from combatRequestId", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "spirit-arrow-envelope-binding-001";
    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);
    const wrongRequestId = requestId + "-alias";
    const beforeMob = { ...fixture.sql.mobs.get(7) };

    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(wrongRequestId, {
      action: "SYNC_MOB_STATE",
      data: makeSpiritArrowAuthorityResult(fixture, requestId),
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    const response = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("REQUEST_ID_CONFLICT");
    expect(fixture.sql.mobs.get(7)).toEqual(beforeMob);
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(true);
    expect(fixture.sql.processedActions.has(wrongRequestId)).toBe(false);
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
  });
  it("rejects a completed publisher Mob result replayed under a fresh request ID", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "spirit-arrow-new-id-replay-001";
    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    expect(fixture.authorityWs.send).toHaveBeenCalledTimes(1);

    const originalResult = makeSpiritArrowAuthorityResult(fixture, requestId);
    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_MOB_STATE", data: originalResult, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    const mobAfter = { ...fixture.sql.mobs.get(7) };
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);

    const replayRequestId = requestId + "-new-id";
    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(replayRequestId, {
      action: "SYNC_MOB_STATE",
      data: makeSpiritArrowAuthorityResult(fixture, replayRequestId),
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    const response = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("INVALID_ACTION");
    expect(fixture.sql.mobs.get(7)).toEqual(mobAfter);
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombat:" + replayRequestId)).toBe(false);
    expect(fixture.sql.processedActions.has(requestId)).toBe(true);
    expect(fixture.sql.processedActions.has(replayRequestId)).toBe(false);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.room.worldTime).toBe(1);
  });
  it("rejects a SpiritArrow publisher result when attackerPos is omitted", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "spirit-arrow-missing-attacker-pos-001";
    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    expect(JSON.parse(String(fixture.authorityWs.send.mock.calls[0][0])).messageType).toBe("COMBAT_REQUEST");
    const result: Record<string, any> = makeSpiritArrowAuthorityResult(fixture, requestId);
    delete result.attackerPos;
    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_MOB_STATE", data: result, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    const response = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(response.requestId).toBe(requestId);
    expect(response.sequence).toBe(0);
    expect(JSON.parse(String(response.payloadJson)).error).toBe("INVALID_ACTION");
    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const requesterError = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(requesterError.messageType).toBe("ERROR");
    expect(requesterError.requestId).toBe(requestId);
    expect(requesterError.sequence).toBe(0);
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.has(requestId)).toBe(false);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 17 });
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombatAttacker:" + ATTACKER_ID)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombatTarget:MOB:" + ENTITY_ID)).toBe(false);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
  });

  it("rejects a SpiritArrow publisher result when attackerPos does not match trusted player position", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const requestId = "spirit-arrow-forged-attacker-pos-001";
    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK", data: fixture.attackData, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    expect(JSON.parse(String(fixture.authorityWs.send.mock.calls[0][0])).messageType).toBe("COMBAT_REQUEST");
    const result = makeSpiritArrowAuthorityResult(fixture, requestId, { attackerPos: 10 });
    await fixture.room.webSocketMessage(fixture.authorityWs, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_MOB_STATE", data: result, heroStateJson: JSON.stringify(fixture.heroBefore)
    })));
    const response = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(response.requestId).toBe(requestId);
    expect(response.sequence).toBe(0);
    expect(JSON.parse(String(response.payloadJson)).error).toBe("INVALID_ACTION");
    expect(fixture.senderWs.send).toHaveBeenCalledTimes(1);
    const requesterError = JSON.parse(String(fixture.senderWs.send.mock.calls[0][0]));
    expect(requesterError.messageType).toBe("ERROR");
    expect(requesterError.requestId).toBe(requestId);
    expect(requesterError.sequence).toBe(0);
    expect(JSON.parse(String(requesterError.payloadJson)).error).toBe("INVALID_ACTION");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.has(requestId)).toBe(false);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 17 });
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombatAttacker:" + ATTACKER_ID)).toBe(false);
    expect(fixture.sql.roomMeta.has("pendingCombatTarget:MOB:" + ENTITY_ID)).toBe(false);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
  });

  it("rejects SpiritArrow authority requests when the trusted mark points at another Mob", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const forgedHero = {
      ...fixture.heroBefore,
      buff_0: JSON.stringify({ buff: {
        __className: SNIPERS_MARK_CLASS, id: 77, time: 5, object: 42,
        bonus: 0.5, server_entity_id: "stable-unrelated-mob-0001"
      }})
    };
    fixture.attackData.attackerStateBefore = JSON.stringify(forgedHero);
    const requestId = "spirit-arrow-forged-mark-001";

    await fixture.room.webSocketMessage(fixture.senderWs, JSON.stringify(actionMessage(requestId, {
      action: "ATTACK", data: fixture.attackData,
      heroStateJson: JSON.stringify(fixture.heroBefore)
    })));

    expect(fixture.authorityWs.send).not.toHaveBeenCalled();
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(false);
    expect(JSON.parse(String(fixture.senderWs.send.mock.calls[0][0])).messageType).toBe("ERROR");
    expect(JSON.parse(String(JSON.parse(String(fixture.senderWs.send.mock.calls[0][0])).payloadJson)).error)
      .toBe("INVALID_NATIVE_SPIRIT_ARROW_INTENT");
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 17 });
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
  });


  it("rolls back a non-Poison Hero Healing Buff tick when event insertion fails", async () => {
    const fixture = makeNonlethalHealingFixture();
    expect(hasCompleteNativeLevelSnapshot(fixture.levelSnapshot)).toBe(true);
    expect(isValidNativeHeroBuffTick(
      JSON.stringify(fixture.previousHero),
      fixture.tickData.heroStateBeforeJson,
      JSON.stringify(fixture.afterHero),
      fixture.tickData,
      fixture.levelSnapshot,
      [],
      [],
      []
    )).toBe(true);
    fixture.sql.failEventInsert = true;
    const ws = {
      send: vi.fn(),
      deserializeAttachment: () => fixture.session
    };
    const requestId = "hero-healing-buff-atomic-rollback-001";

    await fixture.room.webSocketMessage(ws, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(fixture.afterHero),
      data: fixture.tickData
    })));

    expect(ws.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(response.requestId).toBe(requestId);
    expect(response.sequence).toBe(0);
    expect(JSON.parse(String(response.payloadJson)).error).toBe("forced event insert failure");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.size).toBe(0);
    expect(fixture.sql.players.get(PLAYER_ID)).toMatchObject({ hp: 8, ht: 20, pos: 9, state: "ALIVE" });
    const storedHero = JSON.parse(String(fixture.sql.roomMeta.get("heroState:" + PLAYER_ID)));
    expect(storedHero.hp).toBe(8);
    expect(JSON.parse(String(storedHero.buff_0)).buff).toMatchObject({ time: 9, left: 22 });
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
  });

  it.each([
    { mode: "COOP_DUNGEON", expectedState: "SPECTATOR" },
    { mode: "DEATHMATCH", expectedState: "RESPAWNING" },
    { mode: "PVP_ARENA", expectedState: "SPECTATOR" }
  ])("commits the publisher's complete LifeLink batch and Hero death in one ACTION transaction for $mode", async ({ mode, expectedState }) => {
    const sql = new MemoryMatchRoomSql();
    const beforeHero = makeHeroBefore();
    const mobBundle = nativeMobBundle(1);
    const savedMob = {
      mobId: 7, entityId: ENTITY_ID, name: "Rat", pos: 25, hp: 1, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundle, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
      rewardClassName: RAT_CLASS, rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
      rewardSpawningWeight: 1, rewardMonkEnergy: 1
    };
    sql.roomMeta.set("levelPublisher", PLAYER_ID);
    sql.roomMeta.set("heroState:" + PLAYER_ID, JSON.stringify(beforeHero));
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify({
      depth: 1, width: 32, height: 32, branch: 0, locked: false,
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heaps: [], mobs: [savedMob]
    }));
    sql.players.set(PLAYER_ID, {
      player_id: PLAYER_ID, pos: 9, hp: 9, ht: 20, state: "ALIVE", kills: 0, deaths: 0, score: 0
    });
    sql.mobs.set(7, { mob_id: 7, depth: 1, hp: 1, ht: 20, pos: 25 });

    const room = makeRoom(sql);
    room.gameMode = mode;
    sql.roomMeta.set("gameMode", mode);
    room.sendCompetitiveRespawnSnapshot = vi.fn();
    room.checkMatchEndCondition = vi.fn();
    const ws = { send: vi.fn() };
    const session = { playerId: PLAYER_ID, sessionToken: "session-token" };
    const heroDeath = makeHeroAfterDeath(beforeHero);
    const mobDelta = {
      entityId: ENTITY_ID, actorId: 7,
      hpBefore: 1, htBefore: 20, posBefore: 25, shieldBefore: 0,
      buffsBefore: "[]", hpAfter: 0, htAfter: 20, posAfter: 25, shieldAfter: 0,
      buffsAfter: "[]", serializedBundleAfter: mobBundle
    };

    await room.handleAction(ws, actionMessage("lifelink-atomic-death-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9,
        targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        sequenceBefore: 0, actorClockBefore: 9, buffClass: POISON_CLASS, buffId: 44,
        secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta], heaps: [] })
      }
    }), session);

    expect(ws.send).toHaveBeenCalledTimes(1);
    expect(JSON.parse(String(ws.send.mock.calls[0][0])).messageType).toBe("ACTION_ACCEPTED");
    expect(sql.events).toHaveLength(1);
    expect(sql.events[0].event_type).toBe("PLAYER_DAMAGED");
    const event = JSON.parse(String(sql.events[0].payload));
    expect(event.nativeLifeLinkDeathEntityIds).toEqual([ENTITY_ID]);
    expect(event.nativeLifeLinkAtomicBatch).toBe(true);
    expect(event.secondaryMobDeltas.deltas).toHaveLength(1);
    expect(sql.mobs.has(7)).toBe(false);
    expect(JSON.parse(String(sql.roomMeta.get("levelSnapshot:1"))).mobs).toHaveLength(0);
    expect(sql.players.get(PLAYER_ID)).toMatchObject({ hp: 0, ht: 20, pos: 9, state: expectedState, deaths: 1 });
    if (mode === "DEATHMATCH") {
      expect((room as any).readPendingDeathmatchRespawn(PLAYER_ID)).toEqual(expect.any(String));
      expect(room.sendCompetitiveRespawnSnapshot).toHaveBeenCalledWith(PLAYER_ID);
    } else {
      expect((room as any).readPendingDeathmatchRespawn(PLAYER_ID)).toBeNull();
    }
    if (mode === "PVP_ARENA") {
      expect(sql.players.get(PLAYER_ID)).toMatchObject({ kills: 0, deaths: 1, score: 0 });
      expect(room.sendCompetitiveRespawnSnapshot).not.toHaveBeenCalled();
    }
    const storedHero = JSON.parse(String(sql.roomMeta.get("heroState:" + PLAYER_ID)));
    expect(JSON.parse(String(storedHero.combatBundle)).exp).toBe(2);
    expect(storedHero.buffCount).toBe(1);
    expect(sql.rewardClaims).toEqual(new Set(["mob-kill:1:" + ENTITY_ID]));
    expect(sql.rewardClaimInsertAttempts).toBe(1);

    // Replaying either the same request or the same batch under a new request ID cannot
    // commit the linked Mob death or its reward twice.
    const acceptedCount = ws.send.mock.calls.length;
    await room.handleAction(ws, actionMessage("lifelink-atomic-death-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9, targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        sequenceBefore: 0, actorClockBefore: 9, buffClass: POISON_CLASS, buffId: 44,
        secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta], heaps: [] })
      }
    }), session);
    expect(JSON.parse(String(ws.send.mock.calls[acceptedCount][0])).messageType).toBe("ACTION_ACCEPTED");

    await room.handleAction(ws, actionMessage("lifelink-atomic-death-002", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9, targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        sequenceBefore: 0, actorClockBefore: 9, buffClass: POISON_CLASS, buffId: 44,
        secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta], heaps: [] })
      }
    }), session);
    expect(JSON.parse(String(ws.send.mock.calls.at(-1)?.[0])).messageType).toBe("ERROR");
    expect(sql.events).toHaveLength(1);
    expect(sql.rewardClaimInsertAttempts).toBe(1);
    expect(sql.players.get(PLAYER_ID)?.deaths).toBe(1);
    if (mode === "DEATHMATCH") {
      expect((room as any).readPendingDeathmatchRespawn(PLAYER_ID)).toEqual(expect.any(String));
    }
  });


  it("accepts only exact non-level-up LifeLink XP and rejects updateHT/item/Monk callbacks", () => {
    const fixture = makeNonlethalPoisonFixture();
    const beforeHero = fixture.beforeHero;
    const deadDelta = {
      ...fixture.mobDelta,
      hpAfter: 0,
      serializedBundleAfter: nativeMobBundle(0)
    };
    const acceptedEvents = buildNativeLifeLinkMobDamageEvents(
      { complete: true, deltas: [deadDelta] }, [fixture.savedMob], PLAYER_ID, 0
    );
    expect(acceptedEvents).toHaveLength(1);

    const afterHero = JSON.parse(JSON.stringify(beforeHero));
    afterHero.buffCount = 1;
    afterHero.buff_0 = JSON.stringify({ buff: {
      __className: POISON_CLASS, id: 44, time: 10, left: 8
    }});
    afterHero.buffCooldown_0 = 1;
    delete afterHero.buff_1;
    delete afterHero.buffCooldown_1;
    const validAfterCombat = JSON.parse(String(beforeHero.combatBundle));
    validAfterCombat.exp = 2;
    afterHero.combatBundle = JSON.stringify(validAfterCombat);
    const rewardData = { buffClass: POISON_CLASS, sequenceBefore: 0 };

    const validContract = validateNativeLifeLinkDeathRewardTransition(
      beforeHero, afterHero, rewardData, acceptedEvents, [7], fixture.levelSnapshot
    );
    expect(validContract).toEqual({ allowExperienceChange: true, allowMonkEnergyChange: false });
    expect(isValidNativeHeroBuffTick(
      beforeHero, beforeHero, afterHero,
      { ...rewardData, buffId: 44, actorClockBefore: 9 },
      fixture.levelSnapshot, [ENTITY_ID], acceptedEvents, [7]
    )).toBe(true);

    // Cross the level-one threshold. Hero.updateHT() and item onHeroGainExp callbacks
    // are not a partial reward contract, so the whole LifeLink transition must fail closed.
    const levelUpBefore = JSON.parse(JSON.stringify(beforeHero));
    const levelUpBeforeCombat = JSON.parse(String(levelUpBefore.combatBundle));
    levelUpBeforeCombat.exp = 9;
    levelUpBefore.combatBundle = JSON.stringify(levelUpBeforeCombat);
    const levelUpAfter = JSON.parse(JSON.stringify(afterHero));
    const levelUpAfterCombat = JSON.parse(String(levelUpAfter.combatBundle));
    levelUpAfterCombat.lvl = 2;
    levelUpAfterCombat.exp = 1;
    levelUpAfter.combatBundle = JSON.stringify(levelUpAfterCombat);
    expect(validateNativeLifeLinkDeathRewardTransition(
      levelUpBefore, levelUpAfter, rewardData, acceptedEvents, [7], fixture.levelSnapshot
    )).toBeNull();

    // Even without a level-up, a reward callback that changes inventory/equipment is not
    // included in this bounded XP contract.
    const callbackAfter = JSON.parse(JSON.stringify(afterHero));
    callbackAfter.inventoryBundle = "item-callback-mutated-inventory";
    expect(isValidNativeHeroBuffTick(
      beforeHero, beforeHero, callbackAfter,
      { ...rewardData, buffId: 44, actorClockBefore: 9 },
      fixture.levelSnapshot, [ENTITY_ID], acceptedEvents, [7]
    )).toBe(false);

    // Monk's Unencumbered Spirit multiplier is explicitly outside the base-energy contract.
    const unencumberedBefore = JSON.parse(JSON.stringify(beforeHero));
    const unencumberedCombat = JSON.parse(String(unencumberedBefore.combatBundle));
    unencumberedCombat.subClass = "MONK";
    unencumberedCombat.talents_tier_1.UNENCUMBERED_SPIRIT = 1;
    unencumberedBefore.combatBundle = JSON.stringify(unencumberedCombat);
    const unencumberedAfter = JSON.parse(JSON.stringify(afterHero));
    const unencumberedAfterCombat = JSON.parse(String(unencumberedAfter.combatBundle));
    unencumberedAfterCombat.subClass = "MONK";
    unencumberedAfterCombat.talents_tier_1.UNENCUMBERED_SPIRIT = 1;
    unencumberedAfter.combatBundle = JSON.stringify(unencumberedAfterCombat);
    expect(validateNativeLifeLinkDeathRewardTransition(
      unencumberedBefore, unencumberedAfter, rewardData,
      acceptedEvents, [7], fixture.levelSnapshot
    )).toBeNull();

    // The Monk unarmed-ability tracker changes reward energy/cap semantics and is also
    // rejected until its entire callback lifecycle has a separate authoritative contract.
    const unarmedBefore = JSON.parse(JSON.stringify(beforeHero));
    const unarmedCombat = JSON.parse(String(unarmedBefore.combatBundle));
    unarmedCombat.subClass = "MONK";
    unarmedBefore.combatBundle = JSON.stringify(unarmedCombat);
    unarmedBefore.buffCount = 3;
    unarmedBefore.buff_2 = JSON.stringify({ buff: {
      __className: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MonkEnergy$MonkAbility$UnarmedAbilityTracker",
      id: 66, time: 9
    }});
    unarmedBefore.buffCooldown_2 = 0;
    const unarmedAfter = JSON.parse(JSON.stringify(afterHero));
    const unarmedAfterCombat = JSON.parse(String(unarmedAfter.combatBundle));
    unarmedAfterCombat.subClass = "MONK";
    unarmedAfter.combatBundle = JSON.stringify(unarmedAfterCombat);
    unarmedAfter.buffCount = 2;
    unarmedAfter.buff_1 = unarmedBefore.buff_2;
    unarmedAfter.buffCooldown_1 = 0;
    expect(validateNativeLifeLinkDeathRewardTransition(
      unarmedBefore, unarmedAfter, rewardData,
      acceptedEvents, [7], fixture.levelSnapshot
    )).toBeNull();
  });

  it("commits a nonlethal Poison tick and its linked Mob damage as one publisher transaction", async () => {
    const sql = new MemoryMatchRoomSql();
    const beforeHero = makeHeroBefore();
    const previousHero = JSON.parse(JSON.stringify(beforeHero));
    const afterHero = JSON.parse(JSON.stringify(beforeHero));
    afterHero.hp = 8;
    afterHero.buff_0 = JSON.stringify({ buff: {
      __className: POISON_CLASS, id: 44, time: 10, left: 8
    }});
    afterHero.buffCooldown_0 = 1;
    const afterCombat = JSON.parse(String(beforeHero.combatBundle));
    afterCombat.HP = 8;
    afterHero.combatBundle = JSON.stringify(afterCombat);

    const mobBefore = nativeMobBundle(20);
    const mobAfter = nativeMobBundle(19);
    const savedMob = {
      mobId: 7, entityId: ENTITY_ID, name: "Rat", pos: 25, hp: 20, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBefore, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
      rewardClassName: RAT_CLASS, rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
      rewardSpawningWeight: 1, rewardMonkEnergy: 1
    };
    const levelSnapshot = {
      schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
      entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson: JSON.stringify(beforeHero), nativeLevelMetadataBundle: "native-level-metadata",
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [],
      mobs: [savedMob], visitedPositions: [], mappedPositions: []
    };
    sql.roomMeta.set("levelPublisher", PLAYER_ID);
    sql.roomMeta.set("heroState:" + PLAYER_ID, JSON.stringify(previousHero));
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    sql.players.set(PLAYER_ID, {
      player_id: PLAYER_ID, pos: 9, hp: 9, ht: 20, state: "ALIVE", kills: 0, deaths: 0, score: 0
    });
    sql.mobs.set(7, { mob_id: 7, depth: 1, hp: 20, ht: 20, pos: 25 });

    const room = makeRoom(sql);
    const ws = { send: vi.fn() };
    const session = { playerId: PLAYER_ID, sessionToken: "session-token" };
    const mobDelta = {
      entityId: ENTITY_ID, actorId: 7,
      hpBefore: 20, htBefore: 20, posBefore: 25, shieldBefore: 0,
      buffsBefore: "[]", serializedBundleBefore: mobBefore,
      hpAfter: 19, htAfter: 20, posAfter: 25, shieldAfter: 0,
      buffsAfter: "[]", serializedBundleAfter: mobAfter
    };
    expect(hasCompleteNativeLevelSnapshot(levelSnapshot)).toBe(true);
    expect(isValidNativeHeroStateJson(JSON.stringify(afterHero), {
      hp: 8, ht: 20, pos: 9, shielding: 0
    })).toBe(true);
    const tickData = {
      sourceType: "BUFF_TICK", buffClass: POISON_CLASS, buffId: 44,
      actorClockBefore: 9, sequenceBefore: 0,
      heroStateBeforeJson: JSON.stringify(beforeHero),
      secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta] })
    };
    const parsedMobPayload = parseAndValidateNativeLifeLinkMobDeltas(
      tickData.secondaryMobDeltas, levelSnapshot.mobs, [ENTITY_ID], 1024, 32);
    expect(parsedMobPayload).not.toBeNull();
    const linkedIds = nativeHeroBuffLifeLinkMobEntityIds(JSON.stringify(beforeHero), levelSnapshot, []);
    expect(linkedIds).toEqual([ENTITY_ID]);
    const mobEvents = buildNativeLifeLinkMobDamageEvents(parsedMobPayload, levelSnapshot.mobs, PLAYER_ID, 0);
    expect(mobEvents).not.toBeNull();
    expect(isValidNativeHeroBuffTick(
      JSON.stringify(previousHero), JSON.stringify(beforeHero), JSON.stringify(afterHero),
      tickData, levelSnapshot, linkedIds, mobEvents, []
    )).toBe(true);

    await room.handleAction(ws, actionMessage("lifelink-poison-buff-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(afterHero),
      data: {
        ...tickData
      }
    }), session);

    const firstResponse = JSON.parse(String(ws.send.mock.calls[0][0]));
    if (firstResponse.messageType !== "ACTION_ACCEPTED") {
      throw new Error("Nonlethal Poison LifeLink response: " + JSON.stringify(firstResponse));
    }
    expect(sql.events).toHaveLength(1);
    expect(sql.events[0].event_type).toBe("HERO_BUFF_TICKED");
    const event = JSON.parse(String(sql.events[0].payload));
    expect(event.nativeLifeLinkAtomicBatch).toBe(true);
    expect(event.secondaryMobDeltas.deltas).toHaveLength(1);
    expect(sql.mobs.get(7)).toMatchObject({ hp: 19, ht: 20, pos: 25 });
    const savedLevel = JSON.parse(String(sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs[0]).toMatchObject({ hp: 19, ht: 20, pos: 25 });
    expect(savedLevel.mobs[0].serializedBundle).toBe(mobAfter);
    expect(sql.players.get(PLAYER_ID)).toMatchObject({ hp: 8, ht: 20, pos: 9, state: "ALIVE" });
    const storedHero = JSON.parse(String(sql.roomMeta.get("heroState:" + PLAYER_ID)));
    expect(storedHero.hp).toBe(8);
    expect(JSON.parse(String(storedHero.buff_0)).buff).toMatchObject({ time: 10, left: 8 });
    expect(sql.rewardClaims.size).toBe(0);
    expect(room.currentSequence).toBe(1);

    // The accepted Hero Buff sequence and new Mob pre-state make the same batch stale,
    // even when the client retries it with a fresh request ID.
    await room.handleAction(ws, actionMessage("lifelink-poison-buff-002", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(afterHero),
      data: {
        sourceType: "BUFF_TICK", buffClass: POISON_CLASS, buffId: 44,
        actorClockBefore: 9, sequenceBefore: 0,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta] })
      }
    }), session);

    expect(JSON.parse(String(ws.send.mock.calls.at(-1)?.[0])).messageType).toBe("ERROR");
    expect(sql.events).toHaveLength(1);
    expect(sql.mobs.get(7)).toMatchObject({ hp: 19, ht: 20, pos: 25 });
    expect(sql.players.get(PLAYER_ID)).toMatchObject({ hp: 8, state: "ALIVE" });
    expect(room.currentSequence).toBe(1);
  });

  it("rejects non-publisher LifeLink Mob mutations without changing either authoritative state", async () => {
    const fixture = makeNonlethalPoisonFixture();
    fixture.sql.roomMeta.set("levelPublisher", "different-level-publisher-002");

    await fixture.room.handleAction(fixture.ws, actionMessage("lifelink-nonpublisher-forged-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(fixture.afterHero),
      data: fixture.tickData
    }), fixture.session);

    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("BUFF_TICK_MOB_AUTHORITY_REQUIRED");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    const savedLevel = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs[0]).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    expect(savedLevel.mobs[0].serializedBundle).toBe(fixture.mobBefore);
    expect(fixture.sql.players.get(PLAYER_ID)).toMatchObject({ hp: 9, state: "ALIVE", deaths: 0 });
    expect(JSON.parse(String(fixture.sql.roomMeta.get("heroState:" + PLAYER_ID))).hp).toBe(9);
    expect(fixture.sql.rewardClaims.size).toBe(0);
    expect(fixture.room.currentSequence).toBe(0);
  });

  it("rejects a non-publisher LifeLink Poison tick even when its local Mob delta is empty", async () => {
    const fixture = makeNonlethalPoisonFixture();
    fixture.sql.roomMeta.set("levelPublisher", "different-level-publisher-002");
    const tickData = {
      ...fixture.tickData,
      secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [] })
    };

    await fixture.room.handleAction(fixture.ws, actionMessage("lifelink-nonpublisher-empty-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(fixture.afterHero),
      data: tickData
    }), fixture.session);

    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("BUFF_TICK_MOB_AUTHORITY_REQUIRED");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    const savedLevel = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs[0]).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    expect(savedLevel.mobs[0].serializedBundle).toBe(fixture.mobBefore);
    expect(fixture.sql.players.get(PLAYER_ID)).toMatchObject({ hp: 9, state: "ALIVE", deaths: 0 });
    expect(JSON.parse(String(fixture.sql.roomMeta.get("heroState:" + PLAYER_ID))).hp).toBe(9);
    expect(fixture.sql.rewardClaims.size).toBe(0);
    expect(fixture.room.currentSequence).toBe(0);
  });

  it("rolls back a nonlethal Hero and Mob Poison batch when its final event insert fails", async () => {
    const fixture = makeNonlethalPoisonFixture();
    fixture.sql.failEventInsert = true;

    await expect(fixture.room.handleAction(fixture.ws, actionMessage("lifelink-poison-buff-rollback-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(fixture.afterHero),
      data: fixture.tickData
    }), fixture.session)).rejects.toThrow("forced event insert failure");

    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.size).toBe(0);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    const savedLevel = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs[0]).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    expect(savedLevel.mobs[0].serializedBundle).toBe(fixture.mobBefore);
    expect(fixture.sql.players.get(PLAYER_ID)).toMatchObject({ hp: 9, state: "ALIVE", deaths: 0 });
    expect(JSON.parse(String(fixture.sql.roomMeta.get("heroState:" + PLAYER_ID))).hp).toBe(9);
    expect(fixture.sql.rewardClaims.size).toBe(0);
    expect(fixture.sql.mobUpdates).toBe(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
    expect(fixture.ws.send).not.toHaveBeenCalled();
  });

  it("returns a correlated ERROR after rolling back a failed Poison LifeLink transaction", async () => {
    const fixture = makeNonlethalPoisonFixture();
    fixture.sql.failEventInsert = true;
    const requestId = "lifelink-poison-websocket-rollback-001";
    const ws = {
      send: vi.fn(),
      deserializeAttachment: () => fixture.session
    };

    await fixture.room.webSocketMessage(ws, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(fixture.afterHero),
      data: fixture.tickData
    })));

    expect(ws.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(response.requestId).toBe(requestId);
    expect(response.sequence).toBe(0);
    expect(JSON.parse(String(response.payloadJson)).error).toBe("forced event insert failure");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.size).toBe(0);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    const savedLevel = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs[0]).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    expect(savedLevel.mobs[0].serializedBundle).toBe(fixture.mobBefore);
    expect(fixture.sql.players.get(PLAYER_ID)).toMatchObject({ hp: 9, state: "ALIVE", deaths: 0 });
    expect(JSON.parse(String(fixture.sql.roomMeta.get("heroState:" + PLAYER_ID))).hp).toBe(9);
    expect(fixture.sql.rewardClaims.size).toBe(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
  });

  it("does not publish ACTION_ACCEPTED or events when a post-write transactional hook throws", async () => {
    const fixture = makeNonlethalPoisonFixture();
    const broadcast = vi.fn();
    const broadcastWithFOV = vi.fn();
    fixture.room.broadcast = broadcast;
    fixture.room.broadcastWithFOV = broadcastWithFOV;
    fixture.room.checkMatchEndCondition = vi.fn(() => {
      throw new Error("forced post-write match-end failure");
    });
    const ws = {
      send: vi.fn(),
      deserializeAttachment: () => fixture.session
    };
    const requestId = "lifelink-poison-post-write-rollback-001";

    await fixture.room.webSocketMessage(ws, JSON.stringify(actionMessage(requestId, {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(fixture.afterHero),
      data: fixture.tickData
    })));

    expect(ws.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(response.requestId).toBe(requestId);
    expect(response.sequence).toBe(0);
    expect(JSON.parse(String(response.payloadJson)).error).toBe("forced post-write match-end failure");

    // No external success/event may escape before the SQL transaction commits.
    expect(broadcast).not.toHaveBeenCalled();
    expect(broadcastWithFOV).not.toHaveBeenCalled();
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.size).toBe(0);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    const savedLevel = JSON.parse(String(fixture.sql.roomMeta.get("levelSnapshot:1")));
    expect(savedLevel.mobs[0]).toMatchObject({ hp: 20, ht: 20, pos: 25 });
    expect(savedLevel.mobs[0].serializedBundle).toBe(fixture.mobBefore);
    expect(fixture.sql.players.get(PLAYER_ID)).toMatchObject({ hp: 9, state: "ALIVE", deaths: 0 });
    expect(JSON.parse(String(fixture.sql.roomMeta.get("heroState:" + PLAYER_ID))).hp).toBe(9);
    expect(fixture.sql.rewardClaims.size).toBe(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
    expect(fixture.room.gameStatus).toBe("PLAYING");
  });

  it("flushes accepted ACTION and FOV event only after the Poison transaction commits", async () => {
    const fixture = makeNonlethalPoisonFixture();
    const order: string[] = [];
    fixture.room.broadcastWithFOV = vi.fn(() => { order.push("broadcast"); });
    const ws = {
      send: vi.fn((_message: string) => { order.push("accepted"); }),
      deserializeAttachment: () => fixture.session
    };

    await fixture.room.webSocketMessage(ws, JSON.stringify(actionMessage("lifelink-poison-after-commit-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(fixture.afterHero),
      data: fixture.tickData
    })));

    expect(ws.send).toHaveBeenCalledTimes(1);
    expect(JSON.parse(String(ws.send.mock.calls[0][0])).messageType).toBe("ACTION_ACCEPTED");
    expect(fixture.room.broadcastWithFOV).toHaveBeenCalledTimes(1);
    expect(fixture.room.broadcastWithFOV.mock.calls[0][3]).toBe(ws);
    expect(order).toEqual(["accepted", "broadcast"]);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.mobs.get(7)).toMatchObject({ hp: 19, ht: 20, pos: 25 });
    expect(fixture.sql.players.get(PLAYER_ID)).toMatchObject({ hp: 8, state: "ALIVE" });
    expect(fixture.room.currentSequence).toBe(1);
  });

  it("rejects a LifeLink death batch that adds a heap outside every dead Mob cell", async () => {
    const sql = new MemoryMatchRoomSql();
    const beforeHero = makeHeroBefore();
    const mobBundle = nativeMobBundle(1);
    const savedMob = {
      mobId: 7, entityId: ENTITY_ID, name: "Rat", pos: 25, hp: 1, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundle, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
      rewardClassName: RAT_CLASS, rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
      rewardSpawningWeight: 1, rewardMonkEnergy: 1
    };
    sql.roomMeta.set("levelPublisher", PLAYER_ID);
    sql.roomMeta.set("heroState:" + PLAYER_ID, JSON.stringify(beforeHero));
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify({
      depth: 1, width: 32, height: 32, branch: 0, locked: false,
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heaps: [], mobs: [savedMob]
    }));
    sql.players.set(PLAYER_ID, {
      player_id: PLAYER_ID, pos: 9, hp: 9, ht: 20, state: "ALIVE", kills: 0, deaths: 0, score: 0
    });
    sql.mobs.set(7, { mob_id: 7, depth: 1, hp: 1, ht: 20, pos: 25 });

    const room = makeRoom(sql);
    const ws = { send: vi.fn() };
    const session = { playerId: PLAYER_ID, sessionToken: "session-token" };
    const heroDeath = makeHeroAfterDeath(beforeHero);
    const mobDelta = {
      entityId: ENTITY_ID, actorId: 7,
      hpBefore: 1, htBefore: 20, posBefore: 25, shieldBefore: 0,
      buffsBefore: "[]", hpAfter: 0, htAfter: 20, posAfter: 25, shieldAfter: 0,
      buffsAfter: "[]", serializedBundleAfter: mobBundle
    };
    const unrelatedHeap = {
      pos: 100, type: "HEAP", seen: false, haunted: false,
      hidden: false, autoExplored: false, items: []
    };

    await room.handleAction(ws, actionMessage("lifelink-atomic-forged-loot-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9,
        targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        sequenceBefore: 0, actorClockBefore: 9, buffClass: POISON_CLASS, buffId: 44,
        secondaryMobDeltas: JSON.stringify({
          complete: true, deltas: [mobDelta], heaps: [unrelatedHeap]
        })
      }
    }), session);

    expect(JSON.parse(String(ws.send.mock.calls[0][0])).messageType).toBe("ERROR");
    expect(sql.events).toHaveLength(0);
    expect(sql.mobs.get(7)).toMatchObject({ hp: 1, ht: 20, pos: 25 });
    expect(JSON.parse(String(sql.roomMeta.get("levelSnapshot:1"))).mobs).toHaveLength(1);
    expect(JSON.parse(String(sql.roomMeta.get("levelSnapshot:1"))).heaps).toEqual([]);
    expect(sql.players.get(PLAYER_ID)).toMatchObject({ hp: 9, state: "ALIVE", deaths: 0 });
    expect(sql.rewardClaims.size).toBe(0);
  });

  it("rolls back Mob death, Hero death, heaps and reward claims when the final event insert fails", async () => {
    const sql = new MemoryMatchRoomSql();
    const beforeHero = makeHeroBefore();
    const mobBundle = nativeMobBundle(1);
    const savedMob = {
      mobId: 7, entityId: ENTITY_ID, name: "Rat", pos: 25, hp: 1, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundle, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
      rewardClassName: RAT_CLASS, rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
      rewardSpawningWeight: 1, rewardMonkEnergy: 1
    };
    const levelSnapshot = {
      depth: 1, width: 32, height: 32, branch: 0, locked: false,
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heaps: [], mobs: [savedMob]
    };
    sql.roomMeta.set("levelPublisher", PLAYER_ID);
    sql.roomMeta.set("heroState:" + PLAYER_ID, JSON.stringify(beforeHero));
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    sql.players.set(PLAYER_ID, {
      player_id: PLAYER_ID, pos: 9, hp: 9, ht: 20, state: "ALIVE", kills: 0, deaths: 0, score: 0
    });
    sql.mobs.set(7, { mob_id: 7, depth: 1, hp: 1, ht: 20, pos: 25 });

    const room = makeRoom(sql);
    const ws = { send: vi.fn() };
    const session = { playerId: PLAYER_ID, sessionToken: "session-token" };
    const heroDeath = makeHeroAfterDeath(beforeHero);
    const mobDelta = {
      entityId: ENTITY_ID, actorId: 7,
      hpBefore: 1, htBefore: 20, posBefore: 25, shieldBefore: 0,
      buffsBefore: "[]", hpAfter: 0, htAfter: 20, posAfter: 25, shieldAfter: 0,
      buffsAfter: "[]", serializedBundleAfter: mobBundle
    };
    sql.failEventInsert = true;

    await expect(room.handleAction(ws, actionMessage("lifelink-atomic-death-fail-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9,
        targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        sequenceBefore: 0, actorClockBefore: 9, buffClass: POISON_CLASS, buffId: 44,
        secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta], heaps: [] })
      }
    }), session)).rejects.toThrow("forced event insert failure");

    expect(sql.events).toHaveLength(0);
    expect(sql.mobs.get(7)).toMatchObject({ hp: 1, ht: 20, pos: 25 });
    expect(JSON.parse(String(sql.roomMeta.get("levelSnapshot:1"))).mobs).toHaveLength(1);
    expect(sql.players.get(PLAYER_ID)).toMatchObject({ hp: 9, ht: 20, pos: 9, state: "ALIVE", deaths: 0 });
    expect(JSON.parse(String(sql.roomMeta.get("heroState:" + PLAYER_ID))).hp).toBe(9);
    expect(sql.rewardClaims.size).toBe(0);
    expect(sql.rewardClaimInsertAttempts).toBe(0);
    expect(room.currentSequence).toBe(0);
    expect(room.worldTime).toBe(0);
    expect(ws.send).not.toHaveBeenCalled();
  });

  it("commits the linked Mob event before Hero death and claims its reward once", async () => {
    const sql = new MemoryMatchRoomSql();
    const beforeHero = makeHeroBefore();
    const mobBundle = nativeMobBundle(1);
    const savedMob = {
      mobId: 7, entityId: ENTITY_ID, name: "Rat", pos: 25, hp: 1, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundle, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
      rewardClassName: RAT_CLASS, rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
      rewardSpawningWeight: 1, rewardMonkEnergy: 1
    };
    sql.roomMeta.set("levelPublisher", PLAYER_ID);
    sql.roomMeta.set("heroState:" + PLAYER_ID, JSON.stringify(beforeHero));
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify({
      depth: 1, width: 32, height: 32, branch: 0, locked: false,
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heaps: [], mobs: [savedMob]
    }));
    sql.players.set(PLAYER_ID, {
      player_id: PLAYER_ID, pos: 9, hp: 9, ht: 20, state: "ALIVE", kills: 0, deaths: 0, score: 0
    });
    sql.mobs.set(7, { mob_id: 7, depth: 1, hp: 1, ht: 20, pos: 25 });

    const room = makeRoom(sql);
    const ws = { send: vi.fn() };
    const session = { playerId: PLAYER_ID, sessionToken: "session-token" };
    const mobDelta = {
      entityId: ENTITY_ID, hpBefore: 1, htBefore: 20, posBefore: 25, shieldBefore: 0,
      buffsBefore: "[]", hpAfter: 0, htAfter: 20, posAfter: 25, shieldAfter: 0,
      buffsAfter: "[]", serializedBundleAfter: mobBundle
    };

    await room.handleAction(ws, actionMessage("lifelink-mob-death-001", {
      action: "SYNC_MOB_STATE",
      data: {
        entityId: ENTITY_ID, sourceClass: LIFE_LINK_CLASS, combatSchemaVersion: 1,
        combatDepth: 1, engineDamageResult: true,
        hpBefore: 1, htBefore: 20, posBefore: 25, shieldBefore: 0, buffsBefore: "[]",
        hpAfter: 0, htAfter: 20, posAfter: 25, shieldAfter: 0, buffsAfter: "[]",
        serializedBundleAfter: mobBundle, secondaryMobDeltas: { complete: true, deltas: [] },
        heaps: []
      }
    }), session);

    expect(sql.events).toHaveLength(1);
    expect(sql.events[0].event_type).toBe("CHAR_DAMAGED");
    expect(JSON.parse(String(sql.events[0].payload)).nativeActorId).toBe(7);
    expect(sql.mobs.has(7)).toBe(false);
    expect(JSON.parse(String(sql.roomMeta.get("levelSnapshot:1"))).mobs).toHaveLength(0);
    expect(sql.mobDeletes).toBe(1);
    expect(sql.rewardClaims.size).toBe(0);

    // A second request UUID cannot repeat the already-committed native Mob death.
    await room.handleAction(ws, actionMessage("lifelink-mob-death-002", {
      action: "SYNC_MOB_STATE",
      data: {
        entityId: ENTITY_ID, sourceClass: LIFE_LINK_CLASS, combatSchemaVersion: 1,
        combatDepth: 1, engineDamageResult: true,
        hpBefore: 1, htBefore: 20, posBefore: 25, shieldBefore: 0, buffsBefore: "[]",
        hpAfter: 0, htAfter: 20, posAfter: 25, shieldAfter: 0, buffsAfter: "[]",
        serializedBundleAfter: mobBundle, secondaryMobDeltas: { complete: true, deltas: [] },
        heaps: []
      }
    }), session);
    expect(JSON.parse(String(ws.send.mock.calls[1][0])).messageType).toBe("ERROR");
    expect(sql.events).toHaveLength(1);
    expect(sql.mobDeletes).toBe(1);

    const heroDeath = makeHeroAfterDeath(beforeHero);
    await room.handleAction(ws, actionMessage("lifelink-hero-death-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9,
        targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs
      }
    }), session);

    expect(JSON.parse(String(ws.send.mock.calls.at(-1)?.[0])))
      .toMatchObject({ messageType: "ACTION_ACCEPTED" });
    expect(sql.events).toHaveLength(2);
    expect(sql.events.map(event => event.event_type)).toEqual(["CHAR_DAMAGED", "PLAYER_DAMAGED"]);
    const heroEvent = JSON.parse(String(sql.events[1].payload));
    expect(heroEvent.nativeLifeLinkDeathEntityIds).toEqual([ENTITY_ID]);
    expect(sql.players.get(PLAYER_ID)).toMatchObject({ hp: 0, ht: 20, pos: 9, state: "SPECTATOR", deaths: 1 });
    const storedHero = JSON.parse(String(sql.roomMeta.get("heroState:" + PLAYER_ID)));
    expect(JSON.parse(String(storedHero.combatBundle)).exp).toBe(2);
    expect(storedHero.buffCount).toBe(1);
    expect(sql.rewardClaims).toEqual(new Set(["mob-kill:1:" + ENTITY_ID]));
    expect(sql.rewardClaimInsertAttempts).toBe(1);
    expect(sql.mobDeletes).toBe(1);

    // Same request ID is idempotent; a new request ID cannot replay a dead Hero's old Mob event.
    const acceptedCount = ws.send.mock.calls.length;
    await room.handleAction(ws, actionMessage("lifelink-hero-death-001", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9, targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs
      }
    }), session);
    expect(ws.send).toHaveBeenCalledTimes(acceptedCount + 1);
    expect(JSON.parse(String(ws.send.mock.calls[acceptedCount][0])).messageType).toBe("ACTION_ACCEPTED");
    expect(sql.events).toHaveLength(2);
    expect(sql.rewardClaimInsertAttempts).toBe(1);

    await room.handleAction(ws, actionMessage("lifelink-hero-death-002", {
      action: "SYNC_HERO_STATE",
      heroStateJson: JSON.stringify(heroDeath.state),
      data: {
        sourceType: "ENVIRONMENT", sourceClass: POISON_CLASS, engineDamageResult: true,
        targetHpBefore: 9, targetHtBefore: 20, targetHp: 0, targetHt: 20,
        targetPosBefore: 9, targetPosAfter: 9, targetShieldBefore: 0, targetShieldAfter: 0,
        targetState: "DEAD", damage: 9, effectiveDamage: 9,
        targetBuffsBefore: heroDeath.targetBuffsBefore, targetBuffs: heroDeath.targetBuffs
      }
    }), session);
    expect(JSON.parse(String(ws.send.mock.calls.at(-1)?.[0])).messageType).toBe("ERROR");
    expect(sql.events).toHaveLength(2);
    expect(sql.rewardClaims.size).toBe(1);
    expect(sql.rewardClaimInsertAttempts).toBe(1);
    expect(sql.players.get(PLAYER_ID)?.deaths).toBe(1);
  });
});


describe("Phase 11-A event ordering and replay characterization", () => {
  function makeReconnectFixture(currentSequence: number, retainedEvents: Row[]) {
    const fixture = makeNonlethalPoisonFixture();
    const player = fixture.sql.players.get(PLAYER_ID)!;
    player.session_token = fixture.session.sessionToken;
    // The reconnect handler runs after the new WebSocket has been accepted and marked connected.
    player.connected = 1;
    fixture.sql.roomMeta.set("levelPublisher", "another-publisher-002");
    fixture.sql.events = retainedEvents.map(event => ({ ...event }));
    fixture.room.currentSequence = currentSequence;
    (fixture.room as any).connectedPlayerIds = () => new Set([PLAYER_ID]);
    (fixture.room as any).getCurrentLevelSnapshot = () => ({
      schemaVersion: 1,
      depth: 1,
      branch: 0,
      width: 32,
      height: 32,
      tiles: []
    });
    return {
      ...fixture,
      ws: { send: vi.fn() },
      reconnectMessage: {
        protocolVersion: "1.0.0",
        messageType: "RECONNECT",
        payloadJson: JSON.stringify({ lastSequence: 0 })
      }
    };
  }

  it("characterizes the inclusive 50-event reconnect replay window", async () => {
    const rows = Array.from({ length: 50 }, (_, index) => ({
      sequence: index + 1,
      sender_id: "publisher-player-002",
      event_type: "PLAYER_MOVED",
      payload: JSON.stringify({ pos: index + 10 })
    }));
    const fixture = makeReconnectFixture(50, rows);

    await (fixture.room as any).handleReconnect(fixture.ws, fixture.reconnectMessage, fixture.session);

    expect(fixture.ws.send).toHaveBeenCalledTimes(2);
    const replay = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(replay.messageType).toBe("EVENT_BATCH");
    expect(JSON.parse(String(replay.payloadJson)).map((event: Row) => event.sequence))
      .toEqual(Array.from({ length: 50 }, (_, index) => index + 1));
    expect(JSON.parse(String(fixture.ws.send.mock.calls[1][0])).messageType)
      .toBe("LEVEL_PUBLISHER_CHANGED");
  });

  it("falls back to a full snapshot when the replay cursor is ahead of the room sequence", async () => {
    const fixture = makeReconnectFixture(3, [
      { sequence: 1, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" },
      { sequence: 2, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" },
      { sequence: 3, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" }
    ]);
    fixture.reconnectMessage.payloadJson = JSON.stringify({ lastSequence: 4 });

    await (fixture.room as any).handleReconnect(fixture.ws, fixture.reconnectMessage, fixture.session);

    expect(JSON.parse(String(fixture.ws.send.mock.calls[0][0])).messageType).toBe("SNAPSHOT");
  });

  it("falls back to a full snapshot for PvP reconnects with recipient-filtered event history", async () => {
    const fixture = makeReconnectFixture(2, [
      { sequence: 1, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" },
      { sequence: 2, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" }
    ]);
    fixture.room.gameMode = "PVP_ARENA";

    await (fixture.room as any).handleReconnect(fixture.ws, fixture.reconnectMessage, fixture.session);

    expect(JSON.parse(String(fixture.ws.send.mock.calls[0][0])).messageType).toBe("SNAPSHOT");
  });

  it("characterizes full-snapshot fallback when reconnect gap exceeds 50 events", async () => {
    const rows = Array.from({ length: 51 }, (_, index) => ({
      sequence: index + 1,
      sender_id: "publisher-player-002",
      event_type: "PLAYER_MOVED",
      payload: JSON.stringify({ pos: index + 10 })
    }));
    const fixture = makeReconnectFixture(51, rows);

    await (fixture.room as any).handleReconnect(fixture.ws, fixture.reconnectMessage, fixture.session);

    expect(fixture.ws.send).toHaveBeenCalledTimes(2);
    const snapshot = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(snapshot.messageType).toBe("SNAPSHOT");
    expect(snapshot.sequence).toBe(51);
    expect(JSON.parse(String(snapshot.payloadJson)).sequence).toBe(51);
    expect(JSON.parse(String(fixture.ws.send.mock.calls[1][0])).messageType)
      .toBe("LEVEL_PUBLISHER_CHANGED");
  });

  it("characterizes full-snapshot fallback when retained event rows do not fill the reconnect gap", async () => {
    const fixture = makeReconnectFixture(3, [
      { sequence: 2, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" },
      { sequence: 3, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" }
    ]);

    await (fixture.room as any).handleReconnect(fixture.ws, fixture.reconnectMessage, fixture.session);

    const snapshot = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(snapshot.messageType).toBe("SNAPSHOT");
    expect(snapshot.sequence).toBe(3);
  });

  it("returns SNAPSHOT_TOO_LARGE when reconnect fallback cannot fit the bounded wire budget", async () => {
    const fixture = makeReconnectFixture(51, []);
    fixture.room.buildSnapshotMessage = vi.fn(() => {
      throw new Error("SNAPSHOT_TOO_LARGE");
    });

    await (fixture.room as any).handleReconnect(fixture.ws, fixture.reconnectMessage, fixture.session);

    expect(fixture.ws.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("SNAPSHOT_TOO_LARGE");
  });

  it("characterizes RESYNC as a full SNAPSHOT response rather than incremental EVENT_BATCH", async () => {
    const fixture = makeReconnectFixture(2, [
      { sequence: 1, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" },
      { sequence: 2, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" }
    ]);
    const ws = {
      send: fixture.ws.send,
      deserializeAttachment: () => fixture.session
    };
    await (fixture.room as any).webSocketMessage(ws, JSON.stringify({
      protocolVersion: "1.0.0",
      messageType: "RESYNC",
      requestId: "phase11a-resync-request-001",
      payloadJson: "{}"
    }));

    expect(fixture.ws.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("SNAPSHOT");
    const payload = JSON.parse(String(response.payloadJson));
    expect(payload.sequence).toBe(2);
    expect(payload.events.map((event: Row) => event.sequence)).toEqual([1, 2]);
  });

  it("keeps RESYNC available after MATCH_END and returns the persisted terminal Snapshot", async () => {
    const fixture = makeReconnectFixture(2, [
      { sequence: 1, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" },
      { sequence: 2, sender_id: "publisher-player-002", event_type: "PLAYER_MOVED", payload: "{}" }
    ]);
    fixture.room.gameStatus = "ENDED";
    fixture.sql.roomMeta.set("gameStatus", "ENDED");
    const matchResult = { gameMode: "PVP_ARENA", reason: "SCORE_LIMIT", winnerPlayerId: "publisher-player-002" };
    fixture.sql.roomMeta.set("matchResult", JSON.stringify(matchResult));
    const ws = { send: fixture.ws.send, deserializeAttachment: () => fixture.session };

    await (fixture.room as any).webSocketMessage(ws, JSON.stringify({
      protocolVersion: "1.0.0",
      messageType: "RESYNC",
      requestId: "phase18b-terminal-resync-001",
      payloadJson: "{}"
    }));

    expect(fixture.ws.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("SNAPSHOT");
    const snapshot = JSON.parse(String(response.payloadJson));
    expect(snapshot.sequence).toBe(2);
    expect(snapshot.matchResult).toEqual(matchResult);
  });

  it("keeps LifeLink proof history in SQLite but limits full SNAPSHOT replay to the newest 200 rows", async () => {
    const rows = Array.from({ length: 515 }, (_, index) => ({
      sequence: index + 1,
      sender_id: "publisher-player-002",
      event_type: index < 2 ? (index === 0 ? "HERO_BUFF_TICKED" : "PLAYER_DAMAGED") : "CHAR_DAMAGED",
      payload: JSON.stringify({ evidenceIndex: index })
    }));
    const fixture = makeReconnectFixture(rows.length, rows);
    const ws = {
      send: fixture.ws.send,
      deserializeAttachment: () => fixture.session
    };

    await (fixture.room as any).webSocketMessage(ws, JSON.stringify({
      protocolVersion: "1.0.0",
      messageType: "RESYNC",
      requestId: "phase14a-replay-window-001",
      payloadJson: "{}"
    }));

    expect(fixture.ws.send).toHaveBeenCalledTimes(1);
    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("SNAPSHOT");
    const payload = JSON.parse(String(response.payloadJson));
    expect(payload.events).toHaveLength(200);
    expect(payload.events.map((event: Row) => event.sequence)).toEqual(
      Array.from({ length: 200 }, (_, index) => index + 316)
    );
    expect(payload.events.every((event: Row) => event.event_type === "CHAR_DAMAGED")).toBe(true);
    expect(fixture.sql.events).toHaveLength(515);
  });
  it("rejects same-player requestId reuse with a different action or payload", () => {
    const fixture = makeNonlethalPoisonFixture();
    const requestId = "phase11a-reused-request-001";
    const original = actionMessage(requestId, {
      action: "MOVE", data: { to: 17 }, heroStateJson: JSON.stringify({ hp: 20, pos: 9 })
    });
    fixture.sql.processedActions.set(requestId, {
      request_id: requestId, player_id: PLAYER_ID, sequence: 7, result_json: JSON.stringify({ accepted: true }),
      request_fingerprint: requestPayloadFingerprint(original.payloadJson)
    });
    fixture.room.currentSequence = 12;
    const changed = actionMessage(requestId, {
      action: "ATTACK", data: { targetType: "MOB", targetId: "different-target", damage: 999 },
      heroStateJson: JSON.stringify({ hp: 1, pos: 31 })
    });
    (fixture.room as any).handleActionInTransaction(fixture.ws, changed, fixture.session);
    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("REQUEST_ID_CONFLICT");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(12);
  });

  it("returns a correlated error when replaying a native mutation cancelled by publisher handoff", () => {
    const fixture = makeNonlethalPoisonFixture();
    const requestId = "phase21c1i-cancelled-native-request";
    const original = actionMessage(requestId, {
      action: "INTERACT", data: { from: 9, targetPos: 17 }, heroStateJson: "{}"
    });
    fixture.sql.processedActions.set(requestId, {
      request_id: requestId, player_id: PLAYER_ID, sequence: 7,
      result_json: JSON.stringify({
        status: "CANCELLED", sequence: 7, error: "NATIVE_MUTATION_PUBLISHER_CHANGED"
      }),
      request_fingerprint: requestPayloadFingerprint(original.payloadJson)
    });
    fixture.room.currentSequence = 12;

    (fixture.room as any).handleActionInTransaction(fixture.ws, original, fixture.session);

    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(response.requestId).toBe(requestId);
    expect(response.sequence).toBe(12);
    expect(JSON.parse(String(response.payloadJson)).error).toBe("NATIVE_MUTATION_PUBLISHER_CHANGED");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(12);
  });
  it("migrates processed action fingerprints idempotently without dropping legacy receipts", () => {
    const fixture = makeNonlethalPoisonFixture();
    fixture.sql.processedActions.set("legacy-request-001", {
      request_id: "legacy-request-001", player_id: PLAYER_ID, sequence: 4, result_json: "{}"
    });

    (fixture.room as any).migrateProcessedActions();
    (fixture.room as any).migrateProcessedActions();

    expect(fixture.sql.processedActionColumns).toContain("request_fingerprint");
    expect(fixture.sql.processedActionColumns).toContain("authority_id");
    expect(fixture.sql.processedActionColumns).toContain("completion_fingerprint");
    expect(fixture.sql.processedActions.get("legacy-request-001")).toMatchObject({
      request_id: "legacy-request-001", player_id: PLAYER_ID, sequence: 4, result_json: "{}"
    });
  });

  it("classifies exact delegated combat completion separately from the original request", () => {
    const originalFingerprint = requestPayloadFingerprint({
      action: "ATTACK", data: { targetType: "MOB", targetId: "mob-0001" }
    })!;
    const completionFingerprint = requestPayloadFingerprint({
      action: "SYNC_MOB_STATE", data: { combatRequestId: "delegated-request-001", hpAfter: 9 }
    })!;
    const existing = {
      player_id: "attacker-player", request_fingerprint: originalFingerprint,
      authority_id: "publisher-player", completion_fingerprint: completionFingerprint
    };

    expect(classifyRequestReplay(existing, "attacker-player", originalFingerprint)).toBe("REPLAY");
    expect(classifyRequestReplay(existing, "publisher-player", completionFingerprint)).toBe("REPLAY");
    expect(classifyRequestReplay(existing, "publisher-player", originalFingerprint)).toBe("CONFLICT");
    expect(classifyRequestReplay(existing, "attacker-player", completionFingerprint)).toBe("CONFLICT");
    expect(classifyRequestReplay(existing, "different-player", originalFingerprint)).toBe("CONFLICT");
  });

  it("replays the exact original request when object key order differs", () => {
    const fixture = makeNonlethalPoisonFixture();
    const requestId = "phase11b-exact-replay-request-001";
    const original = actionMessage(requestId, {
      action: "MOVE", data: { to: 17, from: 9 }, heroStateJson: "{}"
    });
    const result = JSON.stringify({ status: "ACCEPTED", sequence: 7, eventType: "PLAYER_MOVED" });
    fixture.sql.processedActions.set(requestId, {
      request_id: requestId, player_id: PLAYER_ID, sequence: 7, result_json: result,
      request_fingerprint: requestPayloadFingerprint(original.payloadJson)
    });
    const payload = JSON.parse(original.payloadJson);
    const reordered = { ...original, payloadJson: JSON.stringify({
      heroStateJson: payload.heroStateJson, data: payload.data, action: payload.action
    }) };
    (fixture.room as any).handleActionInTransaction(fixture.ws, reordered, fixture.session);
    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ACTION_ACCEPTED");
    expect(response.sequence).toBe(7);
    expect(response.payloadJson).toBe(result);
    expect(fixture.sql.events).toHaveLength(0);
  });

  it("rejects requestId reuse from another authenticated player", () => {
    const fixture = makeNonlethalPoisonFixture();
    const requestId = "phase11b-cross-player-request-001";
    const original = actionMessage(requestId, { action: "MOVE", data: { to: 17 }, heroStateJson: "{}" });
    fixture.sql.processedActions.set(requestId, {
      request_id: requestId, player_id: PLAYER_ID, sequence: 7, result_json: "{}",
      request_fingerprint: requestPayloadFingerprint(original.payloadJson)
    });
    const other = { ...fixture.session, playerId: "different-player-002" };
    (fixture.room as any).handleActionInTransaction(fixture.ws, original, other);
    const response = JSON.parse(String(fixture.ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("REQUEST_ID_CONFLICT");
    expect(fixture.sql.events).toHaveLength(0);
  });

  it("concurrent first-time exact requests commit one sequence, event and world-time charge", async () => {
    const fixture = makeNonlethalPoisonFixture();
    const requestId = "phase11b-concurrent-retry-001";
    const payload = {
      action: "MOVE",
      data: { from: 9, to: 10, depth: 1, engineActionCost: 1 },
      heroStateJson: JSON.stringify(fixture.beforeHero)
    };
    const original = actionMessage(requestId, payload);

    await Promise.all([
      (fixture.room as any).handleAction(fixture.ws, original, fixture.session),
      (fixture.room as any).handleAction(fixture.ws, original, fixture.session)
    ]);

    expect(fixture.room.currentSequence).toBe(1);
    expect(fixture.room.worldTime).toBe(1);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0].sequence).toBe(1);
    expect(fixture.sql.processedActions.size).toBe(1);
    expect(fixture.sql.processedActions.get(requestId)?.request_fingerprint)
      .toBe(requestPayloadFingerprint(original.payloadJson));
    expect(fixture.ws.send).toHaveBeenCalledTimes(2);
    expect(fixture.ws.send.mock.calls.every((call: any[]) =>
      JSON.parse(String(call[0])).messageType === "ACTION_ACCEPTED")).toBe(true);
    expect(fixture.room.broadcastWithFOV).toHaveBeenCalledTimes(1);
    expect(fixture.sql.rewardClaimInsertAttempts).toBe(0);
  });
});
describe("Phase 18-B competitive death, respawn grants and durable result integration", () => {
  function competitiveRoom(mode: "DEATHMATCH" | "PVP_ARENA" = "DEATHMATCH") {
    const sql = new MemoryMatchRoomSql();
    sql.players.set("competitive-victim", {
      player_id: "competitive-victim", session_token: "victim-session", pos: 41,
      hp: 7, ht: 20, state: "ALIVE", connected: 1, kills: 2, deaths: 1, score: 2
    });
    sql.players.set("competitive-killer", {
      player_id: "competitive-killer", session_token: "killer-session", pos: 42,
      hp: 12, ht: 20, state: "ALIVE", connected: 1, kills: 4, deaths: 0, score: 4
    });
    const room = makeRoom(sql);
    room.gameMode = mode;
    room.gameStatus = "PLAYING";
    room.currentSequence = 7;
    delete room.checkMatchEndCondition;
    return { sql, room };
  }

  it("counts one lethal Deathmatch transition and issues a private depth/sequence-bound grant", () => {
    const { sql, room } = competitiveRoom();
    const transition = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    expect(transition).toMatchObject({ state: "RESPAWNING" });
    expect(transition.respawnId).toMatch(/^[0-9a-f-]{36}$/i);
    expect(sql.players.get("competitive-victim")).toMatchObject({ deaths: 2 });
    expect(sql.players.get("competitive-killer")).toMatchObject({ kills: 5, score: 5 });

    const stored = JSON.parse(String(sql.roomMeta.get("pendingRespawn:competitive-victim")));
    expect(stored).toMatchObject({ respawnId: transition.respawnId, depth: 1, issuedAtSequence: 8 });
    room.currentSequence = 8;
    const victim = sql.players.get("competitive-victim")!;
    victim.hp = 0;
    victim.state = "RESPAWNING";
    expect((room as any).readPendingDeathmatchRespawn("competitive-victim")).toBe(transition.respawnId);
    expect((room as any).readPendingDeathmatchRespawn("competitive-killer")).toBeNull();
  });

  it("does not count a replayed or already-eliminated death a second time", () => {
    const { sql, room } = competitiveRoom();
    const first = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    sql.players.get("competitive-victim")!.state = "RESPAWNING";
    sql.players.get("competitive-victim")!.hp = 0;
    expect((room as any).recordCompetitiveDeath(
      "competitive-victim", "RESPAWNING", 0, 0, "competitive-killer"
    )).toBeNull();
    expect(sql.players.get("competitive-victim")?.deaths).toBe(2);
    expect(sql.players.get("competitive-killer")).toMatchObject({ kills: 5, score: 5 });
    room.currentSequence = 8;
    expect((room as any).readPendingDeathmatchRespawn("competitive-victim")).toBe(first.respawnId);
  });

  it("consumes a valid respawn grant exactly once and rejects another token or depth", () => {
    const { sql, room } = competitiveRoom();
    const transition = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    sql.players.get("competitive-victim")!.state = "RESPAWNING";
    sql.players.get("competitive-victim")!.hp = 0;
    room.currentSequence = 8;

    expect((room as any).consumePendingDeathmatchRespawn(
      "competitive-victim", "00000000-0000-4000-8000-000000000000"
    )).toBe(false);
    room.currentDepth = 2;
    expect((room as any).consumePendingDeathmatchRespawn(
      "competitive-victim", transition.respawnId
    )).toBe(false);
    room.currentDepth = 1;
    expect((room as any).consumePendingDeathmatchRespawn(
      "competitive-victim", transition.respawnId
    )).toBe(true);
    expect((room as any).consumePendingDeathmatchRespawn(
      "competitive-victim", transition.respawnId
    )).toBe(false);
    expect(sql.roomMeta.has("pendingRespawn:competitive-victim")).toBe(false);
  });

  it("rolls a grant consumption back with its enclosing native action transaction", () => {
    const { sql, room } = competitiveRoom();
    const transition = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    sql.players.get("competitive-victim")!.state = "RESPAWNING";
    sql.players.get("competitive-victim")!.hp = 0;
    room.currentSequence = 8;
    const key = "pendingRespawn:competitive-victim";
    expect(() => sql.transactionSync(() => {
      expect((room as any).consumePendingDeathmatchRespawn("competitive-victim", transition.respawnId)).toBe(true);
      throw new Error("force outer native-action rollback");
    })).toThrow("force outer native-action rollback");
    expect(JSON.parse(String(sql.roomMeta.get(key))).respawnId).toBe(transition.respawnId);
    expect((room as any).readPendingDeathmatchRespawn("competitive-victim")).toBe(transition.respawnId);
  });

  it("accepts the complete Deathmatch REVIVE ACTION, consumes its grant once and persists PLAYER_REVIVED", async () => {
    const fixture = makeDeathmatchRespawnActionFixture();
    const requestId = "deathmatch-respawn-accepted-001";
    const message = actionMessage(requestId, {
      action: "REVIVE", data: fixture.reviveData, heroStateJson: JSON.stringify(fixture.revivedHero)
    });

    await fixture.room.handleAction(fixture.ws, message, fixture.session);

    expect(fixture.player).toMatchObject({ hp: 20, ht: 20, pos: 10, state: "ALIVE" });
    const persistedHero = JSON.parse(String(fixture.sql.roomMeta.get("heroState:" + ATTACKER_ID)));
    expect(persistedHero).toMatchObject({
      hp: 20, ht: 20, pos: 10, cooldown: 7,
      inventoryBundle: "server-trusted-respawn-inventory",
      nativeInventoryTreeVersion: 1,
      inventoryItemsJson: '[{"itemId":"server-trusted-item","quantity":1}]',
      nativeItemEconomyJson: '[{"itemId":"server-trusted-item","nativeValue":25}]',
      quickslotsJson: '[{"slot":0,"itemId":"server-trusted-item"}]',
      gold: 50, alchemyEnergy: 4,
      runProgressBundle: "server-trusted-respawn-run-progress",
      potionStatusBundle: "server-trusted-potion-knowledge",
      scrollStatusBundle: "server-trusted-scroll-knowledge",
      notesBundle: "server-trusted-notes", questStateBundle: "server-trusted-quests",
      ironKeyCount: 1, crystalKeyCount: 2, wornKeyCount: 3, goldenKeyCount: 4
    });
    expect(fixture.sql.roomMeta.has("pendingRespawn:" + ATTACKER_ID)).toBe(false);
    expect(fixture.sql.events).toHaveLength(1);
    expect(fixture.sql.events[0]).toMatchObject({ sequence: 2, event_type: "PLAYER_REVIVED", sender_id: ATTACKER_ID });
    expect(JSON.parse(String(fixture.sql.events[0].payload))).toMatchObject({
      playerId: ATTACKER_ID, hp: 20, ht: 20, pos: 10, revivalKind: "DEATHMATCH_RESPAWN"
    });
    expect(fixture.sql.processedActions.has(requestId)).toBe(true);
    expect(fixture.room.currentSequence).toBe(2);
    expect(fixture.room.worldTime).toBe(1);
    expect(fixture.ws.send.mock.calls.some((call: any[]) => JSON.parse(String(call[0])).messageType === "ACTION_ACCEPTED"))
      .toBe(true);

    const eventCount = fixture.sql.events.length;
    await fixture.room.handleAction(fixture.ws, message, fixture.session);
    expect(fixture.sql.events).toHaveLength(eventCount);
    expect(fixture.room.currentSequence).toBe(2);
    expect(fixture.player).toMatchObject({ hp: 20, pos: 10, state: "ALIVE" });
  });

  it("rejects a forged Deathmatch respawn token before evaluating or consuming the legitimate grant", async () => {
    const fixture = makeDeathmatchRespawnActionFixture();
    fixture.room.isCombatDestinationFree = vi.fn(() => true);
    const invalid = { ...fixture.reviveData, respawnId: "00000000-0000-4000-8000-000000000000" };
    const message = actionMessage("deathmatch-respawn-forged-001", {
      action: "REVIVE", data: invalid, heroStateJson: JSON.stringify(fixture.revivedHero)
    });

    await fixture.room.handleAction(fixture.ws, message, fixture.session);

    expect(fixture.player).toMatchObject({ hp: 0, pos: 9, state: "RESPAWNING" });
    expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toBe(fixture.transition.respawnId);
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.has("deathmatch-respawn-forged-001")).toBe(false);
    expect(fixture.room.isCombatDestinationFree).not.toHaveBeenCalled();
  });

  it("rejects a valid Deathmatch respawn token when its native destination is occupied", async () => {
    const fixture = makeDeathmatchRespawnActionFixture();
    fixture.room.isCombatDestinationFree = vi.fn(() => false);
    const message = actionMessage("deathmatch-respawn-occupied-001", {
      action: "REVIVE", data: fixture.reviveData, heroStateJson: JSON.stringify(fixture.revivedHero)
    });

    await fixture.room.handleAction(fixture.ws, message, fixture.session);

    expect(fixture.player).toMatchObject({ hp: 0, pos: 9, state: "RESPAWNING" });
    expect((fixture.room as any).readPendingDeathmatchRespawn(ATTACKER_ID)).toBe(fixture.transition.respawnId);
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.processedActions.has("deathmatch-respawn-occupied-001")).toBe(false);
    expect(fixture.room.isCombatDestinationFree).toHaveBeenCalledWith(10, 1, "PLAYER", ATTACKER_ID);
  });

  it("eliminates PvP as SPECTATOR without a respawn grant", () => {
    const { sql, room } = competitiveRoom("PVP_ARENA");
    const transition = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    expect(transition).toEqual({ state: "SPECTATOR", respawnId: null });
    expect(sql.players.get("competitive-victim")?.deaths).toBe(2);
    expect(sql.players.get("competitive-killer")).toMatchObject({ kills: 5, score: 5 });
    expect(sql.roomMeta.has("pendingRespawn:competitive-victim")).toBe(false);
  });

  it("persists exactly one Deathmatch MATCH_END and returns the same result after replay", () => {
    const { sql, room } = competitiveRoom();
    sql.players.get("competitive-killer")!.kills = 10;
    sql.players.get("competitive-killer")!.score = 10;
    const first = sql.transactionSync(() => room.checkMatchEndCondition());
    expect(first?.messageType).toBe("EVENT_BATCH");
    expect(JSON.parse(String(first?.payloadJson))[0].action).toMatchObject({
      gameMode: "DEATHMATCH", reason: "KILL_LIMIT_REACHED", winnerId: "competitive-killer", scoreLimit: 10
    });
    expect(room.gameStatus).toBe("ENDED");
    expect((room as any).readPersistedMatchResult()).toMatchObject({ winnerId: "competitive-killer" });
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(1);

    expect(room.checkMatchEndCondition()).toBeNull();
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(1);
  });

  it("builds per-recipient Deathmatch snapshots and keeps the respawn grant private across reconnect snapshots", () => {
    const { sql, room } = competitiveRoom();
    const transition = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    sql.players.get("competitive-victim")!.hp = 0;
    sql.players.get("competitive-victim")!.state = "RESPAWNING";
    room.currentSequence = 8;
    room.connectedPlayerIds = () => new Set(["competitive-victim", "competitive-killer"]);
    room.replayWindowEvents = () => [{ eventType: "PLAYER_ATTACKED", action: { targetPos: 41 } }];
    room.getCurrentLevelSnapshot = () => ({
      mobs: [{ mobId: 1, pos: 41 }, { mobId: 2, pos: 99 }],
      heaps: [{ pos: 41 }, { pos: 99 }],
      traps: [{ pos: 41 }, { pos: 99 }],
      blobs: [{ pos: 41 }, { pos: 99 }],
      plants: [{ pos: 41 }, { pos: 99 }],
      tiles: [{ pos: 0, terrain: 1 }, { pos: 99, terrain: 2 }],
      transitions: []
    });
    room.isCompetitiveCellVisible = vi.fn((from: number, to: number) => from === to);

    const buildFor = (playerId: string) => JSON.parse(String(
      (room as any).buildSnapshotMessage(null, 1, true, undefined, playerId)
    ));
    const victimWire = buildFor("competitive-victim");
    const victim = JSON.parse(String(victimWire.payloadJson));
    const killerWire = buildFor("competitive-killer");
    const killer = JSON.parse(String(killerWire.payloadJson));

    expect(victim.ownRespawnId).toBe(transition.respawnId);
    expect(victim.players.map((row: any) => row.player_id)).toEqual(["competitive-victim"]);
    expect(killer.ownRespawnId).toBeNull();
    expect(killer.players.map((row: any) => row.player_id)).toEqual(["competitive-killer"]);
    expect(JSON.stringify(killer)).not.toContain(transition.respawnId);
    expect(victim.events).toEqual([]);
    expect(killer.events).toEqual([]);
    // The victim sees its own cell (41), but neither player sees the distant cell (99).
    expect(victim.level.mobs.map((row: any) => row.pos)).toEqual([41]);
    expect(victim.level.heaps.map((row: any) => row.pos)).toEqual([41]);
    expect(victim.level.traps.map((row: any) => row.pos)).toEqual([41]);
    expect(victim.level.blobs.map((row: any) => row.pos)).toEqual([41]);
    expect(victim.level.plants.map((row: any) => row.pos)).toEqual([41]);
    expect(killer.level.mobs.map((row: any) => row.pos)).toEqual([]);
    expect(killer.level.heaps.map((row: any) => row.pos)).toEqual([]);
    expect(killer.level.traps.map((row: any) => row.pos)).toEqual([]);
    expect(killer.level.blobs.map((row: any) => row.pos)).toEqual([]);
    expect(killer.level.plants.map((row: any) => row.pos)).toEqual([]);
    expect(room.isCompetitiveCellVisible).toHaveBeenCalledWith(41, 42, 1);
    expect(room.isCompetitiveCellVisible).toHaveBeenCalledWith(42, 41, 1);
  });

  it("requires the current session token for every committed LevelData snapshot, not only the initial room snapshot", () => {
    const { room } = competitiveRoom();
    const staleVictimSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "previous-victim-session" }),
      send: vi.fn()
    };
    const tokenlessVictimSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-victim" }),
      send: vi.fn()
    };
    const currentVictimSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "victim-session" }),
      send: vi.fn()
    };
    const killerSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-killer", sessionToken: "killer-session" }),
      send: vi.fn()
    };
    const publisherSocket = {
      deserializeAttachment: () => ({ playerId: "level-publisher", sessionToken: "publisher-session" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [staleVictimSocket, tokenlessVictimSocket, currentVictimSocket, killerSocket, publisherSocket];
    room.buildSnapshotMessage = vi.fn((senderId: string, _depth: number, _events: boolean, _overrides: unknown, recipientId: string) =>
      JSON.stringify({ senderId, recipientId })
    );

    (room as any).broadcastCommittedLevelSnapshotToPeers(
      publisherSocket, { playerId: "level-publisher", sessionToken: "publisher-session" }, false
    );

    expect(staleVictimSocket.send).not.toHaveBeenCalled();
    expect(tokenlessVictimSocket.send).not.toHaveBeenCalled();
    expect(currentVictimSocket.send).toHaveBeenCalledTimes(1);
    expect(killerSocket.send).toHaveBeenCalledTimes(1);
    expect(publisherSocket.send).not.toHaveBeenCalled();
    expect(room.buildSnapshotMessage).toHaveBeenCalledTimes(2);
    expect(JSON.parse(String(currentVictimSocket.send.mock.calls[0][0]))).toEqual({
      senderId: "level-publisher", recipientId: "competitive-victim"
    });
    expect(JSON.parse(String(killerSocket.send.mock.calls[0][0]))).toEqual({
      senderId: "level-publisher", recipientId: "competitive-killer"
    });
  });

  it("never broadcasts a recipient-private snapshot to a stale socket for the same player ID", () => {
    const { sql, room } = competitiveRoom();
    const transition = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    sql.players.get("competitive-victim")!.hp = 0;
    sql.players.get("competitive-victim")!.state = "RESPAWNING";
    room.currentSequence = 8;
    room.connectedPlayerIds = () => new Set(["competitive-victim", "competitive-killer"]);
    room.getCurrentLevelSnapshot = () => ({ mobs: [], heaps: [], traps: [], blobs: [], plants: [] });
    room.replayWindowEvents = () => [];

    const currentSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "victim-session" }),
      send: vi.fn()
    };
    const staleSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "old-victim-session" }),
      send: vi.fn()
    };
    const killerSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-killer", sessionToken: "killer-session" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [staleSocket, currentSocket, killerSocket];
    room.isCompetitiveCellVisible = () => false;

    (room as any).broadcastCurrentSnapshot();

    expect(staleSocket.send).not.toHaveBeenCalled();
    expect(currentSocket.send).toHaveBeenCalledTimes(1);
    expect(killerSocket.send).toHaveBeenCalledTimes(1);
    const victimPayload = JSON.parse(String(JSON.parse(String(currentSocket.send.mock.calls[0][0])).payloadJson));
    const killerPayload = JSON.parse(String(JSON.parse(String(killerSocket.send.mock.calls[0][0])).payloadJson));
    expect(victimPayload.ownRespawnId).toBe(transition.respawnId);
    expect(killerPayload.ownRespawnId).toBeNull();
    expect(JSON.stringify(killerPayload)).not.toContain(transition.respawnId);
  });

  it("redelivers a pending respawn snapshot only to the current authenticated player session", () => {
    const { sql, room } = competitiveRoom();
    const transition = (room as any).recordCompetitiveDeath(
      "competitive-victim", "ALIVE", 7, 0, "competitive-killer"
    );
    sql.players.get("competitive-victim")!.hp = 0;
    sql.players.get("competitive-victim")!.state = "RESPAWNING";
    sql.players.get("competitive-victim")!.connected = 1;
    room.currentSequence = 8; // The lethal event that issued the grant is now committed.

    const currentSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "victim-session" }),
      send: vi.fn()
    };
    const staleSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "stale-session" }),
      send: vi.fn()
    };
    const otherPlayerSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-killer", sessionToken: "killer-session" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [currentSocket, staleSocket, otherPlayerSocket];
    room.sendRoomSocketMessage = (peer: any, message: string) => peer.send(message);
    room.connectedPlayerIds = () => new Set(["competitive-victim", "competitive-killer"]);
    room.isCompetitiveCellVisible = () => false;

    (room as any).sendCompetitiveRespawnSnapshot("competitive-victim");

    expect(currentSocket.send).toHaveBeenCalledTimes(1);
    expect(staleSocket.send).not.toHaveBeenCalled();
    expect(otherPlayerSocket.send).not.toHaveBeenCalled();
    const delivered = JSON.parse(String(currentSocket.send.mock.calls[0][0]));
    const payload = JSON.parse(String(delivered.payloadJson));
    expect(payload.ownRespawnId).toBe(transition.respawnId);
    expect(payload.players.map((player: any) => player.player_id)).toEqual(["competitive-victim"]);
  });

  it("does not disclose a visible PvP target when the attacker/source is outside recipient FOV", () => {
    const { sql, room } = competitiveRoom();
    sql.players.set("competitive-observer", {
      player_id: "competitive-observer", session_token: "observer-session", pos: 100,
      hp: 20, ht: 20, state: "ALIVE", connected: 1, kills: 0, deaths: 0, score: 0
    });
    const observerSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-observer", sessionToken: "observer-session" }),
      send: vi.fn()
    };
    room.currentSequence = 29;
    room.state.getWebSockets = () => [observerSocket];
    delete room.broadcastWithFOV;
    room.isCompetitiveCellVisible = vi.fn((from: number, to: number) => from === 100 && to === 41);

    (room as any).broadcastWithFOV("competitive-killer", "PLAYER_ATTACKED", {
      attackerId: "competitive-killer", attackerPos: 42, sourcePos: 42,
      targetId: "competitive-victim", targetType: "PLAYER", targetPos: 41, targetPosAfter: 41
    });

    expect(observerSocket.send).toHaveBeenCalledTimes(1);
    const message = JSON.parse(String(observerSocket.send.mock.calls[0][0]));
    expect(message.senderId).toBe("SERVER");
    expect(JSON.parse(String(message.payloadJson))).toEqual([
      { sequence: 29, eventType: "EVENT_SKIPPED" }
    ]);
    expect(room.isCompetitiveCellVisible).toHaveBeenCalledWith(100, 42, 1);
  });

  it("discloses competitive combat only when every source, target and destination coordinate is visible", () => {
    const { sql, room } = competitiveRoom();
    sql.players.set("competitive-observer", {
      player_id: "competitive-observer", session_token: "observer-session", pos: 100,
      hp: 20, ht: 20, state: "ALIVE", connected: 1, kills: 0, deaths: 0, score: 0
    });
    const observerSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-observer", sessionToken: "observer-session" }),
      send: vi.fn()
    };
    room.currentSequence = 30;
    room.state.getWebSockets = () => [observerSocket];
    delete room.broadcastWithFOV;
    room.isCompetitiveCellVisible = vi.fn((from: number, to: number) => from === 100 && [41, 42, 43].includes(to));

    const action = {
      attackerId: "competitive-killer", attackerPos: 42, sourcePos: 42,
      targetId: "competitive-victim", targetType: "PLAYER", targetPos: 41, targetPosAfter: 43
    };
    (room as any).broadcastWithFOV("competitive-killer", "PLAYER_ATTACKED", action);

    const message = JSON.parse(String(observerSocket.send.mock.calls[0][0]));
    expect(message.senderId).toBe("competitive-killer");
    expect(JSON.parse(String(message.payloadJson))).toEqual([
      { sequence: 30, eventType: "PLAYER_ATTACKED", depth: 1, action }
    ]);
    expect(room.isCompetitiveCellVisible).toHaveBeenCalledWith(100, 41, 1);
    expect(room.isCompetitiveCellVisible).toHaveBeenCalledWith(100, 42, 1);
    expect(room.isCompetitiveCellVisible).toHaveBeenCalledWith(100, 43, 1);
  });

  it("counts only sockets with the currently persisted session token as connected snapshot recipients", () => {
    const { sql, room } = competitiveRoom();
    sql.players.set("stale-only-player", {
      player_id: "stale-only-player", session_token: "current-stale-only-session", pos: 60,
      hp: 20, ht: 20, state: "ALIVE", connected: 1, kills: 0, deaths: 0, score: 0
    });
    sql.players.set("tokenless-player", {
      player_id: "tokenless-player", session_token: "tokenless-current-session", pos: 61,
      hp: 20, ht: 20, state: "ALIVE", connected: 1, kills: 0, deaths: 0, score: 0
    });
    sql.players.set("disconnected-player", {
      player_id: "disconnected-player", session_token: "still-current-token", pos: 62,
      hp: 20, ht: 20, state: "ALIVE", connected: 0, kills: 0, deaths: 0, score: 0
    });
    const sockets = [
      { deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "replaced-victim-session" }) },
      { deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "victim-session" }) },
      { deserializeAttachment: () => ({ playerId: "competitive-killer" }) },
      { deserializeAttachment: () => ({ playerId: "competitive-killer", sessionToken: "killer-session" }) },
      { deserializeAttachment: () => ({ playerId: "stale-only-player", sessionToken: "old-stale-only-session" }) },
      { deserializeAttachment: () => ({ playerId: "tokenless-player" }) },
      { deserializeAttachment: () => ({ playerId: "disconnected-player", sessionToken: "still-current-token" }) }
    ];
    room.state.getWebSockets = () => sockets as any;

    expect((room as any).connectedPlayerIds()).toEqual(new Set(["competitive-victim", "competitive-killer"]));
  });

  it("preflights a full recipient snapshot for each current competitive session, not one empty SERVER snapshot", () => {
    const { sql, room } = competitiveRoom();
    sql.players.set("disconnected-recipient", {
      player_id: "disconnected-recipient", session_token: "still-current-token", pos: 63,
      hp: 20, ht: 20, state: "ALIVE", connected: 0, kills: 0, deaths: 0, score: 0
    });
    const currentVictim = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "victim-session" }),
      send: vi.fn()
    };
    const staleVictim = {
      deserializeAttachment: () => ({ playerId: "competitive-victim", sessionToken: "replaced-victim-session" }),
      send: vi.fn()
    };
    const tokenlessKiller = {
      deserializeAttachment: () => ({ playerId: "competitive-killer" }),
      send: vi.fn()
    };
    const currentKiller = {
      deserializeAttachment: () => ({ playerId: "competitive-killer", sessionToken: "killer-session" }),
      send: vi.fn()
    };
    const disconnectedRecipient = {
      deserializeAttachment: () => ({ playerId: "disconnected-recipient", sessionToken: "still-current-token" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [staleVictim, tokenlessKiller, currentVictim, currentKiller, disconnectedRecipient];
    room.buildSnapshotMessage = vi.fn(() => "{}" as string);

    (room as any).preflightSnapshotDelivery("SERVER");

    expect(room.buildSnapshotMessage).toHaveBeenCalledTimes(2);
    expect(room.buildSnapshotMessage).toHaveBeenNthCalledWith(1, "SERVER", 1, true, undefined, "competitive-victim");
    expect(room.buildSnapshotMessage).toHaveBeenNthCalledWith(2, "SERVER", 1, true, undefined, "competitive-killer");
  });

  it("does not deliver events, snapshots or preflight work to a token-current but disconnected socket", () => {
    const { sql, room } = competitiveRoom();
    sql.players.set("offline-current-token", {
      player_id: "offline-current-token", session_token: "offline-session-token", pos: 70,
      hp: 20, ht: 20, state: "ALIVE", connected: 0, kills: 0, deaths: 0, score: 0
    });
    const offlineSocket = {
      deserializeAttachment: () => ({ playerId: "offline-current-token", sessionToken: "offline-session-token" }),
      send: vi.fn()
    };
    const publisherSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-killer", sessionToken: "killer-session" }),
      send: vi.fn()
    };
    room.state.getWebSockets = () => [offlineSocket];
    room.currentSequence = 34;
    room.buildSnapshotMessage = vi.fn(() => "{}" as string);
    room.isCompetitiveCellVisible = vi.fn(() => true);

    (room as any).broadcastWithFOV("SERVER", "WORLD_ACTION_RESOLVED", { pos: 70 });
    (room as any).broadcastCurrentSnapshot();
    (room as any).broadcastCommittedLevelSnapshotToPeers(
      publisherSocket,
      { playerId: "competitive-killer", sessionToken: "killer-session" },
      false
    );
    (room as any).preflightSnapshotDelivery("SERVER");

    expect(offlineSocket.send).not.toHaveBeenCalled();
    expect(room.buildSnapshotMessage).not.toHaveBeenCalled();
    expect(room.isCompetitiveCellVisible).not.toHaveBeenCalled();
  });

  it("does not send competitive events or sequence-skip markers to stale or tokenless sockets", () => {
    const { sql, room } = competitiveRoom();
    sql.players.set("competitive-observer", {
      player_id: "competitive-observer", session_token: "observer-session", pos: 100,
      hp: 20, ht: 20, state: "ALIVE", connected: 1, kills: 0, deaths: 0, score: 0
    });
    const staleSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-observer", sessionToken: "replaced-session" }),
      send: vi.fn()
    };
    const tokenlessSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-observer" }),
      send: vi.fn()
    };
    const currentSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-observer", sessionToken: "observer-session" }),
      send: vi.fn()
    };
    room.currentSequence = 33;
    room.state.getWebSockets = () => [staleSocket, tokenlessSocket, currentSocket];
    delete room.broadcastWithFOV;
    room.isCompetitiveCellVisible = vi.fn((from: number, to: number) => from === 100 && to === 100);

    (room as any).broadcastWithFOV("SERVER", "WORLD_ACTION_RESOLVED", { pos: 100 });

    expect(staleSocket.send).not.toHaveBeenCalled();
    expect(tokenlessSocket.send).not.toHaveBeenCalled();
    expect(currentSocket.send).toHaveBeenCalledTimes(1);
    const delivered = JSON.parse(String(currentSocket.send.mock.calls[0][0]));
    expect(JSON.parse(String(delivered.payloadJson))).toEqual([
      { sequence: 33, eventType: "WORLD_ACTION_RESOLVED", depth: 1, action: { pos: 100 } }
    ]);
  });

  it("does not disclose collateral Mob or loot positions hidden from the observer", () => {
    const { room } = competitiveRoom();
    const observerSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-observer", sessionToken: "observer-session" }),
      send: vi.fn()
    };
    room.sql.players.set("competitive-observer", {
      player_id: "competitive-observer", session_token: "observer-session", pos: 100,
      hp: 20, ht: 20, state: "ALIVE", connected: 1, kills: 0, deaths: 0, score: 0
    });
    room.currentSequence = 32;
    room.state.getWebSockets = () => [observerSocket];
    delete room.broadcastWithFOV;
    room.isCompetitiveCellVisible = vi.fn((from: number, to: number) => from === 100 && [41, 42].includes(to));

    (room as any).broadcastWithFOV("competitive-killer", "PLAYER_ATTACKED", {
      attackerId: "competitive-killer", attackerPos: 42,
      targetId: "competitive-victim", targetType: "PLAYER", targetPos: 41, targetPosAfter: 41,
      secondaryMobDeltas: {
        complete: true,
        deltas: [{ entityId: "hidden-secondary-mob", posBefore: 80, posAfter: 81 }],
        heaps: [{ pos: 81 }]
      }
    });

    const message = JSON.parse(String(observerSocket.send.mock.calls[0][0]));
    expect(JSON.parse(String(message.payloadJson))).toEqual([
      { sequence: 32, eventType: "EVENT_SKIPPED" }
    ]);
    expect(room.isCompetitiveCellVisible).toHaveBeenCalledWith(100, 80, 1);
    expect(room.isCompetitiveCellVisible).not.toHaveBeenCalledWith(100, 81, 1);
  });

  it("fails closed for competitive sockets without an authoritative recipient position", () => {
    const { room } = competitiveRoom();
    room.sql.players.set("competitive-invalid-origin", {
      player_id: "competitive-invalid-origin", session_token: "valid-session", pos: -1,
      hp: 20, ht: 20, state: "ALIVE", connected: 1, kills: 0, deaths: 0, score: 0
    });
    const unaffiliatedSocket = {
      deserializeAttachment: () => ({ playerId: "competitive-invalid-origin", sessionToken: "valid-session" }),
      send: vi.fn()
    };
    room.currentSequence = 31;
    room.state.getWebSockets = () => [unaffiliatedSocket];
    delete room.broadcastWithFOV;
    room.isCompetitiveCellVisible = vi.fn(() => true);

    (room as any).broadcastWithFOV("competitive-killer", "PLAYER_ATTACKED", {
      attackerId: "competitive-killer", attackerPos: 42,
      targetId: "competitive-victim", targetType: "PLAYER", targetPos: 41
    });

    expect(unaffiliatedSocket.send).toHaveBeenCalledTimes(1);
    const message = JSON.parse(String(unaffiliatedSocket.send.mock.calls[0][0]));
    expect(JSON.parse(String(message.payloadJson))).toEqual([
      { sequence: 31, eventType: "EVENT_SKIPPED" }
    ]);
    expect(room.isCompetitiveCellVisible).not.toHaveBeenCalled();
  });

});

describe("Phase 17-B Co-op lifecycle integration", () => {
  function roomWithMembers(members: Array<{
    playerId: string;
    state: string;
    hp: number;
    ankhCount?: number;
    blessedAnkhCount?: number;
    connected?: number;
  }>) {
    const sql = new MemoryMatchRoomSql();
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    sql.roomMeta.set("roomCreated", "1");
    sql.roomMeta.set("gameMode", "COOP_DUNGEON");
    sql.roomMeta.set("roomCapacity", "4");
    sql.roomMeta.set("roomOwnerId", members[0]?.playerId || "");
    for (const [index, member] of members.entries()) {
      sql.players.set(member.playerId, {
        player_id: member.playerId,
        session_token: "phase17b-session-" + member.playerId,
        class_name: "WARRIOR",
        pos: 9 + index,
        hp: member.hp,
        ht: 20,
        ready: 0,
        connected: member.connected ?? 1,
        state: member.state,
        kills: 0,
        deaths: 0
      });
      sql.roomMeta.set("roomMember:" + member.playerId, JSON.stringify({ joinedAt: index + 1 }));
      sql.roomMeta.set("heroState:" + member.playerId, JSON.stringify({
        hp: member.hp,
        ht: 20,
        pos: 9 + index,
        ankhCount: member.ankhCount ?? 0,
        blessedAnkhCount: member.blessedAnkhCount ?? 0
      }));
    }
    const room = makeRoom(sql);
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "PLAYING";
    delete room.checkMatchEndCondition;
    return { sql, room };
  }

  it("does not end while at least one member remains ALIVE", () => {
    const { sql, room } = roomWithMembers([
      { playerId: "phase17b-alive", state: "ALIVE", hp: 12 },
      { playerId: "phase17b-spectator", state: "SPECTATOR", hp: 0 }
    ]);
    expect(room.checkMatchEndCondition()).toBeNull();
    expect(room.gameStatus).toBe("PLAYING");
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(0);
  });

  it("rejects ordinary gameplay ACTIONs from DEAD and SPECTATOR members before mutation", () => {
    for (const [index, state] of ["DEAD", "SPECTATOR"].entries()) {
      const playerId = "phase17b-blocked-action-" + state.toLowerCase();
      const { sql, room } = roomWithMembers([
        { playerId, state, hp: 0, ankhCount: state === "DEAD" ? 1 : 0 }
      ]);
      sql.roomMeta.set("levelPublisher", playerId);
      sql.roomMeta.set("levelPublisherTerm", "1");
      sql.roomMeta.set("levelPublisherReadyTerm", "1");
      const ws = { send: vi.fn() };
      const session = {
        playerId,
        sessionToken: "phase17b-session-" + playerId
      };

      (room as any).handleActionInTransaction(ws, actionMessage(
        "phase17b-blocked-action-" + index,
        { action: "MOVE", data: { from: 9, to: 10, depth: 1, engineActionCost: 1 } }
      ), session);

      const response = JSON.parse(String(ws.send.mock.calls[0][0]));
      expect(response.messageType).toBe("ERROR");
      expect(JSON.parse(String(response.payloadJson)).error).toBe("PLAYER_NOT_ALIVE");
      expect(sql.events).toHaveLength(0);
      expect(sql.players.get(playerId)).toMatchObject({ state, hp: 0, deaths: 0 });
      expect(room.currentSequence).toBe(0);
      expect(room.worldTime).toBe(0);
    }
  });
  it("rejects every world-mutating frame after MATCH_END while keeping read-only recovery available", async () => {
    const playerId = "phase18b-terminal-frame-gate";
    const { sql, room } = roomWithMembers([{ playerId, state: "ALIVE", hp: 12 }]);
    room.gameStatus = "ENDED";
    sql.roomMeta.set("roomLifecycleState", "ENDED");
    sql.roomMeta.set("matchResult", JSON.stringify({ gameMode: "COOP_DUNGEON", reason: "ALL_PLAYERS_ELIMINATED" }));
    const session = { playerId, sessionToken: "phase17b-session-" + playerId };
    const ws = { send: vi.fn(), close: vi.fn(), deserializeAttachment: () => session };
    const beforePlayer = { ...sql.players.get(playerId) };
    const beforeMeta = new Map(sql.roomMeta);
    const blocked = [
      { messageType: "ACTION", payload: { action: "MOVE", data: { from: 9, to: 10, depth: 1 } } },
      { messageType: "LEVEL_DATA", payload: { depth: 1, seed: 123456 } },
      { messageType: "LEVEL_READY", payload: { ready: true, seed: 123456, sequence: 0 } },
      { messageType: "MATCH_START", payload: { operation: "START" } }
    ];
    for (const [index, frame] of blocked.entries()) {
      await room.webSocketMessage(ws as any, JSON.stringify({
        protocolVersion: "1.0.0", messageType: frame.messageType,
        requestId: "phase18b-terminal-mutation-" + index,
        payloadJson: JSON.stringify(frame.payload)
      }));
      const response = JSON.parse(String(ws.send.mock.calls[index][0]));
      expect(response).toMatchObject({ messageType: "ERROR", requestId: "phase18b-terminal-mutation-" + index });
      expect(JSON.parse(response.payloadJson).error).toBe("MATCH_ALREADY_ENDED");
    }
    expect(sql.players.get(playerId)).toEqual(beforePlayer);
    expect(sql.roomMeta).toEqual(beforeMeta);
    expect(sql.events).toHaveLength(0);
    expect(room.currentSequence).toBe(0);
    expect(room.worldTime).toBe(0);
    await room.webSocketMessage(ws as any, JSON.stringify({
      protocolVersion: "1.0.0", messageType: "PING", requestId: "phase18b-terminal-ping-001", payloadJson: "{}"
    }));
    expect(JSON.parse(String(ws.send.mock.calls[4][0]))).toMatchObject({
      messageType: "PING", payloadJson: JSON.stringify({ pong: true })
    });
    expect(sql.players.get(playerId)).toEqual(beforePlayer);
    expect(sql.roomMeta).toEqual(beforeMeta);
  });


  it("keeps the match open while a dead member has a valid unblessed Ankh choice pending", () => {
    const { sql, room } = roomWithMembers([
      { playerId: "phase17b-dead-ankh", state: "DEAD", hp: 0, ankhCount: 1 },
      { playerId: "phase17b-spectator-2", state: "SPECTATOR", hp: 0 }
    ]);
    expect(room.checkMatchEndCondition()).toBeNull();
    expect(room.gameStatus).toBe("PLAYING");
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(0);
  });

  it("commits exactly one MATCH_END when every room member is terminal", () => {
    const { sql, room } = roomWithMembers([
      { playerId: "phase17b-terminal-1", state: "SPECTATOR", hp: 0 },
      { playerId: "phase17b-terminal-2", state: "DEAD", hp: 0, ankhCount: 0, blessedAnkhCount: 0 }
    ]);

    sql.roomMeta.set("levelPublisher", "phase17b-terminal-2");
    sql.roomMeta.set("levelPublisherTerm", "4");
    sql.roomMeta.set("levelPublisherReadyTerm", "4");
    sql.roomMeta.set("pendingCombat:phase18b-terminal-cleanup", JSON.stringify({ requestId: "phase18b-terminal-cleanup" }));
    sql.roomMeta.set("pendingCombatAttacker:phase17b-terminal-2", "phase18b-terminal-cleanup");
    sql.roomMeta.set("pendingCombatTarget:MOB:81", "phase18b-terminal-cleanup");
    sql.roomMeta.set("pendingRespawn:phase17b-terminal-1", JSON.stringify({ grantId: "stale-terminal-grant" }));
    sql.roomMeta.set("nativeMutationPending:phase17b-terminal-2", JSON.stringify({ requestId: "stale-native-mutation" }));
    const first = room.checkMatchEndCondition();
    expect(first?.messageType).toBe("EVENT_BATCH");
    expect(JSON.parse(String(first?.payloadJson))[0]).toMatchObject({
      eventType: "MATCH_END",
      action: { reason: "ALL_PLAYERS_ELIMINATED" }
    });
    expect(room.gameStatus).toBe("ENDED");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("ENDED");
    expect(sql.roomMeta.has("levelPublisher")).toBe(false);
    expect(sql.roomMeta.has("levelPublisherReadyTerm")).toBe(false);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("5");
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(1);
    for (const key of [
      "pendingCombat:phase18b-terminal-cleanup",
      "pendingCombatAttacker:phase17b-terminal-2",
      "pendingCombatTarget:MOB:81",
      "pendingRespawn:phase17b-terminal-1",
      "nativeMutationPending:phase17b-terminal-2"
    ]) expect(sql.roomMeta.has(key)).toBe(false);

    expect(room.checkMatchEndCondition()).toBeNull();
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(1);
  });

  it("does not publish ENDED or revoke authority when MATCH_END persistence fails", () => {
    const { sql, room } = roomWithMembers([
      { playerId: "phase17b-end-rollback", state: "SPECTATOR", hp: 0 }
    ]);
    sql.roomMeta.set("levelPublisher", "phase17b-end-rollback");
    sql.roomMeta.set("levelPublisherTerm", "8");
    sql.roomMeta.set("levelPublisherReadyTerm", "8");
    sql.roomMeta.set("pendingCombat:phase18b-terminal-rollback", JSON.stringify({ requestId: "phase18b-terminal-rollback" }));
    sql.roomMeta.set("pendingCombatAttacker:phase17b-end-rollback", "phase18b-terminal-rollback");
    sql.roomMeta.set("pendingCombatTarget:MOB:82", "phase18b-terminal-rollback");
    sql.roomMeta.set("pendingRespawn:phase17b-end-rollback", JSON.stringify({ grantId: "rollback-grant" }));
    sql.roomMeta.set("nativeMutationPending:phase17b-end-rollback", JSON.stringify({ requestId: "rollback-mutation" }));
    sql.failEventInsert = true;

    expect(() => room.state.storage.transactionSync(() => room.checkMatchEndCondition()))
      .toThrow("forced event insert failure");
    expect(room.gameStatus).toBe("PLAYING");
    expect(room.currentSequence).toBe(0);
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("PLAYING");
    expect(sql.roomMeta.get("levelPublisher")).toBe("phase17b-end-rollback");
    expect(sql.roomMeta.get("levelPublisherReadyTerm")).toBe("8");
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(0);
    expect(sql.roomMeta.get("pendingCombat:phase18b-terminal-rollback")).toBeTruthy();
    expect(sql.roomMeta.get("pendingCombatAttacker:phase17b-end-rollback")).toBe("phase18b-terminal-rollback");
    expect(sql.roomMeta.get("pendingCombatTarget:MOB:82")).toBe("phase18b-terminal-rollback");
    expect(sql.roomMeta.get("pendingRespawn:phase17b-end-rollback")).toBeTruthy();
    expect(sql.roomMeta.get("nativeMutationPending:phase17b-end-rollback")).toBeTruthy();
  });
  it("does not end when persisted room membership has no matching player row", () => {
    const { sql, room } = roomWithMembers([]);
    sql.roomMeta.set("roomMember:phase17b-orphan", JSON.stringify({ joinedAt: 1 }));
    expect(room.checkMatchEndCondition()).toBeNull();
    expect(room.gameStatus).toBe("PLAYING");
    expect(sql.events.filter(event => event.event_type === "MATCH_END")).toHaveLength(0);
  });
  it("uses NO_ACTIVE_PLAYERS for an empty room roster", () => {
    const { sql, room } = roomWithMembers([]);
    const end = room.checkMatchEndCondition();
    expect(JSON.parse(String(end?.payloadJson))[0].action.reason).toBe("NO_ACTIVE_PLAYERS");
    expect(room.gameStatus).toBe("ENDED");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("ENDED");
  });

  it("allows a DEAD room member with an unblessed Ankh to reconnect without changing life-state", async () => {
    const { sql, room } = roomWithMembers([
      { playerId: "phase17b-reconnect-dead", state: "DEAD", hp: 0, ankhCount: 1, connected: 1 }
    ]);
    const ws = { send: vi.fn() };
    (room as any).buildSnapshotMessage = vi.fn(() => "authoritative-snapshot");

    await (room as any).handleReconnect(ws, {
      protocolVersion: "1.0.0",
      messageType: "RECONNECT",
      requestId: "phase17b-dead-reconnect",
      payloadJson: JSON.stringify({ lastSequence: 0 })
    }, {
      playerId: "phase17b-reconnect-dead",
      sessionToken: "phase17b-session-phase17b-reconnect-dead"
    });

    expect((room as any).isRoomMember("phase17b-reconnect-dead")).toBe(true);
    expect(sql.players.get("phase17b-reconnect-dead")?.state).toBe("DEAD");
    expect(ws.send).toHaveBeenCalledTimes(2);
    expect(ws.send.mock.calls[0][0]).toBe("authoritative-snapshot");
  });

  it("refuses to build a reconnect snapshot when the matching session is marked disconnected", async () => {
    const { room } = roomWithMembers([
      { playerId: "phase17b-reconnect-offline", state: "ALIVE", hp: 20, connected: 0 }
    ]);
    const ws = { send: vi.fn() };
    (room as any).buildSnapshotMessage = vi.fn(() => "must-not-send");

    await (room as any).handleReconnect(ws, {
      protocolVersion: "1.0.0",
      messageType: "RECONNECT",
      requestId: "phase17b-offline-reconnect",
      payloadJson: JSON.stringify({ lastSequence: 0 })
    }, {
      playerId: "phase17b-reconnect-offline",
      sessionToken: "phase17b-session-phase17b-reconnect-offline"
    });

    const response = JSON.parse(String(ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("SESSION_NOT_ACTIVE");
    expect((room as any).buildSnapshotMessage).not.toHaveBeenCalled();
  });
  it("rejects reconnect after voluntary leave without restoring room membership", async () => {
    const { sql, room } = roomWithMembers([]);
    sql.players.set("phase17b-reconnect-left", {
      player_id: "phase17b-reconnect-left",
      session_token: "phase17b-left-token",
      class_name: "WARRIOR",
      pos: 9,
      hp: 10,
      ht: 20,
      ready: 0,
      connected: 1,
      state: "LEFT",
      kills: 0,
      deaths: 0
    });
    const ws = { send: vi.fn() };

    await (room as any).handleReconnect(ws, {
      protocolVersion: "1.0.0",
      messageType: "RECONNECT",
      requestId: "phase17b-left-reconnect",
      payloadJson: JSON.stringify({ lastSequence: 0 })
    }, {
      playerId: "phase17b-reconnect-left",
      sessionToken: "phase17b-left-token"
    });

    const response = JSON.parse(String(ws.send.mock.calls[0][0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("ROOM_MEMBERSHIP_REQUIRED");
    expect((room as any).isRoomMember("phase17b-reconnect-left")).toBe(false);
    expect(sql.players.get("phase17b-reconnect-left")?.state).toBe("LEFT");
  });
  it("orders terminal ROOM_STATE after the sequenced MATCH_END event on ACTION commit", () => {
    const { sql, room } = roomWithMembers([
      { playerId: "phase17b-ended-room-member", state: "SPECTATOR", hp: 0 }
    ]);
    const order: string[] = [];
    const deferredBroadcasts: Array<() => void> = [];
    const socket = {
      send: vi.fn((data: string) => {
        order.push(JSON.parse(data).messageType);
      }),
      deserializeAttachment: () => ({
        playerId: "phase17b-ended-room-member",
        sessionToken: "phase17b-session-phase17b-ended-room-member"
      })
    };
    room.state.getWebSockets = () => [socket];
    room.gameStatus = "ENDED";
    sql.roomMeta.set("roomLifecycleState", "ENDED");
    (room as any).nativeActionTransactionActive = true;
    (room as any).nativeActionTransactionRoomMessages = [];
    room.broadcast = (message: any) => deferredBroadcasts.push(() => order.push(message.messageType));

    room.broadcast({
      protocolVersion: "1.0.0",
      messageType: "EVENT_BATCH",
      sequence: 9,
      senderId: "SERVER",
      payloadJson: "[]"
    });
    room.onMatchEndCommitted();

    expect(socket.send).not.toHaveBeenCalled();
    expect(deferredBroadcasts).toHaveLength(1);
    const deferredRoom = (room as any).nativeActionTransactionRoomMessages as Array<() => void>;
    expect(deferredRoom).toHaveLength(1);

    (room as any).nativeActionTransactionActive = false;
    (room as any).nativeActionTransactionRoomMessages = null;
    deferredBroadcasts.forEach(send => send());
    deferredRoom.forEach(send => send());

    expect(order).toEqual(["EVENT_BATCH", "ROOM_STATE"]);
    const stateMessage = JSON.parse(String(socket.send.mock.calls[0][0]));
    expect(stateMessage.messageType).toBe("ROOM_STATE");
    expect(JSON.parse(stateMessage.payloadJson).roomStatus).toBe("ENDED");
  });
  it("makes voluntary mid-match leave terminal, emits PLAYER_LEFT before MATCH_END, and transfers ownership", async () => {
    const { sql, room } = roomWithMembers([
      { playerId: "phase17b-leaving-owner", state: "ALIVE", hp: 10 },
      { playerId: "phase17b-last-spectator", state: "SPECTATOR", hp: 0 }
    ]);
    sql.roomMeta.set("levelPublisher", "phase17b-leaving-owner");
    sql.roomMeta.set("levelPublisherTerm", "8");
    sql.roomMeta.set("levelPublisherReadyTerm", "8");
    room.sendRoomStateToSocket = vi.fn();
    room.broadcastRoomState = vi.fn();
    room.broadcastToRoomMembers = vi.fn();
    room.onMatchEndCommitted = vi.fn();

    const ws = { send: vi.fn(), close: vi.fn() };
    const session = {
      playerId: "phase17b-leaving-owner",
      sessionToken: "phase17b-session-phase17b-leaving-owner"
    };
    await room.handleRoomLifecycleMessage(ws, {
      protocolVersion: "1.0.0",
      messageType: "LEAVE",
      requestId: "phase17b-leave-request",
      payloadJson: "{}"
    }, session);

    expect(sql.roomMeta.has("roomMember:phase17b-leaving-owner")).toBe(false);
    expect(sql.roomMeta.get("roomOwnerId")).toBe("phase17b-last-spectator");
    expect(sql.players.get("phase17b-leaving-owner")).toMatchObject({
      connected: 0, ready: 0, state: "LEFT"
    });
    expect(sql.events.map(event => event.event_type)).toEqual(["PLAYER_LEFT", "MATCH_END"]);
    expect(sql.events.map(event => event.sequence)).toEqual([1, 2]);
    expect(room.gameStatus).toBe("ENDED");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("ENDED");
    expect(sql.roomMeta.has("levelPublisher")).toBe(false);
    expect(sql.roomMeta.has("levelPublisherReadyTerm")).toBe(false);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("9");
    expect(room.onMatchEndCommitted).toHaveBeenCalledTimes(1);
    expect(ws.close).toHaveBeenCalledWith(1000, "LEFT_MATCH");
  });

  it("hands publisher authority to an alive connected member when the current publisher dies", () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const oldPublisher = PUBLISHER_ID;
    const nextPublisher = ATTACKER_ID;
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "PLAYING";
    room.currentDepth = 1;
    room.matchSeed = Number(levelSnapshot.seed);
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.roomMeta.set("roomCreated", "1");
    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    sql.roomMeta.set("gameMode", "COOP_DUNGEON");
    sql.roomMeta.set("levelPublisher", oldPublisher);
    sql.roomMeta.set("levelPublisherTerm", "7");
    sql.roomMeta.set("levelPublisherReadyTerm", "7");
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    for (const playerId of [oldPublisher, nextPublisher]) {
      sql.roomMeta.set("roomMember:" + playerId, JSON.stringify({ joinedAt: playerId === oldPublisher ? 1 : 2 }));
      sql.roomMeta.set("heroState:" + playerId, JSON.stringify(heroBefore));
    }
    sql.players.get(oldPublisher)!.state = "SPECTATOR";
    sql.players.get(oldPublisher)!.hp = 0;
    sql.players.get(nextPublisher)!.state = "ALIVE";
    sql.players.get(nextPublisher)!.connected = 1;

    (room as any).recordCoopLifeStateChange(oldPublisher, "ALIVE", "SPECTATOR");

    expect(sql.roomMeta.get("levelPublisher")).toBe(nextPublisher);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("8");
    expect(sql.roomMeta.has("levelPublisherReadyTerm")).toBe(false);
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("RECOVERING");
    expect((room as any).pendingCoopPublisherAuthorityReason).toBe("PUBLISHER_LIFE_ENDED");

    const order: string[] = [];
    room.broadcast = vi.fn((message: any) => order.push(message.messageType));
    room.broadcastRoomState = vi.fn((reason: string) => order.push("ROOM_STATE:" + reason));
    room.onPublisherAuthorityChangedCommitted("PUBLISHER_LIFE_ENDED");
    expect(order).toEqual(["LEVEL_PUBLISHER_CHANGED", "ROOM_STATE:PUBLISHER_LIFE_ENDED"]);
  });

  it("suspends without a replacement and promotes the revived Ankh owner only after revival", () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const publisherId = PUBLISHER_ID;
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "PLAYING";
    room.currentDepth = 1;
    room.matchSeed = Number(levelSnapshot.seed);
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.roomMeta.set("roomCreated", "1");
    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    sql.roomMeta.set("gameMode", "COOP_DUNGEON");
    sql.roomMeta.set("levelPublisher", publisherId);
    sql.roomMeta.set("levelPublisherTerm", "4");
    sql.roomMeta.set("levelPublisherReadyTerm", "4");
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    sql.roomMeta.set("roomMember:" + publisherId, JSON.stringify({ joinedAt: 1 }));
    const deadHero = { ...heroBefore, hp: 0, ankhCount: 1, blessedAnkhCount: 0 };
    sql.roomMeta.set("heroState:" + publisherId, JSON.stringify(deadHero));
    sql.players.get(publisherId)!.state = "DEAD";
    sql.players.get(publisherId)!.hp = 0;
    sql.players.get(publisherId)!.connected = 1;
    room.state.getWebSockets = () => [];

    (room as any).recordCoopLifeStateChange(publisherId, "ALIVE", "DEAD");
    expect(sql.roomMeta.has("levelPublisher")).toBe(false);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("5");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("SUSPENDED");

    const revivedHero = { ...heroBefore, hp: 10, ankhCount: 0, blessedAnkhCount: 0 };
    sql.roomMeta.set("heroState:" + publisherId, JSON.stringify(revivedHero));
    sql.players.get(publisherId)!.state = "ALIVE";
    sql.players.get(publisherId)!.hp = 10;
    const revivedSocket = { deserializeAttachment: () => ({
      playerId: publisherId, sessionToken: "publisher-session"
    }), send: vi.fn() };
    room.state.getWebSockets = () => [revivedSocket];

    (room as any).recordCoopLifeStateChange(publisherId, "DEAD", "ALIVE");
    expect(sql.roomMeta.get("levelPublisher")).toBe(publisherId);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("6");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("RECOVERING");
    expect(sql.roomMeta.has("levelPublisherReadyTerm")).toBe(false);
    expect((room as any).pendingCoopPublisherAuthorityReason).toBe("PUBLISHER_ASSIGNED_AFTER_REVIVAL");
  });

  it("transfers publisher authority after voluntary LEAVE and orders it after PLAYER_LEFT", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const leavingPublisher = PUBLISHER_ID;
    const nextPublisher = ATTACKER_ID;
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "PLAYING";
    room.currentDepth = 1;
    room.matchSeed = Number(levelSnapshot.seed);
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.roomMeta.set("roomCreated", "1");
    sql.roomMeta.set("roomLifecycleState", "PLAYING");
    sql.roomMeta.set("gameMode", "COOP_DUNGEON");
    sql.roomMeta.set("roomOwnerId", leavingPublisher);
    sql.roomMeta.set("levelPublisher", leavingPublisher);
    sql.roomMeta.set("levelPublisherTerm", "9");
    sql.roomMeta.set("levelPublisherReadyTerm", "9");
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    for (const playerId of [leavingPublisher, nextPublisher]) {
      sql.roomMeta.set("roomMember:" + playerId, JSON.stringify({ joinedAt: playerId === leavingPublisher ? 1 : 2 }));
      sql.roomMeta.set("heroState:" + playerId, JSON.stringify(heroBefore));
    }
    const order: string[] = [];
    const ws = { send: vi.fn(), close: vi.fn() };
    const nextSocket = { deserializeAttachment: () => ({
      playerId: nextPublisher, sessionToken: "attacker-session"
    }), send: vi.fn() };
    room.state.getWebSockets = () => [nextSocket];
    room.sendRoomStateToSocket = vi.fn();
    room.broadcastToRoomMembers = vi.fn((message: any) => order.push(message.messageType));
    room.broadcast = vi.fn((message: any) => order.push(message.messageType));
    room.broadcastRoomState = vi.fn((reason: string) => order.push("ROOM_STATE:" + reason));

    await room.handleRoomLifecycleMessage(ws, {
      protocolVersion: "1.0.0", messageType: "LEAVE", requestId: "phase17b-publisher-leave", payloadJson: "{}"
    }, { playerId: leavingPublisher, sessionToken: "publisher-session" });

    expect(sql.roomMeta.has("roomMember:" + leavingPublisher)).toBe(false);
    expect(sql.roomMeta.get("roomOwnerId")).toBe(nextPublisher);
    expect(sql.roomMeta.get("levelPublisher")).toBe(nextPublisher);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("10");
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("RECOVERING");
    expect(order).toEqual(["EVENT_BATCH", "LEVEL_PUBLISHER_CHANGED", "ROOM_STATE:PUBLISHER_LEFT_MATCH"]);
  });

  it("keeps the lobby owner aligned with an already-active publisher when the owner leaves", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const leavingOwner = PUBLISHER_ID;
    const activePublisher = ATTACKER_ID;
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "LOBBY";
    room.currentDepth = 1;
    room.matchSeed = Number(levelSnapshot.seed);
    for (const [key, value] of [["roomLifecycleVersion", "1"], ["roomCreated", "1"],
      ["roomLifecycleState", "LOBBY"], ["gameMode", "COOP_DUNGEON"],
      ["roomOwnerId", leavingOwner], ["levelPublisher", activePublisher],
      ["levelPublisherTerm", "30"], ["levelPublisherReadyTerm", "30"]]) sql.roomMeta.set(key, value);
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    for (const playerId of [leavingOwner, activePublisher]) {
      sql.roomMeta.set("roomMember:" + playerId, JSON.stringify({ joinedAt: playerId === leavingOwner ? 1 : 2 }));
      sql.roomMeta.set("heroState:" + playerId, JSON.stringify(heroBefore));
    }
    const ws = { send: vi.fn(), close: vi.fn() };
    const nextSocket = { deserializeAttachment: () => ({ playerId: activePublisher, sessionToken: "attacker-session" }), send: vi.fn() };
    room.state.getWebSockets = () => [nextSocket];
    room.sendRoomStateToSocket = vi.fn();
    room.broadcastToRoomMembers = vi.fn();
    room.broadcast = vi.fn();
    room.broadcastRoomState = vi.fn();

    await room.handleRoomLifecycleMessage(ws, {
      protocolVersion: "1.0.0", messageType: "LEAVE", requestId: "phase17b-owner-handoff-existing-publisher", payloadJson: "{}"
    }, { playerId: leavingOwner, sessionToken: "publisher-session" });

    expect(sql.roomMeta.get("roomOwnerId")).toBe(activePublisher);
    expect(sql.roomMeta.get("levelPublisher")).toBe(activePublisher);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("30");
    expect(sql.roomMeta.get("levelPublisherReadyTerm")).toBe("30");
    expect(sql.players.get(leavingOwner)).toMatchObject({ connected: 0, state: "LEFT" });
  });

  it("prefers the connected room owner when a different lobby publisher leaves", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const leavingPublisher = PUBLISHER_ID;
    const owner = ATTACKER_ID;
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "LOBBY";
    room.currentDepth = 1;
    room.matchSeed = Number(levelSnapshot.seed);
    for (const [key, value] of [["roomLifecycleVersion", "1"], ["roomCreated", "1"],
      ["roomLifecycleState", "LOBBY"], ["gameMode", "COOP_DUNGEON"],
      ["roomOwnerId", owner], ["levelPublisher", leavingPublisher],
      ["levelPublisherTerm", "40"], ["levelPublisherReadyTerm", "40"]]) sql.roomMeta.set(key, value);
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    for (const playerId of [leavingPublisher, owner]) {
      sql.roomMeta.set("roomMember:" + playerId, JSON.stringify({ joinedAt: playerId === leavingPublisher ? 1 : 2 }));
      sql.roomMeta.set("heroState:" + playerId, JSON.stringify(heroBefore));
    }
    const ws = { send: vi.fn(), close: vi.fn() };
    const ownerSocket = { deserializeAttachment: () => ({ playerId: owner, sessionToken: "attacker-session" }), send: vi.fn() };
    room.state.getWebSockets = () => [ownerSocket];
    room.sendRoomStateToSocket = vi.fn();
    room.broadcastToRoomMembers = vi.fn();
    room.broadcast = vi.fn();
    room.broadcastRoomState = vi.fn();

    await room.handleRoomLifecycleMessage(ws, {
      protocolVersion: "1.0.0", messageType: "LEAVE", requestId: "phase17b-non-owner-publisher-leave", payloadJson: "{}"
    }, { playerId: leavingPublisher, sessionToken: "publisher-session" });

    expect(sql.roomMeta.get("roomOwnerId")).toBe(owner);
    expect(sql.roomMeta.get("levelPublisher")).toBe(owner);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("41");
    expect(sql.roomMeta.has("levelPublisherReadyTerm")).toBe(false);
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("LOBBY");
  });
  it("reassigns the lobby publisher when the current room owner leaves before MATCH_START", async () => {
    const fixture = makeSpiritArrowForwardFixture();
    const { sql, room, heroBefore, levelSnapshot } = fixture;
    const leavingOwner = PUBLISHER_ID;
    const nextOwner = ATTACKER_ID;
    room.gameMode = "COOP_DUNGEON";
    room.gameStatus = "LOBBY";
    room.currentDepth = 1;
    room.matchSeed = Number(levelSnapshot.seed);
    for (const [key,value] of [["roomLifecycleVersion","1"],["roomCreated","1"],["roomLifecycleState","LOBBY"],["gameMode","COOP_DUNGEON"],["roomOwnerId",leavingOwner],["levelPublisher",leavingOwner],["levelPublisherTerm","20"],["levelPublisherReadyTerm","20"]]) sql.roomMeta.set(key,value);
    sql.roomMeta.set("levelSnapshot:1", JSON.stringify(levelSnapshot));
    for (const playerId of [leavingOwner,nextOwner]) {
      sql.roomMeta.set("roomMember:"+playerId, JSON.stringify({ joinedAt: playerId===leavingOwner ? 1 : 2 }));
      sql.roomMeta.set("heroState:"+playerId, JSON.stringify(heroBefore));
    }
    const order: string[] = [];
    const ws = { send: vi.fn(), close: vi.fn() };
    const nextSocket = { deserializeAttachment: () => ({ playerId: nextOwner, sessionToken:"attacker-session" }), send: vi.fn() };
    room.state.getWebSockets = () => [nextSocket];
    room.sendRoomStateToSocket = vi.fn();
    room.broadcastToRoomMembers = vi.fn((message: any) => order.push(message.messageType));
    room.broadcast = vi.fn((message: any) => order.push(message.messageType));
    room.broadcastRoomState = vi.fn((reason: string) => order.push("ROOM_STATE:"+reason));
    await room.handleRoomLifecycleMessage(ws, { protocolVersion:"1.0.0", messageType:"LEAVE", requestId:"phase17b-lobby-owner-leave", payloadJson:"{}" }, { playerId:leavingOwner, sessionToken:"publisher-session" });
    expect(sql.roomMeta.has("roomMember:"+leavingOwner)).toBe(false);
    expect(sql.roomMeta.get("roomOwnerId")).toBe(nextOwner);
    expect(sql.roomMeta.get("levelPublisher")).toBe(nextOwner);
    expect(sql.roomMeta.get("levelPublisherTerm")).toBe("21");
    expect(sql.roomMeta.has("levelPublisherReadyTerm")).toBe(false);
    expect(sql.roomMeta.get("roomLifecycleState")).toBe("LOBBY");
    expect(sql.players.get(leavingOwner)).toMatchObject({ connected: 0, ready: 0, state: "LEFT" });
    expect(ws.close).toHaveBeenCalledWith(1000, "LEFT_ROOM");
    expect(order).toEqual(["PLAYER_LEFT","LEVEL_PUBLISHER_CHANGED","ROOM_STATE:PUBLISHER_LEFT_LOBBY"]);
  });
  it("blocks Deathmatch actions while the persisted Hero has zero HP before a native respawn is accepted", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "DEATHMATCH";
    fixture.sql.players.get(ATTACKER_ID)!.hp = 0;
    fixture.sql.players.get(ATTACKER_ID)!.state = "ALIVE";
    const requestId = "phase18a-deathmatch-zero-hp-001";

    (fixture.room as any).handleActionInTransaction(
      fixture.senderWs,
      actionMessage(requestId, {
        action: "MOVE",
        data: { from: 9, to: 10, depth: 1, engineActionCost: 1 }
      }),
      fixture.attackerSession
    );

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("PLAYER_NOT_ALIVE");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.room.worldTime).toBe(0);
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ state: "ALIVE", hp: 0 });
  });
  it("blocks Deathmatch actions when the life-state is not ALIVE even if a positive HP value is present", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "DEATHMATCH";
    fixture.sql.players.get(ATTACKER_ID)!.hp = 10;
    fixture.sql.players.get(ATTACKER_ID)!.state = "DEAD";
    const requestId = "phase18a-deathmatch-dead-state-001";

    (fixture.room as any).handleActionInTransaction(
      fixture.senderWs,
      actionMessage(requestId, {
        action: "MOVE",
        data: { from: 9, to: 10, depth: 1, engineActionCost: 1 }
      }),
      fixture.attackerSession
    );

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("PLAYER_NOT_ALIVE");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ state: "DEAD", hp: 10 });
  });
  it("blocks PvP Arena actions when the persisted Hero has zero HP despite an ALIVE row state", () => {
    const fixture = makeSpiritArrowForwardFixture();
    fixture.room.gameMode = "PVP_ARENA";
    fixture.sql.players.get(ATTACKER_ID)!.hp = 0;
    fixture.sql.players.get(ATTACKER_ID)!.state = "ALIVE";
    const requestId = "phase18a-pvp-zero-hp-001";

    (fixture.room as any).handleActionInTransaction(
      fixture.senderWs,
      actionMessage(requestId, {
        action: "MOVE",
        data: { from: 9, to: 10, depth: 1, engineActionCost: 1 }
      }),
      fixture.attackerSession
    );

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("PLAYER_NOT_ALIVE");
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({ state: "ALIVE", hp: 0 });
  });
});

describe("Phase 18-A authoritative PvP target admission", () => {
  function makePlayerTargetFixture(targetIsRoomMember: boolean) {
    const fixture = makeSpiritArrowForwardFixture();
    const defenderBefore = { ...fixture.heroBefore, pos: 17 };
    const defenderId = PVP_DEFENDER_ID;
    fixture.room.gameMode = "PVP_ARENA";
    fixture.sql.roomMeta.set("roomLifecycleVersion", "1");
    fixture.sql.roomMeta.set("roomMember:" + ATTACKER_ID, JSON.stringify({ joinedAt: 1, role: "PLAYER" }));
    if (targetIsRoomMember) {
      fixture.sql.roomMeta.set("roomMember:" + defenderId, JSON.stringify({ joinedAt: 2, role: "PLAYER" }));
    }
    fixture.sql.roomMeta.set("heroState:" + defenderId, JSON.stringify(defenderBefore));
    fixture.sql.players.set(defenderId, {
      player_id: defenderId, session_token: "phase18a-defender-session",
      pos: 17, hp: 20, ht: 20, state: "ALIVE", deaths: 0, connected: 1
    });
    fixture.authorityWs.deserializeAttachment = () => ({
      playerId: defenderId, sessionToken: "phase18a-defender-session"
    });
    fixture.room.state.getWebSockets = () => [fixture.authorityWs, fixture.senderWs];

    const payload = {
      action: "ATTACK",
      data: {
        targetType: "PLAYER",
        targetId: defenderId,
        attackerPos: 9,
        attackerStateBefore: JSON.stringify(fixture.heroBefore),
        targetHeroStateBefore: JSON.stringify(defenderBefore),
        attackWeaponMode: "EQUIPPED",
        attackWeaponBundle: fixture.bowBundle,
        damageMultiplier: 1,
        damageBonus: 0,
        accuracyMultiplier: 1
      },
      heroStateJson: JSON.stringify(fixture.heroBefore)
    };
    return { ...fixture, defenderId, payload };
  }

  it("rejects player targeting in Co-op before reserving or forwarding combat", () => {
    const fixture = makeSpiritArrowForwardFixture();
    const data = {
      ...fixture.attackData,
      targetType: "PLAYER",
      targetId: PVP_DEFENDER_ID,
      attackWeaponMode: "EQUIPPED",
      spiritArrow: undefined
    };
    (fixture.room as any).handleActionInTransaction(
      fixture.senderWs,
      actionMessage("phase18a-coop-player-target-001", {
        action: "ATTACK", data, heroStateJson: JSON.stringify(fixture.heroBefore)
      }),
      fixture.attackerSession
    );

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("PLAYER_TARGET_NOT_ALLOWED");
    expect(fixture.authorityWs.send).not.toHaveBeenCalled();
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.roomMeta.has("pendingCombat:phase18a-coop-player-target-001")).toBe(false);
  });

  it("rejects PvP attacks against a player who is not a member of the same lifecycle room", () => {
    const fixture = makePlayerTargetFixture(false);
    (fixture.room as any).handleActionInTransaction(
      fixture.senderWs,
      actionMessage("phase18a-pvp-nonmember-target-001", fixture.payload),
      fixture.attackerSession
    );

    const response = JSON.parse(String(fixture.senderWs.send.mock.calls.at(-1)?.[0]));
    expect(response.messageType).toBe("ERROR");
    expect(JSON.parse(String(response.payloadJson)).error).toBe("NATIVE_PVP_PRESTATE_REJECTED");
    expect(fixture.authorityWs.send).not.toHaveBeenCalled();
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.sql.roomMeta.has("pendingCombat:phase18a-pvp-nonmember-target-001")).toBe(false);
  });

  it("forwards PvP combat only after both living room members and their native pre-states are verified", () => {
    const fixture = makePlayerTargetFixture(true);
    (fixture.room as any).handleActionInTransaction(
      fixture.senderWs,
      actionMessage("phase18a-pvp-member-target-001", fixture.payload),
      fixture.attackerSession
    );

    const forwarded = JSON.parse(String(fixture.authorityWs.send.mock.calls[0]?.[0]));
    expect(forwarded.messageType).toBe("COMBAT_REQUEST");
    expect(forwarded.requestId).toBe("phase18a-pvp-member-target-001");
    expect(JSON.parse(String(forwarded.payloadJson))).toMatchObject({
      attackerId: ATTACKER_ID,
      targetType: "PLAYER",
      targetPlayerId: fixture.defenderId
    });
    expect(fixture.sql.roomMeta.has("pendingCombat:phase18a-pvp-member-target-001")).toBe(true);
    expect(fixture.sql.events).toHaveLength(0);
  });

  it("never applies a client-inline lethal result for an FFA player target before target-authority completion", () => {
    const fixture = makePlayerTargetFixture(true);
    const targetBefore = JSON.parse(String(fixture.payload.data.targetHeroStateBefore));
    const forgedTargetAfter = { ...targetBefore, hp: 0 };
    const forgedCombat = JSON.parse(String(forgedTargetAfter.combatBundle));
    forgedCombat.HP = 0;
    forgedTargetAfter.combatBundle = JSON.stringify(forgedCombat);
    const forgedPayload = {
      ...fixture.payload,
      data: {
        ...fixture.payload.data,
        engineResult: true,
        engineHit: true,
        engineRanged: true,
        engineDistance: 8,
        engineActionCost: 1,
        attackKind: "RANGED",
        targetHpBefore: 20,
        targetHtBefore: 20,
        targetHp: 0,
        targetHt: 20,
        damage: 20,
        targetPos: 17,
        targetPosAfter: 17,
        targetShieldBefore: 0,
        targetShieldAfter: 0,
        targetBuffsBefore: "[]",
        targetBuffs: "[]",
        targetHeroStateJson: JSON.stringify(forgedTargetAfter)
      }
    };
    const requestId = "phase18a-pvp-inline-result-001";

    (fixture.room as any).handleActionInTransaction(
      fixture.senderWs,
      actionMessage(requestId, forgedPayload),
      fixture.attackerSession
    );

    const forwarded = JSON.parse(String(fixture.authorityWs.send.mock.calls.at(-1)?.[0]));
    expect(forwarded.messageType).toBe("COMBAT_REQUEST");
    expect(forwarded.requestId).toBe(requestId);
    expect(fixture.sql.players.get(fixture.defenderId)).toMatchObject({
      hp: 20, ht: 20, pos: 17, state: "ALIVE", deaths: 0
    });
    expect(fixture.sql.players.get(ATTACKER_ID)).toMatchObject({
      hp: 20, ht: 20, pos: 9, state: "ALIVE", deaths: 0
    });
    expect(fixture.sql.events).toHaveLength(0);
    expect(fixture.room.currentSequence).toBe(0);
    expect(fixture.sql.roomMeta.has("pendingCombat:" + requestId)).toBe(true);
  });
});



describe("MatchRoom room-entry lifecycle WebSocket protocol", () => {
  function playerRow(playerId: string, sessionToken: string): Row {
    return {
      player_id: playerId,
      session_token: sessionToken,
      connected: 1,
      class_name: "WARRIOR",
      pos: 100,
      hp: 20,
      ht: 20,
      ready: 0,
      state: "ALIVE",
      kills: 0,
      deaths: 0,
      score: 0
    };
  }

  function lifecycleSocket(playerId: string, sessionToken: string) {
    return {
      send: vi.fn(),
      close: vi.fn(),
      deserializeAttachment: () => ({ playerId, sessionToken })
    };
  }

  function lifecycleFrame(messageType: string, requestId: string, payload: Row): string {
    return JSON.stringify({
      protocolVersion: "1.0.0",
      messageType,
      requestId,
      payloadJson: JSON.stringify(payload)
    });
  }

  it("correlates CREATE_ROOM and JOIN_ROOM ACKs and follows each with authoritative ROOM_STATE", async () => {
    const sql = new MemoryMatchRoomSql();
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.players.set("lifecycle-host", playerRow("lifecycle-host", "lifecycle-host-session"));
    const room = makeRoom(sql);
    room.gameStatus = "LOBBY";
    room.matchSeed = 424242;
    (room as any).getCurrentLevelSnapshot = () => null;
    (room as any).preflightSnapshotDelivery = vi.fn();
    (room as any).levelPublisherStateMessage = (reason: string) => ({
      protocolVersion: "1.0.0",
      messageType: "LEVEL_PUBLISHER_STATE",
      senderId: "SERVER",
      sequence: room.currentSequence,
      payloadJson: JSON.stringify({ reason })
    });

    const hostSocket = lifecycleSocket("lifecycle-host", "lifecycle-host-session");
    const sockets: any[] = [hostSocket];
    room.state.getWebSockets = () => sockets;

    const createRequestId = "create-room-request-0001";
    await room.webSocketMessage(hostSocket as any, lifecycleFrame("CREATE_ROOM", createRequestId, {
      gameMode: "COOP_DUNGEON"
    }));

    const hostFrames = hostSocket.send.mock.calls.map((call) => JSON.parse(String(call[0])));
    const createAckIndex = hostFrames.findIndex((frame: Row) => frame.messageType === "ACK");
    const createStateIndex = hostFrames.findIndex((frame: Row) => frame.messageType === "ROOM_STATE");
    expect(createAckIndex).toBeGreaterThanOrEqual(0);
    expect(createStateIndex).toBeGreaterThan(createAckIndex);
    expect(hostFrames[createAckIndex].requestId).toBe(createRequestId);
    expect(JSON.parse(hostFrames[createAckIndex].payloadJson)).toEqual({
      accepted: true,
      operation: "CREATE_ROOM"
    });
    const createdState = JSON.parse(hostFrames[createStateIndex].payloadJson);
    expect(createdState).toMatchObject({
      roomCreated: true,
      roomClosed: false,
      ownerId: "lifecycle-host",
      roomStatus: "LOBBY",
      memberCount: 1,
      members: [{ playerId: "lifecycle-host" }]
    });

    sql.players.set("lifecycle-guest", playerRow("lifecycle-guest", "lifecycle-guest-session"));
    const guestSocket = lifecycleSocket("lifecycle-guest", "lifecycle-guest-session");
    sockets.push(guestSocket);
    const joinRequestId = "join-room-request-0002";
    await room.webSocketMessage(guestSocket as any, lifecycleFrame("JOIN_ROOM", joinRequestId, {}));

    const guestFrames = guestSocket.send.mock.calls.map((call) => JSON.parse(String(call[0])));
    const joinAckIndex = guestFrames.findIndex((frame: Row) => frame.messageType === "ACK");
    const joinStateIndex = guestFrames.findIndex((frame: Row) => frame.messageType === "ROOM_STATE");
    expect(joinAckIndex).toBeGreaterThanOrEqual(0);
    expect(joinStateIndex).toBeGreaterThan(joinAckIndex);
    expect(guestFrames[joinAckIndex].requestId).toBe(joinRequestId);
    expect(JSON.parse(guestFrames[joinAckIndex].payloadJson)).toEqual({
      accepted: true,
      operation: "JOIN_ROOM"
    });
    const joinedState = JSON.parse(guestFrames[joinStateIndex].payloadJson);
    expect(joinedState).toMatchObject({
      roomCreated: true,
      ownerId: "lifecycle-host",
      roomStatus: "LOBBY",
      memberCount: 2
    });

    expect(joinedState.members.map((member: Row) => member.playerId).sort())
      .toEqual(["lifecycle-guest", "lifecycle-host"]);
    const hostLatestState = hostSocket.send.mock.calls
      .map((call) => JSON.parse(String(call[0])))
      .filter((frame: Row) => frame.messageType === "ROOM_STATE")
      .map((frame: Row) => JSON.parse(frame.payloadJson))
      .at(-1);
    expect(hostLatestState.memberCount).toBe(2);
    expect(sql.roomMeta.has("roomMember:lifecycle-host")).toBe(true);
    expect(sql.roomMeta.has("roomMember:lifecycle-guest")).toBe(true);
    expect(sql.unexpectedQueries).toEqual([]);
  });

  it("returns a correlated ROOM_NOT_FOUND error for JOIN_ROOM without creating a room", async () => {
    const sql = new MemoryMatchRoomSql();
    sql.roomMeta.set("roomLifecycleVersion", "1");
    sql.players.set("missing-room-guest", playerRow("missing-room-guest", "missing-room-session"));
    const room = makeRoom(sql);
    room.gameStatus = "LOBBY";
    const socket = lifecycleSocket("missing-room-guest", "missing-room-session");
    room.state.getWebSockets = () => [socket];

    const requestId = "join-missing-room-request-0003";
    await room.webSocketMessage(socket as any, lifecycleFrame("JOIN_ROOM", requestId, {}));

    const frames = socket.send.mock.calls.map((call) => JSON.parse(String(call[0])));
    expect(frames).toHaveLength(1);
    expect(frames[0].messageType).toBe("ERROR");
    expect(frames[0].requestId).toBe(requestId);
    expect(JSON.parse(frames[0].payloadJson).error).toBe("ROOM_NOT_FOUND");
    expect(sql.roomMeta.has("roomCreated")).toBe(false);
    expect(sql.unexpectedQueries).toEqual([]);
  });
});


describe("MatchRoom lifecycle-v1 WebSocket negotiation", () => {
  it("enables lifecycle v1 from the upgrade query and advertises it in SESSION", async () => {
    const sql = new MemoryMatchRoomSql();
    const room = makeRoom(sql);
    room.gameStatus = "LOBBY";

    const clientSocket = {};
    const serverSocket = {
      send: vi.fn(),
      close: vi.fn(),
      serializeAttachment: vi.fn()
    };
    const socketPair = { 0: clientSocket, 1: serverSocket };
    const FakeWebSocketPair = function () { return socketPair; };
    room.state.acceptWebSocket = vi.fn();

    class UpgradeResponse {
      status: number;
      webSocket: unknown;
      constructor(_body: unknown, init: any = {}) {
        this.status = Number(init.status || 200);
        this.webSocket = init.webSocket || null;
      }
    }

    vi.stubGlobal("WebSocketPair", FakeWebSocketPair);
    vi.stubGlobal("Response", UpgradeResponse);

    try {
      const playerId = "lifecycle-handshake-player";
      const response = await room.fetch(new Request(
        "https://worker.example/room/ENTRY123/websocket?lifecycle=1&playerId=" + playerId,
        { headers: { Upgrade: "websocket" } }
      ));

      expect(response.status).toBe(101);
      expect((response as any).webSocket).toBe(clientSocket);
      expect(room.state.acceptWebSocket).toHaveBeenCalledWith(serverSocket);
      expect(serverSocket.serializeAttachment).toHaveBeenCalledWith(
        expect.objectContaining({ playerId, sessionToken: expect.any(String) })
      );
      expect(sql.roomMeta.get("roomLifecycleVersion")).toBe("1");
      expect(sql.players.get(playerId)).toMatchObject({ player_id: playerId, connected: 1 });

      const welcome = JSON.parse(String(serverSocket.send.mock.calls[0][0]));
      expect(welcome.messageType).toBe("SESSION");
      expect(JSON.parse(welcome.payloadJson)).toMatchObject({
        playerId,
        roomLifecycleVersion: 1,
        roomMembership: false
      });
      expect(sql.unexpectedQueries).toEqual([]);
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
