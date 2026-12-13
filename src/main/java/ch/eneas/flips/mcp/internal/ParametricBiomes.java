package ch.eneas.flips.mcp.internal;

import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.WorldInfo;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ParametricBiomes extends BiomeProvider {
    private final Terrain terrain;
    private final Map<String, Biome> biomes = new LinkedHashMap<>();
    private final Biome single;

    ParametricBiomes(Terrain terrain) {
        this.terrain = terrain;
        String configured = terrain.spec().biome();
        if (configured.equals(TerrainSpec.CLIMATE)) {
            single = null;
            ClimateTable.all().forEach(n -> biomes.put(n, lookup(n)));
        } else {
            single = lookup(configured);
            biomes.put(configured, single);
        }
    }

    @Override
    public Biome getBiome(WorldInfo info, int x, int y, int z) {
        if (single != null) {
            return single;
        }
        TerrainSpec spec = terrain.spec();
        HeightField field = terrain.field(info);
        int height = field.surface(x, z, info.getMinHeight(), info.getMaxHeight());
        return biomes.get(ClimateTable.pick(field.temperature(x, z), field.moisture(x, z), height, spec.seaLevel(),
            spec.mountainHeight()));
    }

    @Override
    public List<Biome> getBiomes(WorldInfo info) {
        return List.copyOf(biomes.values());
    }

    private static Biome lookup(String name) {
        NamespacedKey key = NamespacedKey.fromString(name.contains(":") ? name : "minecraft:" + name);
        Biome biome = key == null ? null : RegistryAccess.registryAccess().getRegistry(RegistryKey.BIOME).get(key);
        if (biome == null) {
            throw new IllegalArgumentException("Unknown biome '" + name + "'");
        }
        return biome;
    }
}
