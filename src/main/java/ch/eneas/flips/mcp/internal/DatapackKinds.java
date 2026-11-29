package ch.eneas.flips.mcp.internal;

import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/**
 * The kinds of files a datapack can have and the paths they get. A client names a kind and an id, never a path.
 */
final class DatapackKinds {
    static final String FUNCTION = "function";
    static final String STRUCTURE = "structure";
    private static final String TAGS = "tags/";
    private static final int MAX_ID_LENGTH = 120;
    private static final Pattern NAMESPACE = Pattern.compile("[a-z0-9_.-]+");
    private static final Pattern PATH = Pattern.compile("[a-z0-9_.-]+(/[a-z0-9_.-]+)*");

    /** Folders with one JSON file per entry, named like the folders of this server version. */
    static final Set<String> JSON = sorted(
        "advancement", "recipe", "loot_table", "predicate", "item_modifier", "enchantment", "enchantment_provider",
        "damage_type", "painting_variant", "jukebox_song", "trim_material", "trim_pattern", "banner_pattern",
        "wolf_variant", "instrument", "chat_type", "cat_variant", "frog_variant", "pig_variant", "cow_variant",
        "chicken_variant", "dimension", "dimension_type", "dialog",
        "worldgen/biome", "worldgen/configured_feature", "worldgen/placed_feature", "worldgen/configured_carver",
        "worldgen/density_function", "worldgen/noise", "worldgen/noise_settings", "worldgen/processor_list",
        "worldgen/template_pool", "worldgen/structure", "worldgen/structure_set", "worldgen/world_preset",
        "worldgen/flat_level_generator_preset", "worldgen/multi_noise_biome_source_parameter_list");

    /** What a tag lists, the folder is {@code tags/<type>}. */
    static final Set<String> TAG_TYPES = sorted(
        "block", "item", "fluid", "entity_type", "game_event", "function", "damage_type", "enchantment", "instrument",
        "painting_variant", "banner_pattern", "point_of_interest_type", "cat_variant",
        "worldgen/biome", "worldgen/structure", "worldgen/flat_level_generator_preset", "worldgen/world_preset");

    private DatapackKinds() {
    }

    /**
     * @param kind a name of {@link #JSON}, {@link #FUNCTION}, {@link #STRUCTURE} or {@code tags/<type>}
     * @return the path of the entry below the datapack folder
     * @throws IllegalArgumentException with a message for the client if the kind or the id is invalid
     */
    static String path(String kind, String id) {
        String extension;
        if (JSON.contains(kind) || kind.startsWith(TAGS) && TAG_TYPES.contains(kind.substring(TAGS.length()))) {
            extension = ".json";
        } else if (kind.equals(FUNCTION)) {
            extension = ".mcfunction";
        } else if (kind.equals(STRUCTURE)) {
            extension = ".nbt";
        } else {
            throw new IllegalArgumentException("Unknown kind '" + kind + "', use one of " + String.join(", ", JSON)
                + ", " + FUNCTION + ", " + STRUCTURE + " or tags/<" + String.join("|", TAG_TYPES) + ">");
        }
        int colon = id.indexOf(':');
        if (id.length() > MAX_ID_LENGTH || colon < 1 || !NAMESPACE.matcher(id.substring(0, colon)).matches()
            || !PATH.matcher(id.substring(colon + 1)).matches() || id.contains("..")) {
            throw new IllegalArgumentException("The id '" + id + "' must look like my_pack:folder/name, in lower "
                + "case, with a-z, 0-9, _, ., - and / between the parts");
        }
        return "data/" + id.substring(0, colon) + "/" + kind + "/" + id.substring(colon + 1) + extension;
    }

    /** A JSON entry of a pack, found from its path. */
    record Entry(String kind, String id) {
    }

    /**
     * @param path a path below the datapack folder, like {@code data/my_pack/worldgen/biome/ember.json}
     * @return the kind and the id of the entry, or empty if the path is not a JSON entry of one of {@link #JSON}
     */
    static java.util.Optional<Entry> parse(String path) {
        String[] parts = path.split("/", 3);
        if (parts.length < 3 || !parts[0].equals("data") || !path.endsWith(".json")) {
            return java.util.Optional.empty();
        }
        String rest = parts[2].substring(0, parts[2].length() - ".json".length());
        return JSON.stream().filter(k -> rest.startsWith(k + "/")).max(java.util.Comparator.comparingInt(String::length))
            .map(k -> new Entry(k, parts[1] + ":" + rest.substring(k.length() + 1)));
    }

    private static Set<String> sorted(String... names) {
        return Collections.unmodifiableSet(new TreeSet<>(Set.of(names)));
    }
}
