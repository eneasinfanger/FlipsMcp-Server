package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CommandNamesTest {
    @Test
    void namespaced_whenTheLabelIsRegisteredUnderANamespace_thenReturnsIt() {
        // arrange
        List<String> known = List.of("say", "minecraft:say", "bukkit:say", "time", "minecraft:time");
        // act
        Set<String> names = CommandNames.namespaced("say", known);
        // assert
        assertThat(names).containsExactlyInAnyOrder("minecraft:say", "bukkit:say");
    }

    @Test
    void namespaced_whenAnotherLabelEndsTheSame_thenIgnoresIt() {
        // arrange
        List<String> known = List.of("minecraft:say", "minecraft:xsay", "minecraft:a:say", "say");
        // act
        Set<String> names = CommandNames.namespaced("say", known);
        // assert
        assertThat(names).containsExactly("minecraft:say");
    }
}
