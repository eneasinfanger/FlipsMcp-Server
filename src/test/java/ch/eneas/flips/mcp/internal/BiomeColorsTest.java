package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class BiomeColorsTest {
    @Test
    void of_whenSameBiome_thenSameColor() {
        // arrange
        String biome = "minecraft:plains";
        // act
        int first = BiomeColors.of(biome);
        int second = BiomeColors.of(biome);
        // assert
        assertThat(first).isEqualTo(second).isBetween(0, 0xFFFFFF);
    }

    @Test
    void of_whenDifferentBiomes_thenDifferentColors() {
        // arrange
        String plains = "minecraft:plains";
        // act
        int forest = BiomeColors.of("minecraft:forest");
        // assert
        assertThat(forest).isNotEqualTo(BiomeColors.of(plains));
    }
}
