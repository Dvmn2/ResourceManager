package net.dvmn2.resourcemanager.client.mixin;

import net.minecraft.item.ItemGroup;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Lets the mod change the title of a creative tab after it is registered.
 * <p>
 * The title of an {@link ItemGroup} is final, and the tab registry is closed once the game has started, while
 * the titles of custom groups are only known after the resource packs are loaded. The mod therefore registers a
 * pool of tabs up front and renames them on every reload. No Fabric API event covers this.
 */
@Mixin(ItemGroup.class)
public interface ItemGroupAccessor {

    @Mutable
    @Accessor("displayName")
    void resourcemanager$setDisplayName(Text displayName);
}
