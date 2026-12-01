package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PathColumnsTest {
    @Test
    void cover_whenStraightLineAlongX_thenCoversWidthOfColumnsAroundIt() {
        // arrange
        List<PathColumns.Point> points = List.of(new PathColumns.Point(0, 0), new PathColumns.Point(9, 0));
        // act
        var columns = PathColumns.cover(points, 3, false, 10_000);
        // assert
        assertThat(columns).contains(new PathColumns.Column(5, 0), new PathColumns.Column(5, 1),
            new PathColumns.Column(5, -1)).doesNotContain(new PathColumns.Column(5, 2));
    }

    @Test
    void cover_whenDiagonal_thenColumnsAreConnected() {
        // arrange
        List<PathColumns.Point> points = List.of(new PathColumns.Point(0, 0), new PathColumns.Point(10, 10));
        // act
        var columns = PathColumns.cover(points, 1, false, 10_000);
        // assert
        for (int i = 0; i <= 10; i++) {
            assertThat(columns).contains(new PathColumns.Column(i, i));
        }
    }

    @Test
    void cover_whenCurveThroughPoints_thenPassesThroughMiddlePoint() {
        // arrange
        List<PathColumns.Point> points = List.of(new PathColumns.Point(0, 0), new PathColumns.Point(10, 8),
            new PathColumns.Point(20, 0));
        // act
        var columns = PathColumns.cover(points, 1, true, 10_000);
        // assert
        assertThat(columns).contains(new PathColumns.Column(10, 8));
    }

    @Test
    void cover_whenOverLimit_thenFailsBeforeCoveringIt() {
        // arrange
        List<PathColumns.Point> points = List.of(new PathColumns.Point(0, 0), new PathColumns.Point(1_000_000, 0));
        // act
        var call = (org.assertj.core.api.ThrowableAssert.ThrowingCallable) () ->
            PathColumns.cover(points, 5, false, 1000);
        // assert
        assertThatThrownBy(call).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("maximum is 1000");
    }
}
