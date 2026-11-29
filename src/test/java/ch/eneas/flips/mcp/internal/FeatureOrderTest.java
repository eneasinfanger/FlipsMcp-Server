package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

class FeatureOrderTest {
    @Test
    void findCycle_whenBiomesAgreeOnTheOrder_thenEmpty() {
        // arrange
        Map<String, List<List<String>>> biomes = Map.of(
            "a", List.of(List.of("x", "y", "z")),
            "b", List.of(List.of("x", "z")));
        // act
        Optional<String> cycle = FeatureOrder.findCycle(biomes);
        // assert
        assertThat(cycle).isEmpty();
    }

    @Test
    void findCycle_whenBiomesListTwoFeaturesInOppositeOrder_thenReportsIt() {
        // arrange
        Map<String, List<List<String>>> biomes = Map.of(
            "a", List.of(List.of(), List.of("x", "y")),
            "b", List.of(List.of(), List.of("y", "x")));
        // act
        Optional<String> cycle = FeatureOrder.findCycle(biomes);
        // assert
        assertThat(cycle).hasValueSatisfying(c -> assertThat(c).contains("step 1").contains("x").contains("y"));
    }

    @Test
    void findCycle_whenTheOrderDiffersInAnotherStep_thenEmpty() {
        // arrange
        Map<String, List<List<String>>> biomes = Map.of(
            "a", List.of(List.of("x", "y")),
            "b", List.of(List.of(), List.of("y", "x")));
        // act
        Optional<String> cycle = FeatureOrder.findCycle(biomes);
        // assert
        assertThat(cycle).isEmpty();
    }

    @Test
    void findCycle_whenAThreeFeatureCycle_thenReportsIt() {
        // arrange
        Map<String, List<List<String>>> biomes = Map.of(
            "a", List.of(List.of("x", "y")),
            "b", List.of(List.of("y", "z")),
            "c", List.of(List.of("z", "x")));
        // act
        Optional<String> cycle = FeatureOrder.findCycle(biomes);
        // assert
        assertThat(cycle).isPresent();
    }
}
