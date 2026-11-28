package ch.eneas.flips.mcp.internal;

import java.util.Locale;

/**
 * The four horizontal directions. North is -z and east is +x.
 */
enum Compass {
    NORTH(0, -1), EAST(1, 0), SOUTH(0, 1), WEST(-1, 0);

    private final int dx;
    private final int dz;

    Compass(int dx, int dz) {
        this.dx = dx;
        this.dz = dz;
    }

    int dx() {
        return dx;
    }

    int dz() {
        return dz;
    }

    Compass opposite() {
        return values()[(ordinal() + 2) % 4];
    }

    Compass clockwise() {
        return values()[(ordinal() + 1) % 4];
    }

    Compass counterClockwise() {
        return values()[(ordinal() + 3) % 4];
    }

    boolean sameAxis(Compass other) {
        return ordinal() % 2 == other.ordinal() % 2;
    }

    String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    static Compass fromId(String id) {
        return valueOf(id.toUpperCase(Locale.ROOT));
    }
}
