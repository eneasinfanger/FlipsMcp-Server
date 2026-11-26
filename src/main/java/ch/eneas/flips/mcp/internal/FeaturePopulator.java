package ch.eneas.flips.mcp.internal;

import org.bukkit.Material;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.generator.BlockPopulator;
import org.bukkit.generator.LimitedRegion;
import org.bukkit.generator.WorldInfo;

import java.util.List;
import java.util.Random;

final class FeaturePopulator extends BlockPopulator {
    private final Terrain terrain;
    private final Material surface;
    private final BlockData stone;
    private final BlockData log;
    private final BlockData leaves;
    private final List<OrePlan> ores;

    FeaturePopulator(Terrain terrain, BlockData surface, BlockData stone) {
        this.terrain = terrain;
        this.surface = surface.getMaterial();
        this.stone = stone;
        TerrainSpec spec = terrain.spec();
        log = ParametricGenerator.parse("tree_log", spec.treeLog());
        leaves = ParametricGenerator.parse("tree_leaves", spec.treeLeaves());
        if (leaves instanceof Leaves l) {
            l.setPersistent(true);
        }
        ores = spec.ores().stream()
            .map(o -> new OrePlan(ParametricGenerator.parse("ores.block", o.block()), o))
            .toList();
    }

    @Override
    public void populate(WorldInfo info, Random random, int chunkX, int chunkZ, LimitedRegion region) {
        TerrainSpec spec = terrain.spec();
        HeightField field = terrain.field(info);
        for (OrePlan ore : ores) {
            for (int i = 0; i < ore.spec.count(); i++) {
                ore(info, field, random, region, chunkX, chunkZ, ore);
            }
        }
        for (int i = 0; i < spec.trees(); i++) {
            tree(info, field, random, region, chunkX, chunkZ);
        }
        for (int i = 0; i < spec.boulders(); i++) {
            boulder(info, field, random, region, chunkX, chunkZ);
        }
    }

    private void tree(WorldInfo info, HeightField field, Random random, LimitedRegion region, int chunkX, int chunkZ) {
        int x = chunkX * 16 + 3 + random.nextInt(10);
        int z = chunkZ * 16 + 3 + random.nextInt(10);
        int y = field.surface(x, z, info.getMinHeight(), info.getMaxHeight());
        int trunk = 4 + random.nextInt(3);
        if (y <= terrain.spec().seaLevel() || !region.isInRegion(x, y + trunk + 3, z)
            || region.getType(x, y, z) != surface) {
            return;
        }
        for (int t = 1; t <= trunk; t++) {
            region.setBlockData(x, y + t, z, log);
        }
        for (int dx = -2; dx <= 2; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -2; dz <= 2; dz++) {
                    int px = x + dx;
                    int py = y + trunk + dy;
                    int pz = z + dz;
                    if (dx * dx + dy * dy + dz * dz <= 5 && region.isInRegion(px, py, pz)
                        && region.getType(px, py, pz).isAir()) {
                        region.setBlockData(px, py, pz, leaves);
                    }
                }
            }
        }
    }

    private void boulder(WorldInfo info, HeightField field, Random random, LimitedRegion region, int chunkX, int chunkZ) {
        int x = chunkX * 16 + 4 + random.nextInt(8);
        int z = chunkZ * 16 + 4 + random.nextInt(8);
        int y = field.surface(x, z, info.getMinHeight(), info.getMaxHeight());
        if (y <= terrain.spec().seaLevel()) {
            return;
        }
        int radius = 1 + random.nextInt(2);
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -1; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    int px = x + dx;
                    int py = y + dy;
                    int pz = z + dz;
                    if (dx * dx + dy * dy + dz * dz <= radius * radius + 1 && region.isInRegion(px, py, pz)) {
                        Material type = region.getType(px, py, pz);
                        if (type.isAir() || type == surface) {
                            region.setBlockData(px, py, pz, stone);
                        }
                    }
                }
            }
        }
    }

    private void ore(WorldInfo info, HeightField field, Random random, LimitedRegion region, int chunkX, int chunkZ,
                     OrePlan ore) {
        int x = chunkX * 16 + random.nextInt(16);
        int z = chunkZ * 16 + random.nextInt(16);
        int top = field.surface(x, z, info.getMinHeight(), info.getMaxHeight()) - 2;
        int minY = Math.max(ore.spec.minY(), info.getMinHeight() + 1);
        int maxY = Math.min(ore.spec.maxY(), top);
        if (maxY < minY) {
            return;
        }
        int y = minY + random.nextInt(maxY - minY + 1);
        for (int i = 0; i < ore.spec.size(); i++) {
            if (region.isInRegion(x, y, z) && region.getType(x, y, z) == stone.getMaterial()) {
                region.setBlockData(x, y, z, ore.data);
            }
            switch (random.nextInt(3)) {
                case 0 -> x += random.nextBoolean() ? 1 : -1;
                case 1 -> y += random.nextBoolean() ? 1 : -1;
                default -> z += random.nextBoolean() ? 1 : -1;
            }
        }
    }

    private record OrePlan(BlockData data, TerrainSpec.Ore spec) {
    }
}
