package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockSupport;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.TrapDoor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

final class InspectTools implements ToolProvider {
    private static final long MAX_CELLS = 16384;
    private static final long MAX_DETAIL_BLOCKS = 32768;
    private static final long MAX_COUNTED_BLOCKS = 500_000;
    private static final long MAX_LIGHT_BLOCKS = 200_000;
    private static final int MAX_VALIDATED = 100;
    private static final int MAX_EXAMPLES = 15;
    private static final int MAX_DARK_SPOTS = 150;
    private static final String HEIGHT_MODES = "Modes: 'surface' (highest block of any kind, including plants and "
        + "water), 'ground' (highest block ignoring leaves, but including logs and water) and 'floor' (highest "
        + "block ignoring water, but including trees).";

    private final MainThread mainThread;

    InspectTools(MainThread mainThread) {
        this.mainThread = mainThread;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("get_heights", "Returns the height of the highest block for every column of an area, as rows of "
                + "numbers. " + HEIGHT_MODES + " At most " + MAX_CELLS + " columns per call, use 'step' to sample a "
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
            new McpTool("get_surface_map", "Returns a top-down map of an area: one character per column for the type of "
                + "its top block, with a legend, optionally followed by the heights. Use it to find stray blocks, "
                + "trees and water. " + HEIGHT_MODES + " At most " + MAX_CELLS + " columns per call, use 'step' to "
                + "sample a larger area.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"z2":{"type":"integer"},
                      "step":{"type":"integer","minimum":1,"maximum":64,"description":"Distance between sampled columns, default 1"},
                      "mode":{"type":"string","enum":["surface","ground","floor"]},
                      "heights":{"type":"boolean","description":"Also return the height of every column, default false"},
                      "generate":{"type":"boolean","description":"Generate missing chunks, default true"}
                    },"required":["world","x1","z1","x2","z2"]}"""), this::getSurfaceMap),
            new McpTool("get_region", "Reads back the blocks of a box. Formats: 'layers' (a palette and one grid of "
                + "characters per slice, at most " + MAX_DETAIL_BLOCKS + " blocks), 'runs' (run-length encoded rows "
                + "with the full block states, at most " + MAX_DETAIL_BLOCKS + " blocks) and 'counts' (how many blocks "
                + "of each type, at most " + MAX_COUNTED_BLOCKS + " blocks). With 'layers' the axis chooses the "
                + "slices: 'y' (default) gives horizontal slices, 'x' and 'z' give vertical cross-sections.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "format":{"type":"string","enum":["layers","runs","counts"]},
                      "axis":{"type":"string","enum":["x","y","z"],"description":"Only for layers, default y"}
                    },"required":["world","x1","y1","z1","x2","y2","z2"]}"""), this::getRegion),
            new McpTool("validate_blocks", "Checks block states without placing anything. For each entry it returns "
                + "the normalized state, or why it is invalid with suggestions for unknown blocks and the default "
                + "state (which lists the properties) for a block with invalid properties.",
                schema("""
                    {"type":"object","properties":{
                      "blocks":{"type":"array","maxItems":%d,"items":{"type":"string","description":"For example 'minecraft:oak_stairs[facing=north,half=top]'"}}
                    },"required":["blocks"]}""".formatted(MAX_VALIDATED)), this::validateBlocks),
            new McpTool("lint_region", "Checks a box for building mistakes without changing anything. It reports blocks "
                + "the game would break (a cactus on sandstone, a torch without support, a lantern hanging from "
                + "nothing), doors with a missing half, neighbouring trapdoors with different open states and groups "
                + "of solid blocks that touch nothing outside the box (floating). At most " + MAX_DETAIL_BLOCKS + " blocks.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"}
                    },"required":["world","x1","y1","z1","x2","y2","z2"]}"""), this::lintRegion),
            new McpTool("find_dark_spots", "Finds the places in a box where a hostile mob can spawn: air with a solid "
                + "top face below it and two free blocks above, whose block light is at most max_light. Since "
                + "Minecraft 1.18 only the light from blocks counts. Light may be out of date right after a large "
                + "edit. At most " + MAX_LIGHT_BLOCKS + " blocks.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "max_light":{"type":"integer","minimum":0,"maximum":15,"description":"Default 0, the light level at which mobs spawn"}
                    },"required":["world","x1","y1","z1","x2","y2","z2"]}"""), this::findDarkSpots)
        );
    }

    private String getHeights(Args args) {
        Area area = area(args);
        return mainThread.call(() -> {
            World world = world(area.world);
            return HeightGrid.format(area.x1, area.z1, area.x2, area.z2, area.step, (x, z) ->
                !area.generate && !world.isChunkGenerated(x >> 4, z >> 4)
                    ? HeightGrid.SKIPPED : world.getHighestBlockYAt(x, z, area.map));
        });
    }

    private String getSurfaceMap(Args args) {
        Area area = area(args);
        boolean heights = args.bool("heights", false);
        return mainThread.call(() -> {
            World world = world(area.world);
            return SurfaceMap.format(area.x1, area.z1, area.x2, area.z2, area.step, heights, (x, z) -> {
                if (!area.generate && !world.isChunkGenerated(x >> 4, z >> 4)) {
                    return null;
                }
                int y = world.getHighestBlockYAt(x, z, area.map);
                return new SurfaceMap.Column(world.getType(x, y, z).getKey().getKey(), y);
            });
        });
    }

    private String getRegion(Args args) {
        String worldName = args.string("world");
        Box box = box(args);
        String format = args.string("format", "layers");
        String axis = args.string("axis", "y");
        long limit = switch (format) {
            case "layers", "runs" -> MAX_DETAIL_BLOCKS;
            case "counts" -> MAX_COUNTED_BLOCKS;
            default -> throw new IllegalArgumentException("'format' must be layers, runs or counts");
        };
        if (!List.of("x", "y", "z").contains(axis)) {
            throw new IllegalArgumentException("'axis' must be x, y or z");
        }
        if (box.volume() > limit) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the maximum for '" + format
                + "' is " + limit + ". Read it in slices");
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            checkHeight(world, box);
            return switch (format) {
                case "layers" -> RegionDump.layers(box, (x, y, z) -> world.getBlockAt(x, y, z).getBlockData().getAsString(),
                    axis.charAt(0));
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

    private String lintRegion(Args args) {
        String worldName = args.string("world");
        Box box = box(args);
        if (box.volume() > MAX_DETAIL_BLOCKS) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the maximum is "
                + MAX_DETAIL_BLOCKS + ". Check it in parts");
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            checkHeight(world, box);
            Map<String, List<String>> findings = new LinkedHashMap<>();
            box.forEach((x, y, z) -> lint(world.getBlockAt(x, y, z), box, findings));
            FloatingBlocks.find(box, p -> world.getType(p.x(), p.y(), p.z()).isSolid(),
                p -> world.getType(p.x(), p.y(), p.z()).isSolid()).forEach(c -> add(findings, "floating",
                "group of " + c.size() + " solid blocks from " + c.min().x() + " " + c.min().y() + " " + c.min().z()
                    + " to " + c.max().x() + " " + c.max().y() + " " + c.max().z()));
            if (findings.isEmpty()) {
                return "No problems found in " + box.volume() + " blocks";
            }
            StringBuilder out = new StringBuilder("Checked " + box.volume() + " blocks\n");
            findings.forEach((rule, lines) -> {
                out.append(rule).append(": ").append(lines.size()).append('\n');
                lines.stream().limit(MAX_EXAMPLES).forEach(l -> out.append("  ").append(l).append('\n'));
                if (lines.size() > MAX_EXAMPLES) {
                    out.append("  ... and ").append(lines.size() - MAX_EXAMPLES).append(" more\n");
                }
            });
            return out.toString();
        });
    }

    private static void lint(Block block, Box box, Map<String, List<String>> findings) {
        BlockData data = block.getBlockData();
        if (data.getMaterial().isAir()) {
            return;
        }
        String where = block.getX() + " " + block.getY() + " " + block.getZ() + " ";
        if (!data.isSupported(block)) {
            add(findings, "unsupported", where + data.getAsString(false));
        }
        if (data instanceof Door door) {
            Block other = block.getRelative(door.getHalf() == Bisected.Half.BOTTOM ? BlockFace.UP : BlockFace.DOWN);
            boolean complete = other.getBlockData() instanceof Door otherDoor && otherDoor.getMaterial() == door.getMaterial()
                && otherDoor.getHalf() != door.getHalf();
            if (!complete) {
                add(findings, "door_half", where + door.getMaterial().getKey().getKey() + " has no "
                    + (door.getHalf() == Bisected.Half.BOTTOM ? "upper" : "lower") + " half");
            }
        }
        if (data instanceof TrapDoor trapdoor) {
            for (BlockFace face : List.of(BlockFace.EAST, BlockFace.SOUTH, BlockFace.UP)) {
                if (block.getRelative(face).getBlockData() instanceof TrapDoor other && other.isOpen() != trapdoor.isOpen()) {
                    add(findings, "trapdoor_mixed", where + "next to a trapdoor at "
                        + block.getRelative(face).getX() + " " + block.getRelative(face).getY() + " "
                        + block.getRelative(face).getZ() + ", one is open and one is closed");
                }
            }
        }
    }

    private String findDarkSpots(Args args) {
        String worldName = args.string("world");
        Box box = box(args);
        int maxLight = args.integer("max_light", 0);
        if (maxLight < 0 || maxLight > 15) {
            throw new IllegalArgumentException("'max_light' must be between 0 and 15");
        }
        if (box.volume() > MAX_LIGHT_BLOCKS) {
            throw new IllegalArgumentException("The region has " + box.volume() + " blocks, the maximum is "
                + MAX_LIGHT_BLOCKS + ". Check it in parts");
        }
        return mainThread.call(() -> {
            World world = world(worldName);
            checkHeight(world, box);
            List<String> spots = new ArrayList<>();
            int[] total = {0};
            box.forEach((x, y, z) -> {
                Block block = world.getBlockAt(x, y, z);
                if (isFree(block) && isFree(block.getRelative(BlockFace.UP))
                    && block.getRelative(BlockFace.DOWN).getBlockData().isFaceSturdy(BlockFace.UP, BlockSupport.FULL)
                    && block.getLightFromBlocks() <= maxLight) {
                    total[0]++;
                    if (spots.size() < MAX_DARK_SPOTS) {
                        spots.add(x + " " + y + " " + z + " (block light " + block.getLightFromBlocks() + ")");
                    }
                }
            });
            if (total[0] == 0) {
                return "No spawnable spots with block light up to " + maxLight + " in " + box.volume() + " blocks";
            }
            return total[0] + " spawnable spots with block light up to " + maxLight + ", showing " + spots.size()
                + ":\n" + String.join("\n", spots);
        });
    }

    private static boolean isFree(Block block) {
        return block.isPassable() && !block.isLiquid();
    }

    private static void add(Map<String, List<String>> findings, String rule, String line) {
        findings.computeIfAbsent(rule, r -> new ArrayList<>()).add(line);
    }

    private record Area(String world, int x1, int z1, int x2, int z2, int step, HeightMap map, boolean generate) {
    }

    private Area area(Args args) {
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
        return new Area(args.string("world"), x1, z1, x2, z2, step, map, args.bool("generate", true));
    }

    private static Box box(Args args) {
        return Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
    }

    private static void checkHeight(World world, Box box) {
        if (box.minY() < world.getMinHeight() || box.maxY() >= world.getMaxHeight()) {
            throw new IllegalArgumentException("The region is outside the world height "
                + world.getMinHeight() + ".." + (world.getMaxHeight() - 1));
        }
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
