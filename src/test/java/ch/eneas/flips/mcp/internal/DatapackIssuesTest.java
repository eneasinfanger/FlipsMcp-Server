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

    @Test
    void missing_whenTheMessageNamesAKey_thenGivesRegistryAndId() {
        // arrange
        String message = "Failed to get element ResourceKey[minecraft:worldgen/configured_feature / mcptest:not_there]";
        // act
        var missing = DatapackIssues.missing(message);
        // assert
        assertThat(missing).hasValueSatisfying(m -> {
            assertThat(m.registry()).isEqualTo("worldgen/configured_feature");
            assertThat(m.id()).isEqualTo("mcptest:not_there");
        });
    }

    @Test
    void missing_whenAnotherError_thenEmpty() {
        // arrange
        String message = "No key effects in MapLike[{}]";
        // act
        var missing = DatapackIssues.missing(message);
        // assert
        assertThat(missing).isEmpty();
    }
}
