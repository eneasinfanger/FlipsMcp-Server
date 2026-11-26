package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonParser;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TerrainSpecTest {
    private static TerrainSpec parse(String json) {
        return TerrainSpec.from(Args.of(JsonParser.parseString(json)));
    }

    @Test
    void from_whenEmpty_thenUsesDefaults() {
        // arrange
        String json = "{}";
        // act
        TerrainSpec spec = parse(json);
        // assert
        assertThat(spec.baseHeight()).isEqualTo(64);
        assertThat(spec.surface()).isEqualTo("grass_block");
        assertThat(spec.biome()).isEqualTo(TerrainSpec.CLIMATE);
        assertThat(spec.ores()).isEmpty();
    }

    @Test
    void from_whenFieldsGiven_thenOverridesDefaults() {
        // arrange
        String json = "{\"amplitude\":0,\"surface\":\"sand\",\"biome\":\"desert\","
            + "\"ores\":[{\"block\":\"diamond_ore\",\"size\":3,\"min_y\":-60,\"max_y\":-10}]}";
        // act
        TerrainSpec spec = parse(json);
        // assert
        assertThat(spec.amplitude()).isZero();
        assertThat(spec.surface()).isEqualTo("sand");
        assertThat(spec.biome()).isEqualTo("desert");
        assertThat(spec.ores()).containsExactly(new TerrainSpec.Ore("diamond_ore", 3, 8, -60, -10));
    }

    @Test
    void from_whenValueOutOfRange_thenThrows() {
        // arrange
        String json = "{\"octaves\":99}";
        // act
        ThrowingCallable parse = () -> parse(json);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("octaves");
    }

    @Test
    void from_whenBiomeInvalid_thenThrows() {
        // arrange
        String json = "{\"biome\":\"Not A Biome!\"}";
        // act
        ThrowingCallable parse = () -> parse(json);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("biome");
    }

    @Test
    void from_whenOreRangeInverted_thenThrows() {
        // arrange
        String json = "{\"ores\":[{\"block\":\"coal_ore\",\"min_y\":50,\"max_y\":10}]}";
        // act
        ThrowingCallable parse = () -> parse(json);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("max_y");
    }
}
