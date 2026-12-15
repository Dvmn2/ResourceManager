package net.dvmn2.resourcemanager.client.scanner;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.dvmn2.resourcemanager.client.state.GroupIcon;
import net.dvmn2.resourcemanager.client.state.ScannedGroup;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.item.ItemStack;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;

/**
 * Parses group files of the {@code resourcemanager} namespace, each of which defines one custom creative tab:
 * {@code assets/resourcemanager/groups/<id>.json}.
 * <pre>
 * {
 *   "name": "Food",
 *   "order": 100,
 *   "icon": { "item": "minecraft:apple", "custom_model_data": "Banana" },
 *   "items": ["bmc:custom_model_data/food/*", "resourcemanager:anarch"]
 * }
 * </pre>
 * {@code name} is required. {@code order} is an optional integer sort key, {@code 0} by default; groups are
 * shown by ascending order, then by id. {@code icon} is either the id of an item definition (a vanilla item
 * id works) or an object with {@code item} (such an id) and an optional {@code custom_model_data} string; it
 * defaults to paper.
 * <p>
 * Each entry of {@code items} is resolved in this order:
 * <ol>
 *   <li>an equipment asset id: every preview made from the asset, whatever its type or material;</li>
 *   <li>a model id: the {@code custom_model_data} and {@code item_model} previews that show this model;</li>
 *   <li>a model id prefix ending with {@code *}: all previews whose model id starts with the prefix.</li>
 * </ol>
 * An entry that matches nothing is skipped with a warning, and a group left without items is skipped.
 * <p>
 * If several packs have the same group file, the one of the highest-priority pack is used. Must run AFTER
 * {@link ItemDefinitionParser} and {@link EquipmentAssetParser}, because the items are looked up among the
 * scanned previews. Used on the client thread.
 */
public final class GroupParser {

    /** Resource folder that holds group files. */
    public static final String ROOT = "groups";

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    private static final String KEY_NAME = "name";
    private static final String KEY_ORDER = "order";
    private static final String KEY_ICON = "icon";
    private static final String KEY_ICON_ITEM = "item";
    private static final String KEY_ICON_CUSTOM_MODEL_DATA = "custom_model_data";
    private static final String KEY_ITEMS = "items";

    /** Suffix that turns a model id into a prefix mask. */
    private static final char MASK_SUFFIX = '*';

    /** Sort key of a group that has no {@code order}. */
    private static final int DEFAULT_ORDER = 0;

    /** Largest absolute value accepted for {@code order}; keeps the sort key far from integer overflow. */
    private static final int MAX_ORDER = 1_000_000;

    /** Icon of a group whose file names none, or names an invalid one. */
    private static final GroupIcon DEFAULT_ICON = new GroupIcon(Identifier.of("minecraft", "paper"), null);

    /**
     * Parses the group file found under one path (the same file overridden in several packs).
     *
     * @return {@code 1} if the file could not be read or was invalid, otherwise {@code 0}
     */
    public int parseEntry(Identifier resourceId, List<Resource> resources) {
        Identifier groupId = ResourcePackUtils.toLogicalId(resourceId, ROOT);
        if (groupId == null || resources.isEmpty()) {
            return 0;
        }

        // The last resource comes from the pack with the highest priority.
        return tryParse(groupId, resources.getLast()) == ParseResult.UNREADABLE ? 1 : 0;
    }

    private ParseResult tryParse(Identifier groupId, Resource resource) {
        try (InputStream inputStream = resource.getInputStream();
             InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {

            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            String name = JsonUtils.getString(root, KEY_NAME);
            if (name == null || name.isBlank()) {
                warn(groupId, resource, "missing \"" + KEY_NAME + "\"");
                return ParseResult.UNREADABLE;
            }

            List<ItemStack> stacks = collectStacks(groupId, root, resource);
            if (stacks.isEmpty()) {
                warn(groupId, resource, "no valid items");
                return ParseResult.UNREADABLE;
            }

            ScannedItemsState.addGroup(new ScannedGroup(groupId, name, readOrder(groupId, root, resource),
                    readIcon(groupId, root, resource), stacks));
            return ParseResult.OK;
        } catch (IOException | RuntimeException ex) {
            // Same boundary as in ItemDefinitionParser: skip, count and log the bad file.
            LOGGER.debug("Skipping unreadable group {} from pack {}", groupId, resource.getPackId(), ex);
            return ParseResult.UNREADABLE;
        }
    }

    private List<ItemStack> collectStacks(Identifier groupId, JsonObject root, Resource resource) {
        JsonElement items = root.get(KEY_ITEMS);
        if (items == null) {
            return List.of();
        }

        // Identity, not equals: the same preview can match two entries (an id and a mask) and must be added once.
        Set<ItemStack> added = Collections.newSetFromMap(new IdentityHashMap<>());
        List<ItemStack> stacks = new ArrayList<>();
        for (String raw : JsonUtils.readStringList(items)) {
            List<ItemStack> found = resolve(raw);
            if (found.isEmpty()) {
                warn(groupId, resource, "no items match \"" + raw + "\"");
                continue;
            }
            for (ItemStack stack : found) {
                if (added.add(stack)) {
                    stacks.add(stack);
                }
            }
        }
        return stacks;
    }

    private static List<ItemStack> resolve(String raw) {
        if (raw.endsWith(String.valueOf(MASK_SUFFIX))) {
            Identifier prefix = Identifier.tryParse(raw.substring(0, raw.length() - 1));
            return prefix == null ? List.of() : ScannedItemsState.modelPreviewsUnder(prefix);
        }

        Identifier id = Identifier.tryParse(raw);
        if (id == null) {
            return List.of();
        }
        List<ItemStack> equipment = ScannedItemsState.equipmentOf(id);
        return equipment.isEmpty() ? ScannedItemsState.modelPreviews(id) : equipment;
    }

    private int readOrder(Identifier groupId, JsonObject root, Resource resource) {
        JsonElement element = root.get(KEY_ORDER);
        if (element == null) {
            return DEFAULT_ORDER;
        }
        if (element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber()) {
            double value = element.getAsDouble();
            if (value == Math.rint(value) && Math.abs(value) <= MAX_ORDER) {
                return (int) value;
            }
        }
        warn(groupId, resource, "invalid \"" + KEY_ORDER + "\"; using " + DEFAULT_ORDER);
        return DEFAULT_ORDER;
    }

    private GroupIcon readIcon(Identifier groupId, JsonObject root, Resource resource) {
        JsonElement element = root.get(KEY_ICON);
        if (element == null) {
            return DEFAULT_ICON;
        }
        if (element.isJsonPrimitive()) {
            return iconOf(groupId, resource, element.getAsString(), null);
        }
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            String item = JsonUtils.getString(object, KEY_ICON_ITEM);
            if (item == null) {
                warn(groupId, resource, "icon without \"" + KEY_ICON_ITEM + "\"; using " + DEFAULT_ICON.model());
                return DEFAULT_ICON;
            }
            String customModelData = JsonUtils.getString(object, KEY_ICON_CUSTOM_MODEL_DATA);
            return iconOf(groupId, resource, item, customModelData == null || customModelData.isEmpty()
                    ? null : customModelData);
        }
        warn(groupId, resource, "invalid icon; using " + DEFAULT_ICON.model());
        return DEFAULT_ICON;
    }

    private GroupIcon iconOf(Identifier groupId, Resource resource, String rawModel,
            @Nullable String customModelData) {
        Identifier model = Identifier.tryParse(rawModel);
        if (model == null) {
            warn(groupId, resource, "invalid icon \"" + rawModel + "\"; using " + DEFAULT_ICON.model());
            return DEFAULT_ICON;
        }
        return new GroupIcon(model, customModelData);
    }

    private static void warn(Identifier groupId, Resource resource, String problem) {
        LOGGER.warn("Group {} from pack {}: {}", groupId, resource.getPackId(), problem);
    }
}
