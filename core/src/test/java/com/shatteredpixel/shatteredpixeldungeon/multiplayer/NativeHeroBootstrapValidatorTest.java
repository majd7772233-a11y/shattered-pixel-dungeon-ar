package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.watabou.utils.Bundle;

import org.junit.Assert;
import org.junit.Test;


public class NativeHeroBootstrapValidatorTest {

    @Test
    public void acceptsACompleteBoundedHeroBootstrapWithoutMutatingGameState() {
        Assert.assertTrue(NativeHeroBootstrapValidator.isValid(
                heroState("WARRIOR", 20, 20, 9, "[]", "[]"), "WARRIOR", 64));
    }

    @Test
    public void requiresTheAuthenticatedRosterClassToMatchNativeCombatBundle() {
        String state = heroState("WARRIOR", 20, 20, 9, "[]", "[]");
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(state, "MAGE", 64));
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(state, "CLERIC", 64));
    }

    @Test
    public void acceptsNativeBuffArmorAbilityGlyphAndEnchantmentBundleClasses() {
        String combat = "{\"class\":\"WARRIOR\",\"buffs\":[{\"__className\":\"com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Amok\"}],"
                + "\"armorAbility\":{\"__className\":\"com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.warrior.Endure\"},"
                + "\"nativeComponents\":[{\"__className\":\"com.shatteredpixel.shatteredpixeldungeon.items.armor.glyphs.Brimstone\"},"
                + "{\"__className\":\"com.shatteredpixel.shatteredpixeldungeon.items.weapon.enchantments.Blazing\"}]}";
        Assert.assertTrue(NativeHeroBootstrapValidator.isValid(
                heroStateWithCombat(combat, "[]", "[]", 0), "WARRIOR", 64));
    }

    @Test
    public void rejectsInvalidHealthPositionShieldingAndLevelBounds() {
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroState("WARRIOR", 21, 20, 9, "[]", "[]"), "WARRIOR", 64));
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroState("WARRIOR", 20, 20, 64, "[]", "[]"), "WARRIOR", 64));
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroState("WARRIOR", 20, 20, 9, "[]", "[]", -1, 0), "WARRIOR", 64));
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroState("WARRIOR", 20, 20, 9, "[]", "[]"), "WARRIOR", 0));
    }

    @Test
    public void rejectsMalformedInventoryAndMismatchedEconomyProjection() {
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroState("WARRIOR", 20, 20, 9, "{", "[]"), "WARRIOR", 64));
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroState("WARRIOR", 20, 20, 9, "[]",
                        "[{\"itemId\":\"item-0001\",\"className\":\"com.shatteredpixel.shatteredpixeldungeon.items.keys.IronKey\",\"quantity\":1,\"nativeValue\":0,\"nativeUnitValue\":-1,\"nativeSellable\":false}]"),
                "WARRIOR", 64));
    }

    @Test
    public void rejectsUnapprovedBundlableClassesBeforeAnyRestoreCanRun() {
        String maliciousCombat = "{\"class\":\"WARRIOR\",\"ability\":{\"__className\":\"java.lang.Runtime\"}}";
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroStateWithCombat(maliciousCombat, "[]", "[]", 0), "WARRIOR", 64));

        String maliciousInventory = "{\"backpack\":{\"__className\":\"java.lang.ProcessBuilder\"}}";
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroStateWithInventory(maliciousInventory, "[]", "[]", 0), "WARRIOR", 64));
    }

    @Test
    public void rejectsMalformedBuffAndUnboundedHeroPayloads() {
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                heroStateWithBuff("java.lang.Runtime"), "WARRIOR", 64));
        Assert.assertFalse(NativeHeroBootstrapValidator.isValid(
                repeat('x', 1000001), "WARRIOR", 64));
    }

    private static String heroState(String className, int hp, int ht, int pos,
                                    String inventoryItemsJson, String economyJson) {
        return heroState(className, hp, ht, pos, inventoryItemsJson, economyJson, 0, 0);
    }

    private static String heroState(String className, int hp, int ht, int pos,
                                    String inventoryItemsJson, String economyJson,
                                    int shielding, int buffCount) {
        return heroStateWithInventory("{\"backpack\":{}}", inventoryItemsJson, economyJson,
                buffCount, hp, ht, pos, shielding,
                "{\"class\":\"" + className + "\"}");
    }

    private static String heroStateWithCombat(String combat, String inventoryItemsJson,
                                              String economyJson, int buffCount) {
        return heroStateWithInventory("{\"backpack\":{}}", inventoryItemsJson, economyJson,
                buffCount, 20, 20, 9, 0, combat);
    }

    private static String heroStateWithInventory(String inventoryBundle, String inventoryItemsJson,
                                                 String economyJson, int buffCount) {
        return heroStateWithInventory(inventoryBundle, inventoryItemsJson, economyJson,
                buffCount, 20, 20, 9, 0, "{\"class\":\"WARRIOR\"}");
    }

    private static String heroStateWithInventory(String inventoryBundle, String inventoryItemsJson,
                                                 String economyJson, int buffCount,
                                                 int hp, int ht, int pos, int shielding,
                                                 String combat) {
        Bundle state = new Bundle();
        state.put("combatBundle", combat);
        state.put("inventoryBundle", inventoryBundle);
        state.put("potionStatusBundle", "");
        state.put("scrollStatusBundle", "");
        state.put("nativeInventoryTreeVersion", 1);
        state.put("inventoryItemsJson", inventoryItemsJson);
        state.put("nativeItemEconomyJson", economyJson);
        state.put("hp", hp);
        state.put("ht", ht);
        state.put("pos", pos);
        state.put("shielding", shielding);
        state.put("rooted", false);
        state.put("paralysed", 0);
        state.put("cooldown", 0f);
        state.put("buffCount", buffCount);
        return state.toString();
    }

    @Test
    public void nativeProofNormalizesActorIdentityButPreservesItemAndCombatState() {
        String current = proofState(
                "{\"id\":11,\"time\":4,\"weapon\":{\"itemId\":\"sword-1\",\"quickslotpos\":0,\"level\":2}}",
                "{\"backpack\":{\"itemId\":\"bag-1\"}}",
                "[{\"itemId\":\"sword-1\",\"serializedBundle\":\"{\\\"id\\\":11,\\\"quickslotpos\\\":0,\\\"level\\\":2}\"}]",
                "[{\"itemId\":\"sword-1\",\"quantity\":1}]",
                "{\"id\":5,\"time\":3,\"turns\":2}", "potion-known-A");
        String supplied = proofState(
                "{\"id\":99,\"time\":90,\"weapon\":{\"itemId\":\"sword-1\",\"quickslotpos\":3,\"level\":2}}",
                "{\"backpack\":{\"itemId\":\"bag-1\"}}",
                "[{\"itemId\":\"sword-1\",\"serializedBundle\":\"{\\\"id\\\":11,\\\"quickslotpos\\\":3,\\\"level\\\":2}\"}]",
                "[{\"itemId\":\"sword-1\",\"quantity\":1}]",
                "{\"id\":55,\"time\":30,\"turns\":2}", "potion-known-B");
        current = current.replace("\"buffCount\":1", "\"buffCount\":1,\"quickslotsJson\":\"[]\"");
        supplied = supplied.replace("\"buffCount\":1", "\"buffCount\":1,\"quickslotsJson\":\"[{}]\"");

        Assert.assertTrue("Remote proofs ignore process-local potion/scroll and QuickSlot projections",
                SPDNativeRoomAuthorityPort.sameNativeHeroProofProjection(current, supplied, false));
        Assert.assertFalse("Local proofs retain process-local status and QuickSlot equality",
                SPDNativeRoomAuthorityPort.sameNativeHeroProofProjection(current, supplied, true));
        String localEquivalent = supplied
                .replace("potion-known-B", "potion-known-A")
                .replace("\"quickslotsJson\":\"[{}]\"", "\"quickslotsJson\":\"[]\"");
        Assert.assertTrue("An unchanged local projection remains an exact proof",
                SPDNativeRoomAuthorityPort.sameNativeHeroProofProjection(current, localEquivalent, true));

        String changedItem = proofState(
                "{\"id\":99,\"time\":90,\"weapon\":{\"itemId\":\"sword-2\",\"quickslotpos\":3,\"level\":2}}",
                "{\"backpack\":{\"itemId\":\"bag-1\"}}",
                "[{\"itemId\":\"sword-2\",\"serializedBundle\":\"{\\\"id\\\":11,\\\"quickslotpos\\\":3,\\\"level\\\":2}\"}]",
                "[{\"itemId\":\"sword-2\",\"quantity\":1}]",
                "{\"id\":55,\"time\":30,\"turns\":2}", "potion-known-A");
        Assert.assertFalse(SPDNativeRoomAuthorityPort.sameNativeHeroProofProjection(current, changedItem, false));
    }

    private static String proofState(String combat, String inventory, String itemIndex,
                                     String economy, String buff, String potionStatus) {
        Bundle state = new Bundle();
        state.put("combatBundle", combat);
        state.put("inventoryBundle", inventory);
        state.put("potionStatusBundle", potionStatus);
        state.put("scrollStatusBundle", "scroll-known");
        state.put("nativeInventoryTreeVersion", 1);
        state.put("inventoryItemsJson", itemIndex);
        state.put("nativeItemEconomyJson", economy);
        state.put("hp", 20);
        state.put("ht", 20);
        state.put("pos", 9);
        state.put("shielding", 0);
        state.put("rooted", false);
        state.put("paralysed", 0);
        state.put("cooldown", 0f);
        state.put("ankhCount", 0);
        state.put("blessedAnkhCount", 0);
        state.put("buffCount", 1);
        state.put("buff_0", buff);
        state.put("buffCooldown_0", 0f);
        return state.toString();
    }

    private static String heroStateWithBuff(String className) {
        Bundle state = new Bundle();
        state.put("combatBundle", "{\"class\":\"WARRIOR\"}");
        state.put("inventoryBundle", "{\"backpack\":{}}");
        state.put("potionStatusBundle", "");
        state.put("scrollStatusBundle", "");
        state.put("nativeInventoryTreeVersion", 1);
        state.put("inventoryItemsJson", "[]");
        state.put("nativeItemEconomyJson", "[]");
        state.put("hp", 20);
        state.put("ht", 20);
        state.put("pos", 9);
        state.put("shielding", 0);
        state.put("rooted", false);
        state.put("paralysed", 0);
        state.put("cooldown", 0f);
        state.put("buffCount", 1);
        state.put("buff_0", "{\"buff\":{\"__className\":\"" + className + "\"}}");
        state.put("buffCooldown_0", 0f);
        return state.toString();
    }

    private static String repeat(char c, int count) {
        StringBuilder value = new StringBuilder(count);
        for (int i = 0; i < count; i++) value.append(c);
        return value.toString();
    }
}
