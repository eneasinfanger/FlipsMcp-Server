package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonParser;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FacesTest {
    private static Optional<Faces> parse(String json) {
        return Faces.from(Args.of(JsonParser.parseString(json)));
    }

    private static long count(Box box, Faces faces) {
        long[] count = {0};
        for (int x = box.minX(); x <= box.maxX(); x++) {
            for (int y = box.minY(); y <= box.maxY(); y++) {
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    if (faces.covers(box, x, y, z)) {
                        count[0]++;
                    }
                }
            }
        }
        return count[0];
    }

    @Test
    void from_whenNothingGiven_thenSolid() {
        // arrange
        String json = "{}";
        // act
        Optional<Faces> faces = parse(json);
        // assert
        assertThat(faces).isEmpty();
    }

    @Test
    void from_whenHollow_thenAllFaces() {
        // arrange
        String json = "{\"hollow\":true}";
        // act
        Optional<Faces> faces = parse(json);
        // assert
        assertThat(faces).contains(Faces.ALL);
    }

    @Test
    void from_whenFacesGiven_thenWinsOverHollow() {
        // arrange
        String json = "{\"hollow\":true,\"faces\":\"walls\"}";
        // act
        Optional<Faces> faces = parse(json);
        // assert
        assertThat(faces).contains(Faces.WALLS);
    }

    @Test
    void from_whenFacesUnknown_thenThrows() {
        // arrange
        String json = "{\"faces\":\"roof\"}";
        // act
        ThrowingCallable parse = () -> parse(json);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("faces");
    }

    @Test
    void covers_whenBoxIs5x4x5_thenCountsEachVariant() {
        // arrange
        Box box = Box.of(0, 0, 0, 4, 3, 4);
        // act
        long all = count(box, Faces.ALL);
        long walls = count(box, Faces.WALLS);
        long wallsFloor = count(box, Faces.WALLS_FLOOR);
        long wallsCeiling = count(box, Faces.WALLS_CEILING);
        // assert
        assertThat(walls).isEqualTo(16 * 4);
        assertThat(wallsFloor).isEqualTo(16 * 4 + 9);
        assertThat(wallsCeiling).isEqualTo(16 * 4 + 9);
        assertThat(all).isEqualTo(5 * 5 * 4 - 3 * 3 * 2);
    }
}
