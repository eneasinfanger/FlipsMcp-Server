package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ChunkAreasTest {
    @Test
    void key_whenNegativeCoordinates_thenRoundTrips() {
        // arrange
        long key = ChunkAreas.key(-3, -7);
        // act
        int x = ChunkAreas.chunkX(key);
        int z = ChunkAreas.chunkZ(key);
        // assert
        assertThat(x).isEqualTo(-3);
        assertThat(z).isEqualTo(-7);
    }

    @Test
    void columns_whenStepSkipsChunks_thenCountsOnlySampledOnes() {
        // arrange
        int step = 40;
        // act
        var chunks = ChunkAreas.columns(0, 0, 1999, 1999, step, 10_000);
        // assert
        assertThat(chunks).hasSize(50 * 50);
    }

    @Test
    void columns_whenStepOne_thenCountsEveryTouchedChunk() {
        // arrange
        int size = 32;
        // act
        var chunks = ChunkAreas.columns(-16, -16, 15, 15, 1, 100);
        // assert
        assertThat(chunks).hasSize(size / 16 * (size / 16));
    }

    @Test
    void rectangle_whenOverLimit_thenFailsWithCountBeforeBuildingTheSet() {
        // arrange
        long limit = 100;
        // act
        var call = (org.assertj.core.api.ThrowableAssert.ThrowingCallable) () ->
            ChunkAreas.rectangle(0, 0, 100_000_000, 100_000_000, limit);
        // assert
        assertThatThrownBy(call).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("limit is 100").hasMessageContaining("max-chunks-per-call");
    }

    @Test
    void rectangle_whenCornersSwapped_thenSameChunks() {
        // arrange
        var expected = ChunkAreas.rectangle(0, 0, 40, 40, 100);
        // act
        var swapped = ChunkAreas.rectangle(40, 40, 0, 0, 100);
        // assert
        assertThat(swapped).isEqualTo(expected).hasSize(9);
    }
}
