package ch.eneas.flips.mcp.internal;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Stair roofs with a slope of 45 degrees. A roof is a list of blocks: stairs that rise towards the ridge, full blocks
 * where the two sides meet and optionally full blocks that close the triangle under a gable.
 */
final class Roofs {
    private Roofs() {
    }

    enum Kind {
        STAIR, FULL, GABLE
    }

    record Block(Pos pos, Kind kind, Compass facing) {
    }

    /**
     * A roof with two sloped sides. The footprint is the area the roof covers without the overhang, y is the height of
     * the lowest layer.
     */
    static List<Block> gable(int x1, int z1, int x2, int z2, int y, boolean ridgeAlongX, int overhang, boolean fillGables) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        // a: the axis the roof slopes along, b: the axis of the ridge
        int aMin = (ridgeAlongX ? minZ : minX) - overhang;
        int aMax = (ridgeAlongX ? maxZ : maxX) + overhang;
        int bMin = (ridgeAlongX ? minX : minZ) - overhang;
        int bMax = (ridgeAlongX ? maxX : maxZ) + overhang;
        Compass towardsMax = ridgeAlongX ? Compass.SOUTH : Compass.EAST;
        List<Block> blocks = new ArrayList<>();
        for (int k = 0; aMin + k <= aMax - k; k++) {
            for (int b = bMin; b <= bMax; b++) {
                if (aMin + k == aMax - k) {
                    blocks.add(new Block(pos(ridgeAlongX, b, y + k, aMin + k), Kind.FULL, towardsMax));
                } else {
                    blocks.add(new Block(pos(ridgeAlongX, b, y + k, aMin + k), Kind.STAIR, towardsMax));
                    blocks.add(new Block(pos(ridgeAlongX, b, y + k, aMax - k), Kind.STAIR, towardsMax.opposite()));
                }
            }
        }
        if (fillGables) {
            int footprintAMin = ridgeAlongX ? minZ : minX;
            int footprintAMax = ridgeAlongX ? maxZ : maxX;
            for (int b : new int[] {ridgeAlongX ? minX : minZ, ridgeAlongX ? maxX : maxZ}) {
                for (int a = footprintAMin; a <= footprintAMax; a++) {
                    int layers = Math.min(a - aMin, aMax - a);
                    for (int h = 0; h < layers; h++) {
                        blocks.add(new Block(pos(ridgeAlongX, b, y + h, a), Kind.GABLE, towardsMax));
                    }
                }
            }
        }
        return blocks;
    }

    /**
     * A roof with four sloped sides.
     */
    static List<Block> hip(int x1, int z1, int x2, int z2, int y, int overhang) {
        int minX = Math.min(x1, x2) - overhang;
        int maxX = Math.max(x1, x2) + overhang;
        int minZ = Math.min(z1, z2) - overhang;
        int maxZ = Math.max(z1, z2) + overhang;
        List<Block> blocks = new ArrayList<>();
        for (int k = 0;; k++) {
            int ax = minX + k;
            int bx = maxX - k;
            int az = minZ + k;
            int bz = maxZ - k;
            if (ax > bx || az > bz) {
                break;
            }
            for (int x = ax; x <= bx; x++) {
                for (int z = az; z <= bz; z++) {
                    if (ax == bx || az == bz) {
                        blocks.add(new Block(new Pos(x, y + k, z), Kind.FULL, Compass.SOUTH));
                    } else if (x == ax || x == bx || z == az || z == bz) {
                        Compass facing = z == az ? Compass.SOUTH : z == bz ? Compass.NORTH : x == ax ? Compass.EAST : Compass.WEST;
                        blocks.add(new Block(new Pos(x, y + k, z), Kind.STAIR, facing));
                    }
                }
            }
            if (ax == bx || az == bz) {
                break;
            }
        }
        return blocks;
    }

    /**
     * The shape every stair of the roof takes next to the other stairs of the roof.
     */
    static Map<Pos, StairShapes.Shape> shapes(List<Block> blocks) {
        Map<Pos, Compass> stairs = new HashMap<>();
        blocks.stream().filter(b -> b.kind() == Kind.STAIR).forEach(b -> stairs.put(b.pos(), b.facing()));
        Map<Pos, StairShapes.Shape> shapes = new HashMap<>();
        stairs.forEach((pos, facing) -> shapes.put(pos, StairShapes.shape(facing,
            direction -> stairs.get(pos.offset(direction.dx(), 0, direction.dz())))));
        return shapes;
    }

    private static Pos pos(boolean ridgeAlongX, int b, int y, int a) {
        return ridgeAlongX ? new Pos(b, y, a) : new Pos(a, y, b);
    }
}
