package net.dvmn2.resourcemanager.client.scanner;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import net.dvmn2.resourcemanager.client.util.JsonUtils;
import net.dvmn2.resourcemanager.client.util.ModConstants;
import net.minecraft.component.ComponentType;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.BuiltinRegistries;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryOps;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Sets on a preview item the components that a nested {@code select} on {@code minecraft:component} needs.
 * <p>
 * A case of a {@code custom_model_data} or {@code custom_name} select may hold another select that switches
 * on a component, for example {@code potion_contents}. A preview with only the outer component matches none
 * of the inner cases and shows the fallback model. This class follows the same path as
 * {@link JsonUtils#findModelId}: it takes the first case of every nested component select on the way to the
 * first model, parses the first {@code when} value of that case with the codec of the component, and sets the
 * result on the stack. The preview then shows the model that the index of the case points at.
 * <p>
 * Registry entries in a value are resolved against the built-in registries, because the scan runs before any
 * world is joined. A component whose value needs a dynamic registry (for example enchantments) cannot be
 * parsed then; it is skipped with a warning and the preview keeps the old look. Used on the client thread.
 */
public final class PreviewComponentApplier {

    private static final Logger LOGGER = LoggerFactory.getLogger(ModConstants.MOD_ID);

    private static final String KEY_MODEL = "model";
    private static final String KEY_CASES = "cases";
    private static final String KEY_WHEN = "when";
    private static final String KEY_COMPONENT = "component";

    /**
     * One component value a case of a nested select asks for.
     *
     * @param componentId id of the component, as written in the item definition
     * @param value       the first {@code when} value of the case, as written in the item definition
     */
    private record Requirement(String componentId, JsonElement value) {
    }

    /** Created on first use: building the built-in registry lookup is costly and most packs never need it. */
    @Nullable
    private RegistryOps<JsonElement> ops;
    private boolean opsFailed;

    /**
     * Sets the components required by the nested component selects of a case on the stack.
     * <p>
     * Call it before the components of the variant itself are set, so those win on a clash. Does nothing when
     * the case has no nested component select. A component that cannot be applied is logged as a warning and
     * skipped.
     *
     * @param stack     the preview stack to change
     * @param itemId    id of the item definition, used in log messages
     * @param caseModel the {@code model} element of the case, or {@code null} if the case has none
     */
    public void apply(ItemStack stack, Identifier itemId, @Nullable JsonElement caseModel) {
        for (Requirement requirement : find(caseModel, List.of()).orElse(List.of())) {
            applyRequirement(stack, itemId, requirement);
        }
    }

    // ---------- Finding the requirements ----------

    /**
     * Searches depth first in file order, like {@link JsonUtils#findModelId}, and collects the requirements of
     * the component selects passed on the way to the first model.
     *
     * @return the requirements on the path to the first model, empty if the element holds no model
     */
    private static Optional<List<Requirement>> find(@Nullable JsonElement element, List<Requirement> path) {
        if (element == null) {
            return Optional.empty();
        }
        if (element.isJsonArray()) {
            return findInArray(element.getAsJsonArray(), path);
        }
        if (!element.isJsonObject()) {
            return Optional.empty();
        }

        JsonObject object = element.getAsJsonObject();
        if (JsonUtils.getString(object, KEY_MODEL) != null) {
            return Optional.of(path);
        }

        boolean componentSelect = isComponentSelect(object);
        for (Map.Entry<String, JsonElement> member : object.entrySet()) {
            Optional<List<Requirement>> found = componentSelect && KEY_CASES.equals(member.getKey())
                    ? findInCases(object, member.getValue(), path)
                    : find(member.getValue(), path);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private static Optional<List<Requirement>> findInArray(JsonArray array, List<Requirement> path) {
        for (JsonElement item : array) {
            Optional<List<Requirement>> found = find(item, path);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    /**
     * Searches the cases of a component select; every case adds the first value of its {@code when} to the
     * path of the models inside it.
     */
    private static Optional<List<Requirement>> findInCases(JsonObject select, JsonElement cases,
                                                           List<Requirement> path) {
        String componentId = JsonUtils.getString(select, KEY_COMPONENT);
        if (componentId == null || !cases.isJsonArray()) {
            return Optional.empty();
        }

        for (JsonElement caseElement : cases.getAsJsonArray()) {
            if (!caseElement.isJsonObject()) {
                continue;
            }
            JsonObject caseObject = caseElement.getAsJsonObject();
            List<Requirement> casePath = path;
            JsonElement value = firstValue(caseObject.get(KEY_WHEN));
            if (value != null) {
                casePath = new ArrayList<>(path);
                casePath.add(new Requirement(componentId, value));
            }

            Optional<List<Requirement>> found = find(caseObject.get(KEY_MODEL), casePath);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private static boolean isComponentSelect(JsonObject object) {
        return JsonUtils.hasStringEndingWith(object, "type", "select")
                && JsonUtils.hasStringEndingWith(object, "property", "component")
                && JsonUtils.getString(object, KEY_COMPONENT) != null
                && JsonUtils.hasCases(object);
    }

    /**
     * Returns the first {@code when} value: {@code when} is a list of values or a single value, as in the game.
     *
     * @return the value, or {@code null} if {@code when} is missing or an empty list
     */
    @Nullable
    private static JsonElement firstValue(@Nullable JsonElement when) {
        if (when == null || !when.isJsonArray()) {
            return when;
        }
        JsonArray values = when.getAsJsonArray();
        return values.isEmpty() ? null : values.get(0);
    }

    // ---------- Applying a requirement ----------

    private void applyRequirement(ItemStack stack, Identifier itemId, Requirement requirement) {
        Identifier componentId = Identifier.tryParse(requirement.componentId());
        ComponentType<?> type = componentId == null ? null : Registries.DATA_COMPONENT_TYPE.get(componentId);
        if (type == null || type.getCodec() == null) {
            LOGGER.warn("Item definition {}: component {} is unknown or cannot be set from a definition, "
                    + "the preview is shown without it.", itemId, requirement.componentId());
            return;
        }
        setComponent(stack, itemId, type, requirement);
    }

    private <T> void setComponent(ItemStack stack, Identifier itemId, ComponentType<T> type,
                                  Requirement requirement) {
        Codec<T> codec = type.getCodec();
        RegistryOps<JsonElement> registryOps = getOps();
        if (codec == null || registryOps == null) {
            return;
        }

        DataResult<T> result = codec.parse(registryOps, requirement.value());
        T parsed = result.result().orElse(null);
        if (parsed == null) {
            LOGGER.warn("Item definition {}: value {} of component {} cannot be read ({}), "
                            + "the preview is shown without it.", itemId, requirement.value(),
                    requirement.componentId(), result.error().map(DataResult.Error::message).orElse("unknown error"));
            return;
        }
        stack.set(type, parsed);
    }

    /**
     * Returns the ops that read registry entries from the built-in registries.
     *
     * @return the ops, or {@code null} if they could not be created; that is logged once
     */
    @Nullable
    private RegistryOps<JsonElement> getOps() {
        if (ops == null && !opsFailed) {
            try {
                ops = RegistryOps.of(JsonOps.INSTANCE, BuiltinRegistries.createWrapperLookup());
            } catch (RuntimeException e) {
                // Boundary: a failure here must not stop the scan; the previews just keep the old look.
                opsFailed = true;
                LOGGER.warn("Cannot create the registry lookup; components of nested selects are not set.", e);
            }
        }
        return ops;
    }
}
