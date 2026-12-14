var __defProp = Object.defineProperty;
var __name = (target, value) => __defProp(target, "name", { value, configurable: true });

// src/validators/entity-identity.ts
function assignStableEntityIds(mobs, previousMobs, createId = () => crypto.randomUUID()) {
  const previousByNativeId = /* @__PURE__ */ new Map();
  const previousByClassAndPosition = /* @__PURE__ */ new Map();
  for (const previous of previousMobs || []) {
    if (Number.isInteger(Number(previous?.mobId)) && typeof previous?.entityId === "string") {
      previousByNativeId.set(Number(previous.mobId), previous);
    }
    if (typeof previous?.name === "string" && Number.isInteger(Number(previous?.pos)) && typeof previous?.entityId === "string") {
      previousByClassAndPosition.set(`${String(previous.name)}:${Number(previous.pos)}`, previous);
    }
  }
  const assigned = /* @__PURE__ */ new Set();
  for (const mob of mobs || []) {
    const supplied = typeof mob?.entityId === "string" && mob.entityId.length >= 8 && mob.entityId.length <= 80 ? mob.entityId : "";
    const previousById = previousByNativeId.get(Number(mob?.mobId));
    const previousByPosition = previousByClassAndPosition.get(`${String(mob?.name)}:${Number(mob?.pos)}`);
    let entityId = supplied || (previousById && String(previousById.name) === String(mob?.name) ? String(previousById.entityId) : "") || (previousByPosition ? String(previousByPosition.entityId) : "");
    if (!entityId || assigned.has(entityId)) entityId = createId();
    while (!entityId || assigned.has(entityId)) entityId = createId();
    assigned.add(entityId);
    mob.entityId = entityId;
  }
  return mobs;
}
__name(assignStableEntityIds, "assignStableEntityIds");
function resolveServerMobIdByEntityId(levelSnapshot, entityId) {
  if (typeof entityId !== "string" || entityId.length < 8 || entityId.length > 80 || !levelSnapshot || !Array.isArray(levelSnapshot.mobs)) return null;
  const mob = levelSnapshot.mobs.find((candidate) => String(candidate?.entityId || "") === entityId);
  if (!mob || !Number.isInteger(Number(mob.mobId)) || Number(mob.mobId) < 0) return null;
  return Number(mob.mobId);
}
__name(resolveServerMobIdByEntityId, "resolveServerMobIdByEntityId");

// src/validators/inventory-claims.ts
function isValidStableMultiplayerId(value) {
  return typeof value === "string" && /^[A-Za-z0-9._:-]{8,80}$/.test(value);
}
__name(isValidStableMultiplayerId, "isValidStableMultiplayerId");
function isValidNativeFloorItemIdentitySet(heapsValue) {
  if (!Array.isArray(heapsValue) || heapsValue.length > 1e4) return false;
  const heapIds = /* @__PURE__ */ new Set(), itemIds = /* @__PURE__ */ new Set();
  let totalItems = 0;
  for (const heap of heapsValue) {
    if (!heap || typeof heap !== "object" || !isValidStableMultiplayerId(heap.heapId) || heapIds.has(heap.heapId) || !Array.isArray(heap.items) || heap.items.length > 512) return false;
    heapIds.add(heap.heapId);
    for (const item of heap.items) {
      if (!item || typeof item !== "object" || ++totalItems > 8192 || !isValidStableMultiplayerId(item.itemId) || itemIds.has(item.itemId) || typeof item.className !== "string" || item.className.length < 1 || item.className.length > 256 || !Number.isInteger(item.quantity) || item.quantity < 1 || item.quantity > 1e5 || !Number.isInteger(item.level) || item.level < -100 || item.level > 1e4 || typeof item.cursed !== "boolean" || typeof item.cursedKnown !== "boolean" || typeof item.stackable !== "boolean" || typeof item.serializedBundle !== "string" || item.serializedBundle.length < 1 || item.serializedBundle.length > 2e5 || !item.serializedBundle.includes(item.itemId)) return false;
      itemIds.add(item.itemId);
    }
  }
  return true;
}
__name(isValidNativeFloorItemIdentitySet, "isValidNativeFloorItemIdentitySet");
function nativeLootClaimScopeKey(depthValue, branchValue, heapIdValue, itemIdValue) {
  if (typeof depthValue !== "number" || !Number.isInteger(depthValue) || depthValue < 1 || depthValue > 100 || typeof branchValue !== "number" || !Number.isInteger(branchValue) || branchValue < 0 || branchValue > 32 || !isValidStableMultiplayerId(heapIdValue) || !isValidStableMultiplayerId(itemIdValue)) return null;
  return JSON.stringify([depthValue, branchValue, heapIdValue, itemIdValue]);
}
__name(nativeLootClaimScopeKey, "nativeLootClaimScopeKey");
function isNativeLootClaimSchemaCurrent(columnsValue) {
  if (!Array.isArray(columnsValue)) return false;
  const columns = columnsValue.filter((value) => value && typeof value === "object");
  const branch = columns.find((column) => String(column.name) === "branch");
  if (!branch || Number(branch.notnull) !== 1 || String(branch.dflt_value).replace(/['"]/g, "") !== "0") return false;
  const primaryKey = columns.filter((column) => Number(column.pk) > 0).sort((a, b) => Number(a.pk) - Number(b.pk)).map((column) => String(column.name));
  return JSON.stringify(primaryKey) === JSON.stringify(["depth", "branch", "heap_id", "item_id"]);
}
__name(isNativeLootClaimSchemaCurrent, "isNativeLootClaimSchemaCurrent");
function reserveNativeLootClaim(storage, sql, depthValue, branchValue, heapIdValue, itemIdValue, playerIdValue, requestIdValue) {
  const scope = nativeLootClaimScopeKey(depthValue, branchValue, heapIdValue, itemIdValue);
  const playerId = typeof playerIdValue === "string" ? playerIdValue : "";
  const requestId = typeof requestIdValue === "string" ? requestIdValue : "";
  if (scope == null || isNativeLootClaimConflict(null, playerId, requestId)) return false;
  const depth = depthValue, branch = branchValue;
  const heapId = heapIdValue, itemId = itemIdValue;
  return storage.transactionSync(() => {
    sql.exec(
      "INSERT OR IGNORE INTO claimed_item_instances (depth,branch,heap_id,item_id,claimed_by,request_id) VALUES (?,?,?,?,?,?)",
      depth,
      branch,
      heapId,
      itemId,
      playerId,
      requestId
    );
    const rows = sql.exec(
      "SELECT claimed_by,request_id FROM claimed_item_instances WHERE depth = ? AND branch = ? AND heap_id = ? AND item_id = ?",
      depth,
      branch,
      heapId,
      itemId
    ).toArray();
    return rows.length === 1 && !isNativeLootClaimConflict(rows[0], playerId, requestId);
  });
}
__name(reserveNativeLootClaim, "reserveNativeLootClaim");
function isNativeLootClaimConflict(claimValue, playerIdValue, requestIdValue) {
  const playerId = typeof playerIdValue === "string" ? playerIdValue : "";
  const requestId = typeof requestIdValue === "string" ? requestIdValue : "";
  if (!playerId || playerId.length > 80 || !/^[A-Za-z0-9._:-]+$/.test(playerId) || !requestId || requestId.length > 128 || !/^[A-Za-z0-9._:-]+$/.test(requestId)) return true;
  if (claimValue == null) return false;
  if (typeof claimValue !== "object") return true;
  const claim = claimValue;
  return String(claim.claimed_by || "") !== playerId || String(claim.request_id || "") !== requestId;
}
__name(isNativeLootClaimConflict, "isNativeLootClaimConflict");
function requiresNativeMutationSnapshot(actionValue) {
  return [
    "UNLOCK",
    "MINE",
    "OPEN_CHEST",
    "PICKUP",
    "DROP",
    "EQUIP",
    "UNEQUIP",
    "BUY",
    "BUYBACK",
    "SELL",
    "USE_ITEM",
    "THROW",
    "ALCHEMY",
    "USE_ABILITY"
  ].includes(String(actionValue || ""));
}
__name(requiresNativeMutationSnapshot, "requiresNativeMutationSnapshot");
function isNativeMutationLockForRequest(lockValue, playerIdValue, requestIdValue, actionValue) {
  let lock = lockValue;
  if (typeof lockValue === "string") {
    try {
      lock = JSON.parse(lockValue);
    } catch (_) {
      return false;
    }
  }
  return !!lock && typeof lock === "object" && !Array.isArray(lock) && String(lock.playerId || "") === String(playerIdValue || "") && String(lock.requestId || "") === String(requestIdValue || "") && String(lock.actionType || "") === String(actionValue || "") && requiresNativeMutationSnapshot(lock.actionType) && Number.isInteger(lock.depth) && Number(lock.depth) >= 1 && Number(lock.depth) <= 100 && Number.isFinite(Number(lock.createdAt)) && Number(lock.createdAt) > 0;
}
__name(isNativeMutationLockForRequest, "isNativeMutationLockForRequest");
function classifyNativeMutationLock(lockValue, playerIdValue, requestIdValue, actionValue, nowValue = Date.now(), staleAfterValue = 3e4) {
  if (lockValue == null || lockValue === "") return "FREE";
  let lock = lockValue;
  if (typeof lockValue === "string") {
    try {
      lock = JSON.parse(lockValue);
    } catch (_) {
      return "STALE";
    }
  }
  if (!lock || typeof lock !== "object" || Array.isArray(lock)) return "STALE";
  const playerId = String(playerIdValue || ""), requestId = String(requestIdValue || "");
  const action = String(actionValue || ""), now = Number(nowValue), staleAfter = Number(staleAfterValue);
  const createdAt = Number(lock.createdAt);
  if (!playerId || !requestId || requestId.length > 128 || !/^[A-Za-z0-9._:-]+$/.test(requestId) || !requiresNativeMutationSnapshot(lock.actionType) || String(lock.playerId || "") !== playerId || !Number.isInteger(lock.depth) || lock.depth < 1 || lock.depth > 100 || !Number.isFinite(createdAt) || createdAt <= 0 || !Number.isFinite(now) || now < createdAt || !Number.isFinite(staleAfter) || staleAfter < 1e3 || staleAfter > 3e5 || now - createdAt > staleAfter) return "STALE";
  return String(lock.requestId || "") === requestId && String(lock.actionType) === action ? "OWNED" : "PENDING";
}
__name(classifyNativeMutationLock, "classifyNativeMutationLock");
var NATIVE_MULTIPLAYER_BAG_CLASSES = /* @__PURE__ */ new Set([
  "com.shatteredpixel.shatteredpixeldungeon.items.bags.ScrollHolder",
  "com.shatteredpixel.shatteredpixeldungeon.items.bags.PotionBandolier",
  "com.shatteredpixel.shatteredpixeldungeon.items.bags.VelvetPouch",
  "com.shatteredpixel.shatteredpixeldungeon.items.bags.MagicalHolster"
]);
function nativeBagCanHoldItemClass(bagClassValue, itemClassValue) {
  const bagClass = String(bagClassValue || ""), itemClass = String(itemClassValue || "");
  if (bagClass.endsWith(".ScrollHolder")) {
    return itemClass.includes(".items.scrolls.") || itemClass.includes(".items.spells.") || itemClass.endsWith(".ArcaneResin") || itemClass.endsWith(".Stylus");
  }
  if (bagClass.endsWith(".PotionBandolier")) {
    return itemClass.includes(".items.potions.") || itemClass.endsWith(".LiquidMetal") || itemClass.endsWith(".Waterskin");
  }
  if (bagClass.endsWith(".VelvetPouch")) {
    return itemClass.includes(".plants.") && itemClass.endsWith("$Seed") || itemClass.endsWith(".Runestone") || itemClass.endsWith(".GooBlob") || itemClass.endsWith(".MetalShard");
  }
  if (bagClass.endsWith(".MagicalHolster")) {
    return itemClass.includes(".items.wands.") || itemClass.includes(".items.weapon.missiles.") || itemClass.includes(".items.bombs.");
  }
  return false;
}
__name(nativeBagCanHoldItemClass, "nativeBagCanHoldItemClass");
function isValidNativeInventoryBundleIndex(heroValue, rowsValue) {
  if (!heroValue || typeof heroValue !== "object" || !Array.isArray(rowsValue) || rowsValue.length > 1024) return false;
  const root = parseNativeBundleObject(heroValue.inventoryBundle);
  if (!root || !Array.isArray(root.inventory) || root.inventory.length > 1024) return false;
  const rows = rowsValue;
  const byId = /* @__PURE__ */ new Map();
  for (const row of rows) {
    const id = String(row?.itemId || "");
    if (!id || byId.has(id) || typeof row?.containerId !== "string" || row.containerId.length < 1 || row.containerId.length > 80) return false;
    byId.set(id, row);
  }
  const seen = /* @__PURE__ */ new Set();
  const visit = /* @__PURE__ */ __name((payload, containerId, depth, equippedSlot) => {
    if (depth > 8 || seen.size >= 1024) return false;
    const item = nativeEquipmentBundleItem(payload);
    const id = String(item?.multiplayer_item_id || ""), className = String(item?.__className || "");
    const row = byId.get(id);
    if (!item || !row || !id || seen.has(id) || className !== String(row.className) || String(row.containerId) !== containerId || row.equipped !== equippedSlot || !nativeEquipmentPayloadMatchesRow(item, row)) return false;
    const bagClass = className.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.bags.");
    if (bagClass) {
      if (item.inventory !== void 0 && !Array.isArray(item.inventory)) return false;
      const children = Array.isArray(item.inventory) ? item.inventory : [];
      if (children.length > 20) return false;
      seen.add(id);
      for (const child of children) if (!visit(child, id, depth + 1, false)) return false;
    } else {
      if (Array.isArray(item.inventory) && item.inventory.length > 0) return false;
      seen.add(id);
    }
    return true;
  }, "visit");
  for (const payload of root.inventory) if (!visit(payload, "BACKPACK", 0, false)) return false;
  const equipmentSlots = [
    ["weapon", "WEAPON"],
    ["armor", "ARMOR"],
    ["artifact", "ARTIFACT"],
    ["misc", "MISC"],
    ["ring", "RING"],
    ["second_wep", "SECOND_WEP"]
  ];
  for (const [field, containerId] of equipmentSlots) {
    if (root[field] != null && !visit(root[field], containerId, 0, true)) return false;
  }
  return seen.size === rows.length;
}
__name(isValidNativeInventoryBundleIndex, "isValidNativeInventoryBundleIndex");
function parseNativeInventoryIndex(heroValue) {
  if (!heroValue || typeof heroValue !== "object" || typeof heroValue.inventoryItemsJson !== "string" || heroValue.inventoryItemsJson.length < 2 || heroValue.inventoryItemsJson.length > 2e5) return null;
  try {
    const rows = JSON.parse(heroValue.inventoryItemsJson), ids = /* @__PURE__ */ new Set();
    if (!Array.isArray(rows) || rows.length > 1024) return null;
    for (const item of rows) {
      const id = String(item?.itemId || ""), cls = String(item?.className || "");
      if (id.length < 8 || id.length > 80 || ids.has(id) || cls.length < 1 || cls.length > 256 || !Number.isInteger(item?.quantity) || item.quantity < 1 || item.quantity > 1e5 || !Number.isInteger(item?.level) || item.level < -1e3 || item.level > 1e4 || typeof item?.stackable !== "boolean" || typeof item?.cursed !== "boolean" || typeof item?.cursedKnown !== "boolean" || typeof item?.equipped !== "boolean" || typeof item?.serializedBundle !== "string" || item.serializedBundle.length < 1 || item.serializedBundle.length > 2e5 || !item.serializedBundle.includes(id)) return null;
      ids.add(id);
    }
    if (Object.prototype.hasOwnProperty.call(heroValue, "nativeInventoryTreeVersion")) {
      if (heroValue.nativeInventoryTreeVersion !== 1 || rows.some((row) => !Object.prototype.hasOwnProperty.call(row, "containerId")) || !isValidNativeInventoryBundleIndex(heroValue, rows)) return null;
    } else if (rows.some((row) => Object.prototype.hasOwnProperty.call(row, "containerId"))) {
      return null;
    }
    return rows;
  } catch (_) {
    return null;
  }
}
__name(parseNativeInventoryIndex, "parseNativeInventoryIndex");
function parseNativeItemEconomyIndex(heroValue) {
  const inventory = parseNativeInventoryIndex(heroValue);
  if (!inventory || typeof heroValue?.nativeItemEconomyJson !== "string" || heroValue.nativeItemEconomyJson.length < 2 || heroValue.nativeItemEconomyJson.length > 2e5) return null;
  try {
    const rows = JSON.parse(heroValue.nativeItemEconomyJson);
    if (!Array.isArray(rows) || rows.length !== inventory.length || rows.length > 1024) return null;
    const inventoryById = new Map(inventory.map((row) => [String(row.itemId), row]));
    const ids = /* @__PURE__ */ new Set();
    for (const row of rows) {
      const id = String(row?.itemId || ""), cls = String(row?.className || "");
      const nativeValue = Number(row?.nativeValue), unitValue = Number(row?.nativeUnitValue);
      const item = inventoryById.get(id);
      if (!item || ids.has(id) || cls !== String(item.className) || row.quantity !== item.quantity || !Number.isInteger(nativeValue) || nativeValue < 0 || nativeValue > 1e7 || !Number.isInteger(unitValue) || unitValue < -1 || unitValue > 1e7 || typeof row.nativeSellable !== "boolean" || unitValue >= 0 && unitValue * row.quantity !== nativeValue || row.quantity === 1 && unitValue !== nativeValue || row.nativeSellable && (nativeValue <= 0 || item.equipped === true)) return null;
      ids.add(id);
    }
    return rows;
  } catch (_) {
    return null;
  }
}
__name(parseNativeItemEconomyIndex, "parseNativeItemEconomyIndex");
function isValidNativeItemEconomyIndexMutation(previousHeroValue, nextHeroValue, actionValue, detailsValue, previousHeapsValue, nextHeapsValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousHeroValue || ""));
    next = JSON.parse(String(nextHeroValue || ""));
  } catch (_) {
    return false;
  }
  const action = String(actionValue || ""), details = detailsValue;
  const hasBefore = Object.prototype.hasOwnProperty.call(previous || {}, "nativeItemEconomyJson");
  const hasAfter = Object.prototype.hasOwnProperty.call(next || {}, "nativeItemEconomyJson");
  if (!hasBefore && !hasAfter) return true;
  if (!hasBefore || !hasAfter) return false;
  const beforeInventory = parseNativeInventoryIndex(previous), afterInventory = parseNativeInventoryIndex(next);
  const beforeEconomy = parseNativeItemEconomyIndex(previous), afterEconomy = parseNativeItemEconomyIndex(next);
  if (!beforeInventory || !afterInventory || !beforeEconomy || !afterEconomy) return false;
  const beforeItems = new Map(beforeInventory.map((row) => [String(row.itemId), row]));
  const afterItems = new Map(afterInventory.map((row) => [String(row.itemId), row]));
  const beforeValues = new Map(beforeEconomy.map((row) => [String(row.itemId), row]));
  const afterValues = new Map(afterEconomy.map((row) => [String(row.itemId), row]));
  const findFloorItems = /* @__PURE__ */ __name((heapsValue, itemId) => {
    if (!Array.isArray(heapsValue)) return [];
    return heapsValue.flatMap((heap) => Array.isArray(heap?.items) ? heap.items : []).filter((row) => String(row?.itemId || "") === itemId);
  }, "findFloorItems");
  const sourceFloorId = String(details?.itemId || "");
  const sourceFloorBefore = sourceFloorId ? findFloorItems(previousHeapsValue, sourceFloorId) : [];
  const isPickupOrBuy = action === "PICKUP" || action === "BUY";
  const isBuyback = action === "BUYBACK";
  for (const [id, current] of afterItems) {
    const old = beforeItems.get(id), value = afterValues.get(id);
    if (!value) return false;
    if (!old) {
      if (isPickupOrBuy) {
        if (sourceFloorBefore.length !== 1) return false;
        const floorItem = sourceFloorBefore[0];
        if (id !== sourceFloorId || String(current.className) !== String(floorItem.className) || Number(current.quantity) !== Number(floorItem.quantity) || value.nativeValue !== Number(floorItem.nativeValue) || value.nativeUnitValue !== Number(floorItem.nativeUnitValue)) return false;
      } else if (isBuyback) {
        if (id !== String(details?.buybackItemId || "") || id !== String(details?.resultItemId || "") || String(current.className) !== String(details?.buybackItemClass || "") || Number(current.quantity) !== Number(details?.buybackQuantity) || value.nativeValue !== Number(details?.nativeValue) || value.nativeUnitValue !== Number(details?.nativeUnitValue) || value.nativeSellable !== true) return false;
      } else if (action === "ALCHEMY" && details?.resultLocation === "INVENTORY") {
        if (id !== String(details.resultItemId || "") || String(current.className) !== String(details.resultItemClass || "") || Number(current.quantity) !== Number(details.resultQuantity) || current.stackable !== details.resultStackable || value.nativeValue !== Number(details.resultNativeValue) || value.nativeUnitValue !== Number(details.resultNativeUnitValue)) return false;
      } else if (action === "MINE" && Number(details?.sourceTerrain) === 12) {
        if (!String(current.className || "").endsWith(".items.quest.DarkGold") || Number(current.quantity) !== 1 || current.stackable !== true || current.equipped === true || value.nativeValue !== 0 || value.nativeUnitValue !== 0 || value.nativeSellable !== false) return false;
      } else {
        return false;
      }
      continue;
    }
    const oldValue = beforeValues.get(id);
    if (!oldValue || String(old.className) !== String(current.className)) return false;
    if (Number(old.quantity) === Number(current.quantity)) {
      if (oldValue.nativeValue !== value.nativeValue || oldValue.nativeUnitValue !== value.nativeUnitValue) return false;
      if (action === "ALCHEMY" && id === String(details?.resultItemId || "") && (value.nativeValue !== details.resultNativeValue || value.nativeUnitValue !== details.resultNativeUnitValue)) return false;
      if (oldValue.nativeSellable !== value.nativeSellable) {
        const equipmentTransition = (action === "EQUIP" || action === "UNEQUIP") && old.equipped !== current.equipped;
        if (!equipmentTransition || current.equipped === true && value.nativeSellable !== false || current.equipped === false && oldValue.nativeSellable !== false) return false;
      }
      continue;
    }
    if (action === "MINE" && (Number(details?.sourceTerrain) !== 12 || !String(current.className || "").endsWith(".items.quest.DarkGold") || !String(old.className || "").endsWith(".items.quest.DarkGold") || !old.stackable || !current.stackable || Number(current.quantity) !== Number(old.quantity) + 1 || oldValue.nativeValue !== 0 || value.nativeValue !== 0 || oldValue.nativeUnitValue !== 0 || value.nativeUnitValue !== 0 || oldValue.nativeSellable !== false || value.nativeSellable !== false)) return false;
    if (oldValue.nativeUnitValue < 0 || value.nativeUnitValue !== oldValue.nativeUnitValue || value.nativeValue !== value.nativeUnitValue * Number(current.quantity) || value.nativeSellable !== oldValue.nativeSellable) return false;
    if (action === "ALCHEMY" && id === String(details?.resultItemId || "") && (value.nativeValue !== details.resultNativeValue || value.nativeUnitValue !== details.resultNativeUnitValue)) return false;
    if (isPickupOrBuy && Number(current.quantity) > Number(old.quantity)) {
      if (sourceFloorBefore.length !== 1) return false;
      const floorItem = sourceFloorBefore[0];
      const incomingQuantity = Number(floorItem.quantity);
      if (!Number.isInteger(incomingQuantity) || incomingQuantity < 1 || Number(current.quantity) !== Number(old.quantity) + incomingQuantity || Number(floorItem.nativeUnitValue) !== oldValue.nativeUnitValue || Number(floorItem.nativeValue) !== incomingQuantity * oldValue.nativeUnitValue || value.nativeValue !== oldValue.nativeValue + Number(floorItem.nativeValue)) return false;
    }
  }
  if (action === "DROP" || action === "THROW") {
    const detailsItemId = String(details?.itemId || ""), resultId = String(details?.resultItemId || "");
    const oldSourceRows = beforeValues.get(detailsItemId);
    const oldSourceItem = beforeItems.get(detailsItemId);
    const newSourceRows = afterValues.get(detailsItemId);
    const newSourceItem = afterItems.get(detailsItemId);
    if (!oldSourceRows || !oldSourceItem || !resultId) return false;
    const oldSourceValue = Number(oldSourceRows.nativeValue);
    const remainderValue = newSourceRows && newSourceItem ? Number(newSourceRows.nativeValue) : 0;
    const droppedValue = oldSourceValue - remainderValue;
    if (!Number.isInteger(droppedValue) || droppedValue < 0) return false;
    const oldResultRows = findFloorItems(previousHeapsValue, resultId);
    const newResultRows = findFloorItems(nextHeapsValue, resultId);
    if (oldResultRows.length > 1 || newResultRows.length !== 1 || !Number.isInteger(newResultRows[0].nativeValue) || newResultRows[0].nativeValue < 0) return false;
    const oldFloorValue = oldResultRows.length === 1 ? Number(oldResultRows[0].nativeValue) : 0;
    if (!Number.isInteger(oldFloorValue) || Number(newResultRows[0].nativeValue) - oldFloorValue !== droppedValue) return false;
  }
  return true;
}
__name(isValidNativeItemEconomyIndexMutation, "isValidNativeItemEconomyIndexMutation");

// src/validators/inventory-economy.ts
function itemValueWithout(value, ignored) {
  const result = {};
  for (const key of Object.keys(value || {})) if (!ignored.includes(key)) result[key] = value[key];
  return result;
}
__name(itemValueWithout, "itemValueWithout");
function sameNativeItemValue(a, b) {
  const canonical = /* @__PURE__ */ __name((v) => {
    if (Array.isArray(v)) return v.map(canonical);
    if (v && typeof v === "object") {
      const out = {};
      for (const key of Object.keys(v).sort()) out[key] = canonical(v[key]);
      return out;
    }
    return v;
  }, "canonical");
  return JSON.stringify(canonical(a)) === JSON.stringify(canonical(b));
}
__name(sameNativeItemValue, "sameNativeItemValue");
function isValidNativeMineInventoryMutation(previousValue, nextValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, accepted = acceptedValue;
  const terrain = Number(details?.sourceTerrain);
  const darkGoldClass = "com.shatteredpixel.shatteredpixeldungeon.items.quest.DarkGold";
  if (!details || !accepted || accepted.actionType !== "MINE" || ![4, 12, 35, 36].includes(terrain) || Number(accepted.sourceTerrain) !== terrain || Number(accepted.targetTerrain) !== terrain || !Number.isInteger(previous.pos) || previous.pos !== next.pos || previous.hp !== next.hp || previous.ht !== next.ht || previous.shielding !== next.shielding || previous.gold !== next.gold || previous.alchemyEnergy !== next.alchemyEnergy || previous.notesBundle !== next.notesBundle || previous.questStateBundle !== next.questStateBundle || previous.ironKeyCount !== next.ironKeyCount || previous.crystalKeyCount !== next.crystalKeyCount || previous.wornKeyCount !== next.wornKeyCount || previous.goldenKeyCount !== next.goldenKeyCount) return false;
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  const beforeValues = parseNativeItemEconomyIndex(previous), afterValues = parseNativeItemEconomyIndex(next);
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!before || !after || !beforeValues || !afterValues || !beforeSlots || !afterSlots) return false;
  const byId = /* @__PURE__ */ __name((rows) => new Map(rows.map((row) => [String(row.itemId), row])), "byId");
  const oldItems = byId(before), newItems = byId(after), oldValues = byId(beforeValues), newValues = byId(afterValues);
  const removed = before.filter((row) => !newItems.has(String(row.itemId)));
  const added = after.filter((row) => !oldItems.has(String(row.itemId)));
  const changed = before.filter((row) => newItems.has(String(row.itemId)) && !sameNativeItemValue(row, newItems.get(String(row.itemId))));
  const sameWithout = /* @__PURE__ */ __name((rows, id2) => rows.filter((row) => String(row.itemId) !== id2).slice().sort((a, b) => String(a.itemId).localeCompare(String(b.itemId))), "sameWithout");
  const slotsWithout = /* @__PURE__ */ __name((rows, slotNo) => rows.filter((row) => Number(row.slot) !== slotNo).slice().sort((a, b) => Number(a.slot) - Number(b.slot)), "slotsWithout");
  const sameDarkGoldValue = /* @__PURE__ */ __name((row, item) => !!row && !!item && String(row.className) === darkGoldClass && String(item.className) === darkGoldClass && row.quantity === item.quantity && row.nativeValue === 0 && row.nativeUnitValue === 0 && row.nativeSellable === false, "sameDarkGoldValue");
  const noInventoryDelta = removed.length === 0 && added.length === 0 && changed.length === 0;
  if (terrain !== 12 || noInventoryDelta) {
    return noInventoryDelta && previous.inventoryBundle === next.inventoryBundle && sameNativeItemValue(beforeValues, afterValues) && sameNativeItemValue(beforeSlots, afterSlots);
  }
  if (previous.inventoryBundle === next.inventoryBundle || removed.length !== 0) return false;
  if (added.length === 1 && changed.length === 0) {
    const result2 = added[0], id2 = String(result2.itemId), resultValue = newValues.get(id2);
    if (String(result2.className) !== darkGoldClass || result2.quantity !== 1 || result2.level !== 0 || result2.cursed !== false || result2.cursedKnown !== false || result2.stackable !== true || result2.equipped !== false || typeof result2.serializedBundle !== "string" || !result2.serializedBundle.includes(id2) || oldValues.has(id2) || !sameDarkGoldValue(resultValue, result2) || !sameNativeItemValue(sameWithout(before, id2), sameWithout(after, id2)) || !sameNativeItemValue(sameWithout(beforeValues, id2), sameWithout(afterValues, id2))) return false;
    const changedSlots = /* @__PURE__ */ new Set([
      ...beforeSlots.filter((slot) => !sameNativeItemValue(
        slot,
        afterSlots.find((nextSlot) => Number(nextSlot.slot) === Number(slot.slot))
      )).map((slot) => Number(slot.slot)),
      ...afterSlots.filter((slot) => !sameNativeItemValue(
        slot,
        beforeSlots.find((oldSlot2) => Number(oldSlot2.slot) === Number(slot.slot))
      )).map((slot) => Number(slot.slot))
    ]);
    if (changedSlots.size === 0) return sameNativeItemValue(beforeSlots, afterSlots);
    if (changedSlots.size !== 1) return false;
    const slotNo = [...changedSlots][0];
    const oldSlot = beforeSlots.find((slot) => Number(slot.slot) === slotNo);
    const newSlot = afterSlots.find((slot) => Number(slot.slot) === slotNo);
    return !!oldSlot && !!newSlot && Number(oldSlot.quantity) === 0 && String(oldSlot.className) === darkGoldClass && String(newSlot.itemId) === id2 && String(newSlot.className) === darkGoldClass && Number(newSlot.quantity) === 1 && String(newSlot.serializedBundle) === String(result2.serializedBundle) && sameNativeItemValue(slotsWithout(beforeSlots, slotNo), slotsWithout(afterSlots, slotNo));
  }
  if (added.length !== 0 || changed.length !== 1) return false;
  const source = changed[0], id = String(source.itemId), result = newItems.get(id);
  const oldValue = oldValues.get(id), nextEconomyValue = newValues.get(id);
  if (String(source.className) !== darkGoldClass || String(result?.className) !== darkGoldClass || Number(result?.quantity) !== Number(source.quantity) + 1 || !source.stackable || !result?.stackable || !sameNativeItemValue(
    itemValueWithout(source, ["quantity", "serializedBundle"]),
    itemValueWithout(result, ["quantity", "serializedBundle"])
  ) || !sameDarkGoldValue(oldValue, source) || !sameDarkGoldValue(nextEconomyValue, result) || !sameNativeItemValue(sameWithout(before, id), sameWithout(after, id)) || !sameNativeItemValue(sameWithout(beforeValues, id), sameWithout(afterValues, id)) || !sameNativeItemValue(
    beforeSlots.filter((slot) => String(slot.itemId) !== id).slice().sort((a, b) => Number(a.slot) - Number(b.slot)),
    afterSlots.filter((slot) => String(slot.itemId) !== id).slice().sort((a, b) => Number(a.slot) - Number(b.slot))
  )) return false;
  const oldSourceSlots = beforeSlots.filter((slot) => String(slot.itemId) === id);
  const newSourceSlots = afterSlots.filter((slot) => String(slot.itemId) === id);
  if (oldSourceSlots.length !== newSourceSlots.length) return false;
  for (const oldSlot of oldSourceSlots) {
    const newSlot = newSourceSlots.find((slot) => Number(slot.slot) === Number(oldSlot.slot));
    if (!newSlot || Number(newSlot.quantity) !== Number(oldSlot.quantity) + 1 || String(newSlot.className) !== darkGoldClass || String(newSlot.serializedBundle) !== String(result.serializedBundle)) return false;
  }
  return true;
}
__name(isValidNativeMineInventoryMutation, "isValidNativeMineInventoryMutation");
function isValidNativeMineHeapMutation(previousHeapsValue, nextHeapsValue, heroPosValue, targetPosValue, detailsValue, acceptedValue) {
  const details = detailsValue, accepted = acceptedValue;
  const heroPos = Number(heroPosValue), targetPos = Number(targetPosValue), terrain = Number(details?.sourceTerrain);
  const darkGoldClass = "com.shatteredpixel.shatteredpixeldungeon.items.quest.DarkGold";
  if (!Array.isArray(previousHeapsValue) || !Array.isArray(nextHeapsValue) || !details || !accepted || accepted.actionType !== "MINE" || Number(accepted.sourceTerrain) !== terrain || Number(accepted.targetTerrain) !== terrain || ![4, 12, 35, 36].includes(terrain) || !Number.isInteger(heroPos) || heroPos < 0 || !Number.isInteger(targetPos) || targetPos < 0) return false;
  if (terrain !== 12) return sameNativeItemValue(previousHeapsValue, nextHeapsValue);
  if (heroPos === targetPos) return false;
  const before = previousHeapsValue, after = nextHeapsValue;
  const oldAt = before.filter((heap) => Number(heap?.pos) === heroPos);
  const newAt = after.filter((heap) => Number(heap?.pos) === heroPos);
  if (oldAt.length > 1 || newAt.length > 1) return false;
  const oldHeap = oldAt[0] || null, nextHeap = newAt[0] || null;
  for (const old2 of before) {
    if (oldHeap && String(old2?.heapId || "") === String(oldHeap.heapId || "")) continue;
    const matches = after.filter((current2) => String(current2?.heapId || "") === String(old2?.heapId || ""));
    if (matches.length !== 1 || !sameNativeItemValue(old2, matches[0])) return false;
  }
  for (const current2 of after) {
    if (nextHeap && String(current2?.heapId || "") === String(nextHeap.heapId || "")) continue;
    if (before.filter((old2) => String(old2?.heapId || "") === String(current2?.heapId || "")).length !== 1) return false;
  }
  const newHeap = nextHeap;
  const validNewDarkGold = /* @__PURE__ */ __name((item) => String(item?.className || "") === darkGoldClass && Number(item.quantity) === 1 && item.stackable === true && item.level === 0 && item.cursed === false && item.cursedKnown === false && Number(item.nativeValue) === 0 && Number(item.nativeUnitValue) === 0 && isValidStableMultiplayerId(item.itemId) && typeof item.serializedBundle === "string" && item.serializedBundle.includes(item.itemId), "validNewDarkGold");
  if (!oldHeap) {
    if (!newHeap) return true;
    return String(newHeap.type) === "HEAP" && Number(newHeap.pos) === heroPos && Array.isArray(newHeap.items) && newHeap.items.length === 1 && isValidStableMultiplayerId(newHeap.heapId) && validNewDarkGold(newHeap.items[0]) && !before.some((heap) => (Array.isArray(heap?.items) ? heap.items : []).some((item) => String(item?.itemId || "") === String(newHeap.items[0].itemId)));
  }
  if (!newHeap || String(oldHeap.type) !== "HEAP" || String(newHeap.type) !== "HEAP" || String(oldHeap.heapId) !== String(newHeap.heapId) || Number(newHeap.pos) !== heroPos || oldHeap.seen !== newHeap.seen || oldHeap.haunted !== newHeap.haunted || oldHeap.autoExplored !== newHeap.autoExplored || !(oldHeap.hidden === newHeap.hidden || newHeap.hidden === false) || !Array.isArray(oldHeap.items) || !Array.isArray(newHeap.items)) return false;
  const oldItems = new Map(oldHeap.items.map((item) => [String(item?.itemId || ""), item]));
  const newItems = new Map(newHeap.items.map((item) => [String(item?.itemId || ""), item]));
  if (oldItems.size !== oldHeap.items.length || newItems.size !== newHeap.items.length) return false;
  const removed = oldHeap.items.filter((item) => !newItems.has(String(item.itemId)));
  const added = newHeap.items.filter((item) => !oldItems.has(String(item.itemId)));
  const changed = oldHeap.items.filter((item) => newItems.has(String(item.itemId)) && !sameNativeItemValue(item, newItems.get(String(item.itemId))));
  if (removed.length !== 0) return false;
  const originalOrder = oldHeap.items.map((item) => String(item.itemId));
  const retainedOrder = newHeap.items.filter((item) => oldItems.has(String(item.itemId))).map((item) => String(item.itemId));
  if (!sameNativeItemValue(originalOrder, retainedOrder)) return false;
  if (added.length === 0 && changed.length === 0) return sameNativeItemValue(oldHeap.items, newHeap.items);
  if (added.length === 1 && changed.length === 0) {
    const result = added[0];
    return validNewDarkGold(result) && !before.some((heap) => (Array.isArray(heap?.items) ? heap.items : []).some((oldItem) => String(oldItem?.itemId || "") === String(result.itemId)));
  }
  if (added.length !== 0 || changed.length !== 1) return false;
  const old = changed[0], current = newItems.get(String(old.itemId));
  return String(old.className || "") === darkGoldClass && String(current.className || "") === darkGoldClass && old.stackable === true && current.stackable === true && Number(current.quantity) === Number(old.quantity) + 1 && Number(old.nativeValue) === 0 && Number(current.nativeValue) === 0 && Number(old.nativeUnitValue) === 0 && Number(current.nativeUnitValue) === 0 && sameNativeItemValue(
    itemValueWithout(old, ["quantity", "serializedBundle"]),
    itemValueWithout(current, ["quantity", "serializedBundle"])
  );
}
__name(isValidNativeMineHeapMutation, "isValidNativeMineHeapMutation");

// src/validators/equipment.ts
function parseNativeQuickslotIndex(heroValue) {
  if (!heroValue || typeof heroValue !== "object") return null;
  if (heroValue.quickslotsJson === void 0) return [];
  if (typeof heroValue.quickslotsJson !== "string" || heroValue.quickslotsJson.length > 2e5) return null;
  const inventory = parseNativeInventoryIndex(heroValue);
  if (!inventory) return null;
  let slots;
  try {
    slots = JSON.parse(heroValue.quickslotsJson);
  } catch (_) {
    return null;
  }
  if (!Array.isArray(slots) || slots.length > 6) return null;
  const usedSlots = /* @__PURE__ */ new Set(), usedIds = /* @__PURE__ */ new Set();
  const inventoryById = new Map(inventory.map((item) => [String(item.itemId), item]));
  for (const entry of slots) {
    const slot = entry?.slot, id = String(entry?.itemId || ""), cls = String(entry?.className || "");
    const quantity = entry?.quantity, bundle = entry?.serializedBundle;
    if (!Number.isInteger(slot) || slot < 0 || slot >= 6 || usedSlots.has(slot) || id.length < 8 || id.length > 80 || usedIds.has(id) || cls.length < 1 || cls.length > 256 || !Number.isInteger(quantity) || quantity < 0 || quantity > 1e5 || typeof bundle !== "string" || bundle.length < 1 || bundle.length > 2e5 || !bundle.includes(id)) return null;
    const inventoryItem = inventoryById.get(id);
    if (quantity > 0 && (!inventoryItem || String(inventoryItem.className) !== cls || Number(inventoryItem.quantity) !== quantity || String(inventoryItem.serializedBundle) !== bundle)) return null;
    if (quantity === 0 && inventoryItem) return null;
    usedSlots.add(slot);
    usedIds.add(id);
  }
  return slots;
}
__name(parseNativeQuickslotIndex, "parseNativeQuickslotIndex");
function nativeEquipmentBundleItem(value) {
  if (!value || typeof value !== "object" || Array.isArray(value)) return null;
  if (value.item && typeof value.item === "object" && !Array.isArray(value.item)) return value.item;
  return value;
}
__name(nativeEquipmentBundleItem, "nativeEquipmentBundleItem");
function nativeEquipmentRowItem(row) {
  if (!row || typeof row.serializedBundle !== "string") return null;
  let root;
  try {
    root = JSON.parse(row.serializedBundle);
  } catch (_) {
    return null;
  }
  const item = nativeEquipmentBundleItem(root);
  if (!item || String(item.__className || "") !== String(row.className || "") || String(item.multiplayer_item_id || "") !== String(row.itemId || "")) return null;
  if (typeof item.cursedKnown !== "boolean" || item.cursedKnown !== (row.cursedKnown === true)) return null;
  return item;
}
__name(nativeEquipmentRowItem, "nativeEquipmentRowItem");
function nativeEquipmentPayloadId(value) {
  const item = nativeEquipmentBundleItem(value);
  return item ? String(item.multiplayer_item_id || "") : "";
}
__name(nativeEquipmentPayloadId, "nativeEquipmentPayloadId");
function nativeEquipmentComparableItem(value) {
  const item = nativeEquipmentBundleItem(value);
  if (!item) return null;
  const copy = { ...item };
  delete copy.quickslotpos;
  delete copy.cursedKnown;
  return copy;
}
__name(nativeEquipmentComparableItem, "nativeEquipmentComparableItem");
function nativeEquipmentPayloadMatchesRow(payload, row) {
  const item = nativeEquipmentBundleItem(payload), expected = nativeEquipmentRowItem(row);
  return !!item && !!expected && String(item.multiplayer_item_id || "") === String(row.itemId) && String(item.__className || "") === String(row.className) && sameNativeItemValue(nativeEquipmentComparableItem(item), nativeEquipmentComparableItem(expected)) && item.cursedKnown === (row.cursedKnown === true);
}
__name(nativeEquipmentPayloadMatchesRow, "nativeEquipmentPayloadMatchesRow");
function nativeEquipmentRowBundleTransitionMatches(before, after, allowCurseKnowledge) {
  const oldItem = nativeEquipmentRowItem(before), newItem = nativeEquipmentRowItem(after);
  if (!oldItem || !newItem || String(before.itemId) !== String(after.itemId) || String(before.className) !== String(after.className) || String(oldItem.multiplayer_item_id) !== String(newItem.multiplayer_item_id) || before.cursedKnown === true && after.cursedKnown !== true || !allowCurseKnowledge && before.cursedKnown !== after.cursedKnown) return false;
  return sameNativeItemValue(nativeEquipmentComparableItem(oldItem), nativeEquipmentComparableItem(newItem));
}
__name(nativeEquipmentRowBundleTransitionMatches, "nativeEquipmentRowBundleTransitionMatches");
function nativeEquipmentQuickslotPositionMatches(row, slots) {
  const item = nativeEquipmentRowItem(row);
  if (!item) return false;
  const slot = slots.find((entry) => String(entry.itemId) === String(row.itemId));
  if (!slot) return !Object.prototype.hasOwnProperty.call(item, "quickslotpos");
  return Number(item.quickslotpos) === Number(slot.slot);
}
__name(nativeEquipmentQuickslotPositionMatches, "nativeEquipmentQuickslotPositionMatches");
function nativeEquipmentQuickslotBundleMatchesRow(serializedBundle, row) {
  if (typeof serializedBundle !== "string") return false;
  let payload;
  try {
    payload = JSON.parse(serializedBundle);
  } catch (_) {
    return false;
  }
  return nativeEquipmentPayloadMatchesRow(payload, row);
}
__name(nativeEquipmentQuickslotBundleMatchesRow, "nativeEquipmentQuickslotBundleMatchesRow");
function nativeEquipmentTalentPoints(combat, talent) {
  if (!combat || typeof combat !== "object") return 0;
  let points = 0;
  for (let tier = 1; tier <= 4; tier++) {
    const values = combat["talents_tier_" + tier];
    if (values && typeof values === "object" && !Array.isArray(values)) {
      const value = values[talent];
      if (value !== void 0) points = Math.max(points, Number(value) || 0);
    }
  }
  return points;
}
__name(nativeEquipmentTalentPoints, "nativeEquipmentTalentPoints");
function isSupportedNativeEquipmentIntent(hero, item, action) {
  const className = String(item?.className || "");
  const combat = parseNativeBundleObject(hero?.combatBundle);
  const belongings = parseNativeBundleObject(hero?.inventoryBundle);
  const decoded = nativeEquipmentRowItem(item);
  if (!combat || !belongings || !decoded || !Array.isArray(belongings.inventory)) return false;
  const weapon = className.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.weapon.");
  const armor = className.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.armor.");
  if (!weapon && !armor) return false;
  if (weapon && (className.endsWith(".MagesStaff") || String(combat.subClass || "") === "CHAMPION" || className.includes(".items.weapon.melee.") && String(combat.class || "") === "DUELIST")) return false;
  if (armor && (/(Warrior|Rogue|Mage|Huntress|Duelist|Cleric)Armor$/.test(className) || decoded.seal != null)) return false;
  const heroInventory = parseNativeInventoryIndex(hero);
  if (!heroInventory) return false;
  if (weapon && String(combat.class || "") === "DUELIST" && heroInventory.some((candidate) => candidate.equipped === true && String(candidate.className || "").includes(".items.weapon.melee."))) return false;
  if (action === "EQUIP") {
    if (weapon && nativeEquipmentTalentPoints(combat, "SWIFT_EQUIP") > 0) return false;
    if (weapon && nativeEquipmentTalentPoints(combat, "ADVENTURERS_INTUITION") === 2) return false;
    if (armor && nativeEquipmentTalentPoints(combat, "VETERANS_INTUITION") === 2) return false;
    if (String(combat.class || "") !== "CLERIC" && nativeEquipmentTalentPoints(combat, "HOLY_INTUITION") > 0 && item.cursed === true && item.cursedKnown !== true) return false;
    if (armor) {
      const oldArmor = heroInventory.filter((candidate) => candidate.equipped === true && String(candidate.className || "").startsWith("com.shatteredpixel.shatteredpixeldungeon.items.armor."));
      if (oldArmor.length > 1) return false;
      if (oldArmor.length === 1) {
        const oldData = nativeEquipmentRowItem(oldArmor[0]);
        if (!oldData || oldData.seal != null) return false;
      }
    }
    const id = String(item.itemId || "");
    const direct = belongings.inventory.filter((entry) => nativeEquipmentPayloadId(entry) === id);
    if (direct.length !== 1) return false;
  } else if (action === "UNEQUIP") {
    const backpack = belongings.inventory;
    const bagCount = backpack.filter((entry) => nativeEquipmentPayloadId(entry) && String(nativeEquipmentBundleItem(entry)?.__className || "").startsWith("com.shatteredpixel.shatteredpixeldungeon.items.bags.")).length;
    const capacity = Math.max(0, 20 + bagCount - (belongings.second_wep ? 1 : 0));
    if (backpack.length >= capacity) return false;
  }
  return true;
}
__name(isSupportedNativeEquipmentIntent, "isSupportedNativeEquipmentIntent");
function isValidNativeEquipmentIntent(heroStateValue, dataValue, actionValue, currentDepthValue, player) {
  const data = dataValue, action = String(actionValue || ""), depth = Number(currentDepthValue);
  if (!["EQUIP", "UNEQUIP"].includes(action) || typeof heroStateValue !== "string" || !data || !player || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || Number(data.depth) !== depth || data.from !== Number(player.pos) || data.to !== Number(player.pos) || data.targetPos !== Number(player.pos) || typeof data.itemId !== "string" || data.itemId.length < 8 || data.itemId.length > 80 || typeof data.itemClass !== "string" || data.itemClass.length < 1 || data.itemClass.length > 256 || data.expectedEquipped !== (action === "EQUIP") || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10) return false;
  let hero;
  try {
    hero = JSON.parse(heroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero?.pos) !== Number(player.pos) || !Number.isInteger(hero?.hp) || hero.hp <= 0) return false;
  const inventory = parseNativeInventoryIndex(hero);
  if (!inventory || !parseNativeQuickslotIndex(hero)) return false;
  const target = inventory.filter((item) => String(item.itemId) === data.itemId);
  return target.length === 1 && String(target[0].className) === data.itemClass && target[0].equipped === (action !== "EQUIP") && isSupportedNativeEquipmentIntent(hero, target[0], action);
}
__name(isValidNativeEquipmentIntent, "isValidNativeEquipmentIntent");
function isValidNativeEquipmentBelongingsMutation(previous, next, before, after, action, itemId, itemClass) {
  const oldBelongings = parseNativeBundleObject(previous?.inventoryBundle);
  const newBelongings = parseNativeBundleObject(next?.inventoryBundle);
  if (!oldBelongings || !newBelongings || !Array.isArray(oldBelongings.inventory) || !Array.isArray(newBelongings.inventory)) return false;
  const slot = itemClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.weapon.") ? "weapon" : itemClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.armor.") ? "armor" : "";
  if (!slot) return false;
  for (const field of ["weapon", "armor", "artifact", "misc", "ring", "second_wep"]) {
    if (field !== slot && !sameNativeItemValue(oldBelongings[field], newBelongings[field])) return false;
  }
  const oldTarget = before.find((row) => String(row.itemId) === itemId);
  const newTarget = after.find((row) => String(row.itemId) === itemId);
  if (!oldTarget || !newTarget) return false;
  const oldEquipped = before.filter((row) => row.equipped === true && row.className.startsWith(
    "com.shatteredpixel.shatteredpixeldungeon.items." + (slot === "weapon" ? "weapon." : "armor.")
  ));
  if (oldEquipped.length > 1) return false;
  const replaced = action === "EQUIP" ? oldEquipped.find((row) => String(row.itemId) !== itemId) || null : null;
  const priorSlotId = nativeEquipmentPayloadId(oldBelongings[slot]);
  const nextSlotId = nativeEquipmentPayloadId(newBelongings[slot]);
  if (action === "EQUIP") {
    if (oldTarget.equipped !== false || newTarget.equipped !== true || nextSlotId !== itemId || priorSlotId !== (replaced ? String(replaced.itemId) : "") || (replaced ? !nativeEquipmentPayloadMatchesRow(oldBelongings[slot], replaced) : oldBelongings[slot] != null) || !nativeEquipmentPayloadMatchesRow(newBelongings[slot], newTarget)) return false;
  } else {
    if (oldTarget.equipped !== true || newTarget.equipped !== false || priorSlotId !== itemId || nextSlotId !== "" || !nativeEquipmentPayloadMatchesRow(oldBelongings[slot], oldTarget) || newBelongings[slot] != null) return false;
  }
  const oldRootItems = oldBelongings.inventory.map(nativeEquipmentBundleItem);
  const newRootItems = newBelongings.inventory.map(nativeEquipmentBundleItem);
  if (oldRootItems.some((item) => !item || !nativeEquipmentPayloadId(item)) || newRootItems.some((item) => !item || !nativeEquipmentPayloadId(item))) return false;
  const oldIds = oldRootItems.map((item) => nativeEquipmentPayloadId(item));
  const newIds = newRootItems.map((item) => nativeEquipmentPayloadId(item));
  if (new Set(oldIds).size !== oldIds.length || new Set(newIds).size !== newIds.length) return false;
  const oldDirectTarget = oldIds.filter((id) => id === itemId).length;
  if (action === "EQUIP" ? oldDirectTarget !== 1 : oldDirectTarget !== 0) return false;
  const expected = oldRootItems.slice();
  if (action === "EQUIP") {
    expected.splice(expected.findIndex((item) => nativeEquipmentPayloadId(item) === itemId), 1);
    if (replaced) {
      const row = after.find((candidate) => String(candidate.itemId) === String(replaced.itemId));
      const item = nativeEquipmentRowItem(row);
      if (!item || row.equipped !== false) return false;
      expected.push(item);
    }
  } else {
    const item = nativeEquipmentRowItem(newTarget);
    if (!item) return false;
    expected.push(item);
  }
  if (expected.length !== newRootItems.length) return false;
  const beforeById = new Map(before.map((row) => [String(row.itemId), row]));
  const afterById = new Map(after.map((row) => [String(row.itemId), row]));
  for (let index = 0; index < expected.length; index++) {
    const expectedId = nativeEquipmentPayloadId(expected[index]);
    const actualId = nativeEquipmentPayloadId(newRootItems[index]);
    if (expectedId !== actualId) return false;
    const row = afterById.get(actualId);
    if (!row || row.equipped !== false || !nativeEquipmentPayloadMatchesRow(newRootItems[index], row)) return false;
  }
  for (const payload of oldRootItems) {
    const id = nativeEquipmentPayloadId(payload), row = beforeById.get(id);
    if (!row || row.equipped !== false || !nativeEquipmentPayloadMatchesRow(payload, row)) return false;
  }
  return true;
}
__name(isValidNativeEquipmentBelongingsMutation, "isValidNativeEquipmentBelongingsMutation");
function isValidNativeEquipmentCombatBundleMutation(previous, next) {
  const beforeCombat = parseNativeBundleObject(previous?.combatBundle);
  const afterCombat = parseNativeBundleObject(next?.combatBundle);
  const beforeBelongings = parseNativeBundleObject(previous?.inventoryBundle);
  const afterBelongings = parseNativeBundleObject(next?.inventoryBundle);
  const beforeCooldown = Number(previous?.cooldown), afterCooldown = Number(next?.cooldown);
  const beforeTime = Number(beforeCombat?.time), afterTime = Number(afterCombat?.time);
  if (!beforeCombat || !afterCombat || !beforeBelongings || !afterBelongings || !Number.isFinite(beforeCooldown) || !Number.isFinite(afterCooldown) || !Number.isFinite(beforeTime) || !Number.isFinite(afterTime) || afterCooldown < beforeCooldown - 0.06 || afterTime < beforeTime - 0.06 || Math.abs(afterTime - beforeTime - (afterCooldown - beforeCooldown)) > 0.06) return false;
  const belongingsKeys = /* @__PURE__ */ new Set([...Object.keys(beforeBelongings), ...Object.keys(afterBelongings)]);
  const extract = /* @__PURE__ */ __name((bundle) => {
    const result = {};
    for (const key of belongingsKeys) {
      if (Object.prototype.hasOwnProperty.call(bundle, key)) result[key] = bundle[key];
    }
    return result;
  }, "extract");
  if (!sameNativeItemValue(extract(beforeCombat), beforeBelongings) || !sameNativeItemValue(extract(afterCombat), afterBelongings)) return false;
  const withoutBelongingsAndTime = /* @__PURE__ */ __name((value) => {
    const copy = { ...value };
    for (const key of belongingsKeys) delete copy[key];
    delete copy.time;
    return copy;
  }, "withoutBelongingsAndTime");
  return sameNativeItemValue(withoutBelongingsAndTime(beforeCombat), withoutBelongingsAndTime(afterCombat));
}
__name(isValidNativeEquipmentCombatBundleMutation, "isValidNativeEquipmentCombatBundleMutation");
function isValidNativeEquipmentMutation(previousValue, nextValue, actionValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const action = String(actionValue || ""), details = detailsValue, accepted = acceptedValue;
  if (!["EQUIP", "UNEQUIP"].includes(action) || !details || !accepted || accepted.actionType !== action || accepted.itemId !== details.itemId || accepted.itemClass !== details.itemClass || accepted.expectedEquipped !== details.expectedEquipped || details.expectedEquipped !== (action === "EQUIP") || previous.hp !== next.hp || previous.ht !== next.ht || previous.pos !== next.pos || previous.shielding !== next.shielding || previous.gold !== next.gold || previous.alchemyEnergy !== next.alchemyEnergy || previous.ankhCount !== next.ankhCount || previous.blessedAnkhCount !== next.blessedAnkhCount || previous.ironKeyCount !== next.ironKeyCount || previous.crystalKeyCount !== next.crystalKeyCount || previous.wornKeyCount !== next.wornKeyCount || previous.goldenKeyCount !== next.goldenKeyCount || previous.notesBundle !== next.notesBundle || previous.questStateBundle !== next.questStateBundle || !isValidNativeEquipmentCombatBundleMutation(previous, next)) return false;
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!before || !after || !beforeSlots || !afterSlots || before.length !== after.length || beforeSlots.length !== afterSlots.length) return false;
  const beforeMap = new Map(before.map((item) => [String(item.itemId), item]));
  const afterMap = new Map(after.map((item) => [String(item.itemId), item]));
  if (beforeMap.size !== afterMap.size) return false;
  let targetFound = false, priorEquipmentUnequipped = 0, replacedItemId = "";
  for (const old of before) {
    const current = afterMap.get(String(old.itemId));
    if (!current) return false;
    const target = String(old.itemId) === String(details.itemId);
    if (target) {
      if (String(old.className) !== String(details.itemClass) || old.equipped !== (action !== "EQUIP") || current.equipped !== (action === "EQUIP") || !sameNativeItemValue(
        itemValueWithout(old, ["equipped", "cursedKnown", "serializedBundle"]),
        itemValueWithout(current, ["equipped", "cursedKnown", "serializedBundle"])
      ) || old.cursed !== current.cursed || old.cursedKnown && !current.cursedKnown || !nativeEquipmentRowBundleTransitionMatches(old, current, true)) return false;
      targetFound = true;
    } else {
      if (!sameNativeItemValue(
        itemValueWithout(old, ["equipped", "serializedBundle"]),
        itemValueWithout(current, ["equipped", "serializedBundle"])
      )) return false;
      if (old.equipped !== current.equipped) {
        if (action !== "EQUIP" || old.equipped !== true || current.equipped !== false || old.className.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.weapon.") !== String(details.itemClass).startsWith("com.shatteredpixel.shatteredpixeldungeon.items.weapon.") || old.className.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.armor.") !== String(details.itemClass).startsWith("com.shatteredpixel.shatteredpixeldungeon.items.armor.") || !nativeEquipmentRowBundleTransitionMatches(old, current, false)) return false;
        priorEquipmentUnequipped++;
        replacedItemId = String(old.itemId);
      } else if (String(old.serializedBundle) !== String(current.serializedBundle) || old.cursedKnown !== current.cursedKnown) return false;
    }
  }
  if (!targetFound || priorEquipmentUnequipped > 1) return false;
  for (const row of before) if (!nativeEquipmentQuickslotPositionMatches(row, beforeSlots)) return false;
  for (const row of after) if (!nativeEquipmentQuickslotPositionMatches(row, afterSlots)) return false;
  const beforeSlotsByIndex = new Map(beforeSlots.map((slot) => [Number(slot.slot), slot]));
  const afterSlotsByIndex = new Map(afterSlots.map((slot) => [Number(slot.slot), slot]));
  if (beforeSlotsByIndex.size !== afterSlotsByIndex.size) return false;
  const targetHadSlot = beforeSlots.some((slot) => String(slot.itemId) === String(details.itemId));
  const transferredSlot = action === "EQUIP" && !targetHadSlot && replacedItemId ? beforeSlots.find((slot) => String(slot.itemId) === replacedItemId) || null : null;
  if (!targetHadSlot && action === "EQUIP" && replacedItemId && beforeSlots.some((slot) => String(slot.itemId) === replacedItemId) && !transferredSlot) return false;
  for (const [slotIndex, oldSlot] of beforeSlotsByIndex) {
    const current = afterSlotsByIndex.get(slotIndex);
    if (!current) return false;
    const expectedId = transferredSlot && Number(transferredSlot.slot) === slotIndex ? String(details.itemId) : String(oldSlot.itemId);
    if (String(current.itemId) !== expectedId) return false;
    const currentItem = afterMap.get(expectedId);
    const oldItem = beforeMap.get(String(oldSlot.itemId));
    if (!currentItem || !oldItem || String(current.className) !== String(currentItem.className) || Number(current.quantity) !== Number(currentItem.quantity) || !nativeEquipmentQuickslotBundleMatchesRow(current.serializedBundle, currentItem)) return false;
    if (expectedId === String(details.itemId)) {
      if (String(current.className) !== String(details.itemClass)) return false;
    } else if (String(current.className) !== String(oldSlot.className) || Number(current.quantity) !== Number(oldSlot.quantity)) return false;
  }
  return isValidNativeEquipmentBelongingsMutation(
    previous,
    next,
    before,
    after,
    action,
    String(details.itemId),
    String(details.itemClass)
  );
}
__name(isValidNativeEquipmentMutation, "isValidNativeEquipmentMutation");
function isValidNativeChestHeapMutation(previousHeaps, nextHeaps, targetValue, detailsValue, acceptedValue, previousHeroValue, nextHeroValue) {
  const target = Number(targetValue), details = detailsValue, accepted = acceptedValue;
  let beforeHero, afterHero;
  try {
    beforeHero = JSON.parse(String(previousHeroValue || ""));
    afterHero = JSON.parse(String(nextHeroValue || ""));
  } catch (_) {
    return false;
  }
  if (!Array.isArray(previousHeaps) || !Array.isArray(nextHeaps) || !details || !accepted || accepted.actionType !== "OPEN_CHEST" || accepted.heapId !== details.heapId || accepted.heapType !== details.heapType || accepted.targetPos !== target || !["CHEST", "LOCKED_CHEST", "CRYSTAL_CHEST"].includes(String(details.heapType)) || beforeHero.gold !== afterHero.gold || beforeHero.inventoryBundle !== afterHero.inventoryBundle || !sameNativeItemValue(parseNativeInventoryIndex(beforeHero), parseNativeInventoryIndex(afterHero)) || beforeHero.quickslotsJson !== afterHero.quickslotsJson) return false;
  const oldAt = previousHeaps.filter((heap) => Number(heap?.pos) === target);
  const newAt = nextHeaps.filter((heap) => Number(heap?.pos) === target);
  if (oldAt.length !== 1 || newAt.length !== 1 || String(oldAt[0].heapId || "") !== String(details.heapId) || String(oldAt[0].type) !== String(details.heapType) || String(newAt[0].heapId || "") !== String(details.heapId) || String(newAt[0].type) !== "HEAP" || !Array.isArray(oldAt[0].items) || !Array.isArray(newAt[0].items) || !sameNativeItemValue(oldAt[0].items, newAt[0].items) || oldAt[0].seen !== newAt[0].seen || oldAt[0].haunted !== newAt[0].haunted || oldAt[0].autoExplored !== newAt[0].autoExplored || !(oldAt[0].hidden === newAt[0].hidden || newAt[0].hidden === false)) return false;
  for (const old of previousHeaps) {
    if (Number(old?.pos) === target) continue;
    const matches = nextHeaps.filter((heap) => String(heap?.heapId || "") === String(old?.heapId || ""));
    if (matches.length !== 1 || !sameNativeItemValue(old, matches[0])) return false;
  }
  for (const current of nextHeaps) {
    if (Number(current?.pos) === target) continue;
    if (previousHeaps.filter((heap) => String(heap?.heapId || "") === String(current?.heapId || "")).length !== 1) return false;
  }
  for (const field of ["ironKeyCount", "crystalKeyCount", "wornKeyCount", "goldenKeyCount"]) {
    const expected = details.heapType === "LOCKED_CHEST" && field === "goldenKeyCount" ? -1 : details.heapType === "CRYSTAL_CHEST" && field === "crystalKeyCount" ? -1 : 0;
    if (!Number.isInteger(beforeHero[field]) || !Number.isInteger(afterHero[field]) || afterHero[field] !== beforeHero[field] + expected) return false;
  }
  if (details.heapType === "CHEST") {
    if (beforeHero.notesBundle !== afterHero.notesBundle) return false;
  } else if (typeof beforeHero.notesBundle !== "string" || typeof afterHero.notesBundle !== "string" || beforeHero.notesBundle === afterHero.notesBundle) return false;
  return true;
}
__name(isValidNativeChestHeapMutation, "isValidNativeChestHeapMutation");

// src/validators/abilities.ts
var NATIVE_ENDURE_ABILITY = "com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.warrior.Endure";
var NATIVE_NATURES_POWER_ABILITY = "com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.huntress.NaturesPower";
var NATIVE_CLASS_ARMOR_PREFIX = "com.shatteredpixel.shatteredpixeldungeon.items.armor.";
var NATIVE_ENDURE_TRACKER = NATIVE_ENDURE_ABILITY + "$EndureTracker";
var NATIVE_NATURES_TRACKER = NATIVE_NATURES_POWER_ABILITY + "$naturesPowerTracker";
function parseNativeBundleObject(value) {
  if (typeof value !== "string" || value.length < 2 || value.length > 2e5) return null;
  try {
    const root = JSON.parse(value);
    return root && typeof root === "object" && !Array.isArray(root) ? root : null;
  } catch (_) {
    return null;
  }
}
__name(parseNativeBundleObject, "parseNativeBundleObject");
function nativeHeroicEnergyPoints(hero) {
  const combat = parseNativeBundleObject(hero && hero.combatBundle);
  if (!combat || !combat.talents_tier_4 || typeof combat.talents_tier_4 !== "object") return null;
  const points = combat.talents_tier_4.HEROIC_ENERGY === void 0 ? 0 : Number(combat.talents_tier_4.HEROIC_ENERGY);
  return Number.isInteger(points) && points >= 0 && points <= 4 ? points : null;
}
__name(nativeHeroicEnergyPoints, "nativeHeroicEnergyPoints");
function nativeAbilityChargeUse(abilityClass, points) {
  const base = abilityClass === NATIVE_ENDURE_ABILITY ? 50 : abilityClass === NATIVE_NATURES_POWER_ABILITY ? 35 : -1;
  const factor = [1, 0.88, 0.77, 0.68, 0.6][points];
  return base > 0 && factor !== void 0 ? base * factor : -1;
}
__name(nativeAbilityChargeUse, "nativeAbilityChargeUse");
function nativeItemBundleData(row) {
  const root = parseNativeBundleObject(row && row.serializedBundle);
  const item = root && root.item;
  if (!item || typeof item !== "object" || Array.isArray(item)) return null;
  return { root, item };
}
__name(nativeItemBundleData, "nativeItemBundleData");
function nativeClassArmorCharge(row) {
  const decoded = nativeItemBundleData(row);
  const simpleClass = String(row && row.className || "").split(".").pop() || "";
  if (!decoded || String(decoded.item.__className || "") !== String(row.className || "") || !/^(Warrior|Rogue|Mage|Huntress|Duelist|Cleric)Armor$/.test(simpleClass)) return null;
  const charge = Number(decoded.item.charge);
  return Number.isFinite(charge) && charge >= 0 && charge <= 100 ? charge : null;
}
__name(nativeClassArmorCharge, "nativeClassArmorCharge");
function nativeSameClassArmorBundleExceptCharge(oldRow, nextRow) {
  const before = nativeItemBundleData(oldRow), after = nativeItemBundleData(nextRow);
  if (!before || !after || String(before.item.__className || "") !== String(after.item.__className || "") || String(before.item.__className || "") !== String(oldRow.className || "") || String(after.item.__className || "") !== String(nextRow.className || "")) return false;
  delete before.item.charge;
  delete after.item.charge;
  return sameNativeItemValue(before.root, after.root);
}
__name(nativeSameClassArmorBundleExceptCharge, "nativeSameClassArmorBundleExceptCharge");
function nativeAbilityBuffEntries(hero) {
  if (!hero || !Number.isInteger(hero.buffCount) || hero.buffCount < 0 || hero.buffCount > 256) return null;
  const entries = [];
  for (let i = 0; i < hero.buffCount; i++) {
    const serializedBundle = hero["buff_" + i], cooldown = Number(hero["buffCooldown_" + i]);
    const root = parseNativeBundleObject(serializedBundle), data = root && root.buff;
    const className = data && typeof data === "object" ? String(data.__className || "") : "";
    if (typeof serializedBundle !== "string" || !className || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5) return null;
    entries.push({ className, serializedBundle, cooldown, data });
  }
  return entries;
}
__name(nativeAbilityBuffEntries, "nativeAbilityBuffEntries");
function isValidNativeAbilityBuffDelta(previous, next, abilityClass) {
  const before = nativeAbilityBuffEntries(previous), after = nativeAbilityBuffEntries(next);
  if (!before || !after) return false;
  const permitted = abilityClass === NATIVE_ENDURE_ABILITY ? NATIVE_ENDURE_TRACKER : abilityClass === NATIVE_NATURES_POWER_ABILITY ? NATIVE_NATURES_TRACKER : "";
  if (!permitted) return false;
  const stable = /* @__PURE__ */ __name((rows) => rows.filter((row) => row.className !== permitted).map((row) => ({ className: row.className, serializedBundle: row.serializedBundle, cooldown: row.cooldown })).sort((a, b) => (a.className + a.serializedBundle + a.cooldown).localeCompare(b.className + b.serializedBundle + b.cooldown)), "stable");
  if (!sameNativeItemValue(stable(before), stable(after))) return false;
  if (before.filter((row) => row.className === permitted).length > 1) return false;
  const afterAbilityBuffs = after.filter((row) => row.className === permitted);
  if (afterAbilityBuffs.length !== 1) return false;
  const tracker = afterAbilityBuffs[0];
  if (abilityClass === NATIVE_ENDURE_ABILITY) {
    return tracker.cooldown <= 12.1 && tracker.data.enduring === true && Number(tracker.data.damage_bonus) === 0 && Number(tracker.data.hits_left) === 0;
  }
  return tracker.cooldown <= 8.1 && (tracker.data.extensionsLeft === void 0 || Number(tracker.data.extensionsLeft) === 2);
}
__name(isValidNativeAbilityBuffDelta, "isValidNativeAbilityBuffDelta");
function sameNativeAbilityCombatBundleExceptArmorCharge(previousValue, nextValue, armorClassValue, chargeBeforeValue, chargeAfterValue) {
  const before = parseNativeBundleObject(previousValue), after = parseNativeBundleObject(nextValue);
  const armorClass = String(armorClassValue || ""), chargeBefore = Number(chargeBeforeValue), chargeAfter = Number(chargeAfterValue);
  if (!before || !after || !before.armor || !after.armor || String(before.armor.__className || "") !== armorClass || String(after.armor.__className || "") !== armorClass || Math.abs(Number(before.armor.charge) - chargeBefore) > 0.05 || Math.abs(Number(after.armor.charge) - chargeAfter) > 0.05) return false;
  delete before.armor.charge;
  delete after.armor.charge;
  return sameNativeItemValue(before, after);
}
__name(sameNativeAbilityCombatBundleExceptArmorCharge, "sameNativeAbilityCombatBundleExceptArmorCharge");
function isValidNativeAbilityIntent(level, dataValue, depthValue, playerIdValue, player, trustedHeroStateValue) {
  const data = dataValue, depth = Number(depthValue), playerId = String(playerIdValue || "");
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !playerId || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof trustedHeroStateValue !== "string") return false;
  const abilityClass = String(data.abilityClass || ""), pos = Number(player.pos);
  if (![NATIVE_ENDURE_ABILITY, NATIVE_NATURES_POWER_ABILITY].includes(abilityClass) || data.from !== pos || data.to !== pos || data.targetPos !== pos || Number(data.depth) !== depth || data.branch !== 0 || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0.5 || data.engineActionCost > 4 || typeof data.armorItemId !== "string" || data.armorItemId.length < 8 || data.armorItemId.length > 80 || typeof data.armorClass !== "string" || !data.armorClass.startsWith(NATIVE_CLASS_ARMOR_PREFIX) || !Number.isFinite(data.armorChargeBefore) || !Number.isFinite(data.armorChargeAfter) || !Number.isFinite(data.armorChargeUse) || data.armorChargeBefore < 0 || data.armorChargeBefore > 100 || data.armorChargeAfter < 0 || data.armorChargeAfter > 100 || data.armorChargeUse <= 0 || data.armorChargeUse > 100 || Math.abs(data.armorChargeBefore - data.armorChargeAfter - data.armorChargeUse) > 0.05) return false;
  const expectedArmor = abilityClass === NATIVE_ENDURE_ABILITY ? "WarriorArmor" : "HuntressArmor";
  const expectedClass = NATIVE_CLASS_ARMOR_PREFIX + expectedArmor;
  const expectedCost = abilityClass === NATIVE_ENDURE_ABILITY ? 3 : 1;
  if (data.armorClass !== expectedClass || Math.abs(Number(data.engineActionCost) - expectedCost) > 0.05) return false;
  let hero;
  try {
    hero = JSON.parse(trustedHeroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero.pos) !== pos || !Number.isInteger(hero.hp) || hero.hp <= 0 || !isValidNativeHeroStateJson(trustedHeroStateValue, { hp: Number(hero.hp), ht: Number(hero.ht), pos, shielding: Number(hero.shielding) })) return false;
  const combat = parseNativeBundleObject(hero.combatBundle);
  if (!combat || String(combat.armorAbility && combat.armorAbility.__className || "") !== abilityClass || abilityClass === NATIVE_ENDURE_ABILITY && String(combat.class || "") !== "WARRIOR" || abilityClass === NATIVE_NATURES_POWER_ABILITY && String(combat.class || "") !== "HUNTRESS") return false;
  const points = nativeHeroicEnergyPoints(hero);
  if (points == null || Math.abs(nativeAbilityChargeUse(abilityClass, points) - Number(data.armorChargeUse)) > 0.05) return false;
  const buffs = nativeAbilityBuffEntries(hero);
  if (!buffs || buffs.some((row) => row.className.endsWith(".Invisibility") || abilityClass === NATIVE_ENDURE_ABILITY && row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Combo")) return false;
  const inventory = parseNativeInventoryIndex(hero);
  if (!inventory || !parseNativeQuickslotIndex(hero)) return false;
  const source = inventory.filter((item) => String(item.itemId) === data.armorItemId);
  if (source.length !== 1 || String(source[0].className) !== data.armorClass || source[0].equipped !== true || source[0].quantity !== 1 || source[0].stackable !== false) return false;
  const bundleCharge = nativeClassArmorCharge(source[0]);
  return bundleCharge != null && Math.abs(bundleCharge - Number(data.armorChargeBefore)) <= 0.05 && data.armorChargeBefore >= data.armorChargeUse;
}
__name(isValidNativeAbilityIntent, "isValidNativeAbilityIntent");
function isValidNativeAbilityMutation(previousValue, nextValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, accepted = acceptedValue;
  const abilityClass = String(details && details.abilityClass || "");
  const expectedCost = abilityClass === NATIVE_ENDURE_ABILITY ? 3 : 1;
  if (!details || !accepted || accepted.actionType !== "USE_ABILITY" || ![NATIVE_ENDURE_ABILITY, NATIVE_NATURES_POWER_ABILITY].includes(abilityClass) || accepted.abilityClass !== details.abilityClass || accepted.armorItemId !== details.armorItemId || accepted.armorClass !== details.armorClass || accepted.armorChargeBefore !== details.armorChargeBefore || accepted.armorChargeAfter !== details.armorChargeAfter || accepted.armorChargeUse !== details.armorChargeUse || !Number.isFinite(accepted.engineActionCost) || Math.abs(Number(accepted.engineActionCost) - expectedCost) > 0.05 || !Number.isFinite(previous.cooldown) || !Number.isFinite(next.cooldown) || Math.abs(Number(next.cooldown) - Number(previous.cooldown) - Number(accepted.engineActionCost)) > 0.05 || previous.hp !== next.hp || previous.ht !== next.ht || previous.pos !== next.pos || previous.shielding !== next.shielding || previous.gold !== next.gold || previous.alchemyEnergy !== next.alchemyEnergy || previous.inventoryBundle === next.inventoryBundle || !sameNativeItemValue(previous.quickslotsJson, next.quickslotsJson) || !sameNativeAbilityCombatBundleExceptArmorCharge(
    previous.combatBundle,
    next.combatBundle,
    details.armorClass,
    details.armorChargeBefore,
    details.armorChargeAfter
  ) || !isValidNativeAbilityBuffDelta(previous, next, abilityClass)) return false;
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  if (!before || !after || before.length !== after.length) return false;
  const beforeById = /* @__PURE__ */ new Map(), afterById = /* @__PURE__ */ new Map();
  for (const row of before) {
    const id = String(row.itemId);
    if (beforeById.has(id)) return false;
    beforeById.set(id, row);
  }
  for (const row of after) {
    const id = String(row.itemId);
    if (afterById.has(id)) return false;
    afterById.set(id, row);
  }
  if (beforeById.size !== afterById.size) return false;
  let changedArmorRows = 0;
  for (const [id, oldRow] of beforeById) {
    const nextRow = afterById.get(id);
    if (!nextRow || !sameNativeItemValue(
      itemValueWithout(oldRow, ["serializedBundle"]),
      itemValueWithout(nextRow, ["serializedBundle"])
    )) return false;
    if (id === String(details.armorItemId)) {
      changedArmorRows++;
      if (String(oldRow.className) !== String(details.armorClass) || oldRow.equipped !== true || nextRow.equipped !== true || !nativeSameClassArmorBundleExceptCharge(oldRow, nextRow)) return false;
      const oldCharge = nativeClassArmorCharge(oldRow), newCharge = nativeClassArmorCharge(nextRow);
      if (oldCharge == null || newCharge == null || Math.abs(oldCharge - Number(details.armorChargeBefore)) > 0.05 || Math.abs(newCharge - Number(details.armorChargeAfter)) > 0.05 || Math.abs(oldCharge - newCharge - Number(details.armorChargeUse)) > 0.05) return false;
    } else if (!sameNativeItemValue(oldRow, nextRow)) return false;
  }
  return changedArmorRows === 1;
}
__name(isValidNativeAbilityMutation, "isValidNativeAbilityMutation");

// src/validators/shop.ts
function nativeBuyItemBundle(value) {
  const root = parseNativeBundleObject(value);
  return root && root.item && typeof root.item === "object" && !Array.isArray(root.item) ? root : null;
}
__name(nativeBuyItemBundle, "nativeBuyItemBundle");
function nativeBuyBundleMatchesIgnoringQuickslot(sourceValue, resultValue) {
  const source = nativeBuyItemBundle(sourceValue), result = nativeBuyItemBundle(resultValue);
  if (!source || !result) return false;
  delete source.item.quickslotpos;
  delete result.item.quickslotpos;
  return sameNativeItemValue(source, result);
}
__name(nativeBuyBundleMatchesIgnoringQuickslot, "nativeBuyBundleMatchesIgnoringQuickslot");
function nativeBuyBundleMergeCompatible(sourceValue, targetValue) {
  const source = nativeBuyItemBundle(sourceValue), target = nativeBuyItemBundle(targetValue);
  if (!source || !target) return false;
  for (const key of ["multiplayer_item_id", "quantity", "quickslotpos"]) {
    delete source.item[key];
    delete target.item[key];
  }
  return sameNativeItemValue(source, target);
}
__name(nativeBuyBundleMergeCompatible, "nativeBuyBundleMergeCompatible");
function nativeHeroHasTalent(hero, talentName, minimumRank) {
  const combat = parseNativeBundleObject(hero && hero.combatBundle);
  if (!combat) return null;
  for (let tierNumber = 1; tierNumber <= 4; tierNumber++) {
    const tier = combat["talents_tier_" + tierNumber];
    if (!tier || typeof tier !== "object" || Array.isArray(tier)) return null;
    const points = tier[talentName] === void 0 ? 0 : Number(tier[talentName]);
    if (!Number.isInteger(points) || points < 0 || points > 2) return null;
    if (points >= minimumRank) return true;
  }
  const replacements = combat.replacements;
  if (!replacements || typeof replacements !== "object" || Array.isArray(replacements)) return null;
  if (Object.entries(replacements).some(([from, to]) => String(from) === talentName || String(to) === talentName)) return true;
  return false;
}
__name(nativeHeroHasTalent, "nativeHeroHasTalent");
function isValidNativeBuyIntent(level, dataValue, currentDepthValue, playerIdValue, player, heroStateValue) {
  const data = dataValue, depth = Number(currentDepthValue), playerId = String(playerIdValue || "");
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !isValidNativeFloorItemIdentitySet(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !playerId || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof heroStateValue !== "string") return false;
  const pos = Number(player.pos), heapId = String(data.heapId || ""), itemId = String(data.itemId || "");
  const itemClass = String(data.itemClass || ""), quantity = Number(data.expectedQuantity), price = Number(data.price);
  const resultItemId = String(data.resultItemId || ""), resultHeapId = String(data.resultHeapId || "");
  if (data.from !== pos || data.to !== pos || data.targetPos !== pos || data.depth !== depth || data.branch !== level.branch || data.branch !== 0 || heapId.length < 8 || heapId.length > 80 || itemId.length < 8 || itemId.length > 80 || resultItemId.length < 8 || resultItemId.length > 80 || itemClass.length < 1 || itemClass.length > 256 || !Number.isInteger(quantity) || quantity < 1 || quantity > 1e5 || data.sourceQuantityBefore !== quantity || typeof data.stackable !== "boolean" || !Number.isInteger(price) || price < 0 || price > 1e7 || !Number.isInteger(data.itemLevel) || data.itemLevel < -100 || data.itemLevel > 1e4 || typeof data.cursed !== "boolean" || typeof data.cursedKnown !== "boolean" || typeof data.itemBundle !== "string" || data.itemBundle.length < 1 || data.itemBundle.length > 2e5 || typeof data.acquiredByInventory !== "boolean" || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10) return false;
  const matches = level.heaps.filter((heap2) => String(heap2?.heapId || "") === heapId);
  if (matches.length !== 1) return false;
  const heap = matches[0];
  if (Number(heap.pos) !== pos || String(heap.type) !== "FOR_SALE" || !Array.isArray(heap.items) || heap.items.length !== 1) return false;
  const item = heap.items[0];
  if (String(item?.itemId || "") !== itemId || String(item?.className || "") !== itemClass || Number(item?.quantity) !== quantity || item?.stackable !== data.stackable || item?.shopPrice !== price || Number(item?.level) !== data.itemLevel || item?.cursed !== data.cursed || item?.cursedKnown !== data.cursedKnown || typeof item?.serializedBundle !== "string" || item.serializedBundle !== data.itemBundle || !item.serializedBundle.includes(itemId)) return false;
  const sourceBundle = nativeBuyItemBundle(data.itemBundle);
  if (!sourceBundle || String(sourceBundle.item.__className || "") !== itemClass || String(sourceBundle.item.multiplayer_item_id || "") !== itemId || Number(sourceBundle.item.quantity) !== quantity) return false;
  if (itemClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.bags.") || itemClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.wands.")) return false;
  if (data.acquiredByInventory && resultHeapId !== "") return false;
  if (!data.acquiredByInventory && (resultHeapId.length < 8 || resultHeapId.length > 80 || resultItemId !== itemId)) return false;
  let hero;
  try {
    hero = JSON.parse(heroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero?.pos) !== pos || !Number.isInteger(hero?.gold) || hero.gold < price || !Number.isInteger(hero?.hp) || hero.hp <= 0 || !parseNativeInventoryIndex(hero) || !parseNativeQuickslotIndex(hero)) return false;
  if (itemClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.rings.")) {
    const thiefIntuition = nativeHeroHasTalent(hero, "THIEFS_INTUITION", 2);
    if (thiefIntuition !== false) return false;
  }
  return true;
}
__name(isValidNativeBuyIntent, "isValidNativeBuyIntent");
function isValidNativeBuyInventoryMutation(previousValue, nextValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, accepted = acceptedValue;
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  if (!details || !accepted || accepted.actionType !== "BUY" || !before || !after || accepted.heapId !== details.heapId || accepted.itemId !== details.itemId || accepted.itemClass !== details.itemClass || accepted.expectedQuantity !== details.expectedQuantity || accepted.price !== details.price || accepted.stackable !== details.stackable || accepted.resultItemId !== details.resultItemId || accepted.resultHeapId !== details.resultHeapId || accepted.acquiredByInventory !== details.acquiredByInventory || accepted.itemBundle !== details.itemBundle || typeof details.itemBundle !== "string" || details.itemBundle.length < 1 || details.itemBundle.length > 2e5 || !nativeBuyItemBundle(details.itemBundle) || !Number.isInteger(details.price) || details.price < 0 || !Number.isInteger(previous.gold) || !Number.isInteger(next.gold) || previous.gold - next.gold !== details.price || next.gold < 0 || !nativeUseItemCombatBundleMatches(previous, next, "BUY")) return false;
  const beforeBuffs = nativeUseItemBuffMap(previous), afterBuffs = nativeUseItemBuffMap(next);
  if (!beforeBuffs || !afterBuffs) return false;
  const normalizeBuyBuffs = /* @__PURE__ */ __name((value) => Array.from(value.entries()).sort((a, b) => String(a[0]).localeCompare(String(b[0]))).map(([className, rows]) => ({
    className,
    rows: rows.map((row) => ({ serializedBundle: row.serializedBundle, cooldown: row.cooldown })).sort((a, b) => String(a.serializedBundle).localeCompare(String(b.serializedBundle)) || a.cooldown - b.cooldown)
  })), "normalizeBuyBuffs");
  if (!sameNativeItemValue(normalizeBuyBuffs(beforeBuffs), normalizeBuyBuffs(afterBuffs))) return false;
  const sourceId = String(details.itemId || ""), resultId = String(details.resultItemId || "");
  const itemClass = String(details.itemClass || ""), quantity = Number(details.expectedQuantity);
  if (sourceId.length < 8 || sourceId.length > 80 || resultId.length < 8 || resultId.length > 80 || itemClass.length < 1 || itemClass.length > 256 || !Number.isInteger(quantity) || quantity < 1) return false;
  const beforeById = new Map(before.map((item) => [String(item.itemId), item]));
  const afterById = new Map(after.map((item) => [String(item.itemId), item]));
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!beforeSlots || !afterSlots) return false;
  if (!details.acquiredByInventory) {
    return previous.inventoryBundle === next.inventoryBundle && sameNativeItemValue(before, after) && previous.quickslotsJson === next.quickslotsJson && sameNativeItemValue(beforeSlots, afterSlots);
  }
  if (previous.inventoryBundle === next.inventoryBundle || beforeById.has(sourceId)) return false;
  let merged = false;
  if (resultId === sourceId) {
    const target = afterById.get(sourceId);
    if (!target || after.length !== before.length + 1 || String(target.className) !== itemClass || target.quantity !== quantity || target.stackable !== details.stackable || target.level !== details.itemLevel || target.cursed !== details.cursed || target.cursedKnown !== details.cursedKnown || !nativeBuyBundleMatchesIgnoringQuickslot(details.itemBundle, target.serializedBundle) || !sameNativeItemValue(before, after.filter((item) => String(item.itemId) !== sourceId))) return false;
  } else {
    const oldTarget = beforeById.get(resultId), target = afterById.get(resultId);
    if (!details.stackable || !oldTarget || !target || oldTarget.stackable !== true || target.stackable !== true || String(oldTarget.className) !== itemClass || String(target.className) !== itemClass || target.quantity !== oldTarget.quantity + quantity || !nativeBuyBundleMergeCompatible(details.itemBundle, oldTarget.serializedBundle) || !nativeBuyBundleMergeCompatible(details.itemBundle, target.serializedBundle) || !sameNativeItemValue(
      itemValueWithout(oldTarget, ["quantity", "serializedBundle"]),
      itemValueWithout(target, ["quantity", "serializedBundle"])
    ) || before.length !== after.length || !sameNativeItemValue(
      before.filter((item) => String(item.itemId) !== resultId),
      after.filter((item) => String(item.itemId) !== resultId)
    )) return false;
    merged = true;
  }
  const unrelatedSlots = /* @__PURE__ */ __name((entries) => entries.filter((entry) => String(entry.itemId) !== resultId).map((entry) => ({
    slot: entry.slot,
    itemId: entry.itemId,
    className: entry.className,
    quantity: entry.quantity,
    serializedBundle: entry.serializedBundle
  })).sort((a, b) => Number(a.slot) - Number(b.slot)), "unrelatedSlots");
  if (!sameNativeItemValue(unrelatedSlots(beforeSlots), unrelatedSlots(afterSlots))) return false;
  const oldTargetSlots = beforeSlots.filter((entry) => String(entry.itemId) === resultId);
  const newTargetSlots = afterSlots.filter((entry) => String(entry.itemId) === resultId);
  if (oldTargetSlots.length > 1 || newTargetSlots.length > 1 || merged && (oldTargetSlots.length !== newTargetSlots.length || oldTargetSlots.length === 1 && Number(oldTargetSlots[0].slot) !== Number(newTargetSlots[0].slot)) || !merged && oldTargetSlots.length !== 0) return false;
  const nativeResult = nativeBuyItemBundle(afterById.get(resultId)?.serializedBundle);
  if (!nativeResult) return false;
  if (newTargetSlots.length === 1) {
    if (Number(nativeResult.item.quickslotpos) !== Number(newTargetSlots[0].slot)) return false;
  } else if (Object.prototype.hasOwnProperty.call(nativeResult.item, "quickslotpos")) return false;
  return true;
}
__name(isValidNativeBuyInventoryMutation, "isValidNativeBuyInventoryMutation");
function isValidNativeBuyHeapMutation(previousHeaps, nextHeaps, targetValue, detailsValue, acceptedValue) {
  const target = Number(targetValue), details = detailsValue, accepted = acceptedValue;
  if (!Array.isArray(previousHeaps) || !Array.isArray(nextHeaps) || !details || !accepted || !Number.isInteger(target) || accepted.actionType !== "BUY" || accepted.targetPos !== target || accepted.heapId !== details.heapId || accepted.itemId !== details.itemId || accepted.itemClass !== details.itemClass || accepted.expectedQuantity !== details.expectedQuantity || accepted.price !== details.price || accepted.resultItemId !== details.resultItemId || accepted.resultHeapId !== details.resultHeapId || accepted.acquiredByInventory !== details.acquiredByInventory || accepted.itemBundle !== details.itemBundle) return false;
  const heapId = String(details.heapId || ""), itemId = String(details.itemId || "");
  const oldAt = previousHeaps.filter((heap) => String(heap?.heapId || "") === heapId);
  if (heapId.length < 8 || oldAt.length !== 1 || Number(oldAt[0].pos) !== target || String(oldAt[0].type) !== "FOR_SALE" || !Array.isArray(oldAt[0].items) || oldAt[0].items.length !== 1) return false;
  const source = oldAt[0].items[0];
  if (String(source?.itemId || "") !== itemId || String(source?.className || "") !== String(details.itemClass || "") || Number(source?.quantity) !== Number(details.expectedQuantity) || source?.shopPrice !== details.price || source?.stackable !== details.stackable || Number(source?.level) !== Number(details.itemLevel) || source?.cursed !== details.cursed || source?.cursedKnown !== details.cursedKnown || source?.serializedBundle !== details.itemBundle) return false;
  const afterAt = nextHeaps.filter((heap) => Number(heap?.pos) === target);
  if (details.acquiredByInventory) {
    if (afterAt.length !== 0) return false;
  } else {
    const resultHeapId = String(details.resultHeapId || "");
    if (afterAt.length !== 1 || String(afterAt[0].heapId || "") !== resultHeapId || resultHeapId.length < 8 || resultHeapId.length > 80 || resultHeapId === heapId || String(afterAt[0].type) !== "HEAP" || !Array.isArray(afterAt[0].items) || afterAt[0].items.length !== 1) return false;
    const dropped = afterAt[0].items[0];
    if (String(dropped?.itemId || "") !== itemId || String(dropped?.className || "") !== String(details.itemClass || "") || Number(dropped?.quantity) !== Number(details.expectedQuantity) || dropped?.stackable !== details.stackable || dropped?.shopPrice !== -1 || typeof dropped?.serializedBundle !== "string" || !nativeBuyBundleMatchesIgnoringQuickslot(details.itemBundle, dropped.serializedBundle) || !dropped.serializedBundle.includes(itemId)) return false;
  }
  for (const old of previousHeaps) {
    if (String(old?.heapId || "") === heapId) continue;
    const matching = nextHeaps.filter((heap) => String(heap?.heapId || "") === String(old?.heapId || ""));
    if (matching.length !== 1 || !sameNativeItemValue(old, matching[0])) return false;
  }
  for (const current of nextHeaps) {
    if (!details.acquiredByInventory && String(current?.heapId || "") === String(details.resultHeapId || "")) continue;
    if (String(current?.heapId || "") === heapId || previousHeaps.filter((heap) => String(heap?.heapId || "") === String(current?.heapId || "")).length !== 1) return false;
  }
  return true;
}
__name(isValidNativeBuyHeapMutation, "isValidNativeBuyHeapMutation");
function isValidNativeSellBuybackRow(row) {
  return !!row && isValidStableMultiplayerId(row.itemId) && typeof row.className === "string" && row.className.length > 0 && row.className.length <= 256 && Number.isInteger(row.quantity) && row.quantity >= 1 && row.quantity <= 1e5 && Number.isInteger(row.level) && row.level >= -100 && row.level <= 1e4 && typeof row.cursed === "boolean" && typeof row.cursedKnown === "boolean" && typeof row.stackable === "boolean" && row.shopPrice === -1 && Number.isInteger(row.nativeValue) && row.nativeValue >= 0 && row.nativeValue <= 1e7 && Number.isInteger(row.nativeUnitValue) && row.nativeUnitValue >= -1 && row.nativeUnitValue <= 1e7 && (row.nativeUnitValue < 0 || row.nativeUnitValue * row.quantity === row.nativeValue) && (row.quantity !== 1 || row.nativeUnitValue === row.nativeValue) && typeof row.serializedBundle === "string" && row.serializedBundle.length > 0 && row.serializedBundle.length <= 2e5 && row.serializedBundle.includes(row.itemId);
}
__name(isValidNativeSellBuybackRow, "isValidNativeSellBuybackRow");
function isValidNativeSellIntent(level, dataValue, depthValue, playerIdValue, player, heroStateValue) {
  const data = dataValue, depth = Number(depthValue), playerId = String(playerIdValue || "");
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !Array.isArray(level.mobs) || !isValidNativeFloorItemIdentitySet(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !playerId || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof heroStateValue !== "string") return false;
  const pos = Number(player.pos), shopEntityId = String(data.shopEntityId || "");
  const sourceId = String(data.sourceItemId || ""), resultId = String(data.resultItemId || "");
  const cls = String(data.itemClass || ""), bundle = String(data.resultItemBundle || "");
  const sourceQuantity = Number(data.sourceQuantityBefore), soldQuantity = Number(data.soldQuantity);
  const sourceValue = Number(data.sourceNativeValue), sourceUnitValue = Number(data.sourceNativeUnitValue);
  const price = Number(data.price), resultValue = Number(data.resultNativeValue);
  const resultUnitValue = Number(data.resultNativeUnitValue);
  if (data.from !== pos || data.to !== pos || data.targetPos !== pos || data.depth !== depth || data.branch !== 0 || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10 || !isValidStableMultiplayerId(shopEntityId) || !isValidStableMultiplayerId(sourceId) || !isValidStableMultiplayerId(resultId) || cls.length < 1 || cls.length > 256 || !Number.isInteger(sourceQuantity) || sourceQuantity < 1 || sourceQuantity > 1e5 || !Number.isInteger(soldQuantity) || soldQuantity < 1 || soldQuantity > sourceQuantity || !Number.isInteger(sourceValue) || sourceValue < 1 || sourceValue > 1e7 || !Number.isInteger(sourceUnitValue) || sourceUnitValue < -1 || sourceUnitValue > 1e7 || !Number.isInteger(price) || price < 1 || price > 1e7 || !Number.isInteger(resultValue) || resultValue < 1 || resultValue > 1e7 || !Number.isInteger(resultUnitValue) || resultUnitValue < -1 || resultUnitValue > 1e7 || typeof data.stackable !== "boolean" || typeof data.sourceCursed !== "boolean" || typeof data.sourceCursedKnown !== "boolean" || !Number.isInteger(data.sourceItemLevel) || data.sourceItemLevel < -100 || data.sourceItemLevel > 1e4 || typeof data.resultCursed !== "boolean" || typeof data.resultCursedKnown !== "boolean" || !Number.isInteger(data.resultItemLevel) || data.resultItemLevel < -100 || data.resultItemLevel > 1e4 || typeof bundle !== "string" || bundle.length < 1 || bundle.length > 2e5 || !bundle.includes(resultId)) return false;
  const sellers = level.mobs.filter((mob) => String(mob?.entityId || "") === shopEntityId);
  if (sellers.length !== 1 || String(sellers[0].name || "") !== "Shopkeeper" || !Array.isArray(sellers[0].buybackItems) || sellers[0].buybackItems.length > 3 || !Number.isInteger(sellers[0].shopkeeperTurnsSinceHarmed) || sellers[0].shopkeeperTurnsSinceHarmed < -1 || sellers[0].shopkeeperTurnsSinceHarmed > 1e5 || Math.max(
    Math.abs(Number(sellers[0].pos) % Number(level.width) - pos % Number(level.width)),
    Math.abs(Math.floor(Number(sellers[0].pos) / Number(level.width)) - Math.floor(pos / Number(level.width)))
  ) > 1 || sellers[0].buybackItems.some((row) => !isValidNativeSellBuybackRow(row))) return false;
  let hero;
  try {
    hero = JSON.parse(heroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero?.pos) !== pos || !Number.isInteger(hero?.hp) || hero.hp <= 0 || !Number.isInteger(hero?.gold) || hero.gold < 0) return false;
  const inventory = parseNativeInventoryIndex(hero), quickslots = parseNativeQuickslotIndex(hero);
  const economy = parseNativeItemEconomyIndex(hero);
  if (!inventory || !quickslots || !economy) return false;
  const sources = inventory.filter((row) => String(row.itemId) === sourceId);
  const source = sources[0];
  const sourceEconomyRows = economy.filter((row) => String(row.itemId) === sourceId);
  const sourceEconomy = sourceEconomyRows[0];
  if (sources.length !== 1 || sourceEconomyRows.length !== 1 || String(source.className) !== cls || source.quantity !== sourceQuantity || source.stackable !== data.stackable || source.equipped !== false || source.level !== data.sourceItemLevel || source.cursed !== data.sourceCursed || source.cursedKnown !== data.sourceCursedKnown || data.resultItemLevel !== data.sourceItemLevel || data.resultCursed !== data.sourceCursed || data.resultCursedKnown !== data.sourceCursedKnown || sourceEconomy.nativeValue !== sourceValue || sourceEconomy.nativeUnitValue !== sourceUnitValue || sourceEconomy.nativeSellable !== true || sourceUnitValue >= 0 && sourceValue !== sourceUnitValue * sourceQuantity) return false;
  const isFullSale = soldQuantity === sourceQuantity;
  const isOneUnitPartial = soldQuantity === 1 && sourceQuantity > 1;
  if (!isFullSale && !isOneUnitPartial) return false;
  if (isFullSale) {
    if (resultId !== sourceId || price !== sourceValue || resultValue !== sourceValue || resultUnitValue !== sourceUnitValue || bundle !== source.serializedBundle) return false;
  } else {
    if (data.stackable !== true || sourceUnitValue <= 0 || resultId === sourceId || sourceValue !== sourceUnitValue * sourceQuantity || price !== sourceUnitValue || resultValue !== price || resultUnitValue !== price) return false;
    if (inventory.some((row) => String(row.itemId) === resultId) || level.heaps.some((heap) => (Array.isArray(heap.items) ? heap.items : []).some((row) => String(row?.itemId || "") === resultId))) return false;
  }
  const preExistingBuybackIds = level.mobs.filter((mob) => String(mob?.name || "") === "Shopkeeper").flatMap((mob) => Array.isArray(mob.buybackItems) ? mob.buybackItems.map((row) => String(row?.itemId || "")) : []);
  if (preExistingBuybackIds.includes(resultId)) return false;
  if (level.heaps.some((heap) => (Array.isArray(heap.items) ? heap.items : []).some((row) => String(row?.itemId || "") === resultId))) return false;
  return true;
}
__name(isValidNativeSellIntent, "isValidNativeSellIntent");
function isValidNativeSellInventoryMutation(previousValue, nextValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, accepted = acceptedValue;
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  const beforeEconomy = parseNativeItemEconomyIndex(previous), afterEconomy = parseNativeItemEconomyIndex(next);
  if (!details || !accepted || accepted.actionType !== "SELL" || !before || !after || !beforeEconomy || !afterEconomy || accepted.shopEntityId !== details.shopEntityId || accepted.sourceItemId !== details.sourceItemId || accepted.resultItemId !== details.resultItemId || accepted.itemClass !== details.itemClass || accepted.sourceQuantityBefore !== details.sourceQuantityBefore || accepted.sourceItemLevel !== details.sourceItemLevel || accepted.sourceCursed !== details.sourceCursed || accepted.sourceCursedKnown !== details.sourceCursedKnown || accepted.soldQuantity !== details.soldQuantity || accepted.sourceNativeValue !== details.sourceNativeValue || accepted.sourceNativeUnitValue !== details.sourceNativeUnitValue || accepted.price !== details.price || accepted.stackable !== details.stackable || accepted.resultItemBundle !== details.resultItemBundle || accepted.resultNativeValue !== details.resultNativeValue || accepted.resultNativeUnitValue !== details.resultNativeUnitValue || accepted.resultItemLevel !== details.resultItemLevel || accepted.resultCursed !== details.resultCursed || accepted.resultCursedKnown !== details.resultCursedKnown || previous.inventoryBundle === next.inventoryBundle || previous.hp !== next.hp || previous.ht !== next.ht || previous.pos !== next.pos || previous.shielding !== next.shielding || previous.combatBundle !== next.combatBundle || previous.notesBundle !== next.notesBundle || previous.questStateBundle !== next.questStateBundle || previous.ironKeyCount !== next.ironKeyCount || previous.crystalKeyCount !== next.crystalKeyCount || previous.wornKeyCount !== next.wornKeyCount || previous.goldenKeyCount !== next.goldenKeyCount || previous.alchemyEnergy !== next.alchemyEnergy || !Number.isInteger(previous.gold) || !Number.isInteger(next.gold) || next.gold - previous.gold !== Number(details.price) || next.gold > 1e9) return false;
  const sourceId = String(details.sourceItemId || ""), resultId = String(details.resultItemId || "");
  const cls = String(details.itemClass || ""), sourceQuantity = Number(details.sourceQuantityBefore);
  const soldQuantity = Number(details.soldQuantity), price = Number(details.price);
  const oldSourceRows = before.filter((row) => String(row.itemId) === sourceId);
  const newSourceRows = after.filter((row) => String(row.itemId) === sourceId);
  const oldSourceEconomy = beforeEconomy.filter((row) => String(row.itemId) === sourceId);
  const newSourceEconomy = afterEconomy.filter((row) => String(row.itemId) === sourceId);
  if (oldSourceRows.length !== 1 || oldSourceEconomy.length !== 1 || String(oldSourceRows[0].className) !== cls || oldSourceRows[0].quantity !== sourceQuantity || oldSourceRows[0].equipped !== false || oldSourceRows[0].stackable !== details.stackable || oldSourceEconomy[0].nativeValue !== details.sourceNativeValue || oldSourceEconomy[0].nativeUnitValue !== details.sourceNativeUnitValue || oldSourceEconomy[0].nativeSellable !== true) return false;
  const isFullSale = soldQuantity === sourceQuantity;
  const isPartial = soldQuantity === 1 && sourceQuantity > 1 && details.stackable === true;
  if (!isFullSale && !isPartial) return false;
  const remainder = sourceQuantity - soldQuantity;
  if (remainder === 0) {
    if (newSourceRows.length !== 0 || newSourceEconomy.length !== 0 || resultId !== sourceId) return false;
  } else {
    if (newSourceRows.length !== 1 || newSourceEconomy.length !== 1 || resultId === sourceId || newSourceRows[0].quantity !== remainder || !sameNativeItemValue(
      itemValueWithout(oldSourceRows[0], ["quantity", "serializedBundle"]),
      itemValueWithout(newSourceRows[0], ["quantity", "serializedBundle"])
    ) || oldSourceEconomy[0].nativeUnitValue <= 0 || oldSourceEconomy[0].nativeValue !== oldSourceEconomy[0].nativeUnitValue * sourceQuantity || newSourceEconomy[0].nativeUnitValue !== oldSourceEconomy[0].nativeUnitValue || newSourceEconomy[0].nativeValue !== oldSourceEconomy[0].nativeUnitValue * remainder || newSourceEconomy[0].nativeSellable !== true) return false;
  }
  if (!sameNativeItemValue(
    before.filter((row) => String(row.itemId) !== sourceId),
    after.filter((row) => String(row.itemId) !== sourceId)
  )) return false;
  const oldEconomyOthers = beforeEconomy.filter((row) => String(row.itemId) !== sourceId);
  const newEconomyOthers = afterEconomy.filter((row) => String(row.itemId) !== sourceId);
  if (!sameNativeItemValue(oldEconomyOthers, newEconomyOthers)) return false;
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!beforeSlots || !afterSlots) return false;
  const oldSourceSlots = beforeSlots.filter((slot) => String(slot.itemId) === sourceId);
  const newSourceSlots = afterSlots.filter((slot) => String(slot.itemId) === sourceId);
  if (remainder === 0) {
    if (newSourceSlots.length !== 0) return false;
  } else {
    if (newSourceSlots.length !== oldSourceSlots.length) return false;
    for (const oldSlot of oldSourceSlots) {
      const current = newSourceSlots.find((slot) => Number(slot.slot) === Number(oldSlot.slot));
      if (!current || current.quantity !== remainder || String(current.className) !== cls || String(current.serializedBundle) !== String(newSourceRows[0].serializedBundle) || !sameNativeItemValue(
        itemValueWithout(oldSlot, ["quantity", "serializedBundle"]),
        itemValueWithout(current, ["quantity", "serializedBundle"])
      )) return false;
    }
  }
  const unrelated = /* @__PURE__ */ __name((slots) => slots.filter((slot) => String(slot.itemId) !== sourceId).slice().sort((a, b) => Number(a.slot) - Number(b.slot)), "unrelated");
  return sameNativeItemValue(unrelated(beforeSlots), unrelated(afterSlots));
}
__name(isValidNativeSellInventoryMutation, "isValidNativeSellInventoryMutation");
function isValidNativeSellShopkeeperMutation(previousMobs, nextMobs, detailsValue, acceptedValue) {
  const details = detailsValue, accepted = acceptedValue;
  if (!Array.isArray(previousMobs) || !Array.isArray(nextMobs) || !details || !accepted || accepted.actionType !== "SELL" || accepted.shopEntityId !== details.shopEntityId || accepted.resultItemId !== details.resultItemId || accepted.itemClass !== details.itemClass || accepted.soldQuantity !== details.soldQuantity || accepted.price !== details.price || accepted.resultItemBundle !== details.resultItemBundle || accepted.resultNativeValue !== details.resultNativeValue || accepted.resultNativeUnitValue !== details.resultNativeUnitValue) return false;
  const index = /* @__PURE__ */ __name((rows) => {
    const map = /* @__PURE__ */ new Map();
    for (const row of rows) {
      const id = String(row?.entityId || "");
      if (!isValidStableMultiplayerId(id) || map.has(id)) return null;
      map.set(id, row);
    }
    return map;
  }, "index");
  const before = index(previousMobs), after = index(nextMobs);
  if (!before || !after || before.size !== after.size) return false;
  const shopId = String(details.shopEntityId || ""), oldShop = before.get(shopId), newShop = after.get(shopId);
  if (!oldShop || !newShop || String(oldShop.name || "") !== "Shopkeeper" || String(newShop.name || "") !== "Shopkeeper" || oldShop.serializedBundle === newShop.serializedBundle || !Array.isArray(oldShop.buybackItems) || oldShop.buybackItems.length > 3 || !Array.isArray(newShop.buybackItems) || newShop.buybackItems.length > 3 || oldShop.shopkeeperTurnsSinceHarmed !== newShop.shopkeeperTurnsSinceHarmed || !Number.isInteger(oldShop.shopkeeperTurnsSinceHarmed) || oldShop.shopkeeperTurnsSinceHarmed < -1 || oldShop.shopkeeperTurnsSinceHarmed > 1e5) return false;
  for (const row of oldShop.buybackItems) if (!isValidNativeSellBuybackRow(row)) return false;
  for (const [id, oldMob] of before) {
    const newMob = after.get(id);
    if (!newMob) return false;
    if (id !== shopId) {
      if (!sameNativeItemValue(itemValueWithout(oldMob, ["mobId"]), itemValueWithout(newMob, ["mobId"]))) return false;
    } else {
      if (!sameNativeItemValue(
        itemValueWithout(oldShop, ["mobId", "serializedBundle", "buybackItems"]),
        itemValueWithout(newShop, ["mobId", "serializedBundle", "buybackItems"])
      )) return false;
    }
  }
  const sold = {
    itemId: String(details.resultItemId),
    className: String(details.itemClass),
    quantity: Number(details.soldQuantity),
    level: Number(details.resultItemLevel),
    cursed: details.resultCursed,
    cursedKnown: details.resultCursedKnown,
    stackable: details.stackable,
    shopPrice: -1,
    nativeValue: Number(details.resultNativeValue),
    nativeUnitValue: Number(details.resultNativeUnitValue),
    serializedBundle: String(details.resultItemBundle)
  };
  if (!isValidNativeSellBuybackRow(sold) || !sold.serializedBundle.includes(sold.itemId) || oldShop.buybackItems.some((row) => String(row.itemId) === sold.itemId)) return false;
  const expected = [...oldShop.buybackItems, sold].slice(-3);
  return sameNativeItemValue(expected, newShop.buybackItems);
}
__name(isValidNativeSellShopkeeperMutation, "isValidNativeSellShopkeeperMutation");

// src/validators/item-state.ts
function nativeUseItemBuffMap(hero) {
  if (!hero || !Number.isInteger(hero.buffCount) || hero.buffCount < 0 || hero.buffCount > 256) return null;
  const result = /* @__PURE__ */ new Map();
  for (let i = 0; i < hero.buffCount; i++) {
    const serializedBundle = hero["buff_" + i], cooldown = Number(hero["buffCooldown_" + i]);
    if (typeof serializedBundle !== "string" || serializedBundle.length < 2 || serializedBundle.length > 2e5 || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5) return null;
    let root;
    try {
      root = JSON.parse(serializedBundle);
    } catch (_) {
      return null;
    }
    const buff = root && root.buff;
    const className = String(buff && buff.__className || "");
    if (!className || className.length > 256 || !buff || typeof buff !== "object") return null;
    const rows = result.get(className) || [];
    rows.push({ serializedBundle, cooldown, data: buff });
    result.set(className, rows);
  }
  for (const rows of result.values()) rows.sort((a, b) => String(a.serializedBundle).localeCompare(String(b.serializedBundle)) || a.cooldown - b.cooldown);
  return result;
}
__name(nativeUseItemBuffMap, "nativeUseItemBuffMap");
function nativeUseItemCombatBundleMatches(previousHero, nextHero, itemClass) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousHero?.combatBundle || ""));
    next = JSON.parse(String(nextHero?.combatBundle || ""));
  } catch (_) {
    return false;
  }
  if (!previous || typeof previous !== "object" || !next || typeof next !== "object") return false;
  const previousHasTime = Object.prototype.hasOwnProperty.call(previous, "time");
  const nextHasTime = Object.prototype.hasOwnProperty.call(next, "time");
  if (previousHasTime !== nextHasTime) return false;
  if (previousHasTime) {
    const beforeTime = Number(previous.time), afterTime = Number(next.time);
    const beforeCooldown = Number(previousHero?.cooldown), afterCooldown = Number(nextHero?.cooldown);
    if (!Number.isFinite(beforeTime) || !Number.isFinite(afterTime) || !Number.isFinite(beforeCooldown) || !Number.isFinite(afterCooldown) || afterTime < beforeTime - 0.06 || afterCooldown < beforeCooldown - 0.06 || Math.abs(afterTime - beforeTime - (afterCooldown - beforeCooldown)) > 0.06) return false;
  }
  const strip = /* @__PURE__ */ __name((value, keys) => {
    const copy = { ...value };
    for (const key of keys) delete copy[key];
    return copy;
  }, "strip");
  const inventoryKeys = ["inventory", "items", "buffs", "time"];
  const strengthPotion = itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfStrength";
  if (strengthPotion) {
    if (!Number.isInteger(previous.STR) || !Number.isInteger(next.STR) || next.STR !== previous.STR + 1) return false;
    return sameNativeItemValue(strip(previous, [...inventoryKeys, "STR"]), strip(next, [...inventoryKeys, "STR"]));
  }
  return sameNativeItemValue(strip(previous, inventoryKeys), strip(next, inventoryKeys));
}
__name(nativeUseItemCombatBundleMatches, "nativeUseItemCombatBundleMatches");
function isValidNativeUseItemBuffMutation(previous, next, action, itemClass) {
  const before = nativeUseItemBuffMap(previous), after = nativeUseItemBuffMap(next);
  if (!before || !after) return false;
  const base = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.";
  let allowed;
  const simpleFoodClasses = /* @__PURE__ */ new Set([
    "com.shatteredpixel.shatteredpixeldungeon.items.food.Food",
    "com.shatteredpixel.shatteredpixeldungeon.items.food.SmallRation",
    "com.shatteredpixel.shatteredpixeldungeon.items.food.StewedMeat",
    "com.shatteredpixel.shatteredpixeldungeon.items.food.ChargrilledMeat"
  ]);
  const meatPieClass = "com.shatteredpixel.shatteredpixeldungeon.items.food.MeatPie";
  if (action === "EAT" && simpleFoodClasses.has(itemClass)) {
    allowed = /* @__PURE__ */ new Set([base + "Hunger"]);
  } else if (action === "EAT" && itemClass === meatPieClass) {
    allowed = /* @__PURE__ */ new Set([base + "Hunger", base + "WellFed"]);
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing") {
    allowed = /* @__PURE__ */ new Set([
      base + "Healing",
      base + "Poison",
      base + "Cripple",
      base + "Weakness",
      base + "Vulnerable",
      base + "Bleeding",
      base + "Blindness",
      base + "Drowsy",
      base + "Slow",
      base + "Vertigo"
    ]);
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHaste") {
    allowed = /* @__PURE__ */ new Set([base + "Haste"]);
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfInvisibility") {
    allowed = /* @__PURE__ */ new Set([base + "Invisibility"]);
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfLevitation") {
    allowed = /* @__PURE__ */ new Set([base + "Levitation"]);
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfStrength") {
    allowed = /* @__PURE__ */ new Set();
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfPurity") {
    allowed = /* @__PURE__ */ new Set([base + "BlobImmunity"]);
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfStamina") {
    allowed = /* @__PURE__ */ new Set([base + "Stamina"]);
  } else if (action === "DRINK" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfShielding") {
    allowed = /* @__PURE__ */ new Set([base + "Barrier"]);
  } else if (action === "READ" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfRecharging") {
    allowed = /* @__PURE__ */ new Set([base + "Recharging"]);
  } else return false;
  const allClasses = /* @__PURE__ */ new Set([...before.keys(), ...after.keys()]);
  for (const name of allClasses) {
    const oldRows = before.get(name) || [], newRows = after.get(name) || [];
    if (allowed.has(name)) continue;
    if (!sameNativeItemValue(
      oldRows.map((row) => ({ serializedBundle: row.serializedBundle, cooldown: row.cooldown })),
      newRows.map((row) => ({ serializedBundle: row.serializedBundle, cooldown: row.cooldown }))
    )) return false;
  }
  const rechargingScrollRead = action === "READ" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfRecharging";
  const timedPotionBuff = {
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHaste": base + "Haste",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfInvisibility": base + "Invisibility",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfLevitation": base + "Levitation",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfPurity": base + "BlobImmunity",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfStamina": base + "Stamina"
  };
  const timedBuffName = timedPotionBuff[itemClass] || (rechargingScrollRead ? base + "Recharging" : "");
  if (action === "DRINK" && !!timedPotionBuff[itemClass] || rechargingScrollRead) {
    const oldRows = before.get(timedBuffName) || [], newRows = after.get(timedBuffName) || [];
    if (oldRows.length > 1 || newRows.length !== 1) return false;
    const nextRow = newRows[0], nextData = nextRow.data;
    const allowedFields = /* @__PURE__ */ new Set(["__className", "time", "id", "mnemonic_extended"]);
    if (Object.keys(nextData).some((key) => !allowedFields.has(key)) || !Number.isFinite(Number(nextData.time)) || !Number.isInteger(nextData.id) || Number(nextData.id) < 0 || nextData.mnemonic_extended !== void 0 && typeof nextData.mnemonic_extended !== "boolean") return false;
    const nextCooldown = Number(nextRow.cooldown), oldCooldown = Number(oldRows[0]?.cooldown || 0);
    const nativeHeroBundle = parseNativeBundleObject(next.combatBundle);
    const heroTime = Number(nativeHeroBundle?.time), heroCooldown = Number(next.cooldown);
    const actorClock = heroTime - heroCooldown;
    const expectedCooldown = Math.max(0, Number(nextData.time) - actorClock);
    const nativePotionDuration = {
      "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHaste": 20,
      "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfInvisibility": 20,
      "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfLevitation": 20,
      "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfPurity": 20,
      "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfStamina": 100
    };
    const maximumCooldown = rechargingScrollRead ? oldCooldown + 30 : Math.max(oldCooldown, nativePotionDuration[itemClass] || 20);
    if (!Number.isFinite(nextCooldown) || nextCooldown < 0 || nextCooldown > maximumCooldown + 0.05 || !Number.isFinite(heroTime) || !Number.isFinite(heroCooldown) || heroCooldown < 0 || !Number.isFinite(expectedCooldown) || Math.abs(nextCooldown - expectedCooldown) > 0.06) return false;
    if (rechargingScrollRead && Math.abs(nextCooldown - (oldRows.length === 1 ? oldCooldown + 30 : 30)) > 0.06) return false;
    if (oldRows.length === 1) {
      const oldData = oldRows[0].data;
      if (Number(nextData.id) !== Number(oldData.id)) return false;
      const stripTime = /* @__PURE__ */ __name((value) => {
        const result = { ...value };
        delete result.time;
        return result;
      }, "stripTime");
      if (!sameNativeItemValue(stripTime(oldData), stripTime(nextData))) return false;
      if (rechargingScrollRead && Math.abs(Number(nextData.time) - Number(oldData.time) - 30) > 0.06) return false;
    } else if (rechargingScrollRead && Math.abs(Number(nextData.time) - actorClock - 30) > 0.06) return false;
  }
  if (action === "EAT") {
    const name = base + "Hunger", oldRows = before.get(name) || [], newRows = after.get(name) || [];
    if (newRows.length > 1 || oldRows.length === 0 && newRows.length !== 1) return false;
    if (oldRows.length === 1 && newRows.length === 1) {
      const oldData = oldRows[0].data, newData = newRows[0].data;
      const maxFoodEnergy = itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.food.Food" ? 300 : itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.food.MeatPie" ? 900 : 150;
      if (!Number.isFinite(Number(oldData.level)) || Number(oldData.level) < 0 || Number(oldData.level) > 450 || !Number.isFinite(Number(newData.level)) || Number(newData.level) < 0 || Number(newData.level) > Number(oldData.level) || Number(oldData.level) - Number(newData.level) > maxFoodEnergy + 0.01 || !Number.isFinite(Number(oldData.partialDamage)) || !Number.isFinite(Number(newData.partialDamage)) || Number(newData.partialDamage) > Number(oldData.partialDamage) || Number(newData.partialDamage) !== Number(oldData.partialDamage)) return false;
    } else if (newRows.length === 1) {
      const data = newRows[0].data;
      if (!Number.isFinite(Number(data.level)) || Number(data.level) < 0 || Number(data.level) > 100 || !Number.isFinite(Number(data.partialDamage)) || Number(data.partialDamage) < 0 || Number(data.partialDamage) > 1) return false;
    }
  }
  if (action === "EAT" && itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.food.MeatPie") {
    const name = base + "WellFed", oldRows = before.get(name) || [], newRows = after.get(name) || [];
    if (oldRows.length > 1 || newRows.length !== 1) return false;
    const oldRow = oldRows[0] || null, newRow = newRows[0], data = newRow.data;
    const allowedFields = /* @__PURE__ */ new Set(["__className", "time", "id", "left", "mnemonic_extended"]);
    if (Object.keys(data).some((key) => !allowedFields.has(key)) || !Number.isInteger(data.id) || data.id < 0 || !Number.isFinite(Number(data.time)) || Number(data.time) < 0 || Number(data.time) > 20 || !Number.isInteger(data.left) || ![150, 450].includes(Number(data.left)) || data.mnemonic_extended !== void 0 && typeof data.mnemonic_extended !== "boolean") return false;
    const oldCooldown = Number(oldRow?.cooldown || 0), nextCooldown = Number(newRow.cooldown);
    if (!Number.isFinite(nextCooldown) || nextCooldown < 0 || nextCooldown > Math.max(oldCooldown, 20) + 0.05) return false;
    if (oldRow) {
      if (Number(data.id) !== Number(oldRow.data.id)) return false;
      const withoutLeft = /* @__PURE__ */ __name((value) => {
        const copy = { ...value };
        delete copy.left;
        return copy;
      }, "withoutLeft");
      if (!sameNativeItemValue(withoutLeft(oldRow.data), withoutLeft(data))) return false;
    }
  }
  if (itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing" && action === "DRINK") {
    const removed = [
      base + "Cripple",
      base + "Weakness",
      base + "Vulnerable",
      base + "Bleeding",
      base + "Blindness",
      base + "Drowsy",
      base + "Slow",
      base + "Vertigo"
    ];
    for (const name of removed) if ((after.get(name) || []).length !== 0) return false;
    const healing = after.get(base + "Healing") || [];
    const oldHealing = before.get(base + "Healing") || [];
    const poison = after.get(base + "Poison") || [];
    if (healing.length !== 1 || oldHealing.length > 1 || poison.length !== 0) return false;
    {
      const current = healing[0].data, old = oldHealing[0]?.data;
      const vialLevel = nativeVialOfBloodLevel(previous);
      const hpTotal = Number(previous.ht);
      const oldLeft = Number(old?.left ?? 0), oldPercent = Number(old?.percent ?? 0), oldFlat = Number(old?.flat ?? 0);
      if (vialLevel === null || !Number.isInteger(hpTotal) || hpTotal < 1 || hpTotal > 1e5 || !Number.isFinite(oldLeft) || oldLeft < 0 || oldLeft > 1e5 || !Number.isFinite(oldPercent) || oldPercent < 0 || oldPercent > 1 || !Number.isFinite(oldFlat) || oldFlat < 0 || oldFlat > 1e5) return false;
      const baseAmount = Math.trunc(Math.fround(Math.fround(0.8 * hpTotal) + 14));
      const unscaledAmount = Math.max(oldLeft, baseAmount);
      const expectedLeft = vialLevel === -1 ? unscaledAmount : Math.round(unscaledAmount * (1 + 0.125 * (vialLevel + 1)));
      const expectedPercent = Math.max(oldPercent, 0.25), expectedFlat = Math.max(oldFlat, 0);
      if (Number(current.left) !== expectedLeft || Number(current.percent) !== expectedPercent || Number(current.flat) !== expectedFlat || current.healing_limited !== (vialLevel !== -1)) return false;
    }
  }
  if (itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfShielding" && action === "DRINK") {
    const name = base + "Barrier", barriers = after.get(name) || [], oldBarriers = before.get(name) || [];
    if (barriers.length !== 1 || oldBarriers.length > 1) return false;
    const oldRow = oldBarriers[0] || null, nextRow = barriers[0];
    const oldData = oldRow?.data || null, nextData = nextRow.data;
    const oldShielding = oldData ? Number(oldData.shielding) : 0;
    const nextShielding = Number(nextData.shielding);
    const hitPoints = Number(previous.ht);
    if (!Number.isInteger(hitPoints) || hitPoints < 1 || hitPoints > 1e5 || !Number.isInteger(oldShielding) || oldShielding < 0 || oldShielding > 1e5) return false;
    const expected = Math.trunc(Math.fround(Math.fround(Math.fround(0.6) * hitPoints) + 10));
    const expectedShielding = Math.max(oldShielding, expected);
    if (!Number.isInteger(nextShielding) || nextShielding !== expectedShielding || Number(next.shielding) !== Number(previous.shielding) + expectedShielding - oldShielding) return false;
    const oldPartial = oldData ? Number(oldData.partial_lost_shield ?? 0) : 0;
    const nextPartial = Number(nextData.partial_lost_shield ?? 0);
    const expectedPartial = oldShielding <= expected ? 0 : oldPartial;
    if (!Number.isFinite(oldPartial) || oldPartial < 0 || oldPartial >= 1 || !Number.isFinite(nextPartial) || nextPartial !== expectedPartial) return false;
    if (oldData) {
      const stable = /* @__PURE__ */ __name((value) => {
        const copy = { ...value };
        delete copy.shielding;
        delete copy.partial_lost_shield;
        return copy;
      }, "stable");
      if (Number(nextData.id) !== Number(oldData.id) || Number(nextData.time) !== Number(oldData.time) || Number(nextRow.cooldown) !== Number(oldRow.cooldown) || !sameNativeItemValue(stable(oldData), stable(nextData))) return false;
    } else {
      const fields = Object.keys(nextData).sort();
      if (fields.join(",") !== "__className,id,partial_lost_shield,shielding,time" || String(nextData.__className) !== name || !Number.isInteger(nextData.id) || Number(nextData.id) < 1 || !Number.isFinite(Number(nextData.time)) || !Number.isFinite(Number(nextRow.cooldown)) || Number(nextRow.cooldown) < 0) return false;
      let combat;
      try {
        combat = JSON.parse(String(next.combatBundle || ""));
      } catch (_) {
        return false;
      }
      const actorClock = Number(combat?.time) - Number(next.cooldown);
      if (!Number.isFinite(actorClock) || Math.abs(Number(nextData.time) - actorClock) > 0.06 || Math.abs(Number(nextRow.cooldown)) > 0.06) return false;
    }
  }
  return true;
}
__name(isValidNativeUseItemBuffMutation, "isValidNativeUseItemBuffMutation");
function isNativeFoodUseSafe(hero) {
  const combat = parseNativeBundleObject(hero && hero.combatBundle);
  if (!combat) return false;
  const sideEffectTalents = /* @__PURE__ */ new Set([
    "HEARTY_MEAL",
    "IRON_STOMACH",
    "EMPOWERING_MEAL",
    "ENERGIZING_MEAL",
    "MYSTICAL_MEAL",
    "INVIGORATING_MEAL",
    "STRENGTHENING_MEAL",
    "FOCUSED_MEAL",
    "SATIATED_SPELLS",
    "ENLIGHTENING_MEAL"
  ]);
  for (let tierNumber = 1; tierNumber <= 4; tierNumber++) {
    const tier = combat["talents_tier_" + tierNumber];
    if (!tier || typeof tier !== "object" || Array.isArray(tier)) return false;
    for (const talent of sideEffectTalents) if (Number(tier[talent] || 0) > 0) return false;
  }
  const replacements = combat.replacements;
  if (!replacements || typeof replacements !== "object" || Array.isArray(replacements)) return false;
  for (const [from, to] of Object.entries(replacements)) {
    if (sideEffectTalents.has(String(from)) || sideEffectTalents.has(String(to))) return false;
  }
  return true;
}
__name(isNativeFoodUseSafe, "isNativeFoodUseSafe");
function isNativeRechargingScrollReadSafe(hero) {
  const combat = parseNativeBundleObject(hero && hero.combatBundle);
  if (!combat) return false;
  const prohibitedTalents = /* @__PURE__ */ new Set(["INSCRIBED_POWER", "INSCRIBED_STEALTH", "RECALL_INSCRIPTION"]);
  for (let tierNumber = 1; tierNumber <= 4; tierNumber++) {
    const tier = combat["talents_tier_" + tierNumber];
    if (!tier || typeof tier !== "object" || Array.isArray(tier)) return false;
    for (const talent of prohibitedTalents) if (Number(tier[talent] || 0) > 0) return false;
  }
  const replacements = combat.replacements;
  if (!replacements || typeof replacements !== "object" || Array.isArray(replacements)) return false;
  for (const [from, to] of Object.entries(replacements)) {
    if (prohibitedTalents.has(String(from)) || prohibitedTalents.has(String(to))) return false;
  }
  const buffs = nativeUseItemBuffMap(hero);
  if (!buffs) return false;
  const dispelledBuffSuffixes = [
    ".Invisibility",
    "CloakOfShadows$cloakStealth",
    "TimekeepersHourglass$timeFreeze",
    "Invisibility$Preparation",
    "Swiftthistle$TimeBubble",
    "RoundShield$GuardTracker"
  ];
  for (const className of buffs.keys()) {
    if (dispelledBuffSuffixes.some((suffix) => className.endsWith(suffix))) return false;
  }
  return true;
}
__name(isNativeRechargingScrollReadSafe, "isNativeRechargingScrollReadSafe");
function isNativePotionUseSafe(hero, itemClass) {
  const combat = parseNativeBundleObject(hero && hero.combatBundle);
  if (!combat) return false;
  const sideEffectTalents = /* @__PURE__ */ new Set(["LIQUID_WILLPOWER", "LIQUID_NATURE", "LIQUID_AGILITY"]);
  if (itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfInvisibility") {
    sideEffectTalents.add("PROTECTIVE_SHADOWS");
  }
  for (let tierNumber = 1; tierNumber <= 4; tierNumber++) {
    const tier = combat["talents_tier_" + tierNumber];
    if (!tier || typeof tier !== "object" || Array.isArray(tier)) return false;
    for (const talent of sideEffectTalents) {
      const value = tier[talent] === void 0 ? 0 : Number(tier[talent]);
      if (!Number.isFinite(value) || value < 0 || value > 2) return false;
      if (value > 0) return false;
    }
  }
  const replacements = combat.replacements;
  if (!replacements || typeof replacements !== "object" || Array.isArray(replacements)) return false;
  for (const [from, to] of Object.entries(replacements)) {
    if (sideEffectTalents.has(String(from)) || sideEffectTalents.has(String(to))) return false;
  }
  return true;
}
__name(isNativePotionUseSafe, "isNativePotionUseSafe");
function isValidNativeBuybackIntent(level, dataValue, depthValue, playerIdValue, player, heroStateValue) {
  const data = dataValue, depth = Number(depthValue), playerId = String(playerIdValue || "");
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !Array.isArray(level.mobs) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !playerId || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof heroStateValue !== "string") return false;
  const pos = Number(player.pos), shopId = String(data.shopEntityId || "");
  const itemId = String(data.buybackItemId || ""), cls = String(data.buybackItemClass || "");
  const resultId = String(data.resultItemId || ""), bundle = String(data.resultItemBundle || "");
  const price = Number(data.price), quantity = Number(data.buybackQuantity);
  if (data.from !== pos || data.to !== pos || data.targetPos !== pos || Number(data.depth) !== depth || data.branch !== 0 || !isValidStableMultiplayerId(shopId) || !isValidStableMultiplayerId(itemId) || resultId !== itemId || cls.length < 1 || cls.length > 256 || data.itemClass !== cls || !Number.isInteger(quantity) || quantity < 1 || quantity > 1e5 || !Number.isInteger(price) || price < 1 || price > 1e7 || !Number.isFinite(data.engineActionCost) || Math.abs(data.engineActionCost - 1) > 0.06 || !Number.isInteger(data.itemLevel) || data.itemLevel < -100 || data.itemLevel > 1e4 || typeof data.cursed !== "boolean" || typeof data.cursedKnown !== "boolean" || typeof data.stackable !== "boolean" || !Number.isInteger(data.nativeValue) || data.nativeValue !== price || !Number.isInteger(data.nativeUnitValue) || data.nativeUnitValue < -1 || data.nativeUnitValue > 1e7 || data.nativeUnitValue >= 0 && data.nativeUnitValue * quantity !== price || typeof bundle !== "string" || bundle.length < 1 || bundle.length > 2e5 || !bundle.includes(itemId)) return false;
  const shops = level.mobs.filter((mob) => String(mob?.entityId || "") === shopId);
  const width = Number(level.width);
  if (!Number.isInteger(width) || width < 1 || shops.length !== 1 || String(shops[0].name || "") !== "Shopkeeper" || !Array.isArray(shops[0].buybackItems) || shops[0].buybackItems.length < 1 || shops[0].buybackItems.length > 3 || !Number.isInteger(shops[0].shopkeeperTurnsSinceHarmed) || shops[0].shopkeeperTurnsSinceHarmed < -1 || shops[0].shopkeeperTurnsSinceHarmed > 1e5 || Math.max(
    Math.abs(Number(shops[0].pos) % width - pos % width),
    Math.abs(Math.floor(Number(shops[0].pos) / width) - Math.floor(pos / width))
  ) > 1 || shops[0].buybackItems.some((row2) => !isValidNativeSellBuybackRow(row2))) return false;
  const matches = shops[0].buybackItems.filter((row2) => String(row2.itemId) === itemId);
  if (matches.length !== 1) return false;
  const row = matches[0];
  if (String(row.className) !== cls || row.quantity !== quantity || row.level !== data.itemLevel || row.cursed !== data.cursed || row.cursedKnown !== data.cursedKnown || row.stackable !== data.stackable || row.shopPrice !== -1 || row.nativeValue !== price || row.nativeUnitValue !== data.nativeUnitValue || row.serializedBundle !== bundle) return false;
  let hero;
  try {
    hero = JSON.parse(heroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero?.pos) !== pos || !Number.isInteger(hero?.hp) || hero.hp <= 0 || !Number.isInteger(hero.gold) || hero.gold < price) return false;
  const inventory = parseNativeInventoryIndex(hero), economy = parseNativeItemEconomyIndex(hero);
  if (!inventory || !economy || !parseNativeQuickslotIndex(hero) || cls.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.rings.") && (() => {
    const combat = parseNativeBundleObject(hero?.combatBundle);
    if (!combat) return true;
    for (let tier = 1; tier <= 4; tier++) {
      const values = combat["talents_tier_" + tier];
      if (!values || typeof values !== "object" || Array.isArray(values)) return true;
      if (Number(values.THIEFS_INTUITION || 0) >= 2) return true;
    }
    const replacements = combat.replacements;
    return !replacements || typeof replacements !== "object" || Array.isArray(replacements) || Object.entries(replacements).some(([from, to]) => String(from) === "THIEFS_INTUITION" || String(to) === "THIEFS_INTUITION");
  })() || inventory.some((item) => String(item.itemId) === itemId) || level.heaps.some((heap) => (Array.isArray(heap.items) ? heap.items : []).some((item) => String(item?.itemId || "") === itemId)) || level.mobs.some((mob) => (Array.isArray(mob.buybackItems) ? mob.buybackItems : []).some((item) => String(item?.itemId || "") === itemId && String(mob.entityId || "") !== shopId))) return false;
  if (data.stackable && inventory.some((item) => String(item.className) === cls)) return false;
  return true;
}
__name(isValidNativeBuybackIntent, "isValidNativeBuybackIntent");
function isValidNativeBuybackInventoryMutation(previousValue, nextValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, accepted = acceptedValue;
  const id = String(details?.buybackItemId || ""), cls = String(details?.buybackItemClass || "");
  const price = Number(details?.price);
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  const beforeEconomy = parseNativeItemEconomyIndex(previous), afterEconomy = parseNativeItemEconomyIndex(next);
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!details || !accepted || accepted.actionType !== "BUYBACK" || !before || !after || !beforeEconomy || !afterEconomy || !beforeSlots || !afterSlots || accepted.shopEntityId !== details.shopEntityId || accepted.buybackItemId !== id || accepted.buybackItemClass !== cls || accepted.buybackQuantity !== details.buybackQuantity || accepted.price !== price || accepted.resultItemId !== id || accepted.itemClass !== cls || accepted.itemLevel !== details.itemLevel || accepted.cursed !== details.cursed || accepted.cursedKnown !== details.cursedKnown || accepted.stackable !== details.stackable || accepted.nativeValue !== details.nativeValue || accepted.nativeUnitValue !== details.nativeUnitValue || accepted.resultItemBundle !== details.resultItemBundle || previous.inventoryBundle === next.inventoryBundle || !Number.isInteger(previous.gold) || !Number.isInteger(next.gold) || next.gold !== previous.gold - price || next.gold < 0 || previous.hp !== next.hp || previous.ht !== next.ht || previous.pos !== next.pos || previous.shielding !== next.shielding || !Number.isFinite(Number(previous.cooldown)) || !Number.isFinite(Number(next.cooldown)) || Math.abs(Number(next.cooldown) - Number(previous.cooldown) - 1) > 0.06 || previous.alchemyEnergy !== next.alchemyEnergy || previous.notesBundle !== next.notesBundle || previous.questStateBundle !== next.questStateBundle || previous.ironKeyCount !== next.ironKeyCount || previous.crystalKeyCount !== next.crystalKeyCount || previous.wornKeyCount !== next.wornKeyCount || previous.goldenKeyCount !== next.goldenKeyCount) return false;
  const stripCombatInventory = /* @__PURE__ */ __name((hero) => {
    const combat = parseNativeBundleObject(hero?.combatBundle);
    if (!combat) return null;
    delete combat.inventory;
    delete combat.items;
    return combat;
  }, "stripCombatInventory");
  if (!sameNativeItemValue(stripCombatInventory(previous), stripCombatInventory(next))) return false;
  const oldRows = before.filter((row) => String(row.itemId) === id), newRows = after.filter((row) => String(row.itemId) === id);
  const oldValues = beforeEconomy.filter((row) => String(row.itemId) === id), newValues = afterEconomy.filter((row) => String(row.itemId) === id);
  if (oldRows.length !== 0 || oldValues.length !== 0 || newRows.length !== 1 || newValues.length !== 1) return false;
  const item = newRows[0], value = newValues[0];
  if (String(item.className) !== cls || Number(item.quantity) !== Number(details.buybackQuantity) || Number(item.level) !== Number(details.itemLevel) || item.cursed !== details.cursed || item.cursedKnown !== details.cursedKnown || item.stackable !== details.stackable || item.equipped !== false || String(item.serializedBundle) !== String(details.resultItemBundle) || String(value.className) !== cls || Number(value.quantity) !== Number(item.quantity) || Number(value.nativeValue) !== Number(details.nativeValue) || Number(value.nativeUnitValue) !== Number(details.nativeUnitValue) || value.nativeSellable !== true) return false;
  if (!sameNativeItemValue(
    before.filter((row) => String(row.itemId) !== id),
    after.filter((row) => String(row.itemId) !== id)
  )) return false;
  if (!sameNativeItemValue(
    beforeEconomy.filter((row) => String(row.itemId) !== id),
    afterEconomy.filter((row) => String(row.itemId) !== id)
  )) return false;
  const oldSlot = beforeSlots.filter((slot) => String(slot.itemId) === id);
  const newSlot = afterSlots.filter((slot) => String(slot.itemId) === id);
  if (oldSlot.length > 1 || newSlot.length > 1) return false;
  if (oldSlot.length === 0) {
    if (newSlot.length !== 0) return false;
  } else if (Number(oldSlot[0].quantity) !== 0 || newSlot.length !== 1 || Number(newSlot[0].slot) !== Number(oldSlot[0].slot) || String(newSlot[0].className) !== cls || Number(newSlot[0].quantity) !== Number(details.buybackQuantity) || String(newSlot[0].serializedBundle) !== String(details.resultItemBundle)) return false;
  const slotsWithout = /* @__PURE__ */ __name((slots) => slots.filter((slot) => String(slot.itemId) !== id).slice().sort((a, b) => Number(a.slot) - Number(b.slot)), "slotsWithout");
  return sameNativeItemValue(slotsWithout(beforeSlots), slotsWithout(afterSlots));
}
__name(isValidNativeBuybackInventoryMutation, "isValidNativeBuybackInventoryMutation");
function isValidNativeBuybackShopkeeperMutation(previousMobs, nextMobs, detailsValue, acceptedValue) {
  const details = detailsValue, accepted = acceptedValue;
  if (!Array.isArray(previousMobs) || !Array.isArray(nextMobs) || !details || !accepted || accepted.actionType !== "BUYBACK" || accepted.shopEntityId !== details.shopEntityId || accepted.buybackItemId !== details.buybackItemId || accepted.buybackItemClass !== details.buybackItemClass || accepted.buybackQuantity !== details.buybackQuantity || accepted.price !== details.price || accepted.resultItemId !== details.resultItemId || accepted.itemClass !== details.itemClass || accepted.itemLevel !== details.itemLevel || accepted.cursed !== details.cursed || accepted.cursedKnown !== details.cursedKnown || accepted.stackable !== details.stackable || accepted.nativeValue !== details.nativeValue || accepted.nativeUnitValue !== details.nativeUnitValue || accepted.resultItemBundle !== details.resultItemBundle) return false;
  const index = /* @__PURE__ */ __name((rows) => {
    const map = /* @__PURE__ */ new Map();
    for (const row of rows) {
      const id = String(row?.entityId || "");
      if (!isValidStableMultiplayerId(id) || map.has(id)) return null;
      map.set(id, row);
    }
    return map;
  }, "index");
  const before = index(previousMobs), after = index(nextMobs), shopId = String(details.shopEntityId || "");
  if (!before || !after || before.size !== after.size) return false;
  const oldShop = before.get(shopId), newShop = after.get(shopId);
  if (!oldShop || !newShop || String(oldShop.name || "") !== "Shopkeeper" || String(newShop.name || "") !== "Shopkeeper" || oldShop.serializedBundle === newShop.serializedBundle || !Array.isArray(oldShop.buybackItems) || !Array.isArray(newShop.buybackItems) || oldShop.buybackItems.length < 1 || oldShop.buybackItems.length > 3 || newShop.buybackItems.length !== oldShop.buybackItems.length - 1 || oldShop.shopkeeperTurnsSinceHarmed !== newShop.shopkeeperTurnsSinceHarmed || !Number.isInteger(oldShop.shopkeeperTurnsSinceHarmed) || oldShop.shopkeeperTurnsSinceHarmed < -1 || oldShop.shopkeeperTurnsSinceHarmed > 1e5) return false;
  for (const row of oldShop.buybackItems) if (!isValidNativeSellBuybackRow(row)) return false;
  const found = oldShop.buybackItems.filter((row) => String(row.itemId) === String(details.buybackItemId));
  if (found.length !== 1 || String(found[0].className) !== String(details.buybackItemClass) || Number(found[0].quantity) !== Number(details.buybackQuantity) || Number(found[0].nativeValue) !== Number(details.price) || String(found[0].serializedBundle) !== String(details.resultItemBundle)) return false;
  const expected = oldShop.buybackItems.filter((row) => String(row.itemId) !== String(details.buybackItemId));
  if (!sameNativeItemValue(expected, newShop.buybackItems)) return false;
  for (const [id, oldMob] of before) {
    const current = after.get(id);
    if (!current) return false;
    if (id !== shopId) {
      if (!sameNativeItemValue(itemValueWithout(oldMob, ["mobId"]), itemValueWithout(current, ["mobId"]))) return false;
    } else if (!sameNativeItemValue(
      itemValueWithout(oldShop, ["mobId", "serializedBundle", "buybackItems"]),
      itemValueWithout(newShop, ["mobId", "serializedBundle", "buybackItems"])
    )) return false;
  }
  return true;
}
__name(isValidNativeBuybackShopkeeperMutation, "isValidNativeBuybackShopkeeperMutation");
var NATIVE_SUPPORTED_POTION_STATUS_CLASS = {
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing": "PotionOfHealing",
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHaste": "PotionOfHaste",
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfInvisibility": "PotionOfInvisibility",
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfLevitation": "PotionOfLevitation",
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfStrength": "PotionOfStrength",
  // Native ExoticPotion.setKnown() marks the regular base Potion class.
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfPurity": "PotionOfPurity",
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfShielding": "PotionOfHealing",
  "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfStamina": "PotionOfHaste"
};
var NATIVE_SUPPORTED_SCROLL_STATUS_CLASS = {
  "com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfRecharging": "ScrollOfRecharging"
};
function parseNativeItemStatusBundle(value) {
  const parsed = parseNativeBundleObject(value);
  if (!parsed || Object.keys(parsed).length < 2 || Object.keys(parsed).length > 256) return null;
  for (const [key, entry] of Object.entries(parsed)) {
    if (key.length < 8 || key.length > 160) return null;
    if (key.endsWith("_label")) {
      if (typeof entry !== "string" || entry.length < 1 || entry.length > 80) return null;
    } else if (key.endsWith("_known")) {
      if (typeof entry !== "boolean") return null;
    } else return null;
  }
  return parsed;
}
__name(parseNativeItemStatusBundle, "parseNativeItemStatusBundle");
function nativeStatusTargetKey(action, itemClass) {
  if (action === "DRINK") {
    const name = NATIVE_SUPPORTED_POTION_STATUS_CLASS[itemClass];
    return name ? name + "_known" : "";
  }
  if (action === "READ") {
    const name = NATIVE_SUPPORTED_SCROLL_STATUS_CLASS[itemClass];
    return name ? name + "_known" : "";
  }
  return "";
}
__name(nativeStatusTargetKey, "nativeStatusTargetKey");
function isValidNativeItemStatusMutation(previous, next, action, itemClass) {
  const oldPotions = parseNativeItemStatusBundle(previous?.potionStatusBundle);
  const newPotions = parseNativeItemStatusBundle(next?.potionStatusBundle);
  const oldScrolls = parseNativeItemStatusBundle(previous?.scrollStatusBundle);
  const newScrolls = parseNativeItemStatusBundle(next?.scrollStatusBundle);
  if (!oldPotions || !newPotions || !oldScrolls || !newScrolls) return false;
  const compare = /* @__PURE__ */ __name((before, after, targetKey2) => {
    const oldKeys = Object.keys(before).sort(), newKeys = Object.keys(after).sort();
    if (!sameNativeItemValue(oldKeys, newKeys) || targetKey2 && !Object.prototype.hasOwnProperty.call(before, targetKey2)) return false;
    for (const key of oldKeys) {
      if (key === targetKey2) {
        if (before[key] !== true && after[key] !== true) return false;
      } else if (before[key] !== after[key]) return false;
    }
    return true;
  }, "compare");
  const targetKey = nativeStatusTargetKey(action, itemClass);
  if (action === "DRINK") return compare(oldPotions, newPotions, targetKey) && sameNativeItemValue(oldScrolls, newScrolls);
  if (action === "READ") return compare(oldScrolls, newScrolls, targetKey) && sameNativeItemValue(oldPotions, newPotions);
  return sameNativeItemValue(oldPotions, newPotions) && sameNativeItemValue(oldScrolls, newScrolls);
}
__name(isValidNativeItemStatusMutation, "isValidNativeItemStatusMutation");
function mergeNativeItemStatusState(previousValue, reportedValue, actionValue, itemClassValue) {
  let previous, reported;
  try {
    previous = typeof previousValue === "string" ? JSON.parse(previousValue) : previousValue;
    reported = typeof reportedValue === "string" ? JSON.parse(reportedValue) : reportedValue;
  } catch (_) {
    return null;
  }
  if (!previous || typeof previous !== "object" || Array.isArray(previous) || !reported || typeof reported !== "object" || Array.isArray(reported)) return null;
  const action = String(actionValue || ""), itemClass = String(itemClassValue || "");
  if (typeof reported.potionStatusBundle !== "string" || typeof reported.scrollStatusBundle !== "string" || !isValidNativeItemStatusMutation(previous, reported, action, itemClass)) return null;
  return {
    potionStatusBundle: reported.potionStatusBundle,
    scrollStatusBundle: reported.scrollStatusBundle
  };
}
__name(mergeNativeItemStatusState, "mergeNativeItemStatusState");
function isValidNativeUseItemIntent(level, dataValue, depthValue, playerIdValue, player, heroStateValue) {
  const data = dataValue, depth = Number(depthValue), playerId = String(playerIdValue || "");
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !playerId || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof heroStateValue !== "string") return false;
  const pos = Number(player.pos), id = String(data.itemId || ""), cls = String(data.itemClass || "");
  const itemAction = String(data.itemAction || "");
  if (data.from !== pos || data.to !== pos || data.targetPos !== pos || Number(data.depth) !== depth || data.branch !== 0 || id.length < 8 || id.length > 80 || cls.length < 1 || cls.length > 256 || !["DRINK", "EAT", "READ"].includes(itemAction) || data.expectedQuantity !== 1 || !Number.isInteger(data.sourceQuantityBefore) || data.sourceQuantityBefore < 1 || data.sourceQuantityBefore > 1e5 || typeof data.stackable !== "boolean" || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10) return false;
  const supportedDrink = itemAction === "DRINK" && [
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHealing",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfHaste",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfInvisibility",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfLevitation",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfStrength",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfPurity",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfStamina",
    "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfShielding"
  ].includes(cls);
  const supportedFood = itemAction === "EAT" && [
    "com.shatteredpixel.shatteredpixeldungeon.items.food.Food",
    "com.shatteredpixel.shatteredpixeldungeon.items.food.SmallRation",
    "com.shatteredpixel.shatteredpixeldungeon.items.food.StewedMeat",
    "com.shatteredpixel.shatteredpixeldungeon.items.food.ChargrilledMeat",
    "com.shatteredpixel.shatteredpixeldungeon.items.food.MeatPie"
  ].includes(cls);
  const supportedScroll = itemAction === "READ" && cls === "com.shatteredpixel.shatteredpixeldungeon.items.scrolls.ScrollOfRecharging";
  if (!supportedDrink && !supportedFood && !supportedScroll) return false;
  let hero;
  try {
    hero = JSON.parse(heroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero?.pos) !== pos || !Number.isInteger(hero?.hp) || hero.hp <= 0 || !parseNativeItemStatusBundle(hero.potionStatusBundle) || !parseNativeItemStatusBundle(hero.scrollStatusBundle)) return false;
  if (supportedScroll && !isNativeRechargingScrollReadSafe(hero)) return false;
  if (supportedFood && !isNativeFoodUseSafe(hero)) return false;
  if (supportedDrink && !isNativePotionUseSafe(hero, cls)) return false;
  if (cls === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfInvisibility") {
    let combat;
    try {
      combat = JSON.parse(String(hero.combatBundle || ""));
    } catch (_) {
      return false;
    }
    if (String(combat?.subClass || "") === "ASSASSIN") return false;
  }
  if (cls === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfLevitation") {
    const buffs = nativeUseItemBuffMap(hero);
    if (!buffs || buffs.has("com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Roots")) return false;
  }
  const inventory = parseNativeInventoryIndex(hero);
  if (!inventory || !parseNativeQuickslotIndex(hero)) return false;
  const source = inventory.filter((item) => String(item.itemId) === id);
  return source.length === 1 && String(source[0].className) === cls && Number(source[0].quantity) === Number(data.sourceQuantityBefore) && source[0].stackable === data.stackable;
}
__name(isValidNativeUseItemIntent, "isValidNativeUseItemIntent");
function isValidNativeUseItemQuickslotMutation(sourceId, itemClass, sourceQuantityBefore, stackable, sourceAfter, beforeSlots, afterSlots) {
  const oldSourceSlots = beforeSlots.filter((slot) => String(slot.itemId) === sourceId);
  const newSourceSlots = afterSlots.filter((slot) => String(slot.itemId) === sourceId);
  if (oldSourceSlots.length > 1 || newSourceSlots.length > 1) return false;
  const oldSlot = oldSourceSlots[0];
  const newSlot = newSourceSlots[0];
  if (oldSlot && String(oldSlot.className) !== itemClass) return false;
  if (sourceQuantityBefore > 1) {
    if (oldSlot) {
      if (!sourceAfter || !newSlot || Number(newSlot.slot) !== Number(oldSlot.slot) || String(newSlot.className) !== itemClass || Number(newSlot.quantity) !== sourceQuantityBefore - 1 || String(newSlot.serializedBundle) !== String(sourceAfter.serializedBundle)) return false;
    } else if (newSlot) return false;
  } else if (oldSlot) {
    if (newSlot) return false;
    const atOldIndex = afterSlots.filter((slot) => Number(slot.slot) === Number(oldSlot.slot));
    if (atOldIndex.length > 1) return false;
    if (atOldIndex.length === 1) {
      if (!stackable) return false;
      const placeholder = atOldIndex[0];
      const root = parseNativeBundleObject(placeholder.serializedBundle);
      const nativeItem = root && root.item;
      if (Number(placeholder.quantity) !== 0 || String(placeholder.className) !== itemClass || String(placeholder.itemId) === sourceId || !nativeItem || typeof nativeItem !== "object" || String(nativeItem.__className || "") !== itemClass || Number(nativeItem.quantity) !== 0 || String(nativeItem.multiplayer_item_id || "") !== String(placeholder.itemId) || Number(nativeItem.quickslotpos) !== Number(oldSlot.slot)) return false;
    }
  } else if (newSlot) return false;
  const oldIndex = oldSlot ? Number(oldSlot.slot) : -1;
  const normalize = /* @__PURE__ */ __name((slots) => slots.filter((slot) => Number(slot.slot) !== oldIndex).map((slot) => ({
    slot: slot.slot,
    itemId: slot.itemId,
    className: slot.className,
    quantity: slot.quantity,
    serializedBundle: slot.serializedBundle
  })).sort((a, b) => Number(a.slot) - Number(b.slot)), "normalize");
  return sameNativeItemValue(normalize(beforeSlots), normalize(afterSlots));
}
__name(isValidNativeUseItemQuickslotMutation, "isValidNativeUseItemQuickslotMutation");
function isValidNativeUseItemMutation(previousValue, nextValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, accepted = acceptedValue;
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  if (!details || !accepted || accepted.actionType !== "USE_ITEM" || !before || !after || accepted.itemId !== details.itemId || accepted.itemClass !== details.itemClass || accepted.itemAction !== details.itemAction || accepted.expectedQuantity !== details.expectedQuantity || accepted.sourceQuantityBefore !== details.sourceQuantityBefore || accepted.stackable !== details.stackable || !["DRINK", "EAT", "READ"].includes(String(details.itemAction)) || details.expectedQuantity !== 1 || !Number.isInteger(details.sourceQuantityBefore) || details.sourceQuantityBefore < 1 || previous.gold !== next.gold || previous.inventoryBundle === next.inventoryBundle || !nativeUseItemCombatBundleMatches(previous, next, String(details.itemClass || "")) || !mergeNativeItemStatusState(previous, next, String(details.itemAction), String(details.itemClass || "")) || !isValidNativeUseItemBuffMutation(previous, next, String(details.itemAction), String(details.itemClass || ""))) return false;
  const id = String(details.itemId || ""), cls = String(details.itemClass || "");
  const oldSource = before.filter((item) => String(item.itemId) === id);
  const newSource = after.filter((item) => String(item.itemId) === id);
  if (oldSource.length !== 1 || String(oldSource[0].className) !== cls || oldSource[0].quantity !== Number(details.sourceQuantityBefore) || oldSource[0].stackable !== details.stackable) return false;
  if (oldSource[0].quantity === 1) {
    if (newSource.length !== 0) return false;
  } else {
    if (newSource.length !== 1 || newSource[0].quantity !== oldSource[0].quantity - 1 || !sameNativeItemValue(
      itemValueWithout(oldSource[0], ["quantity", "serializedBundle", "cursedKnown"]),
      itemValueWithout(newSource[0], ["quantity", "serializedBundle", "cursedKnown"])
    ) || oldSource[0].cursedKnown && !newSource[0].cursedKnown) return false;
  }
  if (!sameNativeItemValue(
    before.filter((item) => String(item.itemId) !== id),
    after.filter((item) => String(item.itemId) !== id)
  )) return false;
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!beforeSlots || !afterSlots) return false;
  return isValidNativeUseItemQuickslotMutation(
    id,
    cls,
    Number(details.sourceQuantityBefore),
    details.stackable,
    newSource[0],
    beforeSlots,
    afterSlots
  );
}
__name(isValidNativeUseItemMutation, "isValidNativeUseItemMutation");

// src/validators/hero-buffs.ts
var NATIVE_LIFE_LINK = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink";
var NATIVE_BARRIER = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Barrier";
var NATIVE_BARRIER_PARTIAL_LOST_SHIELD = "partial_lost_shield";
var NATIVE_POISON = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison";
var NATIVE_ASCENSION_CHALLENGE = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.AscensionChallenge";
var NATIVE_MONK_ENERGY = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MonkEnergy";
var NATIVE_MONK_UNARMED_TRACKER = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MonkEnergy$MonkAbility$UnarmedAbilityTracker";
function nativeHeroBuffTickState(value) {
  let state;
  try {
    state = typeof value === "string" ? JSON.parse(value) : value;
  } catch (_) {
    return null;
  }
  if (!state || typeof state !== "object" || Array.isArray(state)) return null;
  const combat = parseNativeBundleObject(state.combatBundle);
  const heroTime = Number(combat?.time), heroCooldown = Number(state.cooldown);
  const clock = heroTime - heroCooldown;
  if (!Number.isFinite(heroTime) || !Number.isFinite(heroCooldown) || heroCooldown < 0 || heroCooldown > 1e5 || !Number.isFinite(clock) || clock < 0) return null;
  if (!Number.isInteger(state.buffCount) || state.buffCount < 0 || state.buffCount > 256) return null;
  const rows = [];
  const keys = /* @__PURE__ */ new Set();
  for (let i = 0; i < state.buffCount; i++) {
    const bundle = state["buff_" + i], cooldown = Number(state["buffCooldown_" + i]);
    const root = parseNativeBundleObject(bundle), data = root && root.buff;
    const className = String(data?.__className || ""), id = Number(data?.id), time = Number(data?.time);
    if (typeof bundle !== "string" || bundle.length < 1 || bundle.length > 2e5 || !className.startsWith("com.shatteredpixel.shatteredpixeldungeon.") || className.length > 240 || !/^[A-Za-z_$][A-Za-z0-9_.$]*$/.test(className) || !Number.isInteger(id) || id < 1 || !Number.isFinite(time) || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5 || Math.abs(cooldown - Math.max(0, time - clock)) > 0.06) return null;
    const key = className + "#" + id;
    if (keys.has(key)) return null;
    keys.add(key);
    rows.push({ className, id, time, cooldown, bundle, data });
  }
  return { state, clock, rows };
}
__name(nativeHeroBuffTickState, "nativeHeroBuffTickState");
function nativeHeroBuffLifeLinkMobActorIds(heroValue) {
  const hero = nativeHeroBuffTickState(heroValue);
  if (!hero) return null;
  const actorIds = [];
  const seen = /* @__PURE__ */ new Set();
  for (const row of hero.rows.filter((value) => value.className === NATIVE_LIFE_LINK)) {
    const actorId = Number(row.data?.object);
    if (!Number.isInteger(actorId) || actorId < 1 || actorId > 2147483647 || seen.has(actorId)) return null;
    seen.add(actorId);
    actorIds.push(actorId);
  }
  return actorIds.sort((a, b) => a - b);
}
__name(nativeHeroBuffLifeLinkMobActorIds, "nativeHeroBuffLifeLinkMobActorIds");
function nativeHeroBuffLifeLinkMobEntityIds(heroValue, levelValue, acceptedMobDamageEventsValue) {
  const actorIds = nativeHeroBuffLifeLinkMobActorIds(heroValue);
  let level = levelValue;
  try {
    if (typeof level === "string") level = JSON.parse(level);
  } catch (_) {
    return null;
  }
  const events = Array.isArray(acceptedMobDamageEventsValue) ? acceptedMobDamageEventsValue : [];
  if (!actorIds || !level || typeof level !== "object" || !Array.isArray(level.mobs) || level.mobs.length > 512 || events.length > 512) return null;
  const targets = [];
  for (const actorId of actorIds) {
    const matches = level.mobs.filter((mob) => Number(mob?.mobId) === actorId);
    let entityId = "";
    if (matches.length === 1) {
      entityId = String(matches[0]?.entityId || "");
    } else if (matches.length === 0) {
      const eventMatches = events.filter((event) => {
        if (String(event?.event_type || "") !== "CHAR_DAMAGED") return false;
        let body2;
        try {
          body2 = typeof event.payload === "string" ? JSON.parse(event.payload) : event.payload;
        } catch (_) {
          return false;
        }
        return Number(body2?.nativeActorId) === actorId && body2?.targetType === "MOB" && body2?.sourceType === "ENVIRONMENT" && body2?.sourceClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink";
      });
      if (eventMatches.length !== 1) return null;
      let body;
      try {
        body = typeof eventMatches[0].payload === "string" ? JSON.parse(eventMatches[0].payload) : eventMatches[0].payload;
      } catch (_) {
        return null;
      }
      entityId = String(body?.targetId || "");
    } else return null;
    if (!/^[A-Za-z0-9._:-]{8,80}$/.test(entityId) || targets.includes(entityId)) return null;
    targets.push(entityId);
  }
  return targets.sort();
}
__name(nativeHeroBuffLifeLinkMobEntityIds, "nativeHeroBuffLifeLinkMobEntityIds");
function nativeHeroBuffTickRowsByKey(rows) {
  return new Map(rows.map((row) => [row.className + "#" + row.id, row]));
}
__name(nativeHeroBuffTickRowsByKey, "nativeHeroBuffTickRowsByKey");
function nativeVialOfBloodLevel(heroValue) {
  const inventory = parseNativeInventoryIndex(heroValue);
  if (!inventory) return null;
  const className = "com.shatteredpixel.shatteredpixeldungeon.items.trinkets.VialOfBlood";
  const rows = inventory.filter((row2) => String(row2.className) === className);
  if (rows.length > 1) return null;
  if (rows.length === 0) return -1;
  const row = rows[0], decoded = nativeItemBundleData(row);
  if (!decoded || row.quantity !== 1 || !Number.isInteger(row.level) || row.level < 0 || row.level > 3 || String(decoded.item.__className || "") !== className || String(decoded.item.multiplayer_item_id || "") !== String(row.itemId) || Number(decoded.item.quantity) !== 1 || Number(decoded.item.level) !== Number(row.level)) return null;
  return Number(row.level);
}
__name(nativeVialOfBloodLevel, "nativeVialOfBloodLevel");
function nativeVialOfBloodMaxHealPerTurn(heroValue) {
  const level = nativeVialOfBloodLevel(heroValue), ht = Number(heroValue?.ht);
  if (level === null || !Number.isInteger(ht) || ht < 1 || ht > 1e5) return null;
  if (level === -1) return ht;
  switch (level) {
    case 0:
      return 4 + Math.round(Math.fround(0.15 * ht));
    case 1:
      return 3 + Math.round(Math.fround(0.1 * ht));
    case 2:
      return 2 + Math.round(Math.fround(0.07 * ht));
    case 3:
      return 1 + Math.round(Math.fround(0.05 * ht));
    default:
      return null;
  }
}
__name(nativeVialOfBloodMaxHealPerTurn, "nativeVialOfBloodMaxHealPerTurn");
var NATIVE_WAND_CHARGER = "com.shatteredpixel.shatteredpixeldungeon.items.wands.Wand$Charger";
var NATIVE_BLOCK_BUFF = "com.shatteredpixel.shatteredpixeldungeon.items.weapon.enchantments.Blocking$BlockBuff";
var NATIVE_WARRIOR_SHIELD = "com.shatteredpixel.shatteredpixeldungeon.items.BrokenSeal$WarriorShield";
var NATIVE_ASCEND_BUFF = "com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.cleric.AscendedForm$AscendBuff";
var NATIVE_DIVINE_SHIELD = "com.shatteredpixel.shatteredpixeldungeon.actors.hero.spells.DivineIntervention$DivineShield";
var NATIVE_BERSERK_BUFF = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Berserk";
var NATIVE_WAND_PREFIX = "com.shatteredpixel.shatteredpixeldungeon.items.wands.";
var NATIVE_RING_OF_ENERGY = "com.shatteredpixel.shatteredpixeldungeon.items.rings.RingOfEnergy";
var NATIVE_ENERGY_BUFF = NATIVE_RING_OF_ENERGY + "$Energy";
var NATIVE_LOCKED_FLOOR = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LockedFloor";
var NATIVE_HOLD_FAST = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.HoldFast";
function scrubNativeWandChargeValue(value, itemId) {
  let matches = 0;
  const visit = /* @__PURE__ */ __name((node) => {
    if (!node || typeof node !== "object") return;
    if (Array.isArray(node)) {
      for (const child of node) visit(child);
      return;
    }
    if (String(node.__className || "").startsWith(NATIVE_WAND_PREFIX) && String(node.multiplayer_item_id || "") === itemId) {
      delete node.curCharges;
      delete node.partialCharge;
      matches++;
    }
    for (const child of Object.values(node)) visit(child);
  }, "visit");
  visit(value);
  return matches;
}
__name(scrubNativeWandChargeValue, "scrubNativeWandChargeValue");
function nativeWandStableInventoryRows(heroValue, itemId) {
  const rows = parseNativeInventoryIndex(heroValue);
  if (!rows) return null;
  const targets = rows.filter((row) => String(row.itemId) === itemId);
  if (targets.length !== 1) return null;
  for (const row of rows) {
    const bundle = parseNativeBundleObject(row.serializedBundle);
    if (!bundle) return null;
    const matches = scrubNativeWandChargeValue(bundle, itemId);
    if (String(row.itemId) === itemId ? matches !== 1 : matches > 1) return null;
    row.serializedBundle = bundle;
  }
  return rows;
}
__name(nativeWandStableInventoryRows, "nativeWandStableInventoryRows");
function nativeHeroBuffTickStableState(stateValue, ignoredWandItemId = "", ignoreNativeDeathExperience = false) {
  const state = { ...stateValue };
  delete state.hp;
  delete state.shielding;
  delete state.cooldown;
  delete state.buffCount;
  for (const key of Object.keys(state)) if (/^buff_\d+$/.test(key) || /^buffCooldown_\d+$/.test(key)) delete state[key];
  const combat = parseNativeBundleObject(state.combatBundle);
  if (!combat) return null;
  delete combat.buffs;
  delete combat.HP;
  delete combat.HT;
  delete combat.pos;
  if (ignoreNativeDeathExperience) delete combat.exp;
  if (ignoredWandItemId) scrubNativeWandChargeValue(combat, ignoredWandItemId);
  state.combatBundle = combat;
  if (ignoredWandItemId) {
    const inventoryBundle = parseNativeBundleObject(state.inventoryBundle);
    if (!inventoryBundle || scrubNativeWandChargeValue(inventoryBundle, ignoredWandItemId) !== 1) return null;
    state.inventoryBundle = inventoryBundle;
    const inventoryRows = nativeWandStableInventoryRows(state, ignoredWandItemId);
    if (!inventoryRows) return null;
    state.inventoryItemsJson = inventoryRows;
  }
  return state;
}
__name(nativeHeroBuffTickStableState, "nativeHeroBuffTickStableState");
function nativeBuffTickRegenerationOn(level, rows) {
  const levelClass = String(level?.levelClass || "");
  if (!levelClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.levels.")) return null;
  if (levelClass === "com.shatteredpixel.shatteredpixeldungeon.levels.VaultLevel" || levelClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.levels.VaultLevel$")) return false;
  const locked = rows.filter((row) => row.className === NATIVE_LOCKED_FLOOR);
  if (locked.length > 1) return null;
  if (locked.length === 0) return true;
  const left = Number(locked[0].data.left);
  return Number.isFinite(left) ? left >= 1 : null;
}
__name(nativeBuffTickRegenerationOn, "nativeBuffTickRegenerationOn");
function validateNativeLifeLinkDeathRewardTransition(beforeValue, afterValue, dataValue, acceptedEventsValue, deadActorIdsValue, levelValue) {
  const data = dataValue;
  const before = nativeHeroBuffTickState(beforeValue);
  const after = nativeHeroBuffTickState(afterValue);
  if (!before || !after || !data || typeof data !== "object") return null;
  const deadActorIds = deadActorIdsValue === void 0 ? [] : deadActorIdsValue;
  if (!Array.isArray(deadActorIds) || deadActorIds.length > 512) return null;
  if (deadActorIds.length === 0) {
    return { allowExperienceChange: false, allowMonkEnergyChange: false };
  }
  if (data.buffClass !== NATIVE_POISON || !Array.isArray(acceptedEventsValue) || acceptedEventsValue.length > 512) return null;
  const baseline = Number(data.sequenceBefore);
  if (!Number.isSafeInteger(baseline) || baseline < 0) return null;
  const linkedActors = new Set(before.rows.filter((row) => row.className === NATIVE_LIFE_LINK).map((row) => Number(row.data?.object)));
  const dead = /* @__PURE__ */ new Set();
  for (const value of deadActorIds) {
    const actorId = Number(value);
    if (!Number.isInteger(actorId) || actorId < 1 || dead.has(actorId) || !linkedActors.has(actorId)) return null;
    dead.add(actorId);
  }
  const eventsByActor = /* @__PURE__ */ new Map();
  const senderIds = /* @__PURE__ */ new Set();
  for (const event of acceptedEventsValue) {
    const sequence = Number(event?.sequence);
    if (String(event?.event_type || "") !== "CHAR_DAMAGED" || !Number.isSafeInteger(sequence) || sequence <= baseline) continue;
    const senderId = String(event?.sender_id || "");
    if (!senderId) return null;
    let body;
    try {
      body = typeof event.payload === "string" ? JSON.parse(event.payload) : event.payload;
    } catch (_) {
      return null;
    }
    const actorId = Number(body?.nativeActorId);
    if (body?.sourceType !== "ENVIRONMENT" || body?.sourceClass !== NATIVE_LIFE_LINK || body?.targetType !== "MOB" || Number(body?.targetHp) !== 0 || !dead.has(actorId)) continue;
    if (eventsByActor.has(actorId)) return null;
    eventsByActor.set(actorId, { sequence, body, senderId });
    senderIds.add(senderId);
  }
  if (eventsByActor.size !== dead.size || senderIds.size !== 1) return null;
  const beforeCombat = parseNativeBundleObject(before.state.combatBundle);
  const afterCombat = parseNativeBundleObject(after.state.combatBundle);
  const heroLevel = Number(beforeCombat?.lvl), expBefore = Number(beforeCombat?.exp);
  const expAfter = Number(afterCombat?.exp), levelAfter = Number(afterCombat?.lvl);
  if (!beforeCombat || !afterCombat || !Number.isInteger(heroLevel) || heroLevel < 1 || heroLevel > 30 || !Number.isInteger(expBefore) || expBefore < 0 || expBefore >= 5 + heroLevel * 5 || levelAfter !== heroLevel || !Number.isInteger(expAfter) || expAfter < 0) return null;
  const hasAscensionChallenge = before.rows.some((row) => row.className === NATIVE_ASCENSION_CHALLENGE);
  const orderedEvents = Array.from(eventsByActor.values()).sort((a, b) => a.sequence - b.sequence);
  let expectedExpGain = 0;
  for (const match of orderedEvents) {
    const event = match.body;
    const rewardClassName = String(event.nativeMobRewardClassName || "");
    const rewardEligible = event.nativeMobRewardEligible;
    const rewardExp = Number(event.nativeMobRewardExp);
    const rewardMaxLevel = Number(event.nativeMobRewardMaxLevel);
    const rewardSpawningWeight = Number(event.nativeMobRewardSpawningWeight);
    const rewardMonkEnergy = Number(event.nativeMobRewardMonkEnergy);
    const beforeMob = parseNativeBundleObject(event.nativeMobBundleBefore)?.mob;
    if (typeof rewardEligible !== "boolean" || !Number.isInteger(rewardExp) || rewardExp < 0 || rewardExp > 1e5 || !Number.isInteger(rewardMaxLevel) || rewardMaxLevel < -1 || rewardMaxLevel > 1e3 || !Number.isFinite(rewardSpawningWeight) || rewardSpawningWeight < 0 || rewardSpawningWeight > 1e4 || ![0.5, 1, 3, 5].includes(rewardMonkEnergy) || !beforeMob || rewardClassName !== String(beforeMob.__className || "") || Number(beforeMob.id) !== Number(event.nativeActorId)) return null;
    if (!rewardEligible) continue;
    let mobExp = heroLevel <= rewardMaxLevel ? rewardExp : 0;
    if (mobExp === 0 && hasAscensionChallenge && rewardMaxLevel > 0 && rewardExp > 0 && heroLevel < 30) {
      mobExp = Math.round(Math.fround(10 * Math.fround(rewardSpawningWeight)));
    }
    expectedExpGain += mobExp;
    if (expectedExpGain > 1e6) return null;
  }
  const expectedExpAfter = expBefore + expectedExpGain;
  if (expectedExpAfter >= 5 + heroLevel * 5 || expAfter !== expectedExpAfter) return null;
  const isMonk = String(beforeCombat.subClass || "") === "MONK";
  const eligibleMonkDeaths = orderedEvents.filter((match) => match.body.nativeMobRewardEligible === true);
  let allowMonkEnergyChange = false;
  if (isMonk && eligibleMonkDeaths.length > 0) {
    const unencumberedSpirit = nativeEquipmentTalentPoints(beforeCombat, "UNENCUMBERED_SPIRIT");
    if (!Number.isInteger(unencumberedSpirit) || unencumberedSpirit < 0 || unencumberedSpirit > 3 || unencumberedSpirit > 0 || before.rows.some((row) => row.className === NATIVE_MONK_UNARMED_TRACKER)) return null;
    const regenerationOn = nativeBuffTickRegenerationOn(levelValue, before.rows);
    if (regenerationOn === null) return null;
    const beforeEnergyRows = before.rows.filter((row) => row.className === NATIVE_MONK_ENERGY);
    const afterEnergyRows = after.rows.filter((row) => row.className === NATIVE_MONK_ENERGY);
    if (beforeEnergyRows.length > 1 || afterEnergyRows.length !== 1) return null;
    const energyCap = Math.max(10, 5 + Math.floor(heroLevel / 2));
    let expectedEnergy = beforeEnergyRows.length === 1 ? Number(beforeEnergyRows[0].data.energy) : 0;
    if (!Number.isFinite(expectedEnergy) || expectedEnergy < 0 || expectedEnergy > energyCap) return null;
    if (regenerationOn) {
      for (const match of eligibleMonkDeaths) {
        expectedEnergy = Math.min(energyCap, expectedEnergy + Number(match.body.nativeMobRewardMonkEnergy));
      }
    }
    const afterEnergy = afterEnergyRows[0];
    if (!Number.isFinite(Number(afterEnergy.data.energy)) || Math.abs(Number(afterEnergy.data.energy) - expectedEnergy) > 1e-4 || !Number.isFinite(Number(afterEnergy.data.cooldown)) || Number(afterEnergy.data.cooldown) !== 0) return null;
    if (beforeEnergyRows.length === 1) {
      const priorEnergy = beforeEnergyRows[0];
      const beforeData = { ...priorEnergy.data }, afterData = { ...afterEnergy.data };
      delete beforeData.energy;
      delete afterData.energy;
      if (afterEnergy.id !== priorEnergy.id || afterEnergy.time !== priorEnergy.time || afterEnergy.cooldown !== priorEnergy.cooldown || !sameNativeItemValue(beforeData, afterData)) return null;
    } else if (afterEnergy.id < 1 || afterEnergy.time < 0 || afterEnergy.cooldown < 0) {
      return null;
    }
    allowMonkEnergyChange = true;
  } else {
    const beforeEnergyRows = before.rows.filter((row) => row.className === NATIVE_MONK_ENERGY);
    const afterEnergyRows = after.rows.filter((row) => row.className === NATIVE_MONK_ENERGY);
    if (beforeEnergyRows.length !== afterEnergyRows.length || beforeEnergyRows.some((row) => {
      const next = afterEnergyRows.find((candidate) => candidate.id === row.id);
      return !next || row.bundle !== next.bundle || row.cooldown !== next.cooldown;
    })) return null;
  }
  return {
    allowExperienceChange: expectedExpGain > 0,
    allowMonkEnergyChange
  };
}
__name(validateNativeLifeLinkDeathRewardTransition, "validateNativeLifeLinkDeathRewardTransition");
function validateNativeLifeLinkEnvironmentDeathRewardTransition(beforeValue, afterValue, acceptedEventsValue, deadActorIdsValue, sequenceBeforeValue, levelValue) {
  const before = nativeHeroBuffTickState(beforeValue);
  const after = nativeHeroBuffTickState(afterValue);
  const deadActorIds = deadActorIdsValue;
  const sequenceBefore = Number(sequenceBeforeValue);
  if (!before || !after || !Array.isArray(deadActorIds) || deadActorIds.length > 512 || !Number.isSafeInteger(sequenceBefore) || sequenceBefore < 0 || Number(before.state.hp) <= 0 || Number(after.state.hp) !== 0 || Number(before.state.ht) !== Number(after.state.ht) || Number(before.state.pos) !== Number(after.state.pos) || Number(after.state.shielding) < 0 || Number(after.state.shielding) > Number(before.state.shielding) || Math.abs(after.clock - before.clock) > 0.06 || Number(after.state.cooldown) !== Number(before.state.cooldown)) return null;
  const contract = validateNativeLifeLinkDeathRewardTransition(
    beforeValue,
    afterValue,
    { buffClass: NATIVE_POISON, sequenceBefore },
    acceptedEventsValue,
    deadActorIds,
    levelValue
  );
  if (!contract) return null;
  const stableBefore = nativeHeroBuffTickStableState(before.state, "", contract.allowExperienceChange);
  const stableAfter = nativeHeroBuffTickStableState(after.state, "", contract.allowExperienceChange);
  if (!stableBefore || !stableAfter || !sameNativeItemValue(stableBefore, stableAfter)) return null;
  const oldRows = nativeHeroBuffTickRowsByKey(before.rows);
  const newRows = nativeHeroBuffTickRowsByKey(after.rows);
  const dead = /* @__PURE__ */ new Set();
  for (const value of deadActorIds) {
    const actorId = Number(value);
    if (!Number.isInteger(actorId) || actorId < 1 || dead.has(actorId)) return null;
    dead.add(actorId);
  }
  const detached = /* @__PURE__ */ new Set();
  const damageSideEffectRemovals = /* @__PURE__ */ new Set([
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Drowsy",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Frost",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MagicalSleep"
  ]);
  const damageProduced = Number(after.state.hp) < Number(before.state.hp) || Number(after.state.shielding) < Number(before.state.shielding);
  for (const [key, row] of oldRows) {
    const next = newRows.get(key);
    if (row.className === NATIVE_LIFE_LINK && !next) {
      const actorId = Number(row.data?.object);
      if (!dead.has(actorId) || detached.has(actorId)) return null;
      detached.add(actorId);
      continue;
    }
    if (row.className === NATIVE_MONK_ENERGY && contract.allowMonkEnergyChange) continue;
    if ([
      "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm",
      "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror",
      "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Dread"
    ].includes(row.className) && isValidNativeDamageRecoveryBuffTransition(row, next)) continue;
    if (!next && damageProduced && damageSideEffectRemovals.has(row.className)) continue;
    if (!next || row.bundle !== next.bundle || row.cooldown !== next.cooldown) return null;
  }
  for (const [key, row] of newRows) {
    if (oldRows.has(key)) continue;
    if (!(contract.allowMonkEnergyChange && row.className === NATIVE_MONK_ENERGY)) return null;
  }
  if (detached.size !== dead.size || Array.from(dead).some((actorId) => !detached.has(actorId))) return null;
  return contract;
}
__name(validateNativeLifeLinkEnvironmentDeathRewardTransition, "validateNativeLifeLinkEnvironmentDeathRewardTransition");
function mergeNativeLifeLinkDeathExperienceBundle(beforeValue, reportedValue, allowExperienceChange) {
  const before = parseNativeBundleObject(beforeValue);
  const reported = parseNativeBundleObject(reportedValue);
  const beforeExp = Number(before?.exp), reportedExp = Number(reported?.exp);
  if (!before || !reported || typeof allowExperienceChange !== "boolean" || !Number.isInteger(beforeExp) || beforeExp < 0 || !Number.isInteger(reportedExp) || reportedExp < 0 || reportedExp < beforeExp) return null;
  const beforeWithoutExp = { ...before }, reportedWithoutExp = { ...reported };
  for (const key of ["exp", "HP", "HT", "pos", "buffs"]) {
    delete beforeWithoutExp[key];
    delete reportedWithoutExp[key];
  }
  if (!sameNativeItemValue(beforeWithoutExp, reportedWithoutExp) || !allowExperienceChange && reportedExp !== beforeExp) return null;
  return JSON.stringify({ ...before, exp: allowExperienceChange ? reportedExp : beforeExp });
}
__name(mergeNativeLifeLinkDeathExperienceBundle, "mergeNativeLifeLinkDeathExperienceBundle");
function nativeWandRingChargeMultiplier(hero, inventory, rows) {
  const magicImmune = rows.some((row) => row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MagicImmune");
  if (magicImmune) return 1;
  if (rows.some((row) => row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Degrade" || row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.hero.spells.SpiritForm$SpiritFormBuff")) return null;
  const energyItems = inventory.filter((row) => String(row.className) === NATIVE_RING_OF_ENERGY && row.equipped === true);
  const energyBuffs = rows.filter((row) => row.className === NATIVE_ENERGY_BUFF);
  if (energyItems.length !== energyBuffs.length || energyItems.length > 2) return null;
  const enhanced = rows.some((row) => row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.EnhancedRings");
  let bonus = 0;
  for (const ring of energyItems) {
    const decoded = nativeItemBundleData(ring);
    if (!decoded || String(decoded.item.__className || "") !== NATIVE_RING_OF_ENERGY || String(decoded.item.multiplayer_item_id || "") !== String(ring.itemId) || !Number.isInteger(ring.level) || typeof ring.cursed !== "boolean") return null;
    const buffedLevel = Number(ring.level) + (enhanced ? 1 : 0);
    bonus += ring.cursed ? Math.min(0, buffedLevel - 2) : buffedLevel + 1;
  }
  const multiplier = Math.fround(Math.pow(1.175, bonus));
  const combat = parseNativeBundleObject(hero.combatBundle);
  if (!combat) return null;
  const heroClass = String(combat.class || "");
  const lightReading = heroClass === "CLERIC" ? 0 : nativeEquipmentTalentPoints(combat, "LIGHT_READING");
  if (!Number.isInteger(lightReading) || lightReading < 0 || lightReading > 3) return null;
  if (lightReading === 0) return multiplier;
  const talentFactor = Math.fround(1 + Math.fround(Math.fround(0.2 * lightReading) / 3));
  return Math.fround(multiplier * talentFactor);
}
__name(nativeWandRingChargeMultiplier, "nativeWandRingChargeMultiplier");
function nativeWandChargerInventoryDelta(beforeHero, afterHero, itemId) {
  const beforeInventory = parseNativeInventoryIndex(beforeHero);
  const afterInventory = parseNativeInventoryIndex(afterHero);
  const beforeStableInventory = nativeWandStableInventoryRows(beforeHero, itemId);
  const afterStableInventory = nativeWandStableInventoryRows(afterHero, itemId);
  if (!beforeInventory || !afterInventory || !beforeStableInventory || !afterStableInventory) return null;
  const oldRows = beforeInventory.filter((row) => String(row.itemId) === itemId);
  const newRows = afterInventory.filter((row) => String(row.itemId) === itemId);
  if (oldRows.length !== 1 || newRows.length !== 1) return null;
  const oldRow = oldRows[0], newRow = newRows[0];
  if (!String(oldRow.className || "").startsWith(NATIVE_WAND_PREFIX) || !sameNativeItemValue(itemValueWithout(oldRow, ["serializedBundle"]), itemValueWithout(newRow, ["serializedBundle"])) || !sameNativeItemValue(
    beforeStableInventory.filter((row) => String(row.itemId) !== itemId),
    afterStableInventory.filter((row) => String(row.itemId) !== itemId)
  )) return null;
  const oldBundle = nativeItemBundleData(oldRow), newBundle = nativeItemBundleData(newRow);
  if (!oldBundle || !newBundle || String(oldBundle.item.__className || "") !== String(oldRow.className) || String(newBundle.item.__className || "") !== String(newRow.className) || String(oldBundle.item.multiplayer_item_id || "") !== itemId || String(newBundle.item.multiplayer_item_id || "") !== itemId) return null;
  const oldItem = oldBundle.item, newItem = newBundle.item;
  if (!sameNativeItemValue(itemValueWithout(oldBundle.root, ["item"]), itemValueWithout(newBundle.root, ["item"])) || !sameNativeItemValue(
    itemValueWithout(oldItem, ["curCharges", "partialCharge"]),
    itemValueWithout(newItem, ["curCharges", "partialCharge"])
  )) return null;
  const maxCharges = Number(oldItem.maxCharges), oldCharges = Number(oldItem.curCharges), newCharges = Number(newItem.curCharges);
  const oldPartial = Number(oldItem.partialCharge), newPartial = Number(newItem.partialCharge);
  if (!Number.isInteger(maxCharges) || maxCharges < 1 || maxCharges > 10 || !Number.isInteger(oldCharges) || oldCharges < 0 || oldCharges > maxCharges || !Number.isInteger(newCharges) || newCharges < 0 || newCharges > maxCharges || !Number.isFinite(oldPartial) || oldPartial < 0 || oldPartial >= 1 || !Number.isFinite(newPartial) || newPartial < 0 || newPartial >= 1 || oldCharges === maxCharges && oldPartial !== 0) return null;
  const oldEconomy = parseNativeItemEconomyIndex(beforeHero), newEconomy = parseNativeItemEconomyIndex(afterHero);
  if (oldEconomy === null !== (newEconomy === null) || oldEconomy && newEconomy && !sameNativeItemValue(oldEconomy, newEconomy)) return null;
  const oldSlots = parseNativeQuickslotIndex(beforeHero), newSlots = parseNativeQuickslotIndex(afterHero);
  if (!oldSlots || !newSlots || oldSlots.length !== newSlots.length) return null;
  const slotsWithoutWand = /* @__PURE__ */ __name((slots) => slots.filter((row) => String(row.itemId) !== itemId), "slotsWithoutWand");
  if (!sameNativeItemValue(slotsWithoutWand(oldSlots), slotsWithoutWand(newSlots))) return null;
  const oldWandSlots = oldSlots.filter((row) => String(row.itemId) === itemId);
  const newWandSlots = newSlots.filter((row) => String(row.itemId) === itemId);
  if (oldWandSlots.length !== newWandSlots.length || oldWandSlots.length > 1) return null;
  if (oldWandSlots.length === 1 && (oldWandSlots[0].slot !== newWandSlots[0].slot || String(newWandSlots[0].serializedBundle) !== String(newRow.serializedBundle))) return null;
  return { before: oldRow, after: newRow, beforeItem: oldItem, afterItem: newItem, inventory: beforeInventory };
}
__name(nativeWandChargerInventoryDelta, "nativeWandChargerInventoryDelta");
function isValidNativeWandChargerTick(before, after, source, result, data, level) {
  const itemId = String(data?.wandItemId || "");
  const beforeState = before?.state, afterState = after?.state;
  if (!beforeState || !afterState || !Array.isArray(before.rows) || !result || itemId.length < 8 || itemId.length > 80 || String(source.data.multiplayer_wand_item_id || "") !== itemId || !Number.isFinite(Number(source.data.multiplayer_scale_factor)) || !Number.isFinite(Number(source.time)) || source.time > before.clock + 0.06 || Math.abs(result.time - source.time - 1) > 0.1 || Number(afterState.hp) !== Number(beforeState.hp) || Number(afterState.shielding) !== Number(beforeState.shielding)) return false;
  const sourceFields = { ...source.data }, resultFields = { ...result.data };
  for (const fields of [sourceFields, resultFields]) {
    delete fields.__className;
    delete fields.id;
    delete fields.time;
  }
  if (!result.data || !sameNativeItemValue(sourceFields, resultFields)) return false;
  const delta = nativeWandChargerInventoryDelta(beforeState, afterState, itemId);
  if (!delta) return false;
  const { beforeItem, afterItem, inventory, before: oldRow } = delta;
  const expectedScale = oldRow.containerId && oldRow.containerId !== "BACKPACK" && inventory.some((row) => String(row.itemId) === String(oldRow.containerId) && String(row.className) === "com.shatteredpixel.shatteredpixeldungeon.items.bags.MagicalHolster") ? 0.85 : 0.875;
  const scale = Number(source.data.multiplayer_scale_factor);
  if (Math.abs(scale - expectedScale) > 1e-4) return false;
  const currentCharges = Number(beforeItem.curCharges), maxCharges = Number(beforeItem.maxCharges);
  let expectedPartial = Number(beforeItem.partialCharge);
  let expectedCharges = currentCharges;
  const magicImmune = before.rows.some((row) => row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MagicImmune");
  if (currentCharges < maxCharges && !magicImmune) {
    const regenerationOn = nativeBuffTickRegenerationOn(level, before.rows);
    if (regenerationOn === null) return false;
    if (regenerationOn) {
      const missing = Math.max(0, maxCharges - currentCharges);
      const turnsToCharge = Math.fround(10 + 40 * Math.pow(scale, missing));
      const ringMultiplier = nativeWandRingChargeMultiplier(beforeState, beforeHeroInventory(beforeState), before.rows);
      if (ringMultiplier === null) return false;
      const baseCharge = Math.fround(Math.fround(1 / turnsToCharge) * ringMultiplier);
      expectedPartial = Math.fround(expectedPartial + baseCharge);
    }
    for (const recharging of before.rows.filter((row) => row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Recharging")) {
      if (recharging.cooldown > 0) {
        const remainder = Math.min(1, recharging.cooldown);
        expectedPartial = Math.fround(expectedPartial + Math.fround(0.25 * remainder));
      }
    }
  }
  while (expectedPartial >= 1 && expectedCharges < maxCharges) {
    expectedPartial = Math.fround(expectedPartial - 1);
    expectedCharges++;
  }
  if (expectedCharges === maxCharges) expectedPartial = 0;
  return Number(afterItem.curCharges) === expectedCharges && Math.abs(Number(afterItem.partialCharge) - expectedPartial) <= 1e-3;
}
__name(isValidNativeWandChargerTick, "isValidNativeWandChargerTick");
function beforeHeroInventory(state) {
  return parseNativeInventoryIndex(state) || [];
}
__name(beforeHeroInventory, "beforeHeroInventory");
function isValidNativeBlockBuffTick(before, after, source, result) {
  if (!before?.state || !after?.state || !Array.isArray(before.rows)) {
    return { valid: false, allowHoldFastRemoval: false };
  }
  const oldData = source.data, nextData = result?.data;
  const left = Number(oldData.left), shielding = Number(oldData.shielding);
  if (!Number.isFinite(left) || left <= 0 || left > 5.01 || !Number.isInteger(shielding) || shielding < 0 || shielding > 1e5 || source.time > before.clock + 0.06) return { valid: false, allowHoldFastRemoval: false };
  const holdFast = before.rows.filter((row) => row.className === NATIVE_HOLD_FAST);
  if (holdFast.length > 1) return { valid: false, allowHoldFastRemoval: false };
  let factor = 1, allowHoldFastRemoval = false;
  if (holdFast.length === 1) {
    const holdPos = Number(holdFast[0].data.pos), heroPos = Number(before.state.pos);
    if (!Number.isInteger(holdPos)) return { valid: false, allowHoldFastRemoval: false };
    if (holdPos !== heroPos) allowHoldFastRemoval = true;
    else {
      const combat = parseNativeBundleObject(before.state.combatBundle);
      if (!combat) return { valid: false, allowHoldFastRemoval: false };
      const points = nativeEquipmentTalentPoints(combat, "HOLD_FAST");
      factor = points === 1 ? 0.5 : points === 2 ? 0.25 : points === 3 ? 0 : 1;
    }
  }
  const expectedLeft = Math.fround(left - factor);
  const expired = expectedLeft <= 0;
  const hpStable = Number(after.state.hp) === Number(before.state.hp);
  const expectedShield = expired ? Number(before.state.shielding) - shielding : Number(before.state.shielding);
  if (!hpStable || Number(after.state.shielding) !== expectedShield) return { valid: false, allowHoldFastRemoval: false };
  if (expired) {
    if (result) return { valid: false, allowHoldFastRemoval: false };
  } else {
    if (!result || Math.abs(result.time - source.time - 1) > 0.1 || Math.abs(Number(nextData.left) - expectedLeft) > 1e-3 || Number(nextData.shielding) !== shielding) return { valid: false, allowHoldFastRemoval: false };
    const oldFields = { ...oldData }, newFields = { ...nextData };
    for (const fields of [oldFields, newFields]) {
      delete fields.__className;
      delete fields.id;
      delete fields.time;
      delete fields.left;
    }
    if (!sameNativeItemValue(oldFields, newFields)) return { valid: false, allowHoldFastRemoval: false };
  }
  return { valid: true, allowHoldFastRemoval };
}
__name(isValidNativeBlockBuffTick, "isValidNativeBlockBuffTick");
function isValidNativeWarriorShieldTick(before, after, source, result, level) {
  const old = source.data, next = result?.data;
  if (!before?.state || !after?.state || !Array.isArray(before.rows)) return false;
  const shielding = Number(old.shielding), cooldown = Number(old.cooldown);
  const turnsSinceEnemies = Number(old.turns_since_enemies), initialShield = Number(old.initial_shield);
  if (shielding !== 0 || !Number.isInteger(cooldown) || cooldown < 2 || cooldown > 1e5 || !Number.isFinite(turnsSinceEnemies) || turnsSinceEnemies < 0 || turnsSinceEnemies > 1e5 || !Number.isInteger(initialShield) || initialShield < 0 || initialShield > 1e5 || source.time > before.clock + 0.06 || !result || Math.abs(result.time - source.time - 1) > 0.1 || Number(after.state.hp) !== Number(before.state.hp) || Number(after.state.shielding) !== Number(before.state.shielding)) return false;
  const regenerationOn = nativeBuffTickRegenerationOn(level, before.rows);
  if (regenerationOn === null) return false;
  const expectedCooldown = cooldown - (regenerationOn ? 1 : 0);
  if (expectedCooldown <= 0 || Number(next.cooldown) !== expectedCooldown || Number(next.turns_since_enemies) !== turnsSinceEnemies || Number(next.initial_shield) !== initialShield || Number(next.shielding) !== 0) return false;
  const oldFields = { ...old }, newFields = { ...next };
  for (const fields of [oldFields, newFields]) {
    delete fields.__className;
    delete fields.id;
    delete fields.time;
    delete fields.cooldown;
  }
  return sameNativeItemValue(oldFields, newFields);
}
__name(isValidNativeWarriorShieldTick, "isValidNativeWarriorShieldTick");
function isValidNativeBerserkTick(before, after, source, result, level) {
  const old = source.data, next = result?.data;
  if (!before?.state || !after?.state || !Array.isArray(before.rows) || Number(old.shielding) !== 0 || Number(after.state.hp) !== Number(before.state.hp) || Number(after.state.shielding) !== Number(before.state.shielding) || source.time > before.clock + 0.06) return false;
  const state = String(old.state || "");
  let expectedState = state, expectedPower = Number(old.power);
  let expectedBuffer = Number(old.power_buffer), expectedTurnRecovery = Number(old.turn_recovery);
  let expectedLevelRecovery = Number(old.levelrecovery);
  if (!Number.isFinite(expectedPower) || expectedPower < 0 || expectedPower > 2 || !Number.isInteger(expectedBuffer) || expectedBuffer < 0 || expectedBuffer > 10 || !Number.isInteger(expectedTurnRecovery) || expectedTurnRecovery < 0 || expectedTurnRecovery > 1e3 || !Number.isFinite(expectedLevelRecovery) || expectedLevelRecovery < 0 || expectedLevelRecovery > 10) return false;
  if (state === "BERSERK") return false;
  if (state === "NORMAL") {
    if (expectedBuffer > 0) expectedBuffer--;
    else {
      const hp = Number(before.state.hp), ht = Number(before.state.ht);
      if (!Number.isInteger(hp) || !Number.isInteger(ht) || ht < 1) return false;
      const gate = Math.max(0.1, Math.min(expectedPower, 1));
      const decayProduct = Math.fround(gate * 0.05);
      expectedPower = Math.fround(expectedPower - decayProduct * Math.pow(Math.fround(hp / ht), 2));
    }
    if (expectedPower <= 0) return !result;
  } else if (state === "RECOVERING") {
    const regenerationOn = nativeBuffTickRegenerationOn(level, before.rows);
    if (regenerationOn === null) return false;
    if (expectedLevelRecovery === 0 && regenerationOn) {
      expectedTurnRecovery--;
      if (expectedTurnRecovery <= 0) {
        expectedTurnRecovery = 0;
        expectedState = "NORMAL";
      }
    }
  } else return false;
  if (!result || Math.abs(result.time - source.time - 1) > 0.1 || String(next.state || "") !== expectedState || Math.abs(Number(next.power) - expectedPower) > 1e-3 || Number(next.power_buffer) !== expectedBuffer || Number(next.turn_recovery) !== expectedTurnRecovery || Math.abs(Number(next.levelrecovery) - expectedLevelRecovery) > 1e-3) return false;
  const oldFields = { ...old }, newFields = { ...next };
  for (const fields of [oldFields, newFields]) {
    delete fields.__className;
    delete fields.id;
    delete fields.time;
    delete fields.state;
    delete fields.power;
    delete fields.power_buffer;
    delete fields.turn_recovery;
    delete fields.levelrecovery;
  }
  return sameNativeItemValue(oldFields, newFields);
}
__name(isValidNativeBerserkTick, "isValidNativeBerserkTick");
function nativeWarriorShieldDamageMax(heroState) {
  const combat = parseNativeBundleObject(heroState?.combatBundle);
  if (!combat) return null;
  const heroClass = String(combat.class || "");
  const ironWill = nativeEquipmentTalentPoints(combat, "IRON_WILL");
  if (!Number.isInteger(ironWill) || ironWill < 0 || ironWill > 3) return null;
  if (heroClass !== "WARRIOR" && ironWill > 0) return ironWill;
  const inventory = parseNativeInventoryIndex(heroState);
  if (!inventory) return null;
  const equippedArmor = inventory.filter((row2) => row2.equipped === true && String(row2.containerId || "") === "ARMOR");
  if (equippedArmor.length > 1) return null;
  if (equippedArmor.length === 0) return 0;
  const row = equippedArmor[0];
  const decoded = nativeItemBundleData(row);
  if (!decoded || !String(row.className || "").startsWith(
    "com.shatteredpixel.shatteredpixeldungeon.items.armor."
  ) || String(decoded.item.__className || "") !== String(row.className) || String(decoded.item.multiplayer_item_id || "") !== String(row.itemId)) return null;
  const armorTiers = {
    "com.shatteredpixel.shatteredpixeldungeon.items.armor.ClothArmor": 1,
    "com.shatteredpixel.shatteredpixeldungeon.items.armor.LeatherArmor": 2,
    "com.shatteredpixel.shatteredpixeldungeon.items.armor.MailArmor": 3,
    "com.shatteredpixel.shatteredpixeldungeon.items.armor.ScaleArmor": 4,
    "com.shatteredpixel.shatteredpixeldungeon.items.armor.PlateArmor": 5,
    "com.shatteredpixel.shatteredpixeldungeon.items.armor.ClassArmor": 5
  };
  const tier = armorTiers[String(row.className)];
  if (!Number.isInteger(tier)) return null;
  const seal = decoded.item.seal;
  if (seal === void 0 || seal === null) return 0;
  if (!seal || typeof seal !== "object" || Array.isArray(seal) || String(seal.__className || "") !== "com.shatteredpixel.shatteredpixeldungeon.items.BrokenSeal" || String(seal.multiplayer_item_id || "").length < 8 || String(seal.multiplayer_item_id || "").length > 80) return null;
  return 3 + 2 * tier + ironWill;
}
__name(nativeWarriorShieldDamageMax, "nativeWarriorShieldDamageMax");
function isValidNativeWarriorShieldDamageActivation(beforeState, afterState, before, after) {
  if (!beforeState || !afterState || before.className !== NATIVE_WARRIOR_SHIELD || after.className !== NATIVE_WARRIOR_SHIELD || before.id !== after.id || Math.abs(before.time - after.time) > 0.06 || Math.abs(before.cooldown - after.cooldown) > 0.06) return false;
  const maxShield = nativeWarriorShieldDamageMax(beforeState);
  const oldShield = Number(before.data.shielding), newShield = Number(after.data.shielding);
  const oldCooldown = Number(before.data.cooldown), newCooldown = Number(after.data.cooldown);
  const oldInitialShield = Number(before.data.initial_shield), newInitialShield = Number(after.data.initial_shield);
  const oldTurnsSinceEnemies = Number(before.data.turns_since_enemies);
  const newTurnsSinceEnemies = Number(after.data.turns_since_enemies);
  if (maxShield === null || !Number.isInteger(maxShield) || maxShield < 0 || maxShield > 1e5 || !Number.isInteger(oldShield) || oldShield < 0 || oldShield > 1e5 || !Number.isInteger(newShield) || newShield < 0 || newShield > oldShield + maxShield || !Number.isInteger(oldCooldown) || oldCooldown < -150 || oldCooldown > 0 || !Number.isInteger(newCooldown) || newCooldown !== Math.max(0, oldCooldown + 150) || !Number.isInteger(oldInitialShield) || oldInitialShield < 0 || oldInitialShield > 1e5 || newInitialShield !== maxShield || !Number.isFinite(oldTurnsSinceEnemies) || oldTurnsSinceEnemies < -100 || oldTurnsSinceEnemies > 1e5 || newTurnsSinceEnemies !== 0) return false;
  const oldFields = { ...before.data }, newFields = { ...after.data };
  for (const fields of [oldFields, newFields]) {
    delete fields.__className;
    delete fields.id;
    delete fields.time;
    delete fields.shielding;
    delete fields.cooldown;
    delete fields.initial_shield;
    delete fields.turns_since_enemies;
  }
  if (!sameNativeItemValue(oldFields, newFields)) return false;
  const hpBefore = Number(beforeState.hp), hpAfter = Number(afterState.hp);
  const ht = Number(beforeState.ht), shieldBefore = Number(beforeState.shielding);
  const shieldAfter = Number(afterState.shielding);
  if (!Number.isInteger(hpBefore) || !Number.isInteger(hpAfter) || !Number.isInteger(ht) || ht < 1 || !Number.isInteger(shieldBefore) || shieldBefore < oldShield || !Number.isInteger(shieldAfter) || shieldAfter < newShield) return false;
  const damage = hpBefore + shieldBefore + maxShield - hpAfter - shieldAfter;
  if (!Number.isInteger(damage) || damage <= 0 || damage > 1e5 || newShield !== Math.max(0, oldShield + maxShield - damage) || shieldBefore - oldShield !== shieldAfter - newShield) return false;
  const halfHp = Math.floor(ht / 2);
  return hpBefore <= halfHp || hpBefore + shieldBefore - damage <= halfHp;
}
__name(isValidNativeWarriorShieldDamageActivation, "isValidNativeWarriorShieldDamageActivation");
function nativePoisonShieldPriority(className) {
  if (className === NATIVE_WARRIOR_SHIELD || className === NATIVE_BLOCK_BUFF) return 2;
  if (className === NATIVE_ASCEND_BUFF || className === NATIVE_DIVINE_SHIELD) return 1;
  if (className === NATIVE_BARRIER) return 0;
  return null;
}
__name(nativePoisonShieldPriority, "nativePoisonShieldPriority");
function nativePoisonShieldDetachesAtZero(className) {
  return className === NATIVE_BARRIER || className === NATIVE_BLOCK_BUFF || className === NATIVE_DIVINE_SHIELD;
}
__name(nativePoisonShieldDetachesAtZero, "nativePoisonShieldDetachesAtZero");
function nativePoisonShieldDamageRowLoss(before, after) {
  const className = before.className;
  const detachesAtZero = nativePoisonShieldDetachesAtZero(className);
  if (nativePoisonShieldPriority(className) === null) return null;
  const oldShield = Number(before.data?.shielding);
  if (!Number.isInteger(oldShield) || oldShield < 1 || oldShield > 1e5) return null;
  if (className === NATIVE_BARRIER) {
    const oldPartial = Number(before.data?.[NATIVE_BARRIER_PARTIAL_LOST_SHIELD]);
    if (!Number.isFinite(oldPartial) || oldPartial < 0 || oldPartial >= 1.1) return null;
  } else if (className === NATIVE_BLOCK_BUFF) {
    const left = Number(before.data?.left);
    if (!Number.isFinite(left) || left < 0 || left > 5.001) return null;
  } else if (className === NATIVE_ASCEND_BUFF) {
    const left = Number(before.data?.left);
    const spellCasts = Number(before.data?.spell_casts);
    const flashCasts = Number(before.data?.flash_casts);
    if (!Number.isInteger(left) || left < 0 || left > 1e5 || !Number.isInteger(spellCasts) || spellCasts < 0 || spellCasts > 1e5 || !Number.isInteger(flashCasts) || flashCasts < 0 || flashCasts > 1e5 || typeof before.data?.divine_intervention_cast !== "boolean") return null;
  } else if (className === NATIVE_WARRIOR_SHIELD) {
    const cooldown = Number(before.data?.cooldown);
    const turnsSinceEnemies = Number(before.data?.turns_since_enemies);
    const initialShield = Number(before.data?.initial_shield);
    if (!Number.isInteger(cooldown) || cooldown < -150 || cooldown > 1e5 || !Number.isFinite(turnsSinceEnemies) || turnsSinceEnemies < -100 || turnsSinceEnemies > 1e5 || !Number.isInteger(initialShield) || initialShield < 0 || initialShield > 1e5) return null;
  }
  let newShield = 0;
  if (after) {
    newShield = Number(after.data?.shielding);
    if (after.className !== className || after.id !== before.id || Math.abs(after.time - before.time) > 0.06 || Math.abs(after.cooldown - before.cooldown) > 0.06 || !Number.isInteger(newShield) || newShield < 0 || newShield >= oldShield || detachesAtZero && newShield === 0) return null;
    if (className === NATIVE_BARRIER) {
      const newPartial = Number(after.data?.[NATIVE_BARRIER_PARTIAL_LOST_SHIELD]);
      if (!Number.isFinite(newPartial) || Math.abs(newPartial - Number(before.data[NATIVE_BARRIER_PARTIAL_LOST_SHIELD])) > 1e-4) {
        return null;
      }
    }
    const oldFields = { ...before.data }, newFields = { ...after.data };
    for (const fields of [oldFields, newFields]) {
      delete fields.__className;
      delete fields.id;
      delete fields.time;
      delete fields.shielding;
    }
    if (!sameNativeItemValue(oldFields, newFields)) return null;
  } else if (!detachesAtZero) {
    return null;
  }
  return { oldShield, newShield };
}
__name(nativePoisonShieldDamageRowLoss, "nativePoisonShieldDamageRowLoss");
function isValidNativePoisonShieldPriorityFlow(beforeRows, afterRows, beforeState, afterState, warriorShieldActivated) {
  const addedWarriorShield = warriorShieldActivated ? nativeWarriorShieldDamageMax(beforeState) : 0;
  if (addedWarriorShield === null || !Number.isInteger(addedWarriorShield) || addedWarriorShield < 0 || addedWarriorShield > 1e5) return false;
  const hpBefore = Number(beforeState?.hp), hpAfter = Number(afterState?.hp);
  const aggregateBefore = Number(beforeState?.shielding), aggregateAfter = Number(afterState?.shielding);
  const incomingDamage = hpBefore + aggregateBefore + addedWarriorShield - hpAfter - aggregateAfter;
  if (!Number.isInteger(incomingDamage) || incomingDamage < 0 || incomingDamage > 1e5) return false;
  const afterByKey = new Map(afterRows.map((row) => [row.className + "#" + row.id, row]));
  let remainingDamage = incomingDamage;
  for (const priority of [2, 1, 0]) {
    let available = 0, consumed = 0;
    for (const row of beforeRows) {
      if (nativePoisonShieldPriority(row.className) !== priority) continue;
      const oldShield = Number(row.data?.shielding);
      if (!Number.isInteger(oldShield) || oldShield < 0 || oldShield > 1e5) return false;
      const isActivatedWarrior = warriorShieldActivated && row.className === NATIVE_WARRIOR_SHIELD;
      const effectiveShield = oldShield + (isActivatedWarrior ? addedWarriorShield : 0);
      const after = afterByKey.get(row.className + "#" + row.id);
      let newShield = 0;
      if (after) {
        newShield = Number(after.data?.shielding);
        if (!Number.isInteger(newShield) || newShield < 0 || newShield > effectiveShield || nativePoisonShieldDetachesAtZero(row.className) && newShield === 0) return false;
      } else if (!nativePoisonShieldDetachesAtZero(row.className)) {
        return false;
      }
      available += effectiveShield;
      consumed += effectiveShield - newShield;
    }
    const expected = Math.min(remainingDamage, available);
    if (consumed !== expected) return false;
    remainingDamage -= expected;
  }
  return true;
}
__name(isValidNativePoisonShieldPriorityFlow, "isValidNativePoisonShieldPriorityFlow");
function isValidNativeDamageRecoveryBuffTransition(before, after) {
  const charm = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm";
  const terror = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror";
  const dread = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Dread";
  if (before.className === charm || before.className === terror) {
    if (before.cooldown > 0 && before.cooldown <= 0.06) return false;
    if (before.cooldown <= 5) return after === void 0;
    if (before.cooldown < 5.06 || !after) return false;
    const expectedTime = before.time - 5;
    const expectedCooldown = before.cooldown - 5;
    const oldFields = { ...before.data }, newFields = { ...after.data };
    for (const fields of [oldFields, newFields]) {
      delete fields.__className;
      delete fields.id;
      delete fields.time;
    }
    return after.className === before.className && after.id === before.id && Math.abs(after.time - expectedTime) <= 0.06 && Math.abs(after.cooldown - expectedCooldown) <= 0.06 && sameNativeItemValue(oldFields, newFields);
  }
  if (before.className === dread) {
    const left = Number(before.data.left), object = Number(before.data.object);
    if (!Number.isInteger(left) || left < 1 || left > 1e5 || !Number.isInteger(object) || object < 0) return false;
    const expectedLeft = left - 5;
    if (expectedLeft <= 0) return after === void 0;
    if (!after) return false;
    const oldFields = { ...before.data }, newFields = { ...after.data };
    for (const fields of [oldFields, newFields]) {
      delete fields.__className;
      delete fields.id;
      delete fields.left;
    }
    return after.className === before.className && after.id === before.id && Math.abs(after.time - before.time) <= 0.06 && Math.abs(after.cooldown - before.cooldown) <= 0.06 && Number(after.data.left) === expectedLeft && Number(after.data.object) === object && sameNativeItemValue(oldFields, newFields);
  }
  return false;
}
__name(isValidNativeDamageRecoveryBuffTransition, "isValidNativeDamageRecoveryBuffTransition");
function isValidNativeHeroBuffTick(previousValue, beforeValue, afterValue, dataValue, levelValue, lifeLinkMobEntityIdsValue, acceptedMobDamageEventsValue, deadLifeLinkMobActorIdsValue) {
  const previous = nativeHeroBuffTickState(previousValue);
  const before = nativeHeroBuffTickState(beforeValue);
  const after = nativeHeroBuffTickState(afterValue);
  const data = dataValue;
  const level = levelValue;
  const deathRewardContract = validateNativeLifeLinkDeathRewardTransition(
    beforeValue,
    afterValue,
    data,
    acceptedMobDamageEventsValue,
    deadLifeLinkMobActorIdsValue,
    levelValue
  );
  if (!deathRewardContract) return false;
  if (!previous || !before || !after || !data || typeof data !== "object" || typeof data.buffClass !== "string" || !Number.isInteger(data.buffId) || data.buffId < 0 || !Number.isFinite(data.actorClockBefore) || Math.abs(Number(data.actorClockBefore) - before.clock) > 0.06 || Math.abs(before.clock - previous.clock) > 1e4 || Math.abs(after.clock - before.clock) > 0.06 || !sameNativeItemValue(nativeHeroBuffTickStableState(previous.state), nativeHeroBuffTickStableState(before.state)) || !sameNativeItemValue(
    nativeHeroBuffTickStableState(
      before.state,
      data.buffClass === NATIVE_WAND_CHARGER ? String(data.wandItemId || "") : "",
      deathRewardContract.allowExperienceChange
    ),
    nativeHeroBuffTickStableState(
      after.state,
      data.buffClass === NATIVE_WAND_CHARGER ? String(data.wandItemId || "") : "",
      deathRewardContract.allowExperienceChange
    )
  ) || Number(previous.state.hp) !== Number(before.state.hp) || Number(previous.state.ht) !== Number(before.state.ht) || Number(previous.state.pos) !== Number(before.state.pos) || Number(previous.state.shielding) !== Number(before.state.shielding) || Number(before.state.ht) < 1 || !Number.isInteger(before.state.hp) || before.state.hp <= 0 || before.state.hp > before.state.ht || !Number.isInteger(after.state.hp) || after.state.hp <= 0 || after.state.hp > after.state.ht || Number(after.state.ht) !== Number(before.state.ht) || Number(after.state.pos) !== Number(before.state.pos) || !Number.isInteger(after.state.shielding) || after.state.shielding < 0 || after.state.shielding > 1e5 || previous.state.gold !== before.state.gold || previous.state.alchemyEnergy !== before.state.alchemyEnergy || before.state.gold !== after.state.gold || before.state.alchemyEnergy !== after.state.alchemyEnergy || data.buffClass !== NATIVE_WAND_CHARGER && (before.state.inventoryBundle !== after.state.inventoryBundle || before.state.inventoryItemsJson !== after.state.inventoryItemsJson || before.state.quickslotsJson !== after.state.quickslotsJson) || before.state.ankhCount !== after.state.ankhCount || before.state.blessedAnkhCount !== after.state.blessedAnkhCount) return false;
  const oldRows = nativeHeroBuffTickRowsByKey(previous.rows), preRows = nativeHeroBuffTickRowsByKey(before.rows);
  const afterRows = nativeHeroBuffTickRowsByKey(after.rows);
  const expirable = /* @__PURE__ */ new Set([
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Haste",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Chill",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Slow",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Speed",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Weakness",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Recharging",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Adrenaline",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bless",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Daze",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.FrostImbue",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Foresight",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Stamina",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vertigo",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.BlobImmunity",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.HeroDisguise",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hex",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Sleep",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vulnerable"
  ]);
  for (const [key2, row] of oldRows) {
    const current = preRows.get(key2);
    if (!current) {
      if (!expirable.has(row.className) || row.time > before.clock + 0.06) return false;
      continue;
    }
    if (row.bundle !== current.bundle) return false;
  }
  for (const [key2] of preRows) if (!oldRows.has(key2)) return false;
  const buffClass = data.buffClass, buffId = Number(data.buffId), key = buffClass + "#" + buffId;
  const source = preRows.get(key), prior = oldRows.get(key), result = afterRows.get(key);
  const hpBefore = Number(before.state.hp), hpAfter = Number(after.state.hp);
  const ht = Number(before.state.ht);
  const shieldBefore = Number(before.state.shielding), shieldAfter = Number(after.state.shielding);
  const damageTickClass = /* @__PURE__ */ new Set([
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison"
  ]);
  const damageSideEffectRemovals = /* @__PURE__ */ new Set([
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Frost",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MagicalSleep"
  ]);
  const nativePoisonClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison";
  const nativeLifeLinkDeathActors = /* @__PURE__ */ new Set();
  const nativeDetachedLifeLinkActors = /* @__PURE__ */ new Set();
  const linkedLifeLinkActors = new Set(before.rows.filter((row) => row.className === NATIVE_LIFE_LINK).map((row) => Number(row.data?.object)));
  const sequenceBaseline = Number(data.sequenceBefore);
  const provedDeathActors = /* @__PURE__ */ new Set();
  if (buffClass === nativePoisonClass && Array.isArray(acceptedMobDamageEventsValue) && acceptedMobDamageEventsValue.length <= 512 && Number.isSafeInteger(sequenceBaseline) && sequenceBaseline >= 0) {
    for (const event of acceptedMobDamageEventsValue) {
      if (String(event?.event_type || "") !== "CHAR_DAMAGED" || !Number.isSafeInteger(Number(event?.sequence)) || Number(event.sequence) <= sequenceBaseline) continue;
      let body;
      try {
        body = typeof event.payload === "string" ? JSON.parse(event.payload) : event.payload;
      } catch (_) {
        continue;
      }
      const actorId = Number(body?.nativeActorId);
      if (body?.sourceType === "ENVIRONMENT" && body?.sourceClass === NATIVE_LIFE_LINK && body?.targetType === "MOB" && Number(body?.targetHp) === 0 && Number.isInteger(actorId) && actorId > 0) provedDeathActors.add(actorId);
    }
  }
  if (buffClass === nativePoisonClass && deadLifeLinkMobActorIdsValue !== void 0) {
    if (!Array.isArray(deadLifeLinkMobActorIdsValue) || deadLifeLinkMobActorIdsValue.length > 512) return false;
    for (const value of deadLifeLinkMobActorIdsValue) {
      const actorId = Number(value);
      if (!Number.isInteger(actorId) || actorId < 1 || nativeLifeLinkDeathActors.has(actorId) || !linkedLifeLinkActors.has(actorId) || !provedDeathActors.has(actorId)) return false;
      nativeLifeLinkDeathActors.add(actorId);
    }
  } else if (deadLifeLinkMobActorIdsValue !== void 0 && (!Array.isArray(deadLifeLinkMobActorIdsValue) || deadLifeLinkMobActorIdsValue.length > 0)) {
    return false;
  }
  const beforeOtherRows = new Map(before.rows.filter((row) => row.className + "#" + row.id !== key).map((row) => [row.className + "#" + row.id, row]));
  const afterOtherRows = new Map(after.rows.filter((row) => row.className + "#" + row.id !== key).map((row) => [row.className + "#" + row.id, row]));
  const warriorShieldRows = Array.from(beforeOtherRows.values()).filter((row) => row.className === NATIVE_WARRIOR_SHIELD);
  const warriorShieldBefore = warriorShieldRows.length === 1 ? warriorShieldRows[0] : void 0;
  const warriorShieldAfter = warriorShieldBefore ? afterOtherRows.get(warriorShieldBefore.className + "#" + warriorShieldBefore.id) : void 0;
  const nativeWarriorShieldActivation = buffClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison" && !!warriorShieldBefore && !!warriorShieldAfter && (warriorShieldBefore.bundle !== warriorShieldAfter.bundle || warriorShieldBefore.cooldown !== warriorShieldAfter.cooldown) && isValidNativeWarriorShieldDamageActivation(
    before.state,
    after.state,
    warriorShieldBefore,
    warriorShieldAfter
  );
  const allowDamageSideEffectRemoval = damageTickClass.has(buffClass) && (hpAfter < hpBefore || shieldAfter < shieldBefore || nativeWarriorShieldActivation);
  let nativePoisonShieldLoss = 0;
  if (!source || !prior || source.bundle !== prior.bundle || buffClass !== NATIVE_WAND_CHARGER && before.state.inventoryBundle !== after.state.inventoryBundle) return false;
  const drowsyTick = buffClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Drowsy";
  const magicalSleepClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.MagicalSleep";
  for (const [otherKey, row] of beforeOtherRows) {
    const next = afterOtherRows.get(otherKey);
    if (next) {
      if (row.bundle !== next.bundle || row.cooldown !== next.cooldown) {
        if (row.className === NATIVE_MONK_ENERGY && deathRewardContract.allowMonkEnergyChange) continue;
        if (row.className === NATIVE_WARRIOR_SHIELD && nativeWarriorShieldActivation) continue;
        const poisonShieldLoss = buffClass === nativePoisonClass ? nativePoisonShieldDamageRowLoss(row, next) : null;
        if (poisonShieldLoss) {
          nativePoisonShieldLoss += poisonShieldLoss.oldShield - poisonShieldLoss.newShield;
          continue;
        }
        if (!allowDamageSideEffectRemoval || !isValidNativeDamageRecoveryBuffTransition(row, next)) return false;
      }
    } else if (buffClass === NATIVE_BLOCK_BUFF && row.className === NATIVE_HOLD_FAST && Number(row.data.pos) !== Number(before.state.pos)) {
      continue;
    } else if (row.className === NATIVE_MONK_ENERGY && deathRewardContract.allowMonkEnergyChange) {
      continue;
    } else if (buffClass === nativePoisonClass && row.className === NATIVE_LIFE_LINK) {
      const actorId = Number(row.data?.object);
      if (!nativeLifeLinkDeathActors.has(actorId) || nativeDetachedLifeLinkActors.has(actorId)) return false;
      nativeDetachedLifeLinkActors.add(actorId);
      continue;
    } else {
      const poisonShieldLoss = buffClass === nativePoisonClass ? nativePoisonShieldDamageRowLoss(row, void 0) : null;
      if (poisonShieldLoss) {
        nativePoisonShieldLoss += poisonShieldLoss.oldShield - poisonShieldLoss.newShield;
        continue;
      }
      if (allowDamageSideEffectRemoval && isValidNativeDamageRecoveryBuffTransition(row, void 0)) {
        continue;
      } else if (!allowDamageSideEffectRemoval || !damageSideEffectRemovals.has(row.className)) {
        return false;
      }
    }
  }
  const activatedWarriorShieldNetChange = nativeWarriorShieldActivation ? Number(warriorShieldAfter?.data.shielding) - Number(warriorShieldBefore?.data.shielding) : 0;
  if (buffClass === nativePoisonClass && shieldBefore - shieldAfter !== nativePoisonShieldLoss - activatedWarriorShieldNetChange) return false;
  if (buffClass === nativePoisonClass && !isValidNativePoisonShieldPriorityFlow(
    Array.from(beforeOtherRows.values()),
    Array.from(afterOtherRows.values()),
    before.state,
    after.state,
    nativeWarriorShieldActivation
  )) return false;
  if (nativeDetachedLifeLinkActors.size !== nativeLifeLinkDeathActors.size || Array.from(nativeLifeLinkDeathActors).some((actorId) => !nativeDetachedLifeLinkActors.has(actorId))) return false;
  for (const [otherKey, row] of afterOtherRows) {
    if (!beforeOtherRows.has(otherKey) && !(deathRewardContract.allowMonkEnergyChange && row.className === NATIVE_MONK_ENERGY) && (!drowsyTick || row.className !== magicalSleepClass)) return false;
  }
  const poisonLifeLinks = buffClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison" ? before.rows.filter((row) => row.className === NATIVE_LIFE_LINK) : [];
  if (poisonLifeLinks.length > 0) {
    const resolvedLifeLinkMobEntityIds = nativeHeroBuffLifeLinkMobEntityIds(
      beforeValue,
      levelValue,
      acceptedMobDamageEventsValue
    );
    if (!Array.isArray(lifeLinkMobEntityIdsValue) || resolvedLifeLinkMobEntityIds === null || !sameNativeItemValue(lifeLinkMobEntityIdsValue, resolvedLifeLinkMobEntityIds)) return false;
  }
  if (buffClass === NATIVE_WAND_CHARGER) {
    return isValidNativeWandChargerTick(before, after, source, result, data, level);
  }
  if (buffClass === NATIVE_BLOCK_BUFF) {
    const validation = isValidNativeBlockBuffTick(before, after, source, result);
    if (!validation.valid) return false;
    if (validation.allowHoldFastRemoval) {
      const holdFastBefore = before.rows.filter((row) => row.className === NATIVE_HOLD_FAST);
      const holdFastAfter = after.rows.filter((row) => row.className === NATIVE_HOLD_FAST);
      if (holdFastBefore.length !== 1 || holdFastAfter.length !== 0 || Number(holdFastBefore[0].data.pos) === Number(before.state.pos)) return false;
    }
    return true;
  }
  if (buffClass === NATIVE_WARRIOR_SHIELD) {
    return isValidNativeWarriorShieldTick(before, after, source, result, level);
  }
  if (buffClass === NATIVE_BERSERK_BUFF) {
    return isValidNativeBerserkTick(before, after, source, result, level);
  }
  if (drowsyTick) {
    const sourceDue = source.time <= before.clock + 0.06;
    const existingMagicalSleep = beforeOtherRows.size > 0 && Array.from(beforeOtherRows.values()).some((row) => row.className === magicalSleepClass);
    if (result || !sourceDue || existingMagicalSleep || hpAfter !== hpBefore || shieldAfter !== shieldBefore) return false;
    const additions = Array.from(afterOtherRows.entries()).filter(([otherKey]) => !beforeOtherRows.has(otherKey)).map(([, row]) => row);
    if (hpBefore < ht) {
      if (additions.length !== 1) return false;
      const sleep = additions[0], sleepData = sleep.data;
      const sleepKeys = Object.keys(sleepData).sort();
      if (sleep.className !== magicalSleepClass || sleepKeys.join(",") !== "__className,id,time" || !Number.isInteger(sleep.id) || sleep.id < 0 || !Number.isFinite(Number(sleepData.time)) || Math.abs(Number(sleepData.time) - before.clock) > 0.06 || !Number.isFinite(Number(sleep.cooldown)) || Math.abs(Number(sleep.cooldown)) > 0.06) return false;
      return true;
    }
    return hpBefore === ht && additions.length === 0;
  }
  const simpleExpiry = /* @__PURE__ */ new Set([
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Amok",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SnipersMark",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Haste",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invisibility",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Chill",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Cripple",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Slow",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Speed",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Weakness",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Recharging",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Adrenaline",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bless",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Daze",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.FrostImbue",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Foresight",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Stamina",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vertigo",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.BlobImmunity",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.HeroDisguise",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hex",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Sleep",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vulnerable"
  ]);
  if (simpleExpiry.has(buffClass)) {
    return !result && source.time <= before.clock + 0.06 && Number(after.state.hp) === Number(before.state.hp) && Number(after.state.shielding) === Number(before.state.shielding);
  }
  if (![
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.WellFed",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Healing",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Barrier",
    "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Dread"
  ].includes(buffClass)) return false;
  const oldData = source.data, newData = result?.data;
  const className = buffClass;
  const timeDelta = result ? result.time - source.time : null;
  const isSameTimeTick = /* @__PURE__ */ __name((min, max) => result != null && timeDelta >= min && timeDelta <= max, "isSameTimeTick");
  if (buffClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Dread") {
    const left = Number(oldData.left), object = Number(oldData.object);
    if (!Number.isInteger(left) || left < 1 || left > 1e5 || !Number.isInteger(object) || object < 0 || !Number.isFinite(Number(source.time)) || source.time > before.clock + 0.06 || hpAfter !== hpBefore || shieldAfter !== shieldBefore) return false;
    if (left === 1) return !result;
    if (!result || !isSameTimeTick(0.9, 1.1) || Number(newData.left) !== left - 1 || Number(newData.object) !== object) return false;
    const oldFields = { ...oldData }, newFields = { ...newData };
    for (const fields of [oldFields, newFields]) {
      delete fields.__className;
      delete fields.id;
      delete fields.time;
      delete fields.left;
    }
    return sameNativeItemValue(oldFields, newFields);
  }
  const hasWellFed = before.rows.some((row) => row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.WellFed");
  const near = /* @__PURE__ */ __name((a, b, tolerance = 0.03) => Number.isFinite(a) && Number.isFinite(b) && Math.abs(a - b) <= tolerance, "near");
  if (className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.WellFed") {
    const left = Number(oldData.left);
    if (!Number.isInteger(left) || left < 0 || left > 450) return false;
    if (left === 0) {
      return !result && shieldAfter === shieldBefore && hpAfter === hpBefore;
    }
    const expectedLeft = left - 1;
    if (!result || Number(newData.left) !== expectedLeft || !isSameTimeTick(0.2, 3) || shieldAfter !== shieldBefore) return false;
    const expectedHeal = expectedLeft % 18 === 0 && hpBefore < ht ? 1 : 0;
    return hpAfter === Math.min(ht, hpBefore + expectedHeal);
  }
  if (className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger") {
    if (!result || !isSameTimeTick(0.9, 1.1) || !Number.isFinite(Number(oldData.level)) || !Number.isFinite(Number(newData.level)) || !Number.isFinite(Number(oldData.partialDamage)) || !Number.isFinite(Number(newData.partialDamage)) || Number(oldData.level) < 0 || Number(oldData.level) > 450 || Number(newData.level) < 0 || Number(newData.level) > 450 || Number(oldData.partialDamage) < 0 || Number(oldData.partialDamage) > 1.5 || Number(newData.partialDamage) < 0 || Number(newData.partialDamage) > 1.5) return false;
    if (hasWellFed || level?.locked === true) return Number(newData.level) === Number(oldData.level) && Number(newData.partialDamage) === Number(oldData.partialDamage) && hpAfter === hpBefore && shieldAfter === shieldBefore;
    if (Number(oldData.level) < 450) {
      const expectedLevel = Math.min(450, Number(oldData.level) + 2);
      if (Number(newData.level) < Number(oldData.level) - 0.01 || Number(newData.level) > expectedLevel + 0.01 || !near(Number(newData.partialDamage), Number(oldData.partialDamage))) return false;
      if (Number(newData.level) >= 450 && Number(oldData.level) < 450) {
        return hpAfter === hpBefore - 1 && shieldAfter === shieldBefore;
      }
      return hpAfter === hpBefore && shieldAfter === shieldBefore;
    }
    if (Number(newData.level) !== 450) return false;
    const raw = Number(oldData.partialDamage) + ht / 1e3;
    const expectedDamage = raw > 1 ? Math.floor(raw) : 0;
    const expectedPartial = raw > 1 ? raw - expectedDamage : raw;
    return near(Number(newData.partialDamage), expectedPartial, 0.06) && hpAfter === hpBefore - expectedDamage && shieldAfter === shieldBefore;
  }
  if (className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Healing") {
    const left = Number(oldData.left), percent = Number(oldData.percent), flat = Number(oldData.flat);
    if (!Number.isInteger(left) || left < 1 || left > 1e5 || !Number.isFinite(percent) || percent < 0 || percent > 1 || !Number.isInteger(flat) || flat < 0 || flat > 1e5 || typeof oldData.healing_limited !== "boolean") return false;
    const computed = Math.max(1, Math.min(left, Math.round(left * percent) + flat));
    const vialCap = oldData.healing_limited ? nativeVialOfBloodMaxHealPerTurn(before.state) : ht;
    if (vialCap === null) return false;
    const maximumTick = Math.min(computed, vialCap);
    const tick = result ? left - Number(newData.left) : left;
    if (!Number.isInteger(tick) || tick < 1 || tick > maximumTick || result && (!isSameTimeTick(0.9, 1.1) || Number(newData.left) !== left - tick || Number(newData.percent) !== percent || Number(newData.flat) !== flat || newData.healing_limited !== oldData.healing_limited) || !result && left - tick > 0 || shieldAfter !== shieldBefore) return false;
    return hpAfter === Math.min(ht, hpBefore + tick);
  }
  if (className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison") {
    const left = Number(oldData.left);
    if (!Number.isFinite(left) || left <= 0 || left > 1e5) return false;
    const expectedLeft = left - 1;
    if (result) {
      if (!isSameTimeTick(0.9, 1.1) || !near(Number(newData.left), expectedLeft)) return false;
    } else if (expectedLeft > 0) return false;
    const activatedShield = nativeWarriorShieldActivation ? Number(warriorShieldAfter?.data.initial_shield) : 0;
    const effective = hpBefore + shieldBefore + activatedShield - hpAfter - shieldAfter;
    const maxDamage = Math.floor(left / 3) + 1;
    return Number.isInteger(effective) && effective >= 0 && effective <= maxDamage;
  }
  if (className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Barrier") {
    const oldShield = Number(oldData.shielding), oldPartial = Number(oldData[NATIVE_BARRIER_PARTIAL_LOST_SHIELD]);
    if (!Number.isInteger(oldShield) || oldShield < 1 || oldShield > 1e5 || !Number.isFinite(oldPartial) || oldPartial < 0 || oldPartial >= 1.1) return false;
    if (result) {
      if (!isSameTimeTick(0.9, 1.1) || !Number.isInteger(newData.shielding) || newData.shielding < 0 || newData.shielding > oldShield || oldShield - newData.shielding > 1 || !Number.isFinite(Number(newData[NATIVE_BARRIER_PARTIAL_LOST_SHIELD]))) return false;
      if (oldShield - newData.shielding === 1) {
        if (!near(Number(newData[NATIVE_BARRIER_PARTIAL_LOST_SHIELD]), 0)) return false;
      } else if (Number(newData[NATIVE_BARRIER_PARTIAL_LOST_SHIELD]) < oldPartial || Number(newData[NATIVE_BARRIER_PARTIAL_LOST_SHIELD]) >= 1) return false;
    } else if (oldShield > 1 || shieldAfter !== shieldBefore - oldShield) return false;
    if (hpAfter !== hpBefore) return false;
    return shieldAfter === shieldBefore - (oldShield - (result ? Number(newData.shielding) : 0));
  }
  return false;
}
__name(isValidNativeHeroBuffTick, "isValidNativeHeroBuffTick");
function isValidNativeUnchangedBuffState(previousValue, nextValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const before = nativeUseItemBuffMap(previous), after = nativeUseItemBuffMap(next);
  if (!before || !after) return false;
  const normalize = /* @__PURE__ */ __name((value) => Array.from(value.entries()).sort((a, b) => String(a[0]).localeCompare(String(b[0]))).map(([className, rows]) => ({
    className,
    rows: rows.map((row) => ({ serializedBundle: row.serializedBundle, cooldown: row.cooldown })).sort((a, b) => String(a.serializedBundle).localeCompare(String(b.serializedBundle)) || a.cooldown - b.cooldown)
  })), "normalize");
  return sameNativeItemValue(normalize(before), normalize(after));
}
__name(isValidNativeUnchangedBuffState, "isValidNativeUnchangedBuffState");
function isValidNativeMineBuffMutation(previousValue, nextValue, detailsValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const terrain = Number(detailsValue?.sourceTerrain);
  if (![4, 12, 35, 36].includes(terrain) || previous.hp !== next.hp || previous.ht !== next.ht || previous.shielding !== next.shielding || previous.gold !== next.gold || previous.alchemyEnergy !== next.alchemyEnergy) return false;
  let oldCombat, newCombat;
  try {
    oldCombat = JSON.parse(String(previous.combatBundle || ""));
    newCombat = JSON.parse(String(next.combatBundle || ""));
  } catch (_) {
    return false;
  }
  const withoutItemAndBuffCollections = /* @__PURE__ */ __name((value) => {
    const copy = { ...value };
    delete copy.items;
    delete copy.buffs;
    return copy;
  }, "withoutItemAndBuffCollections");
  if (!sameNativeItemValue(withoutItemAndBuffCollections(oldCombat), withoutItemAndBuffCollections(newCombat))) return false;
  const before = nativeUseItemBuffMap(previous), after = nativeUseItemBuffMap(next);
  if (!before || !after) return false;
  const hungerClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger";
  const wellFedClass = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.WellFed";
  if (terrain !== 4) return isValidNativeUnchangedBuffState(previousValue, nextValue);
  const oldWellFed = before.get(wellFedClass) || [], newWellFed = after.get(wellFedClass) || [];
  const oldHunger = before.get(hungerClass) || [], newHunger = after.get(hungerClass) || [];
  const sameExcept = /* @__PURE__ */ __name((ignore) => {
    const normalize = /* @__PURE__ */ __name((value) => Array.from(value.entries()).filter(([name]) => !ignore.includes(String(name))).sort((a, b) => String(a[0]).localeCompare(String(b[0]))).map(([className, rows]) => ({
      className,
      rows: rows.map((row) => ({ serializedBundle: row.serializedBundle, cooldown: row.cooldown })).sort((a, b) => String(a.serializedBundle).localeCompare(String(b.serializedBundle)) || a.cooldown - b.cooldown)
    })), "normalize");
    return sameNativeItemValue(normalize(before), normalize(after));
  }, "sameExcept");
  if (oldWellFed.length > 0) {
    if (oldWellFed.length !== 1 || newWellFed.length !== 1 || oldHunger.length !== newHunger.length || !sameExcept([wellFedClass])) return false;
    const old2 = oldWellFed[0], current2 = newWellFed[0];
    if (!Number.isFinite(Number(old2.data.left)) || Number(old2.data.left) < 0 || Number(current2.data.left) !== Number(old2.data.left) - 3) return false;
    const withoutLeft = /* @__PURE__ */ __name((value) => {
      const copy = { ...value };
      delete copy.left;
      return copy;
    }, "withoutLeft");
    return old2.cooldown === current2.cooldown && sameNativeItemValue(withoutLeft(old2.data), withoutLeft(current2.data));
  }
  if (oldHunger.length !== 1 || newHunger.length !== 1 || !sameExcept([hungerClass])) return false;
  const old = oldHunger[0], current = newHunger[0], oldLevel = Number(old.data.level);
  if (!Number.isInteger(oldLevel) || oldLevel < 0 || oldLevel + 3 > 450 || Number(current.data.level) !== oldLevel + 3 || Number(current.data.partialDamage) !== Number(old.data.partialDamage)) return false;
  const withoutLevel = /* @__PURE__ */ __name((value) => {
    const copy = { ...value };
    delete copy.level;
    return copy;
  }, "withoutLevel");
  return old.cooldown === current.cooldown && sameNativeItemValue(withoutLevel(old.data), withoutLevel(current.data));
}
__name(isValidNativeMineBuffMutation, "isValidNativeMineBuffMutation");
function isValidNativeInteractInventoryMutation(previousValue, nextValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const beforeItems = parseNativeInventoryIndex(previous), afterItems = parseNativeInventoryIndex(next);
  const beforeEconomy = parseNativeItemEconomyIndex(previous), afterEconomy = parseNativeItemEconomyIndex(next);
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  const beforeBuffs = nativeUseItemBuffMap(previous), afterBuffs = nativeUseItemBuffMap(next);
  if (!beforeItems || !afterItems || !beforeEconomy || !afterEconomy || !beforeSlots || !afterSlots || !beforeBuffs || !afterBuffs) return false;
  const normalizeBuffs = /* @__PURE__ */ __name((value) => Array.from(value.entries()).sort((a, b) => String(a[0]).localeCompare(String(b[0]))).map(([className, rows]) => ({
    className,
    rows: rows.map((row) => ({ serializedBundle: row.serializedBundle, cooldown: row.cooldown })).sort((a, b) => String(a.serializedBundle).localeCompare(String(b.serializedBundle)) || a.cooldown - b.cooldown)
  })), "normalizeBuffs");
  if (!sameNativeItemValue(beforeItems, afterItems) || !sameNativeItemValue(beforeEconomy, afterEconomy) || !sameNativeItemValue(beforeSlots, afterSlots) || !sameNativeItemValue(normalizeBuffs(beforeBuffs), normalizeBuffs(afterBuffs))) return false;
  for (const field of [
    "inventoryBundle",
    "inventoryItemsJson",
    "nativeItemEconomyJson",
    "quickslotsJson",
    "combatBundle",
    "gold",
    "alchemyEnergy",
    "hp",
    "ht",
    "shielding",
    "ironKeyCount",
    "crystalKeyCount",
    "wornKeyCount",
    "goldenKeyCount"
  ]) {
    if (previous[field] !== next[field]) return false;
  }
  return true;
}
__name(isValidNativeInteractInventoryMutation, "isValidNativeInteractInventoryMutation");

// src/validators/world-actions.ts
function isValidNativeWorldActionIntent(actionValue, data, levelSnapshot, currentDepth, currentPos) {
  const action = String(actionValue || "");
  if (!["UNLOCK", "MINE", "INTERACT", "OPEN_CHEST"].includes(action) || !levelSnapshot || levelSnapshot.branch !== 0 || levelSnapshot.depth !== currentDepth || levelSnapshot.locked === true || data?.depth !== currentDepth || data?.from !== currentPos || typeof currentPos !== "number" || !Number.isInteger(currentPos) || !Number.isInteger(data?.targetPos) || !Array.isArray(levelSnapshot.tiles) || !Array.isArray(levelSnapshot.heaps) || !Array.isArray(levelSnapshot.mobs)) return false;
  const width = Number(levelSnapshot.width), height = Number(levelSnapshot.height), target = Number(data.targetPos);
  const size = width * height;
  if (!Number.isInteger(width) || !Number.isInteger(height) || target < 0 || target >= size || currentPos < 0 || currentPos >= size || Math.max(
    Math.abs(target % width - currentPos % width),
    Math.abs(Math.floor(target / width) - Math.floor(currentPos / width))
  ) !== 1) return false;
  const tile = levelSnapshot.tiles.find((row) => row?.pos === target);
  if (!tile || !Number.isFinite(data?.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10) return false;
  const terrain = Number(tile.terrain);
  if (action === "UNLOCK") return [10, 21, 31, 38].includes(terrain);
  if (action === "MINE") return Number.isInteger(data?.sourceTerrain) && Number(data.sourceTerrain) === terrain && [4, 12, 35, 36].includes(terrain);
  if (action === "OPEN_CHEST") {
    const heaps = levelSnapshot.heaps.filter((row) => row?.pos === target);
    return heaps.length === 1 && ["CHEST", "LOCKED_CHEST", "CRYSTAL_CHEST"].includes(String(heaps[0].type)) && typeof data?.heapId === "string" && data.heapId === String(heaps[0].heapId || "") && typeof data?.heapType === "string" && data.heapType === String(heaps[0].type) && Number.isFinite(data.engineActionCost) && data.engineActionCost >= 0 && data.engineActionCost <= 10;
  }
  return levelSnapshot.mobs.some((mob) => Number(mob?.pos) === target && Number(mob?.hp) > 0 && typeof mob?.entityId === "string");
}
__name(isValidNativeWorldActionIntent, "isValidNativeWorldActionIntent");
function isValidNativeMovementHeapMutation(previous, next, targetValue) {
  const width = Number(previous?.width), height = Number(previous?.height), size = width * height;
  const target = Number(targetValue);
  if (!Number.isInteger(width) || !Number.isInteger(height) || width < 8 || height < 8 || !Number.isInteger(target) || target < 0 || target >= size || !Array.isArray(previous?.heaps) || !Array.isArray(next?.heaps) || !Array.isArray(previous?.tiles) || !Array.isArray(next?.tiles) || !Array.isArray(previous?.traps) || !Array.isArray(next?.traps) || !Array.isArray(previous?.plants) || !Array.isArray(next?.plants)) return false;
  const canonical = /* @__PURE__ */ __name((value) => {
    if (Array.isArray(value)) return value.map(canonical);
    if (value && typeof value === "object") {
      const out = {};
      for (const key of Object.keys(value).sort()) out[key] = canonical(value[key]);
      return out;
    }
    return value;
  }, "canonical");
  const same = /* @__PURE__ */ __name((a, b) => JSON.stringify(canonical(a)) === JSON.stringify(canonical(b)), "same");
  const distance = /* @__PURE__ */ __name((a, b) => Math.max(
    Math.abs(a % width - b % width),
    Math.abs(Math.floor(a / width) - Math.floor(b / width))
  ), "distance");
  const indexRows = /* @__PURE__ */ __name((rows) => {
    const result = /* @__PURE__ */ new Map();
    for (const row of rows) {
      const pos = row?.pos;
      if (!Number.isInteger(pos) || pos < 0 || pos >= size || result.has(pos)) return null;
      result.set(pos, row);
    }
    return result;
  }, "indexRows");
  const before = indexRows(previous.heaps), after = indexRows(next.heaps);
  const oldTraps = indexRows(previous.traps), newTraps = indexRows(next.traps);
  const oldPlants = indexRows(previous.plants), newPlants = indexRows(next.plants);
  if (!before || !after || !oldTraps || !newTraps || !oldPlants || !newPlants) return false;
  const trapActivatedNearTarget = [.../* @__PURE__ */ new Set([...oldTraps.keys(), ...newTraps.keys()])].some((pos) => {
    const oldTrap = oldTraps.get(pos), newTrap = newTraps.get(pos);
    return distance(pos, target) <= 3 && !!oldTrap && oldTrap.active === true && (!newTrap || newTrap.active === false);
  });
  const sourceTerrain = Number(previous.tiles.find((tile) => tile?.pos === target)?.terrain);
  const destinationTerrain = Number(next.tiles.find((tile) => tile?.pos === target)?.terrain);
  const grassTrampled = [15, 30].includes(sourceTerrain) && [2, 30].includes(destinationTerrain);
  const plantRemoved = oldPlants.has(target) && !newPlants.has(target);
  const seedClass = /* @__PURE__ */ __name((name) => name.includes(".plants.") && (name.endsWith("$Seed") || name.endsWith(".Seed")), "seedClass");
  const allowedDrop = /* @__PURE__ */ __name((item) => {
    const name = String(item?.className || "");
    if (grassTrampled) return name.endsWith(".Dewdrop") || name.endsWith(".Berry") || seedClass(name) || name.includes(".items.stones.");
    return plantRemoved && seedClass(name);
  }, "allowedDrop");
  const itemKind = /* @__PURE__ */ __name((item) => JSON.stringify([
    String(item?.className || ""),
    Number(item?.level),
    item?.cursed === true,
    item?.cursedKnown === true
  ]), "itemKind");
  const itemCounts = /* @__PURE__ */ __name((heap) => {
    const counts = /* @__PURE__ */ new Map();
    for (const item of Array.isArray(heap?.items) ? heap.items : []) {
      const key = itemKind(item);
      counts.set(key, (counts.get(key) || 0) + Number(item.quantity || 0));
    }
    return counts;
  }, "itemCounts");
  for (const pos of /* @__PURE__ */ new Set([...before.keys(), ...after.keys()])) {
    const oldHeap = before.get(pos), newHeap = after.get(pos);
    if (same(oldHeap, newHeap)) continue;
    if (distance(pos, target) > 12) return false;
    if (!oldHeap || !newHeap) {
      if (oldHeap && !newHeap) {
        if (!(trapActivatedNearTarget && distance(pos, target) <= 3)) return false;
        continue;
      }
      if (!newHeap || pos !== target || !Array.isArray(newHeap.items) || newHeap.type !== "HEAP" || newHeap.haunted !== false || newHeap.hidden !== false || newHeap.autoExplored !== false || newHeap.items.length === 0 || newHeap.items.length > 3 || !newHeap.items.every((item) => allowedDrop(item) && Number(item.quantity) >= 1)) return false;
      continue;
    }
    if (oldHeap.type !== newHeap.type || oldHeap.haunted !== newHeap.haunted) return false;
    const oldItems = Array.isArray(oldHeap.items) ? oldHeap.items : null;
    const newItems = Array.isArray(newHeap.items) ? newHeap.items : null;
    if (!oldItems || !newItems) return false;
    const oldCounts = itemCounts(oldHeap), newCounts = itemCounts(newHeap);
    let addedUnits = 0, removedUnits = 0;
    for (const key of /* @__PURE__ */ new Set([...oldCounts.keys(), ...newCounts.keys()])) {
      const delta = (newCounts.get(key) || 0) - (oldCounts.get(key) || 0);
      if (delta > 0) addedUnits += delta;
      else removedUnits -= delta;
    }
    if (addedUnits > 0) {
      if (pos !== target || addedUnits > 3 || !newItems.every((item) => {
        const oldCount = oldCounts.get(itemKind(item)) || 0;
        const newCount = newCounts.get(itemKind(item)) || 0;
        return newCount <= oldCount || allowedDrop(item);
      })) return false;
    }
    if (removedUnits > 0 && !(trapActivatedNearTarget && distance(pos, target) <= 3)) return false;
    const oldBundles = oldItems.map((item) => String(item?.serializedBundle || ""));
    const newBundles = newItems.map((item) => String(item?.serializedBundle || ""));
    if (removedUnits === 0 && addedUnits === 0 && !same(oldBundles.slice().sort(), newBundles.slice().sort())) return false;
    if (addedUnits === 0 && removedUnits > 0) {
      const remaining = [...newBundles];
      for (const bundle of oldBundles) {
        const idx = remaining.indexOf(bundle);
        if (idx >= 0) remaining.splice(idx, 1);
        else if (!trapActivatedNearTarget || distance(pos, target) > 3) return false;
      }
    }
  }
  return true;
}
__name(isValidNativeMovementHeapMutation, "isValidNativeMovementHeapMutation");

// src/validators/world-items.ts
function isValidNativeDropIntent(level, dataValue, depthValue, playerIdValue, player, heroValue) {
  const data = dataValue, depth = Number(depthValue);
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !String(playerIdValue || "") || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof heroValue !== "string") return false;
  const pos = Number(player.pos), heapId = String(data.heapId || ""), itemId = String(data.itemId || "");
  const resultId = String(data.resultItemId || ""), cls = String(data.itemClass || "");
  const quantity = Number(data.expectedQuantity), sourceQuantity = Number(data.sourceQuantityBefore);
  if (data.from !== pos || data.to !== pos || data.targetPos !== pos || Number(data.depth) !== depth || data.branch !== 0 || heapId.length < 8 || heapId.length > 80 || itemId.length < 8 || itemId.length > 80 || resultId.length < 8 || resultId.length > 80 || cls.length < 1 || cls.length > 256 || !Number.isInteger(quantity) || quantity < 1 || quantity > 1e5 || !Number.isInteger(sourceQuantity) || sourceQuantity < quantity || sourceQuantity > 1e5 || quantity < sourceQuantity && data.stackable !== true || typeof data.stackable !== "boolean" || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10) return false;
  let hero;
  try {
    hero = JSON.parse(heroValue);
  } catch (_) {
    return false;
  }
  if (Number(hero?.pos) !== pos || !Number.isInteger(hero?.hp) || hero.hp <= 0) return false;
  const inventory = parseNativeInventoryIndex(hero);
  if (!inventory) return false;
  const source = inventory.filter((item) => String(item.itemId) === itemId);
  if (source.length !== 1 || String(source[0].className) !== cls || source[0].quantity !== sourceQuantity || source[0].stackable !== data.stackable) return false;
  const heapsAtCell = level.heaps.filter((heap) => Number(heap?.pos) === pos);
  if (heapsAtCell.length > 1) return false;
  const targetHeap = heapsAtCell[0] || null;
  if (targetHeap && (String(targetHeap.heapId || "") !== heapId || String(targetHeap.type) !== "HEAP" || !Array.isArray(targetHeap.items))) return false;
  if (!targetHeap && level.heaps.some((heap) => String(heap?.heapId || "") === heapId)) return false;
  const resultAlreadyElsewhere = level.heaps.some((heap) => (!targetHeap || String(heap?.heapId || "") !== heapId) && (Array.isArray(heap?.items) ? heap.items : []).some((item) => String(item?.itemId || "") === resultId));
  if (resultAlreadyElsewhere) return false;
  const targetItems = targetHeap ? targetHeap.items : [];
  const resultMatches = targetItems.filter((item) => String(item?.itemId || "") === resultId);
  if (resultMatches.length > 1) return false;
  if (resultMatches.length === 1) {
    if (resultId === itemId || data.stackable !== true || resultMatches[0].stackable !== true || String(resultMatches[0].className || "") !== cls || !Number.isInteger(resultMatches[0].quantity) || resultMatches[0].quantity < 1) return false;
  } else if (quantity === sourceQuantity ? resultId !== itemId : resultId === itemId) {
    return false;
  }
  return true;
}
__name(isValidNativeDropIntent, "isValidNativeDropIntent");
function isValidNativeDropInventoryMutation(beforeValue, afterValue, detailsValue) {
  let beforeHero, afterHero;
  try {
    beforeHero = JSON.parse(String(beforeValue || ""));
    afterHero = JSON.parse(String(afterValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, before = parseNativeInventoryIndex(beforeHero), after = parseNativeInventoryIndex(afterHero);
  if (!details || !before || !after || beforeHero.gold !== afterHero.gold) return false;
  const id = String(details.itemId || ""), cls = String(details.itemClass || "");
  const dropped = Number(details.expectedQuantity), sourceQuantity = Number(details.sourceQuantityBefore);
  if (!Number.isInteger(dropped) || dropped < 1 || !Number.isInteger(sourceQuantity) || sourceQuantity < dropped || dropped < sourceQuantity && details.stackable !== true) return false;
  const oldRows = before.filter((item) => String(item.itemId) === id);
  const newRows = after.filter((item) => String(item.itemId) === id);
  if (oldRows.length !== 1 || String(oldRows[0].className) !== cls || oldRows[0].quantity !== sourceQuantity || oldRows[0].stackable !== details.stackable) return false;
  const remainder = sourceQuantity - dropped;
  if (remainder === 0) {
    if (newRows.length !== 0) return false;
  } else if (newRows.length !== 1 || newRows[0].quantity !== remainder || !sameNativeItemValue(
    itemValueWithout(oldRows[0], ["quantity", "serializedBundle"]),
    itemValueWithout(newRows[0], ["quantity", "serializedBundle"])
  )) {
    return false;
  }
  if (!sameNativeItemValue(
    before.filter((item) => String(item.itemId) !== id),
    after.filter((item) => String(item.itemId) !== id)
  )) return false;
  const beforeSlots = parseNativeQuickslotIndex(beforeHero), afterSlots = parseNativeQuickslotIndex(afterHero);
  if (!beforeSlots || !afterSlots) return false;
  const oldSourceSlots = beforeSlots.filter((slot) => String(slot.itemId) === id);
  const newSourceSlots = afterSlots.filter((slot) => String(slot.itemId) === id);
  if (remainder > 0) {
    if (newSourceSlots.length !== oldSourceSlots.length) return false;
    for (const oldSlot of oldSourceSlots) {
      const newSlot = newSourceSlots.find((slot) => Number(slot.slot) === Number(oldSlot.slot));
      if (!newSlot || Number(newSlot.quantity) !== remainder || String(newSlot.className) !== cls || String(newSlot.serializedBundle) !== String(newRows[0].serializedBundle) || !sameNativeItemValue(
        itemValueWithout(oldSlot, ["quantity", "serializedBundle"]),
        itemValueWithout(newSlot, ["quantity", "serializedBundle"])
      )) return false;
    }
  } else {
    if (newSourceSlots.length > oldSourceSlots.length) return false;
    for (const slot of newSourceSlots) {
      const oldSlot = oldSourceSlots.find((old) => Number(old.slot) === Number(slot.slot));
      if (!oldSlot || Number(slot.quantity) !== 0 || String(slot.className) !== cls || !sameNativeItemValue(
        itemValueWithout(oldSlot, ["quantity", "serializedBundle"]),
        itemValueWithout(slot, ["quantity", "serializedBundle"])
      )) return false;
    }
  }
  const unrelatedSlots = /* @__PURE__ */ __name((slots) => slots.filter((slot) => String(slot.itemId) !== id).slice().sort((a, b) => Number(a.slot) - Number(b.slot)), "unrelatedSlots");
  return sameNativeItemValue(unrelatedSlots(beforeSlots), unrelatedSlots(afterSlots));
}
__name(isValidNativeDropInventoryMutation, "isValidNativeDropInventoryMutation");
function isValidNativeDropHeapMutation(before, after, targetValue, detailsValue, acceptedValue) {
  const details = detailsValue, accepted = acceptedValue, target = Number(targetValue);
  if (!Array.isArray(before) || !Array.isArray(after) || !isValidNativeFloorItemIdentitySet(before) || !isValidNativeFloorItemIdentitySet(after) || !details || !accepted || !Number.isInteger(target) || target < 0 || accepted.actionType !== "DROP" || accepted.from !== target || accepted.targetPos !== target || accepted.heapId !== details.heapId || accepted.itemId !== details.itemId || accepted.resultItemId !== details.resultItemId || accepted.itemClass !== details.itemClass || accepted.expectedQuantity !== details.expectedQuantity || accepted.sourceQuantityBefore !== details.sourceQuantityBefore || accepted.stackable !== details.stackable) return false;
  const heapId = String(details.heapId || ""), resultId = String(details.resultItemId || "");
  const sourceId = String(details.itemId || ""), cls = String(details.itemClass || "");
  const qty = Number(details.expectedQuantity), sourceQuantity = Number(details.sourceQuantityBefore);
  if (!isValidStableMultiplayerId(heapId) || !isValidStableMultiplayerId(sourceId) || !isValidStableMultiplayerId(resultId) || cls.length < 1 || cls.length > 256 || !Number.isInteger(qty) || qty < 1 || qty > 1e5 || !Number.isInteger(sourceQuantity) || sourceQuantity < qty || sourceQuantity > 1e5 || typeof details.stackable !== "boolean" || qty < sourceQuantity && details.stackable !== true) return false;
  const oldAt = before.filter((h) => Number(h?.pos) === target);
  const newAt = after.filter((h) => Number(h?.pos) === target);
  if (oldAt.length > 1 || newAt.length !== 1 || String(newAt[0].heapId || "") !== heapId || !Array.isArray(newAt[0].items) || newAt[0].items.length === 0) return false;
  const oldHeap = oldAt[0] || null, newHeap = newAt[0];
  if (oldHeap) {
    if (String(oldHeap.heapId || "") !== heapId || oldHeap.type !== newHeap.type || oldHeap.seen !== newHeap.seen || oldHeap.haunted !== newHeap.haunted || oldHeap.autoExplored !== newHeap.autoExplored || !(oldHeap.hidden === newHeap.hidden || newHeap.hidden === false) || !Array.isArray(oldHeap.items)) return false;
  } else if (newHeap.type !== "HEAP") return false;
  for (const old of before) {
    if (oldHeap && String(old.heapId || "") === heapId) continue;
    const matching = after.filter((h) => String(h?.heapId || "") === String(old?.heapId || ""));
    if (matching.length !== 1 || !sameNativeItemValue(old, matching[0])) return false;
  }
  for (const current of after) {
    if (String(current?.heapId || "") === heapId) continue;
    if (before.filter((h) => String(h?.heapId || "") === String(current?.heapId || "")).length !== 1) return false;
  }
  const oldItems = oldHeap ? oldHeap.items : [];
  const newItems = newHeap.items;
  const results = newItems.filter((i) => String(i?.itemId || "") === resultId);
  if (results.length !== 1) return false;
  const result = results[0], oldResult = oldItems.filter((i) => String(i?.itemId || "") === resultId);
  if (String(result.className || "") !== cls || result.stackable !== details.stackable || !Number.isInteger(result.quantity) || result.quantity < 1 || typeof result.serializedBundle !== "string" || !result.serializedBundle.includes(resultId)) return false;
  if (!sameNativeItemValue(
    oldItems.filter((i) => String(i?.itemId || "") !== resultId),
    newItems.filter((i) => String(i?.itemId || "") !== resultId)
  )) return false;
  if (oldResult.length === 0) {
    return result.quantity === qty && (qty === sourceQuantity ? resultId === sourceId : resultId !== sourceId);
  }
  if (oldResult.length !== 1 || resultId === sourceId || details.stackable !== true || oldResult[0].stackable !== true || String(oldResult[0].className || "") !== cls) return false;
  const sameBundleFields = sameNativeItemValue(
    itemValueWithout(oldResult[0], ["quantity", "serializedBundle"]),
    itemValueWithout(result, ["quantity", "serializedBundle"])
  );
  if (!sameBundleFields) return false;
  const oldQuantity = Number(oldResult[0].quantity);
  const exactMerge = result.quantity === oldQuantity + qty;
  const nativeMissileMerge = cls.includes(".items.weapon.missiles.") && result.quantity >= Math.max(1, oldQuantity - qty) && result.quantity <= oldQuantity + qty && result.serializedBundle !== oldResult[0].serializedBundle;
  return exactMerge || nativeMissileMerge;
}
__name(isValidNativeDropHeapMutation, "isValidNativeDropHeapMutation");
function isValidNativePickupInventoryMutation(previousValue, nextValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const accepted = acceptedValue, before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  if (!accepted || accepted.actionType !== "PICKUP" || !before || !after) return false;
  const id = String(accepted.itemId || ""), cls = String(accepted.itemClass || ""), amount = Number(accepted.expectedQuantity);
  if (id.length < 8 || id.length > 80 || cls.length < 1 || cls.length > 256 || !Number.isInteger(amount) || amount < 1 || amount > 1e5 || !Number.isInteger(previous.gold) || !Number.isInteger(next.gold)) return false;
  const beforeMap = new Map(before.map((item) => [String(item.itemId), item]));
  const afterMap = new Map(after.map((item) => [String(item.itemId), item]));
  if (cls.endsWith(".Gold")) return next.gold === previous.gold + amount && sameNativeItemValue(before, after);
  if (previous.gold !== next.gold) return false;
  if (NATIVE_MULTIPLAYER_BAG_CLASSES.has(cls)) {
    const bundleText = String(accepted.itemBundle || "");
    const bundleRoot = parseNativeBundleObject(bundleText);
    const bagItem = nativeEquipmentBundleItem(bundleRoot);
    if (!bundleText || !bagItem || String(bagItem.__className || "") !== cls || !Array.isArray(bagItem.inventory) || bagItem.inventory.length !== 0 || amount !== 1 || accepted.stackable !== false || typeof accepted.itemBundle !== "string") return false;
    const added2 = after.filter((row) => String(row.itemId) === id);
    if (added2.length !== 1 || added2[0].containerId !== "BACKPACK" || added2[0].equipped !== false || String(added2[0].className) !== cls || added2[0].quantity !== 1 || String(added2[0].serializedBundle) !== bundleText || beforeMap.has(id) || after.length !== before.length + 1 || !sameNativeItemValue(before, after.filter((row) => String(row.itemId) !== id))) return false;
    for (const existing of before) {
      if (existing.containerId === "BACKPACK" && nativeBagCanHoldItemClass(cls, existing.className)) return false;
    }
    const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
    if (!beforeSlots || !afterSlots) return false;
    const oldForBag = beforeSlots.filter((slot) => String(slot.itemId) === id);
    const newForBag = afterSlots.filter((slot) => String(slot.itemId) === id);
    if (oldForBag.length > 1 || newForBag.length > 1) return false;
    if (oldForBag.length === 0) {
      if (newForBag.length !== 0) return false;
    } else if (oldForBag[0].quantity !== 0 || newForBag.length !== 1 || Number(newForBag[0].slot) !== Number(oldForBag[0].slot) || newForBag[0].className !== cls || newForBag[0].quantity !== 1 || newForBag[0].serializedBundle !== bundleText) return false;
    const withoutBag = /* @__PURE__ */ __name((slots) => slots.filter((slot) => String(slot.itemId) !== id).slice().sort((a, b) => Number(a.slot) - Number(b.slot)), "withoutBag");
    return sameNativeItemValue(withoutBag(beforeSlots), withoutBag(afterSlots));
  }
  if (cls.endsWith(".EnergyCrystal")) {
    const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
    return previous.inventoryBundle === next.inventoryBundle && Number.isInteger(previous.alchemyEnergy) && previous.alchemyEnergy >= 0 && Number.isInteger(next.alchemyEnergy) && next.alchemyEnergy === previous.alchemyEnergy + amount && next.alchemyEnergy <= 1e6 && sameNativeItemValue(before, after) && beforeSlots != null && afterSlots != null && sameNativeItemValue(beforeSlots, afterSlots);
  }
  if (cls.includes(".items.keys.")) {
    const field = cls.endsWith("IronKey") ? "ironKeyCount" : cls.endsWith("CrystalKey") ? "crystalKeyCount" : cls.endsWith("WornKey") ? "wornKeyCount" : cls.endsWith("GoldenKey") ? "goldenKeyCount" : "";
    if (!field || !sameNativeItemValue(before, after)) return false;
    for (const key of ["ironKeyCount", "crystalKeyCount", "wornKeyCount", "goldenKeyCount"]) {
      const oldCount = Number(previous[key]), newCount = Number(next[key]);
      if (!Number.isInteger(oldCount) || !Number.isInteger(newCount) || newCount !== oldCount + (key === field ? 1 : 0)) return false;
    }
    return true;
  }
  if (cls.endsWith(".Guidebook")) return sameNativeItemValue(before, after);
  const carrierPattern = cls.endsWith(".Dewdrop") ? /\.Waterskin$/ : cls.endsWith("TimekeepersHourglass$sandBag") ? /\.TimekeepersHourglass$/ : cls.endsWith("DriedRose$Petal") ? /\.DriedRose$/ : null;
  if (carrierPattern) {
    if (sameNativeItemValue(before, after)) return true;
    if (before.length !== after.length) return false;
    let changed = 0;
    for (const old of before) {
      const current = afterMap.get(String(old.itemId));
      if (!current) return false;
      if (sameNativeItemValue(old, current)) continue;
      if (!carrierPattern.test(String(old.className)) || !sameNativeItemValue(
        itemValueWithout(old, ["serializedBundle"]),
        itemValueWithout(current, ["serializedBundle"])
      )) return false;
      changed++;
    }
    return changed === 1;
  }
  if (beforeMap.has(id)) return false;
  const changedStacks = before.filter((old) => {
    const current = afterMap.get(String(old.itemId));
    return !!current && !sameNativeItemValue(old, current);
  });
  if (changedStacks.length === 1) {
    const old = changedStacks[0], current = afterMap.get(String(old.itemId));
    return old.stackable === true && accepted.stackable === true && String(old.className) === cls && current.quantity === old.quantity + amount && current.stackable === true && sameNativeItemValue(
      itemValueWithout(old, ["quantity", "serializedBundle"]),
      itemValueWithout(current, ["quantity", "serializedBundle"])
    ) && before.length === after.length && sameNativeItemValue(
      before.filter((item) => String(item.itemId) !== String(old.itemId)),
      after.filter((item) => String(item.itemId) !== String(old.itemId))
    );
  }
  if (changedStacks.length > 0 || after.length !== before.length + 1) return false;
  const added = after.filter((item) => !beforeMap.has(String(item.itemId)));
  return added.length === 1 && String(added[0].itemId) === id && String(added[0].className) === cls && added[0].quantity === amount && added[0].stackable === accepted.stackable && sameNativeItemValue(before, after.filter((item) => String(item.itemId) !== id));
}
__name(isValidNativePickupInventoryMutation, "isValidNativePickupInventoryMutation");
function isValidNativePickupIntent(level, dataValue, currentDepthValue, playerIdValue, player, trustedHeroStateValue) {
  const data = dataValue;
  const playerId = String(playerIdValue || "");
  const depth = Number(currentDepthValue);
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !isValidNativeFloorItemIdentitySet(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || playerId.length === 0 || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos)) return false;
  const pos = Number(data.itemPos), heapId = String(data.heapId || ""), itemId = String(data.itemId || "");
  const itemClass = String(data.itemClass || ""), quantity = data.expectedQuantity, stackable = data.stackable;
  const cost = data.engineActionCost;
  if (!Number.isInteger(pos) || pos !== Number(player.pos) || data.from !== pos || data.to !== pos || data.targetPos !== pos || data.depth !== depth || data.branch !== level.branch || data.branch !== 0 || heapId.length < 8 || heapId.length > 80 || itemId.length < 8 || itemId.length > 80 || itemClass.length === 0 || itemClass.length > 256 || !Number.isInteger(quantity) || quantity < 1 || quantity > 1e5 || typeof stackable !== "boolean" || !Number.isFinite(cost) || cost < 0 || cost > 10) return false;
  const matches = level.heaps.filter((heap2) => String(heap2?.heapId || "") === heapId);
  if (matches.length !== 1) return false;
  const heap = matches[0];
  if (Number(heap.pos) !== pos || String(heap.type) !== "HEAP" || !Array.isArray(heap.items) || heap.items.length === 0) return false;
  const top = heap.items[0];
  if (String(top?.itemId || "") !== itemId || String(top?.className || "") !== itemClass || Number(top?.quantity) !== quantity || top?.stackable !== stackable || typeof top?.serializedBundle !== "string" || !top.serializedBundle.includes(itemId)) return false;
  if (data.itemBundle !== void 0 && (typeof data.itemBundle !== "string" || data.itemBundle !== top.serializedBundle)) return false;
  if (itemClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.items.rings.")) {
    if (typeof trustedHeroStateValue !== "string") return false;
    let trustedHero;
    try {
      trustedHero = JSON.parse(trustedHeroStateValue);
    } catch (_) {
      return false;
    }
    const combat = parseNativeBundleObject(trustedHero?.combatBundle);
    if (!combat || nativeEquipmentTalentPoints(combat, "THIEFS_INTUITION") === 2) return false;
  }
  if (itemClass === "com.shatteredpixel.shatteredpixeldungeon.items.LostBackpack") return false;
  const nativeDartPrefix = "com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.darts.";
  if (itemClass.startsWith(nativeDartPrefix) && !itemClass.endsWith(".Dart")) {
    if (typeof trustedHeroStateValue !== "string") return false;
    let trustedHero;
    try {
      trustedHero = JSON.parse(trustedHeroStateValue);
    } catch (_) {
      return false;
    }
    const inventory = parseNativeInventoryIndex(trustedHero);
    if (!inventory || inventory.some((row) => String(row.className) === itemClass)) return false;
  }
  if (itemClass.toLowerCase().includes("bag")) {
    const bundleRoot = parseNativeBundleObject(data.itemBundle);
    const bagItem = nativeEquipmentBundleItem(bundleRoot);
    if (!NATIVE_MULTIPLAYER_BAG_CLASSES.has(itemClass) || typeof data.itemBundle !== "string" || !bagItem || String(bagItem.__className || "") !== itemClass || !Array.isArray(bagItem.inventory) || bagItem.inventory.length !== 0 || quantity !== 1 || stackable !== false) return false;
  }
  return true;
}
__name(isValidNativePickupIntent, "isValidNativePickupIntent");
function isValidNativePickupHeapMutation(previousHeaps, nextHeaps, targetValue, detailsValue, acceptedValue) {
  const details = detailsValue, accepted = acceptedValue, target = Number(targetValue);
  if (!Array.isArray(previousHeaps) || !Array.isArray(nextHeaps) || !details || !accepted || !isValidNativeFloorItemIdentitySet(previousHeaps) || !isValidNativeFloorItemIdentitySet(nextHeaps) || !Number.isInteger(target) || target < 0 || accepted.actionType !== "PICKUP" || accepted.branch !== 0 || accepted.targetPos !== target || accepted.from !== target || accepted.heapId !== details.heapId || accepted.itemId !== details.itemId || accepted.itemClass !== details.itemClass || accepted.expectedQuantity !== details.expectedQuantity || accepted.stackable !== details.stackable || accepted.itemBundle !== void 0 && accepted.itemBundle !== details.itemBundle || !Number.isInteger(accepted.depth) || accepted.depth < 1) return false;
  const heapId = String(details.heapId || ""), itemId = String(details.itemId || "");
  if (heapId.length < 8 || heapId.length > 80 || itemId.length < 8 || itemId.length > 80) return false;
  const canonical = /* @__PURE__ */ __name((value) => {
    if (Array.isArray(value)) return value.map(canonical);
    if (value && typeof value === "object") {
      const result = {};
      for (const key of Object.keys(value).sort()) result[key] = canonical(value[key]);
      return result;
    }
    return value;
  }, "canonical");
  const same = /* @__PURE__ */ __name((a, b) => JSON.stringify(canonical(a)) === JSON.stringify(canonical(b)), "same");
  const oldMatches = previousHeaps.filter((heap) => String(heap?.heapId || "") === heapId);
  const newMatches = nextHeaps.filter((heap) => String(heap?.heapId || "") === heapId);
  if (oldMatches.length !== 1 || newMatches.length > 1) return false;
  const oldHeap = oldMatches[0], newHeap = newMatches[0];
  if (Number(oldHeap.pos) !== target || !Array.isArray(oldHeap.items) || oldHeap.items.length === 0) return false;
  const top = oldHeap.items[0];
  if (String(top?.itemId || "") !== itemId || String(top?.className || "") !== String(details.itemClass || "") || Number(top?.quantity) !== Number(details.expectedQuantity) || top?.stackable !== details.stackable || typeof top?.serializedBundle !== "string" || !top.serializedBundle.includes(itemId)) return false;
  for (const heap of previousHeaps) {
    if (String(heap?.heapId || "") === heapId) continue;
    const next = nextHeaps.find((candidate) => String(candidate?.heapId || "") === String(heap?.heapId || ""));
    if (!next || !same(heap, next)) return false;
  }
  for (const heap of nextHeaps) {
    if (String(heap?.heapId || "") === heapId) continue;
    const old = previousHeaps.find((candidate) => String(candidate?.heapId || "") === String(heap?.heapId || ""));
    if (!old || !same(old, heap)) return false;
  }
  const remaining = oldHeap.items.slice(1);
  if (remaining.length === 0) return !newHeap && !nextHeaps.some((heap) => Number(heap?.pos) === target);
  return !!newHeap && Number(newHeap.pos) === target && String(newHeap.type) === String(oldHeap.type) && newHeap.seen === oldHeap.seen && newHeap.haunted === oldHeap.haunted && newHeap.hidden === oldHeap.hidden && newHeap.autoExplored === oldHeap.autoExplored && Array.isArray(newHeap.items) && same(newHeap.items, remaining);
}
__name(isValidNativePickupHeapMutation, "isValidNativePickupHeapMutation");
function isValidNativeThrowIntent(level, dataValue, depthValue, playerIdValue, player, heroStateValue) {
  const data = dataValue, depth = Number(depthValue), playerId = String(playerIdValue || "");
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !Array.isArray(level.tiles) || !isValidNativeFloorItemIdentitySet(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !playerId || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof heroStateValue !== "string") return false;
  const from = Number(player.pos), target = Number(data.targetPos);
  const itemId = String(data.itemId || ""), resultId = String(data.resultItemId || "");
  const projectileId = String(data.projectileItemId || "");
  const heapId = String(data.heapId || ""), cls = String(data.itemClass || "");
  const projectileImpact = data.projectileImpact === true;
  const width = Number(level.width), height = Number(level.height);
  if (data.from !== from || data.to !== target || Number(data.depth) !== depth || data.branch !== 0 || !Number.isInteger(width) || !Number.isInteger(height) || target < 0 || target >= width * height || Math.max(
    Math.abs(target % width - from % width),
    Math.abs(Math.floor(target / width) - Math.floor(from / width))
  ) > 12 || !isValidStableMultiplayerId(itemId) || !isValidStableMultiplayerId(resultId) || !isValidStableMultiplayerId(heapId) || !cls.includes(".items.weapon.missiles.") || data.expectedQuantity !== 1 || !Number.isInteger(data.sourceQuantityBefore) || data.sourceQuantityBefore < 1 || data.sourceQuantityBefore > 1e5 || typeof data.stackable !== "boolean" || data.stackable !== true || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10 || data.projectileImpact !== void 0 && data.projectileImpact !== true || projectileImpact && (!isValidStableMultiplayerId(projectileId) || (data.sourceQuantityBefore === 1 ? projectileId !== itemId : projectileId === itemId)) || !projectileImpact && data.projectileItemId !== void 0) return false;
  const tiles = level.tiles.filter((tile) => Number(tile?.pos) === target);
  if (tiles.length !== 1 || tiles[0].solid === true) return false;
  let hero;
  try {
    hero = JSON.parse(heroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero?.pos) !== from || !Number.isInteger(hero?.hp) || hero.hp <= 0) return false;
  const inventory = parseNativeInventoryIndex(hero);
  if (!inventory || !parseNativeQuickslotIndex(hero)) return false;
  const source = inventory.filter((item) => String(item.itemId) === itemId);
  if (source.length !== 1 || String(source[0].className) !== cls || Number(source[0].quantity) !== Number(data.sourceQuantityBefore) || source[0].stackable !== data.stackable) return false;
  if (projectileImpact && inventory.some((item) => String(item.itemId) === projectileId && String(item.itemId) !== itemId)) return false;
  if (projectileImpact && level.heaps.some((heap) => (Array.isArray(heap?.items) ? heap.items : []).some((item) => String(item?.itemId || "") === projectileId))) return false;
  const atTarget = level.heaps.filter((heap) => Number(heap?.pos) === target);
  if (atTarget.length > 1) return false;
  const oldHeap = atTarget[0] || null;
  if (oldHeap) {
    if (String(oldHeap.heapId || "") !== heapId || String(oldHeap.type) !== "HEAP" || !Array.isArray(oldHeap.items)) return false;
    const oldResult = oldHeap.items.filter((item) => String(item?.itemId || "") === resultId);
    if (oldResult.length > 1 || oldResult.length === 1 && (!data.stackable || oldResult[0].stackable !== true || String(oldResult[0].className || "") !== cls)) return false;
    if (oldResult.length === 0) {
      if (data.sourceQuantityBefore === 1 && resultId !== itemId || data.sourceQuantityBefore > 1 && resultId === itemId || level.heaps.some((heap) => (Array.isArray(heap?.items) ? heap.items : []).some((item) => String(item?.itemId || "") === resultId))) return false;
    } else if (resultId === itemId) return false;
  } else {
    if (level.heaps.some((heap) => String(heap?.heapId || "") === heapId) || level.heaps.some((heap) => (Array.isArray(heap?.items) ? heap.items : []).some((item) => String(item?.itemId || "") === resultId)) || data.sourceQuantityBefore === 1 && resultId !== itemId || data.sourceQuantityBefore > 1 && resultId === itemId) return false;
  }
  return true;
}
__name(isValidNativeThrowIntent, "isValidNativeThrowIntent");
function isValidNativeProjectileCombatIntent(level, dataValue, depthValue, playerIdValue, player, trustedHeroStateValue, attackerPosValue, combatTargetPosValue) {
  const data = dataValue;
  if (!data || data.projectileImpact !== true || Number(data.from) !== Number(attackerPosValue) || Number(data.to) !== Number(combatTargetPosValue) || Number(data.targetPos) !== Number(combatTargetPosValue)) return false;
  return isValidNativeThrowIntent(level, data, depthValue, playerIdValue, player, trustedHeroStateValue);
}
__name(isValidNativeProjectileCombatIntent, "isValidNativeProjectileCombatIntent");
function isValidNativeThrowInventoryMutation(previousValue, nextValue, detailsValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  if (!details || !before || !after || previous.gold !== next.gold || previous.inventoryBundle === next.inventoryBundle) return false;
  const id = String(details.itemId || ""), cls = String(details.itemClass || "");
  const oldSource = before.filter((item) => String(item.itemId) === id);
  const newSource = after.filter((item) => String(item.itemId) === id);
  if (!isValidStableMultiplayerId(id) || cls.length < 1 || cls.length > 256 || !Number.isInteger(details.sourceQuantityBefore) || details.sourceQuantityBefore < 1 || oldSource.length !== 1 || String(oldSource[0].className) !== cls || oldSource[0].quantity !== Number(details.sourceQuantityBefore) || oldSource[0].stackable !== details.stackable) return false;
  if (oldSource[0].quantity === 1) {
    if (newSource.length !== 0) return false;
  } else if (newSource.length !== 1 || newSource[0].quantity !== oldSource[0].quantity - 1 || !sameNativeItemValue(
    itemValueWithout(oldSource[0], ["quantity", "serializedBundle", "cursedKnown"]),
    itemValueWithout(newSource[0], ["quantity", "serializedBundle", "cursedKnown"])
  ) || oldSource[0].cursedKnown && !newSource[0].cursedKnown) return false;
  if (!sameNativeItemValue(
    before.filter((item) => String(item.itemId) !== id),
    after.filter((item) => String(item.itemId) !== id)
  )) return false;
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!beforeSlots || !afterSlots) return false;
  const oldSourceSlots = beforeSlots.filter((slot) => String(slot.itemId) === id);
  const newSourceSlots = afterSlots.filter((slot) => String(slot.itemId) === id);
  if (oldSource[0].quantity > 1) {
    if (newSourceSlots.length !== oldSourceSlots.length) return false;
    for (const oldSlot of oldSourceSlots) {
      const current = newSourceSlots.find((slot) => Number(slot.slot) === Number(oldSlot.slot));
      if (!current || Number(current.quantity) !== Number(oldSlot.quantity) - 1 || String(current.className) !== cls || String(current.serializedBundle) !== String(newSource[0].serializedBundle) || !sameNativeItemValue(
        itemValueWithout(oldSlot, ["quantity", "serializedBundle"]),
        itemValueWithout(current, ["quantity", "serializedBundle"])
      )) return false;
    }
  } else {
    if (newSourceSlots.length > oldSourceSlots.length) return false;
    for (const current of newSourceSlots) {
      const oldSlot = oldSourceSlots.find((slot) => Number(slot.slot) === Number(current.slot));
      if (!oldSlot || Number(current.quantity) !== 0 || String(current.className) !== cls || !sameNativeItemValue(
        itemValueWithout(oldSlot, ["quantity", "serializedBundle"]),
        itemValueWithout(current, ["quantity", "serializedBundle"])
      )) return false;
    }
  }
  const unrelated = /* @__PURE__ */ __name((slots) => slots.filter((slot) => String(slot.itemId) !== id).map((slot) => ({
    slot: slot.slot,
    itemId: slot.itemId,
    className: slot.className,
    quantity: slot.quantity,
    serializedBundle: slot.serializedBundle
  })).sort((a, b) => Number(a.slot) - Number(b.slot)), "unrelated");
  return sameNativeItemValue(unrelated(beforeSlots), unrelated(afterSlots));
}
__name(isValidNativeThrowInventoryMutation, "isValidNativeThrowInventoryMutation");
function isValidNativeThrowHeapMutation(previousHeaps, nextHeaps, targetValue, detailsValue, acceptedValue) {
  const details = detailsValue, accepted = acceptedValue, target = Number(targetValue);
  if (!Array.isArray(previousHeaps) || !Array.isArray(nextHeaps) || !isValidNativeFloorItemIdentitySet(previousHeaps) || !isValidNativeFloorItemIdentitySet(nextHeaps) || !details || !accepted || !Number.isInteger(target) || target < 0 || accepted.actionType !== "THROW" || accepted.targetPos !== target || accepted.itemId !== details.itemId || accepted.itemClass !== details.itemClass || accepted.heapId !== details.heapId || accepted.resultItemId !== details.resultItemId || accepted.expectedQuantity !== details.expectedQuantity || accepted.sourceQuantityBefore !== details.sourceQuantityBefore || accepted.stackable !== details.stackable) return false;
  const heapId = String(details.heapId || ""), resultId = String(details.resultItemId || ""), cls = String(details.itemClass || "");
  if (!isValidStableMultiplayerId(heapId) || !isValidStableMultiplayerId(resultId) || !isValidStableMultiplayerId(String(details.itemId || "")) || !cls.includes(".items.weapon.missiles.") || details.expectedQuantity !== 1) return false;
  const oldAt = previousHeaps.filter((heap) => Number(heap?.pos) === target);
  const newAt = nextHeaps.filter((heap) => Number(heap?.pos) === target);
  if (oldAt.length > 1 || newAt.length !== 1 || String(newAt[0].heapId || "") !== heapId || String(newAt[0].type) !== "HEAP" || !Array.isArray(newAt[0].items) || newAt[0].items.length === 0) return false;
  const oldHeap = oldAt[0] || null, newHeap = newAt[0];
  if (oldHeap && (String(oldHeap.heapId || "") !== heapId || String(oldHeap.type) !== "HEAP" || oldHeap.seen !== newHeap.seen || oldHeap.haunted !== newHeap.haunted || oldHeap.autoExplored !== newHeap.autoExplored || !(oldHeap.hidden === newHeap.hidden || newHeap.hidden === false) || !Array.isArray(oldHeap.items))) return false;
  if (!oldHeap && previousHeaps.some((heap) => String(heap?.heapId || "") === heapId)) return false;
  for (const old of previousHeaps) {
    if (oldHeap && String(old.heapId || "") === heapId) continue;
    const matches = nextHeaps.filter((heap) => String(heap?.heapId || "") === String(old?.heapId || ""));
    if (matches.length !== 1 || !sameNativeItemValue(old, matches[0])) return false;
  }
  for (const current of nextHeaps) {
    if (String(current?.heapId || "") === heapId) continue;
    if (previousHeaps.filter((heap) => String(heap?.heapId || "") === String(current?.heapId || "")).length !== 1) return false;
  }
  const oldItems = oldHeap ? oldHeap.items : [];
  const newResult = newHeap.items.filter((item) => String(item?.itemId || "") === resultId);
  if (newResult.length !== 1) return false;
  const result = newResult[0];
  if (String(result.className || "") !== cls || result.stackable !== details.stackable || !Number.isInteger(result.quantity) || result.quantity < 1 || typeof result.serializedBundle !== "string" || !result.serializedBundle.includes(resultId)) return false;
  const oldResult = oldItems.filter((item) => String(item?.itemId || "") === resultId);
  if (!sameNativeItemValue(
    oldItems.filter((item) => String(item?.itemId || "") !== resultId),
    newHeap.items.filter((item) => String(item?.itemId || "") !== resultId)
  )) return false;
  if (oldResult.length === 0) {
    return result.quantity === 1 && (Number(details.sourceQuantityBefore) === 1 && resultId === String(details.itemId) || Number(details.sourceQuantityBefore) > 1 && resultId !== String(details.itemId));
  }
  if (oldResult.length !== 1 || details.stackable !== true || oldResult[0].stackable !== true || String(oldResult[0].className || "") !== cls || resultId === String(details.itemId)) return false;
  const oldQuantity = Number(oldResult[0].quantity);
  const sameFields = sameNativeItemValue(
    itemValueWithout(oldResult[0], ["quantity", "serializedBundle"]),
    itemValueWithout(result, ["quantity", "serializedBundle"])
  );
  if (!sameFields) return false;
  const exactMerge = result.quantity === oldQuantity + 1;
  const missileDurabilityMerge = result.quantity >= Math.max(1, oldQuantity - 1) && result.quantity <= oldQuantity + 1 && result.serializedBundle !== oldResult[0].serializedBundle;
  return exactMerge || missileDurabilityMerge;
}
__name(isValidNativeThrowHeapMutation, "isValidNativeThrowHeapMutation");
function isValidNativeProjectileHeapResult(previousHeaps, nextHeaps, targetValue, detailsValue, allowNativeDeathLootAtTarget = false) {
  const details = detailsValue, target = Number(targetValue);
  if (!Array.isArray(previousHeaps) || !Array.isArray(nextHeaps) || !isValidNativeFloorItemIdentitySet(previousHeaps) || !isValidNativeFloorItemIdentitySet(nextHeaps) || !details || !Number.isInteger(target) || target < 0) return false;
  const heapId = String(details.heapId || ""), sourceId = String(details.itemId || "");
  const projectileId = String(details.projectileItemId || ""), resultId = String(details.resultItemId || "");
  const cls = String(details.itemClass || "");
  if (!isValidStableMultiplayerId(heapId) || !isValidStableMultiplayerId(sourceId) || !isValidStableMultiplayerId(projectileId) || !isValidStableMultiplayerId(resultId) || !cls.includes(".items.weapon.missiles.") || details.projectileImpact !== true || details.expectedQuantity !== 1 || !Number.isInteger(details.sourceQuantityBefore) || details.sourceQuantityBefore < 1 || details.stackable !== true) return false;
  const oldAt = previousHeaps.filter((heap) => Number(heap?.pos) === target);
  const nextAt = nextHeaps.filter((heap) => Number(heap?.pos) === target);
  if (oldAt.length > 1 || nextAt.length !== 1 || String(nextAt[0].heapId || "") !== heapId || String(nextAt[0].type) !== "HEAP" || !Array.isArray(nextAt[0].items)) return false;
  const oldHeap = oldAt[0] || null, nextHeap = nextAt[0];
  if (!oldHeap && previousHeaps.some((heap) => String(heap?.heapId || "") === heapId)) return false;
  if (!oldHeap && previousHeaps.some((heap) => (Array.isArray(heap?.items) ? heap.items : []).some((item) => [projectileId, resultId].includes(String(item?.itemId || ""))))) return false;
  if (oldHeap && (String(oldHeap.heapId || "") !== heapId || String(oldHeap.type) !== "HEAP" || oldHeap.seen !== nextHeap.seen || oldHeap.haunted !== nextHeap.haunted || oldHeap.autoExplored !== nextHeap.autoExplored || !(oldHeap.hidden === nextHeap.hidden || nextHeap.hidden === false))) return false;
  for (const old of previousHeaps) {
    if (oldHeap && String(old.heapId || "") === heapId) continue;
    const matches = nextHeaps.filter((heap) => String(heap?.heapId || "") === String(old?.heapId || ""));
    if (matches.length !== 1 || !sameNativeItemValue(old, matches[0])) return false;
  }
  for (const current of nextHeaps) {
    if (String(current?.heapId || "") === heapId) continue;
    if (previousHeaps.filter((heap) => String(heap?.heapId || "") === String(current?.heapId || "")).length !== 1) return false;
  }
  const oldItems = oldHeap ? oldHeap.items : [];
  const newItems = nextHeap.items;
  const oldResults = oldItems.filter((item) => String(item?.itemId || "") === resultId);
  const newResults = newItems.filter((item) => String(item?.itemId || "") === resultId);
  if (oldResults.length > 1 || newResults.length !== 1) return false;
  const result = newResults[0];
  if (String(result.className || "") !== cls || result.stackable !== true || !Number.isInteger(result.quantity) || result.quantity < 1 || typeof result.serializedBundle !== "string" || !result.serializedBundle.includes(resultId)) return false;
  if (!allowNativeDeathLootAtTarget && !sameNativeItemValue(
    oldItems.filter((item) => String(item?.itemId || "") !== resultId),
    newItems.filter((item) => String(item?.itemId || "") !== resultId)
  )) return false;
  if (oldResults.length === 0) {
    if (result.quantity !== 1 || resultId !== projectileId || (Number(details.sourceQuantityBefore) === 1 ? projectileId !== sourceId : projectileId === sourceId)) return false;
  } else {
    const old = oldResults[0], oldQuantity = Number(old.quantity);
    if (resultId === projectileId || old.stackable !== true || String(old.className || "") !== cls || !sameNativeItemValue(
      itemValueWithout(old, ["quantity", "serializedBundle"]),
      itemValueWithout(result, ["quantity", "serializedBundle"])
    )) return false;
    const exact = result.quantity === oldQuantity + 1;
    const durabilityMerge = result.quantity >= Math.max(1, oldQuantity - 1) && result.quantity <= oldQuantity + 1 && result.serializedBundle !== old.serializedBundle;
    if (!exact && !durabilityMerge) return false;
  }
  return true;
}
__name(isValidNativeProjectileHeapResult, "isValidNativeProjectileHeapResult");
function isValidNativeProjectileCombatResult(previousHeapsValue, dataValue, targetCellValue, deathPositionsValue, levelSizeValue) {
  const previousHeaps = previousHeapsValue, data = dataValue;
  const targetCell = Number(targetCellValue), deathPositions = deathPositionsValue;
  const levelSize = Number(levelSizeValue);
  if (!Array.isArray(previousHeaps) || !data || typeof data !== "object" || !isValidNativeFloorItemIdentitySet(previousHeaps) || !Number.isInteger(targetCell) || targetCell < 0 || !Number.isInteger(levelSize) || levelSize < 1 || targetCell >= levelSize || !Array.isArray(deathPositions) || deathPositions.some((pos) => !Number.isInteger(pos) || pos < 0 || pos >= levelSize)) return false;
  const details = data.projectileMutation;
  if (details == null) return data.projectileOutcome === void 0 && data.projectileHeaps === void 0;
  if (details.projectileImpact !== true || Number(details.targetPos) !== targetCell || Number(details.to) !== targetCell || !isValidStableMultiplayerId(String(details.projectileItemId || ""))) return false;
  const outcome = String(data.projectileOutcome || "");
  if (!["HEAP", "PIN_CUSHION", "CONSUMED"].includes(outcome)) return false;
  const uniqueDeathPositions = [...new Set(deathPositions.map((pos) => Number(pos)))];
  const hasDeaths = uniqueDeathPositions.length > 0;
  const extraLoot = data.heaps;
  const projectileHeaps = data.projectileHeaps;
  if (outcome === "HEAP") {
    if (!Array.isArray(projectileHeaps) || !isValidNativeProjectileHeapResult(
      previousHeaps,
      projectileHeaps,
      targetCell,
      details,
      uniqueDeathPositions.includes(targetCell)
    )) return false;
    const accepted = {
      actionType: "THROW",
      from: targetCell,
      targetPos: targetCell,
      heapId: details.heapId,
      itemId: details.itemId,
      resultItemId: details.resultItemId,
      itemClass: details.itemClass,
      expectedQuantity: details.expectedQuantity,
      sourceQuantityBefore: details.sourceQuantityBefore,
      stackable: details.stackable
    };
    if (!hasDeaths && !isValidNativeThrowHeapMutation(previousHeaps, projectileHeaps, targetCell, details, accepted)) return false;
    if (hasDeaths) {
      const allowedPositions = uniqueDeathPositions.includes(targetCell) ? uniqueDeathPositions : [...uniqueDeathPositions, targetCell];
      return Array.isArray(extraLoot) && sameNativeItemValue(extraLoot, projectileHeaps) && isValidNativeLootSnapshot(extraLoot, previousHeaps, allowedPositions, levelSize);
    }
    return extraLoot === void 0;
  }
  if (projectileHeaps !== void 0) return false;
  if (!hasDeaths && extraLoot !== void 0) return false;
  if (hasDeaths && (!Array.isArray(extraLoot) || !isValidNativeLootSnapshot(extraLoot, previousHeaps, uniqueDeathPositions, levelSize))) return false;
  const finalHeaps = hasDeaths ? extraLoot : previousHeaps;
  if (!isValidNativeFloorItemIdentitySet(finalHeaps) || finalHeaps.some((heap) => (Array.isArray(heap?.items) ? heap.items : []).some((item) => String(item?.itemId || "") === String(details.projectileItemId)))) return false;
  const buffs = String(data.targetBuffs || "");
  return outcome === "PIN_CUSHION" ? buffs.includes(String(details.projectileItemId)) : !buffs.includes(String(details.projectileItemId));
}
__name(isValidNativeProjectileCombatResult, "isValidNativeProjectileCombatResult");
function isValidNativeAlchemyIntent(level, dataValue, depthValue, playerIdValue, player, trustedHeroStateValue) {
  const data = dataValue, depth = Number(depthValue), playerId = String(playerIdValue || "");
  if (!level || !data || typeof data !== "object" || !Array.isArray(level.heaps) || !Number.isInteger(depth) || level.depth !== depth || level.branch !== 0 || level.locked !== false || !player || !playerId || String(player.state) !== "ALIVE" || !Number.isInteger(player.pos) || typeof trustedHeroStateValue !== "string") return false;
  const pos = Number(player.pos), beforeEnergy = Number(data.alchemyEnergyBefore), afterEnergy = Number(data.alchemyEnergyAfter);
  if (data.from !== pos || data.to !== pos || data.targetPos !== pos || Number(data.depth) !== depth || data.branch !== 0 || !Number.isFinite(data.engineActionCost) || data.engineActionCost < 0 || data.engineActionCost > 10 || !Number.isInteger(beforeEnergy) || beforeEnergy < 0 || beforeEnergy > 1e6 || !Number.isInteger(afterEnergy) || afterEnergy < 0 || afterEnergy > beforeEnergy || !Array.isArray(data.ingredients) || data.ingredients.length < 1 || data.ingredients.length > 3 || typeof data.resultItemId !== "string" || data.resultItemId.length < 8 || data.resultItemId.length > 80 || typeof data.resultItemClass !== "string" || data.resultItemClass.length < 1 || data.resultItemClass.length > 256 || !Number.isInteger(data.resultQuantity) || data.resultQuantity < 1 || data.resultQuantity > 1e5 || typeof data.resultStackable !== "boolean" || data.resultNativeValue !== void 0 && (!Number.isInteger(data.resultNativeValue) || data.resultNativeValue < 0 || data.resultNativeValue > 1e7) || data.resultNativeUnitValue !== void 0 && (!Number.isInteger(data.resultNativeUnitValue) || data.resultNativeUnitValue < -1 || data.resultNativeUnitValue > 1e7) || data.resultNativeValue !== void 0 && data.resultNativeUnitValue !== void 0 && data.resultNativeUnitValue >= 0 && data.resultNativeValue !== data.resultNativeUnitValue * data.resultQuantity && data.resultNativeUnitValue !== -1 || !["INVENTORY", "HEAP"].includes(String(data.resultLocation)) || typeof data.resultHeapId !== "string" || data.resultLocation === "INVENTORY" && data.resultHeapId !== "" || data.resultLocation === "HEAP" && (data.resultHeapId.length < 8 || data.resultHeapId.length > 80)) return false;
  let hero;
  try {
    hero = JSON.parse(trustedHeroStateValue);
  } catch (_) {
    return false;
  }
  if (Number(hero.pos) !== pos || !Number.isInteger(hero.hp) || hero.hp <= 0 || !Number.isInteger(hero.alchemyEnergy) || hero.alchemyEnergy !== beforeEnergy) return false;
  const inventory = parseNativeInventoryIndex(hero);
  if (!inventory || !parseNativeQuickslotIndex(hero)) return false;
  const used = /* @__PURE__ */ new Set();
  for (const source of data.ingredients) {
    const id = String(source && source.itemId || ""), cls = String(source && source.itemClass || "");
    if (id.length < 8 || id.length > 80 || used.has(id) || cls.length < 1 || cls.length > 256 || !Number.isInteger(source.sourceQuantityBefore) || source.sourceQuantityBefore < 1 || source.sourceQuantityBefore > 1e5 || !Number.isInteger(source.consumedQuantity) || source.consumedQuantity < 1 || source.consumedQuantity > source.sourceQuantityBefore || typeof source.stackable !== "boolean") return false;
    const old = inventory.filter((item) => String(item.itemId) === id);
    if (old.length !== 1 || String(old[0].className) !== cls || Number(old[0].quantity) !== source.sourceQuantityBefore || old[0].stackable !== source.stackable) return false;
    used.add(id);
  }
  if (!used.size) return false;
  if (data.resultLocation === "INVENTORY") {
    const match = inventory.filter((item) => String(item.itemId) === data.resultItemId);
    if (match.length > 1 || match.length === 1 && (String(match[0].className) !== data.resultItemClass || match[0].stackable !== data.resultStackable)) return false;
    return !level.heaps.some((heap) => (Array.isArray(heap.items) ? heap.items : []).some((item) => String(item.itemId || "") === data.resultItemId));
  }
  const at = level.heaps.filter((heap) => Number(heap.pos) === pos);
  if (at.length > 1 || at.length === 1 && (String(at[0].heapId || "") !== data.resultHeapId || String(at[0].type) !== "HEAP" || !Array.isArray(at[0].items)) || at.length === 0 && level.heaps.some((heap) => String(heap.heapId || "") === data.resultHeapId)) return false;
  const existing = at.length ? at[0].items.filter((item) => String(item.itemId || "") === data.resultItemId) : [];
  if (existing.length > 1 || existing.length === 1 && (!data.resultStackable || existing[0].stackable !== true || String(existing[0].className || "") !== data.resultItemClass)) return false;
  return existing.length === 1 || !level.heaps.some((heap) => (Array.isArray(heap.items) ? heap.items : []).some((item) => String(item.itemId || "") === data.resultItemId));
}
__name(isValidNativeAlchemyIntent, "isValidNativeAlchemyIntent");
function nativeAlchemyBuffsEqual(previous, next) {
  if (!Number.isInteger(previous?.buffCount) || previous.buffCount < 0 || previous.buffCount > 256 || previous.buffCount !== next?.buffCount) return false;
  for (let i = 0; i < previous.buffCount; i++) {
    if (previous["buff_" + i] !== next["buff_" + i] || Number(previous["buffCooldown_" + i]) !== Number(next["buffCooldown_" + i])) return false;
  }
  return true;
}
__name(nativeAlchemyBuffsEqual, "nativeAlchemyBuffsEqual");
function isValidNativeAlchemyInventoryMutation(previousValue, nextValue, detailsValue, acceptedValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousValue || ""));
    next = JSON.parse(String(nextValue || ""));
  } catch (_) {
    return false;
  }
  const details = detailsValue, accepted = acceptedValue;
  const before = parseNativeInventoryIndex(previous), after = parseNativeInventoryIndex(next);
  if (!details || !accepted || accepted.actionType !== "ALCHEMY" || !before || !after || !Array.isArray(details.ingredients) || !Array.isArray(accepted.ingredients) || !sameNativeItemValue(accepted.ingredients, details.ingredients) || accepted.resultItemId !== details.resultItemId || accepted.resultItemClass !== details.resultItemClass || accepted.resultQuantity !== details.resultQuantity || accepted.resultStackable !== details.resultStackable || accepted.resultLocation !== details.resultLocation || accepted.resultHeapId !== details.resultHeapId || details.resultNativeValue !== void 0 && accepted.resultNativeValue !== details.resultNativeValue || details.resultNativeUnitValue !== void 0 && accepted.resultNativeUnitValue !== details.resultNativeUnitValue || accepted.alchemyEnergyBefore !== details.alchemyEnergyBefore || accepted.alchemyEnergyAfter !== details.alchemyEnergyAfter || !Number.isInteger(previous.alchemyEnergy) || previous.alchemyEnergy !== details.alchemyEnergyBefore || !Number.isInteger(next.alchemyEnergy) || next.alchemyEnergy !== details.alchemyEnergyAfter || next.alchemyEnergy < 0 || next.alchemyEnergy > previous.alchemyEnergy || previous.gold !== next.gold || previous.inventoryBundle === next.inventoryBundle || !nativeAlchemyBuffsEqual(previous, next)) return false;
  const beforeById = /* @__PURE__ */ new Map(), afterById = /* @__PURE__ */ new Map(), consumed = /* @__PURE__ */ new Map();
  for (const item of before) {
    const id = String(item.itemId || "");
    if (beforeById.has(id)) return false;
    beforeById.set(id, item);
  }
  for (const item of after) {
    const id = String(item.itemId || "");
    if (afterById.has(id)) return false;
    afterById.set(id, item);
  }
  for (const source of details.ingredients) {
    const id = String(source.itemId || ""), old = beforeById.get(id);
    if (consumed.has(id) || !old || String(old.className) !== String(source.itemClass) || old.quantity !== source.sourceQuantityBefore || old.stackable !== source.stackable || !Number.isInteger(source.consumedQuantity) || source.consumedQuantity < 1 || source.consumedQuantity > old.quantity) return false;
    consumed.set(id, source);
  }
  if (!consumed.size) return false;
  const outputId = String(details.resultItemId), toInventory = details.resultLocation === "INVENTORY";
  const expected = /* @__PURE__ */ new Set();
  for (const old of before) {
    const id = String(old.itemId), spent = Number(consumed.get(id)?.consumedQuantity || 0);
    let quantity = Number(old.quantity) - spent;
    if (toInventory && id === outputId) {
      if (String(old.className) !== String(details.resultItemClass) || old.stackable !== details.resultStackable) return false;
      quantity += Number(details.resultQuantity);
    }
    const actual = afterById.get(id);
    if (quantity <= 0) {
      if (actual) return false;
      continue;
    }
    if (!actual || actual.quantity !== quantity || !sameNativeItemValue(
      itemValueWithout(old, ["quantity", "serializedBundle"]),
      itemValueWithout(actual, ["quantity", "serializedBundle"])
    )) return false;
    expected.add(id);
  }
  if (toInventory && !beforeById.has(outputId)) {
    const output = afterById.get(outputId);
    if (!output || String(output.className) !== String(details.resultItemClass) || output.quantity !== details.resultQuantity || output.stackable !== details.resultStackable) return false;
    expected.add(outputId);
  }
  if (toInventory && !afterById.has(outputId) || !toInventory && afterById.has(outputId) || expected.size !== afterById.size) return false;
  for (const id of afterById.keys()) if (!expected.has(id)) return false;
  const beforeSlots = parseNativeQuickslotIndex(previous), afterSlots = parseNativeQuickslotIndex(next);
  if (!beforeSlots || !afterSlots) return false;
  const allowed = /* @__PURE__ */ new Set([...consumed.keys(), outputId]);
  const stable = /* @__PURE__ */ __name((slots) => slots.filter((slot) => !allowed.has(String(slot.itemId))).map((slot) => ({
    slot: slot.slot,
    itemId: slot.itemId,
    className: slot.className,
    quantity: slot.quantity,
    serializedBundle: slot.serializedBundle
  })).sort((a, b) => Number(a.slot) - Number(b.slot)), "stable");
  return sameNativeItemValue(stable(beforeSlots), stable(afterSlots));
}
__name(isValidNativeAlchemyInventoryMutation, "isValidNativeAlchemyInventoryMutation");
function isValidNativeAlchemyHeapMutation(previousHeaps, nextHeaps, targetValue, detailsValue, acceptedValue) {
  const details = detailsValue, accepted = acceptedValue, target = Number(targetValue);
  if (!Array.isArray(previousHeaps) || !Array.isArray(nextHeaps) || !details || !accepted || accepted.actionType !== "ALCHEMY" || accepted.resultLocation !== details.resultLocation || accepted.resultItemId !== details.resultItemId || accepted.resultItemClass !== details.resultItemClass || accepted.resultQuantity !== details.resultQuantity || accepted.resultStackable !== details.resultStackable || accepted.resultHeapId !== details.resultHeapId || details.resultNativeValue !== void 0 && accepted.resultNativeValue !== details.resultNativeValue || details.resultNativeUnitValue !== void 0 && accepted.resultNativeUnitValue !== details.resultNativeUnitValue) return false;
  if (details.resultLocation === "INVENTORY") return sameNativeItemValue(previousHeaps, nextHeaps);
  if (details.resultLocation !== "HEAP" || !Number.isInteger(target) || target < 0) return false;
  const oldAt = previousHeaps.filter((heap) => Number(heap.pos) === target);
  const newAt = nextHeaps.filter((heap) => Number(heap.pos) === target);
  if (oldAt.length > 1 || newAt.length !== 1 || String(newAt[0].heapId || "") !== String(details.resultHeapId) || String(newAt[0].type) !== "HEAP" || !Array.isArray(newAt[0].items)) return false;
  const oldHeap = oldAt[0] || null, newHeap = newAt[0];
  if (oldHeap && (String(oldHeap.heapId || "") !== String(details.resultHeapId) || String(oldHeap.type) !== "HEAP" || oldHeap.seen !== newHeap.seen || oldHeap.haunted !== newHeap.haunted || oldHeap.hidden !== newHeap.hidden || oldHeap.autoExplored !== newHeap.autoExplored || !Array.isArray(oldHeap.items))) return false;
  if (!oldHeap && previousHeaps.some((heap) => String(heap.heapId || "") === String(details.resultHeapId))) return false;
  for (const old of previousHeaps) {
    if (oldHeap && String(old.heapId || "") === String(details.resultHeapId)) continue;
    const found = nextHeaps.filter((heap) => String(heap.heapId || "") === String(old.heapId || ""));
    if (found.length !== 1 || !sameNativeItemValue(old, found[0])) return false;
  }
  for (const current of nextHeaps) {
    if (String(current.heapId || "") === String(details.resultHeapId)) continue;
    if (previousHeaps.filter((heap) => String(heap.heapId || "") === String(current.heapId || "")).length !== 1) return false;
  }
  const oldItems = oldHeap ? oldHeap.items : [];
  const oldOutput = oldItems.filter((item) => String(item.itemId || "") === String(details.resultItemId));
  const newOutput = newHeap.items.filter((item) => String(item.itemId || "") === String(details.resultItemId));
  if (newOutput.length !== 1) return false;
  const output = newOutput[0];
  if (String(output.className || "") !== String(details.resultItemClass) || output.stackable !== details.resultStackable || !Number.isInteger(output.quantity) || output.quantity < 1 || typeof output.serializedBundle !== "string" || !output.serializedBundle.includes(String(details.resultItemId)) || details.resultNativeValue !== void 0 && output.nativeValue !== details.resultNativeValue || details.resultNativeUnitValue !== void 0 && output.nativeUnitValue !== details.resultNativeUnitValue) return false;
  if (!sameNativeItemValue(
    oldItems.filter((item) => String(item.itemId || "") !== String(details.resultItemId)),
    newHeap.items.filter((item) => String(item.itemId || "") !== String(details.resultItemId))
  )) return false;
  if (!oldOutput.length) return output.quantity === Number(details.resultQuantity);
  return oldOutput.length === 1 && details.resultStackable === true && oldOutput[0].stackable === true && String(oldOutput[0].className || "") === String(details.resultItemClass) && output.quantity === Number(oldOutput[0].quantity) + Number(details.resultQuantity) && sameNativeItemValue(
    itemValueWithout(oldOutput[0], ["quantity", "serializedBundle"]),
    itemValueWithout(output, ["quantity", "serializedBundle"])
  );
}
__name(isValidNativeAlchemyHeapMutation, "isValidNativeAlchemyHeapMutation");

// src/validators/world-state.ts
function isValidNativeMutationActionCost(previousHeroValue, nextHeroValue, acceptedActionCostValue) {
  let previous, next;
  try {
    previous = JSON.parse(String(previousHeroValue || ""));
    next = JSON.parse(String(nextHeroValue || ""));
  } catch (_) {
    return false;
  }
  const beforeCooldown = Number(previous?.cooldown);
  const afterCooldown = Number(next?.cooldown);
  const acceptedCost = Number(acceptedActionCostValue);
  if (!previous || typeof previous !== "object" || Array.isArray(previous) || !next || typeof next !== "object" || Array.isArray(next) || !Number.isFinite(beforeCooldown) || !Number.isFinite(afterCooldown) || !Number.isFinite(acceptedCost) || acceptedCost < 0 || acceptedCost > 10) return false;
  const nativeCost = Math.max(0, Math.min(10, afterCooldown - beforeCooldown));
  return Math.abs(nativeCost - acceptedCost) <= 0.06;
}
__name(isValidNativeMutationActionCost, "isValidNativeMutationActionCost");
function isValidNativeWorldMutation(previous, next, actionValue, fromValue, targetValue, trustedHeroStateValue, acceptedPickupIntentValue) {
  const action = String(actionValue || "");
  if (!["MOVE", "UNLOCK", "MINE", "INTERACT", "OPEN_CHEST", "PICKUP", "DROP", "EQUIP", "UNEQUIP", "BUY", "BUYBACK", "SELL", "USE_ITEM", "THROW", "ALCHEMY", "USE_ABILITY"].includes(action) || !hasCompleteNativeLevelSnapshot(previous) || !hasCompleteNativeLevelSnapshot(next) || next.nativeWorldMutation !== true || next.nativeWorldTick === true || Object.prototype.hasOwnProperty.call(next, "nativeWorldTurnCounter") || previous.depth !== next.depth || previous.branch !== 0 || next.branch !== 0 || previous.width !== next.width || previous.height !== next.height || previous.seed !== next.seed || previous.entrancePos !== next.entrancePos || previous.exitPos !== next.exitPos || previous.locked !== next.locked || previous.feeling !== next.feeling || previous.nativeLevelMetadataBundle !== next.nativeLevelMetadataBundle || !Array.isArray(previous.transitions) || !Array.isArray(next.transitions) || !Array.isArray(previous.tiles) || !Array.isArray(next.tiles)) return false;
  const from = fromValue, target = targetValue;
  const width = Number(previous.width), height = Number(previous.height), size = width * height;
  if (!Number.isInteger(from) || Number(from) < 0 || Number(from) >= size || !Number.isInteger(target) || Number(target) < 0 || Number(target) >= size) return false;
  const expectedHeroPos = action === "MOVE" ? Number(target) : Number(from);
  let beforeHero = null, afterHero = null;
  try {
    beforeHero = JSON.parse(String(trustedHeroStateValue ?? previous.heroStateJson ?? ""));
    afterHero = JSON.parse(String(next.heroStateJson || ""));
  } catch (_) {
    return false;
  }
  if (!beforeHero || !afterHero || afterHero.pos !== expectedHeroPos || !isValidNativeHeroStateJson(next.heroStateJson, {
    hp: afterHero.hp,
    ht: afterHero.ht,
    pos: expectedHeroPos,
    shielding: afterHero.shielding
  })) return false;
  const oldTargetTerrain = Number(previous.tiles.find((tile) => tile?.pos === Number(target))?.terrain);
  const newTargetTerrain = Number(next.tiles.find((tile) => tile?.pos === Number(target))?.terrain);
  const consumedNativeWell = action === "MOVE" && oldTargetTerrain === 24 && newTargetTerrain === 3;
  if (action === "MOVE" && (afterHero.ht !== beforeHero.ht || afterHero.hp > beforeHero.hp && !consumedNativeWell || afterHero.shielding > beforeHero.shielding && !consumedNativeWell)) return false;
  const canonical = /* @__PURE__ */ __name((value) => {
    if (Array.isArray(value)) return value.map(canonical);
    if (value && typeof value === "object") {
      const result = {};
      for (const key of Object.keys(value).sort()) result[key] = canonical(value[key]);
      return result;
    }
    return value;
  }, "canonical");
  const same = /* @__PURE__ */ __name((a, b) => JSON.stringify(canonical(a)) === JSON.stringify(canonical(b)), "same");
  if (action === "INTERACT" && !isValidNativeInteractInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson
  )) return false;
  if (action === "MINE" && !isValidNativeMineBuffMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails
  )) return false;
  if (["UNLOCK", "OPEN_CHEST", "PICKUP", "DROP", "EQUIP", "UNEQUIP", "BUY", "BUYBACK", "SELL", "INTERACT"].includes(action) && !isValidNativeUnchangedBuffState(trustedHeroStateValue || previous.heroStateJson, next.heroStateJson)) return false;
  if (action === "SELL" && (!isValidNativeSellInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !isValidNativeSellShopkeeperMutation(
    previous.mobs || [],
    next.mobs || [],
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !same(previous.heaps, next.heaps))) return false;
  if (action === "BUYBACK" && (!isValidNativeBuybackInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !isValidNativeBuybackShopkeeperMutation(
    previous.mobs || [],
    next.mobs || [],
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !same(previous.heaps, next.heaps))) return false;
  if (!same(previous.transitions, next.transitions)) return false;
  const stableEntityId = /* @__PURE__ */ __name((mob) => typeof mob?.entityId === "string" ? mob.entityId : "", "stableEntityId");
  const oldMobs = new Map((previous.mobs || []).map((m) => [stableEntityId(m), m]));
  const newMobs = new Map((next.mobs || []).map((m) => [stableEntityId(m), m]));
  if (oldMobs.size !== newMobs.size || oldMobs.has("") || newMobs.has("") || oldMobs.size !== (previous.mobs || []).length || newMobs.size !== (next.mobs || []).length) return false;
  for (const [entityId, oldMob] of oldMobs) {
    const newMob = newMobs.get(entityId);
    if (!newMob) return false;
    for (const key of [
      "name",
      "pos",
      "hp",
      "ht",
      "shielding",
      "state",
      "defenseSkill",
      "baseSpeed",
      "effectiveSpeed",
      "cooldown",
      "targetCell",
      "targetType",
      "targetEntityId",
      "enemySeen",
      "alerted",
      "buffs"
    ]) if (!same(oldMob[key], newMob[key])) return false;
    if (!same(oldMob.serializedBundle, newMob.serializedBundle) && !(action === "INTERACT" && Number(oldMob.pos) === Number(target)) && !(action === "SELL" && String(oldMob.entityId || "") === String(next.nativeMutationDetails?.shopEntityId || "")) && !(action === "BUYBACK" && String(oldMob.entityId || "") === String(next.nativeMutationDetails?.shopEntityId || ""))) return false;
  }
  const dist = /* @__PURE__ */ __name((a, b) => Math.max(
    Math.abs(a % width - b % width),
    Math.abs(Math.floor(a / width) - Math.floor(b / width))
  ), "dist");
  const oldTiles = new Map((previous.tiles || []).map((t) => [Number(t.pos), t]));
  const newTiles = new Map((next.tiles || []).map((t) => [Number(t.pos), t]));
  if (oldTiles.size !== size || newTiles.size !== size) return false;
  const terrainFlags = {
    0: [false, false, true, false, false, false, true, false],
    1: [true, false, false, false, false, false, false, false],
    2: [true, false, false, false, true, false, false, false],
    3: [true, false, false, false, false, false, false, false],
    4: [false, true, false, true, false, false, false, false],
    5: [true, true, false, true, true, false, false, false],
    6: [true, false, false, false, true, false, false, false],
    7: [true, false, false, false, false, false, false, false],
    8: [true, false, false, false, false, false, false, false],
    9: [true, false, false, false, false, false, false, false],
    10: [false, true, false, true, false, false, false, false],
    11: [true, false, false, false, false, false, false, false],
    12: [false, true, false, true, false, false, false, false],
    13: [false, true, false, true, true, false, false, false],
    14: [true, false, false, false, false, false, false, false],
    15: [true, false, false, true, true, false, false, false],
    16: [false, true, false, true, false, true, false, false],
    17: [true, false, false, false, false, true, false, false],
    18: [false, false, false, false, false, false, true, false],
    19: [true, false, false, false, false, false, false, false],
    20: [true, false, false, false, false, false, false, false],
    21: [false, true, false, false, false, false, false, false],
    22: [true, false, false, false, false, false, false, false],
    23: [false, true, false, false, false, false, false, false],
    24: [false, false, false, false, false, false, true, false],
    25: [false, true, false, false, false, false, false, false],
    26: [false, true, false, false, false, false, false, false],
    27: [false, true, false, true, true, false, false, false],
    28: [false, true, false, false, false, false, false, false],
    29: [true, false, false, false, false, false, false, true],
    30: [true, false, false, true, true, false, false, false],
    31: [false, true, false, false, false, false, false, false],
    32: [true, false, false, false, false, false, false, false],
    33: [false, true, false, false, false, false, false, false],
    34: [false, true, false, false, false, false, false, false],
    35: [false, true, false, false, false, false, false, false],
    36: [false, true, false, false, false, false, false, false],
    37: [true, false, false, false, false, false, false, false],
    38: [false, true, false, true, false, false, false, false]
  };
  const allowedTerrain = /* @__PURE__ */ __name((pos, a, b) => {
    if (a === b) return true;
    if (action === "MOVE") return pos === Number(from) && a === 6 && b === 5 || pos === Number(target) && a === 24 && b === 3 || pos === Number(target) && (a === 5 && b === 6 || [2, 15, 30, 9].includes(a) && [2, 9, 15, 30].includes(b) || a === 16 && b === 5 || a === 17 && [18, 19, 1].includes(b) || a === 18 && [19, 1].includes(b)) || dist(pos, Number(target)) <= 12 && (a === 16 && b === 5 || a === 17 && [18, 19].includes(b));
    if (action === "UNLOCK" && pos === Number(target)) return a === 10 && b === 5 || a === 38 && b === 5 || a === 31 && b === 1 || a === 21 && b === 22;
    if (action === "MINE" && dist(pos, Number(target)) <= 1) return [4, 12].includes(a) && b === 20 || a === 35 && b === 1 || a === 36 && b === 20;
    if (action === "INTERACT" && dist(pos, Number(target)) <= 1) return a === 13 && [1, 20, 2, 9].includes(b) || a === 27 && [1, 20].includes(b) || a === 16 && b === 5 || a === 17 && b === 18;
    return false;
  }, "allowedTerrain");
  for (let pos = 0; pos < size; pos++) {
    const a = oldTiles.get(pos), b = newTiles.get(pos);
    if (!a || !b) return false;
    const terrainChanged = Number(a.terrain) !== Number(b.terrain);
    if (terrainChanged && (dist(pos, Number(target)) > (action === "MOVE" ? 12 : action === "MINE" || action === "INTERACT" ? 1 : 0) || !allowedTerrain(pos, Number(a.terrain), Number(b.terrain)))) return false;
    if (terrainChanged) {
      const expected = terrainFlags[Number(b.terrain)];
      if (!expected) return false;
      const fields = ["passable", "solid", "pit", "losBlocking", "flammable", "secret", "avoid", "water"];
      for (let i = 0; i < fields.length; i++) {
        if (b[fields[i]] !== expected[i]) return false;
      }
    }
    for (const field of ["passable", "solid", "pit", "losBlocking", "flammable", "secret", "avoid", "water"]) {
      if (!same(a[field], b[field]) && !terrainChanged) return false;
    }
    for (const field of ["discoverable", "openSpace"]) {
      if (!same(a[field], b[field]) && dist(pos, expectedHeroPos) > 12 && !(action === "MINE" && dist(pos, Number(target)) <= 1)) return false;
    }
    if (!same(a.secret, b.secret) && !terrainChanged) return false;
  }
  const growthLocal = /* @__PURE__ */ __name((before, after) => {
    const oldSet = new Set(before || []), newSet = new Set(after || []);
    for (const p of oldSet) if (!newSet.has(p)) return false;
    for (const p of newSet) if (!oldSet.has(p) && dist(p, expectedHeroPos) > 12) return false;
    return true;
  }, "growthLocal");
  if (!growthLocal(previous.visitedPositions || [], next.visitedPositions || []) || !growthLocal(previous.mappedPositions || [], next.mappedPositions || [])) return false;
  if (action === "MOVE" && !isValidNativeMovementHeapMutation(previous, next, target)) return false;
  if (action === "MINE" && (!isValidNativeMineInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || Number(previous.tiles.find((tile) => tile?.pos === Number(target))?.terrain) !== Number(next.nativeMutationDetails?.sourceTerrain) || !isValidNativeMineHeapMutation(
    previous.heaps,
    next.heaps,
    from,
    target,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ))) return false;
  if (action === "MINE" && Number(next.nativeMutationDetails?.sourceTerrain) === 12) {
    const inventoryChanged = beforeHero.inventoryBundle !== afterHero.inventoryBundle || beforeHero.inventoryItemsJson !== afterHero.inventoryItemsJson || beforeHero.nativeItemEconomyJson !== afterHero.nativeItemEconomyJson || beforeHero.quickslotsJson !== afterHero.quickslotsJson;
    const floorChanged = !same(previous.heaps, next.heaps);
    if (inventoryChanged === floorChanged) return false;
  }
  if (action === "PICKUP" && (!isValidNativePickupHeapMutation(
    previous.heaps,
    next.heaps,
    target,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !isValidNativePickupInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    acceptedPickupIntentValue
  ))) return false;
  if (action === "DROP" && (!isValidNativeDropInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails
  ) || !isValidNativeDropHeapMutation(
    previous.heaps,
    next.heaps,
    target,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ))) return false;
  if (action === "BUY" && (!isValidNativeBuyInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !isValidNativeBuyHeapMutation(
    previous.heaps,
    next.heaps,
    target,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ))) return false;
  if (action === "USE_ITEM" && !isValidNativeUseItemMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  )) return false;
  if (action === "THROW" && (!isValidNativeThrowInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails
  ) || !isValidNativeThrowHeapMutation(
    previous.heaps,
    next.heaps,
    target,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !same(previous.tiles, next.tiles) || !same(previous.traps, next.traps) || !same(previous.plants, next.plants) || !same(previous.blobs, next.blobs) || !same(previous.transitions, next.transitions) || !same(previous.visitedPositions, next.visitedPositions) || !same(previous.mappedPositions, next.mappedPositions))) return false;
  if (action === "ALCHEMY" && (!isValidNativeAlchemyInventoryMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !isValidNativeAlchemyHeapMutation(
    previous.heaps,
    next.heaps,
    target,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !same(previous.tiles, next.tiles) || !same(previous.traps, next.traps) || !same(previous.plants, next.plants) || !same(previous.blobs, next.blobs) || !same(previous.transitions, next.transitions) || !same(previous.visitedPositions, next.visitedPositions) || !same(previous.mappedPositions, next.mappedPositions))) return false;
  if (action === "USE_ABILITY" && (!isValidNativeAbilityMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  ) || !same(previous.heaps, next.heaps) || !same(previous.tiles, next.tiles) || !same(previous.traps, next.traps) || !same(previous.plants, next.plants) || !same(previous.blobs, next.blobs) || !same(previous.transitions, next.transitions) || !same(previous.visitedPositions, next.visitedPositions) || !same(previous.mappedPositions, next.mappedPositions))) return false;
  if ((action === "EQUIP" || action === "UNEQUIP") && !isValidNativeEquipmentMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    action,
    next.nativeMutationDetails,
    acceptedPickupIntentValue
  )) return false;
  if (action === "OPEN_CHEST" && !isValidNativeChestHeapMutation(
    previous.heaps,
    next.heaps,
    target,
    next.nativeMutationDetails,
    acceptedPickupIntentValue,
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson
  )) return false;
  if (action !== "OPEN_CHEST" && action !== "MINE" && action !== "MOVE" && action !== "PICKUP" && action !== "DROP" && action !== "BUY" && action !== "THROW" && action !== "ALCHEMY" && !same(previous.heaps, next.heaps)) return false;
  if (action === "OPEN_CHEST") {
    const before = new Map((previous.heaps || []).map((h) => [Number(h.pos), h]));
    const after = new Map((next.heaps || []).map((h) => [Number(h.pos), h]));
    const oldHeap2 = before.get(Number(target));
    if (!oldHeap2 || !["CHEST", "LOCKED_CHEST", "CRYSTAL_CHEST"].includes(String(oldHeap2.type))) return false;
    for (const pos of /* @__PURE__ */ new Set([...before.keys(), ...after.keys()])) {
      if (!same(before.get(pos), after.get(pos)) && pos !== Number(target)) return false;
    }
  }
  const localRowsUnchangedOutside = /* @__PURE__ */ __name((beforeRows, afterRows, radius) => {
    if (!Array.isArray(beforeRows) || !Array.isArray(afterRows)) return false;
    const index = /* @__PURE__ */ __name((rows) => {
      const result = /* @__PURE__ */ new Map();
      for (const row of rows) {
        const pos = Number(row?.pos);
        if (!Number.isInteger(pos) || pos < 0 || pos >= size || result.has(pos)) return null;
        result.set(pos, row);
      }
      return result;
    }, "index");
    const before = index(beforeRows), after = index(afterRows);
    if (!before || !after) return false;
    for (const pos of /* @__PURE__ */ new Set([...before.keys(), ...after.keys()])) {
      if (!same(before.get(pos), after.get(pos)) && dist(pos, expectedHeroPos) > radius) return false;
    }
    return true;
  }, "localRowsUnchangedOutside");
  if (action === "MOVE") {
    if (!localRowsUnchangedOutside(previous.traps, next.traps, 3) || !localRowsUnchangedOutside(previous.plants, next.plants, 1)) return false;
  } else if (!same(previous.traps, next.traps) || !same(previous.plants, next.plants)) return false;
  if (action === "MOVE" && !same(previous.blobs, next.blobs)) {
    const old = new Map((previous.blobs || []).map((b) => [String(b.className), b]));
    const curr = new Map((next.blobs || []).map((b) => [String(b.className), b]));
    const oldTrapRows = new Map((previous.traps || []).map((t) => [Number(t.pos), t]));
    const newTrapRows = new Map((next.traps || []).map((t) => [Number(t.pos), t]));
    const activatedNearTarget = [.../* @__PURE__ */ new Set([...oldTrapRows.keys(), ...newTrapRows.keys()])].some((pos) => {
      const oldTrap = oldTrapRows.get(pos), newTrap = newTrapRows.get(pos);
      return dist(pos, Number(target)) <= 3 && !!oldTrap && oldTrap.active === true && (!newTrap || newTrap.active === false);
    });
    const trapSpawnedBlobTypes = /* @__PURE__ */ new Set([
      "Fire",
      "ToxicGas",
      "ParalyticGas",
      "ConfusionGas",
      "CorrosiveGas",
      "StenchGas",
      "PoisonGas",
      "Electricity",
      "Freezing",
      "Foliage",
      "SmokeScreen"
    ]);
    for (const name of /* @__PURE__ */ new Set([...old.keys(), ...curr.keys()])) {
      if (same(old.get(name), curr.get(name))) continue;
      if (name.endsWith(".Web") && old.has(name) && curr.has(name)) continue;
      const leaf = name.substring(name.lastIndexOf(".") + 1);
      if (!activatedNearTarget || !name.includes(".actors.blobs.") || !trapSpawnedBlobTypes.has(leaf)) return false;
    }
  }
  const keyFields = ["ironKeyCount", "crystalKeyCount", "wornKeyCount", "goldenKeyCount"];
  for (const field of keyFields) if (!Number.isInteger(beforeHero[field]) || beforeHero[field] < 0 || !Number.isInteger(afterHero[field]) || afterHero[field] < 0) return false;
  if (typeof beforeHero.inventoryBundle !== "string" || typeof afterHero.inventoryBundle !== "string") return false;
  if (action !== "INTERACT" && action !== "MINE" && action !== "PICKUP" && action !== "DROP" && action !== "EQUIP" && action !== "UNEQUIP" && action !== "BUY" && action !== "SELL" && beforeHero.inventoryBundle !== afterHero.inventoryBundle) return false;
  if (action === "PICKUP" && beforeHero.inventoryBundle === afterHero.inventoryBundle && beforeHero.notesBundle === afterHero.notesBundle && beforeHero.questStateBundle === afterHero.questStateBundle && beforeHero.ironKeyCount === afterHero.ironKeyCount && beforeHero.crystalKeyCount === afterHero.crystalKeyCount && beforeHero.wornKeyCount === afterHero.wornKeyCount && beforeHero.goldenKeyCount === afterHero.goldenKeyCount) return false;
  const targetTerrain = Number(oldTiles.get(Number(target))?.terrain);
  const oldHeap = (previous.heaps || []).find((h) => Number(h.pos) === Number(target));
  const requiredKey = action === "UNLOCK" ? targetTerrain === 10 ? "ironKeyCount" : targetTerrain === 31 ? "crystalKeyCount" : targetTerrain === 21 ? "wornKeyCount" : null : action === "OPEN_CHEST" ? oldHeap?.type === "LOCKED_CHEST" ? "goldenKeyCount" : oldHeap?.type === "CRYSTAL_CHEST" ? "crystalKeyCount" : null : null;
  if (requiredKey) {
    for (const field of keyFields) if (afterHero[field] !== beforeHero[field] - (field === requiredKey ? 1 : 0)) return false;
    if (typeof beforeHero.notesBundle !== "string" || typeof afterHero.notesBundle !== "string" || beforeHero.notesBundle === afterHero.notesBundle) return false;
  } else if (action !== "INTERACT" && action !== "MINE" && action !== "PICKUP") {
    for (const field of keyFields) if (beforeHero[field] !== afterHero[field]) return false;
    if (beforeHero.notesBundle !== afterHero.notesBundle) return false;
  }
  if (action !== "INTERACT" && action !== "PICKUP" && beforeHero.questStateBundle !== afterHero.questStateBundle) return false;
  if (!isValidNativeItemEconomyIndexMutation(
    trustedHeroStateValue || previous.heroStateJson,
    next.heroStateJson,
    action,
    next.nativeMutationDetails,
    previous.heaps,
    next.heaps
  )) return false;
  return true;
}
__name(isValidNativeWorldMutation, "isValidNativeWorldMutation");
function hasCompleteNativeLevelSnapshot(level) {
  if (!level || typeof level !== "object" || level.schemaVersion !== 1 || level.branch !== 0 || !Number.isInteger(level.depth) || level.depth < 1 || level.depth > 100 || !Number.isInteger(level.width) || !Number.isInteger(level.height) || level.width < 8 || level.height < 8 || level.width > 100 || level.height > 100 || !Number.isFinite(level.seed) || !Number.isInteger(level.entrancePos) || !Number.isInteger(level.exitPos)) return false;
  const size = level.width * level.height;
  if (level.entrancePos < 0 || level.entrancePos >= size || level.exitPos < 0 || level.exitPos >= size) return false;
  if (level.nativeRemoteHeroActorIds !== void 0) {
    if (!Array.isArray(level.nativeRemoteHeroActorIds) || level.nativeRemoteHeroActorIds.length > 8192) return false;
    const remoteActorIds = /* @__PURE__ */ new Set();
    for (const value of level.nativeRemoteHeroActorIds) {
      if (!Number.isInteger(value) || value < 1 || remoteActorIds.has(value)) return false;
      remoteActorIds.add(value);
    }
  }
  const arrays = ["tiles", "transitions", "heaps", "traps", "blobs", "plants", "mobs", "visitedPositions", "mappedPositions"];
  if (arrays.some((key) => !Array.isArray(level[key]))) return false;
  if (level.tiles.length !== size || level.transitions.length > 128 || level.heaps.length > size || level.traps.length > size || level.plants.length > size || level.blobs.length > 128 || level.mobs.length > 512 || level.visitedPositions.length > size || level.mappedPositions.length > size || typeof level.locked !== "boolean" || !["NONE", "CHASM", "WATER", "GRASS", "DARK", "LARGE", "TRAPS", "SECRETS"].includes(String(level.feeling)) || typeof level.heroStateJson !== "string" || level.heroStateJson.length > 2e5 || typeof level.nativeLevelMetadataBundle !== "string" || level.nativeLevelMetadataBundle.length === 0 || level.nativeLevelMetadataBundle.length > 2e5) return false;
  const bundle = /* @__PURE__ */ __name((value) => typeof value === "string" && value.length > 0 && value.length <= 2e5, "bundle");
  const inBounds = /* @__PURE__ */ __name((value) => Number.isInteger(value) && value >= 0 && value < size, "inBounds");
  const uniquePositionRows = /* @__PURE__ */ __name((rows) => {
    const seen = /* @__PURE__ */ new Set();
    for (const row of rows) {
      const pos = row?.pos;
      if (!inBounds(pos) || seen.has(pos)) return false;
      seen.add(pos);
    }
    return true;
  }, "uniquePositionRows");
  const uniqueCells = /* @__PURE__ */ __name((cells) => {
    const seen = /* @__PURE__ */ new Set();
    for (const pos of cells) {
      if (!inBounds(pos) || seen.has(pos)) return false;
      seen.add(pos);
    }
    return true;
  }, "uniqueCells");
  const tileFlags = [
    "passable",
    "solid",
    "pit",
    "losBlocking",
    "flammable",
    "secret",
    "avoid",
    "water",
    "discoverable",
    "openSpace"
  ];
  const tilePositions = /* @__PURE__ */ new Set();
  for (const tile of level.tiles) {
    if (!inBounds(tile?.pos) || tilePositions.has(tile.pos) || !Number.isInteger(tile?.terrain) || tile.terrain < 0 || tile.terrain > 255 || tileFlags.some((flag) => typeof tile?.[flag] !== "boolean")) return false;
    tilePositions.add(tile.pos);
  }
  if (tilePositions.size !== size || !uniqueCells(level.visitedPositions) || !uniqueCells(level.mappedPositions)) return false;
  const transitionTypes = ["SURFACE", "REGULAR_ENTRANCE", "REGULAR_EXIT", "BRANCH_ENTRANCE", "BRANCH_EXIT"];
  for (const transition of level.transitions) {
    const type = String(transition?.type ?? "");
    const targetType = String(transition?.targetType ?? "");
    const targetDepth = transition?.targetDepth;
    const targetBranch = transition?.targetBranch;
    if (!inBounds(transition?.pos) || !transitionTypes.includes(type) || targetType !== "" && !transitionTypes.includes(targetType) || !Number.isInteger(targetDepth) || targetDepth < (type === "SURFACE" ? 0 : 1) || targetDepth > 100 || !Number.isInteger(targetBranch) || targetBranch < 0 || targetBranch > 32) return false;
  }
  if (!uniquePositionRows(level.heaps) || !uniquePositionRows(level.traps) || !uniquePositionRows(level.plants)) return false;
  const heapTypes = ["HEAP", "FOR_SALE", "CHEST", "LOCKED_CHEST", "CRYSTAL_CHEST", "TOMB", "SKELETON", "REMAINS"];
  const stableHeapIds = /* @__PURE__ */ new Set();
  const stableItemIds = /* @__PURE__ */ new Set();
  for (const heap of level.heaps) {
    const heapId = String(heap?.heapId || "");
    if (heapId && (heapId.length < 8 || heapId.length > 80 || stableHeapIds.has(heapId))) return false;
    if (heapId) stableHeapIds.add(heapId);
    if (!heapTypes.includes(String(heap?.type)) || !Array.isArray(heap?.items) || heap.items.length > 512 || typeof heap?.seen !== "boolean" || typeof heap?.haunted !== "boolean" || typeof heap?.hidden !== "boolean" || typeof heap?.autoExplored !== "boolean") return false;
    for (const item of heap.items) {
      const itemId = String(item?.itemId || "");
      if (itemId && (itemId.length < 8 || itemId.length > 80 || stableItemIds.has(itemId) || typeof item?.stackable !== "boolean" || !bundle(item?.serializedBundle) || !String(item.serializedBundle).includes(itemId))) return false;
      if (heapId && !itemId) return false;
      if (itemId) stableItemIds.add(itemId);
      if (!bundle(item?.serializedBundle) || !Number.isInteger(item?.quantity) || item.quantity < 1 || item.quantity > 1e5 || !Number.isInteger(item?.level) || item.level < -100 || item.level > 1e4 || typeof item?.cursed !== "boolean" || typeof item?.cursedKnown !== "boolean" || item.shopPrice !== void 0 && (!Number.isInteger(item.shopPrice) || item.shopPrice < -1 || item.shopPrice > 1e7) || String(heap.type) === "FOR_SALE" && (!Number.isInteger(item.shopPrice) || item.shopPrice < 0)) return false;
    }
  }
  for (const trap of level.traps) {
    if (!bundle(trap?.serializedBundle) || typeof trap?.active !== "boolean" || typeof trap?.visible !== "boolean" || typeof trap?.reclaimed !== "boolean" || !Number.isInteger(trap?.color) || !Number.isInteger(trap?.shape)) return false;
  }
  for (const plant of level.plants) {
    if (!bundle(plant?.serializedBundle) || typeof plant?.className !== "string" || plant.className.length === 0) return false;
  }
  const blobTypes = /* @__PURE__ */ new Set();
  for (const blob of level.blobs) {
    const className = String(blob?.className ?? "");
    if (className.length === 0 || blobTypes.has(className) || !bundle(blob?.serializedBundle) || !Number.isFinite(blob?.cooldown) || blob.cooldown < 0 || blob.cooldown > 1e5) return false;
    blobTypes.add(className);
  }
  const mobIds = /* @__PURE__ */ new Set();
  const mobPositions = /* @__PURE__ */ new Set();
  const entityIds = /* @__PURE__ */ new Set();
  for (const mob of level.mobs) {
    const entityId = mob?.entityId;
    const rewardKeys = [
      "rewardClassName",
      "rewardEligible",
      "rewardExp",
      "rewardMaxLevel",
      "rewardSpawningWeight",
      "rewardMonkEnergy"
    ];
    const hasRewardContract = rewardKeys.some((key) => mob?.[key] !== void 0);
    if (hasRewardContract) {
      const nativeMob = parseNativeBundleObject(mob?.serializedBundle)?.mob;
      const rewardClassName = String(mob?.rewardClassName || "");
      if (typeof mob?.rewardEligible !== "boolean" || !Number.isInteger(mob?.rewardExp) || mob.rewardExp < 0 || mob.rewardExp > 1e5 || !Number.isInteger(mob?.rewardMaxLevel) || mob.rewardMaxLevel < -1 || mob.rewardMaxLevel > 1e3 || !Number.isFinite(mob?.rewardSpawningWeight) || mob.rewardSpawningWeight < 0 || mob.rewardSpawningWeight > 1e4 || ![0.5, 1, 3, 5].includes(Number(mob?.rewardMonkEnergy)) || rewardClassName.length < 1 || rewardClassName.length > 240 || rewardClassName !== String(nativeMob?.__className || "")) return false;
    }
    if (!Number.isInteger(mob?.mobId) || mob.mobId < 1 || mobIds.has(mob.mobId) || !inBounds(mob?.pos) || mobPositions.has(mob.pos) || !Number.isInteger(mob?.hp) || mob.hp < 0 || !Number.isInteger(mob?.ht) || mob.ht < 1 || mob.hp > mob.ht || typeof mob?.name !== "string" || mob.name.length === 0 || typeof mob?.entityId !== "string" || entityId.length > 80 || entityId.length > 0 && (entityId.length < 8 || entityIds.has(entityId)) || !Number.isInteger(mob?.shielding) || mob.shielding < 0 || mob.shielding > 1e5 || typeof mob?.state !== "string" || mob.state.length > 80 || !Number.isInteger(mob?.defenseSkill) || !Number.isFinite(mob?.baseSpeed) || mob.baseSpeed <= 0 || mob.baseSpeed > 100 || !Number.isFinite(mob?.effectiveSpeed) || mob.effectiveSpeed <= 0 || mob.effectiveSpeed > 1e3 || !Number.isFinite(mob?.cooldown) || mob.cooldown < 0 || mob.cooldown > 1e5 || !Number.isInteger(mob?.targetCell) || mob.targetCell < -1 || mob.targetCell >= size || !["NONE", "MOB", "PLAYER"].includes(String(mob?.targetType)) || typeof mob?.targetEntityId !== "string" || mob.targetEntityId.length > 128 || (mob.targetType === "MOB" || mob.targetType === "PLAYER") && mob.targetEntityId.length < 8 || typeof mob?.enemySeen !== "boolean" || typeof mob?.alerted !== "boolean" || !bundle(mob?.serializedBundle) || !Array.isArray(mob?.buffs) || mob.buffs.length > 256 || mob.buffs.some((buff) => !bundle(buff?.serializedBundle) || !Number.isFinite(buff?.cooldown) || buff.cooldown < 0 || buff.cooldown > 1e5)) return false;
    mobIds.add(mob.mobId);
    mobPositions.add(mob.pos);
    if (entityId.length > 0) entityIds.add(entityId);
  }
  if (level.nativeWorldTick === true) {
    if (!Number.isSafeInteger(level.nativeWorldTurnCounter) || level.nativeWorldTurnCounter < 1 || !Number.isFinite(level.nativeActorClock) || level.nativeActorClock < 0 || level.nativeActorClock > 1e9 || !Number.isInteger(level.nativeWorldActorId) || level.nativeWorldActorId < 1 || typeof level.nativeWorldActorClass !== "string" || level.nativeWorldActorClass.length < 1 || level.nativeWorldActorClass.length > 240 || !["MOB", "MOB_BUFF", "BLOB", "RESPAWNER"].includes(String(level.nativeWorldActorKind)) || typeof level.nativeWorldActorEntityId !== "string" || level.nativeWorldActorEntityId.length > 80 || typeof level.nativeMobEntityId !== "string" || level.nativeMobEntityId.length > 80 || !Number.isInteger(level.nativeMobActorId) || level.nativeMobActorId < -1) return false;
    if ((level.nativeWorldActorKind === "MOB" || level.nativeWorldActorKind === "MOB_BUFF") && (level.nativeWorldActorEntityId.length < 8 || level.nativeMobEntityId !== level.nativeWorldActorEntityId || level.nativeMobActorId < 1)) return false;
  }
  return true;
}
__name(hasCompleteNativeLevelSnapshot, "hasCompleteNativeLevelSnapshot");
var NATIVE_MOB_SAFE_FLAVOUR_EXPIRY = /* @__PURE__ */ new Set([
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Bless",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Foresight",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Invulnerability",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Charm",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Daze",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Weakness",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.BlobImmunity",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hex",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Sleep",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Vulnerable",
  "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.FrostImbue"
]);
function nativeMobBuffSnapshotMob(mob, actorClock, checkClock = true) {
  if (!mob || typeof mob !== "object" || !Array.isArray(mob.buffs) || mob.buffs.length > 256) return null;
  const root = parseNativeBundleObject(mob.serializedBundle);
  const data = root && root.mob;
  const className = String(data?.__className || "");
  const actorId = Number(data?.id), time = Number(data?.time);
  const nestedBuffs = data?.buffs;
  if (!data || !className.startsWith("com.shatteredpixel.shatteredpixeldungeon.actors.mobs.") || !Number.isInteger(actorId) || actorId < 1 || !Number.isInteger(mob.mobId) || mob.mobId < 1 || actorId !== Number(mob.mobId) || !Number.isFinite(time) || time < 0 || Number(data.pos) !== Number(mob.pos) || Number(data.HP) !== Number(mob.hp) || Number(data.HT) !== Number(mob.ht) || typeof data.seen !== "boolean" || data.seen !== (mob.enemySeen === true) || !{
    SLEEPING: "Sleeping",
    WANDERING: "Wandering",
    INVESTIGATING: "Investigating",
    HUNTING: "Hunting",
    FLEEING: "Fleeing",
    PASSIVE: "Passive"
  }[String(data.state || "")] || {
    SLEEPING: "Sleeping",
    WANDERING: "Wandering",
    INVESTIGATING: "Investigating",
    HUNTING: "Hunting",
    FLEEING: "Fleeing",
    PASSIVE: "Passive"
  }[String(data.state || "")] !== String(mob.state || "") || !Array.isArray(nestedBuffs) || nestedBuffs.length !== mob.buffs.length || !Number.isFinite(Number(mob.cooldown)) || Number(mob.cooldown) < 0 || checkClock && Math.abs(Number(mob.cooldown) - Math.max(0, time - actorClock)) > 0.06) return null;
  const nestedByKey = /* @__PURE__ */ new Map();
  for (const entry of nestedBuffs) {
    const buffClass = String(entry?.__className || ""), id = Number(entry?.id), buffTime = Number(entry?.time);
    const key = buffClass + "#" + id;
    if (!buffClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.") || !Number.isInteger(id) || id < 1 || !Number.isFinite(buffTime) || nestedByKey.has(key)) return null;
    nestedByKey.set(key, entry);
  }
  const buffs = /* @__PURE__ */ new Map();
  for (const row of mob.buffs) {
    const bundle = String(row?.serializedBundle || "");
    const buffRoot = parseNativeBundleObject(bundle), buff = buffRoot && buffRoot.buff;
    const buffClass = String(buff?.__className || ""), id = Number(buff?.id), buffTime = Number(buff?.time);
    const cooldown = Number(row?.cooldown), key = buffClass + "#" + id;
    if (!buff || !bundle || !buffClass.startsWith("com.shatteredpixel.shatteredpixeldungeon.") || !Number.isInteger(id) || id < 0 || !Number.isFinite(buffTime) || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5 || checkClock && Math.abs(cooldown - Math.max(0, buffTime - actorClock)) > 0.06 || buffs.has(key) || !nestedByKey.has(key) || !sameNativeItemValue(nestedByKey.get(key), buff)) return null;
    buffs.set(key, { className: buffClass, id, time: buffTime, cooldown, bundle, data: buff });
  }
  if (nestedByKey.size !== buffs.size) return null;
  return { data, buffs };
}
__name(nativeMobBuffSnapshotMob, "nativeMobBuffSnapshotMob");
function nativeMobBuffHeroStableState(value, actorClock, checkClock) {
  let state;
  try {
    state = typeof value === "string" ? JSON.parse(value) : value;
  } catch (_) {
    return null;
  }
  if (!state || typeof state !== "object" || Array.isArray(state)) return null;
  const combat = parseNativeBundleObject(state.combatBundle);
  const heroTime = Number(combat?.time), heroCooldown = Number(state.cooldown);
  if (!combat || !Number.isFinite(heroTime) || !Number.isFinite(heroCooldown) || heroCooldown < 0 || heroCooldown > 1e5 || checkClock && Math.abs(heroCooldown - Math.max(0, heroTime - actorClock)) > 0.06 || !Number.isInteger(state.buffCount) || state.buffCount < 0 || state.buffCount > 256 || !Array.isArray(combat.buffs) || combat.buffs.length !== state.buffCount) return null;
  const rows = [];
  const seen = /* @__PURE__ */ new Set();
  for (let i = 0; i < state.buffCount; i++) {
    const bundle = state["buff_" + i], cooldown = Number(state["buffCooldown_" + i]);
    const root = parseNativeBundleObject(bundle), data = root && root.buff;
    const className = String(data?.__className || ""), id = Number(data?.id), time = Number(data?.time);
    const key = className + "#" + id;
    if (typeof bundle !== "string" || !className || !Number.isInteger(id) || id < 1 || !Number.isFinite(time) || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5 || checkClock && Math.abs(cooldown - Math.max(0, time - actorClock)) > 0.06 || seen.has(key) || !sameNativeItemValue(combat.buffs[i], data)) return null;
    seen.add(key);
    rows.push(data);
  }
  const stable = { ...state };
  delete stable.cooldown;
  for (const key of Object.keys(stable)) if (/^buffCooldown_\d+$/.test(key)) delete stable[key];
  stable.combatBundle = combat;
  return stable;
}
__name(nativeMobBuffHeroStableState, "nativeMobBuffHeroStableState");
function nativeMobBuffHeroActorIds(value) {
  let state;
  try {
    state = typeof value === "string" ? JSON.parse(value) : value;
  } catch (_) {
    return null;
  }
  const combat = parseNativeBundleObject(state?.combatBundle);
  if (!combat) return null;
  const ids = /* @__PURE__ */ new Set();
  const heroId = Number(combat.id);
  if (!Number.isInteger(heroId) || heroId < 1) return null;
  ids.add(heroId);
  if (!Number.isInteger(state.buffCount) || state.buffCount < 0 || state.buffCount > 256) return null;
  for (let i = 0; i < state.buffCount; i++) {
    const root = parseNativeBundleObject(state["buff_" + i]), data = root && root.buff;
    const id = Number(data?.id);
    if (!data || !Number.isInteger(id) || id < 1 || ids.has(id)) return null;
    ids.add(id);
  }
  return ids;
}
__name(nativeMobBuffHeroActorIds, "nativeMobBuffHeroActorIds");
function nativeMobBuffRemoteHeroActorIds(level) {
  const values = level?.nativeRemoteHeroActorIds;
  if (!Array.isArray(values) || values.length > 8192) return null;
  const ids = /* @__PURE__ */ new Set();
  for (const value of values) {
    const id = Number(value);
    if (!Number.isInteger(id) || id < 1 || ids.has(id)) return null;
    ids.add(id);
  }
  return ids;
}
__name(nativeMobBuffRemoteHeroActorIds, "nativeMobBuffRemoteHeroActorIds");
function nativeMobBuffActorIds(mobs, heroIds, remoteHeroIds, blobs, metadata) {
  const ids = /* @__PURE__ */ new Set();
  const add = /* @__PURE__ */ __name((value) => {
    const id = Number(value);
    if (!Number.isInteger(id) || id < 1 || ids.has(id)) return false;
    ids.add(id);
    return true;
  }, "add");
  for (const value of mobs.values()) {
    if (!add(value.row.mobId)) return null;
    for (const buff of value.snapshot.buffs.values()) if (!add(buff.id)) return null;
  }
  for (const id of heroIds) if (!add(id)) return null;
  for (const id of remoteHeroIds) if (!add(id)) return null;
  for (const blob of blobs.values()) if (!add(blob.id)) return null;
  if (metadata && Object.prototype.hasOwnProperty.call(metadata, "respawner") && !add(metadata.respawner?.id)) return null;
  return ids;
}
__name(nativeMobBuffActorIds, "nativeMobBuffActorIds");
function nativeMobBuffExpiryMetadata(value, actorClock, checkClock = true) {
  const metadata = parseNativeBundleObject(value);
  if (!metadata) return null;
  const hasRespawner = Object.prototype.hasOwnProperty.call(metadata, "respawner");
  if (!hasRespawner) {
    if (Object.prototype.hasOwnProperty.call(metadata, "respawnerCooldown")) return null;
    return metadata;
  }
  const respawner = metadata.respawner;
  const time = Number(respawner?.time), cooldown = Number(metadata.respawnerCooldown);
  const respawnerClass = String(respawner?.__className || "");
  const respawnerId = Number(respawner?.id);
  if (!respawner || !(respawnerClass.endsWith(".MobSpawner") || respawnerClass.endsWith("$MobSpawner")) || !Number.isInteger(respawnerId) || respawnerId < 1 || !Number.isFinite(time) || time < 0 || !Number.isFinite(cooldown) || cooldown < 0 || checkClock && Math.abs(cooldown - Math.max(0, time - actorClock)) > 0.06) return null;
  const stable = { ...metadata };
  delete stable.respawnerCooldown;
  return stable;
}
__name(nativeMobBuffExpiryMetadata, "nativeMobBuffExpiryMetadata");
function nativeMobBuffExpiryBlobs(level, actorClock, checkClock = true) {
  if (!level || !Array.isArray(level.blobs) || level.blobs.length > 128) return null;
  const blobs = /* @__PURE__ */ new Map();
  for (const row of level.blobs) {
    const className = String(row?.className || "");
    const root = parseNativeBundleObject(row?.serializedBundle), data = root && root.blob;
    const cooldown = Number(row?.cooldown), time = Number(data?.time), id = Number(data?.id);
    if (!className || !data || String(data.__className || "") !== className || !Number.isInteger(id) || id < 0 || !Number.isFinite(time) || time < 0 || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5 || checkClock && Math.abs(cooldown - Math.max(0, time - actorClock)) > 0.06 || blobs.has(className)) return null;
    blobs.set(className, { bundle: String(row.serializedBundle), data, id });
  }
  return blobs;
}
__name(nativeMobBuffExpiryBlobs, "nativeMobBuffExpiryBlobs");
function isValidNativeMobBuffExpiryTurn(previous, next, trustedHeroStateValue) {
  const clock = Number(next?.nativeActorClock);
  const actorClass = String(next?.nativeWorldActorClass || "");
  const actorId = Number(next?.nativeWorldActorId);
  const targetEntityId = String(next?.nativeMobEntityId || "");
  const targetActorId = Number(next?.nativeMobActorId);
  const sourceKey = actorClass + "#" + actorId;
  if (!previous || !next || !Array.isArray(previous.mobs) || !Array.isArray(next.mobs) || !Number.isFinite(clock) || clock < 0 || !Number.isInteger(actorId) || actorId < 1 || !NATIVE_MOB_SAFE_FLAVOUR_EXPIRY.has(actorClass) || !/^[A-Za-z0-9._:-]{8,80}$/.test(targetEntityId) || !Number.isInteger(targetActorId) || targetActorId < 1 || next.nativeWorldActorEntityId !== targetEntityId) return false;
  const previousMobs = /* @__PURE__ */ new Map();
  const nextMobs = /* @__PURE__ */ new Map();
  for (const row of previous.mobs) {
    const id = String(row?.entityId || "");
    const parsed = nativeMobBuffSnapshotMob(row, clock, false);
    if (!/^[A-Za-z0-9._:-]{8,80}$/.test(id) || previousMobs.has(id) || !parsed) return false;
    previousMobs.set(id, { row, snapshot: parsed });
  }
  for (const row of next.mobs) {
    const id = String(row?.entityId || "");
    const parsed = nativeMobBuffSnapshotMob(row, clock);
    if (!/^[A-Za-z0-9._:-]{8,80}$/.test(id) || nextMobs.has(id) || !parsed) return false;
    nextMobs.set(id, { row, snapshot: parsed });
  }
  if (previousMobs.size !== nextMobs.size || !previousMobs.has(targetEntityId)) return false;
  for (const collection of [previousMobs, nextMobs]) {
    const actorIds = /* @__PURE__ */ new Set();
    for (const value of collection.values()) {
      const mobId = Number(value.row.mobId);
      if (!Number.isInteger(mobId) || mobId < 0 || actorIds.has(mobId)) return false;
      actorIds.add(mobId);
      for (const buff of value.snapshot.buffs.values()) {
        if (actorIds.has(buff.id)) return false;
        actorIds.add(buff.id);
      }
    }
  }
  const targetBefore = previousMobs.get(targetEntityId);
  const targetAfter = nextMobs.get(targetEntityId);
  if (Number(targetBefore.row.mobId) !== targetActorId || Number(targetAfter.row.mobId) !== targetActorId) return false;
  const source = targetBefore.snapshot.buffs.get(sourceKey);
  if (!source || Math.abs(source.time - clock) > 0.06 || targetAfter.snapshot.buffs.has(sourceKey)) return false;
  const isTerrorExpiry = actorClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Terror";
  let expectedTargetStateTag = String(targetBefore.snapshot.data.state || "");
  let expectedTargetStateName = String(targetBefore.row.state || "");
  if (isTerrorExpiry) {
    const hasDread = Array.from(targetBefore.snapshot.buffs.values()).some((row) => row.className === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Dread");
    if (hasDread) {
      if (expectedTargetStateTag === "FLEEING") return false;
    } else if (expectedTargetStateTag === "FLEEING") {
      const enemySeen = targetBefore.snapshot.data.seen === true;
      expectedTargetStateTag = enemySeen ? "HUNTING" : "WANDERING";
      expectedTargetStateName = enemySeen ? "Hunting" : "Wandering";
    }
  }
  for (const [entityId, before] of previousMobs) {
    const after = nextMobs.get(entityId);
    if (!after) return false;
    const beforeRow = { ...before.row }, afterRow = { ...after.row };
    for (const row of [beforeRow, afterRow]) {
      delete row.cooldown;
      delete row.buffs;
      delete row.serializedBundle;
    }
    if (isTerrorExpiry && entityId === targetEntityId) {
      if (String(afterRow.state || "") !== expectedTargetStateName) return false;
      delete beforeRow.state;
      delete afterRow.state;
    }
    if (!sameNativeItemValue(beforeRow, afterRow)) return false;
    const beforeMobData = { ...before.snapshot.data }, afterMobData = { ...after.snapshot.data };
    delete beforeMobData.buffs;
    delete afterMobData.buffs;
    if (isTerrorExpiry && entityId === targetEntityId) {
      if (String(afterMobData.state || "") !== expectedTargetStateTag || afterMobData.seen !== beforeMobData.seen) return false;
      delete beforeMobData.state;
      delete afterMobData.state;
    }
    if (!sameNativeItemValue(beforeMobData, afterMobData)) return false;
    const beforeBuffs = before.snapshot.buffs, afterBuffs = after.snapshot.buffs;
    for (const [key, row] of beforeBuffs) {
      if (entityId === targetEntityId && key === sourceKey) continue;
      const nextRow = afterBuffs.get(key);
      if (!nextRow || row.bundle !== nextRow.bundle) return false;
    }
    if (afterBuffs.size !== beforeBuffs.size - (entityId === targetEntityId ? 1 : 0)) return false;
  }
  const beforeHero = nativeMobBuffHeroStableState(trustedHeroStateValue, clock, false);
  const afterHero = nativeMobBuffHeroStableState(next.heroStateJson, clock, true);
  if (!beforeHero || !afterHero || !sameNativeItemValue(beforeHero, afterHero)) return false;
  const beforeRemoteHeroIds = nativeMobBuffRemoteHeroActorIds(previous);
  const afterRemoteHeroIds = nativeMobBuffRemoteHeroActorIds(next);
  if (!beforeRemoteHeroIds || !afterRemoteHeroIds || !sameNativeItemValue(
    [...beforeRemoteHeroIds].sort((a, b) => a - b),
    [...afterRemoteHeroIds].sort((a, b) => a - b)
  )) return false;
  const beforeMetadata = nativeMobBuffExpiryMetadata(previous.nativeLevelMetadataBundle, clock, false);
  const afterMetadata = nativeMobBuffExpiryMetadata(next.nativeLevelMetadataBundle, clock);
  const beforeBlobs = nativeMobBuffExpiryBlobs(previous, clock, false);
  const afterBlobs = nativeMobBuffExpiryBlobs(next, clock);
  const beforeHeroIds = nativeMobBuffHeroActorIds(trustedHeroStateValue);
  const afterHeroIds = nativeMobBuffHeroActorIds(next.heroStateJson);
  if (!beforeMetadata || !afterMetadata || !beforeBlobs || !afterBlobs || !beforeHeroIds || !afterHeroIds) return false;
  const beforeActorIds = nativeMobBuffActorIds(
    previousMobs,
    beforeHeroIds,
    beforeRemoteHeroIds,
    beforeBlobs,
    beforeMetadata
  );
  const afterActorIds = nativeMobBuffActorIds(
    nextMobs,
    afterHeroIds,
    afterRemoteHeroIds,
    afterBlobs,
    afterMetadata
  );
  if (!beforeActorIds || !afterActorIds || !beforeActorIds.has(actorId) || afterActorIds.has(actorId) || !sameNativeItemValue([...beforeHeroIds].sort((a, b) => a - b), [...afterHeroIds].sort((a, b) => a - b))) return false;
  for (const key of [
    "schemaVersion",
    "branch",
    "depth",
    "width",
    "height",
    "entrancePos",
    "exitPos",
    "seed",
    "locked",
    "feeling",
    "levelClass",
    "tiles",
    "transitions",
    "heaps",
    "traps",
    "plants",
    "visitedPositions",
    "mappedPositions"
  ]) {
    if (!sameNativeItemValue(previous[key], next[key])) return false;
  }
  if (!sameNativeItemValue(beforeMetadata, afterMetadata) || beforeBlobs.size !== afterBlobs.size) return false;
  for (const [className, row] of beforeBlobs) {
    const other = afterBlobs.get(className);
    if (!other || row.bundle !== other.bundle) return false;
  }
  return true;
}
__name(isValidNativeMobBuffExpiryTurn, "isValidNativeMobBuffExpiryTurn");

// src/validators/combat-state.ts
function isValidNativeWorldTurnSnapshot(previous, next, lastAcceptedTurn, expectedDepth, trustedHeroStateValue) {
  const last = Number(lastAcceptedTurn);
  if (!previous || !Array.isArray(previous.mobs) || !Array.isArray(previous.blobs) || !hasCompleteNativeLevelSnapshot(next) || next.nativeWorldTick !== true || !Number.isSafeInteger(last) || last < 0 || !Number.isSafeInteger(next.nativeWorldTurnCounter) || next.nativeWorldTurnCounter !== last + 1 || Number(next.depth) !== expectedDepth || Number(previous.depth) !== expectedDepth || Number(previous.width) !== Number(next.width) || Number(previous.height) !== Number(next.height) || Number(previous.branch) !== Number(next.branch) || Number(previous.seed) !== Number(next.seed)) return false;
  const actorKind = String(next.nativeWorldActorKind);
  const actorClass = String(next.nativeWorldActorClass);
  const actorEntityId = String(next.nativeWorldActorEntityId || "");
  const mobEntityId = String(next.nativeMobEntityId || "");
  const previousMobs = previous.mobs;
  if (actorKind === "MOB") {
    const matches = previousMobs.filter((m) => String(m?.entityId || "") === actorEntityId);
    if (matches.length !== 1 || Number(matches[0].mobId) !== Number(next.nativeWorldActorId) || Number(next.nativeMobActorId) !== Number(matches[0].mobId) || mobEntityId !== actorEntityId || !(actorClass.endsWith("." + String(matches[0].name)) || actorClass.endsWith("$" + String(matches[0].name)))) return false;
  } else if (actorKind === "MOB_BUFF") {
    const matches = previousMobs.filter((m) => String(m?.entityId || "") === mobEntityId);
    if (matches.length !== 1 || Number(matches[0].mobId) !== Number(next.nativeMobActorId) || actorEntityId !== mobEntityId || !actorClass.includes(".actors.buffs.")) return false;
    if (!isValidNativeMobBuffExpiryTurn(previous, next, trustedHeroStateValue)) return false;
  } else if (actorKind === "BLOB") {
    const existed = previous.blobs.some((blob) => String(blob?.className || "") === actorClass);
    if (!existed || actorEntityId.length !== 0) return false;
  } else if (actorKind === "RESPAWNER") {
    if (!actorClass.includes("MobSpawner") || actorEntityId.length !== 0 || typeof previous.nativeLevelMetadataBundle !== "string" || previous.nativeLevelMetadataBundle.length === 0) return false;
  } else {
    return false;
  }
  const entityIds = /* @__PURE__ */ new Set();
  for (const mob of next.mobs) {
    const id = String(mob?.entityId || "");
    if (id.length === 0) continue;
    if (id.length < 8 || id.length > 80 || entityIds.has(id)) return false;
    entityIds.add(id);
  }
  return true;
}
__name(isValidNativeWorldTurnSnapshot, "isValidNativeWorldTurnSnapshot");
function isValidNativeHpTransition(previousHp, targetHp, reportedDamage) {
  return Number.isInteger(previousHp) && previousHp >= 0 && Number.isInteger(targetHp) && targetHp >= 0 && targetHp <= previousHp && Number.isFinite(reportedDamage) && reportedDamage >= 0 && reportedDamage === previousHp - targetHp;
}
__name(isValidNativeHpTransition, "isValidNativeHpTransition");
function isValidNativeDamageAccounting(hpBefore, shieldBefore, hpAfter, shieldAfter, effectiveDamage, ignoresShield = false) {
  if (!Number.isInteger(hpBefore) || Number(hpBefore) < 0 || !Number.isInteger(shieldBefore) || Number(shieldBefore) < 0 || Number(shieldBefore) > 1e5 || !Number.isInteger(hpAfter) || Number(hpAfter) < 0 || Number(hpAfter) > Number(hpBefore) || !Number.isInteger(shieldAfter) || Number(shieldAfter) < 0 || Number(shieldAfter) > Number(shieldBefore) || !Number.isInteger(effectiveDamage) || Number(effectiveDamage) < 0) return false;
  const expected = ignoresShield ? Number(hpBefore) - Number(hpAfter) : Number(hpBefore) + Number(shieldBefore) - Number(hpAfter) - Number(shieldAfter);
  return expected >= 0 && Number(effectiveDamage) === expected;
}
__name(isValidNativeDamageAccounting, "isValidNativeDamageAccounting");
function nativeMobKillRewardIds(depthValue, targetEntityIdValue, targetHpValue, secondaryDeltasValue) {
  const depth = Number(depthValue), targetHp = Number(targetHpValue);
  if (!Number.isInteger(depth) || depth < 1 || depth > 100 || !Number.isInteger(targetHp) || targetHp < 0 || !Array.isArray(secondaryDeltasValue) || secondaryDeltasValue.length > 512) return null;
  const ids = [];
  const add = /* @__PURE__ */ __name((entityIdValue) => {
    const entityId = String(entityIdValue || "");
    if (!/^[A-Za-z0-9._:-]{8,80}$/.test(entityId) || ids.includes(entityId)) return false;
    ids.push(entityId);
    return true;
  }, "add");
  if (targetHp === 0 && !add(targetEntityIdValue)) return null;
  for (const delta of secondaryDeltasValue) {
    if (Number(delta?.hpAfter) === 0 && !add(delta?.entityId)) return null;
  }
  return ids.map((entityId) => "mob-kill:" + depth + ":" + entityId);
}
__name(nativeMobKillRewardIds, "nativeMobKillRewardIds");
function areNativeMobRewardClaimsAvailable(rewardIdsValue, existingRewardIdsValue) {
  if (!Array.isArray(rewardIdsValue) || !Array.isArray(existingRewardIdsValue)) return false;
  const requested = /* @__PURE__ */ new Set();
  for (const rewardIdValue of rewardIdsValue) {
    const rewardId = String(rewardIdValue || "");
    if (rewardId.length < 1 || rewardId.length > 128 || requested.has(rewardId)) return false;
    requested.add(rewardId);
  }
  const existing = new Set(existingRewardIdsValue.map((value) => String(value)));
  return [...requested].every((rewardId) => !existing.has(rewardId));
}
__name(areNativeMobRewardClaimsAvailable, "areNativeMobRewardClaimsAvailable");
function isValidNativeCombatRequestId(value) {
  return typeof value === "string" && /^[A-Za-z0-9._:-]{8,80}$/.test(value);
}
__name(isValidNativeCombatRequestId, "isValidNativeCombatRequestId");
function canonicalizeRequestValue(value, depth = 0) {
  if (depth > 64) throw new Error("Request payload nesting limit exceeded");
  if (Array.isArray(value)) return value.map((item) => canonicalizeRequestValue(item, depth + 1));
  if (value !== null && typeof value === "object") {
    const canonical = {};
    for (const key of Object.keys(value).sort()) {
      canonical[key] = canonicalizeRequestValue(value[key], depth + 1);
    }
    return canonical;
  }
  if (typeof value === "number" && !Number.isFinite(value)) {
    throw new Error("Request payload contains a non-finite number");
  }
  return value;
}
__name(canonicalizeRequestValue, "canonicalizeRequestValue");
function requestPayloadFingerprint(value) {
  try {
    const parsed = typeof value === "string" ? JSON.parse(value) : value;
    if (parsed === null || typeof parsed !== "object" || Array.isArray(parsed)) return null;
    const fingerprint = JSON.stringify(canonicalizeRequestValue(parsed));
    return typeof fingerprint === "string" ? fingerprint : null;
  } catch (_) {
    return null;
  }
}
__name(requestPayloadFingerprint, "requestPayloadFingerprint");
function classifyRequestReplay(existing, playerId, requestFingerprint) {
  if (!existing) return "NEW";
  const sameOriginalRequest = String(existing.player_id) === playerId && typeof existing.request_fingerprint === "string" && existing.request_fingerprint === requestFingerprint;
  const sameAuthorityCompletion = String(existing.authority_id || "") === playerId && typeof existing.completion_fingerprint === "string" && existing.completion_fingerprint === requestFingerprint;
  return sameOriginalRequest || sameAuthorityCompletion ? "REPLAY" : "CONFLICT";
}
__name(classifyRequestReplay, "classifyRequestReplay");
var NATIVE_SPIRIT_BOW = "com.shatteredpixel.shatteredpixeldungeon.items.weapon.SpiritBow";
var NATIVE_SPIRIT_ARROW_MARK = "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SnipersMark";
var NATIVE_SPIRIT_ARROW_MARKER_KEYS = ["bowItemId", "formatVersion", "markBonus", "markBuffId", "targetEntityId"];
function isValidNativeSpiritArrowMetadata(data) {
  const details = data?.spiritArrow;
  if (!details || typeof details !== "object" || Array.isArray(details) || Object.keys(details).sort().join(",") !== NATIVE_SPIRIT_ARROW_MARKER_KEYS.join(",") || details.formatVersion !== 1 || !Number.isInteger(details.markBuffId) || details.markBuffId < 1 || details.markBuffId > 2147483647 || typeof details.markBonus !== "number" || !Number.isFinite(details.markBonus) || details.markBonus < 0 || details.markBonus > 1 || typeof details.targetEntityId !== "string" || !/^[A-Za-z0-9._:-]{8,80}$/.test(details.targetEntityId) || typeof details.bowItemId !== "string" || !/^[A-Za-z0-9._:-]{8,80}$/.test(details.bowItemId) || data?.targetType !== "MOB" || data?.targetEntityId !== details.targetEntityId || data?.projectileMutation != null || typeof data?.attackWeaponBundle !== "string" || data.attackWeaponBundle.length < 2 || data.attackWeaponBundle.length > 2e5) return false;
  return true;
}
__name(isValidNativeSpiritArrowMetadata, "isValidNativeSpiritArrowMetadata");
function isValidNativeSpiritArrowAttackIntent(data, heroStateValue, levelSnapshotValue) {
  if (data?.attackWeaponMode !== "SPIRIT_ARROW" || !isValidNativeSpiritArrowMetadata(data) || !Number.isInteger(data.targetPos)) return false;
  let hero = heroStateValue, level = levelSnapshotValue;
  try {
    if (typeof hero === "string") hero = JSON.parse(hero);
    if (typeof level === "string") level = JSON.parse(level);
  } catch (_) {
    return false;
  }
  if (!hero || typeof hero !== "object" || Array.isArray(hero) || !level || typeof level !== "object" || !Array.isArray(level.mobs) || level.mobs.length > 512) return false;
  const targetEntityId = String(data.spiritArrow.targetEntityId);
  const targetMatches = level.mobs.filter((mob) => String(mob?.entityId || "") === targetEntityId);
  if (targetMatches.length !== 1) return false;
  const target = targetMatches[0];
  if (!Number.isInteger(target.mobId) || target.mobId < 1 || !Number.isInteger(target.pos) || target.pos < 0 || !Number.isInteger(target.hp) || target.hp <= 0 || Number(data.targetPos) !== Number(target.pos)) return false;
  const bowId = String(data.spiritArrow.bowItemId);
  const bowBundle = parseNativeBundleObject(data.attackWeaponBundle);
  const bowItem = bowBundle?.item;
  if (!bowItem || String(bowItem.__className || "") !== NATIVE_SPIRIT_BOW || String(bowItem.multiplayer_item_id || "") !== bowId || !["NONE", "DAMAGE"].includes(String(bowItem.augment || ""))) return false;
  if (typeof hero.inventoryItemsJson !== "string" || hero.inventoryItemsJson.length < 2 || hero.inventoryItemsJson.length > 2e5) return false;
  let inventory;
  try {
    inventory = JSON.parse(hero.inventoryItemsJson);
  } catch (_) {
    return false;
  }
  if (!Array.isArray(inventory) || inventory.length > 1024) return false;
  const bowRows = inventory.filter((row) => String(row?.itemId || "") === bowId);
  if (bowRows.length !== 1) return false;
  const bowRow = bowRows[0];
  if (String(bowRow.className || "") !== NATIVE_SPIRIT_BOW || bowRow.equipped !== true || bowRow.serializedBundle !== data.attackWeaponBundle) return false;
  if (!Number.isInteger(hero.buffCount) || hero.buffCount < 0 || hero.buffCount > 256) return false;
  const matchingMarks = [];
  for (let i = 0; i < hero.buffCount; i++) {
    const serializedBundle = hero["buff_" + i];
    const cooldown = Number(hero["buffCooldown_" + i]);
    if (typeof serializedBundle !== "string" || serializedBundle.length < 2 || serializedBundle.length > 2e5 || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5) return false;
    const decoded = parseNativeBundleObject(serializedBundle);
    const buff = decoded?.buff;
    if (String(buff?.__className || "") === NATIVE_SPIRIT_ARROW_MARK) matchingMarks.push(buff);
  }
  if (matchingMarks.length !== 1) return false;
  const mark = matchingMarks[0];
  return Number(mark.id) === Number(data.spiritArrow.markBuffId) && Number.isInteger(mark.object) && mark.object > 0 && mark.object <= 2147483647 && Number.isFinite(Number(mark.time)) && Number(mark.time) > 0 && Number.isFinite(Number(mark.bonus)) && Number(mark.bonus) === Number(data.spiritArrow.markBonus) && String(mark.server_entity_id || "") === targetEntityId && data.damageMultiplier === 1 && data.damageBonus === 0 && data.accuracyMultiplier === 1 && data.engineRanged === true;
}
__name(isValidNativeSpiritArrowAttackIntent, "isValidNativeSpiritArrowAttackIntent");
function isValidNativeAttackIntent(data) {
  if (!data || !["EQUIPPED", "THROWN", "ABILITY", "UNARMED", "SPIRIT_ARROW"].includes(String(data.attackWeaponMode)) || typeof data.attackWeaponBundle !== "string" || data.attackWeaponBundle.length > 2e5 || typeof data.damageMultiplier !== "number" || !Number.isFinite(data.damageMultiplier) || data.damageMultiplier < 0 || data.damageMultiplier > 10 || typeof data.damageBonus !== "number" || !Number.isFinite(data.damageBonus) || data.damageBonus < -1e4 || data.damageBonus > 1e5 || typeof data.accuracyMultiplier !== "number" || !Number.isFinite(data.accuracyMultiplier) || data.accuracyMultiplier < 0 || data.accuracyMultiplier > 100) return false;
  if ((data.attackWeaponMode === "THROWN" || data.attackWeaponMode === "ABILITY" || data.attackWeaponMode === "SPIRIT_ARROW") && data.attackWeaponBundle.length === 0) return false;
  if (data.attackWeaponMode === "UNARMED" && data.attackWeaponBundle.length !== 0) return false;
  if (data.attackWeaponMode === "SPIRIT_ARROW") return isValidNativeSpiritArrowMetadata(data);
  if (data.spiritArrow != null) return false;
  return true;
}
__name(isValidNativeAttackIntent, "isValidNativeAttackIntent");
function hasMatchingNativeAttackIntent(reported, expected) {
  const projectileMatches = expected?.projectileMutation == null ? reported?.projectileMutation == null : reported?.projectileMutation != null && sameNativeItemValue(reported.projectileMutation, expected.projectileMutation);
  const spiritArrowMatches = expected?.attackWeaponMode === "SPIRIT_ARROW" ? reported?.spiritArrow != null && sameNativeItemValue(reported.spiritArrow, expected.spiritArrow) : reported?.spiritArrow == null && expected?.spiritArrow == null;
  return isValidNativeAttackIntent(reported) && expected != null && projectileMatches && spiritArrowMatches && reported.attackWeaponMode === expected.attackWeaponMode && reported.attackWeaponBundle === expected.attackWeaponBundle && reported.damageMultiplier === expected.damageMultiplier && reported.damageBonus === expected.damageBonus && reported.accuracyMultiplier === expected.accuracyMultiplier;
}
__name(hasMatchingNativeAttackIntent, "hasMatchingNativeAttackIntent");
function hasStrictNativeCombatFields(data) {
  return data != null && isValidNativeAttackIntent(data) && data.combatSchemaVersion === 1 && Number.isInteger(data.combatDepth) && typeof data.attackerId === "string" && data.attackerId.length > 0 && data.attackerId.length <= 80 && Number.isInteger(data.attackerPos) && Number.isInteger(data.targetPos) && Number.isInteger(data.targetPosAfter) && Number.isInteger(data.targetHpBefore) && Number.isInteger(data.targetHtBefore) && Number.isInteger(data.targetHp) && Number.isInteger(data.targetHt) && Number.isInteger(data.damage) && Number.isInteger(data.targetShieldBefore) && Number.isInteger(data.targetShieldAfter) && typeof data.engineResult === "boolean" && data.engineResult === true && typeof data.engineHit === "boolean" && typeof data.engineRanged === "boolean" && data.attackKind === (data.engineRanged ? "RANGED" : "MELEE") && typeof data.engineDistance === "number" && Number.isFinite(data.engineDistance) && typeof data.engineActionCost === "number" && Number.isFinite(data.engineActionCost) && typeof data.targetBuffs === "string" && typeof data.targetBuffsBefore === "string" && typeof data.secondaryMobDeltas === "string";
}
__name(hasStrictNativeCombatFields, "hasStrictNativeCombatFields");
function hasStrictNativeSourceMobState(data) {
  return data != null && Number.isInteger(data.sourceMobHpBefore) && Number.isInteger(data.sourceMobHtBefore) && Number.isInteger(data.sourceMobShieldBefore) && data.sourceMobShieldBefore >= 0 && data.sourceMobShieldBefore <= 1e5 && Number.isInteger(data.sourceMobPosBefore) && Number.isInteger(data.sourceMobHpAfter) && Number.isInteger(data.sourceMobHtAfter) && Number.isInteger(data.sourceMobShieldAfter) && data.sourceMobShieldAfter >= 0 && data.sourceMobShieldAfter <= 1e5 && Number.isInteger(data.sourceMobPosAfter) && Number.isInteger(data.sourceMobDamage) && typeof data.sourceMobBuffsBefore === "string" && typeof data.sourceMobBuffs === "string" && isValidNativeMobBundle(data.sourceMobBundleAfter);
}
__name(hasStrictNativeSourceMobState, "hasStrictNativeSourceMobState");
function isValidNativeEnvironmentDamage(data, authoritative) {
  if (!data || data.sourceType !== "ENVIRONMENT" || typeof data.sourceClass !== "string" || data.sourceClass.length < 1 || data.sourceClass.length > 256 || data.engineDamageResult !== true || !authoritative || String(authoritative.state) !== "ALIVE") return false;
  const hpBefore = Number(authoritative.hp), htBefore = Number(authoritative.ht);
  const posBefore = Number(authoritative.pos), shieldBefore = Number(authoritative.shielding);
  const hp = Number(data.targetHp), ht = Number(data.targetHt), posAfter = Number(data.targetPosAfter);
  const shieldAfter = Number(data.targetShieldAfter), damage = Number(data.damage);
  const width = Number(authoritative.levelWidth);
  const moveDistance = Number.isInteger(width) && width > 0 ? Math.max(
    Math.abs(posAfter % width - posBefore % width),
    Math.abs(Math.floor(posAfter / width) - Math.floor(posBefore / width))
  ) : Number.POSITIVE_INFINITY;
  const buffsBefore = data.targetBuffsBefore, buffsAfter = data.targetBuffs;
  return Number.isInteger(data.targetHpBefore) && data.targetHpBefore === hpBefore && Number.isInteger(data.targetHtBefore) && data.targetHtBefore === htBefore && Number.isInteger(data.targetPosBefore) && data.targetPosBefore === posBefore && Number.isInteger(data.targetPosAfter) && Number.isInteger(authoritative.levelSize) && posAfter >= 0 && posAfter < authoritative.levelSize && moveDistance <= 8 && Number.isInteger(data.targetShieldBefore) && shieldBefore >= 0 && shieldBefore <= 1e5 && data.targetShieldBefore === shieldBefore && Number.isInteger(data.targetShieldAfter) && shieldAfter >= 0 && shieldAfter <= shieldBefore && Number.isInteger(data.targetHt) && ht === htBefore && Number.isInteger(data.targetHp) && hp >= 0 && hp <= hpBefore && Number.isInteger(data.damage) && isValidNativeHpTransition(hpBefore, hp, damage) && isValidNativeDamageAccounting(
    hpBefore,
    shieldBefore,
    hp,
    shieldAfter,
    data.effectiveDamage,
    data.sourceClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Hunger"
  ) && data.targetState === (hp > 0 ? "ALIVE" : "DEAD") && hasMatchingNativeHeroBuffSnapshot(buffsBefore, authoritative.heroState) && isValidNativeCombatBuffs(buffsAfter) && (damage > 0 || shieldAfter < shieldBefore || comparableBuffs(JSON.parse(String(buffsBefore))) !== comparableBuffs(JSON.parse(String(buffsAfter))) || posAfter !== posBefore);
}
__name(isValidNativeEnvironmentDamage, "isValidNativeEnvironmentDamage");
function resolveAuthorizedNativeMobDamageTarget(senderId, publisherId, reportedTargetId) {
  if (!isAuthorizedNativeMobOwner(senderId, publisherId)) return null;
  if (typeof reportedTargetId !== "string" || reportedTargetId.length < 1 || reportedTargetId.length > 80) return null;
  return reportedTargetId;
}
__name(resolveAuthorizedNativeMobDamageTarget, "resolveAuthorizedNativeMobDamageTarget");
function isValidNativeMobNoEffectOutcome(data, previous) {
  if (!data || !previous || typeof data.engineHit !== "boolean" || data.engineDamageResult !== true) return false;
  let targetBuffsBefore, targetBuffsAfter, sourceBuffsBefore, sourceBuffsAfter;
  try {
    targetBuffsBefore = JSON.parse(String(data.targetBuffsBefore));
    targetBuffsAfter = JSON.parse(String(data.targetBuffs));
    sourceBuffsBefore = JSON.parse(String(data.sourceMobBuffsBefore));
    sourceBuffsAfter = JSON.parse(String(data.sourceMobBuffs));
  } catch (_) {
    return false;
  }
  return Number(data.targetHpBefore) === previous.hp && Number(data.targetHp) === previous.hp && Number(data.targetHtBefore) === previous.ht && Number(data.targetHt) === previous.ht && Number(data.targetPosBefore) === previous.pos && Number(data.targetPosAfter) === previous.pos && Number(data.targetShieldBefore) === previous.shielding && Number(data.targetShieldAfter) === previous.shielding && Number(data.damage) === 0 && Number(data.effectiveDamage) === 0 && comparableBuffs(targetBuffsBefore) === comparableBuffs(targetBuffsAfter) && Number(data.sourceMobHpBefore) === Number(data.sourceMobHpAfter) && Number(data.sourceMobHtBefore) === Number(data.sourceMobHtAfter) && Number(data.sourceMobShieldBefore) === Number(data.sourceMobShieldAfter) && Number(data.sourceMobPosBefore) === Number(data.sourceMobPosAfter) && Number(data.sourceMobDamage) === 0 && comparableBuffs(sourceBuffsBefore) === comparableBuffs(sourceBuffsAfter);
}
__name(isValidNativeMobNoEffectOutcome, "isValidNativeMobNoEffectOutcome");
function hasStrictNativeDamageFields(data) {
  return data != null && data.combatSchemaVersion === 1 && Number.isInteger(data.combatDepth) && data.targetType === "PLAYER" && data.sourceType === "MOB" && typeof data.targetPlayerId === "string" && data.targetPlayerId.length > 0 && data.targetPlayerId.length <= 80 && typeof data.engineHit === "boolean" && typeof data.sourceEntityId === "string" && data.sourceEntityId.length >= 8 && data.sourceEntityId.length <= 128 && Number.isInteger(data.sourcePos) && ["MELEE", "RANGED"].includes(data.sourceAttackKind) && typeof data.sourceActionCost === "number" && Number.isFinite(data.sourceActionCost) && data.sourceActionCost > 0 && data.sourceActionCost <= 10 && Number.isInteger(data.targetHpBefore) && Number.isInteger(data.targetHtBefore) && Number.isInteger(data.targetHp) && Number.isInteger(data.targetHt) && Number.isInteger(data.damage) && Number.isInteger(data.effectiveDamage) && data.effectiveDamage >= 0 && Number.isInteger(data.targetPosBefore) && Number.isInteger(data.targetPosAfter) && Number.isInteger(data.targetShieldBefore) && Number.isInteger(data.targetShieldAfter) && typeof data.engineDamageResult === "boolean" && data.engineDamageResult === true && typeof data.targetBuffs === "string" && typeof data.targetBuffsBefore === "string";
}
__name(hasStrictNativeDamageFields, "hasStrictNativeDamageFields");
function isValidNativeHeroStateJson(value, expected) {
  if (typeof value !== "string" || value.length < 1 || value.length > 2e5) return false;
  try {
    const state = JSON.parse(value);
    return Number.isInteger(state?.hp) && state.hp === expected.hp && Number.isInteger(state?.ht) && state.ht === expected.ht && Number.isInteger(state?.pos) && state.pos === expected.pos && Number.isInteger(state?.shielding) && state.shielding === expected.shielding && typeof state?.combatBundle === "string" && state.combatBundle.length > 0 && typeof state?.inventoryBundle === "string" && state.inventoryBundle.length > 0 && (state?.alchemyEnergy === void 0 || Number.isInteger(state.alchemyEnergy) && state.alchemyEnergy >= 0 && state.alchemyEnergy <= 1e6) && (state?.runProgressBundle === void 0 || typeof state.runProgressBundle === "string" && state.runProgressBundle.length > 0 && state.runProgressBundle.length <= 2e5) && ["potionStatusBundle", "scrollStatusBundle"].every((key) => state?.[key] === void 0 || typeof state[key] === "string" && state[key].length <= 2e5) && ["notesBundle", "questStateBundle"].every((key) => state?.[key] === void 0 || typeof state[key] === "string" && state[key].length > 0 && state[key].length <= 2e5) && ["ironKeyCount", "crystalKeyCount", "wornKeyCount", "goldenKeyCount"].every((key) => state?.[key] === void 0 || Number.isInteger(state[key]) && state[key] >= 0 && state[key] <= 1e5) && Number.isInteger(state?.buffCount) && state.buffCount >= 0 && state.buffCount <= 256;
  } catch (_) {
    return false;
  }
}
__name(isValidNativeHeroStateJson, "isValidNativeHeroStateJson");
function mergeNativeHeroState(previousValue, reportedValue, expected, targetBuffsValue, allowBlessedAnkhConsumption = false, preserveCooldown = true, preserveInventory = true, preserveRunProgress = true, forcePreserveRunProgress = false) {
  if (typeof previousValue !== "string" || typeof reportedValue !== "string" || typeof targetBuffsValue !== "string") return null;
  let previous, reported, buffs;
  try {
    previous = JSON.parse(previousValue);
    reported = JSON.parse(reportedValue);
    buffs = JSON.parse(targetBuffsValue);
  } catch (_) {
    return null;
  }
  if (!isValidNativeHeroStateJson(previousValue, {
    hp: Number(previous?.hp),
    ht: Number(previous?.ht),
    pos: Number(previous?.pos),
    shielding: Number(previous?.shielding)
  }) || !isValidNativeHeroStateJson(reportedValue, expected) || !Array.isArray(buffs) || buffs.length > 256 || reported.buffCount !== buffs.length) return null;
  for (let i = 0; i < buffs.length; i++) {
    if (reported[`buff_${i}`] !== buffs[i]?.serializedBundle || Number(reported[`buffCooldown_${i}`]) !== Number(buffs[i]?.cooldown)) return null;
  }
  const blessedAnkhConsumed = allowBlessedAnkhConsumption && hasValidBlessedAnkhConsumption(previous, reported);
  const inventoryAccepted = blessedAnkhConsumed || !preserveInventory;
  const runProgressAccepted = forcePreserveRunProgress ? false : previous.runProgressBundle === void 0 || !preserveRunProgress;
  const merged = {
    ...previous,
    hp: expected.hp,
    ht: expected.ht,
    pos: expected.pos,
    shielding: expected.shielding,
    // The attacker does not own the defender's scheduler state; preserve the last trusted cooldown.
    cooldown: preserveCooldown ? Number.isFinite(Number(previous.cooldown)) ? Math.max(0, Math.min(1e5, Number(previous.cooldown))) : 0 : Number.isFinite(Number(reported.cooldown)) ? Math.max(0, Math.min(1e5, Number(reported.cooldown))) : 0,
    buffCount: buffs.length
  };
  for (const key of Object.keys(merged)) {
    if (/^buff_\d+$/.test(key) || /^buffCooldown_\d+$/.test(key)) delete merged[key];
  }
  if (inventoryAccepted) {
    for (const key of [
      "inventoryBundle",
      "nativeInventoryTreeVersion",
      "inventoryItemsJson",
      "nativeItemEconomyJson",
      "quickslotsJson",
      "gold",
      "alchemyEnergy"
    ]) {
      if (reported[key] !== void 0) merged[key] = reported[key];
    }
  }
  if (blessedAnkhConsumed) {
    merged.ankhCount = reported.ankhCount;
    merged.blessedAnkhCount = reported.blessedAnkhCount;
  }
  if (runProgressAccepted) {
    for (const key of [
      "runProgressBundle",
      "potionStatusBundle",
      "scrollStatusBundle",
      "notesBundle",
      "questStateBundle",
      "ironKeyCount",
      "crystalKeyCount",
      "wornKeyCount",
      "goldenKeyCount"
    ]) {
      if (reported[key] !== void 0) merged[key] = reported[key];
    }
  }
  for (let i = 0; i < buffs.length; i++) {
    merged[`buff_${i}`] = reported[`buff_${i}`];
    merged[`buffCooldown_${i}`] = Number(reported[`buffCooldown_${i}`]);
  }
  return JSON.stringify(merged);
}
__name(mergeNativeHeroState, "mergeNativeHeroState");
function mergeNativeCombatAttackerState(trustedValue, beforeValue, afterValue, playerRow, allowNativeMaxHpIncrease = false) {
  if (typeof trustedValue !== "string" || typeof beforeValue !== "string" || typeof afterValue !== "string" || !playerRow || String(playerRow.state) !== "ALIVE") return null;
  let trusted, before, after;
  try {
    trusted = JSON.parse(trustedValue);
    before = JSON.parse(beforeValue);
    after = JSON.parse(afterValue);
  } catch (_) {
    return null;
  }
  if (!hasMatchingNativeHeroStateSnapshot(beforeValue, trustedValue) || !Number.isInteger(playerRow.hp) || !Number.isInteger(playerRow.ht) || !Number.isInteger(playerRow.pos) || !Number.isInteger(before.hp) || !Number.isInteger(before.ht) || !Number.isInteger(before.pos) || Number(before.hp) !== Number(playerRow.hp) || Number(before.ht) !== Number(playerRow.ht) || Number(before.pos) !== Number(playerRow.pos) || !Number.isInteger(after.hp) || !Number.isInteger(after.ht) || !Number.isInteger(after.pos) || !Number.isInteger(after.shielding) || Number(after.hp) < 0 || Number(after.ht) < 1 || Number(after.ht) > Number(before.ht) && (!allowNativeMaxHpIncrease || Number(after.ht) - Number(before.ht) > 150) || Number(before.ht) - Number(after.ht) > 150 || Number(after.hp) > Number(after.ht) || Number(after.pos) !== Number(playerRow.pos) || after.shielding < 0 || after.shielding > 1e5) return null;
  const buffs = nativeBuffSnapshotFromHeroState(afterValue);
  if (buffs == null) return null;
  return mergeNativeHeroState(trustedValue, afterValue, {
    hp: Number(after.hp),
    ht: Number(after.ht),
    pos: Number(after.pos),
    shielding: Number(after.shielding)
  }, buffs, hasValidBlessedAnkhConsumption(trusted, after), false, false, false);
}
__name(mergeNativeCombatAttackerState, "mergeNativeCombatAttackerState");
function isValidNativeCombatBuffs(value) {
  if (typeof value !== "string" || value.length > 2e5) return false;
  let buffs;
  try {
    buffs = JSON.parse(value);
  } catch (_) {
    return false;
  }
  if (!Array.isArray(buffs) || buffs.length > 256) return false;
  return buffs.every((buff) => typeof buff?.serializedBundle === "string" && buff.serializedBundle.length > 0 && buff.serializedBundle.length <= 2e5 && Number.isFinite(Number(buff.cooldown)) && Number(buff.cooldown) >= 0 && Number(buff.cooldown) <= 1e5);
}
__name(isValidNativeCombatBuffs, "isValidNativeCombatBuffs");
function comparableBuffs(value) {
  if (!Array.isArray(value)) return "";
  return JSON.stringify(value.map((buff) => ({
    serializedBundle: String(buff?.serializedBundle || ""),
    cooldown: Number(buff?.cooldown) || 0
  })).sort((a, b) => a.serializedBundle.localeCompare(b.serializedBundle) || a.cooldown - b.cooldown));
}
__name(comparableBuffs, "comparableBuffs");
function isValidNativeMissTransition(hit, hpBefore, hpAfter, damage, shieldBefore, shieldAfter, buffsBefore, buffsAfter, posBefore, posAfter) {
  if (hit !== false) return true;
  return Number.isInteger(hpBefore) && Number.isInteger(hpAfter) && hpBefore === hpAfter && damage === 0 && Number.isInteger(shieldBefore) && Number.isInteger(shieldAfter) && shieldBefore === shieldAfter && Number.isInteger(posBefore) && Number.isInteger(posAfter) && posBefore === posAfter && hasMatchingNativeBuffSnapshot(buffsBefore, buffsAfter);
}
__name(isValidNativeMissTransition, "isValidNativeMissTransition");
function hasMatchingNativeMobShieldSnapshot(reportedBefore, reportedAfter, authoritativeBefore) {
  return Number.isInteger(reportedBefore) && Number(reportedBefore) >= 0 && Number(reportedBefore) <= 1e5 && Number.isInteger(reportedAfter) && Number(reportedAfter) >= 0 && Number(reportedAfter) <= 1e5 && Number.isInteger(authoritativeBefore) && Number(authoritativeBefore) >= 0 && Number(authoritativeBefore) <= 1e5 && Number(reportedBefore) === Number(authoritativeBefore);
}
__name(hasMatchingNativeMobShieldSnapshot, "hasMatchingNativeMobShieldSnapshot");
function hasValidBlessedAnkhConsumption(previousValue, reportedValue) {
  let previous = previousValue, reported = reportedValue;
  try {
    if (typeof previous === "string") previous = JSON.parse(previous);
    if (typeof reported === "string") reported = JSON.parse(reported);
  } catch (_) {
    return false;
  }
  if (!previous || typeof previous !== "object" || !reported || typeof reported !== "object") return false;
  return Number.isInteger(previous.ankhCount) && previous.ankhCount > 0 && Number.isInteger(previous.blessedAnkhCount) && previous.blessedAnkhCount > 0 && Number.isInteger(reported.ankhCount) && reported.ankhCount === previous.ankhCount - 1 && Number.isInteger(reported.blessedAnkhCount) && reported.blessedAnkhCount === previous.blessedAnkhCount - 1 && Number.isInteger(reported.ht) && reported.ht === previous.ht && reported.ht > 0 && Number.isInteger(reported.hp) && reported.hp > 0 && reported.hp === Math.floor(reported.ht / 4) && typeof previous.inventoryBundle === "string" && previous.inventoryBundle.length > 0 && typeof reported.inventoryBundle === "string" && reported.inventoryBundle.length > 0 && reported.inventoryBundle !== previous.inventoryBundle;
}
__name(hasValidBlessedAnkhConsumption, "hasValidBlessedAnkhConsumption");
function hasValidUnblessedAnkhConsumption(previousValue, reportedValue) {
  let previous = previousValue, reported = reportedValue;
  try {
    if (typeof previous === "string") previous = JSON.parse(previous);
    if (typeof reported === "string") reported = JSON.parse(reported);
  } catch (_) {
    return false;
  }
  if (!previous || typeof previous !== "object" || !reported || typeof reported !== "object") return false;
  return Number.isInteger(previous.hp) && previous.hp === 0 && Number.isInteger(previous.ht) && previous.ht > 0 && Number.isInteger(previous.ankhCount) && Number.isInteger(previous.blessedAnkhCount) && previous.ankhCount - previous.blessedAnkhCount > 0 && Number.isInteger(reported.ankhCount) && reported.ankhCount === previous.ankhCount - 1 && Number.isInteger(reported.blessedAnkhCount) && reported.blessedAnkhCount === previous.blessedAnkhCount && Number.isInteger(reported.ht) && reported.ht === previous.ht && Number.isInteger(reported.hp) && reported.hp === reported.ht && reported.hp > 0 && typeof previous.inventoryBundle === "string" && previous.inventoryBundle.length > 0 && typeof reported.inventoryBundle === "string" && reported.inventoryBundle.length > 0 && reported.inventoryBundle !== previous.inventoryBundle;
}
__name(hasValidUnblessedAnkhConsumption, "hasValidUnblessedAnkhConsumption");
function hasMatchingNativeHeroStateSnapshot(reportedValue, authoritativeValue) {
  let reported = reportedValue, authoritative = authoritativeValue;
  try {
    if (typeof reported === "string") reported = JSON.parse(reported);
    if (typeof authoritative === "string") authoritative = JSON.parse(authoritative);
  } catch (_) {
    return false;
  }
  if (!reported || typeof reported !== "object" || !authoritative || typeof authoritative !== "object") return false;
  for (const key of ["hp", "ht", "pos", "shielding", "buffCount"]) {
    if (Number(reported[key]) !== Number(authoritative[key])) return false;
  }
  if (!hasMatchingNativeHeroEquipmentState(JSON.stringify(reported), authoritative)) return false;
  if (authoritative.runProgressBundle !== void 0 && (typeof reported.runProgressBundle !== "string" || reported.runProgressBundle !== authoritative.runProgressBundle)) return false;
  if (authoritative.runProgressBundle === void 0 && reported.runProgressBundle !== void 0 && (typeof reported.runProgressBundle !== "string" || reported.runProgressBundle.length < 1 || reported.runProgressBundle.length > 2e5)) return false;
  for (const key of [
    "potionStatusBundle",
    "scrollStatusBundle",
    "notesBundle",
    "questStateBundle",
    "ironKeyCount",
    "crystalKeyCount",
    "wornKeyCount",
    "goldenKeyCount"
  ]) {
    if (reported[key] !== authoritative[key]) return false;
  }
  if ((reported.alchemyEnergy !== void 0 || authoritative.alchemyEnergy !== void 0) && (!Number.isInteger(reported.alchemyEnergy) || reported.alchemyEnergy !== authoritative.alchemyEnergy)) return false;
  if (!Number.isFinite(Number(reported.cooldown)) || Number(reported.cooldown) !== Number(authoritative.cooldown)) return false;
  for (let i = 0; i < Number(authoritative.buffCount); i++) {
    if (reported[`buff_${i}`] !== authoritative[`buff_${i}`] || Number(reported[`buffCooldown_${i}`]) !== Number(authoritative[`buffCooldown_${i}`])) return false;
  }
  return true;
}
__name(hasMatchingNativeHeroStateSnapshot, "hasMatchingNativeHeroStateSnapshot");
function nativeBuffSnapshotFromHeroState(value) {
  let state = value;
  try {
    if (typeof state === "string") state = JSON.parse(state);
  } catch (_) {
    return null;
  }
  if (!state || typeof state !== "object" || !Number.isInteger(state.buffCount) || state.buffCount < 0 || state.buffCount > 256) return null;
  const buffs = [];
  for (let i = 0; i < state.buffCount; i++) {
    const serializedBundle = state[`buff_${i}`], cooldown = Number(state[`buffCooldown_${i}`]);
    if (typeof serializedBundle !== "string" || serializedBundle.length < 1 || serializedBundle.length > 2e5 || !Number.isFinite(cooldown) || cooldown < 0 || cooldown > 1e5) return null;
    buffs.push({ serializedBundle, cooldown });
  }
  return JSON.stringify(buffs);
}
__name(nativeBuffSnapshotFromHeroState, "nativeBuffSnapshotFromHeroState");
function hasMatchingNativeHeroBuffSnapshot(reported, authoritativeHeroState) {
  let state = authoritativeHeroState;
  try {
    if (typeof state === "string") state = JSON.parse(state);
  } catch (_) {
    return false;
  }
  if (!state || typeof state !== "object" || !Number.isInteger(state.buffCount) || state.buffCount < 0 || state.buffCount > 512) return false;
  const authoritative = [];
  for (let i = 0; i < state.buffCount; i++) {
    const serializedBundle = state[`buff_${i}`];
    const cooldown = state[`buffCooldown_${i}`];
    if (typeof serializedBundle !== "string" || !Number.isFinite(cooldown) || cooldown < 0) return false;
    authoritative.push({ serializedBundle, cooldown });
  }
  return hasMatchingNativeBuffSnapshot(reported, authoritative);
}
__name(hasMatchingNativeHeroBuffSnapshot, "hasMatchingNativeHeroBuffSnapshot");
function hasMatchingNativeBuffSnapshot(reported, authoritative) {
  let reportedValue = reported;
  let authoritativeValue = authoritative;
  try {
    if (typeof reportedValue === "string") reportedValue = JSON.parse(reportedValue);
    if (typeof authoritativeValue === "string") authoritativeValue = JSON.parse(authoritativeValue);
  } catch (_) {
    return false;
  }
  if (!Array.isArray(reportedValue) || !Array.isArray(authoritativeValue)) return false;
  if (!isValidNativeCombatBuffs(JSON.stringify(reportedValue)) || !isValidNativeCombatBuffs(JSON.stringify(authoritativeValue))) return false;
  return comparableBuffs(reportedValue) === comparableBuffs(authoritativeValue);
}
__name(hasMatchingNativeBuffSnapshot, "hasMatchingNativeBuffSnapshot");
function comparableHeap(heap) {
  return JSON.stringify({
    pos: Number(heap?.pos),
    type: heap?.type,
    seen: heap?.seen,
    haunted: heap?.haunted,
    hidden: heap?.hidden,
    autoExplored: heap?.autoExplored,
    items: (Array.isArray(heap?.items) ? heap.items : []).map((item) => ({
      className: item?.className,
      quantity: item?.quantity,
      level: item?.level,
      cursed: item?.cursed,
      cursedKnown: item?.cursedKnown,
      serializedBundle: item?.serializedBundle
    }))
  });
}
__name(comparableHeap, "comparableHeap");
function hasOnlyNativeLostBackpackAdded(nextHeapsValue, previousHeapsValue, deathPos) {
  if (!Array.isArray(nextHeapsValue) || !Array.isArray(previousHeapsValue) || !Number.isInteger(deathPos) || deathPos < 0) return false;
  const beforeHeap = previousHeapsValue.find((heap) => Number(heap?.pos) === deathPos);
  const afterHeap = nextHeapsValue.find((heap) => Number(heap?.pos) === deathPos);
  if (!afterHeap || !Array.isArray(afterHeap.items)) return false;
  const isLostBackpack = /* @__PURE__ */ __name((item) => typeof item?.className === "string" && (item.className === "com.shatteredpixel.shatteredpixeldungeon.items.LostBackpack" || item.className === "LostBackpack"), "isLostBackpack");
  const beforeItems = beforeHeap && Array.isArray(beforeHeap.items) ? beforeHeap.items : [];
  const afterItems = afterHeap.items;
  const beforeLost = beforeItems.filter(isLostBackpack);
  const afterLost = afterItems.filter(isLostBackpack);
  if (afterLost.length !== beforeLost.length + 1) return false;
  if (!afterLost.every((item) => typeof item?.serializedBundle === "string" && item.serializedBundle.length > 0 && item.serializedBundle.length <= 2e5 && Number(item.quantity) === 1)) return false;
  const signature = /* @__PURE__ */ __name((item) => JSON.stringify({
    className: item?.className,
    quantity: item?.quantity,
    level: item?.level,
    cursed: item?.cursed,
    cursedKnown: item?.cursedKnown,
    serializedBundle: item?.serializedBundle
  }), "signature");
  const sortedNonBackpacks = /* @__PURE__ */ __name((items) => items.filter((item) => !isLostBackpack(item)).map(signature).sort(), "sortedNonBackpacks");
  return JSON.stringify(sortedNonBackpacks(beforeItems)) === JSON.stringify(sortedNonBackpacks(afterItems));
}
__name(hasOnlyNativeLostBackpackAdded, "hasOnlyNativeLostBackpackAdded");
function isValidNativeLootSnapshot(value, previousHeaps, targetPos, levelSize) {
  const allowedPositions = new Set(Array.isArray(targetPos) ? targetPos : [targetPos]);
  if (!Array.isArray(value) || value.length > 1024 || !Array.isArray(previousHeaps) || allowedPositions.size < 1 || [...allowedPositions].some((pos) => !Number.isInteger(pos) || pos < 0 || pos >= levelSize)) return false;
  const allowedTypes = /* @__PURE__ */ new Set(["HEAP", "FOR_SALE", "CHEST", "LOCKED_CHEST", "CRYSTAL_CHEST", "TOMB", "SKELETON", "REMAINS"]);
  const nextByPos = /* @__PURE__ */ new Map();
  for (const heap of value) {
    const pos = Number(heap?.pos);
    if (!Number.isInteger(pos) || pos < 0 || pos >= levelSize || nextByPos.has(pos) || !allowedTypes.has(String(heap?.type)) || typeof heap?.seen !== "boolean" || typeof heap?.haunted !== "boolean" || typeof heap?.hidden !== "boolean" || typeof heap?.autoExplored !== "boolean" || !Array.isArray(heap?.items) || heap.items.length > 512) return false;
    for (const item of heap.items) {
      if (typeof item?.className !== "string" || item.className.length < 1 || item.className.length > 256 || typeof item?.serializedBundle !== "string" || item.serializedBundle.length < 1 || item.serializedBundle.length > 2e5 || !Number.isInteger(Number(item?.quantity)) || Number(item.quantity) < 1 || Number(item.quantity) > 1e5 || !Number.isInteger(Number(item?.level)) || typeof item?.cursed !== "boolean" || typeof item?.cursedKnown !== "boolean") return false;
    }
    nextByPos.set(pos, heap);
  }
  const previousByPos = /* @__PURE__ */ new Map();
  for (const heap of previousHeaps) {
    const pos = Number(heap?.pos);
    if (!Number.isInteger(pos) || pos < 0 || pos >= levelSize || previousByPos.has(pos)) return false;
    previousByPos.set(pos, heap);
  }
  const otherPositions = /* @__PURE__ */ new Set([...previousByPos.keys(), ...nextByPos.keys()]);
  for (const pos of allowedPositions) otherPositions.delete(pos);
  for (const pos of otherPositions) {
    const before = previousByPos.get(pos), after = nextByPos.get(pos);
    if (!before || !after || comparableHeap(before) !== comparableHeap(after)) return false;
  }
  return true;
}
__name(isValidNativeLootSnapshot, "isValidNativeLootSnapshot");
function hasMatchingNativeHeroEquipmentState(reported, trusted) {
  try {
    const next = typeof reported === "string" ? JSON.parse(reported) : reported;
    const saved = typeof trusted === "string" ? JSON.parse(trusted) : trusted;
    if (!next || !saved || typeof next.combatBundle !== "string" || next.combatBundle.length < 1 || next.combatBundle !== saved.combatBundle || typeof next.inventoryBundle !== "string" || next.inventoryBundle.length < 1 || next.inventoryBundle !== saved.inventoryBundle) return false;
    for (const field of ["potionStatusBundle", "scrollStatusBundle"]) {
      const hasNext = Object.prototype.hasOwnProperty.call(next, field);
      const hasSaved = Object.prototype.hasOwnProperty.call(saved, field);
      if (hasNext !== hasSaved) return false;
      if (hasNext && (typeof next[field] !== "string" || next[field].length < 2 || next[field] !== saved[field])) return false;
    }
    return true;
  } catch (_) {
    return false;
  }
}
__name(hasMatchingNativeHeroEquipmentState, "hasMatchingNativeHeroEquipmentState");
function isValidNativeMobBundle(value) {
  return typeof value === "string" && value.length > 0 && value.length <= 2e5;
}
__name(isValidNativeMobBundle, "isValidNativeMobBundle");
function isAuthorizedNativeMobOwner(senderId, publisherId) {
  return typeof senderId === "string" && senderId.length > 0 && typeof publisherId === "string" && publisherId.length > 0 && senderId === publisherId;
}
__name(isAuthorizedNativeMobOwner, "isAuthorizedNativeMobOwner");
function parseAndValidateNativeSecondaryMobDeltas(value, savedMobs, levelSize, width, authoritativeOwner = false, excludedEntityId) {
  let payload = value;
  if (typeof payload === "string" && payload.length > 2e5) return null;
  try {
    if (typeof payload === "string") payload = JSON.parse(payload);
  } catch (_) {
    return null;
  }
  if (!payload || payload.complete !== true || !Array.isArray(payload.deltas) || payload.deltas.length > 512 || !Array.isArray(savedMobs) || !Number.isInteger(levelSize) || levelSize < 1 || !Number.isInteger(width) || width < 1) return null;
  const byId = /* @__PURE__ */ new Map();
  for (const mob of savedMobs) {
    if (typeof mob?.entityId !== "string" || mob.entityId.length < 8 || byId.has(mob.entityId)) return null;
    byId.set(mob.entityId, mob);
  }
  const seen = /* @__PURE__ */ new Set();
  const deathPositions = /* @__PURE__ */ new Set();
  for (const delta of payload.deltas) {
    if (!delta || typeof delta.entityId !== "string" || delta.entityId.length < 8 || delta.entityId.length > 80 || delta.entityId === excludedEntityId || seen.has(delta.entityId)) return null;
    seen.add(delta.entityId);
    const saved = byId.get(delta.entityId);
    if (!saved) return null;
    const integers = [
      delta.hpBefore,
      delta.htBefore,
      delta.posBefore,
      delta.shieldBefore,
      delta.hpAfter,
      delta.htAfter,
      delta.posAfter,
      delta.shieldAfter
    ];
    if (!integers.every(Number.isInteger) || delta.hpBefore < 0 || delta.htBefore < 1 || delta.posBefore < 0 || delta.posBefore >= levelSize || delta.shieldBefore < 0 || delta.shieldBefore > 1e5 || delta.hpAfter < 0 || delta.hpAfter > delta.htBefore || !authoritativeOwner && delta.hpAfter > delta.hpBefore || delta.htAfter !== delta.htBefore || delta.htBefore !== Number(saved.ht) || delta.hpBefore !== Number(saved.hp) || delta.posBefore !== Number(saved.pos) || delta.shieldBefore !== Number(saved.shielding) || delta.posAfter < 0 || delta.posAfter >= levelSize || delta.shieldAfter < 0 || delta.shieldAfter > (authoritativeOwner ? 1e5 : delta.shieldBefore) || typeof delta.buffsBefore !== "string" || typeof delta.buffsAfter !== "string" || typeof delta.serializedBundleAfter !== "string" || delta.serializedBundleAfter.length < 1 || delta.serializedBundleAfter.length > 2e5 || !hasMatchingNativeBuffSnapshot(delta.buffsBefore, saved.buffs) || !isValidNativeCombatBuffs(delta.buffsAfter)) return null;
    const moveDistance = Math.max(
      Math.abs(delta.posAfter % width - delta.posBefore % width),
      Math.abs(Math.floor(delta.posAfter / width) - Math.floor(delta.posBefore / width))
    );
    if (moveDistance > 8) return null;
    const changed = delta.hpAfter !== delta.hpBefore || delta.posAfter !== delta.posBefore || delta.shieldAfter !== delta.shieldBefore || comparableBuffs(JSON.parse(delta.buffsAfter)) !== comparableBuffs(JSON.parse(delta.buffsBefore)) || delta.serializedBundleAfter !== String(saved.serializedBundle || "");
    if (!changed) return null;
    if (delta.hpAfter === 0) deathPositions.add(delta.posAfter);
  }
  if (deathPositions.size > 0) {
    if (!Array.isArray(payload.heaps)) return null;
  } else if (payload.heaps !== void 0) return null;
  return { complete: true, deltas: payload.deltas, ...deathPositions.size ? { heaps: payload.heaps } : {} };
}
__name(parseAndValidateNativeSecondaryMobDeltas, "parseAndValidateNativeSecondaryMobDeltas");
function parseAndValidateNativeLifeLinkMobDeltas(value, savedMobsValue, linkedEntityIdsValue, levelSize, width) {
  if (!Array.isArray(linkedEntityIdsValue) || linkedEntityIdsValue.length > 512 || !Array.isArray(savedMobsValue)) return null;
  const linked = /* @__PURE__ */ new Set();
  for (const entityId of linkedEntityIdsValue) {
    if (typeof entityId !== "string" || !/^[A-Za-z0-9._:-]{8,80}$/.test(entityId) || linked.has(entityId)) return null;
    linked.add(entityId);
  }
  const payload = parseAndValidateNativeSecondaryMobDeltas(value, savedMobsValue, levelSize, width, false);
  if (!payload) return null;
  const savedById = new Map(savedMobsValue.map((mob) => [String(mob?.entityId || ""), mob]));
  for (const delta of payload.deltas) {
    if (!linked.has(delta.entityId) || delta.posAfter !== delta.posBefore) return null;
    const saved = savedById.get(delta.entityId);
    const beforeRoot = parseNativeBundleObject(saved?.serializedBundle);
    const beforeMob = beforeRoot?.mob;
    const afterRoot = parseNativeBundleObject(delta.serializedBundleAfter);
    const afterMob = afterRoot?.mob;
    if (!beforeMob || Number(beforeMob.id) !== Number(saved.mobId) || String(beforeMob.__className || "") === "" || String(beforeMob.__className || "") !== String(afterMob?.__className || "") || Number(beforeMob.HP) !== Number(delta.hpBefore) || Number(beforeMob.HT) !== Number(delta.htBefore) || Number(beforeMob.pos) !== Number(delta.posBefore)) return null;
    if (delta.hpAfter === 0) {
      if (delta.serializedBundleAfter !== String(saved.serializedBundle || "") || delta.buffsAfter !== "[]" || delta.shieldAfter !== 0) return null;
      continue;
    }
    if (!afterMob || Number(afterMob.id) !== Number(saved.mobId) || Number(afterMob.HP) !== Number(delta.hpAfter) || Number(afterMob.HT) !== Number(delta.htAfter) || Number(afterMob.pos) !== Number(delta.posAfter) || !Array.isArray(afterMob.buffs)) return null;
    let afterBuffRows;
    try {
      afterBuffRows = JSON.parse(delta.buffsAfter);
    } catch (_) {
      return null;
    }
    if (!Array.isArray(afterBuffRows) || afterBuffRows.length !== afterMob.buffs.length) return null;
    const nestedByKey = /* @__PURE__ */ new Map();
    for (const buff of afterMob.buffs) {
      const key = String(buff?.__className || "") + "#" + Number(buff?.id);
      if (!buff || nestedByKey.has(key)) return null;
      nestedByKey.set(key, buff);
    }
    const seenBuffs = /* @__PURE__ */ new Set();
    for (const row of afterBuffRows) {
      const root = parseNativeBundleObject(row?.serializedBundle);
      const buff = root?.buff;
      const key = String(buff?.__className || "") + "#" + Number(buff?.id);
      if (!buff || typeof row?.serializedBundle !== "string" || seenBuffs.has(key) || !sameNativeItemValue(buff, nestedByKey.get(key))) return null;
      seenBuffs.add(key);
    }
    if (seenBuffs.size !== nestedByKey.size) return null;
  }
  return payload;
}
__name(parseAndValidateNativeLifeLinkMobDeltas, "parseAndValidateNativeLifeLinkMobDeltas");
function buildNativeLifeLinkMobDamageEvents(payloadValue, savedMobsValue, senderIdValue, sequenceBeforeValue) {
  const payload = payloadValue;
  const senderId = String(senderIdValue || "");
  const sequenceBefore = Number(sequenceBeforeValue);
  if (!payload || payload.complete !== true || !Array.isArray(payload.deltas) || payload.deltas.length > 512 || !Array.isArray(savedMobsValue) || !senderId || senderId.length > 80 || !Number.isSafeInteger(sequenceBefore) || sequenceBefore < 0 || sequenceBefore + payload.deltas.length > Number.MAX_SAFE_INTEGER) return null;
  const savedByEntity = /* @__PURE__ */ new Map();
  for (const saved of savedMobsValue) {
    const entityId = String(saved?.entityId || "");
    if (!/^[A-Za-z0-9._:-]{8,80}$/.test(entityId) || savedByEntity.has(entityId)) return null;
    savedByEntity.set(entityId, saved);
  }
  const events = [];
  const actorIds = /* @__PURE__ */ new Set();
  for (let i = 0; i < payload.deltas.length; i++) {
    const delta = payload.deltas[i];
    const entityId = String(delta?.entityId || "");
    const saved = savedByEntity.get(entityId);
    const actorId = Number(saved?.mobId);
    if (!saved || !Number.isInteger(actorId) || actorId < 1 || actorIds.has(actorId) || delta.actorId !== void 0 && Number(delta.actorId) !== actorId || typeof saved.serializedBundle !== "string" || saved.serializedBundle.length < 1) return null;
    actorIds.add(actorId);
    const body = {
      targetId: entityId,
      targetType: "MOB",
      targetHpBefore: Number(delta.hpBefore),
      targetHtBefore: Number(delta.htBefore),
      targetPosBefore: Number(delta.posBefore),
      targetShieldBefore: Number(delta.shieldBefore),
      targetHp: Number(delta.hpAfter),
      targetHt: Number(delta.htAfter),
      targetPosAfter: Number(delta.posAfter),
      targetShieldAfter: Number(delta.shieldAfter),
      targetBuffsBefore: String(delta.buffsBefore),
      targetBuffs: String(delta.buffsAfter),
      targetMobBundleAfter: Number(delta.hpAfter) > 0 ? String(delta.serializedBundleAfter) : null,
      sourceType: "ENVIRONMENT",
      sourceClass: "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink",
      nativeActorId: actorId,
      nativeMobBundleBefore: String(saved.serializedBundle),
      nativeMobBundleAfterEvidence: String(delta.serializedBundleAfter),
      nativeMobRewardClassName: String(saved.rewardClassName || ""),
      nativeMobRewardEligible: saved.rewardEligible === true,
      nativeMobRewardExp: Number(saved.rewardExp),
      nativeMobRewardMaxLevel: Number(saved.rewardMaxLevel),
      nativeMobRewardSpawningWeight: Number(saved.rewardSpawningWeight),
      nativeMobRewardMonkEnergy: Number(saved.rewardMonkEnergy)
    };
    if (Number(delta.hpAfter) === 0) body.heaps = payload.heaps;
    events.push({
      sequence: sequenceBefore + i + 1,
      sender_id: senderId,
      event_type: "CHAR_DAMAGED",
      payload: body
    });
  }
  return events;
}
__name(buildNativeLifeLinkMobDamageEvents, "buildNativeLifeLinkMobDamageEvents");
function parseAndValidateNativeLifeLinkMobDamageEvidence(value, currentMobsValue, linkedActorIdsValue, acceptedEventsValue, currentHeapsValue, levelSize, width, sequenceBeforeValue, expectedSenderId) {
  let payload = value;
  if (typeof payload === "string" && payload.length > 2e5) return null;
  try {
    if (typeof payload === "string") payload = JSON.parse(payload);
  } catch (_) {
    return null;
  }
  const sequenceBefore = Number(sequenceBeforeValue);
  const senderId = String(expectedSenderId || "");
  if (!payload || payload.complete !== true || !Array.isArray(payload.deltas) || payload.deltas.length > 512 || !Array.isArray(currentMobsValue) || !Array.isArray(linkedActorIdsValue) || linkedActorIdsValue.length > 512 || !Array.isArray(acceptedEventsValue) || acceptedEventsValue.length > 512 || !Number.isSafeInteger(sequenceBefore) || sequenceBefore < 0 || !senderId || senderId.length > 80 || !Number.isInteger(levelSize) || levelSize < 1 || !Number.isInteger(width) || width < 1 || width > levelSize) return null;
  const linked = /* @__PURE__ */ new Set();
  for (const value2 of linkedActorIdsValue) {
    const id = Number(value2);
    if (!Number.isInteger(id) || id < 1 || id > 2147483647 || linked.has(id)) return null;
    linked.add(id);
  }
  const currentByActor = /* @__PURE__ */ new Map(), currentByEntity = /* @__PURE__ */ new Map();
  for (const mob of currentMobsValue) {
    const actorId = Number(mob?.mobId), entityId = String(mob?.entityId || "");
    if (!Number.isInteger(actorId) || actorId < 1 || !/^[A-Za-z0-9._:-]{8,80}$/.test(entityId) || currentByActor.has(actorId) || currentByEntity.has(entityId)) return null;
    currentByActor.set(actorId, mob);
    currentByEntity.set(entityId, mob);
  }
  const eventsByActor = /* @__PURE__ */ new Map();
  for (const event of acceptedEventsValue) {
    const sequence = Number(event?.sequence);
    if (!Number.isSafeInteger(sequence) || sequence <= sequenceBefore || String(event?.sender_id || "") !== senderId || String(event?.event_type || "") !== "CHAR_DAMAGED") continue;
    let body;
    try {
      body = typeof event.payload === "string" ? JSON.parse(event.payload) : event.payload;
    } catch (_) {
      continue;
    }
    const actorId = Number(body?.nativeActorId);
    if (body?.sourceType !== "ENVIRONMENT" || body?.sourceClass !== "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink" || body?.targetType !== "MOB" || !linked.has(actorId)) continue;
    if (!Number.isInteger(actorId) || actorId < 1 || eventsByActor.has(actorId)) return null;
    eventsByActor.set(actorId, { sequence, body });
  }
  const seenActors = /* @__PURE__ */ new Set(), seenEntities = /* @__PURE__ */ new Set();
  const deathEvents = [];
  for (const delta of payload.deltas) {
    const actorId = Number(delta?.actorId), entityId = String(delta?.entityId || "");
    if (!Number.isInteger(actorId) || actorId < 1 || !linked.has(actorId) || seenActors.has(actorId) || !/^[A-Za-z0-9._:-]{8,80}$/.test(entityId) || seenEntities.has(entityId)) return null;
    seenActors.add(actorId);
    seenEntities.add(entityId);
    const match = eventsByActor.get(actorId);
    if (!match) return null;
    const event = match.body;
    if (String(event.targetId || "") !== entityId || Number(event.targetHpBefore) !== Number(delta.hpBefore) || Number(event.targetHtBefore) !== Number(delta.htBefore) || Number(event.targetPosBefore) !== Number(delta.posBefore) || Number(event.targetShieldBefore) !== Number(delta.shieldBefore) || Number(event.targetHp) !== Number(delta.hpAfter) || Number(event.targetHt) !== Number(delta.htAfter) || Number(event.targetPosAfter) !== Number(delta.posAfter) || Number(event.targetShieldAfter) !== Number(delta.shieldAfter) || String(event.targetBuffsBefore || "") !== String(delta.buffsBefore || "") || typeof delta.serializedBundleBefore !== "string" || delta.serializedBundleBefore.length < 1 || String(event.nativeMobBundleBefore || "") !== delta.serializedBundleBefore || typeof event.nativeMobBundleAfterEvidence !== "string" || event.nativeMobBundleAfterEvidence.length < 1) return null;
    const beforeMob = parseNativeBundleObject(delta.serializedBundleBefore)?.mob;
    const evidenceMob = parseNativeBundleObject(event.nativeMobBundleAfterEvidence)?.mob;
    if (!beforeMob || !evidenceMob || Number(beforeMob.id) !== actorId || Number(evidenceMob.id) !== actorId || !String(beforeMob.__className || "") || String(beforeMob.__className) !== String(evidenceMob.__className) || Number(beforeMob.HP) !== Number(delta.hpBefore) || Number(beforeMob.HT) !== Number(delta.htBefore) || Number(beforeMob.pos) !== Number(delta.posBefore) || Number(evidenceMob.HP) !== Number(delta.hpAfter) || Number(evidenceMob.HT) !== Number(delta.htAfter) || Number(evidenceMob.pos) !== Number(delta.posAfter) || !Number.isInteger(delta.hpBefore) || delta.hpBefore <= 0 || !Number.isInteger(delta.htBefore) || delta.htBefore < 1 || !Number.isInteger(delta.posBefore) || delta.posBefore < 0 || delta.posBefore >= levelSize || !Number.isInteger(delta.hpAfter) || delta.hpAfter < 0 || delta.hpAfter > delta.hpBefore || delta.htAfter !== delta.htBefore || delta.posAfter !== delta.posBefore || !Number.isInteger(delta.shieldBefore) || delta.shieldBefore < 0 || delta.shieldBefore > 1e5 || !Number.isInteger(delta.shieldAfter) || delta.shieldAfter < 0 || delta.shieldAfter > delta.shieldBefore || !Array.isArray(evidenceMob.buffs)) return null;
    let buffRows;
    try {
      buffRows = JSON.parse(String(delta.buffsAfter));
    } catch (_) {
      return null;
    }
    if (!Array.isArray(buffRows)) return null;
    const nested = /* @__PURE__ */ new Map();
    for (const buff of evidenceMob.buffs) {
      const key = String(buff?.__className || "") + "#" + Number(buff?.id);
      if (!buff || nested.has(key)) return null;
      nested.set(key, buff);
    }
    const seen = /* @__PURE__ */ new Set();
    for (const row of buffRows) {
      const buff = parseNativeBundleObject(row?.serializedBundle)?.buff;
      const key = String(buff?.__className || "") + "#" + Number(buff?.id);
      if (!buff || typeof row?.serializedBundle !== "string" || seen.has(key) || !sameNativeItemValue(buff, nested.get(key))) return null;
      seen.add(key);
    }
    if (seen.size !== nested.size) return null;
    if (delta.hpAfter === 0) {
      const rewardClassName = String(event.nativeMobRewardClassName || "");
      if (delta.serializedBundleAfter !== delta.serializedBundleBefore || delta.buffsAfter !== "[]" || delta.shieldAfter !== 0 || event.targetMobBundleAfter !== null || currentByActor.has(actorId) || currentByEntity.has(entityId) || !Array.isArray(event.heaps) || typeof event.nativeMobRewardEligible !== "boolean" || !Number.isInteger(event.nativeMobRewardExp) || event.nativeMobRewardExp < 0 || event.nativeMobRewardExp > 1e5 || !Number.isInteger(event.nativeMobRewardMaxLevel) || event.nativeMobRewardMaxLevel < -1 || event.nativeMobRewardMaxLevel > 1e3 || !Number.isFinite(event.nativeMobRewardSpawningWeight) || event.nativeMobRewardSpawningWeight < 0 || event.nativeMobRewardSpawningWeight > 1e4 || ![0.5, 1, 3, 5].includes(Number(event.nativeMobRewardMonkEnergy)) || rewardClassName.length < 1 || rewardClassName.length > 240 || rewardClassName !== String(beforeMob.__className || "")) return null;
      deathEvents.push({ sequence: match.sequence, heaps: event.heaps });
    } else {
      const current = currentByActor.get(actorId);
      if (!current || String(current.entityId || "") !== entityId || Number(current.hp) !== delta.hpAfter || Number(current.ht) !== delta.htAfter || Number(current.pos) !== delta.posAfter || Number(current.shielding) !== delta.shieldAfter || !sameNativeItemValue(current.buffs, buffRows) || String(current.serializedBundle || "") !== delta.serializedBundleAfter || String(event.targetBuffs || "") !== String(delta.buffsAfter || "") || String(event.targetMobBundleAfter || "") !== delta.serializedBundleAfter || String(event.nativeMobBundleAfterEvidence) !== delta.serializedBundleAfter) return null;
    }
  }
  if (eventsByActor.size !== seenActors.size) return null;
  let finalHeaps = payload.heaps;
  if (typeof finalHeaps === "string") {
    if (finalHeaps.length > 2e5) return null;
    try {
      finalHeaps = JSON.parse(finalHeaps);
    } catch (_) {
      return null;
    }
  }
  if (deathEvents.length > 0) {
    if (!Array.isArray(finalHeaps) || !Array.isArray(currentHeapsValue) || !sameNativeItemValue(finalHeaps, currentHeapsValue)) return null;
    const last = deathEvents.reduce((a, b) => a.sequence > b.sequence ? a : b);
    if (!sameNativeItemValue(last.heaps, finalHeaps)) return null;
  } else if (payload.heaps !== void 0) return null;
  return { complete: true, deltas: payload.deltas, ...deathEvents.length > 0 ? { heaps: finalHeaps } : {} };
}
__name(parseAndValidateNativeLifeLinkMobDamageEvidence, "parseAndValidateNativeLifeLinkMobDamageEvidence");
function removeDeadNativeMobsFromSnapshot(levelSnapshot, entityIds) {
  if (!levelSnapshot || !Array.isArray(levelSnapshot.mobs) || !Array.isArray(entityIds) || entityIds.length > 512) return null;
  const seen = /* @__PURE__ */ new Set();
  const removals = [];
  for (const value of entityIds) {
    if (typeof value !== "string" || value.length < 8 || value.length > 80 || seen.has(value)) return null;
    seen.add(value);
    const matches = [];
    for (let i = 0; i < levelSnapshot.mobs.length; i++) {
      if (String(levelSnapshot.mobs[i]?.entityId || "") === value) matches.push(i);
    }
    if (matches.length !== 1) return null;
    const index = matches[0], mob = levelSnapshot.mobs[index], mobId = Number(mob?.mobId);
    if (Number(mob?.hp) !== 0 || !Number.isInteger(mobId) || mobId < 0) return null;
    removals.push({ index, mobId });
  }
  removals.sort((a, b) => b.index - a.index);
  for (const removal of removals) levelSnapshot.mobs.splice(removal.index, 1);
  return removals.map((removal) => removal.mobId);
}
__name(removeDeadNativeMobsFromSnapshot, "removeDeadNativeMobsFromSnapshot");
function isValidNativeCombatEvent(event) {
  const previousHp = Number(event?.previousHp);
  const previousHt = Number(event?.previousHt);
  const targetHpBefore = Number(event?.targetHpBefore);
  const targetHtBefore = Number(event?.targetHtBefore);
  const targetHp = Number(event?.targetHp);
  const targetHt = Number(event?.targetHt);
  const damage = Number(event?.damage);
  const distance = Number(event?.distance);
  const authoritativeDistance = Number(event?.authoritativeDistance);
  const actionCost = Number(event?.actionCost);
  const targetPosAfter = Number(event?.targetPosAfter);
  const levelSize = Number(event?.levelSize);
  const targetMoveDistance = Number(event?.targetMoveDistance);
  if (typeof event?.ranged !== "boolean" || typeof event?.hit !== "boolean") return false;
  const ranged = event.ranged;
  if (event?.schemaVersion !== 1 || !Number.isInteger(event?.depth) || event.depth !== event.currentDepth) return false;
  if (typeof event?.sessionPlayerId !== "string" || event?.attackerId !== event.sessionPlayerId) return false;
  if (!Number.isInteger(event?.attackerPos) || event.attackerPos !== event.authoritativeAttackerPos) return false;
  if (!Number.isInteger(event?.targetPos) || event.targetPos !== event.authoritativeTargetPos) return false;
  if (!Number.isInteger(targetPosAfter) || !Number.isInteger(levelSize) || levelSize < 1 || targetPosAfter < 0 || targetPosAfter >= levelSize || !Number.isFinite(targetMoveDistance) || targetMoveDistance < 0 || targetMoveDistance > 8) return false;
  if (event?.targetType === "MOB") {
    if (typeof event?.targetEntityId !== "string" || event.targetEntityId.length < 8 || event.targetEntityId !== event.expectedTargetEntityId) return false;
  } else if (event?.targetType === "PLAYER") {
    if (event?.targetEntityId != null) return false;
  } else {
    return false;
  }
  if (event?.targetAlive !== true) return false;
  if (!Number.isInteger(event?.previousHp) || !Number.isInteger(event?.previousHt) || !Number.isInteger(event?.targetHpBefore) || !Number.isInteger(event?.targetHtBefore) || !Number.isInteger(event?.targetHp) || !Number.isInteger(event?.targetHt) || !Number.isInteger(event?.damage)) return false;
  if (!Number.isInteger(previousHt) || previousHt < 1 || !Number.isInteger(previousHp) || previousHp < 0 || previousHp > previousHt) return false;
  if (targetHpBefore !== previousHp || targetHtBefore !== previousHt || targetHt !== previousHt) return false;
  if (!isValidNativeHpTransition(previousHp, targetHp, damage)) return false;
  if (event?.hit !== true && (targetHp !== previousHp || damage !== 0)) return false;
  if (event?.attackKind !== (ranged ? "RANGED" : "MELEE")) return false;
  if (!Number.isFinite(distance) || distance !== authoritativeDistance || distance < 0 || distance > (ranged ? 8 : 1)) return false;
  if (!Number.isFinite(actionCost) || actionCost <= 0 || actionCost > 10) return false;
  return true;
}
__name(isValidNativeCombatEvent, "isValidNativeCombatEvent");

// src/validators/floor-transitions.ts
function isValidNativeMoveIntent(fromValue, toValue, widthValue, heightValue, tilesValue, occupiedPositionsValue = []) {
  if (typeof fromValue !== "number" || !Number.isInteger(fromValue) || typeof toValue !== "number" || !Number.isInteger(toValue) || typeof widthValue !== "number" || !Number.isInteger(widthValue) || widthValue < 8 || widthValue > 100 || typeof heightValue !== "number" || !Number.isInteger(heightValue) || heightValue < 8 || heightValue > 100 || !Array.isArray(tilesValue) || !Array.isArray(occupiedPositionsValue)) return false;
  const width = widthValue, height = heightValue, size = width * height;
  const from = fromValue, to = toValue;
  if (from < 0 || from >= size || to < 0 || to >= size || from === to || tilesValue.length !== size) return false;
  const tileByPos = /* @__PURE__ */ new Map();
  for (const tile of tilesValue) {
    if (!Number.isInteger(tile?.pos) || tile.pos < 0 || tile.pos >= size || tileByPos.has(tile.pos) || typeof tile?.passable !== "boolean" || typeof tile?.solid !== "boolean" || typeof tile?.pit !== "boolean" || tile?.avoid !== void 0 && typeof tile.avoid !== "boolean") return false;
    tileByPos.set(tile.pos, tile);
  }
  if (tileByPos.size !== size) return false;
  const walkable = /* @__PURE__ */ __name((pos) => {
    const tile = tileByPos.get(pos);
    return !!tile && tile.pit === false && (tile.passable === true || tile.avoid === true);
  }, "walkable");
  if (!walkable(from) || !walkable(to)) return false;
  const dx = to % width - from % width;
  const dy = Math.floor(to / width) - Math.floor(from / width);
  if (Math.abs(dx) > 1 || Math.abs(dy) > 1 || dx === 0 && dy === 0) return false;
  return !occupiedPositionsValue.some((pos) => typeof pos === "number" && Number.isInteger(pos) && pos === to);
}
__name(isValidNativeMoveIntent, "isValidNativeMoveIntent");
function resolveNativeTransitionIntent(levelSnapshot, currentDepth, currentPos, data) {
  if (!levelSnapshot || typeof currentDepth !== "number" || !Number.isInteger(currentDepth) || typeof currentPos !== "number" || !Number.isInteger(currentPos) || levelSnapshot.depth !== currentDepth || levelSnapshot.branch !== 0 || levelSnapshot.locked !== false || data?.depth !== currentDepth || data?.from !== currentPos || data?.to !== currentPos || data?.stairsPos !== currentPos || !Array.isArray(levelSnapshot.transitions)) return null;
  if (data?.transitionKind === "FALL") {
    if (!Array.isArray(levelSnapshot.tiles) || !Number.isInteger(levelSnapshot.width) || levelSnapshot.width < 8 || levelSnapshot.width > 100 || !Number.isInteger(levelSnapshot.height) || levelSnapshot.height < 8 || levelSnapshot.height > 100) return null;
    const pitPos = data.pitPos;
    const width = Number(levelSnapshot.width), height = Number(levelSnapshot.height);
    const size = width * height;
    if (currentDepth < 1 || currentDepth >= 100 || data?.branch !== 0 || !Number.isInteger(pitPos) || pitPos < 0 || pitPos >= size || pitPos === currentPos) return null;
    const sourceTiles = levelSnapshot.tiles.filter((tile) => tile?.pos === currentPos);
    const pitTiles = levelSnapshot.tiles.filter((tile) => tile?.pos === pitPos);
    const dx = Math.abs(pitPos % width - currentPos % width);
    const dy = Math.abs(Math.floor(pitPos / width) - Math.floor(currentPos / width));
    if (sourceTiles.length !== 1 || sourceTiles[0].pit === true || sourceTiles[0].solid === true || pitTiles.length !== 1 || pitTiles[0].pit !== true || pitTiles[0].solid !== false || dx > 1 || dy > 1 || dx === 0 && dy === 0) return null;
    return {
      fromDepth: currentDepth,
      depth: currentDepth + 1,
      transitionPos: currentPos,
      transitionType: "FALL",
      targetType: "FALL",
      targetBranch: 0,
      pitPos
    };
  }
  if (data?.transitionKind !== void 0 && data.transitionKind !== "STAIRS") return null;
  const matchingTransitions = levelSnapshot.transitions.filter((item) => item?.pos === currentPos);
  if (matchingTransitions.length !== 1) return null;
  const transition = matchingTransitions[0];
  if (!transition || !["REGULAR_EXIT", "REGULAR_ENTRANCE"].includes(String(transition.type))) return null;
  const targetDepth = transition.targetDepth;
  const targetBranch = transition.targetBranch;
  const targetType = String(transition.targetType || "");
  if (typeof targetDepth !== "number" || !Number.isInteger(targetDepth) || targetDepth < 1 || targetDepth > 100 || targetBranch !== 0 || transition.type === "REGULAR_EXIT" && (targetDepth !== currentDepth + 1 || targetType !== "REGULAR_ENTRANCE") || transition.type === "REGULAR_ENTRANCE" && (targetDepth !== currentDepth - 1 || targetType !== "REGULAR_EXIT") || !["REGULAR_ENTRANCE", "REGULAR_EXIT"].includes(targetType)) return null;
  return {
    fromDepth: currentDepth,
    depth: targetDepth,
    transitionPos: currentPos,
    transitionType: String(transition.type),
    targetType,
    targetBranch: 0
  };
}
__name(resolveNativeTransitionIntent, "resolveNativeTransitionIntent");
function isValidNativeFallLanding(levelSnapshot, posValue) {
  if (!levelSnapshot || levelSnapshot.branch !== 0 || !Number.isInteger(levelSnapshot.width) || levelSnapshot.width < 8 || levelSnapshot.width > 100 || !Number.isInteger(levelSnapshot.height) || levelSnapshot.height < 8 || levelSnapshot.height > 100 || typeof posValue !== "number" || !Number.isInteger(posValue) || !Array.isArray(levelSnapshot.tiles) || !Array.isArray(levelSnapshot.traps) || !Array.isArray(levelSnapshot.mobs)) return false;
  const size = Number(levelSnapshot.width) * Number(levelSnapshot.height);
  if (levelSnapshot.tiles.length !== size || posValue < 0 || posValue >= size) return false;
  const candidates = levelSnapshot.tiles.filter((tile2) => tile2?.pos === posValue);
  if (candidates.length !== 1) return false;
  const tile = candidates[0];
  if (tile.passable !== true || tile.solid !== false || tile.pit !== false) return false;
  if (levelSnapshot.traps.some((trap) => Number(trap?.pos) === posValue) || levelSnapshot.mobs.some((mob) => Number(mob?.pos) === posValue)) return false;
  return true;
}
__name(isValidNativeFallLanding, "isValidNativeFallLanding");
function isValidNativeFallDestinationSnapshot(levelSnapshot) {
  if (!levelSnapshot || !Number.isInteger(levelSnapshot.depth) || levelSnapshot.depth < 1 || levelSnapshot.branch !== 0 || typeof levelSnapshot.heroStateJson !== "string") return false;
  try {
    const hero = JSON.parse(levelSnapshot.heroStateJson);
    return !!hero && isValidNativeHeroStateJson(levelSnapshot.heroStateJson, {
      hp: hero.hp,
      ht: hero.ht,
      pos: hero.pos,
      shielding: hero.shielding
    }) && isValidNativeFallLanding(levelSnapshot, hero.pos);
  } catch (_) {
    return false;
  }
}
__name(isValidNativeFallDestinationSnapshot, "isValidNativeFallDestinationSnapshot");
function isPendingNativeFloorDestinationSnapshot(currentDepth, pending, submittedDepth, submittedBranch, senderId) {
  return Number.isInteger(currentDepth) && Number.isInteger(submittedDepth) && submittedBranch === 0 && !!pending && pending.fromDepth === currentDepth && pending.depth === submittedDepth && pending.depth !== currentDepth && Math.abs(Number(pending.depth) - Number(pending.fromDepth)) === 1 && pending.targetBranch === 0 && pending.publisherId === senderId && pending.snapshotReady !== true;
}
__name(isPendingNativeFloorDestinationSnapshot, "isPendingNativeFloorDestinationSnapshot");
function canStartNativeFloorTransition(transitionAlreadyPending, playerState, publisherConnected) {
  return transitionAlreadyPending === false && playerState === "ALIVE" && publisherConnected === true;
}
__name(canStartNativeFloorTransition, "canStartNativeFloorTransition");
function canAbortNativeFloorTransition(currentDepth, pending) {
  return Number.isInteger(currentDepth) && !!pending && pending.fromDepth === currentDepth && Number.isInteger(pending.depth) && pending.depth !== currentDepth && Math.abs(Number(pending.depth) - Number(currentDepth)) === 1 && pending.targetBranch === 0 && Number.isFinite(Number(pending.startedAt));
}
__name(canAbortNativeFloorTransition, "canAbortNativeFloorTransition");
function canFinalizeNativeFloorTransition(currentDepth, pending, destinationSnapshotReady, destinationValid, readyPlayerCount, connectedLivingPlayerCount) {
  return Number.isInteger(currentDepth) && !!pending && pending.fromDepth === currentDepth && Number.isInteger(pending.depth) && pending.depth !== currentDepth && Math.abs(Number(pending.depth) - Number(currentDepth)) === 1 && pending.targetBranch === 0 && pending.snapshotReady === true && destinationSnapshotReady === true && destinationValid === true && Number.isInteger(readyPlayerCount) && Number(readyPlayerCount) > 0 && Number.isInteger(connectedLivingPlayerCount) && Number(readyPlayerCount) === Number(connectedLivingPlayerCount);
}
__name(canFinalizeNativeFloorTransition, "canFinalizeNativeFloorTransition");
function classifyNativeTransitionRejection(levelSnapshot, currentDepth, currentPos, data) {
  if (levelSnapshot && (levelSnapshot.branch !== 0 || data?.branch !== void 0 && data.branch !== 0)) return "UNSUPPORTED_BRANCH_TRANSITION";
  if (levelSnapshot?.locked === true) return "FLOOR_LOCKED";
  const pos = typeof currentPos === "number" ? currentPos : data?.from;
  const transition = Array.isArray(levelSnapshot?.transitions) ? levelSnapshot.transitions.find((row) => row?.pos === pos) : null;
  if (transition && (String(transition.type).startsWith("BRANCH_") || Number(transition.targetBranch) !== 0)) {
    return "UNSUPPORTED_BRANCH_TRANSITION";
  }
  return "INVALID_TRANSITION";
}
__name(classifyNativeTransitionRejection, "classifyNativeTransitionRejection");

// src/util/seeded-rng.ts
var SeededRNG = class {
  static {
    __name(this, "SeededRNG");
  }
  state;
  constructor(seed) {
    this.state = seed % 2147483647;
    if (this.state <= 0) this.state += 2147483646;
  }
  nextFloat() {
    this.state = this.state * 16807 % 2147483647;
    return (this.state - 1) / 2147483646;
  }
  nextInt(max) {
    return Math.floor(this.nextFloat() * max);
  }
  intRange(min, max) {
    return min + this.nextInt(max - min + 1);
  }
};

// src/protocol/message-admission.ts
var WORKER_INBOUND_MESSAGE_TYPES = [
  "RECONNECT",
  "LEVEL_DATA",
  "LEVEL_READY",
  "ACTION",
  "READY",
  "RESYNC",
  "PING",
  "CHAT",
  "CREATE_ROOM",
  "JOIN_ROOM",
  "MATCH_START",
  "LEAVE"
];
var KNOWN_NON_INBOUND_MESSAGE_TYPES = [
  "HELLO",
  "SESSION",
  "ROOM_STATE",
  "PLAYER_JOINED",
  "PLAYER_LEFT",
  "LEVEL_PUBLISHER_CHANGED",
  "ACTION_ACCEPTED",
  "COMBAT_REQUEST",
  "EVENT_BATCH",
  "SNAPSHOT",
  "ACK",
  "MATCH_END",
  "ERROR"
];
var inboundTypes = new Set(WORKER_INBOUND_MESSAGE_TYPES);
var knownNonInboundTypes = new Set(KNOWN_NON_INBOUND_MESSAGE_TYPES);
function classifyWorkerMessageType(value) {
  if (typeof value !== "string" || value.length === 0) return "INVALID";
  if (inboundTypes.has(value)) return "INBOUND";
  if (knownNonInboundTypes.has(value)) return "UNSUPPORTED";
  return "UNKNOWN";
}
__name(classifyWorkerMessageType, "classifyWorkerMessageType");
function validateWorkerInboundEnvelope(value) {
  if (value === null || typeof value !== "object" || Array.isArray(value)) {
    return { ok: false, error: "INVALID_MESSAGE_ENVELOPE" };
  }
  const raw = value;
  const requestId = typeof raw.requestId === "string" && raw.requestId.length > 0 ? raw.requestId : void 0;
  if (typeof raw.protocolVersion !== "string" || typeof raw.messageType !== "string" || typeof raw.payloadJson !== "string" || raw.requestId !== void 0 && typeof raw.requestId !== "string" || raw.senderId !== void 0 && typeof raw.senderId !== "string" || raw.sequence !== void 0 && (typeof raw.sequence !== "number" || !Number.isSafeInteger(raw.sequence) || raw.sequence < 0)) {
    return { ok: false, error: "INVALID_MESSAGE_ENVELOPE", requestId };
  }
  if (raw.protocolVersion !== "1.0.0") {
    return { ok: false, error: "UNSUPPORTED_PROTOCOL_VERSION", requestId };
  }
  const classification = classifyWorkerMessageType(raw.messageType);
  if (classification === "INVALID") {
    return { ok: false, error: "INVALID_MESSAGE_ENVELOPE", requestId };
  }
  if (classification === "UNKNOWN") {
    return { ok: false, error: "UNKNOWN_MESSAGE_TYPE", requestId };
  }
  if (classification === "UNSUPPORTED") {
    return { ok: false, error: "UNSUPPORTED_MESSAGE_TYPE", requestId };
  }
  try {
    JSON.parse(raw.payloadJson);
  } catch (_) {
    return { ok: false, error: "MALFORMED_MESSAGE_PAYLOAD", requestId };
  }
  return { ok: true, message: raw, requestId };
}
__name(validateWorkerInboundEnvelope, "validateWorkerInboundEnvelope");

// src/validators/publisher-rebase.ts
function validActorId(value) {
  return typeof value === "number" && Number.isInteger(value) && value > 0 && value <= 2147483647;
}
__name(validActorId, "validActorId");
function nativeHeroActorIds(heroStateJson) {
  let state;
  try {
    state = JSON.parse(heroStateJson);
  } catch (_) {
    return null;
  }
  const combat = parseNativeBundleObject(state?.combatBundle);
  if (!combat || !validActorId(Number(combat.id)) || !Number.isInteger(state?.buffCount) || state.buffCount < 0 || state.buffCount > 256) return null;
  const ids = [Number(combat.id)];
  for (let i = 0; i < state.buffCount; i++) {
    const bundle = parseNativeBundleObject(state["buff_" + i]);
    const buff = bundle?.buff;
    if (!validActorId(Number(buff?.id))) return null;
    ids.push(Number(buff.id));
  }
  return new Set(ids).size === ids.length ? ids : null;
}
__name(nativeHeroActorIds, "nativeHeroActorIds");
function nativeHeroSnipersMarkReferences(heroStateJson) {
  let hero;
  try {
    hero = JSON.parse(heroStateJson);
  } catch (_) {
    return null;
  }
  if (!hero || !Number.isInteger(hero.buffCount) || hero.buffCount < 0 || hero.buffCount > 256) return null;
  const references = [];
  for (let i = 0; i < hero.buffCount; i++) {
    const root = parseNativeBundleObject(hero["buff_" + i]);
    const buff = root?.buff;
    if (String(buff?.__className || "") !== "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.SnipersMark") continue;
    const actorId = Number(buff.object);
    const serverEntityId = String(buff.server_entity_id || "");
    if (!Number.isSafeInteger(actorId) || actorId < 1 || actorId > 2147483647 || !/^[A-Za-z0-9._:-]{8,80}$/.test(serverEntityId) || references.some((row) => row.actorId === actorId || row.serverEntityId === serverEntityId)) return null;
    references.push({ actorId, serverEntityId });
  }
  return references;
}
__name(nativeHeroSnipersMarkReferences, "nativeHeroSnipersMarkReferences");
function isValidNativePublisherRebase(previousValue, nextValue, publisherId, trustedPublisherHeroStateJson, connectedHeroStates, emptyRemoteHeroCount = 0) {
  const previous = previousValue, next = nextValue;
  if (!previous || !next || typeof previous !== "object" || typeof next !== "object" || Array.isArray(previous) || Array.isArray(next) || !publisherId || typeof trustedPublisherHeroStateJson !== "string" || typeof next.heroStateJson !== "string" || !Array.isArray(next.nativeRemoteHeroActorIds) || next.nativeRemoteHeroActorIds.length > 1024 || !Array.isArray(previous.mobs) || !Array.isArray(next.mobs) || !Array.isArray(connectedHeroStates) || connectedHeroStates.length < 1 || connectedHeroStates.length > 16 || !Number.isInteger(emptyRemoteHeroCount) || emptyRemoteHeroCount < 0 || emptyRemoteHeroCount > 15 || connectedHeroStates.length + emptyRemoteHeroCount > 16) return false;
  let trustedHero, submittedHero;
  try {
    trustedHero = JSON.parse(String(trustedPublisherHeroStateJson));
    submittedHero = JSON.parse(next.heroStateJson);
  } catch (_) {
    return false;
  }
  if (!sameNativeItemValue(trustedHero, submittedHero)) return false;
  const stripLocalFields = /* @__PURE__ */ __name((value) => {
    const copy = { ...value };
    delete copy.heroStateJson;
    delete copy.nativeRemoteHeroActorIds;
    delete copy.publisherRebase;
    delete copy.publisherRebaseTerm;
    for (const key of [
      "nativeWorldTick",
      "nativeActorClock",
      "nativeWorldActorId",
      "nativeWorldActorClass",
      "nativeWorldActorKind",
      "nativeWorldActorEntityId",
      "nativeMobActorId",
      "nativeMobEntityId"
    ]) delete copy[key];
    return copy;
  }, "stripLocalFields");
  if (!sameNativeItemValue(stripLocalFields(previous), stripLocalFields(next))) return false;
  const oldMobs = /* @__PURE__ */ new Map();
  const mobActorIds = /* @__PURE__ */ new Set();
  for (const mob of previous.mobs) {
    const entityId = String(mob?.entityId || "");
    const actorId = Number(mob?.mobId);
    if (entityId.length < 8 || entityId.length > 80 || !validActorId(actorId) || oldMobs.has(entityId) || mobActorIds.has(actorId)) return false;
    oldMobs.set(entityId, mob);
    mobActorIds.add(actorId);
  }
  const nextActorIds = /* @__PURE__ */ new Set();
  for (const mob of next.mobs) {
    const entityId = String(mob?.entityId || "");
    const actorId = Number(mob?.mobId);
    const old = oldMobs.get(entityId);
    if (!old || !validActorId(actorId) || nextActorIds.has(actorId) || actorId !== Number(old.mobId) || String(mob?.serializedBundle || "") !== String(old.serializedBundle || "") || !sameNativeItemValue(mob?.buffs, old?.buffs)) return false;
    nextActorIds.add(actorId);
  }
  if (nextActorIds.size !== mobActorIds.size) return false;
  const mobEntityByActorId = /* @__PURE__ */ new Map();
  for (const [entityId, mob] of oldMobs) {
    mobEntityByActorId.set(Number(mob.mobId), entityId);
  }
  const expectedRemoteActorIds = [];
  const allHeroActorIds = /* @__PURE__ */ new Set();
  const localHeroActorIds = /* @__PURE__ */ new Set();
  let foundPublisher = false;
  for (const row of connectedHeroStates) {
    if (!row || typeof row.playerId !== "string" || typeof row.heroStateJson !== "string") return false;
    const actorIds = nativeHeroActorIds(row.heroStateJson);
    const lifeLinkIds = nativeHeroBuffLifeLinkMobActorIds(row.heroStateJson);
    const sniperMarks = nativeHeroSnipersMarkReferences(row.heroStateJson);
    if (!actorIds || !lifeLinkIds || !sniperMarks) return false;
    if (row.playerId === publisherId) foundPublisher = true;
    for (const actorId of actorIds) {
      if (allHeroActorIds.has(actorId) || mobActorIds.has(actorId)) return false;
      allHeroActorIds.add(actorId);
      if (row.playerId === publisherId) localHeroActorIds.add(actorId);
      else expectedRemoteActorIds.push(actorId);
    }
    if (row.playerId !== publisherId && (lifeLinkIds.length > 0 || sniperMarks.length > 0)) return false;
    for (const actorId of lifeLinkIds) {
      if (!mobActorIds.has(actorId)) return false;
    }
    for (const mark of sniperMarks) {
      if (mobEntityByActorId.get(mark.actorId) !== mark.serverEntityId) return false;
    }
  }
  if (!foundPublisher) return false;
  const submittedRemoteSet = /* @__PURE__ */ new Set();
  for (const value of next.nativeRemoteHeroActorIds) {
    const actorId = Number(value);
    if (!validActorId(actorId) || submittedRemoteSet.has(actorId) || mobActorIds.has(actorId) || localHeroActorIds.has(actorId)) return false;
    submittedRemoteSet.add(actorId);
  }
  const expectedRemoteSet = new Set(expectedRemoteActorIds);
  return expectedRemoteSet.size === expectedRemoteActorIds.length && submittedRemoteSet.size === expectedRemoteSet.size + emptyRemoteHeroCount && Array.from(expectedRemoteSet).every((actorId) => submittedRemoteSet.has(actorId));
}
__name(isValidNativePublisherRebase, "isValidNativePublisherRebase");

// src/match-room/snapshot-size.ts
var ANDROID_MAX_WEBSOCKET_MESSAGE_BYTES = 16 * 1024 * 1024;
var MAX_SERVER_SNAPSHOT_BYTES = ANDROID_MAX_WEBSOCKET_MESSAGE_BYTES - 512 * 1024;
function getUtf8ByteLength(value, stopAfterBytes = Number.POSITIVE_INFINITY) {
  let bytes = 0;
  for (let index = 0; index < value.length; index++) {
    const code = value.charCodeAt(index);
    if (code <= 127) {
      bytes += 1;
    } else if (code <= 2047) {
      bytes += 2;
    } else if (code >= 55296 && code <= 56319 && index + 1 < value.length && value.charCodeAt(index + 1) >= 56320 && value.charCodeAt(index + 1) <= 57343) {
      bytes += 4;
      index++;
    } else {
      bytes += 3;
    }
    if (bytes > stopAfterBytes) return bytes;
  }
  return bytes;
}
__name(getUtf8ByteLength, "getUtf8ByteLength");
function getQuotedJsonStringByteLength(value, stopAfterBytes) {
  let bytes = 2;
  for (let index = 0; index < value.length; index++) {
    const code = value.charCodeAt(index);
    if (code === 34 || code === 92) {
      bytes += 2;
    } else if (code <= 31) {
      bytes += code === 8 || code === 9 || code === 10 || code === 12 || code === 13 ? 2 : 6;
    } else if (code <= 127) {
      bytes += 1;
    } else if (code <= 2047) {
      bytes += 2;
    } else if (code >= 55296 && code <= 56319 && index + 1 < value.length && value.charCodeAt(index + 1) >= 56320 && value.charCodeAt(index + 1) <= 57343) {
      bytes += 4;
      index++;
    } else if (code >= 55296 && code <= 57343) {
      bytes += 6;
    } else {
      bytes += 3;
    }
    if (bytes > stopAfterBytes) return bytes;
  }
  return bytes;
}
__name(getQuotedJsonStringByteLength, "getQuotedJsonStringByteLength");
function getJsonUtf8ByteLength(value, stopAfterBytes = Number.POSITIVE_INFINITY) {
  const add = /* @__PURE__ */ __name((total, next) => {
    const combined = total + next;
    return combined > stopAfterBytes ? stopAfterBytes + 1 : combined;
  }, "add");
  const visit = /* @__PURE__ */ __name((current, remaining) => {
    if (current === null) return 4;
    if (typeof current === "string") return getQuotedJsonStringByteLength(current, remaining);
    if (typeof current === "boolean") return current ? 4 : 5;
    if (typeof current === "number") {
      const encoded = JSON.stringify(current);
      return encoded === void 0 ? 4 : encoded.length;
    }
    if (typeof current === "bigint") throw new TypeError("Do not know how to serialize a BigInt");
    if (typeof current === "undefined" || typeof current === "function" || typeof current === "symbol") {
      return 0;
    }
    if (Array.isArray(current)) {
      let bytes = 2;
      for (let index = 0; index < current.length; index++) {
        if (index > 0) bytes = add(bytes, 1);
        const item = current[index];
        const itemBytes = item === void 0 || typeof item === "function" || typeof item === "symbol" ? 4 : visit(item, stopAfterBytes - bytes);
        bytes = add(bytes, itemBytes);
        if (bytes > stopAfterBytes) return bytes;
      }
      return bytes;
    }
    if (typeof current === "object") {
      const record = current;
      let bytes = 2;
      let emitted = 0;
      for (const key of Object.keys(record)) {
        const item = record[key];
        if (item === void 0 || typeof item === "function" || typeof item === "symbol") continue;
        if (emitted > 0) bytes = add(bytes, 1);
        bytes = add(bytes, getQuotedJsonStringByteLength(key, stopAfterBytes - bytes));
        bytes = add(bytes, 1);
        bytes = add(bytes, visit(item, stopAfterBytes - bytes));
        emitted++;
        if (bytes > stopAfterBytes) return bytes;
      }
      return bytes;
    }
    return 0;
  }, "visit");
  return visit(value, stopAfterBytes);
}
__name(getJsonUtf8ByteLength, "getJsonUtf8ByteLength");
function serializeJsonWithinBudget(value, maxBytes) {
  if (getJsonUtf8ByteLength(value, maxBytes) > maxBytes) throw new Error("SNAPSHOT_TOO_LARGE");
  const serialized = JSON.stringify(value);
  if (serialized === void 0) throw new TypeError("Snapshot data is not JSON-serializable");
  return serialized;
}
__name(serializeJsonWithinBudget, "serializeJsonWithinBudget");
function serializeSnapshotWithinBudget(message) {
  return serializeJsonWithinBudget(message, MAX_SERVER_SNAPSHOT_BYTES);
}
__name(serializeSnapshotWithinBudget, "serializeSnapshotWithinBudget");

// src/match-room/base.ts
var MAX_REPLAY_WINDOW_EVENTS = 200;
var MAX_RETAINED_LIFELINK_DAMAGE_EVENTS_PER_PLAYER = 513;
var MatchRoomBase = class {
  static {
    __name(this, "MatchRoomBase");
  }
  state;
  sql;
  currentSequence = 0;
  matchSeed = 123456789;
  currentDepth = 1;
  worldTime = 0;
  gameMode = "COOP_DUNGEON";
  gameStatus = "LOBBY";
  /**
   * Persist the room cursor/status and bound replay history without discarding evidence
   * still required by the native LifeLink validation path.
   *
   * Replay keeps the newest 200 events. In addition, each sender retains the most recent
   * 513 CHAR_DAMAGED rows since their newest HERO_BUFF_TICKED row (513 intentionally
   * preserves the validator's over-512 fail-closed signal), plus their latest buff/damage
   * boundary rows. These proof rows are not replay retention; they are validation state.
   */
  persistEventLogState() {
    this.sql.exec(
      "INSERT INTO room_meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
      "currentSequence",
      String(this.currentSequence)
    );
    this.sql.exec(
      "INSERT INTO room_meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
      "gameStatus",
      this.gameStatus
    );
    this.sql.exec(`
      WITH ranked_lifelink_damage AS (
        SELECT e.sequence,
          ROW_NUMBER() OVER (PARTITION BY e.sender_id ORDER BY e.sequence DESC) AS evidence_rank
        FROM events e
        WHERE e.event_type = 'CHAR_DAMAGED'
          AND e.sequence > COALESCE((
            SELECT MAX(h.sequence) FROM events h
            WHERE h.sender_id = e.sender_id AND h.event_type = 'HERO_BUFF_TICKED'
          ), 0)
      ),
      protected_events AS (
        SELECT sequence FROM ranked_lifelink_damage WHERE evidence_rank <= ?
        UNION
        SELECT MAX(sequence) FROM events WHERE event_type = 'HERO_BUFF_TICKED' GROUP BY sender_id
        UNION
        SELECT MAX(sequence) FROM events WHERE event_type = 'PLAYER_DAMAGED' GROUP BY sender_id
      )
      DELETE FROM events
      WHERE sequence NOT IN (SELECT sequence FROM events ORDER BY sequence DESC LIMIT ?)
        AND sequence NOT IN (SELECT sequence FROM protected_events)
    `, MAX_RETAINED_LIFELINK_DAMAGE_EVENTS_PER_PLAYER, MAX_REPLAY_WINDOW_EVENTS);
  }
  /**
   * Returns only the bounded client replay window. Older protected LifeLink evidence remains
   * in SQLite for server-side validation, but is not replay history and must not inflate SNAPSHOT.
   */
  replayWindowEvents() {
    const newestFirst = this.sql.exec(
      "SELECT sequence, sender_id, event_type, payload FROM events ORDER BY sequence DESC LIMIT ?",
      MAX_REPLAY_WINDOW_EVENTS
    ).toArray();
    return newestFirst.reverse();
  }
  constructor(state) {
    this.state = state;
    this.sql = state.storage.sql;
  }
  /** Lifecycle extension point invoked only after publisher rebase commits durably. */
  onPublisherRecoveryCommitted() {
  }
  /** Extension hook invoked after a match-end event has committed. */
  onMatchEndCommitted() {
  }
  /** Extension hook invoked after a Co-op publisher authority change commits. */
  onPublisherAuthorityChangedCommitted(_reason) {
  }
  /** Extension hook invoked after a Co-op participant life state commits. */
  onCoopLifeStateChangedCommitted(_reason) {
  }
  /** Queue room lifecycle notices through the active action transaction when one exists. */
  sendRoomSocketMessage(socket, message) {
    socket.send(message);
  }
  isRoomLifecycleEnabled() {
    const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomLifecycleVersion").toArray()[0];
    return String(row?.value || "") === "1";
  }
  isRoomMember(playerId) {
    if (!playerId) return false;
    return this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomMember:" + playerId).toArray().length === 1;
  }
  async webSocketClose(ws, code, reason, wasClean) {
    const session = ws.deserializeAttachment();
    if (session) {
      if (session.sessionToken) {
        if (this.isRoomLifecycleEnabled()) {
          this.sql.exec(
            "UPDATE players SET connected = 0, ready = 0 WHERE player_id = ? AND session_token = ?",
            session.playerId,
            session.sessionToken
          );
        } else {
          this.sql.exec(
            "UPDATE players SET connected = 0 WHERE player_id = ? AND session_token = ?",
            session.playerId,
            session.sessionToken
          );
        }
      } else if (this.isRoomLifecycleEnabled()) {
        this.sql.exec("UPDATE players SET connected = 0, ready = 0 WHERE player_id = ?", session.playerId);
      } else {
        this.sql.exec("UPDATE players SET connected = 0 WHERE player_id = ?", session.playerId);
      }
      if (!this.isRoomLifecycleEnabled()) {
        this.broadcast({
          protocolVersion: "1.0.0",
          messageType: "PLAYER_LEFT",
          senderId: session.playerId,
          payloadJson: JSON.stringify({ playerId: session.playerId, code, reason })
        });
      }
    }
  }
  connectedPlayerIds() {
    const connected = /* @__PURE__ */ new Set();
    const lifecycleEnabled = this.isRoomLifecycleEnabled();
    for (const ws of this.state.getWebSockets()) {
      try {
        const session = ws.deserializeAttachment();
        if (!session?.playerId || !session.sessionToken) continue;
        const current = this.sql.exec(
          "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
          session.playerId
        ).toArray()[0];
        if (!current || String(current.session_token || "") !== String(session.sessionToken)) continue;
        if (lifecycleEnabled && !this.isRoomMember(String(session.playerId))) continue;
        connected.add(String(session.playerId));
      } catch (_) {
      }
    }
    return connected;
  }
  currentLevelPublisherTerm() {
    const row = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "levelPublisherTerm"
    ).toArray()[0];
    if (row === void 0) return 0;
    const term = Number(row.value);
    return Number.isSafeInteger(term) && term >= 0 ? term : -1;
  }
  isLevelPublisherReady() {
    const owner = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
    ).toArray()[0];
    if (!owner || typeof owner.value !== "string" || !owner.value) return false;
    if ((this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") && this.isRoomLifecycleEnabled()) {
      const publisher = this.sql.exec(
        "SELECT state,connected FROM players WHERE player_id = ?",
        String(owner.value)
      ).toArray()[0];
      if (!publisher || String(publisher.state) !== "ALIVE" || Number(publisher.connected) !== 1 || !this.isRoomMember(String(owner.value))) return false;
    }
    const term = this.currentLevelPublisherTerm();
    const ready = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "levelPublisherReadyTerm"
    ).toArray()[0];
    return term >= 0 && ready !== void 0 && Number(ready.value) === term;
  }
  levelPublisherStateMessage(reason) {
    const publisherRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
    ).toArray()[0];
    const termRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "levelPublisherTerm"
    ).toArray()[0];
    const termValue = Number(termRow?.value);
    const term = Number.isSafeInteger(termValue) && termValue >= 0 ? termValue : 0;
    return {
      protocolVersion: "1.0.0",
      messageType: "LEVEL_PUBLISHER_CHANGED",
      sequence: this.currentSequence,
      senderId: "SERVER",
      payloadJson: JSON.stringify({
        publisherId: publisherRow && typeof publisherRow.value === "string" ? String(publisherRow.value) : null,
        term,
        reason
      })
    };
  }
  broadcast(msg, excludeWs) {
    const str = JSON.stringify(msg);
    for (const ws of this.state.getWebSockets()) {
      if (ws !== excludeWs) {
        try {
          ws.send(str);
        } catch (_) {
        }
      }
    }
  }
};

// src/match-room/mode-rules.ts
var MATCH_MODE_RULES = {
  COOP_DUNGEON: {
    minPlayers: 2,
    maxPlayers: 4,
    playerTargetPolicy: "DISABLED",
    teamPolicy: "COOPERATIVE",
    friendlyFireAllowed: false,
    reviveAllowed: true,
    autoRespawnAllowed: false,
    sharedMap: true,
    deathBehavior: "REVIVE_OR_GAMEOVER"
  },
  PVP_ARENA: {
    minPlayers: 2,
    maxPlayers: 4,
    playerTargetPolicy: "FREE_FOR_ALL",
    teamPolicy: "FREE_FOR_ALL",
    friendlyFireAllowed: true,
    reviveAllowed: false,
    autoRespawnAllowed: false,
    sharedMap: false,
    deathBehavior: "SPECTATOR"
  },
  DEATHMATCH: {
    minPlayers: 2,
    maxPlayers: 6,
    playerTargetPolicy: "FREE_FOR_ALL",
    teamPolicy: "FREE_FOR_ALL",
    friendlyFireAllowed: true,
    reviveAllowed: false,
    autoRespawnAllowed: true,
    sharedMap: false,
    deathBehavior: "AUTO_RESPAWN"
  },
  SURVIVAL: {
    minPlayers: 2,
    maxPlayers: 4,
    playerTargetPolicy: "DISABLED",
    teamPolicy: "NONE",
    friendlyFireAllowed: false,
    reviveAllowed: false,
    autoRespawnAllowed: false,
    sharedMap: true,
    deathBehavior: "SPECTATOR"
  }
};
function isMatchGameMode(mode) {
  return typeof mode === "string" && Object.prototype.hasOwnProperty.call(MATCH_MODE_RULES, mode);
}
__name(isMatchGameMode, "isMatchGameMode");
function isPlayableMatchGameMode(mode) {
  return isMatchGameMode(mode);
}
__name(isPlayableMatchGameMode, "isPlayableMatchGameMode");
function getMatchModeRules(mode) {
  return isMatchGameMode(mode) ? MATCH_MODE_RULES[mode] : null;
}
__name(getMatchModeRules, "getMatchModeRules");
function canPlayerTargetPlayer(input) {
  const rules = getMatchModeRules(input.gameMode);
  if (!rules || rules.playerTargetPolicy !== "FREE_FOR_ALL") return false;
  if (typeof input.attackerId !== "string" || input.attackerId.length === 0 || typeof input.targetPlayerId !== "string" || input.targetPlayerId.length === 0 || input.attackerId === input.targetPlayerId) return false;
  return input.attackerState === "ALIVE" && input.targetState === "ALIVE" && typeof input.attackerHp === "number" && Number.isSafeInteger(input.attackerHp) && input.attackerHp > 0 && typeof input.targetHp === "number" && Number.isSafeInteger(input.targetHp) && input.targetHp > 0 && input.attackerIsRoomMember === true && input.targetIsRoomMember === true;
}
__name(canPlayerTargetPlayer, "canPlayerTargetPlayer");

// src/match-room/persistence.ts
var MatchRoomPersistence = class extends MatchRoomBase {
  static {
    __name(this, "MatchRoomPersistence");
  }
  migrateProcessedActions() {
    const names = new Set(this.sql.exec("PRAGMA table_info(processed_actions)").toArray().map((column) => String(column.name)));
    const requiredColumns = [
      ["request_fingerprint", "TEXT"],
      ["authority_id", "TEXT"],
      ["completion_fingerprint", "TEXT"]
    ];
    for (const [name, type] of requiredColumns) {
      if (!names.has(name)) this.sql.exec("ALTER TABLE processed_actions ADD COLUMN " + name + " " + type);
    }
  }
  migrateClaimedItemInstances() {
    const columns = this.sql.exec("PRAGMA table_info(claimed_item_instances)").toArray();
    if (isNativeLootClaimSchemaCurrent(columns)) return;
    const hasBranch = columns.some((column) => String(column.name) === "branch");
    this.sql.exec("ALTER TABLE claimed_item_instances RENAME TO claimed_item_instances_legacy");
    this.sql.exec("CREATE TABLE claimed_item_instances (depth INTEGER NOT NULL, branch INTEGER NOT NULL DEFAULT 0, heap_id TEXT NOT NULL, item_id TEXT NOT NULL, claimed_by TEXT NOT NULL, request_id TEXT NOT NULL, created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP, PRIMARY KEY (depth, branch, heap_id, item_id))");
    const branchExpression = hasBranch ? "branch" : "0";
    this.sql.exec("INSERT OR IGNORE INTO claimed_item_instances (depth,branch,heap_id,item_id,claimed_by,request_id,created_at) SELECT depth," + branchExpression + ",heap_id,item_id,claimed_by,request_id,created_at FROM claimed_item_instances_legacy");
    this.sql.exec("DROP TABLE claimed_item_instances_legacy");
  }
  /** Versioned storage migrations; each step and its checkpoint are one SQLite transaction. */
  migrateSchema() {
    const readVersion = /* @__PURE__ */ __name(() => {
      const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "schemaVersion").toArray()[0];
      if (!row) return 0;
      const version = Number(row.value);
      if (!Number.isSafeInteger(version) || version < 0) throw new Error("ROOM_SCHEMA_VERSION_INVALID");
      return version;
    }, "readVersion");
    const migrations = [
      { version: 1, apply: /* @__PURE__ */ __name(() => this.migrateProcessedActions(), "apply") },
      { version: 2, apply: /* @__PURE__ */ __name(() => this.migrateClaimedItemInstances(), "apply") }
    ];
    const latestVersion = migrations[migrations.length - 1].version;
    const initialVersion = readVersion();
    if (initialVersion > latestVersion) throw new Error("ROOM_SCHEMA_VERSION_UNSUPPORTED");
    for (const migration of migrations) {
      if (migration.version <= readVersion()) continue;
      this.state.storage.transactionSync(() => {
        const currentVersion = readVersion();
        if (currentVersion >= migration.version) return;
        if (currentVersion !== migration.version - 1) throw new Error("ROOM_SCHEMA_MIGRATION_GAP");
        migration.apply();
        this.sql.exec(
          "INSERT INTO room_meta (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value",
          "schemaVersion",
          String(migration.version)
        );
      });
    }
  }
  initDatabase() {
    this.sql.exec(`
      CREATE TABLE IF NOT EXISTS room_meta (
        key TEXT PRIMARY KEY,
        value TEXT
      );
      CREATE TABLE IF NOT EXISTS players (
        player_id TEXT PRIMARY KEY,
        session_token TEXT,
        class_name TEXT DEFAULT 'WARRIOR',
        pos INTEGER DEFAULT 0,
        hp INTEGER DEFAULT 20,
        ht INTEGER DEFAULT 20,
        str INTEGER DEFAULT 10,
        weapon_dmg_max INTEGER DEFAULT 8,
        armor_val INTEGER DEFAULT 2,
        kills INTEGER DEFAULT 0,
        deaths INTEGER DEFAULT 0,
        score INTEGER DEFAULT 0,
        next_act_at REAL DEFAULT 0.0,
        ready INTEGER DEFAULT 0,
        state TEXT DEFAULT 'ALIVE',
        connected INTEGER DEFAULT 1
      );
      CREATE TABLE IF NOT EXISTS levels (
        depth INTEGER PRIMARY KEY,
        width INTEGER DEFAULT 32,
        height INTEGER DEFAULT 32,
        entrance_pos INTEGER,
        exit_pos INTEGER,
        seed INTEGER
      );
      CREATE TABLE IF NOT EXISTS level_tiles (
        depth INTEGER,
        pos INTEGER,
        terrain TEXT,
        passable INTEGER DEFAULT 1,
        solid INTEGER DEFAULT 0,
        pit INTEGER DEFAULT 0,
        los_blocking INTEGER DEFAULT 0,
        PRIMARY KEY (depth, pos)
      );
      CREATE TABLE IF NOT EXISTS mobs (
        mob_id INTEGER PRIMARY KEY,
        depth INTEGER DEFAULT 1,
        name TEXT,
        pos INTEGER DEFAULT 0,
        hp INTEGER DEFAULT 10,
        ht INTEGER DEFAULT 10,
        str INTEGER DEFAULT 8,
        dmg_max INTEGER DEFAULT 6,
        next_act_at REAL DEFAULT 0.0,
        state TEXT DEFAULT 'HUNTING'
      );
      CREATE TABLE IF NOT EXISTS claimed_item_instances (
        depth INTEGER NOT NULL,
        branch INTEGER NOT NULL DEFAULT 0,
        heap_id TEXT NOT NULL,
        item_id TEXT NOT NULL,
        claimed_by TEXT NOT NULL,
        request_id TEXT NOT NULL,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
        PRIMARY KEY (depth, branch, heap_id, item_id)
      );
      CREATE TABLE IF NOT EXISTS claimed_chest_instances (
        depth INTEGER NOT NULL,
        heap_id TEXT NOT NULL,
        claimed_by TEXT NOT NULL,
        request_id TEXT NOT NULL,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
        PRIMARY KEY (depth, heap_id)
      );
      CREATE TABLE IF NOT EXISTS level_transitions (
        transition_id TEXT PRIMARY KEY,
        depth INTEGER,
        pos INTEGER,
        type TEXT,
        target_depth INTEGER
      );
      CREATE TABLE IF NOT EXISTS processed_actions (
        request_id TEXT PRIMARY KEY,
        player_id TEXT,
        sequence INTEGER,
        result_json TEXT,
        request_fingerprint TEXT,
        authority_id TEXT,
        completion_fingerprint TEXT,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
      );
      CREATE TABLE IF NOT EXISTS native_mob_reward_claims (
        reward_id TEXT PRIMARY KEY,
        player_id TEXT NOT NULL,
        request_id TEXT NOT NULL,
        depth INTEGER NOT NULL,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
      );
      CREATE TABLE IF NOT EXISTS events (
        sequence INTEGER PRIMARY KEY,
        sender_id TEXT,
        event_type TEXT,
        payload TEXT,
        created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
      );
    `);
    this.migrateSchema();
    const storedRoomData = this.sql.exec(`SELECT
      (SELECT COUNT(*) FROM players) AS players_count,
      (SELECT COUNT(*) FROM events) AS events_count,
      (SELECT COUNT(*) FROM levels) AS levels_count,
      (SELECT COUNT(*) FROM processed_actions) AS processed_count,
      (SELECT COUNT(*) FROM room_meta WHERE key LIKE 'levelSnapshot:%') AS snapshots_count,
      (SELECT COUNT(*) FROM room_meta WHERE key = 'levelPublisher') AS publisher_count,
      (SELECT COUNT(*) FROM room_meta WHERE key NOT IN ('gameMode','seed','depth','schemaVersion') AND NOT (key = 'currentSequence' AND value = '0') AND NOT (key = 'gameStatus' AND value = 'LOBBY')) AS other_meta_count,
      (SELECT COUNT(*) FROM level_tiles) AS tiles_count,
      (SELECT COUNT(*) FROM level_transitions) AS transitions_count,
      (SELECT COUNT(*) FROM mobs) AS mobs_count,
      (SELECT COUNT(*) FROM claimed_item_instances) AS item_claims_count,
      (SELECT COUNT(*) FROM claimed_chest_instances) AS chest_claims_count,
      (SELECT COUNT(*) FROM native_mob_reward_claims) AS reward_claims_count
    `).toArray()[0];
    const hasDurableRoomData = [
      storedRoomData?.players_count,
      storedRoomData?.events_count,
      storedRoomData?.levels_count,
      storedRoomData?.processed_count,
      storedRoomData?.snapshots_count,
      storedRoomData?.publisher_count,
      storedRoomData?.other_meta_count,
      storedRoomData?.tiles_count,
      storedRoomData?.transitions_count,
      storedRoomData?.mobs_count,
      storedRoomData?.item_claims_count,
      storedRoomData?.chest_claims_count,
      storedRoomData?.reward_claims_count
    ].some((value) => Number(value || 0) > 0);
    const timeRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'worldTime'`).toArray();
    if (timeRow.length > 0) {
      this.worldTime = Number(timeRow[0].value);
      if (!Number.isFinite(this.worldTime) || this.worldTime < 0) {
        throw new Error("ROOM_RECOVERY_INVALID_WORLD_TIME");
      }
    }
    const seqRow = this.sql.exec(`SELECT MAX(sequence) as max_seq FROM events`).toArray();
    const eventSequence = seqRow.length > 0 && seqRow[0].max_seq !== null ? Number(seqRow[0].max_seq) : 0;
    if (!Number.isSafeInteger(eventSequence) || eventSequence < 0) {
      throw new Error("ROOM_RECOVERY_INVALID_EVENT_SEQUENCE");
    }
    const storedSequenceRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "currentSequence"
    ).toArray()[0];
    let storedSequence = 0;
    if (storedSequenceRow) {
      storedSequence = Number(storedSequenceRow.value);
      if (!Number.isSafeInteger(storedSequence) || storedSequence < 0) {
        throw new Error("ROOM_RECOVERY_INVALID_SEQUENCE_CHECKPOINT");
      }
    }
    this.currentSequence = Math.max(eventSequence, storedSequence);
    const modeRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'gameMode'`).toArray();
    if (modeRow.length > 0) {
      const persistedMode = String(modeRow[0].value);
      if (!isMatchGameMode(persistedMode)) {
        throw new Error("ROOM_RECOVERY_INVALID_GAME_MODE");
      }
      this.gameMode = persistedMode;
    } else {
      if (hasDurableRoomData) throw new Error("ROOM_RECOVERY_MISSING_GAME_MODE");
      this.sql.exec(`INSERT INTO room_meta (key, value) VALUES ('gameMode', 'COOP_DUNGEON')`);
    }
    const metaRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'seed'`).toArray();
    if (metaRow.length > 0) {
      this.matchSeed = Number(metaRow[0].value);
      if (!Number.isSafeInteger(this.matchSeed) || this.matchSeed < 0) {
        throw new Error("ROOM_RECOVERY_INVALID_SEED");
      }
    } else {
      if (hasDurableRoomData) throw new Error("ROOM_RECOVERY_MISSING_SEED");
      this.matchSeed = Math.floor(Math.random() * 1e9);
      this.sql.exec(`INSERT INTO room_meta (key, value) VALUES ('seed', ?)`, this.matchSeed.toString());
    }
    const depthRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'depth'`).toArray();
    if (depthRow.length > 0) {
      this.currentDepth = Number(depthRow[0].value);
      if (!Number.isSafeInteger(this.currentDepth) || this.currentDepth < 1 || this.currentDepth > 100) {
        throw new Error("ROOM_RECOVERY_INVALID_DEPTH");
      }
    } else {
      if (hasDurableRoomData) throw new Error("ROOM_RECOVERY_MISSING_DEPTH");
      this.currentDepth = 1;
      this.sql.exec(`INSERT INTO room_meta (key, value) VALUES ('depth', '1')`);
    }
    const gameStatusRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "gameStatus"
    ).toArray()[0];
    if (gameStatusRow) {
      const persistedStatus = String(gameStatusRow.value);
      if (!["LOBBY", "PLAYING", "ENDED"].includes(persistedStatus)) {
        throw new Error("ROOM_RECOVERY_INVALID_GAME_STATUS");
      }
      this.gameStatus = persistedStatus;
    } else {
      const legacyMatchEnd = this.sql.exec(
        "SELECT sequence FROM events WHERE event_type = ? ORDER BY sequence DESC LIMIT 1",
        "MATCH_END"
      ).toArray()[0];
      const legacySnapshotRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        `levelSnapshot:${this.currentDepth}`
      ).toArray()[0];
      let legacySnapshot = null;
      try {
        legacySnapshot = legacySnapshotRow && typeof legacySnapshotRow.value === "string" ? JSON.parse(String(legacySnapshotRow.value)) : null;
      } catch (_) {
      }
      const legacyRunWasStarted = hasCompleteNativeLevelSnapshot(legacySnapshot) && Number(legacySnapshot.depth) === this.currentDepth && Number(legacySnapshot.branch) === 0;
      this.gameStatus = legacyMatchEnd ? "ENDED" : legacyRunWasStarted ? "PLAYING" : "LOBBY";
    }
    this.ensureLevelGenerated(this.currentDepth);
    this.persistEventLogState();
  }
  ensureLevelGenerated(depth) {
    const existingLevel = this.sql.exec(`SELECT depth FROM levels WHERE depth = ?`, depth).toArray();
    if (existingLevel.length === 0) {
      const recoveryRows = this.sql.exec(`SELECT
        (SELECT COUNT(*) FROM players) AS players_count,
        (SELECT COUNT(*) FROM events) AS events_count,
        (SELECT COUNT(*) FROM processed_actions) AS processed_count,
        (SELECT COUNT(*) FROM room_meta WHERE key LIKE 'levelSnapshot:%') AS snapshots_count,
        (SELECT COUNT(*) FROM room_meta WHERE key = 'levelPublisher') AS publisher_count,
        (SELECT COUNT(*) FROM room_meta WHERE key NOT IN ('gameMode','seed','depth','schemaVersion') AND NOT (key = 'currentSequence' AND value = '0') AND NOT (key = 'gameStatus' AND value = 'LOBBY')) AS other_meta_count,
        (SELECT COUNT(*) FROM level_tiles WHERE depth = ?) AS tiles_count,
        (SELECT COUNT(*) FROM level_transitions WHERE depth = ?) AS transitions_count,
        (SELECT COUNT(*) FROM mobs WHERE depth = ?) AS mobs_count,
        (SELECT COUNT(*) FROM claimed_item_instances WHERE depth = ?) AS item_claims_count,
        (SELECT COUNT(*) FROM claimed_chest_instances WHERE depth = ?) AS chest_claims_count,
        (SELECT COUNT(*) FROM native_mob_reward_claims WHERE depth = ?) AS reward_claims_count
      `, depth, depth, depth, depth, depth, depth).toArray()[0];
      const hasOrphanedDurableState = [
        recoveryRows?.players_count,
        recoveryRows?.events_count,
        recoveryRows?.processed_count,
        recoveryRows?.snapshots_count,
        recoveryRows?.publisher_count,
        recoveryRows?.other_meta_count,
        recoveryRows?.tiles_count,
        recoveryRows?.transitions_count,
        recoveryRows?.mobs_count,
        recoveryRows?.item_claims_count,
        recoveryRows?.chest_claims_count,
        recoveryRows?.reward_claims_count
      ].some((value) => Number(value || 0) > 0);
      if (hasOrphanedDurableState) {
        throw new Error("ROOM_RECOVERY_INCOMPLETE: persisted room data exists but the current level row is missing");
      }
      const levelSeed = this.matchSeed + depth * 10007;
      const width = 32;
      const height = 32;
      const entrancePos = 100;
      const exitPos = 920;
      this.sql.exec(
        `INSERT INTO levels (depth, width, height, entrance_pos, exit_pos, seed) VALUES (?, ?, ?, ?, ?, ?)`,
        depth,
        width,
        height,
        entrancePos,
        exitPos,
        levelSeed
      );
      for (let y = 0; y < height; y++) {
        for (let x = 0; x < width; x++) {
          const pos = y * width + x;
          const isBorder = x === 0 || y === 0 || x === width - 1 || y === height - 1;
          const isWall = isBorder;
          const terrain = isWall ? "WALL" : "EMPTY";
          const passable = isWall ? 0 : 1;
          const solid = isWall ? 1 : 0;
          const losBlocking = isWall ? 1 : 0;
          this.sql.exec(
            `INSERT INTO level_tiles (depth, pos, terrain, passable, solid, pit, los_blocking) VALUES (?, ?, ?, ?, ?, 0, ?)`,
            depth,
            pos,
            terrain,
            passable,
            solid,
            losBlocking
          );
        }
      }
      this.sql.exec(
        `INSERT INTO level_transitions (transition_id, depth, pos, type, target_depth) VALUES (?, ?, ?, 'ENTRANCE', ?)`,
        `trans_up_${depth}`,
        depth,
        entrancePos,
        depth > 1 ? depth - 1 : 1
      );
      this.sql.exec(
        `INSERT INTO level_transitions (transition_id, depth, pos, type, target_depth) VALUES (?, ?, ?, 'EXIT', ?)`,
        `trans_down_${depth}`,
        depth,
        exitPos,
        depth + 1
      );
      const mobNames = depth === 1 ? ["Rat", "Gnoll"] : ["Skeleton", "Thief"];
      this.sql.exec(
        `INSERT INTO mobs (depth, name, pos, hp, ht, str, dmg_max, next_act_at) VALUES (?, ?, 105, 12, 12, 10, 6, 0.0)`,
        depth,
        mobNames[0]
      );
      this.sql.exec(
        `INSERT INTO mobs (depth, name, pos, hp, ht, str, dmg_max, next_act_at) VALUES (?, ?, 200, 18, 18, 12, 8, 0.0)`,
        depth,
        mobNames[1]
      );
    }
  }
};

// src/match-room/competitive-life.ts
var DEATHMATCH_SCORE_LIMIT = 10;
function resolveCompetitiveDeath(mode, previousState, previousHp, nextHp) {
  if (mode !== "PVP_ARENA" && mode !== "DEATHMATCH" || previousState !== "ALIVE" || typeof previousHp !== "number" || !Number.isSafeInteger(previousHp) || previousHp <= 0 || typeof nextHp !== "number" || !Number.isSafeInteger(nextHp) || nextHp !== 0) return null;
  return {
    state: mode === "DEATHMATCH" ? "RESPAWNING" : "SPECTATOR",
    countsDeath: true,
    issuesRespawn: mode === "DEATHMATCH"
  };
}
__name(resolveCompetitiveDeath, "resolveCompetitiveDeath");
function compareScoreRows(a, b) {
  return b.score - a.score || b.kills - a.kills || a.deaths - b.deaths || a.playerId.localeCompare(b.playerId);
}
__name(compareScoreRows, "compareScoreRows");
function resolveCompetitiveMatchResult(mode, rows, scoreLimit = DEATHMATCH_SCORE_LIMIT) {
  if (mode !== "PVP_ARENA" && mode !== "DEATHMATCH") return null;
  const scores = rows.filter((row) => typeof row.playerId === "string" && row.playerId.length > 0).map((row) => ({
    playerId: row.playerId,
    kills: Number.isSafeInteger(row.kills) && row.kills >= 0 ? row.kills : 0,
    deaths: Number.isSafeInteger(row.deaths) && row.deaths >= 0 ? row.deaths : 0,
    score: Number.isSafeInteger(row.score) && row.score >= 0 ? row.score : 0,
    state: typeof row.state === "string" ? row.state : "UNKNOWN"
  })).sort(compareScoreRows);
  if (scores.length < 2) return null;
  if (mode === "DEATHMATCH") {
    const winner = scores.find((row) => row.kills >= scoreLimit);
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
  const alive = scores.filter((row) => row.state === "ALIVE");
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
__name(resolveCompetitiveMatchResult, "resolveCompetitiveMatchResult");
function isWithinCompetitiveViewDistance(fromPosition, toPosition, levelWidth, viewDistance) {
  if (!Number.isSafeInteger(fromPosition) || fromPosition < 0 || !Number.isSafeInteger(toPosition) || toPosition < 0 || !Number.isSafeInteger(levelWidth) || levelWidth < 1 || !Number.isSafeInteger(viewDistance) || viewDistance < 1 || viewDistance > 64) return false;
  const dx = toPosition % levelWidth - fromPosition % levelWidth;
  const dy = Math.floor(toPosition / levelWidth) - Math.floor(fromPosition / levelWidth);
  return dx * dx + dy * dy <= viewDistance * viewDistance;
}
__name(isWithinCompetitiveViewDistance, "isWithinCompetitiveViewDistance");

// src/match-room/combat.ts
var MatchRoomCombat = class extends MatchRoomPersistence {
  static {
    __name(this, "MatchRoomCombat");
  }
  abortPendingLevelTransition(pending, reasonCode) {
    const currentRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
    let currentPending = null;
    try {
      currentPending = currentRow && typeof currentRow.value === "string" ? JSON.parse(String(currentRow.value)) : null;
    } catch (_) {
    }
    if (!canAbortNativeFloorTransition(this.currentDepth, pending) || !currentPending || currentPending.startedAt !== pending.startedAt || currentPending.fromDepth !== this.currentDepth) return false;
    const payload = {
      playerId: String(pending.initiatorId || ""),
      fromDepth: Number(pending.fromDepth),
      depth: Number(pending.depth),
      transitionPos: Number(pending.transitionPos),
      targetBranch: 0,
      reasonCode
    };
    this.sql.exec("DELETE FROM room_meta WHERE key = 'transitionPending'");
    this.sql.exec("DELETE FROM room_meta WHERE key LIKE 'transitionReady:%'");
    this.currentSequence++;
    this.sql.exec(
      "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
      this.currentSequence,
      "server",
      "LEVEL_TRANSITION_ABORTED",
      JSON.stringify(payload)
    );
    this.persistEventLogState();
    const eventBatch = [{
      sequence: this.currentSequence,
      sender_id: "server",
      event_type: "LEVEL_TRANSITION_ABORTED",
      payload: JSON.stringify(payload)
    }];
    const message = JSON.stringify({
      protocolVersion: "1.0.0",
      messageType: "EVENT_BATCH",
      senderId: "server",
      sequence: this.currentSequence,
      payloadJson: JSON.stringify(eventBatch)
    });
    for (const peer of this.state.getWebSockets()) {
      try {
        peer.send(message);
      } catch (_) {
      }
    }
    return true;
  }
  reconcileCombatAttackerState(pending, authorityStateAfter, allowNativeMaxHpIncrease = false) {
    if (!pending || typeof pending.attackerId !== "string" || typeof pending.attackerStateBefore !== "string") return null;
    const playerId = pending.attackerId;
    const stateRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + playerId).toArray()[0];
    const trustedState = stateRow && typeof stateRow.value === "string" ? String(stateRow.value) : "";
    const playerRow = this.sql.exec("SELECT pos,hp,ht,state FROM players WHERE player_id = ?", playerId).toArray()[0];
    if (!trustedState || !playerRow) return null;
    return mergeNativeCombatAttackerState(
      trustedState,
      pending.attackerStateBefore,
      authorityStateAfter,
      playerRow,
      allowNativeMaxHpIncrease
    );
  }
  clearPendingCombat(pending) {
    if (!pending || typeof pending !== "object") return;
    if (typeof pending.requestId === "string") {
      this.sql.exec("DELETE FROM room_meta WHERE key = ?", "pendingCombat:" + pending.requestId);
    }
    if (typeof pending.attackerId === "string") {
      this.sql.exec("DELETE FROM room_meta WHERE key = ?", "pendingCombatAttacker:" + pending.attackerId);
    }
    if (typeof pending.targetLockKey === "string") {
      this.sql.exec("DELETE FROM room_meta WHERE key = ?", "pendingCombatTarget:" + pending.targetLockKey);
    }
  }
  /** Reserve one native combat per attacker and target; stale reservations expire after 15 seconds. */
  reservePendingCombat(pending) {
    if (!pending || typeof pending.requestId !== "string" || typeof pending.attackerId !== "string") return false;
    const now = Date.now();
    const lockKeys = ["pendingCombatAttacker:" + pending.attackerId];
    if (typeof pending.targetLockKey === "string" && pending.targetLockKey.length > 0) {
      lockKeys.push("pendingCombatTarget:" + pending.targetLockKey);
    }
    for (const key of lockKeys) {
      const lock = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0];
      if (!lock || typeof lock.value !== "string") continue;
      const previousRequestId = String(lock.value);
      const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombat:" + previousRequestId).toArray()[0];
      let previous = null;
      try {
        previous = row && typeof row.value === "string" ? JSON.parse(String(row.value)) : null;
      } catch (_) {
      }
      if (previous && Number.isFinite(Number(previous.createdAt)) && now - Number(previous.createdAt) <= 15e3) return false;
      if (previous) this.clearPendingCombat(previous);
      else this.sql.exec("DELETE FROM room_meta WHERE key = ?", key);
    }
    pending.createdAt = now;
    this.sql.exec(
      "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
      "pendingCombat:" + pending.requestId,
      JSON.stringify(pending)
    );
    for (const key of lockKeys) {
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        key,
        pending.requestId
      );
    }
    return true;
  }
  isMeleeAdjacent(fromPos, toPos, depth) {
    const row = this.sql.exec(`SELECT width,height FROM levels WHERE depth = ?`, depth).toArray()[0];
    if (!row) return false;
    const width = Number(row.width), height = Number(row.height);
    if (!Number.isInteger(fromPos) || !Number.isInteger(toPos) || fromPos < 0 || toPos < 0 || fromPos >= width * height || toPos >= width * height || fromPos === toPos) return false;
    const dx = Math.abs(fromPos % width - toPos % width);
    const dy = Math.abs(Math.floor(fromPos / width) - Math.floor(toPos / width));
    if (dx > 1 || dy > 1) return false;
    if (dx === 1 && dy === 1) {
      const sideA = Math.floor(fromPos / width) * width + toPos % width;
      const sideB = Math.floor(toPos / width) * width + fromPos % width;
      const sides = this.sql.exec(`SELECT passable,solid FROM level_tiles WHERE depth = ? AND pos IN (?,?)`, depth, sideA, sideB).toArray();
      if (sides.length !== 2 || sides.some((t) => Number(t.passable) !== 1 || Number(t.solid) === 1)) return false;
    }
    return true;
  }
  isCombatDestinationFree(pos, depth, targetType, targetId) {
    if (targetType === "MOB") {
      const mobRows2 = this.sql.exec(
        `SELECT mob_id FROM mobs WHERE depth = ? AND hp > 0 AND pos = ? AND mob_id != ?`,
        depth,
        pos,
        Number(targetId)
      ).toArray();
      const playerRows2 = this.sql.exec(`SELECT player_id FROM players WHERE state = 'ALIVE' AND pos = ?`, pos).toArray();
      return mobRows2.length === 0 && playerRows2.length === 0;
    }
    const playerRows = this.sql.exec(
      `SELECT player_id FROM players WHERE state = 'ALIVE' AND pos = ? AND player_id != ?`,
      pos,
      String(targetId)
    ).toArray();
    const mobRows = this.sql.exec(`SELECT mob_id FROM mobs WHERE depth = ? AND hp > 0 AND pos = ?`, depth, pos).toArray();
    return playerRows.length === 0 && mobRows.length === 0;
  }
  isValidCombatTargetPosition(pos, depth) {
    const level = this.sql.exec(`SELECT width, height FROM levels WHERE depth = ?`, depth).toArray()[0];
    if (!level) return false;
    const width = Number(level.width), height = Number(level.height);
    if (!Number.isInteger(pos) || pos < 0 || pos >= width * height) return false;
    const tile = this.sql.exec(`SELECT passable, solid FROM level_tiles WHERE depth = ? AND pos = ?`, depth, pos).toArray()[0];
    return !!tile && Number(tile.solid) !== 1 && Number(tile.passable) === 1;
  }
  /** Native circular FOV radius plus authoritative tile line-of-sight. */
  isCompetitiveCellVisible(fromPos, toPos, depth) {
    const snapshotRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      `levelSnapshot:${depth}`
    ).toArray()[0];
    let snapshot = null;
    try {
      snapshot = snapshotRow && typeof snapshotRow.value === "string" ? JSON.parse(String(snapshotRow.value)) : null;
    } catch (_) {
    }
    const width = Number(snapshot?.width);
    const height = Number(snapshot?.height);
    const rawViewDistance = Number(snapshot?.viewDistance);
    const viewDistance = Number.isSafeInteger(rawViewDistance) && rawViewDistance >= 1 && rawViewDistance <= 64 ? rawViewDistance : 8;
    if (!Number.isSafeInteger(width) || width < 1 || !Number.isSafeInteger(height) || height < 1 || fromPos >= width * height || toPos >= width * height || !isWithinCompetitiveViewDistance(fromPos, toPos, width, viewDistance)) return false;
    return this.hasLineOfSight(fromPos, toPos, depth);
  }
  hasLineOfSight(fromPos, toPos, depth) {
    const levelRow = this.sql.exec(`SELECT width, height FROM levels WHERE depth = ?`, depth).toArray();
    const width = levelRow.length > 0 ? Number(levelRow[0].width) : 32;
    const height = levelRow.length > 0 ? Number(levelRow[0].height) : 32;
    if (fromPos < 0 || toPos < 0 || fromPos >= width * height || toPos >= width * height) return false;
    let x0 = fromPos % width;
    let y0 = Math.floor(fromPos / width);
    const x1 = toPos % width;
    const y1 = Math.floor(toPos / width);
    const dx = Math.abs(x1 - x0);
    const dy = Math.abs(y1 - y0);
    const sx = x0 < x1 ? 1 : -1;
    const sy = y0 < y1 ? 1 : -1;
    let err = dx - dy;
    while (x0 !== x1 || y0 !== y1) {
      const currentCell = y0 * width + x0;
      if (currentCell !== fromPos && currentCell !== toPos) {
        const tile = this.sql.exec(`SELECT solid, los_blocking FROM level_tiles WHERE depth = ? AND pos = ?`, depth, currentCell).toArray();
        if (tile.length > 0 && (Number(tile[0].solid) === 1 || Number(tile[0].los_blocking) === 1)) {
          return false;
        }
      }
      const e2 = 2 * err;
      if (e2 > -dy) {
        err -= dy;
        x0 += sx;
      }
      if (e2 < dx) {
        err += dx;
        y0 += sy;
      }
    }
    return true;
  }
  broadcastWithFOV(senderId, eventType, actionPayload, excludeWs) {
    const senderRow = this.sql.exec(`SELECT pos FROM players WHERE player_id = ?`, senderId).toArray();
    const senderPos = senderRow.length > 0 ? Number(senderRow[0].pos) : -1;
    const disclosedPositionFields = [
      "pos",
      "toPos",
      "targetPos",
      "targetPosBefore",
      "targetPosAfter",
      "sourcePos",
      "sourceMobPosBefore",
      "sourceMobPosAfter",
      "attackerPos",
      "fromPos",
      "from",
      "to",
      "transitionPos",
      "startPos",
      "itemPos"
    ];
    const disclosedPositions = [];
    let disclosedPositionsValid = true;
    for (const field of disclosedPositionFields) {
      const value = actionPayload?.[field];
      if (value === void 0 || value === null) continue;
      const position = Number(value);
      if (!Number.isSafeInteger(position) || position < 0) {
        disclosedPositionsValid = false;
        continue;
      }
      if (!disclosedPositions.includes(position)) disclosedPositions.push(position);
    }
    if (senderId !== "SERVER") {
      if (Number.isSafeInteger(senderPos) && senderPos >= 0) {
        if (!disclosedPositions.includes(senderPos)) disclosedPositions.push(senderPos);
      } else {
        disclosedPositionsValid = false;
      }
    }
    const rawSecondaryDeltas = actionPayload?.secondaryMobDeltas;
    if (rawSecondaryDeltas !== void 0 && rawSecondaryDeltas !== null) {
      let secondaryDeltas = rawSecondaryDeltas;
      try {
        if (typeof secondaryDeltas === "string") secondaryDeltas = JSON.parse(secondaryDeltas);
      } catch (_) {
        disclosedPositionsValid = false;
        secondaryDeltas = null;
      }
      if (!secondaryDeltas || !Array.isArray(secondaryDeltas.deltas)) {
        disclosedPositionsValid = false;
      } else {
        for (const delta of secondaryDeltas.deltas) {
          for (const field of ["posBefore", "posAfter"]) {
            const position = Number(delta?.[field]);
            if (!Number.isSafeInteger(position) || position < 0) {
              disclosedPositionsValid = false;
            } else if (!disclosedPositions.includes(position)) {
              disclosedPositions.push(position);
            }
          }
        }
        if (secondaryDeltas.heaps !== void 0) {
          if (!Array.isArray(secondaryDeltas.heaps)) {
            disclosedPositionsValid = false;
          } else {
            for (const heap of secondaryDeltas.heaps) {
              const position = Number(heap?.pos);
              if (!Number.isSafeInteger(position) || position < 0) {
                disclosedPositionsValid = false;
              } else if (!disclosedPositions.includes(position)) {
                disclosedPositions.push(position);
              }
            }
          }
        }
      }
    }
    if (actionPayload?.heaps !== void 0 && actionPayload?.heaps !== null) {
      if (!Array.isArray(actionPayload.heaps)) {
        disclosedPositionsValid = false;
      } else {
        for (const heap of actionPayload.heaps) {
          const position = Number(heap?.pos);
          if (!Number.isSafeInteger(position) || position < 0) {
            disclosedPositionsValid = false;
          } else if (!disclosedPositions.includes(position)) {
            disclosedPositions.push(position);
          }
        }
      }
    }
    let targetPos = -1;
    const targetId = actionPayload.targetId ?? actionPayload.targetPlayerId;
    const targetType = String(actionPayload.targetType || "");
    const requiresVisibleTarget = targetType === "MOB" || targetType === "PLAYER" || actionPayload.targetPlayerId !== void 0 && actionPayload.targetPlayerId !== null;
    if (targetId !== void 0 && targetId !== null) {
      const targetPlayer = this.sql.exec(`SELECT pos FROM players WHERE player_id = ?`, String(targetId)).toArray();
      if (targetPlayer.length > 0) {
        targetPos = Number(targetPlayer[0].pos);
      } else {
        const numericTargetId = Number(targetId);
        if (Number.isSafeInteger(numericTargetId) && numericTargetId >= 0) {
          const targetMob = this.sql.exec(
            `SELECT pos FROM mobs WHERE mob_id = ? AND depth = ?`,
            numericTargetId,
            this.currentDepth
          ).toArray();
          if (targetMob.length > 0) targetPos = Number(targetMob[0].pos);
        }
        if (targetPos < 0 && targetType === "MOB") {
          const snapshotRow = this.sql.exec(
            `SELECT value FROM room_meta WHERE key = ?`,
            `levelSnapshot:${this.currentDepth}`
          ).toArray()[0];
          try {
            const snapshot = snapshotRow && typeof snapshotRow.value === "string" ? JSON.parse(String(snapshotRow.value)) : null;
            const matches = Array.isArray(snapshot?.mobs) ? snapshot.mobs.filter((mob) => String(mob?.entityId || "") === String(targetId)) : [];
            if (matches.length === 1 && Number.isInteger(Number(matches[0].pos))) {
              targetPos = Number(matches[0].pos);
            }
          } catch (_) {
          }
        }
      }
    }
    if (targetPos < 0 && targetType === "MOB" && Number(actionPayload.targetHp) === 0) {
      const committedDeathCell = Number(
        actionPayload.targetPos ?? actionPayload.targetPosAfter ?? actionPayload.targetPosBefore
      );
      if (Number.isSafeInteger(committedDeathCell) && committedDeathCell >= 0) {
        targetPos = committedDeathCell;
      }
    }
    let excludedPlayerId = null;
    if (excludeWs) {
      try {
        const excludedSession = excludeWs.deserializeAttachment();
        excludedPlayerId = excludedSession?.playerId || null;
      } catch (_) {
      }
    }
    for (const ws of this.state.getWebSockets()) {
      if (ws === excludeWs) continue;
      const recipientSession = ws.deserializeAttachment();
      if (!recipientSession?.playerId || excludedPlayerId && recipientSession.playerId === excludedPlayerId) continue;
      let sendToClient = true;
      if (this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH") {
        if (!recipientSession.sessionToken) continue;
        const currentSession = this.sql.exec(
          "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
          recipientSession.playerId
        ).toArray()[0];
        if (!currentSession || String(currentSession.session_token || "") !== String(recipientSession.sessionToken)) continue;
        const recipientRow = this.sql.exec(`SELECT pos FROM players WHERE player_id = ?`, recipientSession.playerId).toArray();
        if (recipientRow.length === 0) {
          sendToClient = false;
        } else {
          const recipientPos = Number(recipientRow[0].pos);
          if (!Number.isSafeInteger(recipientPos) || recipientPos < 0 || !disclosedPositionsValid) {
            sendToClient = false;
          }
          for (const position of disclosedPositions) {
            if (!sendToClient) break;
            sendToClient = this.isCompetitiveCellVisible(recipientPos, position, this.currentDepth);
          }
          if (sendToClient && requiresVisibleTarget && targetPos < 0) sendToClient = false;
          if (sendToClient && targetPos >= 0) {
            sendToClient = this.isCompetitiveCellVisible(recipientPos, targetPos, this.currentDepth);
          }
        }
      }
      try {
        const sequencedEvent = sendToClient ? { sequence: this.currentSequence, eventType, depth: this.currentDepth, action: actionPayload } : { sequence: this.currentSequence, eventType: "EVENT_SKIPPED" };
        const eventMsg = {
          protocolVersion: "1.0.0",
          messageType: "EVENT_BATCH",
          senderId: sendToClient ? senderId : "SERVER",
          sequence: this.currentSequence,
          payloadJson: JSON.stringify([sequencedEvent])
        };
        ws.send(JSON.stringify(eventMsg));
      } catch (_) {
      }
    }
  }
};

// src/match-room/life-state.ts
function parseCoopLifeState(value) {
  if (typeof value !== "string" || value.length < 1 || value.length > 2e5) return null;
  try {
    const parsed = JSON.parse(value);
    const hp = parsed?.hp;
    const ht = parsed?.ht;
    const ankhCount = parsed?.ankhCount;
    const blessedAnkhCount = parsed?.blessedAnkhCount;
    if (!Number.isSafeInteger(hp) || hp < 0 || !Number.isSafeInteger(ht) || ht < 1 || hp > ht || !Number.isSafeInteger(ankhCount) || ankhCount < 0 || !Number.isSafeInteger(blessedAnkhCount) || blessedAnkhCount < 0 || blessedAnkhCount > ankhCount) return null;
    return { hp, ht, ankhCount, blessedAnkhCount };
  } catch (_) {
    return null;
  }
}
__name(parseCoopLifeState, "parseCoopLifeState");
function hasUnblessedAnkh(heroStateJson) {
  const state = parseCoopLifeState(heroStateJson);
  return !!state && state.ankhCount - state.blessedAnkhCount > 0;
}
__name(hasUnblessedAnkh, "hasUnblessedAnkh");
function coopDeathStateFromHeroStateJson(heroStateJson) {
  const state = parseCoopLifeState(heroStateJson);
  if (state && state.hp > 0) return "ALIVE";
  return state && state.hp === 0 && state.ankhCount - state.blessedAnkhCount > 0 ? "DEAD" : "SPECTATOR";
}
__name(coopDeathStateFromHeroStateJson, "coopDeathStateFromHeroStateJson");
function hasPendingCoopRevival(participants) {
  return participants.some((participant) => {
    if (participant.state === "LEFT") return false;
    const state = parseCoopLifeState(participant.heroStateJson);
    if (!state) return true;
    if (participant.state === "ALIVE") return state.hp === 0;
    if (participant.state !== "DEAD" && participant.state !== "SPECTATOR") return true;
    if (state.hp !== 0) return true;
    return state.ankhCount - state.blessedAnkhCount > 0;
  });
}
__name(hasPendingCoopRevival, "hasPendingCoopRevival");
function isTerminalCoopParticipant(participant) {
  if (participant.state === "LEFT") return true;
  const state = parseCoopLifeState(participant.heroStateJson);
  if (!state || state.hp !== 0 || state.ankhCount - state.blessedAnkhCount > 0) return false;
  return participant.state === "DEAD" || participant.state === "SPECTATOR";
}
__name(isTerminalCoopParticipant, "isTerminalCoopParticipant");
function shouldEndCoopMatch(participants) {
  return participants.length === 0 || participants.every(isTerminalCoopParticipant);
}
__name(shouldEndCoopMatch, "shouldEndCoopMatch");

// src/match-room/survival-life.ts
var SURVIVAL_MIN_PLAYERS = 2;
var SURVIVAL_MAX_PLAYERS = 4;
var SURVIVAL_MAX_DEPTH = 100;
var SURVIVAL_POINTS_PER_MOB = 1;
function resolveSurvivalDeath(previousState, previousHp, nextHp) {
  if (previousState !== "ALIVE" || typeof previousHp !== "number" || !Number.isSafeInteger(previousHp) || previousHp <= 0 || typeof nextHp !== "number" || !Number.isSafeInteger(nextHp) || nextHp !== 0) return null;
  return { state: "SPECTATOR", countsDeath: true, issuesRespawn: false };
}
__name(resolveSurvivalDeath, "resolveSurvivalDeath");
function isSurvivalTerminalState(state) {
  return state === "SPECTATOR" || state === "LEFT";
}
__name(isSurvivalTerminalState, "isSurvivalTerminalState");
function shouldEndSurvivalRun(rows) {
  return rows.length >= SURVIVAL_MIN_PLAYERS && rows.length <= SURVIVAL_MAX_PLAYERS && rows.every((row) => isSurvivalTerminalState(row.state));
}
__name(shouldEndSurvivalRun, "shouldEndSurvivalRun");
function compareSurvivalRows(a, b) {
  return b.score - a.score || b.kills - a.kills || a.deaths - b.deaths || (a.playerId < b.playerId ? -1 : a.playerId > b.playerId ? 1 : 0);
}
__name(compareSurvivalRows, "compareSurvivalRows");
function buildSurvivalMatchResult(rows, maxDepthValue, reason, allowedStates) {
  const maxDepth = Number(maxDepthValue);
  if (rows.length < SURVIVAL_MIN_PLAYERS || rows.length > SURVIVAL_MAX_PLAYERS || !Number.isSafeInteger(maxDepth) || maxDepth < 1 || maxDepth > SURVIVAL_MAX_DEPTH) return null;
  const seen = /* @__PURE__ */ new Set();
  const scores = rows.map((row) => {
    if (typeof row.playerId !== "string" || row.playerId.length < 1 || row.playerId.length > 128 || seen.has(row.playerId) || !Number.isSafeInteger(row.kills) || row.kills < 0 || !Number.isSafeInteger(row.deaths) || row.deaths < 0 || !Number.isSafeInteger(row.score) || row.score < 0 || row.score !== row.kills || !allowedStates.includes(row.state)) return null;
    seen.add(row.playerId);
    return {
      playerId: row.playerId,
      kills: row.kills,
      deaths: row.deaths,
      score: row.score,
      state: row.state
    };
  });
  if (scores.some((row) => row == null)) return null;
  const normalized = scores.sort(compareSurvivalRows);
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
__name(buildSurvivalMatchResult, "buildSurvivalMatchResult");
function resolveSurvivalMatchResult(rows, maxDepthValue) {
  if (!shouldEndSurvivalRun(rows)) return null;
  return buildSurvivalMatchResult(
    rows,
    maxDepthValue,
    "ALL_PLAYERS_ELIMINATED",
    ["SPECTATOR", "LEFT"]
  );
}
__name(resolveSurvivalMatchResult, "resolveSurvivalMatchResult");
function resolveSurvivalDepthLimitResult(rows, maxDepthValue) {
  if (Number(maxDepthValue) !== SURVIVAL_MAX_DEPTH || !rows.some((row) => row.state === "ALIVE")) return null;
  return buildSurvivalMatchResult(
    rows,
    maxDepthValue,
    "DEPTH_LIMIT_REACHED",
    ["ALIVE", "SPECTATOR", "LEFT"]
  );
}
__name(resolveSurvivalDepthLimitResult, "resolveSurvivalDepthLimitResult");

// src/match-room/snapshots.ts
var MatchRoomSnapshots = class extends MatchRoomCombat {
  static {
    __name(this, "MatchRoomSnapshots");
  }
  /** Build and enforce the one canonical full-snapshot wire representation. */
  buildSnapshotMessage(senderId = null, depth = this.currentDepth, includeEvents = true, playerOverrides, recipientPlayerId = null) {
    const recipientId = recipientPlayerId || (senderId && senderId !== "SERVER" ? senderId : null);
    const connectedPlayerIds = this.connectedPlayerIds();
    const lifecycleVersion = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "roomLifecycleVersion"
    ).toArray()[0]?.value;
    const roomMemberIds = String(lifecycleVersion || "") === "1" ? new Set(this.sql.exec(
      "SELECT key,value FROM room_meta WHERE substr(key,1,?) = ?",
      "roomMember:".length,
      "roomMember:"
    ).toArray().map((row) => String(row.key).slice("roomMember:".length))) : null;
    const players = this.sql.exec(
      "SELECT player_id,class_name,pos,hp,ht,ready,state FROM players"
    ).toArray().filter((player) => connectedPlayerIds.has(String(player.player_id)) && (!roomMemberIds || roomMemberIds.has(String(player.player_id)))).map((player) => {
      const playerId = String(player.player_id);
      const override = playerOverrides?.get(playerId);
      const savedHero = override ? null : this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        "heroState:" + playerId
      ).toArray()[0];
      return {
        ...player,
        ...override ? { hp: override.hp, ht: override.ht, pos: override.pos, state: override.state } : {},
        hero_state_json: override ? override.heroStateJson : savedHero && typeof savedHero.value === "string" ? String(savedHero.value) : ""
      };
    });
    const mobs = this.sql.exec(
      "SELECT mob_id,name,pos,hp,ht FROM mobs WHERE depth = ?",
      depth
    ).toArray();
    const level = this.getCurrentLevelSnapshot(depth);
    const competitiveVisibility = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH";
    let matchPlayers = players;
    let matchMobs = mobs;
    let snapshotLevel = level;
    let snapshotEvents = includeEvents ? this.replayWindowEvents() : void 0;
    let recipientRow = null;
    let recipientPos = null;
    if (competitiveVisibility && recipientId) {
      recipientRow = this.sql.exec(
        "SELECT pos FROM players WHERE player_id = ?",
        recipientId
      ).toArray()[0] || null;
      const rawPos = Number(recipientRow?.pos);
      recipientPos = Number.isSafeInteger(rawPos) && rawPos >= 0 ? rawPos : null;
    }
    if (competitiveVisibility) {
      const isVisible = /* @__PURE__ */ __name((position) => {
        const pos = Number(position);
        return recipientPos !== null && Number.isSafeInteger(pos) && pos >= 0 && this.isCompetitiveCellVisible(recipientPos, pos, depth);
      }, "isVisible");
      matchPlayers = players.filter((player) => String(player.player_id) === recipientId || isVisible(player.pos));
      matchMobs = mobs.filter((mob) => isVisible(mob.pos));
      if (snapshotLevel && typeof snapshotLevel === "object") {
        snapshotLevel = {
          ...snapshotLevel,
          mobs: Array.isArray(snapshotLevel.mobs) ? snapshotLevel.mobs.filter((mob) => isVisible(mob?.pos)) : [],
          heaps: Array.isArray(snapshotLevel.heaps) ? snapshotLevel.heaps.filter((entity) => isVisible(entity?.pos)) : [],
          traps: Array.isArray(snapshotLevel.traps) ? snapshotLevel.traps.filter((entity) => isVisible(entity?.pos)) : [],
          blobs: Array.isArray(snapshotLevel.blobs) ? snapshotLevel.blobs.filter((entity) => isVisible(entity?.pos)) : [],
          plants: Array.isArray(snapshotLevel.plants) ? snapshotLevel.plants.filter((entity) => isVisible(entity?.pos)) : []
        };
      }
      snapshotEvents = includeEvents ? [] : void 0;
    }
    const payload = {
      sequence: this.currentSequence,
      seed: this.matchSeed,
      depth,
      gameMode: this.gameMode,
      players: matchPlayers,
      mobs: matchMobs,
      ...includeEvents ? { events: snapshotEvents || [] } : {},
      worldTime: this.worldTime,
      level: snapshotLevel,
      ...this.readPersistedMatchResult() ? { matchResult: this.readPersistedMatchResult() } : {},
      ...competitiveVisibility && recipientId && this.gameMode === "DEATHMATCH" ? { ownRespawnId: this.readPendingDeathmatchRespawn(recipientId) } : {}
    };
    const message = {
      protocolVersion: "1.0.0",
      messageType: "SNAPSHOT",
      ...senderId ? { senderId } : {},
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
  preflightSnapshotDelivery(senderId = null, depth = this.currentDepth, includeEvents = true, playerOverrides) {
    if (this.gameMode !== "PVP_ARENA" && this.gameMode !== "DEATHMATCH") {
      this.buildSnapshotMessage(senderId, depth, includeEvents, playerOverrides);
      return;
    }
    for (const peer of this.state.getWebSockets()) {
      let session = null;
      try {
        session = peer.deserializeAttachment();
      } catch (_) {
        continue;
      }
      if (!session?.playerId || !session.sessionToken) continue;
      const current = this.sql.exec(
        "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
        session.playerId
      ).toArray()[0];
      if (!current || String(current.session_token || "") !== String(session.sessionToken)) continue;
      if (this.isRoomLifecycleEnabled() && !this.isRoomMember(session.playerId)) continue;
      this.buildSnapshotMessage(senderId, depth, includeEvents, playerOverrides, session.playerId);
    }
  }
  broadcastCurrentSnapshot(excludePlayerId = null) {
    for (const peer of this.state.getWebSockets()) {
      try {
        const peerSession = peer.deserializeAttachment();
        if (!peerSession?.playerId || !peerSession.sessionToken || excludePlayerId != null && peerSession.playerId === excludePlayerId) continue;
        const currentSession = this.sql.exec(
          "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
          peerSession.playerId
        ).toArray()[0];
        if (!currentSession || String(currentSession.session_token || "") !== String(peerSession.sessionToken)) continue;
        const message = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH" ? this.buildSnapshotMessage(null, this.currentDepth, true, void 0, peerSession.playerId) : this.buildSnapshotMessage();
        peer.send(message);
      } catch (_) {
      }
    }
  }
  coopLifeParticipants() {
    if (!this.isRoomLifecycleEnabled() || this.roomMetaValueForLifecycle("roomCreated") !== "1") return [];
    const members = this.sql.exec(
      "SELECT key,value FROM room_meta WHERE substr(key,1,?) = ?",
      "roomMember:".length,
      "roomMember:"
    ).toArray();
    const participants = [];
    for (const member of members) {
      const playerId = String(member.key || "").slice("roomMember:".length);
      if (!playerId) {
        participants.push({ state: "UNKNOWN", heroStateJson: null });
        continue;
      }
      const row = this.sql.exec(
        "SELECT player_id,class_name,pos,ready,state,connected FROM players WHERE player_id = ?",
        playerId
      ).toArray()[0];
      if (!row) {
        participants.push({ state: "UNKNOWN", heroStateJson: null });
        continue;
      }
      const hero = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        "heroState:" + playerId
      ).toArray()[0];
      participants.push({
        state: String(row.state || "SPECTATOR"),
        heroStateJson: hero && typeof hero.value === "string" ? String(hero.value) : null
      });
    }
    return participants;
  }
  roomMetaValueForLifecycle(key) {
    const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0];
    return row && row.value !== null && row.value !== void 0 ? String(row.value) : null;
  }
  hasPendingCoopRevival() {
    if (this.gameMode !== "COOP_DUNGEON") return false;
    return hasPendingCoopRevival(this.coopLifeParticipants());
  }
  tryFinalizeLevelTransition() {
    const pendingRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
    if (!pendingRow) return;
    let pending = null;
    try {
      pending = JSON.parse(String(pendingRow.value));
    } catch (_) {
      return;
    }
    if (!pending || pending.snapshotReady !== true || pending.fromDepth !== this.currentDepth || pending.depth === this.currentDepth || Math.abs(pending.depth - this.currentDepth) !== 1 || pending.targetBranch !== 0 || pending.transitionType === "FALL" && pending.depth !== pending.fromDepth + 1) return;
    if (this.hasPendingCoopRevival()) {
      this.abortPendingLevelTransition(pending, "COOP_REVIVAL_PENDING");
      return;
    }
    const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${pending.depth}`).toArray()[0];
    let level = null;
    try {
      level = savedRow ? JSON.parse(String(savedRow.value)) : null;
    } catch (_) {
      return;
    }
    if (!level || level.depth !== pending.depth || level.branch !== 0 || !Array.isArray(level.transitions)) return;
    const isFall = pending.transitionType === "FALL";
    let newPos = -1;
    let destinationValid = false;
    if (isFall) {
      if (!isValidNativeFallDestinationSnapshot(level)) return;
      try {
        const publisherHero = JSON.parse(String(level.heroStateJson));
        newPos = Number(publisherHero.pos);
      } catch (_) {
        return;
      }
      destinationValid = isValidNativeFallLanding(level, newPos);
    } else {
      const destination = level.transitions.filter((transition) => String(transition?.type) === String(pending.targetType) && Number.isInteger(transition?.pos));
      if (destination.length !== 1) return;
      newPos = Number(destination[0].pos);
      const size = Number(level.width) * Number(level.height);
      const destinationTile = Array.isArray(level.tiles) ? level.tiles.find((tile) => tile?.pos === newPos) : null;
      destinationValid = newPos >= 0 && newPos < size && !!destinationTile && destinationTile.passable === true && destinationTile.solid === false && destinationTile.pit === false;
    }
    if (!destinationValid) return;
    const connected = this.sql.exec("SELECT player_id FROM players WHERE state = 'ALIVE' AND connected = 1").toArray();
    const readyStates = [];
    for (const player of connected) {
      const playerId = String(player.player_id);
      const readyRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `transitionReady:${playerId}`).toArray()[0];
      if (!readyRow || typeof readyRow.value !== "string") return;
      let ready = null;
      try {
        ready = JSON.parse(String(readyRow.value));
      } catch (_) {
        return;
      }
      if (!ready || ready.depth !== pending.depth || ready.branch !== 0 || Number(ready.seed) !== Number(level.seed) || typeof ready.heroStateJson !== "string") return;
      let hero = null;
      try {
        hero = JSON.parse(ready.heroStateJson);
      } catch (_) {
        return;
      }
      if (!hero || hero.pos !== newPos || !Number.isInteger(hero.hp) || hero.hp < 0 || !Number.isInteger(hero.ht) || hero.ht < 1 || hero.hp > hero.ht || !Number.isInteger(hero.shielding) || hero.shielding < 0 || !isValidNativeHeroStateJson(ready.heroStateJson, {
        hp: hero.hp,
        ht: hero.ht,
        pos: hero.pos,
        shielding: hero.shielding
      }) || isFall && !isValidNativeFallLanding(level, hero.pos)) return;
      readyStates.push({ playerId, heroStateJson: ready.heroStateJson, hero });
    }
    if (!canFinalizeNativeFloorTransition(
      this.currentDepth,
      pending,
      pending.snapshotReady,
      destinationValid,
      readyStates.length,
      connected.length
    )) return;
    const projectedPlayers = new Map(readyStates.map((ready) => [ready.playerId, {
      heroStateJson: ready.heroStateJson,
      hp: ready.hero.hp,
      ht: ready.hero.ht,
      pos: newPos,
      state: ready.hero.hp > 0 ? "ALIVE" : "DEAD"
    }]));
    this.preflightSnapshotDelivery(null, pending.depth, true, projectedPlayers);
    this.currentDepth = pending.depth;
    this.sql.exec(
      "INSERT INTO room_meta (key,value) VALUES ('depth',?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
      String(this.currentDepth)
    );
    if (this.gameMode === "SURVIVAL") {
      const previousMaxDepth = Number(this.roomMetaValueForLifecycle("survivalMaxDepth"));
      if (!Number.isSafeInteger(previousMaxDepth) || previousMaxDepth < 1 || previousMaxDepth > 100) {
        throw new Error("SURVIVAL_DEPTH_CHECKPOINT_INVALID");
      }
      const maxDepth = Math.max(previousMaxDepth, this.currentDepth);
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "survivalMaxDepth",
        String(maxDepth)
      );
    }
    for (const ready of readyStates) {
      this.sql.exec(
        "UPDATE players SET pos = ?, hp = ?, ht = ?, state = ? WHERE player_id = ?",
        newPos,
        ready.hero.hp,
        ready.hero.ht,
        ready.hero.hp > 0 ? "ALIVE" : "DEAD",
        ready.playerId
      );
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        `heroState:${ready.playerId}`,
        ready.heroStateJson
      );
    }
    this.sql.exec("DELETE FROM room_meta WHERE key = 'transitionPending'");
    this.sql.exec("DELETE FROM room_meta WHERE key LIKE 'transitionReady:%'");
    this.state.storage.deleteAlarm().catch(() => {
    });
    if (this.gameMode === "SURVIVAL" && this.currentDepth === 100) {
      const resultMessage = this.state.storage.transactionSync(() => {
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
  getCurrentLevelSnapshot(depth = this.currentDepth) {
    const level = this.sql.exec(`SELECT depth,width,height,entrance_pos,exit_pos,seed FROM levels WHERE depth = ?`, depth).toArray()[0];
    if (!level) return null;
    const saved = this.sql.exec(`SELECT value FROM room_meta WHERE key = ?`, `levelSnapshot:${depth}`).toArray()[0];
    let original = {};
    if (saved && typeof saved.value === "string") {
      try {
        original = JSON.parse(String(saved.value));
      } catch (_) {
        original = {};
      }
    }
    const { heroStateJson: _sharedHeroState, ...originalWorld } = original;
    const originalMobs = new Map(
      (Array.isArray(original.mobs) ? original.mobs : []).map((mob) => [Number(mob.mobId), mob])
    );
    const originalTiles = new Map(
      (Array.isArray(original.tiles) ? original.tiles : []).map((tile) => [Number(tile.pos), tile])
    );
    const liveMobs = this.sql.exec(`SELECT mob_id,name,pos,hp,ht,str,dmg_max,next_act_at,state FROM mobs WHERE depth = ?`, depth).toArray();
    const acceptedTurnRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = ?`, "nativeWorldTurnCounter").toArray()[0];
    const acceptedTurn = Math.max(0, Number.isSafeInteger(Number(acceptedTurnRow?.value)) ? Number(acceptedTurnRow.value) : 0);
    return {
      ...originalWorld,
      // The world schema keeps this legacy field empty; player Hero state is stored per member.
      heroStateJson: "",
      nativeWorldTurnCounter: acceptedTurn,
      depth: Number(level.depth),
      width: Number(level.width),
      height: Number(level.height),
      entrancePos: Number(level.entrance_pos),
      exitPos: Number(level.exit_pos),
      seed: Number(level.seed),
      tiles: this.sql.exec(`SELECT pos,terrain,passable,solid,pit,los_blocking FROM level_tiles WHERE depth = ? ORDER BY pos`, depth).toArray().map((tile) => {
        const savedTile = originalTiles.get(Number(tile.pos)) || {};
        return {
          ...savedTile,
          ...tile,
          pos: Number(tile.pos),
          terrain: Number(tile.terrain),
          passable: Number(tile.passable) !== 0,
          solid: Number(tile.solid) !== 0,
          pit: Number(tile.pit) !== 0,
          losBlocking: Number(tile.los_blocking) !== 0,
          flammable: Boolean(savedTile.flammable),
          secret: Boolean(savedTile.secret),
          avoid: Boolean(savedTile.avoid),
          water: Boolean(savedTile.water),
          discoverable: Boolean(savedTile.discoverable),
          openSpace: Boolean(savedTile.openSpace)
        };
      }),
      transitions: Array.isArray(original.transitions) ? original.transitions : this.sql.exec(`SELECT transition_id,pos,type,target_depth FROM level_transitions WHERE depth = ? ORDER BY pos`, depth).toArray(),
      mobs: liveMobs.map((mob) => {
        const savedMob = originalMobs.get(Number(mob.mob_id)) || {};
        return {
          ...savedMob,
          ...mob,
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
  recordCompetitiveDeath(playerId, previousState, previousHp, nextHp, killerId = null) {
    const transition = resolveCompetitiveDeath(this.gameMode, previousState, Number(previousHp), Number(nextHp));
    if (!transition) return null;
    this.sql.exec("UPDATE players SET deaths = deaths + 1 WHERE player_id = ?", playerId);
    if (killerId && killerId !== playerId) {
      this.sql.exec("UPDATE players SET kills = kills + 1, score = score + 1 WHERE player_id = ?", killerId);
    }
    let respawnId = null;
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
  readPendingDeathmatchRespawn(playerId) {
    if (this.gameMode !== "DEATHMATCH" || this.gameStatus === "ENDED") return null;
    const player = this.sql.exec(
      "SELECT state,hp FROM players WHERE player_id = ?",
      playerId
    ).toArray()[0];
    if (!player || String(player.state) !== "RESPAWNING" || Number(player.hp) !== 0) return null;
    const row = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "pendingRespawn:" + playerId
    ).toArray()[0];
    if (!row || typeof row.value !== "string") return null;
    try {
      const pending = JSON.parse(String(row.value));
      return typeof pending?.respawnId === "string" && /^[0-9a-f-]{36}$/i.test(pending.respawnId) && Number(pending.depth) === this.currentDepth && Number.isSafeInteger(Number(pending.issuedAtSequence)) && Number(pending.issuedAtSequence) <= this.currentSequence ? pending.respawnId : null;
    } catch (_) {
      return null;
    }
  }
  /** Atomically consume the private, depth-bound, one-use Deathmatch respawn grant. */
  consumePendingDeathmatchRespawn(playerId, respawnId) {
    if (this.gameMode !== "DEATHMATCH" || typeof respawnId !== "string" || !/^[0-9a-f-]{36}$/i.test(respawnId)) return false;
    const player = this.sql.exec(
      "SELECT state,hp FROM players WHERE player_id = ?",
      playerId
    ).toArray()[0];
    if (!player || String(player.state) !== "RESPAWNING" || Number(player.hp) !== 0) return false;
    const key = "pendingRespawn:" + playerId;
    const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0];
    if (!row || typeof row.value !== "string") return false;
    try {
      const pending = JSON.parse(String(row.value));
      if (pending?.respawnId !== respawnId || Number(pending.depth) !== this.currentDepth || !Number.isSafeInteger(Number(pending.issuedAtSequence)) || Number(pending.issuedAtSequence) > this.currentSequence) return false;
    } catch (_) {
      return false;
    }
    this.sql.exec("DELETE FROM room_meta WHERE key = ? AND value = ?", key, String(row.value));
    return this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray().length === 0;
  }
  /** Deliver a full, recipient-filtered snapshot only to the player holding the grant. */
  sendCompetitiveRespawnSnapshot(playerId) {
    if (this.gameMode !== "DEATHMATCH" || this.gameStatus === "ENDED" || this.readPendingDeathmatchRespawn(playerId) == null) return;
    const player = this.sql.exec(
      "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
      playerId
    ).toArray()[0];
    const expectedToken = String(player?.session_token || "");
    if (!expectedToken) return;
    const message = this.buildSnapshotMessage(null, this.currentDepth, true, void 0, playerId);
    for (const peer of this.state.getWebSockets()) {
      try {
        const attached = peer.deserializeAttachment();
        if (attached?.playerId === playerId && attached.sessionToken === expectedToken) {
          this.sendRoomSocketMessage(peer, message);
        }
      } catch (_) {
      }
    }
  }
  readPersistedMatchResult() {
    const row = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "matchResult"
    ).toArray()[0];
    if (!row || typeof row.value !== "string") return null;
    try {
      const result = JSON.parse(String(row.value));
      return result && typeof result === "object" && !Array.isArray(result) ? result : null;
    } catch (_) {
      return null;
    }
  }
  survivalScoreRows() {
    const roster = this.sql.exec(
      "SELECT key,value FROM room_meta WHERE substr(key,1,20) = ? ORDER BY key ASC",
      "survivalParticipant:"
    ).toArray();
    if (roster.length < 2 || roster.length > 4) return null;
    const rows = [];
    const seen = /* @__PURE__ */ new Set();
    for (const item of roster) {
      const key = String(item.key || "");
      const playerId = key.startsWith("survivalParticipant:") ? key.slice("survivalParticipant:".length) : "";
      if (!playerId || playerId.length > 128 || String(item.value || "") !== "1" || seen.has(playerId)) return null;
      seen.add(playerId);
      const player = this.sql.exec(
        "SELECT player_id,kills,deaths,score,state FROM players WHERE player_id = ?",
        playerId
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
  checkMatchEndCondition(survivalDepthLimitReached = false) {
    if (this.gameStatus === "ENDED") return null;
    let matchEndPayload = null;
    if (this.gameMode === "DEATHMATCH" || this.gameMode === "PVP_ARENA") {
      const lifecycleRoom = this.isRoomLifecycleEnabled() && this.roomMetaValueForLifecycle("roomCreated") === "1";
      const scoreRows = this.sql.exec(
        "SELECT player_id,kills,deaths,score,state FROM players ORDER BY player_id ASC"
      ).toArray().filter((row) => !lifecycleRoom || this.isRoomMember(String(row.player_id))).map((row) => ({
        playerId: String(row.player_id),
        kills: Number(row.kills),
        deaths: Number(row.deaths),
        score: Number(row.score),
        state: String(row.state || "UNKNOWN")
      }));
      const result = resolveCompetitiveMatchResult(this.gameMode, scoreRows);
      if (result) matchEndPayload = result;
    } else if (this.gameMode === "COOP_DUNGEON" && this.isRoomLifecycleEnabled() && this.roomMetaValueForLifecycle("roomCreated") === "1") {
      const participants = this.coopLifeParticipants();
      if (shouldEndCoopMatch(participants)) {
        matchEndPayload = {
          reason: participants.length === 0 ? "NO_ACTIVE_PLAYERS" : "ALL_PLAYERS_ELIMINATED"
        };
      }
    }
    if (this.gameMode === "SURVIVAL" && this.isRoomLifecycleEnabled() && this.roomMetaValueForLifecycle("roomCreated") === "1" && this.roomMetaValueForLifecycle("survivalRulesVersion") === "1") {
      const rows = this.survivalScoreRows();
      const maxDepth = Number(this.roomMetaValueForLifecycle("survivalMaxDepth"));
      const result = rows && (survivalDepthLimitReached ? resolveSurvivalDepthLimitResult(rows, maxDepth) : resolveSurvivalMatchResult(rows, maxDepth));
      if (result) matchEndPayload = result;
    }
    if (!matchEndPayload) return null;
    const previousSequence = this.currentSequence;
    const previousGameStatus = this.gameStatus;
    try {
      this.sql.exec("DELETE FROM room_meta WHERE key LIKE 'pendingCombat:%' OR key LIKE 'pendingCombatAttacker:%' OR key LIKE 'pendingCombatTarget:%' OR key LIKE 'pendingRespawn:%' OR key LIKE 'nativeMutationPending:%'");
      if (this.isRoomLifecycleEnabled()) {
        this.sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "roomLifecycleState",
          "ENDED"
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
            "levelPublisherTerm",
            String(currentPublisherTerm + 1)
          );
        }
      }
      this.currentSequence++;
      if (this.gameMode === "DEATHMATCH" || this.gameMode === "PVP_ARENA" || this.gameMode === "SURVIVAL") {
        this.sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "matchResult",
          JSON.stringify(matchEndPayload)
        );
      }
      this.sql.exec(
        "INSERT INTO events (sequence, sender_id, event_type, payload) VALUES (?, ?, ?, ?)",
        this.currentSequence,
        "SERVER",
        "MATCH_END",
        JSON.stringify(matchEndPayload)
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
};

// src/match-room/actions.ts
var MatchRoomActions = class extends MatchRoomSnapshots {
  static {
    __name(this, "MatchRoomActions");
  }
  nativeActionTransactionActive = false;
  nativeActionTransactionPeerMessages = null;
  nativeActionTransactionRoomMessages = null;
  pendingCoopLifeStateReason = null;
  pendingCoopPublisherAuthorityReason = null;
  /**
   * Every accepted ACTION shares one Durable Object SQL transaction. Hero/world changes,
   * claim/reward receipts, processed request IDs, event rows and sequence changes commit together.
   * Socket messages and broadcasts are released only after the transaction succeeds.
   */
  async handleAction(ws, msg, session) {
    this.pendingCoopLifeStateReason = null;
    this.pendingCoopPublisherAuthorityReason = null;
    let payload = null;
    try {
      payload = typeof msg.payloadJson === "string" ? JSON.parse(msg.payloadJson) : msg.payloadJson;
    } catch (_) {
      payload = null;
    }
    const data = payload?.data;
    const isNativeCombatAuthorityResult = ["SYNC_MOB_STATE", "SYNC_PLAYER_COMBAT"].includes(String(payload?.action || "")) && typeof data?.combatRequestId === "string";
    if (isNativeCombatAuthorityResult && String(msg.requestId || "") !== data.combatRequestId) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "REQUEST_ID_CONFLICT" })
      }));
      return;
    }
    const storage = this.state?.storage;
    if (!storage || typeof storage.transactionSync !== "function") {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "ATOMIC_NATIVE_BATCH_UNAVAILABLE" })
      }));
      return;
    }
    const checkpoint = {
      sequence: this.currentSequence,
      worldTime: this.worldTime,
      gameStatus: this.gameStatus
    };
    let combatOwnerId = null;
    let combatOwnerRequestId = null;
    if (isNativeCombatAuthorityResult) {
      const combatRequestKey = String(data.combatRequestId || msg.requestId || "");
      const pendingRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        "pendingCombat:" + combatRequestKey
      ).toArray()[0];
      try {
        const pending = pendingRow && typeof pendingRow.value === "string" ? JSON.parse(String(pendingRow.value)) : null;
        if (pending && String(pending.requestId) === combatRequestKey && String(pending.authorityId) === session.playerId && typeof pending.attackerId === "string") {
          combatOwnerId = pending.attackerId;
          combatOwnerRequestId = String(pending.requestId);
        }
      } catch (_) {
      }
    }
    const deferredSocketMessages = [];
    const deferredPeerMessages = [];
    const deferredRoomMessages = [];
    const deferredBroadcasts = [];
    const targetWs = ws;
    const transactionalWs = new Proxy(ws, {
      get(target, property) {
        if (property === "send") {
          return (data2) => {
            deferredSocketMessages.push(data2);
          };
        }
        const value = Reflect.get(target, property, target);
        return typeof value === "function" ? value.bind(target) : value;
      }
    });
    const room = this;
    const hadOwnBroadcast = Object.prototype.hasOwnProperty.call(room, "broadcast");
    const ownBroadcast = room.broadcast;
    const hadOwnBroadcastWithFov = Object.prototype.hasOwnProperty.call(room, "broadcastWithFOV");
    const ownBroadcastWithFov = room.broadcastWithFOV;
    const originalBroadcast = this.broadcast;
    const originalBroadcastWithFov = this.broadcastWithFOV;
    let transactionCommitted = false;
    this.nativeActionTransactionActive = true;
    this.nativeActionTransactionPeerMessages = deferredPeerMessages;
    this.nativeActionTransactionRoomMessages = deferredRoomMessages;
    room.broadcast = (message, excludeWs) => {
      deferredBroadcasts.push(() => originalBroadcast.call(this, message, excludeWs));
    };
    room.broadcastWithFOV = (senderId, eventType, actionPayload, excludeWs) => {
      const committedExcludeWs = excludeWs === transactionalWs ? targetWs : excludeWs;
      deferredBroadcasts.push(() => originalBroadcastWithFov.call(
        this,
        senderId,
        eventType,
        actionPayload,
        committedExcludeWs
      ));
    };
    try {
      storage.transactionSync(() => {
        this.handleActionInTransaction(transactionalWs, msg, session);
        this.buildSnapshotMessage(session.playerId);
      });
      transactionCommitted = true;
    } catch (error) {
      this.currentSequence = checkpoint.sequence;
      this.worldTime = checkpoint.worldTime;
      this.gameStatus = checkpoint.gameStatus;
      if (combatOwnerId && combatOwnerId !== session.playerId) {
        const failureMessage = JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: combatOwnerRequestId || msg.requestId,
          sequence: checkpoint.sequence,
          payloadJson: JSON.stringify({ error: error instanceof Error ? error.message : String(error) })
        });
        for (const peer of this.state.getWebSockets()) {
          try {
            const peerSession = peer.deserializeAttachment();
            if (peerSession?.playerId === combatOwnerId) peer.send(failureMessage);
          } catch (_) {
          }
        }
      }
      throw error;
    } finally {
      this.nativeActionTransactionActive = false;
      this.nativeActionTransactionPeerMessages = null;
      this.nativeActionTransactionRoomMessages = null;
      this.pendingCoopLifeStateReason = null;
      this.pendingCoopPublisherAuthorityReason = null;
      if (hadOwnBroadcast) room.broadcast = ownBroadcast;
      else delete room.broadcast;
      if (hadOwnBroadcastWithFov) room.broadcastWithFOV = ownBroadcastWithFov;
      else delete room.broadcastWithFOV;
    }
    if (transactionCommitted) {
      for (const data2 of deferredSocketMessages) {
        try {
          targetWs.send(data2);
        } catch (_) {
        }
      }
      for (const send of deferredPeerMessages) {
        try {
          send();
        } catch (_) {
        }
      }
      for (const send of deferredBroadcasts) {
        try {
          send();
        } catch (_) {
        }
      }
      for (const send of deferredRoomMessages) {
        try {
          send();
        } catch (_) {
        }
      }
    }
  }
  /** Queue direct sends to another player until an atomic native action commits. */
  sendRoomSocketMessage(socket, message) {
    if (this.nativeActionTransactionActive && this.nativeActionTransactionRoomMessages) {
      this.nativeActionTransactionRoomMessages.push(() => socket.send(message));
    } else {
      socket.send(message);
    }
  }
  sendNativeActionPeerMessage(peer, message) {
    if (this.nativeActionTransactionActive && this.nativeActionTransactionPeerMessages) {
      this.nativeActionTransactionPeerMessages.push(() => peer.send(message));
    } else {
      peer.send(message);
    }
  }
  /** Elect a live connected member; LOBBY elections remain unready until fresh native data is uploaded, while PLAYING requires a complete recoverable world and Hero. */
  findConnectedCoopPublisher(excludedPlayerId) {
    const levelRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "levelSnapshot:" + this.currentDepth
    ).toArray()[0];
    let level = null;
    try {
      level = levelRow && typeof levelRow.value === "string" ? JSON.parse(String(levelRow.value)) : null;
    } catch (_) {
    }
    if (this.gameStatus !== "LOBBY" && (!hasCompleteNativeLevelSnapshot(level) || Number(level.depth) !== this.currentDepth || Number(level.seed) !== this.matchSeed || Number(level.branch) !== 0)) return null;
    const liveTokens = /* @__PURE__ */ new Map();
    for (const socket of this.state.getWebSockets()) {
      try {
        const attached = socket.deserializeAttachment();
        if (!attached?.playerId || !attached.sessionToken) continue;
        const tokens = liveTokens.get(String(attached.playerId)) || /* @__PURE__ */ new Set();
        tokens.add(String(attached.sessionToken));
        liveTokens.set(String(attached.playerId), tokens);
      } catch (_) {
      }
    }
    const candidates = this.sql.exec(
      "SELECT player_id,pos,hp,ht,session_token FROM players WHERE state = 'ALIVE' AND connected = 1 ORDER BY player_id ASC"
    ).toArray();
    if (this.gameStatus === "LOBBY") {
      const ownerRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomOwnerId").toArray()[0];
      const ownerId = String(ownerRow?.value || "");
      const ownerIndex = candidates.findIndex((candidate) => String(candidate.player_id) === ownerId);
      if (ownerIndex > 0) candidates.unshift(candidates.splice(ownerIndex, 1)[0]);
    }
    for (const candidate of candidates) {
      const playerId = String(candidate.player_id || "");
      const sessionToken = String(candidate.session_token || "");
      if (!playerId || playerId === excludedPlayerId || !sessionToken || !this.isRoomMember(playerId) || this.gameStatus !== "LOBBY" && !liveTokens.get(playerId)?.has(sessionToken)) continue;
      if (this.gameStatus === "LOBBY") return playerId;
      const currentHp = Number(candidate.hp);
      const currentHt = Number(candidate.ht);
      if (!Number.isSafeInteger(currentHp) || currentHp <= 0 || !Number.isSafeInteger(currentHt) || currentHt <= 0) continue;
      const heroRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        "heroState:" + playerId
      ).toArray()[0];
      if (!heroRow || typeof heroRow.value !== "string") continue;
      let hero = null;
      try {
        hero = JSON.parse(String(heroRow.value));
      } catch (_) {
      }
      if (!hero || !isValidNativeHeroStateJson(String(heroRow.value), {
        hp: Number(candidate.hp),
        ht: Number(candidate.ht),
        pos: Number(candidate.pos),
        shielding: Number(hero.shielding)
      })) continue;
      return playerId;
    }
    return null;
  }
  /** Revoke the former publisher and require a fresh native rebase from the elected member. */
  reassignCoopPublisherAfterAuthorityLoss(excludedPlayerId, reason) {
    if (this.gameMode !== "COOP_DUNGEON" && this.gameMode !== "SURVIVAL" || !this.isRoomLifecycleEnabled() || this.gameStatus !== "PLAYING" && this.gameStatus !== "LOBBY") return null;
    const currentRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "levelPublisher"
    ).toArray()[0];
    const currentPublisherId = currentRow && typeof currentRow.value === "string" ? String(currentRow.value) : "";
    if (excludedPlayerId !== null && currentPublisherId !== excludedPlayerId) return null;
    if (excludedPlayerId === null && currentPublisherId) return null;
    const currentTerm = this.currentLevelPublisherTerm();
    if (currentTerm < 0 || currentTerm >= Number.MAX_SAFE_INTEGER) throw new Error("INVALID_LEVEL_PUBLISHER_TERM");
    const nextTerm = currentTerm + 1;
    const nextPublisherId = this.findConnectedCoopPublisher(excludedPlayerId);
    this.sql.exec(
      "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
      "levelPublisherTerm",
      String(nextTerm)
    );
    this.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisherReadyTerm");
    if (nextPublisherId) {
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "levelPublisher",
        nextPublisherId
      );
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "roomLifecycleState",
        this.gameStatus === "PLAYING" ? "RECOVERING" : "LOBBY"
      );
    } else {
      this.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisher");
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        "roomLifecycleState",
        this.gameStatus === "PLAYING" ? "SUSPENDED" : "LOBBY"
      );
    }
    return reason;
  }
  /** Record a committed Co-op life transition and fence a publisher that is no longer alive. */
  recordCoopLifeStateChange(playerId, previousState, nextState) {
    if (this.gameMode !== "COOP_DUNGEON" && this.gameMode !== "SURVIVAL" || !this.isRoomLifecycleEnabled() || previousState === nextState || !this.isRoomMember(playerId)) return;
    this.pendingCoopLifeStateReason = "PLAYER_LIFE_STATE_CHANGED";
    const publisherRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "levelPublisher"
    ).toArray()[0];
    const publisherId = publisherRow && typeof publisherRow.value === "string" ? String(publisherRow.value) : "";
    if (publisherId === playerId && nextState !== "ALIVE") {
      this.pendingCoopPublisherAuthorityReason = this.reassignCoopPublisherAfterAuthorityLoss(
        playerId,
        "PUBLISHER_LIFE_ENDED"
      );
    } else if (!publisherId && nextState === "ALIVE" && this.gameStatus === "PLAYING") {
      this.pendingCoopPublisherAuthorityReason = this.reassignCoopPublisherAfterAuthorityLoss(
        null,
        "PUBLISHER_ASSIGNED_AFTER_REVIVAL"
      );
    }
  }
  recordSurvivalDeath(playerId, previousState, previousHp, nextHp) {
    if (this.gameMode !== "SURVIVAL") return null;
    const transition = resolveSurvivalDeath(previousState, previousHp, nextHp);
    if (!transition) return null;
    this.sql.exec("UPDATE players SET deaths = deaths + 1 WHERE player_id = ?", playerId);
    return transition.state;
  }
  /** Avoid opening a nested transaction for item-claim helpers inside handleAction. */
  nativeActionTransactionStorage() {
    if (!this.nativeActionTransactionActive) return this.state.storage;
    return { transactionSync: /* @__PURE__ */ __name((callback) => callback(), "transactionSync") };
  }
  async handleReconnect(ws, msg, session) {
    try {
      const payload = typeof msg.payloadJson === "string" ? JSON.parse(msg.payloadJson) : msg.payloadJson;
      if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
        throw new Error("INVALID_RECONNECT_PAYLOAD");
      }
      const playerRow = this.sql.exec(
        "SELECT player_id,session_token,connected FROM players WHERE player_id = ?",
        session.playerId
      ).toArray();
      if (playerRow.length !== 1 || String(playerRow[0].session_token || "") !== session.sessionToken) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "SESSION_REPLACED" })
        }));
        return;
      }
      if (Number(playerRow[0].connected) !== 1) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "SESSION_NOT_ACTIVE" })
        }));
        return;
      }
      if (this.isRoomLifecycleEnabled() && !this.isRoomMember(session.playerId)) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "ROOM_MEMBERSHIP_REQUIRED" })
        }));
        return;
      }
      const lastSeq = payload.lastSequence !== void 0 ? Number(payload.lastSequence) : 0;
      const replayCursorValid = Number.isSafeInteger(lastSeq) && lastSeq >= 0 && lastSeq <= this.currentSequence;
      const gap = replayCursorValid ? this.currentSequence - lastSeq : -1;
      const publisherRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
      ).toArray()[0];
      const isCurrentPublisherReconnect = String(publisherRow?.value || "") === session.playerId;
      const usesFilteredEventVisibility = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH";
      if (replayCursorValid && !isCurrentPublisherReconnect && !usesFilteredEventVisibility && gap > 0 && gap <= 50) {
        const missingEvents = this.sql.exec(
          "SELECT sequence, sender_id, event_type, payload FROM events WHERE sequence > ? AND sequence <= ? ORDER BY sequence ASC",
          lastSeq,
          this.currentSequence
        ).toArray();
        const contiguous = missingEvents.length === gap && missingEvents.every((event, index) => Number(event.sequence) === lastSeq + index + 1);
        if (contiguous) {
          ws.send(JSON.stringify({
            protocolVersion: "1.0.0",
            messageType: "EVENT_BATCH",
            sequence: this.currentSequence,
            payloadJson: JSON.stringify(missingEvents)
          }));
          ws.send(JSON.stringify(this.levelPublisherStateMessage("RECONNECT")));
          return;
        }
      }
      ws.send(this.buildSnapshotMessage(null, this.currentDepth, false, void 0, session.playerId));
      ws.send(JSON.stringify(this.levelPublisherStateMessage("RECONNECT")));
    } catch (error) {
      const errorCode = error instanceof Error && error.message === "SNAPSHOT_TOO_LARGE" ? "SNAPSHOT_TOO_LARGE" : "INVALID_RECONNECT_PAYLOAD";
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: errorCode })
      }));
    }
  }
  async handleLevelData(ws, msg, session) {
    const level = JSON.parse(msg.payloadJson || "{}");
    const isNativeWorldMutation = level.nativeWorldMutation === true;
    const isPublisherRebase = level.publisherRebase === true;
    const authority = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'levelPublisher'`).toArray();
    const isLevelPublisher = authority.length > 0 && String(authority[0].value) === session.playerId;
    const publisherTerm = this.currentLevelPublisherTerm();
    const isRebaseGenerationValid = isPublisherRebase && isLevelPublisher && publisherTerm >= 0 && Number(level.publisherRebaseTerm) === publisherTerm && this.gameStatus === "PLAYING" && Number(level.depth) === this.currentDepth && level.nativeWorldTick !== true && !isNativeWorldMutation && this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length === 0;
    if (isPublisherRebase && !isRebaseGenerationValid) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "INVALID_PUBLISHER_REBASE_GENERATION" })
      }));
      return;
    }
    if (!isPublisherRebase && !this.isLevelPublisherReady()) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "PUBLISHER_REBASE_REQUIRED" })
      }));
      return;
    }
    if (!isLevelPublisher && !isNativeWorldMutation) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "LEVEL_PUBLISHER_ONLY" })
      }));
      return;
    }
    const width = Number(level.width), height = Number(level.height), depth = Number(level.depth);
    const pendingAtLevelDataRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
    let pendingAtLevelData = null;
    try {
      pendingAtLevelData = pendingAtLevelDataRow ? JSON.parse(String(pendingAtLevelDataRow.value)) : null;
    } catch (_) {
    }
    const isTransitionDestinationSnapshot = isPendingNativeFloorDestinationSnapshot(
      this.currentDepth,
      pendingAtLevelData,
      depth,
      level.branch,
      session.playerId
    );
    const tiles = level.tiles, transitions = level.transitions;
    const heaps = level.heaps, traps = level.traps, blobs = level.blobs, plants = level.plants;
    let mobs = level.mobs;
    const visitedPositions = level.visitedPositions, mappedPositions = level.mappedPositions;
    const size = width * height;
    const validBundle = /* @__PURE__ */ __name((value) => typeof value === "string" && value.length > 0 && value.length <= 2e5, "validBundle");
    const boundedArray = /* @__PURE__ */ __name((value, max) => Array.isArray(value) && value.length <= max, "boundedArray");
    const validPos = /* @__PURE__ */ __name((p) => Number.isInteger(p) && p >= 0 && p < size, "validPos");
    if (!hasCompleteNativeLevelSnapshot(level) || Number(level.schemaVersion) !== 1 || Number(level.branch) !== 0 || depth < 1 || depth > 100 || depth !== this.currentDepth && !isTransitionDestinationSnapshot || !Number.isInteger(width) || !Number.isInteger(height) || width < 8 || height < 8 || width > 100 || height > 100 || !Array.isArray(tiles) || tiles.length !== size || !boundedArray(transitions, 128) || !boundedArray(heaps, size) || !boundedArray(traps, size) || !boundedArray(blobs, 128) || !boundedArray(plants, size) || !boundedArray(mobs, 512) || !boundedArray(visitedPositions, size) || !boundedArray(mappedPositions, size) || typeof level.locked !== "boolean" || !["NONE", "CHASM", "WATER", "GRASS", "DARK", "LARGE", "TRAPS", "SECRETS"].includes(String(level.feeling)) || !validPos(Number(level.entrancePos)) || !validPos(Number(level.exitPos)) || !Number.isFinite(Number(level.seed)) || (typeof level.heroStateJson !== "string" || level.heroStateJson.length > 2e5)) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "INVALID_SPD_LEVEL_SNAPSHOT" })
      }));
      return;
    }
    const visitedSet = /* @__PURE__ */ new Set(), mappedSet = /* @__PURE__ */ new Set();
    for (const pos of visitedPositions) {
      if (!validPos(Number(pos)) || visitedSet.has(Number(pos))) {
        ws.send(JSON.stringify({ protocolVersion: "1.0.0", messageType: "ERROR", requestId: msg.requestId, sequence: this.currentSequence, payloadJson: JSON.stringify({ error: "INVALID_SPD_EXPLORATION" }) }));
        return;
      }
      visitedSet.add(Number(pos));
    }
    for (const pos of mappedPositions) {
      if (!validPos(Number(pos)) || mappedSet.has(Number(pos))) {
        ws.send(JSON.stringify({ protocolVersion: "1.0.0", messageType: "ERROR", requestId: msg.requestId, sequence: this.currentSequence, payloadJson: JSON.stringify({ error: "INVALID_SPD_EXPLORATION" }) }));
        return;
      }
      mappedSet.add(Number(pos));
    }
    const positions = /* @__PURE__ */ new Set();
    for (const tile of tiles) {
      const pos = Number(tile?.pos);
      if (!validPos(pos) || positions.has(pos) || !Number.isInteger(Number(tile?.terrain)) || typeof tile?.passable !== "boolean" || typeof tile?.solid !== "boolean" || typeof tile?.pit !== "boolean" || typeof tile?.losBlocking !== "boolean" || typeof tile?.flammable !== "boolean" || typeof tile?.secret !== "boolean" || typeof tile?.avoid !== "boolean" || typeof tile?.water !== "boolean" || typeof tile?.discoverable !== "boolean" || typeof tile?.openSpace !== "boolean") {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_SPD_LEVEL_TILES" })
        }));
        return;
      }
      positions.add(pos);
    }
    for (const t of transitions) {
      if (!validPos(Number(t?.pos)) || !Number.isInteger(Number(t?.targetDepth)) || !["SURFACE", "REGULAR_ENTRANCE", "REGULAR_EXIT", "BRANCH_ENTRANCE", "BRANCH_EXIT"].includes(String(t?.type))) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_SPD_TRANSITIONS" })
        }));
        return;
      }
    }
    const mobIds = /* @__PURE__ */ new Set();
    const entityIds = /* @__PURE__ */ new Set();
    for (const mob of mobs) {
      const id = Number(mob?.mobId), hp = Number(mob?.hp), ht = Number(mob?.ht);
      if (!validPos(Number(mob?.pos)) || !Number.isInteger(id) || id < 0 || mobIds.has(id) || !Number.isInteger(hp) || !Number.isInteger(ht) || hp < 0 || ht < 1 || hp > ht || !Number.isInteger(mob?.shielding) || Number(mob.shielding) < 0 || Number(mob.shielding) > 1e5 || typeof mob?.name !== "string" || !validBundle(mob?.serializedBundle) || level.nativeWorldTick === true && (!Number.isFinite(Number(mob?.baseSpeed)) || Number(mob.baseSpeed) <= 0 || Number(mob.baseSpeed) > 1e3 || !Number.isFinite(Number(mob?.effectiveSpeed)) || Number(mob.effectiveSpeed) <= 0 || Number(mob.effectiveSpeed) > 1e3 || !Number.isFinite(Number(mob?.cooldown ?? 0)) || Number(mob.cooldown ?? 0) < 0 || Number(mob.cooldown ?? 0) > 1e5) || !Array.isArray(mob?.buffs) || mob.buffs.length > 256 || mob.buffs.some((buff) => !validBundle(buff?.serializedBundle) || !Number.isFinite(Number(buff?.cooldown)) || Number(buff.cooldown) < 0 || Number(buff.cooldown) > 1e5)) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_SPD_MOBS" })
        }));
        return;
      }
      mobIds.add(id);
      if (mob?.entityId != null && String(mob.entityId).length > 0) {
        const entityId = String(mob.entityId);
        if (entityId.length < 8 || entityId.length > 80 || entityIds.has(entityId)) {
          ws.send(JSON.stringify({
            protocolVersion: "1.0.0",
            messageType: "ERROR",
            requestId: msg.requestId,
            sequence: this.currentSequence,
            payloadJson: JSON.stringify({ error: "INVALID_SPD_ENTITY_IDS" })
          }));
          return;
        }
        entityIds.add(entityId);
      }
    }
    const invalidObjects = !isValidNativeFloorItemIdentitySet(heaps) || heaps.some((heap) => !validPos(Number(heap?.pos)) || !["HEAP", "FOR_SALE", "CHEST", "LOCKED_CHEST", "CRYSTAL_CHEST", "TOMB", "SKELETON", "REMAINS"].includes(String(heap?.type)) || !Array.isArray(heap?.items) || heap.items.length > 512 || heap.items.some((item) => !validBundle(item?.serializedBundle) || !Number.isInteger(Number(item?.quantity)) || Number(item.quantity) < 1 || Number(item.quantity) > 1e5)) || traps.some((trap) => !validPos(Number(trap?.pos)) || !validBundle(trap?.serializedBundle)) || plants.some((plant) => !validPos(Number(plant?.pos)) || !validBundle(plant?.serializedBundle)) || blobs.some((blob) => typeof blob?.className !== "string" || !validBundle(blob?.serializedBundle) || !Number.isFinite(Number(blob?.cooldown)) || Number(blob.cooldown) < 0 || Number(blob.cooldown) > 1e5);
    if (invalidObjects) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "INVALID_SPD_LEVEL_ENTITIES" })
      }));
      return;
    }
    const previousSnapshotRow = this.sql.exec(
      `SELECT value FROM room_meta WHERE key = ?`,
      `levelSnapshot:${depth}`
    ).toArray()[0];
    let previousSnapshot = {};
    try {
      previousSnapshot = previousSnapshotRow && typeof previousSnapshotRow.value === "string" ? JSON.parse(String(previousSnapshotRow.value)) : {};
    } catch (_) {
      previousSnapshot = {};
    }
    const storedTurnRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeWorldTurnCounter").toArray()[0];
    const storedTurnCounter = Math.max(
      0,
      Number.isSafeInteger(Number(storedTurnRow?.value)) ? Number(storedTurnRow.value) : 0,
      Number.isSafeInteger(Number(previousSnapshot.nativeWorldTurnCounter)) ? Number(previousSnapshot.nativeWorldTurnCounter) : 0
    );
    let verifiedMutationHeroStateJson = null;
    let verifiedMutationAction = "";
    let verifiedMutationFrom = -1;
    let verifiedMutationTargetPos = -1;
    let verifiedMutationDetails = null;
    let verifiedMutationRequestId = "";
    if (isNativeWorldMutation) {
      const mutationAction = String(level.nativeMutationAction || "");
      const mutationRequestId = String(level.nativeMutationRequestId || "");
      const mutationFrom = level.nativeMutationFrom;
      const mutationTarget = level.nativeMutationTargetPos;
      const transitionAlreadyPending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
      const acceptedRow = mutationRequestId.length > 0 ? this.sql.exec("SELECT player_id,result_json FROM processed_actions WHERE request_id = ?", mutationRequestId).toArray()[0] : null;
      let accepted = null;
      try {
        accepted = acceptedRow ? JSON.parse(String(acceptedRow.result_json)) : null;
      } catch (_) {
      }
      const expectedEvent = mutationAction === "MOVE" ? "MOVE_INTENT_ACCEPTED" : mutationAction === "PICKUP" ? "ITEM_PICKUP_INTENT_ACCEPTED" : "WORLD_ACTION_RESOLVED";
      const acceptedPayload = accepted?.action;
      const mutationDetails = level.nativeMutationDetails || null;
      const mutationLockKey = "nativeMutationPending:" + session.playerId;
      const mutationLockRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", mutationLockKey).toArray()[0];
      const mutationLockMatches = !requiresNativeMutationSnapshot(mutationAction) || classifyNativeMutationLock(mutationLockRow?.value, session.playerId, mutationRequestId, mutationAction) === "OWNED";
      const hasItemClaim = mutationAction === "PICKUP" || mutationAction === "BUY" || mutationAction === "BUYBACK";
      const claimHeapId = mutationAction === "BUYBACK" ? mutationDetails?.shopEntityId : mutationDetails?.heapId;
      const claimItemId = mutationAction === "BUYBACK" ? mutationDetails?.buybackItemId : mutationDetails?.itemId;
      const pickupClaim = hasItemClaim && mutationDetails ? this.sql.exec(
        "SELECT claimed_by,request_id FROM claimed_item_instances WHERE depth = ? AND branch = ? AND heap_id = ? AND item_id = ?",
        depth,
        Number(level.branch),
        String(claimHeapId || ""),
        String(claimItemId || "")
      ).toArray()[0] : null;
      const chestClaim = mutationAction === "OPEN_CHEST" && mutationDetails ? this.sql.exec(
        "SELECT claimed_by,request_id FROM claimed_chest_instances WHERE depth = ? AND heap_id = ?",
        depth,
        String(mutationDetails.heapId || "")
      ).toArray()[0] : null;
      const playerRow = this.sql.exec("SELECT pos,hp,ht,state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
      const trustedHeroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
      let reportedHero = null;
      try {
        reportedHero = JSON.parse(String(level.heroStateJson || ""));
      } catch (_) {
      }
      const actionWasAccepted = !!acceptedRow && String(acceptedRow.player_id) === session.playerId && accepted?.status === "ACCEPTED" && accepted?.eventType === expectedEvent && (mutationAction === "MOVE" ? acceptedPayload?.playerId === session.playerId && acceptedPayload?.from === mutationFrom && acceptedPayload?.pos === mutationTarget : acceptedPayload?.playerId === session.playerId && acceptedPayload?.actionType === mutationAction && acceptedPayload?.from === mutationFrom && acceptedPayload?.targetPos === mutationTarget && (mutationAction !== "PICKUP" || mutationDetails != null && pickupClaim && acceptedPayload?.branch === Number(level.branch) && String(pickupClaim.claimed_by) === session.playerId && String(pickupClaim.request_id) === mutationRequestId && acceptedPayload?.heapId === mutationDetails.heapId && acceptedPayload?.itemId === mutationDetails.itemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.expectedQuantity === mutationDetails.expectedQuantity && acceptedPayload?.stackable === mutationDetails.stackable) && (mutationAction !== "OPEN_CHEST" || mutationDetails != null && chestClaim && String(chestClaim.claimed_by) === session.playerId && String(chestClaim.request_id) === mutationRequestId && acceptedPayload?.heapId === mutationDetails.heapId && acceptedPayload?.heapType === mutationDetails.heapType) && (mutationAction !== "EQUIP" && mutationAction !== "UNEQUIP" || mutationDetails != null && acceptedPayload?.itemId === mutationDetails.itemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.expectedEquipped === mutationDetails.expectedEquipped) && (mutationAction !== "BUY" || mutationDetails != null && pickupClaim && acceptedPayload?.branch === Number(level.branch) && String(pickupClaim.claimed_by) === session.playerId && String(pickupClaim.request_id) === mutationRequestId && acceptedPayload?.heapId === mutationDetails.heapId && acceptedPayload?.itemId === mutationDetails.itemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.expectedQuantity === mutationDetails.expectedQuantity && acceptedPayload?.price === mutationDetails.price && acceptedPayload?.resultItemId === mutationDetails.resultItemId && acceptedPayload?.resultHeapId === mutationDetails.resultHeapId && acceptedPayload?.acquiredByInventory === mutationDetails.acquiredByInventory) && (mutationAction !== "BUYBACK" || mutationDetails != null && pickupClaim && String(pickupClaim.claimed_by) === session.playerId && String(pickupClaim.request_id) === mutationRequestId && acceptedPayload?.shopEntityId === mutationDetails.shopEntityId && acceptedPayload?.buybackItemId === mutationDetails.buybackItemId && acceptedPayload?.buybackItemClass === mutationDetails.buybackItemClass && acceptedPayload?.buybackQuantity === mutationDetails.buybackQuantity && acceptedPayload?.price === mutationDetails.price && acceptedPayload?.resultItemId === mutationDetails.resultItemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.itemLevel === mutationDetails.itemLevel && acceptedPayload?.cursed === mutationDetails.cursed && acceptedPayload?.cursedKnown === mutationDetails.cursedKnown && acceptedPayload?.stackable === mutationDetails.stackable && acceptedPayload?.nativeValue === mutationDetails.nativeValue && acceptedPayload?.nativeUnitValue === mutationDetails.nativeUnitValue && acceptedPayload?.resultItemBundle === mutationDetails.resultItemBundle) && (mutationAction !== "SELL" || mutationDetails != null && acceptedPayload?.shopEntityId === mutationDetails.shopEntityId && acceptedPayload?.sourceItemLevel === mutationDetails.sourceItemLevel && acceptedPayload?.sourceCursed === mutationDetails.sourceCursed && acceptedPayload?.sourceCursedKnown === mutationDetails.sourceCursedKnown && acceptedPayload?.sourceItemId === mutationDetails.sourceItemId && acceptedPayload?.resultItemId === mutationDetails.resultItemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.sourceQuantityBefore === mutationDetails.sourceQuantityBefore && acceptedPayload?.soldQuantity === mutationDetails.soldQuantity && acceptedPayload?.sourceNativeValue === mutationDetails.sourceNativeValue && acceptedPayload?.sourceNativeUnitValue === mutationDetails.sourceNativeUnitValue && acceptedPayload?.price === mutationDetails.price && acceptedPayload?.stackable === mutationDetails.stackable && acceptedPayload?.resultItemBundle === mutationDetails.resultItemBundle && acceptedPayload?.resultItemLevel === mutationDetails.resultItemLevel && acceptedPayload?.resultCursed === mutationDetails.resultCursed && acceptedPayload?.resultCursedKnown === mutationDetails.resultCursedKnown && acceptedPayload?.resultNativeValue === mutationDetails.resultNativeValue && acceptedPayload?.resultNativeUnitValue === mutationDetails.resultNativeUnitValue) && (mutationAction !== "DROP" || mutationDetails != null && acceptedPayload?.heapId === mutationDetails.heapId && acceptedPayload?.itemId === mutationDetails.itemId && acceptedPayload?.resultItemId === mutationDetails.resultItemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.expectedQuantity === mutationDetails.expectedQuantity && acceptedPayload?.sourceQuantityBefore === mutationDetails.sourceQuantityBefore && acceptedPayload?.stackable === mutationDetails.stackable) && (mutationAction !== "USE_ITEM" || mutationDetails != null && acceptedPayload?.itemId === mutationDetails.itemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.itemAction === mutationDetails.itemAction && acceptedPayload?.expectedQuantity === mutationDetails.expectedQuantity && acceptedPayload?.sourceQuantityBefore === mutationDetails.sourceQuantityBefore && acceptedPayload?.stackable === mutationDetails.stackable) && (mutationAction !== "THROW" || mutationDetails != null && acceptedPayload?.itemId === mutationDetails.itemId && acceptedPayload?.itemClass === mutationDetails.itemClass && acceptedPayload?.heapId === mutationDetails.heapId && acceptedPayload?.resultItemId === mutationDetails.resultItemId && acceptedPayload?.expectedQuantity === mutationDetails.expectedQuantity && acceptedPayload?.sourceQuantityBefore === mutationDetails.sourceQuantityBefore && acceptedPayload?.stackable === mutationDetails.stackable) && (mutationAction !== "ALCHEMY" || mutationDetails != null && acceptedPayload?.resultNativeValue === mutationDetails.resultNativeValue && acceptedPayload?.resultNativeUnitValue === mutationDetails.resultNativeUnitValue && sameNativeItemValue(acceptedPayload?.ingredients, mutationDetails.ingredients) && acceptedPayload?.alchemyEnergyBefore === mutationDetails.alchemyEnergyBefore && acceptedPayload?.alchemyEnergyAfter === mutationDetails.alchemyEnergyAfter && acceptedPayload?.resultItemId === mutationDetails.resultItemId && acceptedPayload?.resultItemClass === mutationDetails.resultItemClass && acceptedPayload?.resultQuantity === mutationDetails.resultQuantity && acceptedPayload?.resultStackable === mutationDetails.resultStackable && acceptedPayload?.resultLocation === mutationDetails.resultLocation && acceptedPayload?.resultHeapId === mutationDetails.resultHeapId) && (mutationAction !== "USE_ABILITY" || mutationDetails != null && acceptedPayload?.abilityClass === mutationDetails.abilityClass && acceptedPayload?.armorItemId === mutationDetails.armorItemId && acceptedPayload?.armorClass === mutationDetails.armorClass && acceptedPayload?.armorChargeBefore === mutationDetails.armorChargeBefore && acceptedPayload?.armorChargeAfter === mutationDetails.armorChargeAfter && acceptedPayload?.armorChargeUse === mutationDetails.armorChargeUse && Math.abs(Number(acceptedPayload?.engineActionCost) - (String(mutationDetails.abilityClass) === NATIVE_ENDURE_ABILITY ? 3 : 1)) <= 0.05));
      const previousMutationHero = (() => {
        try {
          return JSON.parse(String(trustedHeroRow?.value || ""));
        } catch (_) {
          return null;
        }
      })();
      const mutationExpectedPos = mutationAction === "MOVE" ? Number(mutationTarget) : Number(playerRow?.pos);
      const previousTargetTerrain = Number(previousSnapshot?.tiles?.find((tile) => tile?.pos === Number(mutationTarget))?.terrain);
      const submittedTargetTerrain = Number(level.tiles?.find((tile) => tile?.pos === Number(mutationTarget))?.terrain);
      const consumedNativeWell = mutationAction === "MOVE" && previousTargetTerrain === 24 && submittedTargetTerrain === 3;
      const pickupDewdrop = mutationAction === "PICKUP" && String(mutationDetails?.itemClass || "").endsWith(".Dewdrop");
      const maxDewEffect = pickupDewdrop ? Math.round(Number(playerRow?.ht) * 0.05) : 0;
      const useItemDetails = mutationAction === "USE_ITEM" ? mutationDetails : null;
      const useItemStrength = !!useItemDetails && useItemDetails.itemAction === "DRINK" && String(useItemDetails.itemClass || "") === "com.shatteredpixel.shatteredpixeldungeon.items.potions.PotionOfStrength";
      const heroHpValid = mutationAction === "MOVE" || mutationAction === "PICKUP" ? Number.isInteger(reportedHero?.hp) && (reportedHero.hp <= Number(playerRow?.hp) || pickupDewdrop && reportedHero.hp <= Number(playerRow?.hp) + maxDewEffect && reportedHero.hp <= Number(reportedHero.ht) || mutationAction === "MOVE" && consumedNativeWell && reportedHero.hp <= Number(reportedHero.ht)) : Number(reportedHero?.hp) === Number(playerRow?.hp);
      const heroStateValid = !!playerRow && String(playerRow.state) === "ALIVE" && !!reportedHero && Number(reportedHero.pos) === mutationExpectedPos && heroHpValid && Number(reportedHero.ht) === Number(playerRow.ht) && (mutationAction === "MOVE" || mutationAction === "PICKUP" ? !!previousMutationHero && (reportedHero.shielding <= Number(previousMutationHero.shielding) || mutationAction === "MOVE" && consumedNativeWell || pickupDewdrop && reportedHero.shielding <= Number(previousMutationHero.shielding) + maxDewEffect) : mutationAction === "USE_ITEM" && useItemDetails ? Number.isInteger(reportedHero.shielding) && reportedHero.shielding >= 0 && reportedHero.shielding <= Number(previousMutationHero?.shielding || 0) + (String(useItemDetails.itemClass || "") === "com.shatteredpixel.shatteredpixeldungeon.items.potions.exotic.PotionOfShielding" ? Math.floor(0.6 * Number(reportedHero.ht) + 10) : 0) : !!previousMutationHero && reportedHero.shielding === Number(previousMutationHero.shielding)) && isValidNativeHeroStateJson(String(level.heroStateJson || ""), {
        hp: Number(reportedHero.hp),
        ht: Number(reportedHero.ht),
        pos: mutationExpectedPos,
        shielding: Number(reportedHero.shielding)
      });
      if (depth !== this.currentDepth || transitionAlreadyPending || !actionWasAccepted || !trustedHeroRow || !mutationLockMatches || !heroStateValid || requiresNativeMutationSnapshot(mutationAction) && !isValidNativeMutationActionCost(trustedHeroRow.value, level.heroStateJson, accepted?.actionCost) || !isValidNativeWorldMutation(
        previousSnapshot,
        level,
        mutationAction,
        mutationFrom,
        mutationTarget,
        trustedHeroRow.value,
        acceptedPayload
      )) {
        if ((mutationAction === "PICKUP" || mutationAction === "BUY" || mutationAction === "BUYBACK") && mutationDetails) this.sql.exec(
          "DELETE FROM claimed_item_instances WHERE depth = ? AND branch = ? AND heap_id = ? AND item_id = ? AND claimed_by = ? AND request_id = ?",
          depth,
          Number(level.branch),
          String((mutationAction === "BUYBACK" ? mutationDetails.shopEntityId : mutationDetails.heapId) || ""),
          String((mutationAction === "BUYBACK" ? mutationDetails.buybackItemId : mutationDetails.itemId) || ""),
          session.playerId,
          mutationRequestId
        );
        if (mutationAction === "OPEN_CHEST" && mutationDetails) this.sql.exec(
          "DELETE FROM claimed_chest_instances WHERE depth = ? AND heap_id = ? AND claimed_by = ? AND request_id = ?",
          depth,
          String(mutationDetails.heapId || ""),
          session.playerId,
          mutationRequestId
        );
        const activeMutationLock = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", mutationLockKey).toArray()[0];
        if (isNativeMutationLockForRequest(activeMutationLock?.value, session.playerId, mutationRequestId, mutationAction)) {
          this.sql.exec("DELETE FROM room_meta WHERE key = ?", mutationLockKey);
        }
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_NATIVE_WORLD_MUTATION" })
        }));
        return;
      }
      const merged = mergeNativeHeroState(
        String(trustedHeroRow.value),
        String(level.heroStateJson),
        {
          hp: Number(reportedHero.hp),
          ht: Number(playerRow.ht),
          pos: mutationExpectedPos,
          shielding: Number(reportedHero.shielding)
        },
        nativeBuffSnapshotFromHeroState(String(level.heroStateJson)),
        false,
        false,
        mutationAction !== "PICKUP" && mutationAction !== "DROP" && mutationAction !== "BUY" && mutationAction !== "BUYBACK" && mutationAction !== "SELL" && mutationAction !== "USE_ITEM" && mutationAction !== "THROW" && mutationAction !== "ALCHEMY" && mutationAction !== "USE_ABILITY",
        mutationAction === "MOVE"
      );
      if (merged == null) {
        if ((mutationAction === "PICKUP" || mutationAction === "BUY" || mutationAction === "BUYBACK") && mutationDetails) this.sql.exec(
          "DELETE FROM claimed_item_instances WHERE depth = ? AND branch = ? AND heap_id = ? AND item_id = ? AND claimed_by = ? AND request_id = ?",
          depth,
          Number(level.branch),
          String((mutationAction === "BUYBACK" ? mutationDetails.shopEntityId : mutationDetails.heapId) || ""),
          String((mutationAction === "BUYBACK" ? mutationDetails.buybackItemId : mutationDetails.itemId) || ""),
          session.playerId,
          mutationRequestId
        );
        if (mutationAction === "OPEN_CHEST" && mutationDetails) this.sql.exec(
          "DELETE FROM claimed_chest_instances WHERE depth = ? AND heap_id = ? AND claimed_by = ? AND request_id = ?",
          depth,
          String(mutationDetails.heapId || ""),
          session.playerId,
          mutationRequestId
        );
        const activeMutationLock = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", mutationLockKey).toArray()[0];
        if (isNativeMutationLockForRequest(activeMutationLock?.value, session.playerId, mutationRequestId, mutationAction)) {
          this.sql.exec("DELETE FROM room_meta WHERE key = ?", mutationLockKey);
        }
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_NATIVE_HERO_MUTATION" })
        }));
        return;
      }
      const mergedHero = JSON.parse(merged);
      mergedHero.cooldown = reportedHero.cooldown;
      if (["MOVE", "UNLOCK", "OPEN_CHEST", "INTERACT", "PICKUP"].includes(mutationAction)) {
        for (const field of ["notesBundle", "ironKeyCount", "crystalKeyCount", "wornKeyCount", "goldenKeyCount"]) {
          if (reportedHero[field] !== void 0) mergedHero[field] = reportedHero[field];
        }
      }
      if (reportedHero.questStateBundle !== void 0 && mutationAction !== "MOVE") {
        mergedHero.questStateBundle = reportedHero.questStateBundle;
      }
      if (reportedHero.potionStatusBundle !== void 0 && mutationAction === "USE_ITEM") {
        mergedHero.potionStatusBundle = reportedHero.potionStatusBundle;
      }
      if (reportedHero.scrollStatusBundle !== void 0 && mutationAction === "USE_ITEM") {
        mergedHero.scrollStatusBundle = reportedHero.scrollStatusBundle;
      }
      if (mutationAction === "USE_ITEM") {
        const itemStatus = mergeNativeItemStatusState(
          trustedHeroRow.value,
          level.heroStateJson,
          String(mutationDetails?.itemAction || ""),
          String(mutationDetails?.itemClass || "")
        );
        if (itemStatus) Object.assign(mergedHero, itemStatus);
      }
      if (mutationAction === "INTERACT" || mutationAction === "MINE" || mutationAction === "PICKUP" || mutationAction === "DROP" || mutationAction === "EQUIP" || mutationAction === "UNEQUIP" || mutationAction === "BUY" || mutationAction === "BUYBACK" || mutationAction === "SELL" || mutationAction === "USE_ITEM" || mutationAction === "THROW" || mutationAction === "ALCHEMY" || mutationAction === "USE_ABILITY") {
        mergedHero.inventoryBundle = reportedHero.inventoryBundle;
        mergedHero.inventoryItemsJson = reportedHero.inventoryItemsJson;
        mergedHero.nativeItemEconomyJson = reportedHero.nativeItemEconomyJson;
        mergedHero.gold = reportedHero.gold;
        if (mutationAction === "ALCHEMY" || mutationAction === "PICKUP" && String(mutationDetails?.itemClass || "").endsWith(".EnergyCrystal")) {
          mergedHero.alchemyEnergy = reportedHero.alchemyEnergy;
        }
        if (mutationAction === "USE_ABILITY" || mutationAction === "USE_ITEM" && useItemStrength) {
          mergedHero.combatBundle = reportedHero.combatBundle;
        }
        if (typeof reportedHero.quickslotsJson === "string" && parseNativeQuickslotIndex(reportedHero) != null) {
          mergedHero.quickslotsJson = reportedHero.quickslotsJson;
        }
      }
      verifiedMutationHeroStateJson = JSON.stringify(mergedHero);
      verifiedMutationAction = mutationAction;
      verifiedMutationFrom = Number(mutationFrom);
      verifiedMutationTargetPos = Number(mutationTarget);
      verifiedMutationDetails = mutationDetails;
      verifiedMutationRequestId = mutationRequestId;
      const submittedMobs = Array.isArray(level.mobs) ? level.mobs : [];
      mobs = Array.isArray(previousSnapshot.mobs) ? previousSnapshot.mobs.map((previousMob) => {
        if (mutationAction === "INTERACT" && Number(previousMob?.pos) === Number(mutationTarget)) {
          const submittedMob = submittedMobs.find((candidate) => String(candidate?.entityId || "") === String(previousMob?.entityId || ""));
          if (submittedMob && typeof submittedMob.serializedBundle === "string") {
            return { ...previousMob, serializedBundle: submittedMob.serializedBundle };
          }
        }
        if ((mutationAction === "SELL" || mutationAction === "BUYBACK") && String(previousMob?.entityId || "") === String(mutationDetails?.shopEntityId || "")) {
          const submittedMob = submittedMobs.find((candidate) => String(candidate?.entityId || "") === String(previousMob?.entityId || ""));
          if (submittedMob && typeof submittedMob.serializedBundle === "string" && Array.isArray(submittedMob.buybackItems)) {
            return {
              ...previousMob,
              serializedBundle: submittedMob.serializedBundle,
              buybackItems: submittedMob.buybackItems,
              shopkeeperTurnsSinceHarmed: submittedMob.shopkeeperTurnsSinceHarmed
            };
          }
        }
        return previousMob;
      }) : [];
      level.mobs = mobs;
      level.heroStateJson = String(previousSnapshot.heroStateJson || "");
      delete level.nativeWorldMutation;
      delete level.nativeMutationAction;
      delete level.nativeMutationRequestId;
      delete level.nativeMutationFrom;
      delete level.nativeMutationTargetPos;
      delete level.nativeMutationDetails;
    }
    const isNativeWorldTurn = level.nativeWorldTick === true;
    if (this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0 && (isNativeWorldTurn || isNativeWorldMutation)) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "TRANSITION_PENDING" })
      }));
      return;
    }
    if (isPublisherRebase) {
      const trustedHeroRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        "heroState:" + session.playerId
      ).toArray()[0];
      const livePlayerIds = this.connectedPlayerIds();
      const playerRows = this.sql.exec(
        "SELECT player_id FROM players WHERE connected = 1 ORDER BY player_id ASC"
      ).toArray();
      const playerHeroStates = [];
      let emptyRemoteHeroCount = 0;
      let publisherHeroStateSetComplete = false;
      for (const player of playerRows) {
        const playerId = String(player.player_id || "");
        if (!playerId || !livePlayerIds.has(playerId)) continue;
        const heroRow = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = ?",
          "heroState:" + playerId
        ).toArray()[0];
        if (!heroRow || typeof heroRow.value !== "string") {
          if (playerId === session.playerId) publisherHeroStateSetComplete = false;
          else emptyRemoteHeroCount++;
          continue;
        }
        playerHeroStates.push({ playerId, heroStateJson: String(heroRow.value) });
        if (playerId === session.playerId) publisherHeroStateSetComplete = true;
      }
      if (!trustedHeroRow || !publisherHeroStateSetComplete || !isValidNativePublisherRebase(
        previousSnapshot,
        level,
        session.playerId,
        trustedHeroRow.value,
        playerHeroStates,
        emptyRemoteHeroCount
      )) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_PUBLISHER_REBASE_SNAPSHOT" })
        }));
        return;
      }
    }
    if (isNativeWorldTurn) {
      const trustedTurnHeroRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        "heroState:" + session.playerId
      ).toArray()[0];
      const turnPlayerRow = this.sql.exec(
        "SELECT pos,hp,ht,state FROM players WHERE player_id = ?",
        session.playerId
      ).toArray()[0];
      let trustedTurnHero = null;
      try {
        trustedTurnHero = JSON.parse(String(trustedTurnHeroRow?.value || ""));
      } catch (_) {
      }
      const mobBuffOwnerValid = String(level.nativeWorldActorKind || "") !== "MOB_BUFF" || !!trustedTurnHero && !!turnPlayerRow && String(turnPlayerRow.state) === "ALIVE" && Number(trustedTurnHero.hp) === Number(turnPlayerRow.hp) && Number(trustedTurnHero.ht) === Number(turnPlayerRow.ht) && Number(trustedTurnHero.pos) === Number(turnPlayerRow.pos);
      if (!mobBuffOwnerValid || !isValidNativeWorldTurnSnapshot(
        previousSnapshot,
        level,
        storedTurnCounter,
        this.currentDepth,
        trustedTurnHeroRow?.value
      )) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_OR_REPLAYED_NATIVE_WORLD_TURN" })
        }));
        return;
      }
    }
    if (!isNativeWorldTurn && Number(level.nativeWorldTurnCounter ?? 0) !== storedTurnCounter) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "UNMARKED_NATIVE_WORLD_TURN" })
      }));
      return;
    }
    const transitionPendingRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
    let transitionPending = null;
    if (transitionPendingRow) {
      try {
        transitionPending = JSON.parse(String(transitionPendingRow.value));
      } catch (_) {
      }
      const validFallDestination = transitionPending?.transitionType === "FALL" && isValidNativeFallDestinationSnapshot(level);
      const validStairDestination = transitionPending?.transitionType !== "FALL" && Array.isArray(transitions) && transitions.filter((transition) => String(transition?.type) === String(transitionPending.targetType) && Number.isInteger(transition?.pos)).length === 1;
      if (!transitionPending || transitionPending.fromDepth !== this.currentDepth || transitionPending.depth !== depth || transitionPending.snapshotReady === true || !isTransitionDestinationSnapshot || !validFallDestination && !validStairDestination) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_TRANSITION_DESTINATION_SNAPSHOT" })
        }));
        return;
      }
    }
    assignStableEntityIds(mobs, Array.isArray(previousSnapshot.mobs) ? previousSnapshot.mobs : []);
    level.mobs = mobs;
    const storage = this.state.storage;
    if (!storage || typeof storage.transactionSync !== "function") {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "STORAGE_TRANSACTION_UNAVAILABLE" })
      }));
      return;
    }
    const sequenceBeforeCommit = this.currentSequence;
    const worldTimeBeforeCommit = this.worldTime;
    let transitionPendingNow = null;
    let publisherRecovered = false;
    let competitiveRespawnPlayerId = null;
    let nativeLifeStateTransition = null;
    try {
      storage.transactionSync(() => {
        this.sql.exec(`DELETE FROM level_tiles WHERE depth = ?`, depth);
        this.sql.exec(`DELETE FROM level_transitions WHERE depth = ?`, depth);
        this.sql.exec(`DELETE FROM mobs WHERE depth = ?`, depth);
        this.sql.exec(
          `INSERT INTO levels (depth,width,height,entrance_pos,exit_pos,seed) VALUES (?,?,?,?,?,?)
              ON CONFLICT(depth) DO UPDATE SET width=excluded.width,height=excluded.height,
              entrance_pos=excluded.entrance_pos,exit_pos=excluded.exit_pos,seed=excluded.seed`,
          depth,
          width,
          height,
          Number(level.entrancePos),
          Number(level.exitPos),
          Number(level.seed) || this.matchSeed
        );
        if (isPublisherRebase) {
          delete level.publisherRebase;
          delete level.publisherRebaseTerm;
        }
        this.sql.exec(
          `INSERT INTO room_meta (key,value) VALUES (?,?)
              ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
          `levelSnapshot:${depth}`,
          JSON.stringify(level)
        );
        if (isPublisherRebase) {
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "levelPublisherReadyTerm",
            String(publisherTerm)
          );
          if (this.isRoomLifecycleEnabled() && this.gameMode === "COOP_DUNGEON") {
            const roomStatusRow = this.sql.exec(
              "SELECT value FROM room_meta WHERE key = ?",
              "roomLifecycleState"
            ).toArray()[0];
            if (String(roomStatusRow?.value || "") === "RECOVERING") {
              this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "roomLifecycleState",
                "PLAYING"
              );
              publisherRecovered = true;
            }
          }
        }
        const heroStateToStore = verifiedMutationHeroStateJson || level.heroStateJson;
        if (typeof heroStateToStore === "string" && heroStateToStore.length <= 2e5) {
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "heroState:" + session.playerId,
            heroStateToStore
          );
          let storedHero = null;
          try {
            storedHero = JSON.parse(heroStateToStore);
          } catch (_) {
          }
          if (storedHero && Number.isInteger(storedHero.hp) && Number.isInteger(storedHero.ht) && Number.isInteger(storedHero.pos)) {
            if (isNativeWorldMutation) {
              const previousPlayer = this.sql.exec(
                "SELECT state,hp FROM players WHERE player_id = ?",
                session.playerId
              ).toArray()[0];
              const previousState = String(previousPlayer?.state || "ALIVE");
              const previousHp = Number(previousPlayer?.hp);
              const survivalNextState = this.recordSurvivalDeath(session.playerId, previousState, previousHp, Number(storedHero.hp));
              const competitiveDeath = this.recordCompetitiveDeath(
                session.playerId,
                previousState,
                previousHp,
                Number(storedHero.hp),
                null
              );
              const coopNextState = this.gameMode === "COOP_DUNGEON" ? coopDeathStateFromHeroStateJson(heroStateToStore) : null;
              const nextState = Number(storedHero.hp) > 0 ? "ALIVE" : coopNextState || competitiveDeath?.state || survivalNextState || "DEAD";
              if (!competitiveDeath && !survivalNextState && previousState === "ALIVE" && Number(storedHero.hp) <= 0 && (nextState === "DEAD" || nextState === "SPECTATOR")) {
                this.sql.exec("UPDATE players SET deaths = deaths + 1 WHERE player_id = ?", session.playerId);
              }
              this.sql.exec(
                "UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?",
                storedHero.hp,
                storedHero.ht,
                storedHero.pos,
                nextState,
                session.playerId
              );
              nativeLifeStateTransition = previousState !== nextState ? { previousState, nextState } : null;
              if (competitiveDeath?.respawnId) competitiveRespawnPlayerId = session.playerId;
              if ((this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") && previousState !== nextState) {
                this.recordCoopLifeStateChange(session.playerId, previousState, nextState);
              }
            } else {
              this.sql.exec(
                "UPDATE players SET hp = ?, ht = ?, pos = ? WHERE player_id = ?",
                storedHero.hp,
                storedHero.ht,
                storedHero.pos,
                session.playerId
              );
            }
          }
        }
        for (const t of tiles) {
          this.sql.exec(
            `INSERT INTO level_tiles (depth,pos,terrain,passable,solid,pit,los_blocking) VALUES (?,?,?,?,?,?,?)`,
            depth,
            Number(t.pos),
            String(Number(t.terrain)),
            t.passable ? 1 : 0,
            t.solid ? 1 : 0,
            t.pit ? 1 : 0,
            t.losBlocking ? 1 : 0
          );
        }
        for (const t of transitions) {
          const type = String(t.type).endsWith("EXIT") ? "EXIT" : "ENTRANCE";
          this.sql.exec(
            `INSERT INTO level_transitions (transition_id,depth,pos,type,target_depth) VALUES (?,?,?,?,?)`,
            `spd_${depth}_${Number(t.pos)}_${String(t.type)}`,
            depth,
            Number(t.pos),
            type,
            Number(t.targetDepth)
          );
        }
        for (const m of mobs) {
          const initialCooldown = Math.max(0, Math.min(1e5, Number(m.cooldown) || 0));
          const nativeState = String(m.state || "WANDERING").slice(0, 40);
          this.sql.exec(
            `INSERT OR REPLACE INTO mobs (mob_id,depth,name,pos,hp,ht,str,dmg_max,next_act_at,state)
                VALUES (?,?,?,?,?,?,8,6,?,?)`,
            Number(m.mobId),
            depth,
            String(m.name).slice(0, 80),
            Number(m.pos),
            Number(m.hp),
            Math.max(1, Number(m.ht)),
            this.worldTime + initialCooldown,
            nativeState
          );
        }
        if (isNativeWorldMutation) {
          const committedMutationLock = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeMutationPending:" + session.playerId).toArray()[0];
          if (isNativeMutationLockForRequest(
            committedMutationLock?.value,
            session.playerId,
            verifiedMutationRequestId,
            verifiedMutationAction
          )) {
            this.sql.exec("DELETE FROM room_meta WHERE key = ?", "nativeMutationPending:" + session.playerId);
          }
          if ((verifiedMutationAction === "PICKUP" || verifiedMutationAction === "BUY" || verifiedMutationAction === "BUYBACK") && verifiedMutationDetails) this.sql.exec(
            "DELETE FROM claimed_item_instances WHERE depth = ? AND branch = ? AND heap_id = ? AND item_id = ? AND claimed_by = ? AND request_id = ?",
            depth,
            Number(level.branch),
            String((verifiedMutationAction === "BUYBACK" ? verifiedMutationDetails.shopEntityId : verifiedMutationDetails.heapId) || ""),
            String((verifiedMutationAction === "BUYBACK" ? verifiedMutationDetails.buybackItemId : verifiedMutationDetails.itemId) || ""),
            session.playerId,
            verifiedMutationRequestId
          );
          if (verifiedMutationAction === "OPEN_CHEST" && verifiedMutationDetails) this.sql.exec(
            "DELETE FROM claimed_chest_instances WHERE depth = ? AND heap_id = ? AND claimed_by = ? AND request_id = ?",
            depth,
            String(verifiedMutationDetails.heapId || ""),
            session.playerId,
            verifiedMutationRequestId
          );
          this.currentSequence++;
          const mutationEvent = {
            action: verifiedMutationAction || "WORLD",
            playerId: session.playerId,
            depth,
            from: verifiedMutationFrom,
            targetPos: verifiedMutationTargetPos
          };
          this.sql.exec(
            "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
            this.currentSequence,
            session.playerId,
            "NATIVE_WORLD_MUTATION",
            JSON.stringify(mutationEvent)
          );
        }
        if (isNativeWorldTurn) {
          this.currentSequence++;
          const actorEvent = {
            turnCounter: Number(level.nativeWorldTurnCounter),
            actorKind: String(level.nativeWorldActorKind),
            actorClass: String(level.nativeWorldActorClass),
            actorEntityId: String(level.nativeWorldActorEntityId || ""),
            mobEntityId: String(level.nativeMobEntityId || ""),
            actorClock: Number(level.nativeActorClock),
            depth
          };
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "nativeWorldTurnCounter",
            String(level.nativeWorldTurnCounter)
          );
          this.sql.exec(
            "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
            this.currentSequence,
            session.playerId,
            "NATIVE_WORLD_TURN",
            JSON.stringify(actorEvent)
          );
        }
        if (isNativeWorldTurn || isNativeWorldMutation) this.persistEventLogState();
        transitionPendingNow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
        if (transitionPendingNow && !isNativeWorldTurn) {
          let pending = null;
          try {
            pending = JSON.parse(String(transitionPendingNow.value));
          } catch (_) {
          }
          if (pending && pending.depth === depth && pending.snapshotReady !== true) {
            pending.snapshotReady = true;
            this.sql.exec("UPDATE room_meta SET value = ? WHERE key = 'transitionPending'", JSON.stringify(pending));
          }
        }
        this.buildSnapshotMessage(session.playerId, depth);
      });
    } catch (error) {
      this.currentSequence = sequenceBeforeCommit;
      this.worldTime = worldTimeBeforeCommit;
      this.pendingCoopLifeStateReason = null;
      this.pendingCoopPublisherAuthorityReason = null;
      nativeLifeStateTransition = null;
      competitiveRespawnPlayerId = null;
      const errorCode = error instanceof Error && error.message === "SNAPSHOT_TOO_LARGE" ? "SNAPSHOT_TOO_LARGE" : "LEVEL_DATA_COMMIT_FAILED";
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: errorCode })
      }));
      return;
    }
    const ackTurnRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "nativeWorldTurnCounter").toArray()[0];
    const ackTurnCounter = Math.max(0, Number(ackTurnRow?.value) || Number(level.nativeWorldTurnCounter) || 0);
    ws.send(JSON.stringify({
      protocolVersion: "1.0.0",
      messageType: "ACK",
      requestId: msg.requestId,
      sequence: this.currentSequence,
      payloadJson: JSON.stringify({
        accepted: true,
        source: "SPD_JAVA_GENERATOR",
        depth,
        width,
        height,
        tileCount: tiles.length,
        transitionCount: transitions.length,
        mobCount: mobs.length,
        nativeWorldTurnCounter: ackTurnCounter,
        entities: mobs.map((mob) => ({ mobId: Number(mob.mobId), entityId: String(mob.entityId) }))
      })
    }));
    if (publisherRecovered) {
      this.onPublisherRecoveryCommitted();
    }
    const initialRoomSnapshotMarker = this.isRoomLifecycleEnabled() ? this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomInitialSnapshotSent").toArray()[0] : null;
    const initialRoomSnapshot = this.isRoomLifecycleEnabled() && this.gameStatus === "LOBBY" && !isNativeWorldTurn && !isNativeWorldMutation && !isPublisherRebase && !initialRoomSnapshotMarker && hasCompleteNativeLevelSnapshot(this.getCurrentLevelSnapshot());
    if (isNativeWorldTurn || isNativeWorldMutation || initialRoomSnapshot) {
      if (initialRoomSnapshot) this.sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO NOTHING", "roomInitialSnapshotSent", JSON.stringify({ depth: this.currentDepth, seed: this.matchSeed, sequence: this.currentSequence }));
      this.broadcastCommittedLevelSnapshotToPeers(ws, session, initialRoomSnapshot);
    }
    if (nativeLifeStateTransition) {
      const matchEndMessage = this.checkMatchEndCondition();
      if (matchEndMessage) {
        this.broadcast(matchEndMessage);
        this.onMatchEndCommitted();
      } else if (competitiveRespawnPlayerId) {
        this.sendCompetitiveRespawnSnapshot(competitiveRespawnPlayerId);
      }
      if (!matchEndMessage && this.pendingCoopPublisherAuthorityReason) {
        this.onPublisherAuthorityChangedCommitted(this.pendingCoopPublisherAuthorityReason);
      } else if (!matchEndMessage && this.pendingCoopLifeStateReason) {
        this.onCoopLifeStateChangedCommitted(this.pendingCoopLifeStateReason);
      }
      this.pendingCoopLifeStateReason = null;
      this.pendingCoopPublisherAuthorityReason = null;
    }
    if (transitionPendingNow && !isNativeWorldTurn) this.tryFinalizeLevelTransition();
    return;
  }
  /**
   * Fan out a committed native level snapshot only to the current authenticated socket
   * for each recipient. This is required for every world-turn/mutation broadcast, not
   * only for the first lifecycle snapshot: a replaced socket can retain the same player ID
   * while carrying an obsolete session token and must never receive a private FOV snapshot.
   */
  broadcastCommittedLevelSnapshotToPeers(sourceSocket, sourceSession, includeSourcePlayer) {
    for (const peer of this.state.getWebSockets()) {
      try {
        if (peer === sourceSocket && !includeSourcePlayer) continue;
        const peerSession = peer.deserializeAttachment();
        if (!peerSession?.playerId || !peerSession.sessionToken || !includeSourcePlayer && peerSession.playerId === sourceSession.playerId) continue;
        if (includeSourcePlayer && !this.isRoomMember(peerSession.playerId)) continue;
        const activeToken = this.sql.exec(
          "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
          peerSession.playerId
        ).toArray()[0];
        if (!activeToken || String(activeToken.session_token || "") !== String(peerSession.sessionToken)) continue;
        const message = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH" ? this.buildSnapshotMessage(sourceSession.playerId, this.currentDepth, true, void 0, peerSession.playerId) : this.buildSnapshotMessage(sourceSession.playerId);
        peer.send(message);
      } catch (_) {
      }
    }
  }
  async handleLevelReady(ws, msg, session) {
    const pendingRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
    if (!pendingRow) return;
    try {
      const pending = JSON.parse(String(pendingRow.value));
      const ready = JSON.parse(msg.payloadJson || "{}");
      const heroStateJson = ready.heroStateJson;
      const hero = typeof heroStateJson === "string" ? JSON.parse(heroStateJson) : null;
      if (!pending || ready.depth !== pending.depth || ready.branch !== 0 || typeof ready.seed !== "number" || !Number.isFinite(ready.seed) || !hero || !Number.isInteger(hero.hp) || hero.hp < 0 || !Number.isInteger(hero.ht) || hero.ht < 1 || hero.hp > hero.ht || !Number.isInteger(hero.pos) || !Number.isInteger(hero.shielding) || hero.shielding < 0 || !isValidNativeHeroStateJson(heroStateJson, {
        hp: hero.hp,
        ht: hero.ht,
        pos: hero.pos,
        shielding: hero.shielding
      })) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "INVALID_LEVEL_READY" })
        }));
        return;
      }
      this.sql.exec(
        "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
        `transitionReady:${session.playerId}`,
        JSON.stringify({ depth: ready.depth, branch: ready.branch, seed: ready.seed, heroStateJson })
      );
      this.tryFinalizeLevelTransition();
    } catch (error) {
      const errorCode = error instanceof Error && error.message === "SNAPSHOT_TOO_LARGE" ? "SNAPSHOT_TOO_LARGE" : "INVALID_LEVEL_READY";
      if (errorCode === "SNAPSHOT_TOO_LARGE") {
        this.sql.exec("DELETE FROM room_meta WHERE key = ?", "transitionReady:" + session.playerId);
      }
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: errorCode })
      }));
    }
    return;
  }
  handleActionInTransaction(ws, msg, session) {
    const requestFingerprint = msg.requestId ? requestPayloadFingerprint(msg.payloadJson) : null;
    if (msg.requestId) {
      if (requestFingerprint == null) {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          requestId: msg.requestId,
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({ error: "REQUEST_ID_CONFLICT" })
        }));
        return;
      }
      const duplicate = this.sql.exec(
        `SELECT player_id, sequence, result_json, request_fingerprint, authority_id, completion_fingerprint
             FROM processed_actions WHERE request_id = ?`,
        msg.requestId
      ).toArray();
      if (duplicate.length > 0) {
        if (classifyRequestReplay(duplicate[0], session.playerId, requestFingerprint) === "CONFLICT") {
          ws.send(JSON.stringify({
            protocolVersion: "1.0.0",
            messageType: "ERROR",
            requestId: msg.requestId,
            sequence: this.currentSequence,
            payloadJson: JSON.stringify({ error: "REQUEST_ID_CONFLICT" })
          }));
          return;
        }
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ACTION_ACCEPTED",
          requestId: msg.requestId,
          sequence: Number(duplicate[0].sequence),
          payloadJson: String(duplicate[0].result_json)
        }));
        return;
      }
      const pendingRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = ?",
        "pendingCombat:" + msg.requestId
      ).toArray()[0];
      if (pendingRow && typeof pendingRow.value === "string") {
        let pending = null;
        try {
          pending = JSON.parse(String(pendingRow.value));
        } catch (_) {
        }
        let pendingPayload = null;
        try {
          pendingPayload = JSON.parse(String(msg.payloadJson));
        } catch (_) {
        }
        const action = String(pendingPayload?.action || "");
        const completion = (action === "SYNC_MOB_STATE" || action === "SYNC_PLAYER_COMBAT") && String(pendingPayload?.data?.combatRequestId || "") === String(msg.requestId);
        if (!completion) {
          const matchesPendingRequest = String(pending?.attackerId || "") === session.playerId && typeof pending?.requestFingerprint === "string" && pending.requestFingerprint === requestFingerprint;
          const error = matchesPendingRequest ? "NATIVE_COMBAT_ALREADY_PENDING" : "REQUEST_ID_CONFLICT";
          ws.send(JSON.stringify({
            protocolVersion: "1.0.0",
            messageType: "ERROR",
            requestId: msg.requestId,
            sequence: this.currentSequence,
            payloadJson: JSON.stringify({ error })
          }));
          return;
        }
        if (String(pending?.authorityId || "") !== session.playerId || typeof pending?.requestFingerprint !== "string") {
          ws.send(JSON.stringify({
            protocolVersion: "1.0.0",
            messageType: "ERROR",
            requestId: msg.requestId,
            sequence: this.currentSequence,
            payloadJson: JSON.stringify({ error: "REQUEST_ID_CONFLICT" })
          }));
          return;
        }
      }
    }
    let admissionPayload = null;
    try {
      admissionPayload = typeof msg.payloadJson === "string" ? JSON.parse(msg.payloadJson) : msg.payloadJson;
    } catch (_) {
    }
    const admissionAction = String(admissionPayload?.action || admissionPayload?.data?.action || "");
    const admissionPlayer = this.sql.exec(
      "SELECT player_id,class_name,pos,ready,state,connected,hp FROM players WHERE player_id = ?",
      session.playerId
    ).toArray()[0];
    const admissionHero = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "heroState:" + session.playerId
    ).toArray()[0];
    const ankhReviveAdmission = this.gameMode === "COOP_DUNGEON" && admissionAction === "REVIVE" && String(admissionPlayer?.state || "") === "DEAD" && hasUnblessedAnkh(admissionHero?.value);
    const deathmatchRespawnAdmission = this.gameMode === "DEATHMATCH" && admissionAction === "REVIVE" && String(admissionPlayer?.state || "") === "RESPAWNING" && Number(admissionPlayer?.hp) === 0 && typeof admissionPayload?.data?.respawnId === "string" && this.readPendingDeathmatchRespawn(session.playerId) === admissionPayload.data.respawnId;
    const requiresLiveCompetitiveHero = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH";
    const hasPositiveCompetitiveHp = Number.isSafeInteger(Number(admissionPlayer?.hp)) && Number(admissionPlayer?.hp) > 0;
    const modeLifeGate = !!admissionPlayer && ((this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") && (String(admissionPlayer.state) !== "ALIVE" || this.gameMode === "SURVIVAL" && !hasPositiveCompetitiveHp) || requiresLiveCompetitiveHero && (String(admissionPlayer.state) !== "ALIVE" || !hasPositiveCompetitiveHp));
    if (modeLifeGate && !ankhReviveAdmission && !deathmatchRespawnAdmission) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "PLAYER_NOT_ALIVE" })
      }));
      return;
    }
    if (!this.isLevelPublisherReady() && !ankhReviveAdmission && !deathmatchRespawnAdmission) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "PUBLISHER_REBASE_REQUIRED" })
      }));
      return;
    }
    if (this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0) {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "TRANSITION_PENDING" })
      }));
      return;
    }
    if (this.gameStatus === "ENDED") {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "MATCH_ALREADY_ENDED" })
      }));
      return;
    }
    let eventType = "PLAYER_MOVED";
    let actionResultPayload = {};
    let actionValid = false;
    let actionErrorCode = "INVALID_ACTION";
    let actionCost = 1;
    let actionOwnerId = session.playerId;
    let pendingCombatForCleanup = null;
    let actionStrForLock = "";
    const competitiveRespawnRecipients = /* @__PURE__ */ new Set();
    try {
      const payload = typeof msg.payloadJson === "string" ? JSON.parse(msg.payloadJson) : msg.payloadJson;
      let targetPos = -1;
      if (payload.data) {
        if (payload.data.to !== void 0) targetPos = Number(payload.data.to);
        else if (payload.data.targetPos !== void 0) targetPos = Number(payload.data.targetPos);
        else if (payload.data.pos !== void 0) targetPos = Number(payload.data.pos);
      } else {
        if (payload.to !== void 0) targetPos = Number(payload.to);
        else if (payload.targetPos !== void 0) targetPos = Number(payload.targetPos);
        else if (payload.pos !== void 0) targetPos = Number(payload.pos);
      }
      const actionStr = payload.action || payload.data?.action;
      actionStrForLock = String(actionStr || "");
      const lifeRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
      const lifeActionAllowed = String(actionStr || "") === "REVIVE" && String(lifeRow?.state || "") === "DEAD" && hasUnblessedAnkh(this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0]?.value);
      if (this.gameMode === "COOP_DUNGEON" && (!lifeRow || String(lifeRow.state) !== "ALIVE") && !lifeActionAllowed) {
        actionErrorCode = "PLAYER_NOT_ALIVE";
      }
      let authorityPending = null;
      const nativeMutationLockKey = "nativeMutationPending:" + session.playerId;
      const nativeMutationLockRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", nativeMutationLockKey).toArray()[0];
      const currentLockStatus = classifyNativeMutationLock(
        nativeMutationLockRow?.value,
        session.playerId,
        String(msg.requestId || ""),
        String(actionStr || "")
      );
      if (currentLockStatus === "STALE") {
        this.sql.exec("DELETE FROM room_meta WHERE key = ?", nativeMutationLockKey);
        actionErrorCode = "NATIVE_MUTATION_RESYNC_REQUIRED";
      } else if (currentLockStatus === "PENDING") {
        actionErrorCode = "NATIVE_MUTATION_PENDING";
      }
      if (actionErrorCode === "NATIVE_MUTATION_PENDING" || actionErrorCode === "NATIVE_MUTATION_RESYNC_REQUIRED" || actionErrorCode === "PLAYER_NOT_ALIVE") {
      } else if (actionStr === "SYNC_PLAYER_COMBAT" && isValidNativeCombatRequestId(msg.requestId)) {
        const data = payload.data || {};
        const pendingRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombat:" + String(data.combatRequestId || msg.requestId || "")).toArray()[0];
        let pending = null;
        try {
          pending = pendingRow && typeof pendingRow.value === "string" ? JSON.parse(String(pendingRow.value)) : null;
        } catch (_) {
        }
        pendingCombatForCleanup = pending;
        if (pending && typeof pending.attackerId === "string") actionOwnerId = pending.attackerId;
        const defenderId = String(pending?.targetId || "");
        const attackerId = String(pending?.attackerId || "");
        const defenderRow = defenderId ? this.sql.exec("SELECT pos,hp,ht,state FROM players WHERE player_id = ?", defenderId).toArray() : [];
        const attackerRow = attackerId ? this.sql.exec("SELECT pos,hp,ht,state FROM players WHERE player_id = ?", attackerId).toArray() : [];
        const trustedRow = defenderId ? this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + defenderId).toArray()[0] : null;
        const trustedState = trustedRow && typeof trustedRow.value === "string" ? String(trustedRow.value) : "";
        const attackerStateRow = attackerId ? this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + attackerId).toArray()[0] : null;
        const trustedAttackerState = attackerStateRow && typeof attackerStateRow.value === "string" ? String(attackerStateRow.value) : "";
        let trusted = null;
        try {
          trusted = JSON.parse(trustedState);
        } catch (_) {
        }
        const hpBefore = Number(data.targetHpBefore), htBefore = Number(data.targetHtBefore);
        const hpAfter = Number(data.targetHp), htAfter = Number(data.targetHt), damage = Number(data.damage);
        const posBefore = Number(data.targetPos), posAfter = Number(data.targetPosAfter);
        const shieldBefore = Number(data.targetShieldBefore), shieldAfter = Number(data.targetShieldAfter);
        const widthRow = this.sql.exec("SELECT width,height FROM levels WHERE depth = ?", this.currentDepth).toArray()[0];
        const width = Number(widthRow?.width || 0), levelSize = width * Number(widthRow?.height || 0);
        const attackerPos = Number(attackerRow[0]?.pos), defenderPos = Number(defenderRow[0]?.pos);
        const nativeCost = Number(data.engineActionCost), distance = Number(data.engineDistance), ranged = data.engineRanged === true;
        const targetBuffsValid = hasMatchingNativeHeroBuffSnapshot(data.targetBuffsBefore, trustedState);
        const hpDeltaValid = isValidNativeHpTransition(hpBefore, hpAfter, damage) || hpAfter > hpBefore && hasValidBlessedAnkhConsumption(trustedState, data.targetHeroStateJson);
        const blessedTargetRevival = hasValidBlessedAnkhConsumption(trustedState, data.targetHeroStateJson);
        const mergedState = mergeNativeHeroState(trustedState, String(data.targetHeroStateJson || ""), {
          hp: hpAfter,
          ht: htAfter,
          pos: posAfter,
          shielding: shieldAfter
        }, String(data.targetBuffs || ""), true, true, true, !blessedTargetRevival);
        let mergedAttackerState = null;
        const levelPublisherRow = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
        ).toArray()[0];
        const secondaryMobAuthority = String(levelPublisherRow?.value || "") === session.playerId;
        const combatLevelRow = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = ?",
          `levelSnapshot:${this.currentDepth}`
        ).toArray()[0];
        let combatLevel = null;
        try {
          combatLevel = combatLevelRow && typeof combatLevelRow.value === "string" ? JSON.parse(String(combatLevelRow.value)) : null;
        } catch (_) {
          combatLevel = null;
        }
        const secondaryMobPayload = parseAndValidateNativeSecondaryMobDeltas(
          data.secondaryMobDeltas,
          combatLevel?.mobs,
          levelSize,
          width,
          true
        );
        const secondaryDeathPositions = (secondaryMobPayload?.deltas || []).filter((delta) => Number(delta.hpAfter) === 0).map((delta) => Number(delta.posAfter));
        const secondaryHasDeaths = secondaryDeathPositions.length > 0;
        mergedAttackerState = this.reconcileCombatAttackerState(
          pending,
          payload.heroStateJson,
          secondaryHasDeaths && secondaryMobAuthority
        );
        const rewardIds = secondaryHasDeaths && secondaryMobAuthority ? nativeMobKillRewardIds(this.currentDepth, "", 1, secondaryMobPayload?.deltas || []) : [];
        const existingRewardIds = rewardIds == null ? [] : rewardIds.filter((rewardId) => this.sql.exec("SELECT reward_id FROM native_mob_reward_claims WHERE reward_id = ?", rewardId).toArray().length > 0);
        const rewardsUnclaimed = rewardIds != null && areNativeMobRewardClaimsAvailable(rewardIds, existingRewardIds);
        const pvpProjectileTarget = Number(data.projectileMutation?.targetPos);
        const secondaryLootPositions = data.projectileOutcome === "HEAP" ? [...secondaryDeathPositions, ...Number.isInteger(pvpProjectileTarget) ? [pvpProjectileTarget] : []] : secondaryDeathPositions;
        const secondaryLootValid = secondaryMobPayload != null && (secondaryDeathPositions.length === 0 ? secondaryMobPayload.heaps === void 0 : isValidNativeLootSnapshot(
          secondaryMobPayload.heaps,
          combatLevel?.heaps,
          secondaryLootPositions,
          levelSize
        ) && (data.projectileMutation == null || sameNativeItemValue(data.heaps, secondaryMobPayload.heaps)));
        const validProjectileResult = isValidNativeProjectileCombatResult(
          combatLevel?.heaps,
          data,
          posBefore,
          secondaryDeathPositions,
          levelSize
        );
        const secondaryMobResyncRequired = secondaryMobPayload == null || !secondaryLootValid || secondaryMobPayload.deltas.length > 0;
        const authorityValid = !!pending && pending.targetType === "PLAYER" && String(pending.requestId) === String(data.combatRequestId) && Number.isFinite(Number(pending.createdAt)) && Date.now() - Number(pending.createdAt) <= 15e3 && String(pending.authorityId) === session.playerId && defenderId === session.playerId && String(pending.attackerId) === String(data.attackerId) && attackerId !== defenderId && hasMatchingNativeAttackIntent(data, pending) && validProjectileResult && !(data.projectileMutation != null && secondaryHasDeaths && !secondaryMobAuthority) && String(data.targetType) === "PLAYER" && String(data.targetId) === defenderId && Number(pending.depth) === this.currentDepth && defenderRow.length > 0 && attackerRow.length > 0 && String(defenderRow[0].state) === "ALIVE" && String(attackerRow[0].state) === "ALIVE" && Number(pending.attackerPos) === attackerPos && Number(data.attackerPos) === attackerPos && hasMatchingNativeHeroStateSnapshot(pending.attackerStateBefore, trustedAttackerState) && hasMatchingNativeHeroStateSnapshot(data.targetHeroStateBefore, trusted) && hpBefore === Number(defenderRow[0].hp) && htBefore === Number(defenderRow[0].ht) && posBefore === defenderPos && Number(pending.targetPos) === defenderPos && shieldBefore === Number(trusted?.shielding) && targetBuffsValid && isValidNativeCombatBuffs(data.targetBuffs) && isValidNativeHeroStateJson(String(data.targetHeroStateJson || ""), { hp: hpAfter, ht: htAfter, pos: posAfter, shielding: shieldAfter }) && mergedState !== null && mergedAttackerState !== null && hpDeltaValid && rewardsUnclaimed && Number.isInteger(hpAfter) && hpAfter >= 0 && Number.isInteger(htAfter) && htAfter >= 1 && hpAfter <= htAfter && Number.isInteger(posAfter) && posAfter >= 0 && posAfter < levelSize && Number.isInteger(shieldAfter) && shieldAfter >= 0 && shieldAfter <= 1e5 && Number.isFinite(nativeCost) && nativeCost > 0 && nativeCost <= 10 && Number.isFinite(distance) && data.engineResult === true && distance === Math.max(
          Math.abs(attackerPos % width - defenderPos % width),
          Math.abs(Math.floor(attackerPos / width) - Math.floor(defenderPos / width))
        ) && (ranged ? this.hasLineOfSight(attackerPos, defenderPos, this.currentDepth) : this.isMeleeAdjacent(attackerPos, defenderPos, this.currentDepth)) && (posAfter === posBefore || this.isValidCombatTargetPosition(posAfter, this.currentDepth) && Math.max(
          Math.abs(posAfter % width - posBefore % width),
          Math.abs(Math.floor(posAfter / width) - Math.floor(posBefore / width))
        ) <= 2);
        if (authorityValid) {
          const defenderDeath = this.recordCompetitiveDeath(
            defenderId,
            defenderRow[0].state,
            Number(defenderRow[0].hp),
            hpAfter,
            attackerId
          );
          if (defenderDeath?.respawnId) competitiveRespawnRecipients.add(defenderId);
          const newStatus = this.gameMode === "COOP_DUNGEON" ? coopDeathStateFromHeroStateJson(mergedState) : hpAfter > 0 ? "ALIVE" : defenderDeath?.state || (this.gameMode === "DEATHMATCH" ? "RESPAWNING" : this.gameMode === "PVP_ARENA" ? "SPECTATOR" : "DEAD");
          this.sql.exec(
            "UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?",
            hpAfter,
            htAfter,
            posAfter,
            newStatus,
            defenderId
          );
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "heroState:" + defenderId,
            mergedState
          );
          this.recordCoopLifeStateChange(defenderId, String(defenderRow[0].state), newStatus);
          const mergedAttacker = JSON.parse(mergedAttackerState);
          const attackerDeath = this.recordCompetitiveDeath(
            attackerId,
            attackerRow[0].state,
            Number(attackerRow[0].hp),
            Number(mergedAttacker.hp),
            defenderId
          );
          if (attackerDeath?.respawnId) competitiveRespawnRecipients.add(attackerId);
          const attackerStatus = this.gameMode === "COOP_DUNGEON" ? coopDeathStateFromHeroStateJson(mergedAttackerState) : Number(mergedAttacker.hp) > 0 ? "ALIVE" : attackerDeath?.state || (this.gameMode === "DEATHMATCH" ? "RESPAWNING" : this.gameMode === "PVP_ARENA" ? "SPECTATOR" : "DEAD");
          this.sql.exec(
            "UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?",
            Number(mergedAttacker.hp),
            Number(mergedAttacker.ht),
            Number(mergedAttacker.pos),
            attackerStatus,
            attackerId
          );
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "heroState:" + attackerId,
            mergedAttackerState
          );
          this.recordCoopLifeStateChange(attackerId, String(attackerRow[0].state), attackerStatus);
          if (!attackerDeath && this.gameMode !== "DEATHMATCH" && this.gameMode !== "PVP_ARENA" && String(attackerRow[0].state) === "ALIVE" && (attackerStatus === "DEAD" || attackerStatus === "SPECTATOR")) {
            this.sql.exec("UPDATE players SET deaths = deaths + 1 WHERE player_id = ?", attackerId);
          }
          if (secondaryMobAuthority && secondaryMobPayload != null && secondaryLootValid && secondaryMobPayload.deltas.length > 0) {
            for (const delta of secondaryMobPayload.deltas) {
              const mobIndex = combatLevel.mobs.findIndex(
                (mob) => String(mob?.entityId || "") === delta.entityId
              );
              if (mobIndex < 0) throw new Error("Secondary PvP combat mob missing from snapshot");
              const savedSecondary = combatLevel.mobs[mobIndex];
              const secondaryMobId = Number(savedSecondary.mobId);
              savedSecondary.hp = Number(delta.hpAfter);
              savedSecondary.ht = Number(delta.htAfter);
              savedSecondary.pos = Number(delta.posAfter);
              savedSecondary.shielding = Number(delta.shieldAfter);
              savedSecondary.buffs = JSON.parse(String(delta.buffsAfter));
              savedSecondary.serializedBundle = String(delta.serializedBundleAfter);
              this.sql.exec(
                "UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?",
                Number(delta.hpAfter),
                Number(delta.htAfter),
                Number(delta.posAfter),
                secondaryMobId,
                this.currentDepth
              );
              if (Number(delta.hpAfter) <= 0) {
                combatLevel.mobs.splice(mobIndex, 1);
                this.sql.exec(
                  "DELETE FROM mobs WHERE mob_id = ? AND depth = ?",
                  secondaryMobId,
                  this.currentDepth
                );
              }
            }
            if (secondaryDeathPositions.length > 0) {
              combatLevel.heaps = secondaryMobPayload.heaps;
            }
            this.sql.exec(
              "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
              `levelSnapshot:${this.currentDepth}`,
              JSON.stringify(combatLevel)
            );
          } else if (!secondaryMobAuthority && secondaryMobPayload != null && secondaryLootValid && data.projectileOutcome === "HEAP" && !secondaryHasDeaths) {
            combatLevel.heaps = data.projectileHeaps;
            this.sql.exec(
              "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
              `levelSnapshot:${this.currentDepth}`,
              JSON.stringify(combatLevel)
            );
          }
          for (const rewardId of rewardIds || []) {
            this.sql.exec(
              "INSERT OR IGNORE INTO native_mob_reward_claims (reward_id,player_id,request_id,depth) VALUES (?,?,?,?)",
              rewardId,
              attackerId,
              String(msg.requestId || ""),
              this.currentDepth
            );
          }
          this.clearPendingCombat(pending);
          eventType = "PLAYER_ATTACKED";
          actionResultPayload = {
            attackerId,
            attackerType: "PLAYER",
            targetId: defenderId,
            targetType: "PLAYER",
            targetPos: posBefore,
            targetPosAfter: posAfter,
            targetHpBefore: hpBefore,
            targetHtBefore: htBefore,
            targetHp: hpAfter,
            targetHt: htAfter,
            targetShieldBefore: shieldBefore,
            targetShieldAfter: shieldAfter,
            targetBuffsBefore: data.targetBuffsBefore,
            targetBuffs: data.targetBuffs,
            targetHeroStateJson: mergedState,
            targetState: newStatus,
            attackerStateJson: mergedAttackerState,
            attackerState: attackerStatus,
            damage,
            hit: data.engineHit === true,
            attackKind: data.attackKind,
            engineDistance: distance,
            engineActionCost: nativeCost,
            secondaryMobDeltas: secondaryMobPayload,
            secondaryMobResyncRequired: secondaryMobResyncRequired || data.projectileOutcome === "HEAP" && !secondaryMobAuthority,
            projectileOutcome: data.projectileOutcome,
            projectileResultItemId: data.projectileMutation?.resultItemId,
            engineResolved: true
          };
          actionValid = true;
          actionCost = nativeCost;
        }
      } else if (actionStr === "SYNC_MOB_STATE" && isValidNativeCombatRequestId(msg.requestId)) {
        const data = payload.data || {};
        if (typeof data.combatRequestId === "string" || typeof data.targetEntityId === "string") {
          const combatRequestKey = String(data.combatRequestId || msg.requestId || "");
          const pendingRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "pendingCombat:" + combatRequestKey).toArray()[0];
          try {
            authorityPending = pendingRow && typeof pendingRow.value === "string" ? JSON.parse(String(pendingRow.value)) : null;
          } catch (_) {
            authorityPending = null;
          }
          pendingCombatForCleanup = authorityPending;
          if (authorityPending && typeof authorityPending.attackerId === "string") actionOwnerId = authorityPending.attackerId;
          const publisherRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'levelPublisher'").toArray()[0];
          const levelRow = this.sql.exec("SELECT width,height FROM levels WHERE depth = ?", this.currentDepth).toArray()[0];
          const width = Number(levelRow?.width || 0), height = Number(levelRow?.height || 0), levelSize = width * height;
          const levelSnapshotRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "levelSnapshot:" + this.currentDepth).toArray()[0];
          let levelSnapshot = null;
          try {
            levelSnapshot = levelSnapshotRow && typeof levelSnapshotRow.value === "string" ? JSON.parse(String(levelSnapshotRow.value)) : null;
          } catch (_) {
            levelSnapshot = null;
          }
          const attackerId = String(authorityPending?.attackerId || "");
          const mobId = resolveServerMobIdByEntityId(levelSnapshot, data.targetEntityId);
          const savedMob = mobId == null ? null : (Array.isArray(levelSnapshot?.mobs) ? levelSnapshot.mobs : []).find((mob) => Number(mob?.mobId) === mobId);
          const mobRow = mobId == null ? [] : this.sql.exec("SELECT hp,ht,pos FROM mobs WHERE mob_id = ? AND depth = ?", mobId, this.currentDepth).toArray();
          const attackerRow = attackerId ? this.sql.exec("SELECT pos,hp,ht,state FROM players WHERE player_id = ?", attackerId).toArray() : [];
          const attackerPos = Number(attackerRow[0]?.pos), targetPos2 = Number(mobRow[0]?.pos);
          const targetPosAfter = Number(data.targetPosAfter), targetHp = Number(data.targetHp), targetHt = Number(data.targetHt), damage = Number(data.damage);
          const nativeCost = Number(data.engineActionCost), distance = Number(data.engineDistance), ranged = data.engineRanged === true;
          const secondaryMobPayload = parseAndValidateNativeSecondaryMobDeltas(
            data.secondaryMobDeltas,
            levelSnapshot?.mobs,
            levelSize,
            width,
            false,
            String(data.targetEntityId)
          );
          const secondaryDeaths = (secondaryMobPayload?.deltas || []).filter((delta) => Number(delta.hpAfter) === 0).map((delta) => Number(delta.posAfter));
          const allDeaths = [...targetHp <= 0 ? [targetPosAfter] : [], ...secondaryDeaths];
          const lootSnapshot = targetHp <= 0 ? data.heaps : secondaryDeaths.length > 0 ? secondaryMobPayload?.heaps : void 0;
          const projectileTargetCell = Number(data.projectileMutation?.targetPos);
          const lootAllowedPositions = data.projectileOutcome === "HEAP" ? [...allDeaths, ...Number.isInteger(projectileTargetCell) ? [projectileTargetCell] : []] : allDeaths;
          const validLoot = secondaryMobPayload != null && (allDeaths.length === 0 ? data.heaps === void 0 && secondaryMobPayload.heaps === void 0 : isValidNativeLootSnapshot(lootSnapshot, levelSnapshot?.heaps, lootAllowedPositions, levelSize) && (secondaryDeaths.length === 0 || sameNativeItemValue(data.heaps, secondaryMobPayload.heaps)));
          const validProjectileResult = isValidNativeProjectileCombatResult(
            levelSnapshot?.heaps,
            data,
            targetPos2,
            allDeaths,
            levelSize
          );
          const mergedAttackerState = this.reconcileCombatAttackerState(
            authorityPending,
            payload.heroStateJson,
            allDeaths.length > 0
          );
          const rewardIds = nativeMobKillRewardIds(
            this.currentDepth,
            data.targetEntityId,
            targetHp,
            secondaryMobPayload?.deltas || []
          );
          const existingRewardIds = rewardIds == null ? [] : rewardIds.filter((rewardId) => this.sql.exec("SELECT reward_id FROM native_mob_reward_claims WHERE reward_id = ?", rewardId).toArray().length > 0);
          const rewardsUnclaimed = rewardIds != null && areNativeMobRewardClaimsAvailable(rewardIds, existingRewardIds);
          const targetBuffPreStateMatches = !!savedMob && hasMatchingNativeBuffSnapshot(data.targetBuffsBefore, savedMob.buffs);
          const targetShieldPreStateMatches = !!savedMob && hasMatchingNativeMobShieldSnapshot(data.targetShieldBefore, data.targetShieldAfter, savedMob.shielding);
          const targetMobBundleValid = targetHp <= 0 || isValidNativeMobBundle(data.targetMobBundleAfter);
          const authorityValid = !!authorityPending && String(authorityPending.requestId) === String(data.combatRequestId) && String(authorityPending.authorityId) === session.playerId && String(publisherRow?.value || "") === session.playerId && mergedAttackerState !== null && rewardsUnclaimed && authorityPending.targetType === "MOB" && Number(authorityPending.depth) === this.currentDepth && attackerId === String(data.attackerId) && String(authorityPending.targetEntityId) === String(data.targetEntityId) && Number(authorityPending.attackerPos) === attackerPos && Number(authorityPending.targetPos) === targetPos2 && hasMatchingNativeAttackIntent(data, authorityPending) && attackerRow.length > 0 && String(attackerRow[0].state) === "ALIVE" && mobRow.length > 0 && Number(mobRow[0].hp) > 0 && !!savedMob && Number(data.targetPos) === targetPos2 && Number(data.targetHpBefore) === Number(mobRow[0].hp) && Number(data.targetHtBefore) === Number(mobRow[0].ht) && targetBuffPreStateMatches && targetShieldPreStateMatches && hasStrictNativeCombatFields(data) && data.engineResult === true && targetMobBundleValid && Number.isFinite(nativeCost) && nativeCost > 0 && nativeCost <= 10 && Number.isFinite(distance) && (ranged ? this.hasLineOfSight(attackerPos, targetPos2, this.currentDepth) : this.isMeleeAdjacent(attackerPos, targetPos2, this.currentDepth)) && (targetPosAfter === targetPos2 || this.isValidCombatTargetPosition(targetPosAfter, this.currentDepth) && this.isCombatDestinationFree(targetPosAfter, this.currentDepth, "MOB", Number(mobId))) && isValidNativeMissTransition(
            data.engineHit,
            data.targetHpBefore,
            targetHp,
            damage,
            data.targetShieldBefore,
            data.targetShieldAfter,
            data.targetBuffsBefore,
            data.targetBuffs,
            targetPos2,
            targetPosAfter
          ) && validProjectileResult && isValidNativeCombatEvent({
            schemaVersion: data.combatSchemaVersion,
            depth: data.combatDepth,
            currentDepth: this.currentDepth,
            sessionPlayerId: attackerId,
            attackerId: data.attackerId,
            attackerPos: data.attackerPos,
            authoritativeAttackerPos: attackerPos,
            targetType: "MOB",
            targetEntityId: data.targetEntityId,
            expectedTargetEntityId: String(savedMob?.entityId || ""),
            targetAlive: Number(mobRow[0].hp) > 0,
            targetPos: data.targetPos,
            authoritativeTargetPos: targetPos2,
            targetPosAfter,
            levelSize,
            targetMoveDistance: Math.max(Math.abs(targetPosAfter % width - targetPos2 % width), Math.abs(Math.floor(targetPosAfter / width) - Math.floor(targetPos2 / width))),
            previousHp: Number(mobRow[0].hp),
            previousHt: Number(mobRow[0].ht),
            targetHpBefore: data.targetHpBefore,
            targetHtBefore: data.targetHtBefore,
            targetHp,
            targetHt,
            damage,
            hit: data.engineHit,
            ranged,
            attackKind: data.attackKind,
            distance,
            authoritativeDistance: Math.max(Math.abs(attackerPos % width - targetPos2 % width), Math.abs(Math.floor(attackerPos / width) - Math.floor(targetPos2 / width))),
            actionCost: nativeCost
          }) && validLoot;
          if (authorityValid && Number.isFinite(Number(authorityPending?.createdAt)) && Date.now() - Number(authorityPending.createdAt) <= 15e3) {
            savedMob.hp = targetHp;
            savedMob.ht = targetHt;
            savedMob.pos = targetPosAfter;
            savedMob.shielding = Number(data.targetShieldAfter);
            savedMob.buffs = JSON.parse(String(data.targetBuffs));
            if (targetHp > 0) savedMob.serializedBundle = String(data.targetMobBundleAfter);
            if (allDeaths.length > 0) levelSnapshot.heaps = lootSnapshot;
            else if (data.projectileOutcome === "HEAP") levelSnapshot.heaps = data.projectileHeaps;
            this.sql.exec("UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?", targetHp, targetHt, targetPosAfter, mobId, this.currentDepth);
            for (const delta of secondaryMobPayload.deltas) {
              const secondaryId = resolveServerMobIdByEntityId(levelSnapshot, delta.entityId);
              const secondary = levelSnapshot.mobs.find((mob) => Number(mob.mobId) === Number(secondaryId));
              if (secondaryId == null || !secondary) throw new Error("Validated secondary mob disappeared");
              secondary.hp = delta.hpAfter;
              secondary.ht = delta.htAfter;
              secondary.pos = delta.posAfter;
              secondary.shielding = delta.shieldAfter;
              secondary.buffs = JSON.parse(delta.buffsAfter);
              secondary.serializedBundle = delta.serializedBundleAfter;
              this.sql.exec("UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?", delta.hpAfter, delta.htAfter, delta.posAfter, secondaryId, this.currentDepth);
            }
            const deadMobEntityIds = [
              ...targetHp === 0 ? [String(data.targetEntityId)] : [],
              ...secondaryMobPayload.deltas.filter((delta) => Number(delta.hpAfter) === 0).map((delta) => String(delta.entityId))
            ];
            const deletedMobIds = removeDeadNativeMobsFromSnapshot(levelSnapshot, deadMobEntityIds);
            if (deletedMobIds == null) throw new Error("Validated dead native mob identity disappeared");
            for (const deadMobId of deletedMobIds) {
              this.sql.exec("DELETE FROM mobs WHERE mob_id = ? AND depth = ?", deadMobId, this.currentDepth);
            }
            this.sql.exec(
              "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
              "levelSnapshot:" + this.currentDepth,
              JSON.stringify(levelSnapshot)
            );
            const attackerAfter = JSON.parse(mergedAttackerState);
            const mobRetaliationPlayerId = String(authorityPending.attackerId);
            const attackerDeath = this.recordCompetitiveDeath(
              mobRetaliationPlayerId,
              attackerRow[0].state,
              Number(attackerRow[0].hp),
              Number(attackerAfter.hp),
              null
            );
            if (attackerDeath?.respawnId) competitiveRespawnRecipients.add(mobRetaliationPlayerId);
            const survivalAttackerState = this.recordSurvivalDeath(mobRetaliationPlayerId, attackerRow[0].state, Number(attackerRow[0].hp), Number(attackerAfter.hp));
            const attackerStatus = this.gameMode === "COOP_DUNGEON" ? coopDeathStateFromHeroStateJson(mergedAttackerState) : Number(attackerAfter.hp) > 0 ? "ALIVE" : attackerDeath?.state || (this.gameMode === "DEATHMATCH" ? "RESPAWNING" : this.gameMode === "PVP_ARENA" ? "SPECTATOR" : survivalAttackerState || "DEAD");
            this.sql.exec(
              "UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?",
              Number(attackerAfter.hp),
              Number(attackerAfter.ht),
              Number(attackerAfter.pos),
              attackerStatus,
              mobRetaliationPlayerId
            );
            this.sql.exec(
              "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
              "heroState:" + String(authorityPending.attackerId),
              mergedAttackerState
            );
            this.recordCoopLifeStateChange(String(authorityPending.attackerId), String(attackerRow[0].state), attackerStatus);
            for (const rewardId of rewardIds) {
              this.sql.exec(
                "INSERT OR IGNORE INTO native_mob_reward_claims (reward_id,player_id,request_id,depth) VALUES (?,?,?,?)",
                rewardId,
                String(authorityPending.attackerId),
                String(msg.requestId || ""),
                this.currentDepth
              );
            }
            this.clearPendingCombat(authorityPending);
            eventType = "PLAYER_ATTACKED";
            actionResultPayload = {
              attackerId,
              attackerType: "PLAYER",
              targetId: data.targetEntityId,
              targetType: "MOB",
              sourceType: "PLAYER",
              sourceEntityId: attackerId,
              sourcePos: attackerPos,
              sourceAttackKind: data.attackKind,
              attackerPos,
              targetPos: targetPos2,
              targetPosAfter,
              targetHpBefore: Number(data.targetHpBefore),
              targetHtBefore: Number(data.targetHtBefore),
              targetShieldBefore: Number(data.targetShieldBefore),
              targetShieldAfter: Number(data.targetShieldAfter),
              targetHeroStateJson: null,
              targetBuffsBefore: data.targetBuffsBefore,
              targetMobBundleAfter: targetHp > 0 ? String(data.targetMobBundleAfter) : null,
              hit: data.engineHit === true,
              damage,
              targetHp,
              targetHt,
              attackKind: data.attackKind,
              engineDistance: distance,
              engineActionCost: nativeCost,
              targetBuffs: data.targetBuffs,
              attackerStateJson: mergedAttackerState,
              attackerState: attackerStatus,
              secondaryMobDeltas: secondaryMobPayload,
              projectileOutcome: data.projectileOutcome,
              projectileResultItemId: data.projectileMutation?.resultItemId,
              engineResolved: true
            };
            actionValid = true;
            actionCost = nativeCost;
          }
        } else {
          const publisherRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'levelPublisher'`).toArray()[0];
          const levelRow = this.sql.exec(`SELECT width, height FROM levels WHERE depth = ?`, this.currentDepth).toArray()[0];
          const levelSnapshotRow = this.sql.exec(
            `SELECT value FROM room_meta WHERE key = ?`,
            `levelSnapshot:${this.currentDepth}`
          ).toArray()[0];
          let levelSnapshot = null;
          try {
            levelSnapshot = levelSnapshotRow && typeof levelSnapshotRow.value === "string" ? JSON.parse(String(levelSnapshotRow.value)) : null;
          } catch (_) {
            levelSnapshot = null;
          }
          const width = Number(levelRow?.width || 0), height = Number(levelRow?.height || 0);
          const levelSize = width * height;
          const mobId = resolveServerMobIdByEntityId(levelSnapshot, data.entityId);
          const savedMob = mobId == null ? null : (Array.isArray(levelSnapshot?.mobs) ? levelSnapshot.mobs : []).find((mob) => Number(mob?.mobId) === mobId);
          const mobRow = mobId == null ? [] : this.sql.exec(
            `SELECT hp, ht, pos FROM mobs WHERE mob_id = ? AND depth = ?`,
            mobId,
            this.currentDepth
          ).toArray();
          const nativeMobBundleBefore = String(savedMob?.serializedBundle || "");
          const delta = {
            entityId: data.entityId,
            hpBefore: data.hpBefore,
            htBefore: data.htBefore,
            posBefore: data.posBefore,
            shieldBefore: data.shieldBefore,
            buffsBefore: data.buffsBefore,
            hpAfter: data.hpAfter,
            htAfter: data.htAfter,
            posAfter: data.posAfter,
            shieldAfter: data.shieldAfter,
            buffsAfter: data.buffsAfter,
            serializedBundleAfter: data.serializedBundleAfter
          };
          const ownerPayload = parseAndValidateNativeSecondaryMobDeltas({
            complete: true,
            deltas: [delta],
            ...data.heaps === void 0 ? {} : { heaps: data.heaps }
          }, levelSnapshot?.mobs, levelSize, width, true);
          const isOwner = isAuthorizedNativeMobOwner(session.playerId, publisherRow?.value);
          const nativeEnvelopeValid = data.combatSchemaVersion === 1 && Number(data.combatDepth) === this.currentDepth && typeof data.sourceClass === "string" && data.sourceClass.length > 0 && data.sourceClass.length <= 256 && data.engineDamageResult === true && ownerPayload != null && isValidNativeMobBundle(data.serializedBundleAfter) && !!savedMob && mobRow.length > 0 && Number(mobRow[0].hp) === Number(data.hpBefore) && Number(mobRow[0].ht) === Number(data.htBefore) && Number(mobRow[0].pos) === Number(data.posBefore);
          const deadPositions = Number(data.hpAfter) === 0 ? [Number(data.posAfter)] : [];
          const validLoot = deadPositions.length > 0 ? isValidNativeLootSnapshot(data.heaps, levelSnapshot?.heaps, deadPositions, levelSize) : data.heaps === void 0;
          if (isOwner && nativeEnvelopeValid && validLoot) {
            savedMob.hp = Number(data.hpAfter);
            savedMob.ht = Number(data.htAfter);
            savedMob.pos = Number(data.posAfter);
            savedMob.shielding = Number(data.shieldAfter);
            savedMob.buffs = JSON.parse(String(data.buffsAfter));
            if (Number(data.hpAfter) > 0) savedMob.serializedBundle = String(data.serializedBundleAfter);
            if (deadPositions.length > 0) levelSnapshot.heaps = data.heaps;
            if (Number(data.hpAfter) === 0) {
              const deletedMobIds = removeDeadNativeMobsFromSnapshot(levelSnapshot, [String(data.entityId)]);
              if (deletedMobIds == null) throw new Error("Validated dead native mob identity disappeared");
              for (const deadMobId of deletedMobIds) {
                this.sql.exec(`DELETE FROM mobs WHERE mob_id = ? AND depth = ?`, deadMobId, this.currentDepth);
              }
            } else {
              this.sql.exec(
                `UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?`,
                savedMob.hp,
                savedMob.ht,
                savedMob.pos,
                mobId,
                this.currentDepth
              );
            }
            this.sql.exec(
              `INSERT INTO room_meta (key,value) VALUES (?,?)
                ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
              `levelSnapshot:${this.currentDepth}`,
              JSON.stringify(levelSnapshot)
            );
            eventType = "CHAR_DAMAGED";
            actionResultPayload = {
              targetId: data.entityId,
              targetType: "MOB",
              targetHpBefore: Number(data.hpBefore),
              targetHtBefore: Number(data.htBefore),
              targetHp: Number(data.hpAfter),
              targetHt: Number(data.htAfter),
              targetPosBefore: Number(data.posBefore),
              targetPosAfter: Number(data.posAfter),
              targetShieldBefore: Number(data.shieldBefore),
              targetShieldAfter: Number(data.shieldAfter),
              targetBuffsBefore: data.buffsBefore,
              targetBuffs: data.buffsAfter,
              targetMobBundleAfter: Number(data.hpAfter) > 0 ? String(data.serializedBundleAfter) : null,
              nativeActorId: Number(savedMob.mobId),
              nativeMobBundleBefore,
              nativeMobBundleAfterEvidence: String(data.serializedBundleAfter),
              nativeMobRewardClassName: String(savedMob.rewardClassName || ""),
              nativeMobRewardEligible: savedMob.rewardEligible === true,
              nativeMobRewardExp: Number(savedMob.rewardExp),
              nativeMobRewardMaxLevel: Number(savedMob.rewardMaxLevel),
              nativeMobRewardSpawningWeight: Number(savedMob.rewardSpawningWeight),
              nativeMobRewardMonkEnergy: Number(savedMob.rewardMonkEnergy),
              sourceType: "ENVIRONMENT",
              sourceClass: data.sourceClass,
              engineResolved: true,
              ...deadPositions.length > 0 ? { heaps: data.heaps } : {}
            };
            actionValid = true;
            actionCost = 0;
          }
        }
      } else if (actionStr === "SYNC_HERO_STATE" && isValidNativeCombatRequestId(msg.requestId)) {
        const data = payload.data;
        if (data?.sourceType === "BUFF_TICK") {
          const playerRow = this.sql.exec(
            "SELECT pos,hp,ht,state FROM players WHERE player_id = ?",
            session.playerId
          ).toArray()[0];
          const previousHeroRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "heroState:" + session.playerId
          ).toArray()[0];
          const savedLevelRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "levelSnapshot:" + this.currentDepth
          ).toArray()[0];
          let previousHeroState = null, beforeHeroState = null;
          let afterHeroState = null, levelSnapshot = null;
          try {
            previousHeroState = previousHeroRow && typeof previousHeroRow.value === "string" ? JSON.parse(String(previousHeroRow.value)) : null;
            beforeHeroState = typeof data.heroStateBeforeJson === "string" ? JSON.parse(data.heroStateBeforeJson) : null;
            afterHeroState = typeof payload.heroStateJson === "string" ? JSON.parse(payload.heroStateJson) : null;
            levelSnapshot = savedLevelRow && typeof savedLevelRow.value === "string" ? JSON.parse(String(savedLevelRow.value)) : null;
          } catch (_) {
            previousHeroState = null;
            beforeHeroState = null;
            afterHeroState = null;
            levelSnapshot = null;
          }
          const levelPublisherRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
          ).toArray()[0];
          const isLevelPublisher = String(levelPublisherRow?.value || "") === session.playerId;
          const levelSize = Number(levelSnapshot?.width || 0) * Number(levelSnapshot?.height || 0);
          const isPoisonBuffTick = String(data?.buffClass || "") === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison";
          const sequenceBefore = Number(data?.sequenceBefore);
          const sequenceBeforeValid = Number.isSafeInteger(sequenceBefore) && sequenceBefore >= 0 && sequenceBefore <= this.currentSequence;
          const lastOwnHeroBuffRow = isPoisonBuffTick ? this.sql.exec(
            "SELECT sequence FROM events WHERE sender_id = ? AND event_type = 'HERO_BUFF_TICKED' ORDER BY sequence DESC LIMIT 1",
            session.playerId
          ).toArray()[0] : null;
          const lastOwnHeroBuffSequence = Number(lastOwnHeroBuffRow?.sequence || 0);
          const sequenceBaselineFresh = sequenceBeforeValid && Number.isSafeInteger(lastOwnHeroBuffSequence) && sequenceBefore >= lastOwnHeroBuffSequence;
          const lifeLinkMobActorIds = !isPoisonBuffTick ? [] : beforeHeroState ? nativeHeroBuffLifeLinkMobActorIds(data.heroStateBeforeJson) : null;
          const lifeLinkMobEntityIds = !isPoisonBuffTick ? [] : sequenceBaselineFresh && lifeLinkMobActorIds !== null && levelSnapshot ? nativeHeroBuffLifeLinkMobEntityIds(data.heroStateBeforeJson, levelSnapshot, []) : null;
          const secondaryMobPayload = !isPoisonBuffTick ? parseAndValidateNativeLifeLinkMobDeltas(
            data.secondaryMobDeltas,
            levelSnapshot?.mobs,
            [],
            levelSize,
            Number(levelSnapshot?.width || 0)
          ) : sequenceBaselineFresh && lifeLinkMobActorIds !== null && lifeLinkMobEntityIds !== null && levelSnapshot ? parseAndValidateNativeLifeLinkMobDeltas(
            data.secondaryMobDeltas,
            levelSnapshot.mobs,
            lifeLinkMobEntityIds,
            levelSize,
            Number(levelSnapshot.width || 0)
          ) : null;
          const lifeLinkMobDamageEvents = isPoisonBuffTick && secondaryMobPayload != null ? buildNativeLifeLinkMobDamageEvents(
            secondaryMobPayload,
            levelSnapshot?.mobs,
            session.playerId,
            sequenceBefore
          ) : [];
          const lifeLinkMobEvidenceValid = !isPoisonBuffTick || lifeLinkMobDamageEvents !== null;
          const secondaryMobRowsMatch = secondaryMobPayload != null && secondaryMobPayload.deltas.every((delta) => {
            const saved = Array.isArray(levelSnapshot?.mobs) ? levelSnapshot.mobs.find((mob) => String(mob?.entityId || "") === String(delta.entityId)) : null;
            if (!saved) return false;
            const row = this.sql.exec(
              "SELECT hp,ht,pos FROM mobs WHERE mob_id = ? AND depth = ?",
              Number(saved.mobId),
              this.currentDepth
            ).toArray()[0];
            return !!row && Number(row.hp) === Number(delta.hpBefore) && Number(row.ht) === Number(delta.htBefore) && Number(row.pos) === Number(delta.posBefore);
          });
          const secondaryDeathPositions = (secondaryMobPayload?.deltas || []).filter((delta) => Number(delta.hpAfter) === 0).map((delta) => Number(delta.posAfter));
          const secondaryLootValid = secondaryMobPayload != null && (secondaryDeathPositions.length === 0 ? secondaryMobPayload.heaps === void 0 : isValidNativeLootSnapshot(
            secondaryMobPayload.heaps,
            levelSnapshot?.heaps,
            secondaryDeathPositions,
            levelSize
          ));
          const secondaryMobAuthority = secondaryMobPayload != null && (lifeLinkMobEntityIds.length === 0 || isLevelPublisher) && (secondaryMobPayload.deltas.length === 0 || isLevelPublisher);
          const secondaryRewardIds = secondaryDeathPositions.length > 0 ? nativeMobKillRewardIds(this.currentDepth, "", 1, secondaryMobPayload?.deltas || []) : [];
          const existingSecondaryRewardIds = (secondaryRewardIds || []).filter((rewardId) => this.sql.exec("SELECT reward_id FROM native_mob_reward_claims WHERE reward_id = ?", rewardId).toArray().length > 0);
          const secondaryRewardsUnclaimed = secondaryRewardIds != null && areNativeMobRewardClaimsAvailable(secondaryRewardIds, existingSecondaryRewardIds);
          const validHeroBuffTick = !!playerRow && !!previousHeroState && !!beforeHeroState && !!afterHeroState && String(playerRow.state) === "ALIVE" && Number(previousHeroState.hp) === Number(playerRow.hp) && Number(previousHeroState.ht) === Number(playerRow.ht) && Number(previousHeroState.pos) === Number(playerRow.pos) && hasCompleteNativeLevelSnapshot(levelSnapshot) && Number(levelSnapshot.depth) === this.currentDepth && Number(levelSnapshot.branch) === 0 && typeof levelSnapshot.locked === "boolean" && isValidNativeHeroStateJson(payload.heroStateJson, {
            hp: Number(afterHeroState.hp),
            ht: Number(playerRow.ht),
            pos: Number(playerRow.pos),
            shielding: Number(afterHeroState.shielding)
          }) && secondaryLootValid && secondaryMobAuthority && secondaryRewardsUnclaimed && lifeLinkMobEvidenceValid && secondaryMobRowsMatch && isValidNativeHeroBuffTick(
            previousHeroRow.value,
            data.heroStateBeforeJson,
            payload.heroStateJson,
            data,
            levelSnapshot,
            lifeLinkMobEntityIds,
            lifeLinkMobDamageEvents,
            secondaryMobPayload.deltas.filter((delta) => Number(delta.hpAfter) === 0).map((delta) => Number(delta.actorId))
          );
          if (!validHeroBuffTick) {
            actionErrorCode = !playerRow ? "BUFF_TICK_PLAYER_MISSING" : !previousHeroState || !beforeHeroState || !afterHeroState ? "BUFF_TICK_HERO_STATE_MISSING" : String(playerRow.state) !== "ALIVE" ? "BUFF_TICK_HERO_NOT_ALIVE" : Number(previousHeroState.hp) !== Number(playerRow.hp) || Number(previousHeroState.ht) !== Number(playerRow.ht) || Number(previousHeroState.pos) !== Number(playerRow.pos) ? "BUFF_TICK_HERO_PRE_STATE_MISMATCH" : !sequenceBaselineFresh ? "BUFF_TICK_STALE_SEQUENCE_BASELINE" : lifeLinkMobActorIds === null || lifeLinkMobEntityIds === null ? "BUFF_TICK_LIFELINK_IDENTITY_INVALID" : secondaryMobPayload === null ? "BUFF_TICK_MOB_DELTA_INVALID" : !lifeLinkMobEvidenceValid ? "BUFF_TICK_MOB_EVIDENCE_INVALID" : !secondaryMobRowsMatch ? "BUFF_TICK_MOB_PRE_STATE_MISMATCH" : !secondaryLootValid ? "BUFF_TICK_LOOT_INVALID" : !secondaryMobAuthority ? "BUFF_TICK_MOB_AUTHORITY_REQUIRED" : !secondaryRewardsUnclaimed ? "BUFF_TICK_REWARD_ALREADY_CLAIMED" : !hasCompleteNativeLevelSnapshot(levelSnapshot) ? "BUFF_TICK_LEVEL_SNAPSHOT_INVALID" : Number(levelSnapshot.depth) !== this.currentDepth || Number(levelSnapshot.branch) !== 0 || typeof levelSnapshot.locked !== "boolean" ? "BUFF_TICK_LEVEL_CONTEXT_INVALID" : !isValidNativeHeroStateJson(payload.heroStateJson, {
              hp: Number(afterHeroState.hp),
              ht: Number(playerRow.ht),
              pos: Number(playerRow.pos),
              shielding: Number(afterHeroState.shielding)
            }) ? "BUFF_TICK_HERO_RESULT_INVALID" : "BUFF_TICK_NATIVE_TRANSITION_INVALID";
          }
          if (validHeroBuffTick) {
            if (secondaryMobPayload.deltas.length > 0) {
              const deadEntityIds = [];
              for (const delta of secondaryMobPayload.deltas) {
                const saved = levelSnapshot.mobs.find((mob) => String(mob?.entityId || "") === String(delta.entityId));
                if (!saved) throw new Error("Validated LifeLink Mob disappeared before commit");
                saved.hp = Number(delta.hpAfter);
                saved.ht = Number(delta.htAfter);
                saved.pos = Number(delta.posAfter);
                saved.shielding = Number(delta.shieldAfter);
                saved.buffs = JSON.parse(String(delta.buffsAfter));
                if (Number(delta.hpAfter) === 0) {
                  deadEntityIds.push(String(delta.entityId));
                } else {
                  saved.serializedBundle = String(delta.serializedBundleAfter);
                  this.sql.exec(
                    "UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?",
                    saved.hp,
                    saved.ht,
                    saved.pos,
                    Number(saved.mobId),
                    this.currentDepth
                  );
                }
              }
              if (deadEntityIds.length > 0) {
                const deletedMobIds = removeDeadNativeMobsFromSnapshot(levelSnapshot, deadEntityIds);
                if (deletedMobIds == null) throw new Error("Validated LifeLink Mob death identity disappeared");
                for (const deadMobId of deletedMobIds) {
                  this.sql.exec("DELETE FROM mobs WHERE mob_id = ? AND depth = ?", deadMobId, this.currentDepth);
                }
                levelSnapshot.heaps = secondaryMobPayload.heaps;
              }
              this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "levelSnapshot:" + this.currentDepth,
                JSON.stringify(levelSnapshot)
              );
            }
            const storedHeroState = String(payload.heroStateJson);
            this.sql.exec(
              "UPDATE players SET hp = ? WHERE player_id = ?",
              Number(afterHeroState.hp),
              session.playerId
            );
            this.sql.exec(
              "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
              "heroState:" + session.playerId,
              storedHeroState
            );
            for (const rewardId of secondaryRewardIds || []) {
              this.sql.exec(
                "INSERT OR IGNORE INTO native_mob_reward_claims (reward_id,player_id,request_id,depth) VALUES (?,?,?,?)",
                rewardId,
                session.playerId,
                String(msg.requestId || ""),
                this.currentDepth
              );
            }
            eventType = "HERO_BUFF_TICKED";
            actionResultPayload = {
              playerId: session.playerId,
              sourceType: "BUFF_TICK",
              buffClass: String(data.buffClass),
              buffId: Number(data.buffId),
              targetHp: Number(afterHeroState.hp),
              targetShielding: Number(afterHeroState.shielding),
              targetHeroStateJson: storedHeroState,
              secondaryMobEntityIds: secondaryMobPayload.deltas.map((delta) => delta.entityId),
              secondaryMobDeltas: secondaryMobPayload,
              nativeLifeLinkAtomicBatch: isPoisonBuffTick && secondaryMobPayload.deltas.length > 0
            };
            actionValid = true;
            actionCost = 0;
          }
        } else if (data?.sourceType === "ENVIRONMENT") {
          const playerRow = this.sql.exec(
            `SELECT pos, hp, ht, state FROM players WHERE player_id = ?`,
            session.playerId
          ).toArray()[0];
          const previousHeroRow = this.sql.exec(
            `SELECT value FROM room_meta WHERE key = ?`,
            `heroState:${session.playerId}`
          ).toArray()[0];
          let previousHeroState = null;
          try {
            previousHeroState = previousHeroRow && typeof previousHeroRow.value === "string" ? JSON.parse(String(previousHeroRow.value)) : null;
          } catch (_) {
            previousHeroState = null;
          }
          const levelRow = this.sql.exec(
            `SELECT width, height FROM levels WHERE depth = ?`,
            this.currentDepth
          ).toArray()[0];
          const levelSize = Number(levelRow?.width || 0) * Number(levelRow?.height || 0);
          const hp = Number(data?.targetHp), ht = Number(data?.targetHt);
          const pos = Number(data?.targetPosAfter), shield = Number(data?.targetShieldAfter);
          let reportedHeroState = null;
          try {
            reportedHeroState = typeof payload.heroStateJson === "string" ? JSON.parse(payload.heroStateJson) : null;
          } catch (_) {
            reportedHeroState = null;
          }
          const isPoisonHeroDeath = hp === 0 && ["DEAD", "SPECTATOR"].includes(String(data?.targetState || "")) && data?.sourceClass === "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Poison";
          let poisonDeathEvidenceValid = !isPoisonHeroDeath;
          let poisonDeathMobPayload = null;
          let poisonDeathLevelSnapshot = null;
          let poisonDeathMobRowsMatch = true;
          let poisonDeathLootValid = true;
          let poisonDeathRewardContract = null;
          let poisonDeathRewardIds = [];
          let poisonDeathEntityIds = [];
          if (isPoisonHeroDeath && data.secondaryMobDeltas !== void 0 && typeof data.heroStateBeforeJson === "string") {
            poisonDeathEvidenceValid = false;
            const publisherRow = this.sql.exec(
              "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
            ).toArray()[0];
            const isLevelPublisher = String(publisherRow?.value || "") === session.playerId;
            const latestHeroBuffRow = this.sql.exec(
              "SELECT sequence FROM events WHERE sender_id = ? AND event_type = 'HERO_BUFF_TICKED' ORDER BY sequence DESC LIMIT 1",
              session.playerId
            ).toArray()[0];
            const sequenceBefore = Number(data.sequenceBefore);
            const lastBuffSequence = Number(latestHeroBuffRow?.sequence || 0);
            const sequenceFresh = Number.isSafeInteger(sequenceBefore) && sequenceBefore >= 0 && sequenceBefore <= this.currentSequence && Number.isSafeInteger(lastBuffSequence) && sequenceBefore >= lastBuffSequence;
            const trustedHeroBefore = previousHeroRow && typeof previousHeroRow.value === "string" && hasMatchingNativeHeroStateSnapshot(data.heroStateBeforeJson, String(previousHeroRow.value));
            const linkedActorIds = trustedHeroBefore ? nativeHeroBuffLifeLinkMobActorIds(data.heroStateBeforeJson) : null;
            const snapshotRow = this.sql.exec(
              "SELECT value FROM room_meta WHERE key = ?",
              "levelSnapshot:" + this.currentDepth
            ).toArray()[0];
            try {
              poisonDeathLevelSnapshot = snapshotRow && typeof snapshotRow.value === "string" ? JSON.parse(String(snapshotRow.value)) : null;
            } catch (_) {
              poisonDeathLevelSnapshot = null;
            }
            const linkedEntityIds = sequenceFresh && linkedActorIds !== null && poisonDeathLevelSnapshot ? nativeHeroBuffLifeLinkMobEntityIds(data.heroStateBeforeJson, poisonDeathLevelSnapshot, []) : null;
            poisonDeathMobPayload = isLevelPublisher && sequenceFresh && linkedActorIds !== null && linkedEntityIds !== null && poisonDeathLevelSnapshot ? parseAndValidateNativeLifeLinkMobDeltas(
              data.secondaryMobDeltas,
              poisonDeathLevelSnapshot.mobs,
              linkedEntityIds,
              levelSize,
              Number(poisonDeathLevelSnapshot.width || 0)
            ) : null;
            const syntheticMobEvents = poisonDeathMobPayload ? buildNativeLifeLinkMobDamageEvents(
              poisonDeathMobPayload,
              poisonDeathLevelSnapshot.mobs,
              session.playerId,
              sequenceBefore
            ) : null;
            const deadEvents = syntheticMobEvents == null ? [] : syntheticMobEvents.filter((event) => Number(event?.payload?.targetHp) === 0);
            const deadActorIds = deadEvents.map((event) => Number(event.payload.nativeActorId));
            const deadDeltas = (poisonDeathMobPayload?.deltas || []).filter((delta) => Number(delta.hpAfter) === 0).map((delta) => ({ entityId: String(delta.entityId), hpAfter: 0 }));
            poisonDeathEntityIds = deadDeltas.map((delta) => delta.entityId);
            const poisonDeathPositions = (poisonDeathMobPayload?.deltas || []).filter((delta) => Number(delta.hpAfter) === 0).map((delta) => Number(delta.posAfter));
            poisonDeathLootValid = poisonDeathMobPayload != null && (poisonDeathPositions.length === 0 ? poisonDeathMobPayload.heaps === void 0 : isValidNativeLootSnapshot(
              poisonDeathMobPayload.heaps,
              poisonDeathLevelSnapshot?.heaps,
              poisonDeathPositions,
              levelSize
            ));
            poisonDeathMobRowsMatch = poisonDeathMobPayload != null && poisonDeathMobPayload.deltas.every((delta) => {
              const saved = poisonDeathLevelSnapshot.mobs.find((mob) => String(mob?.entityId || "") === String(delta.entityId));
              if (!saved) return false;
              const row = this.sql.exec(
                "SELECT hp,ht,pos FROM mobs WHERE mob_id = ? AND depth = ?",
                Number(saved.mobId),
                this.currentDepth
              ).toArray()[0];
              return !!row && Number(row.hp) === Number(delta.hpBefore) && Number(row.ht) === Number(delta.htBefore) && Number(row.pos) === Number(delta.posBefore);
            });
            if (isLevelPublisher && sequenceFresh && trustedHeroBefore && linkedActorIds !== null && linkedEntityIds !== null && poisonDeathMobPayload != null && syntheticMobEvents != null && poisonDeathMobRowsMatch) {
              poisonDeathRewardContract = validateNativeLifeLinkEnvironmentDeathRewardTransition(
                previousHeroRow?.value,
                payload.heroStateJson,
                syntheticMobEvents,
                deadActorIds,
                sequenceBefore,
                poisonDeathLevelSnapshot
              );
              if (poisonDeathRewardContract) poisonDeathEvidenceValid = true;
            }
            if (poisonDeathEvidenceValid && deadDeltas.length > 0) {
              const rewardIds = nativeMobKillRewardIds(this.currentDepth, "", 1, deadDeltas);
              const existingRewardIds = (rewardIds || []).filter((rewardId) => this.sql.exec(
                "SELECT reward_id FROM native_mob_reward_claims WHERE reward_id = ?",
                rewardId
              ).toArray().length > 0);
              if (!rewardIds || !areNativeMobRewardClaimsAvailable(rewardIds, existingRewardIds)) {
                poisonDeathEvidenceValid = false;
              } else {
                poisonDeathRewardIds = rewardIds;
              }
            }
          } else if (isPoisonHeroDeath) {
            poisonDeathEvidenceValid = true;
            const latestHeroBuffRow = this.sql.exec(
              "SELECT sequence FROM events WHERE sender_id = ? AND event_type = 'HERO_BUFF_TICKED' ORDER BY sequence DESC LIMIT 1",
              session.playerId
            ).toArray()[0];
            const sequenceBefore = Number(latestHeroBuffRow?.sequence || 0);
            const linkedActorIds = nativeHeroBuffLifeLinkMobActorIds(previousHeroRow?.value);
            const acceptedLifeLinkEvents = Number.isSafeInteger(sequenceBefore) && sequenceBefore >= 0 && sequenceBefore <= this.currentSequence && linkedActorIds !== null ? this.sql.exec(
              "SELECT sequence,sender_id,event_type,payload FROM events WHERE sequence > ? AND sender_id = ? AND event_type = 'CHAR_DAMAGED' ORDER BY sequence ASC LIMIT 513",
              sequenceBefore,
              session.playerId
            ).toArray() : [];
            if (linkedActorIds === null || acceptedLifeLinkEvents.length > 512) {
              poisonDeathEvidenceValid = false;
            } else {
              const linked = new Set(linkedActorIds);
              const seenActors = /* @__PURE__ */ new Set();
              const deadActorIds = [];
              const deadDeltas = [];
              for (const event of acceptedLifeLinkEvents) {
                let evidence = null;
                try {
                  evidence = typeof event.payload === "string" ? JSON.parse(event.payload) : event.payload;
                } catch (_) {
                  evidence = null;
                }
                const actorId = Number(evidence?.nativeActorId);
                const entityId = String(evidence?.targetId || "");
                const targetHp = Number(evidence?.targetHp);
                if (String(event.event_type || "") !== "CHAR_DAMAGED" || String(event.sender_id || "") !== session.playerId || evidence?.sourceType !== "ENVIRONMENT" || evidence?.sourceClass !== "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.LifeLink" || evidence?.targetType !== "MOB" || !Number.isInteger(actorId) || actorId < 1 || !linked.has(actorId) || seenActors.has(actorId) || !/^[A-Za-z0-9._:-]{8,80}$/.test(entityId) || !Number.isInteger(targetHp) || targetHp < 0) {
                  poisonDeathEvidenceValid = false;
                  break;
                }
                seenActors.add(actorId);
                if (targetHp === 0) {
                  deadActorIds.push(actorId);
                  deadDeltas.push({ entityId, hpAfter: 0 });
                  poisonDeathEntityIds.push(entityId);
                }
              }
              const savedLevelRow = this.sql.exec(
                "SELECT value FROM room_meta WHERE key = ?",
                "levelSnapshot:" + this.currentDepth
              ).toArray()[0];
              let rewardLevelSnapshot = null;
              try {
                rewardLevelSnapshot = savedLevelRow && typeof savedLevelRow.value === "string" ? JSON.parse(String(savedLevelRow.value)) : null;
              } catch (_) {
                rewardLevelSnapshot = null;
              }
              if (poisonDeathEvidenceValid) {
                poisonDeathRewardContract = validateNativeLifeLinkEnvironmentDeathRewardTransition(
                  previousHeroRow?.value,
                  payload.heroStateJson,
                  acceptedLifeLinkEvents,
                  deadActorIds,
                  sequenceBefore,
                  rewardLevelSnapshot
                );
                if (!poisonDeathRewardContract) poisonDeathEvidenceValid = false;
              }
              if (poisonDeathEvidenceValid && deadDeltas.length > 0) {
                const rewardIds = nativeMobKillRewardIds(this.currentDepth, "", 1, deadDeltas);
                const existingRewardIds = (rewardIds || []).filter((rewardId) => this.sql.exec(
                  "SELECT reward_id FROM native_mob_reward_claims WHERE reward_id = ?",
                  rewardId
                ).toArray().length > 0);
                if (!rewardIds || !areNativeMobRewardClaimsAvailable(rewardIds, existingRewardIds)) {
                  poisonDeathEvidenceValid = false;
                } else {
                  poisonDeathRewardIds = rewardIds;
                }
              }
            }
          }
          const mergedJson = mergeNativeHeroState(
            previousHeroRow?.value,
            payload.heroStateJson,
            { hp, ht, pos, shielding: shield },
            data?.targetBuffs
          );
          const mergedExperienceBundle = mergeNativeLifeLinkDeathExperienceBundle(
            previousHeroState?.combatBundle,
            reportedHeroState?.combatBundle,
            poisonDeathRewardContract?.allowExperienceChange === true
          );
          let finalMergedJson = null;
          try {
            if (mergedJson != null && mergedExperienceBundle != null) {
              const mergedHero = JSON.parse(mergedJson);
              mergedHero.combatBundle = mergedExperienceBundle;
              finalMergedJson = JSON.stringify(mergedHero);
            }
          } catch (_) {
            finalMergedJson = null;
          }
          const validEnvironmentDamage = !!playerRow && previousHeroState != null && isValidNativeEnvironmentDamage(data, {
            ...playerRow,
            levelSize,
            levelWidth: Number(levelRow?.width || 0),
            heroState: previousHeroState,
            shielding: previousHeroState.shielding
          }) && Number(previousHeroState.hp) === Number(playerRow.hp) && Number(previousHeroState.ht) === Number(playerRow.ht) && Number(previousHeroState.pos) === Number(playerRow.pos) && Number(previousHeroState.shielding) === Number(data.targetShieldBefore) && isValidNativeHeroStateJson(payload.heroStateJson, { hp, ht, pos, shielding: shield }) && isValidNativeCombatBuffs(data?.targetBuffs) && poisonDeathEvidenceValid && poisonDeathMobRowsMatch && poisonDeathLootValid && finalMergedJson != null && (pos === Number(playerRow.pos) || this.isValidCombatTargetPosition(pos, this.currentDepth) && this.isCombatDestinationFree(pos, this.currentDepth, "PLAYER", session.playerId));
          if (validEnvironmentDamage) {
            if (poisonDeathMobPayload != null && poisonDeathLevelSnapshot != null && poisonDeathMobPayload.deltas.length > 0) {
              const deadEntityIds = [];
              for (const delta of poisonDeathMobPayload.deltas) {
                const saved = poisonDeathLevelSnapshot.mobs.find((mob) => String(mob?.entityId || "") === String(delta.entityId));
                if (!saved) throw new Error("Validated lethal Poison LifeLink Mob disappeared before commit");
                saved.hp = Number(delta.hpAfter);
                saved.ht = Number(delta.htAfter);
                saved.pos = Number(delta.posAfter);
                saved.shielding = Number(delta.shieldAfter);
                saved.buffs = JSON.parse(String(delta.buffsAfter));
                if (Number(delta.hpAfter) === 0) {
                  deadEntityIds.push(String(delta.entityId));
                } else {
                  saved.serializedBundle = String(delta.serializedBundleAfter);
                  this.sql.exec(
                    "UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?",
                    saved.hp,
                    saved.ht,
                    saved.pos,
                    Number(saved.mobId),
                    this.currentDepth
                  );
                }
              }
              if (deadEntityIds.length > 0) {
                const deletedMobIds = removeDeadNativeMobsFromSnapshot(poisonDeathLevelSnapshot, deadEntityIds);
                if (deletedMobIds == null) throw new Error("Validated lethal Poison LifeLink death identity disappeared");
                for (const deadMobId of deletedMobIds) {
                  this.sql.exec("DELETE FROM mobs WHERE mob_id = ? AND depth = ?", deadMobId, this.currentDepth);
                }
                poisonDeathLevelSnapshot.heaps = poisonDeathMobPayload.heaps;
              }
              this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "levelSnapshot:" + this.currentDepth,
                JSON.stringify(poisonDeathLevelSnapshot)
              );
            }
            const oldState = String(playerRow.state);
            const competitiveDeath = this.recordCompetitiveDeath(
              session.playerId,
              oldState,
              Number(playerRow.hp),
              hp,
              null
            );
            if (competitiveDeath?.respawnId) competitiveRespawnRecipients.add(session.playerId);
            const survivalNextState = this.recordSurvivalDeath(session.playerId, oldState, Number(playerRow.hp), hp);
            const newState = this.gameMode === "COOP_DUNGEON" ? coopDeathStateFromHeroStateJson(finalMergedJson) : hp > 0 ? "ALIVE" : competitiveDeath?.state || (this.gameMode === "DEATHMATCH" ? "RESPAWNING" : this.gameMode === "PVP_ARENA" ? "SPECTATOR" : survivalNextState || "DEAD");
            const storedHeroState = String(finalMergedJson);
            this.sql.exec(
              `UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?`,
              hp,
              ht,
              pos,
              newState,
              session.playerId
            );
            this.sql.exec(
              `INSERT INTO room_meta (key,value) VALUES (?,?)
                  ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
              `heroState:${session.playerId}`,
              storedHeroState
            );
            this.recordCoopLifeStateChange(session.playerId, oldState, newState);
            if (!competitiveDeath && !survivalNextState && this.gameMode !== "DEATHMATCH" && this.gameMode !== "PVP_ARENA" && oldState === "ALIVE" && (newState === "DEAD" || newState === "SPECTATOR")) {
              this.sql.exec(`UPDATE players SET deaths = deaths + 1 WHERE player_id = ?`, session.playerId);
            }
            for (const rewardId of poisonDeathRewardIds) {
              this.sql.exec(
                "INSERT OR IGNORE INTO native_mob_reward_claims (reward_id,player_id,request_id,depth) VALUES (?,?,?,?)",
                rewardId,
                session.playerId,
                String(msg.requestId || ""),
                this.currentDepth
              );
            }
            eventType = "PLAYER_DAMAGED";
            actionResultPayload = {
              playerId: session.playerId,
              targetId: session.playerId,
              targetType: "PLAYER",
              sourceType: "ENVIRONMENT",
              sourceClass: data.sourceClass,
              targetHpBefore: Number(data.targetHpBefore),
              targetHtBefore: Number(data.targetHtBefore),
              targetHp: hp,
              targetHt: ht,
              targetPos: Number(data.targetPosBefore),
              targetPosAfter: pos,
              targetShieldBefore: Number(data.targetShieldBefore),
              targetShieldAfter: shield,
              targetBuffsBefore: data.targetBuffsBefore,
              targetBuffs: data.targetBuffs,
              targetHeroStateJson: storedHeroState,
              targetState: newState,
              damage: Number(data.damage),
              effectiveDamage: Number(data.effectiveDamage),
              engineResolved: true,
              nativeLifeLinkDeathEntityIds: poisonDeathEntityIds,
              ...poisonDeathMobPayload == null ? {} : {
                secondaryMobDeltas: poisonDeathMobPayload,
                nativeLifeLinkAtomicBatch: true
              }
            };
            actionValid = true;
            actionCost = 0;
          }
        } else {
          const hp = data?.targetHp;
          const ht = data?.targetHt;
          const damage = data?.damage;
          const targetPosBefore = data?.targetPosBefore;
          const targetPosAfter = data?.targetPosAfter;
          const targetShieldBefore = data?.targetShieldBefore;
          const targetShieldAfter = data?.targetShieldAfter;
          const damageTargetId = typeof data?.targetPlayerId === "string" && data.targetPlayerId.length > 0 && data.targetPlayerId.length <= 80 ? data.targetPlayerId : null;
          const playerRow = damageTargetId == null ? null : this.sql.exec(
            `SELECT pos, hp, ht, state FROM players WHERE player_id = ?`,
            damageTargetId
          ).toArray()[0];
          const previousHeroRow = damageTargetId == null ? null : this.sql.exec(
            `SELECT value FROM room_meta WHERE key = ?`,
            `heroState:${damageTargetId}`
          ).toArray()[0];
          let previousHeroState = null;
          try {
            previousHeroState = previousHeroRow && typeof previousHeroRow.value === "string" ? JSON.parse(String(previousHeroRow.value)) : null;
          } catch (_) {
            previousHeroState = null;
          }
          const sourceLevelRow = this.sql.exec(
            `SELECT value FROM room_meta WHERE key = ?`,
            `levelSnapshot:${this.currentDepth}`
          ).toArray()[0];
          let sourceLevel = null;
          try {
            sourceLevel = sourceLevelRow && typeof sourceLevelRow.value === "string" ? JSON.parse(String(sourceLevelRow.value)) : null;
          } catch (_) {
            sourceLevel = null;
          }
          const sourceMobId = resolveServerMobIdByEntityId(sourceLevel, data?.sourceEntityId);
          const sourceMob = sourceMobId == null ? [] : this.sql.exec(
            `SELECT pos, hp, ht FROM mobs WHERE mob_id = ? AND depth = ?`,
            sourceMobId,
            this.currentDepth
          ).toArray();
          const mobPublisherRow = this.sql.exec("SELECT value FROM room_meta WHERE key = 'levelPublisher'").toArray()[0];
          const sourceMobAuthority = isAuthorizedNativeMobOwner(session.playerId, String(mobPublisherRow?.value || ""));
          const authorizedDamageTarget = resolveAuthorizedNativeMobDamageTarget(
            session.playerId,
            String(mobPublisherRow?.value || ""),
            data?.targetPlayerId
          );
          const levelRow = this.sql.exec(`SELECT width, height FROM levels WHERE depth = ?`, this.currentDepth).toArray()[0];
          const width = Number(levelRow?.width || 0), height = Number(levelRow?.height || 0);
          const levelSize = width * height;
          const sourcePos = Number(data?.sourcePos);
          const sourceDistance = playerRow && width > 0 ? Math.max(
            Math.abs(sourcePos % width - Number(targetPosBefore) % width),
            Math.abs(Math.floor(sourcePos / width) - Math.floor(Number(targetPosBefore) / width))
          ) : Number.POSITIVE_INFINITY;
          const targetMoveDistance = playerRow && width > 0 ? Math.max(
            Math.abs(Number(targetPosAfter) % width - Number(targetPosBefore) % width),
            Math.abs(Math.floor(Number(targetPosAfter) / width) - Math.floor(Number(targetPosBefore) / width))
          ) : Number.POSITIVE_INFINITY;
          const sourceMobHpBefore = Number(data?.sourceMobHpBefore);
          const sourceMobHtBefore = Number(data?.sourceMobHtBefore);
          const sourceMobHpAfter = Number(data?.sourceMobHpAfter);
          const sourceMobHtAfter = Number(data?.sourceMobHtAfter);
          const sourceMobShieldBefore = Number(data?.sourceMobShieldBefore);
          const sourceMobShieldAfter = Number(data?.sourceMobShieldAfter);
          const sourceMobPosBefore = Number(data?.sourceMobPosBefore);
          const sourceMobPosAfter = Number(data?.sourceMobPosAfter);
          const sourceMobMoveDistance = width > 0 ? Math.max(
            Math.abs(sourceMobPosAfter % width - sourceMobPosBefore % width),
            Math.abs(Math.floor(sourceMobPosAfter / width) - Math.floor(sourceMobPosBefore / width))
          ) : Number.POSITIVE_INFINITY;
          const sourceMobDestinationValid = Number.isInteger(sourceMobPosAfter) && sourceMobPosAfter >= 0 && sourceMobPosAfter < levelSize && sourceMobMoveDistance <= 8 && (sourceMobPosAfter === sourceMobPosBefore || this.isValidCombatTargetPosition(sourceMobPosAfter, this.currentDepth) && this.isCombatDestinationFree(sourceMobPosAfter, this.currentDepth, "MOB", Number(sourceMobId)));
          let sourceMobBuffsBeforeParsed = null, sourceMobBuffsAfterParsed = null;
          try {
            sourceMobBuffsBeforeParsed = JSON.parse(String(data?.sourceMobBuffsBefore));
            sourceMobBuffsAfterParsed = JSON.parse(String(data?.sourceMobBuffs));
          } catch (_) {
            sourceMobBuffsBeforeParsed = null;
            sourceMobBuffsAfterParsed = null;
          }
          const sourceMobBuffsChanged = comparableBuffs(sourceMobBuffsBeforeParsed) !== comparableBuffs(sourceMobBuffsAfterParsed);
          let targetBuffsBeforeParsed = null, targetBuffsAfterParsed = null;
          try {
            targetBuffsBeforeParsed = JSON.parse(String(data?.targetBuffsBefore));
            targetBuffsAfterParsed = JSON.parse(String(data?.targetBuffs));
          } catch (_) {
            targetBuffsBeforeParsed = null;
            targetBuffsAfterParsed = null;
          }
          const targetBuffsChanged = comparableBuffs(targetBuffsBeforeParsed) !== comparableBuffs(targetBuffsAfterParsed);
          const targetHeroCombatChanged = Number(hp) !== Number(playerRow?.hp) || damage > 0 || targetShieldAfter < targetShieldBefore || Number(targetPosAfter) !== Number(targetPosBefore) || targetBuffsChanged;
          const sourceMobReportedChanged = sourceMobHpAfter !== sourceMobHpBefore || sourceMobShieldAfter !== sourceMobShieldBefore || sourceMobPosAfter !== sourceMobPosBefore || sourceMobBuffsChanged || sourceMobHpAfter <= 0;
          const savedSourceMobBefore = Array.isArray(sourceLevel?.mobs) ? sourceLevel.mobs.find((mob) => Number(mob?.mobId) === Number(sourceMobId)) : null;
          const sourceMobPreStateMatchesSnapshot = !!savedSourceMobBefore && Number(savedSourceMobBefore.hp) === sourceMobHpBefore && Number(savedSourceMobBefore.ht) === sourceMobHtBefore && hasMatchingNativeMobShieldSnapshot(
            data?.sourceMobShieldBefore,
            data?.sourceMobShieldAfter,
            savedSourceMobBefore.shielding
          ) && Number(savedSourceMobBefore.pos) === sourceMobPosBefore && hasMatchingNativeBuffSnapshot(sourceMobBuffsBeforeParsed, savedSourceMobBefore.buffs);
          const sourceMobLootValid = sourceMobHpAfter > 0 ? data?.heaps === void 0 : isValidNativeLootSnapshot(data?.heaps, sourceLevel?.heaps, sourceMobPosAfter, levelSize);
          const sourceMobStateValid = hasStrictNativeSourceMobState(data) && isValidNativeCombatBuffs(data?.sourceMobBuffsBefore) && sourceMob.length > 0 && sourceMobHpBefore === Number(sourceMob[0].hp) && sourceMobHtBefore === Number(sourceMob[0].ht) && sourceMobPosBefore === sourcePos && sourceMobPreStateMatchesSnapshot && sourceMobHpAfter >= 0 && sourceMobHpAfter <= sourceMobHpBefore && sourceMobHtAfter === sourceMobHtBefore && isValidNativeHpTransition(sourceMobHpBefore, sourceMobHpAfter, Number(data.sourceMobDamage)) && sourceMobDestinationValid && sourceMobLootValid && isValidNativeCombatBuffs(data.sourceMobBuffs) && isValidNativeMobBundle(data.sourceMobBundleAfter);
          const reportedDamagedHeroState = (() => {
            try {
              return typeof payload.heroStateJson === "string" ? JSON.parse(payload.heroStateJson) : null;
            } catch (_) {
              return null;
            }
          })();
          const survivalAnkhDeath = this.gameMode === "SURVIVAL" && previousHeroState != null && hasValidBlessedAnkhConsumption(previousHeroRow?.value, payload.heroStateJson) && Number(data?.ankhCountBefore) === Number(previousHeroState.ankhCount) && Number(data?.ankhCountAfter) === Number(reportedDamagedHeroState?.ankhCount) && Number(data?.blessedAnkhCountBefore) === Number(previousHeroState.blessedAnkhCount) && Number(data?.blessedAnkhCountAfter) === Number(reportedDamagedHeroState?.blessedAnkhCount) && Number(hp) === Math.floor(Number(ht) / 4) && Number(hp) > 0 && Number(data?.damage) === 0;
          const acceptedDamageHp = survivalAnkhDeath ? 0 : Number(hp);
          const acceptedDamageHeroStateJson = survivalAnkhDeath && reportedDamagedHeroState ? JSON.stringify({
            ...reportedDamagedHeroState,
            hp: 0,
            ankhCount: Number(previousHeroState.ankhCount),
            blessedAnkhCount: Number(previousHeroState.blessedAnkhCount),
            inventoryBundle: previousHeroState.inventoryBundle
          }) : payload.heroStateJson;
          const newHeroStateValid = isValidNativeHeroStateJson(acceptedDamageHeroStateJson, {
            hp: acceptedDamageHp,
            ht: Number(ht),
            pos: Number(targetPosAfter),
            shielding: Number(targetShieldAfter)
          });
          const ankhRescue = !survivalAnkhDeath && previousHeroState != null && hasValidBlessedAnkhConsumption(previousHeroRow?.value, payload.heroStateJson) && Number(data?.ankhCountBefore) === Number(previousHeroState.ankhCount) && Number(data?.ankhCountAfter) === Number(reportedDamagedHeroState?.ankhCount) && Number(data?.blessedAnkhCountBefore) === Number(previousHeroState.blessedAnkhCount) && Number(data?.blessedAnkhCountAfter) === Number(reportedDamagedHeroState?.blessedAnkhCount) && Number(hp) === Math.floor(Number(ht) / 4) && Number(hp) > 0 && Number(data?.damage) === 0;
          const mergedDamagedHeroStateJson = mergeNativeHeroState(
            previousHeroRow?.value,
            acceptedDamageHeroStateJson,
            { hp: acceptedDamageHp, ht: Number(ht), pos: Number(targetPosAfter), shielding: Number(targetShieldAfter) },
            data?.targetBuffs,
            ankhRescue,
            true,
            !ankhRescue,
            !ankhRescue
          );
          const geometryValid = data?.sourceAttackKind === (sourceDistance <= 1 ? "MELEE" : "RANGED") && (sourceDistance <= 1 ? this.isMeleeAdjacent(sourcePos, Number(targetPosBefore), this.currentDepth) : sourceDistance <= 8 && this.hasLineOfSight(sourcePos, Number(targetPosBefore), this.currentDepth));
          const targetPosValid = Number.isInteger(targetPosAfter) && targetPosAfter >= 0 && targetPosAfter < levelSize && targetMoveDistance <= 8 && (targetPosAfter === targetPosBefore || this.isValidCombatTargetPosition(Number(targetPosAfter), this.currentDepth) && this.isCombatDestinationFree(Number(targetPosAfter), this.currentDepth, "PLAYER", damageTargetId));
          const previousHp = Number(playerRow?.hp);
          const previousHt = Number(playerRow?.ht);
          const noEffectOutcomeValid = isValidNativeMobNoEffectOutcome(data, {
            hp: Number(playerRow?.hp),
            ht: Number(playerRow?.ht),
            pos: Number(playerRow?.pos),
            shielding: Number(previousHeroState?.shielding)
          });
          const validDamage = damageTargetId != null && authorizedDamageTarget === damageTargetId && !!playerRow && String(playerRow.state) === "ALIVE" && sourceMobAuthority && hasStrictNativeDamageFields(data) && data.targetPlayerId === damageTargetId && hasMatchingNativeHeroBuffSnapshot(data.targetBuffsBefore, previousHeroState) && data.combatDepth === this.currentDepth && Number.isInteger(hp) && Number.isInteger(ht) && Number.isInteger(damage) && Number.isInteger(targetPosBefore) && targetPosBefore === Number(playerRow.pos) && Number.isInteger(targetPosAfter) && Number.isInteger(targetShieldBefore) && Number.isInteger(targetShieldAfter) && (previousHeroState == null || !Number.isInteger(previousHeroState?.shielding) || targetShieldBefore === previousHeroState.shielding) && targetShieldBefore >= 0 && targetShieldBefore <= 1e5 && targetShieldAfter >= 0 && targetShieldAfter <= 1e5 && hp >= 0 && (ankhRescue || survivalAnkhDeath || hp <= previousHp) && ht === previousHt && data.targetHpBefore === previousHp && data.targetHtBefore === previousHt && (ankhRescue ? hp > 0 && hp === Math.floor(ht / 4) && damage === 0 : survivalAnkhDeath ? acceptedDamageHp === 0 && hp > 0 && hp === Math.floor(ht / 4) && damage === 0 : isValidNativeHpTransition(previousHp, hp, damage)) && (ankhRescue || survivalAnkhDeath || isValidNativeDamageAccounting(
            previousHp,
            targetShieldBefore,
            hp,
            targetShieldAfter,
            data.effectiveDamage
          )) && (targetHeroCombatChanged || sourceMobReportedChanged || noEffectOutcomeValid) && newHeroStateValid && mergedDamagedHeroStateJson != null && isValidNativeCombatBuffs(data.targetBuffs) && sourceMob.length > 0 && Number(sourceMob[0].hp) > 0 && Number(sourceMob[0].pos) === sourcePos && sourceMobPreStateMatchesSnapshot && geometryValid && targetPosValid && sourceMobAuthority && sourceMobStateValid;
          if (validDamage) {
            const oldState = String(playerRow.state);
            const competitiveDeath = this.recordCompetitiveDeath(
              damageTargetId,
              oldState,
              Number(playerRow.hp),
              hp,
              null
            );
            if (competitiveDeath?.respawnId) competitiveRespawnRecipients.add(damageTargetId);
            const survivalNextState = this.recordSurvivalDeath(damageTargetId, oldState, Number(playerRow.hp), acceptedDamageHp);
            const newState = this.gameMode === "COOP_DUNGEON" ? coopDeathStateFromHeroStateJson(mergedDamagedHeroStateJson) : acceptedDamageHp > 0 ? "ALIVE" : competitiveDeath?.state || (this.gameMode === "DEATHMATCH" ? "RESPAWNING" : this.gameMode === "PVP_ARENA" ? "SPECTATOR" : survivalNextState || "DEAD");
            this.sql.exec(
              `UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?`,
              acceptedDamageHp,
              ht,
              targetPosAfter,
              newState,
              damageTargetId
            );
            this.sql.exec(
              `INSERT INTO room_meta (key,value) VALUES (?,?)
                ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
              `heroState:${damageTargetId}`,
              mergedDamagedHeroStateJson
            );
            this.recordCoopLifeStateChange(damageTargetId, oldState, newState);
            const savedSourceMob = (Array.isArray(sourceLevel?.mobs) ? sourceLevel.mobs : []).find((mob) => Number(mob?.mobId) === Number(sourceMobId));
            if (!savedSourceMob) throw new Error("Accepted source mob missing from native snapshot");
            const committedSourceMobHp = sourceMobAuthority ? sourceMobHpAfter : Number(savedSourceMob.hp);
            const committedSourceMobHt = sourceMobAuthority ? sourceMobHtAfter : Number(savedSourceMob.ht);
            const committedSourceMobShield = sourceMobAuthority ? Number(data.sourceMobShieldAfter) : Number(savedSourceMob.shielding);
            const committedSourceMobPos = sourceMobAuthority ? sourceMobPosAfter : Number(savedSourceMob.pos);
            const committedSourceMobBuffs = sourceMobAuthority ? data.sourceMobBuffs : JSON.stringify(savedSourceMob.buffs);
            if (sourceMobAuthority) {
              savedSourceMob.hp = committedSourceMobHp;
              savedSourceMob.ht = committedSourceMobHt;
              savedSourceMob.shielding = committedSourceMobShield;
              savedSourceMob.pos = committedSourceMobPos;
              savedSourceMob.buffs = JSON.parse(String(committedSourceMobBuffs));
              if (committedSourceMobHp > 0) {
                savedSourceMob.serializedBundle = String(data.sourceMobBundleAfter);
                this.sql.exec(
                  `UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?`,
                  committedSourceMobHp,
                  committedSourceMobHt,
                  committedSourceMobPos,
                  sourceMobId,
                  this.currentDepth
                );
              } else {
                sourceLevel.heaps = data.heaps;
                const deletedMobIds = removeDeadNativeMobsFromSnapshot(sourceLevel, [String(data.sourceEntityId)]);
                if (deletedMobIds == null) throw new Error("Validated dead source mob identity disappeared");
                for (const deadMobId of deletedMobIds) {
                  this.sql.exec(`DELETE FROM mobs WHERE mob_id = ? AND depth = ?`, deadMobId, this.currentDepth);
                }
              }
              this.sql.exec(
                `INSERT INTO room_meta (key,value) VALUES (?,?)
                  ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
                `levelSnapshot:${this.currentDepth}`,
                JSON.stringify(sourceLevel)
              );
            }
            if (!competitiveDeath && !survivalNextState && this.gameMode !== "DEATHMATCH" && this.gameMode !== "PVP_ARENA" && oldState === "ALIVE" && (newState === "DEAD" || newState === "SPECTATOR")) {
              this.sql.exec(`UPDATE players SET deaths = deaths + 1 WHERE player_id = ?`, damageTargetId);
            }
            eventType = "PLAYER_DAMAGED";
            actionResultPayload = {
              attackerId: data.sourceEntityId,
              attackerType: "MOB",
              attackerPos: sourcePos,
              sourceType: "MOB",
              sourceEntityId: data.sourceEntityId,
              sourcePos,
              sourceAttackKind: data.sourceAttackKind,
              attackKind: data.sourceAttackKind,
              engineDistance: sourceDistance,
              engineActionCost: data.sourceActionCost,
              targetId: damageTargetId,
              targetPlayerId: damageTargetId,
              targetType: "PLAYER",
              targetHpBefore: previousHp,
              targetHtBefore: previousHt,
              targetHp: acceptedDamageHp,
              targetHt: ht,
              targetPos: targetPosBefore,
              targetPosAfter,
              targetShieldBefore,
              targetShieldAfter,
              targetState: newState,
              hit: data.engineHit === true,
              engineHit: data.engineHit === true,
              ankhCountBefore: data.ankhCountBefore,
              ankhCountAfter: data.ankhCountAfter,
              blessedAnkhCountBefore: data.blessedAnkhCountBefore,
              blessedAnkhCountAfter: data.blessedAnkhCountAfter,
              damage,
              effectiveDamage: Number(data.effectiveDamage) || damage,
              targetBuffsBefore: data.targetBuffsBefore,
              targetBuffs: data.targetBuffs,
              targetHeroStateJson: mergedDamagedHeroStateJson,
              sourceMobHpBefore,
              sourceMobHtBefore,
              sourceMobShieldBefore: Number(data.sourceMobShieldBefore),
              sourceMobHpAfter: committedSourceMobHp,
              sourceMobHtAfter: committedSourceMobHt,
              sourceMobShieldAfter: committedSourceMobShield,
              sourceMobPosBefore,
              sourceMobPosAfter: committedSourceMobPos,
              sourceMobDamage: sourceMobAuthority ? Number(data.sourceMobDamage) : 0,
              sourceMobBuffsBefore: data.sourceMobBuffsBefore,
              sourceMobBuffs: committedSourceMobBuffs,
              sourceMobBundleAfter: sourceMobAuthority && committedSourceMobHp > 0 ? String(data.sourceMobBundleAfter) : null,
              sourceMobResyncRequired: !sourceMobAuthority && sourceMobReportedChanged,
              ...sourceMobAuthority && committedSourceMobHp <= 0 ? { heaps: data.heaps } : {},
              attackerStateJson: null,
              engineResolved: true
            };
            actionValid = true;
            actionCost = 0;
          }
        }
      } else if (actionStr === "REVIVE" && isValidNativeCombatRequestId(msg.requestId)) {
        const data = payload.data || {};
        const playerRow = this.sql.exec(
          `SELECT pos, hp, ht, state FROM players WHERE player_id = ?`,
          session.playerId
        ).toArray()[0];
        const previousHeroRow = this.sql.exec(
          `SELECT value FROM room_meta WHERE key = ?`,
          `heroState:${session.playerId}`
        ).toArray()[0];
        let previousHeroState = null, reportedHeroState = null;
        try {
          previousHeroState = previousHeroRow && typeof previousHeroRow.value === "string" ? JSON.parse(String(previousHeroRow.value)) : null;
          reportedHeroState = typeof payload.heroStateJson === "string" ? JSON.parse(payload.heroStateJson) : null;
        } catch (_) {
          previousHeroState = null;
          reportedHeroState = null;
        }
        const hp = Number(data.targetHp), ht = Number(data.targetHt), pos = Number(data.targetPosAfter);
        const hpBefore = Number(data.targetHpBefore), htBefore = Number(data.targetHtBefore);
        const posBefore = Number(data.targetPosBefore);
        const shieldBefore = Number(data.targetShieldBefore), shieldAfter = Number(data.targetShieldAfter);
        const targetBuffs = data.targetBuffs;
        const levelRow = this.sql.exec(`SELECT width, height FROM levels WHERE depth = ?`, this.currentDepth).toArray()[0];
        const levelSize = Number(levelRow?.width || 0) * Number(levelRow?.height || 0);
        const levelSnapshotRow = this.sql.exec(
          `SELECT value FROM room_meta WHERE key = ?`,
          `levelSnapshot:${this.currentDepth}`
        ).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = levelSnapshotRow && typeof levelSnapshotRow.value === "string" ? JSON.parse(String(levelSnapshotRow.value)) : null;
        } catch (_) {
          levelSnapshot = null;
        }
        const commonStateValid = !!playerRow && previousHeroState != null && reportedHeroState != null && Number(data.combatDepth) === this.currentDepth && Number.isInteger(hp) && hp > 0 && Number.isInteger(ht) && ht > 0 && Number.isInteger(pos) && pos >= 0 && pos < levelSize && Number.isInteger(shieldBefore) && shieldBefore >= 0 && shieldBefore <= 1e5 && Number.isInteger(shieldAfter) && shieldAfter >= 0 && shieldAfter <= 1e5 && Number.isInteger(hpBefore) && Number.isInteger(htBefore) && Number.isInteger(posBefore) && htBefore === Number(playerRow.ht) && posBefore === Number(playerRow.pos) && Number(previousHeroState.ht) === Number(playerRow.ht) && Number(previousHeroState.pos) === Number(playerRow.pos) && Number(previousHeroState.shielding) === shieldBefore && hasMatchingNativeHeroBuffSnapshot(data.targetBuffsBefore, previousHeroState) && isValidNativeCombatBuffs(targetBuffs) && isValidNativeHeroStateJson(payload.heroStateJson, { hp, ht, pos, shielding: shieldAfter });
        const blessedRevival = commonStateValid && String(playerRow.state) === "ALIVE" && hpBefore === Number(playerRow.hp) && Number(previousHeroState.hp) === Number(playerRow.hp) && hp === Math.floor(ht / 4) && pos === Number(playerRow.pos) && hasValidBlessedAnkhConsumption(previousHeroRow?.value, payload.heroStateJson) && Number(data.ankhCountBefore) === Number(previousHeroState.ankhCount) && Number(data.ankhCountAfter) === Number(reportedHeroState?.ankhCount) && Number(data.blessedAnkhCountBefore) === Number(previousHeroState.blessedAnkhCount) && Number(data.blessedAnkhCountAfter) === Number(reportedHeroState?.blessedAnkhCount);
        const unblessedRevival = data.revivalKind === "UNBLESSED_ANKH" && data.levelWasLocked !== true && commonStateValid && String(playerRow.state) === "DEAD" && Number(playerRow.hp) === 0 && Number(previousHeroState.hp) === 0 && hpBefore === 0 && hp === ht && Number(data.ankhCountBefore) === Number(previousHeroState.ankhCount) && Number(data.ankhCountAfter) === Number(reportedHeroState?.ankhCount) && Number(data.blessedAnkhCountBefore) === Number(previousHeroState.blessedAnkhCount) && Number(data.blessedAnkhCountAfter) === Number(reportedHeroState?.blessedAnkhCount) && hasValidUnblessedAnkhConsumption(previousHeroRow?.value, payload.heroStateJson) && this.isValidCombatTargetPosition(pos, this.currentDepth) && this.isCombatDestinationFree(pos, this.currentDepth, "PLAYER", session.playerId) && levelSnapshot != null && isValidNativeLootSnapshot(
          data.heaps,
          levelSnapshot.heaps,
          posBefore,
          levelSize
        ) && hasOnlyNativeLostBackpackAdded(data.heaps, levelSnapshot.heaps, posBefore);
        const deathmatchRespawn = data.revivalKind === "DEATHMATCH_RESPAWN" && this.gameMode === "DEATHMATCH" && commonStateValid && String(playerRow.state) === "RESPAWNING" && Number(playerRow.hp) === 0 && Number(previousHeroState.hp) === 0 && hpBefore === 0 && hp === ht && ht === Number(playerRow.ht) && Number(data.ankhCountBefore) === Number(previousHeroState.ankhCount) && Number(data.ankhCountAfter) === Number(previousHeroState.ankhCount) && Number(reportedHeroState?.ankhCount) === Number(previousHeroState.ankhCount) && Number(data.blessedAnkhCountBefore) === Number(previousHeroState.blessedAnkhCount) && Number(data.blessedAnkhCountAfter) === Number(previousHeroState.blessedAnkhCount) && Number(reportedHeroState?.blessedAnkhCount) === Number(previousHeroState.blessedAnkhCount) && typeof data.respawnId === "string" && this.readPendingDeathmatchRespawn(session.playerId) === data.respawnId && this.isValidCombatTargetPosition(pos, this.currentDepth) && this.isCombatDestinationFree(pos, this.currentDepth, "PLAYER", session.playerId);
        const preserveRevivalState = blessedRevival || deathmatchRespawn;
        const mergedJson = blessedRevival || unblessedRevival || deathmatchRespawn ? mergeNativeHeroState(
          previousHeroRow?.value,
          payload.heroStateJson,
          { hp, ht, pos, shielding: shieldAfter },
          targetBuffs,
          blessedRevival,
          preserveRevivalState,
          preserveRevivalState,
          preserveRevivalState,
          deathmatchRespawn
        ) : null;
        const validRevival = (blessedRevival || unblessedRevival || deathmatchRespawn) && mergedJson != null && (!deathmatchRespawn || this.consumePendingDeathmatchRespawn(session.playerId, data.respawnId));
        if (validRevival) {
          const merged = JSON.parse(mergedJson);
          if (!deathmatchRespawn) {
            merged.inventoryBundle = reportedHeroState.inventoryBundle;
            merged.ankhCount = reportedHeroState.ankhCount;
            merged.blessedAnkhCount = reportedHeroState.blessedAnkhCount;
            merged.cooldown = reportedHeroState.cooldown;
          }
          const storedHeroState = JSON.stringify(merged);
          this.sql.exec(
            `UPDATE players SET hp = ?, ht = ?, pos = ?, state = 'ALIVE' WHERE player_id = ?`,
            hp,
            ht,
            pos,
            session.playerId
          );
          this.sql.exec(
            `INSERT INTO room_meta (key,value) VALUES (?,?)
                ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
            `heroState:${session.playerId}`,
            storedHeroState
          );
          if (this.gameMode === "COOP_DUNGEON") {
            this.recordCoopLifeStateChange(session.playerId, String(playerRow.state), "ALIVE");
          }
          if (unblessedRevival) {
            levelSnapshot.heaps = data.heaps;
            this.sql.exec(
              `INSERT INTO room_meta (key,value) VALUES (?,?)
                  ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
              `levelSnapshot:${this.currentDepth}`,
              JSON.stringify(levelSnapshot)
            );
          }
          eventType = "PLAYER_REVIVED";
          actionResultPayload = {
            playerId: session.playerId,
            hp,
            ht,
            pos,
            shielding: shieldAfter,
            targetBuffs,
            heroStateJson: storedHeroState,
            ankhCount: reportedHeroState.ankhCount,
            blessedAnkhCount: Number(merged.blessedAnkhCount || 0),
            revivalKind: deathmatchRespawn ? "DEATHMATCH_RESPAWN" : unblessedRevival ? "UNBLESSED_ANKH" : "BLESSED_ANKH",
            ...unblessedRevival ? { heaps: data.heaps } : {}
          };
          actionValid = true;
          actionCost = 0;
        }
      } else if (["UNLOCK", "MINE", "INTERACT", "OPEN_CHEST"].includes(String(actionStr))) {
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray();
        const data = payload.data || {};
        const saved = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = ?",
          "levelSnapshot:" + this.currentDepth
        ).toArray()[0];
        let currentLevel = null;
        try {
          currentLevel = saved ? JSON.parse(String(saved.value)) : null;
        } catch (_) {
        }
        const pendingTransition = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        const playerPos = Number(playerRow[0]?.pos);
        const requestedCost = data.engineActionCost;
        if (!pendingTransition && playerRow.length > 0 && String(playerRow[0].state) === "ALIVE" && currentLevel?.branch === 0 && isValidNativeWorldActionIntent(actionStr, data, currentLevel, this.currentDepth, playerPos) && typeof requestedCost === "number" && Number.isFinite(requestedCost) && requestedCost >= 0 && requestedCost <= 10) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: String(actionStr),
            depth: this.currentDepth,
            from: playerPos,
            targetPos: Number(data.targetPos),
            targetTerrain: Number(currentLevel.tiles.find((tile) => tile.pos === Number(data.targetPos))?.terrain),
            ...actionStr === "MINE" ? { sourceTerrain: Number(data.sourceTerrain) } : {}
          };
          actionValid = true;
          actionCost = requestedCost;
        } else if (String(actionStr) === "MINE" && currentLevel && currentLevel.branch !== 0) {
          actionErrorCode = "UNSUPPORTED_BRANCH_TRANSITION";
        }
      } else if (actionStr === "MOVE" && targetPos >= 0) {
        const playerRow = this.sql.exec(`SELECT pos, state FROM players WHERE player_id = ?`, session.playerId).toArray();
        if (playerRow.length > 0 && String(playerRow[0].state) === "ALIVE") {
          const currentPos = Number(playerRow[0].pos);
          const data = payload.data || {};
          const levelRow = this.sql.exec(`SELECT width, height FROM levels WHERE depth = ?`, this.currentDepth).toArray();
          const mapWidth = Number(levelRow[0]?.width) || 0;
          const mapHeight = Number(levelRow[0]?.height) || 0;
          const levelSnapshotRow = this.sql.exec(
            `SELECT value FROM room_meta WHERE key = ?`,
            `levelSnapshot:${this.currentDepth}`
          ).toArray()[0];
          let currentLevelSnapshot = null;
          try {
            currentLevelSnapshot = levelSnapshotRow ? JSON.parse(String(levelSnapshotRow.value)) : null;
          } catch (_) {
          }
          const tileRows = Array.isArray(currentLevelSnapshot?.tiles) ? currentLevelSnapshot.tiles.map((tile) => ({
            pos: Number(tile.pos),
            terrain: Number(tile.terrain),
            passable: tile.passable === true,
            solid: tile.solid === true,
            pit: tile.pit === true,
            avoid: tile.avoid === true
          })) : [];
          const occupiedPlayers = this.sql.exec(
            `SELECT pos FROM players WHERE player_id <> ? AND state = 'ALIVE'`,
            session.playerId
          ).toArray().map((row) => Number(row.pos));
          const occupiedMobs = this.sql.exec(
            `SELECT pos FROM mobs WHERE depth = ? AND hp > 0`,
            this.currentDepth
          ).toArray().map((row) => Number(row.pos));
          const trustedHeroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
          let trustedHero = null;
          try {
            trustedHero = trustedHeroRow && typeof trustedHeroRow.value === "string" ? JSON.parse(String(trustedHeroRow.value)) : null;
          } catch (_) {
          }
          let environmentStepConfirmed = false;
          if (currentPos === targetPos && data.from !== currentPos) {
            const lastDamage = this.sql.exec(
              "SELECT payload FROM events WHERE sender_id = ? AND event_type = 'PLAYER_DAMAGED' ORDER BY sequence DESC LIMIT 1",
              session.playerId
            ).toArray()[0];
            let payloadBeforeMove = null;
            try {
              payloadBeforeMove = lastDamage ? JSON.parse(String(lastDamage.payload)) : null;
            } catch (_) {
            }
            environmentStepConfirmed = !!payloadBeforeMove && Number(payloadBeforeMove.targetPos) === Number(data.from) && Number(payloadBeforeMove.targetPosAfter) === Number(data.to);
          }
          const acceptedFrom = data.from === currentPos || environmentStepConfirmed;
          const requestedCost = data.engineActionCost;
          const rootBlocked = !!trustedHero && (trustedHero.rooted === true || Number(trustedHero.paralysed || 0) > 0);
          const validStep = currentLevelSnapshot && data.depth === this.currentDepth && Number.isInteger(data.from) && Number.isInteger(data.to) && isValidNativeMoveIntent(
            data.from,
            data.to,
            mapWidth,
            mapHeight,
            tileRows,
            occupiedPlayers.concat(occupiedMobs)
          );
          if (!this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length && playerRow.length > 0 && String(playerRow[0].state) === "ALIVE" && !rootBlocked && acceptedFrom && validStep && typeof requestedCost === "number" && Number.isFinite(requestedCost) && requestedCost >= 0 && requestedCost <= 10) {
            eventType = "MOVE_INTENT_ACCEPTED";
            actionResultPayload = {
              playerId: session.playerId,
              pos: targetPos,
              from: data.from,
              to: targetPos,
              depth: this.currentDepth,
              environmentStepConfirmed
            };
            actionValid = true;
            actionCost = requestedCost;
          }
        }
      } else if (actionStr === "LVL_TRANSITION") {
        const playerRow = this.sql.exec(`SELECT pos, state FROM players WHERE player_id = ?`, session.playerId).toArray();
        const pendingRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'transitionPending'`).toArray();
        const publisherRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'levelPublisher'`).toArray();
        const sourceSnapshotRow = this.sql.exec(
          `SELECT value FROM room_meta WHERE key = ?`,
          `levelSnapshot:${this.currentDepth}`
        ).toArray()[0];
        let sourceSnapshot = null;
        try {
          sourceSnapshot = sourceSnapshotRow ? JSON.parse(String(sourceSnapshotRow.value)) : null;
        } catch (_) {
        }
        const activePublisher = publisherRow.length > 0 && this.sql.exec(`SELECT player_id FROM players WHERE player_id = ? AND connected = 1`, String(publisherRow[0]?.value)).toArray().length > 0;
        const transitionData = payload.data || {};
        if (this.hasPendingCoopRevival()) {
          actionErrorCode = "COOP_REVIVAL_PENDING";
        } else if (canStartNativeFloorTransition(pendingRow.length > 0, playerRow[0]?.state, activePublisher)) {
          const currentPos = Number(playerRow[0].pos);
          const transition = resolveNativeTransitionIntent(sourceSnapshot, this.currentDepth, currentPos, transitionData);
          if (transition) {
            const pending = {
              ...transition,
              initiatorId: session.playerId,
              publisherId: String(publisherRow[0].value),
              snapshotReady: false,
              startedAt: Date.now()
            };
            this.sql.exec(`INSERT INTO room_meta (key,value) VALUES ('transitionPending',?)
                  ON CONFLICT(key) DO UPDATE SET value=excluded.value`, JSON.stringify(pending));
            this.sql.exec(`DELETE FROM room_meta WHERE key LIKE 'transitionReady:%'`);
            this.state.storage.setAlarm(Date.now() + 3e4).catch(() => {
            });
            eventType = "LEVEL_TRANSITION";
            actionResultPayload = { ...transition, playerId: session.playerId };
            actionValid = true;
            actionCost = 1;
          } else {
            actionErrorCode = classifyNativeTransitionRejection(sourceSnapshot, this.currentDepth, currentPos, transitionData);
          }
        } else {
          actionErrorCode = classifyNativeTransitionRejection(
            sourceSnapshot,
            this.currentDepth,
            Number(playerRow[0]?.pos),
            transitionData
          );
        }
      } else if (actionStr === "ATTACK" && isValidNativeCombatRequestId(msg.requestId)) {
        let targetId = payload.data?.targetId || payload.targetId;
        const targetType = payload.data?.targetType || payload.targetType || "MOB";
        if (!["MOB", "PLAYER"].includes(String(targetType)) || !isValidNativeAttackIntent(payload.data)) {
          ws.send(JSON.stringify({
            protocolVersion: "1.0.0",
            messageType: "ERROR",
            requestId: msg.requestId,
            sequence: this.currentSequence,
            payloadJson: JSON.stringify({ error: "INVALID_NATIVE_ATTACK_INTENT" })
          }));
          return;
        }
        if (targetType === "PLAYER" && getMatchModeRules(this.gameMode)?.playerTargetPolicy !== "FREE_FOR_ALL") {
          ws.send(JSON.stringify({
            protocolVersion: "1.0.0",
            messageType: "ERROR",
            requestId: msg.requestId,
            sequence: this.currentSequence,
            payloadJson: JSON.stringify({ error: "PLAYER_TARGET_NOT_ALLOWED" })
          }));
          return;
        }
        if (payload.data.attackWeaponMode === "SPIRIT_ARROW") {
          const trustedHeroRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "heroState:" + session.playerId
          ).toArray()[0];
          const levelRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "levelSnapshot:" + this.currentDepth
          ).toArray()[0];
          const playerRow = this.sql.exec(
            "SELECT pos,hp,ht,state FROM players WHERE player_id = ?",
            session.playerId
          ).toArray()[0];
          let levelSnapshot = null;
          try {
            levelSnapshot = levelRow && typeof levelRow.value === "string" ? JSON.parse(String(levelRow.value)) : null;
          } catch (_) {
          }
          const attackerStateBefore = payload.data?.attackerStateBefore;
          const preStateMatches = !!trustedHeroRow && typeof trustedHeroRow.value === "string" && !!playerRow && String(playerRow.state) === "ALIVE" && hasMatchingNativeHeroStateSnapshot(attackerStateBefore, String(trustedHeroRow.value)) && Number(payload.data?.attackerPos) === Number(playerRow.pos);
          if (targetType !== "MOB" || !preStateMatches || !hasCompleteNativeLevelSnapshot(levelSnapshot) || !isValidNativeSpiritArrowAttackIntent(payload.data, attackerStateBefore, levelSnapshot)) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "INVALID_NATIVE_SPIRIT_ARROW_INTENT" })
            }));
            return;
          }
        }
        if (payload.data.attackWeaponMode === "THROWN" || payload.data.projectileMutation != null) {
          const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
          const trustedHeroRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "heroState:" + session.playerId
          ).toArray()[0];
          const levelRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "levelSnapshot:" + this.currentDepth
          ).toArray()[0];
          let levelSnapshot = null;
          try {
            levelSnapshot = levelRow && typeof levelRow.value === "string" ? JSON.parse(String(levelRow.value)) : null;
          } catch (_) {
          }
          if (payload.data.attackWeaponMode !== "THROWN" || !payload.data.projectileMutation || !playerRow || !trustedHeroRow || !hasCompleteNativeLevelSnapshot(levelSnapshot) || !isValidNativeProjectileCombatIntent(
            levelSnapshot,
            payload.data.projectileMutation,
            this.currentDepth,
            session.playerId,
            playerRow,
            String(trustedHeroRow.value),
            payload.data.attackerPos,
            payload.data.targetPos
          )) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "INVALID_NATIVE_PROJECTILE_INTENT" })
            }));
            return;
          }
        }
        if (targetType === "MOB") {
          const publisherRow = this.sql.exec(`SELECT value FROM room_meta WHERE key = 'levelPublisher'`).toArray()[0];
          const publisherId = String(publisherRow?.value || "");
          if (!publisherId) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "NATIVE_COMBAT_AUTHORITY_UNAVAILABLE" })
            }));
            return;
          }
          if (!isAuthorizedNativeMobOwner(session.playerId, publisherId)) {
            const attackerStateBefore = payload.data?.attackerStateBefore;
            const targetEntityId2 = payload.data?.targetEntityId;
            const attackerRow2 = this.sql.exec(
              `SELECT pos,hp,ht,state FROM players WHERE player_id = ?`,
              session.playerId
            ).toArray()[0];
            const trustedHeroRow = this.sql.exec(
              `SELECT value FROM room_meta WHERE key = ?`,
              `heroState:${session.playerId}`
            ).toArray()[0];
            let trustedHeroState = null;
            try {
              trustedHeroState = trustedHeroRow && typeof trustedHeroRow.value === "string" ? JSON.parse(String(trustedHeroRow.value)) : null;
            } catch (_) {
              trustedHeroState = null;
            }
            let reportedHeroState = null;
            try {
              reportedHeroState = typeof attackerStateBefore === "string" ? JSON.parse(attackerStateBefore) : null;
            } catch (_) {
              reportedHeroState = null;
            }
            const preStateMatches = !!attackerRow2 && String(attackerRow2.state) === "ALIVE" && !!reportedHeroState && !!trustedHeroState && Number(reportedHeroState.hp) === Number(attackerRow2.hp) && Number(reportedHeroState.ht) === Number(attackerRow2.ht) && Number(reportedHeroState.pos) === Number(attackerRow2.pos) && Number(reportedHeroState.shielding) === Number(trustedHeroState.shielding) && hasMatchingNativeHeroStateSnapshot(attackerStateBefore, trustedHeroState);
            const levelSnapshotRow = this.sql.exec(
              `SELECT value FROM room_meta WHERE key = ?`,
              `levelSnapshot:${this.currentDepth}`
            ).toArray()[0];
            let savedLevel = null;
            try {
              savedLevel = levelSnapshotRow && typeof levelSnapshotRow.value === "string" ? JSON.parse(String(levelSnapshotRow.value)) : null;
            } catch (_) {
            }
            const resolvedMobId = resolveServerMobIdByEntityId(savedLevel, targetEntityId2);
            const mobRow = resolvedMobId == null ? [] : this.sql.exec(
              `SELECT hp,ht,pos FROM mobs WHERE mob_id = ? AND depth = ?`,
              resolvedMobId,
              this.currentDepth
            ).toArray();
            const targetMob = (Array.isArray(savedLevel?.mobs) ? savedLevel.mobs : []).find((mob) => Number(mob?.mobId) === Number(resolvedMobId));
            if (!preStateMatches || typeof targetEntityId2 !== "string" || mobRow.length === 0 || !targetMob || Number(mobRow[0].hp) <= 0) {
              ws.send(JSON.stringify({
                protocolVersion: "1.0.0",
                messageType: "ERROR",
                requestId: msg.requestId,
                sequence: this.currentSequence,
                payloadJson: JSON.stringify({ error: "NATIVE_COMBAT_PRESTATE_REJECTED" })
              }));
              return;
            }
            const pending = {
              requestId: msg.requestId,
              attackerId: session.playerId,
              authorityId: publisherId,
              targetType: "MOB",
              targetEntityId: targetEntityId2,
              targetId: resolvedMobId,
              targetPos: Number(mobRow[0].pos),
              attackerPos: Number(attackerRow2.pos),
              targetLockKey: "MOB:" + targetEntityId2,
              depth: this.currentDepth,
              requestFingerprint,
              attackWeaponMode: payload.data.attackWeaponMode,
              attackWeaponBundle: payload.data.attackWeaponBundle,
              damageMultiplier: payload.data.damageMultiplier,
              damageBonus: payload.data.damageBonus,
              accuracyMultiplier: payload.data.accuracyMultiplier,
              projectileMutation: payload.data.projectileMutation,
              spiritArrow: payload.data.spiritArrow,
              attackerStateBefore,
              attackerStateAfter: payload.heroStateJson
            };
            if (!this.reservePendingCombat(pending)) {
              ws.send(JSON.stringify({
                protocolVersion: "1.0.0",
                messageType: "ERROR",
                requestId: msg.requestId,
                sequence: this.currentSequence,
                payloadJson: JSON.stringify({ error: "NATIVE_COMBAT_ALREADY_PENDING" })
              }));
              return;
            }
            let authorityFound = false;
            for (const authorityWs of this.state.getWebSockets()) {
              const authoritySession = authorityWs.deserializeAttachment();
              if (!authoritySession || authoritySession.playerId !== publisherId) continue;
              authorityFound = true;
              this.sendNativeActionPeerMessage(authorityWs, JSON.stringify({
                protocolVersion: "1.0.0",
                messageType: "COMBAT_REQUEST",
                senderId: "SERVER",
                requestId: msg.requestId,
                sequence: this.currentSequence,
                payloadJson: JSON.stringify({
                  requestId: msg.requestId,
                  attackerId: session.playerId,
                  targetType: "MOB",
                  targetEntityId: targetEntityId2,
                  attackerPos: Number(attackerRow2.pos),
                  targetPos: Number(mobRow[0].pos),
                  attackerStateBefore,
                  attackWeaponMode: payload.data.attackWeaponMode,
                  attackWeaponBundle: payload.data.attackWeaponBundle,
                  damageMultiplier: payload.data.damageMultiplier,
                  damageBonus: payload.data.damageBonus,
                  accuracyMultiplier: payload.data.accuracyMultiplier,
                  projectileMutation: payload.data.projectileMutation,
                  spiritArrow: payload.data.spiritArrow
                })
              }));
            }
            if (!authorityFound) {
              this.clearPendingCombat(pending);
              ws.send(JSON.stringify({
                protocolVersion: "1.0.0",
                messageType: "ERROR",
                requestId: msg.requestId,
                sequence: this.currentSequence,
                payloadJson: JSON.stringify({ error: "NATIVE_COMBAT_AUTHORITY_UNAVAILABLE" })
              }));
            }
            return;
          }
        }
        if (targetType === "PLAYER" && isValidNativeCombatRequestId(msg.requestId) && getMatchModeRules(this.gameMode)?.playerTargetPolicy === "FREE_FOR_ALL") {
          const defenderId = String(targetId || "");
          const attackerRow2 = this.sql.exec("SELECT pos,hp,ht,state FROM players WHERE player_id = ?", session.playerId).toArray();
          const defenderRow = this.sql.exec("SELECT pos,hp,ht,state FROM players WHERE player_id = ?", defenderId).toArray();
          const attackerStateRow2 = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
          const defenderStateRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + defenderId).toArray()[0];
          let trustedAttacker = null, trustedDefender = null, reportedAttacker = null, reportedDefender = null;
          try {
            trustedAttacker = attackerStateRow2 && typeof attackerStateRow2.value === "string" ? JSON.parse(String(attackerStateRow2.value)) : null;
          } catch (_) {
          }
          try {
            trustedDefender = defenderStateRow && typeof defenderStateRow.value === "string" ? JSON.parse(String(defenderStateRow.value)) : null;
          } catch (_) {
          }
          try {
            reportedAttacker = JSON.parse(String(payload.data?.attackerStateBefore || ""));
          } catch (_) {
          }
          try {
            reportedDefender = JSON.parse(String(payload.data?.targetHeroStateBefore || ""));
          } catch (_) {
          }
          const attackerStateBefore = payload.data?.attackerStateBefore;
          const defenderStateBefore = defenderStateRow && typeof defenderStateRow.value === "string" ? String(defenderStateRow.value) : "";
          const attackerPos = Number(attackerRow2[0]?.pos), defenderPos = Number(defenderRow[0]?.pos);
          const lifecycleRoom = this.isRoomLifecycleEnabled();
          const preStatesMatch = attackerRow2.length > 0 && defenderRow.length > 0 && canPlayerTargetPlayer({
            gameMode: this.gameMode,
            attackerId: session.playerId,
            targetPlayerId: defenderId,
            attackerState: attackerRow2[0].state,
            targetState: defenderRow[0].state,
            attackerHp: Number(attackerRow2[0].hp),
            targetHp: Number(defenderRow[0].hp),
            attackerIsRoomMember: !lifecycleRoom || this.isRoomMember(session.playerId),
            targetIsRoomMember: !lifecycleRoom || this.isRoomMember(defenderId)
          }) && hasMatchingNativeHeroStateSnapshot(attackerStateBefore, trustedAttacker) && hasMatchingNativeHeroStateSnapshot(defenderStateBefore, trustedDefender) && Number(attackerRow2[0].hp) === Number(reportedAttacker?.hp) && Number(attackerRow2[0].ht) === Number(reportedAttacker?.ht) && Number(attackerRow2[0].pos) === Number(reportedAttacker?.pos) && Number(defenderRow[0].hp) === Number(reportedDefender?.hp) && Number(defenderRow[0].ht) === Number(reportedDefender?.ht) && Number(defenderRow[0].pos) === Number(reportedDefender?.pos);
          if (!preStatesMatch) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "NATIVE_PVP_PRESTATE_REJECTED" })
            }));
            return;
          }
          const pending = {
            requestId: msg.requestId,
            attackerId: session.playerId,
            authorityId: defenderId,
            targetType: "PLAYER",
            targetId: defenderId,
            attackerPos,
            targetPos: defenderPos,
            targetLockKey: "PLAYER:" + defenderId,
            depth: this.currentDepth,
            requestFingerprint,
            attackWeaponMode: payload.data.attackWeaponMode,
            attackWeaponBundle: payload.data.attackWeaponBundle,
            damageMultiplier: payload.data.damageMultiplier,
            damageBonus: payload.data.damageBonus,
            accuracyMultiplier: payload.data.accuracyMultiplier,
            projectileMutation: payload.data.projectileMutation,
            attackerStateBefore,
            attackerStateAfter: payload.heroStateJson,
            targetHeroStateBefore: defenderStateBefore
          };
          if (!this.reservePendingCombat(pending)) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "NATIVE_COMBAT_ALREADY_PENDING" })
            }));
            return;
          }
          let authorityFound = false;
          for (const authorityWs of this.state.getWebSockets()) {
            const authoritySession = authorityWs.deserializeAttachment();
            if (!authoritySession || authoritySession.playerId !== defenderId) continue;
            authorityFound = true;
            this.sendNativeActionPeerMessage(authorityWs, JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "COMBAT_REQUEST",
              senderId: "SERVER",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({
                requestId: msg.requestId,
                attackerId: session.playerId,
                targetType: "PLAYER",
                targetPlayerId: defenderId,
                attackerPos,
                targetPos: defenderPos,
                attackerStateBefore,
                targetHeroStateBefore: defenderStateBefore,
                attackWeaponMode: payload.data.attackWeaponMode,
                attackWeaponBundle: payload.data.attackWeaponBundle,
                damageMultiplier: payload.data.damageMultiplier,
                damageBonus: payload.data.damageBonus,
                accuracyMultiplier: payload.data.accuracyMultiplier,
                projectileMutation: payload.data.projectileMutation
              })
            }));
          }
          if (!authorityFound) {
            this.clearPendingCombat(pending);
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "NATIVE_COMBAT_AUTHORITY_UNAVAILABLE" })
            }));
          }
          return;
        }
        let targetEntityId = null;
        if (targetType !== "PLAYER") {
          targetEntityId = typeof payload.data?.targetEntityId === "string" ? payload.data.targetEntityId : null;
          const savedLevelRow = this.sql.exec(
            `SELECT value FROM room_meta WHERE key = ?`,
            `levelSnapshot:${this.currentDepth}`
          ).toArray()[0];
          let savedLevel = null;
          try {
            savedLevel = savedLevelRow && typeof savedLevelRow.value === "string" ? JSON.parse(String(savedLevelRow.value)) : null;
          } catch (_) {
          }
          targetId = resolveServerMobIdByEntityId(savedLevel, targetEntityId);
        }
        const attackerRow = this.sql.exec(`SELECT pos,hp,ht,state FROM players WHERE player_id = ?`, session.playerId).toArray();
        const attackerStateRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `heroState:${session.playerId}`).toArray()[0];
        const trustedAttackerStateJson = attackerStateRow && typeof attackerStateRow.value === "string" ? String(attackerStateRow.value) : "";
        const attackerStateBeforeJson = typeof payload.data?.attackerStateBefore === "string" ? payload.data.attackerStateBefore : "";
        if (attackerRow.length > 0) {
          const attackerPos = Number(attackerRow[0].pos);
          if (targetType === "PLAYER") {
            if (this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH") {
              const defenderRow = this.sql.exec(`SELECT pos, hp, ht, state FROM players WHERE player_id = ?`, String(targetId)).toArray();
              const nativeResult = payload.data?.engineResult === true;
              if (defenderRow.length > 0 && String(defenderRow[0].state) === "ALIVE" && nativeResult) {
                const defPos = Number(defenderRow[0].pos);
                const requestedPos = Number(payload.data?.targetPos ?? -1);
                const distance = Number(payload.data?.engineDistance);
                const nativeCost = Number(payload.data?.engineActionCost);
                const ranged = payload.data?.engineRanged === true;
                const targetHp = Number(payload.data?.targetHp);
                const targetHt = Number(payload.data?.targetHt);
                const reportedDamage = Number(payload.data?.damage);
                const widthRow = this.sql.exec(`SELECT width FROM levels WHERE depth = ?`, this.currentDepth).toArray();
                const width = Number(widthRow[0]?.width || 1);
                const dx = Math.abs(attackerPos % width - defPos % width);
                const dy = Math.abs(Math.floor(attackerPos / width) - Math.floor(defPos / width));
                const authoritativeDistance = Math.max(dx, dy);
                const targetPosAfter = Number(payload.data?.targetPosAfter ?? requestedPos);
                const targetMoveDistance = Math.max(
                  Math.abs(targetPosAfter % width - defPos % width),
                  Math.abs(Math.floor(targetPosAfter / width) - Math.floor(defPos / width))
                );
                const levelSize = Number(widthRow[0]?.width || 0) * Number(
                  this.sql.exec(`SELECT height FROM levels WHERE depth = ?`, this.currentDepth).toArray()[0]?.height || 0
                );
                const defenderStateRow = this.sql.exec(
                  `SELECT value FROM room_meta WHERE key = ?`,
                  `heroState:${String(targetId)}`
                ).toArray()[0];
                let defenderHeroState = null;
                try {
                  defenderHeroState = defenderStateRow && typeof defenderStateRow.value === "string" ? JSON.parse(String(defenderStateRow.value)) : null;
                } catch (_) {
                  defenderHeroState = null;
                }
                const targetShieldBefore = payload.data?.targetShieldBefore;
                const targetShieldAfter = payload.data?.targetShieldAfter;
                const mergedTargetHeroStateJson = mergeNativeHeroState(
                  defenderStateRow?.value,
                  payload.data?.targetHeroStateJson,
                  { hp: targetHp, ht: targetHt, pos: targetPosAfter, shielding: Number(targetShieldAfter) },
                  payload.data?.targetBuffs
                );
                const targetHeroStateValid = mergedTargetHeroStateJson != null && Number.isInteger(defenderHeroState?.hp) && defenderHeroState.hp === Number(defenderRow[0].hp) && Number.isInteger(defenderHeroState?.ht) && defenderHeroState.ht === Number(defenderRow[0].ht) && Number.isInteger(defenderHeroState?.pos) && defenderHeroState.pos === defPos;
                const nativeCostValid = Number.isFinite(nativeCost) && nativeCost > 0 && nativeCost <= 10;
                const validNativeTarget = requestedPos === defPos && nativeCostValid && hasStrictNativeCombatFields(payload.data) && hasMatchingNativeHeroBuffSnapshot(payload.data?.targetBuffsBefore, defenderHeroState) && typeof payload.heroStateJson === "string" && payload.heroStateJson.length > 0 && payload.heroStateJson.length <= 2e5 && isValidNativeCombatBuffs(payload.data?.targetBuffs) && Number.isInteger(targetShieldBefore) && targetShieldBefore >= 0 && targetShieldBefore <= 1e5 && Number.isInteger(targetShieldAfter) && targetShieldAfter >= 0 && targetShieldAfter <= 1e5 && (defenderHeroState == null || !Number.isInteger(defenderHeroState?.shielding) || targetShieldBefore === defenderHeroState.shielding) && targetHeroStateValid && isValidNativeMissTransition(
                  payload.data?.engineHit,
                  payload.data?.targetHpBefore,
                  targetHp,
                  reportedDamage,
                  payload.data?.targetShieldBefore,
                  payload.data?.targetShieldAfter,
                  payload.data?.targetBuffsBefore,
                  payload.data?.targetBuffs,
                  defPos,
                  targetPosAfter
                ) && (ranged ? this.hasLineOfSight(attackerPos, defPos, this.currentDepth) : this.isMeleeAdjacent(attackerPos, defPos, this.currentDepth)) && (targetPosAfter === defPos || this.isValidCombatTargetPosition(targetPosAfter, this.currentDepth) && this.isCombatDestinationFree(targetPosAfter, this.currentDepth, "PLAYER", String(targetId))) && isValidNativeCombatEvent({
                  schemaVersion: payload.data?.combatSchemaVersion,
                  depth: payload.data?.combatDepth,
                  currentDepth: this.currentDepth,
                  sessionPlayerId: session.playerId,
                  attackerId: payload.data?.attackerId,
                  attackerPos: payload.data?.attackerPos,
                  authoritativeAttackerPos: attackerPos,
                  targetType: "PLAYER",
                  targetEntityId: payload.data?.targetEntityId ?? null,
                  expectedTargetEntityId: null,
                  targetAlive: String(defenderRow[0].state) === "ALIVE",
                  targetPos: requestedPos,
                  authoritativeTargetPos: defPos,
                  targetPosAfter,
                  levelSize,
                  targetMoveDistance,
                  previousHp: Number(defenderRow[0].hp),
                  previousHt: Number(defenderRow[0].ht),
                  targetHpBefore: payload.data?.targetHpBefore,
                  targetHtBefore: payload.data?.targetHtBefore,
                  targetHp,
                  targetHt,
                  damage: reportedDamage,
                  hit: payload.data?.engineHit,
                  ranged,
                  attackKind: payload.data?.attackKind,
                  distance,
                  authoritativeDistance,
                  actionCost: nativeCost
                });
                if (validNativeTarget) {
                  const newHp = targetHp;
                  const competitiveDeath = this.recordCompetitiveDeath(
                    String(targetId),
                    defenderRow[0].state,
                    Number(defenderRow[0].hp),
                    newHp,
                    session.playerId
                  );
                  if (competitiveDeath?.respawnId) competitiveRespawnRecipients.add(String(targetId));
                  const newState = newHp > 0 ? "ALIVE" : competitiveDeath?.state || (this.gameMode === "DEATHMATCH" ? "RESPAWNING" : "SPECTATOR");
                  this.sql.exec(
                    `UPDATE players SET hp = ?, ht = ?, state = ?, pos = ? WHERE player_id = ?`,
                    newHp,
                    targetHt,
                    newState,
                    targetPosAfter,
                    String(targetId)
                  );
                  this.sql.exec(
                    `INSERT INTO room_meta (key,value) VALUES (?,?)
                        ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
                    `heroState:${String(targetId)}`,
                    String(mergedTargetHeroStateJson)
                  );
                  eventType = "PLAYER_ATTACKED";
                  actionResultPayload = {
                    attackerId: session.playerId,
                    attackerType: "PLAYER",
                    targetId: String(targetId),
                    targetType: "PLAYER",
                    sourceType: "PLAYER",
                    sourceEntityId: session.playerId,
                    sourcePos: attackerPos,
                    sourceAttackKind: payload.data?.attackKind,
                    attackerPos,
                    targetPos: defPos,
                    targetPosAfter,
                    targetHpBefore: Number(payload.data?.targetHpBefore),
                    targetHtBefore: Number(payload.data?.targetHtBefore),
                    targetShieldBefore,
                    targetShieldAfter,
                    targetHeroStateJson: mergedTargetHeroStateJson,
                    targetBuffsBefore: payload.data?.targetBuffsBefore,
                    hit: payload.data?.engineHit === true,
                    damage: reportedDamage,
                    targetHp: newHp,
                    targetHt,
                    targetState: newState,
                    attackKind: payload.data?.attackKind,
                    engineDistance: distance,
                    engineActionCost: nativeCost,
                    targetBuffs: payload.data.targetBuffs,
                    attackerStateJson: payload.heroStateJson,
                    engineResolved: true
                  };
                  actionValid = true;
                  actionCost = nativeCost;
                }
              }
            }
          } else {
            const mobRow = this.sql.exec(`SELECT mob_id, hp, ht, pos FROM mobs WHERE mob_id = ? AND depth = ?`, targetId, this.currentDepth).toArray();
            if (mobRow.length > 0) {
              const mobPos = Number(mobRow[0].pos);
              const nativeResult = payload.data?.engineResult === true;
              const requestedPos = Number(payload.data?.targetPos ?? -1);
              if (nativeResult) {
                const distance = Number(payload.data?.engineDistance);
                const nativeCost = Number(payload.data?.engineActionCost);
                const ranged = payload.data?.engineRanged === true;
                const targetHp = Number(payload.data?.targetHp);
                const targetHt = Number(payload.data?.targetHt);
                const reportedDamage = Number(payload.data?.damage);
                const widthRow = this.sql.exec(`SELECT width FROM levels WHERE depth = ?`, this.currentDepth).toArray();
                const width = Number(widthRow[0]?.width || 1);
                const dx = Math.abs(attackerPos % width - mobPos % width);
                const dy = Math.abs(Math.floor(attackerPos / width) - Math.floor(mobPos / width));
                const authoritativeDistance = Math.max(dx, dy);
                const targetPosAfter = Number(payload.data?.targetPosAfter ?? requestedPos);
                const targetMoveDistance = Math.max(
                  Math.abs(targetPosAfter % width - mobPos % width),
                  Math.abs(Math.floor(targetPosAfter / width) - Math.floor(mobPos / width))
                );
                const levelSize = Number(widthRow[0]?.width || 0) * Number(
                  this.sql.exec(`SELECT height FROM levels WHERE depth = ?`, this.currentDepth).toArray()[0]?.height || 0
                );
                const nativeCostValid = Number.isFinite(nativeCost) && nativeCost > 0 && nativeCost <= 10;
                const combatLevelRow = this.sql.exec(
                  `SELECT value FROM room_meta WHERE key = ?`,
                  `levelSnapshot:${this.currentDepth}`
                ).toArray()[0];
                let combatLevel = null;
                try {
                  combatLevel = combatLevelRow && typeof combatLevelRow.value === "string" ? JSON.parse(String(combatLevelRow.value)) : null;
                } catch (_) {
                  combatLevel = null;
                }
                const savedTargetMob = (combatLevel && Array.isArray(combatLevel.mobs) ? combatLevel.mobs : []).find((mob) => Number(mob?.mobId) === Number(targetId));
                const expectedEntityId = savedTargetMob?.entityId || "";
                const targetBuffPreStateMatches = !!savedTargetMob && hasMatchingNativeBuffSnapshot(payload.data?.targetBuffsBefore, savedTargetMob.buffs);
                const targetShieldPreStateMatches = !!savedTargetMob && hasMatchingNativeMobShieldSnapshot(
                  payload.data?.targetShieldBefore,
                  payload.data?.targetShieldAfter,
                  savedTargetMob.shielding
                );
                const targetMobBundleValid = targetHp <= 0 || isValidNativeMobBundle(payload.data?.targetMobBundleAfter);
                const secondaryMobPayload = parseAndValidateNativeSecondaryMobDeltas(
                  payload.data?.secondaryMobDeltas,
                  combatLevel?.mobs,
                  levelSize,
                  width,
                  false,
                  String(targetEntityId)
                );
                const secondaryDeathPositions = (secondaryMobPayload?.deltas || []).filter((delta) => Number(delta.hpAfter) === 0).map((delta) => Number(delta.posAfter));
                const allDeathPositions = [
                  ...targetHp <= 0 ? [targetPosAfter] : [],
                  ...secondaryDeathPositions
                ];
                const mergedAttackerState = attackerRow.length > 0 ? mergeNativeCombatAttackerState(
                  trustedAttackerStateJson,
                  attackerStateBeforeJson,
                  payload.heroStateJson,
                  attackerRow[0],
                  allDeathPositions.length > 0
                ) : null;
                const lootSnapshot = targetHp <= 0 ? payload.data?.heaps : secondaryDeathPositions.length > 0 ? secondaryMobPayload?.heaps : void 0;
                const projectileTargetCell = Number(payload.data?.projectileMutation?.targetPos);
                const lootAllowedPositions = payload.data?.projectileOutcome === "HEAP" ? [...allDeathPositions, ...Number.isInteger(projectileTargetCell) ? [projectileTargetCell] : []] : allDeathPositions;
                const validLootSnapshot = secondaryMobPayload != null && (allDeathPositions.length === 0 ? payload.data?.heaps === void 0 && secondaryMobPayload.heaps === void 0 : isValidNativeLootSnapshot(lootSnapshot, combatLevel?.heaps, lootAllowedPositions, levelSize) && (secondaryDeathPositions.length === 0 || (payload.data?.projectileMutation == null || sameNativeItemValue(payload.data?.heaps, secondaryMobPayload.heaps))));
                const validProjectileResult = isValidNativeProjectileCombatResult(
                  combatLevel?.heaps,
                  payload.data,
                  requestedPos,
                  allDeathPositions,
                  levelSize
                );
                const validNativeTarget = requestedPos === mobPos && nativeCostValid && hasStrictNativeCombatFields(payload.data) && targetBuffPreStateMatches && targetShieldPreStateMatches && targetMobBundleValid && isValidNativeMissTransition(
                  payload.data?.engineHit,
                  payload.data?.targetHpBefore,
                  targetHp,
                  reportedDamage,
                  payload.data?.targetShieldBefore,
                  payload.data?.targetShieldAfter,
                  payload.data?.targetBuffsBefore,
                  payload.data?.targetBuffs,
                  mobPos,
                  targetPosAfter
                ) && validLootSnapshot && validProjectileResult && mergedAttackerState != null && typeof payload.heroStateJson === "string" && payload.heroStateJson.length > 0 && payload.heroStateJson.length <= 2e5 && isValidNativeCombatBuffs(payload.data?.targetBuffs) && (ranged ? this.hasLineOfSight(attackerPos, mobPos, this.currentDepth) : this.isMeleeAdjacent(attackerPos, mobPos, this.currentDepth)) && (targetPosAfter === mobPos || this.isValidCombatTargetPosition(targetPosAfter, this.currentDepth) && this.isCombatDestinationFree(targetPosAfter, this.currentDepth, "MOB", Number(targetId))) && isValidNativeCombatEvent({
                  schemaVersion: payload.data?.combatSchemaVersion,
                  depth: payload.data?.combatDepth,
                  currentDepth: this.currentDepth,
                  sessionPlayerId: session.playerId,
                  attackerId: payload.data?.attackerId,
                  attackerPos: payload.data?.attackerPos,
                  authoritativeAttackerPos: attackerPos,
                  targetType: "MOB",
                  targetEntityId,
                  expectedTargetEntityId: String(expectedEntityId),
                  targetAlive: Number(mobRow[0].hp) > 0,
                  targetPos: requestedPos,
                  authoritativeTargetPos: mobPos,
                  targetPosAfter,
                  levelSize,
                  targetMoveDistance,
                  previousHp: Number(mobRow[0].hp),
                  previousHt: Number(mobRow[0].ht),
                  targetHpBefore: payload.data?.targetHpBefore,
                  targetHtBefore: payload.data?.targetHtBefore,
                  targetHp,
                  targetHt,
                  damage: reportedDamage,
                  hit: payload.data?.engineHit,
                  ranged,
                  attackKind: payload.data?.attackKind,
                  distance,
                  authoritativeDistance,
                  actionCost: nativeCost
                });
                if (validNativeTarget) {
                  const newHp = targetHp;
                  const rawDmg = reportedDamage;
                  this.sql.exec(
                    `UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?`,
                    newHp,
                    targetHt,
                    targetPosAfter,
                    targetId,
                    this.currentDepth
                  );
                  const savedMob = (Array.isArray(combatLevel?.mobs) ? combatLevel.mobs : []).find((mob) => Number(mob?.mobId) === Number(targetId));
                  if (!savedMob) throw new Error("Accepted combat target missing from native snapshot");
                  savedMob.hp = newHp;
                  savedMob.ht = targetHt;
                  savedMob.pos = targetPosAfter;
                  savedMob.buffs = JSON.parse(String(payload.data.targetBuffs));
                  if (newHp > 0) savedMob.serializedBundle = String(payload.data.targetMobBundleAfter);
                  savedMob.shielding = Number(payload.data.targetShieldAfter);
                  if (allDeathPositions.length > 0) combatLevel.heaps = lootSnapshot;
                  else if (payload.data?.projectileOutcome === "HEAP") combatLevel.heaps = payload.data.projectileHeaps;
                  for (const delta of secondaryMobPayload.deltas) {
                    const secondaryMobId = resolveServerMobIdByEntityId(combatLevel, delta.entityId);
                    if (secondaryMobId == null) throw new Error("Secondary combat mob identity disappeared after validation");
                    const secondaryMob = combatLevel.mobs.find((mob) => Number(mob.mobId) === secondaryMobId);
                    if (!secondaryMob) throw new Error("Secondary combat mob missing from authoritative snapshot");
                    secondaryMob.hp = delta.hpAfter;
                    secondaryMob.ht = delta.htAfter;
                    secondaryMob.pos = delta.posAfter;
                    secondaryMob.shielding = delta.shieldAfter;
                    secondaryMob.buffs = JSON.parse(delta.buffsAfter);
                    secondaryMob.serializedBundle = delta.serializedBundleAfter;
                    this.sql.exec(
                      `UPDATE mobs SET hp = ?, ht = ?, pos = ? WHERE mob_id = ? AND depth = ?`,
                      delta.hpAfter,
                      delta.htAfter,
                      delta.posAfter,
                      secondaryMobId,
                      this.currentDepth
                    );
                  }
                  const deadMobEntityIds = [
                    ...newHp === 0 ? [String(targetEntityId)] : [],
                    ...secondaryMobPayload.deltas.filter((delta) => Number(delta.hpAfter) === 0).map((delta) => String(delta.entityId))
                  ];
                  const deletedMobIds = removeDeadNativeMobsFromSnapshot(combatLevel, deadMobEntityIds);
                  if (deletedMobIds == null) throw new Error("Validated dead native mob identity disappeared");
                  for (const deadMobId of deletedMobIds) {
                    this.sql.exec(`DELETE FROM mobs WHERE mob_id = ? AND depth = ?`, deadMobId, this.currentDepth);
                  }
                  this.sql.exec(
                    `INSERT INTO room_meta (key,value) VALUES (?,?)
                        ON CONFLICT(key) DO UPDATE SET value=excluded.value`,
                    `levelSnapshot:${this.currentDepth}`,
                    JSON.stringify(combatLevel)
                  );
                  const attackerAfter = JSON.parse(String(mergedAttackerState));
                  const attackerHpAfter = Number(attackerAfter.hp);
                  const attackerHtAfter = Number(attackerAfter.ht);
                  const attackerOldState = String(attackerRow[0].state);
                  const attackerDeath = this.recordCompetitiveDeath(
                    session.playerId,
                    attackerOldState,
                    Number(attackerRow[0].hp),
                    attackerHpAfter,
                    null
                  );
                  if (attackerDeath?.respawnId) competitiveRespawnRecipients.add(session.playerId);
                  const survivalAttackerState = this.recordSurvivalDeath(session.playerId, attackerOldState, Number(attackerRow[0].hp), attackerHpAfter);
                  const attackerStateAfter = this.gameMode === "COOP_DUNGEON" ? coopDeathStateFromHeroStateJson(String(mergedAttackerState)) : attackerHpAfter > 0 ? "ALIVE" : attackerDeath?.state || (this.gameMode === "DEATHMATCH" ? "RESPAWNING" : this.gameMode === "PVP_ARENA" ? "SPECTATOR" : survivalAttackerState || "DEAD");
                  this.sql.exec(
                    `UPDATE players SET hp = ?, ht = ?, pos = ?, state = ? WHERE player_id = ?`,
                    attackerHpAfter,
                    attackerHtAfter,
                    Number(attackerAfter.pos),
                    attackerStateAfter,
                    session.playerId
                  );
                  this.sql.exec(
                    "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                    `heroState:${session.playerId}`,
                    String(mergedAttackerState)
                  );
                  this.recordCoopLifeStateChange(session.playerId, String(attackerRow[0].state), attackerStateAfter);
                  if (!attackerDeath && !survivalAttackerState && this.gameMode !== "DEATHMATCH" && this.gameMode !== "PVP_ARENA" && attackerOldState === "ALIVE" && attackerStateAfter !== "ALIVE") {
                    this.sql.exec("UPDATE players SET deaths = deaths + 1 WHERE player_id = ?", session.playerId);
                  }
                  eventType = "PLAYER_ATTACKED";
                  actionResultPayload = {
                    attackerId: session.playerId,
                    attackerType: "PLAYER",
                    targetId: targetEntityId,
                    targetType: "MOB",
                    sourceType: "PLAYER",
                    sourceEntityId: session.playerId,
                    sourcePos: attackerPos,
                    sourceAttackKind: payload.data?.attackKind,
                    attackerPos,
                    targetPos: mobPos,
                    targetPosAfter,
                    targetHpBefore: Number(payload.data?.targetHpBefore),
                    targetHtBefore: Number(payload.data?.targetHtBefore),
                    targetShieldBefore: Number(payload.data?.targetShieldBefore),
                    targetShieldAfter: Number(payload.data?.targetShieldAfter),
                    targetHeroStateJson: null,
                    targetBuffsBefore: payload.data?.targetBuffsBefore,
                    targetMobBundleAfter: newHp > 0 ? String(payload.data?.targetMobBundleAfter) : null,
                    hit: payload.data?.engineHit === true,
                    damage: rawDmg,
                    targetHp: newHp,
                    targetHt,
                    attackKind: payload.data?.attackKind,
                    engineDistance: distance,
                    engineActionCost: nativeCost,
                    targetBuffs: payload.data.targetBuffs,
                    attackerStateJson: String(mergedAttackerState),
                    secondaryMobDeltas: secondaryMobPayload,
                    projectileOutcome: payload.data?.projectileOutcome,
                    projectileResultItemId: payload.data?.projectileMutation?.resultItemId,
                    engineResolved: true
                  };
                  actionValid = true;
                  actionCost = nativeCost;
                }
              }
            }
          }
        }
      } else if (actionStr === "WAIT") {
        const playerRow = this.sql.exec(`SELECT state FROM players WHERE player_id = ?`, session.playerId).toArray();
        if (playerRow.length > 0 && String(playerRow[0].state) === "ALIVE") {
          eventType = "PLAYER_WAITED";
          actionResultPayload = { playerId: session.playerId };
          actionValid = true;
          actionCost = 1;
        }
      } else if (actionStr === "USE_ABILITY") {
        const data = payload.data || {};
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeAbilityIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "USE_ABILITY",
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            abilityClass: String(data.abilityClass),
            armorItemId: String(data.armorItemId),
            armorClass: String(data.armorClass),
            armorChargeBefore: Number(data.armorChargeBefore),
            armorChargeAfter: Number(data.armorChargeAfter),
            armorChargeUse: Number(data.armorChargeUse),
            engineActionCost: Number(data.engineActionCost)
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "ALCHEMY") {
        const data = payload.data || {};
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeAlchemyIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "ALCHEMY",
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            ingredients: data.ingredients,
            alchemyEnergyBefore: data.alchemyEnergyBefore,
            alchemyEnergyAfter: data.alchemyEnergyAfter,
            resultItemId: String(data.resultItemId),
            resultItemClass: String(data.resultItemClass),
            resultQuantity: Number(data.resultQuantity),
            resultStackable: data.resultStackable,
            resultLocation: String(data.resultLocation),
            resultHeapId: String(data.resultHeapId || ""),
            resultNativeValue: Number(data.resultNativeValue),
            resultNativeUnitValue: Number(data.resultNativeUnitValue)
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "THROW") {
        const data = payload.data || {};
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeThrowIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "THROW",
            from: Number(playerRow.pos),
            targetPos: Number(data.targetPos),
            depth: this.currentDepth,
            itemId: String(data.itemId),
            itemClass: String(data.itemClass),
            heapId: String(data.heapId),
            resultItemId: String(data.resultItemId),
            expectedQuantity: Number(data.expectedQuantity),
            sourceQuantityBefore: Number(data.sourceQuantityBefore),
            stackable: data.stackable
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "USE_ITEM") {
        const data = payload.data || {};
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeUseItemIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "USE_ITEM",
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            itemId: String(data.itemId),
            itemClass: String(data.itemClass),
            itemAction: String(data.itemAction),
            expectedQuantity: Number(data.expectedQuantity),
            sourceQuantityBefore: Number(data.sourceQuantityBefore),
            stackable: data.stackable
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "PICKUP") {
        const data = payload.data || {};
        const itemPos = Number(data.itemPos ?? targetPos);
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const pickupHeroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const transitionPending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        const pickupRequestId = String(msg.requestId || "");
        this.sql.exec("DELETE FROM claimed_item_instances WHERE created_at < datetime('now', '-2 minutes')");
        if (!transitionPending && pickupRequestId.length > 0 && pickupRequestId.length <= 128 && hasCompleteNativeLevelSnapshot(levelSnapshot) && isValidNativePickupIntent(
          levelSnapshot,
          data,
          this.currentDepth,
          session.playerId,
          playerRow,
          typeof pickupHeroRow?.value === "string" ? String(pickupHeroRow.value) : void 0
        ) && itemPos === Number(targetPos)) {
          const reserved = reserveNativeLootClaim(
            this.nativeActionTransactionStorage(),
            this.sql,
            this.currentDepth,
            Number(data.branch),
            String(data.heapId),
            String(data.itemId),
            session.playerId,
            pickupRequestId
          );
          if (!reserved) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "ITEM_ALREADY_CLAIMED", itemPos, heapId: data.heapId, itemId: data.itemId })
            }));
            return;
          }
          eventType = "ITEM_PICKUP_INTENT_ACCEPTED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "PICKUP",
            from: itemPos,
            targetPos: itemPos,
            itemPos,
            depth: this.currentDepth,
            branch: Number(data.branch),
            heapId: String(data.heapId),
            itemId: String(data.itemId),
            itemClass: String(data.itemClass),
            itemBundle: String(data.itemBundle || ""),
            expectedQuantity: Number(data.expectedQuantity),
            stackable: data.stackable
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "DROP") {
        const data = payload.data || {};
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && hasCompleteNativeLevelSnapshot(levelSnapshot) && playerRow && heroRow && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeDropIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "DROP",
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            heapId: String(data.heapId),
            itemId: String(data.itemId),
            resultItemId: String(data.resultItemId),
            itemClass: String(data.itemClass),
            expectedQuantity: Number(data.expectedQuantity),
            sourceQuantityBefore: Number(data.sourceQuantityBefore),
            stackable: data.stackable
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "BUY") {
        const data = payload.data || {};
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeBuyIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          this.sql.exec("DELETE FROM claimed_item_instances WHERE created_at < datetime('now', '-2 minutes')");
          const reserved = reserveNativeLootClaim(
            this.nativeActionTransactionStorage(),
            this.sql,
            this.currentDepth,
            Number(data.branch),
            String(data.heapId),
            String(data.itemId),
            session.playerId,
            requestId
          );
          if (!reserved) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "ITEM_ALREADY_CLAIMED", heapId: data.heapId, itemId: data.itemId })
            }));
            return;
          }
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "BUY",
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            branch: Number(data.branch),
            heapId: String(data.heapId),
            itemId: String(data.itemId),
            itemClass: String(data.itemClass),
            expectedQuantity: Number(data.expectedQuantity),
            sourceQuantityBefore: Number(data.sourceQuantityBefore),
            stackable: data.stackable,
            itemLevel: Number(data.itemLevel),
            cursed: data.cursed,
            cursedKnown: data.cursedKnown,
            itemBundle: String(data.itemBundle),
            price: Number(data.price),
            resultItemId: String(data.resultItemId),
            resultHeapId: String(data.resultHeapId || ""),
            acquiredByInventory: data.acquiredByInventory
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "BUYBACK") {
        const data = payload.data || {};
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeBuybackIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          this.sql.exec("DELETE FROM claimed_item_instances WHERE created_at < datetime('now', '-2 minutes')");
          const reserved = reserveNativeLootClaim(
            this.nativeActionTransactionStorage(),
            this.sql,
            this.currentDepth,
            0,
            String(data.shopEntityId),
            String(data.buybackItemId),
            session.playerId,
            requestId
          );
          if (!reserved) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({
                error: "ITEM_ALREADY_CLAIMED",
                shopEntityId: data.shopEntityId,
                buybackItemId: data.buybackItemId
              })
            }));
            return;
          }
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "BUYBACK",
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            branch: 0,
            shopEntityId: String(data.shopEntityId),
            buybackItemId: String(data.buybackItemId),
            buybackItemClass: String(data.buybackItemClass),
            buybackQuantity: Number(data.buybackQuantity),
            price: Number(data.price),
            resultItemId: String(data.resultItemId),
            itemClass: String(data.itemClass),
            itemLevel: Number(data.itemLevel),
            cursed: data.cursed,
            cursedKnown: data.cursedKnown,
            stackable: data.stackable,
            nativeValue: Number(data.nativeValue),
            nativeUnitValue: Number(data.nativeUnitValue),
            resultItemBundle: String(data.resultItemBundle)
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "SELL") {
        const data = payload.data || {};
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeSellIntent(levelSnapshot, data, this.currentDepth, session.playerId, playerRow, heroRow.value)) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "SELL",
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            branch: 0,
            shopEntityId: String(data.shopEntityId),
            sourceItemId: String(data.sourceItemId),
            resultItemId: String(data.resultItemId),
            itemClass: String(data.itemClass),
            sourceQuantityBefore: Number(data.sourceQuantityBefore),
            soldQuantity: Number(data.soldQuantity),
            sourceItemLevel: Number(data.sourceItemLevel),
            sourceCursed: data.sourceCursed,
            sourceCursedKnown: data.sourceCursedKnown,
            sourceNativeValue: Number(data.sourceNativeValue),
            sourceNativeUnitValue: Number(data.sourceNativeUnitValue),
            price: Number(data.price),
            stackable: data.stackable,
            resultItemBundle: String(data.resultItemBundle),
            resultItemLevel: Number(data.resultItemLevel),
            resultCursed: data.resultCursed,
            resultCursedKnown: data.resultCursedKnown,
            resultNativeValue: Number(data.resultNativeValue),
            resultNativeUnitValue: Number(data.resultNativeUnitValue)
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "EQUIP" || actionStr === "UNEQUIP") {
        const data = payload.data || {};
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        if (!pending && playerRow && heroRow && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeEquipmentIntent(heroRow.value, data, actionStr, this.currentDepth, playerRow)) {
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: actionStr,
            from: Number(playerRow.pos),
            targetPos: Number(playerRow.pos),
            depth: this.currentDepth,
            itemId: String(data.itemId),
            itemClass: String(data.itemClass),
            expectedEquipped: data.expectedEquipped
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      } else if (actionStr === "OPEN_CHEST") {
        const data = payload.data || {};
        const itemPos = Number(data.targetPos ?? targetPos);
        const requestId = String(msg.requestId || "");
        const savedRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", `levelSnapshot:${this.currentDepth}`).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = savedRow && typeof savedRow.value === "string" ? JSON.parse(String(savedRow.value)) : null;
        } catch (_) {
        }
        const playerRow = this.sql.exec("SELECT pos, state FROM players WHERE player_id = ?", session.playerId).toArray()[0];
        const heroRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
        const pending = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0;
        const validIntent = !pending && requestId.length > 0 && requestId.length <= 128 && playerRow && heroRow && hasCompleteNativeLevelSnapshot(levelSnapshot) && hasMatchingNativeHeroStateSnapshot(String(payload.heroStateJson || ""), String(heroRow.value)) && isValidNativeWorldActionIntent("OPEN_CHEST", data, levelSnapshot, this.currentDepth, Number(playerRow.pos)) && itemPos === Number(data.targetPos);
        if (validIntent) {
          this.sql.exec("DELETE FROM claimed_chest_instances WHERE created_at < datetime('now', '-2 minutes')");
          this.sql.exec(
            "INSERT OR IGNORE INTO claimed_chest_instances (depth,heap_id,claimed_by,request_id) VALUES (?,?,?,?)",
            this.currentDepth,
            String(data.heapId),
            session.playerId,
            requestId
          );
          const claim = this.sql.exec(
            "SELECT claimed_by,request_id FROM claimed_chest_instances WHERE depth = ? AND heap_id = ?",
            this.currentDepth,
            String(data.heapId)
          ).toArray()[0];
          if (!claim || String(claim.claimed_by) !== session.playerId || String(claim.request_id) !== requestId) {
            ws.send(JSON.stringify({
              protocolVersion: "1.0.0",
              messageType: "ERROR",
              requestId: msg.requestId,
              sequence: this.currentSequence,
              payloadJson: JSON.stringify({ error: "CHEST_ALREADY_CLAIMED", heapId: data.heapId })
            }));
            return;
          }
          const chest = levelSnapshot.heaps.find((heap) => Number(heap?.pos) === itemPos);
          eventType = "WORLD_ACTION_RESOLVED";
          actionResultPayload = {
            playerId: session.playerId,
            actionType: "OPEN_CHEST",
            from: Number(playerRow.pos),
            targetPos: itemPos,
            depth: this.currentDepth,
            heapId: String(data.heapId),
            heapType: String(chest?.type || "")
          };
          actionValid = true;
          actionCost = Number(data.engineActionCost);
        }
      }
      if (actionValid && typeof payload.heroStateJson === "string" && payload.heroStateJson.length > 0 && payload.heroStateJson.length <= 2e5) {
        if (actionStr === "MOVE" || actionStr === "WAIT" || actionStr === "ATTACK") {
          const playerRow = this.sql.exec("SELECT hp,ht,pos FROM players WHERE player_id = ?", session.playerId).toArray()[0];
          const previousRow = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "heroState:" + session.playerId).toArray()[0];
          let reported = null;
          try {
            reported = JSON.parse(payload.heroStateJson);
          } catch (_) {
          }
          const buffs = nativeBuffSnapshotFromHeroState(payload.heroStateJson);
          if (playerRow && reported && buffs != null && Number(reported.hp) === Number(playerRow.hp) && Number(reported.ht) === Number(playerRow.ht) && Number(reported.pos) === Number(playerRow.pos)) {
            if (previousRow && typeof previousRow.value === "string") {
              const merged = mergeNativeHeroState(String(previousRow.value), payload.heroStateJson, {
                hp: Number(playerRow.hp),
                ht: Number(playerRow.ht),
                pos: Number(playerRow.pos),
                shielding: Number(reported.shielding)
              }, buffs, false, false);
              if (merged != null) this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "heroState:" + session.playerId,
                merged
              );
            } else if (isValidNativeHeroStateJson(payload.heroStateJson, {
              hp: Number(playerRow.hp),
              ht: Number(playerRow.ht),
              pos: Number(playerRow.pos),
              shielding: Number(reported.shielding)
            })) {
              this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "heroState:" + session.playerId,
                payload.heroStateJson
              );
            }
          }
        } else if (actionStr !== "PICKUP") {
          this.sql.exec(
            `INSERT OR IGNORE INTO room_meta (key,value) VALUES (?,?)`,
            `heroState:${session.playerId}`,
            payload.heroStateJson
          );
        }
      }
    } catch (_) {
    }
    if (actionValid && requiresNativeMutationSnapshot(actionStrForLock)) {
      const requestId = String(msg.requestId || "");
      const lockKey = "nativeMutationPending:" + session.playerId;
      if (!requestId || requestId.length > 128 || !/^[A-Za-z0-9._:-]+$/.test(requestId)) {
        actionValid = false;
        actionErrorCode = "MISSING_NATIVE_MUTATION_REQUEST_ID";
      } else {
        const lockValue = JSON.stringify({
          playerId: session.playerId,
          requestId,
          actionType: actionStrForLock,
          depth: this.currentDepth,
          createdAt: Date.now()
        });
        this.sql.exec("INSERT OR IGNORE INTO room_meta (key,value) VALUES (?,?)", lockKey, lockValue);
        const storedLock = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", lockKey).toArray()[0];
        if (classifyNativeMutationLock(storedLock?.value, session.playerId, requestId, actionStrForLock) !== "OWNED") {
          actionValid = false;
          actionErrorCode = "NATIVE_MUTATION_PENDING";
        }
      }
    }
    if (actionValid && this.gameMode === "SURVIVAL") {
      const rewardRow = this.sql.exec(
        "SELECT COUNT(*) AS reward_count FROM native_mob_reward_claims WHERE request_id = ? AND player_id = ? AND depth = ?",
        String(msg.requestId || ""),
        actionOwnerId,
        this.currentDepth
      ).toArray()[0];
      const rewardCount = Number(rewardRow?.reward_count || 0);
      if (!Number.isSafeInteger(rewardCount) || rewardCount < 0 || rewardCount > 512) {
        throw new Error("SURVIVAL_REWARD_COUNT_INVALID");
      }
      if (rewardCount > 0) {
        const rosterRow = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = ?",
          "survivalParticipant:" + actionOwnerId
        ).toArray()[0];
        const scoreRow = this.sql.exec(
          "SELECT kills,score FROM players WHERE player_id = ?",
          actionOwnerId
        ).toArray()[0];
        const currentKills = Number(scoreRow?.kills);
        const currentScore = Number(scoreRow?.score);
        const scoreDelta = rewardCount * SURVIVAL_POINTS_PER_MOB;
        if (!rosterRow || String(rosterRow.value) !== "1" || !Number.isSafeInteger(currentKills) || currentKills < 0 || !Number.isSafeInteger(currentScore) || currentScore < 0 || !Number.isSafeInteger(scoreDelta) || scoreDelta <= 0 || !Number.isSafeInteger(currentKills + rewardCount) || !Number.isSafeInteger(currentScore + scoreDelta)) {
          throw new Error("SURVIVAL_SCORE_STATE_INVALID");
        }
        this.sql.exec(
          "UPDATE players SET kills = ?, score = ? WHERE player_id = ?",
          currentKills + rewardCount,
          currentScore + scoreDelta,
          actionOwnerId
        );
        actionResultPayload.survivalKillsDelta = rewardCount;
        actionResultPayload.survivalScoreDelta = scoreDelta;
      }
    }
    if (actionValid) {
      this.currentSequence++;
      if (eventType === "PLAYER_ATTACKED" || eventType === "PLAYER_DAMAGED") {
        actionResultPayload.combatSchemaVersion = 1;
        actionResultPayload.combatDepth = this.currentDepth;
        actionResultPayload.combatSequence = this.currentSequence;
        actionResultPayload.combatRequestId = String(msg.requestId || "");
        actionResultPayload.matchId = this.state.id.toString();
      }
      this.worldTime += actionCost;
      this.sql.exec(`INSERT INTO room_meta (key, value) VALUES ('worldTime', ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value`, String(this.worldTime));
      const resultJson = JSON.stringify({
        status: "ACCEPTED",
        sequence: this.currentSequence,
        eventType,
        action: actionResultPayload,
        actionCost
      });
      if (msg.requestId) {
        const delegatedCompletion = pendingCombatForCleanup && String(pendingCombatForCleanup.requestId || "") === String(msg.requestId);
        const originalRequestFingerprint = delegatedCompletion ? String(pendingCombatForCleanup.requestFingerprint || "") : String(requestFingerprint || "");
        const authorityId = delegatedCompletion ? session.playerId : null;
        const completionFingerprint = delegatedCompletion ? requestFingerprint : null;
        if (!originalRequestFingerprint || delegatedCompletion && completionFingerprint == null) {
          throw new Error("REQUEST_ID_FINGERPRINT_MISSING");
        }
        this.sql.exec(
          `INSERT INTO processed_actions
               (request_id, player_id, sequence, result_json, request_fingerprint, authority_id, completion_fingerprint)
               VALUES (?, ?, ?, ?, ?, ?, ?)`,
          msg.requestId,
          actionOwnerId,
          this.currentSequence,
          resultJson,
          originalRequestFingerprint,
          authorityId,
          completionFingerprint
        );
      }
      this.sql.exec(
        `INSERT INTO events (sequence, sender_id, event_type, payload) VALUES (?, ?, ?, ?)`,
        this.currentSequence,
        session.playerId,
        eventType,
        JSON.stringify(actionResultPayload)
      );
      this.persistEventLogState();
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ACTION_ACCEPTED",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: resultJson
      }));
      this.broadcastWithFOV(session.playerId, eventType, actionResultPayload, ws);
      const matchEndMessage = this.checkMatchEndCondition();
      if (matchEndMessage) {
        this.broadcast(matchEndMessage);
        this.onMatchEndCommitted();
      } else {
        for (const respawnPlayerId of competitiveRespawnRecipients) {
          this.sendCompetitiveRespawnSnapshot(respawnPlayerId);
        }
      }
      if (!matchEndMessage && this.pendingCoopPublisherAuthorityReason) {
        this.onPublisherAuthorityChangedCommitted(this.pendingCoopPublisherAuthorityReason);
      } else if (!matchEndMessage && this.pendingCoopLifeStateReason) {
        this.onCoopLifeStateChangedCommitted(this.pendingCoopLifeStateReason);
      }
    } else {
      if (pendingCombatForCleanup && String(pendingCombatForCleanup.authorityId || "") === session.playerId) {
        this.clearPendingCombat(pendingCombatForCleanup);
      }
      const errorMessage = JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: msg.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: actionErrorCode })
      });
      ws.send(errorMessage);
      if (pendingCombatForCleanup && actionOwnerId !== session.playerId) {
        for (const peer of this.state.getWebSockets()) {
          const peerSession = peer.deserializeAttachment();
          if (peerSession?.playerId === actionOwnerId) this.sendNativeActionPeerMessage(peer, errorMessage);
        }
      }
    }
  }
};

// src/match-room/lifecycle.ts
var ROOM_MEMBER_PREFIX = "roomMember:";
var ROOM_READY_PREFIX = "roomReady:";
var MatchRoomLifecycle = class extends MatchRoomActions {
  static {
    __name(this, "MatchRoomLifecycle");
  }
  roomMetaValue(key) {
    const row = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", key).toArray()[0];
    return row && row.value !== null && row.value !== void 0 ? String(row.value) : null;
  }
  setRoomMeta(key, value) {
    this.sql.exec(
      "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
      key,
      value
    );
  }
  deleteRoomMeta(key) {
    this.sql.exec("DELETE FROM room_meta WHERE key = ?", key);
  }
  roomMembers() {
    const rows = this.sql.exec(
      "SELECT key,value FROM room_meta WHERE substr(key,1,?) = ?",
      ROOM_MEMBER_PREFIX.length,
      ROOM_MEMBER_PREFIX
    ).toArray();
    const members = [];
    for (const row of rows) {
      const key = String(row.key || "");
      if (!key.startsWith(ROOM_MEMBER_PREFIX)) continue;
      const playerId = key.slice(ROOM_MEMBER_PREFIX.length);
      if (!playerId) continue;
      const player = this.sql.exec(
        "SELECT player_id,class_name,pos,hp,ready,state,connected FROM players WHERE player_id = ?",
        playerId
      ).toArray()[0];
      if (!player) continue;
      let membership = null;
      try {
        membership = JSON.parse(String(row.value || "{}"));
      } catch (_) {
      }
      const joinedAt = Number(membership?.joinedAt);
      members.push({
        playerId,
        joinedAt: Number.isSafeInteger(joinedAt) && joinedAt >= 0 ? joinedAt : 0,
        ready: Number(player.ready) === 1,
        connected: Number(player.connected) === 1,
        className: String(player.class_name || "WARRIOR"),
        pos: Number.isSafeInteger(Number(player.pos)) && Number(player.pos) >= 0 ? Number(player.pos) : 0,
        hp: Number.isSafeInteger(Number(player.hp)) && Number(player.hp) >= 0 ? Number(player.hp) : 0,
        state: String(player.state || "ALIVE")
      });
    }
    return members.sort((left, right) => left.joinedAt - right.joinedAt || left.playerId.localeCompare(right.playerId));
  }
  hasCurrentRoomReadyProof(playerId) {
    const proofRow = this.roomMetaValue(ROOM_READY_PREFIX + playerId);
    let proof = null;
    try {
      proof = proofRow ? JSON.parse(proofRow) : null;
    } catch (_) {
    }
    return !!proof && proof.ready === true && Number(proof.seed) === this.matchSeed && Number(proof.sequence) === this.currentSequence;
  }
  roomStatePayload(reason) {
    const mode = this.roomMetaValue("gameMode") || this.gameMode;
    const rawMembers = this.roomMembers();
    const members = mode === "COOP_DUNGEON" || mode === "SURVIVAL" ? rawMembers.map((member) => ({
      ...member,
      ready: member.ready && this.hasCurrentRoomReadyProof(member.playerId)
    })) : rawMembers;
    const modeRules = getMatchModeRules(mode);
    const parsedCapacity = Number(this.roomMetaValue("roomCapacity"));
    const capacity = modeRules ? Number.isSafeInteger(parsedCapacity) && parsedCapacity === modeRules.maxPlayers ? parsedCapacity : modeRules.maxPlayers : 0;
    const ownerId = this.roomMetaValue("roomOwnerId");
    const snapshot = this.getCurrentLevelSnapshot();
    const snapshotReady = hasCompleteNativeLevelSnapshot(snapshot) && Number(snapshot.depth) === this.currentDepth && Number(snapshot.seed) === this.matchSeed;
    const roomClosed = this.roomMetaValue("roomClosed") === "1";
    const storedRoomStatus = this.roomMetaValue("roomLifecycleState") || "LOBBY";
    const allReady = members.length > 0 && members.every((member) => member.connected && member.ready);
    const enoughPlayers = !!modeRules && members.length >= modeRules.minPlayers;
    const publisherId = this.roomMetaValue("levelPublisher");
    const publisherPresent = !!publisherId && members.some((member) => member.playerId === publisherId && member.connected && (mode !== "COOP_DUNGEON" && mode !== "SURVIVAL" || member.state === "ALIVE"));
    const publisherReady = this.isLevelPublisherReady();
    let roomStatus = storedRoomStatus;
    if (roomClosed || storedRoomStatus === "CLOSED") {
      roomStatus = "CLOSED";
    } else if (this.gameStatus === "ENDED" || storedRoomStatus === "ENDED") {
      roomStatus = "ENDED";
    } else if ((mode === "COOP_DUNGEON" || mode === "SURVIVAL") && this.gameStatus === "PLAYING") {
      if (storedRoomStatus === "SUSPENDED" || !publisherPresent) {
        roomStatus = "SUSPENDED";
      } else if (storedRoomStatus === "RECOVERING" || !publisherReady) {
        roomStatus = "RECOVERING";
      } else {
        roomStatus = "PLAYING";
      }
    } else if ((mode === "COOP_DUNGEON" || mode === "SURVIVAL") && this.gameStatus === "LOBBY") {
      roomStatus = enoughPlayers && allReady && snapshotReady && publisherPresent && publisherReady ? "READY" : "LOBBY";
    }
    return {
      lifecycleVersion: 1,
      roomCreated: this.roomMetaValue("roomCreated") === "1",
      roomClosed,
      roomStatus,
      gameStatus: this.gameStatus,
      ownerId: ownerId || null,
      gameMode: mode,
      survivalRulesVersion: mode === "SURVIVAL" ? Number(this.roomMetaValue("survivalRulesVersion") || 0) : null,
      survivalMaxDepth: mode === "SURVIVAL" ? Number(this.roomMetaValue("survivalMaxDepth") || 0) : null,
      matchResult: mode === "SURVIVAL" && this.gameStatus === "ENDED" ? this.readPersistedMatchResult() : null,
      seed: this.matchSeed,
      depth: this.currentDepth,
      sequence: this.currentSequence,
      maxPlayers: capacity,
      memberCount: members.length,
      allReady,
      worldSnapshotReady: snapshotReady,
      members,
      reason
    };
  }
  sendRoomRosterToSocket(ws) {
    for (const member of this.roomMembers()) {
      const message = { protocolVersion: "1.0.0", messageType: "PLAYER_JOINED", senderId: member.playerId, sequence: this.currentSequence, payloadJson: JSON.stringify({ playerId: member.playerId, pos: member.pos }) };
      try {
        ws.send(JSON.stringify(message));
      } catch (_) {
        return;
      }
    }
  }
  sendRoomStateToSocket(ws, reason) {
    try {
      const message = {
        protocolVersion: "1.0.0",
        messageType: "ROOM_STATE",
        sequence: this.currentSequence,
        senderId: "SERVER",
        payloadJson: JSON.stringify(this.roomStatePayload(reason))
      };
      ws.send(JSON.stringify(message));
      if (reason === "SESSION_RESUMED" || reason === "ALREADY_MEMBER") {
        this.sendRoomRosterToSocket(ws);
        if (hasCompleteNativeLevelSnapshot(this.getCurrentLevelSnapshot())) this.broadcastRoomSnapshot();
      }
    } catch (error) {
      try {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "ERROR",
          sequence: this.currentSequence,
          payloadJson: JSON.stringify({
            error: error instanceof Error && error.message ? error.message : "UNKNOWN_ERROR"
          })
        }));
      } catch (_) {
      }
    }
  }
  onMatchEndCommitted() {
    this.broadcastRoomState("MATCH_ENDED");
  }
  onPublisherRecoveryCommitted() {
    this.broadcastRoomSnapshot();
    this.broadcastRoomState("PUBLISHER_RECOVERED");
  }
  onPublisherAuthorityChangedCommitted(reason) {
    this.broadcast(this.levelPublisherStateMessage(reason));
    this.broadcastRoomState(reason);
  }
  onCoopLifeStateChangedCommitted(reason) {
    this.broadcastRoomState(reason);
  }
  broadcastRoomState(reason) {
    const message = {
      protocolVersion: "1.0.0",
      messageType: "ROOM_STATE",
      sequence: this.currentSequence,
      senderId: "SERVER",
      payloadJson: JSON.stringify(this.roomStatePayload(reason))
    };
    this.broadcastToRoomMembers(message);
  }
  broadcastToRoomMembers(message, excludeWs) {
    this.broadcastSerializedToRoomMembers(JSON.stringify(message), excludeWs);
  }
  broadcastSerializedToRoomMembers(serialized, excludeWs) {
    for (const socket of this.state.getWebSockets()) {
      if (socket === excludeWs) continue;
      try {
        const session = socket.deserializeAttachment();
        if (!session?.playerId || !session.sessionToken || !this.isRoomMember(String(session.playerId))) continue;
        const row = this.sql.exec(
          "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
          session.playerId
        ).toArray()[0];
        if (!row || String(row.session_token || "") !== String(session.sessionToken || "")) continue;
        this.sendRoomSocketMessage(socket, serialized);
      } catch (_) {
      }
    }
  }
  sendLifecycleError(ws, msg, error) {
    try {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        ...msg.requestId ? { requestId: msg.requestId } : {},
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error })
      }));
    } catch (_) {
    }
  }
  sendLifecycleAck(ws, msg, operation) {
    try {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ACK",
        ...msg.requestId ? { requestId: msg.requestId } : {},
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ accepted: true, operation })
      }));
    } catch (_) {
    }
  }
  async handleRoomLifecycleMessage(ws, msg, session) {
    if (!this.isRoomLifecycleEnabled()) {
      this.sendLifecycleError(ws, msg, "ROOM_LIFECYCLE_NOT_ENABLED");
      return;
    }
    let payload;
    try {
      payload = JSON.parse(msg.payloadJson || "{}");
    } catch (_) {
      payload = null;
    }
    if (!payload || typeof payload !== "object" || Array.isArray(payload)) {
      this.sendLifecycleError(ws, msg, "INVALID_ROOM_OPERATION");
      return;
    }
    if (msg.messageType === "CREATE_ROOM") {
      const requestedMode = String(payload.gameMode || this.gameMode).trim().toUpperCase();
      if (!isMatchGameMode(requestedMode)) {
        this.sendLifecycleError(ws, msg, "INVALID_GAME_MODE");
        return;
      }
      if (!isPlayableMatchGameMode(requestedMode)) {
        this.sendLifecycleError(ws, msg, "UNSUPPORTED_GAME_MODE");
        return;
      }
      const modeRules = getMatchModeRules(requestedMode);
      const capacity = modeRules?.maxPlayers;
      if (!modeRules || !capacity) {
        this.sendLifecycleError(ws, msg, "INVALID_GAME_MODE");
        return;
      }
      const player = this.sql.exec(
        "SELECT connected FROM players WHERE player_id = ?",
        session.playerId
      ).toArray()[0];
      if (!player || Number(player.connected) !== 1) {
        this.sendLifecycleError(ws, msg, "SESSION_NOT_CONNECTED");
        return;
      }
      if (this.roomMetaValue("roomClosed") === "1") {
        this.sendLifecycleError(ws, msg, "ROOM_CLOSED");
        return;
      }
      if (this.roomMetaValue("roomCreated") === "1" || this.roomMembers().length > 0) {
        this.sendLifecycleError(ws, msg, "ROOM_ALREADY_EXISTS");
        return;
      }
      if (this.gameStatus !== "LOBBY") {
        this.sendLifecycleError(ws, msg, "MATCH_ALREADY_STARTED");
        return;
      }
      const publisherRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
      ).toArray()[0];
      const termRow = this.sql.exec(
        "SELECT value FROM room_meta WHERE key = 'levelPublisherTerm'"
      ).toArray()[0];
      const currentTerm = termRow === void 0 ? 0 : Number(termRow.value);
      if (!Number.isSafeInteger(currentTerm) || currentTerm < 0 || currentTerm >= Number.MAX_SAFE_INTEGER) {
        this.sendLifecycleError(ws, msg, "INVALID_LEVEL_PUBLISHER_TERM");
        return;
      }
      if (publisherRow && String(publisherRow.value || "") !== session.playerId) {
        this.sendLifecycleError(ws, msg, "ROOM_CREATOR_AUTHORITY_MISMATCH");
        return;
      }
      try {
        this.state.storage.transactionSync(() => {
          const created = this.roomMetaValue("roomCreated");
          if (created === "1" || this.roomMetaValue("roomClosed") === "1") throw new Error("ROOM_ALREADY_EXISTS");
          const now = Date.now();
          this.setRoomMeta("roomCreated", "1");
          this.setRoomMeta("roomLifecycleState", "LOBBY");
          this.setRoomMeta("roomOwnerId", session.playerId);
          this.setRoomMeta("roomCapacity", String(capacity));
          this.setRoomMeta("gameMode", requestedMode);
          this.setRoomMeta("seed", String(this.matchSeed));
          if (requestedMode === "SURVIVAL") {
            this.setRoomMeta("survivalRulesVersion", "1");
            this.setRoomMeta("survivalMaxDepth", String(this.currentDepth));
          }
          this.setRoomMeta(ROOM_MEMBER_PREFIX + session.playerId, JSON.stringify({ joinedAt: now, role: "OWNER" }));
          this.sql.exec("UPDATE players SET ready = 0, connected = 1 WHERE player_id = ?", session.playerId);
          if (!publisherRow) {
            this.setRoomMeta("levelPublisher", session.playerId);
            this.setRoomMeta("levelPublisherTerm", String(currentTerm + 1));
            this.setRoomMeta("levelPublisherReadyTerm", String(currentTerm + 1));
          }
        });
      } catch (error) {
        this.sendLifecycleError(ws, msg, error instanceof Error ? error.message : "ROOM_CREATE_FAILED");
        return;
      }
      this.gameMode = requestedMode;
      this.sendLifecycleAck(ws, msg, "CREATE_ROOM");
      this.broadcastToRoomMembers(this.levelPublisherStateMessage("ROOM_CREATED"));
      this.broadcastRoomState("ROOM_CREATED");
      return;
    }
    if (msg.messageType === "JOIN_ROOM") {
      const existingMember = this.isRoomMember(session.playerId);
      if (this.roomMetaValue("roomClosed") === "1" || this.roomMetaValue("roomLifecycleState") === "CLOSED") {
        this.sendLifecycleError(ws, msg, "ROOM_CLOSED");
        return;
      }
      if (this.roomMetaValue("roomCreated") !== "1") {
        this.sendLifecycleError(ws, msg, "ROOM_NOT_FOUND");
        return;
      }
      if (this.gameStatus !== "LOBBY" || this.roomMetaValue("roomLifecycleState") !== "LOBBY") {
        this.sendLifecycleError(ws, msg, "ROOM_NOT_JOINABLE");
        return;
      }
      if (!isPlayableMatchGameMode(this.gameMode)) {
        this.sendLifecycleError(ws, msg, "UNSUPPORTED_GAME_MODE");
        return;
      }
      if (this.gameMode === "SURVIVAL" && this.roomMetaValue("survivalRulesVersion") !== "1") {
        this.sendLifecycleError(ws, msg, "UNSUPPORTED_GAME_MODE");
        return;
      }
      const player = this.sql.exec(
        "SELECT connected FROM players WHERE player_id = ?",
        session.playerId
      ).toArray()[0];
      if (!player || Number(player.connected) !== 1) {
        this.sendLifecycleError(ws, msg, "SESSION_NOT_CONNECTED");
        return;
      }
      if (existingMember) {
        this.sendLifecycleAck(ws, msg, "JOIN_ROOM");
        this.sendRoomStateToSocket(ws, "ALREADY_MEMBER");
        return;
      }
      const members = this.roomMembers();
      const modeRules = getMatchModeRules(this.gameMode);
      const capacity = Number(this.roomMetaValue("roomCapacity"));
      if (!modeRules || !Number.isSafeInteger(capacity) || capacity !== modeRules.maxPlayers) {
        this.sendLifecycleError(ws, msg, "ROOM_CAPACITY_INVALID");
        return;
      }
      if (members.length >= capacity) {
        this.sendLifecycleError(ws, msg, "ROOM_FULL");
        return;
      }
      try {
        this.state.storage.transactionSync(() => {
          if (this.roomMetaValue("roomLifecycleState") !== "LOBBY") throw new Error("ROOM_NOT_JOINABLE");
          if (this.roomMembers().length >= capacity && !this.isRoomMember(session.playerId)) throw new Error("ROOM_FULL");
          this.setRoomMeta(ROOM_MEMBER_PREFIX + session.playerId, JSON.stringify({ joinedAt: Date.now(), role: "PLAYER" }));
          this.setRoomMeta(ROOM_READY_PREFIX + session.playerId, JSON.stringify({ ready: false, seed: this.matchSeed, sequence: this.currentSequence }));
          this.sql.exec("UPDATE players SET ready = 0, connected = 1 WHERE player_id = ?", session.playerId);
          this.preflightSnapshotDelivery("SERVER");
        });
      } catch (error) {
        this.sendLifecycleError(ws, msg, error instanceof Error ? error.message : "ROOM_JOIN_FAILED");
        return;
      }
      this.sendLifecycleAck(ws, msg, "JOIN_ROOM");
      this.sendRoomRosterToSocket(ws);
      const joinedMember = this.roomMembers().find((member) => member.playerId === session.playerId);
      if (joinedMember) this.broadcastToRoomMembers({ protocolVersion: "1.0.0", messageType: "PLAYER_JOINED", senderId: joinedMember.playerId, sequence: this.currentSequence, payloadJson: JSON.stringify({ playerId: joinedMember.playerId, pos: joinedMember.pos }) }, ws);
      this.broadcastRoomState("PLAYER_JOINED_LOBBY");
      if (hasCompleteNativeLevelSnapshot(this.getCurrentLevelSnapshot())) this.broadcastRoomSnapshot();
      return;
    }
    if (msg.messageType === "READY") {
      if (!this.isRoomMember(session.playerId)) {
        this.sendLifecycleError(ws, msg, "ROOM_MEMBERSHIP_REQUIRED");
        return;
      }
      if (this.gameStatus !== "LOBBY" || this.roomMetaValue("roomLifecycleState") !== "LOBBY") {
        this.sendLifecycleError(ws, msg, "READY_STATE_LOCKED");
        return;
      }
      if (typeof payload.ready !== "boolean") {
        this.sendLifecycleError(ws, msg, "INVALID_READY_STATE");
        return;
      }
      const player = this.sql.exec(
        "SELECT connected FROM players WHERE player_id = ?",
        session.playerId
      ).toArray()[0];
      if (!player || Number(player.connected) !== 1) {
        this.sendLifecycleError(ws, msg, "SESSION_NOT_CONNECTED");
        return;
      }
      let heroStateJson = null;
      let heroClass = null;
      let hero = null;
      if (payload.ready) {
        const seed = Number(payload.seed);
        const sequence = Number(payload.sequence);
        if (!Number.isSafeInteger(seed) || seed !== this.matchSeed || !Number.isSafeInteger(sequence) || sequence !== this.currentSequence) {
          this.sendLifecycleError(ws, msg, "ROOM_WORLD_NOT_SYNCHRONIZED");
          return;
        }
        const level = this.getCurrentLevelSnapshot();
        const width = Number(level?.width);
        const height = Number(level?.height);
        heroStateJson = typeof payload.heroStateJson === "string" ? payload.heroStateJson : null;
        heroClass = typeof payload.className === "string" ? payload.className : null;
        try {
          hero = heroStateJson ? JSON.parse(heroStateJson) : null;
        } catch (_) {
          hero = null;
        }
        const allowedClasses = /* @__PURE__ */ new Set(["WARRIOR", "MAGE", "ROGUE", "HUNTRESS", "DUELIST"]);
        if (!hasCompleteNativeLevelSnapshot(level) || Number(level.depth) !== this.currentDepth || Number(level.seed) !== this.matchSeed) {
          this.sendLifecycleError(ws, msg, "ROOM_START_SNAPSHOT_REQUIRED");
          return;
        }
        if (!Number.isSafeInteger(width) || !Number.isSafeInteger(height) || width < 1 || height < 1 || width * height > 1e5 || !heroStateJson || !heroClass || !allowedClasses.has(heroClass) || !hero || !Number.isInteger(hero.hp) || hero.hp < 1 || !Number.isInteger(hero.ht) || hero.ht < hero.hp || !Number.isInteger(hero.pos) || hero.pos < 0 || hero.pos >= width * height || !Number.isInteger(hero.shielding) || hero.shielding < 0) {
          this.sendLifecycleError(ws, msg, "INVALID_NATIVE_READY_STATE");
          return;
        }
        if (!isValidNativeHeroStateJson(heroStateJson, {
          hp: hero.hp,
          ht: hero.ht,
          pos: hero.pos,
          shielding: hero.shielding
        })) {
          this.sendLifecycleError(ws, msg, "INVALID_NATIVE_HERO_STATE_JSON");
          return;
        }
      }
      this.state.storage.transactionSync(() => {
        if (payload.ready && heroStateJson && heroClass && hero) {
          this.setRoomMeta("heroState:" + session.playerId, heroStateJson);
          this.sql.exec(
            "UPDATE players SET ready = 1, class_name = ?, pos = ?, hp = ?, ht = ?, state = 'ALIVE' WHERE player_id = ? AND connected = 1",
            heroClass,
            hero.pos,
            hero.hp,
            hero.ht,
            session.playerId
          );
        } else {
          this.sql.exec("UPDATE players SET ready = 0 WHERE player_id = ? AND connected = 1", session.playerId);
        }
        this.setRoomMeta(ROOM_READY_PREFIX + session.playerId, JSON.stringify({
          ready: payload.ready,
          seed: this.matchSeed,
          sequence: this.currentSequence
        }));
        this.preflightSnapshotDelivery("SERVER");
      });
      this.sendLifecycleAck(ws, msg, "READY");
      this.broadcastToRoomMembers({
        protocolVersion: "1.0.0",
        messageType: "READY",
        senderId: session.playerId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ playerId: session.playerId, ready: payload.ready, seed: this.matchSeed, sequence: this.currentSequence })
      });
      this.broadcastRoomState("READY_CHANGED");
      return;
    }
    if (msg.messageType === "MATCH_START") {
      const operation = String(payload.operation || "START").toUpperCase();
      if (operation === "CANCEL") {
        if (this.roomMetaValue("roomOwnerId") !== session.playerId || this.gameStatus !== "LOBBY") {
          this.sendLifecycleError(ws, msg, "ROOM_START_CANCEL_FORBIDDEN");
          return;
        }
        this.state.storage.transactionSync(() => {
          for (const member of this.roomMembers()) {
            this.sql.exec("UPDATE players SET ready = 0 WHERE player_id = ?", member.playerId);
            this.setRoomMeta(ROOM_READY_PREFIX + member.playerId, JSON.stringify({ ready: false, seed: this.matchSeed, sequence: this.currentSequence }));
          }
          this.setRoomMeta("roomLifecycleState", "LOBBY");
        });
        this.sendLifecycleAck(ws, msg, "CANCEL_MATCH_START");
        this.broadcastRoomState("MATCH_START_CANCELLED");
        return;
      }
      if (operation !== "START") {
        this.sendLifecycleError(ws, msg, "INVALID_MATCH_START_OPERATION");
        return;
      }
      if (!isPlayableMatchGameMode(this.gameMode)) {
        this.sendLifecycleError(ws, msg, "UNSUPPORTED_GAME_MODE");
        return;
      }
      if (this.gameMode === "SURVIVAL" && this.roomMetaValue("survivalRulesVersion") !== "1") {
        this.sendLifecycleError(ws, msg, "UNSUPPORTED_GAME_MODE");
        return;
      }
      if (this.gameMode === "SURVIVAL" && (this.currentDepth < 1 || this.currentDepth > 100)) {
        this.sendLifecycleError(ws, msg, "SURVIVAL_DEPTH_LIMIT");
        return;
      }
      if (!this.isRoomMember(session.playerId) || this.roomMetaValue("roomOwnerId") !== session.playerId || this.roomMetaValue("levelPublisher") !== session.playerId) {
        this.sendLifecycleError(ws, msg, "MATCH_START_AUTHORITY_REQUIRED");
        return;
      }
      if (this.gameStatus !== "LOBBY" || this.roomMetaValue("roomLifecycleState") !== "LOBBY") {
        this.sendLifecycleError(ws, msg, "MATCH_ALREADY_STARTED");
        return;
      }
      const members = this.roomMembers();
      const modeRules = getMatchModeRules(this.gameMode);
      if (!modeRules) {
        this.sendLifecycleError(ws, msg, "INVALID_GAME_MODE");
        return;
      }
      const minimumPlayers = modeRules.minPlayers;
      if (members.length < minimumPlayers) {
        this.sendLifecycleError(ws, msg, "ROOM_NOT_ENOUGH_PLAYERS");
        return;
      }
      if (members.some((member) => !member.connected || !member.ready)) {
        this.sendLifecycleError(ws, msg, "ROOM_PLAYERS_NOT_READY");
        return;
      }
      if (this.gameMode === "SURVIVAL" && members.some((member) => member.state !== "ALIVE" || member.hp <= 0)) {
        this.sendLifecycleError(ws, msg, "SURVIVAL_PLAYER_NOT_ALIVE");
        return;
      }
      const seed = Number(payload.seed);
      const sequence = Number(payload.sequence);
      if (!Number.isSafeInteger(seed) || seed !== this.matchSeed || !Number.isSafeInteger(sequence) || sequence !== this.currentSequence || members.some((member) => !this.hasCurrentRoomReadyProof(member.playerId))) {
        this.sendLifecycleError(ws, msg, "ROOM_WORLD_NOT_SYNCHRONIZED");
        return;
      }
      const level = this.getCurrentLevelSnapshot();
      if (!hasCompleteNativeLevelSnapshot(level) || Number(level.depth) !== this.currentDepth || Number(level.branch) !== 0 || Number(level.seed) !== this.matchSeed) {
        this.sendLifecycleError(ws, msg, "ROOM_START_SNAPSHOT_REQUIRED");
        return;
      }
      if (!this.isLevelPublisherReady()) {
        this.sendLifecycleError(ws, msg, "ROOM_START_PUBLISHER_NOT_READY");
        return;
      }
      if (this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray().length > 0) {
        this.sendLifecycleError(ws, msg, "ROOM_START_TRANSITION_PENDING");
        return;
      }
      try {
        this.state.storage.transactionSync(() => {
          if (this.gameStatus !== "LOBBY" || this.roomMetaValue("roomOwnerId") !== session.playerId) {
            throw new Error("MATCH_ALREADY_STARTED");
          }
          if (this.gameMode === "SURVIVAL") {
            const startingRoster = this.roomMembers();
            if (startingRoster.length < 2 || startingRoster.length > 4 || startingRoster.some((member) => !member.connected || !member.ready || member.state !== "ALIVE" || member.hp <= 0)) {
              throw new Error("SURVIVAL_ROSTER_CHANGED");
            }
            this.sql.exec("DELETE FROM room_meta WHERE key LIKE 'survivalParticipant:%'");
            for (const member of startingRoster) {
              this.setRoomMeta("survivalParticipant:" + member.playerId, "1");
              this.sql.exec("UPDATE players SET kills = 0, deaths = 0, score = 0 WHERE player_id = ?", member.playerId);
            }
            this.setRoomMeta("survivalMaxDepth", String(this.currentDepth));
            this.setRoomMeta("survivalRulesVersion", "1");
          }
          this.gameStatus = "PLAYING";
          this.setRoomMeta("roomLifecycleState", "PLAYING");
          this.setRoomMeta("roomStartedAt", String(Date.now()));
          this.persistEventLogState();
          this.preflightSnapshotDelivery("SERVER");
        });
      } catch (error) {
        this.gameStatus = "LOBBY";
        this.sendLifecycleError(ws, msg, error instanceof Error ? error.message : "MATCH_START_FAILED");
        return;
      }
      this.broadcastToRoomMembers({
        protocolVersion: "1.0.0",
        messageType: "MATCH_START",
        senderId: "SERVER",
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({
          status: "PLAYING",
          ownerId: session.playerId,
          seed: this.matchSeed,
          gameMode: this.gameMode,
          survivalRulesVersion: this.gameMode === "SURVIVAL" ? 1 : null,
          depth: this.currentDepth,
          sequence: this.currentSequence,
          snapshotReady: true
        })
      });
      this.broadcastRoomSnapshot();
      this.sendLifecycleAck(ws, msg, "MATCH_START");
      this.broadcastRoomState("MATCH_STARTED");
      return;
    }
    if (msg.messageType === "LEAVE") {
      if (!this.isRoomMember(session.playerId)) {
        this.sendRoomStateToSocket(ws, "NOT_A_ROOM_MEMBER");
        return;
      }
      const lifecycleState = this.roomMetaValue("roomLifecycleState");
      const inMatchLeave = (this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") && (this.gameStatus === "PLAYING" || this.gameStatus === "ENDED") && ["PLAYING", "SUSPENDED", "RECOVERING", "ENDED"].includes(String(lifecycleState || ""));
      if (inMatchLeave) {
        const previousGameStatus = this.gameStatus;
        const previousSequence = this.currentSequence;
        const previousOwner2 = this.roomMetaValue("roomOwnerId");
        let nextOwner2 = null;
        let leaveEventMessage = null;
        let matchEndMessage = null;
        let publisherChangedReason2 = null;
        try {
          this.state.storage.transactionSync(() => {
            if (!this.isRoomMember(session.playerId)) throw new Error("NOT_A_ROOM_MEMBER");
            this.deleteRoomMeta(ROOM_MEMBER_PREFIX + session.playerId);
            this.deleteRoomMeta(ROOM_READY_PREFIX + session.playerId);
            this.sql.exec(
              "UPDATE players SET connected = 0, ready = 0, state = 'LEFT' WHERE player_id = ?",
              session.playerId
            );
            const remaining = this.roomMembers();
            nextOwner2 = remaining.find((member) => member.connected && member.state === "ALIVE") || remaining.find((member) => member.connected) || remaining[0] || null;
            const ownerLeaving = previousOwner2 === session.playerId;
            if (ownerLeaving) this.setRoomMeta("roomOwnerId", nextOwner2 ? nextOwner2.playerId : "");
            this.currentSequence++;
            const leavePayload = { playerId: session.playerId, reason: "VOLUNTARY_LEAVE" };
            this.sql.exec(
              "INSERT INTO events (sequence,sender_id,event_type,payload) VALUES (?,?,?,?)",
              this.currentSequence,
              "SERVER",
              "PLAYER_LEFT",
              JSON.stringify(leavePayload)
            );
            this.persistEventLogState();
            leaveEventMessage = {
              protocolVersion: "1.0.0",
              messageType: "EVENT_BATCH",
              senderId: "SERVER",
              sequence: this.currentSequence,
              payloadJson: JSON.stringify([{
                sequence: this.currentSequence,
                eventType: "PLAYER_LEFT",
                depth: this.currentDepth,
                action: leavePayload
              }])
            };
            matchEndMessage = this.checkMatchEndCondition();
            const publisherRow = this.sql.exec(
              "SELECT value FROM room_meta WHERE key = ?",
              "levelPublisher"
            ).toArray()[0];
            const currentPublisherId = String(publisherRow?.value || "");
            if (currentPublisherId === session.playerId && !matchEndMessage) {
              publisherChangedReason2 = this.reassignCoopPublisherAfterAuthorityLoss(
                session.playerId,
                this.gameStatus === "LOBBY" ? "PUBLISHER_LEFT_LOBBY" : "PUBLISHER_LEFT_MATCH"
              );
            } else if (ownerLeaving && !matchEndMessage) {
              const activePublisher = currentPublisherId ? remaining.find((member) => member.playerId === currentPublisherId && member.connected && member.state === "ALIVE") : null;
              if (activePublisher) {
                nextOwner2 = activePublisher;
                this.setRoomMeta("roomOwnerId", activePublisher.playerId);
              } else {
                publisherChangedReason2 = currentPublisherId ? this.reassignCoopPublisherAfterAuthorityLoss(currentPublisherId, "PUBLISHER_LEFT_LOBBY") : this.reassignCoopPublisherAfterAuthorityLoss(null, "PUBLISHER_LEFT_LOBBY");
              }
            }
            if (this.gameStatus === "LOBBY" && publisherChangedReason2) {
              const electedPublisherId = this.roomMetaValue("levelPublisher");
              const electedPublisher = remaining.find((member) => member.playerId === electedPublisherId && member.connected && member.state === "ALIVE");
              if (electedPublisher) {
                nextOwner2 = electedPublisher;
                this.setRoomMeta("roomOwnerId", electedPublisher.playerId);
              }
            }
          });
        } catch (error) {
          this.gameStatus = previousGameStatus;
          this.currentSequence = previousSequence;
          this.sendLifecycleError(ws, msg, error instanceof Error ? error.message : "ROOM_LEAVE_FAILED");
          return;
        }
        this.sendLifecycleAck(ws, msg, "LEAVE");
        this.sendRoomStateToSocket(ws, "ROOM_LEFT");
        if (leaveEventMessage) this.broadcastToRoomMembers(leaveEventMessage);
        if (matchEndMessage) {
          this.broadcastToRoomMembers(matchEndMessage);
          this.onMatchEndCommitted();
        } else if (publisherChangedReason2) {
          this.onPublisherAuthorityChangedCommitted(publisherChangedReason2);
        } else {
          this.broadcastRoomState("PLAYER_LEFT_MATCH");
        }
        try {
          if (typeof ws.close === "function") ws.close(1e3, "LEFT_MATCH");
        } catch (_) {
        }
        return;
      }
      if (this.gameStatus !== "LOBBY" || lifecycleState !== "LOBBY") {
        this.sendLifecycleError(ws, msg, "MATCH_ALREADY_STARTED");
        return;
      }
      const previousOwner = this.roomMetaValue("roomOwnerId");
      let nextOwner = null;
      let publisherChangedReason = null;
      try {
        this.state.storage.transactionSync(() => {
          this.deleteRoomMeta(ROOM_MEMBER_PREFIX + session.playerId);
          this.deleteRoomMeta(ROOM_READY_PREFIX + session.playerId);
          this.sql.exec("UPDATE players SET connected = 0, ready = 0, state = 'LEFT' WHERE player_id = ?", session.playerId);
          const remaining = this.roomMembers();
          nextOwner = remaining.find((member) => member.connected && member.state === "ALIVE") || remaining.find((member) => member.connected) || remaining.find((member) => member.state === "ALIVE") || remaining[0] || null;
          const currentPublisherId = this.roomMetaValue("levelPublisher");
          if (!nextOwner) {
            this.setRoomMeta("roomClosed", "1");
            this.setRoomMeta("roomLifecycleState", "CLOSED");
            this.setRoomMeta("roomOwnerId", "");
            this.deleteRoomMeta("levelPublisher");
            this.deleteRoomMeta("levelPublisherReadyTerm");
            const currentTerm = this.currentLevelPublisherTerm();
            if (currentTerm < 0 || currentTerm >= Number.MAX_SAFE_INTEGER) throw new Error("INVALID_LEVEL_PUBLISHER_TERM");
            this.setRoomMeta("levelPublisherTerm", String(currentTerm + 1));
          } else {
            if (previousOwner === session.playerId) {
              this.setRoomMeta("roomOwnerId", nextOwner.playerId);
              for (const member of remaining) {
                this.sql.exec("UPDATE players SET ready = 0 WHERE player_id = ?", member.playerId);
                this.setRoomMeta(ROOM_READY_PREFIX + member.playerId, JSON.stringify({ ready: false, seed: this.matchSeed, sequence: this.currentSequence }));
              }
            }
            if (currentPublisherId === session.playerId) {
              publisherChangedReason = this.reassignCoopPublisherAfterAuthorityLoss(
                session.playerId,
                "PUBLISHER_LEFT_LOBBY"
              );
            } else if (!currentPublisherId && previousOwner === session.playerId) {
              publisherChangedReason = this.reassignCoopPublisherAfterAuthorityLoss(
                null,
                "PUBLISHER_LEFT_LOBBY"
              );
            }
          }
        });
      } catch (error) {
        this.sendLifecycleError(ws, msg, error instanceof Error ? error.message : "ROOM_LEAVE_FAILED");
        return;
      }
      this.broadcastToRoomMembers({
        protocolVersion: "1.0.0",
        messageType: "PLAYER_LEFT",
        senderId: session.playerId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ playerId: session.playerId, reason: "ROOM_LEAVE" })
      });
      this.sendLifecycleAck(ws, msg, "LEAVE");
      this.sendRoomStateToSocket(ws, "ROOM_LEFT");
      if (publisherChangedReason) this.onPublisherAuthorityChangedCommitted(publisherChangedReason);
      else this.broadcastRoomState("PLAYER_LEFT_LOBBY");
      try {
        if (typeof ws.close === "function") ws.close(1e3, "LEFT_ROOM");
      } catch (_) {
      }
      return;
    }
    this.sendLifecycleError(ws, msg, "UNSUPPORTED_ROOM_OPERATION");
  }
  broadcastRoomSnapshot() {
    if (this.gameMode !== "PVP_ARENA" && this.gameMode !== "DEATHMATCH") {
      this.broadcastSerializedToRoomMembers(this.buildSnapshotMessage("SERVER"));
      return;
    }
    for (const socket of this.state.getWebSockets()) {
      try {
        const session = socket.deserializeAttachment();
        if (!session?.playerId || !session.sessionToken || !this.isRoomMember(String(session.playerId))) continue;
        const row = this.sql.exec(
          "SELECT session_token FROM players WHERE player_id = ? AND connected = 1",
          session.playerId
        ).toArray()[0];
        if (!row || String(row.session_token || "") !== String(session.sessionToken || "")) continue;
        const message = this.gameMode === "PVP_ARENA" || this.gameMode === "DEATHMATCH" ? this.buildSnapshotMessage("SERVER", this.currentDepth, true, void 0, session.playerId) : this.buildSnapshotMessage("SERVER");
        this.sendRoomSocketMessage(socket, message);
      } catch (_) {
      }
    }
  }
};

// src/match-room/messages.ts
var MatchRoomMessages = class extends MatchRoomLifecycle {
  static {
    __name(this, "MatchRoomMessages");
  }
  sendProtocolError(ws, requestId, error) {
    try {
      ws.send(JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        ...requestId ? { requestId } : {},
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error })
      }));
    } catch (_) {
    }
  }
  async webSocketMessage(ws, message) {
    let requestId;
    try {
      const session = ws.deserializeAttachment();
      if (!session || typeof session.playerId !== "string" || session.playerId.length === 0 || typeof session.sessionToken !== "string" || session.sessionToken.length === 0) {
        this.sendProtocolError(ws, void 0, "SESSION_REQUIRED");
        return;
      }
      if (typeof message !== "string") {
        this.sendProtocolError(ws, void 0, "UNSUPPORTED_FRAME_TYPE");
        return;
      }
      if (getUtf8ByteLength(message, ANDROID_MAX_WEBSOCKET_MESSAGE_BYTES) > ANDROID_MAX_WEBSOCKET_MESSAGE_BYTES) {
        this.sendProtocolError(ws, void 0, "MESSAGE_TOO_LARGE");
        return;
      }
      let rawMessage;
      try {
        rawMessage = JSON.parse(message);
      } catch (_) {
        this.sendProtocolError(ws, void 0, "MALFORMED_MESSAGE_ENVELOPE");
        return;
      }
      const admission = validateWorkerInboundEnvelope(rawMessage);
      if (!admission.ok) {
        this.sendProtocolError(ws, admission.requestId, admission.error);
        return;
      }
      const msg = admission.message;
      requestId = admission.requestId;
      const activeSession = this.sql.exec(
        "SELECT session_token,connected FROM players WHERE player_id = ?",
        session.playerId
      ).toArray();
      if (activeSession.length !== 1 || String(activeSession[0].session_token || "") !== session.sessionToken) {
        this.sendProtocolError(ws, requestId, "SESSION_REPLACED");
        try {
          ws.close(4001, "Session replaced");
        } catch (_) {
        }
        return;
      }
      if (Number(activeSession[0].connected) !== 1) {
        this.sendProtocolError(ws, requestId, "SESSION_NOT_ACTIVE");
        try {
          ws.close(4002, "Session is not active");
        } catch (_) {
        }
        return;
      }
      msg.senderId = session.playerId;
      const lifecycleEnabled = this.isRoomLifecycleEnabled();
      if (this.gameMode === "SURVIVAL" && this.roomMetaValueForLifecycle("survivalRulesVersion") !== "1" && !["PING", "LEAVE"].includes(msg.messageType)) {
        this.sendProtocolError(ws, requestId, "UNSUPPORTED_GAME_MODE");
        return;
      }
      if (!isPlayableMatchGameMode(this.gameMode) && !["PING", "LEAVE"].includes(msg.messageType)) {
        this.sendProtocolError(ws, requestId, "UNSUPPORTED_GAME_MODE");
        return;
      }
      if (lifecycleEnabled && !["PING", "RECONNECT", "CREATE_ROOM", "JOIN_ROOM", "MATCH_START", "LEAVE"].includes(msg.messageType) && !this.isRoomMember(session.playerId)) {
        this.sendProtocolError(ws, requestId, "ROOM_MEMBERSHIP_REQUIRED");
        return;
      }
      if (lifecycleEnabled && this.gameStatus === "ENDED" && ["ACTION", "LEVEL_DATA", "LEVEL_READY", "MATCH_START"].includes(msg.messageType)) {
        this.sendProtocolError(ws, requestId, "MATCH_ALREADY_ENDED");
        return;
      }
      if (msg.messageType === "RECONNECT") {
        await this.handleReconnect(ws, msg, session);
        return;
      }
      if (msg.messageType === "LEVEL_DATA") {
        await this.handleLevelData(ws, msg, session);
        return;
      }
      if (msg.messageType === "LEVEL_READY") {
        await this.handleLevelReady(ws, msg, session);
        return;
      }
      if (msg.messageType === "ACTION") {
        if (lifecycleEnabled && this.gameStatus !== "PLAYING") {
          this.sendProtocolError(ws, requestId, "MATCH_NOT_STARTED");
          return;
        }
        await this.handleAction(ws, msg, session);
        return;
      } else if (msg.messageType === "READY") {
        if (lifecycleEnabled) {
          await this.handleRoomLifecycleMessage(ws, msg, session);
          return;
        }
        this.sql.exec(`UPDATE players SET ready = 1 WHERE player_id = ?`, session.playerId);
        this.broadcast({
          protocolVersion: "1.0.0",
          messageType: "READY",
          senderId: session.playerId,
          payloadJson: JSON.stringify({ playerId: session.playerId, ready: true })
        });
      } else if (msg.messageType === "RESYNC") {
        ws.send(this.buildSnapshotMessage(null, this.currentDepth, true, void 0, session.playerId));
      } else if (msg.messageType === "PING") {
        ws.send(JSON.stringify({
          protocolVersion: "1.0.0",
          messageType: "PING",
          payloadJson: JSON.stringify({ pong: true })
        }));
      } else if (msg.messageType === "CHAT") {
        if (lifecycleEnabled) this.broadcastToRoomMembers(msg);
        else this.broadcast(msg);
      } else if (msg.messageType === "CREATE_ROOM" || msg.messageType === "JOIN_ROOM" || msg.messageType === "MATCH_START" || msg.messageType === "LEAVE") {
        if (!lifecycleEnabled) {
          this.sendProtocolError(ws, requestId, "ROOM_LIFECYCLE_NOT_ENABLED");
          return;
        }
        await this.handleRoomLifecycleMessage(ws, msg, session);
      }
    } catch (error) {
      this.sendProtocolError(
        ws,
        requestId,
        error instanceof Error && error.message ? error.message : "UNKNOWN_ERROR"
      );
    }
  }
};

// src/match-room/index.ts
var MatchRoom = class extends MatchRoomMessages {
  static {
    __name(this, "MatchRoom");
  }
  constructor(state, env) {
    super(state);
    this.initDatabase();
  }
  async webSocketClose(ws, code, reason, wasClean) {
    const session = ws.deserializeAttachment();
    if (session) {
      const activeSession = this.sql.exec(
        "SELECT session_token FROM players WHERE player_id = ?",
        session.playerId
      ).toArray()[0];
      const activeToken = String(activeSession?.session_token || "");
      if (activeToken && activeToken !== session.sessionToken) {
        const replacementSocketExists = this.state.getWebSockets().some((peer) => {
          try {
            const peerSession = peer.deserializeAttachment();
            return peerSession?.playerId === session.playerId && peerSession?.sessionToken === activeToken;
          } catch (_) {
            return false;
          }
        });
        if (replacementSocketExists) {
          this.sql.exec("UPDATE players SET connected = 1 WHERE player_id = ?", session.playerId);
        }
        return;
      }
      if (!activeToken) {
        const replacementSocketExists = this.state.getWebSockets().some((peer) => {
          try {
            const peerSession = peer.deserializeAttachment();
            return peerSession?.playerId === session.playerId && peerSession?.sessionToken !== session.sessionToken;
          } catch (_) {
            return false;
          }
        });
        if (replacementSocketExists) {
          this.sql.exec("UPDATE players SET connected = 1 WHERE player_id = ?", session.playerId);
          return;
        }
      }
    }
    await super.webSocketClose(ws, code, reason, wasClean);
    if (session && this.isRoomLifecycleEnabled() && this.isRoomMember(session.playerId)) {
      this.broadcastToRoomMembers({
        protocolVersion: "1.0.0",
        messageType: "READY",
        senderId: session.playerId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ playerId: session.playerId, ready: false })
      }, ws);
      this.broadcastToRoomMembers({
        protocolVersion: "1.0.0",
        messageType: "PLAYER_LEFT",
        senderId: session.playerId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ playerId: session.playerId, code, reason })
      }, ws);
      this.broadcastRoomState("PLAYER_DISCONNECTED");
    }
    if (!session) return;
    const publisherRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
    ).toArray()[0];
    if (String(publisherRow?.value || "") !== session.playerId) return;
    const transitionRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = 'transitionPending'"
    ).toArray()[0];
    if (transitionRow && typeof transitionRow.value === "string") {
      try {
        const pending = JSON.parse(String(transitionRow.value));
        if (String(pending?.publisherId || "") === session.playerId) {
          if (!this.abortPendingLevelTransition(pending, "LEVEL_PUBLISHER_DISCONNECTED")) return;
        }
      } catch (_) {
        return;
      }
    }
    const storage = this.state.storage;
    if (!storage || typeof storage.transactionSync !== "function") {
      return;
    }
    const liveSessionTokens = /* @__PURE__ */ new Map();
    for (const socket of this.state.getWebSockets()) {
      try {
        const liveSession = socket.deserializeAttachment();
        if (!liveSession?.playerId || !liveSession.sessionToken) continue;
        const tokens = liveSessionTokens.get(liveSession.playerId) || /* @__PURE__ */ new Set();
        tokens.add(liveSession.sessionToken);
        liveSessionTokens.set(liveSession.playerId, tokens);
      } catch (_) {
      }
    }
    let nextPublisherId = null;
    let nextTerm = 0;
    let preservedSnapshotAvailable = false;
    let handoffCommitted = false;
    let roomOwnerTransferred = false;
    let roomLifecycleChanged = false;
    const failedCombatRequests = [];
    try {
      storage.transactionSync(() => {
        const currentOwner = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
        ).toArray()[0];
        if (String(currentOwner?.value || "") !== session.playerId) return;
        const levelRow = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = ?",
          "levelSnapshot:" + this.currentDepth
        ).toArray()[0];
        let levelSnapshot = null;
        try {
          levelSnapshot = levelRow && typeof levelRow.value === "string" ? JSON.parse(String(levelRow.value)) : null;
        } catch (_) {
        }
        preservedSnapshotAvailable = hasCompleteNativeLevelSnapshot(levelSnapshot) && Number(levelSnapshot.depth) === this.currentDepth && Number(levelSnapshot.branch) === 0;
        const candidates = preservedSnapshotAvailable ? this.sql.exec(
          "SELECT player_id,pos,hp,ht,session_token FROM players WHERE state = 'ALIVE' AND connected = 1 ORDER BY player_id ASC"
        ).toArray().filter((candidate) => !this.isRoomLifecycleEnabled() || this.isRoomMember(String(candidate.player_id))) : [];
        for (const candidate of candidates) {
          const candidateId = String(candidate.player_id || "");
          const candidateToken = String(candidate.session_token || "");
          if (!candidateId || candidateId === session.playerId || !candidateToken || !liveSessionTokens.get(candidateId)?.has(candidateToken)) continue;
          const heroRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "heroState:" + candidateId
          ).toArray()[0];
          if (!heroRow || typeof heroRow.value !== "string") continue;
          let hero = null;
          try {
            hero = JSON.parse(String(heroRow.value));
          } catch (_) {
          }
          if (!hero || !isValidNativeHeroStateJson(String(heroRow.value), {
            hp: Number(candidate.hp),
            ht: Number(candidate.ht),
            pos: Number(candidate.pos),
            shielding: Number(hero.shielding)
          })) continue;
          nextPublisherId = candidateId;
          break;
        }
        const termRow = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = ?",
          "levelPublisherTerm"
        ).toArray()[0];
        const currentTerm = termRow === void 0 ? 0 : Number(termRow?.value);
        if (!Number.isSafeInteger(currentTerm) || currentTerm < 0 || currentTerm >= Number.MAX_SAFE_INTEGER) {
          throw new Error("INVALID_LEVEL_PUBLISHER_TERM");
        }
        nextTerm = currentTerm + 1;
        this.sql.exec(
          "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
          "levelPublisherTerm",
          String(nextTerm)
        );
        if (nextPublisherId && this.gameStatus !== "PLAYING") {
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "levelPublisherReadyTerm",
            String(nextTerm)
          );
        } else {
          this.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisherReadyTerm");
        }
        if (nextPublisherId) {
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "levelPublisher",
            nextPublisherId
          );
        } else {
          this.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisher");
        }
        if (this.isRoomLifecycleEnabled() && this.gameStatus === "LOBBY" && nextPublisherId) {
          const roomOwner = this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomOwnerId").toArray()[0];
          if (String(roomOwner?.value || "") === session.playerId) {
            this.sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", "roomOwnerId", nextPublisherId);
            const roomMemberRows = this.sql.exec(
              "SELECT key FROM room_meta WHERE substr(key,1,?) = ?",
              "roomMember:".length,
              "roomMember:"
            ).toArray();
            for (const memberRow of roomMemberRows) {
              const memberId = String(memberRow.key || "").slice("roomMember:".length);
              if (!memberId) continue;
              this.sql.exec("UPDATE players SET ready = 0 WHERE player_id = ?", memberId);
              this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "roomReady:" + memberId,
                JSON.stringify({ ready: false, seed: this.matchSeed, sequence: this.currentSequence })
              );
            }
            roomOwnerTransferred = true;
          }
        }
        if (this.isRoomLifecycleEnabled() && (this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") && this.gameStatus === "PLAYING") {
          this.sql.exec(
            "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
            "roomLifecycleState",
            nextPublisherId ? "RECOVERING" : "SUSPENDED"
          );
          roomLifecycleChanged = true;
        }
        const pendingRows = this.sql.exec(
          "SELECT key,value FROM room_meta WHERE key LIKE 'pendingCombat:%'"
        ).toArray();
        for (const row of pendingRows) {
          let pending = null;
          try {
            pending = typeof row.value === "string" ? JSON.parse(String(row.value)) : null;
          } catch (_) {
          }
          if (!pending || String(pending.authorityId || "") !== session.playerId && String(pending.attackerId || "") !== session.playerId) continue;
          if (String(pending.authorityId || "") === session.playerId && String(pending.attackerId || "") !== session.playerId && typeof pending.requestId === "string") {
            failedCombatRequests.push({ attackerId: String(pending.attackerId), requestId: pending.requestId });
          }
          this.clearPendingCombat(pending);
        }
        this.sql.exec("DELETE FROM room_meta WHERE key = ?", "nativeMutationPending:" + session.playerId);
        handoffCommitted = true;
      });
    } catch (_) {
      return;
    }
    if (!handoffCommitted) return;
    for (const failed of failedCombatRequests) {
      const errorMessage = JSON.stringify({
        protocolVersion: "1.0.0",
        messageType: "ERROR",
        requestId: failed.requestId,
        sequence: this.currentSequence,
        payloadJson: JSON.stringify({ error: "NATIVE_COMBAT_AUTHORITY_CHANGED" })
      });
      for (const peer of this.state.getWebSockets()) {
        try {
          const peerSession = peer.deserializeAttachment();
          if (peerSession?.playerId === failed.attackerId) peer.send(errorMessage);
        } catch (_) {
        }
      }
    }
    if (preservedSnapshotAvailable) this.broadcastCurrentSnapshot(null);
    this.broadcast(this.levelPublisherStateMessage(preservedSnapshotAvailable ? "PUBLISHER_DISCONNECTED" : "PUBLISHER_DISCONNECTED_SNAPSHOT_UNAVAILABLE"));
    if (roomLifecycleChanged) {
      this.broadcastRoomState(nextPublisherId ? "PUBLISHER_RECOVERY_REQUIRED" : "PUBLISHER_UNAVAILABLE");
    } else if (roomOwnerTransferred) {
      this.broadcastRoomState("ROOM_OWNER_HANDOFF");
    }
  }
  async alarm() {
    const row = this.sql.exec("SELECT value FROM room_meta WHERE key = 'transitionPending'").toArray()[0];
    if (!row || typeof row.value !== "string") {
      await this.state.storage.deleteAlarm();
      return;
    }
    let pending = null;
    try {
      pending = JSON.parse(String(row.value));
    } catch (_) {
    }
    if (!pending || !Number.isFinite(Number(pending.startedAt))) {
      await this.state.storage.deleteAlarm();
      return;
    }
    const deadline = Number(pending.startedAt) + 3e4;
    if (Date.now() < deadline) {
      await this.state.storage.setAlarm(deadline);
      return;
    }
    this.abortPendingLevelTransition(pending, "DESTINATION_NOT_READY");
    await this.state.storage.deleteAlarm();
  }
  async fetch(request) {
    const url = new URL(request.url);
    if (!url.pathname.endsWith("/websocket")) {
      return new Response("MatchRoom Durable Object Active", { status: 200 });
    }
    if (request.headers.get("Upgrade") !== "websocket") {
      return new Response("Expected WebSocket", { status: 426 });
    }
    const storage = this.state.storage;
    if (!storage || typeof storage.transactionSync !== "function") {
      return new Response("Session storage is unavailable", { status: 503 });
    }
    const requestedPlayerId = url.searchParams.get("playerId");
    const authorization = request.headers.get("Authorization") || "";
    const bearerMatch = /^Bearer ([A-Za-z0-9._~-]{16,256})$/.exec(authorization);
    if (url.searchParams.has("sessionToken")) {
      return new Response("Session tokens must not be sent in URLs", { status: 400 });
    }
    if (authorization && !bearerMatch) {
      return new Response("Invalid or expired session", { status: 401 });
    }
    const presentedSessionToken = bearerMatch ? bearerMatch[1] : null;
    if (requestedPlayerId !== null && (requestedPlayerId.trim().length === 0 || requestedPlayerId.length > 128)) {
      return new Response("Invalid player identity", { status: 400 });
    }
    const lifecycleRequested = url.searchParams.get("lifecycle") === "1";
    if (url.searchParams.has("lifecycle") && !lifecycleRequested) {
      return new Response("Invalid room lifecycle version", { status: 400 });
    }
    const lifecycleEnabled = lifecycleRequested || this.isRoomLifecycleEnabled();
    if (lifecycleRequested && !this.isRoomLifecycleEnabled()) {
      const existingPlayers = this.sql.exec("SELECT player_id FROM players LIMIT 1").toArray();
      if (existingPlayers.length > 0) {
        return new Response("Legacy room cannot be upgraded after players have joined", { status: 409 });
      }
    }
    const reconnecting = presentedSessionToken !== null;
    let playerId = "";
    let sessionToken = crypto.randomUUID();
    let spawnPos = 100;
    let promotedOnConnect = false;
    const pair = new WebSocketPair();
    const [client, server] = Object.values(pair);
    try {
      if (reconnecting) {
        const tokenOwners = this.sql.exec(
          "SELECT player_id FROM players WHERE session_token = ?",
          presentedSessionToken
        ).toArray();
        if (tokenOwners.length !== 1) {
          return new Response("Invalid or expired session", { status: 401 });
        }
        playerId = String(tokenOwners[0].player_id || "");
        if (!playerId || requestedPlayerId !== null && requestedPlayerId !== playerId) {
          return new Response("Session identity mismatch", { status: 403 });
        }
      } else {
        playerId = requestedPlayerId || crypto.randomUUID();
      }
      if (reconnecting && this.isRoomLifecycleEnabled() && !this.isRoomMember(playerId)) {
        return new Response("Room membership required", { status: 403 });
      }
      const sessionData = { playerId, sessionToken };
      try {
        this.state.acceptWebSocket(server);
        server.serializeAttachment(sessionData);
      } catch (_) {
        try {
          server.close(1011, "Unable to accept session");
        } catch (_2) {
        }
        return new Response("Unable to accept session", { status: 503 });
      }
      storage.transactionSync(() => {
        if (lifecycleRequested && !this.isRoomLifecycleEnabled()) {
          this.sql.exec("INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value", "roomLifecycleVersion", "1");
        }
        if (reconnecting) {
          const current = this.sql.exec(
            "SELECT player_id, pos FROM players WHERE player_id = ? AND session_token = ?",
            playerId,
            presentedSessionToken
          ).toArray();
          if (current.length !== 1) throw new Error("SESSION_REPLACED");
          const savedPos = Number(current[0].pos);
          spawnPos = Number.isSafeInteger(savedPos) && savedPos >= 0 ? savedPos : 100;
          this.sql.exec(
            "UPDATE players SET session_token = ?, connected = 1 WHERE player_id = ? AND session_token = ?",
            sessionToken,
            playerId,
            presentedSessionToken
          );
          const rotated = this.sql.exec(
            "SELECT player_id FROM players WHERE player_id = ? AND session_token = ?",
            playerId,
            sessionToken
          ).toArray();
          if (rotated.length !== 1) throw new Error("SESSION_REPLACED");
        } else {
          const existing = this.sql.exec(
            "SELECT player_id FROM players WHERE player_id = ?",
            playerId
          ).toArray();
          if (existing.length !== 0) throw new Error("PLAYER_ID_ALREADY_REGISTERED");
          const entranceRow = this.sql.exec(
            "SELECT entrance_pos FROM levels WHERE depth = ?",
            this.currentDepth
          ).toArray();
          const entrance = entranceRow.length > 0 ? Number(entranceRow[0].entrance_pos) : 100;
          spawnPos = Number.isSafeInteger(entrance) && entrance >= 0 ? entrance : 100;
          this.sql.exec(
            "INSERT INTO players (player_id, session_token, pos, connected) VALUES (?, ?, ?, 1)",
            playerId,
            sessionToken,
            spawnPos
          );
        }
        const publisherRow = this.sql.exec(
          "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
        ).toArray()[0];
        const roomOwnerRow = lifecycleEnabled ? this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomOwnerId").toArray()[0] : null;
        const canPromoteCoopRoomMember = lifecycleEnabled && (this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") && this.isRoomMember(playerId) && (this.gameStatus === "PLAYING" || String(roomOwnerRow?.value || "") === playerId);
        if (!publisherRow && (!lifecycleEnabled || canPromoteCoopRoomMember)) {
          const existingPlayer = this.sql.exec(
            "SELECT pos,hp,ht,state FROM players WHERE player_id = ?",
            playerId
          ).toArray()[0];
          const heroRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "heroState:" + playerId
          ).toArray()[0];
          const levelRow = this.sql.exec(
            "SELECT value FROM room_meta WHERE key = ?",
            "levelSnapshot:" + this.currentDepth
          ).toArray()[0];
          let levelSnapshot = null;
          try {
            levelSnapshot = levelRow && typeof levelRow.value === "string" ? JSON.parse(String(levelRow.value)) : null;
          } catch (_) {
          }
          let savedHero = null;
          try {
            savedHero = heroRow && typeof heroRow.value === "string" ? JSON.parse(String(heroRow.value)) : null;
          } catch (_) {
          }
          const canRestoreInProgressRun = this.gameStatus !== "PLAYING" || !!existingPlayer && String(existingPlayer.state) === "ALIVE" && !!savedHero && hasCompleteNativeLevelSnapshot(levelSnapshot) && Number(levelSnapshot.depth) === this.currentDepth && isValidNativeHeroStateJson(String(heroRow?.value || ""), {
            hp: Number(existingPlayer.hp),
            ht: Number(existingPlayer.ht),
            pos: Number(existingPlayer.pos),
            shielding: Number(savedHero.shielding)
          });
          if (canRestoreInProgressRun) {
            const termRow = this.sql.exec(
              "SELECT value FROM room_meta WHERE key = ?",
              "levelPublisherTerm"
            ).toArray()[0];
            const currentTerm = termRow === void 0 ? 0 : Number(termRow?.value);
            if (!Number.isSafeInteger(currentTerm) || currentTerm < 0 || currentTerm >= Number.MAX_SAFE_INTEGER) {
              throw new Error("INVALID_LEVEL_PUBLISHER_TERM");
            }
            this.sql.exec(
              "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
              "levelPublisher",
              playerId
            );
            this.sql.exec(
              "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
              "levelPublisherTerm",
              String(currentTerm + 1)
            );
            if (this.gameStatus !== "PLAYING") {
              this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "levelPublisherReadyTerm",
                String(currentTerm + 1)
              );
            } else {
              this.sql.exec("DELETE FROM room_meta WHERE key = ?", "levelPublisherReadyTerm");
            }
            if (lifecycleEnabled && (this.gameMode === "COOP_DUNGEON" || this.gameMode === "SURVIVAL") && this.gameStatus === "PLAYING") {
              this.sql.exec(
                "INSERT INTO room_meta (key,value) VALUES (?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value",
                "roomLifecycleState",
                "RECOVERING"
              );
            }
            promotedOnConnect = true;
          }
        }
        const shouldPreflightSnapshot = lifecycleEnabled ? this.isRoomMember(playerId) : hasCompleteNativeLevelSnapshot(this.getCurrentLevelSnapshot());
        if (shouldPreflightSnapshot) {
          this.preflightSnapshotDelivery(lifecycleEnabled ? "SERVER" : null);
        }
      });
    } catch (error) {
      try {
        server.close(1011, "Session establishment failed");
      } catch (_) {
      }
      const reason = error instanceof Error ? error.message : "";
      if (reason === "SNAPSHOT_TOO_LARGE") {
        return new Response("SNAPSHOT_TOO_LARGE", { status: 413 });
      }
      if (reason === "PLAYER_ID_ALREADY_REGISTERED") {
        return new Response("A session token is required for this player", { status: 401 });
      }
      if (reason === "SESSION_REPLACED") {
        return new Response("Session was already replaced", { status: 409 });
      }
      return new Response("Unable to establish session", { status: 503 });
    }
    const currentPublisherRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = 'levelPublisher'"
    ).toArray()[0];
    const currentPublisherId = currentPublisherRow && typeof currentPublisherRow.value === "string" ? String(currentPublisherRow.value) : null;
    const publisherTermRow = this.sql.exec(
      "SELECT value FROM room_meta WHERE key = ?",
      "levelPublisherTerm"
    ).toArray()[0];
    const publisherTerm = publisherTermRow === void 0 ? 0 : Number(publisherTermRow.value);
    const activateAfterSnapshot = promotedOnConnect && this.gameStatus === "PLAYING";
    const welcome = {
      protocolVersion: "1.0.0",
      messageType: "SESSION",
      sequence: this.currentSequence,
      payloadJson: JSON.stringify({
        playerId,
        roomLifecycleVersion: lifecycleEnabled ? 1 : 0,
        roomMembership: this.isRoomMember(playerId),
        roomOwnerId: this.sql.exec("SELECT value FROM room_meta WHERE key = ?", "roomOwnerId").toArray()[0]?.value || null,
        sessionToken,
        sequence: this.currentSequence,
        seed: this.matchSeed,
        depth: this.currentDepth,
        gameMode: this.gameMode,
        resumed: reconnecting,
        isLevelPublisher: currentPublisherId === playerId && !activateAfterSnapshot,
        levelPublisherId: currentPublisherId,
        publisherTerm,
        pos: spawnPos
      })
    };
    server.send(JSON.stringify(welcome));
    if (!lifecycleEnabled) {
      this.broadcast({
        protocolVersion: "1.0.0",
        messageType: "PLAYER_JOINED",
        senderId: playerId,
        payloadJson: JSON.stringify({ playerId, pos: spawnPos, resumed: reconnecting })
      }, server);
    } else if (this.isRoomMember(playerId)) {
      this.sendRoomStateToSocket(server, reconnecting ? "SESSION_RESUMED" : "SESSION_BOUND");
    }
    const publisherNeedsRebase = !promotedOnConnect && this.gameStatus === "PLAYING" && currentPublisherId !== null && !this.isLevelPublisherReady();
    if (promotedOnConnect || publisherNeedsRebase) {
      if (activateAfterSnapshot || publisherNeedsRebase) this.broadcastCurrentSnapshot(null);
      this.broadcast(this.levelPublisherStateMessage(
        publisherNeedsRebase ? "PUBLISHER_REBASE_REQUIRED" : "PUBLISHER_ASSIGNED_ON_CONNECT"
      ));
    }
    return new Response(null, { status: 101, webSocket: client });
  }
};

// src/worker.ts
var worker_default = {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname.startsWith("/room/")) {
      const parts = url.pathname.split("/");
      const roomCode = parts[2] || "DEFAULT_ROOM";
      const id = env.MATCH_ROOM.idFromName(roomCode);
      const stub = env.MATCH_ROOM.get(id);
      return stub.fetch(request);
    }
    return new Response("SPD Multiplayer Server API. Access /room/{roomCode}/websocket to connect.", { status: 200 });
  }
};
export {
  MatchRoom,
  SeededRNG,
  areNativeMobRewardClaimsAvailable,
  assignStableEntityIds,
  canAbortNativeFloorTransition,
  canFinalizeNativeFloorTransition,
  canStartNativeFloorTransition,
  classifyNativeMutationLock,
  classifyNativeTransitionRejection,
  classifyRequestReplay,
  worker_default as default,
  hasCompleteNativeLevelSnapshot,
  hasMatchingNativeAttackIntent,
  hasMatchingNativeBuffSnapshot,
  hasMatchingNativeHeroBuffSnapshot,
  hasMatchingNativeHeroEquipmentState,
  hasMatchingNativeHeroStateSnapshot,
  hasMatchingNativeMobShieldSnapshot,
  hasOnlyNativeLostBackpackAdded,
  hasStrictNativeCombatFields,
  hasStrictNativeDamageFields,
  hasStrictNativeSourceMobState,
  hasValidBlessedAnkhConsumption,
  hasValidUnblessedAnkhConsumption,
  isAuthorizedNativeMobOwner,
  isNativeLootClaimConflict,
  isNativeLootClaimSchemaCurrent,
  isNativeMutationLockForRequest,
  isPendingNativeFloorDestinationSnapshot,
  isValidNativeAbilityIntent,
  isValidNativeAbilityMutation,
  isValidNativeAlchemyHeapMutation,
  isValidNativeAlchemyIntent,
  isValidNativeAlchemyInventoryMutation,
  isValidNativeAttackIntent,
  isValidNativeBuyHeapMutation,
  isValidNativeBuyIntent,
  isValidNativeBuyInventoryMutation,
  isValidNativeBuybackIntent,
  isValidNativeBuybackInventoryMutation,
  isValidNativeBuybackShopkeeperMutation,
  isValidNativeChestHeapMutation,
  isValidNativeCombatBuffs,
  isValidNativeCombatEvent,
  isValidNativeCombatRequestId,
  isValidNativeDamageAccounting,
  isValidNativeDropHeapMutation,
  isValidNativeDropIntent,
  isValidNativeDropInventoryMutation,
  isValidNativeEnvironmentDamage,
  isValidNativeEquipmentBelongingsMutation,
  isValidNativeEquipmentCombatBundleMutation,
  isValidNativeEquipmentIntent,
  isValidNativeEquipmentMutation,
  isValidNativeFallDestinationSnapshot,
  isValidNativeFallLanding,
  isValidNativeFloorItemIdentitySet,
  isValidNativeHeroBuffTick,
  isValidNativeHeroStateJson,
  isValidNativeHpTransition,
  isValidNativeInteractInventoryMutation,
  isValidNativeInventoryBundleIndex,
  isValidNativeItemEconomyIndexMutation,
  isValidNativeItemStatusMutation,
  isValidNativeLootSnapshot,
  isValidNativeMineBuffMutation,
  isValidNativeMineHeapMutation,
  isValidNativeMineInventoryMutation,
  isValidNativeMissTransition,
  isValidNativeMobBuffExpiryTurn,
  isValidNativeMobBundle,
  isValidNativeMobNoEffectOutcome,
  isValidNativeMoveIntent,
  isValidNativeMovementHeapMutation,
  isValidNativeMutationActionCost,
  isValidNativePickupHeapMutation,
  isValidNativePickupIntent,
  isValidNativePickupInventoryMutation,
  isValidNativeProjectileCombatIntent,
  isValidNativeProjectileCombatResult,
  isValidNativeProjectileHeapResult,
  isValidNativeSellIntent,
  isValidNativeSellInventoryMutation,
  isValidNativeSellShopkeeperMutation,
  isValidNativeSpiritArrowAttackIntent,
  isValidNativeThrowHeapMutation,
  isValidNativeThrowIntent,
  isValidNativeThrowInventoryMutation,
  isValidNativeUnchangedBuffState,
  isValidNativeUseItemIntent,
  isValidNativeUseItemMutation,
  isValidNativeWorldActionIntent,
  isValidNativeWorldMutation,
  isValidNativeWorldTurnSnapshot,
  isValidStableMultiplayerId,
  mergeNativeCombatAttackerState,
  mergeNativeHeroState,
  mergeNativeItemStatusState,
  mergeNativeLifeLinkDeathExperienceBundle,
  nativeBuffSnapshotFromHeroState,
  nativeEquipmentPayloadMatchesRow,
  nativeEquipmentQuickslotPositionMatches,
  nativeEquipmentRowBundleTransitionMatches,
  nativeHeroBuffLifeLinkMobActorIds,
  nativeHeroBuffLifeLinkMobEntityIds,
  nativeLootClaimScopeKey,
  nativeMobKillRewardIds,
  parseAndValidateNativeLifeLinkMobDamageEvidence,
  parseAndValidateNativeLifeLinkMobDeltas,
  parseAndValidateNativeSecondaryMobDeltas,
  parseNativeItemEconomyIndex,
  parseNativeItemStatusBundle,
  parseNativeQuickslotIndex,
  removeDeadNativeMobsFromSnapshot,
  requestPayloadFingerprint,
  requiresNativeMutationSnapshot,
  reserveNativeLootClaim,
  resolveAuthorizedNativeMobDamageTarget,
  resolveNativeTransitionIntent,
  resolveServerMobIdByEntityId,
  validateNativeLifeLinkDeathRewardTransition,
  validateNativeLifeLinkEnvironmentDeathRewardTransition
};
//# sourceMappingURL=index.js.map
