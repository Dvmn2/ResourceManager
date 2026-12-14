package net.dvmn2.resourcemanager.client.scanner;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.item.equipment.EquipmentAsset;
import net.minecraft.item.equipment.EquipmentAssetKeys;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Parses equipment asset JSON files of the {@code resourcemanager} namespace and registers preview items
 * for them. Assets of other namespaces are not read.
 * <p>
 * <b>Location.</b> {@code assets/resourcemanager/equipment/<name>.json}, in any subfolder. Folders carry no
 * meaning; they only become part of the name. The asset id, used as the {@code equippable} model, is
 * {@code resourcemanager:<name>}.
 * <p>
 * <b>Type and material.</b> The file names both in a block that the game ignores:
 * <pre>
 * {
 *   "resourcemanager": {
 *     "type": ["helmet", "leggings"],
 *     "material": ["leather", "iron"]
 *   },
 *   "layers": { ... }
 * }
 * </pre>
 * {@code type} is one id or a list of ids of {@link EquipmentType}; {@code material} is one id or a list of ids
 * of {@link EquipmentMaterial}. One preview item is made for every pair of type and material. An elytra needs
 * no material. A file with no valid type, or with no valid material when one is needed, is skipped with a
 * warning.
 * <p>
 * <b>Equip sound.</b> If {@code sounds.json} of the namespace has a key equal to the asset path (for example
 * {@code anarch}), that sound replaces the material's sound. Otherwise the equip sound of the real base item is
 * used, see {@link #resolveEquipSound}.
 * <p>
 * <b>Icons.</b> If an {@code item_model} entry has exactly the id of the asset (a definition at
 * {@code assets/resourcemanager/items/<name>.json}), the variants use it as their icon and the entry is
 * removed from the {@code item_model} tab (see {@link #removeMatchedIconsFromItemModelTab()}), so one model is
 * not shown twice.
 * <p>
 * Used on the client thread.
 */
public final class EquipmentAssetParser {

    /** Resource folder that holds equipment assets. */
    public static final String ROOT = "equipment";

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    private static final String SOUNDS_MANIFEST_FILE = "sounds.json";
    private static final String KEY_LAYERS = "layers";
    private static final String KEY_METADATA = ModConstants.MOD_ID;
    private static final String KEY_TYPE = "type";
    private static final String KEY_MATERIAL = "material";

    /** One preview item to make: the slot type and the vanilla item it is based on. */
    private record Variant(EquipmentType type, Item baseItem) {
    }

    /** Sound event ids of the mod namespace declared in its {@code sounds.json}. */
    private final Set<Identifier> knownSoundEventIds = new HashSet<>();

    /** Icons already taken by an equipment variant in this reload; removed from the tab afterwards. */
    private final Set<Identifier> usedIconIds = new HashSet<>();

    /**
     * Prepares the parser for a new reload: forgets the icons taken last time and re-reads
     * {@code sounds.json} of the mod namespace. Must be called BEFORE {@link #parseEntry}.
     */
    public void prepareReload(ResourceManager manager) {
        usedIconIds.clear();
        loadSoundEvents(manager);
    }

    /**
     * Removes from the {@code item_model} tab every icon that an equipment variant took in this reload.
     * Must be called AFTER all {@code equipment/*.json} files are parsed.
     */
    public void removeMatchedIconsFromItemModelTab() {
        ScannedItemsState.removeIf(Category.ITEM_MODEL, stack -> {
            Identifier iconId = stack.get(DataComponentTypes.ITEM_MODEL);
            return iconId != null && usedIconIds.contains(iconId);
        });
    }

    /**
     * Parses every resource found under one path (the same file overridden in several packs).
     *
     * @return the number of resources that could not be read, had an unexpected structure or named no valid
     *         type or material
     */
    public int parseEntry(Identifier resourceId, List<Resource> resources) {
        Identifier assetId = ResourcePackUtils.toLogicalId(resourceId, ROOT);
        if (assetId == null) {
            return 0;
        }

        int unreadable = 0;
        for (Resource resource : resources) {
            if (tryParse(assetId, resource) == ParseResult.UNREADABLE) {
                unreadable++;
            }
        }
        return unreadable;
    }

    private void loadSoundEvents(ResourceManager manager) {
        knownSoundEventIds.clear();
        manager.getResource(Identifier.of(ModConstants.MOD_ID, SOUNDS_MANIFEST_FILE))
                .ifPresent(this::readSoundEvents);
    }

    private void readSoundEvents(Resource resource) {
        try (InputStream inputStream = resource.getInputStream();
             InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {

            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (String key : root.keySet()) {
                knownSoundEventIds.add(Identifier.of(ModConstants.MOD_ID, key));
            }
        } catch (IOException | RuntimeException ex) {
            // sounds.json is optional and a pack may ship it invalid; the custom equip sounds are then
            // simply unavailable.
            LOGGER.debug("Ignoring unreadable sounds.json of pack {}", resource.getPackId(), ex);
        }
    }

    /**
     * Parses one equipment asset and registers a preview item for every variant its metadata names.
     *
     * @return {@link ParseResult#UNREADABLE} if the resource could not be read, had an unexpected structure
     *         or named no valid type or material
     */
    private ParseResult tryParse(Identifier assetId, Resource resource) {
        try (InputStream inputStream = resource.getInputStream();
             InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {

            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            if (!root.has(KEY_LAYERS)) {
                return ParseResult.OK; // does not look like an equipment asset
            }

            String uniqueKey = resource.getPackId() + ":" + assetId;
            if (ScannedItemsState.hasSeen(Category.EQUIPPABLE, uniqueKey)) {
                return ParseResult.OK; // already added
            }
            ScannedItemsState.markSeen(Category.EQUIPPABLE, uniqueKey);

            List<Variant> variants = readVariants(assetId, root, resource);
            if (variants.isEmpty()) {
                return ParseResult.UNREADABLE;
            }

            String packName = ResourcePackUtils.displayName(resource);
            boolean hasIcon = hasIconDefinition(assetId);
            for (Variant variant : variants) {
                registerVariant(assetId, variant, packName, hasIcon);
            }
            return ParseResult.OK;
        } catch (IOException | RuntimeException ex) {
            // Same boundary as in ItemDefinitionParser: skip, count and log the bad file.
            LOGGER.debug("Skipping unreadable equipment asset {} from pack {}", assetId, resource.getPackId(), ex);
            return ParseResult.UNREADABLE;
        }
    }

    /**
     * Reads the variants named by the metadata block: every valid type paired with every valid material, and
     * an elytra on its own. Problems are logged as warnings.
     *
     * @return the variants without duplicates, or an empty list if no valid type, or no valid material where
     *         one is needed, is named
     */
    private List<Variant> readVariants(Identifier assetId, JsonObject root, Resource resource) {
        JsonElement metadata = root.get(KEY_METADATA);
        if (metadata == null || !metadata.isJsonObject()) {
            warn(assetId, resource, "missing \"" + KEY_METADATA + "\" block");
            return List.of();
        }
        JsonObject block = metadata.getAsJsonObject();

        List<EquipmentType> types = readTypes(assetId, block, resource);
        boolean needsMaterial = types.stream().anyMatch(type -> type != EquipmentType.ELYTRA);
        List<EquipmentMaterial> materials = needsMaterial ? readMaterials(assetId, block, resource) : List.of();
        if (types.isEmpty() || needsMaterial && materials.isEmpty()) {
            return List.of();
        }

        Set<Variant> variants = new LinkedHashSet<>();
        for (EquipmentType type : types) {
            if (type == EquipmentType.ELYTRA) {
                variants.add(new Variant(type, Items.ELYTRA));
                continue;
            }
            for (EquipmentMaterial material : materials) {
                variants.add(new Variant(type, material.getItem(type)));
            }
        }
        return List.copyOf(variants);
    }

    private List<EquipmentType> readTypes(Identifier assetId, JsonObject block, Resource resource) {
        JsonElement element = block.get(KEY_TYPE);
        if (element == null) {
            warn(assetId, resource, "missing \"" + KEY_METADATA + "." + KEY_TYPE + "\"");
            return List.of();
        }

        Set<EquipmentType> types = new LinkedHashSet<>();
        for (String typeId : JsonUtils.readStringList(element)) {
            EquipmentType type = EquipmentType.byId(typeId);
            if (type == null) {
                warn(assetId, resource, "unknown type \"" + typeId + "\"");
                continue;
            }
            types.add(type);
        }

        if (types.isEmpty()) {
            warn(assetId, resource, "no valid type");
        }
        return List.copyOf(types);
    }

    private List<EquipmentMaterial> readMaterials(Identifier assetId, JsonObject block, Resource resource) {
        JsonElement element = block.get(KEY_MATERIAL);
        if (element == null) {
            warn(assetId, resource, "missing \"" + KEY_METADATA + "." + KEY_MATERIAL + "\"");
            return List.of();
        }

        Set<EquipmentMaterial> materials = new LinkedHashSet<>();
        for (String materialId : JsonUtils.readStringList(element)) {
            EquipmentMaterial material = EquipmentMaterial.byId(materialId);
            if (material == null) {
                warn(assetId, resource, "unknown material \"" + materialId + "\"");
                continue;
            }
            materials.add(material);
        }

        if (materials.isEmpty()) {
            warn(assetId, resource, "no valid material");
        }
        return List.copyOf(materials);
    }

    private static void warn(Identifier assetId, Resource resource, String problem) {
        LOGGER.warn("Equipment asset {} from pack {}: {}", assetId, resource.getPackId(), problem);
    }

    private boolean hasIconDefinition(Identifier assetId) {
        for (ItemStack stack : ScannedItemsState.entries(Category.ITEM_MODEL)) {
            if (assetId.equals(stack.get(DataComponentTypes.ITEM_MODEL))) {
                return true;
            }
        }
        return false;
    }

    private void registerVariant(Identifier assetId, Variant variant, String packName, boolean hasIcon) {
        Item baseItem = variant.baseItem();
        RegistryKey<EquipmentAsset> assetKey = RegistryKey.of(EquipmentAssetKeys.REGISTRY_KEY, assetId);
        EquippableComponent.Builder builder = EquippableComponent.builder(variant.type().getSlot()).model(assetKey);

        RegistryEntry<SoundEvent> equipSound = resolveEquipSound(assetId, baseItem);
        if (equipSound != null) {
            builder.equipSound(equipSound);
        }

        ItemStack stack = new ItemStack(baseItem);
        ResourcePackUtils.tagWithPack(stack, packName);
        stack.set(DataComponentTypes.EQUIPPABLE, builder.build());

        if (hasIcon) {
            stack.set(DataComponentTypes.ITEM_MODEL, assetId);
            usedIconIds.add(assetId);
        }

        // Title format matches CustomModelDataVariantHandler: "<base item name> [<asset name>]".
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.empty()
                .append(baseItem.getName())
                .append(Text.literal(" [" + ResourcePackUtils.fileNameOf(assetId) + "]"))
                .styled(style -> style.withItalic(false)));

        ScannedItemsState.addEquipment(assetId, stack);
    }

    /**
     * Picks the equip sound: the {@code sounds.json} key equal to the asset path (for example
     * {@code anarch}) if one exists, referenced directly (it need not be registered); otherwise the
     * equip sound of the real base item.
     *
     * @return the sound, or {@code null} if the base item has no equippable component
     */
    @Nullable
    private RegistryEntry<SoundEvent> resolveEquipSound(Identifier assetId, Item baseItem) {
        if (knownSoundEventIds.contains(assetId)) {
            return RegistryEntry.of(SoundEvent.of(assetId));
        }

        EquippableComponent baseComponent = baseItem.getComponents().get(DataComponentTypes.EQUIPPABLE);
        return baseComponent != null ? baseComponent.equipSound() : null;
    }
}
