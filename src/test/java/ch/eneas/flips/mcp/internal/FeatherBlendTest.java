package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;

class FeatherBlendTest {
    // a row of 9 columns, x from 0 to 8, one row, the platform covers x 0..1 at height 10, terrain is 30 further out
    private static int[] row() {
        int[] heights = new int[9];
        Arrays.fill(heights, 30);
        heights[0] = 10;
        heights[1] = 10;
        return heights;
    }

    @Test
    void target_whenInsideRing_thenSlopesFromPlatformHeightToTerrain() {
        // arrange
        Box platform = Box.of(0, 0, 0, 1, 0, 0);
        // act
        int[] target = FeatherBlend.target(row(), 0, 0, 9, 1, platform, 4, 10);
        // assert
        assertThat(target[2]).isBetween(10, 20);
        assertThat(target[3]).isBetween(target[2], 30);
        assertThat(target[4]).isBetween(target[3], 30);
        assertThat(target[2]).isLessThan(target[3]);
    }

    @Test
    void target_whenOutsideRingOrOnPlatform_thenUnchanged() {
        // arrange
        Box platform = Box.of(0, 0, 0, 1, 0, 0);
        // act
        int[] target = FeatherBlend.target(row(), 0, 0, 9, 1, platform, 4, 10);
        // assert
        assertThat(target[0]).isEqualTo(10);
        assertThat(target[1]).isEqualTo(10);
        assertThat(target[5]).isEqualTo(30);
        assertThat(target[8]).isEqualTo(30);
    }

    @Test
    void target_whenCalled_thenDoesNotChangeTheInput() {
        // arrange
        int[] heights = row();
        Box platform = Box.of(0, 0, 0, 1, 0, 0);
        // act
        FeatherBlend.target(heights, 0, 0, 9, 1, platform, 4, 10);
        // assert
        assertThat(heights).isEqualTo(row());
    }

    @Test
    void target_whenPlatformInTheMiddle_thenBlendsOnAllSides() {
        // arrange
        int[] heights = new int[25];
        Arrays.fill(heights, 50);
        heights[12] = 20;
        Box platform = Box.of(2, 0, 2, 2, 0, 2);
        // act
        int[] target = FeatherBlend.target(heights, 0, 0, 5, 5, platform, 3, 20);
        // assert
        assertThat(target[2 * 5 + 1]).isLessThan(50);
        assertThat(target[2 * 5 + 3]).isLessThan(50);
        assertThat(target[1 * 5 + 2]).isLessThan(50);
        assertThat(target[3 * 5 + 2]).isLessThan(50);
        assertThat(target[2 * 5 + 2]).isEqualTo(20);
    }

    @Test
    void target_whenPlatformHeightGiven_thenIgnoresBuildingsOnTheEdge() {
        // arrange
        int[] heights = row();
        heights[0] = 110;
        Box platform = Box.of(0, 0, 0, 1, 0, 0);
        // act
        int[] target = FeatherBlend.target(heights, 0, 0, 9, 1, platform, 4, 10);
        // assert
        assertThat(target[2]).isBetween(10, 20);
    }

    @Test
    void platformHeight_whenBuildingsStandOnTheEdge_thenReturnsTheCommonHeight() {
        // arrange
        int[] heights = new int[25];
        Arrays.fill(heights, 40);
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) {
                heights[z * 5 + x] = 40;
            }
        }
        heights[0] = 110;
        heights[4] = 105;
        Box platform = Box.of(0, 0, 0, 4, 0, 4);
        // act
        int height = FeatherBlend.platformHeight(heights, 0, 0, 5, 5, platform);
        // assert
        assertThat(height).isEqualTo(40);
    }

    @Test
    void platformHeight_whenTied_thenReturnsTheLowerHeight() {
        // arrange
        int[] heights = {30, 20};
        Box platform = Box.of(0, 0, 0, 1, 0, 0);
        // act
        int height = FeatherBlend.platformHeight(heights, 0, 0, 2, 1, platform);
        // assert
        assertThat(height).isEqualTo(20);
    }
}
