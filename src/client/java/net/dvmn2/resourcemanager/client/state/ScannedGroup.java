package net.dvmn2.resourcemanager.client.state;

import net.minecraft.item.ItemStack;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * One custom creative tab defined by a {@code groups/<id>.json} file of a resource pack.
 * <p>
 * Immutable; used on the client thread.
 *
 * @param id     id of the group, derived from the file path
 * @param name   title of the tab
 * @param icon   id of the item model shown as the tab icon (a vanilla item id works)
 * @param stacks preview items of the tab, never empty
 */
public record ScannedGroup(Identifier id, String name, Identifier icon, List<ItemStack> stacks) {

    public ScannedGroup {
        stacks = List.copyOf(stacks);
    }
}
