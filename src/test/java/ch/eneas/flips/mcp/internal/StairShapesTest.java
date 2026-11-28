package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StairShapesTest {
    private static StairShapes.Neighbours around(Map<Compass, Compass> stairs) {
        return stairs::get;
    }

    @Test
    void shape_whenNoNeighbours_thenStraight() {
        // arrange
        StairShapes.Neighbours none = around(Map.of());
        // act
        StairShapes.Shape shape = StairShapes.shape(Compass.SOUTH, none);
        // assert
        assertThat(shape).isEqualTo(StairShapes.Shape.STRAIGHT);
    }

    @Test
    void shape_whenSameFacingNextToItself_thenStraight() {
        // arrange
        StairShapes.Neighbours row = around(Map.of(Compass.EAST, Compass.SOUTH, Compass.WEST, Compass.SOUTH));
        // act
        StairShapes.Shape shape = StairShapes.shape(Compass.SOUTH, row);
        // assert
        assertThat(shape).isEqualTo(StairShapes.Shape.STRAIGHT);
    }

    @Test
    void shape_whenStairBehindFacesSideways_thenOuterCorner() {
        // arrange
        StairShapes.Neighbours behind = around(Map.of(Compass.SOUTH, Compass.EAST));
        StairShapes.Neighbours behindOther = around(Map.of(Compass.SOUTH, Compass.WEST));
        // act
        StairShapes.Shape left = StairShapes.shape(Compass.SOUTH, behind);
        StairShapes.Shape right = StairShapes.shape(Compass.SOUTH, behindOther);
        // assert
        assertThat(left).isEqualTo(StairShapes.Shape.OUTER_LEFT);
        assertThat(right).isEqualTo(StairShapes.Shape.OUTER_RIGHT);
    }

    @Test
    void shape_whenStairInFrontFacesSideways_thenInnerCorner() {
        // arrange
        StairShapes.Neighbours inFront = around(Map.of(Compass.NORTH, Compass.EAST));
        StairShapes.Neighbours inFrontOther = around(Map.of(Compass.NORTH, Compass.WEST));
        // act
        StairShapes.Shape left = StairShapes.shape(Compass.SOUTH, inFront);
        StairShapes.Shape right = StairShapes.shape(Compass.SOUTH, inFrontOther);
        // assert
        assertThat(left).isEqualTo(StairShapes.Shape.INNER_LEFT);
        assertThat(right).isEqualTo(StairShapes.Shape.INNER_RIGHT);
    }

    @Test
    void shape_whenCornerWouldCopyAStairAlongTheSide_thenStaysStraight() {
        // arrange
        StairShapes.Neighbours blocked = around(Map.of(Compass.SOUTH, Compass.EAST, Compass.WEST, Compass.SOUTH));
        // act
        StairShapes.Shape shape = StairShapes.shape(Compass.SOUTH, blocked);
        // assert
        assertThat(shape).isEqualTo(StairShapes.Shape.STRAIGHT);
    }
}
