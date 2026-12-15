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
import java.util.TreeMap;
import java.util.function.Predicate;

/**
 * Results of the last resource pack scan: one list per creative inventory tab, an index of the equipment
 * previews by asset id, an index of the custom model data and item model previews by model id, and the custom
 * groups.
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

    /** Categories whose previews are indexed by model id, in the order a group looks them up. */
    private static final List<Category> INDEXED_CATEGORIES = List.of(Category.CUSTOM_MODEL_DATA, Category.ITEM_MODEL);

    /** Orders model ids by their text, so a prefix lookup returns previews in a stable order. */
    private static final Comparator<Identifier> MODEL_ID_ORDER = Comparator.comparing(Identifier::toString);

    /** Previews by the id of the model they show, per category; lets a group find them by id or prefix. */
    private static final Map<Category, Map<Identifier, List<ItemStack>>> MODEL_INDEX = new EnumMap<>(Category.class);

    /** Custom groups, sorted by order, then by id. */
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
            MODEL_INDEX.put(category, new TreeMap<>(MODEL_ID_ORDER));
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
        MODEL_INDEX.values().forEach(Map::clear);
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
     * Appends an entry to a tab and indexes it by the id of the model it shows.
     *
     * @param modelId id of the model of the entry (for example {@code bmc:custom_model_data/food/banana})
     */
    public static void addIndexed(Category category, Identifier modelId, ItemStack stack) {
        add(category, stack);
        MODEL_INDEX.get(category).computeIfAbsent(modelId, key -> new ArrayList<>()).add(stack);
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
     * Returns the {@code custom_model_data} and {@code item_model} previews that show exactly this model, or
     * an empty list if there are none.
     */
    public static List<ItemStack> modelPreviews(Identifier modelId) {
        List<ItemStack> result = new ArrayList<>();
        for (Category category : INDEXED_CATEGORIES) {
            result.addAll(MODEL_INDEX.get(category).getOrDefault(modelId, List.of()));
        }
        return result;
    }

    /**
     * Returns the {@code custom_model_data} and {@code item_model} previews whose model id starts with the
     * prefix: the same namespace and a path that begins with the path of the prefix. Within a tab the order
     * is that of the model ids.
     *
     * @param prefix namespace and path prefix; an empty path matches the whole namespace
     */
    public static List<ItemStack> modelPreviewsUnder(Identifier prefix) {
        List<ItemStack> result = new ArrayList<>();
        for (Category category : INDEXED_CATEGORIES) {
            for (Map.Entry<Identifier, List<ItemStack>> entry : MODEL_INDEX.get(category).entrySet()) {
                Identifier modelId = entry.getKey();
                if (modelId.getNamespace().equals(prefix.getNamespace())
                        && modelId.getPath().startsWith(prefix.getPath())) {
                    result.addAll(entry.getValue());
                }
            }
        }
        return result;
    }

    /**
     * Adds a custom group; the groups are kept sorted by order, then by id.
     */
    public static void addGroup(ScannedGroup group) {
        GROUPS.add(group);
        GROUPS.sort(Comparator.comparingInt(ScannedGroup::order)
                .thenComparing(entry -> entry.id().toString()));
    }

    /**
     * Returns a read-only view of the custom groups, sorted by order, then by id.
     */
    public static List<ScannedGroup> groups() {
        return Collections.unmodifiableList(GROUPS);
    }

    /**
     * Removes the entries of a tab that match the predicate, also from the model index of that tab.
     */
    public static void removeIf(Category category, Predicate<ItemStack> filter) {
        ENTRIES.get(category).removeIf(filter);

        Map<Identifier, List<ItemStack>> index = MODEL_INDEX.get(category);
        index.values().forEach(stacks -> stacks.removeIf(filter));
        index.values().removeIf(List::isEmpty);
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
