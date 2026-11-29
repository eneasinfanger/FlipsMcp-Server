package ch.eneas.flips.mcp.internal;

import java.util.ArrayList;
import java.util.List;

final class FunctionLines {
    private FunctionLines() {
    }

    /**
     * The commands of a function file: without blank lines and comments, with a command that continues on the next
     * line after a trailing backslash joined into one.
     *
     * @throws IllegalArgumentException for a macro line (starting with $), whose command is only known when it runs
     */
    static List<String> commands(String content) {
        List<String> commands = new ArrayList<>();
        StringBuilder pending = null;
        for (String raw : content.split("\\R", -1)) {
            String line = raw.strip();
            if (pending == null && (line.isEmpty() || line.startsWith("#"))) {
                continue;
            }
            boolean continues = line.endsWith("\\");
            String part = continues ? line.substring(0, line.length() - 1).stripTrailing() : line;
            pending = (pending == null ? new StringBuilder() : pending.append(' ')).append(part);
            if (!continues) {
                commands.add(finish(pending.toString()));
                pending = null;
            }
        }
        if (pending != null) {
            commands.add(finish(pending.toString()));
        }
        return commands;
    }

    private static String finish(String command) {
        if (command.startsWith("$")) {
            throw new IllegalArgumentException("The macro line '" + command + "' cannot be checked, "
                + "because its command is only known when the function runs");
        }
        return command;
    }
}
