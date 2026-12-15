package net.dvmn2.resourcemanager.client.state;

import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Icon of a custom creative tab.
 * <p>
 * The icon is always a paper stack: {@code model} goes into its {@code item_model} component, so any item
 * definition can be shown. When {@code customModelData} is set it goes into the first string of the
 * {@code custom_model_data} component, so a variant selected by it (for example one of a vanilla apple) is
 * shown. Immutable; used on the client thread.
 *
 * @param model           id of the item definition to render
 * @param customModelData first custom model data string, or {@code null} for none
 */
public record GroupIcon(Identifier model, @Nullable String customModelData) {
}
