package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.shatteredpixel.shatteredpixeldungeon.Dungeon;
import com.shatteredpixel.shatteredpixeldungeon.actors.Char;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.Hero;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.NPC;
import com.shatteredpixel.shatteredpixeldungeon.actors.mobs.npcs.Shopkeeper;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.HeroAction;
import com.shatteredpixel.shatteredpixeldungeon.levels.features.LevelTransition;

import java.util.Optional;

public class MultiplayerActionDispatcher {

    /** Only the Shopkeeper has a complete inventory/economy action protocol in this phase. */
    public static boolean supportsMultiplayerNpcInteraction(Class<?> npcClass) {
        return npcClass != null && Shopkeeper.class.isAssignableFrom(npcClass);
    }

    /** Ring pickup can identify a run-global Ring status that is not carried in Hero snapshots. */
    public static boolean supportsNativePickupKnowledge(String itemClass, int thievesIntuitionPoints) {
        return itemClass == null || !itemClass.startsWith(
                "com.shatteredpixel.shatteredpixeldungeon.items.rings.") || thievesIntuitionPoints != 2;
    }

    /** A LostBackpack restores equipment, HP and buffs; that compound pickup is not a plain inventory add. */
    public static boolean supportsNativeLostBackpackPickup(Class<?> itemClass) {
        return itemClass != null
                && !com.shatteredpixel.shatteredpixeldungeon.items.LostBackpack.class.isAssignableFrom(itemClass);
    }

    /** Merging a TippedDart creates a second regular Dart, potentially in a deferred floor Actor. */
    public static boolean supportsNativeTippedDartPickup(boolean hasSimilarStack) {
        return !hasSimilarStack;
    }

    public static boolean onHeroPerformAction(HeroAction action) {
        Hero hero = Dungeon.hero;
        return onHeroPerformAction(action, hero == null ? 0f : hero.cooldown(),
                hero == null ? "" : SPDLevelSnapshot.currentHeroStateJson(hero));
    }

    static boolean shouldRejectUncommittedLocalLanAction(boolean localLanSession) {
        return localLanSession;
    }

    /** Called before native act(): delayed world changes are queued until SPD has actually resolved them. */
    public static boolean onHeroPerformAction(HeroAction action, float cooldownBefore, String heroStateBefore) {
        MultiplayerManager manager = MultiplayerManager.getInstance();
        Hero hero = Dungeon.hero;
        if (!manager.isMultiplayerActive() || action == null || hero == null || Dungeon.level == null) return true;
        if (manager.isLocalLanSession()) {
            if (manager.isLocalLanHost()) {
                // The Host uses trusted local admission and never emits a wire MOVE request.
                if (manager.consumeLocalLanNativeHostMoveCompletion(hero, action)) return true;
                if (action instanceof HeroAction.Move
                        && manager.submitLocalLanNativeHostMoveStep(hero, (HeroAction.Move) action)) {
                    return false;
                }
                hero.rejectUnsupportedMultiplayerWorldAction();
                return false;
            }

            // A guest Move remains at the pre-act boundary. The authority commits one adjacent
            // Native step, and the original HeroAction continues only after its full snapshot.
            if (manager.consumeLocalLanNativeMoveCompletion(hero, action)) return true;
            if (action instanceof HeroAction.Move
                    && manager.submitLocalLanNativeMoveStep(hero, (HeroAction.Move) action)) {
                return false;
            }
            hero.rejectUnsupportedMultiplayerWorldAction();
            return false;
        }

        Optional<NetworkActionType> mappedAction = NetworkActionBridge.mapHeroActionToNetworkAction(action);
        if (!mappedAction.isPresent()) {
            // An unmapped native action must not be advertised as a real WAIT operation.
            hero.rejectUnsupportedMultiplayerWorldAction();
            return false;
        }
        NetworkActionType actionType = mappedAction.get();
        int currentPos = hero.pos;
        int currentDepth = Dungeon.depth;
        int targetPos = action.dst;

        if (action instanceof HeroAction.Attack) return true;
        if (action instanceof HeroAction.Move) return true;
        // The purchase is committed only when WndTradeItem has resolved its native price,
        // inventory merge/full-bag outcome, and stable item IDs.
        if (action instanceof HeroAction.Buy) return true;
        // Opening the alchemy UI is not a world mutation. AlchemyScene publishes only the resolved recipe.
        if (action instanceof HeroAction.Alchemy) return true;

        if (action instanceof HeroAction.LvlTransition) {
            if (currentPos != targetPos) return true; // native SPD still walks to the stair and reports that step.
            LevelTransition transition = Dungeon.level.getTransition(currentPos);
            if (Dungeon.branch != 0 || Dungeon.level.locked || transition == null || !transition.inside(currentPos)
                    || transition.destBranch != 0
                    || !(transition.type == LevelTransition.Type.REGULAR_EXIT
                        || transition.type == LevelTransition.Type.REGULAR_ENTRANCE)
                    || !(transition.destType == LevelTransition.Type.REGULAR_ENTRANCE
                        || transition.destType == LevelTransition.Type.REGULAR_EXIT)) {
                hero.rejectUnsupportedMultiplayerWorldAction();
                return false;
            }
            String details = "{\"from\":" + currentPos + ",\"to\":" + currentPos
                    + ",\"stairsPos\":" + currentPos + ",\"depth\":" + currentDepth
                    + ",\"branch\":" + Dungeon.branch + "}";
            manager.markFloorTransitionPending();
            manager.sendAction(NetworkActionType.LVL_TRANSITION, details, heroStateBefore);
            return true;
        }

        if (action instanceof HeroAction.Unlock || action instanceof HeroAction.Mine
                || action instanceof HeroAction.Interact || action instanceof HeroAction.OpenChest) {
            if (Dungeon.branch != 0) {
                hero.rejectUnsupportedMultiplayerWorldAction();
                return false;
            }
            if (action instanceof HeroAction.Interact) {
                Char interactionTarget = ((HeroAction.Interact) action).ch;
                targetPos = interactionTarget == null ? -1 : interactionTarget.pos;
                if (interactionTarget instanceof NPC
                        && !supportsMultiplayerNpcInteraction(interactionTarget.getClass())) {
                    // These NPC callbacks can grant/transform inventory via quest windows; the
                    // generic INTERACT validator intentionally forbids those inventory deltas.
                    hero.rejectUnsupportedMultiplayerWorldAction();
                    return false;
                }
            }
            if (targetPos < 0 || Dungeon.level.distance(currentPos, targetPos) > 1) return true;
            if (action instanceof HeroAction.OpenChest) {
                com.shatteredpixel.shatteredpixeldungeon.items.Heap chest = Dungeon.level.heaps.get(targetPos);
                if (chest == null || !(chest.type == com.shatteredpixel.shatteredpixeldungeon.items.Heap.Type.CHEST
                        || chest.type == com.shatteredpixel.shatteredpixeldungeon.items.Heap.Type.LOCKED_CHEST
                        || chest.type == com.shatteredpixel.shatteredpixeldungeon.items.Heap.Type.CRYSTAL_CHEST)) {
                    hero.rejectUnsupportedMultiplayerWorldAction();
                    return false;
                }
                com.badlogic.gdx.utils.Json json = new com.badlogic.gdx.utils.Json();
                String chestDetails = "{\"heapId\":" + json.toJson(chest.multiplayerHeapId())
                        + ",\"heapType\":" + json.toJson(chest.type.name()) + "}";
                hero.queueNativeWorldMutation(actionType.name(), currentPos, targetPos, cooldownBefore, heroStateBefore, chestDetails);
            } else if (action instanceof HeroAction.Mine) {
                int sourceTerrain = Dungeon.level.map[targetPos];
                if (sourceTerrain != com.shatteredpixel.shatteredpixeldungeon.levels.Terrain.WALL
                        && sourceTerrain != com.shatteredpixel.shatteredpixeldungeon.levels.Terrain.WALL_DECO
                        && sourceTerrain != com.shatteredpixel.shatteredpixeldungeon.levels.Terrain.MINE_CRYSTAL
                        && sourceTerrain != com.shatteredpixel.shatteredpixeldungeon.levels.Terrain.MINE_BOULDER) {
                    hero.rejectUnsupportedMultiplayerWorldAction();
                    return false;
                }
                hero.queueNativeWorldMutation(actionType.name(), currentPos, targetPos, cooldownBefore,
                        heroStateBefore, "{\"sourceTerrain\":" + sourceTerrain + "}");
            } else {
                hero.queueNativeWorldMutation(actionType.name(), currentPos, targetPos, cooldownBefore, heroStateBefore);
            }
            return true;
        }

        String details;
        if (action instanceof HeroAction.PickUp) {
            // A pickup can first walk; only queue a transaction while standing on the exact heap.
            if (currentPos != targetPos) return true;
            if (Dungeon.branch != 0 || Dungeon.level.locked) {
                hero.rejectUnsupportedMultiplayerWorldAction();
                return false;
            }
            com.shatteredpixel.shatteredpixeldungeon.items.Heap heap = Dungeon.level.heaps.get(targetPos);
            com.shatteredpixel.shatteredpixeldungeon.items.Item item = heap == null ? null : heap.peek();
            if (item == null) return true;
            if (!supportsNativePickupKnowledge(item.getClass().getName(),
                    hero.pointsInTalent(com.shatteredpixel.shatteredpixeldungeon.actors.hero.Talent.THIEFS_INTUITION))) {
                hero.rejectUnsupportedMultiplayerWorldAction();
                return false;
            }
            if (!supportsNativeLostBackpackPickup(item.getClass())) {
                hero.rejectUnsupportedMultiplayerWorldAction();
                return false;
            }
            if (item instanceof com.shatteredpixel.shatteredpixeldungeon.items.weapon.missiles.darts.TippedDart) {
                boolean hasSimilarStack = false;
                for (com.shatteredpixel.shatteredpixeldungeon.items.Item existing : hero.belongings.backpack.items) {
                    if (item.isSimilar(existing)) {
                        hasSimilarStack = true;
                        break;
                    }
                }
                if (!supportsNativeTippedDartPickup(hasSimilarStack)) {
                    hero.rejectUnsupportedMultiplayerWorldAction();
                    return false;
                }
            }
            // Native SPD may automatically store a picked-up item inside a special Bag, or move
            // existing backpack items into a new Bag. Reject these compound mutations pre-effect.
            if (item instanceof com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag) {
                com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag bag =
                        (com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag)item;
                boolean transfersExistingItems = !bag.items.isEmpty();
                if (!transfersExistingItems) {
                    for (com.shatteredpixel.shatteredpixeldungeon.items.Item existing : hero.belongings.backpack.items) {
                        if (existing != item && bag.canHold(existing)) {
                            transfersExistingItems = true;
                            break;
                        }
                    }
                }
                if (transfersExistingItems) {
                    hero.rejectUnsupportedMultiplayerWorldAction();
                    return false;
                }
            } else {
                for (com.shatteredpixel.shatteredpixeldungeon.items.Item existing : hero.belongings.backpack.items) {
                    if (existing instanceof com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag
                            && ((com.shatteredpixel.shatteredpixeldungeon.items.bags.Bag)existing).canHold(item)) {
                        hero.rejectUnsupportedMultiplayerWorldAction();
                        return false;
                    }
                }
            }
            com.badlogic.gdx.utils.Json json = new com.badlogic.gdx.utils.Json();
            String transactionDetails = "{\"heapId\":" + json.toJson(heap.multiplayerHeapId())
                    + ",\"itemId\":" + json.toJson(item.multiplayerItemId())
                    + ",\"itemClass\":" + json.toJson(item.getClass().getName())
                    + ",\"itemBundle\":" + json.toJson(com.shatteredpixel.shatteredpixeldungeon.multiplayer.SPDLevelSnapshot.currentItemBundle(item))
                    + ",\"expectedQuantity\":" + item.quantity()
                    + ",\"stackable\":" + item.stackable + "}";
            details = "{\"from\":" + currentPos + ",\"to\":" + targetPos
                    + ",\"targetPos\":" + targetPos + ",\"itemPos\":" + targetPos
                    + ",\"depth\":" + currentDepth + ",\"heapId\":" + json.toJson(heap.multiplayerHeapId())
                    + ",\"itemId\":" + json.toJson(item.multiplayerItemId())
                    + ",\"itemClass\":" + json.toJson(item.getClass().getName())
                    + ",\"expectedQuantity\":" + item.quantity()
                    + ",\"stackable\":" + item.stackable + "}";
            hero.queueNativeWorldMutation("PICKUP", currentPos, targetPos, cooldownBefore, heroStateBefore, transactionDetails);
            return true;
        } else {
            details = "{\"from\":" + currentPos + ",\"to\":" + targetPos
                    + ",\"targetPos\":" + targetPos + ",\"depth\":" + currentDepth + "}";
        }
        manager.sendAction(actionType, details, heroStateBefore);
        return true;
    }

    /** Submits SPD's native Chasm fall path without pretending the Hero walked into the pit cell. */
    public static boolean onNativePitFall(int pitPos) {
        Hero hero = Dungeon.hero;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isMultiplayerActive() || hero == null || Dungeon.level == null || Dungeon.branch != 0
                || Dungeon.level.locked || pitPos < 0 || pitPos >= Dungeon.level.length()
                || !Dungeon.level.adjacent(hero.pos, pitPos)
                || !Dungeon.level.pit[pitPos] || Dungeon.level.solid[pitPos]) return false;

        int sourcePos = hero.pos;
        String details = "{\"transitionKind\":\"FALL\",\"from\":" + sourcePos
                + ",\"to\":" + sourcePos + ",\"stairsPos\":" + sourcePos
                + ",\"pitPos\":" + pitPos + ",\"depth\":" + Dungeon.depth
                + ",\"branch\":" + Dungeon.branch + "}";
        manager.markFloorTransitionPending();
        String requestId = manager.sendAction(NetworkActionType.LVL_TRANSITION, details,
                SPDLevelSnapshot.currentHeroStateJson(hero));
        if (requestId == null) {
            manager.markFloorTransitionComplete();
            return false;
        }
        return true;
    }

    /** Reports one cell actually entered by SPD, including its native environment effects. */
    public static void onNativeMovementStep(int from, int to, float nativeActionCost, String heroStateBefore) {
        Hero hero = Dungeon.hero;
        MultiplayerManager manager = MultiplayerManager.getInstance();
        if (!manager.isMultiplayerActive() || hero == null || Dungeon.level == null || Dungeon.branch != 0
                || heroStateBefore == null || from < 0 || to < 0 || from >= Dungeon.level.length()
                || to >= Dungeon.level.length() || from == to) return;
        float cost = Math.max(0f, Math.min(10f, nativeActionCost));
        String details = "{\"from\":" + from + ",\"to\":" + to + ",\"depth\":" + Dungeon.depth
                + ",\"branch\":" + Dungeon.branch + ",\"engineActionCost\":" + cost + "}";
        String requestId = manager.sendAction(NetworkActionType.MOVE, details, heroStateBefore);
        if (requestId != null) manager.publishNativeWorldMutation(requestId, "MOVE", from, to);
    }
}
