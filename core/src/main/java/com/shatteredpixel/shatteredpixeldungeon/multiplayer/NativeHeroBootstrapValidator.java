package com.shatteredpixel.shatteredpixeldungeon.multiplayer;

import com.badlogic.gdx.utils.JsonReader;
import com.badlogic.gdx.utils.JsonValue;
import com.shatteredpixel.shatteredpixeldungeon.actors.buffs.Buff;
import com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.ArmorAbility;
import com.shatteredpixel.shatteredpixeldungeon.items.Item;
import com.watabou.utils.Bundlable;

import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Read-only preflight for a guest Hero state before a RemoteHero is materialized or restored.
 *
 * Bundle class tags are inspected as JSON only. This deliberately does not deserialize any
 * Bundlable or mutate Dungeon/Actor state; restoration is a separate render-thread operation
 * after the authority has accepted this exact state.
 */
final class NativeHeroBootstrapValidator {

    private static final int MAX_HERO_STATE_LENGTH = 1000000;
    private static final int MAX_BUNDLE_LENGTH = 200000;
    private static final int MAX_INVENTORY_ITEMS = 512;
    private static final int MAX_BUFFS = 256;
    private static final String ITEM_PREFIX =
            "com.shatteredpixel.shatteredpixeldungeon.items.";
    private static final String BUFF_PREFIX =
            "com.shatteredpixel.shatteredpixeldungeon.actors.buffs.";
    private static final String ARMOR_ABILITY_PREFIX =
            "com.shatteredpixel.shatteredpixeldungeon.actors.hero.abilities.";

    private NativeHeroBootstrapValidator() {}

    static boolean isValid(String encodedState, String expectedClass, int levelLength) {
        if (encodedState == null || encodedState.isEmpty()
                || encodedState.length() > MAX_HERO_STATE_LENGTH
                || !RoomAuthorityProtocol.isSupportedHeroClassName(expectedClass)
                || levelLength < 1) return false;

        try {
            JsonValue state = parseObject(encodedState, MAX_HERO_STATE_LENGTH);
            if (state == null) return false;

            String combatText = string(state.get("combatBundle"));
            String inventoryText = string(state.get("inventoryBundle"));
            String potionText = string(state.get("potionStatusBundle"));
            String scrollText = string(state.get("scrollStatusBundle"));
            if (!isBoundedBundle(combatText, false)
                    || !isBoundedBundle(inventoryText, false)
                    || !isBoundedBundle(potionText, true)
                    || !isBoundedBundle(scrollText, true)) return false;

            JsonValue combat = parseObject(combatText, MAX_BUNDLE_LENGTH);
            JsonValue inventory = parseObject(inventoryText, MAX_BUNDLE_LENGTH);
            if (combat == null || inventory == null
                    || !expectedClass.equals(string(combat.get("class")))) return false;

            JsonValue heroState = parseObjectFromBundleValue(state);
            if (heroState == null) return false;

            int hp = integer(state.get("hp"), -1);
            int ht = integer(state.get("ht"), -1);
            int position = integer(state.get("pos"), -1);
            int shielding = integer(state.get("shielding"), -1);
            if (hp < 1 || ht < hp || ht > 1000000
                    || position < 0 || position >= levelLength
                    || shielding < 0 || shielding > 1000000
                    || !isBoolean(state.get("rooted"))
                    || integer(state.get("paralysed"), -1) < 0
                    || integer(state.get("paralysed"), -1) > 1000000
                    || !finiteRange(state.get("cooldown"), 0d, 100000d)) return false;

            int buffCount = integer(state.get("buffCount"), -1);
            if (buffCount < 0 || buffCount > MAX_BUFFS) return false;
            for (int i = 0; i < buffCount; i++) {
                String encodedBuff = string(state.get("buff_" + i));
                JsonValue buffBundle = parseObject(encodedBuff, MAX_BUNDLE_LENGTH);
                JsonValue buff = buffBundle == null ? null : buffBundle.get("buff");
                if (buff == null || !buff.isObject()
                        || !hasAllowedClassTree(buff, Buff.class)
                        || !finiteRange(state.get("buffCooldown_" + i), 0d, 100000d)) return false;
            }

            JsonValue inventoryIndex = parseArrayString(state.get("inventoryItemsJson"),
                    MAX_BUNDLE_LENGTH, MAX_INVENTORY_ITEMS);
            JsonValue economyIndex = parseArrayString(state.get("nativeItemEconomyJson"),
                    MAX_BUNDLE_LENGTH, MAX_INVENTORY_ITEMS);
            if (!integerEquals(state.get("nativeInventoryTreeVersion"), 1)
                    || inventoryIndex == null || economyIndex == null) return false;

            Map<String, ItemRecord> indexedItems = parseInventoryIndex(inventoryIndex);
            Map<String, ItemRecord> combatItems = new HashMap<>();
            Map<String, ItemRecord> belongingsItems = new HashMap<>();
            if (indexedItems == null
                    || !collectItems(combat, true, combatItems)
                    || !collectItems(inventory, false, belongingsItems)
                    || !indexedItems.equals(combatItems)
                    || !indexedItems.equals(belongingsItems)
                    || !validateEconomyIndex(economyIndex, indexedItems)) return false;

            return validContainers(inventoryIndex, indexedItems);
        } catch (RuntimeException malformed) {
            return false;
        }
    }

    private static JsonValue parseObjectFromBundleValue(JsonValue state) {
        // Older optional local-only bundles are not used when restoring a RemoteHero.
        for (String key : new String[]{"runProgressBundle", "notesBundle", "questStateBundle"}) {
            JsonValue value = state.get(key);
            if (value != null && (!value.isString() || value.asString().length() > MAX_BUNDLE_LENGTH)) {
                return null;
            }
        }
        return state;
    }

    private static boolean isBoundedBundle(String value, boolean allowEmpty) {
        if (value == null || value.length() > MAX_BUNDLE_LENGTH || (!allowEmpty && value.isEmpty())) {
            return false;
        }
        if (value.isEmpty()) return allowEmpty;
        JsonValue parsed = parseObject(value, MAX_BUNDLE_LENGTH);
        if (parsed == null) return false;
        if (allowEmpty) return true;
        return true;
    }

    private static JsonValue parseObject(String json, int maximumLength) {
        if (json == null || json.isEmpty() || json.length() > maximumLength) return null;
        JsonValue parsed = new JsonReader().parse(json);
        return parsed != null && parsed.isObject() ? parsed : null;
    }

    private static JsonValue parseArrayString(JsonValue value, int maximumLength, int maximumEntries) {
        if (value == null || !value.isString()) return null;
        String encoded = value.asString();
        if (encoded.length() > maximumLength) return null;
        JsonValue parsed = new JsonReader().parse(encoded);
        return parsed != null && parsed.isArray() && parsed.size <= maximumEntries ? parsed : null;
    }

    private static Map<String, ItemRecord> parseInventoryIndex(JsonValue entries) {
        Map<String, ItemRecord> result = new HashMap<>();
        for (JsonValue entry = entries.child; entry != null; entry = entry.next) {
            if (!entry.isObject()) return null;
            String id = string(entry.get("itemId"));
            String className = string(entry.get("className"));
            String containerId = string(entry.get("containerId"));
            String serializedBundle = string(entry.get("serializedBundle"));
            int quantity = integer(entry.get("quantity"), -1);
            int level = integer(entry.get("level"), Integer.MIN_VALUE);
            if (!Item.isValidMultiplayerItemId(id)
                    || className == null || className.length() > 256 || !className.startsWith(ITEM_PREFIX)
                    || containerId == null || containerId.isEmpty() || containerId.length() > 80
                    || !isBoolean(entry.get("cursed")) || !isBoolean(entry.get("cursedKnown"))
                    || !isBoolean(entry.get("stackable")) || !isBoolean(entry.get("equipped"))
                    || quantity < 1 || quantity > 100000 || level < -100 || level > 10000
                    || serializedBundle == null || serializedBundle.isEmpty()
                    || serializedBundle.length() > MAX_BUNDLE_LENGTH) return null;

            JsonValue itemBundle = parseObject(serializedBundle, MAX_BUNDLE_LENGTH);
            JsonValue item = itemBundle == null ? null : itemBundle.get("item");
            if (item == null || !item.isObject()
                    || !className.equals(string(item.get("__className")))
                    || !id.equals(string(item.get("multiplayer_item_id")))
                    || quantity != integer(item.get("quantity"), -1)
                    || level != integer(item.get("level"), Integer.MIN_VALUE)
                    || !sameBoolean(entry.get("cursed"), item.get("cursed"))
                    || !sameBoolean(entry.get("cursedKnown"), item.get("cursedKnown"))
                    || !hasAllowedClassTree(item, Item.class)) return null;

            ItemRecord record = new ItemRecord(className, quantity, level,
                    entry.get("cursed").asBoolean(), entry.get("cursedKnown").asBoolean());
            if (result.put(id, record) != null) return null;
        }
        return result;
    }

    private static boolean collectItems(JsonValue root, boolean allowHeroComponents,
                                        Map<String, ItemRecord> result) {
        if (root == null) return false;
        if (root.isArray()) {
            for (JsonValue child = root.child; child != null; child = child.next) {
                if (!collectItems(child, allowHeroComponents, result)) return false;
            }
            return true;
        }
        if (!root.isObject()) return true;

        JsonValue classValue = root.get("__className");
        if (classValue != null) {
            if (!classValue.isString()) return false;
            String className = classValue.asString();
            Class<?> decodedType = resolveBundlableClass(className);
            if (decodedType == null) return false;

            if (Item.class.isAssignableFrom(decodedType) && !isKnownItemComponent(className)) {
                String id = string(root.get("multiplayer_item_id"));
                int quantity = integer(root.get("quantity"), -1);
                int level = integer(root.get("level"), Integer.MIN_VALUE);
                if (!Item.isValidMultiplayerItemId(id)
                        || quantity < 1 || quantity > 100000
                        || level < -100 || level > 10000
                        || !isBoolean(root.get("cursed"))
                        || !isBoolean(root.get("cursedKnown"))) return false;
                ItemRecord record = new ItemRecord(className, quantity, level,
                        root.get("cursed").asBoolean(), root.get("cursedKnown").asBoolean());
                if (result.put(id, record) != null) return false;
            } else if (isKnownItemComponent(className)) {
                // Glyphs and enchantments are real SPD Bundlables, not inventory Items.
            } else if (Buff.class.isAssignableFrom(decodedType)
                    || ArmorAbility.class.isAssignableFrom(decodedType)) {
                if (!allowHeroComponents) return false;
            }
        }

        for (JsonValue child = root.child; child != null; child = child.next) {
            if (!collectItems(child, allowHeroComponents, result)) return false;
        }
        return true;
    }

    private static boolean isKnownItemComponent(String className) {
        return className.startsWith(ITEM_PREFIX + "armor.glyphs.")
                || className.startsWith(ITEM_PREFIX + "weapon.enchantments.");
    }

    private static boolean hasAllowedClassTree(JsonValue root, Class<?> expectedRootType) {
        return hasAllowedClassTree(root, expectedRootType, true);
    }

    private static boolean hasAllowedClassTree(JsonValue root, Class<?> expectedRootType,
                                               boolean isRoot) {
        if (root == null || expectedRootType == null) return false;
        if (root.isArray()) {
            for (JsonValue child = root.child; child != null; child = child.next) {
                if (!hasAllowedClassTree(child, expectedRootType, isRoot)) return false;
            }
        } else if (root.isObject()) {
            JsonValue classValue = root.get("__className");
            if (classValue != null) {
                if (!classValue.isString()) return false;
                Class<?> decodedType = resolveBundlableClass(classValue.asString());
                if (decodedType == null || (isRoot && !expectedRootType.isAssignableFrom(decodedType))) {
                    return false;
                }
            } else if (isRoot) {
                return false;
            }
            for (JsonValue child = root.child; child != null; child = child.next) {
                if (!hasAllowedClassTree(child, expectedRootType, false)) return false;
            }
        }
        return true;
    }

    /**
     * Bundle.read() reflectively instantiates every __className as a Bundlable. Check actual
     * assignability without initializing classes or invoking restoreFromBundle before accepting
     * an untrusted guest state. Restrict names to the game's own namespaces.
     */
    private static Class<?> resolveBundlableClass(String className) {
        if (className == null || className.isEmpty() || className.length() > 256
                || !(className.startsWith("com.shatteredpixel.shatteredpixeldungeon.")
                    || className.startsWith("com.watabou."))) return null;
        try {
            Class<?> type = Class.forName(className, false,
                    NativeHeroBootstrapValidator.class.getClassLoader());
            if (!Bundlable.class.isAssignableFrom(type)
                    || type.isInterface() || Modifier.isAbstract(type.getModifiers())) return null;
            return type;
        } catch (ClassNotFoundException | LinkageError | SecurityException unavailable) {
            return null;
        }
    }

    private static boolean validateEconomyIndex(JsonValue entries, Map<String, ItemRecord> items) {
        Map<String, String> observed = new HashMap<>();
        for (JsonValue entry = entries.child; entry != null; entry = entry.next) {
            if (!entry.isObject()) return false;
            String id = string(entry.get("itemId"));
            String className = string(entry.get("className"));
            int quantity = integer(entry.get("quantity"), -1);
            int nativeValue = integer(entry.get("nativeValue"), -1);
            int nativeUnitValue = integer(entry.get("nativeUnitValue"), -2);
            if (!Item.isValidMultiplayerItemId(id) || className == null
                    || quantity < 1 || quantity > 100000
                    || nativeValue < -10000000 || nativeValue > 10000000
                    || nativeUnitValue < -10000000 || nativeUnitValue > 10000000
                    || !isBoolean(entry.get("nativeSellable"))
                    || observed.put(id, className + ":" + quantity) != null) return false;
        }
        if (observed.size() != items.size()) return false;
        for (Map.Entry<String, ItemRecord> item : items.entrySet()) {
            if (!(item.getValue().className + ":" + item.getValue().quantity)
                    .equals(observed.get(item.getKey()))) return false;
        }
        return true;
    }

    private static boolean validContainers(JsonValue entries, Map<String, ItemRecord> items) {
        Set<String> rootContainers = new HashSet<>();
        rootContainers.add("WEAPON");
        rootContainers.add("ARMOR");
        rootContainers.add("ARTIFACT");
        rootContainers.add("MISC");
        rootContainers.add("RING");
        rootContainers.add("SECOND_WEP");
        rootContainers.add("BACKPACK");
        for (JsonValue entry = entries.child; entry != null; entry = entry.next) {
            String containerId = string(entry.get("containerId"));
            if (rootContainers.contains(containerId)) continue;
            ItemRecord parent = items.get(containerId);
            if (parent == null || !parent.className.contains(".items.bags.")) return false;
        }
        return true;
    }

    private static boolean finiteRange(JsonValue value, double minimum, double maximum) {
        if (value == null || !value.isNumber()) return false;
        double number = value.asDouble();
        return Double.isFinite(number) && number >= minimum && number <= maximum;
    }

    private static int integer(JsonValue value, int fallback) {
        if (value == null || !value.isNumber()) return fallback;
        double number = value.asDouble();
        return Double.isFinite(number) && number == Math.rint(number)
                && number >= Integer.MIN_VALUE && number <= Integer.MAX_VALUE
                ? (int) number : fallback;
    }

    private static boolean integerEquals(JsonValue value, int expected) {
        return integer(value, Integer.MIN_VALUE) == expected;
    }

    private static boolean isBoolean(JsonValue value) {
        return value != null && value.isBoolean();
    }

    private static boolean sameBoolean(JsonValue left, JsonValue right) {
        return isBoolean(left) && isBoolean(right) && left.asBoolean() == right.asBoolean();
    }

    private static String string(JsonValue value) {
        return value != null && value.isString() ? value.asString() : null;
    }

    private static final class ItemRecord {
        final String className;
        final int quantity;
        final int level;
        final boolean cursed;
        final boolean cursedKnown;

        ItemRecord(String className, int quantity, int level, boolean cursed, boolean cursedKnown) {
            this.className = className;
            this.quantity = quantity;
            this.level = level;
            this.cursed = cursed;
            this.cursedKnown = cursedKnown;
        }

        @Override public boolean equals(Object other) {
            if (!(other instanceof ItemRecord)) return false;
            ItemRecord record = (ItemRecord) other;
            return className.equals(record.className) && quantity == record.quantity
                    && level == record.level && cursed == record.cursed
                    && cursedKnown == record.cursedKnown;
        }

        @Override public int hashCode() {
            int result = className.hashCode();
            result = 31 * result + quantity;
            result = 31 * result + level;
            result = 31 * result + (cursed ? 1 : 0);
            result = 31 * result + (cursedKnown ? 1 : 0);
            return result;
        }
    }
}
