package ch.eneas.flips.mcp.internal;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

final class FloatingBlocks {
    /**
     * The offsets of the blocks that count as touching: those that share a face or an edge, since stairs of a roof
     * only touch each other along an edge.
     */
    private static final List<int[]> TOUCHING = touching();

    private FloatingBlocks() {
    }

    private static List<int[]> touching() {
        List<int[]> offsets = new ArrayList<>();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    int changed = (dx != 0 ? 1 : 0) + (dy != 0 ? 1 : 0) + (dz != 0 ? 1 : 0);
                    if (changed == 1 || changed == 2) {
                        offsets.add(new int[] {dx, dy, dz});
                    }
                }
            }
        }
        return List.copyOf(offsets);
    }

    record Component(int size, Pos min, Pos max) {
    }

    /**
     * Finds the groups of connected solid blocks in the box that touch no solid block outside of it.
     *
     * @param solid           whether the position holds a block that counts as solid
     * @param solidOutsideBox the same for positions outside of the box, which hold the ground
     */
    static List<Component> find(Box box, Predicate<Pos> solid, Predicate<Pos> solidOutsideBox) {
        Set<Pos> seen = new HashSet<>();
        List<Component> floating = new ArrayList<>();
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    Pos start = new Pos(x, y, z);
                    if (seen.contains(start) || !solid.test(start)) {
                        continue;
                    }
                    Component component = explore(box, start, solid, solidOutsideBox, seen);
                    if (component != null) {
                        floating.add(component);
                    }
                }
            }
        }
        return floating;
    }

    private static Component explore(Box box, Pos start, Predicate<Pos> solid, Predicate<Pos> solidOutsideBox,
                                     Set<Pos> seen) {
        Deque<Pos> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        boolean grounded = false;
        int size = 0;
        int minX = start.x();
        int minY = start.y();
        int minZ = start.z();
        int maxX = minX;
        int maxY = minY;
        int maxZ = minZ;
        while (!queue.isEmpty()) {
            Pos pos = queue.poll();
            size++;
            minX = Math.min(minX, pos.x());
            minY = Math.min(minY, pos.y());
            minZ = Math.min(minZ, pos.z());
            maxX = Math.max(maxX, pos.x());
            maxY = Math.max(maxY, pos.y());
            maxZ = Math.max(maxZ, pos.z());
            for (int[] d : TOUCHING) {
                Pos next = pos.offset(d[0], d[1], d[2]);
                if (!inside(box, next)) {
                    grounded |= solidOutsideBox.test(next);
                } else if (!seen.contains(next) && solid.test(next)) {
                    seen.add(next);
                    queue.add(next);
                }
            }
        }
        return grounded ? null : new Component(size, new Pos(minX, minY, minZ), new Pos(maxX, maxY, maxZ));
    }

    private static boolean inside(Box box, Pos p) {
        return p.x() >= box.minX() && p.x() <= box.maxX() && p.y() >= box.minY() && p.y() <= box.maxY()
            && p.z() >= box.minZ() && p.z() <= box.maxZ();
    }
}
