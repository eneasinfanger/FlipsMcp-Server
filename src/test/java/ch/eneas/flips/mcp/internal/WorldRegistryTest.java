package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class WorldRegistryTest {
    @TempDir
    Path dir;

    private static WorldRegistry.Entry entry(String name) {
        JsonObject spec = new JsonObject();
        spec.addProperty("amplitude", 10);
        return new WorldRegistry.Entry(name, "parametric", "normal", "normal", 123456789012L, spec, true);
    }

    @Test
    void put_whenReopened_thenEntryIsRestored() {
        // arrange
        Path file = dir.resolve("data").resolve("worlds.json");
        new WorldRegistry(file).put(entry("hills"));
        // act
        WorldRegistry reopened = new WorldRegistry(file);
        // assert
        assertThat(reopened.get("hills")).contains(entry("hills"));
    }

    @Test
    void remove_whenEntryExists_thenItIsGoneAfterReopening() {
        // arrange
        Path file = dir.resolve("worlds.json");
        WorldRegistry registry = new WorldRegistry(file);
        registry.put(entry("a"));
        registry.put(entry("b"));
        // act
        registry.remove("a");
        // assert
        assertThat(new WorldRegistry(file).all()).extracting(WorldRegistry.Entry::name).containsExactly("b");
    }

    @Test
    void withAutoload_whenChanged_thenKeepsOtherFields() {
        // arrange
        WorldRegistry.Entry original = entry("a");
        // act
        WorldRegistry.Entry changed = original.withAutoload(false);
        // assert
        assertThat(changed.autoload()).isFalse();
        assertThat(changed.seed()).isEqualTo(original.seed());
        assertThat(changed.spec()).isEqualTo(original.spec());
    }
}
