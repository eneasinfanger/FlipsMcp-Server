package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TreesTest {
    private static final class TestGrid implements Trees.Grid {
        private final Map<Pos, Trees.Kind> kinds = new HashMap<>();
        private final Map<Pos, Integer> distances = new HashMap<>();

        TestGrid log(int x, int y, int z) {
            kinds.put(new Pos(x, y, z), Trees.Kind.LOG);
            return this;
        }

        TestGrid leaf(int x, int y, int z, int distance) {
            kinds.put(new Pos(x, y, z), Trees.Kind.LEAF);
            distances.put(new Pos(x, y, z), distance);
            return this;
        }

        TestGrid vine(int x, int y, int z) {
            kinds.put(new Pos(x, y, z), Trees.Kind.VINE);
            return this;
        }

        @Override
        public Trees.Kind kind(int x, int y, int z) {
            return kinds.getOrDefault(new Pos(x, y, z), Trees.Kind.OTHER);
        }

        @Override
        public int leafDistance(int x, int y, int z) {
            return distances.getOrDefault(new Pos(x, y, z), 0);
        }
    }

    @Test
    void find_whenTrunkInsideBox_thenTakesLogsLeavesAndVinesOutsideItToo() {
        // arrange
        TestGrid grid = new TestGrid().log(0, 0, 0).log(0, 1, 0).log(0, 2, 0)
            .leaf(0, 3, 0, 1).leaf(1, 3, 0, 2).leaf(2, 3, 0, 3).vine(2, 2, 0).vine(2, 1, 0);
        Box box = Box.of(0, 0, 0, 0, 0, 0);
        // act
        Trees.Result result = Trees.find(box, grid, 100);
        // assert
        assertThat(result.trees()).isEqualTo(1);
        assertThat(result.blocks()).hasSize(8);
    }

    @Test
    void find_whenOtherTreeIsNextToIt_thenLeavesItAlone() {
        // arrange
        TestGrid grid = new TestGrid().log(0, 0, 0).leaf(1, 0, 0, 1).leaf(2, 0, 0, 2)
            .leaf(3, 0, 0, 1).log(4, 0, 0);
        Box box = Box.of(0, 0, 0, 0, 0, 0);
        // act
        Trees.Result result = Trees.find(box, grid, 100);
        // assert
        assertThat(result.blocks()).containsExactlyInAnyOrder(new Pos(0, 0, 0), new Pos(1, 0, 0), new Pos(2, 0, 0));
    }

    @Test
    void find_whenTwoTrunksInBox_thenCountsTwoTrees() {
        // arrange
        TestGrid grid = new TestGrid().log(0, 0, 0).log(5, 0, 0);
        Box box = Box.of(0, 0, 0, 5, 0, 0);
        // act
        Trees.Result result = Trees.find(box, grid, 100);
        // assert
        assertThat(result.trees()).isEqualTo(2);
    }

    @Test
    void find_whenLogTouchesLogOfBuildingFarAway_thenStopsAtMargin() {
        // arrange
        TestGrid grid = new TestGrid();
        for (int x = 0; x < 100; x++) {
            grid.log(x, 0, 0);
        }
        Box box = Box.of(0, 0, 0, 0, 0, 0);
        // act
        Trees.Result result = Trees.find(box, grid, 1000);
        // assert
        assertThat(result.blocks()).hasSize(Trees.MARGIN_XZ + 1);
    }

    @Test
    void find_whenMoreBlocksThanLimit_thenFails() {
        // arrange
        TestGrid grid = new TestGrid().log(0, 0, 0).log(0, 1, 0).log(0, 2, 0);
        Box box = Box.of(0, 0, 0, 0, 0, 0);
        // act
        var call = (org.assertj.core.api.ThrowableAssert.ThrowingCallable) () -> Trees.find(box, grid, 2);
        // assert
        assertThatThrownBy(call).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("more than 2");
    }
}
