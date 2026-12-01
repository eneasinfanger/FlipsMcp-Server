package ch.eneas.flips.mcp.internal;

import java.awt.Color;

/**
 * A stable color for every biome id, so the pictures of two calls can be compared.
 */
final class BiomeColors {
    private BiomeColors() {
    }

    static int of(String biome) {
        int hash = biome.hashCode() & Integer.MAX_VALUE;
        float hue = hash % 360 / 360f;
        float saturation = 0.5f + hash / 360 % 4 * 0.1f;
        return Color.HSBtoRGB(hue, saturation, 0.85f) & 0xFFFFFF;
    }
}
