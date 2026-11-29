package ch.eneas.flips.mcp.internal;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatapackKindsTest {
    @Test
    void path_whenKnownKinds_thenBuildsThePath() {
        // arrange
        String biomeId = "my_pack:ember_wastes";
        // act
        String biome = DatapackKinds.path("worldgen/biome", biomeId);
        String function = DatapackKinds.path("function", "my_pack:util/hello");
        String tag = DatapackKinds.path("tags/block", "minecraft:mineable/pickaxe");
        String structure = DatapackKinds.path("structure", "my_pack:house");
        // assert
        assertThat(biome).isEqualTo("data/my_pack/worldgen/biome/ember_wastes.json");
        assertThat(function).isEqualTo("data/my_pack/function/util/hello.mcfunction");
        assertThat(tag).isEqualTo("data/minecraft/tags/block/mineable/pickaxe.json");
        assertThat(structure).isEqualTo("data/my_pack/structure/house.nbt");
    }

    @Test
    void path_whenUnknownKind_thenThrows() {
        // arrange
        String kind = "../evil";
        // act
        ThrowingCallable path = () -> DatapackKinds.path(kind, "x:y");
        // assert
        assertThatThrownBy(path).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Unknown kind");
    }

    @Test
    void path_whenUnknownTagType_thenThrows() {
        // arrange
        String kind = "tags/nonsense";
        // act
        ThrowingCallable path = () -> DatapackKinds.path(kind, "x:y");
        // assert
        assertThatThrownBy(path).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void path_whenInvalidId_thenThrows() {
        // arrange
        String[] ids = {"ember", "x:../../evil", "X:y", "x:a//b", "x:a/", "x:" + "a".repeat(130)};
        // act
        // assert
        for (String id : ids) {
            ThrowingCallable path = () -> DatapackKinds.path("recipe", id);
            assertThatThrownBy(path).isInstanceOf(IllegalArgumentException.class);
        }
    }

    @Test
    void parse_whenAJsonEntry_thenGivesKindAndId() {
        // arrange
        String path = "data/my_pack/worldgen/biome/ember/ash.json";
        // act
        var entry = DatapackKinds.parse(path);
        // assert
        assertThat(entry).hasValueSatisfying(e -> {
            assertThat(e.kind()).isEqualTo("worldgen/biome");
            assertThat(e.id()).isEqualTo("my_pack:ember/ash");
        });
    }

    @Test
    void parse_whenNotAJsonEntry_thenEmpty() {
        // arrange
        String function = "data/my_pack/function/hello.mcfunction";
        String tag = "data/my_pack/tags/block/soft.json";
        // act
        var first = DatapackKinds.parse(function);
        var second = DatapackKinds.parse(tag);
        // assert
        assertThat(first).isEmpty();
        assertThat(second).isEmpty();
    }
}
