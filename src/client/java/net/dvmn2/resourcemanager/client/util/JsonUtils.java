package net.dvmn2.resourcemanager.client.util;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Defensive helpers for reading third-party item definition JSON.
 * <p>
 * Stateless; safe to call from any thread.
 */
public final class JsonUtils {

    private static final String KEY_CASES = "cases";
    private static final String KEY_WHEN = "when";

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
        List<List<String>> result = new ArrayList<>();
        if (!hasCases(model)) {
            return result;
        }
        for (JsonElement caseElement : model.getAsJsonArray(KEY_CASES)) {
            if (!caseElement.isJsonObject()) {
                continue;
            }
            JsonElement when = caseElement.getAsJsonObject().get(KEY_WHEN);
            if (when == null) {
                continue;
            }
            List<String> values = readStringList(when);
            if (!values.isEmpty()) {
                result.add(values);
            }
        }
        return result;
    }

    private static List<String> readStringList(JsonElement element) {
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
