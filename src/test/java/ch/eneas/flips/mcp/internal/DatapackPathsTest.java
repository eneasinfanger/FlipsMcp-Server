package ch.eneas.flips.mcp.internal;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatapackPathsTest {
    @Test
    void check_whenWorldgenAndFunctionFiles_thenAccepts() {
        // arrange
        String biome = "data/my_pack/worldgen/biome/ember_wastes.json";
        String function = "data/my_pack/function/hello.mcfunction";
        // act
        String first = DatapackPaths.check(biome);
        String second = DatapackPaths.check(function);
        // assert
        assertThat(first).isEqualTo(biome);
        assertThat(second).isEqualTo(function);
    }

    @Test
    void check_whenPathEscapesOrIsAbsolute_thenThrows() {
        // arrange
        String escape = "data/x/../../../evil.json";
        String absolute = "/etc/passwd.json";
        String windows = "data\\x\\y.json";
        // act
        ThrowingCallable first = () -> DatapackPaths.check(escape);
        ThrowingCallable second = () -> DatapackPaths.check(absolute);
        ThrowingCallable third = () -> DatapackPaths.check(windows);
        // assert
        assertThatThrownBy(first).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(second).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(third).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void check_whenOutsideDataOrWrongExtensionOrUpperCase_thenThrows() {
        // arrange
        String mcmeta = "pack.mcmeta";
        String exe = "data/x/y/run.exe";
        String upper = "data/X/y/z.json";
        String folder = "data/x/y/";
        // act
        ThrowingCallable first = () -> DatapackPaths.check(mcmeta);
        ThrowingCallable second = () -> DatapackPaths.check(exe);
        ThrowingCallable third = () -> DatapackPaths.check(upper);
        ThrowingCallable fourth = () -> DatapackPaths.check(folder);
        // assert
        assertThatThrownBy(first).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(second).isInstanceOf(IllegalArgumentException.class).hasMessageContaining(".json");
        assertThatThrownBy(third).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(fourth).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void check_whenPathIsTooLong_thenThrows() {
        // arrange
        String longPath = "data/x/" + "a".repeat(250) + ".json";
        // act
        ThrowingCallable check = () -> DatapackPaths.check(longPath);
        // assert
        assertThatThrownBy(check).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("longer");
    }
}
