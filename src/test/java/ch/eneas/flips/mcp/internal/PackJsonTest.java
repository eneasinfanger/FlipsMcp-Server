package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class PackJsonTest {
    @Test
    void locations_whenAPool_thenFindsEveryTemplate() {
        // arrange
        var pool = JsonParser.parseString("""
            {"elements":[{"weight":1,"element":{"element_type":"minecraft:single_pool_element","location":"p:a"}},
            {"weight":2,"element":{"location":"p:b","projection":"rigid"}}],"fallback":"minecraft:empty"}""");
        // act
        Set<String> locations = PackJson.locations(pool);
        // assert
        assertThat(locations).containsExactlyInAnyOrder("p:a", "p:b");
    }

    @Test
    void biomeFeatures_whenListsSingleIdsAndTags_thenKeepsTheIdsInOrder() {
        // arrange
        JsonObject biome = JsonParser.parseString("""
            {"features":[[],["p:a","#p:tag","p:b"],"p:c"]}""").getAsJsonObject();
        // act
        List<List<String>> steps = PackJson.biomeFeatures(biome);
        // assert
        assertThat(steps).containsExactly(List.of(), List.of("p:a", "p:b"), List.of("p:c"));
    }
}
