package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * The worlds created through the tools. Bukkit does not load worlds with a plugin generator on its own, so they are
 * stored here and created again when the plugin starts.
 */
final class WorldRegistry {
    private final Path file;
    private final Map<String, Entry> entries = new TreeMap<>();

    WorldRegistry(Path file) {
        this.file = file;
        load();
    }

    synchronized Optional<Entry> get(String name) {
        return Optional.ofNullable(entries.get(name));
    }

    synchronized List<Entry> all() {
        return List.copyOf(entries.values());
    }

    synchronized void put(Entry entry) {
        entries.put(entry.name(), entry);
        save();
    }

    synchronized void remove(String name) {
        entries.remove(name);
        save();
    }

    private void load() {
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            JsonObject root = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            for (JsonElement e : root.getAsJsonArray("worlds")) {
                JsonObject o = e.getAsJsonObject();
                Entry entry = new Entry(
                    o.get("name").getAsString(),
                    o.get("generator").getAsString(),
                    o.get("environment").getAsString(),
                    o.get("world_type").getAsString(),
                    o.get("seed").getAsLong(),
                    o.getAsJsonObject("spec"),
                    o.get("autoload").getAsBoolean()
                );
                entries.put(entry.name(), entry);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private void save() {
        JsonArray worlds = new JsonArray();
        for (Entry entry : entries.values()) {
            JsonObject o = new JsonObject();
            o.addProperty("name", entry.name());
            o.addProperty("generator", entry.generator());
            o.addProperty("environment", entry.environment());
            o.addProperty("world_type", entry.worldType());
            o.addProperty("seed", entry.seed());
            o.add("spec", entry.spec());
            o.addProperty("autoload", entry.autoload());
            worlds.add(o);
        }
        JsonObject root = new JsonObject();
        root.add("worlds", worlds);
        try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(file, root.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    record Entry(String name, String generator, String environment, String worldType, long seed, JsonObject spec,
                 boolean autoload) {
        Entry withAutoload(boolean value) {
            return new Entry(name, generator, environment, worldType, seed, spec, value);
        }
    }
}
