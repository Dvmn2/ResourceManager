package net.dvmn2.resourcemanager.client.scanner.handler;

import com.google.gson.JsonObject;
import net.minecraft.resource.Resource;
import net.minecraft.util.Identifier;

/**
 * Handles one shape of the {@code "model"} object of an item definition JSON.
 * <p>
 * Each implementation produces the entries of one creative inventory tab. Used on the client thread.
 */
public interface ItemDefinitionHandler {

    /**
     * Returns whether the shape of the {@code "model"} object belongs to this handler.
     */
    boolean canHandle(JsonObject model);

    /**
     * Extracts entries from a matching {@code "model"} object and adds them to the scan state.
     *
     * @param itemId   id of the base item, derived from the file path under {@code items/}
     * @param model    the {@code "model"} object
     * @param resource the resource the file was read from (its pack id is used for duplicate detection)
     */
    void handle(Identifier itemId, JsonObject model, Resource resource);
}
