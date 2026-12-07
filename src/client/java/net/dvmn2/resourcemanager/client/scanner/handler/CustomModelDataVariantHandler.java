package net.dvmn2.resourcemanager.client.scanner.handler;

import com.google.gson.JsonObject;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Handles {@code select} models that switch on the string values of the {@code custom_model_data}
 * component (string index 0).
 * <p>
 * Every case becomes one preview item with the first value of the case already set; the tab is
 * {@code custom_model_data}. Used on the client thread.
 */
public final class CustomModelDataVariantHandler implements ItemDefinitionHandler {

    @Override
    public boolean canHandle(JsonObject model) {
        return JsonUtils.hasStringEndingWith(model, "type", "select")
                && JsonUtils.hasStringEndingWith(model, "property", "custom_model_data")
                && JsonUtils.hasCases(model);
    }

    @Override
    public void handle(Identifier itemId, JsonObject model, Resource resource) {
        Item baseItem = Registries.ITEM.get(itemId);
        if (baseItem == Items.AIR) {
            return; // no item with this id exists
        }

        for (List<String> values : JsonUtils.readCaseValues(model)) {
            registerVariant(itemId, baseItem, values, resource);
        }
    }

    private void registerVariant(Identifier itemId, Item baseItem, List<String> values, Resource resource) {
        String primaryValue = values.getFirst();
        String uniqueKey = resource.getPackId() + ":" + itemId + ":" + primaryValue;
        if (ScannedItemsState.hasSeen(Category.CUSTOM_MODEL_DATA, uniqueKey)) {
            return;
        }
        ScannedItemsState.markSeen(Category.CUSTOM_MODEL_DATA, uniqueKey);

        ItemStack stack = new ItemStack(baseItem);
        ResourcePackUtils.tagWithPack(stack, ResourcePackUtils.displayName(resource));
        stack.set(DataComponentTypes.CUSTOM_MODEL_DATA, new CustomModelDataComponent(
                List.of(),              // floats
                List.of(),              // flags
                List.of(primaryValue),  // strings
                List.of()               // colors
        ));
        stack.set(DataComponentTypes.CUSTOM_NAME, Text.empty()
                .append(baseItem.getName())
                .append(Text.literal(" [" + String.join(", ", values) + "]"))
                .styled(style -> style.withItalic(false)));

        ScannedItemsState.add(Category.CUSTOM_MODEL_DATA, stack);
    }
}
