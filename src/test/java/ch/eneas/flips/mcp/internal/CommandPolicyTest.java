package ch.eneas.flips.mcp.internal;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CommandPolicyTest {
    // the names a few commands are known under, like in the command map of a server
    private static final Map<String, Set<String>> COMMANDS = Map.of(
        "place", Set.of("place", "minecraft:place"),
        "minecraft:place", Set.of("place", "minecraft:place"),
        "execute", Set.of("execute", "minecraft:execute"),
        "ban", Set.of("ban", "bukkit:ban"),
        "minecraft:ban", Set.of("minecraft:ban"),
        "say", Set.of("say", "minecraft:say"),
        "spark", Set.of("spark", "spark:spark"),
        "locate", Set.of("locate", "minecraft:locate")
    );
    private static final CommandPolicy.Names NAMES = label -> COMMANDS.getOrDefault(label, Set.of());

    private static CommandPolicy policy(List<String> whitelist, List<String> blacklist) {
        return new CommandPolicy(whitelist, blacklist);
    }

    @Test
    void check_whenNamespaceWildcardMatches_thenAllowsAndStripsTheSlash() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*"), List.of());
        // act
        CommandPolicy.Decision decision = policy.check("  /place structure minecraft:village_plains 0 70 0", NAMES);
        // assert
        assertThat(decision.allowed()).isTrue();
        assertThat(decision.command()).isEqualTo("place structure minecraft:village_plains 0 70 0");
    }

    @Test
    void check_whenNamespaceOfTheCommandIsNotWhitelisted_thenDenies() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*"), List.of());
        // act
        CommandPolicy.Decision decision = policy.check("spark profiler", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
        assertThat(decision.reason()).contains("not whitelisted");
    }

    @Test
    void check_whenPluginNamespaceIsWhitelisted_thenAllowsItsCommands() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*", "spark:*"), List.of());
        // act
        CommandPolicy.Decision decision = policy.check("spark healthreport", NAMES);
        // assert
        assertThat(decision.allowed()).isTrue();
    }

    @Test
    void check_whenBlacklistedByBareName_thenEveryNamespaceIsCovered() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*", "bukkit:*"), List.of("ban"));
        // act
        CommandPolicy.Decision typed = policy.check("ban Steve", NAMES);
        CommandPolicy.Decision namespaced = policy.check("minecraft:ban Steve", NAMES);
        // assert
        assertThat(typed.allowed()).isFalse();
        assertThat(typed.reason()).contains("blacklisted");
        assertThat(namespaced.allowed()).isFalse();
    }

    @Test
    void check_whenBlacklistedAndWhitelisted_thenBlacklistWins() {
        // arrange
        CommandPolicy policy = policy(List.of("*"), List.of("minecraft:locate"));
        // act
        CommandPolicy.Decision decision = policy.check("locate structure village", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
    }

    @Test
    void check_whenCommandIsUnknown_thenDenies() {
        // arrange
        CommandPolicy policy = policy(List.of("*"), List.of());
        // act
        CommandPolicy.Decision decision = policy.check("nonsense 1 2 3", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
        assertThat(decision.reason()).contains("Unknown command");
    }

    @Test
    void check_whenExecuteRunsABlacklistedCommand_thenDenies() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*"), List.of("ban"));
        // act
        CommandPolicy.Decision decision = policy.check("execute as @a run minecraft:ban Steve", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
        assertThat(decision.reason()).startsWith("Inside execute");
    }

    @Test
    void check_whenExecuteRunsAnAllowedCommand_thenAllows() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*"), List.of("ban"));
        // act
        CommandPolicy.Decision decision = policy.check(
            "execute in minecraft:overworld positioned 0 70 0 run place structure minecraft:igloo", NAMES);
        // assert
        assertThat(decision.allowed()).isTrue();
    }

    @Test
    void check_whenARunInsideTextHidesTheRealCommand_thenStillDenies() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*"), List.of("ban"));
        // act
        CommandPolicy.Decision decision = policy.check(
            "execute as @a run minecraft:ban Steve because of a run say hi", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
    }

    @Test
    void check_whenSeveralRunsAreChained_thenEveryOneIsChecked() {
        // arrange
        CommandPolicy policy = policy(List.of("minecraft:*"), List.of("ban"));
        // act
        CommandPolicy.Decision decision = policy.check("execute as @a run execute at @s run minecraft:ban Steve", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
    }

    @Test
    void check_whenEmptyMultilineOrTooLong_thenDenies() {
        // arrange
        CommandPolicy policy = policy(List.of("*"), List.of());
        // act
        CommandPolicy.Decision empty = policy.check("  / ", NAMES);
        CommandPolicy.Decision multiline = policy.check("say hi\nsay there", NAMES);
        CommandPolicy.Decision tooLong = policy.check("say " + "x".repeat(CommandPolicy.MAX_LENGTH), NAMES);
        // assert
        assertThat(empty.allowed()).isFalse();
        assertThat(multiline.allowed()).isFalse();
        assertThat(tooLong.allowed()).isFalse();
    }

    @Test
    void check_whenPatternsHaveOtherCaseSlashOrSpaces_thenTheyAreNormalized() {
        // arrange
        CommandPolicy policy = policy(List.of("  Minecraft:* "), List.of("/BAN", ""));
        // act
        CommandPolicy.Decision allowed = policy.check("SAY hello", NAMES);
        CommandPolicy.Decision blocked = policy.check("minecraft:ban Steve", NAMES);
        // assert
        assertThat(allowed.allowed()).isTrue();
        assertThat(blocked.allowed()).isFalse();
    }

    private static CommandPolicy blocking() {
        return new CommandPolicy(List.of("*"), List.of(), List.of("command_block", "repeating_command_block",
            "chain_command_block", "command_block_minecart", "nbt:Command", "run_command"));
    }

    @Test
    void check_whenCommandUsesACommandBlockOrMinecart_thenDenies() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        CommandPolicy.Decision block = policy.check("minecraft:place structure x", NAMES);
        CommandPolicy.Decision setblock = policy.check("say setblock ~ ~ ~ command_block", NAMES);
        CommandPolicy.Decision namespaced = policy.check("say minecraft:chain_command_block", NAMES);
        CommandPolicy.Decision repeating = policy.check("say repeating_command_block[facing=up]", NAMES);
        CommandPolicy.Decision minecart = policy.check("say summon command_block_minecart ~ ~ ~", NAMES);
        // assert
        assertThat(block.allowed()).isTrue();
        assertThat(setblock.allowed()).isFalse();
        assertThat(setblock.reason()).contains("command_block").contains("blocked");
        assertThat(namespaced.allowed()).isFalse();
        assertThat(repeating.allowed()).isFalse();
        assertThat(minecart.allowed()).isFalse();
    }

    @Test
    void check_whenOnlyAPartOfAWordMatches_thenAllows() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        CommandPolicy.Decision longer = policy.check("say my_command_block_thing", NAMES);
        CommandPolicy.Decision prose = policy.check("say the command: hello", NAMES);
        // assert
        assertThat(longer.allowed()).isTrue();
        assertThat(prose.allowed()).isTrue();
    }

    @Test
    void check_whenAnIdIsHiddenInEscapes_thenDenies() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        CommandPolicy.Decision unicode = policy.check("say id:\"command_\\u0062lock\"", NAMES);
        CommandPolicy.Decision hex = policy.check("say id:\"command_\\x62lock\"", NAMES);
        CommandPolicy.Decision doubled = policy.check("say id:\"command_\\\\u0062lock\"", NAMES);
        CommandPolicy.Decision whole = policy.check("say \\u0063ommand_block", NAMES);
        // assert
        assertThat(unicode.allowed()).isFalse();
        assertThat(hex.allowed()).isFalse();
        assertThat(doubled.allowed()).isFalse();
        assertThat(whole.allowed()).isFalse();
    }

    @Test
    void check_whenEscapesCannotBeChecked_thenDenies() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        CommandPolicy.Decision byName = policy.check("say \\N{LATIN SMALL LETTER B}", NAMES);
        CommandPolicy.Decision tooDeep = policy.check("say command_" + "\\".repeat(32) + "u0062lock", NAMES);
        // assert
        assertThat(byName.allowed()).isFalse();
        assertThat(byName.reason()).contains("\\N{");
        assertThat(tooDeep.allowed()).isFalse();
        assertThat(tooDeep.reason()).contains("layers");
    }

    @Test
    void check_whenEscapesAreHarmless_thenAllows() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        CommandPolicy.Decision umlaut = policy.check("say gr\\u00fcezi \\\"du\\\"", NAMES);
        // assert
        assertThat(umlaut.allowed()).isTrue();
    }

    @Test
    void check_whenTheCommandBlockNbtKeyIsUsed_thenDenies() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        CommandPolicy.Decision plain = policy.check("say {Command:\"say hi\"}", NAMES);
        CommandPolicy.Decision quoted = policy.check("say {\"Command\" : \"say hi\"}", NAMES);
        CommandPolicy.Decision lowerCaseText = policy.check("say command: hello", NAMES);
        // assert
        assertThat(plain.allowed()).isFalse();
        assertThat(quoted.allowed()).isFalse();
        assertThat(lowerCaseText.allowed()).isTrue();
    }

    @Test
    void check_whenTextRunsACommandOnClick_thenDenies() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        CommandPolicy.Decision click = policy.check(
            "say {\"text\":\"x\",\"click_event\":{\"action\":\"run_command\",\"command\":\"op me\"}}", NAMES);
        CommandPolicy.Decision dialog = policy.check("say {type:\"dynamic/run_command\"}", NAMES);
        // assert
        assertThat(click.allowed()).isFalse();
        assertThat(dialog.allowed()).isFalse();
    }

    @Test
    void check_whenBlockedContentSitsInsideExecute_thenDenies() {
        // arrange
        CommandPolicy policy = new CommandPolicy(List.of("minecraft:*"), List.of(), List.of("command_block"));
        // act
        CommandPolicy.Decision decision = policy.check("execute as @a run say command_block", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
    }

    @Test
    void blockedContent_whenTextHasNoBlockedContent_thenNull() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        String found = policy.blockedContent("{\"pools\":[{\"entries\":[{\"type\":\"minecraft:item\",\"name\":\"minecraft:stone\"}]}]}");
        // assert
        assertThat(found).isNull();
    }

    @Test
    void blockedContent_whenAJsonFileHasAnItemOfABlockedBlock_thenFindsIt() {
        // arrange
        CommandPolicy policy = blocking();
        // act
        String found = policy.blockedContent("{\"name\":\"minecraft:command_block\"}");
        // assert
        assertThat(found).isEqualTo("command_block");
    }

    @Test
    void check_whenWhitelistIsEmpty_thenNothingIsAllowed() {
        // arrange
        CommandPolicy policy = policy(List.of(), List.of());
        // act
        CommandPolicy.Decision decision = policy.check("say hi", NAMES);
        // assert
        assertThat(decision.allowed()).isFalse();
    }
}
