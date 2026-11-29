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
        String content = "# a comment\n\nsay hello\n   \n  tp @s 0 70 0  \n";
        // act
        List<String> commands = FunctionLines.commands(content);
        // assert
        assertThat(commands).containsExactly("say hello", "tp @s 0 70 0");
    }

    @Test
    void commands_whenALineContinues_thenJoinsIt() {
        // arrange
        String content = "give @s stick[\\\n    custom_name=\"x\"\\\n]\nsay done";
        // act
        List<String> commands = FunctionLines.commands(content);
        // assert
        assertThat(commands).containsExactly("give @s stick[ custom_name=\"x\" ]", "say done");
    }

    @Test
    void commands_whenWindowsLineEndings_thenSplitsThem() {
        // arrange
        String content = "say a\r\nsay b\r\n";
        // act
        List<String> commands = FunctionLines.commands(content);
        // assert
        assertThat(commands).containsExactly("say a", "say b");
    }

    @Test
    void commands_whenAMacroLine_thenThrows() {
        // arrange
        String content = "say hi\n$say $(name)\n";
        // act
        ThrowingCallable parse = () -> FunctionLines.commands(content);
        // assert
        assertThatThrownBy(parse).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("macro");
    }

    @Test
    void commands_whenALineContinuesAtTheEnd_thenKeepsIt() {
        // arrange
        String content = "say hi\\";
        // act
        List<String> commands = FunctionLines.commands(content);
        // assert
        assertThat(commands).containsExactly("say hi");
    }
}
