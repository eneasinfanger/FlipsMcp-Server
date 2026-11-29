package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.structure.Structure;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Checks entries of a datapack for what the game would refuse when the server starts: what its codecs do not accept,
 * entries and templates that are named but exist nowhere, templates without blocks, and biomes whose features cannot
 * be put in one order. The checks that only look at one entry cannot see the others of a batch that is written at
 * once, so the entries of the batch, the pack on disk and the other packs of the server count as existing.
 */
final class DatapackChecker {
    /** An entry that is about to be written or is in a pack. */
    record Entry(String path, String kind, String id, JsonElement data) {
    }

    private final EntryValidator validator;

    DatapackChecker(EntryValidator validator) {
        this.validator = validator;
    }

    /**
     * Call it on the main thread.
     *
     * @param packs the datapacks folder
     * @param pack  the pack the entries belong to
     * @return one text for each problem, empty if there is none
     */
    List<String> check(Path packs, String pack, List<Entry> entries) {
        Set<String> batch = entries.stream().map(Entry::path).collect(Collectors.toSet());
        List<String> problems = new ArrayList<>();
        for (Entry entry : entries) {
            validator.check(entry.kind(), entry.data()).ifPresent(message -> {
                var missing = DatapackIssues.missing(message);
                if (missing.isEmpty()) {
                    problems.add(entry.path() + " is not accepted by the game: " + message);
                } else if (!exists(packs, batch, missing.get())) {
                    problems.add(entry.path() + " refers to " + missing.get().id() + " (" + missing.get().registry()
                        + "), which is in no datapack and is not loaded");
                }
            });
            if (entry.kind().equals("worldgen/template_pool")) {
                for (String location : PackJson.locations(entry.data())) {
                    templateProblem(packs, location).ifPresent(p -> problems.add(entry.path() + ": " + p));
                }
            }
        }
        featureCycle(packs.resolve(pack), entries, batch).ifPresent(problems::add);
        return problems;
    }

    /**
     * What this check could not tell, so that a clean result is not taken for more than it is. Call it on the main
     * thread.
     *
     * @return the notes to show beside the result, empty if every entry was parsed and nothing was skipped
     */
    List<String> notes(List<Entry> entries) {
        List<String> notes = new ArrayList<>();
        Set<String> unchecked = new TreeSet<>();
        for (Entry entry : entries) {
            if (!validator.covers(entry.kind())) {
                unchecked.add(entry.kind());
                continue;
            }
            List<String> ignored = validator.ignoredKeys(entry.kind(), entry.data());
            if (!ignored.isEmpty()) {
                notes.add(entry.path() + ": the game skipped these keys without an error: "
                    + String.join(", ", ignored) + ". Misspelled, from another version or equal to their default.");
            }
        }
        if (!unchecked.isEmpty()) {
            notes.add("Not parsed by the game (a mistake only shows when it is loaded, after a reload or a restart): "
                + String.join(", ", unchecked) + ".");
        }
        if (entries.stream().anyMatch(e -> validator.covers(e.kind()))) {
            notes.add("Parsed with the codecs of this server (Minecraft " + Bukkit.getMinecraftVersion() + ").");
        }
        return notes;
    }

    private Optional<String> featureCycle(Path folder, List<Entry> entries, Set<String> batch) {
        Map<String, List<List<String>>> biomes = new LinkedHashMap<>();
        try (Stream<Path> walk = Files.exists(folder) ? Files.walk(folder) : Stream.empty()) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                String path = folder.relativize(file).toString().replace('\\', '/');
                var parsed = DatapackKinds.parse(path);
                if (parsed.isPresent() && parsed.get().kind().equals("worldgen/biome") && !batch.contains(path)) {
                    JsonElement json = JsonParser.parseString(Files.readString(file));
                    if (json.isJsonObject()) {
                        biomes.put(parsed.get().id(), PackJson.biomeFeatures(json.getAsJsonObject()));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            return Optional.empty();
        }
        for (Entry entry : entries) {
            if (entry.kind().equals("worldgen/biome") && entry.data().isJsonObject()) {
                biomes.put(entry.id(), PackJson.biomeFeatures(entry.data().getAsJsonObject()));
            }
        }
        return FeatureOrder.findCycle(biomes).map(c -> "The features of the biomes of '" + folder.getFileName()
            + "' cannot be put in one order, which stops the server from starting. Biomes list the same features in "
            + "opposite order, " + c);
    }

    /** Whether a file is among the entries or in any pack of the folder. */
    private static boolean exists(Path packs, Set<String> batch, DatapackIssues.Missing missing) {
        try {
            String path = DatapackKinds.path(missing.registry(), missing.id());
            return batch.contains(path) || find(packs, path) != null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static Path find(Path packs, String path) {
        try (Stream<Path> folders = Files.list(packs)) {
            return folders.map(f -> f.resolve(path)).filter(Files::isRegularFile).findFirst().orElse(null);
        } catch (IOException e) {
            return null;
        }
    }

    private Optional<String> templateProblem(Path packs, String id) {
        String path;
        try {
            path = DatapackKinds.path(DatapackKinds.STRUCTURE, id.contains(":") ? id : "minecraft:" + id);
        } catch (IllegalArgumentException e) {
            return Optional.of("the template '" + id + "' is not a valid id");
        }
        try {
            Path file = find(packs, path);
            Structure structure = file != null ? Bukkit.getStructureManager().loadStructure(file.toFile())
                : Bukkit.getStructureManager().loadStructure(NamespacedKey.fromString(id));
            if (structure == null) {
                return Optional.of("the template '" + id + "' does not exist");
            }
            return StructureBlocks.solid(structure) == 0
                ? Optional.of("the template '" + id + "' has no block but air")
                : Optional.empty();
        } catch (IOException | RuntimeException e) {
            return Optional.of("the template '" + id + "' does not exist or cannot be read");
        }
    }
}
