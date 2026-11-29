package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;

class DimensionUseTest {
    @Test
    void inUse_whenLevelDatNamesDimension_thenReturnsIt(@TempDir Path world) throws IOException {
        // arrange
        try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(world.resolve("level.dat")))) {
            out.write("xx\u0000\u0010tropicsea:sea_city".getBytes(StandardCharsets.UTF_8));
        }
        // act
        List<String> used = DimensionUse.inUse(world, List.of("tropicsea:sea_city", "tropicsea:other"));
        // assert
        assertThat(used).containsExactly("tropicsea:sea_city");
    }

    @Test
    void inUse_whenDimensionFolderExists_thenReturnsIt(@TempDir Path world) throws IOException {
        // arrange
        Files.createDirectories(world.resolve("dimensions/my_pack/sea"));
        // act
        List<String> used = DimensionUse.inUse(world, List.of("my_pack:sea", "my_pack:land"));
        // assert
        assertThat(used).containsExactly("my_pack:sea");
    }

    @Test
    void inUse_whenNothingUsesIt_thenIsEmpty(@TempDir Path world) {
        // arrange
        List<String> dimensions = List.of("my_pack:sea");
        // act
        List<String> used = DimensionUse.inUse(world, dimensions);
        // assert
        assertThat(used).isEmpty();
    }
}
