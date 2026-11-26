package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ArgsTest {
    private static Args args(String json) {
        return Args.of(JsonParser.parseString(json));
    }

    @Test
    void integer_whenWholeNumber_thenReturnsIt() {
        // arrange
        Args args = args("{\"x\":-12,\"y\":3.0}");
        // act
        int x = args.integer("x");
        int y = args.integer("y");
        // assert
        assertThat(x).isEqualTo(-12);
        assertThat(y).isEqualTo(3);
    }

    @Test
    void integer_whenFractionalOrNotANumber_thenThrows() {
        // arrange
        Args args = args("{\"x\":1.5,\"y\":\"7\"}");
        // act
        var fractional = (org.assertj.core.api.ThrowableAssert.ThrowingCallable) () -> args.integer("x");
        var text = (org.assertj.core.api.ThrowableAssert.ThrowingCallable) () -> args.integer("y");
        // assert
        assertThatThrownBy(fractional).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(text).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void bool_whenMissing_thenReturnsFallback() {
        // arrange
        Args args = args("{}");
        // act
        boolean value = args.bool("hollow", true);
        // assert
        assertThat(value).isTrue();
    }
}
