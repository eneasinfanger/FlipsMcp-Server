package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Reads the parts of the JSON of datapack entries that the checks look at.
 */
final class PackJson {
    private PackJson() {
    }

    /** The values of every {@code location} key anywhere in the JSON that is a string: the templates of a pool. */
    static Set<String> locations(JsonElement json) {
        Set<String> found = new LinkedHashSet<>();
        collect(json, found);
        return found;
    }

    private static void collect(JsonElement json, Set<String> found) {
        if (json.isJsonObject()) {
            for (Map.Entry<String, JsonElement> e : json.getAsJsonObject().entrySet()) {
                if (e.getKey().equals("location") && e.getValue().isJsonPrimitive()
                    && e.getValue().getAsJsonPrimitive().isString()) {
                    found.add(e.getValue().getAsString());
                } else {
                    collect(e.getValue(), found);
                }
            }
        } else if (json.isJsonArray()) {
            json.getAsJsonArray().forEach(e -> collect(e, found));
        }
    }

    /**
     * The features of a biome for each generation step. A step can be a list or a single id, and tags ({@code #...})
     * are left out because their order is not known.
     */
    static List<List<String>> biomeFeatures(JsonObject biome) {
        List<List<String>> steps = new ArrayList<>();
        if (!biome.has("features") || !biome.get("features").isJsonArray()) {
            return steps;
        }
        for (JsonElement step : biome.getAsJsonArray("features")) {
            List<String> features = new ArrayList<>();
            JsonArray list = step.isJsonArray() ? step.getAsJsonArray() : new JsonArray();
            if (step.isJsonPrimitive()) {
                list.add(step);
            }
            for (JsonElement feature : list) {
                if (feature.isJsonPrimitive() && feature.getAsJsonPrimitive().isString()
                    && !feature.getAsString().startsWith("#")) {
                    features.add(feature.getAsString());
                }
            }
            steps.add(features);
        }
        return steps;
    }
}
