package ch.eneas.flips.mcp.internal;

import java.util.HashSet;
import java.util.Set;

/**
 * Which chunks a read touches, as keys that {@link #key} builds, and the limit on how many a call may touch.
 */
final class ChunkAreas {
    private ChunkAreas() {
    }

    static long key(int chunkX, int chunkZ) {
        return ((long) chunkX << 32) | (chunkZ & 0xFFFFFFFFL);
    }

    static int chunkX(long key) {
        return (int) (key >> 32);
    }

    static int chunkZ(long key) {
        return (int) key;
    }

    /**
     * The chunks of the columns that a grid with the given step samples, starting at the lower corner.
     */
    static Set<Long> columns(int x1, int z1, int x2, int z2, int step, long limit) {
        int minX = Math.min(x1, x2);
        int maxX = Math.max(x1, x2);
        int minZ = Math.min(z1, z2);
        int maxZ = Math.max(z1, z2);
        Set<Long> chunks = new HashSet<>();
        for (long z = minZ; z <= maxZ; z += step) {
            for (long x = minX; x <= maxX; x += step) {
                chunks.add(key((int) x >> 4, (int) z >> 4));
            }
        }
        check(chunks.size(), limit);
        return chunks;
    }

    /**
     * Every chunk that touches the rectangle of columns, corners included.
     */
    static Set<Long> rectangle(int x1, int z1, int x2, int z2, long limit) {
        int minCx = Math.min(x1, x2) >> 4;
        int maxCx = Math.max(x1, x2) >> 4;
        int minCz = Math.min(z1, z2) >> 4;
        int maxCz = Math.max(z1, z2) >> 4;
        check((long) (maxCx - minCx + 1) * (maxCz - minCz + 1), limit);
        Set<Long> chunks = new HashSet<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                chunks.add(key(cx, cz));
            }
        }
        return chunks;
    }

    static Set<Long> box(Box box, long limit) {
        return rectangle(box.minX(), box.minZ(), box.maxX(), box.maxZ(), limit);
    }

    static void check(long chunks, long limit) {
        if (chunks > limit) {
            throw new IllegalArgumentException("This call would touch " + chunks + " chunks, the limit is " + limit
                + " (max-chunks-per-call). Use a larger 'step' or a smaller area");
        }
    }
}
