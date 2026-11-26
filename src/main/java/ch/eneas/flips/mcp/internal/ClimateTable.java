package ch.eneas.flips.mcp.internal;

import java.util.List;

/**
 * Picks vanilla biomes from the height and two climate values, each in the range -1 to 1.
 */
final class ClimateTable {
    private static final double COLD = -0.33;
    private static final double WARM = 0.33;
    private static final String[][] LAND = {
        {"snowy_plains", "taiga", "snowy_taiga"},
        {"plains", "forest", "dark_forest"},
        {"desert", "savanna", "jungle"}
    };
    private static final List<String> ALL = List.of(
        "deep_ocean", "ocean", "beach", "snowy_beach", "frozen_peaks", "windswept_hills",
        "snowy_plains", "taiga", "snowy_taiga", "plains", "forest", "dark_forest", "desert", "savanna", "jungle"
    );

    private ClimateTable() {
    }

    static List<String> all() {
        return ALL;
    }

    static String pick(double temperature, double moisture, int height, int seaLevel, int mountainHeight) {
        if (height < seaLevel - 8) {
            return "deep_ocean";
        }
        if (height < seaLevel) {
            return "ocean";
        }
        if (height <= seaLevel + 1) {
            return temperature < COLD ? "snowy_beach" : "beach";
        }
        if (height >= mountainHeight) {
            return temperature < COLD ? "frozen_peaks" : "windswept_hills";
        }
        return LAND[band(temperature)][band(moisture)];
    }

    private static int band(double value) {
        return value < COLD ? 0 : value < WARM ? 1 : 2;
    }
}
