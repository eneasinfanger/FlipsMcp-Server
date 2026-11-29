package ch.eneas.flips.mcp.internal;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class FunctionLinesTest {
    @Test
    void commands_whenCommentsAndBlankLines_thenSkipsThem() {
        // arrange
        List<String> lines = List.of("# a comment", "", "say hello", "   ", "  tp @s 0 70 0  ");
        // act
        List<String> commands = FunctionLines.commands(lines);
        // assert
        assertThat(commands).containsExactly("say hello", "tp @s 0 70 0");
    }

    @Test
    void commands_whenALineHasALineBreak_thenThrows() {
        // arrange
        List<String> lines = List.of("say hi\nstop");
        // act
        ThrowingCallable parse = () -> FunctionLines.commands(lines);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("line break");
    }

    @Test
    void commands_whenALineEndsWithABackslash_thenThrows() {
        // arrange
        List<String> lines = List.of("say hi\\", "stop");
        // act
        ThrowingCallable parse = () -> FunctionLines.commands(lines);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("backslash");
    }

    @Test
    void commands_whenAMacroLine_thenThrows() {
        // arrange
        List<String> lines = List.of("say hi", "$say $(name)");
        // act
        ThrowingCallable parse = () -> FunctionLines.commands(lines);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("macro");
    }
}
