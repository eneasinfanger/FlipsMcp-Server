package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SuggestionsTest {
    private static final List<String> BLOCKS = List.of(
        "cut_sandstone", "cut_sandstone_slab", "sandstone_stairs", "stone", "oak_stairs", "glass_pane");

    @Test
    void closest_whenSmallTypo_thenSuggestsTheBlock() {
        // arrange
        String input = "glas_pane";
        // act
        List<String> suggestions = Suggestions.closest(input, BLOCKS, 3);
        // assert
        assertThat(suggestions).first().isEqualTo("glass_pane");
    }

    @Test
    void closest_whenBlockDoesNotExist_thenSuggestsSimilarOnesClosestFirst() {
        // arrange
        String input = "cut_sandstone_stairs";
        // act
        List<String> suggestions = Suggestions.closest(input, BLOCKS, 5);
        // assert
        assertThat(suggestions).contains("cut_sandstone_slab", "sandstone_stairs").doesNotContain("stone");
    }

    @Test
    void closest_whenNothingIsClose_thenEmpty() {
        // arrange
        String input = "zzzzzzzzzzzz";
        // act
        List<String> suggestions = Suggestions.closest(input, BLOCKS, 5);
        // assert
        assertThat(suggestions).isEmpty();
    }

    @Test
    void closest_whenManyMatches_thenLimitsTheResult() {
        // arrange
        String input = "stone";
        // act
        List<String> suggestions = Suggestions.closest(input, BLOCKS, 1);
        // assert
        assertThat(suggestions).containsExactly("stone");
    }

    @Test
    void distance_whenEqualOrDifferent_thenCountsEdits() {
        // arrange
        String a = "kitten";
        // act
        int same = Suggestions.distance(a, a);
        int different = Suggestions.distance(a, "sitting");
        // assert
        assertThat(same).isZero();
        assertThat(different).isEqualTo(3);
    }
}
