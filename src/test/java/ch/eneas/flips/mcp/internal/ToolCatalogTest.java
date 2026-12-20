package ch.eneas.flips.mcp.internal;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Keeps {@code bridge/tools.json} in step with the tools. Run with {@code -Dflips.updateTools=true} to write it.
 */
class ToolCatalogTest {
    private static final Path TOOLS_FILE = Path.of("bridge", "tools.json");

    @TempDir
    Path temp;

    @Test
    void build_always_matchesToolsJsonOfBridge() throws IOException {
        // arrange
        final var expected = toolsList();
        if (Boolean.getBoolean("flips.updateTools")) {
            Files.writeString(TOOLS_FILE, new GsonBuilder().setPrettyPrinting().create().toJson(expected) + "\n",
                StandardCharsets.UTF_8);
        }
        // act
        final var written = JsonParser.parseString(Files.readString(TOOLS_FILE, StandardCharsets.UTF_8));
        // assert
        assertThat(written)
            .as("bridge/tools.json is out of date, run the test with -Dflips.updateTools=true")
            .isEqualTo(expected);
    }

    private JsonElement toolsList() {
        final var config = new McpConfig("", java.util.Set.of(), 20000, 250_000, 2_000_000, 20,
            Duration.ofSeconds(20), 1024, Duration.ofSeconds(60), true, List.of(), List.of(), List.of());
        final var mainThread = new MainThread(null, config.mainThreadTimeout());
        final var worldTools = new WorldTools(mainThread, new WorldRegistry(temp.resolve("worlds.json")));
        final var tools = ToolCatalog.build(mainThread, config, worldTools, NOPLogger.NOP_LOGGER,
            EntryValidator.NONE, true);
        final var protocol = new McpProtocol("FlipsMcp", "1", tools, NOPLogger.NOP_LOGGER);
        final var response = protocol.handle("{\"jsonrpc\":\"2.0\",\"id\":1,\"method\":\"tools/list\"}").orElseThrow();
        return JsonParser.parseString(response).getAsJsonObject().getAsJsonObject("result").get("tools");
    }
}
