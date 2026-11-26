package ch.eneas.flips.mcp.internal;

record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
    static Box of(int x1, int y1, int z1, int x2, int y2, int z2) {
        return new Box(Math.min(x1, x2), Math.min(y1, y2), Math.min(z1, z2),
            Math.max(x1, x2), Math.max(y1, y2), Math.max(z1, z2));
    }

    long volume() {
        return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1);
    }

    boolean isOnSurface(int x, int y, int z) {
        return x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
    }

    void forEach(Visitor visitor) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    visitor.visit(x, y, z);
                }
            }
        }
    }

    @FunctionalInterface
    interface Visitor {
        void visit(int x, int y, int z);
    }
}
