package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RoofBlocksTest {
    private static final Set<String> BLOCKS = Set.of("oak_planks", "stone_bricks", "cobblestone", "quartz_block",
        "cut_copper", "oak_stairs");

    @Test
    void fullBlock_whenWoodenStairs_thenPlanks() {
        // arrange
        String stairs = "oak_stairs";
        // act
        Optional<String> block = RoofBlocks.fullBlock(stairs, BLOCKS::contains);
        // assert
        assertThat(block).contains("oak_planks");
    }

    @Test
    void fullBlock_whenBrickStairs_thenPluralBlock() {
        // arrange
        String stairs = "minecraft:stone_brick_stairs";
        // act
        Optional<String> block = RoofBlocks.fullBlock(stairs, BLOCKS::contains);
        // assert
        assertThat(block).contains("stone_bricks");
    }

    @Test
    void fullBlock_whenSameNameOrBlockSuffix_thenFindsIt() {
        // arrange
        String cobblestone = "cobblestone_stairs";
        String quartz = "quartz_stairs";
        String copper = "cut_copper_stairs";
        // act
        Optional<String> first = RoofBlocks.fullBlock(cobblestone, BLOCKS::contains);
        Optional<String> second = RoofBlocks.fullBlock(quartz, BLOCKS::contains);
        Optional<String> third = RoofBlocks.fullBlock(copper, BLOCKS::contains);
        // assert
        assertThat(first).contains("cobblestone");
        assertThat(second).contains("quartz_block");
        assertThat(third).contains("cut_copper");
    }

    @Test
    void fullBlock_whenNotStairsOrUnknown_thenEmpty() {
        // arrange
        String notStairs = "oak_planks";
        String unknown = "mystery_stairs";
        // act
        Optional<String> first = RoofBlocks.fullBlock(notStairs, BLOCKS::contains);
        Optional<String> second = RoofBlocks.fullBlock(unknown, BLOCKS::contains);
        // assert
        assertThat(first).isEmpty();
        assertThat(second).isEmpty();
    }
}
