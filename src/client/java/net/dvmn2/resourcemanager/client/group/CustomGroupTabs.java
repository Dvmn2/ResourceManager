package net.dvmn2.resourcemanager.client.group;

import net.dvmn2.resourcemanager.client.mixin.ItemGroupAccessor;
import net.dvmn2.resourcemanager.client.state.GroupIcon;
import net.dvmn2.resourcemanager.client.state.ScannedGroup;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The creative tabs of the groups that resource packs define in {@code groups/*.json}.
 * <p>
 * The tab registry is closed after the game starts, but the groups are known only after the packs are loaded.
 * So a fixed pool of {@link #POOL_SIZE} tabs is registered up front, and every reload hands the groups out to
 * them in the order of {@link ScannedGroup#order()}: the title is replaced (see {@link ItemGroupAccessor}), the
 * icon is switched and the entries are read from {@link ScannedItemsState}. A tab with no group gets no
 * entries, and the game does not show a tab without entries. Groups beyond the pool are ignored with a warning.
 * <p>
 * Fabric API orders the tabs of all mods by the text of their ids, so the ids are zero-padded
 * ({@code group_007}): otherwise {@code group_10} would come before {@code group_2}. The ids also have to
 * stay after the ids of the fixed tabs, see {@link ModItemGroups}.
 * <p>
 * Client thread only.
 */
public final class CustomGroupTabs {

    /** Number of group tabs registered up front; the most groups that can be shown. */
    public static final int POOL_SIZE = 256;

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    /** Tab id path; the fixed width keeps the text order of the ids equal to the numeric order of the slots. */
    private static final String TAB_ID_FORMAT = "group_%03d";

    private static final List<ItemGroup> TABS = new ArrayList<>();

    /** One icon stack per tab, kept for good: the stack is changed in place because a tab caches its icon. */
    private static final List<ItemStack> ICONS = new ArrayList<>();

    private CustomGroupTabs() {
    }

    /**
     * Registers the pool of tabs. Called once while the client initializes.
     */
    public static void registerAll() {
        for (int slot = 0; slot < POOL_SIZE; slot++) {
            int index = slot;
            ItemStack icon = new ItemStack(Items.PAPER);
            ICONS.add(icon);

            RegistryKey<ItemGroup> key = RegistryKey.of(RegistryKeys.ITEM_GROUP,
                    Identifier.of(ModConstants.MOD_ID, String.format(Locale.ROOT, TAB_ID_FORMAT, slot)));
            TABS.add(Registry.register(Registries.ITEM_GROUP, key, FabricItemGroup.builder()
                    .icon(() -> icon)
                    .displayName(Text.empty())
                    .entries((context, entries) -> addEntries(index, entries))
                    .build()));
        }
    }

    /**
     * Gives the title and icon of every scanned group to a tab. Called after every scan, also while no world is
     * open, so the first creative screen already shows the right titles.
     */
    public static void applyScanResults() {
        List<ScannedGroup> groups = ScannedItemsState.groups();
        if (groups.size() > POOL_SIZE) {
            LOGGER.warn("Found {} groups, but only {} group tabs are available; the rest is ignored",
                    groups.size(), POOL_SIZE);
        }

        for (int slot = 0; slot < Math.min(groups.size(), POOL_SIZE); slot++) {
            ScannedGroup group = groups.get(slot);
            ((ItemGroupAccessor) TABS.get(slot)).resourcemanager$setDisplayName(Text.literal(group.name()));
            applyIcon(ICONS.get(slot), group.icon());
        }
    }

    private static void applyIcon(ItemStack target, GroupIcon icon) {
        target.set(DataComponentTypes.ITEM_MODEL, icon.model());

        String customModelData = icon.customModelData();
        if (customModelData == null) {
            target.remove(DataComponentTypes.CUSTOM_MODEL_DATA);
            return;
        }
        target.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(
                List.of(),                  // floats
                List.of(),                  // flags
                List.of(customModelData),   // strings
                List.of()                   // colors
        ));
    }

    private static void addEntries(int slot, ItemGroup.Entries target) {
        List<ScannedGroup> groups = ScannedItemsState.groups();
        if (slot >= groups.size()) {
            return; // unused tab: no entries, so the game hides it
        }
        for (ItemStack stack : groups.get(slot).stacks()) {
            target.add(stack.copy());
        }
    }
}
