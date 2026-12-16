package net.dvmn2.resourcemanager.client.scanner;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.dvmn2.resourcemanager.client.scanner.handler.CustomModelDataVariantHandler;
import net.dvmn2.resourcemanager.client.scanner.handler.CustomNameVariantHandler;
import net.dvmn2.resourcemanager.client.scanner.handler.ItemDefinitionHandler;
import net.dvmn2.resourcemanager.client.scanner.handler.ItemModelPreviewHandler;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Parses item definition JSON files (the {@code items/} folder of a resource pack) and passes the nested
 * {@code "model"} object to the first handler that recognizes it.
 * <p>
 * Handler order matters: the specific {@code select} variants (custom name, custom model data) are checked
 * first, plain models last. Used on the client thread.
 */
public final class ItemDefinitionParser {

    /** Resource folder that holds item definitions. */
    public static final String ROOT = "items";

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    private static final String KEY_MODEL = "model";

    private final PreviewComponentApplier componentApplier = new PreviewComponentApplier();

    private final List<ItemDefinitionHandler> handlers = List.of(
            new CustomNameVariantHandler(componentApplier),
            new CustomModelDataVariantHandler(componentApplier),
            new ItemModelPreviewHandler()
    );

    /**
     * Parses every resource found under one path (the same file overridden in several packs).
     *
     * @return the number of resources that could not be read or had an unexpected structure
     */
    public int parseEntry(Identifier resourceId, List<Resource> resources) {
        Identifier itemId = ResourcePackUtils.toLogicalId(resourceId, ROOT);
        if (itemId == null) {
            return 0;
        }

        int unreadable = 0;
        for (Resource resource : resources) {
            if (tryParse(itemId, resource) == ParseResult.UNREADABLE) {
                unreadable++;
            }
        }
        return unreadable;
    }

    /**
     * Parses one item definition and hands its {@code "model"} object to the first matching handler.
     *
     * @return {@link ParseResult#UNREADABLE} if the resource could not be read or had an unexpected structure
     */
    private ParseResult tryParse(Identifier itemId, Resource resource) {
        try (InputStream inputStream = resource.getInputStream();
             InputStreamReader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {

            JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();
            JsonElement model = root.get(KEY_MODEL);
            if (model == null || !model.isJsonObject()) {
                return ParseResult.OK; // a valid file without a model object: nothing to list
            }

            for (ItemDefinitionHandler handler : handlers) {
                if (handler.canHandle(model.getAsJsonObject())) {
                    handler.handle(itemId, model.getAsJsonObject(), resource);
                    break;
                }
            }
            return ParseResult.OK;
        } catch (IOException | RuntimeException ex) {
            // Boundary with third-party data: resource packs may ship invalid or unexpectedly structured
            // JSON (Gson and the handlers throw unchecked exceptions for that). One bad file must not
            // abort the whole reload, so it is skipped, counted and logged.
            LOGGER.debug("Skipping unreadable item definition {} from pack {}", itemId, resource.getPackId(), ex);
            return ParseResult.UNREADABLE;
        }
    }
}
