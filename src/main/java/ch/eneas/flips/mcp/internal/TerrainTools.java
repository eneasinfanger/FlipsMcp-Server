package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.fastasyncworldedit.core.registry.state.PropertyKey;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.sk89q.worldedit.function.mask.BlockTypeMask;
import com.sk89q.worldedit.function.mask.Mask;
import com.sk89q.worldedit.function.pattern.Pattern;
import com.sk89q.worldedit.registry.state.Property;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockType;
import com.sk89q.worldedit.world.block.BlockTypes;
import com.sk89q.worldedit.math.BlockVector3;
import com.sk89q.worldedit.math.convolution.GaussianKernel;
import com.sk89q.worldedit.math.convolution.HeightMap;
import com.sk89q.worldedit.math.convolution.HeightMapFilter;
import com.sk89q.worldedit.regions.CuboidRegion;
import com.sk89q.worldedit.regions.Region;
import com.sk89q.worldedit.world.World;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Terrain tools backed by FastAsyncWorldEdit. Only load this class if the plugin is installed.
 */
final class TerrainTools implements ToolProvider {
    private static final long MAX_COLUMNS = 250_000;
    private static final int MAX_PATH_POINTS = 256;
    private static final int MAX_PATH_WIDTH = 33;
    private static final String MASK_DESCRIPTION = "Optional. Only blocks matching this mask count as terrain, "
        + "for example 'grass_block,dirt,stone,snow_block' so trees are ignored";
    private static final String AREA = """
        "world":{"type":"string"},
        "x1":{"type":"integer"},"z1":{"type":"integer"},"x2":{"type":"integer"},"z2":{"type":"integer"},
        "y1":{"type":"integer","description":"Lowest y that counts, default the bottom of the world"},
        "y2":{"type":"integer","description":"Highest y that counts, default the top of the world"}""";

    private final FaweEdits edits;

    TerrainTools(FaweEdits edits) {
        this.edits = edits;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("smooth_terrain", "Smooths the surface of an area with a Gaussian filter, raising valleys and "
                + "lowering bumps. Without a mask, trees and other solid blocks count as terrain. At most "
                + MAX_COLUMNS + " columns. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{%s,
                      "iterations":{"type":"integer","minimum":1,"maximum":30,"description":"Default 1"},
                      "mask":{"type":"string","description":"%s"}
                    },"required":["world","x1","z1","x2","z2"]}""".formatted(AREA, MASK_DESCRIPTION)), this::smooth),
            new McpTool("naturalize_terrain", "Turns the top 3 layers of the surface into grass, dirt and dirt and "
                + "everything below into stone, like natural terrain. At most " + MAX_COLUMNS
                + " columns. Can be undone with undo.",
                FaweEdits.withWhere(schema("""
                    {"type":"object","properties":{%s},"required":["world","x1","z1","x2","z2"]}""".formatted(AREA))),
                this::naturalize),
            new McpTool("overlay_terrain", "Places a pattern on top of the surface block of every column of an area. "
                + "At most " + MAX_COLUMNS + " columns. Can be undone with undo.",
                FaweEdits.withWhere(schema("""
                    {"type":"object","properties":{%s,
                      "pattern":{"type":"string","description":"A WorldEdit pattern like 'snow_block' or '70%%grass_block,30%%moss_block'"}
                    },"required":["world","x1","z1","x2","z2","pattern"]}""".formatted(AREA))), this::overlay),
            new McpTool("replace_surface", "Replaces the top blocks of every column of an area with a pattern. The "
                + "surface of a column is its highest block that matches 'terrain' (by default any solid block), so "
                + "use 'terrain' to ignore trees and buildings. 'where' limits the replacement to blocks that match a "
                + "mask. At most " + MAX_COLUMNS + " columns. Can be undone with undo.",
                FaweEdits.withWhere(schema("""
                    {"type":"object","properties":{%s,
                      "pattern":{"type":"string","description":"A WorldEdit pattern like 'snow_block' or '70%%grass_block,30%%moss_block'"},
                      "depth":{"type":"integer","minimum":1,"maximum":16,"description":"How many blocks to replace from the surface down, default 1"},
                      "terrain":{"type":"string","description":"%s"}
                    },"required":["world","x1","z1","x2","z2","pattern"]}""".formatted(AREA, MASK_DESCRIPTION))),
                this::replaceSurface),
            new McpTool("paint_path", "Paints a road or path that follows the terrain: a pattern on the surface of "
                + "every column within half the width of a line through the points (x, z), or of a smooth curve through "
                + "them with 'smooth'. The surface of a column is its highest block that matches 'terrain' (by default "
                + "any solid block), so use 'terrain' to ignore trees. It does not build stairs or slabs, so steep "
                + "sections stay as steep as the ground. 'where' limits the painting to blocks that match a mask. At "
                + "most " + MAX_COLUMNS + " columns and " + MAX_PATH_POINTS + " points. Can be undone with undo.",
                FaweEdits.withWhere(schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "points":{"type":"array","minItems":1,"maxItems":%d,"items":{"type":"object","properties":{
                        "x":{"type":"integer"},"z":{"type":"integer"}},"required":["x","z"]}},
                      "width":{"type":"integer","minimum":1,"maximum":%d,"description":"Width in blocks, default 3"},
                      "pattern":{"type":"string","description":"A WorldEdit pattern like 'dirt_path' or '70%%gravel,30%%coarse_dirt'"},
                      "smooth":{"type":"boolean","description":"A curve through the points instead of straight lines, default false"},
                      "depth":{"type":"integer","minimum":1,"maximum":8,"description":"How many blocks to replace from the surface down, default 1"},
                      "terrain":{"type":"string","description":"%s"},
                      "skip_water":{"type":"boolean","description":"Leave columns alone whose surface is under water, default false"},
                      "y1":{"type":"integer","description":"Lowest y that counts, default the bottom of the world"},
                      "y2":{"type":"integer","description":"Highest y that counts, default the top of the world"}
                    },"required":["world","points","pattern"]}""".formatted(MAX_PATH_POINTS, MAX_PATH_WIDTH,
                    MASK_DESCRIPTION))), this::paintPath),
            new McpTool("clear_trees", "Removes the logs, leaves and vines inside a box with air, which clears whole "
                + "trees if the box contains them. Wooden parts of buildings inside the box are removed too. With "
                + "whole_trees every tree that has a log inside the box is removed completely, with the branches, "
                + "leaves and vines that reach out of the box (up to " + Trees.MARGIN_XZ + " blocks sideways and "
                + Trees.MARGIN_Y + " up or down), and trees that only have leaves or branches in the box stay. Logs of "
                + "a building that touch a tree go with it. The result says how many trees were removed. At most the "
                + "FAWE block limit. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "vines":{"type":"boolean","description":"Also remove vines, default true"},
                      "whole_trees":{"type":"boolean","description":"Remove complete trees whose trunk is in the box instead of everything in the box, default false"}
                    },"required":["world","x1","y1","z1","x2","y2","z2"]}"""), this::clearTrees),
            new McpTool("feather_terrain", "Blends the terrain around a flat platform into the platform's edge height, "
                + "replacing a hand-built slope. The rectangle (x1, z1, x2, z2) is the platform and stays as it is. "
                + "Around it, within 'width' blocks, the ground changes smoothly from the platform's height to "
                + "the natural height. The platform's height is 'edge_y', or by default the most common height along "
                + "the platform's border, so a few buildings on the edge do not matter. Terrain is raised with its "
                + "own blocks and water is not raised. At most "
                + MAX_COLUMNS + " columns including the ring. Can be undone with undo.",
                schema("""
                    {"type":"object","properties":{%s,
                      "width":{"type":"integer","minimum":1,"maximum":64,"description":"Size of the slope ring in blocks"},
                      "edge_y":{"type":"integer","description":"Height of the platform's top block, default the most common height along its border"},
                      "mask":{"type":"string","description":"%s"}
                    },"required":["world","x1","z1","x2","z2","width"]}""".formatted(AREA, MASK_DESCRIPTION)),
                this::feather)
        );
    }

    private String smooth(Args args) {
        World world = edits.world(args.string("world"));
        int iterations = args.integer("iterations", 1);
        if (iterations < 1 || iterations > 30) {
            throw new IllegalArgumentException("'iterations' must be between 1 and 30");
        }
        String mask = args.string("mask", null);
        Region region = region(world, args, 0);
        return edits.edit(world, "Smoothed", (session, context) -> {
            Mask m = mask == null ? null : FaweEdits.mask(mask, context);
            return new HeightMap(session, region, m)
                .applyFilter(new HeightMapFilter(new GaussianKernel(5, 1.0)), iterations);
        });
    }

    private String naturalize(Args args) {
        World world = edits.world(args.string("world"));
        Region region = region(world, args, 0);
        return edits.edit(world, "Naturalized", FaweEdits.whereOnly(args), (session, context) ->
            session.naturalizeCuboidBlocks(region));
    }

    private String overlay(Args args) {
        World world = edits.world(args.string("world"));
        String pattern = args.string("pattern");
        Region region = region(world, args, 0);
        return edits.edit(world, "Overlaid", FaweEdits.whereOnly(args), (session, context) ->
            session.overlayCuboidBlocks(region, FaweEdits.pattern(pattern, context)));
    }

    private String replaceSurface(Args args) {
        World world = edits.world(args.string("world"));
        String pattern = args.string("pattern");
        String terrain = args.string("terrain", null);
        int depth = args.integer("depth", 1);
        if (depth < 1 || depth > 16) {
            throw new IllegalArgumentException("'depth' must be between 1 and 16");
        }
        Region region = region(world, args, 0);
        return edits.edit(world, "Replaced the surface of", FaweEdits.whereOnly(args), (session, context) -> {
            Pattern p = FaweEdits.pattern(pattern, context);
            Mask surface = terrain == null ? null : FaweEdits.mask(terrain, context);
            int minX = region.getMinimumPoint().x();
            int minY = region.getMinimumPoint().y();
            int minZ = region.getMinimumPoint().z();
            int maxY = region.getMaximumPoint().y();
            int changed = 0;
            for (int x = minX; x <= region.getMaximumPoint().x(); x++) {
                for (int z = minZ; z <= region.getMaximumPoint().z(); z++) {
                    int top = surface == null ? session.getHighestTerrainBlock(x, z, minY, maxY)
                        : session.getHighestTerrainBlock(x, z, minY, maxY, surface);
                    for (int y = top; y > top - depth && y >= minY; y--) {
                        if (session.setBlock(x, y, z, p)) {
                            changed++;
                        }
                    }
                }
            }
            return changed;
        });
    }

    private String paintPath(Args args) {
        World world = edits.world(args.string("world"));
        String pattern = args.string("pattern");
        String terrain = args.string("terrain", null);
        int width = args.integer("width", 3);
        int depth = args.integer("depth", 1);
        boolean skipWater = args.bool("skip_water", false);
        if (width < 1 || width > MAX_PATH_WIDTH || depth < 1 || depth > 8) {
            throw new IllegalArgumentException("'width' must be between 1 and " + MAX_PATH_WIDTH
                + " and 'depth' between 1 and 8");
        }
        List<PathColumns.Point> points = new ArrayList<>();
        for (JsonElement e : args.array("points")) {
            Args point = Args.of(e);
            points.add(new PathColumns.Point(point.integer("x"), point.integer("z")));
        }
        if (points.isEmpty() || points.size() > MAX_PATH_POINTS) {
            throw new IllegalArgumentException("'points' needs 1 to " + MAX_PATH_POINTS + " entries");
        }
        Set<PathColumns.Column> columns = PathColumns.cover(points, width, args.bool("smooth", false), MAX_COLUMNS);
        int minY = args.integer("y1", world.getMinY());
        int maxY = args.integer("y2", world.getMaxY());
        int lowest = Math.min(minY, maxY);
        int highest = Math.max(minY, maxY);
        return edits.edit(world, "Painted a path of", FaweEdits.whereOnly(args), (session, context) -> {
            Pattern p = FaweEdits.pattern(pattern, context);
            Mask surface = terrain == null ? null : FaweEdits.mask(terrain, context);
            int changed = 0;
            for (PathColumns.Column c : columns) {
                int top = surface == null ? session.getHighestTerrainBlock(c.x(), c.z(), lowest, highest)
                    : session.getHighestTerrainBlock(c.x(), c.z(), lowest, highest, surface);
                if (session.getBlock(BlockVector3.at(c.x(), top, c.z())).getBlockType().getMaterial().isAir()) {
                    continue;
                }
                if (skipWater && top < highest
                    && session.getBlock(BlockVector3.at(c.x(), top + 1, c.z())).getBlockType() == BlockTypes.WATER) {
                    continue;
                }
                for (int y = top; y > top - depth && y >= lowest; y--) {
                    if (session.setBlock(c.x(), y, c.z(), p)) {
                        changed++;
                    }
                }
            }
            return changed;
        });
    }

    private String clearTrees(Args args) {
        World world = edits.world(args.string("world"));
        Box box = FaweEdits.box(args);
        boolean vines = args.bool("vines", true);
        edits.checkVolume(box.volume());
        if (args.bool("whole_trees", false)) {
            return clearWholeTrees(world, box, vines);
        }
        Region region = FaweEdits.region(world, box);
        return edits.edit(world, "Cleared", (session, context) -> {
            List<BlockType> types = BlockType.REGISTRY.values().stream()
                .filter(t -> {
                    String id = t.id();
                    return id.endsWith("_log") || id.endsWith("_wood") || id.endsWith("_leaves")
                        || id.endsWith("_stem") && !id.contains("pumpkin") && !id.contains("melon")
                        || vines && (id.equals("minecraft:vine") || id.equals("minecraft:cave_vines")
                        || id.equals("minecraft:cave_vines_plant"));
                })
                .toList();
            return session.replaceBlocks(region, new BlockTypeMask(session, types),
                BlockTypes.AIR.getDefaultState());
        });
    }

    private String clearWholeTrees(World world, Box box, boolean vines) {
        int[] trees = {0};
        return edits.edit(world, "Cleared", FaweEdits.Options.NONE, (session, context) -> {
            Trees.Grid grid = new Trees.Grid() {
                @Override
                public Trees.Kind kind(int x, int y, int z) {
                    return Trees.kindOf(session.getBlock(BlockVector3.at(x, y, z)).getBlockType().id(), vines);
                }

                @Override
                public int leafDistance(int x, int y, int z) {
                    BlockState block = session.getBlock(BlockVector3.at(x, y, z));
                    Property<Integer> distance = block.getBlockType().getProperty(PropertyKey.DISTANCE);
                    return distance == null ? 0 : block.getState(distance);
                }
            };
            Trees.Result found = Trees.find(box, grid, edits.maxBlocks());
            trees[0] = found.trees();
            int changed = 0;
            for (Pos p : found.blocks()) {
                if (session.setBlock(p.x(), p.y(), p.z(), BlockTypes.AIR.getDefaultState())) {
                    changed++;
                }
            }
            return changed;
        }, () -> ", " + trees[0] + " trees");
    }

    private String feather(Args args) {
        World world = edits.world(args.string("world"));
        int ring = args.integer("width");
        if (ring < 1 || ring > 64) {
            throw new IllegalArgumentException("'width' must be between 1 and 64");
        }
        String mask = args.string("mask", null);
        Integer edgeY = args.has("edge_y") ? args.integer("edge_y") : null;
        Box platform = Box.of(args.integer("x1"), 0, args.integer("z1"), args.integer("x2"), 0, args.integer("z2"));
        Region region = region(world, args, ring);
        return edits.edit(world, "Feathered", (session, context) -> {
            Mask m = mask == null ? null : FaweEdits.mask(mask, context);
            int minX = region.getMinimumPoint().x();
            int minZ = region.getMinimumPoint().z();
            int width = region.getWidth();
            int length = region.getLength();
            int minY = region.getMinimumPoint().y();
            int maxY = region.getMaximumPoint().y();
            int[] current = new int[width * length];
            for (int row = 0; row < length; row++) {
                for (int column = 0; column < width; column++) {
                    current[row * width + column] = m == null
                        ? session.getHighestTerrainBlock(minX + column, minZ + row, minY, maxY)
                        : session.getHighestTerrainBlock(minX + column, minZ + row, minY, maxY, m);
                }
            }
            int platformHeight = edgeY != null ? edgeY
                : FeatherBlend.platformHeight(current, minX, minZ, width, length, platform);
            int[] target = FeatherBlend.target(current, minX, minZ, width, length, platform, ring, platformHeight);
            return new HeightMap(session, region, current, false).apply(target);
        });
    }

    private static Region region(World world, Args args, int margin) {
        int minX = Math.min(args.integer("x1"), args.integer("x2")) - margin;
        int maxX = Math.max(args.integer("x1"), args.integer("x2")) + margin;
        int minZ = Math.min(args.integer("z1"), args.integer("z2")) - margin;
        int maxZ = Math.max(args.integer("z1"), args.integer("z2")) + margin;
        int y1 = args.integer("y1", world.getMinY());
        int y2 = args.integer("y2", world.getMaxY());
        long columns = (long) (maxX - minX + 1) * (maxZ - minZ + 1);
        if (columns > MAX_COLUMNS) {
            throw new IllegalArgumentException("The area has " + columns + " columns, the maximum is " + MAX_COLUMNS);
        }
        return new CuboidRegion(world, BlockVector3.at(minX, Math.min(y1, y2), minZ),
            BlockVector3.at(maxX, Math.max(y1, y2), maxZ));
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
