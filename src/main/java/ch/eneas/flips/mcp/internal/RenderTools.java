package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.HeightMap;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Pictures of the world, so that a client that can look at images can judge a build, not only read about it.
 */
final class RenderTools implements ToolProvider {
    private static final int MAX_CELLS = 65_536;
    private static final int MAX_PIXELS = 1024;
    private static final int UNGENERATED = 0x404040;
    private static final int SKY = 0xA8D4F0;
    private static final int WATER = 0x3F76E4;
    private static final int UNKNOWN = 0x888888;

    private final Chunks chunks;

    RenderTools(Chunks chunks) {
        this.chunks = chunks;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            McpTool.image("render_top_down", "Renders a top-down picture of an area in the colors of a map item, "
                + "with slopes shaded and water darker where it is deeper. At most " + MAX_CELLS + " sampled columns "
                + "(256 by 256), at most " + MAX_PIXELS + " pixels wide. Use 'step' to sample every n-th column, which "
                + "covers 'step' times the length, but a call may still touch only max-chunks-per-call chunks (1024 by "
                + "default). Chunks that are not generated are dark grey, "
                + "nothing is generated.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"z2":{"type":"integer"},
                      "step":{"type":"integer","minimum":1,"maximum":64,"description":"Distance between sampled columns, default 1. Use it for an overview of a large area"},
                      "scale":{"type":"integer","minimum":1,"maximum":16,"description":"Pixels per sampled column, default as large as fits"}
                    },"required":["world","x1","z1","x2","z2"]}"""), this::topDown),
            McpTool.image("render_biomes", "Renders a top-down overview of the biomes of an area: every sampled column "
                + "has the color of its biome, with slopes shaded, and the text lists which color is which biome. Use "
                + "'step' to sample every n-th column. At most " + MAX_CELLS + " sampled columns, at most " + MAX_PIXELS
                + " pixels wide, and a call may touch only max-chunks-per-call chunks. Chunks that are not generated "
                + "are dark grey, nothing is generated.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"z2":{"type":"integer"},
                      "step":{"type":"integer","minimum":1,"maximum":64,"description":"Distance between sampled columns, default 1"},
                      "scale":{"type":"integer","minimum":1,"maximum":16,"description":"Pixels per sampled column, default as large as fits"}
                    },"required":["world","x1","z1","x2","z2"]}"""), this::biomes),
            McpTool.image("render_section", "Renders a vertical cross-section as a picture, in the colors of a map "
                + "item: the plane x=<at> (z goes left to right) or z=<at> (x goes left to right) between two "
                + "heights. Air is light blue, chunks that are not generated are dark grey. At most "
                + MAX_CELLS + " blocks in the picture and " + MAX_PIXELS + " pixels wide.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "plane":{"type":"string","enum":["x","z"],"description":"The coordinate that is fixed"},
                      "at":{"type":"integer","description":"The value of the fixed coordinate"},
                      "from":{"type":"integer","description":"First value of the other horizontal coordinate"},
                      "to":{"type":"integer"},
                      "y1":{"type":"integer"},"y2":{"type":"integer"},
                      "scale":{"type":"integer","minimum":1,"maximum":16,"description":"Pixels per block, default as large as fits"}
                    },"required":["world","plane","at","from","to","y1","y2"]}"""), this::section)
        );
    }

    private McpTool.ImageResult topDown(Args args) {
        int minX = Math.min(args.integer("x1"), args.integer("x2"));
        int maxX = Math.max(args.integer("x1"), args.integer("x2"));
        int minZ = Math.min(args.integer("z1"), args.integer("z2"));
        int maxZ = Math.max(args.integer("z1"), args.integer("z2"));
        int step = args.integer("step", 1);
        if (step < 1 || step > 64) {
            throw new IllegalArgumentException("'step' must be between 1 and 64");
        }
        int cols = (maxX - minX) / step + 1;
        int rows = (maxZ - minZ) / step + 1;
        checkSize(cols, rows);
        int scale = scale(args, cols);
        Set<Long> needed = chunks.columns(minX, minZ - step, maxX, maxZ, step);
        return chunks.read(args.string("world"), needed, false, (world, loaded) -> {
            int[] colors = new int[cols * rows];
            int[] heights = new int[(rows + 1) * cols];
            for (int row = -1; row < rows; row++) {
                for (int col = 0; col < cols; col++) {
                    int x = minX + col * step;
                    int z = minZ + row * step;
                    int color = UNGENERATED;
                    int height = world.getMinHeight();
                    boolean known = loaded.test(ChunkAreas.key(x >> 4, z >> 4));
                    boolean water = false;
                    if (known) {
                        int y = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
                        Block block = world.getBlockAt(x, y, z);
                        height = y;
                        if (block.isLiquid()) {
                            int depth = 0;
                            while (y - depth > world.getMinHeight() && world.getBlockAt(x, y - depth, z).isLiquid()) {
                                depth++;
                            }
                            height = y - depth;
                            color = PngImage.shade(WATER, PngImage.depth(depth));
                            water = true;
                        } else {
                            color = mapColor(block.getBlockData());
                        }
                    }
                    heights[(row + 1) * cols + col] = height;
                    if (row >= 0) {
                        int north = heights[row * cols + col];
                        colors[row * cols + col] = known && !water
                            ? PngImage.shade(color, PngImage.slope(height, north)) : color;
                    }
                }
            }
            return new McpTool.ImageResult("Top-down view of " + world.getName() + ": x=" + minX + ".." + maxX
                + " from left to right, z=" + minZ + ".." + maxZ + " from top (north) to bottom, "
                + (step > 1 ? "one column every " + step + " blocks, " + scale + " pixels per column."
                    : scale + " pixels per block."), PngImage.encode(colors, cols, rows, scale));
        });
    }

    private McpTool.ImageResult biomes(Args args) {
        int minX = Math.min(args.integer("x1"), args.integer("x2"));
        int maxX = Math.max(args.integer("x1"), args.integer("x2"));
        int minZ = Math.min(args.integer("z1"), args.integer("z2"));
        int maxZ = Math.max(args.integer("z1"), args.integer("z2"));
        int step = args.integer("step", 1);
        if (step < 1 || step > 64) {
            throw new IllegalArgumentException("'step' must be between 1 and 64");
        }
        int cols = (maxX - minX) / step + 1;
        int rows = (maxZ - minZ) / step + 1;
        checkSize(cols, rows);
        int scale = scale(args, cols);
        Set<Long> needed = chunks.columns(minX, minZ - step, maxX, maxZ, step);
        return chunks.read(args.string("world"), needed, false, (world, loaded) -> {
            int[] colors = new int[cols * rows];
            int[] heights = new int[(rows + 1) * cols];
            Map<String, Integer> legend = new TreeMap<>();
            for (int row = -1; row < rows; row++) {
                for (int col = 0; col < cols; col++) {
                    int x = minX + col * step;
                    int z = minZ + row * step;
                    int color = UNGENERATED;
                    int height = world.getMinHeight();
                    if (loaded.test(ChunkAreas.key(x >> 4, z >> 4))) {
                        height = world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
                        String biome = world.getBiome(x, height, z).getKey().toString();
                        color = BiomeColors.of(biome);
                        if (row >= 0) {
                            legend.merge(biome, 1, Integer::sum);
                            color = PngImage.shade(color, PngImage.slope(height, heights[row * cols + col]));
                        }
                    }
                    heights[(row + 1) * cols + col] = height;
                    if (row >= 0) {
                        colors[row * cols + col] = color;
                    }
                }
            }
            StringBuilder text = new StringBuilder("Biomes of " + world.getName() + ": x=" + minX + ".." + maxX
                + " from left to right, z=" + minZ + ".." + maxZ + " from top (north) to bottom, one column every "
                + step + " blocks, " + scale + " pixels per column. Legend (color, biome, sampled columns):");
            legend.forEach((biome, count) -> text.append(String.format("%n#%06X %s %d", BiomeColors.of(biome), biome,
                count)));
            return new McpTool.ImageResult(text.toString(), PngImage.encode(colors, cols, rows, scale));
        });
    }

    private McpTool.ImageResult section(Args args) {
        String plane = args.string("plane");
        if (!plane.equals("x") && !plane.equals("z")) {
            throw new IllegalArgumentException("'plane' must be x or z");
        }
        int at = args.integer("at");
        int from = Math.min(args.integer("from"), args.integer("to"));
        int to = Math.max(args.integer("from"), args.integer("to"));
        int minY = Math.min(args.integer("y1"), args.integer("y2"));
        int maxY = Math.max(args.integer("y1"), args.integer("y2"));
        int cols = to - from + 1;
        int rows = maxY - minY + 1;
        checkSize(cols, rows);
        int scale = scale(args, cols);
        int lineX1 = plane.equals("z") ? from : at;
        int lineZ1 = plane.equals("z") ? at : from;
        int lineX2 = plane.equals("z") ? to : at;
        int lineZ2 = plane.equals("z") ? at : to;
        return chunks.read(args.string("world"), chunks.rectangle(lineX1, lineZ1, lineX2, lineZ2), false, (world, loaded) -> {
            if (minY < world.getMinHeight() || maxY >= world.getMaxHeight()) {
                throw new IllegalArgumentException("The picture is outside the world height " + world.getMinHeight()
                    + ".." + (world.getMaxHeight() - 1));
            }
            int[] colors = new int[cols * rows];
            for (int col = 0; col < cols; col++) {
                int x = plane.equals("z") ? from + col : at;
                int z = plane.equals("z") ? at : from + col;
                boolean generated = loaded.test(ChunkAreas.key(x >> 4, z >> 4));
                for (int row = 0; row < rows; row++) {
                    int y = maxY - row;
                    int color = UNGENERATED;
                    if (generated) {
                        Block block = world.getBlockAt(x, y, z);
                        color = block.getType().isAir() ? SKY : mapColor(block.getBlockData());
                    }
                    colors[row * cols + col] = color;
                }
            }
            return new McpTool.ImageResult("Section of " + world.getName() + " at " + plane + "=" + at + ": "
                + (plane.equals("z") ? "x" : "z") + "=" + from + ".." + to + " from left to right, y=" + maxY
                + " at the top down to y=" + minY + ", " + scale + " pixels per block.",
                PngImage.encode(colors, cols, rows, scale));
        });
    }

    private static int mapColor(BlockData data) {
        int rgb = data.getMapColor().asRGB();
        return rgb == 0 ? UNKNOWN : rgb;
    }

    private static void checkSize(int cols, int rows) {
        if ((long) cols * rows > MAX_CELLS) {
            throw new IllegalArgumentException("The picture has " + (long) cols * rows + " blocks, the limit is "
                + MAX_CELLS + " (for example 256 by 256)");
        }
    }

    private static int scale(Args args, int cols) {
        int fits = Math.max(1, MAX_PIXELS / cols);
        int wanted = args.integer("scale", Math.min(16, fits));
        return Math.max(1, Math.min(wanted, fits));
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
