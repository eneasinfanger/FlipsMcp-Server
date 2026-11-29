package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class DatapackIssuesTest {
    @Test
    void isMissingReference_whenAnElementIsNotLoaded_thenTrue() {
        // arrange
        String message = "Failed to get element ResourceKey[minecraft:worldgen/density_function / my_pack:hills]";
        // act
        boolean missing = DatapackIssues.isMissingReference(message);
        // assert
        assertThat(missing).isTrue();
    }

    @Test
    void isMissingReference_whenAFieldIsMissing_thenFalse() {
        // arrange
        String message = "No key preliminary_surface_level in MapLike[{sea_level=63}]";
        // act
        boolean missing = DatapackIssues.isMissingReference(message);
        // assert
        assertThat(missing).isFalse();
    }
}
