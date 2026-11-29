package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IgnoredKeysTest {
    @Test
    void find_whenKeyIsMissingFromEncoded_thenReportsItsPath() {
        // arrange
        var input = JsonParser.parseString("{\"a\":1,\"noise_router\":{\"initial_density_without_jaggedness\":0,\"b\":2}}");
        var encoded = JsonParser.parseString("{\"a\":1,\"noise_router\":{\"b\":2}}");
        // act
        List<String> found = IgnoredKeys.find(input, encoded);
        // assert
        assertThat(found).containsExactly("noise_router.initial_density_without_jaggedness");
    }

    @Test
    void find_whenKeysAreInArrays_thenReportsIndexedPath() {
        // arrange
        var input = JsonParser.parseString("{\"list\":[{\"x\":1},{\"x\":1,\"typo\":2}]}");
        var encoded = JsonParser.parseString("{\"list\":[{\"x\":1},{\"x\":1}]}");
        // act
        List<String> found = IgnoredKeys.find(input, encoded);
        // assert
        assertThat(found).containsExactly("list[1].typo");
    }

    @Test
    void find_whenAllKeysAreKept_thenIsEmpty() {
        // arrange
        var input = JsonParser.parseString("{\"a\":{\"b\":1}}");
        var encoded = JsonParser.parseString("{\"a\":{\"b\":1,\"c\":2}}");
        // act
        List<String> found = IgnoredKeys.find(input, encoded);
        // assert
        assertThat(found).isEmpty();
    }
}
