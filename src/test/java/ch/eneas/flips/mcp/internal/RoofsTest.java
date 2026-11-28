package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RoofsTest {
    private static long count(List<Roofs.Block> roof, Roofs.Kind kind) {
        return roof.stream().filter(b -> b.kind() == kind).count();
    }

    @Test
    void gable_whenOddWidth_thenStairsRiseToAFullRidge() {
        // arrange
        // a footprint of 5 (z) by 4 (x), the ridge runs along x
        // act
        List<Roofs.Block> roof = Roofs.gable(0, 0, 3, 4, 70, true, 0, false);
        // assert
        assertThat(count(roof, Roofs.Kind.STAIR)).isEqualTo(4 * 4);
        assertThat(count(roof, Roofs.Kind.FULL)).isEqualTo(4);
        assertThat(roof).contains(new Roofs.Block(new Pos(0, 70, 0), Roofs.Kind.STAIR, Compass.SOUTH));
        assertThat(roof).contains(new Roofs.Block(new Pos(0, 70, 4), Roofs.Kind.STAIR, Compass.NORTH));
        assertThat(roof).contains(new Roofs.Block(new Pos(2, 72, 2), Roofs.Kind.FULL, Compass.SOUTH));
    }

    @Test
    void gable_whenEvenWidth_thenTheTwoSidesMeetWithoutAFullBlock() {
        // arrange
        // a footprint of 4 (z), the ridge runs along x
        // act
        List<Roofs.Block> roof = Roofs.gable(0, 0, 2, 3, 70, true, 0, false);
        // assert
        assertThat(count(roof, Roofs.Kind.FULL)).isZero();
        assertThat(roof).contains(new Roofs.Block(new Pos(1, 71, 1), Roofs.Kind.STAIR, Compass.SOUTH));
        assertThat(roof).contains(new Roofs.Block(new Pos(1, 71, 2), Roofs.Kind.STAIR, Compass.NORTH));
    }

    @Test
    void gable_whenRidgeAlongZ_thenSidesSlopeAlongX() {
        // arrange
        // a footprint of 4 (x) by 3 (z)
        // act
        List<Roofs.Block> roof = Roofs.gable(0, 0, 3, 2, 70, false, 0, false);
        // assert
        assertThat(roof).contains(new Roofs.Block(new Pos(0, 70, 1), Roofs.Kind.STAIR, Compass.EAST));
        assertThat(roof).contains(new Roofs.Block(new Pos(3, 70, 1), Roofs.Kind.STAIR, Compass.WEST));
    }

    @Test
    void gable_whenOverhang_thenRoofIsLargerThanTheFootprint() {
        // arrange
        int overhang = 1;
        // act
        List<Roofs.Block> roof = Roofs.gable(0, 0, 4, 4, 70, true, overhang, false);
        // assert
        assertThat(roof).extracting(b -> b.pos().x()).contains(-1, 5);
        assertThat(roof).extracting(b -> b.pos().z()).contains(-1, 5);
    }

    @Test
    void gable_whenFillingGables_thenTheTriangleUnderTheRoofIsClosedAtBothEnds() {
        // arrange
        // a footprint of 5 (z), ridge along x
        // act
        List<Roofs.Block> roof = Roofs.gable(0, 0, 3, 4, 70, true, 0, true);
        // assert
        assertThat(roof.stream().filter(b -> b.kind() == Roofs.Kind.GABLE).map(Roofs.Block::pos))
            .contains(new Pos(0, 70, 2), new Pos(0, 71, 2), new Pos(3, 70, 2), new Pos(3, 70, 1))
            .doesNotContain(new Pos(0, 70, 0), new Pos(0, 72, 2));
    }

    @Test
    void hip_whenSquare_thenAStairRingAndAFullBlockOnTop() {
        // arrange
        // a footprint of 3 by 3
        // act
        List<Roofs.Block> roof = Roofs.hip(0, 0, 2, 2, 70, 0);
        // assert
        assertThat(count(roof, Roofs.Kind.STAIR)).isEqualTo(8);
        assertThat(roof).contains(new Roofs.Block(new Pos(1, 71, 1), Roofs.Kind.FULL, Compass.SOUTH));
        assertThat(roof).contains(new Roofs.Block(new Pos(1, 70, 0), Roofs.Kind.STAIR, Compass.SOUTH));
        assertThat(roof).contains(new Roofs.Block(new Pos(0, 70, 1), Roofs.Kind.STAIR, Compass.EAST));
    }

    @Test
    void hip_whenRectangular_thenTheRidgeIsALine() {
        // arrange
        // a footprint of 3 (x) by 7 (z)
        // act
        List<Roofs.Block> roof = Roofs.hip(0, 0, 2, 6, 70, 0);
        // assert
        assertThat(roof.stream().filter(b -> b.kind() == Roofs.Kind.FULL).map(Roofs.Block::pos))
            .containsExactlyInAnyOrder(new Pos(1, 71, 1), new Pos(1, 71, 2), new Pos(1, 71, 3), new Pos(1, 71, 4),
                new Pos(1, 71, 5));
    }

    @Test
    void shapes_whenHipRoof_thenCornersBecomeOuterCornersAndEdgesStayStraight() {
        // arrange
        List<Roofs.Block> roof = Roofs.hip(0, 0, 4, 4, 70, 0);
        // act
        Map<Pos, StairShapes.Shape> shapes = Roofs.shapes(roof);
        // assert
        assertThat(shapes.get(new Pos(2, 70, 0))).isEqualTo(StairShapes.Shape.STRAIGHT);
        assertThat(shapes.get(new Pos(0, 70, 0))).isIn(StairShapes.Shape.OUTER_LEFT, StairShapes.Shape.OUTER_RIGHT);
        assertThat(shapes.get(new Pos(4, 70, 4))).isIn(StairShapes.Shape.OUTER_LEFT, StairShapes.Shape.OUTER_RIGHT);
        assertThat(shapes.get(new Pos(0, 70, 0))).isNotEqualTo(shapes.get(new Pos(4, 70, 0)));
    }

    @Test
    void shapes_whenGableRoof_thenAllStairsAreStraight() {
        // arrange
        List<Roofs.Block> roof = Roofs.gable(0, 0, 5, 4, 70, true, 0, false);
        // act
        Map<Pos, StairShapes.Shape> shapes = Roofs.shapes(roof);
        // assert
        assertThat(shapes.values()).containsOnly(StairShapes.Shape.STRAIGHT);
    }
}
