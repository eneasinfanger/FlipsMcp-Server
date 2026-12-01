package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

final class BlockTools implements ToolProvider {
    private static final String BLOCK_DESCRIPTION =
        "A block state like 'minecraft:stone' or 'minecraft:oak_stairs[facing=north,half=top]'";
    private static final String CONNECT_DESCRIPTION =
        "Set the connections of glass panes, iron bars, fences, walls and the shapes of stairs, which are normally "
            + "worked out when a player places them";
    private static final String PHYSICS_DESCRIPTION =
        "Apply physics, so neighbouring blocks update. Sand falls, water flows and unsupported blocks drop, default false";

    private final MainThread mainThread;
    private final int maxBlocks;
    private final UndoHistory history;

    BlockTools(MainThread mainThread, McpConfig config, UndoHistory history) {
        this.mainThread = mainThread;
        maxBlocks = config.maxBlocksPerCall();
        this.history = history;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("list_worlds", "Lists the loaded worlds with their height range and spawn.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::listWorlds),
            new McpTool("list_players", "Lists the online players with their world, block position and facing.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::listPlayers),
            new McpTool("get_block", "Returns the block state at a position.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"}
                    },"required":["world","x","y","z"]}"""), this::getBlock),
            new McpTool("set_blocks", "Places individual blocks. All blocks are validated before any is placed. "
                + "At most " + maxBlocks + " blocks per call. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "blocks":{"type":"array","items":{"type":"object","properties":{
                        "x":{"type":"integer"},"y":{"type":"integer"},"z":{"type":"integer"},
                        "block":{"type":"string","description":"%s"}
                      },"required":["x","y","z","block"]}},
                      "connect":{"type":"boolean","description":"%s"},
                      "update_neighbors":{"type":"boolean","description":"%s"}
                    },"required":["world","blocks"]}""".formatted(BLOCK_DESCRIPTION, CONNECT_DESCRIPTION,
                    PHYSICS_DESCRIPTION)), this::setBlocks),
            new McpTool("fill", "Fills the cuboid between two corners (inclusive) with a block. "
                + "At most " + maxBlocks + " blocks per call. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "block":{"type":"string","description":"%s"},
                      "hollow":{"type":"boolean","description":"Only fill the outer shell, same as faces 'all'"},
                      "faces":{"type":"string","enum":["all","walls","walls_floor","walls_ceiling"],
                        "description":"Which faces of a hollow fill to build: 'walls' leaves the floor and the ceiling open"},
                      "connect":{"type":"boolean","description":"%s"},
                      "update_neighbors":{"type":"boolean","description":"%s"}
                    },"required":["world","x1","y1","z1","x2","y2","z2","block"]}""".formatted(BLOCK_DESCRIPTION,
                    CONNECT_DESCRIPTION, PHYSICS_DESCRIPTION)), this::fill),
            new McpTool("connect_blocks", "Sets the connections of glass panes, iron bars, fences and walls and the "
                + "shapes of stairs inside a box, which are normally worked out when a player places them. Use it "
                + "after placing them with any tool. Walls only get low connections. At most " + maxBlocks
                + " blocks. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"}
                    },"required":["world","x1","y1","z1","x2","y2","z2"]}"""), this::connectBlocks),
            new McpTool("make_roof", "Builds a stair roof with a slope of 45 degrees over a rectangular footprint. "
                + "'gable' has two sloped sides and a ridge, 'hip' has four sloped sides. Stairs rise towards the "
                + "ridge, where the sides meet with full blocks, and the corners of a hip roof get the right "
                + "corner shapes. y is the height of the lowest layer, usually the top wall layer plus one. "
                + "At most " + maxBlocks + " blocks. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"z1":{"type":"integer"},"x2":{"type":"integer"},"z2":{"type":"integer"},
                      "y":{"type":"integer","description":"Height of the lowest layer of the roof"},
                      "type":{"type":"string","enum":["gable","hip"]},
                      "ridge":{"type":"string","enum":["x","z"],"description":"Gable only, the direction the ridge runs, default along the longer side"},
                      "overhang":{"type":"integer","minimum":0,"maximum":8,"description":"How far the roof extends beyond the footprint on every side, default 0"},
                      "block":{"type":"string","description":"The stair block, for example 'oak_stairs'"},
                      "full_block":{"type":"string","description":"Block for the ridge, default the full block that matches the stairs, for example oak_planks"},
                      "fill_gables":{"type":"boolean","description":"Gable only, close the triangles under the roof at both ends, default false"},
                      "gable_block":{"type":"string","description":"Block for the closed gables, default the full block"}
                    },"required":["world","x1","z1","x2","z2","y","type","block"]}"""), this::makeRoof)
        );
    }

    private String makeRoof(Args args) {
        String worldName = args.string("world");
        int x1 = args.integer("x1");
        int z1 = args.integer("z1");
        int x2 = args.integer("x2");
        int z2 = args.integer("z2");
        int y = args.integer("y");
        String type = args.string("type");
        int overhang = args.integer("overhang", 0);
        if (overhang < 0 || overhang > 8) {
            throw new IllegalArgumentException("'overhang' must be between 0 and 8");
        }
        String stairs = args.string("block");
        if (!stairs.endsWith("_stairs")) {
            throw new IllegalArgumentException("'block' must be a stair block like oak_stairs");
        }
        Map<String, BlockData> parsed = new HashMap<>();
        parse(parsed, stairs + "[facing=south,half=bottom]");
        String fullName = args.has("full_block") ? args.string("full_block")
            : RoofBlocks.fullBlock(stairs, n -> {
                Material m = Material.matchMaterial(n);
                return m != null && m.isBlock();
            }).orElseThrow(() -> new IllegalArgumentException("No full block matches '" + stairs + "', set 'full_block'"));
        BlockData full = parse(parsed, fullName);
        BlockData gable = args.has("gable_block") ? parse(parsed, args.string("gable_block")) : full;
        boolean ridgeAlongX = args.has("ridge")
            ? args.string("ridge").equals("x") : Math.abs(x2 - x1) >= Math.abs(z2 - z1);
        List<Roofs.Block> roof = switch (type) {
            case "gable" -> Roofs.gable(x1, z1, x2, z2, y, ridgeAlongX, overhang, args.bool("fill_gables", false));
            case "hip" -> Roofs.hip(x1, z1, x2, z2, y, overhang);
            default -> throw new IllegalArgumentException("'type' must be gable or hip");
        };
        if (roof.size() > maxBlocks) {
            throw new IllegalArgumentException("The roof has " + roof.size() + " blocks, the maximum is " + maxBlocks);
        }
        Map<Pos, StairShapes.Shape> shapes = Roofs.shapes(roof);
        return mainThread.call(() -> {
            World world = world(worldName);
            roof.forEach(b -> checkHeight(world, b.pos().y()));
            Edit edit = new Edit(world, false);
            for (Roofs.Block b : roof) {
                BlockData data = switch (b.kind()) {
                    case STAIR -> Bukkit.createBlockData(stairs + "[facing=" + b.facing().id() + ",half=bottom,shape="
                        + shapes.get(b.pos()).id() + "]");
                    case FULL -> full;
                    case GABLE -> gable;
                };
                edit.place(b.pos().x(), b.pos().y(), b.pos().z(), data);
            }
            return edit.commit("Built a roof of", false);
        });
    }

    private String listWorlds(Args args) {
        return mainThread.call(() -> Bukkit.getWorlds().stream()
            .map(w -> "%s (%s) y %d..%d, spawn %d %d %d".formatted(w.getName(), w.getEnvironment(), w.getMinHeight(),
                w.getMaxHeight() - 1, w.getSpawnLocation().getBlockX(), w.getSpawnLocation().getBlockY(),
                w.getSpawnLocation().getBlockZ()))
            .collect(Collectors.joining("\n")));
    }

    private String listPlayers(Args args) {
        return mainThread.call(() -> {
            String players = Bukkit.getOnlinePlayers().stream()
                .map(p -> "%s in %s at %d %d %d facing %s".formatted(p.getName(), p.getWorld().getName(),
                    p.getLocation().getBlockX(), p.getLocation().getBlockY(), p.getLocation().getBlockZ(),
                    p.getFacing()))
                .collect(Collectors.joining("\n"));
            return players.isEmpty() ? "No players online" : players;
        });
    }

    private String getBlock(Args args) {
        String worldName = args.string("world");
        int x = args.integer("x");
        int y = args.integer("y");
        int z = args.integer("z");
        return mainThread.call(() -> {
            World world = world(worldName);
            checkHeight(world, y);
            return world.getBlockAt(x, y, z).getBlockData().getAsString();
        });
    }

    private String setBlocks(Args args) {
        String worldName = args.string("world");
        JsonArray array = args.array("blocks");
        boolean connect = args.bool("connect", false);
        boolean physics = args.bool("update_neighbors", false);
        if (array.size() > maxBlocks) {
            throw new IllegalArgumentException("Too many blocks (" + array.size() + "), the maximum is " + maxBlocks);
        }
        Map<String, BlockData> parsed = new HashMap<>();
        List<Placement> placements = new ArrayList<>(array.size());
        for (JsonElement e : array) {
            Args block = Args.of(e);
            placements.add(new Placement(block.integer("x"), block.integer("y"), block.integer("z"),
                parse(parsed, block.string("block"))));
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            placements.forEach(p -> checkHeight(world, p.y));
            Edit edit = new Edit(world, physics);
            placements.forEach(p -> edit.place(p.x, p.y, p.z, p.data));
            return edit.commit("Placed", connect);
        });
    }

    private String fill(Args args) {
        String worldName = args.string("world");
        Box box = Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
        BlockData data = parse(new HashMap<>(), args.string("block"));
        Optional<Faces> faces = Faces.from(args);
        boolean connect = args.bool("connect", false);
        boolean physics = args.bool("update_neighbors", false);
        if (box.volume() > maxBlocks) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the maximum is " + maxBlocks);
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            checkHeight(world, box.minY());
            checkHeight(world, box.maxY());
            Edit edit = new Edit(world, physics);
            box.forEach((x, y, z) -> {
                if (faces.isEmpty() || faces.get().covers(box, x, y, z)) {
                    edit.place(x, y, z, data);
                }
            });
            return edit.commit("Filled", connect);
        });
    }

    private String connectBlocks(Args args) {
        String worldName = args.string("world");
        Box box = Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
        if (box.volume() > maxBlocks) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the maximum is " + maxBlocks);
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            checkHeight(world, box.minY());
            checkHeight(world, box.maxY());
            List<Change> changes = new ArrayList<>();
            box.forEach((x, y, z) -> changes.add(new Change(x, y, z, world.getBlockAt(x, y, z).getBlockData().getAsString())));
            int updated = Connections.connect(world, box);
            List<Change> changed = changes.stream()
                .filter(c -> !world.getBlockAt(c.x, c.y, c.z).getBlockData().getAsString().equals(c.previousBlockData))
                .toList();
            history.push("connect_blocks in " + worldName, () -> restore(worldName, changed));
            return "Updated " + updated + " blocks in " + worldName + ". Use undo to revert.";
        });
    }

    private String restore(String worldName, List<Change> changes) {
        return mainThread.call(() -> {
            World world = world(worldName);
            for (int i = changes.size() - 1; i >= 0; i--) {
                Change c = changes.get(i);
                world.getBlockAt(c.x, c.y, c.z).setBlockData(Bukkit.createBlockData(c.previousBlockData), false);
            }
            return "Reverted " + changes.size() + " blocks in " + worldName;
        });
    }

    private static BlockData parse(Map<String, BlockData> cache, String block) {
        BlockData cached = cache.get(block);
        if (cached != null) {
            return cached;
        }
        try {
            BlockData data = Bukkit.createBlockData(block);
            cache.put(block, data);
            return data;
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid block state '" + block + "', use validate_blocks");
        }
    }

    private static World world(String name) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
            throw new IllegalArgumentException("Unknown world '" + name + "', use list_worlds");
        }
        return world;
    }

    private static void checkHeight(World world, int y) {
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
            throw new IllegalArgumentException("y " + y + " is outside the world height "
                + world.getMinHeight() + ".." + (world.getMaxHeight() - 1));
        }
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    private record Placement(int x, int y, int z, BlockData data) {
    }

    private record Change(int x, int y, int z, String previousBlockData) {
    }

    private final class Edit {
        private final World world;
        private final boolean physics;
        private final List<Change> changes = new ArrayList<>();
        private int differing;

        private Edit(World world, boolean physics) {
            this.world = world;
            this.physics = physics;
        }

        void place(int x, int y, int z, BlockData data) {
            Block block = world.getBlockAt(x, y, z);
            BlockData previous = block.getBlockData();
            changes.add(new Change(x, y, z, previous.getAsString()));
            if (!previous.equals(data)) {
                differing++;
            }
            block.setBlockData(data, physics);
        }

        String commit(String verb, boolean connect) {
            int placed = changes.size();
            String connected = "";
            if (connect) {
                List<Pos> positions = changes.stream().map(c -> new Pos(c.x, c.y, c.z)).toList();
                List<Change> neighbours = new ArrayList<>();
                for (Pos p : positions) {
                    for (int[] d : new int[][] {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}}) {
                        Pos n = p.offset(d[0], d[1], d[2]);
                        if (n.y() >= world.getMinHeight() && n.y() < world.getMaxHeight()) {
                            neighbours.add(new Change(n.x(), n.y(), n.z(),
                                world.getBlockAt(n.x(), n.y(), n.z()).getBlockData().getAsString()));
                        }
                    }
                }
                int updated = Connections.connectAround(world, positions);
                changes.addAll(neighbours);
                connected = ", connected " + updated + " blocks";
            }
            String worldName = world.getName();
            history.push(verb + " " + placed + " blocks in " + worldName, () -> restore(worldName, changes));
            return verb + " " + placed + " blocks in " + worldName + " (" + differing + " changed)" + connected + ". Use undo to revert.";
        }
    }
}
