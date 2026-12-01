package ch.eneas.flips.mcp.internal;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;

/**
 * Finds complete trees: from every trunk block inside a box it follows the logs, the leaves that hang off them and the
 * vines, wherever they are, but not further than a margin around the box.
 */
final class Trees {
    static final int MARGIN_XZ = 12;
    static final int MARGIN_Y = 32;
    private static final int MAX_LEAF_STEPS = 7;

    private Trees() {
    }

    enum Kind { OTHER, LOG, LEAF, VINE }

    interface Grid {
        Kind kind(int x, int y, int z);

        /**
         * @return the leaf distance to the nearest log (1 to 7), or 0 if the block has none
         */
        int leafDistance(int x, int y, int z);
    }

    /**
     * @param id the block id with its namespace, for example minecraft:oak_log
     */
    static Kind kindOf(String id, boolean vines) {
        if (id.endsWith("_log") || id.endsWith("_wood")
            || id.endsWith("_stem") && !id.contains("pumpkin") && !id.contains("melon")) {
            return Kind.LOG;
        }
        if (id.endsWith("_leaves")) {
            return Kind.LEAF;
        }
        if (vines && (id.equals("minecraft:vine") || id.equals("minecraft:cave_vines")
            || id.equals("minecraft:cave_vines_plant"))) {
            return Kind.VINE;
        }
        return Kind.OTHER;
    }

    record Result(Set<Pos> blocks, int trees) {
    }

    /**
     * @param limit most blocks that all trees together may have
     * @throws IllegalArgumentException if the trees have more blocks than the limit
     */
    static Result find(Box box, Grid grid, int limit) {
        Box reach = new Box(box.minX() - MARGIN_XZ, box.minY() - MARGIN_Y, box.minZ() - MARGIN_XZ,
            box.maxX() + MARGIN_XZ, box.maxY() + MARGIN_Y, box.maxZ() + MARGIN_XZ);
        Set<Pos> found = new HashSet<>();
        int[] trees = {0};
        box.forEach((x, y, z) -> {
            Pos start = new Pos(x, y, z);
            if (grid.kind(x, y, z) == Kind.LOG && !found.contains(start)) {
                trees[0]++;
                follow(start, reach, grid, found, limit);
            }
        });
        return new Result(found, trees[0]);
    }

    private record Step(Pos pos, int leafSteps) {
    }

    private static void follow(Pos start, Box reach, Grid grid, Set<Pos> found, int limit) {
        Deque<Step> queue = new ArrayDeque<>();
        found.add(start);
        queue.add(new Step(start, 0));
        while (!queue.isEmpty()) {
            Step step = queue.poll();
            Pos p = step.pos();
            Kind kind = grid.kind(p.x(), p.y(), p.z());
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        boolean face = Math.abs(dx) + Math.abs(dy) + Math.abs(dz) == 1;
                        if ((dx | dy | dz) == 0 || kind != Kind.LOG && !face) {
                            continue;
                        }
                        Pos n = p.offset(dx, dy, dz);
                        if (found.contains(n) || !inside(reach, n)) {
                            continue;
                        }
                        if (accepts(kind, step.leafSteps(), p, n, face, grid)) {
                            if (found.size() >= limit) {
                                throw new IllegalArgumentException("The trees have more than " + limit + " blocks, use "
                                    + "a smaller box");
                            }
                            found.add(n);
                            queue.add(new Step(n, grid.kind(n.x(), n.y(), n.z()) == Kind.LEAF ? step.leafSteps() + 1 : 0));
                        }
                    }
                }
            }
        }
    }

    private static boolean accepts(Kind from, int leafSteps, Pos p, Pos n, boolean face, Grid grid) {
        Kind to = grid.kind(n.x(), n.y(), n.z());
        return switch (to) {
            case LOG -> from == Kind.LOG;
            case VINE -> true;
            case LEAF -> {
                if (!face || from == Kind.VINE) {
                    yield false;
                }
                int distance = grid.leafDistance(n.x(), n.y(), n.z());
                if (from == Kind.LOG) {
                    yield distance <= 1;
                }
                int own = grid.leafDistance(p.x(), p.y(), p.z());
                yield leafSteps < MAX_LEAF_STEPS && (own == 0 || distance == 0 || distance == own + 1);
            }
            case OTHER -> false;
        };
    }

    private static boolean inside(Box box, Pos p) {
        return p.x() >= box.minX() && p.x() <= box.maxX() && p.y() >= box.minY() && p.y() <= box.maxY()
            && p.z() >= box.minZ() && p.z() <= box.maxZ();
    }
}
