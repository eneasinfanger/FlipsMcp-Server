package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import io.papermc.paper.datapack.Datapack;
import io.papermc.paper.datapack.DatapackManager;
import io.papermc.paper.datapack.DatapackSource;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Datapacks of the main world. Content that is loaded when the server starts (biomes, dimension types, noise
 * settings, structures) is only read after a restart, a reload does not pick it up.
 */
final class DatapackTools implements ToolProvider {
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,32}");
    private static final String MARKER = ".flipsmcp";
    private static final int MAX_FILES = 200;
    private static final int MAX_FILE_BYTES = 256 * 1024;
    /** Newer pack formats are declared with min_format and max_format, the server refuses a pack_format above this. */
    private static final int LAST_SINGLE_FORMAT = 81;

    private final MainThread mainThread;
    private final CommandPolicy policy;

    DatapackTools(MainThread mainThread, CommandPolicy policy) {
        this.mainThread = mainThread;
        this.policy = policy;
    }

    /**
     * A function of a datapack runs commands with the permissions of the server, so the files have to pass the same
     * rules as a command of run_command: no blocked content in any file and only allowed commands in a function.
     * Call it on the main thread.
     */
    private void screen(String path, String content) {
        try {
            String blocked = policy.blockedContent(content);
            if (blocked != null) {
                throw new IllegalArgumentException("It contains '" + blocked + "', which is blocked");
            }
            if (path.endsWith(".mcfunction")) {
                for (String command : FunctionLines.commands(content)) {
                    CommandPolicy.Decision decision = policy.check(command, CommandNames::of);
                    if (!decision.allowed()) {
                        throw new IllegalArgumentException("A command is not allowed (" + decision.reason()
                            + "): " + command);
                    }
                }
            }
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("File '" + path + "': " + e.getMessage());
        }
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("list_datapacks", "Lists the datapacks of the server with their name, whether they are enabled, "
                + "whether they fit this version and their description. Packs from the datapacks folder of the main "
                + "world are called 'file/<folder>'.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::list),
            new McpTool("write_datapack", "Writes a datapack into the datapacks folder of the main world, with a "
                + "pack.mcmeta that matches this server version. Every file is a path below data/<namespace>/ (lower "
                + "case, ending with .json, .mcfunction or .txt) and its text, .json files are checked. Functions "
                + "run commands with the permissions of the server, so every command of a function has to be allowed "
                + "by the command whitelist and blacklist, macro lines are refused, and no file may contain blocked "
                + "content (command blocks and so on, see the config). Then call reload_datapacks. Worldgen files (biomes, dimension types, noise settings, structures) are only "
                + "read after a server restart.",
                schema("""
                    {"type":"object","properties":{
                      "name":{"type":"string","pattern":"^[a-z0-9_]{1,32}$","description":"The folder name of the pack"},
                      "description":{"type":"string"},
                      "files":{"type":"array","maxItems":%d,"items":{"type":"object","properties":{
                        "path":{"type":"string","description":"For example data/my_pack/worldgen/biome/ember.json"},
                        "content":{"type":"string"}
                      },"required":["path","content"]}},
                      "replace":{"type":"boolean","description":"Replace a pack that this tool wrote earlier, default false"},
                      "pack_format":{"type":"integer","description":"Only if the format of the server cannot be read"}
                    },"required":["name","files"]}""".formatted(MAX_FILES)), this::write),
            new McpTool("delete_datapack", "Disables and deletes a datapack that write_datapack wrote.",
                schema("{\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\"}},\"required\":[\"name\"]}"),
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

    private String write(Args args) {
        String name = validName(args.string("name"));
        String description = args.string("description", "Written by FlipsMcp");
        boolean replace = args.bool("replace", false);
        List<JsonElement> files = args.array("files").asList();
        if (files.isEmpty() || files.size() > MAX_FILES) {
            throw new IllegalArgumentException("'files' needs 1 to " + MAX_FILES + " entries");
        }
        Set<String> seen = new HashSet<>();
        List<String[]> checked = files.stream().map(f -> {
            Args file = Args.of(f);
            String path = DatapackPaths.check(file.string("path"));
            String content = file.string("content");
            if (!seen.add(path)) {
                throw new IllegalArgumentException("The path '" + path + "' is given twice");
            }
            if (content.getBytes(StandardCharsets.UTF_8).length > MAX_FILE_BYTES) {
                throw new IllegalArgumentException("The file '" + path + "' is larger than " + MAX_FILE_BYTES + " bytes");
            }
            if (path.endsWith(".json")) {
                try {
                    JsonParser.parseString(content);
                } catch (JsonParseException e) {
                    throw new IllegalArgumentException("The file '" + path + "' is not valid JSON: " + e.getMessage());
                }
            }
            return new String[] {path, content};
        }).toList();
        JsonObject mcmeta = packMeta(description, args.has("pack_format") ? args.integer("pack_format") : null);
        return mainThread.call(() -> {
            checked.forEach(file -> screen(file[0], file[1]));
            Path folder = folder().resolve(name);
            if (Files.exists(folder)) {
                if (!Files.exists(folder.resolve(MARKER))) {
                    throw new IllegalArgumentException("'" + name + "' exists and was not written by this tool");
                }
                if (!replace) {
                    throw new IllegalArgumentException("'" + name + "' exists, set 'replace' to overwrite it");
                }
                deleteFolder(folder);
            }
            try {
                Files.createDirectories(folder);
                Files.writeString(folder.resolve(MARKER), "", StandardCharsets.UTF_8);
                Files.writeString(folder.resolve("pack.mcmeta"), mcmeta.toString(), StandardCharsets.UTF_8);
                for (String[] file : checked) {
                    Path target = folder.resolve(file[0]).normalize();
                    if (!target.startsWith(folder)) {
                        throw new IllegalArgumentException("The path '" + file[0] + "' leaves the datapack");
                    }
                    Files.createDirectories(target.getParent());
                    Files.writeString(target, file[1], StandardCharsets.UTF_8);
                }
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            Bukkit.getDatapackManager().refreshPacks();
            return "Wrote the datapack '" + name + "' with " + checked.size() + " files to " + folder
                + ". Call reload_datapacks, and restart the server for worldgen files.";
        });
    }

    private String delete(Args args) {
        String name = validName(args.string("name"));
        return mainThread.call(() -> {
            Path folder = folder().resolve(name);
            if (!Files.exists(folder.resolve(MARKER))) {
                throw new IllegalArgumentException("'" + name + "' was not written by write_datapack");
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
    private static JsonObject packMeta(String description, Integer packFormat) {
        Integer format = packFormat != null ? packFormat : serverPackFormat();
        if (format == null) {
            throw new IllegalArgumentException("Could not read the pack format of the server, pass 'pack_format'");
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
            throw new IllegalArgumentException("'name' must be 1 to 32 characters of a-z, 0-9 and _");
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
