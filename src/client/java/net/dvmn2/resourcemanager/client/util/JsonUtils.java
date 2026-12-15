package net.dvmn2.resourcemanager.client.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Defensive helpers for reading third-party resource pack JSON.
 * <p>
 * Stateless; safe to call from any thread.
 */
public final class JsonUtils {

    private static final String KEY_CASES = "cases";
    private static final String KEY_WHEN = "when";
    private static final String KEY_MODEL = "model";

    /**
     * One case of a {@code select} model.
     *
     * @param values  the {@code when} values of the case, never empty
     * @param modelId id of the first model the case shows (see {@link #findModelId}), or {@code null} if the
     *                case shows none
     */
    public record SelectCase(List<String> values, @Nullable String modelId) {

        public SelectCase {
            values = List.copyOf(values);
        }
    }

    private JsonUtils() {
    }

    /**
     * Checks that {@code object[key]} is a string ending with {@code suffix}.
     *
     * @return {@code false} when the key is missing or is not a primitive
     */
    public static boolean hasStringEndingWith(JsonObject object, String key, String suffix) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsString().endsWith(suffix);
    }

    /**
     * Reads {@code object[key]} as a string.
     *
     * @return the string, or {@code null} when the key is missing or is not a primitive
     */
    @Nullable
    public static String getString(JsonObject object, String key) {
        JsonElement element = object.get(key);
        return element != null && element.isJsonPrimitive() ? element.getAsString() : null;
    }

    /**
     * Checks that the {@code select} model has a {@code cases} array.
     */
    public static boolean hasCases(JsonObject model) {
        JsonElement cases = model.get(KEY_CASES);
        return cases != null && cases.isJsonArray();
    }

    /**
     * Reads the {@code when} values of every case of a {@code select} model.
     * <p>
     * {@code when} may be a single string or an array of strings; cases without usable values are skipped.
     *
     * @return one non-empty list of values per usable case, in file order
     */
    public static List<List<String>> readCaseValues(JsonObject model) {
        return readCases(model).stream().map(SelectCase::values).toList();
    }

    /**
     * Reads every case of a {@code select} model: its {@code when} values and the first model it shows.
     * <p>
     * Cases without usable {@code when} values are skipped.
     *
     * @return one entry per usable case, in file order
     */
    public static List<SelectCase> readCases(JsonObject model) {
        List<SelectCase> result = new ArrayList<>();
        if (!hasCases(model)) {
            return result;
        }
        for (JsonElement caseElement : model.getAsJsonArray(KEY_CASES)) {
            if (!caseElement.isJsonObject()) {
                continue;
            }
            JsonObject object = caseElement.getAsJsonObject();
            JsonElement when = object.get(KEY_WHEN);
            if (when == null) {
                continue;
            }
            List<String> values = readStringList(when);
            if (!values.isEmpty()) {
                result.add(new SelectCase(values, findModelId(object.get(KEY_MODEL))));
            }
        }
        return result;
    }

    /**
     * Finds the first model id in a (possibly nested) item model: the {@code model} string of the first
     * {@code minecraft:model} node in file order. Nested {@code select}, {@code range_dispatch} and
     * {@code condition} nodes are searched depth first.
     *
     * @return the model id, or {@code null} if the element contains none
     */
    @Nullable
    public static String findModelId(@Nullable JsonElement element) {
        if (element == null) {
            return null;
        }
        if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                String found = findModelId(item);
                if (found != null) {
                    return found;
                }
            }
            return null;
        }
        if (!element.isJsonObject()) {
            return null;
        }

        JsonObject object = element.getAsJsonObject();
        String direct = getString(object, KEY_MODEL);
        if (direct != null) {
            return direct;
        }
        for (Map.Entry<String, JsonElement> member : object.entrySet()) {
            String found = findModelId(member.getValue());
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    /**
     * Reads a single string or an array of strings; items that are not strings are skipped.
     *
     * @return the values in file order, empty if the element holds none
     */
    public static List<String> readStringList(JsonElement element) {
        List<String> values = new ArrayList<>();
        if (element.isJsonArray()) {
            for (JsonElement item : element.getAsJsonArray()) {
                if (item.isJsonPrimitive()) {
                    values.add(item.getAsString());
                }
            }
        } else if (element.isJsonPrimitive()) {
            values.add(element.getAsString());
        }
        return values;
    }
}
