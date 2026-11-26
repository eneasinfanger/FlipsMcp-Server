package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class BlockTools implements ToolProvider {
    private static final String BLOCK_DESCRIPTION =
        "A block state like 'minecraft:stone' or 'minecraft:oak_stairs[facing=north,half=top]'";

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
                      },"required":["x","y","z","block"]}}
                    },"required":["world","blocks"]}""".formatted(BLOCK_DESCRIPTION)), this::setBlocks),
            new McpTool("fill", "Fills the cuboid between two corners (inclusive) with a block. "
                + "At most " + maxBlocks + " blocks per call. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "block":{"type":"string","description":"%s"},
                      "hollow":{"type":"boolean","description":"Only fill the outer shell, leave the inside untouched"}
                    },"required":["world","x1","y1","z1","x2","y2","z2","block"]}""".formatted(BLOCK_DESCRIPTION)),
                this::fill),
            new McpTool("undo", "Reverts the most recent edit made by any of the editing tools.",
                schema("{\"type\":\"object\",\"properties\":{}}"), this::undo)
        );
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
            Edit edit = new Edit(world);
            placements.forEach(p -> edit.place(p.x, p.y, p.z, p.data));
            return edit.commit("Placed");
        });
    }

    private String fill(Args args) {
        String worldName = args.string("world");
        Box box = Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
        BlockData data = parse(new HashMap<>(), args.string("block"));
        boolean hollow = args.bool("hollow", false);
        if (box.volume() > maxBlocks) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the maximum is " + maxBlocks);
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            checkHeight(world, box.minY());
            checkHeight(world, box.maxY());
            Edit edit = new Edit(world);
            box.forEach((x, y, z) -> {
                if (!hollow || box.isOnSurface(x, y, z)) {
                    edit.place(x, y, z, data);
                }
            });
            return edit.commit("Filled");
        });
    }

    private String undo(Args args) {
        return history.pop().orElseThrow(() -> new IllegalArgumentException("Nothing to undo")).revert();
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
            throw new IllegalArgumentException("Invalid block state '" + block + "'");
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
        private final List<Change> changes = new ArrayList<>();

        private Edit(World world) {
            this.world = world;
        }

        void place(int x, int y, int z, BlockData data) {
            Block block = world.getBlockAt(x, y, z);
            changes.add(new Change(x, y, z, block.getBlockData().getAsString()));
            block.setBlockData(data, false);
        }

        String commit(String verb) {
            String worldName = world.getName();
            history.push(() -> restore(worldName, changes));
            return verb + " " + changes.size() + " blocks in " + world.getName() + ". Use undo to revert.";
        }
    }
}
