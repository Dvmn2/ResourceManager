package net.dvmn2.resourcemanager.client.scanner;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.dvmn2.resourcemanager.client.state.ScannedGroup;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.item.ItemStack;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Parses group files of the {@code resourcemanager} namespace, each of which defines one custom creative tab:
 * {@code assets/resourcemanager/groups/<id>.json}.
 * <pre>
 * {
 *   "name": "Anarch armor",
 *   "icon": "minecraft:iron_chestplate",
 *   "items": ["resourcemanager:anarch", "resourcemanager:steel"]
 * }
 * </pre>
 * {@code name} is required. {@code icon} is the id of an item model (a vanilla item id works) and defaults to
 * paper. {@code items} lists equipment asset ids; every preview made from a listed asset, whatever its type
 * or material, goes into the tab.
 * Unknown asset ids are skipped with a warning, and a group left without items is skipped.
 * <p>
 * If several packs have the same group file, the one of the highest-priority pack is used. Must run AFTER
 * {@link EquipmentAssetParser}, because the items are looked up among the scanned equipment. Used on the
 * client thread.
 */
public final class GroupParser {

    /** Resource folder that holds group files. */
    public static final String ROOT = "groups";

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    private static final String KEY_NAME = "name";
    private static final String KEY_ICON = "icon";
    private static final String KEY_ITEMS = "items";

    /** Icon of a group whose file names none, or names an invalid one. */
    private static final Identifier DEFAULT_ICON = Identifier.of("minecraft", "paper");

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

            ScannedItemsState.addGroup(new ScannedGroup(groupId, name, readIcon(groupId, root, resource), stacks));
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

        List<ItemStack> stacks = new ArrayList<>();
        for (String raw : JsonUtils.readStringList(items)) {
            Identifier assetId = Identifier.tryParse(raw);
            List<ItemStack> found = assetId == null ? List.of() : ScannedItemsState.equipmentOf(assetId);
            if (found.isEmpty()) {
                warn(groupId, resource, "unknown equipment asset \"" + raw + "\"");
                continue;
            }
            stacks.addAll(found);
        }
        return stacks;
    }

    private Identifier readIcon(Identifier groupId, JsonObject root, Resource resource) {
        String raw = JsonUtils.getString(root, KEY_ICON);
        if (raw == null) {
            return DEFAULT_ICON;
        }

        Identifier icon = Identifier.tryParse(raw);
        if (icon == null) {
            warn(groupId, resource, "invalid icon \"" + raw + "\"; using " + DEFAULT_ICON);
            return DEFAULT_ICON;
        }
        return icon;
    }

    private static void warn(Identifier groupId, Resource resource, String problem) {
        LOGGER.warn("Group {} from pack {}: {}", groupId, resource.getPackId(), problem);
    }
}
