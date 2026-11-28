package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SurfaceMapTest {
    @Test
    void format_whenColumnsDiffer_thenCharactersFollowThePalette() {
        // arrange
        SurfaceMap.ColumnSource source = (x, z) ->
            new SurfaceMap.Column(x == 0 ? "minecraft:grass_block" : "minecraft:stone", 60 + x);
        // act
        String map = SurfaceMap.format(0, 0, 2, 1, 1, false, source);
        // assert
        assertThat(map).contains("0 = grass_block").contains("1 = stone");
        assertThat(map).contains("z=0: 011\n").contains("z=1: 011\n");
        assertThat(map).doesNotContain("heights:");
    }

    @Test
    void format_whenHeightsRequested_thenAppendsThem() {
        // arrange
        SurfaceMap.ColumnSource source = (x, z) -> new SurfaceMap.Column("stone", 60 + x);
        // act
        String map = SurfaceMap.format(0, 0, 2, 0, 1, true, source);
        // assert
        assertThat(map).contains("heights:\nz=0: 60 61 62\n");
    }

    @Test
    void format_whenColumnUnknown_thenQuestionMark() {
        // arrange
        SurfaceMap.ColumnSource source = (x, z) -> x == 1 ? null : new SurfaceMap.Column("stone", 60);
        // act
        String map = SurfaceMap.format(0, 0, 2, 0, 1, true, source);
        // assert
        assertThat(map).contains("z=0: 0?0\n").contains("z=0: 60 ? 60\n");
    }

    @Test
    void format_whenStepGiven_thenSamplesEveryNthColumn() {
        // arrange
        SurfaceMap.ColumnSource source = (x, z) -> new SurfaceMap.Column("stone", x);
        // act
        String map = SurfaceMap.format(0, 0, 8, 4, 4, true, source);
        // assert
        assertThat(map).contains("z=0: 0 4 8\n").contains("z=4: 0 4 8\n").doesNotContain("z=1:");
    }
}
