package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class HeightGridTest {
    @Test
    void format_whenSmallArea_thenRowsPerZAndColumnsPerX() {
        // arrange
        HeightGrid.HeightSource source = (x, z) -> x * 10 + z;
        // act
        String grid = HeightGrid.format(0, 0, 2, 1, 1, source);
        // assert
        assertThat(grid).contains("min=0 max=21");
        assertThat(grid).contains("z=0: 0 10 20\n");
        assertThat(grid).contains("z=1: 1 11 21\n");
    }

    @Test
    void format_whenCornersSwappedAndStepGiven_thenNormalizesAndSamples() {
        // arrange
        HeightGrid.HeightSource source = (x, z) -> x;
        // act
        String grid = HeightGrid.format(10, 7, 0, 0, 5, source);
        // assert
        assertThat(grid).contains("z=0: 0 5 10\n");
        assertThat(grid).contains("z=5: 0 5 10\n").doesNotContain("z=7:");
    }

    @Test
    void format_whenColumnSkipped_thenMarksItAndIgnoresItInRange() {
        // arrange
        HeightGrid.HeightSource source = (x, z) -> x == 1 ? HeightGrid.SKIPPED : 64;
        // act
        String grid = HeightGrid.format(0, 0, 2, 0, 1, source);
        // assert
        assertThat(grid).contains("z=0: 64 ? 64\n").contains("min=64 max=64");
    }

    @Test
    void cells_whenStepGiven_thenCountsSampledColumns() {
        // arrange
        int step = 4;
        // act
        long cells = HeightGrid.cells(0, 0, 8, 3, step);
        // assert
        assertThat(cells).isEqualTo(3L * 1L);
    }
}
