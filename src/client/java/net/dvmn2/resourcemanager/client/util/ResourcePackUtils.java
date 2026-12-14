package net.dvmn2.resourcemanager.client.util;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Helpers for resource pack metadata and resource paths.
 * <p>
 * Stateless; used on the client thread.
 */
public final class ResourcePackUtils {

    /** File extension of the resources the mod reads. */
    public static final String JSON_EXTENSION = ".json";

    /**
     * Id of the built-in pack with the game's own assets. It ships a definition for every vanilla item,
     * so entries from it are never interesting.
     */
    private static final String VANILLA_PACK_ID = "vanilla";

    /** Key of the pack name stored in the {@code custom_data} component of scanned items. */
    private static final String PACK_NAME_KEY = "pack_name";

    private static final String FILE_PACK_PREFIX = "file/";
    private static final String ZIP_EXTENSION = ".zip";

    private ResourcePackUtils() {
    }

    /**
     * Turns the internal pack id of a resource (for example {@code "file/MyPack.zip"}) into a readable
     * pack name ({@code "MyPack"}).
     */
    public static String displayName(Resource resource) {
        return resource.getPackId()
                .replace(FILE_PACK_PREFIX, "")
                .replace(ZIP_EXTENSION, "");
    }

    /**
     * Returns whether the resource comes from the built-in vanilla pack.
     */
    public static boolean isVanilla(Resource resource) {
        return VANILLA_PACK_ID.equals(resource.getPackId());
    }

    /**
     * Stores the pack name in the {@code custom_data} component of the stack.
     */
    public static void tagWithPack(ItemStack stack, String packName) {
        NbtCompound customData = new NbtCompound();
        customData.putString(PACK_NAME_KEY, packName);
        stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(customData));
    }

    /**
     * Returns the last path segment of an id, for example {@code "foo"} for {@code ns:boots/foo}.
     */
    public static String fileNameOf(Identifier id) {
        String path = id.getPath();
        int slash = path.lastIndexOf('/');
        return slash >= 0 ? path.substring(slash + 1) : path;
    }

    /**
     * Converts a resource path such as {@code "items/foo/bar.json"} with root {@code "items"}
     * into the logical id {@code "ns:foo/bar"}.
     *
     * @return the logical id, or {@code null} if the path is not a JSON file under {@code root}
     */
    @Nullable
    public static Identifier toLogicalId(Identifier resourceId, String root) {
        String path = resourceId.getPath();
        if (!path.endsWith(JSON_EXTENSION)) {
            return null;
        }

        String withoutExtension = path.substring(0, path.length() - JSON_EXTENSION.length());
        if (!withoutExtension.startsWith(root)) {
            return null;
        }

        String name = withoutExtension.substring(root.length());
        if (name.startsWith("/")) {
            name = name.substring(1);
        }
        return name.isEmpty() ? null : Identifier.of(resourceId.getNamespace(), name);
    }
}
