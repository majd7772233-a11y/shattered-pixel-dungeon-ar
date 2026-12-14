import { env } from "cloudflare:workers";
import { evictDurableObject, runInDurableObject } from "cloudflare:test";
import { describe, expect, it } from "vitest";

describe("MatchRoom real Durable Object SQLite lifecycle", () => {

  it("rolls back and replays the real Poison LifeLink MatchRoom action across DO eviction", async () => {
    const playerId = "phase9-live-handler-publisher-001";
    const requestId = "phase9-live-handler-poison-request-001";
    const roomId = env.MATCH_ROOM.idFromName("phase9-live-matchroom-poison-rollback-restart");
    const stub = env.MATCH_ROOM.get(roomId);
    const entityId = "phase9-live-linked-mob-0001";
    const poisonClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison";
    const linkClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink";
    const ratClass = "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat";
    const beforeHero = {
      hp: 9, ht: 20, pos: 9, shielding: 0, gold: 0, alchemyEnergy: 5,
      inventoryBundle: "native-inventory", inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
      notesBundle: "notes", questStateBundle: "quests", ankhCount: 0, blessedAnkhCount: 0,
      cooldown: 1,
      combatBundle: JSON.stringify({
        id: 21, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 9, HT: 20, pos: 9, items: "native-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
      buffCount: 2,
      buff_0: JSON.stringify({ buff: { __className: poisonClass, id: 44, time: 9, left: 9 } }),
      buffCooldown_0: 0,
      buff_1: JSON.stringify({ buff: { __className: linkClass, id: 45, time: 9, object: 7 } }),
      buffCooldown_1: 0
    };
    const afterHero = JSON.parse(JSON.stringify(beforeHero));
    afterHero.hp = 8;
    afterHero.buff_0 = JSON.stringify({ buff: { __className: poisonClass, id: 44, time: 10, left: 8 } });
    afterHero.buffCooldown_0 = 1;
    const afterCombat = JSON.parse(beforeHero.combatBundle);
    afterCombat.HP = 8;
    afterHero.combatBundle = JSON.stringify(afterCombat);
    const mobBundleBefore = JSON.stringify({
      mob: { __className: ratClass, id: 7, time: 9, HP: 20, HT: 20, pos: 25, max_lvl: 29, buffs: [] }
    });
    const mobBundleAfter = JSON.stringify({
      mob: { __className: ratClass, id: 7, time: 9, HP: 19, HT: 20, pos: 25, max_lvl: 29, buffs: [] }
    });
    const savedMob = {
      mobId: 7, entityId, name: "Rat", pos: 25, hp: 20, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundleBefore, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "",
      enemySeen: false, alerted: false, rewardClassName: ratClass,
      rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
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
    const mobDelta = {
      entityId, actorId: 7,
      hpBefore: 20, htBefore: 20, posBefore: 25, shieldBefore: 0,
      buffsBefore: "[]", serializedBundleBefore: mobBundleBefore,
      hpAfter: 19, htAfter: 20, posAfter: 25, shieldAfter: 0,
      buffsAfter: "[]", serializedBundleAfter: mobBundleAfter
    };
    const payload = {
      action: "SYNC_HERO_STATE",
      data: {
        sourceType: "BUFF_TICK", buffClass: poisonClass, buffId: 44,
        actorClockBefore: 9, sequenceBefore: 0,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta] })
      },
      heroStateJson: JSON.stringify(afterHero)
    };
    const envelope = JSON.stringify({
      protocolVersion: "1.0.0", messageType: "ACTION", requestId,
      payloadJson: JSON.stringify(payload)
    });
    const session = { playerId, sessionToken: "phase9-live-handler-session" };
    const sent = [];
    const socket = {
      send: (value) => { sent.push(String(value)); },
      deserializeAttachment: () => session
    };

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM mobs");
      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        playerId, session.sessionToken, 9, 9, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO mobs (mob_id,depth,name,pos,hp,ht,state) VALUES (?,?,?,?,?,?,?)",
        7, 1, "Rat", 25, 20, 20, "HUNTING"
      );
      const meta = [
        ["levelPublisher", playerId],
        ["levelPublisherTerm", "1"],
        ["levelPublisherReadyTerm", "1"],
        ["worldTime", "0"],
        ["depth", "1"],
        ["heroState:" + playerId, JSON.stringify(beforeHero)],
        ["levelSnapshot:1", JSON.stringify(levelSnapshot)]
      ];
      for (const [key,value] of meta) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }
      sql.exec("CREATE TRIGGER phase9_fail_matchroom_event BEFORE INSERT ON events BEGIN SELECT RAISE(ABORT, 'phase9 real MatchRoom event failure'); END");

      await instance.webSocketMessage(socket, envelope);

      expect(sent).toHaveLength(1);
      const error = JSON.parse(sent[0]);
      expect(error).toMatchObject({ messageType: "ERROR", requestId, sequence: 0 });
      expect(JSON.parse(error.payloadJson).error).toContain("phase9 real MatchRoom event failure");
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(9);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(20);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value).hp).toBe(9);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value).mobs[0].hp).toBe(20);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT sequence FROM events").toArray()).toHaveLength(0);
      expect(instance.currentSequence).toBe(0);

      sql.exec("DROP TRIGGER phase9_fail_matchroom_event");
      sent.length = 0;
      await instance.webSocketMessage(socket, envelope);
      expect(sent).toHaveLength(1);
      const accepted = JSON.parse(sent[0]);
      expect(accepted).toMatchObject({ messageType: "ACTION_ACCEPTED", requestId, sequence: 1 });
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(8);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(19);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value).hp).toBe(8);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value).mobs[0].hp).toBe(19);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(sql.exec("SELECT sequence,event_type FROM events").toArray()).toEqual([{ sequence: 1, event_type: "HERO_BUFF_TICKED" }]);
      expect(instance.currentSequence).toBe(1);
    });

    await evictDurableObject(stub);
    sent.length = 0;
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(instance.currentSequence).toBe(1);
      expect(instance.worldTime).toBeGreaterThanOrEqual(0);
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(8);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(19);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value).hp).toBe(8);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value).mobs[0].hp).toBe(19);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(sql.exec("SELECT sequence,event_type FROM events").toArray()).toEqual([{ sequence: 1, event_type: "HERO_BUFF_TICKED" }]);

      // The request is an idempotent replay across object recreation, not a second Mob/HP mutation.
      await instance.webSocketMessage(socket, envelope);
      expect(sent).toHaveLength(1);
      const replay = JSON.parse(sent[0]);
      expect(replay).toMatchObject({ messageType: "ACTION_ACCEPTED", requestId, sequence: 1 });
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(8);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(19);
      expect(sql.exec("SELECT sequence FROM events").toArray()).toEqual([{ sequence: 1 }]);
    });
  });

  it("routes OPEN_CHEST through the claim-aware handler and preserves exact request replay", async () => {
    const roomName = "phase21-open-chest-claim-routing-v2";
    const playerId = "phase21-open-chest-player-001";
    const sessionToken = "phase21-open-chest-session-001";
    const challengerId = "phase21-open-chest-player-002";
    const challengerSessionToken = "phase21-open-chest-session-002";
    const requestId = "phase21-open-chest-request-001";
    const replayRequestId = requestId;
    const conflictingRequestId = "phase21-open-chest-request-002";
    const heapId = "phase21-open-chest-heap-001";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const sent = [];
    const session = { playerId, sessionToken };
    const socket = {
      send: value => sent.push(String(value)),
      deserializeAttachment: () => session
    };
    const challengerSession = { playerId: challengerId, sessionToken: challengerSessionToken };
    const challengerSocket = {
      send: value => sent.push(String(value)),
      deserializeAttachment: () => challengerSession
    };
    const heroState = {
      hp: 20, ht: 20, pos: 9, shielding: 0, cooldown: 1, buffCount: 0,
      combatBundle: JSON.stringify({
        id: 21, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 20, HT: 20, pos: 9, items: "native-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
      inventoryBundle: "native-inventory",
      inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
      notesBundle: "notes", questStateBundle: "quests",
      ankhCount: 0, blessedAnkhCount: 0, gold: 0, alchemyEnergy: 5,
      ironKeyCount: 0, crystalKeyCount: 0, wornKeyCount: 0, goldenKeyCount: 0
    };
    const heroStateJson = JSON.stringify(heroState);
    const challengerHeroState = {
      ...heroState, pos: 11,
      combatBundle: JSON.stringify({ ...JSON.parse(heroState.combatBundle), pos: 11 })
    };
    const challengerHeroStateJson = JSON.stringify(challengerHeroState);
    const chest = {
      heapId, pos: 10, type: "CHEST", seen: true, haunted: false,
      hidden: false, autoExplored: false, items: []
    };
    const levelSnapshot = {
      schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
      entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson: "", nativeLevelMetadataBundle: "phase21-open-chest-native-level",
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [chest], traps: [], blobs: [], plants: [], mobs: [{
        mobId: 73, entityId: "phase21-interact-mob-0073", name: "Gnoll", pos: 12,
        hp: 20, ht: 20, shielding: 0, state: "Hunting", defenseSkill: 5,
        baseSpeed: 1, effectiveSpeed: 1, cooldown: 0, targetCell: -1,
        targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
        serializedBundle: JSON.stringify({ mob: { __className: "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Gnoll", id: 73, time: 10, HP: 20, HT: 20, pos: 12, buffs: [] } }),
        buffs: []
      }],
      visitedPositions: [], mappedPositions: []
    };
    const makeEnvelope = (id, ownerHeroStateJson = heroStateJson, from = 9) => JSON.stringify({
      protocolVersion: "1.0.0",
      messageType: "ACTION",
      requestId: id,
      payloadJson: JSON.stringify({
        action: "OPEN_CHEST",
        data: {
          depth: 1, from, targetPos: 10, heapId, heapType: "CHEST",
          engineActionCost: 1
        },
        heroStateJson: ownerHeroStateJson
      })
    });
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.gameMode = "COOP_DUNGEON";
      instance.gameStatus = "PLAYING";
      instance.currentDepth = 1;
      instance.currentSequence = 0;
      instance.worldTime = 0;
      instance.matchSeed = 123456;
      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        playerId, sessionToken, 9, 20, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        challengerId, challengerSessionToken, 11, 20, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO levels (depth,width,height,entrance_pos,exit_pos,seed) VALUES (?,?,?,?,?,?) ON CONFLICT(depth) DO UPDATE SET width=excluded.width,height=excluded.height,entrance_pos=excluded.entrance_pos,exit_pos=excluded.exit_pos,seed=excluded.seed",
        1, 32, 32, 0, 1023, 123456
      );
      for (const [key, value] of [
        ["levelPublisher", playerId],
        ["levelPublisherTerm", "1"],
        ["levelPublisherReadyTerm", "1"],
        ["depth", "1"],
        ["worldTime", "0"],
        ["gameMode", "COOP_DUNGEON"],
        ["gameStatus", "PLAYING"],
        ["heroState:" + playerId, heroStateJson],
        ["heroState:" + challengerId, challengerHeroStateJson],
        ["levelSnapshot:1", JSON.stringify(levelSnapshot)]
      ]) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }
      sql.exec("DELETE FROM level_tiles WHERE depth=?", 1);
      for (const tile of levelSnapshot.tiles) {
        sql.exec(
          "INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)",
          1, tile.pos, String(tile.terrain), 1, 0, 0, 0
        );
      }
      await instance.webSocketMessage(socket, makeEnvelope(requestId));
      expect(sent).toHaveLength(1);
      const accepted = JSON.parse(sent[0]);
      expect(accepted).toMatchObject({
        messageType: "ACTION_ACCEPTED", requestId, sequence: 1
      });
      const acceptedPayload = JSON.parse(accepted.payloadJson);
      expect(acceptedPayload).toMatchObject({
        status: "ACCEPTED", sequence: 1, eventType: "WORLD_ACTION_RESOLVED",
        action: {
          playerId, actionType: "OPEN_CHEST", depth: 1,
          from: 9, targetPos: 10, heapId, heapType: "CHEST"
        }
      });
      expect(sql.exec(
        "SELECT depth,heap_id,claimed_by,request_id FROM claimed_chest_instances WHERE depth=? AND heap_id=?",
        1, heapId
      ).toArray()).toEqual([{
        depth: 1, heap_id: heapId, claimed_by: playerId, request_id: requestId
      }]);
      const lock = sql.exec(
        "SELECT value FROM room_meta WHERE key=?",
        "nativeMutationPending:" + playerId
      ).toArray()[0];
      expect(JSON.parse(lock.value)).toMatchObject({
        playerId, requestId, actionType: "OPEN_CHEST", depth: 1
      });
      const roomLock = sql.exec(
        "SELECT value FROM room_meta WHERE key=?",
        "nativeRoomMutationPending"
      ).toArray()[0];
      expect(JSON.parse(roomLock.value)).toMatchObject({
        playerId, requestId, actionType: "OPEN_CHEST", depth: 1
      });
      expect(sql.exec(
        "SELECT sequence,event_type FROM events WHERE sequence=1"
      ).toArray()).toEqual([{ sequence: 1, event_type: "WORLD_ACTION_RESOLVED" }]);
      expect(instance.currentSequence).toBe(1);
      // Even the current publisher cannot replace the full Level while a native mutation awaits its post-state.
      const publisherSnapshotRequestId = "phase21-room-lock-publisher-snapshot-001";
      const ordinarySnapshot = {
        ...levelSnapshot,
        nativeWorldMutation: undefined,
        nativeMutationAction: undefined,
        nativeMutationRequestId: undefined,
        nativeMutationFrom: undefined,
        nativeMutationTargetPos: undefined
      };
      sent.length = 0;
      await instance.webSocketMessage(socket, JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "LEVEL_DATA",
        requestId: publisherSnapshotRequestId,
        payloadJson: JSON.stringify(ordinarySnapshot)
      }));
      expect(sent).toHaveLength(1);
      const blockedPublisherSnapshot = JSON.parse(sent[0]);
      expect(blockedPublisherSnapshot).toMatchObject({
        messageType: "ERROR", requestId: publisherSnapshotRequestId, sequence: 1
      });
      expect(JSON.parse(blockedPublisherSnapshot.payloadJson)).toEqual({ error: "NATIVE_MUTATION_PENDING" });
      expect(sql.exec("SELECT COUNT(*) AS count FROM events").toArray()[0].count).toBe(1);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()).toHaveLength(1);
      sent.length = 0;
      await instance.webSocketMessage(socket, makeEnvelope(replayRequestId));
      expect(sent).toHaveLength(1);
      const replay = JSON.parse(sent[0]);
      expect(replay).toMatchObject({
        messageType: "ACTION_ACCEPTED", requestId: replayRequestId, sequence: 1
      });
      expect(JSON.parse(replay.payloadJson)).toEqual(acceptedPayload);
      expect(sql.exec("SELECT sequence FROM events").toArray()).toEqual([{ sequence: 1 }]);
      expect(sql.exec(
        "SELECT request_id FROM claimed_chest_instances WHERE depth=? AND heap_id=?",
        1, heapId
      ).toArray()).toEqual([{ request_id: requestId }]);
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, makeEnvelope(conflictingRequestId, challengerHeroStateJson, 11));
      expect(sent).toHaveLength(1);
      const conflict = JSON.parse(sent[0]);
      expect(conflict).toMatchObject({
        messageType: "ERROR", requestId: conflictingRequestId, sequence: 1
      });
      expect(JSON.parse(conflict.payloadJson)).toEqual({
        error: "NATIVE_MUTATION_PENDING"
      });
      expect(sql.exec("SELECT COUNT(*) AS count FROM events").toArray()[0].count).toBe(1);
      expect(sql.exec(
        "SELECT request_id FROM processed_actions WHERE request_id=?",
        conflictingRequestId
      ).toArray()).toHaveLength(0);
      expect(sql.exec(
        "SELECT request_id FROM claimed_chest_instances WHERE depth=? AND heap_id=?",
        1, heapId
      ).toArray()).toEqual([{ request_id: requestId }]);
      expect(instance.currentSequence).toBe(1);
      // Reset only this fixture reservation to isolate the following INTERACT lock scenario.
      sql.exec("DELETE FROM room_meta WHERE key=?", "nativeRoomMutationPending");
      sql.exec("DELETE FROM room_meta WHERE key=?", "nativeMutationPending:"+playerId);
      const interactRequestId = "phase21-interact-pending-request-001";
      const interactEnvelope = JSON.stringify({ protocolVersion:"1.0.0", messageType:"ACTION", requestId:interactRequestId, payloadJson:JSON.stringify({ action:"INTERACT", data:{depth:1,from:11,targetPos:12,engineActionCost:1}, heroStateJson:challengerHeroStateJson }) });
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, interactEnvelope);
      expect(sent).toHaveLength(1);
      const interactAccepted = JSON.parse(sent[0]);
      expect(interactAccepted).toMatchObject({messageType:"ACTION_ACCEPTED",requestId:interactRequestId,sequence:2});
      const interactLock = sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeMutationPending:"+challengerId).toArray()[0];
      expect(JSON.parse(interactLock.value)).toMatchObject({playerId:challengerId,requestId:interactRequestId,actionType:"INTERACT",depth:1});
      const interactRoomLock = sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()[0];
      expect(JSON.parse(interactRoomLock.value)).toMatchObject({playerId:challengerId,requestId:interactRequestId,actionType:"INTERACT",depth:1});
      expect(instance.currentSequence).toBe(2);
      const blockedRequestId = "phase21-interact-followup-request-002";
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, JSON.stringify({protocolVersion:"1.0.0",messageType:"ACTION",requestId:blockedRequestId,payloadJson:JSON.stringify({action:"WAIT",data:{engineActionCost:1},heroStateJson:challengerHeroStateJson})}));
      expect(sent).toHaveLength(1);
      const blocked = JSON.parse(sent[0]);
      expect(blocked).toMatchObject({messageType:"ERROR",requestId:blockedRequestId,sequence:2});
      expect(JSON.parse(blocked.payloadJson)).toEqual({error:"NATIVE_MUTATION_PENDING"});
      expect(sql.exec("SELECT COUNT(*) AS count FROM events").toArray()[0].count).toBe(2);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id=?",blockedRequestId).toArray()).toHaveLength(0);
      expect(instance.currentSequence).toBe(2);
      // The exact accepted INTERACT post-state commits once, then releases both reservations.
      const afterInteractHero = { ...challengerHeroState, cooldown: 2 };
      const beforeInteractMob = levelSnapshot.mobs[0];
      const beforeInteractMobBundle = JSON.parse(beforeInteractMob.serializedBundle);
      const afterInteractMob = {
        ...beforeInteractMob,
        serializedBundle: JSON.stringify({
          mob: { ...beforeInteractMobBundle.mob, time: Number(beforeInteractMobBundle.mob.time) + 1 }
        })
      };
      const interactPostSnapshot = {
        ...levelSnapshot,
        nativeWorldMutation: true,
        nativeMutationAction: "INTERACT",
        nativeMutationRequestId: interactRequestId,
        nativeMutationFrom: 11,
        nativeMutationTargetPos: 12,
        heroStateJson: JSON.stringify(afterInteractHero),
        mobs: [afterInteractMob]
      };
      const interactSnapshotRequestId = "phase21-interact-post-snapshot-001";
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "LEVEL_DATA",
        requestId: interactSnapshotRequestId,
        payloadJson: JSON.stringify(interactPostSnapshot)
      }));
      expect(sent.map(value => JSON.parse(value))).toEqual(expect.arrayContaining([expect.objectContaining({ messageType: "ACK", requestId: interactSnapshotRequestId })]));
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeMutationPending:"+challengerId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT sequence,event_type FROM events ORDER BY sequence").toArray()).toEqual([
        { sequence: 1, event_type: "WORLD_ACTION_RESOLVED" },
        { sequence: 2, event_type: "WORLD_ACTION_RESOLVED" },
        { sequence: 3, event_type: "NATIVE_WORLD_MUTATION" }
      ]);
      expect(instance.currentSequence).toBe(3);
      const committedInteractSnapshot = JSON.parse(
        sql.exec("SELECT value FROM room_meta WHERE key=?", "levelSnapshot:1").toArray()[0].value
      );
      expect(committedInteractSnapshot.mobs[0].serializedBundle).toBe(afterInteractMob.serializedBundle);
      const afterInteractHeroJson = JSON.stringify(afterInteractHero);
      const afterCommitWaitRequestId = "phase21-interact-wait-after-commit-003";
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ACTION",
        requestId: afterCommitWaitRequestId,
        payloadJson: JSON.stringify({
          action: "WAIT",
          data: { engineActionCost: 1 },
          heroStateJson: afterInteractHeroJson
        })
      }));
      expect(sent.some(value => {
        const message = JSON.parse(value);
        return message.messageType === "ACTION_ACCEPTED" && message.requestId === afterCommitWaitRequestId;
      })).toBe(true);
      expect(instance.currentSequence).toBe(4);
      // A matching room reservation must still be released when the per-player lock row is missing.
      const missingPlayerLockRequestId = "phase21-interact-missing-player-lock-004";
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ACTION",
        requestId: missingPlayerLockRequestId,
        payloadJson: JSON.stringify({
          action: "INTERACT",
          data: { depth: 1, from: 11, targetPos: 12, engineActionCost: 1 },
          heroStateJson: afterInteractHeroJson
        })
      }));
      expect(sent.some(value => {
        const message = JSON.parse(value);
        return message.messageType === "ACTION_ACCEPTED" && message.requestId === missingPlayerLockRequestId;
      })).toBe(true);
      expect(instance.currentSequence).toBe(5);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()).toHaveLength(1);
      sql.exec("DELETE FROM room_meta WHERE key=?", "nativeMutationPending:" + challengerId);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeMutationPending:" + challengerId).toArray()).toHaveLength(0);

      const missingPlayerLockSnapshot = {
        ...JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelSnapshot:1").toArray()[0].value),
        nativeWorldMutation: true,
        nativeMutationAction: "INTERACT",
        nativeMutationRequestId: missingPlayerLockRequestId,
        nativeMutationFrom: 11,
        nativeMutationTargetPos: 12,
        heroStateJson: afterInteractHeroJson
      };
      const missingPlayerLockSnapshotRequestId = "phase21-interact-missing-player-lock-snapshot-005";
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "LEVEL_DATA",
        requestId: missingPlayerLockSnapshotRequestId,
        payloadJson: JSON.stringify(missingPlayerLockSnapshot)
      }));
      expect(sent.map(value => JSON.parse(value))).toEqual(expect.arrayContaining([
        expect.objectContaining({
          messageType: "ERROR",
          requestId: missingPlayerLockSnapshotRequestId
        })
      ]));
      const missingLockError = sent.map(value => JSON.parse(value)).find(
        message => message.requestId === missingPlayerLockSnapshotRequestId
      );
      expect(JSON.parse(missingLockError.payloadJson)).toEqual({ error: "INVALID_NATIVE_WORLD_MUTATION" });
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeMutationPending:" + challengerId).toArray()).toHaveLength(0);
      expect(instance.currentSequence).toBe(5);

      const afterMissingLockWaitRequestId = "phase21-interact-after-missing-player-lock-006";
      sent.length = 0;
      await instance.webSocketMessage(challengerSocket, JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ACTION",
        requestId: afterMissingLockWaitRequestId,
        payloadJson: JSON.stringify({
          action: "WAIT",
          data: { engineActionCost: 1 },
          heroStateJson: afterInteractHeroJson
        })
      }));
      expect(sent.some(value => {
        const message = JSON.parse(value);
        return message.messageType === "ACTION_ACCEPTED" && message.requestId === afterMissingLockWaitRequestId;
      })).toBe(true);
      expect(instance.currentSequence).toBe(6);
    });
  });


  it("awards one Survival mob kill and score once across rollback, replay and DO eviction", async () => {
    const playerId = "phase19b-survival-score-owner-001";
    const requestId = "phase19b-survival-score-request-001";
    const roomId = env.MATCH_ROOM.idFromName("phase19b-survival-score-rollback-restart");
    const stub = env.MATCH_ROOM.get(roomId);
    const entityId = "phase19b-survival-score-mob-0001";
    const poisonClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison";
    const linkClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink";
    const ratClass = "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat";
    const beforeHero = {
      hp: 9, ht: 20, pos: 9, shielding: 0, gold: 0, alchemyEnergy: 5,
      inventoryBundle: "native-inventory", inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
      notesBundle: "notes", questStateBundle: "quests", ankhCount: 0, blessedAnkhCount: 0,
      cooldown: 1,
      combatBundle: JSON.stringify({
        id: 21, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 9, HT: 20, pos: 9, items: "native-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
      buffCount: 2,
      buff_0: JSON.stringify({ buff: { __className: poisonClass, id: 44, time: 9, left: 9 } }),
      buffCooldown_0: 0,
      buff_1: JSON.stringify({ buff: { __className: linkClass, id: 45, time: 9, object: 7 } }),
      buffCooldown_1: 0
    };
    const afterHero = JSON.parse(JSON.stringify(beforeHero));
    afterHero.hp = 8;
    afterHero.buffCount = 1;
    afterHero.buff_0 = JSON.stringify({ buff: { __className: poisonClass, id: 44, time: 10, left: 8 } });
    delete afterHero.buff_1;
    delete afterHero.buffCooldown_1;
    afterHero.buffCooldown_0 = 1;
    const afterCombat = JSON.parse(beforeHero.combatBundle);
    afterCombat.HP = 8;
    afterCombat.exp = 2;
    afterHero.combatBundle = JSON.stringify(afterCombat);
    const mobBundleBefore = JSON.stringify({
      mob: { __className: ratClass, id: 7, time: 9, HP: 20, HT: 20, pos: 25, max_lvl: 29, buffs: [] }
    });
    const mobBundleAfter = mobBundleBefore; // Native LifeLink death deltas are tombstones; HP=0 is carried separately.
    const savedMob = {
      mobId: 7, entityId, name: "Rat", pos: 25, hp: 20, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundleBefore, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "",
      enemySeen: false, alerted: false, rewardClassName: ratClass,
      rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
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
    const mobDelta = {
      entityId, actorId: 7,
      hpBefore: 20, htBefore: 20, posBefore: 25, shieldBefore: 0,
      buffsBefore: "[]", serializedBundleBefore: mobBundleBefore,
      hpAfter: 0, htAfter: 20, posAfter: 25, shieldAfter: 0,
      buffsAfter: "[]", serializedBundleAfter: mobBundleAfter
    };
    const payload = {
      action: "SYNC_HERO_STATE",
      data: {
        sourceType: "BUFF_TICK", buffClass: poisonClass, buffId: 44,
        actorClockBefore: 9, sequenceBefore: 0,
        heroStateBeforeJson: JSON.stringify(beforeHero),
        secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [mobDelta], heaps: [] })
      },
      heroStateJson: JSON.stringify(afterHero)
    };
    const envelope = JSON.stringify({
      protocolVersion: "1.0.0", messageType: "ACTION", requestId,
      payloadJson: JSON.stringify(payload)
    });
    const session = { playerId, sessionToken: "phase19b-survival-score-session" };
    const sent = [];
    const socket = {
      send: (value) => { sent.push(String(value)); },
      deserializeAttachment: () => session
    };

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.gameMode = "SURVIVAL";
      instance.gameStatus = "PLAYING";
      instance.currentDepth = 1;
      sql.exec("DELETE FROM mobs");
      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,kills,deaths,score) VALUES (?,?,?,?,?,?,?,?,?,?)",
        playerId, session.sessionToken, 9, 9, 20, "ALIVE", 1, 0, 0, 0
      );
      sql.exec(
        "INSERT INTO mobs (mob_id,depth,name,pos,hp,ht,state) VALUES (?,?,?,?,?,?,?)",
        7, 1, "Rat", 25, 20, 20, "HUNTING"
      );
      const meta = [
        ["levelPublisher", playerId],
        ["levelPublisherTerm", "1"],
        ["levelPublisherReadyTerm", "1"],
        ["worldTime", "0"],
        ["depth", "1"],
        ["gameMode", "SURVIVAL"],
        ["survivalRulesVersion", "1"],
        ["survivalMaxDepth", "1"],
        ["survivalParticipant:" + playerId, "1"],
        ["heroState:" + playerId, JSON.stringify(beforeHero)],
        ["levelSnapshot:1", JSON.stringify(levelSnapshot)]
      ];
      for (const [key,value] of meta) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }
      sql.exec("CREATE TRIGGER phase19b_fail_survival_score_event BEFORE INSERT ON events BEGIN SELECT RAISE(ABORT, 'phase19b Survival score event failure'); END");

      await instance.webSocketMessage(socket, envelope);

      expect(sent).toHaveLength(1);
      const error = JSON.parse(sent[0]);
      expect(error).toMatchObject({ messageType: "ERROR", requestId, sequence: 0 });
      expect(JSON.parse(error.payloadJson).error).toContain("phase19b Survival score event failure");
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(9);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(20);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value).hp).toBe(9);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value).mobs[0].hp).toBe(20);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT sequence FROM events").toArray()).toHaveLength(0);
      expect(instance.currentSequence).toBe(0);
      expect(sql.exec("SELECT kills,score FROM players WHERE player_id = ?", playerId).toArray()[0]).toMatchObject({ kills: 0, score: 0 });
      expect(sql.exec("SELECT reward_id FROM native_mob_reward_claims").toArray()).toHaveLength(0);

      sql.exec("DROP TRIGGER phase19b_fail_survival_score_event");
      sent.length = 0;
      await instance.webSocketMessage(socket, envelope);
      expect(sent).toHaveLength(1);
      const accepted = JSON.parse(sent[0]);
      expect(accepted).toMatchObject({ messageType: "ACTION_ACCEPTED", requestId, sequence: 1 });
      expect(JSON.parse(accepted.payloadJson).action).toMatchObject({ survivalKillsDelta: 1, survivalScoreDelta: 1 });
      expect(sql.exec("SELECT kills,score FROM players WHERE player_id = ?", playerId).toArray()[0]).toMatchObject({ kills: 1, score: 1 });
      expect(sql.exec("SELECT reward_id FROM native_mob_reward_claims").toArray()).toEqual([{ reward_id: "mob-kill:1:phase19b-survival-score-mob-0001" }]);
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(8);
      expect(sql.exec("SELECT mob_id FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()).toHaveLength(0);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value).hp).toBe(8);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value).mobs).toHaveLength(0);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(sql.exec("SELECT sequence,event_type FROM events").toArray()).toEqual([{ sequence: 1, event_type: "HERO_BUFF_TICKED" }]);
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT kills,score FROM players WHERE player_id = ?", playerId).toArray()[0]).toMatchObject({ kills: 1, score: 1 });
      expect(sql.exec("SELECT reward_id FROM native_mob_reward_claims").toArray()).toHaveLength(1);
    });

    await evictDurableObject(stub);
    sent.length = 0;
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT kills,score FROM players WHERE player_id = ?", playerId).toArray()[0]).toMatchObject({ kills: 1, score: 1 });
      expect(sql.exec("SELECT reward_id FROM native_mob_reward_claims").toArray()).toHaveLength(1);
      expect(instance.worldTime).toBeGreaterThanOrEqual(0);
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(8);
      expect(sql.exec("SELECT mob_id FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()).toHaveLength(0);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value).hp).toBe(8);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value).mobs).toHaveLength(0);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(sql.exec("SELECT sequence,event_type FROM events").toArray()).toEqual([{ sequence: 1, event_type: "HERO_BUFF_TICKED" }]);

      // The request is an idempotent replay across object recreation, not a second Mob/HP mutation.
      await instance.webSocketMessage(socket, envelope);
      expect(sent).toHaveLength(1);
      const replay = JSON.parse(sent[0]);
      expect(replay).toMatchObject({ messageType: "ACTION_ACCEPTED", requestId, sequence: 1 });
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(8);
      expect(sql.exec("SELECT mob_id FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT sequence FROM events").toArray()).toEqual([{ sequence: 1 }]);
    });
  });


  it("records lethal environmental MOVE as a Deathmatch respawn in one real DO SQLite transaction", async () => {
    const playerId = "phase18-native-move-environment-death";
    const survivorId = "phase18-native-move-survivor";
    const requestId = "phase18-native-move-lethal-request";
    const roomId = env.MATCH_ROOM.idFromName("phase18-real-sqlite-native-move-environment-death");
    const stub = env.MATCH_ROOM.get(roomId);
    const beforeHero = {
      hp: 5, ht: 20, pos: 9, shielding: 0, gold: 0, alchemyEnergy: 5,
      inventoryBundle: "native-inventory", inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
      notesBundle: "notes", questStateBundle: "quests", ankhCount: 0, blessedAnkhCount: 0,
      ironKeyCount: 0, crystalKeyCount: 0, wornKeyCount: 0, goldenKeyCount: 0,
      cooldown: 0,
      combatBundle: JSON.stringify({
        id: 31, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 5, HT: 20, pos: 9, items: "native-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
      buffCount: 0
    };
    const afterHero = JSON.parse(JSON.stringify(beforeHero));
    afterHero.hp = 0;
    afterHero.pos = 10;
    afterHero.cooldown = 1;
    const afterCombat = JSON.parse(beforeHero.combatBundle);
    afterCombat.HP = 0;
    afterCombat.pos = 10;
    afterHero.combatBundle = JSON.stringify(afterCombat);

    const levelSnapshot = {
      schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
      entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson: JSON.stringify(afterHero), nativeLevelMetadataBundle: "native-level-metadata",
      nativeWorldMutation: true, nativeMutationAction: "MOVE",
      nativeMutationRequestId: requestId, nativeMutationFrom: 9, nativeMutationTargetPos: 10,
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
      visitedPositions: [], mappedPositions: []
    };
    const acceptedAction = {
      status: "ACCEPTED",
      eventType: "MOVE_INTENT_ACCEPTED",
      action: { playerId, pos: 10, from: 9, to: 10, depth: 1, environmentStepConfirmed: true },
      actionCost: 1
    };
    const payload = {
      nativeWorldMutation: true,
      nativeMutationAction: "MOVE",
      nativeMutationRequestId: requestId,
      nativeMutationFrom: 9,
      nativeMutationTargetPos: 10,
      ...levelSnapshot
    };
    const envelope = JSON.stringify({
      protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: requestId + "-snapshot",
      payloadJson: JSON.stringify(payload)
    });
    const session = { playerId, sessionToken: "phase18-native-move-session" };
    const sent = [];
    const survivorSent = [];
    const socket = {
      send: (value) => { sent.push(String(value)); },
      deserializeAttachment: () => session
    };
    const survivorSession = {
      playerId: survivorId, sessionToken: "phase18-native-move-survivor-session"
    };
    const survivorSocket = {
      send: (value) => { survivorSent.push(String(value)); },
      deserializeAttachment: () => survivorSession
    };

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.gameMode = "DEATHMATCH";
      instance.gameStatus = "PLAYING";
      instance.currentDepth = 1;
      instance.currentSequence = 0;
      instance.worldTime = 0;
      state.getWebSockets = () => [socket, survivorSocket];
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "publisherHandoffIntegrityHold").toArray()).toHaveLength(0);

      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        playerId, session.sessionToken, 9, 5, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        survivorId, "phase18-native-move-survivor-session", 40, 20, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO processed_actions (request_id,player_id,sequence,result_json,request_fingerprint,authority_id,completion_fingerprint) VALUES (?,?,?,?,?,?,?)",
        requestId, playerId, 0, JSON.stringify(acceptedAction), "accepted-move-fingerprint", null, null
      );

      const meta = [
        ["gameMode", "DEATHMATCH"],
        ["gameStatus", "PLAYING"],
        ["depth", "1"],
        ["worldTime", "0"],
        ["levelPublisher", playerId],
        ["levelPublisherTerm", "1"],
        ["levelPublisherReadyTerm", "1"],
        ["heroState:" + playerId, JSON.stringify(beforeHero)],
        ["nativeMutationPending:" + playerId, JSON.stringify({ playerId, requestId, actionType: "MOVE", depth: 1, createdAt: Date.now() })],
        ["nativeRoomMutationPending", JSON.stringify({ playerId, requestId, actionType: "MOVE", depth: 1, createdAt: Date.now() })],
        ["heroState:" + survivorId, JSON.stringify({ ...beforeHero, hp: 20, pos: 40 })],
        ["levelSnapshot:1", JSON.stringify({ ...levelSnapshot, nativeWorldMutation: undefined,
          nativeMutationAction: undefined, nativeMutationRequestId: undefined,
          nativeMutationFrom: undefined, nativeMutationTargetPos: undefined,
          heroStateJson: JSON.stringify(beforeHero) })],

      ];
      for (const [key, value] of meta) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      sql.exec("CREATE TRIGGER phase18_fail_lethal_level_data BEFORE INSERT ON level_tiles BEGIN SELECT RAISE(ABORT, 'phase18 forced lethal mutation rollback'); END");
      await instance.webSocketMessage(socket, envelope);
      expect(sent).toHaveLength(1);
      const failedCommit = JSON.parse(sent[0]);
      expect(failedCommit).toMatchObject({ messageType: "ERROR", requestId: requestId + "-snapshot", sequence: 0 });
      expect(JSON.parse(failedCommit.payloadJson).error).toBe("LEVEL_DATA_COMMIT_FAILED");
      expect(sql.exec("SELECT hp,ht,pos,state,deaths FROM players WHERE player_id = ?", playerId).toArray()[0])
        .toMatchObject({ hp: 5, ht: 20, pos: 9, state: "ALIVE", deaths: 0 });
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT COUNT(*) AS count FROM events").toArray()[0].count).toBe(0);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value).heroStateJson)
        .toBe(JSON.stringify(beforeHero));
      expect(instance.currentSequence).toBe(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()).toHaveLength(1);
      expect(instance.gameStatus).toBe("PLAYING");

      sql.exec("DROP TRIGGER phase18_fail_lethal_level_data");
      sent.length = 0;
      survivorSent.length = 0;
      await instance.webSocketMessage(socket, envelope);

      const player = sql.exec(
        "SELECT hp,ht,pos,state,deaths FROM players WHERE player_id = ?", playerId
      ).toArray()[0];
      expect(player).toMatchObject({ hp: 0, ht: 20, pos: 10, state: "RESPAWNING", deaths: 1 });
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId).toArray()).toHaveLength(1);
      const respawn = JSON.parse(sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId
      ).toArray()[0].value);
      expect(respawn).toMatchObject({ depth: 1, issuedAtSequence: 1 });
      expect(respawn.respawnId).toMatch(/^[0-9a-f-]{36}$/i);
      expect(sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + playerId
      ).toArray()).toHaveLength(0);
      const committedEvents = sql.exec(
        "SELECT sequence,event_type FROM events ORDER BY sequence"
      ).toArray();
      expect(committedEvents).toEqual([{ sequence: 1, event_type: "NATIVE_WORLD_MUTATION" }]);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()).toHaveLength(0);
      expect(instance.gameStatus).toBe("PLAYING");

      const messages = sent.map((value) => JSON.parse(value));
      expect(messages.some((message) => message.messageType === "ACK" && message.requestId === requestId + "-snapshot")).toBe(true);
      const privateSnapshot = messages.find((message) =>
        message.messageType === "SNAPSHOT" || message.messageType === "LEVEL_SNAPSHOT"
      );
      expect(privateSnapshot).toBeDefined();
      expect(JSON.stringify(privateSnapshot)).toContain(respawn.respawnId);
      const survivorMessages = survivorSent.map((value) => JSON.parse(value));
      expect(survivorMessages.some((message) =>
        message.messageType === "SNAPSHOT" || message.messageType === "LEVEL_SNAPSHOT"
      )).toBe(true);
      expect(JSON.stringify(survivorMessages)).not.toContain(respawn.respawnId);
    });
  });

  it("accepts and atomically consumes a Deathmatch REVIVE grant through an actual WebSocketPair client", async () => {
    const playerId = "phase18-real-do-revive-player";
    const requestId = "phase18-real-do-revive-request-001";
    const respawnId = "8f6d75a1-23b8-4d26-bb8a-8a9a0f100001";
    const roomName = "phase18-real-sqlite-deathmatch-revive-action";
    const roomId = env.MATCH_ROOM.idFromName(roomName);
    const stub = env.MATCH_ROOM.get(roomId);
    const response = await stub.fetch(new Request(
      "https://match.test/room/" + roomName + "/websocket?lifecycle=1&playerId=" + encodeURIComponent(playerId),
      { headers: { Upgrade: "websocket" } }
    ));
    expect(response.status).toBe(101);
    const socket = response.webSocket;
    expect(socket).toBeTruthy();
    socket.accept();
    const inboxMessages = [];
    const inboxWaiters = [];
    socket.addEventListener("message", event => {
      let message;
      try { message = JSON.parse(String(event.data)); } catch (_) { return; }
      inboxMessages.push(message);
      for (let index = inboxWaiters.length - 1; index >= 0; index--) {
        const waiter = inboxWaiters[index];
        if (!waiter.predicate(message)) continue;
        clearTimeout(waiter.timeout);
        inboxWaiters.splice(index, 1);
        waiter.resolve(message);
      }
    });
    const waitForMessage = (predicate, description, afterIndex = 0) => {
      const existing = inboxMessages.slice(afterIndex).find(predicate);
      if (existing) return Promise.resolve(existing);
      return new Promise((resolve, reject) => {
        const waiter = { predicate, resolve, reject, timeout: null };
        waiter.timeout = setTimeout(() => {
          const index = inboxWaiters.indexOf(waiter);
          if (index >= 0) inboxWaiters.splice(index, 1);
          reject(new Error("Timed out waiting for " + description));
        }, 5000);
        inboxWaiters.push(waiter);
      });
    };
    const welcome = await waitForMessage(message => message.messageType === "SESSION", "real REVIVE session");
    const session = JSON.parse(welcome.payloadJson);
    expect(session.playerId).toBe(playerId);
    expect(session.sessionToken).toBeTruthy();
    const deadHero = {
      hp: 0, ht: 20, pos: 9, shielding: 0, cooldown: 7,
      combatBundle: JSON.stringify({
        id: 51, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 0, HT: 20, pos: 9, items: "server-trusted-respawn-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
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
      ironKeyCount: 1, crystalKeyCount: 2, wornKeyCount: 3, goldenKeyCount: 4,
      ankhCount: 0, blessedAnkhCount: 0, buffCount: 0
    };
    const revivedHero = JSON.parse(JSON.stringify(deadHero));
    revivedHero.hp = 20;
    revivedHero.pos = 10;
    revivedHero.cooldown = 999;
    revivedHero.inventoryBundle = "client-forged-inventory";
    revivedHero.inventoryItemsJson = "client-forged-items";
    revivedHero.nativeItemEconomyJson = "client-forged-economy";
    revivedHero.quickslotsJson = "client-forged-quickslots";
    revivedHero.gold = 999999;
    revivedHero.alchemyEnergy = 999999;
    revivedHero.runProgressBundle = "client-forged-run-progress";
    revivedHero.potionStatusBundle = "client-forged-potions";
    revivedHero.scrollStatusBundle = "client-forged-scrolls";
    revivedHero.notesBundle = "client-forged-notes";
    revivedHero.questStateBundle = "client-forged-quests";
    revivedHero.ironKeyCount = 999;
    revivedHero.crystalKeyCount = 999;
    revivedHero.wornKeyCount = 999;
    revivedHero.goldenKeyCount = 999;
    const revivedCombat = JSON.parse(deadHero.combatBundle);
    revivedCombat.HP = 20;
    revivedCombat.pos = 10;
    revivedHero.combatBundle = JSON.stringify(revivedCombat);

    const levelSnapshot = {
      schemaVersion: 1, depth: 1, width: 32, height: 32, viewDistance: 8, branch: 0,
      entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson: JSON.stringify(deadHero), nativeLevelMetadataBundle: "{}",
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
      visitedPositions: [], mappedPositions: []
    };
    const reviveData = {
      revivalKind: "DEATHMATCH_RESPAWN", respawnId, combatDepth: 1,
      targetHpBefore: 0, targetHtBefore: 20, targetPosBefore: 9,
      targetHp: 20, targetHt: 20, targetPosAfter: 10,
      targetShieldBefore: 0, targetShieldAfter: 0,
      targetBuffsBefore: "[]", targetBuffs: "[]",
      ankhCountBefore: 0, ankhCountAfter: 0,
      blessedAnkhCountBefore: 0, blessedAnkhCountAfter: 0
    };
    const envelope = JSON.stringify({
      protocolVersion: "1.0.0", messageType: "ACTION", requestId,
      payloadJson: JSON.stringify({
        action: "REVIVE", data: reviveData, heroStateJson: JSON.stringify(revivedHero)
      })
    });

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.gameMode = "DEATHMATCH";
      instance.gameStatus = "PLAYING";
      instance.currentDepth = 1;
      instance.currentSequence = 1;
      instance.worldTime = 1;
      sql.exec("DELETE FROM players");
      sql.exec("DELETE FROM mobs");
      sql.exec("DELETE FROM level_tiles");
      sql.exec("INSERT OR REPLACE INTO levels (depth,width,height,entrance_pos,exit_pos,seed) VALUES (?,?,?,?,?,?)",
        1, 32, 32, 0, 1023, 123456);
      for (let pos = 0; pos < 1024; pos++) {
        sql.exec("INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)",
          1, pos, "1", 1, 0, 0, 0);
      }
      sql.exec("INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        playerId, session.sessionToken, 9, 0, 20, "RESPAWNING", 1);
      const pendingGrant = JSON.stringify({ respawnId, depth: 1, issuedAtSequence: 1, createdAt: Date.now() });
      const meta = [
        ["roomLifecycleVersion", "1"], ["roomCreated", "1"], ["roomClosed", "0"],
        ["roomLifecycleState", "PLAYING"], ["roomOwnerId", playerId], ["roomCapacity", "6"],
        ["roomMember:" + playerId, JSON.stringify({ joinedAt: 1, role: "OWNER" })],
        ["gameMode", "DEATHMATCH"], ["gameStatus", "PLAYING"], ["depth", "1"],
        ["currentSequence", "1"], ["worldTime", "1"],
        ["heroState:" + playerId, JSON.stringify(deadHero)],
        ["pendingRespawn:" + playerId, pendingGrant],
        ["levelSnapshot:1", JSON.stringify(levelSnapshot)]
      ];
      for (const [key, value] of meta) {
        sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value);
      }
      sql.exec("CREATE TRIGGER phase18_fail_revive_event BEFORE INSERT ON events WHEN NEW.event_type = 'PLAYER_REVIVED' BEGIN SELECT RAISE(ABORT, 'phase18 forced revive event rollback'); END");
    });

    socket.send(envelope);
    const rollbackReply = await waitForMessage(message => message.messageType === "ERROR" && message.requestId === requestId,
      "REVIVE rollback error over actual WebSocket");
    expect(rollbackReply.messageType).toBe("ERROR");

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(sql.exec("SELECT hp,ht,pos,state FROM players WHERE player_id = ?", playerId).toArray()[0])
        .toMatchObject({ hp: 0, ht: 20, pos: 9, state: "RESPAWNING" });
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId).toArray()[0].value))
        .toMatchObject({ respawnId, depth: 1, issuedAtSequence: 1 });
      expect(sql.exec("SELECT COUNT(*) AS count FROM events").toArray()[0].count).toBe(0);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(0);
      expect(instance.currentSequence).toBe(1);
      sql.exec("DROP TRIGGER phase18_fail_revive_event");
    });

    const successMessageStart = inboxMessages.length;
    socket.send(envelope);
    const successReply = await waitForMessage(message => (message.messageType === "ACTION_ACCEPTED" || message.messageType === "ERROR") && message.requestId === requestId,
      "accepted REVIVE over actual WebSocket", successMessageStart);
    if (successReply.messageType === "ERROR") throw new Error("Actual REVIVE WebSocket rejection: " + successReply.payloadJson);
    expect(successReply.messageType).toBe("ACTION_ACCEPTED");

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      const player = sql.exec("SELECT hp,ht,pos,state FROM players WHERE player_id = ?", playerId).toArray()[0];
      expect(player).toMatchObject({ hp: 20, ht: 20, pos: 10, state: "ALIVE" });
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId).toArray()).toHaveLength(0);
      const persistedHero = JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value);
      expect(persistedHero).toMatchObject({
        hp: 20, ht: 20, pos: 10, cooldown: 7,
        inventoryBundle: "server-trusted-respawn-inventory",
        inventoryItemsJson: '[{"itemId":"server-trusted-item","quantity":1}]',
        nativeItemEconomyJson: '[{"itemId":"server-trusted-item","nativeValue":25}]',
        quickslotsJson: '[{"slot":0,"itemId":"server-trusted-item"}]',
        gold: 50, alchemyEnergy: 4, runProgressBundle: "server-trusted-respawn-run-progress",
        potionStatusBundle: "server-trusted-potion-knowledge", scrollStatusBundle: "server-trusted-scroll-knowledge",
        notesBundle: "server-trusted-notes", questStateBundle: "server-trusted-quests",
        ironKeyCount: 1, crystalKeyCount: 2, wornKeyCount: 3, goldenKeyCount: 4
      });
      const events = sql.exec("SELECT sequence,event_type,sender_id,payload FROM events ORDER BY sequence").toArray();
      expect(events).toHaveLength(1);
      expect(events[0]).toMatchObject({ sequence: 2, event_type: "PLAYER_REVIVED", sender_id: playerId });
      expect(JSON.parse(events[0].payload)).toMatchObject({
        playerId, hp: 20, ht: 20, pos: 10, revivalKind: "DEATHMATCH_RESPAWN"
      });
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(instance.currentSequence).toBe(2);
    });

    const replayMessageStart = inboxMessages.length;
    socket.send(envelope);
    await waitForMessage(message => message.messageType === "ACTION_ACCEPTED" && message.requestId === requestId,
      "idempotent REVIVE replay over actual WebSocket", replayMessageStart);

    const competingRequestId = requestId + "-concurrent-replay";
    const competingEnvelope = JSON.stringify({
      protocolVersion: "1.0.0", messageType: "ACTION", requestId: competingRequestId,
      payloadJson: JSON.stringify({ action: "REVIVE", data: reviveData, heroStateJson: JSON.stringify(revivedHero) })
    });
    const competingMessageStart = inboxMessages.length;
    socket.send(envelope);
    socket.send(competingEnvelope);
    const [competingReplayReply, competingGrantError] = await Promise.all([
      waitForMessage(message => message.messageType === "ACTION_ACCEPTED" && message.requestId === requestId,
        "concurrent original REVIVE replay", competingMessageStart),
      waitForMessage(message => message.messageType === "ERROR" && message.requestId === competingRequestId,
        "competing fresh-request grant rejection", competingMessageStart)
    ]);
    expect(competingReplayReply.messageType).toBe("ACTION_ACCEPTED");
    expect(competingGrantError.requestId).toBe(competingRequestId);

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(sql.exec("SELECT COUNT(*) AS count FROM events WHERE event_type = 'PLAYER_REVIVED'").toArray()[0].count).toBe(1);
      expect(sql.exec("SELECT sequence,event_type FROM events ORDER BY sequence").toArray())
        .toEqual([{ sequence: 2, event_type: "PLAYER_REVIVED" }]);
      expect(instance.currentSequence).toBe(2);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", competingRequestId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT hp,ht,pos,state FROM players WHERE player_id = ?", playerId).toArray()[0])
        .toMatchObject({ hp: 20, ht: 20, pos: 10, state: "ALIVE" });
    });
    socket.close(1000, "REVIVE WebSocket integration complete");
  });

  it("records lethal environmental MOVE as PvP Arena spectator elimination and match end in one real DO SQLite transaction", async () => {
    const playerId = "phase18-native-move-pvp-environment-death";
    const survivorId = "phase18-native-move-pvp-survivor";
    const requestId = "phase18-native-move-pvp-lethal-request";
    const roomId = env.MATCH_ROOM.idFromName("phase18-real-sqlite-native-move-pvp-arena-death");
    const stub = env.MATCH_ROOM.get(roomId);
    const beforeHero = {
      hp: 5, ht: 20, pos: 9, shielding: 0, gold: 0, alchemyEnergy: 5,
      inventoryBundle: "native-inventory", inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
      notesBundle: "notes", questStateBundle: "quests", ankhCount: 0, blessedAnkhCount: 0,
      ironKeyCount: 0, crystalKeyCount: 0, wornKeyCount: 0, goldenKeyCount: 0,
      cooldown: 0,
      combatBundle: JSON.stringify({
        id: 31, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 5, HT: 20, pos: 9, items: "native-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
      buffCount: 0
    };
    const afterHero = JSON.parse(JSON.stringify(beforeHero));
    afterHero.hp = 0;
    afterHero.pos = 10;
    afterHero.cooldown = 1;
    const afterCombat = JSON.parse(beforeHero.combatBundle);
    afterCombat.HP = 0;
    afterCombat.pos = 10;
    afterHero.combatBundle = JSON.stringify(afterCombat);

    const levelSnapshot = {
      schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
      entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson: JSON.stringify(afterHero), nativeLevelMetadataBundle: "native-level-metadata",
      nativeWorldMutation: true, nativeMutationAction: "MOVE",
      nativeMutationRequestId: requestId, nativeMutationFrom: 9, nativeMutationTargetPos: 10,
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
      visitedPositions: [], mappedPositions: []
    };
    const acceptedAction = {
      status: "ACCEPTED",
      eventType: "MOVE_INTENT_ACCEPTED",
      action: { playerId, pos: 10, from: 9, to: 10, depth: 1, environmentStepConfirmed: true },
      actionCost: 1
    };
    const payload = {
      nativeWorldMutation: true,
      nativeMutationAction: "MOVE",
      nativeMutationRequestId: requestId,
      nativeMutationFrom: 9,
      nativeMutationTargetPos: 10,
      ...levelSnapshot
    };
    const envelope = JSON.stringify({
      protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: requestId + "-snapshot",
      payloadJson: JSON.stringify(payload)
    });
    const session = { playerId, sessionToken: "phase18-native-move-session" };
    const sent = [];
    const survivorSent = [];
    const socket = {
      send: (value) => { sent.push(String(value)); },
      deserializeAttachment: () => session
    };
    const survivorSession = {
      playerId: survivorId, sessionToken: "phase18-native-move-pvp-survivor-session"
    };
    const survivorSocket = {
      send: (value) => { survivorSent.push(String(value)); },
      deserializeAttachment: () => survivorSession
    };

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.gameMode = "PVP_ARENA";
      instance.gameStatus = "PLAYING";
      instance.currentDepth = 1;
      instance.currentSequence = 0;
      instance.worldTime = 0;
      state.getWebSockets = () => [socket, survivorSocket];
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "publisherHandoffIntegrityHold").toArray()).toHaveLength(0);

      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        playerId, session.sessionToken, 9, 5, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        survivorId, "phase18-native-move-pvp-survivor-session", 40, 20, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO processed_actions (request_id,player_id,sequence,result_json,request_fingerprint,authority_id,completion_fingerprint) VALUES (?,?,?,?,?,?,?)",
        requestId, playerId, 0, JSON.stringify(acceptedAction), "accepted-move-fingerprint", null, null
      );

      const meta = [
        ["gameMode", "PVP_ARENA"],
        ["gameStatus", "PLAYING"],
        ["depth", "1"],
        ["worldTime", "0"],
        ["levelPublisher", playerId],
        ["levelPublisherTerm", "1"],
        ["levelPublisherReadyTerm", "1"],
        ["heroState:" + playerId, JSON.stringify(beforeHero)],
        ["nativeMutationPending:" + playerId, JSON.stringify({ playerId, requestId, actionType: "MOVE", depth: 1, createdAt: Date.now() })],
        ["nativeRoomMutationPending", JSON.stringify({ playerId, requestId, actionType: "MOVE", depth: 1, createdAt: Date.now() })],
        ["heroState:" + survivorId, JSON.stringify({ ...beforeHero, hp: 20, pos: 40 })],
        ["levelSnapshot:1", JSON.stringify({ ...levelSnapshot, nativeWorldMutation: undefined,
          nativeMutationAction: undefined, nativeMutationRequestId: undefined,
          nativeMutationFrom: undefined, nativeMutationTargetPos: undefined,
          heroStateJson: JSON.stringify(beforeHero) })],

      ];
      for (const [key, value] of meta) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      await instance.webSocketMessage(socket, envelope);

      const player = sql.exec(
        "SELECT hp,ht,pos,state,deaths FROM players WHERE player_id = ?", playerId
      ).toArray()[0];
      expect(player).toMatchObject({ hp: 0, ht: 20, pos: 10, state: "SPECTATOR", deaths: 1 });
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingRespawn:" + playerId).toArray()).toHaveLength(0);
      const matchResult = JSON.parse(sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "matchResult"
      ).toArray()[0].value);
      expect(matchResult).toMatchObject({
        gameMode: "PVP_ARENA", reason: "LAST_PLAYER_STANDING", winnerId: survivorId, draw: false
      });
      expect(sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + playerId
      ).toArray()).toHaveLength(0);
      const committedEvents = sql.exec(
        "SELECT sequence,event_type FROM events ORDER BY sequence"
      ).toArray();
      expect(committedEvents).toEqual([
        { sequence: 1, event_type: "NATIVE_WORLD_MUTATION" },
        { sequence: 2, event_type: "MATCH_END" }
      ]);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?", requestId).toArray()).toHaveLength(1);
      expect(instance.currentSequence).toBe(2);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "nativeRoomMutationPending").toArray()).toHaveLength(0);
      expect(instance.gameStatus).toBe("ENDED");

      const messages = sent.map((value) => JSON.parse(value));
      expect(messages.some((message) => message.messageType === "ACK" && message.requestId === requestId + "-snapshot")).toBe(true);
      expect(messages.some((message) => message.messageType === "EVENT_BATCH"
        && JSON.parse(message.payloadJson).some((event) => event.eventType === "MATCH_END"))).toBe(true);
      const survivorMessages = survivorSent.map((value) => JSON.parse(value));
      expect(survivorMessages.some((message) =>
        message.messageType === "SNAPSHOT" || message.messageType === "LEVEL_SNAPSHOT"
      )).toBe(true);
      expect(survivorMessages.some((message) => message.messageType === "EVENT_BATCH"
        && JSON.parse(message.payloadJson).some((event) => event.eventType === "MATCH_END"))).toBe(true);
    });
  });

  it("transfers publisher authority in real DO SQLite only after a persisted snapshot and closes pending combat", async () => {
    const oldPublisher = "phase9-real-handoff-old-publisher";
    const nextPublisher = "phase9-real-handoff-next-publisher";
    const attackerId = "phase9-real-handoff-z-attacker";
    const requestId = "phase9-real-handoff-pending-combat";
    const entityId = "phase9-real-handoff-linked-mob";
    const roomId = env.MATCH_ROOM.idFromName("phase9-real-sqlite-publisher-handoff");
    const stub = env.MATCH_ROOM.get(roomId);
    const ratClass = "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat";
    const heroState = {
      hp: 9, ht: 20, pos: 9, shielding: 0, gold: 0, alchemyEnergy: 5,
      inventoryBundle: "native-inventory", inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
      notesBundle: "notes", questStateBundle: "quests", ankhCount: 0, blessedAnkhCount: 0,
      cooldown: 1,
      combatBundle: JSON.stringify({
        id: 21, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 9, HT: 20, pos: 9, items: "native-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
      buffCount: 0
    };
    const mobBundle = JSON.stringify({
      mob: { __className: ratClass, id: 7, time: 9, HP: 20, HT: 20, pos: 25, max_lvl: 29, buffs: [] }
    });
    const savedMob = {
      mobId: 7, entityId, name: "Rat", pos: 25, hp: 20, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundle, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "",
      enemySeen: false, alerted: false, rewardClassName: ratClass,
      rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
      rewardSpawningWeight: 1, rewardMonkEnergy: 1
    };
    const levelSnapshot = {
      schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
      entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson: JSON.stringify(heroState), nativeLevelMetadataBundle: "native-level-metadata",
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [],
      mobs: [savedMob], visitedPositions: [], mappedPositions: []
    };
    const sent = { next: [], attacker: [] };
    const liveSockets = [
      {
        send: (value) => sent.next.push(String(value)),
        deserializeAttachment: () => ({ playerId: nextPublisher, sessionToken: nextPublisher + "-token" })
      },
      {
        send: (value) => sent.attacker.push(String(value)),
        deserializeAttachment: () => ({ playerId: attackerId, sessionToken: attackerId + "-token" })
      }
    ];
    const closingSocket = {
      deserializeAttachment: () => ({ playerId: oldPublisher, sessionToken: oldPublisher + "-token" })
    };

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.currentDepth = 1;
      instance.currentSequence = 0;
      instance.worldTime = 0;
      instance.matchSeed = 123456;
      instance.gameStatus = "PLAYING";
      instance.state.getWebSockets = () => liveSockets;

      // initDatabase() seeds default depth-one Mobs. Replace them so SQL rows and the
      // trusted serialized level snapshot describe the same stable Mob ID and HP.
      sql.exec("DELETE FROM mobs WHERE depth = ?", 1);

      for (const playerId of [oldPublisher, nextPublisher, attackerId]) {
        sql.exec(
          "INSERT INTO players (player_id,session_token,class_name,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?,?)",
          playerId, playerId + "-token", "WARRIOR", 9, 9, 20, "ALIVE", 1
        );
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "heroState:" + playerId, JSON.stringify(heroState)
        );
      }
      sql.exec(
        "INSERT INTO mobs (mob_id,depth,name,pos,hp,ht,state) VALUES (?,?,?,?,?,?,?)",
        7, 1, "Rat", 25, 20, 20, "HUNTING"
      );
      const meta = [
        ["levelPublisher", oldPublisher],
        ["levelPublisherTerm", "4"],
        ["levelPublisherReadyTerm", "4"],
        ["worldTime", "0"],
        ["depth", "1"],
        ["levelSnapshot:1", JSON.stringify(levelSnapshot)],
        ["pendingCombat:" + requestId, JSON.stringify({
          requestId, attackerId, authorityId: oldPublisher,
          targetType: "MOB", targetId: entityId,
          targetLockKey: "MOB:" + entityId, createdAt: Date.now()
        })],
        ["pendingCombatAttacker:" + attackerId, requestId],
        ["pendingCombatTarget:MOB:" + entityId, requestId],
        ["nativeMutationPending:" + oldPublisher, JSON.stringify({
          playerId: oldPublisher, requestId: "old-publisher-native-mutation", actionType: "ATTACK"
        })]
      ];
      for (const [key,value] of meta) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      await instance.webSocketClose(closingSocket, 1006, "publisher disconnected", false);

      expect(sql.exec("SELECT connected FROM players WHERE player_id = ?", oldPublisher).toArray()[0].connected).toBe(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray()[0].value).toBe(nextPublisher);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value).toBe("5");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherReadyTerm").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombat:" + requestId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombatAttacker:" + attackerId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombatTarget:MOB:" + entityId).toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + oldPublisher).toArray()).toHaveLength(0);

      const nextMessages = sent.next.map(value => JSON.parse(value));
      const snapshotIndex = nextMessages.findIndex(message => message.messageType === "SNAPSHOT");
      const authorityIndex = nextMessages.findIndex(message => message.messageType === "LEVEL_PUBLISHER_CHANGED");
      expect(snapshotIndex).toBeGreaterThanOrEqual(0);
      expect(authorityIndex).toBeGreaterThan(snapshotIndex);
      expect(JSON.parse(nextMessages[snapshotIndex].payloadJson).level.mobs[0]).toMatchObject({
        entityId, mobId: 7, hp: 20
      });
      expect(JSON.parse(nextMessages[authorityIndex].payloadJson)).toMatchObject({
        publisherId: nextPublisher, term: 5, reason: "PUBLISHER_DISCONNECTED"
      });

      const attackerError = sent.attacker.map(value => JSON.parse(value))
        .find(message => message.messageType === "ERROR" && message.requestId === requestId);
      expect(attackerError).toBeTruthy();
      expect(attackerError.sequence).toBe(0);
      expect(JSON.parse(attackerError.payloadJson).error).toBe("NATIVE_COMBAT_AUTHORITY_CHANGED");
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(instance.currentDepth).toBe(1);
      expect(instance.currentSequence).toBe(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray()[0].value).toBe(nextPublisher);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value).toBe("5");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherReadyTerm").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT connected FROM players WHERE player_id = ?", oldPublisher).toArray()[0].connected).toBe(0);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(20);
    });
  });

  it("rejects RESYNC and RECONNECT from authenticated sockets whose durable player row is disconnected", async () => {
    const roomName = "phase18-fov-disconnected-inbound-snapshot-gate";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const baseUrl = "https://match.test/room/" + roomName + "/websocket";
    const playerIds = {
      resync: "phase18-fov-disconnected-resync",
      reconnect: "phase18-fov-disconnected-reconnect"
    };
    const waitForMessage = (socket, predicate, description) => new Promise((resolve, reject) => {
      const timeout = setTimeout(() => {
        socket.removeEventListener("message", listener);
        reject(new Error("Timed out waiting for " + description));
      }, 5000);
      const listener = event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        if (!predicate(message)) return;
        clearTimeout(timeout);
        socket.removeEventListener("message", listener);
        resolve(message);
      };
      socket.addEventListener("message", listener);
    });
    const connect = async playerId => {
      const response = await stub.fetch(new Request(
        baseUrl + "?lifecycle=1&playerId=" + encodeURIComponent(playerId),
        { headers: { Upgrade: "websocket" } }
      ));
      expect(response.status).toBe(101);
      const socket = response.webSocket;
      expect(socket).toBeTruthy();
      socket.accept();
      const welcome = await waitForMessage(socket, message => message.messageType === "SESSION",
        "SESSION for " + playerId);
      const session = JSON.parse(welcome.payloadJson);
      expect(session.playerId).toBe(playerId);
      expect(session.sessionToken).toBeTruthy();
      return { socket, session };
    };

    const resyncClient = await connect(playerIds.resync);
    const reconnectClient = await connect(playerIds.reconnect);
    try {
      await runInDurableObject(stub, async (instance, state) => {
        const sql = state.storage.sql;
        instance.gameMode = "DEATHMATCH";
        instance.gameStatus = "PLAYING";
        instance.currentDepth = 1;
        instance.currentSequence = 7;
        instance.worldTime = 0;
        instance.matchSeed = 918273;
        const lifecycle = [
          ["roomLifecycleVersion", "1"], ["roomCreated", "1"], ["roomClosed", "0"],
          ["roomLifecycleState", "PLAYING"], ["roomOwnerId", playerIds.resync],
          ["roomCapacity", "6"], ["gameMode", "DEATHMATCH"], ["depth", "1"],
          ["levelSnapshot:1", JSON.stringify({
            schemaVersion: 1, depth: 1, width: 32, height: 32, viewDistance: 8, branch: 0,
            entrancePos: 0, exitPos: 1023, seed: 918273, locked: false, feeling: "NONE",
            levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
            heroStateJson: "{}", nativeLevelMetadataBundle: '{"privateNativeMeta":"must-not-leak"}',
            tiles: Array.from({ length: 1024 }, (_, pos) => ({
              pos, terrain: pos === 777 ? 91 : 1, passable: true, solid: false,
              pit: false, losBlocking: false, flammable: false, secret: false,
              avoid: false, water: false, discoverable: false, openSpace: false
            })),
            transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
            visitedPositions: [], mappedPositions: []
          })],
          ["pendingRespawn:" + playerIds.resync, JSON.stringify({
            respawnId: "private-disconnected-respawn-grant-918273", depth: 1, sequence: 7
          })]
        ];
        for (const [key, value] of lifecycle) {
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            key, value
          );
        }
        for (const playerId of Object.values(playerIds)) {
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "roomMember:" + playerId, JSON.stringify({ joinedAt: 1, role: "PLAYER" })
          );
          sql.exec(
            "UPDATE players SET class_name='WARRIOR',pos=100,hp=20,ht=20,state='ALIVE',connected=0 WHERE player_id=?",
            playerId
          );
          expect(sql.exec("SELECT session_token,connected FROM players WHERE player_id=?", playerId)
            .toArray()[0]).toMatchObject({
              session_token: playerId === playerIds.resync
                ? resyncClient.session.sessionToken : reconnectClient.session.sessionToken,
              connected: 0
            });
        }
      });

      resyncClient.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "RESYNC", requestId: "phase18-fov-disconnected-resync-frame",
        payloadJson: JSON.stringify({})
      }));
      const resyncError = await waitForMessage(resyncClient.socket, message =>
        message.messageType === "ERROR" && message.requestId === "phase18-fov-disconnected-resync-frame",
      "disconnected RESYNC rejection");
      expect(JSON.parse(resyncError.payloadJson).error).toBe("SESSION_NOT_ACTIVE");

      reconnectClient.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "RECONNECT", requestId: "phase18-fov-disconnected-reconnect-frame",
        payloadJson: JSON.stringify({ lastSequence: 0 })
      }));
      const reconnectError = await waitForMessage(reconnectClient.socket, message =>
        message.messageType === "ERROR" && message.requestId === "phase18-fov-disconnected-reconnect-frame",
      "disconnected RECONNECT rejection");
      expect(JSON.parse(reconnectError.payloadJson).error).toBe("SESSION_NOT_ACTIVE");

      await runInDurableObject(stub, async (_instance, state) => {
        const sql = state.storage.sql;
        expect(sql.exec("SELECT sequence FROM events").toArray()).toHaveLength(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?",
          "pendingRespawn:" + playerIds.resync).toArray()).toHaveLength(1);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?",
          "levelSnapshot:1").toArray()[0].value).toContain("privateNativeMeta");
        expect(sql.exec("SELECT connected FROM players WHERE player_id = ?", playerIds.resync)
          .toArray()[0].connected).toBe(0);
        expect(sql.exec("SELECT connected FROM players WHERE player_id = ?", playerIds.reconnect)
          .toArray()[0].connected).toBe(0);
      });
    } finally {
      try { resyncClient.socket.close(1000, "test complete"); } catch (_) {}
      try { reconnectClient.socket.close(1000, "test complete"); } catch (_) {}
    }
  });

  it("hands publisher authority to a replacement and preserves cancelled Native request replay across Durable Object eviction", async () => {
    const roomName = "phase18b-real-websocket-publisher-handoff";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const baseUrl = "https://match.test/room/" + roomName + "/websocket";
    const ids = {
      oldPublisher: "phase18b-handoff-z-old-publisher",
      nextPublisher: "phase18b-handoff-a-next-publisher",
      attacker: "phase18b-handoff-b-attacker"
    };
    const requestId = "phase18b-handoff-pending-mob-combat-001";
    const nativeMutationRequestId = "phase21c1i-native-mutation-handoff";
    const nativeMutationPayloadJson = JSON.stringify({ action: "INTERACT", data: { from: 12, targetPos: 13 } });
    const entityId = "phase18b-handoff-rat-entity-0001";
    const ratClass = "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat";

    const waitForMessage = (socket, predicate, description) => new Promise((resolve, reject) => {
      const timeout = setTimeout(() => {
        socket.removeEventListener("message", listener);
        reject(new Error("Timed out waiting for " + description));
      }, 5000);
      const listener = event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        if (!predicate(message)) return;
        clearTimeout(timeout);
        socket.removeEventListener("message", listener);
        resolve(message);
      };
      socket.addEventListener("message", listener);
    });

    const watchSocket = socket => {
      const messages = [];
      const waiters = [];
      socket.addEventListener("message", event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        messages.push(message);
        for (let index = waiters.length - 1; index >= 0; index--) {
          const waiter = waiters[index];
          if (!waiter.predicate(message)) continue;
          clearTimeout(waiter.timeout);
          waiters.splice(index, 1);
          waiter.resolve(message);
        }
      });
      return {
        messages,
        waitFor(predicate, description) {
          const existing = messages.find(predicate);
          if (existing) return Promise.resolve(existing);
          return new Promise((resolve, reject) => {
            const waiter = { predicate, resolve, reject, timeout: null };
            waiter.timeout = setTimeout(() => {
              const index = waiters.indexOf(waiter);
              if (index >= 0) waiters.splice(index, 1);
              reject(new Error("Timed out waiting for " + description));
            }, 5000);
            waiters.push(waiter);
          });
        }
      };
    };

    const connectPlayer = async (playerId, reconnectToken = null) => {
      const headers = { Upgrade: "websocket" };
      if (reconnectToken) headers.Authorization = "Bearer " + reconnectToken;
      const response = await stub.fetch(new Request(
        baseUrl + "?lifecycle=1&playerId=" + encodeURIComponent(playerId),
        { headers }
      ));
      expect(response.status).toBe(101);
      const socket = response.webSocket;
      expect(socket).toBeTruthy();
      socket.accept();
      const welcome = await waitForMessage(socket, message => message.messageType === "SESSION", "SESSION for " + playerId);
      const session = JSON.parse(welcome.payloadJson);
      expect(session.playerId).toBe(playerId);
      expect(session.sessionToken).toBeTruthy();
      return { socket, session, inbox: watchSocket(socket) };
    };

    const connections = [];
    const oldPublisher = await connectPlayer(ids.oldPublisher);
    connections.push(oldPublisher);
    const nextPublisher = await connectPlayer(ids.nextPublisher);
    connections.push(nextPublisher);
    const attacker = await connectPlayer(ids.attacker);
    connections.push(attacker);
    let mutationOwnerConnection = attacker;

    const heroFor = (pos, actorId) => ({
      hp: 9, ht: 20, pos, shielding: 0, gold: 0, alchemyEnergy: 5,
      inventoryBundle: "native-inventory", inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
      notesBundle: "notes", questStateBundle: "quests", ankhCount: 0, blessedAnkhCount: 0,
      cooldown: 1,
      combatBundle: JSON.stringify({
        id: actorId, time: 10, lvl: 1, exp: 0, subClass: "NONE", STR: 10,
        HP: 9, HT: 20, pos, items: "native-inventory", buffs: [],
        talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
      }),
      buffCount: 0
    });
    const heroStates = new Map([
      [ids.oldPublisher, heroFor(9, 31)],
      [ids.nextPublisher, heroFor(10, 32)],
      [ids.attacker, heroFor(12, 33)]
    ]);
    const mobBundle = JSON.stringify({
      mob: { __className: ratClass, id: 7, time: 9, HP: 20, HT: 20, pos: 25, max_lvl: 29, buffs: [] }
    });
    const savedMob = {
      mobId: 7, entityId, name: "Rat", pos: 25, hp: 20, ht: 20, shielding: 0,
      state: "Hunting", serializedBundle: mobBundle, buffs: [],
      defenseSkill: 5, baseSpeed: 1, effectiveSpeed: 1, cooldown: 0,
      targetCell: -1, targetType: "NONE", targetEntityId: "",
      enemySeen: false, alerted: false, rewardClassName: ratClass,
      rewardEligible: true, rewardExp: 2, rewardMaxLevel: 29,
      rewardSpawningWeight: 1, rewardMonkEnergy: 1
    };
    const levelSnapshot = {
      schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
      entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson: JSON.stringify(heroStates.get(ids.oldPublisher)), nativeLevelMetadataBundle: "native-level-metadata",
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [],
      mobs: [savedMob], visitedPositions: [], mappedPositions: []
    };

    try {
      await runInDurableObject(stub, async (instance, state) => {
        const sql = state.storage.sql;
        instance.gameMode = "COOP_DUNGEON";
        instance.gameStatus = "PLAYING";
        instance.currentDepth = 1;
        instance.currentSequence = 1;
        instance.worldTime = 0;
        instance.matchSeed = 123456;

        const attachedSessions = state.getWebSockets().map(socket => socket.deserializeAttachment());
        expect(attachedSessions).toHaveLength(3);
        for (const connection of connections) {
          expect(attachedSessions).toContainEqual({
            playerId: connection.session.playerId,
            sessionToken: connection.session.sessionToken
          });
        }

        for (const playerId of Object.values(ids)) {
          const hero = heroStates.get(playerId);
          sql.exec("UPDATE players SET class_name='WARRIOR',pos=?,hp=?,ht=?,state='ALIVE',connected=1 WHERE player_id=?",
            hero.pos, hero.hp, hero.ht, playerId);
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "heroState:" + playerId, JSON.stringify(hero)
          );
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "roomMember:" + playerId,
            JSON.stringify({ joinedAt: playerId === ids.oldPublisher ? 1 : playerId === ids.nextPublisher ? 2 : 3,
              role: playerId === ids.attacker ? "OWNER" : "PLAYER" })
          );
        }
        sql.exec("DELETE FROM mobs WHERE depth = ?", 1);
        sql.exec(
          "INSERT INTO mobs (mob_id,depth,name,pos,hp,ht,state) VALUES (?,?,?,?,?,?,?)",
          7, 1, "Rat", 25, 20, 20, "HUNTING"
        );
        const metadata = [
          ["roomLifecycleVersion", "1"], ["roomCreated", "1"], ["roomClosed", "0"],
          ["roomLifecycleState", "PLAYING"], ["gameStatus", "PLAYING"], ["roomOwnerId", ids.attacker],
          ["roomCapacity", "6"], ["gameMode", "COOP_DUNGEON"],
          ["levelPublisher", ids.oldPublisher], ["levelPublisherTerm", "4"],
          ["levelPublisherReadyTerm", "4"], ["worldTime", "0"], ["depth", "1"],
          ["levelSnapshot:1", JSON.stringify(levelSnapshot)],
          ["pendingCombat:" + requestId, JSON.stringify({
            requestId, attackerId: ids.attacker, authorityId: ids.oldPublisher,
            targetType: "MOB", targetId: entityId, targetEntityId: entityId,
            targetLockKey: "MOB:" + entityId, depth: 1, attackerPos: 12, targetPos: 25,
            createdAt: Date.now()
          })],
          ["pendingCombatAttacker:" + ids.attacker, requestId],
          ["pendingCombatTarget:MOB:" + entityId, requestId],
          ["nativeMutationPending:" + ids.oldPublisher, JSON.stringify({
            playerId: ids.oldPublisher, requestId: "old-publisher-native-mutation", actionType: "ATTACK"
          })]
        ];
        for (const [key, value] of metadata) {
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            key, value
          );
        }
        const nativeMutationLock = {
          playerId: ids.attacker, requestId: nativeMutationRequestId,
          actionType: "INTERACT", depth: 1, createdAt: Date.now()
        };
        for (const [key, value] of [
          ["nativeMutationPending:" + ids.attacker, JSON.stringify(nativeMutationLock)],
          ["nativeRoomMutationPending", JSON.stringify(nativeMutationLock)],
          ["currentSequence", "1"], ["worldTime", "1"]
        ]) {
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            key, value
          );
        }
        const nativeMutationResult = {
          status: "ACCEPTED", sequence: 1, eventType: "WORLD_ACTION_RESOLVED",
          action: { playerId: ids.attacker, actionType: "INTERACT", from: 12, targetPos: 13 }, actionCost: 1
        };
        sql.exec(
          "INSERT INTO processed_actions (request_id,player_id,sequence,result_json,request_fingerprint) VALUES (?,?,?,?,?)",
          nativeMutationRequestId, ids.attacker, 1, JSON.stringify(nativeMutationResult), nativeMutationPayloadJson
        );
        sql.exec(
          "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
          1, ids.attacker, "WORLD_ACTION_RESOLVED", JSON.stringify(nativeMutationResult.action)
        );
      });

      const ownerDisconnectNotice = oldPublisher.inbox.waitFor(message =>
        message.messageType === "ROOM_STATE" && JSON.parse(message.payloadJson).reason === "PLAYER_DISCONNECTED",
        "non-publisher mutation owner disconnect notification");
      attacker.socket.close(1000, "native mutation owner disconnected");
      await ownerDisconnectNotice;
      await runInDurableObject(stub, async (_instance, state) => {
        const sql = state.storage.sql;
        expect(sql.exec("SELECT connected FROM players WHERE player_id = ?", ids.attacker).toArray()[0].connected).toBe(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + ids.attacker).toArray()).toHaveLength(1);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeRoomMutationPending").toArray()).toHaveLength(1);
        expect(JSON.parse(sql.exec("SELECT result_json FROM processed_actions WHERE request_id = ?", nativeMutationRequestId).toArray()[0].result_json).status).toBe("ACCEPTED");
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray()[0].value)
          .toBe(ids.oldPublisher);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value).toBe("4");
      });
      const ownerReconnected = await connectPlayer(ids.attacker, attacker.session.sessionToken);
      connections.push(ownerReconnected);
      mutationOwnerConnection = ownerReconnected;// Keep concrete item/chest claim evidence so a failed receipt validation cannot silently
      // release claims during an invalid publisher handoff.
      await runInDurableObject(stub, async (_instance, state) => {
        const sql = state.storage.sql;
        sql.exec("DELETE FROM claimed_item_instances WHERE depth = ? AND branch = ? AND heap_id = ? AND item_id = ?",
          1, 0, "phase21c1k-receipt-guard-heap", "phase21c1k-receipt-guard-item");
        sql.exec(
          "INSERT INTO claimed_item_instances (depth,branch,heap_id,item_id,claimed_by,request_id) VALUES (?,?,?,?,?,?)",
          1, 0, "phase21c1k-receipt-guard-heap", "phase21c1k-receipt-guard-item", ids.attacker, nativeMutationRequestId
        );
        sql.exec("DELETE FROM claimed_chest_instances WHERE depth = ? AND heap_id = ?",
          1, "phase21c1k-receipt-guard-chest");
        sql.exec(
          "INSERT INTO claimed_chest_instances (depth,heap_id,claimed_by,request_id) VALUES (?,?,?,?)",
          1, "phase21c1k-receipt-guard-chest", ids.attacker, nativeMutationRequestId
        );
      });

      const acceptedReceipt = {
        status: "ACCEPTED", sequence: 1, eventType: "WORLD_ACTION_RESOLVED",
        action: { playerId: ids.attacker, actionType: "INTERACT", from: 12, targetPos: 13 },
        actionCost: 1
      };
      const restoreAcceptedReceipt = sql => sql.exec(
        "INSERT INTO processed_actions (request_id,player_id,sequence,result_json,request_fingerprint) VALUES (?,?,?,?,?) " +
        "ON CONFLICT(request_id) DO UPDATE SET player_id=excluded.player_id,sequence=excluded.sequence," +
        "result_json=excluded.result_json,request_fingerprint=excluded.request_fingerprint",
        nativeMutationRequestId, ids.attacker, 1, JSON.stringify(acceptedReceipt), nativeMutationPayloadJson
      );
      const receiptCorruptionCases = [
        {
          name: "missing processed_actions row",
          corrupt: sql => sql.exec("DELETE FROM processed_actions WHERE request_id = ?", nativeMutationRequestId),
          restore: restoreAcceptedReceipt
        },
        {
          name: "wrong receipt player",
          corrupt: sql => sql.exec("UPDATE processed_actions SET player_id = ? WHERE request_id = ?", ids.nextPublisher, nativeMutationRequestId),
          restore: restoreAcceptedReceipt
        },
        {
          name: "wrong receipt sequence",
          corrupt: sql => sql.exec("UPDATE processed_actions SET sequence = ? WHERE request_id = ?", 99, nativeMutationRequestId),
          restore: restoreAcceptedReceipt
        },
        {
          name: "wrong receipt event type",
          corrupt: sql => sql.exec("UPDATE processed_actions SET result_json = ? WHERE request_id = ?",
            JSON.stringify({ ...acceptedReceipt, eventType: "ITEM_PICKUP_INTENT_ACCEPTED" }), nativeMutationRequestId),
          restore: restoreAcceptedReceipt
        },
        {
          name: "wrong event sender",
          corrupt: sql => sql.exec("UPDATE events SET sender_id = ? WHERE sequence = ?", ids.nextPublisher, 1),
          restore: sql => sql.exec("UPDATE events SET sender_id = ? WHERE sequence = ?", ids.attacker, 1)
        },
        {
          name: "wrong event type",
          corrupt: sql => sql.exec("UPDATE events SET event_type = ? WHERE sequence = ?", "UNEXPECTED_EVENT", 1),
          restore: sql => sql.exec("UPDATE events SET event_type = ? WHERE sequence = ?", "WORLD_ACTION_RESOLVED", 1)
        },
        {
          name: "non-ACCEPTED receipt status",
          corrupt: sql => sql.exec("UPDATE processed_actions SET result_json = ? WHERE request_id = ?",
            JSON.stringify({ ...acceptedReceipt, status: "CANCELLED" }), nativeMutationRequestId),
          restore: restoreAcceptedReceipt
        },
        {
          name: "malformed receipt JSON",
          corrupt: sql => sql.exec("UPDATE processed_actions SET result_json = ? WHERE request_id = ?",
            "{not-valid-json", nativeMutationRequestId),
          restore: restoreAcceptedReceipt
        }
      ];

      for (const corruption of receiptCorruptionCases) {
        const nextMessageStart = nextPublisher.inbox.messages.length;
        const ownerMessageStart = mutationOwnerConnection.inbox.messages.length;
        await runInDurableObject(stub, async (instance, state) => {
          const sql = state.storage.sql;
          corruption.corrupt(sql);
          const beforeFailure = {
            receipt: sql.exec(
              "SELECT player_id,sequence,result_json,request_fingerprint FROM processed_actions WHERE request_id = ?",
              nativeMutationRequestId
            ).toArray(),
            events: sql.exec("SELECT sequence,sender_id,event_type,payload FROM events ORDER BY sequence").toArray(),
            itemClaims: sql.exec(
              "SELECT depth,branch,heap_id,item_id,claimed_by,request_id FROM claimed_item_instances WHERE request_id = ?",
              nativeMutationRequestId
            ).toArray(),
            chestClaims: sql.exec(
              "SELECT depth,heap_id,claimed_by,request_id FROM claimed_chest_instances WHERE request_id = ?",
              nativeMutationRequestId
            ).toArray(),
            nativeOwnerLock: sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + ids.attacker).toArray(),
            nativeRoomLock: sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeRoomMutationPending").toArray(),
            legacyPublisherLock: sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + ids.oldPublisher).toArray()
          };

          const activePublisher = sql.exec(
            "SELECT session_token FROM players WHERE player_id = ?", ids.oldPublisher
          ).toArray()[0];
          const closeSocket = {
            deserializeAttachment: () => ({
              playerId: ids.oldPublisher, sessionToken: String(activePublisher.session_token)
            })
          };
          const originalGetWebSockets = state.getWebSockets.bind(state);
          state.getWebSockets = () => [nextPublisher.socket, mutationOwnerConnection.socket];
          try {
            await instance.webSocketClose(closeSocket, 1006,
              "publisher receipt integrity test: " + corruption.name, false);
          } finally {
            state.getWebSockets = originalGetWebSockets;
          }

          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray()[0].value)
            .toBe(ids.oldPublisher);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value).toBe("4");
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherReadyTerm").toArray())
            .toHaveLength(0);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value)
            .toBe("SUSPENDED");
          const integrityHold = JSON.parse(sql.exec(
            "SELECT value FROM room_meta WHERE key = ?", "publisherHandoffIntegrityHold"
          ).toArray()[0].value);
          expect(integrityHold).toMatchObject({
            schemaVersion: 1,
            reason: "NATIVE_MUTATION_RESERVATION_RECEIPT_MISMATCH",
            publisherId: ids.oldPublisher,
            publisherTerm: 4,
            mutationOwnerId: ids.attacker,
            requestId: nativeMutationRequestId,
            actionType: "INTERACT",
            depth: 1
          });
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomOwnerId").toArray()[0].value)
            .toBe(ids.attacker);
          expect(sql.exec("SELECT connected,ready FROM players WHERE player_id = ?", ids.oldPublisher).toArray()[0])
            .toMatchObject({ connected: 0, ready: 0 });
          expect(sql.exec("SELECT connected FROM players WHERE player_id = ?", ids.nextPublisher).toArray()[0].connected).toBe(1);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + ids.attacker).toArray()[0].value)
            .toBe(beforeFailure.nativeOwnerLock[0].value);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeRoomMutationPending").toArray()[0].value)
            .toBe(beforeFailure.nativeRoomLock[0].value);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + ids.oldPublisher).toArray())
            .toEqual(beforeFailure.legacyPublisherLock);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombat:" + requestId).toArray()).toHaveLength(1);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombatAttacker:" + ids.attacker).toArray()).toHaveLength(1);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombatTarget:MOB:" + entityId).toArray()).toHaveLength(1);
          expect(sql.exec(
            "SELECT player_id,sequence,result_json,request_fingerprint FROM processed_actions WHERE request_id = ?",
            nativeMutationRequestId
          ).toArray()).toEqual(beforeFailure.receipt);
          expect(sql.exec("SELECT sequence,sender_id,event_type,payload FROM events ORDER BY sequence").toArray())
            .toEqual(beforeFailure.events);
          expect(sql.exec(
            "SELECT depth,branch,heap_id,item_id,claimed_by,request_id FROM claimed_item_instances WHERE request_id = ?",
            nativeMutationRequestId
          ).toArray()).toEqual(beforeFailure.itemClaims);
          expect(sql.exec(
            "SELECT depth,heap_id,claimed_by,request_id FROM claimed_chest_instances WHERE request_id = ?",
            nativeMutationRequestId
          ).toArray()).toEqual(beforeFailure.chestClaims);
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "currentSequence").toArray()[0].value).toBe("1");
          expect(instance.currentSequence).toBe(1);
          expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(20);
        });

        await new Promise(resolve => setTimeout(resolve, 0));
        const nextMessages = nextPublisher.inbox.messages.slice(nextMessageStart);
        expect(nextMessages.some(message => message.messageType === "SNAPSHOT")).toBe(false);
        expect(nextMessages.some(message => message.messageType === "LEVEL_PUBLISHER_CHANGED")).toBe(false);
        expect(nextMessages.some(message => message.messageType === "ROOM_STATE"
          && ["PUBLISHER_RECOVERY_REQUIRED", "PUBLISHER_UNAVAILABLE"].includes(JSON.parse(message.payloadJson).reason))).toBe(false);
        const ownerMessages = mutationOwnerConnection.inbox.messages.slice(ownerMessageStart);
        expect(ownerMessages.some(message => message.messageType === "ERROR" && message.requestId === nativeMutationRequestId)).toBe(false);

        if (corruption.name === "missing processed_actions row") {
          const heldActionId = "phase21c1l-held-action-after-receipt-corruption";
          const heldLevelDataId = "phase21c1l-held-level-data-after-receipt-corruption";
          const heldRebaseId = "phase21c1l-held-rebase-after-do-eviction";
          nextPublisher.socket.send(JSON.stringify({
            protocolVersion: "1.0.0", messageType: "ACTION", requestId: heldActionId,
            payloadJson: JSON.stringify({ action: "WAIT", data: {} })
          }));
          const heldActionError = await nextPublisher.inbox.waitFor(message =>
            message.messageType === "ERROR" && message.requestId === heldActionId,
          "ACTION denial while publisher handoff integrity hold is active");
          expect(JSON.parse(heldActionError.payloadJson).error).toBe("PUBLISHER_HANDOFF_INTEGRITY_HOLD");

          mutationOwnerConnection.socket.send(JSON.stringify({
            protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: heldLevelDataId,
            payloadJson: JSON.stringify({
              nativeWorldMutation: true, nativeMutationAction: "INTERACT",
              nativeMutationRequestId, depth: 1
            })
          }));
          const heldLevelDataError = await mutationOwnerConnection.inbox.waitFor(message =>
            message.messageType === "ERROR" && message.requestId === heldLevelDataId,
          "Native post-state denial while publisher handoff integrity hold is active");
          expect(JSON.parse(heldLevelDataError.payloadJson).error).toBe("PUBLISHER_HANDOFF_INTEGRITY_HOLD");

          // Remove only the publisher pointer in the test fixture. The durable integrity marker
          // must independently block auto-promotion when the DO is reconstructed.
          await runInDurableObject(stub, async (_instance, state) => {
            state.storage.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisher");
          });
          await evictDurableObject(stub);
          const originalPublisherSocket = oldPublisher.socket;
          const heldReconnect = await connectPlayer(ids.oldPublisher, oldPublisher.session.sessionToken);
          originalPublisherSocket.close(1000, "publisher session rotated after integrity-hold reconnect");
          oldPublisher.socket = heldReconnect.socket;
          oldPublisher.session = heldReconnect.session;
          oldPublisher.inbox = heldReconnect.inbox;

          oldPublisher.socket.send(JSON.stringify({
            protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: heldRebaseId,
            payloadJson: JSON.stringify({ publisherRebase: true, publisherRebaseTerm: 4, depth: 1 })
          }));
          const heldRebaseError = await oldPublisher.inbox.waitFor(message =>
            message.messageType === "ERROR" && message.requestId === heldRebaseId,
          "former publisher rebase denial after DO eviction");
          expect(JSON.parse(heldRebaseError.payloadJson).error).toBe("PUBLISHER_HANDOFF_INTEGRITY_HOLD");

          const heldReconnectActionId = "phase21c1l-held-reconnected-publisher-action";
          oldPublisher.socket.send(JSON.stringify({
            protocolVersion: "1.0.0", messageType: "ACTION", requestId: heldReconnectActionId,
            payloadJson: JSON.stringify({ action: "WAIT", data: {} })
          }));
          const heldReconnectActionError = await oldPublisher.inbox.waitFor(message =>
            message.messageType === "ERROR" && message.requestId === heldReconnectActionId,
          "former publisher ACTION denial after DO eviction");
          expect(JSON.parse(heldReconnectActionError.payloadJson).error).toBe("PUBLISHER_HANDOFF_INTEGRITY_HOLD");

          await runInDurableObject(stub, async (_instance, state) => {
            const sql = state.storage.sql;
            const persistedHold = JSON.parse(sql.exec(
              "SELECT value FROM room_meta WHERE key = ?", "publisherHandoffIntegrityHold"
            ).toArray()[0].value);
            expect(persistedHold).toMatchObject({
              reason: "NATIVE_MUTATION_RESERVATION_RECEIPT_MISMATCH",
              publisherId: ids.oldPublisher, publisherTerm: 4,
              mutationOwnerId: ids.attacker, requestId: nativeMutationRequestId
            });
            expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray())
              .toHaveLength(0);
            expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value).toBe("4");
            expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherReadyTerm").toArray()).toHaveLength(0);
            expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value).toBe("SUSPENDED");
            expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeRoomMutationPending").toArray()).toHaveLength(1);
            expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + ids.attacker).toArray()).toHaveLength(1);
            expect(sql.exec("SELECT sequence,sender_id,event_type FROM events ORDER BY sequence").toArray())
              .toEqual([{ sequence: 1, sender_id: ids.attacker, event_type: "WORLD_ACTION_RESOLVED" }]);
            expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "currentSequence").toArray()[0].value).toBe("1");
          });
        }

        // Test-only fixture reset; there is intentionally no production/API unquarantine path.
        await runInDurableObject(stub, async (_instance, state) => {
          const sql = state.storage.sql;
          sql.exec("DELETE FROM room_meta WHERE key = ?", "publisherHandoffIntegrityHold");
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "levelPublisher", ids.oldPublisher
          );
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "levelPublisherReadyTerm", "4"
          );
          sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "roomLifecycleState", "PLAYING"
          );
          corruption.restore(sql);
        });
      }
      oldPublisher.socket.close(1000, "publisher disconnected");
      const [replacementSnapshot, authorityChange, attackerError, nativeMutationError] = await Promise.all([
        nextPublisher.inbox.waitFor(message => message.messageType === "SNAPSHOT", "replacement publisher snapshot"),
        nextPublisher.inbox.waitFor(message => message.messageType === "LEVEL_PUBLISHER_CHANGED"
          && JSON.parse(message.payloadJson).term === 5, "publisher term 5 notification"),
        mutationOwnerConnection.inbox.waitFor(message => message.messageType === "ERROR" && message.requestId === requestId,
          "cancelled pending combat error"),
        mutationOwnerConnection.inbox.waitFor(message => message.messageType === "ERROR" && message.requestId === nativeMutationRequestId,
          "cancelled native mutation error")
      ]);
      expect(JSON.parse(replacementSnapshot.payloadJson).level.mobs[0]).toMatchObject({
        entityId, mobId: 7, hp: 20
      });
      expect(JSON.parse(authorityChange.payloadJson)).toMatchObject({
        publisherId: ids.nextPublisher, term: 5, reason: "PUBLISHER_DISCONNECTED"
      });
      expect(JSON.parse(attackerError.payloadJson).error).toBe("NATIVE_COMBAT_AUTHORITY_CHANGED");
      expect(JSON.parse(nativeMutationError.payloadJson).error).toBe("NATIVE_MUTATION_PUBLISHER_CHANGED");
      const attackerMessages = mutationOwnerConnection.inbox.messages;
      const attackerSnapshotIndex = attackerMessages.findIndex(message => message.messageType === "SNAPSHOT");
      const nativeMutationErrorIndex = attackerMessages.findIndex(message =>
        message.messageType === "ERROR" && message.requestId === nativeMutationRequestId);
      expect(attackerSnapshotIndex).toBeGreaterThanOrEqual(0);
      expect(nativeMutationErrorIndex).toBeGreaterThan(attackerSnapshotIndex);
      const nextMessages = nextPublisher.inbox.messages;
      expect(nextMessages.findIndex(message => message.messageType === "SNAPSHOT"))
        .toBeLessThan(nextMessages.findIndex(message => message.messageType === "LEVEL_PUBLISHER_CHANGED"));

      const successorRebase = {
        ...levelSnapshot,
        heroStateJson: JSON.stringify(heroStates.get(ids.nextPublisher)),
        nativeRemoteHeroActorIds: [33],
        publisherRebase: true,
        publisherRebaseTerm: 5
      };
      nextPublisher.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: "phase18b-successor-valid-rebase",
        payloadJson: JSON.stringify(successorRebase)
      }));
      const rebaseAck = await nextPublisher.inbox.waitFor(message =>
        message.messageType === "ACK" && message.requestId === "phase18b-successor-valid-rebase",
        "successful successor publisher rebase ACK");
      expect(JSON.parse(rebaseAck.payloadJson)).toMatchObject({
        accepted: true, source: "SPD_JAVA_GENERATOR", depth: 1, width: 32, height: 32
      });
      await runInDurableObject(stub, async (_instance, state) => {
        const sql = state.storage.sql;
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray()[0].value)
          .toBe(ids.nextPublisher);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value).toBe("5");
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherReadyTerm").toArray()[0].value).toBe("5");
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value).toBe("PLAYING");
        const committed = JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:1").toArray()[0].value);
        expect(committed.heroStateJson).toBe(JSON.stringify(heroStates.get(ids.nextPublisher)));
        expect(committed.nativeRemoteHeroActorIds).toEqual([33]);
        expect(committed.publisherRebase).toBeUndefined();
        expect(committed.publisherRebaseTerm).toBeUndefined();
      });
      const oldReconnected = await connectPlayer(ids.oldPublisher, oldPublisher.session.sessionToken);
      connections.push(oldReconnected);
      oldReconnected.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: "phase18b-stale-old-publisher-rebase",
        payloadJson: JSON.stringify({ publisherRebase: true, publisherRebaseTerm: 5, depth: 1 })
      }));
      const staleRebaseError = await oldReconnected.inbox.waitFor(message =>
        message.messageType === "ERROR" && message.requestId === "phase18b-stale-old-publisher-rebase",
        "stale former publisher rebase rejection");
      expect(JSON.parse(staleRebaseError.payloadJson).error).toBe("INVALID_PUBLISHER_REBASE_GENERATION");

      oldReconnected.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "ACTION", requestId,
        payloadJson: JSON.stringify({ action: "SYNC_MOB_STATE", data: { combatRequestId: requestId } })
      }));
      const staleCombatError = await oldReconnected.inbox.waitFor(message =>
        message.messageType === "ERROR" && message.requestId === requestId,
        "stale former publisher combat result rejection");
      expect(JSON.parse(staleCombatError.payloadJson).error).toBe("INVALID_ACTION");

      await runInDurableObject(stub, async (_instance, state) => {
        const sql = state.storage.sql;
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray()[0].value)
          .toBe(ids.nextPublisher);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value).toBe("5");
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherReadyTerm").toArray()[0].value).toBe("5");
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value).toBe("PLAYING");
        for (const key of [
          "pendingCombat:" + requestId, "pendingCombatAttacker:" + ids.attacker,
          "pendingCombatTarget:MOB:" + entityId, "nativeMutationPending:" + ids.oldPublisher,
          "nativeMutationPending:" + ids.attacker, "nativeRoomMutationPending"
        ]) expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()).toHaveLength(0);
        expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(20);
        const cancelledNativeAction = JSON.parse(sql.exec(
          "SELECT result_json FROM processed_actions WHERE request_id = ?", nativeMutationRequestId
        ).toArray()[0].result_json);
        expect(cancelledNativeAction).toMatchObject({
          status: "CANCELLED", sequence: 1, error: "NATIVE_MUTATION_PUBLISHER_CHANGED", actionType: "INTERACT"
        });
        expect(sql.exec("SELECT sequence,sender_id,event_type FROM events").toArray()).toEqual([
          { sequence: 1, sender_id: ids.attacker, event_type: "WORLD_ACTION_RESOLVED" }
        ]);
        expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "currentSequence").toArray()[0].value).toBe("1");
      });

      // A cancelled receipt remains authoritative after Durable Object reconstruction.
      await evictDurableObject(stub);
      const restoredOwner = await connectPlayer(ids.attacker, ownerReconnected.session.sessionToken);
      connections.push(restoredOwner);
      const conflictingNativePayloadJson = JSON.stringify({
        action: "INTERACT", data: { from: 12, targetPos: 14 }
      });
      restoredOwner.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "ACTION", requestId: nativeMutationRequestId,
        payloadJson: conflictingNativePayloadJson
      }));
      const conflictingReplay = await restoredOwner.inbox.waitFor(message =>
        message.messageType === "ERROR" && message.requestId === nativeMutationRequestId
          && JSON.parse(message.payloadJson).error === "REQUEST_ID_CONFLICT",
        "conflicting native requestId after DO eviction");
      expect(JSON.parse(conflictingReplay.payloadJson).error).toBe("REQUEST_ID_CONFLICT");

      restoredOwner.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "ACTION", requestId: nativeMutationRequestId,
        payloadJson: nativeMutationPayloadJson
      }));
      const cancelledReplay = await restoredOwner.inbox.waitFor(message =>
        message.messageType === "ERROR" && message.requestId === nativeMutationRequestId
          && JSON.parse(message.payloadJson).error === "NATIVE_MUTATION_PUBLISHER_CHANGED",
        "durable cancelled native request replay after DO eviction");
      expect(cancelledReplay).toMatchObject({ messageType: "ERROR", requestId: nativeMutationRequestId, sequence: 1 });
      expect(JSON.parse(cancelledReplay.payloadJson).error).toBe("NATIVE_MUTATION_PUBLISHER_CHANGED");
      expect(restoredOwner.inbox.messages.some(message =>
        message.messageType === "ACTION_ACCEPTED" && message.requestId === nativeMutationRequestId)).toBe(false);

      await runInDurableObject(stub, async (instance, state) => {
        const sql = state.storage.sql;
        expect(instance.currentSequence).toBe(1);
        expect(sql.exec("SELECT request_id,player_id,sequence FROM processed_actions WHERE request_id = ?",
          nativeMutationRequestId).toArray()).toEqual([{
          request_id: nativeMutationRequestId, player_id: ids.attacker, sequence: 1
        }]);
        const durableCancelled = JSON.parse(sql.exec(
          "SELECT result_json FROM processed_actions WHERE request_id = ?", nativeMutationRequestId
        ).toArray()[0].result_json);
        expect(durableCancelled).toMatchObject({
          status: "CANCELLED", sequence: 1, error: "NATIVE_MUTATION_PUBLISHER_CHANGED", actionType: "INTERACT"
        });
        expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ? AND request_fingerprint = ?",
          nativeMutationRequestId, nativeMutationPayloadJson).toArray()).toHaveLength(1);
        expect(sql.exec("SELECT sequence,sender_id,event_type FROM events").toArray()).toEqual([
          { sequence: 1, sender_id: ids.attacker, event_type: "WORLD_ACTION_RESOLVED" }
        ]);
        for (const key of ["nativeMutationPending:" + ids.attacker, "nativeRoomMutationPending"])
          expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()).toHaveLength(0);
        expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 7, 1).toArray()[0].hp).toBe(20);
      });
    } finally {
      for (const connection of connections) {
        try { connection.socket.close(1000, "test complete"); } catch (_) {}
      }
    }
  });

  it("revokes a disconnected publisher without electing or broadcasting from a missing native snapshot", async () => {
    const playerId = "phase12-missing-snapshot-publisher";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase12-missing-publisher-snapshot"));
    const received = [];
    const spectatorSocket = {
      send: value => received.push(String(value)),
      deserializeAttachment: () => ({ playerId: "phase12-missing-snapshot-spectator", sessionToken: "spectator-token" })
    };
    const closingSocket = {
      deserializeAttachment: () => ({ playerId, sessionToken: playerId + "-token" })
    };
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("INSERT INTO players (player_id,session_token,class_name,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?,?)",
        playerId, playerId + "-token", "WARRIOR", 9, 20, 20, "ALIVE", 1);
      for (const [key,value] of [["levelPublisher", playerId], ["levelPublisherTerm", "4"], ["levelPublisherReadyTerm", "4"]]) {
        sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", key, value);
      }
      instance.state.getWebSockets = () => [spectatorSocket];
      await instance.webSocketClose(closingSocket, 1006, "publisher socket lost", false);
      expect(sql.exec("SELECT connected FROM players WHERE player_id=?", playerId).toArray()[0].connected).toBe(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelPublisher").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelPublisherTerm").toArray()[0].value).toBe("5");
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelPublisherReadyTerm").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelSnapshot:1").toArray()).toHaveLength(0);
    });
    const messages = received.map(value => JSON.parse(value));
    expect(messages.some(message => message.messageType === "SNAPSHOT")).toBe(false);
    const publisherChange = messages.find(message => message.messageType === "LEVEL_PUBLISHER_CHANGED");
    expect(publisherChange).toBeTruthy();
    expect(JSON.parse(publisherChange.payloadJson)).toMatchObject({
      publisherId: null, term: 5, reason: "PUBLISHER_DISCONNECTED_SNAPSHOT_UNAVAILABLE"
    });
  });

  it("persists request replay identity fields in Durable Object SQLite", async () => {
    const roomId = env.MATCH_ROOM.idFromName("phase11b-request-fingerprint-migration");
    const stub = env.MATCH_ROOM.get(roomId);
    await runInDurableObject(stub, async (_instance, state) => {
      const schemaVersion = state.storage.sql.exec("SELECT value FROM room_meta WHERE key = ?", "schemaVersion").toArray()[0];
      expect(schemaVersion.value).toBe("2");
      const columns = state.storage.sql.exec("PRAGMA table_info(processed_actions)").toArray()
        .map(column => String(column.name));
      expect(columns).toContain("request_fingerprint");
      expect(columns).toContain("authority_id");
      expect(columns).toContain("completion_fingerprint");
      const fingerprint = JSON.stringify({ action: "MOVE", data: { to: 17 } });
      state.storage.sql.exec(
        `INSERT INTO processed_actions
         (request_id,player_id,sequence,result_json,request_fingerprint,authority_id,completion_fingerprint)
         VALUES (?,?,?,?,?,?,?)`,
        "phase11b-sqlite-request-001", "phase11b-owner", 3, JSON.stringify({ status: "ACCEPTED" }),
        fingerprint, "phase11b-authority", JSON.stringify({ action: "SYNC_MOB_STATE" })
      );
      const row = state.storage.sql.exec(
        "SELECT player_id,request_fingerprint,authority_id,completion_fingerprint FROM processed_actions WHERE request_id = ?",
        "phase11b-sqlite-request-001"
      ).toArray()[0];
      expect(row.player_id).toBe("phase11b-owner");
      expect(row.request_fingerprint).toBe(fingerprint);
      expect(row.authority_id).toBe("phase11b-authority");
      expect(row.completion_fingerprint).toContain("SYNC_MOB_STATE");
    });
  });

  it("rolls back the complete native batch and reloads committed room state after eviction", async () => {
    const playerId = "phase9-sqlite-player-001";
    const roomId = env.MATCH_ROOM.idFromName("phase9-real-sqlite-rollback-eviction");
    const stub = env.MATCH_ROOM.get(roomId);

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      // Preserve a real destination level before setting its persisted depth checkpoint.
      instance.ensureLevelGenerated(3);
      expect(sql.exec("SELECT name FROM sqlite_master WHERE type = 'table' AND name = 'players'").toArray())
        .toHaveLength(1);

      sql.exec(
        "INSERT INTO players (player_id, pos, hp, ht, state, connected) VALUES (?, ?, ?, ?, ?, ?)",
        playerId, 9, 20, 20, "ALIVE", 1
      );
      sql.exec(
        "INSERT INTO mobs (mob_id, depth, name, pos, hp, ht, state) VALUES (?, ?, ?, ?, ?, ?, ?)",
        777, 1, "Rat", 25, 20, 20, "HUNTING"
      );
      sql.exec(
        "INSERT INTO room_meta (key, value) VALUES (?, ?)",
        "heroState:" + playerId, "native-hero-before"
      );
      sql.exec("CREATE TRIGGER phase9_fail_final_event BEFORE INSERT ON events BEGIN SELECT RAISE(ABORT, 'phase9 forced final event failure'); END");

      expect(() => state.storage.transactionSync(() => {
        // Mirrors the rows committed by the native Poison/LifeLink batch:
        // player and Hero state, linked Mob, reward receipt, processed request, and event.
        sql.exec("UPDATE players SET hp = ? WHERE player_id = ?", 9, playerId);
        sql.exec("UPDATE mobs SET hp = ? WHERE mob_id = ? AND depth = ?", 0, 777, 1);
        sql.exec(
          "UPDATE room_meta SET value = ? WHERE key = ?",
          "native-hero-after", "heroState:" + playerId
        );
        sql.exec(
          "INSERT INTO native_mob_reward_claims (reward_id, player_id, request_id, depth) VALUES (?, ?, ?, ?)",
          "phase9-reward-rollback-001", playerId, "phase9-request-rollback-001", 1
        );
        sql.exec(
          "INSERT INTO processed_actions (request_id, player_id, sequence, result_json) VALUES (?, ?, ?, ?)",
          "phase9-request-rollback-001", playerId, 1, "{}"
        );
        // The trigger fails after every preceding write has executed inside the transaction.
        sql.exec(
          "INSERT INTO events (sequence, sender_id, event_type, payload) VALUES (?, ?, ?, ?)",
          1, playerId, "HERO_BUFF_TICKED", "{}"
        );
      })).toThrow(/phase9 forced final event failure/);

      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(20);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 777, 1).toArray()[0].hp).toBe(20);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value)
        .toBe("native-hero-before");
      expect(sql.exec("SELECT reward_id FROM native_mob_reward_claims WHERE reward_id = ?",
        "phase9-reward-rollback-001").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT request_id FROM processed_actions WHERE request_id = ?",
        "phase9-request-rollback-001").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT sequence FROM events").toArray()).toHaveLength(0);
      expect(instance.currentSequence).toBe(0);

      sql.exec("DROP TRIGGER phase9_fail_final_event");
      sql.exec(
        "INSERT INTO events (sequence, sender_id, event_type, payload) VALUES (?, ?, ?, ?)",
        1, playerId, "ROOM_CHECKPOINT_COMMITTED", "{}"
      );
      sql.exec(
        "INSERT INTO room_meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        "worldTime", "17.5"
      );
      sql.exec(
        "INSERT INTO room_meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
        "depth", "3"
      );
    });

    // Eviction destroys the in-memory MatchRoom instance; the next access constructs a new
    // instance over the same Durable Object SQLite storage, matching the production lifecycle.
    await evictDurableObject(stub);

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(instance.currentSequence).toBe(1);
      expect(instance.worldTime).toBe(17.5);
      expect(instance.currentDepth).toBe(3);
      expect(sql.exec("SELECT hp FROM players WHERE player_id = ?", playerId).toArray()[0].hp).toBe(20);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id = ? AND depth = ?", 777, 1).toArray()[0].hp).toBe(20);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0].value)
        .toBe("native-hero-before");
      expect(sql.exec("SELECT reward_id FROM native_mob_reward_claims").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT request_id FROM processed_actions").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT sequence FROM events").toArray()).toEqual([{ sequence: 1 }]);
    });
  });

  it("serializes competing player-target attacks from three real WebSocketPair clients", async () => {
    const roomName = "phase18b-real-websocket-target-lock-race";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const baseUrl = "https://match.test/room/" + roomName + "/websocket";
    const playerIds = {
      first: "phase18b-ws-race-attacker-first",
      second: "phase18b-ws-race-attacker-second",
      defender: "phase18b-ws-race-defender"
    };

    const waitForMessage = (socket, predicate, description) => new Promise((resolve, reject) => {
      const timeout = setTimeout(() => {
        socket.removeEventListener("message", listener);
        reject(new Error("Timed out waiting for " + description));
      }, 5000);
      const listener = event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        if (!predicate(message)) return;
        clearTimeout(timeout);
        socket.removeEventListener("message", listener);
        resolve(message);
      };
      socket.addEventListener("message", listener);
    });

    const watchSocket = socket => {
      const messages = [];
      const waiters = [];
      socket.addEventListener("message", event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        messages.push(message);
        for (let index = waiters.length - 1; index >= 0; index--) {
          const waiter = waiters[index];
          if (!waiter.predicate(message)) continue;
          clearTimeout(waiter.timeout);
          waiters.splice(index, 1);
          waiter.resolve(message);
        }
      });
      return {
        messages,
        waitFor(predicate, description) {
          const existing = messages.find(predicate);
          if (existing) return Promise.resolve(existing);
          return new Promise((resolve, reject) => {
            const waiter = { predicate, resolve, reject, timeout: null };
            waiter.timeout = setTimeout(() => {
              const index = waiters.indexOf(waiter);
              if (index >= 0) waiters.splice(index, 1);
              reject(new Error("Timed out waiting for " + description));
            }, 5000);
            waiters.push(waiter);
          });
        }
      };
    };

    const connectPlayer = async playerId => {
      const response = await stub.fetch(new Request(
        baseUrl + "?lifecycle=1&playerId=" + encodeURIComponent(playerId),
        { headers: { Upgrade: "websocket" } }
      ));
      expect(response.status).toBe(101);
      const socket = response.webSocket;
      expect(socket).toBeTruthy();
      socket.accept();
      const welcome = await waitForMessage(socket, message => message.messageType === "SESSION", "SESSION for " + playerId);
      const session = JSON.parse(welcome.payloadJson);
      expect(session.playerId).toBe(playerId);
      expect(session.sessionToken).toBeTruthy();
      return { socket, session, inbox: watchSocket(socket) };
    };

    const first = await connectPlayer(playerIds.first);
    const second = await connectPlayer(playerIds.second);
    const defender = await connectPlayer(playerIds.defender);
    const connections = [first, second, defender];

    try {
      const heroFor = pos => ({
        hp: 20, ht: 20, pos, shielding: 0, cooldown: 1, buffCount: 0,
        combatBundle: JSON.stringify({
          id: 21 + pos, time: 10, lvl: 1, exp: 0, subClass: "NONE",
          STR: 10, HP: 20, HT: 20, pos, items: "native-inventory", buffs: [],
          talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
        }),
        inventoryBundle: "native-inventory",
        inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
        notesBundle: "notes", questStateBundle: "quests",
        ankhCount: 0, blessedAnkhCount: 0, gold: 0, alchemyEnergy: 5,
        ironKeyCount: 0, crystalKeyCount: 0, wornKeyCount: 0, goldenKeyCount: 0
      });
      const heroStates = new Map([
        [playerIds.first, heroFor(9)],
        [playerIds.second, heroFor(12)],
        [playerIds.defender, heroFor(10)]
      ]);
      const levelSnapshot = {
        schemaVersion: 1, depth: 1, width: 32, height: 32, viewDistance: 8, branch: 0,
        entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
        levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
        heroStateJson: "{}",
        nativeLevelMetadataBundle: "{}",
        tiles: Array.from({ length: 1024 }, (_, pos) => ({
          pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
          flammable: false, secret: false, avoid: false, water: false,
          discoverable: false, openSpace: false
        })),
        transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
        visitedPositions: [], mappedPositions: []
      };

      await runInDurableObject(stub, async (instance, state) => {
        const sql = state.storage.sql;
        instance.gameMode = "DEATHMATCH";
        instance.gameStatus = "PLAYING";
        instance.currentDepth = 1;
        instance.currentSequence = 0;
        instance.worldTime = 0;
        instance.matchSeed = 123456;

        const attachedSessions = state.getWebSockets().map(socket => socket.deserializeAttachment());
        expect(attachedSessions).toHaveLength(3);
        for (const connection of connections) {
          expect(attachedSessions).toContainEqual({
            playerId: connection.session.playerId,
            sessionToken: connection.session.sessionToken
          });
        }

        sql.exec("INSERT INTO levels (depth,width,height,entrance_pos,exit_pos,seed) VALUES (?,?,?,?,?,?) ON CONFLICT(depth) DO UPDATE SET width=excluded.width,height=excluded.height,entrance_pos=excluded.entrance_pos,exit_pos=excluded.exit_pos,seed=excluded.seed",
          1, 32, 32, 0, 1023, 123456);
        for (const [playerId, pos] of [
          [playerIds.first, 9], [playerIds.second, 12], [playerIds.defender, 10]
        ]) {
          sql.exec("UPDATE players SET pos=?,hp=20,ht=20,state='ALIVE',connected=1,kills=0,deaths=0,score=0 WHERE player_id=?",
            pos, playerId);
        }
        sql.exec("DELETE FROM level_tiles WHERE depth=?", 1);
        for (const tile of levelSnapshot.tiles) {
          sql.exec("INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)",
            1, tile.pos, String(tile.terrain), 1, 0, 0, 0);
        }

        const metadata = [
          ["roomLifecycleVersion", "1"],
          ["roomCreated", "1"],
          ["roomClosed", "0"],
          ["roomLifecycleState", "PLAYING"],
          ["roomOwnerId", playerIds.first],
          ["roomCapacity", "6"],
          ["gameMode", "DEATHMATCH"],
          ["gameStatus", "PLAYING"],
          ["depth", "1"],
          ["worldTime", "0"],
          ["currentSequence", "0"],
          ["seed", "123456"],
          ["levelPublisher", playerIds.defender],
          ["levelPublisherTerm", "1"],
          ["levelPublisherReadyTerm", "1"],
          ["levelSnapshot:1", JSON.stringify(levelSnapshot)]
        ];
        for (const [key, value] of metadata) {
          sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            key, value);
        }
        for (const [index, playerId] of [playerIds.first, playerIds.second, playerIds.defender].entries()) {
          const role = index === 0 ? "OWNER" : "PLAYER";
          sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "roomMember:" + playerId, JSON.stringify({ joinedAt: index + 1, role }));
          sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "heroState:" + playerId, JSON.stringify(heroStates.get(playerId)));
        }

        expect(sql.exec("SELECT COUNT(*) AS count FROM level_tiles WHERE depth=?", 1).toArray()[0].count).toBe(1024);
      });

      const firstRequestId = "phase18b-ws-race-first-attack-001";
      const secondRequestId = "phase18b-ws-race-second-attack-002";
      const bowBundle = JSON.stringify({ item: {
        __className: "com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MeleeWeapon",
        multiplayer_item_id: "phase18b-ws-race-shared-test-weapon", augment: "NONE"
      }});
      const attackEnvelope = (requestId, attackerId, attackerPos) => {
        const attackerStateJson = JSON.stringify(heroStates.get(attackerId));
        const defenderStateJson = JSON.stringify(heroStates.get(playerIds.defender));
        const payload = {
          action: "ATTACK",
          data: {
            targetType: "PLAYER", targetId: playerIds.defender, attackerPos,
            attackerStateBefore: attackerStateJson,
            targetHeroStateBefore: defenderStateJson,
            attackWeaponMode: "EQUIPPED", attackWeaponBundle: bowBundle,
            damageMultiplier: 1, damageBonus: 0, accuracyMultiplier: 1
          },
          heroStateJson: attackerStateJson
        };
        return JSON.stringify({
          protocolVersion: "1.0.0", messageType: "ACTION", requestId,
          payloadJson: JSON.stringify(payload)
        });
      };

      first.socket.send(attackEnvelope(firstRequestId, playerIds.first, 9));
      second.socket.send(attackEnvelope(secondRequestId, playerIds.second, 12));

      const delegatedRequest = await defender.inbox.waitFor(
        message => message.messageType === "COMBAT_REQUEST",
        "the one delegated COMBAT_REQUEST on the defender socket"
      );
      const winnerRequestId = delegatedRequest.requestId;
      expect([firstRequestId, secondRequestId]).toContain(winnerRequestId);
      expect(JSON.parse(delegatedRequest.payloadJson)).toMatchObject({
        attackerId: winnerRequestId === firstRequestId ? playerIds.first : playerIds.second,
        targetType: "PLAYER",
        targetPlayerId: playerIds.defender
      });

      const losingRequestId = winnerRequestId === firstRequestId ? secondRequestId : firstRequestId;
      const losingAttacker = winnerRequestId === firstRequestId ? second : first;
      const losingError = await losingAttacker.inbox.waitFor(
        message => message.messageType === "ERROR" && message.requestId === losingRequestId,
        "NATIVE_COMBAT_ALREADY_PENDING for the losing attacker"
      );
      expect(JSON.parse(losingError.payloadJson).error).toBe("NATIVE_COMBAT_ALREADY_PENDING");
      expect(defender.inbox.messages.filter(message => message.messageType === "COMBAT_REQUEST")).toHaveLength(1);

      await runInDurableObject(stub, async (instance, state) => {
        const sql = state.storage.sql;
        const winningAttackerId = winnerRequestId === firstRequestId ? playerIds.first : playerIds.second;
        const losingPlayerId = winnerRequestId === firstRequestId ? playerIds.second : playerIds.first;
        const pendingRows = sql.exec("SELECT key,value FROM room_meta WHERE key LIKE 'pendingCombat:%'").toArray();
        expect(pendingRows).toHaveLength(1);
        const pending = JSON.parse(pendingRows[0].value);
        expect(pending).toMatchObject({
          requestId: winnerRequestId,
          attackerId: winningAttackerId,
          authorityId: playerIds.defender,
          targetType: "PLAYER",
          targetId: playerIds.defender,
          targetLockKey: "PLAYER:" + playerIds.defender
        });
        expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "pendingCombatAttacker:" + winningAttackerId).toArray()[0].value)
          .toBe(winnerRequestId);
        expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "pendingCombatTarget:PLAYER:" + playerIds.defender).toArray()[0].value)
          .toBe(winnerRequestId);
        expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "pendingCombatAttacker:" + losingPlayerId).toArray())
          .toHaveLength(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "pendingCombat:" + losingRequestId).toArray())
          .toHaveLength(0);
        expect(sql.exec("SELECT COUNT(*) AS count FROM events").toArray()[0].count).toBe(0);
        expect(instance.currentSequence).toBe(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key='currentSequence'").toArray()[0].value).toBe("0");
      });
    } finally {
      for (const connection of connections) {
        try { connection.socket.close(1000, "test complete"); } catch (_) {}
      }
    }
  });

  it("serializes simultaneous lethal PvP authority results from four real WebSocketPair clients into one MATCH_END", async () => {
    const roomName = "phase18b-real-websocket-lethal-result-race";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const baseUrl = "https://match.test/room/" + roomName + "/websocket";
    const ids = {
      attackerA: "phase18b-ws-lethal-attacker-a",
      defenderA: "phase18b-ws-lethal-defender-a",
      attackerB: "phase18b-ws-lethal-attacker-b",
      defenderB: "phase18b-ws-lethal-defender-b"
    };
    const requestIds = {
      a: "phase18b-ws-lethal-request-a-001",
      b: "phase18b-ws-lethal-request-b-002"
    };

    const waitForMessage = (socket, predicate, description) => new Promise((resolve, reject) => {
      const timeout = setTimeout(() => {
        socket.removeEventListener("message", listener);
        reject(new Error("Timed out waiting for " + description));
      }, 5000);
      const listener = event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        if (!predicate(message)) return;
        clearTimeout(timeout);
        socket.removeEventListener("message", listener);
        resolve(message);
      };
      socket.addEventListener("message", listener);
    });

    const watchSocket = socket => {
      const messages = [];
      const waiters = [];
      socket.addEventListener("message", event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        messages.push(message);
        for (let index = waiters.length - 1; index >= 0; index--) {
          const waiter = waiters[index];
          if (!waiter.predicate(message)) continue;
          clearTimeout(waiter.timeout);
          waiters.splice(index, 1);
          waiter.resolve(message);
        }
      });
      return {
        messages,
        waitFor(predicate, description) {
          const existing = messages.find(predicate);
          if (existing) return Promise.resolve(existing);
          return new Promise((resolve, reject) => {
            const waiter = { predicate, resolve, reject, timeout: null };
            waiter.timeout = setTimeout(() => {
              const index = waiters.indexOf(waiter);
              if (index >= 0) waiters.splice(index, 1);
              reject(new Error("Timed out waiting for " + description));
            }, 5000);
            waiters.push(waiter);
          });
        }
      };
    };

    const connectPlayer = async playerId => {
      const response = await stub.fetch(new Request(
        baseUrl + "?lifecycle=1&playerId=" + encodeURIComponent(playerId),
        { headers: { Upgrade: "websocket" } }
      ));
      expect(response.status).toBe(101);
      const socket = response.webSocket;
      expect(socket).toBeTruthy();
      socket.accept();
      const welcome = await waitForMessage(socket, message => message.messageType === "SESSION", "SESSION for " + playerId);
      const session = JSON.parse(welcome.payloadJson);
      expect(session.playerId).toBe(playerId);
      expect(session.sessionToken).toBeTruthy();
      return { socket, session, inbox: watchSocket(socket) };
    };

    const attackerA = await connectPlayer(ids.attackerA);
    const defenderA = await connectPlayer(ids.defenderA);
    const attackerB = await connectPlayer(ids.attackerB);
    const defenderB = await connectPlayer(ids.defenderB);
    const connections = [attackerA, defenderA, attackerB, defenderB];

    try {
      const heroFor = (pos, stableId) => ({
        hp: 20, ht: 20, pos, shielding: 0, cooldown: 1, buffCount: 0,
        gold: 0, alchemyEnergy: 5, ankhCount: 0, blessedAnkhCount: 0,
        combatBundle: JSON.stringify({
          id: stableId, time: 10, lvl: 1, exp: 0, subClass: "NONE",
          STR: 10, HP: 20, HT: 20, pos, items: "native-inventory", buffs: [],
          talents_tier_1: {}, talents_tier_2: {}, talents_tier_3: {}, talents_tier_4: {}
        }),
        inventoryBundle: "native-inventory",
        inventoryItemsJson: "[]", nativeItemEconomyJson: "[]", quickslotsJson: "[]",
        notesBundle: "notes", questStateBundle: "quests",
        ironKeyCount: 0, crystalKeyCount: 0, wornKeyCount: 0, goldenKeyCount: 0
      });
      const heroStates = new Map([
        [ids.attackerA, heroFor(9, 31)],
        [ids.defenderA, heroFor(10, 32)],
        [ids.attackerB, heroFor(12, 33)],
        [ids.defenderB, heroFor(13, 34)]
      ]);
      const levelSnapshot = {
        schemaVersion: 1, depth: 1, width: 32, height: 32, viewDistance: 8, branch: 0,
        entrancePos: 0, exitPos: 1023, seed: 123456, locked: false, feeling: "NONE",
        levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
        heroStateJson: "{}",
        nativeLevelMetadataBundle: "{}",
        tiles: Array.from({ length: 1024 }, (_, pos) => ({
          pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
          flammable: false, secret: false, avoid: false, water: false,
          discoverable: false, openSpace: false
        })),
        transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
        visitedPositions: [], mappedPositions: []
      };

      await runInDurableObject(stub, async (instance, state) => {
        const sql = state.storage.sql;
        instance.gameMode = "DEATHMATCH";
        instance.gameStatus = "PLAYING";
        instance.currentDepth = 1;
        instance.currentSequence = 0;
        instance.worldTime = 0;
        instance.matchSeed = 123456;

        const attachedSessions = state.getWebSockets().map(socket => socket.deserializeAttachment());
        expect(attachedSessions).toHaveLength(4);
        for (const connection of connections) {
          expect(attachedSessions).toContainEqual({
            playerId: connection.session.playerId,
            sessionToken: connection.session.sessionToken
          });
        }

        sql.exec("INSERT INTO levels (depth,width,height,entrance_pos,exit_pos,seed) VALUES (?,?,?,?,?,?) ON CONFLICT(depth) DO UPDATE SET width=excluded.width,height=excluded.height,entrance_pos=excluded.entrance_pos,exit_pos=excluded.exit_pos,seed=excluded.seed",
          1, 32, 32, 0, 1023, 123456);
        for (const [playerId, pos, isAttacker] of [
          [ids.attackerA, 9, true], [ids.defenderA, 10, false],
          [ids.attackerB, 12, true], [ids.defenderB, 13, false]
        ]) {
          sql.exec("UPDATE players SET pos=?,hp=20,ht=20,state='ALIVE',connected=1,kills=?,deaths=0,score=? WHERE player_id=?",
            pos, isAttacker ? 9 : 0, isAttacker ? 9 : 0, playerId);
        }
        sql.exec("DELETE FROM level_tiles WHERE depth=?", 1);
        for (const tile of levelSnapshot.tiles) {
          sql.exec("INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)",
            1, tile.pos, String(tile.terrain), 1, 0, 0, 0);
        }

        const metadata = [
          ["roomLifecycleVersion", "1"],
          ["roomCreated", "1"],
          ["roomClosed", "0"],
          ["roomLifecycleState", "PLAYING"],
          ["roomOwnerId", ids.attackerA],
          ["roomCapacity", "6"],
          ["gameMode", "DEATHMATCH"],
          ["gameStatus", "PLAYING"],
          ["depth", "1"],
          ["worldTime", "0"],
          ["currentSequence", "0"],
          ["seed", "123456"],
          ["levelPublisher", ids.defenderA],
          ["levelPublisherTerm", "1"],
          ["levelPublisherReadyTerm", "1"],
          ["levelSnapshot:1", JSON.stringify(levelSnapshot)]
        ];
        for (const [key, value] of metadata) {
          sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            key, value);
        }
        for (const [index, playerId] of [
          ids.attackerA, ids.defenderA, ids.attackerB, ids.defenderB
        ].entries()) {
          const role = index === 0 ? "OWNER" : "PLAYER";
          sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "roomMember:" + playerId, JSON.stringify({ joinedAt: index + 1, role }));
          sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "heroState:" + playerId, JSON.stringify(heroStates.get(playerId)));
        }
        expect(sql.exec("SELECT COUNT(*) AS count FROM level_tiles WHERE depth=?", 1).toArray()[0].count).toBe(1024);
      });

      const weaponBundle = JSON.stringify({ item: {
        __className: "com.shatteredpixel.shatteredpixeldungeon.items.weapon.melee.MeleeWeapon",
        multiplayer_item_id: "phase18b-ws-lethal-shared-weapon", augment: "NONE"
      }});
      const attackEnvelope = (requestId, attackerId, defenderId) => {
        const attackerStateJson = JSON.stringify(heroStates.get(attackerId));
        const defenderStateJson = JSON.stringify(heroStates.get(defenderId));
        return JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ACTION",
          requestId,
          payloadJson: JSON.stringify({
            action: "ATTACK",
            data: {
              targetType: "PLAYER", targetId: defenderId,
              attackerPos: Number(heroStates.get(attackerId).pos),
              attackerStateBefore: attackerStateJson,
              targetHeroStateBefore: defenderStateJson,
              attackWeaponMode: "EQUIPPED", attackWeaponBundle: weaponBundle,
              damageMultiplier: 1, damageBonus: 0, accuracyMultiplier: 1
            },
            heroStateJson: attackerStateJson
          })
        });
      };

      attackerA.socket.send(attackEnvelope(requestIds.a, ids.attackerA, ids.defenderA));
      attackerB.socket.send(attackEnvelope(requestIds.b, ids.attackerB, ids.defenderB));

      const [delegatedA, delegatedB] = await Promise.all([
        defenderA.inbox.waitFor(message => message.messageType === "COMBAT_REQUEST" && message.requestId === requestIds.a,
          "COMBAT_REQUEST for the first defender"),
        defenderB.inbox.waitFor(message => message.messageType === "COMBAT_REQUEST" && message.requestId === requestIds.b,
          "COMBAT_REQUEST for the second defender")
      ]);
      expect(JSON.parse(delegatedA.payloadJson)).toMatchObject({ attackerId: ids.attackerA, targetPlayerId: ids.defenderA });
      expect(JSON.parse(delegatedB.payloadJson)).toMatchObject({ attackerId: ids.attackerB, targetPlayerId: ids.defenderB });

      const completionEnvelope = (requestId, attackerId, defenderId) => {
        const attackerBefore = heroStates.get(attackerId);
        const defenderBefore = heroStates.get(defenderId);
        const defenderAfter = { ...defenderBefore, hp: 0 };
        const buffs = "[]";
        const data = {
          combatRequestId: requestId,
          attackerId,
          attackerPos: Number(attackerBefore.pos),
          targetType: "PLAYER",
          targetId: defenderId,
          targetHpBefore: 20,
          targetHtBefore: 20,
          targetHp: 0,
          targetHt: 20,
          damage: 20,
          targetPos: Number(defenderBefore.pos),
          targetPosAfter: Number(defenderBefore.pos),
          targetShieldBefore: 0,
          targetShieldAfter: 0,
          targetHeroStateBefore: JSON.stringify(defenderBefore),
          targetHeroStateJson: JSON.stringify(defenderAfter),
          targetBuffsBefore: buffs,
          targetBuffs: buffs,
          engineResult: true,
          engineHit: true,
          engineRanged: false,
          attackKind: "MELEE",
          engineDistance: 1,
          engineActionCost: 1,
          combatSchemaVersion: 1,
          combatDepth: 1,
          secondaryMobDeltas: JSON.stringify({ complete: true, deltas: [] }),
          attackWeaponMode: "EQUIPPED",
          attackWeaponBundle: weaponBundle,
          damageMultiplier: 1,
          damageBonus: 0,
          accuracyMultiplier: 1
        };
        return JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ACTION",
          requestId,
          payloadJson: JSON.stringify({
            action: "SYNC_PLAYER_COMBAT",
            data,
            heroStateJson: JSON.stringify(attackerBefore)
          })
        });
      };

      defenderA.socket.send(completionEnvelope(requestIds.a, ids.attackerA, ids.defenderA));
      defenderB.socket.send(completionEnvelope(requestIds.b, ids.attackerB, ids.defenderB));

      const authorityReplies = await Promise.all([
        defenderA.inbox.waitFor(message => message.messageType === "ACTION_ACCEPTED" || message.messageType === "MATCH_END" || message.messageType === "ERROR",
          "first defender combat result acknowledgement"),
        defenderB.inbox.waitFor(message => message.messageType === "ACTION_ACCEPTED" || message.messageType === "MATCH_END" || message.messageType === "ERROR",
          "second defender combat result acknowledgement")
      ]);
      const actionErrors = authorityReplies.filter(message => message.messageType === "ERROR");
      const acceptedAuthorities = authorityReplies.filter(message => message.messageType === "ACTION_ACCEPTED");
      expect(acceptedAuthorities).toHaveLength(1);
      expect(actionErrors).toHaveLength(1);
      expect(JSON.parse(actionErrors[0].payloadJson).error).toBe("MATCH_ALREADY_ENDED");

      for (const connection of connections) {
        const terminalEvents = connection.inbox.messages.flatMap(message => {
          if (message.messageType !== "EVENT_BATCH") return [];
          let events;
          try { events = JSON.parse(message.payloadJson); } catch (_) { return []; }
          return Array.isArray(events)
            ? events.filter(event => event.eventType === "MATCH_END").map(event => event.action)
            : [];
        });
        expect(terminalEvents).toHaveLength(1);
        expect(terminalEvents[0]).toMatchObject({
          gameMode: "DEATHMATCH", reason: "KILL_LIMIT_REACHED", draw: false
        });
      }

      const errorA = defenderA.inbox.messages.find(message =>
        message.messageType === "ERROR" && message.requestId === requestIds.a);
      const errorB = defenderB.inbox.messages.find(message =>
        message.messageType === "ERROR" && message.requestId === requestIds.b);
      const accepted = [
        { requestId: requestIds.a, attackerId: ids.attackerA, defenderId: ids.defenderA, error: errorA },
        { requestId: requestIds.b, attackerId: ids.attackerB, defenderId: ids.defenderB, error: errorB }
      ];
      const winner = accepted.find(result => !result.error);
      const loser = accepted.find(result => result.error);
      expect(winner).toBeTruthy();
      expect(loser).toBeTruthy();
      expect(JSON.parse(loser.error.payloadJson).error).toBe("MATCH_ALREADY_ENDED");

      const losingDefenderConnection = loser.defenderId === ids.defenderA ? defenderA : defenderB;
      const postEndLevelDataId = "phase18b-after-end-level-data-001";
      const postEndLevelReadyId = "phase18b-after-end-level-ready-002";
      losingDefenderConnection.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: postEndLevelDataId,
        payloadJson: JSON.stringify({ depth: 1, width: 32, height: 32, seed: 999, tiles: [], transitions: [], mobs: [] })
      }));
      losingDefenderConnection.socket.send(JSON.stringify({
        protocolVersion: "1.0.0", messageType: "LEVEL_READY", requestId: postEndLevelReadyId,
        payloadJson: JSON.stringify({ depth: 1, branch: 0, seed: 999, sequence: 2, ready: true })
      }));
      const [levelDataError, levelReadyError] = await Promise.all([
        losingDefenderConnection.inbox.waitFor(message => message.messageType === "ERROR" && message.requestId === postEndLevelDataId,
          "LEVEL_DATA rejection after the terminal result"),
        losingDefenderConnection.inbox.waitFor(message => message.messageType === "ERROR" && message.requestId === postEndLevelReadyId,
          "LEVEL_READY rejection after the terminal result")
      ]);
      expect(JSON.parse(levelDataError.payloadJson).error).toBe("MATCH_ALREADY_ENDED");
      expect(JSON.parse(levelReadyError.payloadJson).error).toBe("MATCH_ALREADY_ENDED");

      await runInDurableObject(stub, async (instance, state) => {
        const sql = state.storage.sql;
        expect(instance.gameStatus).toBe("ENDED");
        expect(instance.currentSequence).toBe(2);
        const matchEnd = sql.exec("SELECT sequence,payload FROM events WHERE event_type='MATCH_END'").toArray();
        const attackRows = sql.exec("SELECT sequence,payload FROM events WHERE event_type='PLAYER_ATTACKED'").toArray();
        expect(matchEnd).toHaveLength(1);
        expect(attackRows).toHaveLength(1);
        expect(matchEnd[0].sequence).toBe(2);
        expect(attackRows[0].sequence).toBe(1);
        const result = JSON.parse(matchEnd[0].payload);
        expect(result).toMatchObject({
          gameMode: "DEATHMATCH",
          reason: "KILL_LIMIT_REACHED",
          draw: false,
          winnerId: winner.attackerId
        });
        expect(sql.exec("SELECT value FROM room_meta WHERE key='matchResult'").toArray()).toHaveLength(1);
        expect(sql.exec("SELECT value FROM room_meta WHERE key LIKE 'pendingCombat:%'").toArray()).toHaveLength(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key LIKE 'pendingCombatAttacker:%'").toArray()).toHaveLength(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key LIKE 'pendingCombatTarget:%'").toArray()).toHaveLength(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key LIKE 'pendingRespawn:%'").toArray()).toHaveLength(0);
        expect(sql.exec("SELECT value FROM room_meta WHERE key LIKE 'nativeMutationPending:%'").toArray()).toHaveLength(0);

        const winnerAttacker = sql.exec("SELECT hp,state,kills,deaths,score FROM players WHERE player_id=?",
          winner.attackerId).toArray()[0];
        const loserAttacker = sql.exec("SELECT hp,state,kills,deaths,score FROM players WHERE player_id=?",
          loser.attackerId).toArray()[0];
        const winnerDefender = sql.exec("SELECT hp,state,kills,deaths,score FROM players WHERE player_id=?",
          winner.defenderId).toArray()[0];
        const loserDefender = sql.exec("SELECT hp,state,kills,deaths,score FROM players WHERE player_id=?",
          loser.defenderId).toArray()[0];
        expect(winnerAttacker).toMatchObject({ state: "ALIVE", kills: 10, deaths: 0, score: 10 });
        expect(loserAttacker).toMatchObject({ state: "ALIVE", kills: 9, deaths: 0, score: 9 });
        expect(winnerDefender).toMatchObject({ hp: 0, state: "RESPAWNING", deaths: 1 });
        expect(loserDefender).toMatchObject({ hp: 20, state: "ALIVE", deaths: 0 });
      });
    } finally {
      for (const connection of connections) {
        try { connection.socket.close(1000, "test complete"); } catch (_) {}
      }
    }
  });

  it("binds a reconnect socket to the authenticated token owner and rejects identity takeover", async () => {
    const roomId = env.MATCH_ROOM.idFromName("phase12a-session-token-owner-binding");
    const stub = env.MATCH_ROOM.get(roomId);
    const baseUrl = "https://match.test/room/phase12a-session-token-owner-binding/websocket";
    const receiveMessage = (socket, expectedType) => new Promise((resolve, reject) => {
      const timeout = setTimeout(() => {
        socket.removeEventListener("message", listener);
        reject(new Error("Timed out waiting for " + expectedType));
      }, 5000);
      const listener = event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        if (message.messageType !== expectedType) return;
        clearTimeout(timeout);
        socket.removeEventListener("message", listener);
        resolve(message);
      };
      socket.addEventListener("message", listener);
    });

    const collectMessages = (socket, requiredCounts) => new Promise((resolve, reject) => {
      const messages = [];
      const timeout = setTimeout(() => {
        socket.removeEventListener("message", listener);
        reject(new Error("Timed out collecting lifecycle resume messages"));
      }, 5000);
      const listener = event => {
        let message;
        try { message = JSON.parse(String(event.data)); } catch (_) { return; }
        messages.push(message);
        const complete = Object.entries(requiredCounts).every(([type,count]) =>
          messages.filter(value => value.messageType === type).length >= count
        );
        if (!complete) return;
        clearTimeout(timeout);
        socket.removeEventListener("message", listener);
        resolve(messages);
      };
      socket.addEventListener("message", listener);
    });
    const firstResponse = await stub.fetch(new Request(baseUrl + "?lifecycle=1", {
      headers: { Upgrade: "websocket" }
    }));
    expect(firstResponse.status).toBe(101);
    const firstSocket = firstResponse.webSocket;
    expect(firstSocket).toBeTruthy();
    firstSocket.accept();
    const firstWelcome = await receiveMessage(firstSocket, "SESSION");
    const firstSession = JSON.parse(firstWelcome.payloadJson);
    expect(firstSession.playerId).toBeTruthy();
    expect(firstSession.sessionToken).toBeTruthy();
    const playerId = firstSession.playerId;
    const firstToken = firstSession.sessionToken;

    await runInDurableObject(stub, async (_instance, state) => {
      const sql = state.storage.sql;
      sql.exec("UPDATE players SET pos = ?, hp = ?, ready = 1 WHERE player_id = ?", 77, 13, playerId);
      const observerId = "phase13-reconnect-observer";
      sql.exec(
        "INSERT INTO players (player_id,session_token,class_name,pos,hp,ht,state,connected,ready) VALUES (?,?,?,?,?,?,?,?,?)",
        observerId, observerId + "-token", "MAGE", 88, 12, 20, "ALIVE", 1, 1
      );
      for (const [key,value] of [
        ["roomCreated","1"], ["roomClosed","0"], ["roomLifecycleState","LOBBY"],
        ["roomOwnerId",playerId], ["roomCapacity","4"], ["gameMode","COOP_DUNGEON"]
      ]) {
        sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", key, value);
      }
      for (const [memberId,joinedAt,role] of [[playerId,1,"OWNER"],[observerId,2,"PLAYER"]]) {
        sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "roomMember:" + memberId, JSON.stringify({ joinedAt, role }));
        sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "roomReady:" + memberId, JSON.stringify({ ready: true, seed: _instance.matchSeed, sequence: _instance.currentSequence }));
      }
    });

    // Neither a bare playerId nor another player's token can claim this existing identity.
    const bareIdentity = await stub.fetch(new Request(baseUrl + "?lifecycle=1&playerId=" + encodeURIComponent(playerId), {
      headers: { Upgrade: "websocket" }
    }));
    expect(bareIdentity.status).toBe(401);
    const tokenInUrl = await stub.fetch(new Request(
      baseUrl + "?lifecycle=1&playerId=" + encodeURIComponent(playerId) + "&sessionToken=" + encodeURIComponent(firstToken),
      { headers: { Upgrade: "websocket" } }
    ));
    expect(tokenInUrl.status).toBe(400);
    const mismatchedIdentity = await stub.fetch(new Request(
      baseUrl + "?playerId=attacker-player-0001",
      { headers: { Upgrade: "websocket", Authorization: "Bearer " + firstToken } }
    ));
    expect(mismatchedIdentity.status).toBe(403);

    await runInDurableObject(stub, async (_instance, state) => {
      const row = state.storage.sql.exec(
        "SELECT player_id,session_token,pos,hp,connected FROM players WHERE player_id = ?", playerId
      ).toArray()[0];
      expect(row).toMatchObject({ player_id: playerId, session_token: firstToken, pos: 77, hp: 13, connected: 1 });
      expect(state.storage.sql.exec("SELECT player_id FROM players").toArray()).toHaveLength(2);
    });

    const reconnectUrl = baseUrl + "?lifecycle=1&playerId=" + encodeURIComponent(playerId);

    // A candidate reconnect must not rotate the token or mark a new socket connected
    // until the exact recovery snapshot has passed the aggregate wire-size preflight.
    await runInDurableObject(stub, async (instance, state) => {
      // Keep the injected failure and the upgrade request on the same live DO instance.
      // Separate runInDurableObject/stub.fetch calls may rehydrate another worker isolate.
      instance.buildSnapshotMessage = () => { throw new Error("SNAPSHOT_TOO_LARGE"); };
      const oversizedReconnect = await instance.fetch(new Request(reconnectUrl, {
        headers: { Upgrade: "websocket", Authorization: "Bearer " + firstToken }
      }));
      expect(oversizedReconnect.status).toBe(413);
      expect(await oversizedReconnect.text()).toBe("SNAPSHOT_TOO_LARGE");
      const row = state.storage.sql.exec(
        "SELECT player_id,session_token,pos,hp,connected FROM players WHERE player_id = ?", playerId
      ).toArray()[0];
      expect(row).toMatchObject({
        player_id: playerId, session_token: firstToken, pos: 77, hp: 13, connected: 1
      });
      delete instance.buildSnapshotMessage;
    });

    const secondResponse = await stub.fetch(new Request(reconnectUrl, {
      headers: { Upgrade: "websocket", Authorization: "Bearer " + firstToken }
    }));
    expect(secondResponse.status).toBe(101);
    const secondSocket = secondResponse.webSocket;
    expect(secondSocket).toBeTruthy();
    secondSocket.accept();
    const lifecycleResumePromise = collectMessages(secondSocket, { ROOM_STATE: 1, PLAYER_JOINED: 2 });
    const secondWelcome = await receiveMessage(secondSocket, "SESSION");
    const secondSession = JSON.parse(secondWelcome.payloadJson);
    expect(secondSession).toMatchObject({ playerId, pos: 77, resumed: true });
    expect(secondSession.sessionToken).toBeTruthy();
    expect(secondSession.sessionToken).not.toBe(firstToken);
    expect(secondSession).toMatchObject({
      roomLifecycleVersion: 1, roomMembership: true, roomOwnerId: playerId
    });
    const lifecycleResumeMessages = await lifecycleResumePromise;
    const resumedRoomState = lifecycleResumeMessages.find(message => message.messageType === "ROOM_STATE");
    expect(JSON.parse(resumedRoomState.payloadJson)).toMatchObject({
      reason: "SESSION_RESUMED", ownerId: playerId, memberCount: 2, roomStatus: "LOBBY"
    });
    const resumedRoster = lifecycleResumeMessages.filter(message => message.messageType === "PLAYER_JOINED");
    expect(resumedRoster.map(message => message.senderId)).toEqual(expect.arrayContaining([playerId, "phase13-reconnect-observer"]));

    // The authenticated current socket attachment is sufficient; the message carries no token.
    const recoveryPromise = receiveMessage(secondSocket, "SNAPSHOT");
    secondSocket.send(JSON.stringify({
      protocolVersion: "1.0.0", messageType: "RECONNECT", requestId: "phase12a-reconnect-001",
      payloadJson: JSON.stringify({ lastSequence: 0 })
    }));
    const recovered = await recoveryPromise;
    expect(recovered.sequence).toBe(0);

    // The old socket cannot keep acting after its token has been replaced.
    const staleSocketError = receiveMessage(firstSocket, "ERROR");
    firstSocket.send(JSON.stringify({ protocolVersion: "1.0.0", messageType: "PING", payloadJson: "{}" }));
    const staleError = await staleSocketError;
    expect(JSON.parse(staleError.payloadJson).error).toBe("SESSION_REPLACED");

    const oldTokenRetry = await stub.fetch(new Request(reconnectUrl, {
      headers: { Upgrade: "websocket", Authorization: "Bearer " + firstToken }
    }));
    expect(oldTokenRetry.status).toBe(401);

    await runInDurableObject(stub, async (_instance, state) => {
      const rows = state.storage.sql.exec(
        "SELECT player_id,session_token,pos,hp,connected FROM players"
      ).toArray();
      expect(rows).toHaveLength(2);
      expect(rows.find(row => row.player_id === playerId)).toMatchObject({
        player_id: playerId, session_token: secondSession.sessionToken,
        pos: 77, hp: 13, connected: 1
      });
      expect(rows.find(row => row.player_id === "phase13-reconnect-observer")).toMatchObject({
        player_id: "phase13-reconnect-observer", session_token: "phase13-reconnect-observer-token",
        pos: 88, hp: 12, connected: 1
      });
    });

    try { firstSocket.close(); } catch (_) {}
    try { secondSocket.close(); } catch (_) {}
  });

  it("restores the durable cursor, room status, replay and full snapshot after Durable Object eviction", async () => {
    const playerId = "phase12b-restore-player-001";
    const sessionToken = "phase12b-restore-session-token-001";
    const roomId = env.MATCH_ROOM.idFromName("phase12b-durable-cursor-retention-reconnect");
    const stub = env.MATCH_ROOM.get(roomId);
    const heroState = JSON.stringify({ hp: 13, ht: 20, pos: 77, shielding: 2, buffs: [] });
    const sent = [];
    const socket = {
      send: (value) => sent.push(String(value)),
      deserializeAttachment: () => ({ playerId, sessionToken })
    };

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec(
        "INSERT INTO players (player_id,session_token,class_name,pos,hp,ht,state,connected,ready) VALUES (?,?,?,?,?,?,?,?,?)",
        playerId, sessionToken, "WARRIOR", 77, 13, 20, "ALIVE", 1, 1
      );
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "heroState:" + playerId, heroState
      );
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "levelPublisher", "phase12b-publisher-owner-002"
      );
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "levelPublisherTerm", "3"
      );
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "worldTime", "123.5"
      );
      sql.exec("DELETE FROM mobs WHERE depth = ?", 1);
      sql.exec(
        "INSERT INTO mobs (mob_id,depth,name,pos,hp,ht,str,dmg_max,next_act_at,state) VALUES (?,?,?,?,?,?,?,?,?,?)",
        7, 1, "Rat", 25, 18, 20, 8, 6, 0, "HUNTING"
      );
      const savedLevel = {
        schemaVersion: 1, depth: 1, width: 32, height: 32, branch: 0,
        entrancePos: 33, exitPos: 990, seed: 123456, locked: false, feeling: "NONE",
        levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
        nativeLevelMetadataBundle: "phase12b-level-metadata",
        tiles: Array.from({ length: 1024 }, (_, pos) => ({
          pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
          flammable: false, secret: false, avoid: false, water: false,
          discoverable: false, openSpace: false
        })),
        transitions: [{ transitionId: "phase12b-exit-1", pos: 990, type: "EXIT", targetDepth: 2 }],
        mobs: [{ mobId: 7, entityId: "phase12b-stable-mob-0007", name: "Rat", pos: 25, hp: 18, ht: 20,
          state: "HUNTING", serializedBundle: "native-rat-bundle", buffs: [], defenseSkill: 5,
          baseSpeed: 1, cooldown: 0 }],
        heaps: [{ heapId: "phase12b-heap-001", pos: 40, type: "HEAP", items: [{ itemId: "phase12b-item-001", bundle: "native-item-bundle" }] }],
        traps: [{ pos: 41, trapClass: "com.shatteredpixel.shatteredpixeldungeon.levels.traps.PoisonDartTrap", visible: true, active: true }],
        blobs: [{ blobClass: "com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Fire", cells: [{ pos: 42, volume: 4 }] }],
        plants: [{ pos: 43, plantClass: "com.shatteredpixel.shatteredpixeldungeon.plants.Sungrass", seedClass: "com.shatteredpixel.shatteredpixeldungeon.plants.Sungrass$Seed", active: true }]
      };
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "levelSnapshot:1", JSON.stringify(savedLevel)
      );
      sql.exec("DELETE FROM events");
      for (let sequence = 1; sequence <= 1000; sequence++) {
        const eventType = sequence === 1 ? "HERO_BUFF_TICKED"
          : sequence <= 514 ? "CHAR_DAMAGED"
          : sequence === 515 ? "PLAYER_DAMAGED" : "ROOM_EVENT";
        sql.exec(
          "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
          sequence, playerId, eventType, JSON.stringify({ sequence })
        );
      }
      instance.currentSequence = 1000;
      instance.worldTime = 123.5;
      instance.gameStatus = "ENDED";
      instance.persistEventLogState();

      const retained = sql.exec("SELECT sequence,sender_id,event_type FROM events ORDER BY sequence ASC").toArray();
      expect(retained).toHaveLength(715);
      expect(retained.slice(-200).map(row => Number(row.sequence))).toEqual(
        Array.from({ length: 200 }, (_, index) => 801 + index)
      );
      expect(sql.exec(
        "SELECT sequence FROM events WHERE sender_id = ? AND event_type = 'CHAR_DAMAGED' ORDER BY sequence ASC",
        playerId
      ).toArray()).toHaveLength(513);
      expect(sql.exec(
        "SELECT sequence FROM events WHERE sender_id = ? AND event_type = 'HERO_BUFF_TICKED'",
        playerId
      ).toArray().map(row => Number(row.sequence))).toEqual([1]);
      expect(sql.exec(
        "SELECT sequence FROM events WHERE sender_id = ? AND event_type = 'PLAYER_DAMAGED'",
        playerId
      ).toArray().map(row => Number(row.sequence))).toEqual([515]);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = 'currentSequence'").toArray()[0].value).toBe("1000");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = 'gameStatus'").toArray()[0].value).toBe("ENDED");
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance) => {
      expect(instance.currentSequence).toBe(1000);
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.gameMode).toBe("COOP_DUNGEON");
      expect(instance.currentDepth).toBe(1);
      expect(instance.worldTime).toBe(123.5);
      // The snapshot intentionally includes currently connected players only.
      instance.state.getWebSockets = () => [socket];

      await instance.webSocketMessage(socket, JSON.stringify({
        protocolVersion: "1.0.0", messageType: "RECONNECT", requestId: "phase12b-replay-after-eviction",
        payloadJson: JSON.stringify({ lastSequence: 980 })
      }));
      expect(sent).toHaveLength(2);
      const replay = JSON.parse(sent[0]);
      expect(replay).toMatchObject({ messageType: "EVENT_BATCH", sequence: 1000 });
      const replayRows = JSON.parse(replay.payloadJson);
      expect(replayRows).toHaveLength(20);
      expect(replayRows.map(row => Number(row.sequence))).toEqual(
        Array.from({ length: 20 }, (_, index) => 981 + index)
      );

      expect(JSON.parse(sent[1])).toMatchObject({ messageType: "LEVEL_PUBLISHER_CHANGED" });

      sent.length = 0;
      await instance.webSocketMessage(socket, JSON.stringify({
        protocolVersion: "1.0.0", messageType: "RECONNECT", requestId: "phase12b-snapshot-after-eviction",
        payloadJson: JSON.stringify({ lastSequence: 0 })
      }));
      expect(sent).toHaveLength(2);
      const snapshot = JSON.parse(sent[0]);
      expect(snapshot).toMatchObject({ messageType: "SNAPSHOT", sequence: 1000 });
      const payload = JSON.parse(snapshot.payloadJson);
      expect(payload).toMatchObject({
        sequence: 1000, depth: 1, gameMode: "COOP_DUNGEON", worldTime: 123.5
      });
      expect(payload.players).toHaveLength(1);
      expect(payload.players[0]).toMatchObject({
        player_id: playerId, pos: 77, hp: 13, ht: 20, hero_state_json: heroState
      });
      expect(payload.level).toMatchObject({ depth: 1, width: 32, height: 32 });
      expect(payload.level.tiles).toHaveLength(1024);
      expect(payload.level).toMatchObject({
        heaps: [{ heapId: "phase12b-heap-001", pos: 40 }],
        traps: [{ pos: 41, visible: true, active: true }],
        blobs: [{ blobClass: "com.shatteredpixel.shatteredpixeldungeon.actors.blobs.Fire" }],
        plants: [{ pos: 43, active: true }]
      });
      expect(payload.level.mobs).toHaveLength(1);
      expect(payload.level.mobs[0]).toMatchObject({
        mob_id: 7, pos: 25, hp: 18, ht: 20,
        entityId: "phase12b-stable-mob-0007", serializedBundle: "native-rat-bundle"
      });
      expect(JSON.parse(sent[1])).toMatchObject({ messageType: "LEVEL_PUBLISHER_CHANGED" });
    });
  });

  it("rejects missing critical room metadata when only orphaned level tables remain", async () => {
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase12b-orphaned-level-metadata-fail-closed"));
    await runInDurableObject(stub, async (_instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM level_tiles WHERE depth = ?", 1);
      sql.exec(
        "INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)",
        1, 12, "3", 1, 0, 0, 0
      );
      sql.exec("DELETE FROM levels WHERE depth = ?", 1);
      sql.exec("DELETE FROM room_meta WHERE key IN ('gameMode','seed','depth')");
    });
    await evictDurableObject(stub);
    await expect(runInDurableObject(stub, async () => undefined))
      .rejects.toThrow("ROOM_RECOVERY_MISSING_GAME_MODE");
  });

  it("refuses to regenerate a missing level while non-default room_meta state remains", async () => {
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase12b-orphaned-room-meta-state-fail-closed"));
    await runInDurableObject(stub, async (_instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM players");
      sql.exec("DELETE FROM events");
      sql.exec("DELETE FROM levels");
      sql.exec("DELETE FROM level_tiles");
      sql.exec("DELETE FROM level_transitions");
      sql.exec("DELETE FROM mobs");
      sql.exec("DELETE FROM processed_actions");
      sql.exec("DELETE FROM claimed_item_instances");
      sql.exec("DELETE FROM claimed_chest_instances");
      sql.exec("DELETE FROM native_mob_reward_claims");
      sql.exec("DELETE FROM room_meta WHERE key NOT IN ('gameMode','seed','depth')");
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "worldTime", "4.5"
      );
    });
    await evictDurableObject(stub);
    await expect(runInDurableObject(stub, async () => undefined))
      .rejects.toThrow("ROOM_RECOVERY_INCOMPLETE");
  });

  it("fails closed instead of regenerating a missing level when durable player data remains", async () => {
    const roomId = env.MATCH_ROOM.idFromName("phase12b-missing-level-fail-closed");
    const stub = env.MATCH_ROOM.get(roomId);
    await runInDurableObject(stub, async (_instance, state) => {
      state.storage.sql.exec(
        "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        "phase12b-orphaned-player-001", "phase12b-orphaned-session-001", 17, 12, 20, "ALIVE", 0
      );
      state.storage.sql.exec(
        "INSERT INTO claimed_item_instances (depth,branch,heap_id,item_id,claimed_by,request_id) VALUES (?,?,?,?,?,?)",
        1, 0, "phase12b-orphaned-heap", "phase12b-orphaned-item", "phase12b-orphaned-player-001", "phase12b-orphaned-request"
      );
      state.storage.sql.exec(
        "INSERT INTO native_mob_reward_claims (reward_id,player_id,request_id,depth) VALUES (?,?,?,?)",
        "phase12b-orphaned-reward", "phase12b-orphaned-player-001", "phase12b-orphaned-request", 1
      );
      state.storage.sql.exec("DELETE FROM levels WHERE depth = ?", 1);
    });
    await evictDurableObject(stub);
    await expect(runInDurableObject(stub, async () => undefined))
      .rejects.toThrow("ROOM_RECOVERY_INCOMPLETE");
  });

  it("restores a legacy in-progress room as PLAYING from its complete native snapshot", async () => {
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase12b-legacy-active-room-recovery"));
    const snapshot = {
      schemaVersion: 1, depth: 1, width: 8, height: 8, branch: 0,
      entrancePos: 0, exitPos: 63, seed: 7654321, locked: false, feeling: "NONE",
      heroStateJson: "{}", nativeLevelMetadataBundle: "legacy-active-level-metadata",
      tiles: Array.from({ length: 64 }, (_, pos) => ({
        pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
      visitedPositions: [], mappedPositions: []
    };

    await runInDurableObject(stub, async (_instance, state) => {
      const sql = state.storage.sql;
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "levelSnapshot:1", JSON.stringify(snapshot)
      );
      sql.exec(
        "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
        90, "phase12b-legacy-active-player", "NATIVE_WORLD_TURN", JSON.stringify({ turnCounter: 1 })
      );
      sql.exec("DELETE FROM room_meta WHERE key IN ('currentSequence','gameStatus')");
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      expect(instance.currentSequence).toBe(90);
      expect(instance.worldTime).toBe(0);
      expect(instance.gameStatus).toBe("PLAYING");
      expect(state.storage.sql.exec(
        "SELECT value FROM room_meta WHERE key = 'gameStatus'"
      ).toArray()[0].value).toBe("PLAYING");
    });
  });

  it("derives legacy ended-room status from MATCH_END before compacting the old event log", async () => {
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase12b-legacy-match-end-recovery"));
    await runInDurableObject(stub, async (_instance, state) => {
      const sql = state.storage.sql;
      sql.exec(
        "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
        42, "phase12b-legacy-server", "MATCH_END", JSON.stringify({ winnerId: "phase12b-winner" })
      );
      sql.exec("DELETE FROM room_meta WHERE key IN ('currentSequence','gameStatus')");
    });
    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      expect(instance.currentSequence).toBe(42);
      expect(instance.gameStatus).toBe("ENDED");
      expect(state.storage.sql.exec(
        "SELECT value FROM room_meta WHERE key = 'gameStatus'"
      ).toArray()[0].value).toBe("ENDED");
      expect(state.storage.sql.exec(
        "SELECT sequence FROM events WHERE event_type = 'MATCH_END'"
      ).toArray()).toEqual([{ sequence: 42 }]);
    });
  });




  it("atomically replaces every LEVEL_DATA table and snapshot before acknowledging the publisher", async () => {
    const playerId = "phase12-level-atomic-publisher";
    const sessionToken = "phase12-level-atomic-session";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase12-level-data-atomic-rollback"));
    const sent = [];
    const socket = {
      send: value => sent.push(String(value)),
      deserializeAttachment: () => ({ playerId, sessionToken })
    };
    const heroStateJson = JSON.stringify({ hp: 9, ht: 20, pos: 9, shielding: 0 });
    const makeSnapshot = (seed, mobHp, terrain = 1) => ({
      schemaVersion: 1, depth: 1, branch: 0, width: 32, height: 32,
      entrancePos: 0, exitPos: 1023, seed, locked: false, feeling: "NONE",
      levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
      heroStateJson, nativeLevelMetadataBundle: "phase12-native-level-metadata",
      tiles: Array.from({ length: 1024 }, (_, pos) => ({
        pos, terrain, passable: true, solid: false, pit: false, losBlocking: false,
        flammable: false, secret: false, avoid: false, water: false,
        discoverable: false, openSpace: false
      })),
      transitions: [], heaps: [], traps: [], blobs: [], plants: [],
      mobs: [{
        mobId: 71, entityId: "phase12-atomic-mob-0071", name: "Rat", pos: 25,
        hp: mobHp, ht: 20, shielding: 0, state: "Hunting", defenseSkill: 5,
        baseSpeed: 1, effectiveSpeed: 1, cooldown: 0, targetCell: -1,
        targetType: "NONE", targetEntityId: "", enemySeen: false, alerted: false,
        serializedBundle: JSON.stringify({ mob: { __className: "com.shatteredpixel.shatteredpixeldungeon.actors.mobs.Rat", id: 71, time: 9, HP: mobHp, HT: 20, pos: 25, max_lvl: 29, buffs: [] } }),
        buffs: []
      }],
      visitedPositions: [], mappedPositions: []
    });
    const oldSnapshot = makeSnapshot(123456, 20, 1);
    const nextSnapshot = makeSnapshot(654321, 17, 2);
    const envelope = JSON.stringify({
      protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: "phase12-level-data-request-1",
      payloadJson: JSON.stringify(nextSnapshot)
    });

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM mobs WHERE depth = ?", 1);
      sql.exec("INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?) ON CONFLICT(player_id) DO UPDATE SET session_token=excluded.session_token,pos=excluded.pos,hp=excluded.hp,ht=excluded.ht,state=excluded.state,connected=excluded.connected",
        playerId, sessionToken, 9, 9, 20, "ALIVE", 1);
      for (const [key, value] of [
        ["levelPublisher", playerId], ["levelPublisherTerm", "1"],
        ["levelPublisherReadyTerm", "1"], ["heroState:" + playerId, heroStateJson],
        ["levelSnapshot:1", JSON.stringify(oldSnapshot)]
      ]) sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", key, value);
      sql.exec("UPDATE levels SET width=32,height=32,entrance_pos=0,exit_pos=1023,seed=123456 WHERE depth=1");
      sql.exec("DELETE FROM level_tiles WHERE depth=1");
      sql.exec("DELETE FROM level_transitions WHERE depth=1");
      sql.exec("INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (1,0,1,1,0,0,0)");
      sql.exec("INSERT INTO mobs (mob_id,depth,name,pos,hp,ht,state) VALUES (71,1,'Rat',25,20,20,'HUNTING')");
      sql.exec("CREATE TRIGGER phase12_fail_level_data BEFORE INSERT ON mobs BEGIN SELECT RAISE(ABORT, 'phase12 forced LEVEL_DATA insert failure'); END");

      await instance.webSocketMessage(socket, envelope);
      expect(sent).toHaveLength(1);
      const failed = JSON.parse(sent[0]);
      expect(failed).toMatchObject({ messageType: "ERROR", requestId: "phase12-level-data-request-1", sequence: 0 });
      expect(JSON.parse(failed.payloadJson).error).toBe("LEVEL_DATA_COMMIT_FAILED");
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelSnapshot:1").toArray()[0].value).seed).toBe(123456);
      expect(sql.exec("SELECT seed FROM levels WHERE depth=1").toArray()[0].seed).toBe(123456);
      expect(sql.exec("SELECT COUNT(*) AS count FROM level_tiles WHERE depth=1").toArray()[0].count).toBe(1);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id=71 AND depth=1").toArray()[0].hp).toBe(20);
      expect(instance.currentSequence).toBe(0);

      sql.exec("DROP TRIGGER phase12_fail_level_data");
      sent.length = 0;
      await instance.webSocketMessage(socket, envelope);
      expect(sent).toHaveLength(1);
      const accepted = JSON.parse(sent[0]);
      expect(accepted).toMatchObject({ messageType: "ACK", requestId: "phase12-level-data-request-1", sequence: 0 });
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelSnapshot:1").toArray()[0].value).seed).toBe(654321);
      expect(sql.exec("SELECT seed FROM levels WHERE depth=1").toArray()[0].seed).toBe(654321);
      expect(sql.exec("SELECT COUNT(*) AS count FROM level_tiles WHERE depth=1").toArray()[0].count).toBe(1024);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id=71 AND depth=1").toArray()[0].hp).toBe(17);
      expect(instance.currentSequence).toBe(0);

      // An oversized authoritative result must be rejected inside the same transaction,
      // not after the new level, tiles, mobs or hero state have become durable.
      const oversizedSnapshot = makeSnapshot(777777, 12, 3);
      const oversizedEnvelope = JSON.stringify({
        protocolVersion: "1.0.0", messageType: "LEVEL_DATA", requestId: "phase12-level-data-oversize-request",
        payloadJson: JSON.stringify(oversizedSnapshot)
      });
      instance.buildSnapshotMessage = () => { throw new Error("SNAPSHOT_TOO_LARGE"); };
      sent.length = 0;
      await instance.webSocketMessage(socket, oversizedEnvelope);
      expect(sent).toHaveLength(1);
      const oversized = JSON.parse(sent[0]);
      expect(oversized).toMatchObject({
        messageType: "ERROR", requestId: "phase12-level-data-oversize-request", sequence: 0
      });
      expect(JSON.parse(oversized.payloadJson).error).toBe("SNAPSHOT_TOO_LARGE");
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key=?", "levelSnapshot:1").toArray()[0].value).seed).toBe(654321);
      expect(sql.exec("SELECT seed FROM levels WHERE depth=1").toArray()[0].seed).toBe(654321);
      expect(sql.exec("SELECT COUNT(*) AS count FROM level_tiles WHERE depth=1").toArray()[0].count).toBe(1024);
      expect(sql.exec("SELECT hp FROM mobs WHERE mob_id=71 AND depth=1").toArray()[0].hp).toBe(17);
      expect(instance.currentSequence).toBe(0);
    });
  });


  it("upgrades legacy SQLite tables through atomic schema versions and preserves old claim rows", async () => {
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase12-versioned-legacy-schema-upgrade"));
    await runInDurableObject(stub, async (_instance, state) => {
      const sql = state.storage.sql;
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "schemaVersion").toArray()[0].value).toBe("2");
      sql.exec("DROP TABLE claimed_item_instances");
      sql.exec("CREATE TABLE claimed_item_instances (depth INTEGER NOT NULL, heap_id TEXT NOT NULL, item_id TEXT NOT NULL, claimed_by TEXT NOT NULL, request_id TEXT NOT NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY (depth, heap_id, item_id))");
      sql.exec("INSERT INTO claimed_item_instances (depth,heap_id,item_id,claimed_by,request_id) VALUES (1,?,?,?,?)", "phase12-legacy-heap", "phase12-legacy-item", "phase12-legacy-owner", "phase12-legacy-request");
      sql.exec("ALTER TABLE processed_actions RENAME TO processed_actions_current");
      sql.exec("CREATE TABLE processed_actions (request_id TEXT PRIMARY KEY, player_id TEXT, sequence INTEGER, result_json TEXT, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
      sql.exec("INSERT INTO processed_actions (request_id,player_id,sequence,result_json) VALUES (?,?,?,?)", "phase12-legacy-receipt", "legacy-player", 41, JSON.stringify({ accepted: true, source: "legacy" }));
      sql.exec("DROP TABLE processed_actions_current");
      sql.exec("DELETE FROM room_meta WHERE key=?", "schemaVersion");
    });
    await evictDurableObject(stub);
    await runInDurableObject(stub, async (_instance, state) => {
      const sql = state.storage.sql;
      expect(sql.exec("SELECT value FROM room_meta WHERE key=?", "schemaVersion").toArray()[0].value).toBe("2");
      const actionColumns = sql.exec("PRAGMA table_info(processed_actions)").toArray().map(column => String(column.name));
      expect(actionColumns).toEqual(expect.arrayContaining(["request_fingerprint", "authority_id", "completion_fingerprint"]));
      const legacyReceipt = sql.exec("SELECT player_id,sequence,result_json FROM processed_actions WHERE request_id=?", "phase12-legacy-receipt").toArray()[0];
      expect(legacyReceipt).toEqual({ player_id: "legacy-player", sequence: 41, result_json: JSON.stringify({ accepted: true, source: "legacy" }) });
      const claims = sql.exec("PRAGMA table_info(claimed_item_instances)").toArray();
      const primaryKey = claims.filter(column => Number(column.pk) > 0).sort((a,b) => Number(a.pk)-Number(b.pk)).map(column => String(column.name));
      expect(primaryKey).toEqual(["depth", "branch", "heap_id", "item_id"]);
      const preserved = sql.exec("SELECT depth,branch,heap_id,item_id,claimed_by,request_id FROM claimed_item_instances WHERE item_id=?", "phase12-legacy-item").toArray()[0];
      expect(preserved).toEqual({ depth: 1, branch: 0, heap_id: "phase12-legacy-heap", item_id: "phase12-legacy-item", claimed_by: "phase12-legacy-owner", request_id: "phase12-legacy-request" });
    });
  });

  it("starts a fully synchronized room atomically and refuses late joins or cancellation", async () => {
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase13-authoritative-match-start"));
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      const broadcasts = [];
      instance.broadcastToRoomMembers = message => broadcasts.push(message);
      sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", "roomLifecycleVersion", "1");
      const clients = new Map();
      for (const playerId of ["phase13-start-host", "phase13-start-guest", "phase13-start-late"]) {
        const sessionToken = playerId + "-token";
        sql.exec("INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,ready) VALUES (?,?,?,?,?,?,?,?)",
          playerId, sessionToken, 0, 10, 10, "ALIVE", 1, 0);
        const sent = [];
        clients.set(playerId, { sent, socket: { send: value => sent.push(String(value)), deserializeAttachment: () => ({ playerId, sessionToken }) } });
      }
      let requestNumber = 0;
      const send = async (playerId, messageType, payload) => {
        const client = clients.get(playerId);
        const startAt = client.sent.length;
        await instance.webSocketMessage(client.socket, JSON.stringify({
          protocolVersion: "1.0.0", messageType, requestId: "phase13-start-" + (++requestNumber),
          senderId: "untrusted", payloadJson: JSON.stringify(payload || {})
        }));
        return client.sent.slice(startAt).map(value => JSON.parse(value));
      };
      const errorOf = messages => {
        const error = messages.find(message => message.messageType === "ERROR");
        return error?.payloadJson ? JSON.parse(error.payloadJson).error : null;
      };
      const meta = key => sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0]?.value;

      const created = await send("phase13-start-host", "CREATE_ROOM", { gameMode: "COOP_DUNGEON" });
      expect(created.some(message => message.messageType === "ACK")).toBe(true);
      const seed = instance.matchSeed;
      const sequence = instance.currentSequence;
      const nativeLevel = {
        schemaVersion: 1, depth: instance.currentDepth, width: 8, height: 8, branch: 0,
        entrancePos: 0, exitPos: 63, seed, locked: false, feeling: "NONE",
        levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
        heroStateJson: "{}", nativeLevelMetadataBundle: "phase13-start-native-level",
        tiles: Array.from({ length: 64 }, (_, pos) => ({ pos, terrain: 1, passable: true,
          solid: false, pit: false, losBlocking: false, flammable: false, secret: false,
          avoid: false, water: false, discoverable: false, openSpace: false })),
        transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
        visitedPositions: [], mappedPositions: []
      };
      sql.exec("UPDATE levels SET width=8,height=8,entrance_pos=0,exit_pos=63,seed=? WHERE depth=?", seed, instance.currentDepth);
      sql.exec("DELETE FROM level_tiles WHERE depth=?", instance.currentDepth);
      sql.exec("DELETE FROM mobs WHERE depth=?", instance.currentDepth);
      for (let pos = 0; pos < 64; pos++) {
        sql.exec("INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)",
          instance.currentDepth, pos, 1, 1, 0, 0, 0);
      }
      sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "levelSnapshot:" + instance.currentDepth, JSON.stringify(nativeLevel));
      const heroStateJson = JSON.stringify({ hp: 10, ht: 10, pos: 0, shielding: 0,
        combatBundle: "phase13-start-combat", inventoryBundle: "phase13-start-inventory", buffCount: 0 });
      const readyPayload = { ready: true, seed, sequence, className: "WARRIOR", heroStateJson };
      expect(errorOf(await send("phase13-start-host", "READY", readyPayload))).toBe(null);
      expect(errorOf(await send("phase13-start-guest", "JOIN_ROOM", {}))).toBe(null);
      expect(errorOf(await send("phase13-start-guest", "READY", readyPayload))).toBe(null);
      expect(meta("levelPublisherReadyTerm")).toBe(meta("levelPublisherTerm"));

      const started = await send("phase13-start-host", "MATCH_START", { seed, sequence });
      expect(errorOf(started)).toBe(null);
      expect(instance.gameStatus).toBe("PLAYING");
      expect(meta("roomLifecycleState")).toBe("PLAYING");
      expect(Number(meta("roomStartedAt"))).toBeGreaterThan(0);
      expect(broadcasts.some(message => message.messageType === "MATCH_START"
        && message.senderId === "SERVER")).toBe(true);
      expect(broadcasts.some(message => message.messageType === "ROOM_STATE"
        && JSON.parse(message.payloadJson).gameStatus === "PLAYING")).toBe(true);

      expect(errorOf(await send("phase13-start-late", "JOIN_ROOM", {}))).toBe("ROOM_NOT_JOINABLE");
      expect(errorOf(await send("phase13-start-host", "MATCH_START", { operation: "CANCEL" })))
        .toBe("ROOM_START_CANCEL_FORBIDDEN");
      expect(instance.gameStatus).toBe("PLAYING");
    });
  });

  it("enforces lifecycle minimum and maximum player counts, readiness, action gating, handoff, and permanent closure", async () => {
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase13-room-lifecycle-core"));
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      const roomBroadcasts = [];
      instance.broadcastToRoomMembers = message => roomBroadcasts.push(message);
      instance.broadcastSerializedToRoomMembers = serialized => roomBroadcasts.push(JSON.parse(serialized));

      sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", "roomLifecycleVersion", "1");
      const clients = new Map();
      for (const playerId of ["phase13-host", "phase13-guest", "phase13-third", "phase13-fourth", "phase13-pending"]) {
        const sessionToken = playerId + "-token";
        sql.exec("INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,ready) VALUES (?,?,?,?,?,?,?,?)",
          playerId, sessionToken, 0, 10, 10, "ALIVE", 1, 0);
        const sent = [];
        clients.set(playerId, { sent, socket: { send: value => sent.push(String(value)), deserializeAttachment: () => ({ playerId, sessionToken }) } });
      }
      let requestNumber = 0;
      const send = async (playerId, messageType, payload) => {
        const client = clients.get(playerId);
        const startAt = client.sent.length;
        await instance.webSocketMessage(client.socket, JSON.stringify({
          protocolVersion: "1.0.0", messageType, requestId: "phase13-" + (++requestNumber),
          senderId: "untrusted", payloadJson: JSON.stringify(payload || {})
        }));
        return client.sent.slice(startAt).map(value => JSON.parse(value));
      };
      const errorOf = messages => {
        const error = messages.find(message => message.messageType === "ERROR");
        return error?.payloadJson ? JSON.parse(error.payloadJson).error : null;
      };
      const meta = key => sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0]?.value;
      const memberCount = () => sql.exec("SELECT COUNT(*) AS count FROM room_meta WHERE substr(key,1,11)='roomMember:'").toArray()[0].count;

      const created = await send("phase13-host", "CREATE_ROOM", { gameMode: "COOP_DUNGEON" });
      expect(created.some(message => message.messageType === "ACK")).toBe(true);
      expect(meta("roomOwnerId")).toBe("phase13-host");
      expect(meta("roomCapacity")).toBe("4");
      expect(meta("levelPublisher")).toBe("phase13-host");
      expect(memberCount()).toBe(1);

      const seed = instance.matchSeed;
      const sequence = instance.currentSequence;
      const nativeLevel = { schemaVersion: 1, depth: instance.currentDepth, width: 8, height: 8, branch: 0, entrancePos: 0, exitPos: 63, seed, locked: false, feeling: "NONE", levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel", heroStateJson: "{}", nativeLevelMetadataBundle: "phase13-native-level", tiles: Array.from({ length: 64 }, (_, pos) => ({ pos, terrain: 1, passable: true, solid: false, pit: false, losBlocking: false, flammable: false, secret: false, avoid: false, water: false, discoverable: false, openSpace: false })), transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [], visitedPositions: [], mappedPositions: [] };
      sql.exec("UPDATE levels SET width=8,height=8,entrance_pos=0,exit_pos=63,seed=? WHERE depth=?", seed, instance.currentDepth);
      sql.exec("DELETE FROM level_tiles WHERE depth=?", instance.currentDepth);
      sql.exec("DELETE FROM mobs WHERE depth=?", instance.currentDepth);
      for (let pos = 0; pos < 64; pos++) sql.exec("INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)", instance.currentDepth, pos, 1, 1, 0, 0, 0);
      sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", "levelSnapshot:" + instance.currentDepth, JSON.stringify(nativeLevel));
      const readyHeroStateJson = JSON.stringify({ hp: 10, ht: 10, pos: 0, shielding: 0, combatBundle: "phase13-native-combat", inventoryBundle: "phase13-native-inventory", buffCount: 0 });
      const readyPayload = { ready: true, seed, sequence, className: "WARRIOR", heroStateJson: readyHeroStateJson };
      await send("phase13-host", "READY", readyPayload);
      expect(errorOf(await send("phase13-host", "MATCH_START", { seed, sequence }))).toBe("ROOM_NOT_ENOUGH_PLAYERS");

      const firstJoin = await send("phase13-guest", "JOIN_ROOM", {});
      expect(firstJoin.some(message => message.messageType === "ACK")).toBe(true);

      // JOIN_ROOM and MATCH_START race through the same Durable Object transaction queue.
      // Regardless of which handler wins, the unready third member cannot be omitted from start validation.
      const [racingJoin, racingStart] = await Promise.all([
        send("phase13-third", "JOIN_ROOM", {}),
        send("phase13-host", "MATCH_START", { seed, sequence })
      ]);
      expect(errorOf(racingJoin)).toBe(null);
      expect(racingJoin.some(message => message.messageType === "ACK")).toBe(true);
      expect(errorOf(racingStart)).toBe("ROOM_PLAYERS_NOT_READY");
      expect(instance.gameStatus).toBe("LOBBY");
      expect(memberCount()).toBe(3);

      const fourthJoin = await send("phase13-fourth", "JOIN_ROOM", {});
      expect(fourthJoin.some(message => message.messageType === "ACK")).toBe(true);
      expect(memberCount()).toBe(4);
      const roomSnapshot = roomBroadcasts.find(message => message.messageType === "SNAPSHOT");
      expect(roomSnapshot).toBeDefined();
      expect(JSON.parse(roomSnapshot.payloadJson).players.map(player => player.player_id))
        .not.toContain("phase13-pending");
      const rosterFor = playerId => clients.get(playerId).sent.map(value => JSON.parse(value)).filter(message => message.messageType === "PLAYER_JOINED").map(message => message.senderId);
      expect(rosterFor("phase13-guest")).toEqual(expect.arrayContaining(["phase13-host", "phase13-guest"]));
      expect(rosterFor("phase13-third")).toEqual(expect.arrayContaining(["phase13-host", "phase13-guest", "phase13-third"]));
      expect(rosterFor("phase13-fourth")).toEqual(expect.arrayContaining(["phase13-host", "phase13-guest", "phase13-third", "phase13-fourth"]));
      expect(roomBroadcasts.filter(message => message.messageType === "PLAYER_JOINED").map(message => message.senderId)).toEqual(
        ["phase13-guest", "phase13-third", "phase13-fourth"]
      );
      const resumedMessages = [];
      instance.sendRoomStateToSocket({ send: value => resumedMessages.push(JSON.parse(String(value))) }, "SESSION_RESUMED");
      expect(resumedMessages.filter(message => message.messageType === "PLAYER_JOINED")).toHaveLength(4);
      expect(errorOf(await send("phase13-pending", "JOIN_ROOM", {}))).toBe("ROOM_FULL");
      expect(memberCount()).toBe(4);
      expect(errorOf(await send("phase13-pending", "ACTION", { action: "MOVE", data: {} }))).toBe("ROOM_MEMBERSHIP_REQUIRED");
      expect(errorOf(await send("phase13-host", "ACTION", { action: "MOVE", data: {} }))).toBe("MATCH_NOT_STARTED");
      expect(errorOf(await send("phase13-host", "MATCH_START", { seed, sequence }))).toBe("ROOM_PLAYERS_NOT_READY");

      expect(errorOf(await send("phase13-third", "READY", { ready: true, seed: seed + 1, sequence }))).toBe("ROOM_WORLD_NOT_SYNCHRONIZED");
      for (const playerId of ["phase13-guest", "phase13-third", "phase13-fourth"]) {
        const readyMessages = await send(playerId, "READY", readyPayload);
        expect(errorOf(readyMessages)).toBe(null);
        expect(readyMessages.some(message => message.messageType === "ACK")).toBe(true);
      }
      expect(Number(sql.exec("SELECT COUNT(*) AS count FROM players WHERE ready=1 AND player_id IN ('phase13-host','phase13-guest','phase13-third','phase13-fourth')").toArray()[0].count)).toBe(4);

      const cancelled = await send("phase13-host", "MATCH_START", { operation: "CANCEL" });
      expect(errorOf(cancelled)).toBe(null);
      expect(cancelled.some(message => message.messageType === "ACK")).toBe(true);
      expect(meta("roomLifecycleState")).toBe("LOBBY");
      expect(instance.gameStatus).toBe("LOBBY");
      expect(Number(sql.exec("SELECT COUNT(*) AS count FROM players WHERE ready=1 AND player_id IN ('phase13-host','phase13-guest','phase13-third','phase13-fourth')").toArray()[0].count)).toBe(0);
      for (const playerId of ["phase13-host", "phase13-guest", "phase13-third", "phase13-fourth"]) {
        const readiness = JSON.parse(meta("roomReady:" + playerId));
        expect(readiness).toMatchObject({ ready: false, seed, sequence });
      }

      // Cancellation is an authoritative reset: every member must explicitly ready again.
      for (const playerId of ["phase13-host", "phase13-guest", "phase13-third", "phase13-fourth"]) {
        const readyMessages = await send(playerId, "READY", readyPayload);
        expect(errorOf(readyMessages)).toBe(null);
        expect(readyMessages.some(message => message.messageType === "ACK")).toBe(true);
      }
      expect(Number(sql.exec("SELECT COUNT(*) AS count FROM players WHERE ready=1 AND player_id IN ('phase13-host','phase13-guest','phase13-third','phase13-fourth')").toArray()[0].count)).toBe(4);

      sql.exec("DELETE FROM room_meta WHERE key = ?", "levelSnapshot:" + instance.currentDepth);
      expect(errorOf(await send("phase13-guest", "MATCH_START", { seed, sequence }))).toBe("MATCH_START_AUTHORITY_REQUIRED");
      expect(errorOf(await send("phase13-host", "MATCH_START", { seed, sequence }))).toBe("ROOM_START_SNAPSHOT_REQUIRED");

      sql.exec("UPDATE players SET connected=0,ready=0 WHERE player_id=?", "phase13-guest");
      const ownerLeave = await send("phase13-host", "LEAVE", {});
      expect(ownerLeave.some(message => message.messageType === "ACK")).toBe(true);
      expect(meta("roomOwnerId")).toBe("phase13-third");
      expect(meta("levelPublisher")).toBe("phase13-third");
      expect(Number(meta("levelPublisherTerm"))).toBe(2);
      expect(meta("levelPublisherReadyTerm")).toBeUndefined();
      expect(Number(sql.exec("SELECT ready FROM players WHERE player_id = 'phase13-third'").toArray()[0].ready)).toBe(0);

      sql.exec("UPDATE players SET connected=1 WHERE player_id=?", "phase13-guest");
      await send("phase13-guest", "LEAVE", {});
      expect(meta("roomOwnerId")).toBe("phase13-third");
      await send("phase13-third", "LEAVE", {});
      expect(meta("roomOwnerId")).toBe("phase13-fourth");
      await send("phase13-fourth", "LEAVE", {});
      expect(meta("roomClosed")).toBe("1");
      expect(meta("roomLifecycleState")).toBe("CLOSED");
      expect(memberCount()).toBe(0);
      expect(errorOf(await send("phase13-pending", "JOIN_ROOM", {}))).toBe("ROOM_CLOSED");
    });
  });


  it("atomically resets every READY proof when the room owner loses its WebSocket", async () => {
    const ownerId = "phase13-network-owner";
    const successorId = "phase13-a-successor";
    const observerId = "phase13-z-observer";
    const seed = 24681357;
    const roomId = env.MATCH_ROOM.idFromName("phase13-owner-network-disconnect-readiness-reset");
    const stub = env.MATCH_ROOM.get(roomId);
    const successorMessages = [];
    const observerMessages = [];
    const successorHero = JSON.stringify({
      hp: 10, ht: 10, pos: 0, shielding: 0,
      combatBundle: "phase13-successor-native-combat",
      inventoryBundle: "phase13-successor-native-inventory",
      buffCount: 0
    });
    const ownerSocket = {
      deserializeAttachment: () => ({ playerId: ownerId, sessionToken: ownerId + "-token" })
    };
    const successorSocket = {
      send: value => successorMessages.push(JSON.parse(String(value))),
      deserializeAttachment: () => ({ playerId: successorId, sessionToken: successorId + "-token" })
    };
    const observerSocket = {
      send: value => observerMessages.push(JSON.parse(String(value))),
      deserializeAttachment: () => ({ playerId: observerId, sessionToken: observerId + "-token" })
    };

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.gameMode = "COOP_DUNGEON";
      instance.gameStatus = "LOBBY";
      instance.currentDepth = 1;
      instance.currentSequence = 0;
      instance.matchSeed = seed;
      instance.state.getWebSockets = () => [successorSocket, observerSocket];

      const nativeLevel = {
        schemaVersion: 1, depth: 1, width: 8, height: 8, branch: 0,
        entrancePos: 0, exitPos: 63, seed, locked: false, feeling: "NONE",
        levelClass: "com.shatteredpixel.shatteredpixeldungeon.levels.RegularLevel",
        heroStateJson: successorHero, nativeLevelMetadataBundle: "phase13-network-native-level",
        tiles: Array.from({ length: 64 }, (_, pos) => ({
          pos, terrain: 1, passable: true, solid: false, pit: false,
          losBlocking: false, flammable: false, secret: false, avoid: false,
          water: false, discoverable: false, openSpace: false
        })),
        transitions: [], heaps: [], traps: [], blobs: [], plants: [], mobs: [],
        visitedPositions: [], mappedPositions: []
      };
      sql.exec(
        "UPDATE levels SET width=8,height=8,entrance_pos=0,exit_pos=63,seed=? WHERE depth=?",
        seed, instance.currentDepth
      );
      sql.exec("DELETE FROM level_tiles WHERE depth=?", instance.currentDepth);
      sql.exec("DELETE FROM mobs WHERE depth=?", instance.currentDepth);
      for (let pos = 0; pos < 64; pos++) {
        sql.exec(
          "INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)",
          instance.currentDepth, pos, 1, 1, 0, 0, 0
        );
      }

      for (const [playerId, joinedAt] of [[ownerId, 1], [successorId, 2], [observerId, 3]]) {
        sql.exec(
          "INSERT INTO players (player_id,session_token,class_name,pos,hp,ht,state,connected,ready) VALUES (?,?,?,?,?,?,?,?,?)",
          playerId, playerId + "-token", "WARRIOR", 0, 10, 10, "ALIVE", 1, 1
        );
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "roomMember:" + playerId, JSON.stringify({ joinedAt, role: playerId === ownerId ? "OWNER" : "PLAYER" })
        );
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "roomReady:" + playerId, JSON.stringify({ ready: true, seed, sequence: 0 })
        );
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "heroState:" + playerId, successorHero
        );
      }

      for (const [key, value] of [
        ["roomLifecycleVersion", "1"],
        ["roomCreated", "1"],
        ["roomClosed", "0"],
        ["roomLifecycleState", "LOBBY"],
        ["roomOwnerId", ownerId],
        ["roomCapacity", "4"],
        ["gameMode", "COOP_DUNGEON"],
        ["levelPublisher", ownerId],
        ["levelPublisherTerm", "4"],
        ["levelPublisherReadyTerm", "4"],
        ["seed", String(seed)],
        ["depth", "1"],
        ["levelSnapshot:1", JSON.stringify(nativeLevel)]
      ]) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      await instance.webSocketClose(ownerSocket, 1006, "network connection lost", false);

      expect(sql.exec("SELECT connected,ready FROM players WHERE player_id=?", ownerId).toArray()[0])
        .toMatchObject({ connected: 0, ready: 0 });
      expect(sql.exec("SELECT value FROM room_meta WHERE key='roomOwnerId'").toArray()[0].value).toBe(successorId);
      expect(sql.exec("SELECT value FROM room_meta WHERE key='levelPublisher'").toArray()[0].value).toBe(successorId);
      expect(sql.exec("SELECT value FROM room_meta WHERE key='levelPublisherTerm'").toArray()[0].value).toBe("5");
      expect(sql.exec("SELECT value FROM room_meta WHERE key='levelPublisherReadyTerm'").toArray()[0].value).toBe("5");

      for (const playerId of [ownerId, successorId, observerId]) {
        const row = sql.exec("SELECT ready FROM players WHERE player_id=?", playerId).toArray()[0];
        expect(row.ready).toBe(0);
        const readiness = JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key=?", "roomReady:" + playerId).toArray()[0].value);
        expect(readiness).toEqual({ ready: false, seed, sequence: 0 });
      }

      const ownerHandoff = successorMessages.find(message =>
        message.messageType === "ROOM_STATE" && JSON.parse(message.payloadJson).reason === "ROOM_OWNER_HANDOFF"
      );
      expect(ownerHandoff).toBeTruthy();
      expect(JSON.parse(ownerHandoff.payloadJson)).toMatchObject({
        ownerId: successorId, memberCount: 3, allReady: false, roomStatus: "LOBBY"
      });
      expect(JSON.parse(ownerHandoff.payloadJson).members).toEqual(expect.arrayContaining([
        expect.objectContaining({ playerId: ownerId, connected: false, ready: false }),
        expect.objectContaining({ playerId: successorId, connected: true, ready: false }),
        expect.objectContaining({ playerId: observerId, connected: true, ready: false })
      ]));
      expect(observerMessages.some(message =>
        message.messageType === "ROOM_STATE" && JSON.parse(message.payloadJson).reason === "ROOM_OWNER_HANDOFF"
      )).toBe(true);
    });
  });

  it("persists Co-op Ankh revival eligibility and exactly one terminal match event across eviction", async () => {
    const firstPlayer = "phase17b-do-dead-ankh";
    const secondPlayer = "phase17b-do-spectator";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName("phase17b-do-life-state-end-persistence"));

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      instance.gameMode = "COOP_DUNGEON";
      instance.gameStatus = "PLAYING";
      instance.currentSequence = 0;
      instance.currentDepth = 1;

      const meta = [
        ["gameMode", "COOP_DUNGEON"],
        ["gameStatus", "PLAYING"],
        ["roomLifecycleVersion", "1"],
        ["roomCreated", "1"],
        ["roomLifecycleState", "PLAYING"],
        ["roomOwnerId", firstPlayer],
        ["roomCapacity", "4"],
        ["depth", "1"],
        ["currentSequence", "0"],
        ["roomMember:" + firstPlayer, JSON.stringify({ joinedAt: 1, role: "PLAYER" })],
        ["roomMember:" + secondPlayer, JSON.stringify({ joinedAt: 2, role: "PLAYER" })],
        ["heroState:" + firstPlayer, JSON.stringify({
          hp: 0, ht: 20, pos: 9, ankhCount: 1, blessedAnkhCount: 0
        })],
        ["heroState:" + secondPlayer, JSON.stringify({
          hp: 0, ht: 20, pos: 10, ankhCount: 0, blessedAnkhCount: 0
        })]
      ];
      for (const [key, value] of meta) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }
      for (const [playerId, stateName] of [
        [firstPlayer, "DEAD"],
        [secondPlayer, "SPECTATOR"]
      ]) {
        sql.exec(
          "INSERT INTO players (player_id,session_token,class_name,pos,hp,ht,state,connected) VALUES (?,?,?,?,?,?,?,?)",
          playerId, playerId + "-token", "WARRIOR", 9, 0, 20, stateName, 1
        );
      }

      expect(instance.checkMatchEndCondition()).toBeNull();
      expect(instance.gameStatus).toBe("PLAYING");
      expect(sql.exec("SELECT event_type FROM events WHERE event_type = 'MATCH_END'").toArray()).toHaveLength(0);

      // The native WndResurrect choice has been resolved without revival; the saved Ankh
      // is now consumed, so the last pending DEAD state becomes terminal SPECTATOR.
      sql.exec("UPDATE players SET state = 'SPECTATOR' WHERE player_id = ?", firstPlayer);
      sql.exec(
        "UPDATE room_meta SET value = ? WHERE key = ?",
        JSON.stringify({ hp: 0, ht: 20, pos: 9, ankhCount: 0, blessedAnkhCount: 0 }),
        "heroState:" + firstPlayer
      );

      const end = instance.checkMatchEndCondition();
      expect(end?.messageType).toBe("EVENT_BATCH");
      expect(JSON.parse(end.payloadJson)[0]).toMatchObject({
        eventType: "MATCH_END",
        action: { reason: "ALL_PLAYERS_ELIMINATED" }
      });
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value).toBe("ENDED");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "gameStatus").toArray()[0].value).toBe("ENDED");
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
      expect(instance.checkMatchEndCondition()).toBeNull();
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(instance.gameMode).toBe("COOP_DUNGEON");
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT state FROM players WHERE player_id = ?", firstPlayer).toArray()[0].state).toBe("SPECTATOR");
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + firstPlayer).toArray()[0].value))
        .toMatchObject({ hp: 0, ankhCount: 0, blessedAnkhCount: 0 });
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value).toBe("ENDED");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "gameStatus").toArray()[0].value).toBe("ENDED");
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
      expect(instance.checkMatchEndCondition()).toBeNull();
    });
  });

  it("persists exactly one Deathmatch score result and MATCH_END across real Durable Object SQLite eviction", async () => {
    const roomName = "phase18b-deathmatch-score-result-restart";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const players = [
      { id: "phase18b-dm-score-a", kills: 10, deaths: 1, score: 10 },
      { id: "phase18b-dm-score-b", kills: 10, deaths: 2, score: 10 },
      { id: "phase18b-dm-score-c", kills: 8, deaths: 3, score: 8 }
    ];

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM players");
      sql.exec("DELETE FROM events");
      sql.exec("DELETE FROM processed_actions");
      sql.exec("DELETE FROM room_meta WHERE key IN ('matchResult','currentSequence','gameStatus','gameMode','roomLifecycleVersion','roomCreated')");
      instance.gameMode = "DEATHMATCH";
      instance.gameStatus = "PLAYING";
      instance.currentSequence = 0;
      instance.currentDepth = 1;

      for (const player of players) {
        sql.exec(
          "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,kills,deaths,score) VALUES (?,?,?,?,?,?,?,?,?,?)",
          player.id, player.id + "-token", 10, 20, 20, "ALIVE", 1,
          player.kills, player.deaths, player.score
        );
      }
      for (const [key,value] of [
        ["gameMode", "DEATHMATCH"], ["gameStatus", "PLAYING"],
        ["currentSequence", "0"], ["depth", "1"]
      ]) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      const end = instance.checkMatchEndCondition();
      expect(end?.messageType).toBe("EVENT_BATCH");
      const event = JSON.parse(end.payloadJson)[0];
      expect(event).toMatchObject({
        sequence: 1,
        eventType: "MATCH_END",
        action: {
          gameMode: "DEATHMATCH",
          reason: "KILL_LIMIT_REACHED",
          winnerId: players[0].id,
          draw: false,
          scoreLimit: 10,
          tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC"
        }
      });
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
      expect(JSON.parse(sql.exec("SELECT value FROM room_meta WHERE key = ?", "matchResult").toArray()[0].value))
        .toMatchObject({ gameMode: "DEATHMATCH", winnerId: players[0].id, reason: "KILL_LIMIT_REACHED" });

      // A same-tick second terminal evaluation cannot append a second result or sequence.
      expect(instance.checkMatchEndCondition()).toBeNull();
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
      expect(instance.currentSequence).toBe(1);
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(instance.gameMode).toBe("DEATHMATCH");
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
      const persisted = JSON.parse(sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "matchResult"
      ).toArray()[0].value);
      expect(persisted).toMatchObject({
        gameMode: "DEATHMATCH", winnerId: players[0].id,
        reason: "KILL_LIMIT_REACHED", scoreLimit: 10
      });
      expect(instance.checkMatchEndCondition()).toBeNull();
      expect(sql.exec("SELECT COUNT(*) AS count FROM events WHERE event_type = 'MATCH_END'").toArray()[0].count)
        .toBe(1);
    });
  });

  it("persists a one-use Deathmatch respawn grant across real Durable Object eviction and atomic rollback", async () => {
    const roomName = "phase18b-deathmatch-respawn-grant-restart";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const victimId = "phase18b-respawn-victim";
    const killerId = "phase18b-respawn-killer";
    let respawnId = null;

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM players");
      sql.exec("DELETE FROM events");
      sql.exec("DELETE FROM processed_actions");
      sql.exec("DELETE FROM room_meta WHERE key IN ('matchResult','currentSequence','gameStatus','gameMode','roomLifecycleVersion','roomCreated','depth')");
      instance.gameMode = "DEATHMATCH";
      instance.gameStatus = "PLAYING";
      instance.currentSequence = 0;
      instance.currentDepth = 1;

      for (const [playerId, kills, deaths, score] of [
        [victimId, 0, 0, 0], [killerId, 0, 0, 0]
      ]) {
        sql.exec(
          "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,kills,deaths,score) VALUES (?,?,?,?,?,?,?,?,?,?)",
          playerId, playerId + "-token", playerId === victimId ? 17 : 19,
          20, 20, "ALIVE", 1, kills, deaths, score
        );
      }
      for (const [key,value] of [
        ["gameMode", "DEATHMATCH"], ["gameStatus", "PLAYING"],
        ["currentSequence", "0"], ["depth", "1"]
      ]) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      let transition;
      state.storage.transactionSync(() => {
        transition = instance.recordCompetitiveDeath(victimId, "ALIVE", 20, 0, killerId);
        expect(transition).toMatchObject({ state: "RESPAWNING" });
        respawnId = transition.respawnId;
        sql.exec("UPDATE players SET hp = 0, state = 'RESPAWNING' WHERE player_id = ?", victimId);
        instance.currentSequence = 1;
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "currentSequence", "1"
        );
      });
      expect(respawnId).toEqual(expect.any(String));
      expect(instance.readPendingDeathmatchRespawn(victimId)).toBe(respawnId);
      expect(instance.readPendingDeathmatchRespawn(killerId)).toBeNull();
      expect(sql.exec("SELECT kills,deaths,score FROM players WHERE player_id = ?", killerId).toArray()[0])
        .toMatchObject({ kills: 1, deaths: 0, score: 1 });
      expect(sql.exec("SELECT kills,deaths,score FROM players WHERE player_id = ?", victimId).toArray()[0])
        .toMatchObject({ kills: 0, deaths: 1, score: 0 });

      // A failed enclosing action must restore the grant in actual SQLite, not just in memory.
      expect(() => state.storage.transactionSync(() => {
        expect(instance.consumePendingDeathmatchRespawn(victimId, respawnId)).toBe(true);
        throw new Error("force respawn action rollback");
      })).toThrow("force respawn action rollback");
      expect(instance.readPendingDeathmatchRespawn(victimId)).toBe(respawnId);
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      expect(instance.gameMode).toBe("DEATHMATCH");
      expect(instance.gameStatus).toBe("PLAYING");
      expect(instance.currentDepth).toBe(1);
      expect(instance.currentSequence).toBe(1);
      expect(instance.readPendingDeathmatchRespawn(victimId)).toBe(respawnId);
      expect(instance.readPendingDeathmatchRespawn(killerId)).toBeNull();

      let consumed = false;
      state.storage.transactionSync(() => {
        consumed = instance.consumePendingDeathmatchRespawn(victimId, respawnId);
      });
      expect(consumed).toBe(true);
      expect(instance.readPendingDeathmatchRespawn(victimId)).toBeNull();
      expect(instance.consumePendingDeathmatchRespawn(victimId, respawnId)).toBe(false);
      expect(state.storage.sql.exec("SELECT COUNT(*) AS count FROM room_meta WHERE key = ?", "pendingRespawn:" + victimId).toArray()[0].count)
        .toBe(0);
      expect(state.storage.sql.exec("SELECT deaths FROM players WHERE player_id = ?", victimId).toArray()[0].deaths)
        .toBe(1);
      expect(state.storage.sql.exec("SELECT kills,score FROM players WHERE player_id = ?", killerId).toArray()[0])
        .toMatchObject({ kills: 1, score: 1 });
    });
  });

  it("enforces Deathmatch mode minimum, six-player capacity, room-state projection and persisted capacity integrity", async () => {
    const roomName = "phase18a-deathmatch-mode-capacity";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "roomLifecycleVersion", "1");
      const players = [
        "phase18a-dm-host",
        "phase18a-dm-member-2",
        "phase18a-dm-member-3",
        "phase18a-dm-member-4",
        "phase18a-dm-member-5",
        "phase18a-dm-member-6",
        "phase18a-dm-overflow"
      ];
      const clients = new Map();
      for (const playerId of players) {
        const sessionToken = playerId + "-token";
        sql.exec(
          "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,ready) VALUES (?,?,?,?,?,?,?,?)",
          playerId, sessionToken, 0, 10, 10, "ALIVE", 1, 0
        );
        const sent = [];
        clients.set(playerId, {
          sent,
          socket: {
            send: value => sent.push(String(value)),
            deserializeAttachment: () => ({ playerId, sessionToken })
          }
        });
      }
      let requestNumber = 0;
      const send = async (playerId, messageType, payload) => {
        const client = clients.get(playerId);
        const startAt = client.sent.length;
        await instance.webSocketMessage(client.socket, JSON.stringify({
          protocolVersion: "1.0.0",
          messageType,
          requestId: "phase18a-dm-" + (++requestNumber),
          senderId: "untrusted",
          payloadJson: JSON.stringify(payload || {})
        }));
        return client.sent.slice(startAt).map(value => JSON.parse(value));
      };
      const errorOf = messages => {
        const error = messages.find(message => message.messageType === "ERROR");
        return error?.payloadJson ? JSON.parse(error.payloadJson).error : null;
      };
      const memberCount = () => Number(sql.exec(
        "SELECT COUNT(*) AS count FROM room_meta WHERE substr(key,1,11)='roomMember:'"
      ).toArray()[0].count);

      const created = await send(players[0], "CREATE_ROOM", { gameMode: "DEATHMATCH" });
      expect(created.some(message => message.messageType === "ACK")).toBe(true);
      expect(errorOf(created)).toBe(null);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "gameMode").toArray()[0].value)
        .toBe("DEATHMATCH");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomCapacity").toArray()[0].value)
        .toBe("6");
      expect(instance.roomStatePayload("PHASE18A_TEST")).toMatchObject({
        gameMode: "DEATHMATCH",
        maxPlayers: 6
      });
      expect(memberCount()).toBe(1);

      expect(errorOf(await send(players[0], "MATCH_START", {
        seed: instance.matchSeed,
        sequence: instance.currentSequence
      }))).toBe("ROOM_NOT_ENOUGH_PLAYERS");

      for (const playerId of players.slice(1, 6)) {
        const joined = await send(playerId, "JOIN_ROOM", {});
        expect(errorOf(joined)).toBe(null);
        expect(joined.some(message => message.messageType === "ACK")).toBe(true);
      }
      expect(memberCount()).toBe(6);

      expect(errorOf(await send(players[6], "JOIN_ROOM", {}))).toBe("ROOM_FULL");
      expect(memberCount()).toBe(6);

      sql.exec("UPDATE room_meta SET value = ? WHERE key = ?", "4", "roomCapacity");
      expect(errorOf(await send(players[6], "JOIN_ROOM", {}))).toBe("ROOM_CAPACITY_INVALID");
      expect(memberCount()).toBe(6);
    });
  });

  it("creates versioned Survival rooms and keeps legacy rooms fail-closed with safe exit", async () => {
    const roomName = "phase19b-survival-versioned-admission-and-legacy-exit";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      const ownerId = "phase19a-survival-owner";
      const guestId = "phase19a-survival-guest";
      const players = [ownerId, guestId];
      const clients = new Map();
      for (const playerId of players) {
        const sessionToken = playerId + "-token";
        sql.exec(
          "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,ready) VALUES (?,?,?,?,?,?,?,?)",
          playerId, sessionToken, 9, 10, 10, "ALIVE", 1, 0
        );
        const sent = [];
        clients.set(playerId, {
          sent,
          socket: {
            send: value => sent.push(String(value)),
            close: () => {},
            deserializeAttachment: () => ({ playerId, sessionToken })
          }
        });
      }
      sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "roomLifecycleVersion", "1"
      );
      let requestNumber = 0;
      const send = async (playerId, messageType, payload = {}) => {
        const client = clients.get(playerId);
        const startAt = client.sent.length;
        await instance.webSocketMessage(client.socket, JSON.stringify({
          protocolVersion: "1.0.0",
          messageType,
          requestId: "phase19a-survival-" + (++requestNumber),
          senderId: "untrusted",
          payloadJson: JSON.stringify(payload)
        }));
        return client.sent.slice(startAt).map(value => JSON.parse(value));
      };
      const errorOf = messages => {
        const error = messages.find(message => message.messageType === "ERROR");
        return error?.payloadJson ? JSON.parse(error.payloadJson).error : null;
      };
      const putMeta = (key, value) => sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        key, value
      );
      const memberCount = () => Number(sql.exec(
        "SELECT COUNT(*) AS count FROM room_meta WHERE substr(key,1,11)='roomMember:'"
      ).toArray()[0].count);

      const originalGameMode = sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "gameMode"
      ).toArray()[0]?.value ?? null;
      const createResult = await send(ownerId, "CREATE_ROOM", { gameMode: "SURVIVAL" });
      expect(errorOf(createResult)).toBe(null);
      expect(createResult.some(message => message.messageType === "ACK"
        && JSON.parse(message.payloadJson).operation === "CREATE_ROOM")).toBe(true);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomCreated").toArray()[0]?.value)
        .toBe("1");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "survivalRulesVersion").toArray()[0]?.value)
        .toBe("1");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "gameMode").toArray()[0]?.value)
        .toBe("SURVIVAL");
      expect(memberCount()).toBe(1);

      // Rebuild the same room as a legacy descriptor-only record, intentionally without version 1.
      sql.exec("DELETE FROM room_meta WHERE key <> ?", "roomLifecycleVersion");
      instance.gameMode = "COOP_DUNGEON";
      instance.gameStatus = "LOBBY";
      sql.exec("UPDATE players SET ready = 0, connected = 1, state = 'ALIVE', hp = 10, ht = 10, kills = 0, deaths = 0, score = 0");
      // Simulate a persisted room created by the old descriptor-only Survival implementation.
      putMeta("roomCreated", "1");
      putMeta("roomLifecycleState", "LOBBY");
      putMeta("roomOwnerId", ownerId);
      putMeta("roomCapacity", "4");
      putMeta("gameMode", "SURVIVAL");
      putMeta("roomMember:" + ownerId, JSON.stringify({ joinedAt: 1, role: "OWNER" }));
      putMeta("roomReady:" + ownerId, JSON.stringify({ ready: false, seed: instance.matchSeed, sequence: 0 }));
      instance.gameMode = "SURVIVAL";
      instance.gameStatus = "LOBBY";

      expect(errorOf(await send(guestId, "JOIN_ROOM"))).toBe("UNSUPPORTED_GAME_MODE");
      expect(errorOf(await send(ownerId, "MATCH_START", {
        operation: "START", seed: instance.matchSeed, sequence: instance.currentSequence
      }))).toBe("UNSUPPORTED_GAME_MODE");

      for (const messageType of ["ACTION", "LEVEL_DATA", "LEVEL_READY", "READY", "RESYNC", "RECONNECT", "CHAT"]) {
        const blocked = await send(ownerId, messageType, { action: "MOVE", from: 9, to: 10 });
        expect(errorOf(blocked), messageType + " must not mutate or disclose an unsupported Survival room")
          .toBe("UNSUPPORTED_GAME_MODE");
      }
      expect(memberCount()).toBe(1);
      expect(sql.exec("SELECT state,connected FROM players WHERE player_id = ?", ownerId).toArray()[0])
        .toMatchObject({ state: "ALIVE", connected: 1 });
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value)
        .toBe("LOBBY");

      const pong = await send(ownerId, "PING");
      expect(errorOf(pong)).toBe(null);
      expect(pong.some(message => message.messageType === "PING"
        && JSON.parse(message.payloadJson).pong === true)).toBe(true);

      const left = await send(ownerId, "LEAVE");
      expect(errorOf(left)).toBe(null);
      expect(left.some(message => message.messageType === "ACK")).toBe(true);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomClosed").toArray()[0].value)
        .toBe("1");
      expect(sql.exec("SELECT state,connected FROM players WHERE player_id = ?", ownerId).toArray()[0])
        .toMatchObject({ state: "LEFT", connected: 0 });
      expect(memberCount()).toBe(0);
    });
  });


  it("persists one Survival elimination result from the frozen roster and recovers it after real Durable Object eviction", async () => {
    const roomName = "phase19b-survival-elimination-result-recovery";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const players = [
      { id: "phase19b-survival-p1", kills: 3, deaths: 1, score: 3, state: "SPECTATOR", connected: 1 },
      { id: "phase19b-survival-p2", kills: 5, deaths: 2, score: 5, state: "LEFT", connected: 0 },
      { id: "phase19b-survival-p3", kills: 5, deaths: 1, score: 5, state: "ALIVE", connected: 0 }
    ];

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM players");
      sql.exec("DELETE FROM events");
      sql.exec("DELETE FROM processed_actions");
      sql.exec("DELETE FROM room_meta WHERE key LIKE 'survivalParticipant:%' OR key IN ('matchResult','currentSequence','gameStatus','gameMode','roomLifecycleVersion','roomCreated','roomLifecycleState','roomOwnerId','levelPublisher','levelPublisherTerm','levelPublisherReadyTerm','survivalRulesVersion','survivalMaxDepth')");
      instance.gameMode = "SURVIVAL";
      instance.gameStatus = "PLAYING";
      instance.currentSequence = 0;
      instance.currentDepth = 1;

      for (const player of players) {
        sql.exec(
          "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,kills,deaths,score) VALUES (?,?,?,?,?,?,?,?,?,?)",
          player.id, player.id + "-token", 10, player.state === "ALIVE" ? 20 : 0, 20,
          player.state, player.connected, player.kills, player.deaths, player.score
        );
      }
      for (const [key,value] of [
        ["gameMode", "SURVIVAL"], ["gameStatus", "PLAYING"],
        ["currentSequence", "0"], ["depth", "1"], ["seed", String(instance.matchSeed)],
        ["roomLifecycleVersion", "1"], ["roomCreated", "1"], ["roomLifecycleState", "PLAYING"],
        ["roomOwnerId", players[0].id], ["levelPublisher", players[2].id],
        ["levelPublisherTerm", "2"], ["levelPublisherReadyTerm", "2"],
        ["survivalRulesVersion", "1"], ["survivalMaxDepth", "1"],
        ...players.map(player => ["survivalParticipant:" + player.id, "1"])
      ]) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      // A disconnected but still ALIVE participant is not eliminated and must keep the run open.
      expect(instance.checkMatchEndCondition()).toBeNull();
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "matchResult").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT event_type FROM events WHERE event_type = 'MATCH_END'").toArray()).toHaveLength(0);

      state.storage.transactionSync(() => {
        sql.exec("UPDATE players SET hp = 0, state = 'SPECTATOR' WHERE player_id = ?", players[2].id);
        const result = instance.checkMatchEndCondition();
        expect(result?.messageType).toBe("EVENT_BATCH");
        expect(JSON.parse(result.payloadJson)[0]).toMatchObject({
          sequence: 1,
          eventType: "MATCH_END",
          action: {
            gameMode: "SURVIVAL",
            reason: "ALL_PLAYERS_ELIMINATED",
            winnerId: players[2].id,
            draw: false,
            scoreLimit: null,
            maxDepth: 1,
            totalMobsDefeated: 13,
            tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC"
          }
        });
      });

      const result = JSON.parse(sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "matchResult"
      ).toArray()[0].value);
      expect(result.scores.map(row => row.playerId)).toEqual([
        players[2].id, players[1].id, players[0].id
      ]);
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleState").toArray()[0].value)
        .toBe("ENDED");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "gameStatus").toArray()[0].value)
        .toBe("ENDED");
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisher").toArray()).toHaveLength(0);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelPublisherTerm").toArray()[0].value)
        .toBe("3");
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
      expect(instance.checkMatchEndCondition()).toBeNull();
      expect(sql.exec("SELECT COUNT(*) AS count FROM events WHERE event_type = 'MATCH_END'").toArray()[0].count)
        .toBe(1);
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      expect(instance.gameMode).toBe("SURVIVAL");
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      expect(sql.exec("SELECT value FROM room_meta WHERE key = ?", "survivalRulesVersion").toArray()[0].value)
        .toBe("1");
      expect(sql.exec("SELECT COUNT(*) AS count FROM room_meta WHERE substr(key,1,20) = ?", "survivalParticipant:").toArray()[0].count)
        .toBe(3);
      const persisted = JSON.parse(sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "matchResult"
      ).toArray()[0].value);
      expect(persisted).toMatchObject({
        gameMode: "SURVIVAL",
        reason: "ALL_PLAYERS_ELIMINATED",
        winnerId: players[2].id,
        maxDepth: 1,
        totalMobsDefeated: 13
      });
      expect(sql.exec("SELECT sequence,event_type FROM events WHERE event_type = 'MATCH_END'").toArray())
        .toEqual([{ sequence: 1, event_type: "MATCH_END" }]);
      expect(instance.checkMatchEndCondition()).toBeNull();
      expect(sql.exec("SELECT COUNT(*) AS count FROM events WHERE event_type = 'MATCH_END'").toArray()[0].count)
        .toBe(1);
    });
  });

  it("commits the Survival floor-100 victory result once with surviving players and recovers it", async () => {
    const roomName = "phase19b-survival-depth-limit-result-recovery";
    const stub = env.MATCH_ROOM.get(env.MATCH_ROOM.idFromName(roomName));
    const players = [
      { id: "phase19b-survival-depth-a", kills: 11, deaths: 2, score: 11 },
      { id: "phase19b-survival-depth-b", kills: 11, deaths: 1, score: 11 },
      { id: "phase19b-survival-depth-c", kills: 4, deaths: 0, score: 4 }
    ];

    await runInDurableObject(stub, async (instance, state) => {
      const sql = state.storage.sql;
      sql.exec("DELETE FROM players");
      sql.exec("DELETE FROM events");
      sql.exec("DELETE FROM processed_actions");
      sql.exec("DELETE FROM room_meta WHERE key LIKE 'survivalParticipant:%' OR key IN ('matchResult','currentSequence','gameStatus','gameMode','roomLifecycleVersion','roomCreated','roomLifecycleState','survivalRulesVersion','survivalMaxDepth')");
      instance.gameMode = "SURVIVAL";
      instance.gameStatus = "PLAYING";
      instance.currentSequence = 0;
      instance.currentDepth = 1;

      for (const player of players) {
        sql.exec(
          "INSERT INTO players (player_id,session_token,pos,hp,ht,state,connected,kills,deaths,score) VALUES (?,?,?,?,?,?,?,?,?,?)",
          player.id, player.id + "-token", 10, 20, 20, "ALIVE", 1,
          player.kills, player.deaths, player.score
        );
      }
      for (const [key,value] of [
        ["gameMode", "SURVIVAL"], ["gameStatus", "PLAYING"],
        ["currentSequence", "0"], ["depth", "1"], ["seed", String(instance.matchSeed)],
        ["roomLifecycleVersion", "1"], ["roomCreated", "1"], ["roomLifecycleState", "PLAYING"],
        ["survivalRulesVersion", "1"], ["survivalMaxDepth", "100"],
        ...players.map(player => ["survivalParticipant:" + player.id, "1"])
      ]) {
        sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          key, value
        );
      }

      const end = state.storage.transactionSync(() => instance.checkMatchEndCondition(true));
      expect(end?.messageType).toBe("EVENT_BATCH");
      expect(JSON.parse(end.payloadJson)[0]).toMatchObject({
        sequence: 1,
        eventType: "MATCH_END",
        action: {
          gameMode: "SURVIVAL",
          reason: "DEPTH_LIMIT_REACHED",
          winnerId: players[1].id,
          maxDepth: 100,
          totalMobsDefeated: 26,
          tieBreak: "SCORE_DESC_KILLS_DESC_DEATHS_ASC_PLAYER_ID_ASC"
        }
      });
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      expect(instance.checkMatchEndCondition(true)).toBeNull();
      expect(sql.exec("SELECT COUNT(*) AS count FROM events WHERE event_type = 'MATCH_END'").toArray()[0].count)
        .toBe(1);
    });

    await evictDurableObject(stub);
    await runInDurableObject(stub, async (instance, state) => {
      expect(instance.gameMode).toBe("SURVIVAL");
      expect(instance.gameStatus).toBe("ENDED");
      expect(instance.currentSequence).toBe(1);
      const persisted = JSON.parse(state.storage.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?", "matchResult"
      ).toArray()[0].value);
      expect(persisted).toMatchObject({
        gameMode: "SURVIVAL",
        reason: "DEPTH_LIMIT_REACHED",
        winnerId: players[1].id,
        maxDepth: 100,
        totalMobsDefeated: 26
      });
      expect(instance.checkMatchEndCondition(true)).toBeNull();
      expect(state.storage.sql.exec("SELECT COUNT(*) AS count FROM events WHERE event_type = 'MATCH_END'").toArray()[0].count)
        .toBe(1);
    });
  });
});
