package ch.eneas.flips.mcp.internal;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandException;
import org.bukkit.command.CommandSender;
import org.slf4j.Logger;

import java.util.ArrayList;
import java.util.List;

final class CommandTools implements ToolProvider {
    private final MainThread mainThread;
    private final CommandPolicy policy;
    private final Logger logger;

    CommandTools(MainThread mainThread, CommandPolicy policy, Logger logger) {
        this.mainThread = mainThread;
        this.policy = policy;
        this.logger = logger;
    }

    @Override
    public List<McpTool> tools() {
        return List.of(
            new McpTool("run_command", "Runs a server command as the console and returns what it printed. Only commands "
                + "allowed by the command whitelist and not on the blacklist of the FlipsMcp config can run. A command "
                + "that needs a player (@s, relative coordinates) has to be given coordinates, for example "
                + "'execute in minecraft:overworld run place structure minecraft:village_plains 0 70 0'. Commands of "
                + "plugins need their namespace in the whitelist: to pre-generate chunks with Chunky (a good idea "
                + "before surveying a large area, tell the user if the command is refused), the server owner adds "
                + "'chunky:*' to commands.whitelist in plugins/FlipsMcp/config.yml and restarts the server. The server "
                + "cannot stop a command that takes very long, and a command that blocks the server for too long makes "
                + "it crash.",
                schema("""
                    {"type":"object","properties":{
                      "command":{"type":"string","description":"The command, with or without the leading slash"}
                    },"required":["command"]}"""), this::runCommand)
        );
    }

    private String runCommand(Args args) {
        String input = args.string("command");
        return mainThread.call(() -> {
            CommandPolicy.Decision decision = policy.check(input, CommandNames::of);
            if (!decision.allowed()) {
                logger.warn("run_command refused '{}': {}", input, decision.reason());
                throw new IllegalArgumentException(decision.reason());
            }
            List<String> output = new ArrayList<>();
            CommandSender sender = Bukkit.createCommandSender(
                c -> output.add(PlainTextComponentSerializer.plainText().serialize(c)));
            logger.info("run_command: /{}", decision.command());
            boolean success;
            try {
                success = Bukkit.dispatchCommand(sender, decision.command());
            } catch (CommandException e) {
                throw new IllegalArgumentException("The command failed: " + e.getMessage());
            }
            String printed = output.isEmpty() ? "(no output)" : String.join("\n", output);
            return "Ran /" + decision.command() + (success ? "" : ", but it reported no success") + "\n" + printed;
        });
    }

    private static JsonObject schema(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }
}
