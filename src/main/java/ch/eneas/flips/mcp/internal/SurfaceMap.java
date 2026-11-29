package ch.eneas.flips.mcp.internal;

import java.util.LinkedHashMap;
import java.util.Map;

final class SurfaceMap {
    private SurfaceMap() {
    }

    record Column(String block, int height) {
    }

    @FunctionalInterface
    interface ColumnSource {
        /**
         * @return the top block of the column, or null if it is unknown
         */
        Column at(int x, int z);
    }

    /**
     * A top-down grid with a character per column for the type of its top block, optionally followed by the heights.
     */
    static String format(int x1, int z1, int x2, int z2, int step, boolean withHeights, ColumnSource source) {
        return format("Surface", x1, z1, x2, z2, step, withHeights, source);
    }

    /**
     * @param title what the map shows, the first word of its heading, like {@code Surface} or {@code Biomes}
     */
    static String format(String title, int x1, int z1, int x2, int z2, int step, boolean withHeights,
                         ColumnSource source) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        Map<String, Integer> palette = new LinkedHashMap<>();
        StringBuilder types = new StringBuilder();
        StringBuilder heights = new StringBuilder();
        for (int z = minZ; z <= maxZ; z += step) {
            types.append("z=").append(z).append(": ");
            heights.append("z=").append(z).append(':');
            for (int x = minX; x <= maxX; x += step) {
                Column column = source.at(x, z);
                if (column == null) {
                    types.append('?');
                    heights.append(" ?");
                    continue;
                }
                String block = column.block().startsWith("minecraft:")
                    ? column.block().substring("minecraft:".length()) : column.block();
                Integer index = palette.get(block);
                if (index == null) {
                    index = palette.size();
                    palette.put(block, index);
                }
                if (index >= RegionDump.CHARS.length()) {
                    throw new IllegalArgumentException("More than " + RegionDump.CHARS.length()
                        + " different surface blocks, use a smaller area");
                }
                types.append(RegionDump.CHARS.charAt(index));
                heights.append(' ').append(column.height());
            }
            types.append('\n');
            heights.append('\n');
        }
        StringBuilder out = new StringBuilder(title).append(" for x=").append(minX).append("..").append(maxX)
            .append(" (columns, step ").append(step).append(") and z=").append(minZ).append("..").append(maxZ)
            .append(" (rows). '?' means the chunk is not generated.\n");
        palette.forEach((block, index) -> out.append(RegionDump.CHARS.charAt(index)).append(" = ").append(block).append('\n'));
        out.append(types);
        if (withHeights) {
            out.append("heights:\n").append(heights);
        }
        return out.toString();
    }
}
