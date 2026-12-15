package net.dvmn2.resourcemanager.client.scanner.handler;

import com.google.gson.JsonObject;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.resource.Resource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Handles plain {@code model} item definitions, which point to one concrete model without select logic.
 * <p>
 * Each unique definition becomes a paper item with the {@code item_model} component set, so the model of a
 * resource pack can be seen even when no real item uses it; the tab is {@code item_model}. Definitions
 * from the vanilla pack are skipped, otherwise the tab would list about a thousand default items. The preview
 * is also indexed by the model of the definition, so a group can list it by model id. Used on the client thread.
 */
public final class ItemModelPreviewHandler implements ItemDefinitionHandler {

    private static final String KEY_MODEL = "model";

    @Override
    public boolean canHandle(JsonObject model) {
        return JsonUtils.hasStringEndingWith(model, "type", "model") && model.has(KEY_MODEL);
    }

    @Override
    public void handle(Identifier itemId, JsonObject model, Resource resource) {
        if (ResourcePackUtils.isVanilla(resource)) {
            return;
        }
        if (ScannedItemsState.hasSeen(Category.ITEM_MODEL, itemId.toString())) {
            return;
        }
        ScannedItemsState.markSeen(Category.ITEM_MODEL, itemId.toString());

        // The item_model component must reference the item definition id (assets/<ns>/items/<path>.json),
        // not the model path stored inside that definition. The client looks the definition up by this id;
        // with a model path it finds nothing and renders the black-and-purple missing-model placeholder.
        ItemStack stack = new ItemStack(Items.PAPER);
        ResourcePackUtils.tagWithPack(stack, ResourcePackUtils.displayName(resource));
        stack.set(DataComponentTypes.ITEM_MODEL, itemId);
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(ResourcePackUtils.fileNameOf(itemId).replace('_', ' '))
                .styled(style -> style.withItalic(false)));

        String rawModelId = JsonUtils.getString(model, KEY_MODEL);
        Identifier modelId = rawModelId == null ? null : Identifier.tryParse(rawModelId);
        if (modelId == null) {
            ScannedItemsState.add(Category.ITEM_MODEL, stack);
        } else {
            ScannedItemsState.addIndexed(Category.ITEM_MODEL, modelId, stack);
        }
    }
}
