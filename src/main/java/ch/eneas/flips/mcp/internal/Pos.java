package ch.eneas.flips.mcp.internal;

record Pos(int x, int y, int z) {
    Pos offset(int dx, int dy, int dz) {
        return new Pos(x + dx, y + dy, z + dz);
    }
}
