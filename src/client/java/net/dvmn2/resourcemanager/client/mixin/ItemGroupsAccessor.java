package net.dvmn2.resourcemanager.client.mixin;

import net.minecraft.item.ItemGroup;
import net.minecraft.item.ItemGroups;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/**
 * Lets the mod rebuild all creative tabs the way the game does it when the display context changes.
 * <p>
 * Fabric API lays the tabs out (pages, rows, columns, hidden tabs last) in a hook at the end of
 * {@code ItemGroups.updateEntries}. Calling {@code ItemGroup.updateEntries} on single tabs skips that hook,
 * so after a resource reload a tab that lost its entries would only disappear and the others would stay
 * where they were. {@code ItemGroups.updateDisplayContext} cannot be used instead: it does nothing while the
 * context is unchanged, and a resource reload does not change it.
 */
@Mixin(ItemGroups.class)
public interface ItemGroupsAccessor {

    /**
     * Rebuilds the entries of every tab and lays the tabs out again.
     *
     * @param context display context of the current world
     */
    @Invoker("updateEntries")
    static void resourcemanager$updateEntries(ItemGroup.DisplayContext context) {
        throw new AssertionError("Replaced by Mixin");
    }
}
