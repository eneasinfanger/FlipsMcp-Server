package ch.eneas.flips.mcp.internal;

import java.util.HashMap;
import java.util.Map;

final class FeatherBlend {
    private FeatherBlend() {
    }

    /**
     * Finds the height of a platform: the most frequent height along its border (the lowest one if several are
     * equally frequent), so that a few buildings on the edge do not count.
     *
     * @param current  the current heights, row after row (z), each row from x ascending
     * @param minX     the x of the first column
     * @param minZ     the z of the first row
     * @param width    the number of columns in a row
     * @param length   the number of rows
     * @param platform the platform, only its x and z extents are used
     */
    static int platformHeight(int[] current, int minX, int minZ, int width, int length, Box platform) {
        Map<Integer, Integer> frequencies = new HashMap<>();
        for (int row = 0; row < length; row++) {
            for (int column = 0; column < width; column++) {
                int x = minX + column;
                int z = minZ + row;
                boolean inside = x >= platform.minX() && x <= platform.maxX() && z >= platform.minZ() && z <= platform.maxZ();
                if (inside && (x == platform.minX() || x == platform.maxX() || z == platform.minZ() || z == platform.maxZ())) {
                    frequencies.merge(current[row * width + column], 1, Integer::sum);
                }
            }
        }
        return frequencies.entrySet().stream()
            .max(Map.Entry.<Integer, Integer>comparingByValue().thenComparing(Map.Entry.<Integer, Integer>comparingByKey().reversed()))
            .orElseThrow(() -> new IllegalArgumentException("The platform is outside the scanned area"))
            .getKey();
    }

    /**
     * Blends the terrain around a flat platform into the platform's height. A column at distance d from the platform
     * (0 &lt; d &lt; ring) gets a height between the platform height and its own height, following a smoothstep curve.
     * The platform and everything at a distance of ring or more stay as they are.
     *
     * @param current        the current heights, row after row (z), each row from x ascending
     * @param minX           the x of the first column
     * @param minZ           the z of the first row
     * @param width          the number of columns in a row
     * @param length         the number of rows
     * @param platform       the platform, only its x and z extents are used
     * @param ring           the distance over which the terrain is blended
     * @param platformHeight the height of the platform's surface
     */
    static int[] target(int[] current, int minX, int minZ, int width, int length, Box platform, int ring,
                        int platformHeight) {
        int[] target = current.clone();
        for (int row = 0; row < length; row++) {
            for (int column = 0; column < width; column++) {
                int x = minX + column;
                int z = minZ + row;
                int dx = Math.max(Math.max(platform.minX() - x, 0), x - platform.maxX());
                int dz = Math.max(Math.max(platform.minZ() - z, 0), z - platform.maxZ());
                double distance = Math.hypot(dx, dz);
                if (distance == 0 || distance >= ring) {
                    continue;
                }
                double t = distance / ring;
                double s = t * t * (3 - 2 * t);
                target[row * width + column] = (int) Math.round(platformHeight * (1 - s) + current[row * width + column] * s);
            }
        }
        return target;
    }
}
