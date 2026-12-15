package net.dvmn2.resourcemanager.client.scanner.handler;

import com.google.gson.JsonObject;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.ResourcePackUtils;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * Handles {@code select} models that switch on the {@code minecraft:custom_name} component.
 * <p>
 * Resource packs use this to change an item's look by the name given in an anvil. Every name of every case
 * becomes its own preview item with that name already set; the tab is {@code custom_name}. Used on the client
 * thread.
 */
public final class CustomNameVariantHandler implements ItemDefinitionHandler {

    @Override
    public boolean canHandle(JsonObject model) {
        return JsonUtils.hasStringEndingWith(model, "type", "select")
                && JsonUtils.hasStringEndingWith(model, "property", "component")
                && JsonUtils.hasStringEndingWith(model, "component", "custom_name")
                && JsonUtils.hasCases(model);
    }

    @Override
    public void handle(Identifier itemId, JsonObject model, Resource resource) {
        Item baseItem = Registries.ITEM.get(itemId);
        if (baseItem == Items.AIR) {
            return; // no item with this id exists
        }

        for (List<String> names : JsonUtils.readCaseValues(model)) {
            registerVariant(itemId, baseItem, names, resource);
        }
    }

    private void registerVariant(Identifier itemId, Item baseItem, List<String> names, Resource resource) {
        String uniqueKey = resource.getPackId() + ":" + itemId + ":" + names.getFirst();
        if (ScannedItemsState.hasSeen(Category.CUSTOM_NAME, uniqueKey)) {
            return;
        }
        ScannedItemsState.markSeen(Category.CUSTOM_NAME, uniqueKey);

        // Every synonym gets its own item: the player must type the exact string in the anvil,
        // so showing each one lists all names that work.
        String packName = ResourcePackUtils.displayName(resource);
        for (String name : names) {
            ItemStack stack = new ItemStack(baseItem);
            ResourcePackUtils.tagWithPack(stack, packName);
            stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name));
            ScannedItemsState.add(Category.CUSTOM_NAME, stack);
        }
    }
}
