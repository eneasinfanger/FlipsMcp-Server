package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class ShapesTest {
    @Test
    void ellipsoid_whenSolid_thenContainsCenterAndIsSymmetric() {
        // arrange
        int radius = 4;
        // act
        Set<Pos> shape = Shapes.ellipsoid(10, 20, 30, radius, radius, radius, false, false);
        // assert
        assertThat(shape).contains(new Pos(10, 20, 30), new Pos(14, 20, 30), new Pos(6, 20, 30));
        assertThat(shape).doesNotContain(new Pos(16, 20, 30));
        assertThat(shape.contains(new Pos(12, 22, 29))).isEqualTo(shape.contains(new Pos(8, 18, 31)));
    }

    @Test
    void ellipsoid_whenHollow_thenCenterIsEmptyAndSurfaceRemains() {
        // arrange
        int radius = 5;
        // act
        Set<Pos> shape = Shapes.ellipsoid(0, 0, 0, radius, radius, radius, true, false);
        // assert
        assertThat(shape).doesNotContain(new Pos(0, 0, 0)).contains(new Pos(5, 0, 0), new Pos(0, 5, 0));
    }

    @Test
    void ellipsoid_whenDome_thenHasNoBlocksBelowTheBase() {
        // arrange
        int radius = 5;
        // act
        Set<Pos> dome = Shapes.ellipsoid(0, 10, 0, radius, radius, radius, true, true);
        // assert
        assertThat(dome).extracting(Pos::y).allMatch(y -> y >= 10);
        assertThat(dome).contains(new Pos(0, 15, 0), new Pos(5, 10, 0)).doesNotContain(new Pos(0, 10, 0));
    }

    @Test
    void ellipsoid_whenRadiiDiffer_thenIsStretched() {
        // arrange
        double rx = 8;
        double ry = 2;
        // act
        Set<Pos> shape = Shapes.ellipsoid(0, 0, 0, rx, ry, 3, false, false);
        // assert
        assertThat(shape).contains(new Pos(8, 0, 0), new Pos(0, 2, 0)).doesNotContain(new Pos(0, 5, 0));
    }

    @Test
    void frustum_whenRadiusShrinks_thenTopIsNarrower() {
        // arrange
        int height = 10;
        // act
        Set<Pos> cone = Shapes.frustum(0, 0, 0, 6, 0, height, false);
        // assert
        long bottom = cone.stream().filter(p -> p.y() == 0).count();
        long top = cone.stream().filter(p -> p.y() == height - 1).count();
        assertThat(bottom).isGreaterThan(top);
        assertThat(top).isEqualTo(1);
    }

    @Test
    void frustum_whenHollow_thenCenterOfEveryLayerIsEmpty() {
        // arrange
        int height = 4;
        // act
        Set<Pos> tube = Shapes.frustum(0, 0, 0, 5, 5, height, true);
        // assert
        assertThat(tube).doesNotContain(new Pos(0, 0, 0), new Pos(0, 3, 0)).contains(new Pos(5, 2, 0));
    }

    @Test
    void frustum_whenHollowAndTaperedWithoutWatertight_thenLedgeBetweenLayersIsOpen() {
        // arrange
        int height = 3;
        // act
        Set<Pos> shell = Shapes.frustum(0, 0, 0, 10, 10, 2, 2, height, true, false);
        // assert
        assertThat(shell).doesNotContain(new Pos(8, 0, 0));
    }

    @Test
    void frustum_whenHollowAndTaperedWithWatertight_thenLedgeBetweenLayersIsFilled() {
        // arrange
        int height = 3;
        // act
        Set<Pos> shell = Shapes.frustum(0, 0, 0, 10, 10, 2, 2, height, true, true);
        // assert
        assertThat(shell).contains(new Pos(8, 0, 0)).doesNotContain(new Pos(0, 0, 0), new Pos(0, 1, 0));
    }

    @Test
    void frustum_whenWatertightCylinder_thenSameAsHollowCylinder() {
        // arrange
        int height = 4;
        // act
        Set<Pos> watertight = Shapes.frustum(0, 0, 0, 5, 5, 5, 5, height, true, true);
        // assert
        assertThat(watertight).isEqualTo(Shapes.frustum(0, 0, 0, 5, 5, height, true));
    }

    @Test
    void torus_whenAroundY_thenHasAHoleInTheMiddle() {
        // arrange
        double major = 6;
        double minor = 2;
        // act
        Set<Pos> torus = Shapes.torus(0, 0, 0, major, minor, 'y', false);
        // assert
        assertThat(torus).contains(new Pos(6, 0, 0), new Pos(0, 0, 6), new Pos(6, 2, 0))
            .doesNotContain(new Pos(0, 0, 0), new Pos(6, 4, 0));
    }

    @Test
    void torus_whenAroundX_thenTheHoleIsAlongX() {
        // arrange
        double major = 6;
        // act
        Set<Pos> torus = Shapes.torus(0, 0, 0, major, 2, 'x', false);
        // assert
        assertThat(torus).contains(new Pos(0, 6, 0)).doesNotContain(new Pos(0, 0, 0), new Pos(6, 0, 0));
    }

    @Test
    void line_whenDiagonal_thenIsConnectedAndIncludesBothEnds() {
        // arrange
        Pos from = new Pos(0, 0, 0);
        Pos to = new Pos(10, 4, -3);
        // act
        Set<Pos> line = Shapes.line(from, to, 0);
        // assert
        assertThat(line).contains(from, to).hasSize(11);
    }

    @Test
    void line_whenThick_thenHasMoreBlocksAroundTheAxis() {
        // arrange
        Pos from = new Pos(0, 0, 0);
        Pos to = new Pos(5, 0, 0);
        // act
        Set<Pos> line = Shapes.line(from, to, 1);
        // assert
        assertThat(line).contains(new Pos(2, 1, 0), new Pos(2, 0, -1)).doesNotContain(new Pos(2, 2, 0));
    }

    @Test
    void curve_whenControlPointIsAbove_thenBendsUpwards() {
        // arrange
        Pos from = new Pos(0, 0, 0);
        Pos control = new Pos(10, 20, 0);
        Pos to = new Pos(20, 0, 0);
        // act
        Set<Pos> arch = Shapes.curve(from, control, to, 0);
        // assert
        assertThat(arch).contains(from, to);
        assertThat(arch.stream().mapToInt(Pos::y).max().orElseThrow()).isEqualTo(10);
    }

    @Test
    void ellipsoid_whenLowerHalf_thenHasNothingAboveTheCenterLayer() {
        // arrange
        int radius = 5;
        // act
        Set<Pos> bowl = Shapes.ellipsoid(0, 10, 0, radius, radius, radius, false, -1);
        // assert
        assertThat(bowl).contains(new Pos(0, 10, 0), new Pos(0, 5, 0)).doesNotContain(new Pos(0, 11, 0));
        assertThat(bowl.stream().mapToInt(Pos::y).max().orElseThrow()).isEqualTo(10);
    }

    @Test
    void frustum_whenDifferentRadiiAlongXAndZ_thenIsAnEllipse() {
        // arrange
        int height = 3;
        // act
        Set<Pos> tube = Shapes.frustum(0, 0, 0, 8, 3, 8, 3, height, false);
        // assert
        assertThat(tube).contains(new Pos(8, 0, 0), new Pos(0, 0, 3)).doesNotContain(new Pos(0, 0, 5),
            new Pos(8, 0, 3));
    }
}
