package ch.eneas.flips.mcp.internal;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class RegionDumpTest {
    private static final RegionDump.Blocks FLOOR_AND_WALL = (x, y, z) -> {
        if (y == 0) {
            return "minecraft:stone";
        }
        return x == 0 && y == 1 ? "minecraft:oak_stairs[facing=north]" : "minecraft:air";
    };

    @Test
    void layers_whenMixedBlocks_thenPaletteAndGrids() {
        // arrange
        Box box = Box.of(0, 0, 0, 2, 1, 1);
        // act
        String dump = RegionDump.layers(box, FLOOR_AND_WALL);
        // assert
        assertThat(dump).contains("0 = stone").contains("1 = oak_stairs[facing=north]");
        assertThat(dump).contains("y=0\n000\n000\n");
        assertThat(dump).contains("y=1\n1..\n1..\n");
    }

    @Test
    void layers_whenAxisX_thenGridsAreVerticalWithTheTopFirst() {
        // arrange
        Box box = Box.of(0, 0, 0, 1, 2, 1);
        RegionDump.Blocks onlyTop = (x, y, z) -> y == 2 && z == 1 ? "minecraft:stone" : "minecraft:air";
        // act
        String dump = RegionDump.layers(box, onlyTop, 'x');
        // assert
        assertThat(dump).contains("x=0\n.0 y=2\n.. y=1\n.. y=0\n");
        assertThat(dump).contains("x=1\n.0 y=2\n");
    }

    @Test
    void layers_whenAxisZ_thenColumnsFollowX() {
        // arrange
        Box box = Box.of(0, 0, 0, 2, 1, 0);
        RegionDump.Blocks stairs = (x, y, z) -> x == 2 && y == 0 ? "minecraft:stone" : "minecraft:air";
        // act
        String dump = RegionDump.layers(box, stairs, 'z');
        // assert
        assertThat(dump).contains("z=0\n... y=1\n..0 y=0\n");
    }

    @Test
    void layers_whenAxisInvalid_thenThrows() {
        // arrange
        Box box = Box.of(0, 0, 0, 1, 1, 1);
        // act
        ThrowingCallable dump = () -> RegionDump.layers(box, (x, y, z) -> "air", 'q');
        // assert
        assertThatThrownBy(dump).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void layers_whenTooManyDistinctStates_thenThrows() {
        // arrange
        Box box = Box.of(0, 0, 0, 62, 0, 0);
        // act
        ThrowingCallable dump = () -> RegionDump.layers(box, (x, y, z) -> "minecraft:block" + x);
        // assert
        assertThatThrownBy(dump).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("runs");
    }

    @Test
    void runs_whenRepeatedBlocks_thenEncodesRuns() {
        // arrange
        Box box = Box.of(0, 1, 0, 3, 1, 0);
        // act
        String dump = RegionDump.runs(box, FLOOR_AND_WALL);
        // assert
        assertThat(dump).contains("0 = oak_stairs[facing=north]").contains("1 = air");
        assertThat(dump).contains("y=1 z=0: 0*1 1*3\n");
    }

    @Test
    void counts_whenMixedBlocks_thenSortedByFrequencyAndCaveAirIsAir() {
        // arrange
        Box box = Box.of(0, 0, 0, 1, 1, 0);
        // act
        String dump = RegionDump.counts(box, (x, y, z) -> y == 0 ? "minecraft:stone" : "minecraft:cave_air");
        // assert
        assertThat(dump).contains("total 4").contains("air: 2").contains("stone: 2");
        assertThat(dump.indexOf("air: 2")).isLessThan(dump.indexOf("stone: 2"));
    }
}
