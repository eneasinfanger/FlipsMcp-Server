package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;

import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

final class InspectTools implements ToolProvider {
    private static final long MAX_CELLS = 16384;
    private static final long MAX_DETAIL_BLOCKS = 32768;
    private static final long MAX_COUNTED_BLOCKS = 500_000;
    private static final int MAX_VALIDATED = 100;

    private final MainThread mainThread;

    InspectTools(MainThread mainThread) {
        this.mainThread = mainThread;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("get_heights", "Returns the height of the highest block for every column of an area, as rows of "
                + "numbers. Modes: 'surface' (highest block of any kind, including plants and water), 'ground' "
                + "(highest block ignoring leaves, but including logs and water) and 'floor' (highest block ignoring "
                + "water, but including trees). At most " + MAX_CELLS + " columns per call, use 'step' to sample a "
                + "larger area. Chunks that are not generated yet are generated, unless generate is false.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"z2":{"type":"integer"},
                      "step":{"type":"integer","minimum":1,"maximum":64,"description":"Distance between sampled columns, default 1"},
                      "mode":{"type":"string","enum":["surface","ground","floor"]},
                      "generate":{"type":"boolean","description":"Generate missing chunks, default true"}
                    },"required":["world","x1","z1","x2","z2"]}"""), this::getHeights),
            new McpTool("get_region", "Reads back the blocks of a box. Formats: 'layers' (a palette and one grid of "
                + "characters per y level, at most " + MAX_DETAIL_BLOCKS + " blocks), 'runs' (run-length encoded rows "
                + "with the full block states, at most " + MAX_DETAIL_BLOCKS + " blocks) and 'counts' (how many blocks "
                + "of each type, at most " + MAX_COUNTED_BLOCKS + " blocks).",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "format":{"type":"string","enum":["layers","runs","counts"]}
                    },"required":["world","x1","y1","z1","x2","y2","z2"]}"""), this::getRegion),
            new McpTool("validate_blocks", "Checks block states without placing anything. For each entry it returns "
                + "the normalized state, or why it is invalid with suggestions for unknown blocks and the default "
                + "state (which lists the properties) for a block with invalid properties.",
                schema("""
                    {"type":"object","properties":{
                      "blocks":{"type":"array","maxItems":%d,"items":{"type":"string","description":"For example 'minecraft:oak_stairs[facing=north,half=top]'"}}
                    },"required":["blocks"]}""".formatted(MAX_VALIDATED)), this::validateBlocks)
        );
    }

    private String getHeights(Args args) {
        String worldName = args.string("world");
        int x1 = args.integer("x1");
        int z1 = args.integer("z1");
        int x2 = args.integer("x2");
        int z2 = args.integer("z2");
        int step = args.integer("step", 1);
        if (step < 1 || step > 64) {
            throw new IllegalArgumentException("'step' must be between 1 and 64");
        }
        long cells = HeightGrid.cells(x1, z1, x2, z2, step);
        if (cells > MAX_CELLS) {
            throw new IllegalArgumentException("The area has " + cells + " columns, the maximum is " + MAX_CELLS
                + ". Use a larger 'step' or a smaller area");
        }
        HeightMap map = switch (args.string("mode", "surface")) {
            case "surface" -> HeightMap.WORLD_SURFACE;
            case "ground" -> HeightMap.MOTION_BLOCKING_NO_LEAVES;
            case "floor" -> HeightMap.OCEAN_FLOOR;
            default -> throw new IllegalArgumentException("'mode' must be surface, ground or floor");
        };
        boolean generate = args.bool("generate", true);
        return mainThread.call(() -> {
            World world = world(worldName);
            return HeightGrid.format(x1, z1, x2, z2, step, (x, z) ->
                !generate && !world.isChunkGenerated(x >> 4, z >> 4)
                    ? HeightGrid.SKIPPED : world.getHighestBlockYAt(x, z, map));
        });
    }

    private String getRegion(Args args) {
        String worldName = args.string("world");
        Box box = Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
        String format = args.string("format", "layers");
        long limit = switch (format) {
            case "layers", "runs" -> MAX_DETAIL_BLOCKS;
            case "counts" -> MAX_COUNTED_BLOCKS;
            default -> throw new IllegalArgumentException("'format' must be layers, runs or counts");
        };
        if (box.volume() > limit) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the maximum for '" + format
                + "' is " + limit + ". Read it in slices");
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            if (box.minY() < world.getMinHeight() || box.maxY() >= world.getMaxHeight()) {
                throw new IllegalArgumentException("The region is outside the world height "
                    + world.getMinHeight() + ".." + (world.getMaxHeight() - 1));
            }
            return switch (format) {
                case "layers" -> RegionDump.layers(box, (x, y, z) -> world.getBlockAt(x, y, z).getBlockData().getAsString());
                case "runs" -> RegionDump.runs(box, (x, y, z) -> world.getBlockAt(x, y, z).getBlockData().getAsString());
                default -> RegionDump.counts(box, (x, y, z) -> world.getType(x, y, z).getKey().toString());
            };
        });
    }

    private String validateBlocks(Args args) {
        List<String> blocks = args.array("blocks").asList().stream().map(InspectTools::text).toList();
        if (blocks.isEmpty() || blocks.size() > MAX_VALIDATED) {
            throw new IllegalArgumentException("'blocks' needs 1 to " + MAX_VALIDATED + " entries");
        }
        return mainThread.call(() -> blocks.stream().map(InspectTools::validate).collect(Collectors.joining("\n")));
    }

    private static String validate(String block) {
        try {
            BlockData data = Bukkit.createBlockData(block);
            return "OK " + block + " -> " + data.getAsString();
        } catch (IllegalArgumentException e) {
            String id = block.contains("[") ? block.substring(0, block.indexOf('[')) : block;
            Material material = Material.matchMaterial(id.strip());
            if (material != null && material.isBlock() && !material.isLegacy()) {
                return "INVALID STATE " + block + ", the block exists, its properties and defaults are "
                    + material.createBlockData().getAsString();
            }
            List<String> suggestions = Suggestions.closest(id.strip().replaceFirst("^minecraft:", ""), blockNames(), 5);
            return "UNKNOWN BLOCK " + block + (suggestions.isEmpty()
                ? ", no similar block found" : ", did you mean " + String.join(", ", suggestions) + "?");
        }
    }

    private static List<String> blockNames() {
        return Arrays.stream(Material.values())
            .filter(m -> m.isBlock() && !m.isLegacy())
            .map(m -> m.getKey().getKey())
            .toList();
    }

    private static String text(JsonElement e) {
        if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("Every entry of 'blocks' must be a string");
        }
        return e.getAsString();
    }

    private static World world(String name) {
        World world = Bukkit.getWorld(name);
        if (world == null) {
            throw new IllegalArgumentException("Unknown world '" + name + "', use list_worlds");
        }
        return world;
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
