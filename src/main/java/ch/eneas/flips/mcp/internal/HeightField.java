package ch.eneas.flips.mcp.internal;

import org.bukkit.util.noise.SimplexOctaveGenerator;

/**
 * The noise of one world. Safe to use from the several threads that generate chunks.
 */
final class HeightField {
    private final TerrainSpec spec;
    private final SimplexOctaveGenerator relief;
    private final SimplexOctaveGenerator temperature;
    private final SimplexOctaveGenerator moisture;
    private final SimplexOctaveGenerator caves;

    HeightField(long seed, TerrainSpec spec) {
        this.spec = spec;
        relief = generator(seed, spec.octaves(), 1.0 / spec.featureSize());
        temperature = generator(seed + 1, 2, 1.0 / (spec.featureSize() * 4.0));
        moisture = generator(seed + 2, 2, 1.0 / (spec.featureSize() * 4.0));
        caves = generator(seed + 3, 2, 1.0 / 24.0);
    }

    int surface(int x, int z, int minY, int maxY) {
        double n = relief.noise(x, z, 0.5, 0.5, true);
        int height = spec.baseHeight() + (int) Math.round(n * spec.amplitude());
        return Math.max(minY + 1, Math.min(maxY - 2, height));
    }

    double temperature(int x, int z) {
        return temperature.noise(x, z, 0.5, 0.5, true);
    }

    double moisture(int x, int z) {
        return moisture.noise(x, z, 0.5, 0.5, true);
    }

    boolean isCave(int x, int y, int z) {
        return caves.noise(x, y, z, 0.5, 0.5, true) > 0.45;
    }

    private static SimplexOctaveGenerator generator(long seed, int octaves, double scale) {
        SimplexOctaveGenerator g = new SimplexOctaveGenerator(seed, octaves);
        g.setScale(scale);
        return g;
    }
}
