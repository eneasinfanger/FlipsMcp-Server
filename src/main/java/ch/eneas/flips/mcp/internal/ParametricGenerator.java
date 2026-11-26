package ch.eneas.flips.mcp.internal;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;

import java.util.List;
import java.util.Random;

final class ParametricGenerator extends ChunkGenerator {
    private final Terrain terrain;
    private final BlockData surface;
    private final BlockData subsurface;
    private final BlockData stone;
    private final BlockData fluid;
    private final BlockData beach;
    private final FeaturePopulator populator;

    ParametricGenerator(Terrain terrain) {
        this.terrain = terrain;
        TerrainSpec spec = terrain.spec();
        surface = parse("surface", spec.surface());
        subsurface = parse("subsurface", spec.subsurface());
        stone = parse("stone", spec.stone());
        fluid = parse("fluid", spec.fluid());
        beach = parse("beach", spec.beach());
        populator = new FeaturePopulator(terrain, surface, stone);
    }

    static BlockData parse(String field, String block) {
        try {
            return Bukkit.createBlockData(block);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("'" + field + "' is not a valid block state: '" + block + "'");
        }
    }

    @Override
    public void generateNoise(WorldInfo info, Random random, int chunkX, int chunkZ, ChunkData data) {
        TerrainSpec spec = terrain.spec();
        HeightField field = terrain.field(info);
        int minY = info.getMinHeight();
        int maxY = info.getMaxHeight();
        BlockData bedrock = Material.BEDROCK.createBlockData();
        BlockData air = Material.AIR.createBlockData();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = chunkX * 16 + lx;
                int z = chunkZ * 16 + lz;
                int height = field.surface(x, z, minY, maxY);
                data.setRegion(lx, minY, lz, lx + 1, height + 1, lz + 1, stone);
                data.setBlock(lx, height, lz, height <= spec.seaLevel() + 1 ? beach : surface);
                data.setRegion(lx, Math.max(minY, height - 3), lz, lx + 1, height, lz + 1, subsurface);
                if (spec.caves()) {
                    for (int y = minY + 3; y < height - 2; y++) {
                        if (field.isCave(x, y, z)) {
                            data.setBlock(lx, y, lz, air);
                        }
                    }
                }
                if (height < spec.seaLevel()) {
                    data.setRegion(lx, height + 1, lz, lx + 1, spec.seaLevel() + 1, lz + 1, fluid);
                }
                if (spec.bedrock()) {
                    data.setBlock(lx, minY, lz, bedrock);
                }
            }
        }
    }

    @Override
    public List<BlockPopulator> getDefaultPopulators(World world) {
        return List.of(populator);
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        int height = terrain.field(world).surface(0, 0, world.getMinHeight(), world.getMaxHeight());
        return new Location(world, 0.5, Math.max(height, terrain.spec().seaLevel()) + 1, 0.5);
    }
}
