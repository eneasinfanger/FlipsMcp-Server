package ch.eneas.flips.mcp.internal;

import org.bukkit.generator.WorldInfo;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shares the noise between the generator, the biome provider and the populator of a world.
 */
final class Terrain {
    private final TerrainSpec spec;
    private final Map<Long, HeightField> fields = new ConcurrentHashMap<>();

    Terrain(TerrainSpec spec) {
        this.spec = spec;
    }

    TerrainSpec spec() {
        return spec;
    }

    HeightField field(WorldInfo info) {
        return fields.computeIfAbsent(info.getSeed(), s -> new HeightField(s, spec));
    }
}
