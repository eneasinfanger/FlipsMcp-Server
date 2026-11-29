package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class StructureSummaryTest {
    @Test
    void describe_whenBlocksAndAir_thenGivesSizeAndCounts() {
        // arrange
        Map<String, Integer> blocks = Map.of("minecraft:air", 10, "minecraft:oak_planks", 5, "minecraft:stone", 7);
        // act
        String text = StructureSummary.describe(4, 3, 2, blocks);
        // assert
        assertThat(text).contains("Size 4x3x2").contains("12 blocks that are not air").contains("10 air")
            .contains("minecraft:stone 7, minecraft:oak_planks 5");
    }

    @Test
    void describe_whenSeveralKindsOfAir_thenListsThemApart() {
        // arrange
        Map<String, Integer> blocks = Map.of("minecraft:air", 3, "minecraft:cave_air", 4, "minecraft:stone", 2);
        // act
        String text = StructureSummary.describe(2, 2, 2, blocks);
        // assert
        assertThat(text).contains("2 blocks that are not air").contains("7 air (air 3, cave_air 4)");
    }

    @Test
    void describe_whenOnlyAir_thenWarns() {
        // arrange
        Map<String, Integer> blocks = Map.of("minecraft:air", 8);
        // act
        String text = StructureSummary.describe(2, 2, 2, blocks);
        // assert
        assertThat(text).contains("WARNING");
    }
}
