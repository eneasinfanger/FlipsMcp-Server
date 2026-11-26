package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonElement;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

record TerrainSpec(
    int baseHeight,
    int amplitude,
    int featureSize,
    int octaves,
    int seaLevel,
    String surface,
    String subsurface,
    String stone,
    String fluid,
    String beach,
    boolean bedrock,
    boolean caves,
    String biome,
    int trees,
    String treeLog,
    String treeLeaves,
    int boulders,
    List<Ore> ores
) {
    static final String CLIMATE = "climate";
    private static final Pattern BIOME = Pattern.compile("[a-z0-9_.-]+(:[a-z0-9_./-]+)?");
    private static final int MAX_ORES = 16;

    record Ore(String block, int size, int count, int minY, int maxY) {
    }

    TerrainSpec {
        ores = List.copyOf(ores);
    }

    static TerrainSpec from(Args a) {
        String biome = a.string("biome", CLIMATE);
        if (!biome.equals(CLIMATE) && !BIOME.matcher(biome).matches()) {
            throw new IllegalArgumentException("'biome' must be 'climate' or a biome like 'plains'");
        }
        return new TerrainSpec(
            ranged(a, "base_height", 64, -32, 250),
            ranged(a, "amplitude", 24, 0, 120),
            ranged(a, "feature_size", 80, 8, 2000),
            ranged(a, "octaves", 4, 1, 8),
            ranged(a, "sea_level", 62, -63, 250),
            a.string("surface", "grass_block"),
            a.string("subsurface", "dirt"),
            a.string("stone", "stone"),
            a.string("fluid", "water"),
            a.string("beach", "sand"),
            a.bool("bedrock", true),
            a.bool("caves", false),
            biome,
            ranged(a, "trees", 2, 0, 16),
            a.string("tree_log", "oak_log"),
            a.string("tree_leaves", "oak_leaves"),
            ranged(a, "boulders", 0, 0, 8),
            ores(a)
        );
    }

    int mountainHeight() {
        return baseHeight + (int) (amplitude * 0.6);
    }

    private static List<Ore> ores(Args a) {
        List<Ore> ores = new ArrayList<>();
        if (!a.has("ores")) {
            return ores;
        }
        for (JsonElement e : a.array("ores")) {
            Args o = Args.of(e);
            int minY = ranged(o, "min_y", -64, -64, 320);
            int maxY = ranged(o, "max_y", 64, -64, 320);
            if (maxY < minY) {
                throw new IllegalArgumentException("An ore has 'max_y' below 'min_y'");
            }
            ores.add(new Ore(o.string("block"), ranged(o, "size", 8, 1, 64), ranged(o, "count", 8, 1, 64), minY, maxY));
        }
        if (ores.size() > MAX_ORES) {
            throw new IllegalArgumentException("At most " + MAX_ORES + " ores are allowed");
        }
        return ores;
    }

    private static int ranged(Args a, String name, int fallback, int min, int max) {
        int value = a.integer(name, fallback);
        if (value < min || value > max) {
            throw new IllegalArgumentException("'" + name + "' must be between " + min + " and " + max);
        }
        return value;
    }
}
