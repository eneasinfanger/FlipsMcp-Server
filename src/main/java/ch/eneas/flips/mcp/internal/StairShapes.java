package ch.eneas.flips.mcp.internal;

import java.util.Locale;

/**
 * The shape a stair block takes next to other stairs, following the rules of the game. Setting blocks from code does
 * not update the shape of the block itself, so it has to be set explicitly.
 */
final class StairShapes {
    private StairShapes() {
    }

    enum Shape {
        STRAIGHT, INNER_LEFT, INNER_RIGHT, OUTER_LEFT, OUTER_RIGHT;

        String id() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    @FunctionalInterface
    interface Neighbours {
        /**
         * @return the facing of the stair next to this one in the direction, or null if there is none or it is a stair
         *         of the other half
         */
        Compass stairFacing(Compass direction);
    }

    static Shape shape(Compass facing, Neighbours neighbours) {
        Compass back = neighbours.stairFacing(facing);
        if (back != null && !back.sameAxis(facing) && canTakeShape(facing, neighbours, back.opposite())) {
            return back == facing.counterClockwise() ? Shape.OUTER_LEFT : Shape.OUTER_RIGHT;
        }
        Compass front = neighbours.stairFacing(facing.opposite());
        if (front != null && !front.sameAxis(facing) && canTakeShape(facing, neighbours, front)) {
            return front == facing.counterClockwise() ? Shape.INNER_LEFT : Shape.INNER_RIGHT;
        }
        return Shape.STRAIGHT;
    }

    private static boolean canTakeShape(Compass facing, Neighbours neighbours, Compass side) {
        Compass neighbour = neighbours.stairFacing(side);
        return neighbour == null || neighbour != facing;
    }
}
