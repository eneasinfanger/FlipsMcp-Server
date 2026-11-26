package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ClimateTableTest {
    @Test
    void pick_whenBelowSeaLevel_thenOcean() {
        // arrange
        int seaLevel = 62;
        // act
        String shallow = ClimateTable.pick(0, 0, 58, seaLevel, 90);
        String deep = ClimateTable.pick(0, 0, 40, seaLevel, 90);
        // assert
        assertThat(shallow).isEqualTo("ocean");
        assertThat(deep).isEqualTo("deep_ocean");
    }

    @Test
    void pick_whenAtSeaLevel_thenBeachDependingOnTemperature() {
        // arrange
        int seaLevel = 62;
        // act
        String warm = ClimateTable.pick(0.5, 0, 63, seaLevel, 90);
        String cold = ClimateTable.pick(-0.5, 0, 63, seaLevel, 90);
        // assert
        assertThat(warm).isEqualTo("beach");
        assertThat(cold).isEqualTo("snowy_beach");
    }

    @Test
    void pick_whenHigh_thenMountains() {
        // arrange
        int seaLevel = 62;
        // act
        String mild = ClimateTable.pick(0, 0, 95, seaLevel, 90);
        String cold = ClimateTable.pick(-0.5, 0, 95, seaLevel, 90);
        // assert
        assertThat(mild).isEqualTo("windswept_hills");
        assertThat(cold).isEqualTo("frozen_peaks");
    }

    @Test
    void pick_whenOnLand_thenFollowsClimate() {
        // arrange
        int seaLevel = 62;
        // act
        String desert = ClimateTable.pick(0.8, -0.8, 70, seaLevel, 90);
        String forest = ClimateTable.pick(0, 0, 70, seaLevel, 90);
        String taiga = ClimateTable.pick(-0.8, 0, 70, seaLevel, 90);
        // assert
        assertThat(desert).isEqualTo("desert");
        assertThat(forest).isEqualTo("forest");
        assertThat(taiga).isEqualTo("taiga");
    }

    @Test
    void pick_whenAnyInput_thenResultIsListed() {
        // arrange
        int[] heights = {20, 60, 63, 70, 120};
        // act
        boolean allListed = true;
        for (int h : heights) {
            for (double t = -1; t <= 1; t += 0.5) {
                for (double m = -1; m <= 1; m += 0.5) {
                    allListed &= ClimateTable.all().contains(ClimateTable.pick(t, m, h, 62, 90));
                }
            }
        }
        // assert
        assertThat(allListed).isTrue();
    }
}
