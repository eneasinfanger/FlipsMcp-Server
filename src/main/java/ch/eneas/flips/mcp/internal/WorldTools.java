package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

final class WorldTools implements ToolProvider {
    private static final long SHUTDOWN_DELAY_TICKS = 20;
    private static final Pattern NAME = Pattern.compile("[a-z0-9_]{1,32}");
    private static final Set<String> GENERATORS = Set.of("vanilla", "parametric");
    private static final Set<String> ENVIRONMENTS = Set.of("normal", "nether", "the_end");
    private static final Set<String> TYPES = Set.of("normal", "flat", "large_biomes", "amplified");

    private final MainThread mainThread;
    private final WorldRegistry registry;

    WorldTools(MainThread mainThread, WorldRegistry registry) {
        this.mainThread = mainThread;
        this.registry = registry;
    }

    /**
     * Creates the worlds that were created through the tools and are set to load automatically.
     */
    void loadWorlds(org.slf4j.Logger logger) {
        for (WorldRegistry.Entry entry : registry.all()) {
            if (!entry.autoload() || Bukkit.getWorld(entry.name()) != null) {
                continue;
            }
            try {
                create(entry);
                logger.info("Loaded world {}", entry.name());
            } catch (RuntimeException e) {
                logger.error("Could not load world {}", entry.name(), e);
            }
        }
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("create_world", "Creates and loads a new world. It is created again whenever the server starts. "
                + "With generator 'vanilla' it uses the normal generation (choose environment, world_type and seed). "
                + "With generator 'parametric' it uses a custom generator for an overworld that is described by 'spec': "
                + "rolling terrain from noise, a block palette, sea level, optional caves, biomes (a single biome or "
                + "'climate' to choose vanilla biomes from temperature, moisture and height), trees, boulders and ores. "
                + "Every spec field is optional.",
                schema("""
                    {"type":"object","properties":{
                      "name":{"type":"string","pattern":"^[a-z0-9_]{1,32}$"},
                      "generator":{"type":"string","enum":["vanilla","parametric"]},
                      "environment":{"type":"string","enum":["normal","nether","the_end"],"description":"Only for vanilla"},
                      "world_type":{"type":"string","enum":["normal","flat","large_biomes","amplified"],"description":"Only for vanilla"},
                      "seed":{"type":"integer"},
                      "spec":{"type":"object","description":"Only for parametric","properties":{
                        "base_height":{"type":"integer","description":"Average terrain height, default 64"},
                        "amplitude":{"type":"integer","description":"How far the terrain rises and falls from the base height, 0 is flat, default 24"},
                        "feature_size":{"type":"integer","description":"Horizontal size of hills in blocks, default 80"},
                        "octaves":{"type":"integer","description":"Detail layers, 1 to 8, default 4"},
                        "sea_level":{"type":"integer","description":"Height up to which low ground is filled with fluid, default 62"},
                        "surface":{"type":"string","description":"Top block, default grass_block"},
                        "subsurface":{"type":"string","description":"Three blocks below the top, default dirt"},
                        "stone":{"type":"string","description":"Everything deeper, default stone"},
                        "fluid":{"type":"string","description":"Default water"},
                        "beach":{"type":"string","description":"Top block at and just above sea level, default sand"},
                        "bedrock":{"type":"boolean"},
                        "caves":{"type":"boolean"},
                        "biome":{"type":"string","description":"'climate' (default) or one biome like 'desert'"},
                        "trees":{"type":"integer","description":"Tries per chunk, 0 to 16, default 2"},
                        "tree_log":{"type":"string"},
                        "tree_leaves":{"type":"string"},
                        "boulders":{"type":"integer","description":"Tries per chunk, 0 to 8, default 0"},
                        "ores":{"type":"array","items":{"type":"object","properties":{
                          "block":{"type":"string"},"size":{"type":"integer"},"count":{"type":"integer","description":"Veins per chunk"},
                          "min_y":{"type":"integer"},"max_y":{"type":"integer"}},"required":["block"]}}
                      }}
                    },"required":["name"]}"""), this::createWorld),
            new McpTool("load_world", "Loads a world created with create_world that was unloaded.",
                schema("{\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\"}},\"required\":[\"name\"]}"),
                this::loadWorld),
            new McpTool("unload_world", "Saves and unloads a world created with create_world. It stays unloaded after "
                + "restarts until load_world is called. Fails if players are inside.",
                schema("{\"type\":\"object\",\"properties\":{\"name\":{\"type\":\"string\"}},\"required\":[\"name\"]}"),
                this::unloadWorld),
            new McpTool("delete_world", "Permanently deletes a world created with create_world, including its files. "
                + "Fails if players are inside. 'confirm' must repeat the name.",
                schema("""
                    {"type":"object","properties":{"name":{"type":"string"},"confirm":{"type":"string"}},
                    "required":["name","confirm"]}"""), this::deleteWorld),
            new McpTool("save_world", "Writes the loaded chunks, the world data and the players to disk, like /save-all "
                + "flush. Edits are only kept in memory until the server saves, so call this after a build you do not "
                + "want to lose, and before a restart. Without 'world' it saves every loaded world. It can take "
                + "seconds on a large world.",
                schema("{\"type\":\"object\",\"properties\":{\"world\":{\"type\":\"string\"}}}"), this::saveWorld),
            new McpTool("shutdown_server", "Saves and stops the server, like /stop. The answer comes before the server "
                + "goes down, so the connection is lost right afterwards. The server only comes back if something "
                + "starts it again, e.g. the start_server tool of the bridge.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::shutdownServer),
            new McpTool("teleport_player", "Teleports an online player. Without y the player is placed on the highest block.",
                schema("""
                    {"type":"object","properties":{
                      "player":{"type":"string"},"world":{"type":"string"},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"}
                    },"required":["player","world","x","z"]}"""), this::teleportPlayer)
        );
    }

    private String createWorld(Args args) {
        String name = args.string("name");
        if (!NAME.matcher(name).matches()) {
            throw new IllegalArgumentException("'name' must be 1 to 32 characters of a-z, 0-9 and _");
        }
        String generator = choice(args, "generator", "vanilla", GENERATORS);
        String environment = choice(args, "environment", "normal", ENVIRONMENTS);
        String type = choice(args, "world_type", "normal", TYPES);
        long seed = args.has("seed") ? args.longValue("seed") : new Random().nextLong();
        JsonObject spec = args.has("spec") ? args.object("spec") : new JsonObject();
        if (generator.equals("parametric")) {
            if (!environment.equals("normal")) {
                throw new IllegalArgumentException("The parametric generator only makes overworlds");
            }
            TerrainSpec.from(new Args(spec));
        }
        WorldRegistry.Entry entry = new WorldRegistry.Entry(name, generator, environment, type, seed, spec, true);
        return mainThread.call(() -> {
            if (Bukkit.getWorld(name) != null || registry.get(name).isPresent()
                || new File(Bukkit.getWorldContainer(), name).exists()) {
                throw new IllegalArgumentException("A world or folder called '" + name + "' already exists");
            }
            World world = create(entry);
            registry.put(entry);
            Location spawn = world.getSpawnLocation();
            return "Created world '%s' (%s, seed %d). Spawn at %d %d %d. Use teleport_player to visit it."
                .formatted(name, generator, seed, spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ());
        });
    }

    private String loadWorld(Args args) {
        String name = args.string("name");
        WorldRegistry.Entry entry = registry.get(name)
            .orElseThrow(() -> new IllegalArgumentException("'" + name + "' was not created with create_world"));
        return mainThread.call(() -> {
            if (Bukkit.getWorld(name) != null) {
                throw new IllegalArgumentException("'" + name + "' is already loaded");
            }
            create(entry);
            registry.put(entry.withAutoload(true));
            return "Loaded world '" + name + "'";
        });
    }

    private String unloadWorld(Args args) {
        String name = args.string("name");
        WorldRegistry.Entry entry = registry.get(name)
            .orElseThrow(() -> new IllegalArgumentException("'" + name + "' was not created with create_world"));
        return mainThread.call(() -> {
            unload(name, true);
            registry.put(entry.withAutoload(false));
            return "Unloaded world '" + name + "'";
        });
    }

    private String deleteWorld(Args args) {
        String name = args.string("name");
        if (!name.equals(args.string("confirm"))) {
            throw new IllegalArgumentException("'confirm' must be the world name '" + name + "'");
        }
        registry.get(name)
            .orElseThrow(() -> new IllegalArgumentException("'" + name + "' was not created with create_world"));
        Path folder = mainThread.call(() -> {
            World world = Bukkit.getWorld(name);
            if (world == null) {
                return new File(Bukkit.getWorldContainer(), name).toPath();
            }
            Path path = world.getWorldFolder().toPath();
            unload(name, false);
            return path;
        });
        deleteFolder(folder, name);
        registry.remove(name);
        return "Deleted world '" + name + "'";
    }

    private String saveWorld(Args args) {
        String name = args.string("world", null);
        return mainThread.call(() -> {
            List<World> worlds = name == null ? Bukkit.getWorlds() : List.of(world(name));
            long start = System.nanoTime();
            for (World world : worlds) {
                world.save();
            }
            Bukkit.savePlayers();
            return "Saved " + worlds.size() + " world(s) in " + (System.nanoTime() - start) / 1_000_000 + " ms: "
                + worlds.stream().map(World::getName).collect(Collectors.joining(", "));
        });
    }

    private String shutdownServer(Args args) {
        Bukkit.getScheduler().runTaskLater(mainThread.plugin(), Bukkit::shutdown, SHUTDOWN_DELAY_TICKS);
        return "The server stops in a second";
    }

    private static World world(String name) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
            throw new IllegalArgumentException("Unknown world '" + name + "', use list_worlds");
        }
        return world;
    }

    private String teleportPlayer(Args args) {
        String playerName = args.string("player");
        String worldName = args.string("world");
        int x = args.integer("x");
        int z = args.integer("z");
        boolean hasY = args.has("y");
        int y = hasY ? args.integer("y") : 0;
        return mainThread.call(() -> {
            Player player = Bukkit.getPlayerExact(playerName);
            if (player == null) {
                throw new IllegalArgumentException("'" + playerName + "' is not online");
            }
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                throw new IllegalArgumentException("Unknown world '" + worldName + "', use list_worlds");
            }
            int targetY = hasY ? y : world.getHighestBlockYAt(x, z) + 1;
            player.teleport(new Location(world, x + 0.5, targetY, z + 0.5));
            return "Teleported " + player.getName() + " to " + worldName + " " + x + " " + targetY + " " + z;
        });
    }

    private static World create(WorldRegistry.Entry entry) {
        WorldCreator creator = new WorldCreator(entry.name())
            .environment(World.Environment.valueOf(entry.environment().toUpperCase(Locale.ROOT)))
            .type(WorldType.valueOf(entry.worldType().toUpperCase(Locale.ROOT)))
            .seed(entry.seed());
        if (entry.generator().equals("parametric")) {
            Terrain terrain = new Terrain(TerrainSpec.from(new Args(entry.spec())));
            creator.generator(new ParametricGenerator(terrain)).biomeProvider(new ParametricBiomes(terrain));
        }
        World world = Bukkit.createWorld(creator);
        if (world == null) {
            throw new IllegalArgumentException("The server could not create the world");
        }
        return world;
    }

    private static void unload(String name, boolean save) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
            return;
        }
        if (Bukkit.getWorlds().getFirst().equals(world)) {
            throw new IllegalArgumentException("The main world cannot be unloaded");
        }
        if (!world.getPlayers().isEmpty()) {
            throw new IllegalArgumentException("Players are inside '" + name + "', use teleport_player first");
        }
        if (!Bukkit.unloadWorld(world, save)) {
            throw new IllegalArgumentException("The server refused to unload '" + name + "'");
        }
    }

    private static void deleteFolder(Path folder, String name) {
        Path root = Bukkit.getWorldContainer().toPath().toAbsolutePath().normalize();
        Path target = folder.toAbsolutePath().normalize();
        if (!target.startsWith(root) || target.equals(root) || !target.getFileName().toString().equals(name)) {
            throw new IllegalArgumentException("Refusing to delete " + target);
        }
        if (!Files.exists(target)) {
            return;
        }
        try (Stream<Path> files = Files.walk(target)) {
            for (Path p : files.sorted(Comparator.reverseOrder()).toList()) {
                Files.delete(p);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String choice(Args args, String name, String fallback, Set<String> allowed) {
        String value = args.string(name, fallback);
        if (!allowed.contains(value)) {
            throw new IllegalArgumentException("'" + name + "' must be one of " + String.join(", ", allowed.stream().sorted().toList()));
        }
        return value;
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
