package net.dvmn2.resourcemanager.client.scanner;

import net.dvmn2.resourcemanager.client.group.CustomGroupTabs;
import net.dvmn2.resourcemanager.client.group.ModItemGroups;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.fabricmc.fabric.api.resource.ResourceManagerHelper;
import net.fabricmc.fabric.api.resource.SimpleSynchronousResourceReloadListener;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemGroup;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Map;

/**
 * Client resource reload listener. It runs at game start and every time the resource pack screen is
 * confirmed, rescans the item definitions of all enabled packs and the equipment assets and groups of their
 * {@code resourcemanager} namespace, and distributes the results to the tabs through
 * {@link ItemDefinitionParser}, {@link EquipmentAssetParser} and {@link GroupParser}.
 * <p>
 * Order matters: {@code items/} is scanned first, {@code equipment/} second and {@code groups/} last, because
 * {@link EquipmentAssetParser} picks custom icons for armor among the {@code item_model} entries found by then,
 * and {@link GroupParser} lists the equipment found by then.
 * <p>
 * The listener is synchronous, so it runs on the client thread. That makes it safe to touch
 * {@link MinecraftClient#getInstance()} and the static lists of {@link ScannedItemsState} without locking.
 */
public final class ResourcePackModelScanner implements SimpleSynchronousResourceReloadListener {

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    private static final String LISTENER_ID = "model_scanner";

    private final ItemDefinitionParser itemParser = new ItemDefinitionParser();
    private final EquipmentAssetParser equipmentParser = new EquipmentAssetParser();
    private final GroupParser groupParser = new GroupParser();

    /**
     * Registers the listener for client resources.
     */
    public static void register() {
        ResourceManagerHelper.get(ResourceType.CLIENT_RESOURCES)
                .registerReloadListener(new ResourcePackModelScanner());
    }

    @Override
    public Identifier getFabricId() {
        return Identifier.of(ModConstants.MOD_ID, LISTENER_ID);
    }

    @Override
    public void reload(ResourceManager manager) {
        ScannedItemsState.clear();

        int unreadable = scanItemDefinitions(manager);

        // After items/: the equipment parser matches icons against the item_model entries found above.
        equipmentParser.prepareReload(manager);
        unreadable += scanEquipmentAssets(manager);

        // Icons taken by armor variants must not stay in the item_model tab.
        equipmentParser.removeMatchedIconsFromItemModelTab();

        // After equipment/: a group lists equipment assets.
        unreadable += scanGroups(manager);
        CustomGroupTabs.applyScanResults();

        LOGGER.info("Scanned resource packs: {} item model(s), {} custom model data variant(s), "
                        + "{} custom name variant(s), {} equippable variant(s), {} group(s); "
                        + "{} unreadable file(s) skipped.",
                ScannedItemsState.entries(Category.ITEM_MODEL).size(),
                ScannedItemsState.entries(Category.CUSTOM_MODEL_DATA).size(),
                ScannedItemsState.entries(Category.CUSTOM_NAME).size(),
                ScannedItemsState.entries(Category.EQUIPPABLE).size(),
                ScannedItemsState.groups().size(),
                unreadable);

        refreshOpenInventoryIfNeeded();
    }

    private int scanItemDefinitions(ResourceManager manager) {
        Map<Identifier, List<Resource>> definitions = manager.findAllResources(
                ItemDefinitionParser.ROOT, path -> path.getPath().endsWith(ResourcePackUtils.JSON_EXTENSION));

        int unreadable = 0;
        for (Map.Entry<Identifier, List<Resource>> entry : definitions.entrySet()) {
            unreadable += itemParser.parseEntry(entry.getKey(), entry.getValue());
        }
        return unreadable;
    }

    private int scanEquipmentAssets(ResourceManager manager) {
        int unreadable = 0;
        for (Map.Entry<Identifier, List<Resource>> entry
                : findInModNamespace(manager, EquipmentAssetParser.ROOT).entrySet()) {
            unreadable += equipmentParser.parseEntry(entry.getKey(), entry.getValue());
        }
        return unreadable;
    }

    private int scanGroups(ResourceManager manager) {
        int unreadable = 0;
        for (Map.Entry<Identifier, List<Resource>> entry
                : findInModNamespace(manager, GroupParser.ROOT).entrySet()) {
            unreadable += groupParser.parseEntry(entry.getKey(), entry.getValue());
        }
        return unreadable;
    }

    /**
     * Finds the JSON files under a folder, in the {@code resourcemanager} namespace only: equipment assets and
     * groups are not read from other namespaces.
     */
    private static Map<Identifier, List<Resource>> findInModNamespace(ResourceManager manager, String root) {
        return manager.findAllResources(root, id -> ModConstants.MOD_ID.equals(id.getNamespace())
                && id.getPath().endsWith(ResourcePackUtils.JSON_EXTENSION));
    }

    /**
     * If the player is already in a world, rebuilds all tabs and the creative search index right away so new
     * items show up without rejoining.
     */
    private void refreshOpenInventoryIfNeeded() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (client.world == null || player == null || player.networkHandler == null) {
            return;
        }

        // The same flag the creative screen computes, so the context matches the one the screen would build.
        boolean showOperatorTab = player.isCreativeLevelTwoOp() && client.options.getOperatorItemsTab().getValue();
        ItemGroup.DisplayContext context = new ItemGroup.DisplayContext(
                player.networkHandler.getEnabledFeatures(),
                showOperatorTab,
                client.world.getRegistryManager()
        );

        ModItemGroups.refreshEntries(context, player.networkHandler.getSearchManager());
    }
}
