package net.dvmn2.resourcemanager.client.scanner.handler;

import com.google.gson.JsonObject;
import net.dvmn2.resourcemanager.client.scanner.PreviewComponentApplier;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState;
import net.dvmn2.resourcemanager.client.state.ScannedItemsState.Category;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.JsonUtils.SelectCase;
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
 * becomes its own preview item with that name already set; the tab is {@code custom_name}. Components that a
 * nested component select of the case needs are set as well, see {@link PreviewComponentApplier}. Used on the
 * client thread.
 */
public final class CustomNameVariantHandler implements ItemDefinitionHandler {

    private final PreviewComponentApplier componentApplier;

    public CustomNameVariantHandler(PreviewComponentApplier componentApplier) {
        this.componentApplier = componentApplier;
    }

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

        for (SelectCase selectCase : JsonUtils.readCases(model)) {
            registerVariant(itemId, baseItem, selectCase, resource);
        }
    }

    private void registerVariant(Identifier itemId, Item baseItem, SelectCase selectCase, Resource resource) {
        List<String> names = selectCase.values();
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
            componentApplier.apply(stack, itemId, selectCase.model());
            ResourcePackUtils.tagWithPack(stack, packName);
            stack.set(DataComponentTypes.CUSTOM_NAME, Text.literal(name));
            ScannedItemsState.add(Category.CUSTOM_NAME, stack);
        }
    }
}
