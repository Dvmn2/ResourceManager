package net.dvmn2.resourcemanager.client.group;

import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Registers the four creative inventory tabs that show the scan results
 * ({@code item_model}, {@code custom_model_data}, {@code custom_name}, {@code equippable}).
 * <p>
 * A tab with no entries shows a single placeholder item, so it is clear that the mod works and the tab
 * is merely empty.
 * <p>
 * Tab titles and placeholder texts are translation keys {@code resourcemanager.item_group.<category>}
 * and {@code resourcemanager.item_group.<category>.empty}. Client thread only.
 */
public final class ModItemGroups {

    private static final String TAB_ID_SUFFIX = "_tab";
    private static final String TRANSLATION_PREFIX = ModConstants.MOD_ID + ".item_group.";
    private static final String EMPTY_SUFFIX = ".empty";

    private static final Map<Category, RegistryKey<ItemGroup>> KEYS = new EnumMap<>(Category.class);

    static {
        for (Category category : Category.values()) {
            Identifier tabId = Identifier.of(ModConstants.MOD_ID, category.getId() + TAB_ID_SUFFIX);
            KEYS.put(category, RegistryKey.of(RegistryKeys.ITEM_GROUP, tabId));
        }
    }

    private ModItemGroups() {
    }

    /**
     * Registers all tabs. Called once while the client initializes.
     */
    public static void registerAll() {
        for (Category category : Category.values()) {
            Registry.register(Registries.ITEM_GROUP, KEYS.get(category), FabricItemGroup.builder()
                    .icon(() -> new ItemStack(iconOf(category)))
                    .displayName(Text.translatable(TRANSLATION_PREFIX + category.getId()))
                    .entries((context, entries) -> addEntriesOrPlaceholder(category, entries))
                    .build());
        }
    }

    /**
     * Rebuilds the content of all tabs.
     * <p>
     * Needed when resources are reloaded while the player is already in a world; otherwise new items would
     * appear only after the creative inventory is opened again. The vanilla search tab is updated last: it
     * does not scan items itself but copies the entries of all other tabs at the moment of its own update,
     * so updating it earlier leaves ghost entries of a removed pack in the search results.
     *
     * @param context display context of the current world
     */
    public static void refreshEntries(ItemGroup.DisplayContext context) {
        for (Category category : Category.values()) {
            ItemGroup group = Registries.ITEM_GROUP.get(KEYS.get(category));
            if (group != null) {
                group.updateEntries(context);
            }
        }

        ItemGroup searchGroup = Registries.ITEM_GROUP.get(ItemGroups.SEARCH);
        if (searchGroup != null) {
            searchGroup.updateEntries(context);
        }

        // Known limitation: this call is meant to rebuild the index behind the creative search box
        // (MinecraftClient#getSearchManager()), but in practice the index keeps stale entries. A possible
        // fix is a mixin into SearchManager that forces re-indexing after the tabs above are updated.
        ItemGroups.updateDisplayContext(
                context.enabledFeatures(),
                context.hasPermissions(),
                context.lookup()
        );
    }

    private static Item iconOf(Category category) {
        return switch (category) {
            case ITEM_MODEL -> Items.PAINTING;
            case CUSTOM_MODEL_DATA -> Items.REDSTONE_BLOCK;
            case CUSTOM_NAME -> Items.NAME_TAG;
            case EQUIPPABLE -> Items.DIAMOND_CHESTPLATE;
        };
    }

    private static void addEntriesOrPlaceholder(Category category, ItemGroup.Entries target) {
        List<ItemStack> source = ScannedItemsState.entries(category);
        if (source.isEmpty()) {
            Text message = Text.translatable(TRANSLATION_PREFIX + category.getId() + EMPTY_SUFFIX);
            target.add(createEmptyPlaceholder(message));
            return;
        }
        source.forEach(target::add);
    }

    /**
     * Creates the placeholder of an empty tab: a paper with a gray italic name. Real entries are never
     * italic, so the placeholder is easy to tell apart.
     */
    private static ItemStack createEmptyPlaceholder(Text message) {
        ItemStack placeholder = new ItemStack(Items.PAPER);
        placeholder.set(DataComponentTypes.CUSTOM_NAME,
                message.copy().styled(style -> style.withColor(Formatting.GRAY).withItalic(true)));
        return placeholder;
    }
}
