package ch.eneas.flips.mcp.internal;

import java.util.Locale;
import java.util.Optional;

/**
 * Which faces of a box a hollow fill covers.
 */
enum Faces {
    ALL, WALLS, WALLS_FLOOR, WALLS_CEILING;

    /**
     * Reads the 'faces' and 'hollow' arguments: 'faces' wins, 'hollow' means all faces, neither means a solid fill.
     */
    static Optional<Faces> from(Args args) {
        if (args.has("faces")) {
            String name = args.string("faces").toUpperCase(Locale.ROOT);
            try {
                return Optional.of(valueOf(name));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("'faces' must be all, walls, walls_floor or walls_ceiling");
            }
        }
        return args.bool("hollow", false) ? Optional.of(ALL) : Optional.empty();
    }

    boolean covers(Box box, int x, int y, int z) {
        boolean wall = x == box.minX() || x == box.maxX() || z == box.minZ() || z == box.maxZ();
        return switch (this) {
            case ALL -> wall || y == box.minY() || y == box.maxY();
            case WALLS -> wall;
            case WALLS_FLOOR -> wall || y == box.minY();
            case WALLS_CEILING -> wall || y == box.maxY();
        };
    }
}
