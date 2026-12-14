package net.dvmn2.resourcemanager.client.state;

import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

/**
 * Results of the last resource pack scan: one list per creative inventory tab, an index of the equipment
 * previews by asset id and the custom groups.
 * <p>
 * All lists are rebuilt on every client resource reload (see {@link #clear()}). The data comes from the
 * player's own resource packs, not from a server, so it is intentionally not cleared on disconnect: it is
 * built only by a resource reload, and clearing it would leave the tabs empty in the next world.
 * <p>
 * Threading: the client thread only. The scanner fills the lists there and the creative tabs read them there.
 */
public final class ScannedItemsState {

    private static final Map<Category, List<ItemStack>> ENTRIES = new EnumMap<>(Category.class);

    /** Keys of entries already added during the current scan; prevents duplicates. */
    private static final Map<Category, Set<String>> SEEN = new EnumMap<>(Category.class);

    /** Equipment previews by the id of their asset; lets a group find the items it lists. */
    private static final Map<Identifier, List<ItemStack>> EQUIPMENT_BY_ASSET = new HashMap<>();

    /** Custom groups, sorted by id. */
    private static final List<ScannedGroup> GROUPS = new ArrayList<>();

    /** Creative inventory tabs of the mod, in display order. */
    public enum Category {
        ITEM_MODEL("item_model"),
        CUSTOM_MODEL_DATA("custom_model_data"),
        CUSTOM_NAME("custom_name"),
        EQUIPPABLE("equippable");

        private final String id;

        Category(String id) {
            this.id = id;
        }

        /** Lowercase id used in tab ids and translation keys. */
        public String getId() {
            return id;
        }
    }

    static {
        for (Category category : Category.values()) {
            ENTRIES.put(category, new ArrayList<>());
            SEEN.put(category, new HashSet<>());
        }
    }

    private ScannedItemsState() {
    }

    /**
     * Clears every list, index and duplicate key. Called before a new scan.
     */
    public static void clear() {
        ENTRIES.values().forEach(List::clear);
        SEEN.values().forEach(Set::clear);
        EQUIPMENT_BY_ASSET.clear();
        GROUPS.clear();
    }

    /**
     * Returns a read-only view of the entries of a tab.
     */
    public static List<ItemStack> entries(Category category) {
        return Collections.unmodifiableList(ENTRIES.get(category));
    }

    /**
     * Appends an entry to a tab.
     */
    public static void add(Category category, ItemStack stack) {
        ENTRIES.get(category).add(stack);
    }

    /**
     * Appends an equipment preview to the {@code equippable} tab and indexes it by the id of its asset.
     */
    public static void addEquipment(Identifier assetId, ItemStack stack) {
        add(Category.EQUIPPABLE, stack);
        EQUIPMENT_BY_ASSET.computeIfAbsent(assetId, key -> new ArrayList<>()).add(stack);
    }

    /**
     * Returns the equipment previews made from an asset, or an empty list if there are none.
     */
    public static List<ItemStack> equipmentOf(Identifier assetId) {
        return List.copyOf(EQUIPMENT_BY_ASSET.getOrDefault(assetId, List.of()));
    }

    /**
     * Adds a custom group; the groups are kept sorted by id.
     */
    public static void addGroup(ScannedGroup group) {
        GROUPS.add(group);
        GROUPS.sort(Comparator.comparing((ScannedGroup entry) -> entry.id().toString()));
    }

    /**
     * Returns a read-only view of the custom groups, sorted by id.
     */
    public static List<ScannedGroup> groups() {
        return Collections.unmodifiableList(GROUPS);
    }

    /**
     * Removes the entries of a tab that match the predicate.
     */
    public static void removeIf(Category category, Predicate<ItemStack> filter) {
        ENTRIES.get(category).removeIf(filter);
    }

    /**
     * Returns whether the duplicate-detection key was already marked for a tab in the current scan.
     */
    public static boolean hasSeen(Category category, String uniqueKey) {
        return SEEN.get(category).contains(uniqueKey);
    }

    /**
     * Marks a duplicate-detection key for a tab, so {@link #hasSeen} returns {@code true} for it until the
     * next {@link #clear()}.
     */
    public static void markSeen(Category category, String uniqueKey) {
        SEEN.get(category).add(uniqueKey);
    }
}
