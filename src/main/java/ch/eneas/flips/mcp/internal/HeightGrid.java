package ch.eneas.flips.mcp.internal;

final class HeightGrid {
    static final int SKIPPED = Integer.MIN_VALUE;

    private HeightGrid() {
    }

    @FunctionalInterface
    interface HeightSource {
        /**
         * @return the height, or {@link #SKIPPED} if it is unknown
         */
        int at(int x, int z);
    }

    static long cells(int x1, int z1, int x2, int z2, int step) {
        return (long) ((Math.abs(x2 - x1)) / step + 1) * ((Math.abs(z2 - z1)) / step + 1);
    }

    static String format(int x1, int z1, int x2, int z2, int step, HeightSource source) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        StringBuilder rows = new StringBuilder();
        for (int z = minZ; z <= maxZ; z += step) {
            rows.append("z=").append(z).append(':');
            for (int x = minX; x <= maxX; x += step) {
                int height = source.at(x, z);
                if (height == SKIPPED) {
                    rows.append(" ?");
                } else {
                    rows.append(' ').append(height);
                    min = Math.min(min, height);
                    max = Math.max(max, height);
                }
            }
            rows.append('\n');
        }
        String range = min > max ? "min=? max=?" : "min=" + min + " max=" + max;
        return "Heights for x=" + minX + ".." + maxX + " (columns, step " + step + ") and z=" + minZ + ".." + maxZ
            + " (rows). '?' means the chunk is not generated. " + range + "\n" + rows;
    }
}
