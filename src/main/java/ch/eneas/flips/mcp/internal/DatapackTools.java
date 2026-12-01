package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.papermc.paper.datapack.Datapack;
import io.papermc.paper.datapack.DatapackManager;
import io.papermc.paper.datapack.DatapackSource;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.structure.Structure;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Datapacks of the main world. A client never writes a file: it names a kind and an id and the server picks the path
 * and writes the content (see {@link DatapackKinds}). Content that is loaded when the server starts (biomes, dimension
 * types, noise settings, structures) is only read after a restart, a reload does not pick it up.
 */
final class DatapackTools implements ToolProvider {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Pattern TAG_VALUE = Pattern.compile("#?([a-z0-9_.-]+:)?[a-z0-9_.-]+(/[a-z0-9_.-]+)*");
    private static final String MARKER = ".flipsmcp";
    private static final int MAX_ENTRIES = 100;
    private static final int MAX_FILE_BYTES = 256 * 1024;
    private static final int MAX_LISTED = 500;
    /** Newer pack formats are declared with min_format and max_format, the server refuses a pack_format above this. */
    private static final int LAST_SINGLE_FORMAT = 81;

    private final MainThread mainThread;
    private final CommandPolicy policy;
    private final long maxStructureBlocks;
    private final DatapackChecker checker;

    DatapackTools(MainThread mainThread, CommandPolicy policy, long maxStructureBlocks, EntryValidator validator) {
        this.mainThread = mainThread;
        this.policy = policy;
        this.maxStructureBlocks = maxStructureBlocks;
        this.checker = new DatapackChecker(validator);
    }

    /** A file the server writes: its path in the pack and its text, and the commands if it is a function. */
    private record PackFile(String path, String content, List<String> commands, String kind, JsonObject data) {
    }

    /**
     * A function of a datapack runs commands with the permissions of the server, so the files have to pass the same
     * rules as a command of run_command: no blocked content in any file and only allowed commands in a function.
     * Call it on the main thread.
     */
    private void screen(PackFile file) {
        try {
            String blocked = policy.blockedContent(file.content());
            if (blocked != null) {
                throw new IllegalArgumentException("It contains '" + blocked + "', which is blocked");
            }
            for (String command : file.commands()) {
                CommandPolicy.Decision decision = policy.check(command, CommandNames::of);
                if (!decision.allowed()) {
                    throw new IllegalArgumentException("A command is not allowed (" + decision.reason() + "): "
                        + command);
                }
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("File '" + file.path() + "': " + e.getMessage());
        }
    }

    @Override
    public List<McpTool> tools() {
        String packProperties = """
            "pack":{"type":"string","pattern":"^[a-z0-9_]{1,32}$","description":"The folder name of the pack. It is \
            created by the first call, and only packs made by these tools can be changed."},
            "description":{"type":"string","description":"Only used when the call creates the pack"}""";
        String kinds = DatapackKinds.JSON.stream().map(k -> "\"" + k + "\"").collect(Collectors.joining(","));
        String tagTypes = DatapackKinds.TAG_TYPES.stream().map(k -> "\"" + k + "\"").collect(Collectors.joining(","));
        String after = " Then call reload_datapacks. Worldgen and dimension content is only read after a server "
            + "restart.";
        return List.of(
            new McpTool("list_datapacks", "Lists the datapacks of the server with their name, whether they are enabled, "
                + "whether they fit this version and their description. Packs from the datapacks folder of the main "
                + "world are called 'file/<folder>'.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::list),
            new McpTool("datapack_put", "Adds data-driven entries to a datapack: you give the kind (a folder like "
                + "worldgen/biome, dimension_type, loot_table, recipe or advancement), the id (my_pack:name) and the "
                + "entry as a JSON object, the server writes the file with the right path and a pack.mcmeta that "
                + "matches this server version. An entry with the same id is replaced. Use datapack_put_function for "
                + "functions and datapack_put_tag for tags. Worldgen and dimension entries are parsed with the codecs of this running server and refused with nothing written if it would not accept them; the result lists what could not be checked (see datapack_validate). Files may not contain blocked content (command blocks "
                + "and so on, see the config)." + after,
                schema("""
                    {"type":"object","properties":{
                      %s,
                      "entries":{"type":"array","minItems":1,"maxItems":%d,"items":{"type":"object","properties":{
                        "kind":{"type":"string","enum":[%s]},
                        "id":{"type":"string","description":"For example my_pack:ember_wastes"},
                        "data":{"type":"object","description":"The content of the entry, as the game reads it"}
                      },"required":["kind","id","data"]}}
                    },"required":["pack","entries"]}""".formatted(packProperties, MAX_ENTRIES, kinds)), this::put),
            new McpTool("datapack_put_function", "Adds a function to a datapack. A function runs commands with the "
                + "permissions of the server, so every command has to be allowed by the command whitelist and "
                + "blacklist of the config. Give one command per array entry, without a leading slash. Macro lines "
                + "($...) are refused. Lines starting with # are comments." + after,
                schema("""
                    {"type":"object","properties":{
                      %s,
                      "id":{"type":"string","description":"For example my_pack:util/hello"},
                      "commands":{"type":"array","minItems":1,"items":{"type":"string"}}
                    },"required":["pack","id","commands"]}""".formatted(packProperties)), this::putFunction),
            new McpTool("datapack_put_tag", "Adds a tag to a datapack, for example a block tag, or the function tag "
                + "minecraft:tick or minecraft:load. Values are ids ('minecraft:stone'), other tags ('#minecraft:logs') "
                + "or objects {\"id\":..., \"required\":false}." + after,
                schema("""
                    {"type":"object","properties":{
                      %s,
                      "type":{"type":"string","enum":[%s]},
                      "id":{"type":"string","description":"For example minecraft:mineable/pickaxe"},
                      "values":{"type":"array","items":{}},
                      "replace":{"type":"boolean","description":"Drop the values of other packs for this tag, default false"}
                    },"required":["pack","type","id","values"]}""".formatted(packProperties, tagTypes)), this::putTag),
            new McpTool("datapack_save_structure", "Saves a region of a world as a structure template into a datapack "
                + "(data/<namespace>/structure/<name>.nbt), which jigsaw structures and the structure block can "
                + "place. Both corners are inclusive, like in the other tools. The result gives the saved size and the "
                + "block counts. Air in a template replaces what is there when it is placed (water, for example): to "
                + "keep the surroundings, reference the template through a processor_list with a "
                + "minecraft:block_ignore processor that lists minecraft:air, or place structure_void blocks instead "
                + "of air. It can save regions up to max-structure-blocks." + after,
                schema("""
                    {"type":"object","properties":{
                      %s,
                      "id":{"type":"string","description":"For example my_pack:house"},
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "include_entities":{"type":"boolean","description":"Default false"}
                    },"required":["pack","id","world","x1","y1","z1","x2","y2","z2"]}""".formatted(packProperties)),
                this::saveStructure),
            new McpTool("datapack_get", "Lists the files of a pack that these tools wrote, or reads one entry (a structure is summarised: size, block counts): give "
                + "kind (as for datapack_put, or function, or tags/<type>) and id.",
                schema("""
                    {"type":"object","properties":{
                      "pack":{"type":"string"},"kind":{"type":"string"},"id":{"type":"string"}
                    },"required":["pack"]}"""), this::get),
            new McpTool("datapack_validate", "Checks every entry of a pack that these tools wrote the way the server "
                + "does when it starts, without a restart: the codecs of the game for worldgen and dimension entries, "
                + "entries and templates that are named but exist nowhere, templates that have no block but air, and "
                + "biomes whose features cannot be put in one order (which stops the server from starting). The codecs "
                + "are the ones of the running server, so they match its version. The result also lists what was NOT "
                + "checked: kinds the game does not parse until they are loaded (loot tables, recipes, advancements) "
                + "and keys that the parser skipped without an error. Use it before a restart. It cannot tell what the "
                + "terrain will look like (land fraction, island size, mountain height): to check that, restart with the "
                + "pack, create a small throwaway world that uses it, survey it with get_surface_map, get_heights, "
                + "get_biomes or render_biomes, and delete the world again.",
                schema("{\"type\":\"object\",\"properties\":{\"pack\":{\"type\":\"string\"}},\"required\":[\"pack\"]}"),
                this::validate),
            new McpTool("delete_datapack", "Disables and deletes a datapack that these tools wrote. Refused while the "
                + "main world still uses a dimension that the pack defines (in its level.dat or its dimensions "
                + "folder), because the server then fails at every start; 'force' skips that check.",
                schema("""
                    {"type":"object","properties":{"name":{"type":"string"},
                    "force":{"type":"boolean","description":"Delete even if a world uses the pack's dimensions, default false"}},
                    "required":["name"]}"""),
                this::delete),
            new McpTool("set_datapack", "Enables or disables a datapack by the name that list_datapacks shows. The "
                + "server reloads its data when it does.",
                schema("""
                    {"type":"object","properties":{"name":{"type":"string"},"enabled":{"type":"boolean"}},
                    "required":["name","enabled"]}"""), this::set),
            new McpTool("reload_datapacks", "Rescans the datapacks folder and reloads the data of the server: functions, "
                + "loot tables, recipes, advancements and tags, and enables new packs. It does not reload worldgen "
                + "(biomes, dimension types, noise settings, structures), which needs a restart. It can take seconds "
                + "during which the server does not tick.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::reload)
        );
    }

    private String list(Args args) {
        return mainThread.call(() -> {
            DatapackManager manager = Bukkit.getDatapackManager();
            return describe(manager.getPacks().stream().sorted(Comparator.comparing(Datapack::getName)).toList());
        });
    }

    private String put(Args args) {
        List<JsonElement> entries = args.array("entries").asList();
        if (entries.isEmpty() || entries.size() > MAX_ENTRIES) {
            throw new IllegalArgumentException("'entries' needs 1 to " + MAX_ENTRIES + " entries");
        }
        List<PackFile> files = entries.stream().map(e -> {
            Args entry = Args.of(e);
            String kind = entry.string("kind");
            if (!DatapackKinds.JSON.contains(kind)) {
                throw new IllegalArgumentException("Unknown kind '" + kind + "', use one of "
                    + String.join(", ", DatapackKinds.JSON) + ". Functions, tags and structures have their own tools");
            }
            return jsonFile(kind, entry.string("id"), entry.object("data"));
        }).toList();
        return store(args, files);
    }

    private String putFunction(Args args) {
        List<String> lines = args.array("commands").asList().stream().map(e -> {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Every entry of 'commands' must be a string");
            }
            return e.getAsString();
        }).toList();
        List<String> commands = FunctionLines.commands(lines);
        if (commands.isEmpty()) {
            throw new IllegalArgumentException("'commands' has no command");
        }
        String content = lines.stream().map(String::strip).collect(Collectors.joining("\n")) + "\n";
        String path = DatapackKinds.path(DatapackKinds.FUNCTION, args.string("id"));
        checkSize(path, content);
        return store(args, List.of(new PackFile(path, content, commands, null, null)));
    }

    private String putTag(Args args) {
        String type = args.string("type");
        JsonArray values = new JsonArray();
        for (JsonElement value : args.array("values")) {
            boolean valid = value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                && TAG_VALUE.matcher(value.getAsString()).matches()
                || value.isJsonObject() && value.getAsJsonObject().has("id");
            if (!valid) {
                throw new IllegalArgumentException("A tag value must be an id like 'minecraft:stone', a tag like "
                    + "'#minecraft:logs' or an object with an 'id': " + value);
            }
            values.add(value);
        }
        JsonObject tag = new JsonObject();
        tag.addProperty("replace", args.bool("replace", false));
        tag.add("values", values);
        return store(args, List.of(jsonFile("tags/" + type, args.string("id"), tag)));
    }

    private PackFile jsonFile(String kind, String id, JsonObject data) {
        String path = DatapackKinds.path(kind, id);
        String content = data.toString();
        checkSize(path, content);
        return new PackFile(path, content, List.of(), kind, data);
    }

    private static void checkSize(String path, String content) {
        if (content.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_BYTES) {
            throw new IllegalArgumentException("The file '" + path + "' is larger than " + MAX_FILE_BYTES + " bytes");
        }
    }

    private String store(Args args, List<PackFile> files) {
        String name = validName(args.string("pack"));
        String description = args.string("description", "Written by FlipsMcp");
        Set<String> seen = new HashSet<>();
        files.forEach(f -> {
            if (!seen.add(f.path())) {
                throw new IllegalArgumentException("The path '" + f.path() + "' is given twice");
            }
        });
        JsonObject mcmeta = packMeta(description);
        return mainThread.call(() -> {
            files.forEach(this::screen);
            List<String> notes = requireNoProblems(name, files);
            Path folder = openPack(name, mcmeta);
            try {
                for (PackFile file : files) {
                    Path target = resolve(folder, file.path());
                    Files.createDirectories(target.getParent());
                    Files.writeString(target, file.content(), StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Bukkit.getDatapackManager().refreshPacks();
            return wrote(name, files.stream().map(PackFile::path).toList()) + withNotes(notes);
        });
    }

    private static String withNotes(List<String> notes) {
        return notes.isEmpty() ? "" : "\nNotes on the check:\n" + String.join("\n", notes);
    }

    /**
     * Refuses the files if the server would refuse them at its next start (see {@link DatapackChecker}), before
     * anything is written. Call it on the main thread.
     *
     * @return what the check could not tell
     */
    private List<String> requireNoProblems(String pack, List<PackFile> files) {
        List<DatapackChecker.Entry> entries = new ArrayList<>();
        for (PackFile file : files) {
            DatapackKinds.parse(file.path()).ifPresent(e ->
                entries.add(new DatapackChecker.Entry(file.path(), e.kind(), e.id(), file.data())));
        }
        List<String> problems = checker.check(folder(), pack, entries);
        if (!problems.isEmpty()) {
            throw new IllegalArgumentException("Nothing was written, the server would not accept this:\n"
                + String.join("\n", problems));
        }
        return checker.notes(entries);
    }

    private String validate(Args args) {
        String name = validName(args.string("pack"));
        return mainThread.call(() -> {
            Path folder = ownPack(name);
            List<DatapackChecker.Entry> entries = new ArrayList<>();
            List<String> problems = new ArrayList<>();
            try (Stream<Path> walk = Files.walk(folder)) {
                for (Path file : walk.filter(Files::isRegularFile).sorted().toList()) {
                    String path = folder.relativize(file).toString().replace('\\', '/');
                    var parsed = DatapackKinds.parse(path);
                    if (parsed.isEmpty()) {
                        continue;
                    }
                    try {
                        entries.add(new DatapackChecker.Entry(path, parsed.get().kind(), parsed.get().id(),
                            JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8))));
                    } catch (JsonParseException e) {
                        problems.add(path + " is not valid JSON: " + e.getMessage());
                    }
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            problems.addAll(checker.check(folder().toAbsolutePath(), name, entries));
            String notes = withNotes(checker.notes(entries));
            return problems.isEmpty() ? "No problems found in " + entries.size() + " entries of '" + name + "'" + notes
                : problems.size() + " problem(s) in '" + name + "':\n" + String.join("\n", problems) + notes;
        });
    }

    private String saveStructure(Args args) {
        String name = validName(args.string("pack"));
        String path = DatapackKinds.path(DatapackKinds.STRUCTURE, args.string("id"));
        Box box = Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
        if (box.volume() > maxStructureBlocks) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the limit is "
                + maxStructureBlocks + " (max-structure-blocks)");
        }
        boolean entities = args.bool("include_entities", false);
        JsonObject mcmeta = packMeta(args.string("description", "Written by FlipsMcp"));
        return mainThread.call(() -> {
            World world = Bukkit.getWorld(args.string("world"));
            if (world == null) {
                throw new IllegalArgumentException("Unknown world '" + args.string("world") + "', use list_worlds");
            }
            if (box.minY() < world.getMinHeight() || box.maxY() >= world.getMaxHeight()) {
                throw new IllegalArgumentException("The region is outside the world height "
                    + world.getMinHeight() + ".." + (world.getMaxHeight() - 1));
            }
            Structure structure = Bukkit.getStructureManager().createStructure();
            structure.fill(new Location(world, box.minX(), box.minY(), box.minZ()),
                new Location(world, box.maxX() + 1, box.maxY() + 1, box.maxZ() + 1), entities);
            Path folder = openPack(name, mcmeta);
            try {
                Path target = resolve(folder, path);
                Files.createDirectories(target.getParent());
                Bukkit.getStructureManager().saveStructure(target.toFile(), structure);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Bukkit.getDatapackManager().refreshPacks();
            return wrote(name, List.of(path)) + "\n" + StructureBlocks.describe(structure);
        });
    }


    private String get(Args args) {
        String name = validName(args.string("pack"));
        boolean entry = args.has("kind") || args.has("id");
        String path = entry ? DatapackKinds.path(args.string("kind"), args.string("id")) : null;
        return mainThread.call(() -> {
            Path folder = ownPack(name);
            if (path == null) {
                try (Stream<Path> walk = Files.walk(folder)) {
                    List<String> found = walk.filter(Files::isRegularFile)
                        .map(p -> folder.relativize(p).toString().replace('\\', '/'))
                        .filter(p -> p.startsWith("data/")).sorted().limit(MAX_LISTED + 1L).toList();
                    return found.size() > MAX_LISTED
                        ? String.join("\n", found.subList(0, MAX_LISTED)) + "\n... more files"
                        : String.join("\n", found);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            Path file = resolve(folder, path);
            if (!Files.isRegularFile(file)) {
                throw new IllegalArgumentException("No such entry in '" + name + "': " + path);
            }
            if (path.endsWith(".nbt")) {
                try {
                    return StructureBlocks.describe(Bukkit.getStructureManager().loadStructure(file.toFile()));
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
            try {
                return Files.readString(file, StandardCharsets.UTF_8);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
    }

    private String delete(Args args) {
        String name = validName(args.string("name"));
        boolean force = args.bool("force", false);
        return mainThread.call(() -> {
            Path folder = ownPack(name);
            List<String> used = force ? List.of() : dimensionsInUse(folder);
            if (!used.isEmpty()) {
                throw new IllegalArgumentException("Not deleted: the world still uses the dimension(s) "
                    + String.join(", ", used) + " of this pack (its level.dat or its dimensions folder names them), and "
                    + "the server would not start without the pack. Remove those dimensions first (delete their "
                    + "folders below the dimensions folder of the main world and the entries of level.dat while the "
                    + "server is stopped), or pass force=true if the server is going to be repaired by hand");
            }
            Datapack pack = Bukkit.getDatapackManager().getPack("file/" + name);
            if (pack != null && pack.isEnabled()) {
                pack.setEnabled(false);
            }
            deleteFolder(folder);
            Bukkit.getDatapackManager().refreshPacks();
            return "Deleted the datapack '" + name + "'";
        });
    }

    /** The dimensions that the pack defines and that the main world still uses. */
    private static List<String> dimensionsInUse(Path pack) {
        List<String> dimensions = new ArrayList<>();
        try (Stream<Path> walk = Files.walk(pack)) {
            for (Path file : walk.filter(Files::isRegularFile).toList()) {
                DatapackKinds.parse(pack.relativize(file).toString().replace('\\', '/'))
                    .filter(e -> e.kind().equals("dimension")).ifPresent(e -> dimensions.add(e.id()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Path world = Bukkit.getWorlds().getFirst().getWorldFolder().toPath();
        List<String> used = new ArrayList<>(DimensionUse.inUse(world, dimensions));
        for (World loaded : Bukkit.getWorlds()) {
            String key = loaded.getKey().toString();
            if (dimensions.contains(key) && !used.contains(key)) {
                used.add(key);
            }
        }
        return used;
    }

    private String set(Args args) {
        String name = args.string("name");
        boolean enabled = args.bool("enabled", true);
        return mainThread.call(() -> {
            Datapack pack = Bukkit.getDatapackManager().getPack(name);
            if (pack == null) {
                throw new IllegalArgumentException("Unknown datapack '" + name + "', use list_datapacks");
            }
            if (pack.isRequired() && !enabled) {
                throw new IllegalArgumentException("'" + name + "' is required and cannot be disabled");
            }
            pack.setEnabled(enabled);
            return (enabled ? "Enabled" : "Disabled") + " '" + name + "'";
        });
    }

    private String reload(Args args) {
        return mainThread.call(() -> {
            DatapackManager manager = Bukkit.getDatapackManager();
            manager.refreshPacks();
            long start = System.nanoTime();
            Bukkit.reloadData();
            long millis = (System.nanoTime() - start) / 1_000_000;
            return "Reloaded the data in " + millis + " ms. Worldgen content is only read after a restart.\n"
                + describe(manager.getPacks().stream().sorted(Comparator.comparing(Datapack::getName)).toList());
        });
    }

    private static String wrote(String pack, List<String> paths) {
        boolean worldgen = paths.stream().anyMatch(p -> p.contains("/worldgen/") || p.contains("/dimension"));
        return "Wrote " + paths.size() + " file(s) to the datapack '" + pack + "':\n" + String.join("\n", paths)
            + "\nCall reload_datapacks" + (worldgen ? ", and restart the server for the worldgen content." : ".");
    }

    /** The folder of a pack, created with its pack.mcmeta if it does not exist. Call it on the main thread. */
    private static Path openPack(String name, JsonObject mcmeta) {
        Path folder = folder().resolve(name);
        if (Files.exists(folder)) {
            return ownPack(name);
        }
        try {
            Files.createDirectories(folder);
            Files.writeString(folder.resolve(MARKER), "", StandardCharsets.UTF_8);
            Files.writeString(folder.resolve("pack.mcmeta"), mcmeta.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return folder;
    }

    private static Path ownPack(String name) {
        Path folder = folder().resolve(name);
        if (!Files.exists(folder.resolve(MARKER))) {
            throw new IllegalArgumentException("'" + name + "' does not exist or was not written by these tools");
        }
        return folder;
    }

    private static Path resolve(Path folder, String path) {
        Path target = folder.resolve(path).normalize();
        if (!target.startsWith(folder)) {
            throw new IllegalArgumentException("The path '" + path + "' leaves the datapack");
        }
        return target;
    }

    private static String describe(List<Datapack> packs) {
        return packs.stream()
            .map(p -> "%s: %s, %s, %s, %s".formatted(p.getName(), p.isEnabled() ? "enabled" : "disabled",
                compatibility(p), source(p), PlainTextComponentSerializer.plainText().serialize(p.getDescription())))
            .collect(Collectors.joining("\n"));
    }

    private static String source(Datapack pack) {
        DatapackSource source = pack.getSource();
        if (source == DatapackSource.WORLD) {
            return "world";
        } else if (source == DatapackSource.BUILT_IN) {
            return "built-in";
        } else if (source == DatapackSource.FEATURE) {
            return "feature";
        } else if (source == DatapackSource.SERVER) {
            return "server";
        } else if (source == DatapackSource.PLUGIN) {
            return "plugin";
        }
        return "default";
    }

    /**
     * The pack.mcmeta of a new pack, with the data pack format of this server version, which the version.json of the
     * server has.
     */
    private static JsonObject packMeta(String description) {
        Integer format = serverPackFormat();
        if (format == null) {
            throw new IllegalArgumentException("Could not read the pack format of the server");
        }
        JsonObject pack = new JsonObject();
        if (format > LAST_SINGLE_FORMAT) {
            pack.addProperty("min_format", format);
            pack.addProperty("max_format", format);
        } else {
            pack.addProperty("pack_format", format);
        }
        pack.addProperty("description", description);
        JsonObject root = new JsonObject();
        root.add("pack", pack);
        return root;
    }

    private static Integer serverPackFormat() {
        try (InputStream in = Bukkit.class.getClassLoader().getResourceAsStream("version.json")) {
            if (in == null) {
                return null;
            }
            JsonObject version = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8))
                .getAsJsonObject().getAsJsonObject("pack_version");
            for (String key : List.of("data_major", "data")) {
                if (version.has(key)) {
                    return version.get(key).getAsInt();
                }
            }
            return null;
        } catch (IOException | RuntimeException e) {
            return null;
        }
    }

    private static String compatibility(Datapack pack) {
        try {
            return pack.getCompatibility().toString();
        } catch (RuntimeException e) {
            return "UNKNOWN";
        }
    }

    private static Path folder() {
        return Bukkit.getWorlds().getFirst().getWorldFolder().toPath().toAbsolutePath().normalize().resolve("datapacks");
    }

    private static String validName(String name) {
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'pack' must be 1 to 32 characters of a-z, 0-9 and _");
        }
        return name;
    }

    private static void deleteFolder(Path folder) {
        try (Stream<Path> files = Files.walk(folder)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
