package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Finds the keys of an entry that the game's codec did not take over. A codec skips keys it does not know without an
 * error, so a typo or a key of another version passes the check. The keys are compared with the entry after the codec
 * decoded and encoded it again, by name, so a key that moved or was written in another form is not reported, but one
 * that the codec left out because it equals its default is.
 */
final class IgnoredKeys {
    private IgnoredKeys() {
    }

    /**
     * @param input   the entry as it was written
     * @param encoded the entry as the codec writes it after reading the input
     * @return the paths of the keys of the input whose name does not occur anywhere in the encoded entry
     */
    static List<String> find(JsonElement input, JsonElement encoded) {
        Set<String> known = new HashSet<>();
        names(encoded, known);
        List<String> missing = new ArrayList<>();
        collect(input, "", known, missing);
        return missing;
    }

    private static void names(JsonElement element, Set<String> into) {
        if (element.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : element.getAsJsonObject().entrySet()) {
                into.add(e.getKey());
                names(e.getValue(), into);
            }
        } else if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(e -> names(e, into));
        }
    }

    private static void collect(JsonElement element, String path, Set<String> known, List<String> missing) {
        if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : object.entrySet()) {
                String child = path.isEmpty() ? e.getKey() : path + "." + e.getKey();
                if (known.contains(e.getKey())) {
                    collect(e.getValue(), child, known, missing);
                } else {
                    missing.add(child);
                }
            }
        } else if (element.isJsonArray()) {
            JsonArray array = element.getAsJsonArray();
            for (int i = 0; i < array.size(); i++) {
                collect(array.get(i), path + "[" + i + "]", known, missing);
            }
        }
    }
}
