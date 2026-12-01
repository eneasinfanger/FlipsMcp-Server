package ch.eneas.flips.mcp.internal;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The blocks of geometric shapes. Distances are measured to the middle of a block and a block belongs to a shape if
 * its middle is at most half a block outside the radius, like in WorldEdit.
 */
final class Shapes {
    private Shapes() {
    }

    interface Inside {
        boolean test(int dx, int dy, int dz);
    }

    static Set<Pos> ellipsoid(int cx, int cy, int cz, double rx, double ry, double rz, boolean hollow, boolean upperHalf) {
        return ellipsoid(cx, cy, cz, rx, ry, rz, hollow, upperHalf ? 1 : 0);
    }

    /**
     * @param half 1 for the upper half (a dome), -1 for the lower half (a bowl), 0 for the whole ellipsoid. The layer
     *             of the center belongs to both halves.
     */
    static Set<Pos> ellipsoid(int cx, int cy, int cz, double rx, double ry, double rz, boolean hollow, int half) {
        Inside inside = (dx, dy, dz) -> sq(dx / (rx + 0.5)) + sq(dy / (ry + 0.5)) + sq(dz / (rz + 0.5)) <= 1;
        Set<Pos> result = new LinkedHashSet<>();
        int ex = (int) Math.ceil(rx) + 1;
        int ey = (int) Math.ceil(ry) + 1;
        int ez = (int) Math.ceil(rz) + 1;
        for (int dx = -ex; dx <= ex; dx++) {
            for (int dy = half > 0 ? 0 : -ey; dy <= (half < 0 ? 0 : ey); dy++) {
                for (int dz = -ez; dz <= ez; dz++) {
                    if (inside.test(dx, dy, dz) && !(hollow && surrounded(inside, dx, dy, dz))) {
                        result.add(new Pos(cx + dx, cy + dy, cz + dz));
                    }
                }
            }
        }
        return result;
    }

    /**
     * A cone, a frustum or a cylinder: the radius changes linearly from the bottom layer to the top layer. A hollow
     * shape has no top and no bottom.
     */
    static Set<Pos> frustum(int cx, int cy, int cz, double bottomRadius, double topRadius, int height, boolean hollow) {
        return frustum(cx, cy, cz, bottomRadius, bottomRadius, topRadius, topRadius, height, hollow);
    }

    /**
     * Like the circular frustum, with a radius along x and a different one along z, so the layers are ellipses.
     */
    static Set<Pos> frustum(int cx, int cy, int cz, double bottomRx, double bottomRz, double topRx, double topRz,
                            int height, boolean hollow) {
        return frustum(cx, cy, cz, bottomRx, bottomRz, topRx, topRz, height, hollow, false);
    }

    /**
     * Like the elliptic frustum. A hollow shell that is watertight also fills the blocks of a layer that the layer
     * above or below does not cover, so no gap is left where the radius steps (the top and bottom stay open).
     */
    static Set<Pos> frustum(int cx, int cy, int cz, double bottomRx, double bottomRz, double topRx, double topRz,
                            int height, boolean hollow, boolean watertight) {
        Set<Pos> result = new LinkedHashSet<>();
        int extentX = (int) Math.ceil(Math.max(bottomRx, topRx)) + 1;
        int extentZ = (int) Math.ceil(Math.max(bottomRz, topRz)) + 1;
        for (int layer = 0; layer < height; layer++) {
            double rx = layerRadius(bottomRx, topRx, layer, height);
            double rz = layerRadius(bottomRz, topRz, layer, height);
            double aboveRx = layerRadius(bottomRx, topRx, layer + 1, height);
            double aboveRz = layerRadius(bottomRz, topRz, layer + 1, height);
            double belowRx = layerRadius(bottomRx, topRx, layer - 1, height);
            double belowRz = layerRadius(bottomRz, topRz, layer - 1, height);
            for (int dx = -extentX; dx <= extentX; dx++) {
                for (int dz = -extentZ; dz <= extentZ; dz++) {
                    if (!inEllipse(dx, dz, rx, rz)) {
                        continue;
                    }
                    boolean edge = !inEllipse(dx + 1, dz, rx, rz) || !inEllipse(dx - 1, dz, rx, rz)
                        || !inEllipse(dx, dz + 1, rx, rz) || !inEllipse(dx, dz - 1, rx, rz);
                    boolean ledge = watertight
                        && (layer < height - 1 && !inEllipse(dx, dz, aboveRx, aboveRz)
                        || layer > 0 && !inEllipse(dx, dz, belowRx, belowRz));
                    if (!hollow || edge || ledge) {
                        result.add(new Pos(cx + dx, cy + layer, cz + dz));
                    }
                }
            }
        }
        return result;
    }

    private static double layerRadius(double bottom, double top, int layer, int height) {
        double t = height == 1 ? 0 : layer / (height - 1.0);
        return bottom + (top - bottom) * t + 0.5;
    }

    private static boolean inEllipse(int dx, int dz, double rx, double rz) {
        return sq(dx / rx) + sq(dz / rz) <= 1;
    }

    /**
     * A torus around the axis ('x', 'y' or 'z') through the center.
     */
    static Set<Pos> torus(int cx, int cy, int cz, double majorRadius, double minorRadius, char axis, boolean hollow) {
        Inside inside = (dx, dy, dz) -> {
            double along = switch (axis) {
                case 'x' -> dx;
                case 'z' -> dz;
                default -> dy;
            };
            double around = switch (axis) {
                case 'x' -> Math.hypot(dy, dz);
                case 'z' -> Math.hypot(dx, dy);
                default -> Math.hypot(dx, dz);
            };
            return sq(around - majorRadius) + sq(along) <= sq(minorRadius + 0.5);
        };
        Set<Pos> result = new LinkedHashSet<>();
        int extent = (int) Math.ceil(majorRadius + minorRadius) + 1;
        for (int dx = -extent; dx <= extent; dx++) {
            for (int dy = -extent; dy <= extent; dy++) {
                for (int dz = -extent; dz <= extent; dz++) {
                    if (inside.test(dx, dy, dz) && !(hollow && surrounded(inside, dx, dy, dz))) {
                        result.add(new Pos(cx + dx, cy + dy, cz + dz));
                    }
                }
            }
        }
        return result;
    }

    /**
     * A straight line of blocks, each thickened to a ball of the radius (0 for single blocks).
     */
    static Set<Pos> line(Pos from, Pos to, int radius) {
        Set<Pos> result = new LinkedHashSet<>();
        int steps = Math.max(Math.max(Math.abs(to.x() - from.x()), Math.abs(to.y() - from.y())), Math.abs(to.z() - from.z()));
        for (int i = 0; i <= steps; i++) {
            double t = steps == 0 ? 0 : (double) i / steps;
            addBall(result, (int) Math.round(from.x() + (to.x() - from.x()) * t),
                (int) Math.round(from.y() + (to.y() - from.y()) * t),
                (int) Math.round(from.z() + (to.z() - from.z()) * t), radius);
        }
        return result;
    }

    /**
     * A quadratic curve from one point to another that bends towards the control point.
     */
    static Set<Pos> curve(Pos from, Pos control, Pos to, int radius) {
        Set<Pos> result = new LinkedHashSet<>();
        double length = distance(from, control) + distance(control, to);
        int samples = Math.max(2, (int) Math.ceil(length * 2));
        for (int i = 0; i <= samples; i++) {
            double t = (double) i / samples;
            double a = sq(1 - t);
            double b = 2 * (1 - t) * t;
            double c = sq(t);
            addBall(result, (int) Math.round(a * from.x() + b * control.x() + c * to.x()),
                (int) Math.round(a * from.y() + b * control.y() + c * to.y()),
                (int) Math.round(a * from.z() + b * control.z() + c * to.z()), radius);
        }
        return result;
    }

    private static void addBall(Set<Pos> result, int cx, int cy, int cz, int radius) {
        for (int dx = -radius; dx <= radius; dx++) {
            for (int dy = -radius; dy <= radius; dy++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (dx * dx + dy * dy + dz * dz <= radius * radius) {
                        result.add(new Pos(cx + dx, cy + dy, cz + dz));
                    }
                }
            }
        }
    }

    private static boolean surrounded(Inside inside, int dx, int dy, int dz) {
        return inside.test(dx + 1, dy, dz) && inside.test(dx - 1, dy, dz) && inside.test(dx, dy + 1, dz)
            && inside.test(dx, dy - 1, dz) && inside.test(dx, dy, dz + 1) && inside.test(dx, dy, dz - 1);
    }

    private static double distance(Pos a, Pos b) {
        return Math.sqrt(sq(a.x() - b.x()) + sq(a.y() - b.y()) + sq(a.z() - b.z()));
    }

    private static double sq(double value) {
        return value * value;
    }
}
