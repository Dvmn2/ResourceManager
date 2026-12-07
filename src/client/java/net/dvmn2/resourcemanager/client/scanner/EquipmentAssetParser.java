package net.dvmn2.resourcemanager.client.scanner;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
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
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parses equipment asset JSON files (the {@code equipment/} folder of a resource pack, for example
 * {@code assets/armor/equipment/anarch_i_c.json}) and registers preview items for them.
 * <p>
 * <b>The file name is the only source of truth for slot and material</b>, following the scheme
 * {@code name_materials_types}:
 * <pre>
 * name      - any name (may contain "_")
 * materials - letters: l leather, m chainmail, c copper, i iron, g gold, d diamond, n netherite
 * types     - letters: h helmet, c chestplate, l leggings, b boots, e elytra (elytra has no material)
 * </pre>
 * Example: {@code anarch_i_c} is an iron chestplate; {@code chaps_lig_hl} gives six previews
 * (leather, iron, gold, each as helmet and leggings).
 * <p>
 * Only the last two {@code "_"} segments are validated. If the suffix is invalid (a character outside its
 * alphabet, or fewer than three segments) the asset is considered unmarked and is skipped.
 * <p>
 * <b>Equip sound.</b> If a loaded pack has a {@code sounds.json} key equal to the FULL asset name
 * (including the {@code _materials_types} suffix, for example {@code anarch_i_c}), that sound replaces the
 * material's sound. Otherwise the equip sound of the real base item is used, see
 * {@link #resolveEquipSound}.
 * <p>
 * <b>Icons.</b> If an {@code item_model} entry fits an equipment variant (see {@link #matchIcon}), the
 * variant uses it as its icon and the entry is removed from the {@code item_model} tab (see
 * {@link #removeMatchedIconsFromItemModelTab()}), so one model is not shown twice.
 * <p>
 * Used on the client thread.
 */
public final class EquipmentAssetParser {

    /** Resource folder that holds equipment assets. */
    public static final String ROOT = "equipment";

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    private static final String SOUNDS_MANIFEST_FILE = "sounds.json";
    private static final String KEY_LAYERS = "layers";

    /** Minimum number of {@code "_"} segments: a name and two suffix segments. */
    private static final int MIN_NAME_SEGMENTS = 3;

    /** Number of trailing segments that form the suffix: materials and types. */
    private static final int SUFFIX_SEGMENTS = 2;

    private static final char ELYTRA_TYPE_CODE = 'e';

    private static final Map<Character, EquipmentSlot> TYPE_ALPHABET = Map.of(
            'h', EquipmentSlot.HEAD,
            'c', EquipmentSlot.CHEST,
            'l', EquipmentSlot.LEGS,
            'b', EquipmentSlot.FEET,
            ELYTRA_TYPE_CODE, EquipmentSlot.CHEST // an elytra physically occupies the chestplate slot
    );

    /** Material code to the real vanilla item of every slot. */
    private static final Map<Character, Map<EquipmentSlot, Item>> MATERIAL_ITEMS = Map.of(
            'l', armorSet(Items.LEATHER_HELMET, Items.LEATHER_CHESTPLATE,
                    Items.LEATHER_LEGGINGS, Items.LEATHER_BOOTS),
            'm', armorSet(Items.CHAINMAIL_HELMET, Items.CHAINMAIL_CHESTPLATE,
                    Items.CHAINMAIL_LEGGINGS, Items.CHAINMAIL_BOOTS),
            'c', armorSet(Items.COPPER_HELMET, Items.COPPER_CHESTPLATE,
                    Items.COPPER_LEGGINGS, Items.COPPER_BOOTS),
            'i', armorSet(Items.IRON_HELMET, Items.IRON_CHESTPLATE,
                    Items.IRON_LEGGINGS, Items.IRON_BOOTS),
            'g', armorSet(Items.GOLDEN_HELMET, Items.GOLDEN_CHESTPLATE,
                    Items.GOLDEN_LEGGINGS, Items.GOLDEN_BOOTS),
            'd', armorSet(Items.DIAMOND_HELMET, Items.DIAMOND_CHESTPLATE,
                    Items.DIAMOND_LEGGINGS, Items.DIAMOND_BOOTS),
            'n', armorSet(Items.NETHERITE_HELMET, Items.NETHERITE_CHESTPLATE,
                    Items.NETHERITE_LEGGINGS, Items.NETHERITE_BOOTS)
    );

    /** Slot keywords; used only to find an icon by keyword. */
    private static final Map<EquipmentSlot, String> SLOT_LABELS = Map.of(
            EquipmentSlot.HEAD, "helmet",
            EquipmentSlot.CHEST, "chestplate",
            EquipmentSlot.LEGS, "leggings",
            EquipmentSlot.FEET, "boots"
    );

    /** One variant decoded from a file name: a slot and the base item (material) or an elytra. */
    private record NamedVariant(EquipmentSlot slot, Item baseItem) {
    }

    /** Sound event ids ({@code namespace:key}) declared in {@code sounds.json} of the loaded packs. */
    private final Set<Identifier> knownSoundEventIds = new HashSet<>();

    /** Icons already taken by an equipment variant in this reload; removed from the tab afterwards. */
    private final Set<Identifier> usedIconIds = new HashSet<>();

    /**
     * Prepares the parser for a new reload: forgets the icons taken last time and re-reads
     * {@code sounds.json} of all packs. Must be called BEFORE {@link #parseEntry}.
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
     * @return the number of resources that could not be read or had an unexpected structure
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

    private static Map<EquipmentSlot, Item> armorSet(Item head, Item chest, Item legs, Item feet) {
        return Map.of(
                EquipmentSlot.HEAD, head,
                EquipmentSlot.CHEST, chest,
                EquipmentSlot.LEGS, legs,
                EquipmentSlot.FEET, feet
        );
    }

    private void loadSoundEvents(ResourceManager manager) {
        knownSoundEventIds.clear();
        for (String namespace : manager.getAllNamespaces()) {
            manager.getResource(Identifier.of(namespace, SOUNDS_MANIFEST_FILE))
                    .ifPresent(resource -> readSoundEvents(namespace, resource));
        }
    }

    private void readSoundEvents(String namespace, Resource resource) {
        try (InputStream inputStream = resource.getInputStream();
             InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {

            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            for (String key : root.keySet()) {
                knownSoundEventIds.add(Identifier.of(namespace, key));
            }
        } catch (IOException | RuntimeException ex) {
            // sounds.json is optional and third-party packs may ship it invalid; the custom equip sounds
            // of that pack are then simply unavailable.
            LOGGER.debug("Ignoring unreadable sounds.json of namespace {}", namespace, ex);
        }
    }

    /**
     * Parses one equipment asset and registers a preview item for every variant its file name describes.
     *
     * @return {@link ParseResult#UNREADABLE} if the resource could not be read or had an unexpected structure
     */
    private ParseResult tryParse(Identifier assetId, Resource resource) {
        if (ResourcePackUtils.isVanilla(resource)) {
            return ParseResult.OK; // vanilla armor is not interesting
        }

        List<NamedVariant> variants = parseNamingConvention(assetId);
        if (variants.isEmpty()) {
            return ParseResult.OK; // the name does not follow the scheme
        }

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

            String packName = ResourcePackUtils.displayName(resource);
            for (NamedVariant variant : variants) {
                registerVariant(assetId, variant, packName);
            }
            return ParseResult.OK;
        } catch (IOException | RuntimeException ex) {
            // Same boundary as in ItemDefinitionParser: skip, count and log the bad file.
            LOGGER.debug("Skipping unreadable equipment asset {} from pack {}", assetId, resource.getPackId(), ex);
            return ParseResult.UNREADABLE;
        }
    }

    /**
     * Decodes the asset name (the last path segment, without extension) by the scheme
     * {@code name_materials_types}.
     *
     * @return the decoded variants, or an empty list if the name is not marked by the scheme
     */
    private List<NamedVariant> parseNamingConvention(Identifier assetId) {
        String[] parts = assetId.getPath().split("_");
        if (parts.length < MIN_NAME_SEGMENTS) {
            return List.of();
        }

        String materials = parts[parts.length - 2];
        String types = parts[parts.length - 1];
        if (!isMadeOf(materials, MATERIAL_ITEMS.keySet()) || !isMadeOf(types, TYPE_ALPHABET.keySet())) {
            return List.of();
        }

        List<NamedVariant> variants = new ArrayList<>();
        for (char typeChar : types.toCharArray()) {
            EquipmentSlot slot = TYPE_ALPHABET.get(typeChar);
            if (typeChar == ELYTRA_TYPE_CODE) {
                variants.add(new NamedVariant(slot, Items.ELYTRA));
                continue; // an elytra has no material variants
            }
            for (char materialChar : materials.toCharArray()) {
                variants.add(new NamedVariant(slot, MATERIAL_ITEMS.get(materialChar).get(slot)));
            }
        }
        return variants;
    }

    private boolean isMadeOf(String value, Set<Character> alphabet) {
        if (value.isEmpty()) {
            return false;
        }
        for (char c : value.toCharArray()) {
            if (!alphabet.contains(c)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Removes the {@code _materials_types} suffix from the asset path, leaving the plain name for the
     * item title (no namespace, material or type).
     */
    private String baseName(Identifier assetId) {
        String[] parts = assetId.getPath().split("_");
        return String.join("_", Arrays.copyOf(parts, parts.length - SUFFIX_SEGMENTS));
    }

    private void registerVariant(Identifier assetId, NamedVariant variant, String packName) {
        EquipmentSlot slot = variant.slot();
        Item baseItem = variant.baseItem();

        RegistryKey<EquipmentAsset> assetKey = RegistryKey.of(EquipmentAssetKeys.REGISTRY_KEY, assetId);
        EquippableComponent.Builder builder = EquippableComponent.builder(slot).model(assetKey);

        RegistryEntry<SoundEvent> equipSound = resolveEquipSound(assetId, baseItem);
        if (equipSound != null) {
            builder.equipSound(equipSound);
        }

        ItemStack stack = new ItemStack(baseItem);
        ResourcePackUtils.tagWithPack(stack, packName);
        stack.set(DataComponentTypes.EQUIPPABLE, builder.build());

        // The icon is searched by the FULL asset name (with the materials_types suffix), so different
        // types of one asset can have different icons in items/ with the same suffixes.
        Identifier icon = matchIcon(assetId, slot);
        if (icon != null) {
            stack.set(DataComponentTypes.ITEM_MODEL, icon);
            usedIconIds.add(icon);
        }

        // Title format matches CustomModelDataVariantHandler: "<base item name> [<asset name>]".
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.empty()
                .append(baseItem.getName())
                .append(Text.literal(" [" + baseName(assetId) + "]"))
                .styled(style -> style.withItalic(false)));

        ScannedItemsState.add(Category.EQUIPPABLE, stack);
    }

    /**
     * Picks the equip sound: the {@code sounds.json} key equal to the FULL asset name (for example
     * {@code anarch_i_c}) if one exists, referenced directly (it need not be registered); otherwise the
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

    /**
     * Looks for a custom icon among the already scanned {@code item_model} entries of the same namespace:
     * first an exact match of the full asset name, then a model whose path contains both the asset name and
     * the slot keyword, and finally a model whose path contains only the asset name, if exactly one does.
     *
     * @return the icon id, or {@code null} to keep the vanilla icon of the base item
     */
    @Nullable
    private Identifier matchIcon(Identifier assetId, EquipmentSlot slot) {
        String namespace = assetId.getNamespace();
        String assetName = assetId.getPath().toLowerCase(Locale.ROOT);
        String slotLabel = SLOT_LABELS.get(slot);

        Identifier exactMatch = null;
        Identifier byNameAndSlot = null;
        Identifier byNameOnly = null;
        int nameOnlyMatches = 0;

        for (ItemStack stack : ScannedItemsState.entries(Category.ITEM_MODEL)) {
            Identifier modelId = stack.get(DataComponentTypes.ITEM_MODEL);
            if (modelId == null || !modelId.getNamespace().equals(namespace)) {
                continue;
            }

            String modelPath = modelId.getPath().toLowerCase(Locale.ROOT);
            if (modelPath.equals(assetName)) {
                exactMatch = modelId;
                continue;
            }
            if (!modelPath.contains(assetName)) {
                continue;
            }

            nameOnlyMatches++;
            byNameOnly = modelId;
            if (slotLabel != null && modelPath.contains(slotLabel)) {
                byNameAndSlot = modelId;
            }
        }

        if (exactMatch != null) {
            return exactMatch;
        }
        if (byNameAndSlot != null) {
            return byNameAndSlot;
        }
        return nameOnlyMatches == 1 ? byNameOnly : null;
    }
}
