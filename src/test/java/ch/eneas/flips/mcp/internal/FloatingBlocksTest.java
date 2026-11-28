package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class FloatingBlocksTest {
    private static final Box BOX = Box.of(0, 0, 0, 5, 5, 5);

    @Test
    void find_whenStructureStandsOnTheGround_thenNothingFloats() {
        // arrange
        Set<Pos> solid = Set.of(new Pos(1, 0, 1), new Pos(1, 1, 1), new Pos(1, 2, 1));
        // act
        List<FloatingBlocks.Component> floating = FloatingBlocks.find(BOX, solid::contains, p -> p.y() < 0);
        // assert
        assertThat(floating).isEmpty();
    }

    @Test
    void find_whenBlocksHangInTheAir_thenReportsThem() {
        // arrange
        Set<Pos> solid = Set.of(new Pos(2, 3, 2), new Pos(2, 4, 2), new Pos(3, 4, 2));
        // act
        List<FloatingBlocks.Component> floating = FloatingBlocks.find(BOX, solid::contains, p -> p.y() < 0);
        // assert
        assertThat(floating).hasSize(1);
        assertThat(floating.getFirst().size()).isEqualTo(3);
        assertThat(floating.getFirst().min()).isEqualTo(new Pos(2, 3, 2));
        assertThat(floating.getFirst().max()).isEqualTo(new Pos(3, 4, 2));
    }

    @Test
    void find_whenOnlyPartOfAGroupTouchesTheGround_thenTheWholeGroupIsFine() {
        // arrange
        Set<Pos> solid = Set.of(new Pos(0, 0, 0), new Pos(0, 1, 0), new Pos(1, 1, 0), new Pos(2, 1, 0));
        // act
        List<FloatingBlocks.Component> floating = FloatingBlocks.find(BOX, solid::contains, p -> p.y() < 0);
        // assert
        assertThat(floating).isEmpty();
    }

    @Test
    void find_whenGroupLeansOnSomethingOutsideTheBox_thenItIsSupported() {
        // arrange
        Set<Pos> solid = Set.of(new Pos(5, 3, 3));
        // act
        List<FloatingBlocks.Component> floating = FloatingBlocks.find(BOX, solid::contains, p -> p.x() == 6);
        // assert
        assertThat(floating).isEmpty();
    }

    @Test
    void find_whenLayersTouchOnlyAlongAnEdge_thenTheyAreOneGroup() {
        // arrange
        // like the layers of a stair roof on a wall: each layer is one block higher and one block further in
        Set<Pos> solid = Set.of(new Pos(1, 0, 1), new Pos(1, 1, 1), new Pos(2, 2, 1), new Pos(3, 3, 1));
        // act
        List<FloatingBlocks.Component> floating = FloatingBlocks.find(BOX, solid::contains, p -> p.y() < 0);
        // assert
        assertThat(floating).isEmpty();
    }

    @Test
    void find_whenBlocksTouchOnlyAtACorner_thenTheyAreSeparateGroups() {
        // arrange
        Set<Pos> solid = Set.of(new Pos(1, 0, 1), new Pos(1, 1, 1), new Pos(2, 2, 2));
        // act
        List<FloatingBlocks.Component> floating = FloatingBlocks.find(BOX, solid::contains, p -> p.y() < 0);
        // assert
        assertThat(floating).hasSize(1);
        assertThat(floating.getFirst().min()).isEqualTo(new Pos(2, 2, 2));
    }

    @Test
    void find_whenTwoSeparateGroupsFloat_thenReportsBoth() {
        // arrange
        Set<Pos> solid = Set.of(new Pos(1, 3, 1), new Pos(4, 3, 4));
        // act
        List<FloatingBlocks.Component> floating = FloatingBlocks.find(BOX, solid::contains, p -> false);
        // assert
        assertThat(floating).hasSize(2);
    }
}
