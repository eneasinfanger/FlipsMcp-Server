package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.HeightMap;
import org.bukkit.Material;
import org.bukkit.World;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Read-only tools that search an area: where a block is, and which biomes are where.
 */
final class SearchTools implements ToolProvider {
    private static final int DEFAULT_LIMIT = 200;
    private static final int MAX_LIMIT = 2000;
    private static final long MAX_CELLS = 16384;

    private final MainThread mainThread;
    private final long maxScanBlocks;

    SearchTools(MainThread mainThread, long maxScanBlocks) {
        this.mainThread = mainThread;
        this.maxScanBlocks = maxScanBlocks;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("find_blocks", "Lists the positions of blocks of the given types in a box, and how many there "
                + "are of each. Chunks that are not generated yet are skipped, not generated. Use it to find ores, "
                + "chests, spawners or stray blocks. At most " + maxScanBlocks + " blocks are scanned per call.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"y1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"y2":{"type":"integer"},"z2":{"type":"integer"},
                      "blocks":{"type":"array","minItems":1,"items":{"type":"string"},
                        "description":"Block ids without properties, like diamond_ore or minecraft:chest"},
                      "limit":{"type":"integer","minimum":1,"maximum":%d,"description":"Most positions to list, default %d"}
                    },"required":["world","x1","y1","z1","x2","y2","z2","blocks"]}""".formatted(MAX_LIMIT, DEFAULT_LIMIT)),
                this::findBlocks),
            new McpTool("get_biomes", "Returns a top-down map of the biomes of an area: one character per sampled "
                + "column, with a legend. The biome is read at the surface, or at 'y' if it is given. Chunks that are "
                + "not generated yet show as '?'. At most " + MAX_CELLS + " columns per call, use 'step' to sample "
                + "a larger area.",
                schema("""
                    {"type":"object","properties":{
                      "world":{"type":"string"},
                      "x1":{"type":"integer"},"z1":{"type":"integer"},
                      "x2":{"type":"integer"},"z2":{"type":"integer"},
                      "step":{"type":"integer","minimum":1,"maximum":64,"description":"Distance between sampled columns, default 1"},
                      "y":{"type":"integer","description":"Read the biome at this height instead of the surface"}
                    },"required":["world","x1","z1","x2","z2"]}"""), this::getBiomes)
        );
    }

    private String findBlocks(Args args) {
        Box box = Box.of(args.integer("x1"), args.integer("y1"), args.integer("z1"),
            args.integer("x2"), args.integer("y2"), args.integer("z2"));
        if (box.volume() > maxScanBlocks) {
            throw new IllegalArgumentException("The box has " + box.volume() + " blocks, the limit is " + maxScanBlocks
                + " (max-structure-blocks)");
        }
        int limit = Math.max(1, Math.min(MAX_LIMIT, args.integer("limit", DEFAULT_LIMIT)));
        Set<Material> wanted = EnumSet.noneOf(Material.class);
        for (JsonElement e : args.array("blocks")) {
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException("Every entry of 'blocks' must be a string");
            }
            Material material = Material.matchMaterial(e.getAsString().strip());
            if (material == null || !material.isBlock() || material.isLegacy()) {
                List<String> names = java.util.Arrays.stream(Material.values())
                    .filter(m -> m.isBlock() && !m.isLegacy()).map(m -> m.getKey().getKey()).toList();
                throw new IllegalArgumentException("Unknown block '" + e.getAsString() + "', did you mean "
                    + String.join(", ", Suggestions.closest(e.getAsString().replaceFirst("^minecraft:", ""), names, 5))
                    + "?");
            }
            wanted.add(material);
        }
        return mainThread.call(() -> {
            World world = world(args.string("world"));
            if (box.minY() < world.getMinHeight() || box.maxY() >= world.getMaxHeight()) {
                throw new IllegalArgumentException("The box is outside the world height " + world.getMinHeight()
                    + ".." + (world.getMaxHeight() - 1));
            }
            List<String> positions = new ArrayList<>();
            Map<String, Integer> counts = new TreeMap<>();
            int skipped = 0;
            for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
                for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                    if (!world.isChunkGenerated(cx, cz)) {
                        skipped++;
                        continue;
                    }
                    Chunk chunk = world.getChunkAt(cx, cz);
                    for (int x = Math.max(box.minX(), cx << 4); x <= Math.min(box.maxX(), (cx << 4) + 15); x++) {
                        for (int z = Math.max(box.minZ(), cz << 4); z <= Math.min(box.maxZ(), (cz << 4) + 15); z++) {
                            for (int y = box.minY(); y <= box.maxY(); y++) {
                                Material type = chunk.getBlock(x & 15, y, z & 15).getType();
                                if (wanted.contains(type)) {
                                    counts.merge(type.getKey().getKey(), 1, Integer::sum);
                                    if (positions.size() < limit) {
                                        positions.add(x + " " + y + " " + z + " " + type.getKey().getKey());
                                    }
                                }
                            }
                        }
                    }
                }
            }
            int total = counts.values().stream().mapToInt(Integer::intValue).sum();
            StringBuilder out = new StringBuilder("Found ").append(total).append(" blocks: ").append(counts);
            if (skipped > 0) {
                out.append("\n").append(skipped).append(" chunks in the box are not generated and were skipped.");
            }
            if (total > positions.size()) {
                out.append("\nListing the first ").append(positions.size()).append(" (x y z block):");
            } else if (total > 0) {
                out.append("\nx y z block:");
            }
            positions.forEach(p -> out.append("\n").append(p));
            return out.toString();
        });
    }

    private String getBiomes(Args args) {
        int x1 = args.integer("x1");
        int z1 = args.integer("z1");
        int x2 = args.integer("x2");
        int z2 = args.integer("z2");
        int step = Math.max(1, Math.min(64, args.integer("step", 1)));
        long cells = ((long) (Math.abs(x2 - x1) / step + 1)) * (Math.abs(z2 - z1) / step + 1);
        if (cells > MAX_CELLS) {
            throw new IllegalArgumentException("The area has " + cells + " sampled columns, the limit is " + MAX_CELLS
                + ", use a larger 'step' or a smaller area");
        }
        Integer fixedY = args.has("y") ? args.integer("y") : null;
        return mainThread.call(() -> {
            World world = world(args.string("world"));
            return SurfaceMap.format("Biomes", x1, z1, x2, z2, step, false, (x, z) -> {
                if (!world.isChunkGenerated(x >> 4, z >> 4)) {
                    return null;
                }
                int y = fixedY != null ? fixedY : world.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE);
                return new SurfaceMap.Column(world.getBiome(x, y, z).getKey().toString(), y);
            });
        });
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
